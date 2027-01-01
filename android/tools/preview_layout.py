#!/usr/bin/env python3
"""Render portrait control layouts and fail if any controls overlap."""
from __future__ import annotations

import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]


def controls(width, strip_top, strip_bottom, inset_left, inset_right, inset_bottom):
    left = inset_left
    right = width - inset_right
    top = strip_top
    bottom = max(top + 1, strip_bottom - inset_bottom)
    inner_w = right - left
    inner_h = bottom - top
    gap = max(8.0, inner_w * 0.015)
    left_w = inner_w * 0.34
    right_w = inner_w * 0.34
    label_h = min(28.0, inner_h * 0.08)
    edge = max(gap, inner_w * 0.03)
    dpad_zone = (left, top, left + left_w, bottom)
    pad = min(dpad_zone[2] - dpad_zone[0], inner_h - gap * 2) * 0.92
    cx = (dpad_zone[0] + dpad_zone[2]) * 0.5
    cy = (dpad_zone[1] + dpad_zone[3]) * 0.5
    dpad = (cx - pad * 0.5, cy - pad * 0.5, cx + pad * 0.5, cy + pad * 0.5)
    stack_gaps = gap * 3 + 4 + label_h * 2
    button = min(right_w * 0.46, (inner_h - stack_gaps) * 0.5)
    a = (right - edge - button, top + gap, right - edge, top + gap + button)
    a_label = (a[0], a[3] + 2, a[2], a[3] + 2 + label_h)
    b_top = a_label[3] + gap
    if b_top + button + 2 + label_h > bottom - gap:
        b_top = max(a_label[3] + gap, bottom - gap - label_h - 2 - button)
    b = (right - right_w, b_top, right - right_w + button, b_top + button)
    b_label_bottom = min(bottom - gap, b[3] + 2 + label_h)
    b_label = (b[0], b[3] + 2, b[2], max(b[3] + 3, b_label_bottom))
    lantern_size = min(inner_h * 0.28, inner_w * 0.16)
    mid = (left + right) * 0.5
    lantern = (mid - lantern_size * 0.5, top + gap, mid + lantern_size * 0.5, top + gap + lantern_size)
    pill_w = min(inner_w * 0.16, 150.0)
    pill_h = min(inner_h * 0.12, 46.0)
    pills_bottom = bottom - gap - label_h
    select = (mid - gap * 0.5 - pill_w, pills_bottom - pill_h, mid - gap * 0.5, pills_bottom)
    start = (mid + gap * 0.5, pills_bottom - pill_h, mid + gap * 0.5 + pill_w, pills_bottom)
    return {
        "dpad": dpad,
        "a": a,
        "b": b,
        "lantern": lantern,
        "start": start,
        "select": select,
        "aLabel": a_label,
        "bLabel": b_label,
        "startLabel": (start[0], start[3] + 2, start[2], start[3] + 2 + label_h),
        "selectLabel": (select[0], select[3] + 2, select[2], select[3] + 2 + label_h),
    }


def overlaps(a, b, gap=1.0):
    return a[0] < b[2] + gap and a[2] + gap > b[0] and a[1] < b[3] + gap and a[3] + gap > b[1]


def check(name, rects, width):
    items = list(rects.items())
    hits = []
    for i, (n1, r1) in enumerate(items):
        for n2, r2 in items[i + 1 :]:
            if overlaps(r1, r2):
                hits.append(f"{n1}/{n2}")
        if r1[0] < 0 or r1[1] < 0 or r1[2] > width:
            hits.append(f"{n1} outside")
    if rects["a"][2] > width - 8:
        hits.append("a clipped")
    if hits:
        raise SystemExit(f"{name} overlap: {hits}")


def render(width, height, path, shot: Path | None, inset_bottom=48):
    game_h = round(height * 0.75)
    rects = controls(width, game_h, height, 0, 0, inset_bottom)
    check(f"{width}x{height}", rects, width)
    usable_bottom = height - inset_bottom
    for name, rect in rects.items():
        if rect[3] > usable_bottom + 0.5:
            raise SystemExit(f"{width}x{height} {name} clipped below {usable_bottom}")
    image = Image.new("RGB", (width, height), (16, 24, 20))
    draw = ImageDraw.Draw(image)
    if shot and shot.exists():
        frame = Image.open(shot).convert("RGB").resize((240, 160), Image.NEAREST)
        scale = game_h / 160
        nearest = max(1, round(scale))
        if abs(nearest - scale) / scale <= 0.12:
            scale = float(nearest)
        draw_w = int(240 * scale)
        draw_h = int(160 * scale)
        # Default fill-height crop, camera centered for the preview.
        visible = min(240, width / scale)
        cam = max(0, min(240 - visible, 120 - visible / 2))
        crop = frame.crop((int(cam), 0, int(cam + visible), 160))
        scaled = crop.resize((int(visible * scale), draw_h), Image.NEAREST)
        x = (width - scaled.width) // 2
        y = (game_h - scaled.height) // 2
        image.paste(scaled, (x, y))
    draw.rectangle((0, game_h, width, height), fill=(12, 18, 16))
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 28)
        small = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 22)
    except Exception:
        font = ImageFont.load_default()
        small = font

    def box(rect, label, ellipse=False):
        fill = (42, 70, 56)
        if ellipse:
            draw.ellipse(rect, fill=fill)
        else:
            draw.rounded_rectangle(rect, radius=18, fill=fill)
        cx = (rect[0] + rect[2]) / 2
        cy = (rect[1] + rect[3]) / 2
        draw.text((cx, cy), label, fill=(232, 240, 216), font=font if ellipse or label == "D" else small, anchor="mm")

    dpad = rects["dpad"]
    arm = (dpad[2] - dpad[0]) * 0.17
    cx = (dpad[0] + dpad[2]) / 2
    cy = (dpad[1] + dpad[3]) / 2
    draw.rounded_rectangle((cx - arm, dpad[1], cx + arm, dpad[3]), radius=10, fill=(36, 53, 44))
    draw.rounded_rectangle((dpad[0], cy - arm, dpad[2], cy + arm), radius=10, fill=(36, 53, 44))
    draw.ellipse((cx - 10, cy - 10, cx + 10, cy + 10), fill=(26, 36, 30))
    draw.ellipse(rects["a"], fill=(36, 53, 44), outline=(224, 162, 74), width=3)
    draw.ellipse(rects["b"], fill=(36, 53, 44), outline=(224, 162, 74), width=3)
    draw.ellipse(rects["lantern"], fill=(224, 162, 74))
    draw.rounded_rectangle(rects["select"], radius=20, fill=(36, 53, 44))
    draw.rounded_rectangle(rects["start"], radius=20, fill=(36, 53, 44))
    for key, label in (("aLabel", "A"), ("bLabel", "B"), ("selectLabel", "Select"), ("startLabel", "Start")):
        rect = rects[key]
        draw.text(((rect[0] + rect[2]) / 2, (rect[1] + rect[3]) / 2), label, fill=(243, 230, 196), font=small, anchor="mm")
    draw.text((width - 36, 28), "⚙", fill=(224, 162, 74), font=font, anchor="mm")
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    print(f"{path} {width}x{height} game={game_h} controls={height - game_h}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / ".local/verify")
    args = parser.parse_args()
    shot = ROOT / ".local/verify/overworld_idle.png"
    render(1080, 2400, args.out / "layout_1080x2400.png", shot)
    render(1080, 1920, args.out / "layout_1080x1920.png", shot)
    check_dpad()
    print("layout checks passed")


def check_dpad():
    import math

    def mask(dx, dy, previous=0, four=True):
        dist = math.hypot(dx, dy)
        if dist < 22:
            return 0
        angle = math.degrees(math.atan2(dy, dx))
        if angle < 0:
            angle += 360
        # Cardinal half-width 35°, diagonal remainder 20°.
        cardinals = [(0, 16), (90, 128), (180, 32), (270, 64)]
        nearest = min(cardinals, key=lambda item: min(abs(angle - item[0]), 360 - abs(angle - item[0])))
        delta = min(abs(angle - nearest[0]), 360 - abs(angle - nearest[0]))
        if delta <= 35 or four:
            if four and delta > 35:
                return 16 if abs(dx) >= abs(dy) and dx >= 0 else 32 if abs(dx) >= abs(dy) else 128 if dy >= 0 else 64
            return nearest[1]
        if 35 < angle < 55:
            return 16 | 128
        raise SystemExit(f"unexpected dpad angle {angle}")

    assert mask(40, 4) == 16  # nearly right stays right
    assert mask(4, -40) == 64  # nearly up stays up
    assert mask(30, 30, four=True) in (16, 128)
    assert mask(30, 30, four=False) == 16 | 128
    assert mask(2, 2) == 0


if __name__ == "__main__":
    main()
