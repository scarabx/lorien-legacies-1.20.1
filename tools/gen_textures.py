#!/usr/bin/env python3
"""Draws the mod's GUI textures: the stamina bar and the radial menu's glow, haze and pointer.
(The menu's icons are tools/gen_icons.py.)

Run from the project folder:  python3 tools/gen_textures.py
Writes into src/main/resources/assets/lorienlegacies/textures/gui/. Every texture is drawn here from
scratch (no game art is copied), shapes at 4x size and scaled down for smooth edges. Change a number,
run it again, rebuild.
"""
import math
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "lorienlegacies", "textures", "gui")


def save(img, *path):
    target = os.path.join(OUT, *path)
    os.makedirs(os.path.dirname(target), exist_ok=True)
    img.save(target)
    print("wrote", os.path.relpath(target))


def hexrgb(h, a=255):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255, a)


def lerp(a, b, t):
    return a + (b - a) * t


def mix(c1, c2, t):
    return tuple(int(round(lerp(a, b, t))) for a, b in zip(c1, c2))


def clamp(v, lo=0.0, hi=1.0):
    return max(lo, min(hi, v))


# ----------------------------------------------------------------------------- stamina bar
def stamina_bar():
    """182x10: rows 0-4 the empty bar, rows 5-9 the full bar. Laid out like the experience bar
    (rounded ends, a 1-pixel frame, a notch every 10 pixels), in blue."""
    w = 182
    img = Image.new("RGBA", (w, 10), (0, 0, 0, 0))
    px = img.load()
    frame = hexrgb(0x070C18)
    notch = hexrgb(0x111C30)
    # empty bar: three inside rows, lighter at the top and bottom, each segment shaded toward its ends
    rows = [(0x323F58, 0x2A364C, 0x26314A), (0x232E44, 0x1C263A, 0x182133), (0x323F58, 0x2A364C, 0x26314A)]
    for x in range(w):
        end = x in (0, w - 1)
        px[x, 0] = (0, 0, 0, 0) if end else frame
        px[x, 4] = (0, 0, 0, 0) if end else frame
        for r in range(3):
            if end:
                px[x, 1 + r] = frame
            elif x % 10 == 0:
                px[x, 1 + r] = notch
            else:
                d = min(x % 10, 10 - x % 10)  # 1 at a segment's ends, 5 in its middle
                outer, mid, inner = rows[r]
                px[x, 1 + r] = hexrgb(outer if d == 1 else mid if d == 2 else inner)
    # full bar: an uneven, glowing blue, brightest just above the middle, like the experience bar's fill
    rnd = random.Random(7)
    dark_edge = [hexrgb(0x081428), hexrgb(0x12284A), hexrgb(0x1C3A66)]
    body = [hexrgb(0x1E4FA8), hexrgb(0x2F6FD8), hexrgb(0x4A8FF0), hexrgb(0x6FB0FF), hexrgb(0x9CD0FF), hexrgb(0xC8E6FF)]
    notch_fill = hexrgb(0x163C80)
    level = [rnd.random() for _ in range(w)]
    smooth = [(level[max(0, i - 1)] + 2 * level[i] + level[min(w - 1, i + 1)]) / 4 for i in range(w)]
    for x in range(w):
        end = x in (0, w - 1)
        for r, y in enumerate(range(5, 10)):
            if r in (0, 4):
                px[x, y] = (0, 0, 0, 0) if end else dark_edge[int(smooth[x] * 2.99)]
                continue
            if end:
                px[x, y] = dark_edge[0]
                continue
            if x % 10 == 0:
                px[x, y] = notch_fill
                continue
            # middle row brightest, then the top, then the bottom
            base = {1: 0.62, 2: 0.82, 3: 0.42}[r]
            v = clamp(base + (smooth[x] - 0.5) * 0.55 + (rnd.random() - 0.5) * 0.12)
            px[x, y] = body[int(v * 5.99)]
    save(img, "stamina_bar.png")


# ----------------------------------------------------------------------------- radial menu
def glow(size=128):
    """The soft, round light behind an icon that is pointed at or switched on (tinted in game)."""
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            t = math.hypot(x - c, y - c) / (size / 2)
            a = 0.0 if t >= 1 else (1 - t) ** 2.2
            px[x, y] = (255, 255, 255, int(255 * a))
    return img


def haze(size=256):
    """A very faint darkness behind the whole menu, with no edge anywhere."""
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            t = math.hypot(x - c, y - c) / (size / 2)
            a = 0.0 if t >= 1 else math.cos(t * math.pi / 2) ** 3
            px[x, y] = (6, 8, 16, int(120 * a))
    return img


def pointer(size=32):
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            t = math.hypot(x - c, y - c) / (size / 2)
            a = clamp(1 - t) ** 2.6
            core = 1.0 if t < 0.18 else 0.0
            px[x, y] = (255, 255, 255, int(255 * clamp(a + core * 0.5)))
    return img


def main():
    stamina_bar()
    save(glow(), "radial", "glow.png")
    save(haze(), "radial", "haze.png")
    save(pointer(), "radial", "pointer.png")


if __name__ == "__main__":
    main()
