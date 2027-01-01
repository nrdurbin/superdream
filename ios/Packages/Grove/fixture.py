"""Assemble our homebrew cartridge and an external palette into a fresh directory."""
import argparse
import hashlib
import json
from math import isqrt
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile


def color(rgb):
    """RGB hex to GBA BGR555. Only the two crosses may saturate red."""
    return min(30, rgb >> 19) | (rgb >> 6 & 0x3e0) | (rgb << 7 & 0x7c00)


class Canvas:
    def __init__(self, width, height):
        self.w, self.h = width, height
        self.rows = [[None] * width for _ in range(height)]

    def dot(self, x, y, ink):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.rows[y][x] = ink

    def oval(self, x, y, w, h, ink):
        # Fill inclusive scanlines of the ellipse with radii w and h.
        for j in range(max(-h, -y), min(h+1, self.h-y)):
            radius = isqrt((h*h-j*j)*w*w) // h
            left, right = max(0, x-radius), min(self.w, x+radius+1)
            if right > left:
                self.rows[y+j][left:right] = [ink] * (right-left)

    def line(self, x, y, dx, dy, ink):
        n = max(abs(dx), abs(dy), 1)
        for i in range(n+1):
            self.dot(x + (dx*i+n//2)//n, y + (dy*i+n//2)//n, ink)

    def stamp(self, x, y, pattern, palette, flip=1):
        for j, row in enumerate(pattern.split()):
            for i, key in enumerate(row):
                if key != '.':
                    self.dot(x+i*flip, y+j, palette[int(key, 16)])

    def outline(self, ink):
        for y, row in enumerate(self.rows):
            for x, pixel in enumerate(row):
                if pixel is None or pixel == ink:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if (0 <= x+dx < self.w and 0 <= y+dy < self.h and
                            self.rows[y+dy][x+dx] is None):
                        self.dot(x+dx, y+dy, ink)


def bee(wing):
    b = Canvas(32, 32)
    # Two pairs of blue-veined wings behind a striped velvet body.
    glass = (0, 0x588bb2, 0x8ad5e5, 0xc6f7f1, 0xfffef7)
    for side in (-1, 1):
        x = 16 + 6*side
        b.stamp(x, 12+wing, """
           ..23332
           .2344443
           23333332
           12233221
           ..11111
        """, glass, side)
        if wing == 0:
            b.stamp(x, 5, """
               ....2332
               ...344443
               ..3444443
               .34444332
               23443332
               2333322
               133221
               .111
            """, glass, side)
        elif wing == 1:
            b.stamp(x, 8, """
               ...23332
               .23444443
               234444443
               23333332
               1222221
               .1111
            """, glass, side)
        else:
            b.stamp(x, 11, """
               ..233332
               234444443
               233333332
               12222221
            """, glass, side)

    b.stamp(8, 3, """
        ......11111
        ....114454411
        ...14566655441
        ..1433222223341
        ..1322111112231
        .132445555544231
        .124566666655421
        .145555555555541
        .143332222233341
        .122111111111221
        12344566666544321
        13456666555555431
        14566655555555541
        14555555555555541
        14551115551115541
        14557115557115541
        14551115551115541
        14452125552125541
        14888551115588841
        .144555555555441
        ..1344444444431
        ...11333333311
        .....111.111
    """, (0, 0x362039, 0x55354a, 0x9b4b32, 0xffaa23, 0xffdf34,
          0xfff68c, 0xffffff, 0xff7360))
    for side in (-1, 1):
        b.line(16+side*4, 14, side*5, -7, 0x362039)
        b.oval(16+side*9, 7, 1, 1, 0x362039)
        b.dot(16+side*9, 6, 0xbb8379)
    b.outline(0x362039)
    return b


def bloom():
    f = Canvas(32, 32)
    f.stamp(6, 21, """
        .........121
        .........121
        .........121....1111
        .11111...121..114441
        .1444311.121.143331
        ..1333311121143321
        ...11233112133211
        .....1121121211
        ........11211
        .........121
    """, (0, 0x243d46, 0x158454, 0x66c32e, 0xcbef49))
    for x, y in ((0, -7), (-7, -5), (7, -5), (-9, 1), (9, 1), (4, 5), (-4, 5)):
        f.oval(16+x, 16+y, 4, 4, 0x962051)
        f.oval(16+x, 15+y, 4, 3, 0xdf216f)
        f.oval(16+x, 14+y, 3, 3, 0xff51ab)
        f.oval(16+x, 13+y, 3, 2, 0xff88ce)
        f.line(14+x, 12+y, 2, -1, 0xffe9ef)
    f.oval(16, 16, 6, 5, 0x962051)
    f.oval(16, 16, 5, 4, 0xf78222)
    f.oval(16, 15, 5, 3, 0xffdf43)
    f.oval(16, 15, 3, 2, 0xfff89b)
    f.outline(0x5e2043)
    return f


def sprites():
    # 8 bpp, 1D OBJ mapping. Tile IDs in Sunseed.s count 32-byte units.
    # Index 0 is transparent. Reserve 1 and 2 exclusively for readGarden.
    markers = (object(), object())
    palette = [None, *markers]
    tiles = bytearray()

    def pack(index, sprite):
        if index != 512 + len(tiles)//32:
            raise ValueError('Unexpected OBJ tile offset')
        for y in range(0, sprite.h, 8):
            for x in range(0, sprite.w, 8):
                for row in sprite.rows[y:y+8]:
                    for pixel in row[x:x+8]:
                        if pixel not in palette:
                            if len(palette) == 256:
                                raise ValueError('Too many OBJ colors')
                            palette.append(pixel)
                        tiles.append(palette.index(pixel))

    for i, marker in enumerate(markers):
        cross = Canvas(8, 8)
        cross.line(2, 3, 2, 0, marker)
        cross.line(3, 2, 0, 2, marker)
        pack(512+2*i, cross)
    shadow = Canvas(32, 16)
    shadow.oval(16, 8, 9, 3, 0x103855)
    pack(516, shadow)
    for i in range(3):
        pack(532+32*i, bee(i))
    pack(628, bloom())
    # Five-bit rows, top to bottom.
    digits = (
        (14, 27, 27, 27, 27, 27, 14), (4, 12, 28, 12, 12, 12, 31),
        (14, 27, 3, 6, 12, 24, 31), (30, 3, 3, 14, 3, 3, 30),
        (6, 14, 30, 22, 31, 6, 6), (31, 24, 24, 30, 3, 3, 30),
        (14, 24, 24, 30, 27, 27, 14), (31, 3, 3, 6, 6, 12, 12),
        (14, 27, 27, 14, 27, 27, 14), (14, 27, 27, 15, 3, 3, 14),
    )
    for i, glyph in enumerate(digits):
        d = Canvas(8, 8)
        for y, mask in enumerate(glyph):
            for j in range(5):
                if mask & (16 >> j):
                    d.dot(1+j, y, 0xfff5cb)
        pack(660+2*i, d)
    for i in range(2):
        pip = Canvas(8, 8)
        pip.stamp(0, 0, """
            ..1111
            .122221
            12222221
            12222221
            12222221
            .122221
            ..1111
        """, (0, 0xecac45, 0x1e3236) if not i else (0, 0xffc739, 0xffec57))
        if i:
            pip.line(2, 2, 1, -1, 0xffffff)
        pack(680+2*i, pip)
    for i in range(3):
        burst = Canvas(32, 32)
        for side in (-1, 1):
            for dx, dy in ((5, -10), (11, 0), (5, 10), (10, 6), (10, -6)):
                x = 16 + side*(dx+i*2)
                y = 16 + dy - i
                burst.line(x-2+i, y, 4-i*2, 0, 0xffda32)
                burst.line(x, y-2+i, 0, 4-i*2, 0xfffcec)
        pack(684+32*i, burst)
    for i, radius in enumerate((0, 1, 3, 1)):
        star = Canvas(8, 8)
        star.line(3-radius, 3, 2*radius, 0, 0xfff685)
        star.line(3, 3-radius, 0, 2*radius, 0xfffdf6)
        pack(780+2*i, star)
    for i, pattern in enumerate(('..22 .211 11', '1111 .22', '11 .112 ..22', '.1 .12 .12')):
        petal = Canvas(8, 8)
        petal.stamp(2, 2, pattern, (0, 0xffa3a2, 0xffe4c3))
        pack(788+2*i, petal)
    if len(tiles) > 16384:
        raise ValueError('Too many OBJ tiles')
    colors = [0, 0x03ff, 0x541f] + [color(p) for p in palette[3:]]
    inks = struct.pack('<256H', *(colors + [0]*(256-len(colors))))
    return inks + tiles.ljust(16384, b'\0')


def meadow():
    # Fixed stream and integer coordinates keep the cartridge revision stable.
    seed = 380

    def pick(n):
        nonlocal seed
        seed = (1664525*seed + 1013904223) & 0xffffffff
        return seed*n >> 32

    b = Canvas(240, 160)
    grass = (0x194551, 0x1d6455, 0x25835b, 0x36a35f, 0x5eb753,
             0x84cc51, 0xa3da55, 0xbbe657, 0xd5ef6c, 0xf2fa97)
    # Overlapping, broken pools of sunlight across the play area.
    for row in b.rows:
        row[:] = [0]*240
    for x, y, w, h, light in (
        (120, 80, 140, 85, 2), (122, 81, 109, 68, 3),
        (117, 79, 91, 57, 4), (118, 81, 78, 49, 5),
        (95, 69, 48, 28, 6), (145, 98, 50, 25, 6),
        (142, 69, 46, 20, 5), (116, 82, 41, 18, 6),
        (155, 84, 36, 13, 7), (80, 60, 26, 12, 7),
        (105, 119, 35, 16, 5), (93, 120, 16, 9, 6),
        (120, 40, 24, 12, 6), (178, 54, 21, 10, 6),
    ):
        b.oval(x, y, w, h, light)
        for _ in range(w*2):
            dx, dy = pick(2*w)-w, pick(2*h)-h
            if dx*dx*h*h + dy*dy*w*w < w*w*h*h:
                b.oval(x+dx, y+dy, pick(12)+3, pick(5)+2, light)
    for _ in range(1700):
        x, y = pick(240), pick(160)
        light = b.rows[y][x] + pick(3)-1
        b.oval(x, y, 2+pick(4), 1+pick(2), max(1, min(7, light)))
    levels = b.rows
    b = Canvas(240, 160)
    for y, row in enumerate(levels):
        b.rows[y] = [grass[i] for i in row]
    for _ in range(2300):
        x, y = pick(240), pick(160)
        shade = levels[y][x]
        if pick(4):
            b.line(x, y, 1+pick(3), 0, grass[shade+1])
        else:
            b.line(x-1, y, -1, -1, grass[max(shade-1, 0)])
            b.line(x, y, 1, -2, grass[shade+1])
            b.line(x+2, y, 1, -1, grass[shade+1])

    def tree(x, y, scale):
        bark = (0x322c43, 0x553546, 0x774145, 0xa35b41, 0xd38949)
        for j in range(3):
            w = scale - j*2
            b.oval(x, y+2, w*2+1, w//2, grass[0])
            for i in range(-w, w+1):
                b.line(x+i, y, 0, -y, bark[j])
        for i in range(-scale+2, scale-2, 4):
            b.line(x+i, y-1, pick(4)-2, -y, bark[1+pick(3)])
        for dx, dy in ((-1, 2), (1, 3), (0, 8)):
            for j in range(7):
                b.line(x+dx*4+j-3, y-14, dx*(scale+2)+j-3, 14+dy, bark[min(j//2, 2)])
        b.oval(x-2, y-15, 4, 7, bark[1])
        b.oval(x-2, y-14, 3, 5, bark[0])

    for x, y, w in ((82, 28, 9), (151, 27, 10), (46, 48, 11),
                    (200, 49, 10), (14, 78, 16), (226, 79, 15)):
        tree(x, y, w)

    # Layered leaf masses with scalloped undersides and two-tone leaf tips.
    jade = (0x193549, 0x174e52, 0x1e7457, 0x329654, 0x60be42, 0xa2d937, 0xe3ef62)
    mint = (0x193549, 0x135154, 0x1b785d, 0x259e65, 0x4ac66b, 0x8ddd58, 0xbdee65)
    rose = (0x572d50, 0x913856, 0xc44c60, 0xe96662, 0xff8b71, 0xffb788, 0xffe6a1)

    def leaves(x, y, w, palette, light):
        h = w*2//3
        lobes = [(0, 0, w, h)]
        for _ in range(w):
            dx, dy = pick(2*w)-w, pick(2*h)-h
            if dx*dx*h*h + dy*dy*w*w <= w*w*h*h:
                lobes.append((dx, dy, w//3+pick(5), h//3+pick(4)))
        for i in range(4):
            for dx, dy, a, c in lobes:
                b.oval(x+dx, y+dy+3-i*3, a, c, palette[i+light if i else 0])
        for _ in range(w*2):
            dx, dy = pick(w*2)-w, pick(h*2)-h
            if dx*dx*h*h + dy*dy*w*w > w*w*h*h:
                continue
            tone = (3 if dy < 0 else 2) + light + pick(2)
            b.stamp(x+dx, y+dy-5, """
               ...22
               .1221
               1110
               10
            """, palette[tone-1:tone+2], 1 if dx > 0 else -1)

        # A few larger leaves break the silhouette of each crown.
        for dx, dy, _, _ in lobes[1::2]:
            side = 1 if dx > 0 else -1
            shade = light + (2 if dy < 0 or dx % 3 == 0 else 1)
            b.stamp(x+dx, y+dy-4, """
                .......3
                ....3333
                ..333321
                .3322210
                3222110
                211100
                100
            """, palette[shade:], side)
            b.stamp(x+dx, y+dy-2, """
                .3332
                32210
                2110
                00
            """, palette[shade:], -side)
        if palette is rose:
            for dx, dy, _, _ in lobes[1::3]:
                b.stamp(x+dx, y+dy-8, """
                   ..11
                   .1221
                   122221
                   .1221
                   ..11
                """, (0, 0xffcb9e, 0xfff6b7))

    for x, y, w in ((22, 47, 26), (48, 34, 22), (85, 11, 19),
                    (126, 10, 26), (164, 14, 26), (222, 37, 34)):
        leaves(x, y, w, mint, 0)
    for x, y, w, inks in (
        (8, 30, 30, rose), (48, 14, 25, rose), (88, -3, 30, jade),
        (128, -9, 26, jade), (175, -1, 27, jade), (198, 13, 27, jade),
        (231, 23, 35, jade), (6, 1, 29, rose), (226, -5, 28, jade),
    ):
        leaves(x, y, w, inks, 1)

    # Trailing vines below the boughs.
    for x, y, length in ((10, 58, 12), (17, 57, 8), (50, 40, 11),
                         (167, 28, 11), (217, 55, 10), (231, 54, 15)):
        b.line(x, y, 0, length, jade[2])
        for j in range(0, length, 4):
            b.stamp(x, y+j, """
                .33
                2321
                .221
                ...1
            """, jade[1:], -1 if j % 8 else 1)

    def rock(x, y, w):
        b.oval(x, y, w+2, 3, grass[1])
        b.oval(x, y-2, w, w*2//3, 0x304854)
        b.oval(x, y-3, w-1, w//2, 0x537264)
        b.oval(x-1, y-4, w-2, w//2-1, 0x799557)
        b.oval(x-2, y-6, w-3, 2, 0xaec559)
        b.line(x-4, y-6, 2, -1, 0xdce77c)

    for x, y, w in ((65, 46, 7), (31, 90, 10), (42, 92, 6), (52, 129, 9),
                    (73, 137, 7), (122, 151, 11), (132, 154, 7), (176, 134, 7),
                    (204, 84, 8), (175, 47, 7), (116, 32, 6)):
        rock(x, y, w)

    def toadstool(x, y, small):
        b.oval(x, y, 6, 2, grass[1])
        cap = (0x503145, 0x9d3542, 0xeb4731, 0xff783b, 0xfff2c4, 0xdca16c)
        if small:
            b.stamp(x-4, y-8, """
                ...000
                .0033400
                023344220
                024222420
                .0111110
                ...0550
                ...0450
                ...0000
            """, cap)
        else:
            b.stamp(x-6, y-12, """
                ....00000
                ..003344300
                .03333443220
                .03442222420
                0234422222220
                0222222442210
                0122422442110
                .00111111100
                ...0055500
                ....04450
                ....04450
                ....05550
                .....000
            """, cap)

    # Keep the interior quieter. Small ground flowers come in loose colonies.
    for _ in range(115):
        x, y = pick(220)+10, pick(112)+31
        if (abs(x-120) < 55 and 36 < y < 126) or y < 55 or x < 28 or x > 211:
            continue
        for _ in range(3):
            a, c = x+pick(12)-6, y+pick(8)-4
            b.line(a, c, 1, -3, grass[2])
            b.line(a, c, -2, -2, grass[4])
            b.line(a+1, c, 2, -2, grass[5])
            b.line(a, c-1, -1, -3, grass[6])

    for x, y in ((48, 61), (96, 35), (139, 34), (183, 58), (199, 69),
                 (32, 100), (59, 98), (98, 137), (143, 136), (161, 129),
                 (193, 107), (211, 93), (63, 76), (119, 126)):
        for dx, dy in ((-6, -2), (1, 3), (7, -4)):
            a, c = x+dx+pick(3), y+dy+pick(3)
            b.oval(a, c+4, 3, 1, grass[2])
            b.line(a, c, 0, 4, grass[1])
            b.line(a, c+4, 2, -2, grass[3])
            petals = (0xc9dda5, 0xfffef1, 0xf7a126) if pick(2) else (
                0xe38423, 0xffdb27, 0xff8323)
            b.stamp(a-3, c-2, """
                ..11
                111111
                .1221
                .1111
                .0..0
            """, petals)
    for _ in range(140):
        x, y = pick(196)+22, pick(110)+27
        if levels[y][x] < 3:
            continue
        b.line(x, y, 1, 0, 0xfff79d if pick(2) else 0xffca32)
        b.dot(x+2, y-2, 0xfffddd)

    for x, y in ((29, 81), (63, 121), (181, 126), (207, 78), (91, 151)):
        toadstool(x, y, False)
        toadstool(x+9, y+3, True)

    for x, y, w in ((-7, 103, 23), (14, 135, 29), (45, 158, 28),
                    (82, 170, 24), (153, 175, 23), (179, 158, 18),
                    (210, 151, 31), (245, 112, 30)):
        leaves(x, y, w, mint, 0)
    for x, y, w, inks in ((-4, 129, 23, jade), (19, 162, 32, jade),
                          (64, 177, 33, jade), (157, 184, 26, jade),
                          (213, 169, 38, jade), (243, 138, 29, rose)):
        leaves(x, y, w, inks, 1)

    # Fan leaves on the near edge.
    for x, y, side in ((4, 118, 1), (27, 150, 1), (59, 158, -1),
                       (174, 157, 1), (204, 147, -1), (238, 105, -1)):
        for i in (-1, 1):
            b.stamp(x, y, """
                .........22
                ......22221
                ....2222110
                ..22221110
                .22211100
                .211100
                21000
                10
            """, jade[2:5] if i < 0 else jade[3:6], side*i)
        b.stamp(x, y-6, """
            ..3
            .332
            .332
            33221
            33221
            32221
            3221
            2211
            211
            11
        """, jade[3:], side)

    # Inlaid scoreboard, with a little flower to match the target.
    for i, ink in enumerate((0x392844, 0x975036, 0xffd167, 0x5f4535, 0x243c42)):
        for y in range(3+i, 25-i):
            edge = max(0, abs(14-y)-6)
            b.line(4+i+edge, y, 86-2*i-2*edge, 0, ink)
    for dx, dy in ((0, -3), (-3, -1), (3, -1), (-2, 2), (2, 2)):
        b.oval(15+dx, 14+dy, 2, 2, 0xff70aa)
    b.oval(15, 14, 2, 2, 0xffe864)
    b.line(21, 13, 2, 2, 0xffd167)
    b.line(21, 15, 2, -2, 0xffd167)
    return b


def painting():
    return b''.join(struct.pack('<240H', *map(color, row)) for row in meadow().rows)


def assembler():
    """Prefer a host LLVM clang. Fall back to Xcode's clang on a Mac."""
    explicit = os.environ.get('SUNSEED_CLANG') or os.environ.get('CLANG')
    if explicit:
        return [explicit]
    found = shutil.which('clang')
    if found:
        return [found]
    if sys.platform == 'darwin' and shutil.which('xcrun'):
        return ['xcrun', 'clang']
    raise FileNotFoundError('Need LLVM clang to assemble Sunseed.s')


def cartridge():
    with tempfile.TemporaryDirectory() as tmp:
        obj = Path(tmp) / 'sunseed.o'
        subprocess.run([*assembler(), '-target', 'armv4t-none-eabi', '-c',
                        Path(__file__).with_name('Sunseed.s'), '-o', obj], check=True)
        elf = obj.read_bytes()
    # A single ARM code section with local branches. No linker or boot image.
    sections, = struct.unpack_from('<I', elf, 32)
    stride, count, strings = struct.unpack_from('<HHH', elf, 46)

    def section(index):
        return struct.unpack_from('<10I', elf, sections + stride * index)

    names = section(strings)[4]
    text = bytearray()
    for i in range(count):
        name, kind, _, _, start, n, *_ = section(i)
        if kind in (4, 9):
            raise ValueError('Unexpected relocation')
        if elf[names + name:].split(b'\0', 1)[0] == b'.text':
            text = bytearray(elf[start:start+n])
    if len(text) != 2048 or text[3] != 0xea or text[178] != 150:
        raise ValueError('Unexpected cartridge header')
    text[189] = (-25 - sum(text[160:189])) & 255
    # Match the three DMA3 transfers after the 2 KiB code section.
    return text + painting() + sprites()


def write(root):
    rom = cartridge()
    key = hashlib.sha1(rom).hexdigest()
    colors = b'{"version":1,"petals":16735912,"heart":16759620}'
    tag = hashlib.sha256(colors).hexdigest()
    folder = root / 'Library' / 'Application Support'
    pack = folder / 'Packs' / key
    game = folder / 'Games' / (key + '.gba')
    if pack.exists() or game.exists():
        raise FileExistsError('Use a fresh sample directory')
    content = pack / 'generations' / tag
    content.mkdir(parents=True)
    (content / 'flowers.json').write_bytes(colors)
    pointer = dict(revision=key, generation=tag, version=1)
    (pack / 'active.json').write_text(json.dumps(pointer))
    game.parent.mkdir(exist_ok=True)
    game.write_bytes(rom)
    print(key)


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('destination', type=Path)
    write(p.parse_args().destination)
