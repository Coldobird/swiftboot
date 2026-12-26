//! Closing a file that was written waits for the virus scanner, often for half a second. For settings files that happens
//! on other threads: the file is still scanned, but the thread that wrote it goes on. Java waits before using a file
//! of the same name, listing or changing a folder that could contain it, or starting another program.
use crate::image::Image;
use crate::windows::*;
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering::SeqCst};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Condvar, Mutex, MutexGuard};
use std::thread;

const EXTENSIONS: [&str; 13] = ["json", "json5", "jsonc", "toml", "cfg", "conf", "ini", "properties", "txt", "snbt", "xml", "yml", "yaml"];
const THREADS: usize = 3;
const LIMIT: usize = 16;

type Name = Vec<u16>;

struct Later {
    file: usize,
    number: usize,
}

static ACTIVE: AtomicBool = AtomicBool::new(false);
static COUNT: AtomicUsize = AtomicUsize::new(0);
static NEXT: AtomicUsize = AtomicUsize::new(0);
static PENDING: Mutex<Vec<(usize, Name)>> = Mutex::new(Vec::new());
static CLOSED: Condvar = Condvar::new();
static QUEUE: Mutex<Option<Sender<Later>>> = Mutex::new(None);

fn pending() -> MutexGuard<'static, Vec<(usize, Name)>> {
    PENDING.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn separator(&c: &u16) -> bool {
    c == u16::from(b'\\') || c == u16::from(b'/') || c == u16::from(b':')
}

fn name_in(path: &[u16]) -> &[u16] {
    path.rsplit(separator).next().unwrap()
}

fn lowercase(path: &[u16]) -> Name {
    String::from_utf16_lossy(path).to_lowercase().encode_utf16().collect()
}

fn await_closed(matches: impl Fn(&(usize, Name)) -> bool) {
    let mut names = pending();
    while names.iter().any(&matches) {
        names = CLOSED.wait(names).unwrap_or_else(|poisoned| poisoned.into_inner());
    }
}

/// Has to be called before a file is used by its path.
pub unsafe fn before_use(path: *const u16) {
    if COUNT.load(SeqCst) != 0 && !path.is_null() {
        let name = lowercase(name_in(text(path)));
        await_closed(|(_, other)| name_in(other) == name);
    }
}

/// A link or junction can have a different name from the one reported for the open file.
unsafe fn component(path: &[u16]) -> Option<Name> {
    let path = String::from_utf16(path).ok()?;
    let path = path.trim_end_matches(['\\', '/']);
    let name = std::path::Path::new(path).file_name()?.to_str()?;
    if path.ends_with(['.', ' ']) || name.contains('~') {
        return None;
    }
    let path = wide(path);
    let saved = GetLastError();
    let attributes = GetFileAttributesW(path.as_ptr());
    let uncertain = if attributes == u32::MAX {
        !matches!(GetLastError(), ERROR_FILE_NOT_FOUND | ERROR_PATH_NOT_FOUND)
    } else {
        attributes & FILE_ATTRIBUTE_REPARSE_POINT != 0
    };
    SetLastError(saved);
    (!uncertain).then(|| name.to_lowercase().encode_utf16().collect())
}

fn wait_for(next: usize, names: &[Option<Name>]) {
    let all = names.iter().any(Option::is_none);
    let matches = |part: &[u16]| part.contains(&u16::from(b'~')) || names.iter().flatten().any(|name| name == part);
    await_closed(|(number, path)| *number < next && (all || path.split(separator).any(matches)));
}

unsafe fn before_change<const N: usize>(paths: [*const u16; N]) {
    let next = NEXT.load(SeqCst);
    if COUNT.load(SeqCst) != 0 {
        wait_for(next, &paths.map(|path| if path.is_null() { None } else { component(text(path)) }));
    }
}

fn before_all() {
    let next = NEXT.load(SeqCst);
    if COUNT.load(SeqCst) != 0 {
        await_closed(|(number, _)| *number < next);
    }
}

/// The path of a file that was open for writing and is known to be only a settings file.
unsafe fn settings_file(file: Handle) -> Option<Name> {
    if GetFileType(file) != FILE_TYPE_DISK {
        return None;
    }
    let (mut status, mut access) = ([0usize; 2], 0u32);
    let asked = NtQueryInformationFile(file, status.as_mut_ptr().cast(), (&mut access as *mut u32).cast(), 4, FILE_ACCESS_INFORMATION);
    if asked != 0 || access & (FILE_WRITE_DATA | FILE_APPEND_DATA) == 0 {
        return None;
    }
    let mut found = [0u32; 1 + 400];
    if GetFileInformationByHandleEx(file, FILE_NAME_INFO, found.as_mut_ptr().cast(), size_of_val(&found) as u32) == 0 {
        return None;
    }
    let path = std::slice::from_raw_parts(found.as_ptr().add(1).cast::<u16>(), found[0] as usize / 2);
    let path = lowercase(path);
    let name = name_in(&path);
    let dot = name.iter().rposition(|&c| c == u16::from(b'.'))?;
    EXTENSIONS.iter().any(|known| known.encode_utf16().eq(name[dot + 1..].iter().copied())).then_some(path)
}

unsafe extern "system" fn close(file: Handle) -> i32 {
    if ACTIVE.load(SeqCst) && COUNT.load(SeqCst) < LIMIT {
        if let Some(name) = settings_file(file) {
            if enqueue(file as usize, name) {
                return 1;
            }
        }
    }
    CloseHandle(file)
}

fn enqueue(file: usize, name: Name) -> bool {
    let queue = QUEUE.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let Some(queue) = queue.as_ref() else { return false };
    let mut names = pending();
    if !ACTIVE.load(SeqCst) || names.len() >= LIMIT {
        return false;
    }
    let number = NEXT.load(SeqCst);
    if queue.send(Later { file, number }).is_err() {
        return false;
    }
    names.push((number, name));
    COUNT.fetch_add(1, SeqCst);
    NEXT.store(number + 1, SeqCst);
    true
}

fn closed(number: usize) {
    let mut names = pending();
    if let Some(at) = names.iter().position(|(other, _)| *other == number) {
        names.swap_remove(at);
        COUNT.fetch_sub(1, SeqCst);
    }
    CLOSED.notify_all();
}

fn close_all(queue: Arc<Mutex<Receiver<Later>>>) {
    loop {
        let next = queue.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).recv();
        let Ok(later) = next else { return };
        unsafe { CloseHandle(later.file as Handle) };
        closed(later.number);
    }
}

unsafe extern "system" fn create_file(path: *const u16, access: u32, share: u32, security: Handle, how: u32, flags: u32, template: Handle) -> Handle {
    before_use(path);
    CreateFileW(path, access, share, security, how, flags, template)
}

unsafe extern "system" fn delete_file(path: *const u16) -> i32 {
    before_use(path);
    DeleteFileW(path)
}

unsafe extern "system" fn remove_directory(path: *const u16) -> i32 {
    before_change([path]);
    RemoveDirectoryW(path)
}

unsafe extern "system" fn move_file(from: *const u16, to: *const u16, flags: u32) -> i32 {
    before_change([from, to]);
    MoveFileExW(from, to, flags)
}

unsafe extern "C" fn rename(from: *const u16, to: *const u16) -> i32 {
    before_change([from, to]);
    _wrename(from, to)
}

unsafe extern "system" fn copy_file(from: *const u16, to: *const u16, progress: Handle, data: Handle, cancel: Handle, flags: u32) -> i32 {
    before_change([from, to]);
    CopyFileExW(from, to, progress, data, cancel, flags)
}

unsafe extern "system" fn create_hard_link(link: *const u16, file: *const u16, security: Handle) -> i32 {
    before_change([link, file]);
    CreateHardLinkW(link, file, security)
}

unsafe extern "system" fn attributes(path: *const u16) -> u32 {
    before_use(path);
    GetFileAttributesW(path)
}

unsafe extern "system" fn set_attributes(path: *const u16, attributes: u32) -> i32 {
    before_use(path);
    SetFileAttributesW(path, attributes)
}

/// Lists a folder, or looks up how one name is written.
unsafe extern "system" fn find_first(path: *const u16, found: Handle) -> Handle {
    let next = NEXT.load(SeqCst);
    if COUNT.load(SeqCst) != 0 && !path.is_null() {
        let search = text(path);
        let pattern = name_in(search);
        if pattern.contains(&u16::from(b'*')) || pattern.contains(&u16::from(b'?')) {
            wait_for(next, &[component(&search[..search.len() - pattern.len()])]);
        } else {
            before_use(path);
        }
    }
    FindFirstFileW(path, found)
}

#[allow(clippy::too_many_arguments)]
unsafe extern "system" fn create_process(
    application: *const u16, command: *mut u16, security: Handle, thread: Handle, inherit: i32, flags: u32, environment: Handle,
    folder: *const u16, start: Handle, result: Handle,
) -> i32 {
    before_all();
    CreateProcessW(application, command, security, thread, inherit, flags, environment, folder, start, result)
}

/// Replaces nothing unless every way to use a file can be replaced.
pub fn install() -> i32 {
    let (Some(io), Some(nio)) = (Image::loaded("java.dll"), Image::loaded("nio.dll")) else { return 0 };
    macro_rules! hooks { ($($library:ident $function:literal $hook:expr),* $(,)?) => { [$(($library.import($function), $hook as *const () as usize)),*] } }
    let mut hooks = hooks![
        io c"CreateFileW" create_file, nio c"CreateFileW" create_file,
        io c"DeleteFileW" delete_file, nio c"DeleteFileW" delete_file,
        io c"RemoveDirectoryW" remove_directory, nio c"RemoveDirectoryW" remove_directory,
        io c"_wrename" rename, nio c"MoveFileExW" move_file, nio c"CopyFileExW" copy_file, nio c"CreateHardLinkW" create_hard_link,
        io c"GetFileAttributesW" attributes, nio c"GetFileAttributesW" attributes,
        io c"SetFileAttributesW" set_attributes, nio c"SetFileAttributesW" set_attributes,
        io c"FindFirstFileW" find_first, nio c"FindFirstFileW" find_first,
        io c"CreateProcessW" create_process,
        io c"CloseHandle" close, nio c"CloseHandle" close,
    ];
    if hooks.iter().any(|(import, _)| import.is_none()) || QUEUE.lock().unwrap().is_some() || !*PINNED {
        return 0;
    }
    let (sender, receiver) = channel();
    let receiver = Arc::new(Mutex::new(receiver));
    for _ in 0..THREADS {
        let receiver = receiver.clone();
        thread::spawn(move || close_all(receiver));
    }
    *QUEUE.lock().unwrap() = Some(sender);
    for (import, hook) in &mut hooks {
        if !import.unwrap().replace(*hook) {
            return 0;
        }
    }
    ACTIVE.store(true, SeqCst);
    hooks.len() as i32
}

/// From now on each file is closed by the thread that wrote it.
pub fn finish() {
    let _queue = QUEUE.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    ACTIVE.store(false, SeqCst);
}

unsafe fn text<'a>(start: *const u16) -> &'a [u16] {
    let length = (0..).take_while(|&i| *start.add(i) != 0).count();
    std::slice::from_raw_parts(start, length)
}

