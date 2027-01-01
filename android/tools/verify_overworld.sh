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
talk = out / "overworld_talk.png"
if Image and talk.exists():
    frame = Image.open(talk).convert("RGB").resize((240, 160), Image.NEAREST)
    # Zoom crop for a 1080x1800 game area: height scale 11, visible width ~98 px, centered on the keeper.
    scale = 11
    visible = min(240, 1080 // scale)
    cam = max(0, min(240 - visible, 55 - visible // 2))
    crop = frame.crop((cam, 0, cam + visible, 160)).resize((visible * scale, 160 * scale), Image.NEAREST)
    canvas = Image.new("RGB", (1080, 1800), (16, 24, 20))
    canvas.paste(crop, ((1080 - crop.width) // 2, (1800 - crop.height) // 2))
    from PIL import ImageDraw, ImageFont
    draw = ImageDraw.Draw(canvas)
    draw.rounded_rectangle((24, 1540, 1056, 1776), radius=18, fill=(27, 36, 32))
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 42)
    except Exception:
        font = ImageFont.load_default()
    draw.text((56, 1570), "KEEPER", fill=(246, 241, 222), font=font)
    draw.text((56, 1640), "THE PATH IS LIT.", fill=(246, 241, 222), font=font)
    canvas.save(out / "overworld_talk_overlay.png")
    print(f"screenshot {out / 'overworld_talk_overlay.png'}")
PY
echo "verified Lantern & Loom overworld"
