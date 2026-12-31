//! Native helpers for Swiftboot on 64-bit Windows.
mod closing;
mod files;
mod image;
mod lock;
mod system;
mod vm_lock;
mod windows;
mod zip;

use jni_sys::{jbyteArray, jclass, jint, jlong, jstring, JNIEnv};
use std::panic::catch_unwind;
use std::ptr::null_mut;

/// Returns 0, or the `Refusal` if nothing was changed.
#[no_mangle]
pub extern "system" fn Java_dev_swiftboot_early_NativeCode_speedUpVmLock(_env: *mut JNIEnv, _class: jclass) -> jint {
    match catch_unwind(vm_lock::install).unwrap_or(Err(vm_lock::Refusal::UnknownCode)) {
        Ok(()) => 0,
        Err(reason) => reason as jint,
    }
}

/// Returns how many functions were replaced.
#[no_mangle]
pub extern "system" fn Java_dev_swiftboot_early_NativeCode_speedUpFiles(_env: *mut JNIEnv, _class: jclass) -> jint {
    catch_unwind(files::install).unwrap_or(0)
}

/// Returns how many functions were replaced.
#[no_mangle]
pub extern "system" fn Java_dev_swiftboot_early_NativeCode_startBackgroundClosing(_env: *mut JNIEnv, _class: jclass) -> jint {
    catch_unwind(closing::install).unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_dev_swiftboot_early_NativeCode_stopBackgroundClosing(_env: *mut JNIEnv, _class: jclass) {
    let _ = catch_unwind(closing::finish);
}

/// Returns the zip's number for `readEntry`, or -1.
#[no_mangle]
pub unsafe extern "system" fn Java_dev_swiftboot_early_NativeCode_openZip(env: *mut JNIEnv, _class: jclass, path: jstring) -> jint {
    catch_unwind(|| {
        let length = (**env).GetStringLength.unwrap()(env, path);
        let mut text = vec![0u16; length as usize];
        (**env).GetStringRegion.unwrap()(env, path, 0, length, text.as_mut_ptr());
        String::from_utf16(&text).map_or(-1, |path| zip::open(&path))
    })
    .unwrap_or(-1)
}

/// Returns null if Java has to read the entry.
#[no_mangle]
pub unsafe extern "system" fn Java_dev_swiftboot_early_NativeCode_readEntry(
    env: *mut JNIEnv,
    _class: jclass,
    file: jint,
    header: jlong,
    packed_size: jlong,
    size: jint,
    method: jint,
    checksum: jint,
) -> jbyteArray {
    if header < 0 || packed_size < 0 || size < 0 {
        return null_mut();
    }
    let entry = zip::Entry { header: header as u64, packed_size: packed_size as u64, size: size as usize, method, checksum: checksum as u32 };
    catch_unwind(|| {
        zip::read(file, &entry, |content| {
            let array = (**env).NewByteArray.unwrap()(env, size);
            if !array.is_null() {
                (**env).SetByteArrayRegion.unwrap()(env, array, 0, size, content.as_ptr().cast());
            }
            array
        })
    })
    .ok()
    .flatten()
    .unwrap_or(null_mut())
}

#[no_mangle]
pub extern "system" fn Java_dev_swiftboot_early_NativeCode_closeZips(_env: *mut JNIEnv, _class: jclass) {
    let _ = catch_unwind(zip::close_all);
}

/// Name and version of every loaded DLL, one per line.
#[no_mangle]
pub unsafe extern "system" fn Java_dev_swiftboot_early_NativeCode_loadedLibraries(env: *mut JNIEnv, _class: jclass) -> jstring {
    java_text(env, system::loaded_libraries)
}

/// Name and driver version of every graphics card, one per line.
#[no_mangle]
pub unsafe extern "system" fn Java_dev_swiftboot_early_NativeCode_graphicsDrivers(env: *mut JNIEnv, _class: jclass) -> jstring {
    java_text(env, system::graphics_drivers)
}

unsafe fn java_text(env: *mut JNIEnv, create: fn() -> String) -> jstring {
    let text: Vec<u16> = catch_unwind(create).unwrap_or_default().encode_utf16().collect();
    (**env).NewString.unwrap()(env, text.as_ptr(), text.len() as jint)
}
