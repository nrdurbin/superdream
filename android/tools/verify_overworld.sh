#!/bin/bash
# Build the original Lantern & Loom cartridge and capture headless overworld frames.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${1:-$ROOT/.local/verify}"
mkdir -p "$OUT"
python3 "$ROOT/game/cartridge/build.py" -o "$OUT/LanternLoom.gba" --map "$OUT/overworld_map.txt"
"$ROOT/android/tools/prepare_native.sh" host
clang -O2 \
  -I"$ROOT/ios/Platform/Core" \
  -I"$ROOT/android/app/src/main/cpp" \
  -I"$ROOT/.local/mgba-0.10.5/include" \
  -I"$ROOT/.local/mgba-0.10.5/src" \
  -I"$ROOT/.local/mgba-host/include" \
  "$ROOT/android/tools/headless_overworld.c" \
  "$ROOT/android/app/src/main/cpp/markers.c" \
  "$ROOT/.local/mgba-host/libmgba.a" \
  -L"$ROOT/.local/blip-host" -lblip_buf \
  -lm -lpthread -Wl,-rpath,"$ROOT/.local/blip-host" \
  -o "$OUT/headless_overworld"
"$OUT/headless_overworld" "$OUT/LanternLoom.gba" "$OUT/overworld"
python3 - "$OUT" <<'PY'
import sys
from pathlib import Path
out = Path(sys.argv[1])
try:
    from PIL import Image
except Exception:
    Image = None
for name in ("idle", "walk", "talk"):
    ppm = out / f"overworld_{name}.ppm"
    png = out / f"overworld_{name}.png"
    data = ppm.read_bytes()
    header, _, rest = data.partition(b"\n255\n")
    parts = header.split()
    w, h = int(parts[1]), int(parts[2])
    if Image:
        Image.frombytes("RGB", (w, h), rest).resize((w * 3, h * 3), Image.NEAREST).save(png)
    else:
        png.write_bytes(data)
    print(f"screenshot {png}")
PY
echo "verified Lantern & Loom overworld"
