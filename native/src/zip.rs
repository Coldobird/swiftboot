//! Reads entries of zip files. Java reads each entry in pieces through one shared file handle, on which Windows lets only one
//! thread read at a time. Here the file is mapped into memory and an entry is unpacked in one go.
use crate::windows::{wide, CloseHandle, CreateFileMappingW, GetDriveTypeW, MapViewOfFile, UnmapViewOfFile, DRIVE_FIXED, FILE_ATTRIBUTE_OFFLINE,
                     FILE_ATTRIBUTE_RECALL_ON_DATA_ACCESS, FILE_MAP_READ, PAGE_READONLY};
use libdeflater::Decompressor;
use std::cell::RefCell;
use std::fs::File;
use std::os::windows::fs::MetadataExt;
use std::os::windows::io::AsRawHandle;
use std::path::Path;
use std::ptr::null_mut;
use std::sync::{Arc, RwLock};

const STORED: i32 = 0;
const DEFLATED: i32 = 8;
const LOCAL_HEADER: [u8; 4] = [b'P', b'K', 3, 4];
const LOCAL_HEADER_SIZE: usize = 30;
/// Room for one entry that a thread keeps between two reads.
const KEPT_ROOM: usize = 1 << 20;

/// A whole file in memory; Windows reads the parts that are used.
struct MappedFile {
    start: *const u8,
    size: usize,
}

unsafe impl Send for MappedFile {}
unsafe impl Sync for MappedFile {}

impl MappedFile {
    /// Only files on a drive of this computer: a network that goes away would end the program in the middle of a read.
    fn open(path: &str) -> Option<MappedFile> {
        let root = Path::new(path).ancestors().last()?.to_str()?;
        if unsafe { GetDriveTypeW(wide(root).as_ptr()) } != DRIVE_FIXED {
            return None;
        }
        let file = File::open(path).ok()?;
        let about = file.metadata().ok()?;
        let size = usize::try_from(about.len()).ok()?;
        if size == 0 || about.file_attributes() & (FILE_ATTRIBUTE_OFFLINE | FILE_ATTRIBUTE_RECALL_ON_DATA_ACCESS) != 0 {
            return None;
        }
        unsafe {
            let mapping = CreateFileMappingW(file.as_raw_handle(), null_mut(), PAGE_READONLY, 0, 0, null_mut());
            if mapping.is_null() {
                return None;
            }
            let start = MapViewOfFile(mapping, FILE_MAP_READ, 0, 0, size);
            CloseHandle(mapping);
            (!start.is_null()).then_some(MappedFile { start: start.cast(), size })
        }
    }

    fn content(&self) -> &[u8] {
        unsafe { std::slice::from_raw_parts(self.start, self.size) }
    }
}

impl Drop for MappedFile {
    fn drop(&mut self) {
        unsafe { UnmapViewOfFile(self.start.cast()) };
    }
}

/// `None` once everything is closed, so that a number never means another file.
static OPEN: RwLock<Option<Vec<Arc<MappedFile>>>> = RwLock::new(Some(Vec::new()));

/// What Java knows about an entry from the zip's list of contents.
pub struct Entry {
    pub header: u64,
    pub packed_size: u64,
    pub size: usize,
    pub method: i32,
    pub checksum: u32,
}

/// Returns the number of the file for `read`, or -1 if Java should read it itself.
pub fn open(path: &str) -> i32 {
    let Some(file) = MappedFile::open(path) else {
        return -1;
    };
    let mut open = OPEN.write().unwrap_or_else(|poisoned| poisoned.into_inner());
    let Some(files) = open.as_mut() else {
        return -1;
    };
    files.push(Arc::new(file));
    files.len() as i32 - 1
}

/// Lets go of all files for good; one that is being read stays until that is done.
pub fn close_all() {
    let files = OPEN.write().unwrap_or_else(|poisoned| poisoned.into_inner()).take();
    drop(files);
}

struct Unpacker {
    decompressor: Decompressor,
    room: Vec<u8>,
}

thread_local! {
    static UNPACKER: RefCell<Unpacker> = RefCell::new(Unpacker { decompressor: Decompressor::new(), room: Vec::new() });
}

/// Passes the content of an entry on. `None` if anything is not as expected; Java then reads it and reports what is wrong.
pub fn read<T>(file: i32, entry: &Entry, take: impl FnOnce(&[u8]) -> T) -> Option<T> {
    let file = OPEN.read().unwrap_or_else(|poisoned| poisoned.into_inner()).as_ref()?.get(usize::try_from(file).ok()?)?.clone();
    let packed = packed_content(file.content(), entry)?;
    if entry.method == STORED {
        return (packed.len() == entry.size && crc32fast::hash(packed) == entry.checksum).then(|| take(packed));
    }
    if entry.method != DEFLATED {
        return None;
    }
    UNPACKER.try_with(|cell| {
        let unpacker = &mut *cell.try_borrow_mut().ok()?;
        if unpacker.room.len() < entry.size {
            unpacker.room.try_reserve(entry.size - unpacker.room.len()).ok()?;
            unpacker.room.resize(entry.size, 0);
        }
        let content = &mut unpacker.room[..entry.size];
        let size = unpacker.decompressor.deflate_decompress(packed, content).ok()?;
        let result = (size == entry.size && crc32fast::hash(content) == entry.checksum).then(|| take(content));
        if unpacker.room.len() > KEPT_ROOM {
            unpacker.room = Vec::new();
        }
        result
    }).ok()?
}

fn packed_content<'a>(zip: &'a [u8], entry: &Entry) -> Option<&'a [u8]> {
    let start = usize::try_from(entry.header).ok()?;
    let header = zip.get(start..start.checked_add(LOCAL_HEADER_SIZE)?)?;
    if header[..4] != LOCAL_HEADER {
        return None;
    }
    let length = |at: usize| usize::from(u16::from_le_bytes([header[at], header[at + 1]]));
    let content = start + LOCAL_HEADER_SIZE + length(26) + length(28);
    zip.get(content..content.checked_add(usize::try_from(entry.packed_size).ok()?)?)
}
