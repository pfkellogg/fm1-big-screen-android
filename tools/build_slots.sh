#!/bin/sh
# Builds the Slot Editor's core for Android (arm64 and 32-bit ARM) into the app. Needs the NDK (NDK=...).
set -e
cd "$(dirname "$0")/../slots-jni"
NDK=${NDK:-$HOME/claude-apps/android-ndk/android-ndk-r27c}
B=$(ls -d "$NDK"/toolchains/llvm/prebuilt/*/bin | head -1)
cargo test --release -- --test-threads=1 2>&1 | grep "test result"
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=$B/aarch64-linux-android25-clang cargo build --release --lib --target aarch64-linux-android
CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER=$B/armv7a-linux-androideabi25-clang cargo build --release --lib --target armv7-linux-androideabi
cp target/aarch64-linux-android/release/libslots.so ../app/src/main/jniLibs/arm64-v8a/
cp target/armv7-linux-androideabi/release/libslots.so ../app/src/main/jniLibs/armeabi-v7a/
