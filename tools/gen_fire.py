#!/usr/bin/env python3
"""Paints Lumen's fire from scratch: the flames, the fireball, smoke, ash and molten iron.

Run from the project folder:  python3 tools/gen_fire.py [name ...]   (needs only Pillow; names pick
which files to paint, e.g. "puddle"; none paints them all)

Everything is procedural (domain-warped value noise, shaped and coloured by a fire ramp); no game art is
copied. Written into src/main/resources/assets/lorienlegacies/textures/effect/:

  fire_fx.png      1024 x 1024 (client/fire/FireRender, Flames). Its right half holds the flowing flames
                   (piece 7), 128 x 128, four across: the fireball's 16 frames (a flame, round below and
                   at its sides, rising into one tip), then the 16 frames of the fire covering a hand.
                   Its top-left quarter holds eight rows of eight 64 x 64 cells:
                     row 0  flame tongue, eight stages of one lick of flame (born, licks up, breaks off, dies)
                     row 1  fire billow, eight stages of a ball of flame (white hot, orange, red, soot)
                     row 2  free
                     row 3  smoke puff, eight stages (dense and dark to a thin wisp)
                     row 4  ash cloud, eight stages (dusty grey, thinning)
                     row 5  steam, eight stages
                     row 6  ember, glow, five ash flakes, a molten drop
                     row 7  flame wisp: eight small curls for the trail
                   Premultiplied alpha (drawn with ONE, ONE_MINUS_SRC_ALPHA): colour is light added, alpha is
                   how much of what is behind it is covered, so a flame glows and smoke darkens with one
                   blend mode.
  body_fire.png    64 x 64, the fire lying all over a body burning with Human Fireball (client/fire/BodyFire):
                   flame streaks with no seam either way, scrolled upward in game (premultiplied)
  ash_skin.png     64 x 64, the charred surface laid over a mob turning to ash (ordinary alpha)
  ash_embers.png   64 x 64, the glowing cracks in it (added light, black is nothing)
  molten.png       64 x 64, glowing molten iron laid over an iron golem as it melts (added light)
  puddle.png       128 x 128, the iron puddle's shape and surface (premultiplied, tinted in game)
  puddle_glow.png  128 x 128, the puddle's heat (added light, faded as it cools)

And the charred blocks a grown fireball leaves (piece 6), 16 x 16, into textures/block/: charred_earth,
scorched_stone, charred_log (bark), charred_log_top (the cut end), charred_planks; and ash (piece 14), the ash
that settles from what a blast burned away.

Shapes are painted at twice the size and scaled down, so edges are smooth.

Since piece 29 (2 Jan 2027, realistic fire) two parts of fire_fx.png are painted over afterwards by
tools/fire/FirePainter.java: the burning blocks' blaze (its bottom-left quarter) and the flame tongue (row 0). After
painting fire_fx.png here, always run `java tools/fire/FirePainter.java` too, or the old blaze and tongue come back.
"""
import math
import os
import random
import sys

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "lorienlegacies",
                   "textures", "effect")
CELL = 64


# ============================================================================== noise

class Noise:
    """Smooth value noise, tileable every `period` units, with fractal sums and domain warping."""

    def __init__(self, seed, period=64):
        r = random.Random(seed)
        self.p = period
        self.perm = list(range(period))
        r.shuffle(self.perm)
        self.perm += self.perm
        self.val = [r.random() for _ in range(period)]

    def v(self, x, y):
        p = self.p
        xi, yi = math.floor(x), math.floor(y)
        xf, yf = x - xi, y - yi
        xi %= p
        yi %= p
        x1, y1 = (xi + 1) % p, (yi + 1) % p
        u = xf * xf * (3 - 2 * xf)
        w = yf * yf * (3 - 2 * yf)
        perm, val = self.perm, self.val
        a = val[perm[perm[xi] + yi]]
        b = val[perm[perm[x1] + yi]]
        c = val[perm[perm[xi] + y1]]
        d = val[perm[perm[x1] + y1]]
        return (a + (b - a) * u) + ((c + (d - c) * u) - (a + (b - a) * u)) * w

    def fbm(self, x, y, octaves=4, gain=0.5):
        total, amp, norm, f = 0.0, 1.0, 0.0, 1.0
        for _ in range(octaves):
            total += self.v(x * f, y * f) * amp
            norm += amp
            amp *= gain
            f *= 2.0
        return total / norm

    def warped(self, x, y, strength=1.0, octaves=4):
        qx = self.fbm(x + 1.7, y + 9.2, 3)
        qy = self.fbm(x + 8.3, y + 2.8, 3)
        return self.fbm(x + strength * (qx - 0.5) * 4, y + strength * (qy - 0.5) * 4, octaves)


def ridged(noise, x, y, octaves=3):
    """Noise folded at its middle: sharp creases where smooth noise only rolls (piece 28's jagged edges)."""
    return 1.0 - abs(2.0 * noise.fbm(x, y, octaves) - 1.0)


def spike(x, h, top, half):
    """Distance outside one pointed flame rising from h = 0 to a needle point at h = top, half as wide as half at
    its root, its sides curving in (concave) as a flame's do towards its point. Negative inside."""
    if top <= 0.0:
        return 1.0
    k = h / top
    if k >= 1.0:
        return max(abs(x), (k - 1.0) * top)
    return abs(x) - half * (1.0 - max(0.0, k)) ** 1.45


def clamp(v, lo=0.0, hi=1.0):
    return lo if v < lo else hi if v > hi else v


def smooth(e0, e1, x):
    t = clamp((x - e0) / (e1 - e0))
    return t * t * (3 - 2 * t)


def lerp(a, b, t):
    return a + (b - a) * t


# Fire: colour by heat, like a black body: dull red, orange, yellow, nearly white.
FIRE = [(0.00, (0.00, 0.00, 0.00)), (0.12, (0.30, 0.02, 0.00)), (0.30, (0.78, 0.12, 0.01)),
        (0.50, (1.00, 0.38, 0.04)), (0.68, (1.00, 0.62, 0.14)), (0.84, (1.00, 0.84, 0.42)),
        (1.00, (1.00, 0.97, 0.84))]


def ramp(stops, t):
    t = clamp(t)
    for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
        if t <= t1:
            k = (t - t0) / (t1 - t0) if t1 > t0 else 0
            return tuple(lerp(a, b, k) for a, b in zip(c0, c1))
    return stops[-1][1]


def fire_pixel(heat, cover):
    """Premultiplied flame: colour from heat, brightness and coverage from cover. A flame covers only a
    little of what is behind it (it is mostly light), more where it is dense and hot."""
    r, g, b = ramp(FIRE, heat)
    light = cover * (0.35 + 0.9 * heat)
    a = cover * (0.18 + 0.42 * heat)
    return (r * light, g * light, b * light, a)


def to_image(pixels, size):
    img = Image.new("RGBA", (size, size))
    img.putdata([tuple(int(clamp(c) * 255 + 0.5) for c in px) for px in pixels])
    return img


def paint(size, fn):
    """fn(u, v) with u, v in -1..1 (v up) returns (r, g, b, a) in 0..1; painted at twice the size."""
    big = size * 2
    out = []
    for y in range(big):
        v = 1 - (y + 0.5) / big * 2
        for x in range(big):
            u = (x + 0.5) / big * 2 - 1
            out.append(fn(u, v))
    # each channel shrunk on its own: Pillow's RGBA resize would re-weigh colour by alpha, and these
    # colours are already premultiplied (a glow is colour with no alpha at all)
    bands = [b.resize((size, size), Image.LANCZOS) for b in to_image(out, big).split()]
    return Image.merge("RGBA", bands)


# ============================================================================== the sheet's cells

def tongue(stage):
    """One lick of flame (piece 28: sharper, pointier and jagged, one flame): a rounded root whose body narrows,
    its sides curving in, into a needle-sharp main point, with a smaller pointed fork splitting off each side of it
    partway up, all joined at the root; its edges are torn into small points. The points break away and burn out as
    the lick dies. stage 0..7."""
    a = stage / 7
    n = Noise(101 + stage)
    m = Noise(202)
    j = Noise(303)
    height = lerp(0.62, 1.55, smooth(0.0, 0.45, a)) * lerp(1.0, 0.8, smooth(0.6, 1.0, a))
    root = lerp(0.32, 0.25, a)                           # the root's radius
    base = -0.62 + 0.45 * smooth(0.55, 1.0, a)           # the root's centre; it lifts off as the lick dies
    gap = smooth(0.45, 0.85, a)                          # the points breaking away
    rise = a * 3.0
    # the two forks: how far up each splits off, how tall it is, how far it leans out (a little different each side)
    forks = ((-1.0, 0.28, 0.50, 0.15), (1.0, 0.36, 0.40, 0.12))

    def fn(u, v):
        h = (v - base) / height                          # 0 at the root's centre, 1 at the main point
        if v < base - root - 0.15 or h > 1.15:
            return (0, 0, 0, 0)
        hh = clamp(h)
        sway = (m.fbm(hh * 1.6 - rise, 3.1, 3) - 0.5) * 0.6 * hh ** 1.2
        x = u - sway
        if h < 0:
            d = math.hypot(x, v - base) - root          # the rounded root
        else:
            d = spike(x, h, 1.0, root * 1.08)
            for side, start, tall, lean in forks:
                hf = h - start
                if hf > -0.05:
                    fx = x - side * (root * 0.55 + lean * clamp(hf / tall))
                    grown = tall * (0.35 + 0.65 * smooth(0.1, 0.45, a))
                    d = min(d, spike(fx, hf, grown, root * 0.5) if hf >= 0 else abs(fx) - root * 0.5)
        # torn edges: creased noise pushes small sharp points out of the sides, more towards the top
        d -= (ridged(j, x * 5.0 + 3.0, hh * 4.0 - rise * 1.5) - 0.55) * 0.09 * (0.3 + hh)
        d -= (n.warped(x * 2.2 + 3, hh * 2.6 - rise, 1.2) - 0.5) * 0.1 * (0.4 + hh)
        cover = smooth(0.03, -0.05, d)
        if cover <= 0:
            return (0, 0, 0, 0)
        cut = 1 - gap * smooth(0.12, 0.0, abs(h - 0.55)) * 0.95
        flick = 0.7 + 0.6 * n.fbm(x * 4 + 11, hh * 5 - rise * 2, 3)
        centre = clamp(1 - abs(x) / (root + 0.05))
        heat = clamp((1 - hh * 0.85) * 0.5 + centre * 0.5 * (1 - hh * 0.6)) * flick
        heat *= lerp(1.0, 0.45, smooth(0.55, 1.0, a))
        cover *= cut * clamp(flick) * lerp(1.0, 0.5, smooth(0.7, 1.0, a))
        return fire_pixel(heat, cover)

    return paint(CELL, fn)


def billow(stage):
    """A ball of flame from an explosion: white hot and dense, then orange tongues, red, and soot."""
    a = stage / 7
    n = Noise(303 + stage)
    radius = lerp(0.5, 0.82, smooth(0, 1, a))

    def fn(u, v):
        r = math.hypot(u, v)
        lobes = n.warped(u * 1.7 + 5, v * 1.7 - a * 1.5, 1.3)
        field = (1 - r / radius) * 1.1 + (lobes - 0.5) * 1.0 + 0.22 * v * (0.5 + a)
        cover = smooth(0.0, 0.3, field)
        if cover <= 0:
            return (0, 0, 0, 0)
        swirl = n.warped(u * 2.6 + 9, v * 2.6 - a * 2, 1.5)
        heat = clamp(field * 0.75 + (swirl - 0.5) * 0.6) * lerp(1.15, 0.25, a)
        soot = smooth(0.4, 1.0, a) * (1 - heat) * 0.85
        fr, fg, fb, fa = fire_pixel(heat, cover)
        s_ = cover * soot * (0.55 + 0.4 * swirl)
        grey = 0.05
        return (fr * (1 - s_) + grey * s_, fg * (1 - s_) + grey * s_, fb * (1 - s_) + grey * s_, clamp(fa + s_ * 0.8))

    return paint(CELL, fn)


def puff(stage, seed, colour, dense, thin, grow=(0.5, 0.9)):
    """A soft cloud (smoke, ash, steam): lobed, folded, thinning with age."""
    a = stage / 7
    n = Noise(seed + stage)
    radius = lerp(grow[0], grow[1], smooth(0, 1, a))

    def fn(u, v):
        r = math.hypot(u, v)
        lobes = n.warped(u * 1.5 + 2, v * 1.5 + 4, 1.0)
        field = (1 - r / radius) * 1.0 + (lobes - 0.5) * 0.9
        cover = smooth(0.0, 0.45, field)
        if cover <= 0:
            return (0, 0, 0, 0)
        folds = n.warped(u * 2.6 + 7, v * 2.6 + 1, 1.2)
        density = cover * lerp(dense, thin, a) * (0.55 + 0.6 * folds)
        shade = 0.82 + 0.36 * (folds - 0.5) + 0.12 * v
        c = [clamp(ch * shade) for ch in colour]
        al = clamp(density)
        return (c[0] * al, c[1] * al, c[2] * al, al)

    return paint(CELL, fn)


def wisp(stage):
    """A small curl of flame left behind in the fireball's wake."""
    n = Noise(606 + stage)
    a = stage / 7

    def fn(u, v):
        x = u + (n.fbm(v * 1.5 + 4, 2.0 + stage, 3) - 0.5) * 0.9
        w = 0.28 * (1 - abs(v) ** 1.6)
        d = abs(x) - w - (n.fbm(u * 3 + 1, v * 3, 3) - 0.5) * 0.25
        cover = smooth(0.05, -0.12, d)
        if cover <= 0:
            return (0, 0, 0, 0)
        heat = clamp(0.75 - abs(v) * 0.45 + (n.fbm(u * 5, v * 5 + 9, 2) - 0.5) * 0.5) * lerp(1, 0.6, a)
        return fire_pixel(heat, cover * 0.9)

    return paint(CELL, fn)


def ember():
    def fn(u, v):
        r = math.hypot(u, v)
        core_ = smooth(0.22, 0.0, r)
        halo = smooth(0.85, 0.0, r) ** 2.2
        return (clamp(core_ + halo * 1.0), clamp(core_ * 0.95 + halo * 0.48), clamp(core_ * 0.7 + halo * 0.08),
                clamp(core_ * 0.35 + halo * 0.12))
    return paint(CELL, fn)


def glow():
    def fn(u, v):
        r = math.hypot(u, v)
        k = math.exp(-(r / 0.36) ** 2) * (1 - smooth(0.55, 1.0, r))
        return (k, k * 0.62, k * 0.22, k * 0.04)
    return paint(CELL, fn)


def flake(i):
    """A flake of ash: an irregular charred scrap, its edge a little lighter."""
    r_ = random.Random(707 + i)
    n = Noise(808 + i)
    k = r_.randint(5, 8)
    radii = [r_.uniform(0.38, 0.86) for _ in range(k)]
    rot = r_.uniform(0, math.tau)
    base = r_.uniform(0.06, 0.16)

    def fn(u, v):
        ang = (math.atan2(v, u) + rot) % math.tau
        f = ang / math.tau * k
        j = int(f) % k
        rr = lerp(radii[j], radii[(j + 1) % k], f - int(f))
        r = math.hypot(u, v)
        cover = smooth(rr + 0.04, rr - 0.04, r)
        if cover <= 0:
            return (0, 0, 0, 0)
        rim = smooth(rr - 0.22, rr, r)
        g = base + rim * 0.14 + (n.fbm(u * 4 + 2, v * 4, 2) - 0.5) * 0.08
        return (g * cover, g * 0.97 * cover, g * 0.94 * cover, cover)
    return paint(CELL, fn)


def drop():
    """A drop of molten iron, stretched as it falls."""
    def fn(u, v):
        x, y = u / 0.32, (v + 0.15) / 0.62
        r = math.hypot(x, y if y < 0 else y * 1.8)
        cover = smooth(1.0, 0.75, r)
        heat = clamp(1.1 - r * 0.8)
        fr, fg, fb, fa = fire_pixel(heat, cover)
        return (fr, fg, fb, clamp(fa + cover * 0.4))
    return paint(CELL, fn)


# ------------------------------------------------------------------ flowing flames (piece 7), 128 x 128

FLOW_CELL = 128
FLOW_FRAMES = 16


def flow(noise, x, y, t, speed, strength=1.2, octaves=4):
    """Turbulence flowing upward, looping over t in 0..1: two layers scrolled half a loop apart, each
    fading out before it jumps back (a flow map's blend), so the loop has no seam."""
    total = 0.0
    for k in (0.0, 0.5):
        phase = (t + k) % 1.0
        weight = 1.0 - abs(2.0 * phase - 1.0)
        if weight <= 0.0:
            continue
        seed = 17.0 if k else 0.0
        total += weight * noise.warped(x + seed, y - phase * speed + seed * 0.5, strength, octaves)
    return total


def torn(noise, x, y, t, speed=1.8):
    """Creased noise (ridged) flowing upward, looping over t in 0..1 as flow() does, so a loop's torn edges have no
    seam either: the small sharp points along a flame's edge, rising with it."""
    total = 0.0
    for k in (0.0, 0.5):
        phase = (t + k) % 1.0
        weight = 1.0 - abs(2.0 * phase - 1.0)
        if weight <= 0.0:
            continue
        seed = 23.0 if k else 0.0
        total += weight * ridged(noise, x + seed, y - phase * speed + seed * 0.5)
    return total


def flow_pixel(heat, cover, dense=1.0):
    """Premultiplied flame for the flowing flames: denser than fire_pixel's, so even its edges cover enough
    of a bright sky behind them to read orange rather than pink."""
    r, g, b = ramp(FIRE, heat)
    light = cover * (0.5 + 0.6 * heat)
    a = cover * dense * (0.55 + 0.4 * heat)
    return (r * light, g * light, b * light, clamp(a))


def flame_ball(frame):
    """The fireball (piece 7): one flame, round below and at its sides, rising into one tip that
    sways and flickers, the fire inside it streaming upward, white hot low in the middle. No separate
    tongues: it reads as one thing. Piece 28: its tip is a sharp point, and a smaller pointed flame licks up
    off each shoulder, rising and sinking on its own beat, joined to the one flame at its root; its upper
    edge is torn into small points. Frame 0..15 of a loop. The round part's centre is at v = -0.3, its
    radius 0.5 (Flames.BALL_ROUND_DROP, BALL_HALF)."""
    t = frame / FLOW_FRAMES
    n = Noise(707)
    e = Noise(808)
    sw = Noise(909)
    jg = Noise(1010)
    cy, rb, tip = -0.3, 0.5, 0.92
    # the shoulder licks: side, where they root (x), how tall at most, their beat's phase; they loop with the flow
    licks = [(side, 0.3, 0.5 + 0.18 * math.sin(2 * math.pi * (t + ph)), ph) for side, ph in ((-1.0, 0.0), (1.0, 0.45))]

    def fn(u, v):
        if abs(u) > 0.9 or v < -0.92:
            return (0, 0, 0, 0)
        h = clamp((v - cy) / (tip - cy))
        # the upper part sways as one: a slow lean that grows towards the tip
        sway = (flow(sw, 0.6, h * 0.9, t, 1.0, 0.6, 2) - 0.5) * 0.5 * h ** 1.6
        x = u - sway
        if v <= cy:
            d = math.hypot(x, v - cy) - rb
        else:
            # narrowing with its sides curving in, into a sharp point rather than a soft round tip
            width = rb * max(0.0, 1.0 - h) ** 1.05 * (1.0 + 0.3 * math.sin(math.pi * min(h, 0.55)))
            d = abs(x) - width
            if width <= 0.0:
                d = max(d, (v - tip) * 0.5)
            for side, at, tall, ph in licks:
                hv = v - (cy + 0.2)
                if hv > -0.1:
                    lean = 0.24 * clamp(hv / tall)
                    lx = x - side * (at + lean)
                    d = min(d, spike(lx, hv, tall, 0.15) if hv >= 0 else abs(lx) - 0.15)
        # its edge ripples with the flow, the round part hardly, the tip most, and is torn into small points up top
        edge = flow(e, x * 2.1 + 3.0, v * 2.1, t, 2.2, 1.3, 3) - 0.5
        flicker = flow(e, x * 4.5 + 11.0, v * 3.0, t, 3.5, 1.0, 2) - 0.5
        tear = torn(jg, x * 5.0 + 2.0, v * 3.0, t) - 0.55
        d -= edge * (0.05 + 0.3 * h * h) + flicker * 0.1 * h + tear * 0.08 * h
        cover = smooth(0.04, -0.06, d)
        if cover <= 0.0:
            return (0, 0, 0, 0)
        inside = clamp(-d / 0.42)
        # streaks drawn out upward, as flame is, flowing up through it
        streaks = flow(n, x * 3.4 + 7.0, v * 1.1, t, 1.8, 0.8, 4)
        heart = clamp(1.0 - math.hypot(x * 1.25, (v - cy - 0.08) * 0.95) / 0.5)   # white hot low in the middle
        heat = clamp(0.52 + 0.25 * inside * (1.0 - 0.5 * h) + 0.35 * heart + (streaks - 0.5) * 0.55 - 0.18 * h)
        cover *= clamp(0.85 + 0.4 * streaks) * (1.0 - 0.25 * h * h)
        return flow_pixel(heat, cover)

    return paint(FLOW_CELL, fn)


def flame_mantle(frame):
    """Fire covering a hand (piece 7): one rounded mass of flowing flame, dense and bright through its
    lower part (laid over the hand, it hides it), its wavy sides and its top rising into broad rounded
    flames that merge at their roots - no straight edges, no separate licks. Its bottom is round and soft.
    Piece 28: the flames along its top are sharp and pointed, tallest in the middle, each licking up and down on its
    own beat, still joined into the one mass below them, their edges torn into small points. Frame 0..15 of a loop."""
    t = frame / FLOW_FRAMES
    n = Noise(1101)
    e = Noise(1202)
    jg = Noise(1303)
    # the pointed flames on its top: where (u), how wide at the root, how tall at most, their beat's phase
    points = [(-0.48, 0.38, 0.5, 0.1), (-0.15, 0.42, 0.74, 0.6), (0.18, 0.42, 0.82, 0.3), (0.5, 0.38, 0.52, 0.8)]

    def fn(u, v):
        if abs(u) > 0.95 or v < -0.95:
            return (0, 0, 0, 0)
        # the top: a low joined crest with the pointed flames rising from it
        crest = flow(e, u * 1.3 + 4.0, 0.0, t, 1.4, 0.9, 3)
        top = -0.08 + 0.2 * (1.0 - u * u) + 0.3 * (crest - 0.45)
        for at, half, tall, ph in points:
            beat = 0.6 + 0.4 * math.sin(2 * math.pi * (t + ph))
            at += 0.05 * math.sin(2 * math.pi * (t + ph * 1.7))
            k = abs(u - at) / half
            if k < 1.0:
                top = max(top, -0.05 + tall * beat * (1.0 - k) ** 1.4)
        # the body: an egg-shaped mass, round at the bottom, its sides bulging and wavering
        wobble = (flow(n, 2.0, v * 1.6 + 5.0, t, 1.6, 0.8, 3) - 0.5) * 0.18
        bottom = math.hypot(u / 0.66, (min(v, -0.2) + 0.2) / 0.62) - 1.0
        d = max(bottom * 0.62, abs(u + wobble) - (0.62 + 0.06 * math.cos(v * 2.0)), (v - top) * 0.7)
        d -= (flow(n, u * 2.3 + 1.0, v * 2.3, t, 2.4, 1.3, 3) - 0.5) * 0.12
        d -= (torn(jg, u * 5.0 + 6.0, v * 3.0, t) - 0.55) * 0.06 * clamp(v + 0.3)
        cover = smooth(0.05, -0.09, d)
        if cover <= 0.0:
            return (0, 0, 0, 0)
        h = clamp((v + 0.82) / max(0.2, top + 0.82))
        inside = clamp(-d / 0.35)
        streaks = flow(n, u * 3.6 + 9.0, v * 1.1, t, 1.8, 0.8, 4)
        heat = clamp(0.52 + 0.4 * inside * (1.0 - 0.5 * h) + (streaks - 0.5) * 0.65 - 0.18 * h)
        cover *= clamp(0.85 + 0.4 * streaks) * (1.0 - 0.25 * h * h)
        return flow_pixel(heat, cover, 1.1 - 0.3 * h)                        # dense: it covers what it lies on

    return paint(FLOW_CELL, fn)


def blaze(frame):
    """The fire on a burning block (piece 28: one connected fire, not single tongues side by side): one wide sheet of
    flame, joined all along its body, whose top breaks into five sharp, pointed flames of different heights, each
    licking up and down on its own beat and swaying, their edges torn into small points. Its root fades in softly and
    its two sides fade out, so the blaze of the block beside it runs into it; in game it is drawn wider than its
    block. Fire streams up through it, hottest low in the middle. Frame 0..15 of a loop."""
    t = frame / FLOW_FRAMES
    n = Noise(1601)
    e = Noise(1702)
    jg = Noise(1803)
    # its flames: where (u), how wide at the root, how tall at most (v), their beat's phase
    points = [(-0.62, 0.3, 0.2, 0.0), (-0.3, 0.34, 0.72, 0.55), (0.02, 0.36, 0.92, 0.2), (0.33, 0.33, 0.6, 0.75),
              (0.64, 0.3, 0.3, 0.4)]
    body = -0.45                                          # the joined body's top

    def fn(u, v):
        if v < -0.98:
            return (0, 0, 0, 0)
        crest = flow(e, u * 1.6 + 2.0, 0.0, t, 1.2, 0.8, 3)
        top = body + 0.25 * (crest - 0.5)
        lean = 0.0
        for at, half, tall, ph in points:
            beat = 0.55 + 0.45 * math.sin(2 * math.pi * (t + ph))
            height = tall * beat - body
            hv = clamp((v - body) / max(0.05, height))
            sway = 0.09 * math.sin(2 * math.pi * (t * 2 + ph) + hv * 2.5) * hv ** 1.3
            k = abs(u - at - sway) / half
            if k < 1.0:
                tip = body + height * (1.0 - k) ** 1.6
                if tip > top:
                    top, lean = tip, hv
        d = (v - top) * 0.8
        d -= (flow(n, u * 2.4 + 5.0, v * 2.4, t, 2.4, 1.2, 3) - 0.5) * 0.1
        d -= (torn(jg, u * 5.0 + 1.0, v * 3.0, t) - 0.55) * 0.07 * clamp(v + 0.5)
        cover = smooth(0.03, -0.06, d)
        if cover <= 0.0:
            return (0, 0, 0, 0)
        cover *= smooth(-0.98, -0.72, v) * smooth(1.0, 0.8, abs(u))    # a soft root, and soft sides to meet the next
        h = clamp((v + 0.9) / 1.8)
        inside = clamp(-d / 0.3)
        streaks = flow(n, u * 3.8 + 9.0, v * 1.1, t, 1.8, 0.8, 4)
        heart = clamp(1.0 - math.hypot(u * 0.8, (v + 0.7) * 1.6))
        heat = clamp(0.5 + 0.3 * inside * (1.0 - 0.5 * h) + 0.25 * heart + (streaks - 0.5) * 0.6 - 0.2 * h)
        cover *= clamp(0.85 + 0.4 * streaks) * (1.0 - 0.25 * h * h)
        return flow_pixel(heat, cover, 1.05 - 0.1 * h)

    return paint(FLOW_CELL, fn)


def body_fire():
    """The fire lying all over a body burning with Human Fireball (piece 21): a tile of flame streaks drawn out
    upward, each swaying as a flame does and broken into licks, bright cores and redder, thinner gaps between them.
    It has no seam either way (every noise is tileable over the tile), so in game it wraps round a body part's box
    and scrolls upward without an edge. Premultiplied, 64 x 64, painted at twice the size and halved."""
    size = 64
    n = Noise(1301, period=4)
    w = Noise(1402, period=4)
    m = Noise(1503, period=4)
    big = size * 2
    px = []
    for y in range(big):
        v = (y + 0.5) / big
        for x in range(big):
            u = (x + 0.5) / big
            warp = (w.fbm(u * 4, v * 4, 3) - 0.5) * 1.6          # pushes each streak about: it sways
            streaks = n.fbm(u * 8 + warp, v * 4, 4)              # drawn out upward
            licks = m.fbm(u * 8, v * 8, 3)                       # breaks them into licks
            f = streaks * 0.7 + licks * 0.3
            heat = clamp(0.36 + (f - 0.5) * 2.1)                 # mostly orange, yellow at the cores
            cover = clamp(0.88 + (f - 0.5) * 1.4)                # the gaps deep red, still covering
            px.append(flow_pixel(heat, cover, 0.95))
    return to_image(px, big).reduce(2)                          # halved 2 x 2: the tile still meets itself


def sheet():
    """The whole sheet, 1024 x 1024: the 64-pixel cells (eight rows of eight) in its top-left quarter, the
    128-pixel flowing flames in its right half (four across, frames left to right, top to bottom: the
    fireball's 16 frames, then the hand's 16) and the burning blocks' blaze (piece 28, 16 frames) in its
    bottom-left quarter (FireRender.flow: frames 32 and on)."""
    img = Image.new("RGBA", (1024, 1024))
    for f in range(FLOW_FRAMES):
        for kind, (painter, first) in enumerate(((flame_ball, 0), (flame_mantle, FLOW_FRAMES))):
            i = first + f
            img.paste(painter(f), (512 + (i % 4) * FLOW_CELL, (i // 4) * FLOW_CELL))
        img.paste(blaze(f), ((f % 4) * FLOW_CELL, 512 + (f // 4) * FLOW_CELL))
    print("  flowing flames done")
    img.paste(cells(), (0, 0))
    return img


def cells():
    img = Image.new("RGBA", (CELL * 8, CELL * 8))
    rows = [
        [tongue(i) for i in range(8)],
        [billow(i) for i in range(8)],
        [],                                              # free (the old fireball's boil, before piece 7)
        [puff(i, 900, (0.22, 0.21, 0.20), 0.85, 0.25, (0.45, 0.92)) for i in range(8)],
        [puff(i, 950, (0.56, 0.54, 0.51), 0.75, 0.18, (0.5, 0.95)) for i in range(8)],
        [puff(i, 990, (0.95, 0.96, 0.98), 0.45, 0.05, (0.4, 0.95)) for i in range(8)],
        [ember(), glow()] + [flake(i) for i in range(5)] + [drop()],
        [wisp(i) for i in range(8)],
    ]
    for row, cells in enumerate(rows):
        for col, cell in enumerate(cells):
            img.paste(cell, (col * CELL, row * CELL))
        print("  row", row, "done")
    return img


# ============================================================================== overlays on a mob

def cells_edge(x, y, pts, size):
    """Distance to the nearest Voronoi cell edge (tileable): small along cracks."""
    best, second = 9e9, 9e9
    for px, py in pts:
        for ox in (-size, 0, size):
            for oy in (-size, 0, size):
                d = math.hypot(x - px - ox, y - py - oy)
                if d < best:
                    best, second = d, best
                elif d < second:
                    second = d
    return second - best


def ash_skin():
    """Charred ash: near-black, mottled grey, cracked into plates."""
    size = 64
    n = Noise(1111, 16)
    r_ = random.Random(1212)
    pts = [(r_.uniform(0, size), r_.uniform(0, size)) for _ in range(26)]
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            mott = n.fbm(x / 8, y / 8, 4)
            crack = smooth(0.0, 2.2, cells_edge(x + 0.5, y + 0.5, pts, size))
            grain = r_.random()
            g = 0.07 + mott * 0.16 + (grain - 0.5) * 0.05
            g = g * (0.35 + 0.65 * crack)
            if grain > 0.985:
                g += 0.18                                   # pale specks of fine ash
            px[x, y] = (int(clamp(g) * 255), int(clamp(g * 0.97) * 255), int(clamp(g * 0.93) * 255), 255)
    return img


def ash_embers():
    """The last heat in the cracks of the ash: glowing lines, brightest where cracks meet."""
    size = 64
    n = Noise(1313, 16)
    r_ = random.Random(1212)                                # the same cracks as ash_skin
    pts = [(r_.uniform(0, size), r_.uniform(0, size)) for _ in range(26)]
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            e = cells_edge(x + 0.5, y + 0.5, pts, size)
            line = smooth(1.6, 0.0, e)
            heat = line * (0.45 + 0.75 * n.fbm(x / 6 + 3, y / 6, 3))
            r, g, b = ramp(FIRE, clamp(heat * 0.95))
            k = clamp(heat * 1.2)
            px[x, y] = (int(r * k * 255), int(g * k * 255), int(b * k * 255), 255)
    return img


def molten():
    """Molten iron: a glowing flow with darker cooling skin drifting on it."""
    size = 64
    n = Noise(1414, 16)
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            flow = n.warped(x / 10, y / 10, 1.4, 4)
            skin = smooth(0.58, 0.75, flow)
            heat = clamp(0.74 - skin * 0.5 + (n.fbm(x / 4, y / 4 + 5, 2) - 0.5) * 0.28)
            r, g, b = ramp(FIRE, heat)
            px[x, y] = (int(r * 255), int(g * 255), int(b * 255), 255)
    return img


def puddle():
    """The iron puddle: an irregular splash, rippled surface, a thicker rim. Grey; tinted in game."""
    size = 128
    n = Noise(1515)
    shape = Noise(1616)

    def edge_r(ang):
        return 0.80 + (shape.fbm(math.cos(ang) * 1.3 + 4, math.sin(ang) * 1.3 + 4, 4) - 0.5) * 0.55

    def fn(u, v):
        r = math.hypot(u, v)
        ang = math.atan2(v, u)
        er = edge_r(ang)
        blob = 0.0
        for cx, cy, cr in ((0.66, 0.5, 0.12), (-0.62, -0.58, 0.09)):
            blob = max(blob, smooth(cr + 0.02, cr - 0.02, math.hypot(u - cx, v - cy)))
        cover = max(smooth(er + 0.02, er - 0.03, r), blob)
        if cover <= 0:
            return (0, 0, 0, 0)
        rim = smooth(er - 0.16, er - 0.02, r)
        ripple = n.warped(u * 2.5 + 1, v * 2.5 + 3, 1.2, 4)
        g = 0.42 + (ripple - 0.5) * 0.3 + rim * 0.16
        return (g * cover, g * cover, g * 1.02 * cover, cover)            # premultiplied, like the sheet

    return paint(size, fn)


def puddle_glow():
    """The puddle's heat: hottest in the middle and in the flowing seams, crust cooling first at the rim."""
    size = 128
    n = Noise(1515)
    shape = Noise(1616)

    def fn(u, v):
        r = math.hypot(u, v)
        ang = math.atan2(v, u)
        er = 0.80 + (shape.fbm(math.cos(ang) * 1.3 + 4, math.sin(ang) * 1.3 + 4, 4) - 0.5) * 0.55
        cover = smooth(er + 0.02, er - 0.05, r)
        if cover <= 0:
            return (0, 0, 0, 0)
        ripple = n.warped(u * 2.5 + 1, v * 2.5 + 3, 1.2, 4)
        heat = clamp((1 - r / er) * 0.6 + 0.35 + (0.5 - abs(ripple - 0.5)) * 0.5 - 0.15)
        r_, g_, b_ = ramp(FIRE, heat)
        k = cover * clamp(heat * 1.1)
        return (r_ * k, g_ * k, b_ * k, 0.0)

    return paint(size, fn)


# ============================================================================== charred blocks (piece 6)
# 16 x 16 block textures, one texel per pixel, tiling seamlessly (the noise repeats every 16 pixels).

BLOCK = 16


def block_image(fn):
    img = Image.new("RGBA", (BLOCK, BLOCK))
    px = img.load()
    for y in range(BLOCK):
        for x in range(BLOCK):
            r, g, b = fn(x, y)
            px[x, y] = (int(clamp(r) * 255 + 0.5), int(clamp(g) * 255 + 0.5), int(clamp(b) * 255 + 0.5), 255)
    return img


def charred_earth():
    """Burned soil: near-black crumbs, darker pits, pale flecks of ash."""
    n = Noise(2101, 4)
    m = Noise(2102, 8)
    r_ = random.Random(2103)
    grain = [[r_.random() for _ in range(BLOCK)] for _ in range(BLOCK)]

    def fn(x, y):
        clump = n.fbm(x / 4, y / 4, 2)
        fine = m.fbm(x / 2, y / 2, 2)
        g = 0.085 + clump * 0.11 + (fine - 0.5) * 0.07 + (grain[y][x] - 0.5) * 0.04
        if grain[y][x] > 0.93:
            g = 0.30 + (grain[y][x] - 0.93) * 2.0           # flecks of grey ash
        elif grain[y][x] < 0.07:
            g *= 0.45                                       # pits
        return g * 1.05, g * 0.97, g * 0.92                  # a touch of warm brown in the black

    return block_image(fn)


def ash():
    """Ash settled from what burned away (piece 14): soft pale grey powder, darker grey crumbs, a few black bits of char."""
    n = Noise(2301, 4)
    m = Noise(2302, 8)
    r_ = random.Random(2303)
    grain = [[r_.random() for _ in range(BLOCK)] for _ in range(BLOCK)]

    def fn(x, y):
        drift = n.fbm(x / 4, y / 4, 2)
        fine = m.fbm(x / 2, y / 2, 2)
        g = 0.50 + (drift - 0.5) * 0.16 + (fine - 0.5) * 0.08 + (grain[y][x] - 0.5) * 0.06
        if grain[y][x] > 0.95:
            g = 0.66                                        # pale specks
        elif grain[y][x] < 0.05:
            g = 0.16                                        # bits of char
        elif grain[y][x] < 0.14:
            g -= 0.12                                       # darker crumbs
        return g * 0.99, g * 0.98, g * 0.97

    return block_image(fn)


def scorched_stone():
    """Stone blackened by fire: soot over most of it, grey stone showing in a few worn spots, cracks."""
    soot = Noise(2201, 8)
    stone = Noise(2202, 8)
    r_ = random.Random(2203)
    grain = [[r_.random() for _ in range(BLOCK)] for _ in range(BLOCK)]
    pts = [(r_.uniform(0, BLOCK), r_.uniform(0, BLOCK)) for _ in range(6)]

    def fn(x, y):
        rock = 0.42 + (stone.fbm(x / 2, y / 2, 3) - 0.5) * 0.24 + (grain[y][x] - 0.5) * 0.07
        cover = smooth(0.40, 0.55, soot.warped(x / 2 + 0.3, y / 2 + 0.7, 0.8, 3))
        black = 0.10 + (stone.fbm(x / 2 + 4, y / 2, 2) - 0.5) * 0.06 + (grain[y][x] - 0.5) * 0.04
        g = lerp(rock, black, cover)
        if cells_edge(x + 0.5, y + 0.5, pts, BLOCK) < 0.5:
            g *= 0.5
        return g, g * 0.985, g * 0.97

    return block_image(fn)


def charred_log():
    """Charred bark: alligator char, the wood cracked into plates (wider than tall, the cracks across the
    grain the deepest), each plate's upper edge catching a dull sheen."""
    n = Noise(2301, 8)
    r_ = random.Random(2302)
    pts = [(r_.uniform(0, BLOCK), r_.uniform(0, BLOCK)) for _ in range(12)]
    shade = [r_.uniform(-0.025, 0.03) for _ in pts]

    def nearest(x, y):
        best, second, which = 9e9, 9e9, 0
        for i, (px_, py_) in enumerate(pts):
            for ox in (-BLOCK, 0, BLOCK):
                for oy in (-BLOCK, 0, BLOCK):
                    d = math.hypot((x - px_ - ox) * 0.75, (y - py_ - oy) * 1.5)   # plates wider than tall
                    if d < best:
                        best, second, which = d, best, i
                    elif d < second:
                        second = d
        return second - best, which

    def fn(x, y):
        edge, cell = nearest(x + 0.5, y + 0.5)
        if edge < 0.7:
            g = 0.02
            return g * 1.7, g, g * 0.8                       # a little red-brown deep in the cracks
        above, cell_above = nearest(x + 0.5, y - 0.5)
        g = 0.095 + shade[cell] + (n.fbm(x / 2, y / 2, 2) - 0.5) * 0.04
        if above < 0.7 or cell_above != cell:
            g += 0.06                                        # the sheen on each plate's upper edge
        return g, g * 0.98, g * 1.04                         # charcoal is faintly blue-grey

    return block_image(fn)


def charred_log_top():
    """The cut end of a charred log: dark rings, cracks running out from the heart, a rim of char."""
    n = Noise(2401, 8)
    r_ = random.Random(2402)
    spokes = [r_.uniform(0, math.tau) for _ in range(5)]

    def fn(x, y):
        cx, cy = x + 0.5 - 8.0, y + 0.5 - 8.0
        r = max(abs(cx), abs(cy)) + 0.35 * min(abs(cx), abs(cy))     # rings rounded off a square, like a log
        if x in (0, 15) or y in (0, 15):
            g = 0.05 + (n.fbm(x / 2, y / 2, 2) - 0.5) * 0.04           # the charred bark rim
            return g, g, g * 1.04
        ring = 0.5 + 0.5 * math.cos(r * 2.2)
        g = 0.16 - r * 0.009 + ring * 0.05 + (n.fbm(x / 2, y / 2, 2) - 0.5) * 0.05
        ang = math.atan2(cy, cx)
        for s in spokes:
            d = abs((ang - s + math.pi) % math.tau - math.pi) * r
            if d < 0.5 and r > 1.5:
                g = 0.03
        return g * 1.18, g * 1.0, g * 0.86                    # brown-black wood under the char

    return block_image(fn)


def charred_planks():
    """Planks burned black: four boards, dark seams, the grain showing faintly, cracks across."""
    n = Noise(2501, 8)
    r_ = random.Random(2502)
    joints = [r_.randrange(2, 14) for _ in range(4)]
    cracks = {(r_.randrange(0, 16), r_.randrange(0, 16)) for _ in range(7)}

    def fn(x, y):
        board = y // 4
        if y % 4 == 3:
            g = 0.03                                          # the seam under each board
            return g, g, g
        if x == joints[board]:
            g = 0.035                                         # where one board ends and the next starts
            return g, g, g
        grain = 0.5 + 0.5 * math.sin(x * 1.3 + board * 2.0 + n.fbm(x / 4, y, 2) * 5.0)
        g = 0.09 + grain * 0.045 + (n.fbm(x / 2, y / 2, 2) - 0.5) * 0.04
        if y % 4 == 0:
            g += 0.03                                         # the upper edge of a board catches the light
        if (x, y) in cracks:
            g = 0.03
        return g * 1.08, g, g * 0.95

    return block_image(fn)


BLOCK_OUT = os.path.join(os.path.dirname(OUT), "block")


def save(img, name):
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, name)
    img.save(path)
    print("wrote", os.path.relpath(path))


def save_block(img, name):
    os.makedirs(BLOCK_OUT, exist_ok=True)
    path = os.path.join(BLOCK_OUT, name)
    img.save(path)
    print("wrote", os.path.relpath(path))


def main():
    files = {"fire_fx": sheet, "body_fire": body_fire, "ash_skin": ash_skin, "ash_embers": ash_embers, "molten": molten, "puddle": puddle,
             "puddle_glow": puddle_glow}
    blocks = {"charred_earth": charred_earth, "scorched_stone": scorched_stone, "charred_log": charred_log, "ash": ash,
              "charred_log_top": charred_log_top, "charred_planks": charred_planks}
    wanted = sys.argv[1:] or list(files) + list(blocks)
    for name in wanted:
        if name in blocks:
            save_block(blocks[name](), name + ".png")
        else:
            save(files[name](), name + ".png")


if __name__ == "__main__":
    main()
