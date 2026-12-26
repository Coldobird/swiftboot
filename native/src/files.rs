//! Java's questions about files. Windows answers `GetFileAttributesEx` by opening the file, which every filter driver,
//! such as a virus scanner, takes part in; since Windows 11 24H2 there is a call that asks the file system directly.
//! `GetVolumePathName` opens each folder of a path in turn, and Java asks it for every jar it opens.
use crate::closing;
use crate::image::Image;
use crate::windows::{GetFileInformationByName, GetLastError, SetLastError, GetProcAddress, LoadLibraryExW, FileStat, ERROR_FILE_NOT_FOUND, ERROR_PATH_NOT_FOUND,
                     FILE_ATTRIBUTE_DIRECTORY, FILE_ATTRIBUTE_REPARSE_POINT, FILE_STAT_BASIC_BY_NAME, PINNED, wide};
use std::collections::HashMap;
use std::mem::{transmute, zeroed};
use std::ptr::null_mut;
use std::sync::atomic::{AtomicUsize, Ordering::{Relaxed, SeqCst}};
use std::sync::Mutex;
use std::time::{Duration, Instant};

/// What `GetFileAttributesExW` fills in: attributes, three times and the size, each time and the size as two halves.
#[repr(C)]
pub struct AttributeData {
    attributes: u32,
    created: [u32; 2],
    accessed: [u32; 2],
    written: [u32; 2],
    size_high: u32,
    size_low: u32,
}

type Attributes = unsafe extern "system" fn(*const u16, i32, *mut AttributeData) -> i32;
type VolumePath = unsafe extern "system" fn(*const u16, *mut u16, u32) -> i32;

struct Volume {
    path: Vec<u16>,
    asked: Instant,
}

/// Long enough for all jars of one step, short enough that a drive mounted into a folder is noticed.
const VOLUME_KNOWN_FOR: Duration = Duration::from_secs(2);
const STANDARD_INFORMATION: i32 = 0;

static BY_NAME: AtomicUsize = AtomicUsize::new(0);
static ATTRIBUTES: AtomicUsize = AtomicUsize::new(0);
static VOLUME_PATH: AtomicUsize = AtomicUsize::new(0);
static VOLUMES: Mutex<Option<HashMap<Vec<u16>, Volume>>> = Mutex::new(None);

enum Answer {
    Found(FileStat),
    Missing(u32),
    Unknown,
}

unsafe fn ask(path: *const u16) -> Answer {
    let by_name = BY_NAME.load(Relaxed);
    if by_name == 0 {
        return Answer::Unknown;
    }
    let mut stat: FileStat = zeroed();
    let call: GetFileInformationByName = transmute(by_name);
    if call(path, FILE_STAT_BASIC_BY_NAME, &mut stat, size_of::<FileStat>() as u32) != 0 {
        return Answer::Found(stat);
    }
    match GetLastError() {
        error @ (ERROR_FILE_NOT_FOUND | ERROR_PATH_NOT_FOUND) => Answer::Missing(error),
        _ => Answer::Unknown,
    }
}

unsafe extern "system" fn attributes(path: *const u16, level: i32, result: *mut AttributeData) -> i32 {
    closing::before_use(path);
    if level == STANDARD_INFORMATION && !path.is_null() && !result.is_null() {
        let saved = GetLastError();
        match ask(path) {
            Answer::Found(stat) if stat.attributes & FILE_ATTRIBUTE_REPARSE_POINT == 0 => {
                let halves = |value: i64| [value as u32, (value >> 32) as u32];
                let [size_low, size_high] = halves(stat.size);
                *result = AttributeData {
                    attributes: stat.attributes,
                    created: halves(stat.created),
                    accessed: halves(stat.accessed),
                    written: halves(stat.written),
                    size_high,
                    size_low,
                };
                SetLastError(saved);
                return 1;
            }
            Answer::Missing(error) => {
                SetLastError(error);
                return 0;
            }
            _ => SetLastError(saved),
        }
    }
    transmute::<usize, Attributes>(ATTRIBUTES.load(Relaxed))(path, level, result)
}

/// A plain file is on the same volume as the folder it is in.
unsafe extern "system" fn volume_path(path: *const u16, result: *mut u16, capacity: u32) -> i32 {
    let original = transmute::<usize, VolumePath>(VOLUME_PATH.load(Relaxed));
    if result.is_null() || capacity == 0 {
        return original(path, result, capacity);
    }
    let saved = GetLastError();
    let answer = std::panic::catch_unwind(|| cached_volume(path, result, capacity, original, saved));
    if let Ok(Some((answered, error))) = answer {
        SetLastError(error);
        return answered;
    }
    SetLastError(saved);
    original(path, result, capacity)
}

unsafe fn cached_volume(path: *const u16, result: *mut u16, capacity: u32, original: VolumePath, saved: u32) -> Option<(i32, u32)> {
    let folder = folder_of_plain_file(path)?;
    let mut volumes = VOLUMES.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    if let Some(known) = volumes.get_or_insert_with(HashMap::new).get(&folder) {
        if known.asked.elapsed() < VOLUME_KNOWN_FOR && known.path.len() <= capacity as usize {
            std::ptr::copy_nonoverlapping(known.path.as_ptr(), result, known.path.len());
            return Some((1, saved));
        }
    }
    drop(volumes);
    let asked = Instant::now();
    SetLastError(saved);
    let answered = original(path, result, capacity);
    let error = GetLastError();
    if answered != 0 {
        let length = (0..capacity as usize).find(|&i| *result.add(i) == 0);
        if let Some(length) = length.filter(|&n| n > 0 && *result.add(n - 1) == u16::from(b'\\')) {
            let path = std::slice::from_raw_parts(result, length + 1).to_vec();
            let mut volumes = VOLUMES.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
            volumes.get_or_insert_with(HashMap::new).insert(folder, Volume { path, asked });
        }
    }
    Some((answered, error))
}

unsafe fn folder_of_plain_file(path: *const u16) -> Option<Vec<u16>> {
    if path.is_null() {
        return None;
    }
    let mut data: AttributeData = zeroed();
    if attributes(path, STANDARD_INFORMATION, &mut data) == 0 || data.attributes & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT) != 0 {
        return None;
    }
    let length = (0..).take_while(|&i| *path.add(i) != 0).count();
    let path = std::slice::from_raw_parts(path, length);
    if path.get(1..3) != Some(&[u16::from(b':'), u16::from(b'\\')]) || path.contains(&u16::from(b'/')) {
        return None;
    }
    let end = path.iter().rposition(|&character| character == u16::from(b'\\'))?;
    Some(path[..end].to_vec())
}

/// Returns how many of Java's calls were replaced.
pub fn install() -> i32 {
    let system = |library, function| Image::loaded(library).and_then(|image| image.import(function));
    let (Some(attributes_import), Some(volume_import)) = (system("nio.dll", c"GetFileAttributesExW"), system("nio.dll", c"GetVolumePathNameW")) else {
        return 0;
    };
    if !*PINNED || ATTRIBUTES.compare_exchange(0, attributes_import.get(), SeqCst, SeqCst).is_err() {
        return 0;
    }
    VOLUME_PATH.store(volume_import.get(), SeqCst);
    let mut replaced = i32::from(volume_import.replace(volume_path as *const () as usize));
    BY_NAME.store(faster_question(), SeqCst);
    let attributes = attributes as *const () as usize;
    replaced += i32::from(attributes_import.replace(attributes));
    replaced += system("java.dll", c"GetFileAttributesExW").map_or(0, |import| i32::from(import.replace(attributes)));
    replaced
}

/// The address of `GetFileInformationByName`, or 0 before Windows 11 24H2.
fn faster_question() -> usize {
    let library = unsafe { LoadLibraryExW(wide("api-ms-win-core-file-l2-1-4.dll").as_ptr(), null_mut(), 0) };
    if library.is_null() { 0 } else { unsafe { GetProcAddress(library, c"GetFileInformationByName".as_ptr()) as usize } }
}
