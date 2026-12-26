#!/usr/bin/env python3
"""
Draws the radial menu's icons from scratch: textures/gui/icons/<id>.png, 128 x 128, one per legacy and
ability (each passive ability shares its legacy's picture).

Clean line icons, drawn the way the Drones mod draws the buttons on its remote: vector shapes drawn four
times larger with Pillow, then shrunk smoothly, so every line is crisp and evenly thick. Outlines only,
never filled, each in the colour of what it shows (fire orange, ice pale blue, ...). Under every line
lies a thin dark edge, so it reads over bright sky and dark ground alike; a shape in front hides the lines
behind it, and where lines cross the front one keeps a dark gap round it.

Run:  python3 tools/gen_icons.py [names]     (needs Pillow)
      With names, only those are drawn, and 512 px copies go to build/icons_big/ as well.
      Also writes tools/icons_preview.png (not part of the mod): every icon large on sky blue and on
      dark, with its menu size in the corner.
"""
import math
import os
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/lorienlegacies/textures/gui/icons")
BIG = os.path.join(ROOT, "build/icons_big")
S = 128                 # the texture's size
SS = 4                  # drawn this many times larger, then shrunk
K = S * SS
LINE = 0.056            # a main line's width, as a share of the icon
THIN = 0.04             # a detail line's width


def rgb(h):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255)


# what each thing is drawn in
FIRE = rgb(0xFF8A2A)
FIRE_IN = rgb(0xFFC94A)
WARM = rgb(0xFFE7C4)
ICE = rgb(0x8FE3FF)
WATER = rgb(0x4FB4F0)
GOLD = rgb(0xFFC83A)
WHITE = rgb(0xF2F6FF)
BLAST = rgb(0xFF6E3C)
GHOST = rgb(0xC9DCF2)
EYE = rgb(0x7CE36A)
HEAVY = rgb(0xB094FF)
HEART = rgb(0xFF5C7A)
CLOUD = rgb(0xDCE4F0)
STORM = rgb(0xB4C0D4)
BOLT = rgb(0xFFE45A)
SUN = rgb(0xFFC83A)
BUBBLE = rgb(0x5CCBF5)
FORCE = rgb(0xD088F2)
STONE = rgb(0xC4BCCB)
PORTAL = rgb(0xA66CFF)
EDGE = (7, 9, 14)


# --------------------------------------------------------------------------- geometry (0..1, y down)

def bez(start, segs, steps=20):
    """A path of cubic Bezier curves: start, then (control 1, control 2, end) for each piece."""
    pts = [start]
    p0 = start
    for c1, c2, p1 in segs:
        for i in range(1, steps + 1):
            t = i / steps
            u = 1 - t
            pts.append((u * u * u * p0[0] + 3 * u * u * t * c1[0] + 3 * u * t * t * c2[0] + t * t * t * p1[0],
                        u * u * u * p0[1] + 3 * u * u * t * c1[1] + 3 * u * t * t * c2[1] + t * t * t * p1[1]))
        p0 = p1
    return pts


def place(pts, x, y, sx, sy=None, deg=0.0):
    """Points drawn round (0, 0) scaled, turned by deg and moved to (x, y)."""
    sy = sx if sy is None else sy
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [(x + (px * sx) * c - (py * sy) * s, y + (px * sx) * s + (py * sy) * c) for px, py in pts]


def ring(cx, cy, rx, ry=None, a0=0.0, a1=360.0, n=72):
    ry = rx if ry is None else ry
    return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def capsule(x0, y0, x1, y1, r, n=12):
    """A rounded bar from (x0, y0) to (x1, y1), r its half width."""
    a = math.atan2(y1 - y0, x1 - x0)
    pts = []
    for i in range(n + 1):
        t = a - math.pi / 2 + math.pi * i / n
        pts.append((x1 + r * math.cos(t), y1 + r * math.sin(t)))
    for i in range(n + 1):
        t = a + math.pi / 2 + math.pi * i / n
        pts.append((x0 + r * math.cos(t), y0 + r * math.sin(t)))
    return pts


def rounded(x0, y0, x1, y1, r, n=8):
    pts = []
    for cx, cy, a in ((x1 - r, y0 + r, -90), (x1 - r, y1 - r, 0), (x0 + r, y1 - r, 90), (x0 + r, y0 + r, 180)):
        for i in range(n + 1):
            t = math.radians(a + 90 * i / n)
            pts.append((cx + r * math.cos(t), cy + r * math.sin(t)))
    return pts


# --------------------------------------------------------------------------- the pen

class Icon:
    """Lines in layers, one colour each, drawn in order; a later layer sits in front."""

    def __init__(self):
        self.layers = []

    def _layer(self, colour, new):
        if new or not self.layers or self.layers[-1][0] != colour:
            self.layers.append((colour, Image.new("L", (K, K), 0)))
        return ImageDraw.Draw(self.layers[-1][1])

    def hide(self, pts):
        """Whatever is behind this closed shape is hidden by it."""
        for _, m in self.layers:
            ImageDraw.Draw(m).polygon([(x * K, y * K) for x, y in pts], fill=0)

    def line(self, pts, colour, w=LINE, closed=False, hide=False, new=False):
        if closed and hide:
            self.hide(pts)
        self._stroke(self._layer(colour, new), pts, w, closed)

    def flowing_line(self, pts, colours, w=LINE):
        """A closed line in a layer of its own whose colour flows along it through `colours` and back
        to the first: one stroke, so one dark edge, with no seams between the colours."""
        paint = Image.new("RGB", (K, K), colours[0])
        mask = Image.new("L", (K, K), 0)
        self.layers.append((paint, mask))
        pd = ImageDraw.Draw(paint)
        stops = list(colours) + [colours[0]]
        ring_pts = pts + [pts[0]]
        n = len(ring_pts) - 1
        for k in range(n):
            t = k / n * (len(stops) - 1)
            j = min(int(t), len(stops) - 2)
            c = tuple(round(a + (b - a) * (t - j)) for a, b in zip(stops[j], stops[j + 1]))
            (x0, y0), (x1, y1) = ring_pts[k], ring_pts[k + 1]
            pd.line([(x0 * K, y0 * K), (x1 * K, y1 * K)], fill=c, width=round(w * K) + 8)
        self._stroke(ImageDraw.Draw(mask), pts, w, closed=True)

    @staticmethod
    def _stroke(d, pts, w, closed):
        px = [(x * K, y * K) for x, y in pts]
        if closed:
            px = px + px[:2]
        width = max(1, round(w * K))
        d.line(px, fill=255, width=width)
        r = width / 2 - 0.5
        for x, y in px:          # round joins and ends (Pillow's own curved joints leave pinholes)
            d.ellipse([x - r, y - r, x + r, y + r], fill=255)

    def circle(self, cx, cy, r, colour, w=LINE, hide=False, new=False):
        self.line(ring(cx, cy, r), colour, w, closed=True, hide=hide, new=new)

    def dot(self, cx, cy, r, colour):
        d = self._layer(colour, False)
        d.ellipse([(cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K], fill=255)

    def outline(self, shapes, colour, w=LINE, hide=True, new=False):
        """The outline of several overlapping shapes together, as one: a hand, a cloud.
        `shapes` are functions giving a closed shape's points, shrunk inward by an amount."""
        if hide:
            for f in shapes:
                self.hide(f(0))
        band = Image.new("L", (K, K), 0)
        inside = Image.new("L", (K, K), 0)
        bd, idr = ImageDraw.Draw(band), ImageDraw.Draw(inside)
        width = max(1, round(w * K))
        for f in shapes:
            px = [(x * K, y * K) for x, y in f(0)]
            bd.line(px + px[:2], fill=255, width=width)
            for x, y in px:
                bd.ellipse([x - width / 2 + 0.5, y - width / 2 + 0.5, x + width / 2 - 0.5, y + width / 2 - 0.5], fill=255)
            idr.polygon([(x * K, y * K) for x, y in f(w / 2)], fill=255)
        self._layer(colour, new)
        m = self.layers[-1][1]
        self.layers[-1] = (colour, ImageChops.lighter(m, ImageChops.subtract(band, inside)))


def render(icon):
    out = Image.new("RGBA", (K, K), (0, 0, 0, 0))
    for colour, m in icon.layers:
        edge = m.filter(ImageFilter.GaussianBlur(7)).point(lambda v: min(255, v * 3))
        dark = Image.new("RGBA", (K, K), EDGE + (0,))
        dark.putalpha(edge.point(lambda v: v * 85 // 100))
        out = Image.alpha_composite(out, dark)
        # a layer's colour is one colour, or a picture of colours (flowing_line)
        ink = colour.convert("RGBA") if isinstance(colour, Image.Image) else Image.new("RGBA", (K, K), colour + (0,))
        ink.putalpha(m)
        out = Image.alpha_composite(out, ink)
    return out


# --------------------------------------------------------------------------- shared pictures

def flame_path(x, base, w, h, lean=0.0):
    """A flame with three tongues reaching up, the middle one tallest. (x, base): the middle of its
    foot; w, h: its size."""
    pts = bez((0.0, 0.0), [
        ((0.27, 0.0), (0.45, -0.12), (0.46, -0.34)),
        ((0.47, -0.52), (0.44, -0.66), (0.36, -0.82)),       # the right tongue's tip
        ((0.30, -0.68), (0.24, -0.58), (0.15, -0.52)),       # down into the dip
        ((0.22, -0.70), (0.16, -0.88), (0.03, -1.0)),        # the middle tongue's tip
        ((-0.01, -0.84), (-0.07, -0.64), (-0.13, -0.5)),     # down into the dip
        ((-0.22, -0.56), (-0.31, -0.62), (-0.38, -0.76)),    # the left tongue's tip
        ((-0.47, -0.56), (-0.48, -0.32), (-0.44, -0.2)),
        ((-0.38, -0.05), (-0.21, 0.0), (0.0, 0.0)),
    ])
    pts = [(px + lean * (-py) * (-py), py) for px, py in pts]
    return place(pts, x, base, w, h)


def inner_flame(x, base, w, h):
    pts = bez((0.0, 0.0), [
        ((0.17, 0.0), (0.25, -0.12), (0.24, -0.27)),
        ((0.23, -0.40), (0.13, -0.47), (0.08, -0.62)),
        ((0.03, -0.50), (-0.06, -0.45), (-0.11, -0.39)),
        ((-0.17, -0.47), (-0.17, -0.47), (-0.17, -0.47)),
        ((-0.25, -0.30), (-0.22, -0.06), (0.0, 0.0)),
    ])
    return place(pts, x, base, w, h)


def fireball_path(x, y, r):
    """A ball of fire: a round ball, its top torn into short tongues reaching up. (x, y): the ball's middle."""
    body = [(math.cos(math.radians(a)), math.sin(math.radians(a))) for a in range(200, 89, -5)]
    body += [(math.cos(math.radians(a)), math.sin(math.radians(a))) for a in range(85, -21, -5)]
    top = bez(body[-1], [
        ((0.94, -0.62), (0.84, -0.8), (0.7, -1.04)),           # the right tongue's tip
        ((0.6, -0.86), (0.48, -0.78), (0.36, -0.74)),
        ((0.36, -1.0), (0.22, -1.22), (0.02, -1.38)),          # the middle tongue's tip
        ((-0.04, -1.12), (-0.16, -0.88), (-0.3, -0.76)),
        ((-0.42, -0.84), (-0.56, -0.9), (-0.72, -1.08)),       # the left tongue's tip
        ((-0.86, -0.82), (-0.94, -0.6), body[0]),
    ])
    return place(body + top[1:-1], x, y, r)


PLAYER = [(4, 0), (12, 0), (12, 8), (16, 8), (16, 20), (12, 20), (12, 32), (4, 32), (4, 20), (0, 20), (0, 8), (4, 8)]
PLAYER_LEFT = [(8, 0), (4, 0), (4, 8), (0, 8), (0, 20), (4, 20), (4, 32), (8, 32)]
PLAYER_RIGHT = [(8, 0), (12, 0), (12, 8), (16, 8), (16, 20), (12, 20), (12, 32), (8, 32)]


def player_path(x, top, h, outline=PLAYER):
    """A player seen from the front, blocky like the game's own: head, body, arms, legs (32 pixels tall)."""
    u = h / 32
    return [(x + (px - 8) * u, top + py * u) for px, py in outline]


def player(icon, x, top, h, colour, w=LINE, hide=True):
    u = h / 32
    icon.line(player_path(x, top, h), colour, w, closed=True, hide=hide, new=True)
    if h < 0.6:
        icon.line([(x - 4 * u, top + 8 * u), (x + 4 * u, top + 8 * u)], colour, w * 0.7)
        icon.line([(x, top + 22 * u), (x, top + 32 * u)], colour, w * 0.7)
        return
    player_details(icon, x, top, h, colour, w)


def player_details(icon, x, top, h, colour, w=LINE):
    u = h / 32
    t = w * 0.7
    icon.line([(x - 4 * u, top + 8 * u), (x + 4 * u, top + 8 * u)], colour, t)          # the neck
    icon.line([(x - 4 * u, top + 9 * u), (x - 4 * u, top + 20 * u)], colour, t)         # the arms
    icon.line([(x + 4 * u, top + 9 * u), (x + 4 * u, top + 20 * u)], colour, t)
    icon.line([(x, top + 23 * u), (x, top + 32 * u)], colour, t)                         # the legs


def hand_shapes(cx, cy, s):
    """An open hand, palm towards you, fingers up; (cx, cy) the middle of the palm, s about its height."""
    def at(px, py):
        return cx + (px - 0.5) * s, cy + (py - 0.55) * s

    def palm(d):
        (x0, y0), (x1, y1) = at(0.22, 0.42), at(0.78, 0.9)
        return rounded(x0 + d, y0 + d, x1 - d, y1 - d, max(0.001, 0.14 * s - d))

    def finger(x, top):
        def f(d):
            (fx, ft), (_, fb) = at(x, top), at(x, 0.6)
            return capsule(fx, ft, fx, fb, max(0.001, 0.068 * s - d))
        return f

    def thumb(d):
        (x0, y0), (x1, y1) = at(0.3, 0.76), at(0.08, 0.5)
        return capsule(x0, y0, x1, y1, max(0.001, 0.075 * s - d))

    return [palm, finger(0.292, 0.2), finger(0.43, 0.1), finger(0.57, 0.13), finger(0.708, 0.23), thumb]


def snowflake(icon, cx, cy, r, colour, w=THIN):
    for k in range(6):
        a = math.radians(90 + 60 * k)
        ex, ey = cx + r * math.cos(a), cy - r * math.sin(a)
        icon.line([(cx, cy), (ex, ey)], colour, w)
        bx, by = cx + 0.58 * r * math.cos(a), cy - 0.58 * r * math.sin(a)
        for side in (-1, 1):
            b = a + side * math.radians(42)
            icon.line([(bx, by), (bx + 0.3 * r * math.cos(b), by - 0.3 * r * math.sin(b))], colour, w)


def crystal_path(x, base, length, width, deg=0.0):
    """An ice crystal standing on its foot at (x, base): a long six-sided prism with a pointed tip."""
    hw = width / 2
    pts = [(-hw, 0), (-hw, -length * 0.72), (0, -length), (hw, -length * 0.72), (hw, 0)]
    return place(pts, x, base, 1, 1, deg)


def crystal(icon, x, base, length, width, colour, deg=0.0, hide=True):
    pts = crystal_path(x, base, length, width, deg)
    icon.line(pts, colour, closed=True, hide=hide)
    icon.line(place([(0, -length), (0, -length * 0.25)], x, base, 1, 1, deg), colour, THIN * 0.8)


def rock_path(cx, cy, r, seed=0):
    """A rough lump of stone: a polygon with flat facets."""
    shape = [(-0.94, 0.2), (-0.56, -0.62), (0.18, -0.86), (0.86, -0.34), (0.8, 0.5), (-0.18, 0.76)]
    if seed:
        shape = [(x * (1 + 0.14 * math.sin(seed + i * 2.1)), y * (1 + 0.14 * math.cos(seed + i * 1.7))) for i, (x, y) in enumerate(shape)]
    return place(shape, cx, cy, r)


def rock(icon, cx, cy, r, colour, seed=0, cracks=True, w=LINE):
    pts = rock_path(cx, cy, r, seed)
    icon.line(pts, colour, w, closed=True, hide=True, new=True)
    if cracks:
        icon.line(place([(0.18, -0.86), (0.0, -0.42), (0.22, -0.12), (0.02, 0.3)], cx, cy, r), colour, w * 0.6)


def cloud_shapes(cx, cy, s):
    """A cloud: a flat bottom and three round puffs on top; (cx, cy) its middle, s its width."""
    def puff(px, py, pr):
        return lambda d: ring(cx + px * s, cy + py * s, max(0.001, pr * s - d))

    def base(d):
        return rounded(cx - 0.46 * s + d, cy - 0.02 * s + d, cx + 0.46 * s - d, cy + 0.24 * s - d, max(0.001, 0.13 * s - d))

    return [base, puff(-0.24, 0.04, 0.17), puff(0.02, -0.08, 0.25), puff(0.27, 0.04, 0.17)]


def bolt_path(x, y, h, deg=0.0):
    """A lightning bolt: a zigzag with sharp ends. (x, y) its middle."""
    pts = [(0.14, -0.5), (-0.2, 0.04), (0.02, 0.04), (-0.14, 0.5), (0.22, -0.08), (0.0, -0.08), (0.16, -0.5)]
    return place(pts, x, y, h, h, deg)


def heart_path(cx, cy, s):
    pts = bez((0.0, 0.42), [
        ((-0.2, 0.26), (-0.5, 0.06), (-0.5, -0.16)),
        ((-0.5, -0.4), (-0.26, -0.5), (-0.12, -0.44)),
        ((-0.04, -0.4), (0.0, -0.32), (0.0, -0.28)),
        ((0.0, -0.32), (0.04, -0.4), (0.12, -0.44)),
        ((0.26, -0.5), (0.5, -0.4), (0.5, -0.16)),
        ((0.5, 0.06), (0.2, 0.26), (0.0, 0.42)),
    ])
    return place(pts, cx, cy, s)


def wing_path(x, y, s):
    """A raised wing seen from the side: a curved leading edge, feathers fanning out along its back."""
    top = bez((0.0, 0.0), [((0.1, -0.42), (0.46, -0.62), (0.92, -0.5))])
    back = [(0.92, -0.5), (0.82, -0.34), (0.94, -0.28), (0.76, -0.12), (0.86, -0.02), (0.64, 0.08),
            (0.7, 0.2), (0.46, 0.22), (0.46, 0.34), (0.24, 0.3), (0.2, 0.4), (0.04, 0.24)]
    return place(top + back, x, y, s)


# --------------------------------------------------------------------------- the legacies

def lumen(i):
    i.line(flame_path(0.5, 0.92, 0.78, 0.84), FIRE, closed=True)
    i.line(inner_flame(0.5, 0.84, 0.62, 0.62), FIRE_IN, THIN, closed=True)


def accelix(i):
    # an arrowhead racing right (a triangle, no stem), speed lines streaming behind it
    i.line([(0.55, 0.27), (0.9, 0.5), (0.55, 0.73)], GOLD, closed=True)
    for y, x0, x1 in ((0.34, 0.2, 0.47), (0.5, 0.1, 0.47), (0.66, 0.2, 0.47)):
        i.line([(x0, y), (x1, y)], GOLD)


def avex(i):
    # a raised wing: an arched leading edge, four rounded feather tips along its back, the feathers
    # parted by lines running in to the shoulder
    wing = bez((0.16, 0.8), [
        ((0.1, 0.46), (0.38, 0.18), (0.9, 0.13)),
        ((0.84, 0.24), (0.74, 0.3), (0.64, 0.31)),
        ((0.74, 0.33), (0.82, 0.34), (0.86, 0.39)),
        ((0.8, 0.47), (0.68, 0.5), (0.58, 0.5)),
        ((0.66, 0.53), (0.73, 0.56), (0.76, 0.61)),
        ((0.7, 0.67), (0.58, 0.68), (0.48, 0.67)),
        ((0.54, 0.71), (0.58, 0.75), (0.6, 0.8)),
        ((0.5, 0.88), (0.26, 0.88), (0.16, 0.8)),
    ])
    i.line(wing, WHITE, closed=True)
    i.line(bez((0.64, 0.31), [((0.5, 0.32), (0.36, 0.38), (0.26, 0.48))]), WHITE, THIN)
    i.line(bez((0.58, 0.5), [((0.46, 0.5), (0.36, 0.54), (0.28, 0.62))]), WHITE, THIN)
    i.line(bez((0.48, 0.67), [((0.4, 0.67), (0.34, 0.7), (0.3, 0.74))]), WHITE, THIN)


def glacen(i):
    crystal(i, 0.33, 0.86, 0.5, 0.17, ICE, deg=-24)
    crystal(i, 0.67, 0.86, 0.46, 0.17, ICE, deg=24)
    crystal(i, 0.5, 0.88, 0.76, 0.2, ICE)
    i.line([(0.18, 0.88), (0.82, 0.88)], ICE)


def kinetic_detonation(i):
    # an explosion: a jagged burst with a smaller burst inside it
    def burst(r0, r1, n, turn):
        return [(0.5 + (r1 if k % 2 == 0 else r0) * math.cos(math.radians(turn + 180 * k / n)),
                 0.5 + (r1 if k % 2 == 0 else r0) * math.sin(math.radians(turn + 180 * k / n))) for k in range(2 * n)]
    i.line(burst(0.25, 0.43, 10, -90), BLAST, closed=True)
    i.line(burst(0.11, 0.2, 7, -70), FIRE_IN, THIN, closed=True)


def novis(i):
    # a player who is there and not there: drawn in dashes
    dashed_player(i, GHOST)


def dashed_player(i, colour):
    """A whole player drawn in dashes, a thin line for the neck: Novis, and Intangibility in purple."""
    pts = player_path(0.5, 0.1, 0.8)
    dashed(i, pts, colour, LINE, 0.06, 0.085)
    u = 0.8 / 32
    i.line([(0.5 - 4 * u, 0.1 + 8 * u), (0.5 + 4 * u, 0.1 + 8 * u)], colour, THIN)


def dashed(i, pts, colour, w, on, off, closed=True):
    """A dashed line along a path: dashes `on` long with gaps `off` between."""
    pts = pts + [pts[0]] if closed else pts
    pos, drawing, left, cur = 0.0, True, on, [pts[0]]
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        seg = math.hypot(x1 - x0, y1 - y0)
        t = 0.0
        while seg - t > left:
            t += left
            p = (x0 + (x1 - x0) * t / seg, y0 + (y1 - y0) * t / seg)
            if drawing:
                cur.append(p)
                i.line(cur, colour, w)
            cur = [p]
            drawing = not drawing
            left = on if drawing else off
        left -= seg - t
        if drawing:
            cur.append((x1, y1))
        else:
            cur = [(x1, y1)]
    if drawing and len(cur) > 1:
        i.line(cur, colour, w)


def noxen(i):
    # a cat's eye: an almond with a tall slit pupil
    top = bez((0.08, 0.5), [((0.26, 0.22), (0.74, 0.22), (0.92, 0.5))])
    bottom = bez((0.92, 0.5), [((0.74, 0.78), (0.26, 0.78), (0.08, 0.5))])
    i.line(top + bottom[1:], EYE, closed=True)
    i.circle(0.5, 0.5, 0.17, EYE, THIN)
    i.line([(0.5, 0.39), (0.5, 0.61)], EYE, LINE * 0.9)


def pondus(i):
    # a heavy boulder pressing down: the ground bends under it
    rock(i, 0.5, 0.44, 0.34, HEAVY, seed=3)
    i.line(bez((0.1, 0.84), [((0.3, 0.84), (0.36, 0.9), (0.5, 0.9)), ((0.64, 0.9), (0.7, 0.84), (0.9, 0.84))]), HEAVY)


def regeneras(i):
    i.line(heart_path(0.5, 0.52, 0.86), HEART, closed=True)
    i.line([(0.5, 0.36), (0.5, 0.6)], HEART, THIN)
    i.line([(0.38, 0.48), (0.62, 0.48)], HEART, THIN)


def sturma(i):
    i.outline(cloud_shapes(0.5, 0.38, 0.84), STORM)
    i.line(bolt_path(0.52, 0.7, 0.42), BOLT, closed=True, hide=True, new=True)


def submari(i):
    # a simple fish facing left, breathing out bubbles from its front (the user, 4 Dec 2026; Water Breathing shares it)
    fish = bez((0.3, 0.0), [((0.22, -0.17), (0.02, -0.19), (-0.1, 0.0)),     # over its back to the tail
                            ((-0.1, 0.0), (-0.29, -0.14), (-0.29, -0.14)),    # the tail's top fin
                            ((-0.29, -0.14), (-0.29, 0.14), (-0.29, 0.14)),
                            ((-0.29, 0.14), (-0.1, 0.0), (-0.1, 0.0)),        # the tail's bottom fin
                            ((0.02, 0.19), (0.22, 0.17), (0.3, 0.0))])        # under its belly to the mouth
    fish = place(fish, 0.57, 0.61, -1.12, 1.12)                   # mirrored: its front points left
    i.line(fish, BUBBLE, closed=True)
    i.dot(0.35, 0.56, 0.034, BUBBLE)
    for cx, cy, r in ((0.14, 0.44, 0.04), (0.16, 0.26, 0.06)):    # rising from its mouth
        i.circle(cx, cy, r, BUBBLE, THIN * 1.4)


def telekinesis(i):
    # a stone held up in the air, force wound round it
    i.line(ring(0.5, 0.5, 0.42, 0.14, a0=180, a1=360, n=40), FORCE, THIN)
    rock(i, 0.5, 0.46, 0.25, STONE, seed=5, cracks=False)
    i.line(ring(0.5, 0.5, 0.42, 0.14, a0=0, a1=180, n=40), FORCE, new=True)
    i.line([(0.3, 0.9), (0.7, 0.9)], FORCE, THIN)
    i.line([(0.38, 0.8), (0.62, 0.8)], FORCE, THIN)


def teletras(i):
    # a portal: a spiral winding in
    pts = []
    for k in range(160):
        t = k / 159
        a = math.radians(-90 + 760 * t)
        r = 0.4 * (1 - t) + 0.03
        pts.append((0.5 + r * math.cos(a), 0.5 + r * math.sin(a) * 0.98))
    i.line(pts, PORTAL)


def ximic(i):
    # infinity: no limit to the legacies (Ximic lifts the cap), drawn through the legacies' own colours
    # (the user, 4 Dec 2026): Kinetic Detonation, Lumen, Accelix, Noxen, Glacen, Submari, Teletras, Regeneras
    n = 480
    pts = []
    for k in range(n):
        t = 2 * math.pi * k / n
        d = 1 + math.sin(t) ** 2
        pts.append((0.5 + 0.4 * math.cos(t) / d, 0.5 + 0.62 * math.sin(t) * math.cos(t) / d))
    i.flowing_line(pts, [BLAST, FIRE, GOLD, EYE, ICE, WATER, PORTAL, HEART])


# --------------------------------------------------------------------------- the abilities

def icicle_path(x, base, length, width, deg=0.0):
    """An icicle standing on its thick end at (x, base), tapering to a sharp point, a little uneven along its sides."""
    hw = width / 2
    pts = bez((-hw, 0), [((-hw * 0.95, -length * 0.35), (-hw * 0.35, -length * 0.78), (0, -length)),
                         ((hw * 0.4, -length * 0.74), (hw * 0.9, -length * 0.3), (hw, 0))])
    pts += bez((hw, 0), [((hw * 0.3, length * 0.12), (-hw * 0.3, length * 0.12), (-hw, 0))], 8)[1:]
    return place(pts, x, base, 1, 1, deg)


def cryokinesis(i):
    # Iceball's, Icicles' and Ice Hands' pictures as one (26 Dec 2026), as Pyrokinesis is Lumen's: a hand wrapped in a
    # cloud of cold air, and three icicles fanned out over it, pointing up and away
    i.outline(cloud_shapes(0.5, 0.75, 0.84), ICE)
    i.outline(hand_shapes(0.5, 0.68, 0.4), WHITE, new=True)
    for x, base, deg, length in ((0.25, 0.43, -22, 0.36), (0.75, 0.43, 22, 0.36), (0.5, 0.39, 0, 0.36)):
        i.line(icicle_path(x, base, length, 0.1, deg), ICE, closed=True, hide=True, new=True)
        # a glint down one side of it
        i.line(place([(-0.016, -length * 0.3), (-0.007, -length * 0.62)], x, base, 1, 1, deg), WHITE, THIN * 0.6)


def freeze_water(i):
    # a wave frozen where it breaks: the curl turned to ice
    wave = bez((0.08, 0.86), [((0.12, 0.6), (0.24, 0.3), (0.52, 0.26)),
                              ((0.72, 0.23), (0.86, 0.36), (0.78, 0.48)),
                              ((0.72, 0.56), (0.6, 0.5), (0.62, 0.42))])
    i.line(wave, WATER)
    i.line(bez((0.3, 0.86), [((0.34, 0.66), (0.42, 0.56), (0.56, 0.6))]), WATER, THIN)
    i.line([(0.06, 0.88), (0.94, 0.88)], WATER)
    snowflake(i, 0.78, 0.74, 0.12, ICE, THIN * 0.9)


def kinetic_charge(i):
    # a pebble charged with force, sparks crackling off it
    rock(i, 0.5, 0.54, 0.27, BLAST, seed=2)
    for a in (-130, -50, 20, 160):
        ax = math.radians(a)
        pts = []
        for k, (r, side) in enumerate(((0.34, 0), (0.39, 0.09), (0.42, -0.09), (0.47, 0))):
            pts.append((0.5 + r * math.cos(ax + side), 0.54 + r * math.sin(ax + side)))
        i.line(pts, FIRE_IN, THIN, new=True)


def pyrokinesis(i):
    # Fireball's and Flaming Hands' pictures as one (23 Dec 2026): a hand engulfed in fire, the tongues rising
    # past its fingers, and a fireball hovering over it
    i.line(flame_path(0.5, 0.96, 0.7, 0.46), FIRE, closed=True)
    i.outline(hand_shapes(0.5, 0.78, 0.36), WARM, new=True)
    i.line(fireball_path(0.5, 0.27, 0.17), FIRE, closed=True, new=True)
    i.line(inner_flame(0.5, 0.39, 0.25, 0.24), FIRE_IN, THIN, closed=True)


def human_fireball(i):
    # a player inside a ball of fire
    i.line(fireball_path(0.5, 0.6, 0.34), FIRE, closed=True)
    player(i, 0.5, 0.38, 0.48, WARM, w=THIN * 1.1)


def invisibility(i):
    # a player vanishing: whole on the left, only dashes left on the right
    i.line(player_path(0.5, 0.1, 0.8, PLAYER_LEFT), GHOST)
    dashed(i, player_path(0.5, 0.1, 0.8, PLAYER_RIGHT), GHOST, LINE, 0.05, 0.085, closed=False)
    u = 0.8 / 32
    i.line([(0.5 - 4 * u, 0.1 + 8 * u), (0.5, 0.1 + 8 * u)], GHOST, THIN)
    i.line([(0.5 - 4 * u, 0.1 + 9 * u), (0.5 - 4 * u, 0.1 + 20 * u)], GHOST, THIN)


def impenetrable_skin(i):
    # a shield made of hard six-sided plates
    shield = bez((0.5, 0.08), [((0.62, 0.15), (0.74, 0.17), (0.84, 0.18)),
                               ((0.86, 0.5), (0.74, 0.76), (0.5, 0.92)),
                               ((0.26, 0.76), (0.14, 0.5), (0.16, 0.18)),
                               ((0.26, 0.17), (0.38, 0.15), (0.5, 0.08))])
    i.line(shield, HEAVY, closed=True)
    for cx, cy in ((0.5, 0.34), (0.39, 0.53), (0.61, 0.53), (0.5, 0.72)):
        i.line([(cx + 0.1 * math.cos(math.radians(60 * k)), cy + 0.1 * math.sin(math.radians(60 * k))) for k in range(6)],
               HEAVY, THIN * 0.85, closed=True)


def intangibility(i):
    # a player with nothing solid about them: in dashes like Novis, in Pondus's purple (the user, 4 Dec 2026)
    dashed_player(i, HEAVY)


def lightning(i):
    i.line(bolt_path(0.5, 0.5, 0.84), BOLT, closed=True)


def weather(i):
    # the sun coming out from behind a rain cloud, rain falling
    i.circle(0.64, 0.34, 0.15, SUN)
    for k in range(8):
        a = math.radians(-90 + 45 * k)
        i.line([(0.64 + 0.22 * math.cos(a), 0.34 + 0.22 * math.sin(a)), (0.64 + 0.29 * math.cos(a), 0.34 + 0.29 * math.sin(a))], SUN, THIN)
    i.outline(cloud_shapes(0.42, 0.54, 0.64), CLOUD, new=True)
    for x in (0.3, 0.44, 0.58):
        i.line([(x + 0.03, 0.78), (x - 0.02, 0.9)], WATER, THIN, new=True)


def push(i):
    # Pull's picture with the arrow turned round, out towards the stone (the user, 4 Dec 2026)
    force_arrow(i, towards_stone=True)


def pull(i):
    # force drawing a stone in: waves closing on a point, an arrow towards it
    force_arrow(i, towards_stone=False)


def force_arrow(i, towards_stone):
    """A point of force, two waves, a stone, and an arrow between them: Push and Pull."""
    i.circle(0.16, 0.5, 0.06, FORCE)
    for r in (0.2, 0.3):
        i.line(ring(0.42 + r, 0.5, r, a0=140, a1=220, n=16), FORCE)
    rock(i, 0.82, 0.5, 0.11, STONE, seed=4, cracks=False, w=THIN)
    if towards_stone:
        i.line([(0.36, 0.5), (0.66, 0.5)], FORCE, THIN, new=True)
        i.line([(0.58, 0.42), (0.67, 0.5), (0.58, 0.58)], FORCE, THIN)
    else:
        i.line([(0.66, 0.5), (0.36, 0.5)], FORCE, THIN, new=True)
        i.line([(0.44, 0.42), (0.35, 0.5), (0.44, 0.58)], FORCE, THIN)


def move(i):
    # a stone held by force, free to go any way: an arrow out from each of its sides (the user, 4 Dec 2026)
    rock(i, 0.5, 0.5, 0.16, STONE, seed=6, cracks=False)
    for k, (dx, dy) in enumerate(((0, -1), (1, 0), (0, 1), (-1, 0))):
        tip = (0.5 + dx * 0.41, 0.5 + dy * 0.41)
        back = (tip[0] - dx * 0.09, tip[1] - dy * 0.09)
        i.line([(0.5 + dx * 0.26, 0.5 + dy * 0.26), tip], FORCE, new=k == 0)
        i.line([(back[0] - dy * 0.08, back[1] + dx * 0.08), tip, (back[0] + dy * 0.08, back[1] - dx * 0.08)], FORCE)


def deflect(i):
    # an arrow glancing off a curved wall of force: its path in, the arrow flying back out
    i.line(ring(0.06, 0.5, 0.76, 0.62, a0=-38, a1=38, n=24), FORCE)
    dashed(i, [(0.12, 0.86), (0.7, 0.56)], STONE, THIN, 0.05, 0.07, closed=False)
    i.line([(0.7, 0.56), (0.24, 0.22)], STONE, THIN, new=True)
    i.line([(0.37, 0.24), (0.2, 0.19), (0.25, 0.36)], STONE, THIN)
    i.line([(0.62, 0.46), (0.68, 0.38)], STONE, THIN * 0.8)
    i.line([(0.66, 0.5), (0.74, 0.44)], STONE, THIN * 0.8)
    i.line([(0.66, 0.58), (0.72, 0.68)], FORCE, THIN * 0.8)
    i.line([(0.72, 0.52), (0.8, 0.52)], FORCE, THIN * 0.8)


def teleport(i):
    # a player stepping out of a portal
    i.line(ring(0.3, 0.5, 0.15, 0.38), PORTAL)
    i.line(ring(0.3, 0.5, 0.07, 0.24), PORTAL, THIN)
    player(i, 0.62, 0.14, 0.72, WHITE)


ICONS = [
    ("accelix", accelix), ("avex", avex), ("glacen", glacen), ("kinetic_detonation", kinetic_detonation),
    ("lumen", lumen), ("novis", novis), ("noxen", noxen), ("pondus", pondus), ("regeneras", regeneras),
    ("sturma", sturma), ("submari", submari), ("telekinesis", telekinesis), ("teletras", teletras), ("ximic", ximic),
    ("glacen.cryokinesis", cryokinesis), ("glacen.freeze_water", freeze_water), ("kinetic_detonation.charge", kinetic_charge),
    ("lumen.pyrokinesis", pyrokinesis), ("lumen.human_fireball", human_fireball),
    ("novis.invisibility", invisibility), ("pondus.impenetrable_skin", impenetrable_skin),
    ("pondus.intangibility", intangibility), ("sturma.lightning", lightning), ("sturma.weather", weather),
    ("telekinesis.push", push), ("telekinesis.pull", pull), ("telekinesis.move", move),
    ("telekinesis.deflect", deflect), ("teletras.teleport", teleport),
]

# abilities that show their legacy's picture: the passives, and by the user's choice (4 Dec 2026)
# Novis's and Kinetic Detonation's one ability. Their own drawings above stay in ICONS but are not
# written while they are listed here, so taking one out brings its own picture back.
SHARED = {"accelix.speed": "accelix", "avex.flight": "avex", "noxen.sight": "noxen",
          "regeneras.healing": "regeneras", "submari.breathing": "submari",
          "novis.invisibility": "novis", "kinetic_detonation.charge": "kinetic_detonation"}


def shrink(big):
    """Down to 128, inside a clear border: a smoothed GUI texture wraps at its edges, so anything
    touching one edge would show as a thin line at the opposite one."""
    small = big.resize((S - 2 * 6, S - 2 * 6), Image.LANCZOS)
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    out.paste(small, (6, 6))
    return out


def main():
    only = set(sys.argv[1:])
    os.makedirs(OUT, exist_ok=True)
    made = []
    for name, draw in ICONS:
        if (only and name not in only) or name in SHARED:
            continue
        icon = Icon()
        draw(icon)
        big = render(icon)
        img = shrink(big)
        img.save(os.path.join(OUT, name + ".png"))
        for ability, legacy in SHARED.items():
            if legacy == name:
                img.save(os.path.join(OUT, ability + ".png"))
        if only:
            os.makedirs(BIG, exist_ok=True)
            big.save(os.path.join(BIG, name + ".png"))
        made.append((name, img))

    # the contact sheet: each icon large on sky blue and on dark, at menu size in the corner
    cols, cell = 8, 168
    rows = (len(made) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell * 2, rows * cell), (0, 0, 0, 255))
    for k, (_, img) in enumerate(made):
        for half, bg in enumerate(((120, 170, 230), (24, 26, 34))):
            x, y = (k % cols) * cell + half * cols * cell, (k // cols) * cell
            sheet.paste(Image.new("RGBA", (cell, cell), bg + (255,)), (x, y))
            sheet.alpha_composite(img, (x + 4, y + 4))
            sheet.alpha_composite(img.resize((32, 32), Image.LANCZOS), (x + cell - 36, y + cell - 36))
    sheet.save(os.path.join(ROOT, "tools/icons_preview.png"))
    print("wrote %d icons" % len(made))


if __name__ == "__main__":
    main()
