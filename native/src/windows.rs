//! The few Windows functions this library calls.
use std::ffi::{c_char, c_void};
use std::sync::LazyLock;

pub type Handle = *mut c_void;
pub const INFINITE: u32 = u32::MAX;
pub const WAIT_OBJECT_0: u32 = 0;
pub const PAGE_READWRITE: u32 = 4;
pub const ERROR_FILE_NOT_FOUND: u32 = 2;
pub const ERROR_PATH_NOT_FOUND: u32 = 3;
pub const FILE_ATTRIBUTE_DIRECTORY: u32 = 0x10;
pub const FILE_ATTRIBUTE_REPARSE_POINT: u32 = 0x400;
pub const FILE_ATTRIBUTE_OFFLINE: u32 = 0x1000;
pub const FILE_ATTRIBUTE_RECALL_ON_DATA_ACCESS: u32 = 0x40_0000;
pub const PAGE_READONLY: u32 = 2;
pub const FILE_MAP_READ: u32 = 4;
pub const DRIVE_FIXED: u32 = 3;
pub const FILE_TYPE_DISK: u32 = 1;
pub const FILE_WRITE_DATA: u32 = 2;
pub const FILE_APPEND_DATA: u32 = 4;
pub const FILE_NAME_INFO: i32 = 2;
pub const FILE_ACCESS_INFORMATION: i32 = 8;
pub const FILE_STAT_BASIC_BY_NAME: i32 = 3;
pub const HKEY_LOCAL_MACHINE: Handle = 0xffff_ffff_8000_0002_usize as Handle;
pub const RRF_RT_REG_SZ: u32 = 2;
const GET_MODULE_HANDLE_EX_FLAG_PIN: u32 = 1;
pub const GET_MODULE_HANDLE_EX_FLAG_FROM_ADDRESS: u32 = 4;

/// Replaced functions and worker threads outlive the class loader that loaded this DLL.
pub static PINNED: LazyLock<bool> = LazyLock::new(|| unsafe {
    let mut module = std::ptr::null_mut();
    let flags = GET_MODULE_HANDLE_EX_FLAG_PIN | GET_MODULE_HANDLE_EX_FLAG_FROM_ADDRESS;
    GetModuleHandleExW(flags, std::ptr::addr_of!(PINNED).cast(), &mut module) != 0
});

/// `FILE_STAT_BASIC_INFORMATION`
#[repr(C)]
pub struct FileStat {
    pub id: i64,
    pub created: i64,
    pub accessed: i64,
    pub written: i64,
    pub changed: i64,
    pub allocated: i64,
    pub size: i64,
    pub attributes: u32,
    pub reparse_tag: u32,
    pub links: u32,
    pub device_type: u32,
    pub device_characteristics: u32,
    pub reserved: u32,
    pub volume: i64,
    pub long_id: [u8; 16],
}

pub type GetFileInformationByName = unsafe extern "system" fn(*const u16, i32, *mut FileStat, u32) -> i32;

#[link(name = "kernel32")]
extern "system" {
    pub fn CloseHandle(handle: Handle) -> i32;
    pub fn CopyFileExW(from: *const u16, to: *const u16, progress: Handle, data: Handle, cancel: Handle, flags: u32) -> i32;
    pub fn CreateFileW(path: *const u16, access: u32, share: u32, security: Handle, disposition: u32, flags: u32, template: Handle) -> Handle;
    pub fn CreateHardLinkW(link: *const u16, file: *const u16, security: Handle) -> i32;
    pub fn CreateProcessW(
        application: *const u16,
        command: *mut u16,
        security: Handle,
        thread: Handle,
        inherit: i32,
        flags: u32,
        environment: Handle,
        folder: *const u16,
        start: Handle,
        result: Handle,
    ) -> i32;
    pub fn DeleteFileW(path: *const u16) -> i32;
    pub fn FindFirstFileW(path: *const u16, found: Handle) -> Handle;
    pub fn FindResourceW(module: Handle, name: *const u16, kind: *const u16) -> Handle;
    pub fn FreeLibrary(module: Handle) -> i32;
    pub fn GetCurrentProcess() -> Handle;
    pub fn GetFileAttributesW(path: *const u16) -> u32;
    pub fn GetFileInformationByHandleEx(file: Handle, kind: i32, result: *mut c_void, size: u32) -> i32;
    pub fn GetFileType(file: Handle) -> u32;
    pub fn MoveFileExW(from: *const u16, to: *const u16, flags: u32) -> i32;
    pub fn RemoveDirectoryW(path: *const u16) -> i32;
    pub fn SetFileAttributesW(path: *const u16, attributes: u32) -> i32;
    pub fn CreateFileMappingW(file: Handle, security: Handle, protection: u32, size_high: u32, size_low: u32, name: *const u16) -> Handle;
    pub fn GetDriveTypeW(root: *const u16) -> u32;
    pub fn GetLastError() -> u32;
    pub fn SetLastError(error: u32);
    pub fn GetModuleFileNameW(module: Handle, name: *mut u16, size: u32) -> u32;
    pub fn GetModuleHandleW(name: *const u16) -> *const u8;
    pub fn GetModuleHandleExW(flags: u32, name: *const u16, module: *mut Handle) -> i32;
    pub fn GetProcAddress(library: Handle, name: *const c_char) -> *const c_void;
    pub fn K32EnumProcessModules(process: Handle, modules: *mut Handle, size: u32, needed: *mut u32) -> i32;
    pub fn LoadLibraryExW(name: *const u16, reserved: Handle, flags: u32) -> Handle;
    pub fn LoadResource(module: Handle, resource: Handle) -> Handle;
    pub fn LockResource(content: Handle) -> *mut c_void;
    pub fn MapViewOfFile(mapping: Handle, access: u32, offset_high: u32, offset_low: u32, size: usize) -> *mut c_void;
    pub fn SizeofResource(module: Handle, resource: Handle) -> u32;
    pub fn UnmapViewOfFile(start: *const c_void) -> i32;
    pub fn VirtualProtect(address: *const c_void, size: usize, protection: u32, previous: *mut u32) -> i32;
}

#[link(name = "advapi32")]
extern "system" {
    pub fn RegGetValueW(key: Handle, path: *const u16, value: *const u16, flags: u32, kind: *mut u32, content: *mut c_void, size: *mut u32) -> i32;
}

#[link(name = "ntdll")]
extern "system" {
    pub fn NtQueryInformationFile(file: Handle, status: *mut c_void, result: *mut c_void, size: u32, kind: i32) -> i32;
}

extern "C" {
    pub fn _wrename(from: *const u16, to: *const u16) -> i32;
}

#[link(name = "synchronization")]
extern "system" {
    pub fn WaitOnAddress(address: *const c_void, compare: *const c_void, size: usize, milliseconds: u32) -> i32;
    pub fn WakeByAddressSingle(address: *const c_void);
}

/// Null-terminated UTF-16
pub fn wide(text: &str) -> Vec<u16> {
    text.encode_utf16().chain([0]).collect()
}
