#!/usr/bin/env python3
"""Paints Glacen's ice (Cryokinesis, piece 22) from scratch: no vanilla or downloaded textures.

Run from the project folder:  python3 -I tools/gen_frost.py [frost_fx] [ice] [ice_cracks] [blood_run]
With no names every texture is made. Uses tools/gen_fire.py's noise and painting (imported without writing a
__pycache__). Colours are premultiplied, as the fx shader takes them: rgb is light added, alpha how much of what is
behind is covered.

- frost_fx.png: 512 x 512, 8 x 8 cells of 64 (client/ice/Frost names them):
  row 0, MIST: puffs of cold air, soft and curling, white with a blue cast;
  row 1, WISP: long curls of it, as cold air slides off the hand and falls;
  row 2, BITS: a glint of frost, a frost crystal, three shards of ice, a drop of blood, a drip, a puff of powder snow;
  row 3, GROUND: four splashes of blood, two patches of frost, two webs of cracks (decals on the ground);
  row 4, SOLID: plain white (a piece in a mob's own colours takes its colour from the vertex), an ice facet, a ring.
- ice.png: 128 square, no seam either way: the surface of ice (icicles, spikes, the block a mob is encased in), v
  running along an icicle: streaks along it, bubbles, frosted patches.
- ice_cracks.png: 128 square, no seam: white cracks, drawn over ice as it breaks.
- blood_run.png: 128 square, no seam across: blood running down in rivulets, v down.
"""
import math
import os
import random
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_fire import Noise, clamp, smooth, lerp, paint, to_image, CELL  # noqa: E402

from PIL import Image  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "lorienlegacies",
                   "textures", "effect")

COLD = (0.80, 0.90, 1.00)          # cold air, lit by the sky
ICE = (0.55, 0.75, 0.92)
BLOOD = (0.32, 0.015, 0.012)


def mist_pixel(d, light=0.62, cover=0.62, tint=COLD):
    d = clamp(d)
    return (tint[0] * d * light, tint[1] * d * light, tint[2] * d * light, d * cover)


# ============================================================================== row 0: puffs of cold air

def mist(seed):
    n = Noise(seed, 8)
    m = Noise(seed + 50, 8)

    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        if r >= 1.0:
            return (0, 0, 0, 0)
        swirl = n.warped(u * 1.6 + 4, v * 1.6 + 4, 1.3, 4)
        fine = m.fbm(u * 4 + 2, v * 4 + 2, 3)
        edge = 1.0 - smooth(0.25, 0.95, r + (swirl - 0.5) * 0.55)
        d = edge * (0.45 + 0.75 * swirl) * (0.75 + 0.5 * fine)
        d = smooth(0.12, 0.95, d)
        return mist_pixel(d)
    return paint(CELL, fn)


# ============================================================================== row 1: curls of it

def wisp(seed):
    rnd = random.Random(seed)
    n = Noise(seed, 8)
    bend = rnd.uniform(-0.45, 0.45)
    twist = rnd.uniform(1.5, 3.0)
    width = rnd.uniform(0.16, 0.26)

    def fn(u, v):
        # a curl running from the bottom up, swaying; thicker in the middle, fraying at its ends
        centre = bend * math.sin((v + 1) * twist) * 0.7
        along = (v + 1) / 2
        w = width * (0.4 + 0.9 * math.sin(along * math.pi))
        off = (u - centre) / max(0.02, w)
        streak = n.fbm(u * 3 + 7, v * 1.2 + 3, 4)
        d = math.exp(-off * off * 1.6) * smooth(0.0, 0.25, along) * (1 - smooth(0.7, 1.0, along))
        d *= 0.5 + 0.8 * streak
        return mist_pixel(smooth(0.08, 0.9, d), 0.66, 0.5)
    return paint(CELL, fn)


# ============================================================================== row 2: bits

def glint():
    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        core = math.exp(-r * r * 30)
        rays = (math.exp(-abs(u) * 18) * math.exp(-abs(v) * 2.2) + math.exp(-abs(v) * 18) * math.exp(-abs(u) * 2.2))
        diag = (math.exp(-abs(u - v) * 14) + math.exp(-abs(u + v) * 14)) * math.exp(-r * 4.5) * 0.35
        light = clamp(core + 0.8 * rays + diag)
        return (0.85 * light, 0.93 * light, 1.0 * light, light * 0.25)
    return paint(CELL, fn)


def crystal():
    """A frost crystal: six arms, each with branches."""
    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        a = math.atan2(v, u)
        best = 0.0
        for k in range(6):
            arm = math.radians(90 + 60 * k)
            da = math.atan2(math.sin(a - arm), math.cos(a - arm))
            # distance to the arm's line
            along = r * math.cos(da)
            across = abs(r * math.sin(da))
            if 0 < along < 0.9:
                best = max(best, math.exp(-(across / (0.035 + 0.02 * (1 - along))) ** 2))
            for b in (0.35, 0.58):
                for side in (-1, 1):
                    bx, by = b * math.cos(arm), b * math.sin(arm)
                    ba = arm + side * math.radians(55)
                    dx, dy = u - bx, v - by
                    al = dx * math.cos(ba) + dy * math.sin(ba)
                    ac = abs(-dx * math.sin(ba) + dy * math.cos(ba))
                    length = 0.28 * (1.1 - b)
                    if 0 < al < length:
                        best = max(best, math.exp(-(ac / 0.028) ** 2) * (1 - al / length * 0.5))
        core = math.exp(-r * r * 60)
        d = clamp(best + core)
        return (0.88 * d, 0.95 * d, 1.0 * d, d * 0.55)
    return paint(CELL, fn)


def shard(seed):
    """A sliver of ice: a long angular polygon, clear inside, bright along its edges."""
    rnd = random.Random(seed)
    k = rnd.randint(3, 5)
    pts = []
    for i in range(k):
        a = 2 * math.pi * i / k + rnd.uniform(-0.3, 0.3)
        rad = rnd.uniform(0.45, 0.9)
        pts.append((math.cos(a) * rad * 0.45, math.sin(a) * rad))
    n = Noise(seed, 8)

    def inside(u, v):
        d = 1e9
        sign = True
        for i in range(k):
            x0, y0 = pts[i]
            x1, y1 = pts[(i + 1) % k]
            ex, ey = x1 - x0, y1 - y0
            t = clamp(((u - x0) * ex + (v - y0) * ey) / (ex * ex + ey * ey))
            px, py = x0 + ex * t, y0 + ey * t
            d = min(d, math.hypot(u - px, v - py))
            if ex * (v - y0) - ey * (u - x0) < 0:
                sign = False
        return sign, d

    def fn(u, v):
        ins, d = inside(u, v)
        if not ins:
            return (0, 0, 0, 0)
        edge = math.exp(-(d / 0.05) ** 2)
        streak = n.fbm(u * 2 + 1, v * 6 + 3, 3)
        light = 0.35 + 0.35 * streak + 0.6 * edge
        cover = 0.42 + 0.2 * streak + 0.35 * edge
        return (ICE[0] * light + 0.3 * edge, ICE[1] * light + 0.3 * edge, ICE[2] * light + 0.3 * edge, clamp(cover))
    return paint(CELL, fn)


def drop():
    def fn(u, v):
        # round below, a point above: a falling drop
        y = v + 0.15
        r = math.sqrt(u * u + max(0, y) ** 2 * 0.35 + min(0, y) ** 2)
        body = 1 - smooth(0.42, 0.5, r)
        shine = math.exp(-((u + 0.13) ** 2 + (v + 0.05) ** 2) * 90)
        return (BLOOD[0] * body + 0.5 * shine * body, BLOOD[1] * body + 0.2 * shine * body, BLOOD[2] * body + 0.2 * shine * body,
                body * 0.97)
    return paint(CELL, fn)


def drip():
    def fn(u, v):
        # a long drip: a thin run with a round head at the bottom
        run = math.exp(-(u / (0.07 + 0.05 * (1 - v) / 2)) ** 2) * smooth(-1.0, -0.4, -v) * (1 - smooth(0.7, 1.0, v))
        head = 1 - smooth(0.17, 0.24, math.hypot(u, v + 0.62))
        d = clamp(max(run, head))
        shine = math.exp(-((u + 0.05) ** 2 + (v + 0.58) ** 2) * 200)
        return (BLOOD[0] * d + 0.4 * shine * d, BLOOD[1] * d, BLOOD[2] * d, d * 0.95)
    return paint(CELL, fn)


def powder():
    n = Noise(2020, 8)
    m = Noise(2021, 16)

    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        grain = m.v(u * 14 + 30, v * 14 + 30)
        d = (1 - smooth(0.2, 0.95, r + (n.fbm(u * 2 + 5, v * 2 + 5) - 0.5) * 0.5)) * (0.55 + 0.6 * grain)
        d = smooth(0.15, 0.9, d)
        return (0.95 * d * 0.8, 0.97 * d * 0.8, 1.0 * d * 0.8, d * 0.75)
    return paint(CELL, fn)


# ============================================================================== row 3: on the ground

def splat(seed):
    """Blood splashed on the ground: a pool with a ragged edge, runs, and droplets flung round it."""
    rnd = random.Random(seed)
    n = Noise(seed, 8)
    drops = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.45, 0.9), rnd.uniform(0.03, 0.09)) for _ in range(14)]
    runs = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.35, 0.75)) for _ in range(5)]

    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        a = math.atan2(v, u)
        rag = (n.fbm(math.cos(a) * 1.5 + 3, math.sin(a) * 1.5 + 3, 4) - 0.5) * 0.35
        d = 1 - smooth(0.3, 0.36, r - rag)
        for ra, length in runs:
            da = math.atan2(math.sin(a - ra), math.cos(a - ra))
            across = abs(r * math.sin(da))
            if math.cos(da) > 0 and r < length:
                d = max(d, (1 - smooth(0.02, 0.045, across * (1 + r))) * (1 - smooth(length * 0.8, length, r)))
        for da, dr, size in drops:
            dx, dy = u - math.cos(da) * dr, v - math.sin(da) * dr
            d = max(d, 1 - smooth(size * 0.8, size, math.hypot(dx, dy)))
        dark = 0.75 + 0.25 * n.fbm(u * 3 + 9, v * 3 + 9)
        shine = math.exp(-((u + 0.08) ** 2 + (v - 0.06) ** 2) * 40) * 0.25 * d
        return (BLOOD[0] * d * dark + shine, BLOOD[1] * d * dark + shine * 0.3, BLOOD[2] * d * dark + shine * 0.3, d * 0.92)
    return paint(CELL, fn)


def frost_patch(seed):
    """Frost spreading over the ground: feathery white growth from the middle, thinning outwards."""
    n = Noise(seed, 8)
    m = Noise(seed + 9, 16)

    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        a = math.atan2(v, u)
        feathers = abs(math.sin(a * 9 + n.fbm(u * 2 + 1, v * 2 + 1) * 6)) ** 6
        grain = m.fbm(u * 6 + 4, v * 6 + 4, 3)
        reach = 0.75 + (n.fbm(math.cos(a) + 2, math.sin(a) + 2) - 0.5) * 0.5
        d = (1 - smooth(reach * 0.5, reach, r)) * (0.35 + 0.45 * grain + 0.35 * feathers * smooth(0.1, 0.6, r))
        d = smooth(0.1, 0.85, d)
        return (0.88 * d * 0.85, 0.94 * d * 0.85, 1.0 * d * 0.85, d * 0.7)
    return paint(CELL, fn)


def cracks(seed):
    """The ground cracked where spikes burst out: dark splits radiating from the middle, frost along them."""
    rnd = random.Random(seed)
    lines = []
    for k in range(rnd.randint(7, 10)):
        a = 2 * math.pi * k / 9 + rnd.uniform(-0.25, 0.25)
        x, y = 0.0, 0.0
        length = rnd.uniform(0.55, 0.95)
        steps = 6
        for s in range(steps):
            a += rnd.uniform(-0.45, 0.45)
            nx, ny = x + math.cos(a) * length / steps, y + math.sin(a) * length / steps
            lines.append((x, y, nx, ny, 1 - s / steps))
            if rnd.random() < 0.25:
                ba = a + rnd.choice((-1, 1)) * rnd.uniform(0.6, 1.0)
                lines.append((nx, ny, nx + math.cos(ba) * 0.15, ny + math.sin(ba) * 0.15, 0.4 * (1 - s / steps)))
            x, y = nx, ny

    def fn(u, v):
        dark = 0.0
        frost = 0.0
        for x0, y0, x1, y1, w in lines:
            ex, ey = x1 - x0, y1 - y0
            t = clamp(((u - x0) * ex + (v - y0) * ey) / (ex * ex + ey * ey + 1e-9))
            d = math.hypot(u - (x0 + ex * t), v - (y0 + ey * t))
            width = 0.012 + 0.03 * w
            dark = max(dark, math.exp(-(d / width) ** 2))
            frost = max(frost, math.exp(-(d / (width * 3.5)) ** 2) * 0.6)
        centre = 1 - smooth(0.05, 0.22, math.hypot(u, v))
        dark = clamp(max(dark, centre * 0.9))
        frost = clamp(frost * (1 - dark))
        light = 0.85 * frost
        return (light * 0.9, light * 0.95, light, clamp(dark * 0.85 + frost * 0.5))
    return paint(CELL, fn)


# ============================================================================== row 4

def solid():
    return Image.new("RGBA", (CELL, CELL), (255, 255, 255, 255))


def facet():
    n = Noise(4040, 8)

    def fn(u, v):
        streak = n.fbm(u * 1.5 + 2, v * 5 + 2, 3)
        edge = max(abs(u), abs(v)) ** 6
        light = 0.4 + 0.4 * streak + 0.5 * edge
        cover = 0.5 + 0.2 * streak + 0.3 * edge
        return (ICE[0] * light, ICE[1] * light, ICE[2] * light, clamp(cover))
    return paint(CELL, fn)


def ring():
    def fn(u, v):
        r = math.sqrt(u * u + v * v)
        d = math.exp(-((r - 0.78) / 0.12) ** 2)
        return mist_pixel(d, 0.7, 0.45)
    return paint(CELL, fn)


def sheet():
    img = Image.new("RGBA", (CELL * 8, CELL * 8), (0, 0, 0, 0))
    rows = [
        [lambda s=s: mist(100 + s) for s in range(8)],
        [lambda s=s: wisp(200 + s) for s in range(8)],
        [glint, crystal, lambda: shard(301), lambda: shard(302), lambda: shard(303), drop, drip, powder],
        [lambda: splat(401), lambda: splat(402), lambda: splat(403), lambda: splat(404), lambda: frost_patch(411),
         lambda: frost_patch(412), lambda: cracks(421), lambda: cracks(422)],
        [solid, facet, ring],
    ]
    for row, cells in enumerate(rows):
        for col, make in enumerate(cells):
            img.paste(make(), (col * CELL, row * CELL))
            print("  cell", row, col, flush=True)
    return img


# ============================================================================== tiles with no seam

def tile(size, fn):
    """fn(x, y) with x, y in 0..1 across the tile; painted at twice the size, each channel shrunk on its own."""
    big = size * 2
    out = []
    for j in range(big):
        for i in range(big):
            out.append(fn((i + 0.5) / big, (j + 0.5) / big))
    bands = [b.resize((size, size), Image.LANCZOS) for b in to_image(out, big).split()]
    return Image.merge("RGBA", bands)


def ice():
    """Clear blue ice: streaks running along it, small bubbles caught inside, patches frosted white."""
    streaks = Noise(5101, 4)
    cloud = Noise(5102, 4)
    fine = Noise(5103, 16)
    rnd = random.Random(5104)
    bubbles = [(rnd.random(), rnd.random(), rnd.uniform(0.003, 0.009)) for _ in range(26)]

    def fn(x, y):
        s = streaks.fbm(x * 16, y * 2, 4)            # long along v (y): along an icicle
        c = cloud.warped(x * 4, y * 4, 0.8, 4)
        f = fine.fbm(x * 16, y * 16, 2)
        frosted = smooth(0.55, 0.8, c)
        b = 0.0
        for bx, by, br in bubbles:
            dx = min(abs(x - bx), 1 - abs(x - bx))
            dy = min(abs(y - by), 1 - abs(y - by))
            d = math.hypot(dx, dy)
            # a small bubble caught in the ice: soft, brightest at its top edge where the light catches it
            if d < br * 2.0:
                b = max(b, (1 - smooth(br * 0.6, br, d)) * 0.5 + math.exp(-(((x - bx + 0.5) % 1 - 0.5 + br * 0.4) ** 2
                                                                            + ((y - by + 0.5) % 1 - 0.5 + br * 0.4) ** 2) / (br * br * 0.15)) * 0.6)
        light = 0.32 + 0.6 * smooth(0.4, 0.85, s) + 0.45 * frosted + 0.5 * b + 0.1 * f
        cover = 0.36 + 0.18 * s + 0.42 * frosted + 0.3 * b
        white = 0.3 * frosted + 0.4 * b
        r = ICE[0] * light + white * 0.5
        g = ICE[1] * light + white * 0.5
        bl = ICE[2] * light + white * 0.5
        return (clamp(r), clamp(g), clamp(bl), clamp(cover))
    return tile(128, fn)


def worley(x, y, cells, rnd_points):
    """F1 and F2 distances to the nearest feature points, wrapping round the tile."""
    gx, gy = x * cells, y * cells
    ix, iy = int(math.floor(gx)), int(math.floor(gy))
    f1 = f2 = 9.0
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            cx, cy = ix + dx, iy + dy
            px, py = rnd_points[(cx % cells, cy % cells)]
            d = math.hypot(gx - (cx + px), gy - (cy + py))
            if d < f1:
                f1, f2 = d, f1
            elif d < f2:
                f2 = d
    return f1, f2


def ice_cracks():
    rnd = random.Random(5201)
    big = {(i, j): (rnd.random(), rnd.random()) for i in range(5) for j in range(5)}
    small = {(i, j): (rnd.random(), rnd.random()) for i in range(13) for j in range(13)}
    n = Noise(5202, 8)

    def fn(x, y):
        wx = x + (n.fbm(x * 8, y * 8, 3) - 0.5) * 0.03
        wy = y + (n.fbm(x * 8 + 4, y * 8 + 4, 3) - 0.5) * 0.03
        f1, f2 = worley(wx, wy, 5, big)
        g1, g2 = worley(wx, wy, 13, small)
        main = math.exp(-((f2 - f1) / 0.045) ** 2)
        thin = math.exp(-((g2 - g1) / 0.05) ** 2) * 0.55
        d = clamp(max(main, thin))
        halo = math.exp(-((f2 - f1) / 0.16) ** 2) * 0.35
        light = clamp(d * 0.95 + halo * 0.5)
        return (light * 0.92, light * 0.97, light, clamp(d * 0.75 + halo * 0.3))
    return tile(128, fn)


def blood_run():
    """Rivulets of blood running down (v down), each with a round head where it has got to; seamless across."""
    rnd = random.Random(5301)
    runs = []
    for k in range(9):
        runs.append((k / 9 + rnd.uniform(-0.03, 0.03), rnd.uniform(0.012, 0.03), rnd.uniform(0.45, 1.0), rnd.uniform(0, 6.28)))
    n = Noise(5302, 4)

    def fn(x, y):
        d = 0.0
        for cx, w, length, phase in runs:
            wob = 0.015 * math.sin(y * 9 + phase)
            dx = min(abs(x - cx - wob), 1 - abs(x - cx - wob))
            width = w * (1.2 - 0.5 * y / length) if y < length else 0
            run = math.exp(-(dx / max(0.001, width)) ** 2) if y < length else 0.0
            head = 1 - smooth(w * 1.3, w * 1.8, math.hypot(dx, (y - length) * 0.8))
            d = max(d, run, head)
        sheen = smooth(0.0, 0.25, 0.3 - y) * 0.9          # a coat of it at the top, where it comes from
        d = clamp(max(d, sheen * (0.7 + 0.3 * n.fbm(x * 8, y * 8))))
        dark = 0.8 + 0.2 * n.fbm(x * 6 + 3, y * 6 + 3)
        return (BLOOD[0] * d * dark, BLOOD[1] * d * dark, BLOOD[2] * d * dark, d * 0.9)
    return tile(128, fn)


def main():
    files = {"frost_fx": sheet, "ice": ice, "ice_cracks": ice_cracks, "blood_run": blood_run}
    for name in sys.argv[1:] or list(files):
        img = files[name]()
        path = os.path.join(OUT, name + ".png")
        img.save(path)
        print("wrote", os.path.relpath(path))


if __name__ == "__main__":
    main()
