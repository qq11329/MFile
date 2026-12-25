#!/bin/bash
set -e
cd "$(dirname "$0")"
NDK=${ANDROID_NDK:-/home/user/android-sdk/ndk/android-ndk-r27}
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
CXX="$BIN/aarch64-linux-android21-clang++"
OUT="../app/src/main/jniLibs/arm64-v8a"
mkdir -p "$OUT"

SRCS="unrar_jni.cpp"
for f in rar strlist strfn pathfn smallfn global file filefn filcreat archive arcread unicode \
         system crypt crc rawread encname resource match timefn rdwrfn consio options errhnd rarvm \
         secpassword rijndael getbits sha1 sha256 blake2s hash extinfo extract volume list find \
         unpack headers threadpool rs16 cmddata ui largepage filestr scantree dll qopen; do
    SRCS="$SRCS unrar/$f.cpp"
done

"$CXX" -O2 -std=c++11 -fPIC -shared -Iunrar -DRARDLL -DUNIX -D_FILE_OFFSET_BITS=64 -D_LARGEFILE_SOURCE -DRAR_SMP \
    -Wno-logical-op-parentheses -Wno-switch -Wno-dangling-else -Wno-unused-function \
    -static-libstdc++ -Wl,-z,max-page-size=16384 -o "$OUT/libunrar.so" $SRCS -pthread
"$BIN/llvm-strip" --strip-unneeded "$OUT/libunrar.so"
ls -la "$OUT/libunrar.so"