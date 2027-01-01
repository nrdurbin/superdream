#!/usr/bin/env python3
"""Build the original Lantern & Loom cartridge with host LLVM clang."""
from __future__ import annotations

import argparse
import struct
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent


def bgr555(r: int, g: int, b: int) -> int:
    return (r >> 3) | ((g >> 3) << 5) | ((b >> 3) << 10)


def build_background():
    pixels = [0] * (240 * 160)
    solid = [0] * (15 * 10)
    # Night village edge on the left, lantern path on the right.
    for y in range(160):
        for x in range(240):
            if x < 112:
                shade = 18 + ((x * 3 + y * 5) & 7)
                pixels[y * 240 + x] = bgr555(18, 42 + shade, 36)
            else:
                shade = 28 + ((x + y) & 7)
                pixels[y * 240 + x] = bgr555(92 + shade, 68 + shade // 2, 38)

    def rect(x, y, w, h, color, block=False):
        for j in range(h):
            for i in range(w):
                xx, yy = x + i, y + j
                if 0 <= xx < 240 and 0 <= yy < 160:
                    pixels[yy * 240 + xx] = color
                    if block:
                        solid[(yy >> 4) * 15 + (xx >> 4)] = 1

    # Cottage and lantern post.
    rect(16, 28, 56, 40, bgr555(62, 38, 34), True)
    rect(22, 18, 44, 14, bgr555(88, 42, 36), True)
    rect(38, 46, 12, 22, bgr555(36, 24, 22), True)
    rect(24, 40, 10, 10, bgr555(232, 176, 72))
    rect(78, 52, 6, 36, bgr555(48, 36, 28), True)
    rect(72, 40, 18, 14, bgr555(240, 196, 84))
    rect(76, 44, 10, 8, bgr555(255, 228, 140))
    # Path stones and trees.
    for x, y in ((128, 72), (152, 88), (176, 70), (200, 96), (148, 118)):
        rect(x, y, 10, 6, bgr555(120, 96, 64))
    for x, y in ((124, 20), (196, 18), (214, 48)):
        rect(x, y, 18, 28, bgr555(22, 58, 40), True)
        rect(x + 6, y + 24, 6, 16, bgr555(54, 36, 28), True)
    # Soft lantern pools, kept away from reserved marker hues.
    for cx, cy, rad in ((82, 58, 22), (60, 78, 16)):
        for y in range(cy - rad, cy + rad):
            for x in range(cx - rad, cx + rad):
                if 0 <= x < 240 and 0 <= y < 160 and (x - cx) ** 2 + (y - cy) ** 2 < rad * rad:
                    old = pixels[y * 240 + x]
                    r = ((old & 31) << 3) + 18
                    g = (((old >> 5) & 31) << 3) + 12
                    b = (((old >> 10) & 31) << 3) + 4
                    pixels[y * 240 + x] = bgr555(min(r, 220), min(g, 200), min(b, 120))
    return pixels, solid


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [0] * (w * h)

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y * self.w + x] = c

    def rect(self, x, y, w, h, c):
        for j in range(h):
            for i in range(w):
                self.set(x + i, y + j, c)


def pack_sprite(tiles: bytearray, canvas: Canvas):
    # Linear row-major pixels. The game blits these straight into the Mode 3 buffer.
    tiles.extend(canvas.px)


def build_sprites():
    palette = [0] * 256
    # Reserved marker colors. Art must not reuse these exact entries.
    palette[1] = 0x03FF  # player marker, yellow
    palette[2] = 0x001F  # NPC marker, red
    palette[3] = 0x03E0  # wisp marker, green
    palette[4] = bgr555(36, 28, 48)
    palette[5] = bgr555(72, 92, 120)
    palette[6] = bgr555(196, 168, 120)
    palette[7] = bgr555(232, 196, 96)
    palette[8] = bgr555(48, 36, 40)
    palette[9] = bgr555(120, 72, 64)
    palette[10] = bgr555(220, 180, 140)
    palette[11] = bgr555(255, 220, 120)
    palette[12] = bgr555(180, 240, 220)
    palette[13] = bgr555(80, 200, 190)
    palette[14] = bgr555(20, 24, 28)

    tiles = bytearray()

    player = Canvas(16, 16)
    player.rect(5, 2, 6, 4, 6)
    player.rect(4, 6, 8, 7, 5)
    player.rect(6, 8, 4, 3, 7)
    player.rect(5, 13, 2, 3, 4)
    player.rect(9, 13, 2, 3, 4)
    pack_sprite(tiles, player)
    while len(tiles) < 8 * 32:
        tiles.append(0)

    npc = Canvas(16, 16)
    npc.rect(5, 1, 6, 4, 10)
    npc.rect(4, 5, 8, 8, 9)
    npc.rect(11, 3, 2, 10, 8)
    npc.rect(10, 2, 4, 3, 11)
    npc.rect(5, 13, 2, 3, 8)
    npc.rect(9, 13, 2, 3, 8)
    pack_sprite(tiles, npc)
    while len(tiles) < 16 * 32:
        tiles.append(0)

    for phase in (0, 1):
        wisp = Canvas(16, 16)
        wisp.rect(5, 4 + phase, 6, 6, 12)
        wisp.rect(6, 5 + phase, 4, 4, 11)
        wisp.rect(3, 8 + phase, 3, 2, 13)
        wisp.rect(10, 7 + phase, 3, 2, 13)
        pack_sprite(tiles, wisp)
        while len(tiles) < (24 + phase * 8) * 32:
            tiles.append(0)

    while len(tiles) < 32 * 32:
        tiles.append(0)

    for mark, color in ((0, 1), (1, 2), (2, 3)):
        cross = Canvas(8, 8)
        for i in range(5):
            cross.set(2 + i, 3, color)
            cross.set(4, 1 + i, color)
        tiles.extend(cross.px)
        while len(tiles) < (34 + mark * 2) * 32:
            tiles.append(0)

    if len(tiles) > 16384:
        raise SystemExit("OBJ tiles overflow")
    tiles.extend(b"\0" * (16384 - len(tiles)))
    return palette, bytes(tiles)


def c_array(name, values, width, fmt):
    lines = [f"const {fmt} {name}[{len(values)}] = {{"]
    row = []
    for i, value in enumerate(values):
        row.append(str(value))
        if len(row) == width:
            lines.append("  " + ", ".join(row) + ",")
            row = []
    if row:
        lines.append("  " + ", ".join(row) + ",")
    lines.append("};")
    return "\n".join(lines)


def write_assets(path: Path):
    pixels, solid = build_background()
    palette, tiles = build_sprites()
    text = "\n".join([
        '#include <stdint.h>',
        c_array("bg_pixels", pixels, 12, "uint16_t"),
        c_array("obj_palette", palette, 12, "uint16_t"),
        c_array("obj_tiles", tiles, 16, "uint8_t"),
        c_array("solid_map", solid, 15, "uint8_t"),
        "",
    ])
    path.write_text(text)
    return solid


def checksum(rom: bytearray):
    rom[0xBD] = (-(0x19 + sum(rom[0xA0:0xBD]))) & 0xFF


def build(output: Path, map_out: Path | None):
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        assets = tmp / "assets_gen.c"
        solid = write_assets(assets)
        objs = []
        for src, extra in (
            (HERE / "start.s", []),
            (HERE / "game.c", ["-O2", "-marm"]),
            (assets, ["-O2", "-marm"]),
        ):
            obj = tmp / (src.stem + ".o")
            subprocess.run([
                "clang", "--target=armv4t-none-eabi", "-mcpu=arm7tdmi",
                "-ffreestanding", "-fno-builtin", "-fno-unwind-tables",
                "-fno-asynchronous-unwind-tables", "-c", str(src), "-o", str(obj), *extra,
            ], check=True)
            objs.append(str(obj))
        elf = tmp / "game.elf"
        subprocess.run(["ld.lld", "-T", str(HERE / "gba.ld"), "-o", str(elf), *objs], check=True)
        raw = tmp / "game.bin"
        subprocess.run(["llvm-objcopy", "-O", "binary", str(elf), str(raw)], check=True)
        rom = bytearray(raw.read_bytes())
        if len(rom) < 192:
            raise SystemExit("ROM shorter than the cartridge header")
        checksum(rom)
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_bytes(rom)
        if map_out:
            rows = []
            for y in range(10):
                rows.append("".join("#" if solid[y * 15 + x] else ("v" if x < 7 else "p") for x in range(15)))
            map_out.write_text("\n".join(rows) + "\n")
        print(f"{output} {len(rom)} bytes")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("-o", "--output", type=Path, default=ROOT / "android/app/src/main/assets/LanternLoom.gba")
    parser.add_argument("--map", type=Path, default=ROOT / "android/app/src/main/assets/overworld_map.txt")
    args = parser.parse_args()
    build(args.output, args.map)


if __name__ == "__main__":
    main()
