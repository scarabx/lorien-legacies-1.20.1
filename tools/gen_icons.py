#!/usr/bin/env python3
"""Draws the radial menu's icons from scratch: one for every legacy and every ability.

Run from the project folder:  python3 tools/gen_icons.py
Writes src/main/resources/assets/lorienlegacies/textures/gui/icons/<id>.png (128x128), named by the
legacy's or ability's id. Each icon is built from shapes: soft gradients lit from the top left, a gentle
bevel, and a dark outline of its own (no frame around it). Drawn at 512x512 and scaled down for smooth
edges. Also writes a contact sheet to tools/icons_preview.png (not part of the mod) to look at them all.
"""
import math
import os

from PIL import Image, ImageChops, ImageDraw, ImageFilter

S = 512           # working size
OUT = 128         # texture size
C = S / 2
HERE = os.path.dirname(__file__)
OUT_DIR = os.path.join(HERE, "..", "src", "main", "resources", "assets", "lorienlegacies", "textures", "gui", "icons")


# ============================================================================ colour helpers
def rgb(h):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255)


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def light(c, t):
    return mix(c, (255, 255, 255), t)


def dark(c, t):
    return mix(c, (0, 0, 0), t)


# ============================================================================ masks
def mask(draw):
    m = Image.new("L", (S, S), 0)
    draw(ImageDraw.Draw(m))
    return m


def union(*ms):
    out = ms[0]
    for m in ms[1:]:
        out = ImageChops.lighter(out, m)
    return out


def minus(a, b):
    return ImageChops.subtract(a, b)


def intersect(a, b):
    return ImageChops.multiply(a, b)


def grow(m, px):
    """The mask, grown outward by about px (soft blur, then cut)."""
    blurred = m.filter(ImageFilter.GaussianBlur(px * 0.55))
    return blurred.point(lambda v: 255 if v > 12 else int(v * 255 / 12))


def shift(m, dx, dy):
    return ImageChops.offset(m, dx, dy)


def rotated(m, deg, centre=(C, C)):
    return m.rotate(deg, resample=Image.BICUBIC, center=centre)


def scaled_alpha(m, a):
    return m.point(lambda v: int(v * a))


# ============================================================================ shapes (all return masks)
def circle(cx, cy, r):
    return mask(lambda d: d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=255))


def ellipse(x0, y0, x1, y1):
    return mask(lambda d: d.ellipse((x0, y0, x1, y1), fill=255))


def poly(points):
    return mask(lambda d: d.polygon(points, fill=255))


def rrect(x0, y0, x1, y1, r):
    return mask(lambda d: d.rounded_rectangle((x0, y0, x1, y1), r, fill=255))


def line(points, width):
    def draw(d):
        d.line(points, fill=255, width=width, joint="curve")
        r = width / 2
        for x, y in (points[0], points[-1]):
            d.ellipse((x - r, y - r, x + r, y + r), fill=255)
    return mask(draw)


def bezier(p0, p1, p2, steps=24):
    return [((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0],
             (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1])
            for t in (i / steps for i in range(steps + 1))]


def flame(cx, base, height, width, lean=0.0):
    """A teardrop flame: round at the bottom, curling to a point."""
    r = width / 2
    body = circle(cx, base - r, r)
    tip = (cx + lean, base - height)
    left = bezier((cx - r, base - r), (cx - r * 0.95, base - height * 0.55), tip)
    right = bezier(tip, (cx + r * 0.95 + lean * 0.3, base - height * 0.5), (cx + r, base - r))
    return union(body, poly(left + right))


def star(cx, cy, points, outer, inner, turn=0.0):
    pts = []
    for i in range(points * 2):
        a = math.pi * i / points + turn - math.pi / 2
        rad = outer if i % 2 == 0 else inner
        pts.append((cx + math.cos(a) * rad, cy + math.sin(a) * rad))
    return poly(pts)


def arrow(x0, y0, x1, y1, width, head):
    ang = math.atan2(y1 - y0, x1 - x0)
    bx, by = x1 - math.cos(ang) * head, y1 - math.sin(ang) * head
    shaft = line([(x0, y0), (bx, by)], width)
    px, py = -math.sin(ang), math.cos(ang)
    tip = poly([(x1, y1), (bx + px * head * 0.75, by + py * head * 0.75), (bx - px * head * 0.75, by - py * head * 0.75)])
    return union(shaft, tip)


def bust(cx, top, size):
    """A head and shoulders, like a person seen from the front."""
    head = circle(cx, top + size * 0.24, size * 0.2)
    shoulders = ellipse(cx - size * 0.42, top + size * 0.5, cx + size * 0.42, top + size * 1.25)
    cut = mask(lambda d: d.rectangle((0, top + size, S, S), fill=255))
    return union(head, minus(shoulders, cut))


def fist(cx, top, size):
    """A raised fist seen from the front: forearm, the four knuckles, and the thumb across them."""
    w = size * 0.62
    arm = rrect(cx - w * 0.36, top + size * 0.55, cx + w * 0.36, top + size * 1.05, size * 0.06)
    hand = rrect(cx - w / 2, top + size * 0.12, cx + w / 2, top + size * 0.62, size * 0.12)
    knuckles = [circle(cx - w / 2 + w * (i + 0.5) / 4, top + size * 0.14, w * 0.13) for i in range(4)]
    return union(arm, hand, *knuckles)


def fist_details(cx, top, size):
    """The lines between the fingers and the thumb, drawn on the fist."""
    w = size * 0.62
    lines = [line([(cx - w / 2 + w * i / 4, top + size * 0.1), (cx - w / 2 + w * i / 4, top + size * 0.34)], int(size * 0.025)) for i in (1, 2, 3)]
    thumb = line([(cx - w * 0.42, top + size * 0.42), (cx + w * 0.18, top + size * 0.36)], int(size * 0.05))
    return union(*lines, thumb)


def cloud(cx, cy, w):
    parts = [circle(cx - w * 0.25, cy + w * 0.02, w * 0.2), circle(cx + w * 0.02, cy - w * 0.1, w * 0.27),
             circle(cx + w * 0.28, cy + w * 0.04, w * 0.18), rrect(cx - w * 0.45, cy, cx + w * 0.46, cy + w * 0.22, w * 0.11)]
    return union(*parts)


def bolt(cx, cy, size):
    s = size / 400
    pts = [(40, -200), (-90, 30), (-5, 30), (-60, 200), (95, -45), (10, -45), (70, -200)]
    return poly([(cx + x * s, cy + y * s) for x, y in pts])


def eye_shape(cx, cy, w, h):
    r = (w * w / 4 + h * h / 4) / h
    return intersect(circle(cx, cy - h / 2 + r, r), circle(cx, cy + h / 2 - r, r))


def cube(cx, cy, size):
    """An isometric cube: top, left and right faces as separate masks."""
    s = size / 2
    h = s * 0.58
    top = poly([(cx, cy - s), (cx + s, cy - s + h), (cx, cy - s + 2 * h), (cx - s, cy - s + h)])
    left = poly([(cx - s, cy - s + h), (cx, cy - s + 2 * h), (cx, cy + s), (cx - s, cy + s - h)])
    right = poly([(cx + s, cy - s + h), (cx, cy - s + 2 * h), (cx, cy + s), (cx + s, cy + s - h)])
    return top, left, right


def heart(cx, cy, size):
    r = size * 0.27
    return union(circle(cx - r * 0.92, cy - r * 0.35, r), circle(cx + r * 0.92, cy - r * 0.35, r),
                 poly([(cx - r * 1.83, cy - r * 0.1), (cx + r * 1.83, cy - r * 0.1), (cx, cy + size * 0.55)]))


def shield(cx, cy, size):
    w, h = size * 0.42, size * 0.5
    left = bezier((cx - w, cy - h * 0.35), (cx - w * 0.95, cy + h * 0.55), (cx, cy + h))
    right = bezier((cx, cy + h), (cx + w * 0.95, cy + h * 0.55), (cx + w, cy - h * 0.35))
    top = bezier((cx + w, cy - h * 0.35), (cx, cy - h * 0.75), (cx - w, cy - h * 0.35))
    return poly(left + right + top)


def spiral(cx, cy, r0, r1, turns, width):
    pts = []
    steps = 140
    for i in range(steps + 1):
        t = i / steps
        a = t * turns * 2 * math.pi
        rad = r0 + (r1 - r0) * t
        pts.append((cx + math.cos(a) * rad, cy + math.sin(a) * rad))
    return line(pts, width)


def ring(cx, cy, rx, ry, thickness):
    return minus(ellipse(cx - rx, cy - ry, cx + rx, cy + ry),
                 ellipse(cx - rx + thickness, cy - ry + thickness * ry / rx, cx + rx - thickness, cy + ry - thickness * ry / rx))


def feather(jx, jy, length, width, angle_deg):
    """One long feather from the wing joint, as a pointed ellipse turned by angle."""
    m = mask(lambda d: d.ellipse((jx, jy - width / 2, jx + length, jy + width / 2), fill=255))
    tip = poly([(jx + length * 0.7, jy - width / 2), (jx + length * 1.12, jy), (jx + length * 0.7, jy + width / 2)])
    return rotated(union(m, tip), angle_deg, (jx, jy))


# ============================================================================ painting
class Icon:
    """Parts painted back to front; one dark outline around all of them; details on top."""

    def __init__(self):
        self.parts = []
        self.details = []
        self.glows = []

    def part(self, m, colour, lit=0.45, shade=0.45, bevel=True, alpha=1.0, outline=True):
        self.parts.append((m, rgb(colour) if isinstance(colour, int) else colour, lit, shade, bevel, alpha, outline))
        return self

    def detail(self, m, colour, alpha=1.0):
        self.details.append((m, rgb(colour) if isinstance(colour, int) else colour, alpha))
        return self

    def glow(self, m, colour, alpha=0.55, radius=22):
        self.glows.append((m, rgb(colour) if isinstance(colour, int) else colour, alpha, radius))
        return self

    def render(self, ink):
        canvas = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        for m, colour, alpha, radius in self.glows:
            soft = scaled_alpha(m.filter(ImageFilter.GaussianBlur(radius)), alpha)
            canvas.alpha_composite(solid(colour, soft))
        outlined = [p[0] for p in self.parts if p[6]]
        if outlined:
            silhouette = union(*outlined)
            canvas.alpha_composite(solid(ink, grow(silhouette, 15)))
        for m, colour, lit, shade, bevel, alpha, _ in self.parts:
            canvas.alpha_composite(shaded(m, colour, lit, shade, bevel, alpha))
        for m, colour, alpha in self.details:
            canvas.alpha_composite(solid(colour, scaled_alpha(m, alpha)))
        # a clear border all round: nothing may touch the edge, or the game's smoothing wraps it round
        inner = int(OUT * 0.9)
        icon = Image.new("RGBA", (OUT, OUT), (0, 0, 0, 0))
        icon.alpha_composite(canvas.resize((inner, inner), Image.LANCZOS), ((OUT - inner) // 2, (OUT - inner) // 2))
        return icon


def solid(colour, m):
    layer = Image.new("RGBA", (S, S), colour + (255,))
    layer.putalpha(m)
    return layer


def shaded(m, colour, lit, shade, bevel, alpha):
    """A gradient lit from the top left, with a soft bevel along the edges."""
    x0, y0, x1, y1 = m.getbbox() or (0, 0, S, S)
    w, h = max(1, x1 - x0), max(1, y1 - y0)
    down = Image.linear_gradient("L").resize((w, h))                 # 0 at the top, 255 at the bottom
    across = Image.linear_gradient("L").rotate(90).resize((w, h))    # 0 at the left, 255 at the right
    t = Image.new("L", (S, S), 0)
    t.paste(ImageChops.add(down, across, scale=2.0), (x0, y0))
    layer = Image.composite(Image.new("RGB", (S, S), dark(colour, shade)),
                            Image.new("RGB", (S, S), light(colour, lit)), t).convert("RGBA")
    layer.putalpha(scaled_alpha(m, alpha))
    if bevel:
        hi = intersect(minus(m, shift(m, 12, 12)), m)
        lo = intersect(minus(m, shift(m, -12, -12)), m)
        layer.alpha_composite(solid((255, 255, 255), scaled_alpha(hi.filter(ImageFilter.GaussianBlur(4)), 0.32 * alpha)))
        layer.alpha_composite(solid((0, 0, 0), scaled_alpha(lo.filter(ImageFilter.GaussianBlur(4)), 0.28 * alpha)))
    return layer


def ink_of(colour):
    return mix(rgb(colour), (6, 8, 14), 0.86)


# ============================================================================ the icons
def accelix():
    i = Icon()
    gold = 0xFFD447
    for y, x0, w in [(176, 70, 26), (256, 40, 30), (336, 70, 26)]:
        i.part(line([(x0, y), (x0 + 150, y)], w), 0xFFF0B0, lit=0.3, shade=0.3)
    i.part(poly([(220, 110), (300, 110), (440, 256), (300, 402), (220, 402), (350, 256)]), gold)
    return i.render(ink_of(gold))


def avex():
    """A wing: long flight feathers fanning out under a curved leading edge."""
    i = Icon()
    jx, jy = 110, 330
    shades = [0x9FDCFF, 0xB8E6FF, 0xCDEEFF, 0xDFF5FF, 0xEEFAFF]
    for k, (length, width, ang) in enumerate([(300, 64, -12), (330, 66, 4), (350, 68, 20), (350, 70, 36), (320, 74, 52)]):
        i.part(feather(jx, jy, length, width, ang), shades[k], lit=0.45, shade=0.35)
    covert = poly(bezier((jx - 20, jy + 10), (170, 120), (400, 60)) + bezier((400, 60), (240, 200), (jx + 60, jy + 30)))
    i.part(covert, 0xFFFFFF, lit=0.2, shade=0.3)
    for ang in (12, 28, 44):
        a = math.radians(-ang)
        i.detail(line([(jx + 110 * math.cos(a), jy + 110 * math.sin(a)), (jx + 300 * math.cos(a), jy + 300 * math.sin(a))], 6), 0x6FA8D0, 0.6)
    return i.render(ink_of(0x5FA0D8))


def glacen():
    i = Icon()
    ice = 0xBFEFFF
    arms = []
    for k in range(6):
        a = math.radians(60 * k - 90)
        ex, ey = C + math.cos(a) * 200, C + math.sin(a) * 200
        arms.append(line([(C, C), (ex, ey)], 40))
        for side in (-1, 1):
            b = a + side * math.radians(42)
            sx, sy = C + math.cos(a) * 120, C + math.sin(a) * 120
            arms.append(line([(sx, sy), (sx + math.cos(b) * 70, sy + math.sin(b) * 70)], 28))
    i.part(union(*arms), ice, lit=0.4, shade=0.45)
    i.part(star(C, C, 6, 70, 46, math.radians(30)), 0xE8FBFF, lit=0.3, shade=0.3)
    return i.render(ink_of(0x3F8FC8))


def kinetic_detonation():
    i = Icon()
    i.glow(circle(C, C, 150), 0xFF8A3D, 0.5, 30)
    i.part(star(C, C, 10, 215, 120, 0.12), 0xFF6A3D, lit=0.35, shade=0.45)
    i.part(star(C, C, 8, 140, 80, 0.3), 0xFFC94A, lit=0.4, shade=0.3, bevel=False)
    i.part(circle(C, C, 55), 0xFFF6C8, lit=0.2, shade=0.2, bevel=False)
    return i.render(ink_of(0xC23A1C))


def kinetic_charge():
    i = Icon()
    rock = poly([(140, 170), (250, 100), (380, 140), (420, 280), (350, 410), (190, 420), (100, 300)])
    i.glow(rock, 0xFF7A2E, 0.6, 26)
    i.part(rock, 0x8A7B6E, lit=0.45, shade=0.55)
    cracks = union(line([(250, 110), (240, 210), (300, 270), (280, 400)], 16), line([(240, 210), (150, 250)], 12),
                   line([(300, 270), (390, 250)], 12))
    i.detail(cracks.filter(ImageFilter.GaussianBlur(7)), 0xFF8A2E, 0.9)
    i.detail(cracks, 0xFFE08A)
    return i.render(ink_of(0x4A3A2E))


def lumen():
    i = Icon()
    i.glow(flame(C, 440, 390, 260), 0xFF7A1E, 0.45, 28)
    i.part(flame(C + 10, 450, 400, 270, -30), 0xFF7A1E, lit=0.35, shade=0.45)
    i.part(flame(C + 5, 440, 270, 170, 10), 0xFFC23A, lit=0.4, shade=0.25, bevel=False)
    i.part(flame(C, 430, 150, 96, -5), 0xFFF3B8, lit=0.2, shade=0.1, bevel=False)
    return i.render(ink_of(0xB2440E))


def fireball():
    i = Icon()
    tail = rotated(flame(C, 470, 420, 300, 0), 45)
    i.glow(circle(330, 330, 130), 0xFF7A1E, 0.55, 30)
    i.part(tail, 0xFF8A2A, lit=0.35, shade=0.4)
    i.part(circle(320, 320, 130), 0xFF6A1A, lit=0.55, shade=0.45)
    i.part(circle(300, 300, 70), 0xFFD36A, lit=0.4, shade=0.2, bevel=False)
    return i.render(ink_of(0xA83C0C))


def flaming_hands():
    i = Icon()
    for cx, h, w in ((170, 330, 150), (342, 310, 150), (256, 400, 190)):
        i.part(flame(cx, 470, h, w, 0), 0xFF8A2A, lit=0.35, shade=0.4)
    i.part(fist(C, 150, 330), 0xE8A27A, lit=0.4, shade=0.45)
    i.detail(fist_details(C, 150, 330), 0x7A3A1E, 0.8)
    return i.render(ink_of(0xA83C0C))


def human_fireball():
    i = Icon()
    i.glow(flame(C, 480, 460, 380), 0xFF7A1E, 0.5, 30)
    i.part(flame(C, 490, 470, 400, -20), 0xFF7A1E, lit=0.35, shade=0.45)
    i.part(flame(C, 480, 330, 280, 15), 0xFFB23A, lit=0.4, shade=0.3, bevel=False)
    i.part(bust(C, 170, 310), 0x5A2410, lit=0.25, shade=0.4)
    return i.render(ink_of(0xA83C0C))


def novis():
    i = Icon()
    eye = eye_shape(C, C, 400, 230)
    i.part(eye, 0xE6EEF6, lit=0.3, shade=0.35)
    i.part(circle(C, C, 82), 0x8AA0C8, lit=0.4, shade=0.5)
    i.part(circle(C, C, 36), 0x1A2030, lit=0.1, shade=0.2, bevel=False)
    i.part(line([(120, 410), (392, 102)], 44), 0xC0CCE0, lit=0.3, shade=0.4)
    return i.render(ink_of(0x5A6A88))


def invisibility():
    i = Icon()
    person = bust(C, 90, 340)
    fade = Image.linear_gradient("L").resize((S, S)).point(lambda v: 255 - v)
    i.part(intersect(person, fade.point(lambda v: min(255, int(v * 1.6)))), 0xDCE8F2, lit=0.3, shade=0.4)
    dots = union(*[circle(150 + 50 * k + (20 if r % 2 else 0), 380 + 40 * r, 14 - 3 * r) for r in range(3) for k in range(5)])
    i.detail(dots, 0xDCE8F2, 0.8)
    return i.render(ink_of(0x5A6A88))


def noxen():
    i = Icon()
    eye = eye_shape(C, C, 420, 250)
    i.glow(circle(C, C, 90), 0x7BE37A, 0.6, 28)
    i.part(eye, 0xE8F4E4, lit=0.25, shade=0.4)
    i.part(circle(C, C, 92), 0x5FD86A, lit=0.55, shade=0.45)
    i.part(ellipse(C - 18, C - 74, C + 18, C + 74), 0x0E1A10, lit=0.1, shade=0.1, bevel=False)
    i.detail(circle(C - 34, C - 36, 16), 0xFFFFFF, 0.85)
    return i.render(ink_of(0x2E6A30))


def pondus():
    i = Icon()
    top, left, right = cube(C, C + 10, 360)
    i.part(top, 0xB8A4FF, lit=0.3, shade=0.2)
    i.part(left, 0x7A62C8, lit=0.2, shade=0.3)
    i.part(right, 0x4E3A90, lit=0.15, shade=0.35)
    return i.render(ink_of(0x2A1A5A))


def skin():
    i = Icon()
    sh = shield(C, C, 400)
    i.part(sh, 0x9AA4C0, lit=0.55, shade=0.5)
    i.part(shield(C, C + 10, 260), 0xA98BFF, lit=0.4, shade=0.45)
    i.detail(line(bezier((C - 80, C - 70), (C - 40, C - 110), (C + 20, C - 105)), 14), 0xFFFFFF, 0.6)
    return i.render(ink_of(0x2A2E44))


def intangibility():
    i = Icon()
    wall = union(*[rrect(300 + (0 if r % 2 else -30), 80 + r * 72, 470, 140 + r * 72, 10) for r in range(5)])
    i.part(wall, 0x8A7E74, lit=0.3, shade=0.5)
    person = bust(220, 110, 320)
    i.part(person, 0x9FEFFF, lit=0.4, shade=0.3, alpha=0.85)
    i.detail(intersect(person, wall), 0xFFFFFF, 0.35)
    return i.render(ink_of(0x24404A))


def regeneras():
    """A heart, mending: warm glow and small sparks of healing."""
    i = Icon()
    h = heart(C, C + 20, 420)
    i.glow(h, 0xFF7FA8, 0.5, 26)
    i.part(h, 0xFF5A86, lit=0.45, shade=0.45)
    plus = union(rrect(C - 22, C - 70, C + 22, C + 70, 14), rrect(C - 70, C - 22, C + 70, C + 22, 14))
    i.part(plus, 0xFFF0F4, lit=0.2, shade=0.25, bevel=False, outline=False)
    for x, y, r in ((400, 110, 46), (110, 120, 32)):
        i.part(star(x, y, 4, r, r * 0.3), 0xFFFFFF, lit=0.2, shade=0.3, bevel=False)
    return i.render(ink_of(0x8A1A3E))


def sturma():
    i = Icon()
    i.part(cloud(C, 180, 380), 0x8A94A8, lit=0.45, shade=0.45)
    i.part(bolt(C + 10, 330, 300), 0xFFF06A, lit=0.4, shade=0.35)
    return i.render(ink_of(0x2E3444))


def lightning():
    i = Icon()
    b = bolt(C, C, 440)
    i.glow(b, 0xFFF06A, 0.6, 26)
    i.part(b, 0xFFF27A, lit=0.4, shade=0.35)
    return i.render(ink_of(0x6A5A12))


def weather():
    i = Icon()
    i.part(star(330, 170, 12, 120, 90), 0xFFD447, lit=0.35, shade=0.3)
    i.part(cloud(230, 230, 340), 0xD8E2F0, lit=0.4, shade=0.4)
    for k, x in enumerate((150, 230, 310)):
        i.part(line([(x, 340 + 10 * (k % 2)), (x - 25, 420 + 10 * (k % 2))], 26), 0x6FB2F0, lit=0.3, shade=0.3)
    return i.render(ink_of(0x2E3E5A))


def submari():
    i = Icon()
    for cx, cy, r in ((210, 330, 120), (340, 200, 70), (300, 90, 40)):
        b = circle(cx, cy, r)
        i.part(b, 0x3FB2E0, lit=0.55, shade=0.45, alpha=0.95)
        i.detail(intersect(circle(cx - r * 0.35, cy - r * 0.35, r * 0.28), b), 0xFFFFFF, 0.75)
    return i.render(ink_of(0x0E3A5A))


def telekinesis():
    """The mind reaching out: a head with waves rising from it."""
    i = Icon()
    i.glow(circle(C, 150, 120), 0xC77BE8, 0.5, 30)
    for k, r in enumerate((110, 165, 220)):
        arc = intersect(ring(C, 215, r, r, 30), mask(lambda d: d.rectangle((0, 0, S, 215 - r * 0.25), fill=255)))
        i.part(arc, mix(rgb(0xE0B8FF), rgb(0xC77BE8), k * 0.3), lit=0.3, shade=0.35)
    i.part(bust(C, 200, 300), 0x8A4AC0, lit=0.45, shade=0.45)
    return i.render(ink_of(0x3A1458))


def push():
    i = Icon()
    i.part(circle(C, C, 60), 0xC77BE8, lit=0.5, shade=0.45)
    for k in range(4):
        a = math.radians(90 * k + 45)
        i.part(arrow(C + math.cos(a) * 95, C + math.sin(a) * 95, C + math.cos(a) * 225, C + math.sin(a) * 225, 34, 80), 0xE6C8FF, lit=0.3, shade=0.4)
    return i.render(ink_of(0x4A1A6A))


def pull():
    i = Icon()
    i.part(circle(C, C, 60), 0xC77BE8, lit=0.5, shade=0.45)
    for k in range(4):
        a = math.radians(90 * k + 45)
        i.part(arrow(C + math.cos(a) * 235, C + math.sin(a) * 235, C + math.cos(a) * 100, C + math.sin(a) * 100, 34, 80), 0xE6C8FF, lit=0.3, shade=0.4)
    return i.render(ink_of(0x4A1A6A))


def move():
    i = Icon()
    top, left, right = cube(C, C - 40, 250)
    i.glow(union(top, left, right), 0xC77BE8, 0.55, 26)
    i.part(top, 0xC8B4A0, lit=0.3, shade=0.2)
    i.part(left, 0x9A846E, lit=0.2, shade=0.3)
    i.part(right, 0x6E5A48, lit=0.15, shade=0.35)
    for k, w in enumerate((200, 140, 80)):
        i.part(line([(C - w / 2, 360 + k * 40), (C + w / 2, 360 + k * 40)], 22), 0xC77BE8, lit=0.3, shade=0.3)
    return i.render(ink_of(0x3A2A1E))


def deflect():
    i = Icon()
    barrier = intersect(ring(C, C, 220, 220, 48), mask(lambda d: d.rectangle((C + 40, 0, S, S), fill=255)))
    i.glow(barrier, 0xC77BE8, 0.6, 24)
    i.part(barrier, 0xD8A8FF, lit=0.4, shade=0.4)
    i.part(arrow(90, 150, 300, 250, 30, 70), 0xE8ECF4, lit=0.3, shade=0.4)
    i.part(arrow(300, 270, 110, 390, 30, 70), 0xE8ECF4, lit=0.3, shade=0.4)
    return i.render(ink_of(0x4A1A6A))


def teletras():
    i = Icon()
    i.glow(circle(C, C, 150), 0x9B5CF0, 0.55, 30)
    i.part(spiral(C, C, 20, 210, 2.2, 46), 0xB088FF, lit=0.45, shade=0.45)
    i.part(circle(C, C, 40), 0xE8D8FF, lit=0.2, shade=0.2, bevel=False)
    return i.render(ink_of(0x2E1660))


def teleport():
    i = Icon()
    portal = ring(C + 70, C, 120, 200, 40)
    i.glow(portal, 0x9B5CF0, 0.6, 26)
    i.part(portal, 0xA878FF, lit=0.45, shade=0.45)
    i.part(arrow(60, C, 300, C, 40, 90), 0xE8ECF4, lit=0.3, shade=0.4)
    return i.render(ink_of(0x2E1660))


def ximic():
    i = Icon()
    i.glow(star(C, C, 4, 220, 60), 0xFFFFFF, 0.5, 26)
    i.part(star(C - 20, C + 10, 4, 220, 62), 0xF4F0FF, lit=0.3, shade=0.35)
    i.part(star(C + 140, C - 140, 4, 90, 26), 0xFFE6A0, lit=0.3, shade=0.3)
    return i.render(ink_of(0x4A4660))


def iceball():
    """A ball of packed ice: frosted, cracked, with a cold sparkle."""
    i = Icon()
    ball = circle(C, C, 175)
    i.glow(ball, 0x7FD4FF, 0.55, 30)
    i.part(ball, 0xBFEBFF, lit=0.5, shade=0.5)
    cracks = union(line([(C - 40, C - 160), (C - 10, C - 40), (C + 70, C + 30), (C + 60, C + 165)], 12),
                   line([(C - 10, C - 40), (C - 120, C + 40)], 10), line([(C + 70, C + 30), (C + 160, C - 20)], 10))
    i.detail(intersect(cracks, ball), 0x5FA8D8, 0.75)
    i.detail(star(C - 70, C - 70, 4, 60, 14), 0xFFFFFF, 0.9)
    return i.render(ink_of(0x2E6A90))


def icicles():
    i = Icon()
    i.part(rrect(70, 390, 442, 450, 24), 0xA8E4FF, lit=0.3, shade=0.45)
    for cx, h, w in ((150, 250, 90), (256, 330, 110), (362, 220, 86)):
        i.part(poly([(cx - w / 2, 400), (cx + w / 2, 400), (cx + 6, 400 - h)]), 0xD8F6FF, lit=0.45, shade=0.5)
    return i.render(ink_of(0x2E6A90))


def ice_hands():
    i = Icon()
    i.part(fist(C, 140, 340), 0xBFEFFF, lit=0.45, shade=0.5)
    i.detail(fist_details(C, 140, 340), 0x3F8FC8, 0.8)
    for x, y, s in ((120, 200, 60), (395, 250, 50), (150, 420, 46)):
        i.part(star(x, y, 4, s, s * 0.3), 0xFFFFFF, lit=0.2, shade=0.3, bevel=False)
    return i.render(ink_of(0x2E6A90))


def freeze_water():
    i = Icon()
    wave = line([(50 + t * 4.5, 330 + 40 * math.sin(t / 14)) for t in range(0, 45)], 50)
    i.part(wave, 0x3FA0E0, lit=0.45, shade=0.45)
    top, left, right = cube(340, 270, 230)
    i.part(top, 0xE8FBFF, lit=0.2, shade=0.2)
    i.part(left, 0xA8E4FF, lit=0.2, shade=0.3)
    i.part(right, 0x7FC8F0, lit=0.15, shade=0.35)
    return i.render(ink_of(0x1E4A70))


ICONS = {
    # legacies (a passive ability uses its legacy's picture)
    "accelix": accelix, "avex": avex, "glacen": glacen, "kinetic_detonation": kinetic_detonation,
    "lumen": lumen, "novis": novis, "noxen": noxen, "pondus": pondus, "regeneras": regeneras,
    "sturma": sturma, "submari": submari, "telekinesis": telekinesis, "teletras": teletras, "ximic": ximic,
    # abilities
    "glacen.iceball": iceball, "glacen.icicles": icicles, "glacen.ice_hands": ice_hands,
    "glacen.freeze_water": freeze_water, "kinetic_detonation.charge": kinetic_charge,
    "lumen.fireball": fireball, "lumen.flaming_hands": flaming_hands, "lumen.human_fireball": human_fireball,
    "novis.invisibility": invisibility, "pondus.impenetrable_skin": skin, "pondus.intangibility": intangibility,
    "sturma.lightning": lightning, "sturma.weather": weather, "telekinesis.push": push, "telekinesis.pull": pull,
    "telekinesis.move": move, "telekinesis.deflect": deflect, "teletras.teleport": teleport,
}
PASSIVES = {"accelix.speed": "accelix", "avex.flight": "avex", "noxen.sight": "noxen",
            "regeneras.healing": "regeneras", "submari.breathing": "submari"}


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    made = {}
    for name, draw in ICONS.items():
        made[name] = draw()
        made[name].save(os.path.join(OUT_DIR, name + ".png"))
    for passive, legacy in PASSIVES.items():
        made[passive] = made[legacy]
        made[legacy].save(os.path.join(OUT_DIR, passive + ".png"))
    # contact sheet: every icon on a light and on a dark background, at menu size and large
    names = list(made)
    cols = 8
    rows = (len(names) + cols - 1) // cols
    cell = 150
    sheet = Image.new("RGBA", (cols * cell * 2, rows * cell), (0, 0, 0, 255))
    for k, name in enumerate(names):
        for half, bg in enumerate(((120, 170, 230, 255), (24, 26, 34, 255))):
            x = (k % cols) * cell + half * cols * cell
            y = (k // cols) * cell
            tile = Image.new("RGBA", (cell, cell), bg)
            tile.alpha_composite(made[name].resize((104, 104), Image.LANCZOS), (8, 4))
            tile.alpha_composite(made[name].resize((32, 32), Image.LANCZOS), (112, 112))
            sheet.paste(tile, (x, y))
    sheet.save(os.path.join(HERE, "icons_preview.png"))
    print("wrote", len(made), "icons")


if __name__ == "__main__":
    main()
