#!/bin/bash
# Demonstrate that the host core can be relinked against a rebuilt blip_buf.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SRC="$ROOT/.local/mgba-0.10.5"
BUILD="$ROOT/.local/mgba-host"
OUT="$ROOT/.local/relink"
mkdir -p "$OUT"
test -f "$BUILD/libmgba.a"
clang -O2 -fPIC -shared -Wl,-soname,libblip_buf.so -I"$SRC/include" -I"$SRC/src" -I"$BUILD/include" \
  "$SRC/src/third-party/blip_buf/blip_buf.c" -o "$OUT/libblip_buf.so"
echo "rebuilt $OUT/libblip_buf.so"
