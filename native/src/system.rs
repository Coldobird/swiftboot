//! Details for the log: loaded DLLs and graphics drivers. Never returns a path.
use crate::windows::*;
use std::ptr::null_mut;

const DISPLAY_ADAPTERS: &str = r"SYSTEM\CurrentControlSet\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}";
const MAX_ADAPTERS: usize = 10;
const FIXED_INFO: usize = 40;
const FIXED_INFO_SIGNATURE: u32 = 0xfeef_04bd;

/// Name and version of every DLL in this process, one per line.
pub fn loaded_libraries() -> String {
    let mut modules = vec![null_mut(); 2048];
    let mut bytes = 0;
    let size = (modules.len() * size_of::<Handle>()) as u32;
    if unsafe { K32EnumProcessModules(GetCurrentProcess(), modules.as_mut_ptr(), size, &mut bytes) } == 0 {
        return String::new();
    }
    modules.truncate(bytes as usize / size_of::<Handle>());
    modules.into_iter().filter_map(describe).collect::<Vec<_>>().join("\n")
}

fn describe(module: Handle) -> Option<String> {
    unsafe {
        // another thread could unload it meanwhile
        let mut held = null_mut();
        if GetModuleHandleExW(GET_MODULE_HANDLE_EX_FLAG_FROM_ADDRESS, module.cast(), &mut held) == 0 {
            return None;
        }
        let mut path = [0u16; 1024];
        let length = GetModuleFileNameW(held, path.as_mut_ptr(), path.len() as u32) as usize;
        let path = String::from_utf16_lossy(&path[..length]);
        let name = path.rsplit(['\\', '/']).next().unwrap_or_default().to_string();
        let version = version(held);
        FreeLibrary(held);
        (!name.is_empty()).then(|| version.map_or(name.clone(), |version| format!("{name} {version}")))
    }
}

/// From the DLL's own resources, already in memory.
unsafe fn version(module: Handle) -> Option<String> {
    // resource 1 of type RT_VERSION
    let resource = FindResourceW(module, 1 as *const u16, 16 as *const u16);
    if resource.is_null() || (SizeofResource(module, resource) as usize) < FIXED_INFO + 16 {
        return None;
    }
    let content = LockResource(LoadResource(module, resource)).cast::<u8>();
    if content.is_null() {
        return None;
    }
    let read = |offset: usize| content.add(FIXED_INFO + offset).cast::<u32>().read_unaligned();
    let (high, low) = (read(8), read(12));
    (read(0) == FIXED_INFO_SIGNATURE).then(|| format!("{}.{}.{}.{}", high >> 16, high & 0xffff, low >> 16, low & 0xffff))
}

/// Name and driver version of every graphics card Windows has set up, one per line.
pub fn graphics_drivers() -> String {
    let mut drivers = Vec::new();
    for number in 0..MAX_ADAPTERS {
        let key = wide(&format!("{DISPLAY_ADAPTERS}\\{number:04}"));
        if let Some(name) = registry_text(&key, "DriverDesc") {
            drivers.push(format!("{name}, driver {}", registry_text(&key, "DriverVersion").unwrap_or("unknown".into())));
        }
    }
    drivers.join("\n")
}

fn registry_text(key: &[u16], value: &str) -> Option<String> {
    let mut text = [0u16; 256];
    let mut bytes = size_of_val(&text) as u32;
    let value = wide(value);
    let error = unsafe { RegGetValueW(HKEY_LOCAL_MACHINE, key.as_ptr(), value.as_ptr(), RRF_RT_REG_SZ, null_mut(), text.as_mut_ptr().cast(), &mut bytes) };
    if error != 0 {
        return None;
    }
    let length = text.iter().position(|&character| character == 0)?;
    Some(String::from_utf16_lossy(&text[..length]))
}
