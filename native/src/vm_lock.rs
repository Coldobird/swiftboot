//! Speeds up HotSpot's `ThreadCritical` lock, which every thread takes several times per loaded class to get and free memory.
//! On Windows it is a kernel event, so with many threads each short turn costs a thread switch. HotSpot keeps using the event,
//! but waiting for it and setting it now go to our own lock.
use crate::image::{Image, Import};
use crate::lock::Lock;
use crate::windows::{Handle, INFINITE, PINNED, WAIT_OBJECT_0};
use std::mem::transmute;
use std::sync::atomic::{
    AtomicBool, AtomicUsize,
    Ordering::{Relaxed, SeqCst},
};
use std::sync::mpsc::{channel, Receiver};
use std::thread;
use std::time::Duration;

/// How long a thread that still waits for the event can be held up.
const LONGEST_PAUSE: Duration = Duration::from_millis(500);

#[derive(Clone, Copy)]
pub enum Refusal {
    AlreadyDone = 1,
    NoVm = 2,
    MissingImport = 3,
    UnknownCode = 4,
    Protected = 5,
    NoThread = 6,
}

type Wait = unsafe extern "system" fn(Handle, u32) -> u32;
type Signal = unsafe extern "system" fn(Handle) -> i32;

static LOCK: Lock = Lock::new();
static EVENT: AtomicUsize = AtomicUsize::new(0);
static WAIT: AtomicUsize = AtomicUsize::new(0);
static SIGNAL: AtomicUsize = AtomicUsize::new(0);
static INSTALLED: AtomicBool = AtomicBool::new(false);

unsafe extern "system" fn wait(handle: Handle, milliseconds: u32) -> u32 {
    if handle as usize == EVENT.load(Relaxed) {
        LOCK.acquire();
        return WAIT_OBJECT_0;
    }
    system_wait(handle, milliseconds)
}

unsafe extern "system" fn signal(handle: Handle) -> i32 {
    if handle as usize == EVENT.load(Relaxed) {
        LOCK.release();
        return 1;
    }
    system_signal(handle)
}

unsafe fn system_wait(handle: Handle, milliseconds: u32) -> u32 {
    transmute::<usize, Wait>(WAIT.load(Relaxed))(handle, milliseconds)
}

unsafe fn system_signal(handle: Handle) -> i32 {
    transmute::<usize, Signal>(SIGNAL.load(Relaxed))(handle)
}

pub fn install() -> Result<(), Refusal> {
    let vm = Image::loaded("jvm.dll").ok_or(Refusal::NoVm)?;
    let import = |name| vm.import(name).ok_or(Refusal::MissingImport);
    let (once, thread_id) = (import(c"InitOnceExecuteOnce")?, import(c"GetCurrentThreadId")?);
    let (waiting, signalling) = (import(c"WaitForSingleObject")?, import(c"SetEvent")?);
    let event = find_event(vm.code(), once, thread_id, waiting, signalling).ok_or(Refusal::UnknownCode)?;
    if !*PINNED {
        return Err(Refusal::Protected);
    }
    if INSTALLED.swap(true, SeqCst) {
        return Err(Refusal::AlreadyDone);
    }
    // before the swap, which can't be undone if there is no thread for this
    let (start, started) = channel();
    thread::Builder::new().spawn(|| keep_admitting(started)).map_err(|_| Refusal::NoThread)?;
    WAIT.store(waiting.get(), SeqCst);
    SIGNAL.store(signalling.get(), SeqCst);
    EVENT.store(event as usize, SeqCst);
    unsafe {
        // Hold both locks while swapping the functions, so no thread is inside the lock meanwhile.
        system_wait(event, INFINITE);
        LOCK.acquire();
        let replaced = signalling.replace(signal as *const () as usize) && waiting.replace(wait as *const () as usize);
        if !replaced {
            signalling.replace(SIGNAL.load(SeqCst));
            LOCK.release();
            system_signal(event);
            return Err(Refusal::Protected);
        }
        admit_old_waiters(event);
    }
    let _ = start.send(event as usize);
    Ok(())
}

/// A thread may have been about to wait for the event when the functions were swapped. Windows can't tell when the last one
/// got there, so this never stops. Ends right away if nothing is sent.
fn keep_admitting(started: Receiver<usize>) {
    let Ok(event) = started.recv() else { return };
    let mut pause = Duration::from_millis(1);
    loop {
        thread::sleep(pause);
        LOCK.acquire();
        unsafe { admit_old_waiters(event as Handle) };
        pause = LONGEST_PAUSE.min(pause * 2);
    }
}

/// Hands the lock held by the caller to each thread that still waits for the event, one after another, then releases it.
unsafe fn admit_old_waiters(event: Handle) {
    loop {
        system_signal(event);
        if system_wait(event, 0) == WAIT_OBJECT_0 {
            LOCK.release();
            return;
        }
        // The thread that took the event owns the lock now and releases it through `signal`.
        LOCK.acquire();
    }
}

/// Finds the event through the code that takes and releases the lock. `None` unless it is exactly the code we know.
fn find_event(code: &[u8], once: Import, thread_id: Import, waiting: Import, signalling: Import) -> Option<Handle> {
    let mut found = None;
    for at in 0..code.len().saturating_sub(160) {
        if code[at..at + 2] != [0xff, 0x15] || target(code, at + 2, 0) != once.address() {
            continue;
        }
        #[rustfmt::skip]
        let taking = [
            Part::Call(thread_id),
            Part::Code(&[0x39, 0x05]), Part::Owner,                         // cmp [owner], eax
            Part::Code(&[0x8b, 0xf8, 0x74, 0x18]),                         // mov edi, eax; je
            Part::Code(&[0x48, 0x8b, 0x0d]), Part::Event,                  // mov rcx, [event]
            Part::Code(&[0xba, 0xff, 0xff, 0xff, 0xff]), Part::Call(waiting),
            Part::Code(&[0x89, 0x3d]), Part::Owner,                         // mov [owner], edi
            Part::Code(&[0xff, 0x05]), Part::Count,                         // inc [count]
            Part::Code(&[0x48, 0x8b, 0xc3, 0x48, 0x8b, 0x5c, 0x24, 0x30, 0x48, 0x83, 0xc4, 0x20, 0x5f, 0xc3]),
            Part::Padding,
            Part::Code(&[0x83, 0x2d]), Part::CountThenByte,                 // sub [count], 1
            Part::Code(&[0x01, 0x75, 0x18, 0x48, 0x8b, 0x0d]), Part::Event, // jne; mov rcx, [event]
            Part::Code(&[0xc7, 0x05]), Part::OwnerThenInt,                  // mov [owner], 0
            Part::Code(&[0, 0, 0, 0, 0x48]), Part::Jump(signalling),
        ];
        if let Some(event) = matches(code, at + 6, &taking) {
            if found.replace(event).is_some() {
                return None;
            }
        }
    }
    let event = unsafe { *(found? as *const Handle) };
    (!event.is_null()).then_some(event)
}

enum Part<'a> {
    Code(&'a [u8]),
    Call(Import),
    Jump(Import),
    Owner,
    OwnerThenInt,
    Event,
    Count,
    CountThenByte,
    Padding,
}

/// Returns the address of the event variable if the code has all parts, using the same variables throughout.
fn matches(code: &[u8], start: usize, parts: &[Part]) -> Option<usize> {
    let (mut at, mut owner, mut event, mut count) = (start, None, None, None);
    let same = |seen: &mut Option<usize>, place| *seen.get_or_insert(place) == place;
    for part in parts {
        let fits = match part {
            Part::Code(expected) => {
                at += expected.len();
                code[at - expected.len()..at] == **expected
            }
            Part::Call(import) | Part::Jump(import) => {
                let kind = if matches!(part, Part::Call(_)) { 0x15 } else { 0x25 };
                at += 6;
                code[at - 6..at - 4] == [0xff, kind] && target(code, at - 4, 0) == import.address()
            }
            Part::Padding => {
                while code[at] == 0xcc {
                    at += 1;
                }
                true
            }
            variable => {
                at += 4;
                match variable {
                    Part::Owner => same(&mut owner, target(code, at - 4, 0)),
                    Part::OwnerThenInt => same(&mut owner, target(code, at - 4, 4)),
                    Part::Event => same(&mut event, target(code, at - 4, 0)),
                    Part::Count => same(&mut count, target(code, at - 4, 0)),
                    _ => same(&mut count, target(code, at - 4, 1)),
                }
            }
        };
        if !fits {
            return None;
        }
    }
    event
}

/// The address an instruction refers to. `rest` is how many bytes of the instruction follow the offset.
fn target(code: &[u8], at: usize, rest: usize) -> usize {
    let offset = i32::from_le_bytes([code[at], code[at + 1], code[at + 2], code[at + 3]]);
    (code.as_ptr() as usize + at + 4 + rest).wrapping_add_signed(offset as isize)
}
