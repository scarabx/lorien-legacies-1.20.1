#!/usr/bin/env python3
"""Draws the mod's GUI textures: the stamina bar and the radial menu's pieces.

Run from the project folder:  python3 tools/gen_textures.py
Writes into src/main/resources/assets/lorienlegacies/textures/gui/. Every texture is drawn here from
scratch (no game art is copied), shapes at 4x size and scaled down for smooth edges. Change a number,
run it again, rebuild.
"""
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "lorienlegacies", "textures", "gui")
SS = 4  # supersampling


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
def supersampled(size, draw):
    big = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    draw(big, size * SS)
    return big.resize((size, size), Image.LANCZOS)


def ring(size, radius_frac, width_px, ticks=False):
    """A thin, crisp circle (white; tinted and faded in game)."""
    def draw(img, s):
        d = ImageDraw.Draw(img)
        c = s / 2
        r = radius_frac * s / 2
        w = width_px * SS
        d.ellipse((c - r, c - r, c + r, c + r), outline=(255, 255, 255, 255), width=int(w))
        if ticks:
            for i in range(72):
                a = math.radians(i * 5)
                long = i % 9 == 0
                mid = i % 3 == 0
                length = (16 if long else 9 if mid else 5) * SS
                tw = (2.2 if long else 1.4) * SS
                x0, y0 = c + math.cos(a) * (r - w / 2), c + math.sin(a) * (r - w / 2)
                x1, y1 = c + math.cos(a) * (r - length), c + math.sin(a) * (r - length)
                alpha = 255 if long else 190 if mid else 120
                d.line((x0, y0, x1, y1), fill=(255, 255, 255, alpha), width=int(tw))
    return supersampled(size, draw)


def backdrop(size=256):
    """Dark, soft-edged disc behind the menu: the game stays visible around it."""
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            t = math.hypot(x - c, y - c) / (size / 2)
            a = 0.0 if t >= 1 else (1 - t ** 2.2) ** 1.6
            px[x, y] = (4, 7, 14, int(205 * a))
    return img


def diamond_body(size=128):
    """The diamond button: dark glass cut into four facets, lit from the top left, with an inner bevel."""
    def draw(img, s):
        px = img.load()
        c = s / 2
        r = s * 0.47
        for y in range(s):
            for x in range(s):
                dx, dy = (x - c) / r, (y - c) / r
                l1 = abs(dx) + abs(dy)
                if l1 > 1:
                    continue
                # facets: top-left brightest, bottom-right darkest
                if dx <= 0 and dy <= 0:
                    facet = 1.0
                elif dx > 0 and dy <= 0:
                    facet = 0.72
                elif dx <= 0 and dy > 0:
                    facet = 0.55
                else:
                    facet = 0.38
                depth = l1  # brighter toward the edge, like light caught in a cut stone
                glass = mix(hexrgb(0x0A1120), hexrgb(0x24324C), clamp(0.25 + 0.55 * facet * (0.55 + 0.45 * depth)))
                alpha = 222
                # bevel: a light line a little inside the edge
                if 0.80 < l1 < 0.845:
                    glass = mix(glass, (210, 225, 255, 255), 0.30 * facet + 0.08)
                # soft inner shadow right at the edge
                if l1 > 0.9:
                    glass = mix(glass, hexrgb(0x03060C), (l1 - 0.9) / 0.1 * 0.5)
                px[x, y] = (glass[0], glass[1], glass[2], alpha)
    return supersampled(size, draw)


def diamond_rim(size=128):
    """The bright outline (tinted with the legacy's colour in game), plus a faint inner line."""
    def draw(img, s):
        d = ImageDraw.Draw(img)
        c = s / 2

        def poly(r):
            return [(c, c - r), (c + r, c), (c, c + r), (c - r, c)]
        r = s * 0.47
        d.polygon(poly(r), outline=(255, 255, 255, 255), width=int(4.5 * SS))
        d.polygon(poly(r * 0.80), outline=(255, 255, 255, 90), width=int(1.6 * SS))
        # small highlights where light catches the top corners
        d.line((c - r * 0.55, c - r * 0.45, c - r * 0.2, c - r * 0.8), fill=(255, 255, 255, 140), width=int(2 * SS))
    return supersampled(size, draw)


def diamond_glow(size=128):
    """A soft diamond-shaped glow, drawn bigger than the button and added on top of what is behind."""
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    edge = size * 0.30
    reach = size * 0.20
    for y in range(size):
        for x in range(size):
            l1 = abs(x - c) + abs(y - c)
            if l1 <= edge:
                a = 0.55 + 0.45 * (l1 / edge) ** 3
            else:
                a = clamp(1 - (l1 - edge) / reach) ** 2.4
            px[x, y] = (255, 255, 255, int(255 * a))
    return img.filter(ImageFilter.GaussianBlur(1.2))


def hub(size=128):
    """The centre: a round glass lens with a bright edge."""
    def draw(img, s):
        px = img.load()
        c = s / 2
        r = s * 0.47
        for y in range(s):
            for x in range(s):
                t = math.hypot(x - c, y - c) / r
                if t > 1:
                    continue
                light = clamp(1 - math.hypot(x - c * 0.7, y - c * 0.6) / (r * 1.6))
                col = mix(hexrgb(0x070C16), hexrgb(0x1E2A40), 0.25 + 0.6 * light * (0.5 + 0.5 * t))
                px[x, y] = (col[0], col[1], col[2], 228)
        d = ImageDraw.Draw(img)
        d.ellipse((c - r, c - r, c + r, c + r), outline=(255, 255, 255, 235), width=int(3 * SS))
        r2 = r * 0.84
        d.ellipse((c - r2, c - r2, c + r2, c + r2), outline=(255, 255, 255, 70), width=int(1.4 * SS))
    return supersampled(size, draw)


def sector(size=256):
    """A wedge of light from the centre, pointing up; turned toward the pointer in game."""
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    half_angle = math.radians(17)
    for y in range(size):
        for x in range(size):
            dx, dy = x - c, c - y
            dist = math.hypot(dx, dy) / (size / 2)
            if dist > 1 or dist < 0.12:
                continue
            ang = abs(math.atan2(dx, dy))
            if ang > half_angle * 1.6:
                continue
            across = clamp(1 - ang / (half_angle * 1.6)) ** 1.8
            along = math.sin(math.pi * clamp((dist - 0.12) / 0.88)) ** 1.3
            px[x, y] = (255, 255, 255, int(255 * across * along))
    return img.filter(ImageFilter.GaussianBlur(1.5))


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
    save(backdrop(), "radial", "backdrop.png")
    save(ring(512, 0.985, 2.2), "radial", "ring.png")
    save(ring(512, 0.985, 1.6, ticks=True), "radial", "ring_ticks.png")
    save(diamond_body(), "radial", "diamond_body.png")
    save(diamond_rim(), "radial", "diamond_rim.png")
    save(diamond_glow(), "radial", "diamond_glow.png")
    save(hub(), "radial", "hub.png")
    save(sector(), "radial", "sector.png")
    save(pointer(), "radial", "pointer.png")


if __name__ == "__main__":
    main()
