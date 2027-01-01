#!/bin/bash
# Fetch mGBA, keep blip_buf as a replaceable shared library, and build native deps.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
ABI="${1:-arm64-v8a}"
API="${ANDROID_PLATFORM:-26}"
LOCAL="$ROOT/.local"
SRC="$("$ROOT/android/tools/fetch_mgba.sh" "$LOCAL")"
PATCH="$ROOT/android/patches/mgba-0.10.5-shared-blip.patch"

if [[ ! -f "$SRC/.lantern-shared-blip" ]]; then
  patch -d "$SRC" -p1 < "$PATCH"
  touch "$SRC/.lantern-shared-blip"
fi

if [[ "$ABI" == "host" ]]; then
  BUILD="$LOCAL/mgba-host"
  BLIP_DIR="$LOCAL/blip-host"
  cmake -S "$SRC" -B "$BUILD" -G Ninja \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
    -DCMAKE_C_COMPILER="${CC:-clang}" \
    -DCMAKE_CXX_COMPILER="${CXX:-g++}" \
    -DLIBMGBA_ONLY=ON \
    -DM_CORE_GB=OFF \
    -DLANTERN_SHARED_BLIP=ON \
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON
  cmake --build "$BUILD" --target mgba -j"$(nproc)"
  mkdir -p "$BLIP_DIR"
  clang -O2 -fPIC -shared -Wl,-soname,libblip_buf.so -I"$SRC/include" -I"$SRC/src" -I"$BUILD/include" \
    "$SRC/src/third-party/blip_buf/blip_buf.c" -o "$BLIP_DIR/libblip_buf.so"
  echo "host mgba=$BUILD/libmgba.a blip=$BLIP_DIR/libblip_buf.so"
  exit 0
fi

: "${ANDROID_NDK_HOME:=${ANDROID_NDK_ROOT:-}}"
if [[ -z "${ANDROID_NDK_HOME}" ]]; then
  if [[ -n "${ANDROID_HOME:-}" && -d "$ANDROID_HOME/ndk" ]]; then
    ANDROID_NDK_HOME="$(ls -d "$ANDROID_HOME"/ndk/* | sort | tail -1)"
  elif [[ -d "$HOME/android-sdk/ndk" ]]; then
    ANDROID_NDK_HOME="$(ls -d "$HOME/android-sdk"/ndk/* | sort | tail -1)"
  fi
fi
if [[ -z "${ANDROID_NDK_HOME}" || ! -f "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" ]]; then
  echo "Set ANDROID_NDK_HOME to an installed Android NDK." >&2
  exit 1
fi

BUILD="$LOCAL/mgba-$ABI"
BLIP_DIR="$LOCAL/blip-$ABI"
JNI="$ROOT/android/app/src/main/jniLibs/$ABI"
cmake -S "$SRC" -B "$BUILD" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" \
  -DANDROID_PLATFORM="android-$API" \
  -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
  -DLIBMGBA_ONLY=ON \
  -DM_CORE_GB=OFF \
  -DLANTERN_SHARED_BLIP=ON \
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON
cmake --build "$BUILD" --target mgba -j"$(nproc)"

mkdir -p "$BLIP_DIR" "$JNI"
CLANG="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android${API}-clang"
if [[ "$ABI" != "arm64-v8a" ]]; then
  echo "This milestone builds arm64-v8a only." >&2
  exit 1
fi
"$CLANG" -O2 -fPIC -shared -Wl,-soname,libblip_buf.so \
  -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384 \
  -I"$SRC/include" -I"$SRC/src" -I"$BUILD/include" \
  "$SRC/src/third-party/blip_buf/blip_buf.c" -o "$BLIP_DIR/libblip_buf.so"
cp -f "$BLIP_DIR/libblip_buf.so" "$JNI/libblip_buf.so"
echo "android abi=$ABI mgba=$BUILD/libmgba.a blip=$JNI/libblip_buf.so"
