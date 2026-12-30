//! Gives the DLL the name and version that Windows shows in its properties.
use std::fs;
use winresource::{VersionInfo, WindowsResource};

const MOD_PROPERTIES: &str = "../gradle.properties";
const VFT_DLL: u64 = 2;

fn main() {
    println!("cargo:rerun-if-changed={MOD_PROPERTIES}");
    let properties = fs::read_to_string(MOD_PROPERTIES).expect("can't read gradle.properties");
    let version = properties.lines().find_map(|line| line.strip_prefix("mod_version=")).expect("gradle.properties has no mod_version");
    // Windows wants four numbers of 16 bits, the last one stays 0
    let packed = version.split('.').fold(0, |packed, part| packed << 16 | part.parse::<u64>().expect("mod_version isn't numeric")) << 16;

    WindowsResource::new()
        .set_version_info(VersionInfo::FILETYPE, VFT_DLL)
        .set_version_info(VersionInfo::FILEVERSION, packed)
        .set_version_info(VersionInfo::PRODUCTVERSION, packed)
        .set("FileVersion", version)
        .set("ProductVersion", version)
        .set("ProductName", "Swiftboot")
        .set("FileDescription", "Swiftboot native code for Windows")
        .set("LegalCopyright", "Coldobird, LGPL-3.0")
        .compile()
        .expect("can't add the version to the DLL");
}
