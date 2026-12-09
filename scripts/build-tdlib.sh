#!/usr/bin/env bash
# Builds TDLib (Telegram's library) for Android arm64-v8a with the Java interface, from Telegram's source,
# using Telegram's own build scripts, then copies the result into the :telegram module.
#
#   scripts/build-tdlib.sh            build (about 10 minutes on an M-series Mac) and install into telegram/
#   scripts/build-tdlib.sh --install  only copy an existing build into telegram/
#
# Needs: Android SDK with ndk;$NDK, cmake;3.22.1 and platforms;android-34 (set ANDROID_HOME), a JDK, php, gperf.
set -euo pipefail

COMMIT=13dc0eb1222c037858df722cb0141ec436bb23b2   # TDLib 1.8.72, Dec 8, 2026
NDK=${NDK:-28.2.13676358}                         # 16 KB page aligned; runs natively on Apple Silicon
API=${API:-26}                                    # our minSdk
export CMAKE_BUILD_PARALLEL_LEVEL=${JOBS:-6}      # fully parallel builds have frozen a 48 GB Mac before

REPO=$(cd "$(dirname "$0")/.." && pwd)
WORK=${TDLIB_WORK:-$REPO/.tdlib-build}
SDK=${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK that has the NDK}
OUT=$WORK/td/example/android/tdlib

build() {
  if [ ! -d "$WORK/td/.git" ]; then
    mkdir -p "$WORK" && git -C "$WORK" init -q td
    git -C "$WORK/td" remote add origin https://github.com/tdlib/td.git
  fi
  git -C "$WORK/td" fetch -q --depth 1 origin "$COMMIT"
  git -C "$WORK/td" checkout -q "$COMMIT"
  cd "$WORK/td/example/android"
  git checkout -q -- build-openssl.sh
  sed -i.orig 's/^for ABI in arm64-v8a armeabi-v7a x86_64 x86 ; do/for ABI in arm64-v8a ; do/' build-openssl.sh
  [ -d third-party/openssl/arm64-v8a ] || ./build-openssl.sh "$SDK" "$NDK"
  ./build-tdlib.sh "$SDK" "$NDK" third-party/openssl c++_static Java "$API" arm64-v8a
}

install() {
  local libs=$REPO/telegram/src/main/jniLibs/arm64-v8a java=$REPO/telegram/src/main/java/org/drinkless/tdlib
  mkdir -p "$libs" "$java"
  cp "$OUT/libs/arm64-v8a/libtdjni.so" "$libs/"
  cp "$OUT/java/org/drinkless/tdlib/Client.java" "$OUT/java/org/drinkless/tdlib/TdApi.java" "$java/"
  echo "TDLib $COMMIT installed:"
  shasum -a 256 "$libs/libtdjni.so"
}

[ "${1:-}" = "--install" ] || build
install
