#!/usr/bin/env python3
"""Draws the radial menu's glow, haze and pointer. (The menu's icons are tools/gen_icons.swift; the
stamina bar is made in game from the game's own experience bar, StaminaBarTexture.)

Run from the project folder:  python3 tools/gen_textures.py
Writes into src/main/resources/assets/lorienlegacies/textures/gui/. Every texture is drawn here from
scratch (no game art is copied), shapes at 4x size and scaled down for smooth edges. Change a number,
run it again, rebuild.
"""
import math
import os

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "lorienlegacies", "textures", "gui")


def save(img, *path):
    target = os.path.join(OUT, *path)
    os.makedirs(os.path.dirname(target), exist_ok=True)
    img.save(target)
    print("wrote", os.path.relpath(target))


def clamp(v, lo=0.0, hi=1.0):
    return max(lo, min(hi, v))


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
    save(glow(), "radial", "glow.png")
    save(haze(), "radial", "haze.png")
    save(pointer(), "radial", "pointer.png")


if __name__ == "__main__":
    main()
