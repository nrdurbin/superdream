#!/bin/bash
# Build Sunseed with LLVM clang and run it headless in mGBA.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${1:-$ROOT/.local/verify}"
mkdir -p "$OUT"
python3 "$ROOT/android/tools/build_sunseed.py" -o "$OUT/Sunseed.gba"
"$ROOT/android/tools/prepare_native.sh" host
clang -O2 \
  -I"$ROOT/ios/Platform/Core" \
  -I"$ROOT/android/app/src/main/cpp" \
  -I"$ROOT/.local/mgba-0.10.5/include" \
  -I"$ROOT/.local/mgba-0.10.5/src" \
  -I"$ROOT/.local/mgba-host/include" \
  "$ROOT/android/tools/headless_sunseed.c" \
  "$ROOT/android/app/src/main/cpp/markers.c" \
  "$ROOT/.local/mgba-host/libmgba.a" \
  -L"$ROOT/.local/blip-host" -lblip_buf \
  -lm -lpthread -Wl,-rpath,"$ROOT/.local/blip-host" \
  -o "$OUT/headless_sunseed"
"$OUT/headless_sunseed" "$OUT/Sunseed.gba" "$OUT/sunseed.ppm"
python3 - "$OUT/sunseed.ppm" "$OUT/sunseed.png" <<'PY'
import sys
from pathlib import Path
ppm, png = Path(sys.argv[1]), Path(sys.argv[2])
data = ppm.read_bytes()
# Minimal PPM P6 reader so verification does not need Pillow.
header, _, rest = data.partition(b"\n255\n")
parts = header.split()
w, h = int(parts[1]), int(parts[2])
try:
    from PIL import Image
    Image.frombytes("RGB", (w, h), rest).resize((w * 3, h * 3), Image.NEAREST).save(png)
except Exception:
    png.write_bytes(ppm.read_bytes())
print(f"screenshot {png}")
PY
echo "verified Sunseed headless run"
