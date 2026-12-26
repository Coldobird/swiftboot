//! A program library that is already loaded: its code, and the functions it takes from other libraries.
use crate::windows::{wide, GetModuleHandleW, VirtualProtect, PAGE_READWRITE};
use std::ffi::CStr;
use std::sync::atomic::{AtomicUsize, Ordering::SeqCst};

pub struct Image {
    base: *const u8,
}

impl Image {
    pub fn loaded(name: &str) -> Option<Image> {
        let name = wide(name);
        let base = unsafe { GetModuleHandleW(name.as_ptr()) };
        (!base.is_null()).then_some(Image { base })
    }

    unsafe fn read<T: Copy>(&self, offset: usize) -> T {
        self.base.add(offset).cast::<T>().read_unaligned()
    }

    fn headers(&self) -> usize {
        unsafe { self.read::<u32>(0x3c) as usize }
    }

    pub fn code(&self) -> &[u8] {
        unsafe {
            let headers = self.headers();
            let count = self.read::<u16>(headers + 6) as usize;
            let first = headers + 24 + self.read::<u16>(headers + 20) as usize;
            for section in (0..count).map(|i| first + i * 40) {
                if self.read::<[u8; 8]>(section) == *b".text\0\0\0" {
                    let size = self.read::<u32>(section + 8) as usize;
                    let start = self.read::<u32>(section + 12) as usize;
                    return std::slice::from_raw_parts(self.base.add(start), size);
                }
            }
            &[]
        }
    }

    /// Where this library keeps the address of a function it imports by name.
    pub fn import(&self, function: &CStr) -> Option<Import> {
        unsafe {
            let mut library = self.read::<u32>(self.headers() + 24 + 112 + 8) as usize;
            if library == 0 {
                return None;
            }
            while self.read::<u32>(library + 12) != 0 {
                let names = self.read::<u32>(library) as usize;
                let slots = self.read::<u32>(library + 16) as usize;
                for entry in (0..).step_by(8) {
                    let name = if names == 0 { 0 } else { self.read::<u64>(names + entry) };
                    if name == 0 {
                        break;
                    }
                    let by_number = name >> 63 != 0;
                    if !by_number && CStr::from_ptr(self.base.add(name as usize + 2).cast()) == function {
                        return Some(Import(self.base.add(slots + entry).cast()));
                    }
                }
                library += 20;
            }
            None
        }
    }
}

#[derive(Clone, Copy)]
pub struct Import(*const AtomicUsize);

impl Import {
    pub fn place(&self) -> usize {
        self.0 as usize
    }

    pub fn get(&self) -> usize {
        unsafe { (*self.0).load(SeqCst) }
    }

    /// Lets the library call another function instead.
    pub fn replace(&self, function: usize) -> bool {
        unsafe {
            let mut previous = 0;
            if VirtualProtect(self.0.cast(), size_of::<usize>(), PAGE_READWRITE, &mut previous) == 0 {
                return false;
            }
            (*self.0).store(function, SeqCst);
            VirtualProtect(self.0.cast(), size_of::<usize>(), previous, &mut previous);
            true
        }
    }
}
