#!/usr/bin/env bash
# Rebuild the prebuilt HiGHS 1.12.0 static libraries used by app/src/main/cpp.
# Usage: HIGHS_SRC=/path/to/HiGHS-1.12.0 ./scripts/build-highs-android.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HIGHS_SRC="${HIGHS_SRC:-$ROOT/../hepai/.deps/src/HiGHS-1.12.0}"
ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
NDK="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/30.0.16248370}"
CMAKE="$ANDROID_HOME/cmake/3.31.6/bin/cmake"
NINJA="$ANDROID_HOME/cmake/3.31.6/bin/ninja"
TOOLCHAIN="$NDK/build/cmake/android.toolchain.cmake"
STRIP="$NDK/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-strip"
DEST="$ROOT/app/src/main/cpp/third_party/highs"

if [[ ! -f "$HIGHS_SRC/highs/Highs.h" ]]; then
  echo "找不到 HiGHS 1.12.0 源码：$HIGHS_SRC" >&2
  echo "请先取得 https://codeload.github.com/ERGO-Code/HiGHS/tar.gz/refs/tags/v1.12.0 并解压，再通过 HIGHS_SRC 指定。" >&2
  exit 1
fi
for tool in "$CMAKE" "$NINJA" "$STRIP"; do
  if [[ ! -x "$tool" ]]; then
    echo "缺少工具：$tool" >&2
    exit 1
  fi
done
if [[ ! -f "$TOOLCHAIN" ]]; then
  echo "缺少 NDK CMake toolchain 文件：$TOOLCHAIN" >&2
  exit 1
fi

WORK="$(mktemp -d "${TMPDIR:-/tmp}/highs-android.XXXXXX")"
trap 'rm -rf "$WORK"' EXIT

mkdir -p "$DEST/include" "$DEST/generated" "$DEST/lib"
# Keep the source header hierarchy; generated headers are copied per ABI below.
(cd "$HIGHS_SRC" && find highs -type f \( -name '*.h' -o -name '*.hpp' \) -print0) |
  while IFS= read -r -d '' file; do
    relative="${file#highs/}"
    mkdir -p "$DEST/include/$(dirname "$relative")"
    cp "$HIGHS_SRC/$file" "$DEST/include/$relative"
  done
cp "$HIGHS_SRC/LICENSE.txt" "$DEST/LICENSE.txt"

for ABI in arm64-v8a armeabi-v7a x86_64; do
  BUILD="$WORK/$ABI"
  mkdir -p "$BUILD"
  "$CMAKE" -S "$HIGHS_SRC" -B "$BUILD" -G Ninja \
    -DCMAKE_MAKE_PROGRAM="$NINJA" \
    -DCMAKE_TOOLCHAIN_FILE="$TOOLCHAIN" \
    -DANDROID_ABI="$ABI" \
    -DANDROID_PLATFORM=android-28 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release \
    -DFAST_BUILD=ON \
    -DBUILD_CXX=ON \
    -DBUILD_CXX_EXE=OFF \
    -DBUILD_EXAMPLES=OFF \
    -DBUILD_EXTRA_UNIT_TESTS=OFF \
    -DBUILD_SHARED_LIBS=OFF \
    -DZLIB=ON \
    > "$WORK/configure-$ABI.log" 2>&1
  "$CMAKE" --build "$BUILD" --parallel 6 > "$WORK/build-$ABI.log" 2>&1
  mkdir -p "$DEST/generated/$ABI" "$DEST/lib/$ABI"
  cp "$BUILD/HConfig.h" "$DEST/generated/$ABI/HConfig.h"
  cp "$BUILD/highs_export.h" "$DEST/generated/$ABI/highs_export.h"
  cp "$BUILD/lib/libhighs.a" "$DEST/lib/$ABI/libhighs.a"
  "$STRIP" --strip-debug "$DEST/lib/$ABI/libhighs.a"
  echo "built ${ABI}: $(du -h "$DEST/lib/$ABI/libhighs.a" | cut -f1)"
done
