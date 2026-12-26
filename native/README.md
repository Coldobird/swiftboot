# Native code

The part of Swiftboot written in Rust, for 64-bit Windows on Intel and AMD processors. Every other system runs the Java code only.

    cargo build --release

Run it before `./gradlew build`, which puts the DLL in the jars. Without the DLL, Swiftboot still works but starts slower on Windows.
