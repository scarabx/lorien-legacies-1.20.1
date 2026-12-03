// Paints the radial menu's icons from scratch: one for every legacy and every ability.
//
// Run from the project folder:
//   swiftc -O tools/gen_icons.swift -o build/gen_icons && build/gen_icons [names...]
// Writes src/main/resources/assets/lorienlegacies/textures/gui/icons/<id>.png (128x128), named by the
// legacy's or ability's id; a contact sheet, tools/icons_preview.png (not part of the mod), with every icon
// on a light and a dark tile, large and at menu size; and, for the icons named on the command line,
// full-size copies in build/icons_big/ to look at closely.
//
// Painted pixel by pixel at 512x512, as game effects are, then scaled down: shapes are outlined loosely and
// then roughened by noise so no edge is perfectly smooth; solid things are lit softly from the top left
// through a height map (so they look rounded and real); fire is real-looking fire, tongues of flame torn
// upward by turbulence; clouds billow, ice is frosted and cracked, energy swirls and streams, stone is
// rough. Each icon has a soft dark edge so it reads on any sky, and a clear border all round, since the
// game's smoothing would wrap anything touching the texture's edge.
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

// MARK: - maths

let N = 512
let C: Float = 256
let OUT = 128
let SRGB = CGColorSpace(name: CGColorSpace.sRGB)!

@inline(__always) func clamp01(_ x: Float) -> Float { min(1, max(0, x)) }
@inline(__always) func mixf(_ a: Float, _ b: Float, _ t: Float) -> Float { a + (b - a) * t }
@inline(__always) func smoothstep(_ e0: Float, _ e1: Float, _ x: Float) -> Float {
    let t = clamp01((x - e0) / (e1 - e0))
    return t * t * (3 - 2 * t)
}
func rad(_ deg: Float) -> Float { deg * .pi / 180 }

// MARK: - colour

struct Col {
    var r: Float, g: Float, b: Float
    init(_ hex: Int) {
        r = Float((hex >> 16) & 255) / 255
        g = Float((hex >> 8) & 255) / 255
        b = Float(hex & 255) / 255
    }
    init(_ r: Float, _ g: Float, _ b: Float) { self.r = r; self.g = g; self.b = b }
    static func * (c: Col, k: Float) -> Col { Col(c.r * k, c.g * k, c.b * k) }
    static func + (a: Col, b: Col) -> Col { Col(a.r + b.r, a.g + b.g, a.b + b.b) }
    func mix(_ o: Col, _ t: Float) -> Col { Col(mixf(r, o.r, t), mixf(g, o.g, t), mixf(b, o.b, t)) }
    func light(_ t: Float) -> Col { mix(WHITE, t) }
    func dark(_ t: Float) -> Col { mix(BLACK, t) }
}

let WHITE = Col(0xFFFFFF)
let BLACK = Col(0x000000)

/// Colours (and opacities) along a line from 0 to 1.
struct Ramp {
    var stops: [(Float, Col, Float)]
    func at(_ t: Float) -> (Col, Float) {
        if t <= stops[0].0 { return (stops[0].1, stops[0].2) }
        for k in 1..<stops.count where t <= stops[k].0 {
            let (p0, c0, a0) = stops[k - 1], (p1, c1, a1) = stops[k]
            let f = (t - p0) / max(0.0001, p1 - p0)
            return (c0.mix(c1, f), mixf(a0, a1, f))
        }
        let last = stops[stops.count - 1]
        return (last.1, last.2)
    }
}

// MARK: - noise

/// Smooth natural noise (Perlin's), its fractal sums, and cell noise, all from one seed.
struct Noise {
    let perm: [Int]
    init(_ seed: UInt64) {
        var p = Array(0..<256)
        var s = seed &* 6364136223846793005 &+ 1442695040888963407
        for i in stride(from: 255, to: 0, by: -1) {
            s = s &* 6364136223846793005 &+ 1442695040888963407
            p.swapAt(i, Int((s >> 33) % UInt64(i + 1)))
        }
        perm = p + p
    }

    @inline(__always) private func grad(_ h: Int, _ x: Float, _ y: Float) -> Float {
        switch h & 7 {
        case 0: return x + y
        case 1: return -x + y
        case 2: return x - y
        case 3: return -x - y
        case 4: return x
        case 5: return -x
        case 6: return y
        default: return -y
        }
    }

    /// About -1 to 1.
    func perlin(_ x: Float, _ y: Float) -> Float {
        let fx = x.rounded(.down), fy = y.rounded(.down)
        let xi = Int(fx) & 255, yi = Int(fy) & 255
        let dx = x - fx, dy = y - fy
        let u = dx * dx * dx * (dx * (dx * 6 - 15) + 10), v = dy * dy * dy * (dy * (dy * 6 - 15) + 10)
        let a = perm[xi] + yi, b = perm[xi + 1] + yi
        let x1 = mixf(grad(perm[a], dx, dy), grad(perm[b], dx - 1, dy), u)
        let x2 = mixf(grad(perm[a + 1], dx, dy - 1), grad(perm[b + 1], dx - 1, dy - 1), u)
        return mixf(x1, x2, v)
    }

    /// Fractal noise: big shapes with ever finer detail on them. About -1 to 1.
    func fbm(_ x: Float, _ y: Float, _ octaves: Int = 5) -> Float {
        var sum: Float = 0, amp: Float = 0.5, f: Float = 1
        for _ in 0..<octaves {
            sum += amp * perlin(x * f, y * f)
            f *= 2.03
            amp *= 0.5
        }
        return sum * 1.6
    }

    /// Sharp ridges, like veins or creases. 0 to about 1.
    func ridged(_ x: Float, _ y: Float, _ octaves: Int = 4) -> Float {
        var sum: Float = 0, amp: Float = 0.5, f: Float = 1
        for _ in 0..<octaves {
            let r = 1 - abs(perlin(x * f, y * f))
            sum += amp * r * r
            f *= 2.1
            amp *= 0.5
        }
        return sum
    }

    /// Cell noise: distance to the nearest and second-nearest scattered point (cracks run where they meet).
    func cells(_ x: Float, _ y: Float) -> (Float, Float) {
        let ix = Int(x.rounded(.down)), iy = Int(y.rounded(.down))
        var f1: Float = 9, f2: Float = 9
        for oy in -1...1 {
            for ox in -1...1 {
                let cx = ix + ox, cy = iy + oy
                let h = perm[(perm[cx & 255] + (cy & 255)) & 511]
                let px = Float(cx) + Float(h) / 255, py = Float(cy) + Float(perm[(h + 37) & 511]) / 255
                let d = hypot(px - x, py - y)
                if d < f1 { f2 = f1; f1 = d } else if d < f2 { f2 = d }
            }
        }
        return (f1, f2)
    }
}

// MARK: - fields (one number per pixel: a shape's coverage, a height, a glow)

struct Field {
    var v: [Float]
    init(_ fill: Float = 0) { v = [Float](repeating: fill, count: N * N) }
    @inline(__always) subscript(_ i: Int) -> Float {
        get { v[i] }
        set { v[i] = newValue }
    }
    /// The value at any point, smoothly between pixels; 0 outside.
    func at(_ x: Float, _ y: Float) -> Float {
        let fx = x - 0.5, fy = y - 0.5
        let x0 = Int(fx.rounded(.down)), y0 = Int(fy.rounded(.down))
        let tx = fx - Float(x0), ty = fy - Float(y0)
        func px(_ x: Int, _ y: Int) -> Float { x < 0 || y < 0 || x >= N || y >= N ? 0 : v[y * N + x] }
        return mixf(mixf(px(x0, y0), px(x0 + 1, y0), tx), mixf(px(x0, y0 + 1), px(x0 + 1, y0 + 1), tx), ty)
    }
}

/// A field worked out pixel by pixel (x, y at the pixel's centre).
func field(_ f: (Float, Float) -> Float) -> Field {
    var out = Field()
    for y in 0..<N {
        for x in 0..<N { out.v[y * N + x] = f(Float(x) + 0.5, Float(y) + 0.5) }
    }
    return out
}

func map(_ a: Field, _ f: (Float) -> Float) -> Field {
    var out = a
    for i in 0..<(N * N) { out.v[i] = f(a.v[i]) }
    return out
}

func zip(_ a: Field, _ b: Field, _ f: (Float, Float) -> Float) -> Field {
    var out = a
    for i in 0..<(N * N) { out.v[i] = f(a.v[i], b.v[i]) }
    return out
}

func plus(_ a: Field, _ b: Field) -> Field { zip(a, b) { max($0, $1) } }
func minus(_ a: Field, _ b: Field) -> Field { zip(a, b) { clamp01($0 - $1) } }
func times(_ a: Field, _ b: Field) -> Field { zip(a, b) { $0 * $1 } }

/// A soft blur (three box blurs, close to a Gaussian of about this radius).
func blur(_ f: Field, _ radius: Float) -> Field {
    let w = max(1, Int((4 * radius * radius / 3 + 1).squareRoot()) | 1)
    let r = w / 2
    var a = f.v, b = f.v
    for _ in 0..<3 {
        for y in 0..<N {
            var sum: Float = 0
            let row = y * N
            for x in -r...r where x >= 0 && x < N { sum += a[row + x] }
            for x in 0..<N {
                b[row + x] = sum / Float(w)
                let add = x + r + 1, drop = x - r
                if add < N { sum += a[row + add] }
                if drop >= 0 { sum -= a[row + drop] }
            }
        }
        for x in 0..<N {
            var sum: Float = 0
            for y in -r...r where y >= 0 && y < N { sum += b[y * N + x] }
            for y in 0..<N {
                a[y * N + x] = sum / Float(w)
                let add = y + r + 1, drop = y - r
                if add < N { sum += b[add * N + x] }
                if drop >= 0 { sum -= b[drop * N + x] }
            }
        }
    }
    var out = Field()
    out.v = a
    return out
}

/// The field pushed about by noise: its edges turn irregular and natural.
func roughen(_ f: Field, _ amount: Float, scale: Float = 60, seed: UInt64 = 1) -> Field {
    let n = Noise(seed)
    return field { x, y in
        f.at(x + amount * n.fbm(x / scale, y / scale, 4), y + amount * n.fbm(x / scale + 31.7, y / scale - 17.3, 4))
    }
}

func shifted(_ f: Field, _ dx: Float, _ dy: Float) -> Field { field { x, y in f.at(x - dx, y - dy) } }

// MARK: - shapes (drawn as paths, then turned into fields)

func P(_ x: Float, _ y: Float) -> CGPoint { CGPoint(x: CGFloat(x), y: CGFloat(y)) }

func circle(_ cx: Float, _ cy: Float, _ r: Float) -> CGPath {
    CGPath(ellipseIn: CGRect(x: CGFloat(cx - r), y: CGFloat(cy - r), width: CGFloat(2 * r), height: CGFloat(2 * r)), transform: nil)
}

func ellipse(_ cx: Float, _ cy: Float, _ rx: Float, _ ry: Float) -> CGPath {
    CGPath(ellipseIn: CGRect(x: CGFloat(cx - rx), y: CGFloat(cy - ry), width: CGFloat(2 * rx), height: CGFloat(2 * ry)), transform: nil)
}

func poly(_ pts: [CGPoint]) -> CGPath {
    let p = CGMutablePath()
    p.addLines(between: pts)
    p.closeSubpath()
    return p
}

/// A smooth curve through the points (Catmull-Rom), closed into a shape or left open.
func smooth(_ pts: [CGPoint], closed: Bool = true) -> CGPath {
    let p = CGMutablePath()
    let n = pts.count
    p.move(to: pts[0])
    for i in 0..<(closed ? n : n - 1) {
        let p0 = pts[closed ? (i - 1 + n) % n : max(i - 1, 0)], p1 = pts[i]
        let p2 = pts[(i + 1) % n], p3 = pts[closed ? (i + 2) % n : min(i + 2, n - 1)]
        p.addCurve(to: p2, control1: CGPoint(x: p1.x + (p2.x - p0.x) / 6, y: p1.y + (p2.y - p0.y) / 6),
                   control2: CGPoint(x: p2.x - (p3.x - p1.x) / 6, y: p2.y - (p3.y - p1.y) / 6))
    }
    if closed { p.closeSubpath() }
    return p
}

/// Points along a smooth curve through pts, evenly enough for drawing a tapering stroke.
func samples(_ pts: [CGPoint], _ perSegment: Int = 16) -> [CGPoint] {
    var out: [CGPoint] = [pts[0]]
    let n = pts.count
    for i in 0..<(n - 1) {
        let p0 = pts[max(i - 1, 0)], p1 = pts[i], p2 = pts[i + 1], p3 = pts[min(i + 2, n - 1)]
        for k in 1...perSegment {
            let t = CGFloat(k) / CGFloat(perSegment), t2 = t * t, t3 = t2 * t
            out.append(CGPoint(
                x: 0.5 * (2 * p1.x + (-p0.x + p2.x) * t + (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 + (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3),
                y: 0.5 * (2 * p1.y + (-p0.y + p2.y) * t + (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2 + (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3)))
        }
    }
    return out
}

/// A stroke along a smooth curve, w0 wide at its start tapering to w1 at its end, round at both ends.
func taper(_ pts: [CGPoint], _ w0: Float, _ w1: Float) -> CGPath {
    let s = samples(pts)
    var left: [CGPoint] = [], right: [CGPoint] = []
    for i in 0..<s.count {
        let a = s[max(i - 1, 0)], b = s[min(i + 1, s.count - 1)]
        let dx = b.x - a.x, dy = b.y - a.y, len = max(0.001, hypot(dx, dy))
        let w = CGFloat(w0 + (w1 - w0) * Float(i) / Float(s.count - 1)) / 2
        left.append(CGPoint(x: s[i].x - dy / len * w, y: s[i].y + dx / len * w))
        right.append(CGPoint(x: s[i].x + dy / len * w, y: s[i].y - dx / len * w))
    }
    let first = s[0], last = s[s.count - 1]
    return poly(left + right.reversed())
        .union(circle(Float(first.x), Float(first.y), w0 / 2)).union(circle(Float(last.x), Float(last.y), w1 / 2))
}

func line(_ pts: [CGPoint], _ w: Float) -> CGPath {
    let m = CGMutablePath()
    m.addLines(between: pts)
    return m.copy(strokingWithWidth: CGFloat(w), lineCap: .round, lineJoin: .round, miterLimit: 4)
}

func unionAll(_ ps: [CGPath]) -> CGPath { ps.dropFirst().reduce(ps[0]) { $0.union($1) } }

func rotated(_ p: CGPath, _ deg: Float, _ cx: Float = C, _ cy: Float = C) -> CGPath {
    var t = CGAffineTransform(translationX: CGFloat(cx), y: CGFloat(cy)).rotated(by: CGFloat(rad(deg))).translatedBy(x: CGFloat(-cx), y: CGFloat(-cy))
    return p.copy(using: &t)!
}

func placed(_ p: CGPath, _ x: Float, _ y: Float, _ deg: Float, _ scale: Float = 1) -> CGPath {
    var t = CGAffineTransform(translationX: CGFloat(x), y: CGFloat(y)).rotated(by: CGFloat(rad(deg))).scaledBy(x: CGFloat(scale), y: CGFloat(scale))
    return p.copy(using: &t)!
}

/// A path filled into a field (1 inside, 0 outside, smooth along the edge).
func mask(_ p: CGPath) -> Field {
    let ctx = CGContext(data: nil, width: N, height: N, bitsPerComponent: 8, bytesPerRow: N,
                        space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue)!
    ctx.translateBy(x: 0, y: CGFloat(N))
    ctx.scaleBy(x: 1, y: -1)
    ctx.setFillColor(gray: 1, alpha: 1)
    ctx.addPath(p)
    ctx.fillPath()
    let data = ctx.data!.bindMemory(to: UInt8.self, capacity: N * N)
    var out = Field()
    for i in 0..<(N * N) { out.v[i] = Float(data[i]) / 255 }
    return out
}

/// A path stroked into a field.
func strokeMask(_ p: CGPath, _ w: Float) -> Field {
    mask(p.copy(strokingWithWidth: CGFloat(w), lineCap: .round, lineJoin: .round, miterLimit: 4))
}

// MARK: - the canvas (colour with see-through, premultiplied)

final class Canvas {
    var r = [Float](repeating: 0, count: N * N), g = [Float](repeating: 0, count: N * N)
    var b = [Float](repeating: 0, count: N * N), a = [Float](repeating: 0, count: N * N)

    @inline(__always) func over(_ i: Int, _ c: Col, _ alpha: Float) {
        let al = clamp01(alpha), k = 1 - al
        r[i] = min(1, max(0, c.r)) * al + r[i] * k
        g[i] = min(1, max(0, c.g)) * al + g[i] * k
        b[i] = min(1, max(0, c.b)) * al + b[i] * k
        a[i] = al + a[i] * k
    }

    /// Light added on top: it brightens what is there and shows on its own where nothing is.
    @inline(__always) func add(_ i: Int, _ c: Col, _ k: Float) {
        guard k > 0 else { return }
        r[i] = min(1, r[i] + c.r * k)
        g[i] = min(1, g[i] + c.g * k)
        b[i] = min(1, b[i] + c.b * k)
        a[i] = min(1, max(a[i], max(r[i], max(g[i], b[i]))))
    }

    @inline(__always) func erase(_ i: Int, _ k: Float) {
        let keep = 1 - clamp01(k)
        r[i] *= keep; g[i] *= keep; b[i] *= keep; a[i] *= keep
    }

    func image() -> CGImage {
        var bytes = [UInt8](repeating: 0, count: N * N * 4)
        for i in 0..<(N * N) {
            let al = clamp01(a[i])
            bytes[i * 4] = UInt8(min(al, r[i]) * 255 + 0.5)
            bytes[i * 4 + 1] = UInt8(min(al, g[i]) * 255 + 0.5)
            bytes[i * 4 + 2] = UInt8(min(al, b[i]) * 255 + 0.5)
            bytes[i * 4 + 3] = UInt8(al * 255 + 0.5)
        }
        let provider = CGDataProvider(data: Data(bytes) as CFData)!
        return CGImage(width: N, height: N, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: N * 4, space: SRGB,
                       bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue),
                       provider: provider, decode: nil, shouldInterpolate: true, intent: .defaultIntent)!
    }
}

var cv = Canvas()

// MARK: - painting

/// Paints a shape, its colour worked out pixel by pixel.
func paint(_ m: Field, _ alpha: Float = 1, _ colour: (Float, Float) -> Col) {
    for i in 0..<(N * N) where m.v[i] > 0.002 {
        cv.over(i, colour(Float(i % N) + 0.5, Float(i / N) + 0.5), m.v[i] * alpha)
    }
}

func paint(_ m: Field, _ c: Col, _ alpha: Float = 1) { paint(m, alpha) { _, _ in c } }

/// Adds light in the shape of a field.
func shine(_ m: Field, _ c: Col, _ k: Float = 1) {
    for i in 0..<(N * N) where m.v[i] > 0.002 { cv.add(i, c, m.v[i] * k) }
}

/// A soft glow round a shape.
func glow(_ m: Field, _ c: Col, radius: Float, _ k: Float = 1) { shine(blur(m, radius), c, k) }

/// A soft dark edge and shadow under a shape, so it stands out on any sky. Drawn before the shape.
func darkEdge(_ m: Field, width: Float = 6, alpha: Float = 0.75, colour: Col = Col(0x06080E)) {
    let edge = map(blur(m, width)) { clamp01($0 * 2.6) }
    let drop = map(blur(shifted(m, 0, width * 1.2), width * 2.2)) { clamp01($0 * 1.6) }
    paint(drop, BLACK, 0.3)
    paint(edge, colour, alpha)
}

/// Fades out what is already painted, along a line: kept at `from`, gone at `to`.
/// Glow and wisps fade out before the picture's edge, so nothing ends in a hard cut.
func softenBorder(_ width: Float = 26) {
    for i in 0..<(N * N) where cv.a[i] > 0 {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let edge = min(min(x, Float(N) - x), min(y, Float(N) - y))
        cv.erase(i, 1 - smoothstep(0, width, edge))
    }
}

func fadeAway(_ x0: Float, _ y0: Float, _ x1: Float, _ y1: Float) {
    let dx = x1 - x0, dy = y1 - y0, len2 = dx * dx + dy * dy
    for i in 0..<(N * N) where cv.a[i] > 0 {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        cv.erase(i, smoothstep(0, 1, ((x - x0) * dx + (y - y0) * dy) / len2))
    }
}

/// How a solid surface looks: its colour, how strongly it shines, how glossy it is.
struct Surface {
    var colour: (Float, Float) -> Col
    var ambient: Float = 0.42
    var diffuse: Float = 0.7
    var spec: Float = 0.35
    var gloss: Float = 18
    var rim: Float = 0.25
    var rimColour = WHITE
}

let LIGHT: (Float, Float, Float) = {
    let v: (Float, Float, Float) = (-0.48, -0.62, 0.62)
    let l = (v.0 * v.0 + v.1 * v.1 + v.2 * v.2).squareRoot()
    return (v.0 / l, v.1 / l, v.2 / l)
}()
let HALF: (Float, Float, Float) = {
    let v = (LIGHT.0, LIGHT.1, LIGHT.2 + 1)
    let l = (v.0 * v.0 + v.1 * v.1 + v.2 * v.2).squareRoot()
    return (v.0 / l, v.1 / l, v.2 / l)
}()

/// The surface's slope at a pixel, from a height map: (nx, ny, nz).
@inline(__always) func normal(_ h: Field, _ i: Int, _ depth: Float) -> (Float, Float, Float) {
    let x = i % N, y = i / N
    let hx = (h.v[min(i + 1, y * N + N - 1)] - h.v[max(i - 1, y * N)]) * 0.5 * depth
    let hy = (h.v[min(i + N, N * N - N + x)] - h.v[max(i - N, x)]) * 0.5 * depth
    let l = (hx * hx + hy * hy + 1).squareRoot()
    return (-hx / l, -hy / l, 1 / l)
}

/// Paints a solid shape lit from the top left: its height map makes it look rounded and real.
func lit(_ m: Field, _ h: Field, depth: Float, _ s: Surface, alpha: Float = 1) {
    for i in 0..<(N * N) where m.v[i] > 0.002 {
        let n = normal(h, i, depth)
        let d = max(0, n.0 * LIGHT.0 + n.1 * LIGHT.1 + n.2 * LIGHT.2)
        let sp = pow(max(0, n.0 * HALF.0 + n.1 * HALF.1 + n.2 * HALF.2), s.gloss) * s.spec
        let fr = pow(1 - n.2, 2) * s.rim
        let base = s.colour(Float(i % N) + 0.5, Float(i / N) + 0.5)
        cv.over(i, base * (s.ambient + s.diffuse * d) + WHITE * sp + s.rimColour * fr, m.v[i] * alpha)
    }
}

/// The usual height map for a shape: rounded off over about `radius` pixels from its edge.
func dome(_ m: Field, _ radius: Float) -> Field { blur(m, radius) }

/// Glass or ice: see-through in the middle, bright where its edges bend the light, a glint where it
/// faces the light.
func glassy(_ m: Field, _ h: Field, depth: Float, tint: (Float, Float) -> Col, body: Float = 0.4, alpha: Float = 1) {
    for i in 0..<(N * N) where m.v[i] > 0.002 {
        let n = normal(h, i, depth)
        let d = max(0, n.0 * LIGHT.0 + n.1 * LIGHT.1 + n.2 * LIGHT.2)
        let sp = pow(max(0, n.0 * HALF.0 + n.1 * HALF.1 + n.2 * HALF.2), 40) * 0.9
        let fr = pow(1 - n.2, 1.4)
        let t = tint(Float(i % N) + 0.5, Float(i / N) + 0.5)
        let colour = t.mix(WHITE, 0.15 + 0.6 * fr) * (0.72 + 0.4 * d) + WHITE * sp
        cv.over(i, colour, m.v[i] * alpha * clamp01(body + (1 - body) * fr + sp))
    }
}

// MARK: - fire

/// Real-looking fire: a hot white-yellow heart, orange flames, red tongues torn upward by turbulence.
/// (cx, base) is the middle of its foot; `angle` turns which way is up (0: up the screen).
func fire(_ cx: Float, _ base: Float, width W: Float, height H: Float, seed: UInt64, angle: Float = 0,
          lean: Float = 0, heat: Float = 1, glowing: Float = 1, tongueCount: Float = 6.5) {
    let n = Noise(seed)
    let ux = cos(rad(angle)), uy = sin(rad(angle))          // across the fire
    let vx = sin(rad(angle)), vy = -cos(rad(angle))         // up the fire
    let ramp = Ramp(stops: [(0.0, Col(0x5A0A02), 0), (0.12, Col(0x8A1404), 0.55), (0.26, Col(0xD2300A), 0.95),
                            (0.42, Col(0xFF6410), 1), (0.6, Col(0xFFA028), 1), (0.76, Col(0xFFD458), 1),
                            (0.9, Col(0xFFF0B4), 1), (1.05, WHITE, 1)])
    var heatField = Field()
    for i in 0..<(N * N) {
        let x = Float(i % N) + 0.5 - cx, y = Float(i / N) + 0.5 - base
        let u = (x * ux + y * uy) / W, v = (x * vx + y * vy) / H
        if v < -0.3 || v > 1.4 || abs(u) > 1.1 { continue }
        let wx = n.fbm(u * 2.4 + 7.3, v * 2.0 - 1.3, 4), wy = n.fbm(u * 2.4 - 3.1, v * 2.0 + 5.1, 4)
        let uu = u + wx * 0.16 * (0.3 + v) - lean * v * v
        let vv = v + wy * 0.07
        var width = 0.48 * pow(max(0, 1 - vv * 0.8), 0.4)
        if vv < 0 { width *= max(0.05, 1 - (vv / 0.2) * (vv / 0.2)).squareRoot() }   // a rounded foot
        let body = 1 - abs(uu) / max(0.02, width)
        let tongues = n.fbm(uu * tongueCount, vv * 1.5 - 2.0, 5)
        let fine = n.fbm(uu * 13, vv * 4.2 - 5.0, 3)
        var I = body * 1.1 + tongues * (0.3 + 0.95 * vv) + fine * 0.1 - vv * 0.86
        I *= heat * smoothstep(-0.2, -0.08, vv)
        heatField.v[i] = clamp01(I)
        if I > 0.02 {
            let (c, al) = ramp.at(I)
            cv.over(i, c, al)
        }
    }
    if glowing > 0 {
        glow(heatField, Col(0xFF5A10), radius: W * 0.09, 0.9 * glowing)
        glow(heatField, Col(0xFF3A00), radius: W * 0.2, 0.55 * glowing)
    }
}

/// A spark flung off a fire.
func ember(_ x: Float, _ y: Float, _ r: Float) {
    let m = mask(circle(x, y, r))
    glow(m, Col(0xFF6A10), radius: r * 1.6, 1.4)
    paint(m, Col(0xFFE6A0))
}

// MARK: - shared pieces

struct RNG {
    var s: UInt64
    mutating func next() -> Float {
        s = s &* 6364136223846793005 &+ 1442695040888963407
        return Float(s >> 40) / Float(1 << 24)
    }
}

/// The inner edge of a shape: where glass and ice catch the light.
func rim(_ m: Field, _ r: Float) -> Field { zip(m, blur(m, r)) { clamp01(($0 - $1) * 2.4) } }

/// A four-pointed sparkle of light.
func sparkle(_ x: Float, _ y: Float, _ r: Float, _ c: Col) {
    var rays: [CGPath] = []
    for (dx, dy) in [(Float(1), Float(0)), (-1, 0), (0, 1), (0, -1)] {
        rays.append(taper([P(x, y), P(x + dx * r, y + dy * r)], r * 0.16, 1))
    }
    let m = mask(unionAll(rays))
    glow(m, c, radius: r * 0.3, 1.2)
    shine(m, c.light(0.6), 1)
    glow(mask(circle(x, y, r * 0.2)), c, radius: r * 0.5, 1.4)
    shine(mask(circle(x, y, r * 0.12)), WHITE, 1)
}

/// A soft motion streak behind something flying from `from` to `to`: widest and brightest at `to`,
/// fading to nothing at `from`.
func streak(_ from: CGPoint, _ to: CGPoint, _ w: Float, _ c: Col, _ k: Float = 1) {
    let fx = Float(from.x), fy = Float(from.y), tx = Float(to.x), ty = Float(to.y)
    let dx = tx - fx, dy = ty - fy, len2 = max(1, dx * dx + dy * dy)
    let fade = field { x, y in pow(clamp01(((x - fx) * dx + (y - fy) * dy) / len2), 1.6) }
    let m = times(blur(mask(taper([from, to], w * 0.2, w)), 2.5), fade)
    glow(m, c, radius: 7, 0.8 * k)
    shine(m, c.light(0.45), 0.75 * k)
}

/// A flowing stream of energy along a curve: bright in the middle, glowing all round.
func stream(_ pts: [CGPoint], _ w0: Float, _ w1: Float, _ c: Col, _ k: Float = 1, seed: UInt64 = 1) {
    let m = roughen(mask(taper(pts, w0, w1)), 3, scale: 18, seed: seed)
    glow(m, c, radius: 9, 0.9 * k)
    glow(m, c, radius: 24, 0.45 * k)
    shine(m, c.light(0.55), 0.9 * k)
    shine(map(m) { $0 * $0 }, WHITE, 0.45 * k)
}

/// Points along an ellipse (tilted by `tilt` degrees), from angle a0 to a1.
func arc(_ cx: Float, _ cy: Float, _ rx: Float, _ ry: Float, _ a0: Float, _ a1: Float, tilt: Float = 0) -> [CGPoint] {
    (0...14).map { k -> CGPoint in
        let a = rad(a0 + (a1 - a0) * Float(k) / 14)
        let x = cos(a) * rx, y = sin(a) * ry
        let t = rad(tilt)
        return P(cx + x * cos(t) - y * sin(t), cy + x * sin(t) + y * cos(t))
    }
}

/// Tiny specks of light where something dissolves, fewer and fainter the further along they are.
func specks(_ f: Field, from a: Float, to b: Float, horizontal: Bool, seed: UInt64) {
    var rng = RNG(s: seed)
    for _ in 0..<110 {
        let along = a + rng.next() * (b - a), across = 40 + rng.next() * 432
        let x = horizontal ? along : across, y = horizontal ? across : along
        guard f.at(x, y) > 0.3 || f.at(x + 18, y) > 0.3 || f.at(x - 18, y) > 0.3 else { continue }
        let gone = (along - a) / (b - a)
        let r = 2.5 + rng.next() * 5 * (1 - gone)
        let m = mask(circle(x, y, r))
        glow(m, Col(0xBFD8F2), radius: r * 1.4, 0.8 * (1 - gone))
        shine(m, Col(0xEEF6FF), 1 - gone * 0.8)
    }
}

/// A person standing, seen from the front (top: the top of the head; h: the height).
func figurePath(_ cx: Float, _ top: Float, _ h: Float) -> CGPath {
    unionAll([
        circle(cx, top + 0.09 * h, 0.082 * h),
        line([P(cx, top + 0.15 * h), P(cx, top + 0.23 * h)], 0.07 * h),
        smooth([P(cx - 0.17 * h, top + 0.265 * h), P(cx, top + 0.235 * h), P(cx + 0.17 * h, top + 0.265 * h),
                P(cx + 0.125 * h, top + 0.42 * h), P(cx + 0.1 * h, top + 0.57 * h), P(cx - 0.1 * h, top + 0.57 * h),
                P(cx - 0.125 * h, top + 0.42 * h)]),
        taper([P(cx - 0.165 * h, top + 0.28 * h), P(cx - 0.2 * h, top + 0.42 * h), P(cx - 0.215 * h, top + 0.58 * h)], 0.085 * h, 0.058 * h),
        taper([P(cx + 0.165 * h, top + 0.28 * h), P(cx + 0.2 * h, top + 0.42 * h), P(cx + 0.215 * h, top + 0.58 * h)], 0.085 * h, 0.058 * h),
        taper([P(cx - 0.055 * h, top + 0.55 * h), P(cx - 0.075 * h, top + 0.75 * h), P(cx - 0.085 * h, top + 0.96 * h)], 0.105 * h, 0.068 * h),
        taper([P(cx + 0.055 * h, top + 0.55 * h), P(cx + 0.075 * h, top + 0.75 * h), P(cx + 0.085 * h, top + 0.96 * h)], 0.105 * h, 0.068 * h),
    ])
}

/// An open hand, palm forward, fingers up (s: about its height; (cx, cy): the middle of the palm).
func handPath(_ cx: Float, _ cy: Float, _ s: Float) -> CGPath {
    var parts: [CGPath] = [smooth([P(cx - 0.19 * s, cy - 0.1 * s), P(cx + 0.2 * s, cy - 0.11 * s), P(cx + 0.2 * s, cy + 0.08 * s),
                                   P(cx + 0.14 * s, cy + 0.22 * s), P(cx - 0.13 * s, cy + 0.22 * s), P(cx - 0.19 * s, cy + 0.06 * s)])]
    let lengths: [Float] = [0.31, 0.38, 0.36, 0.28]
    let fan: [Float] = [-10, -3, 4, 12]
    for i in 0..<4 {
        let x = cx - 0.15 * s + Float(i) * 0.105 * s, y = cy - 0.06 * s
        let a = rad(fan[i]), l = lengths[i] * s
        parts.append(taper([P(x, y), P(x + sin(a) * l * 0.5, y - cos(a) * l * 0.5), P(x + sin(a) * l, y - cos(a) * l)], 0.1 * s, 0.078 * s))
    }
    parts.append(taper([P(cx - 0.12 * s, cy + 0.12 * s), P(cx - 0.27 * s, cy + 0.03 * s), P(cx - 0.36 * s, cy - 0.1 * s)], 0.12 * s, 0.085 * s))
    parts.append(taper([P(cx + 0.01 * s, cy + 0.15 * s), P(cx + 0.01 * s, cy + 0.46 * s)], 0.27 * s, 0.22 * s))
    return unionAll(parts)
}

/// A rough lump of stone (r: about its radius), irregular all round.
func rockPath(_ cx: Float, _ cy: Float, _ r: Float, seed: UInt64) -> CGPath {
    var rng = RNG(s: seed)
    return smooth((0..<11).map { k -> CGPoint in
        let a = rad(Float(k) * 360 / 11)
        let rr = r * (0.78 + 0.32 * rng.next())
        return P(cx + cos(a) * rr, cy + sin(a) * rr * 0.86)
    })
}

/// Paints stone: rough, mottled, lit from the top left.
func stone(_ m: Field, base: Col, seed: UInt64, radius: Float = 30, rimColour: Col = WHITE) {
    let n = Noise(seed)
    let h = zip(blur(m, radius), field { x, y in n.ridged(x / 34, y / 34, 4) }) { d, r in d + r * 0.1 * d }
    lit(m, h, depth: radius * 2.6, Surface(colour: { x, y in
        base.mix(base.light(0.3), clamp01(0.5 + 0.6 * n.fbm(x / 22, y / 22, 4))).mix(base.dark(0.45), smoothstep(0.55, 0.9, n.ridged(x / 60 + 9, y / 60, 3)))
    }, ambient: 0.4, diffuse: 0.8, spec: 0.25, gloss: 12, rim: 0.3, rimColour: rimColour))
}

/// Paints ice along an axis: two facets (lit and shaded), frosted patches, bright edges.
func ice(_ m: Field, from a: CGPoint, to b: CGPoint, seed: UInt64, tint: Col = Col(0x8ED8FF), alpha: Float = 1) {
    let n = Noise(seed)
    let ax = Float(b.x - a.x), ay = Float(b.y - a.y), len = max(1, (ax * ax + ay * ay).squareRoot())
    paint(m, alpha) { x, y in
        let px = x - Float(a.x), py = y - Float(a.y)
        let across = (px * -ay + py * ax) / len, along = (px * ax + py * ay) / len / len
        let facet = across < 0 ? tint.light(0.45) : tint.dark(0.12)
        let frost = smoothstep(0.15, 0.75, 0.5 + 0.5 * n.fbm(x / 20, y / 20, 4))
        return facet.mix(WHITE, frost * 0.45 + along * 0.2)
    }
    let edge = rim(m, 5)
    shine(edge, WHITE, 0.85 * alpha)
    let ridge = mask(line([a, b], 3))
    shine(times(ridge, m), WHITE, 0.45 * alpha)
}

/// A shard of ice: a long six-sided crystal seen from the side, its tip pointed.
func shardPath(_ x: Float, _ y: Float, _ len: Float, _ w: Float, _ deg: Float) -> CGPath {
    placed(poly([P(0, -w / 2), P(len * 0.76, -w / 2), P(len, 0), P(len * 0.76, w / 2), P(0, w / 2)]), x, y, deg - 90)
}

func shardTip(_ x: Float, _ y: Float, _ len: Float, _ deg: Float) -> CGPoint {
    P(x + sin(rad(deg)) * len, y - cos(rad(deg)) * len)
}

/// Lightning: a jagged path between two points, each half split and nudged aside again and again.
func boltPoints(_ a: CGPoint, _ b: CGPoint, rough: Float, _ rng: inout RNG, detail: Int = 6) -> [CGPoint] {
    var pts = [a, b]
    var off = rough
    for _ in 0..<detail {
        var next: [CGPoint] = []
        for i in 0..<(pts.count - 1) {
            let p = pts[i], q = pts[i + 1]
            let dx = Float(q.x - p.x), dy = Float(q.y - p.y), len = max(1, (dx * dx + dy * dy).squareRoot())
            let o = (rng.next() - 0.5) * 2 * off
            next.append(p)
            next.append(P(Float(p.x + q.x) / 2 - dy / len * o, Float(p.y + q.y) / 2 + dx / len * o))
        }
        next.append(pts[pts.count - 1])
        pts = next
        off *= 0.55
    }
    return pts
}

/// Paints a bolt of lightning (and its forks): a white-hot core in a pale glow.
func lightningBolt(_ paths: [([CGPoint], Float)], colour: Col = Col(0xF4EE7C)) {
    var core = Field()
    for (pts, w) in paths {
        let p = CGMutablePath()
        p.addLines(between: pts)
        core = plus(core, strokeMask(p, w))
    }
    darkEdge(core, width: 5, alpha: 0.35)
    glow(core, colour, radius: 30, 0.9)
    glow(core, colour.light(0.3), radius: 10, 1.2)
    shine(core, WHITE, 1)
    paint(core, WHITE, 0.9)
}

/// A billowing cloud made of round puffs: each puff a soft ball lit on its own, creases shaded where
/// they meet, the edges wispy; dark underneath if it is a storm cloud.
func cloud(_ big: [(Float, Float, Float)], seed: UInt64, storm: Bool) -> Field {
    let n = Noise(seed)
    // every big puff carries smaller billows round its top, so the cloud boils up like a real cumulus
    var puffs = big
    var rng = RNG(s: seed)
    for p in big {
        for k in 0..<6 {
            let a = rad(-165 + Float(k) * 30 + (rng.next() - 0.5) * 16)
            let r = p.2 * (0.34 + 0.16 * rng.next())
            puffs.append((p.0 + cos(a) * p.2 * 0.74, p.1 + sin(a) * p.2 * 0.74, r))
        }
    }
    var m = Field(), h = Field()
    for i in 0..<(N * N) {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let wob = n.fbm(x / 30, y / 30, 4) * 0.14 + n.fbm(x / 11, y / 11, 2) * 0.035
        let soft = n.fbm(x / 40, y / 40, 2) * 0.05
        var cover: Float = 0, sum: Float = 0
        for p in puffs {
            let r = hypot(x - p.0, y - p.1) / p.2
            let d = r + wob
            if d < 1 { cover = max(cover, clamp01((1 - d) * p.2 * 0.3)) }
            let e = min(1, r + soft)
            sum += exp((1 - e * e).squareRoot() * p.2 * 0.09)   // a soft maximum: billows melt into each other
        }
        m.v[i] = cover
        h.v[i] = log(sum) / 0.09
    }
    h = blur(h, 2)
    let crease = zip(h, blur(h, 16)) { a, b in clamp01((a - b) / 20 + 0.55) }
    let top = big.map { $0.1 - $0.2 }.min()!, bottom = big.map { $0.1 + $0.2 }.max()!
    darkEdge(m, width: 6, alpha: storm ? 0.85 : 0.6, colour: storm ? Col(0x0A0E16) : Col(0x1A2434))
    lit(m, h, depth: 0.9, Surface(colour: { x, y in
        let t = clamp01((y - top) / (bottom - top))
        let c = storm ? Col(0x8C96AA).mix(Col(0x1C212C), pow(t, 0.7)) : WHITE.mix(Col(0xA8B8CE), t * t)
        return c * (0.74 + 0.34 * crease.at(x, y)) * (0.96 + 0.06 * n.fbm(x / 14, y / 14, 3))
    }, ambient: storm ? 0.5 : 0.62, diffuse: 0.6, spec: 0.04, gloss: 6, rim: 0.35, rimColour: storm ? Col(0xB4C0D6) : WHITE))
    return m
}

/// A swirling whirlpool of energy (a portal): bright at its heart, arms spiralling in.
func vortex(_ cx: Float, _ cy: Float, _ R: Float, seed: UInt64, sx: Float = 1, sy: Float = 1) -> Field {
    let n = Noise(seed)
    let ramp = Ramp(stops: [(0, Col(0x1A0640), 0), (0.2, Col(0x3A1490), 0.85), (0.45, Col(0x7A3AE0), 1),
                            (0.68, Col(0xB07CFF), 1), (0.86, Col(0xE6D2FF), 1), (1, WHITE, 1)])
    var out = Field()
    for i in 0..<(N * N) {
        let dx = (Float(i % N) + 0.5 - cx) / (R * sx), dy = (Float(i / N) + 0.5 - cy) / (R * sy)
        let r = (dx * dx + dy * dy).squareRoot()
        if r > 1.25 { continue }
        let a = atan2(dy, dx) + 3.4 / (r + 0.32)
        let swirl = n.fbm(cos(a) * r * 3.2 + 5, sin(a) * r * 3.2 - 3, 5)
        let arms = 0.5 + 0.5 * sin(a * 3 + swirl * 2.2)
        var I = (0.42 + 0.5 * arms * (0.6 + 0.4 * swirl)) * (1 - smoothstep(0.6, 1.15, r)) + exp(-r * 5.5) * 0.9
        I = clamp01(I)
        out.v[i] = I
        if I > 0.05 {
            let (c, al) = ramp.at(I)
            cv.over(i, c, al)
        }
    }
    return out
}

/// A glassy bubble: clear in the middle, rimmed with colour, a bright window reflected in it.
func bubble(_ cx: Float, _ cy: Float, _ R: Float, tint: Col) {
    var m = Field()
    for i in 0..<(N * N) {
        let dx = Float(i % N) + 0.5 - cx, dy = Float(i / N) + 0.5 - cy
        let d = (dx * dx + dy * dy).squareRoot() / R
        if d > 1.02 { continue }
        let cover = clamp01((1.0 - d) * R * 0.6)
        m.v[i] = cover
        let nz = max(0, 1 - d * d).squareRoot(), fr = pow(1 - nz, 2.2)
        let film = Col(0.5 + 0.5 * sin(dy / R * 3 + 1), 0.5 + 0.5 * sin(dx / R * 3 + 2), 0.8)
        let c = tint.mix(WHITE, 0.35 * fr).mix(film, 0.12 * fr)
        cv.over(i, c, cover * (0.1 + 0.85 * fr))
    }
    let window = mask(rotated(ellipse(cx - R * 0.38, cy - R * 0.42, R * 0.3, R * 0.13), -40, cx - R * 0.38, cy - R * 0.42))
    shine(blur(window, R * 0.03), WHITE, 0.95)
    shine(blur(mask(circle(cx + R * 0.45, cy + R * 0.42, R * 0.08)), R * 0.03), WHITE, 0.6)
    glow(rim(m, R * 0.06), tint, radius: R * 0.08, 0.5)
}

func heartPath() -> CGPath {
    let h = CGMutablePath()
    h.move(to: P(C, 440))
    h.addCurve(to: P(60, 212), control1: P(170, 372), control2: P(60, 308))
    h.addCurve(to: P(C, 146), control1: P(60, 90), control2: P(216, 62))
    h.addCurve(to: P(452, 212), control1: P(296, 62), control2: P(452, 90))
    h.addCurve(to: P(C, 440), control1: P(452, 308), control2: P(342, 372))
    h.closeSubpath()
    return h
}

/// One feather pointing along +x from its root at the origin.
func featherPath(_ len: Float, _ w: Float) -> CGPath {
    let p = CGMutablePath()
    p.move(to: P(0, -w * 0.28))
    p.addCurve(to: P(len, w * 0.04), control1: P(len * 0.4, -w * 0.62), control2: P(len * 0.88, -w * 0.42))
    p.addCurve(to: P(0, w * 0.28), control1: P(len * 0.82, w * 0.42), control2: P(len * 0.4, w * 0.58))
    p.addQuadCurve(to: P(0, -w * 0.28), control: P(-w * 0.3, 0))
    p.closeSubpath()
    return p
}

func bez(_ a: CGPoint, _ b: CGPoint, _ c: CGPoint, _ d: CGPoint, _ t: Float) -> CGPoint {
    let u = 1 - t
    let k0 = u * u * u, k1 = 3 * u * u * t, k2 = 3 * u * t * t, k3 = t * t * t
    return P(k0 * Float(a.x) + k1 * Float(b.x) + k2 * Float(c.x) + k3 * Float(d.x),
             k0 * Float(a.y) + k1 * Float(b.y) + k2 * Float(c.y) + k3 * Float(d.y))
}

/// A dark figure (or hand) standing in fire: almost black, its edges glowing where the flames light it.
func firelit(_ m: Field) {
    darkEdge(m, width: 4, alpha: 0.6, colour: Col(0x1A0602))
    lit(m, dome(m, 10), depth: 26, Surface(colour: { _, _ in Col(0x2A120A) }, ambient: 0.6, diffuse: 0.35, spec: 0.1,
                                          gloss: 8, rim: 1.4, rimColour: Col(0xFF8A2A)))
    shine(times(rim(m, 7), field { _, y in 0.6 + 0.4 * (1 - y / 512) }), Col(0xFFA040), 0.9)
}

/// An arrow from its tail a to its head b, about s long.
func arrow(_ a: CGPoint, _ b: CGPoint, _ s: Float) {
    let ax = Float(a.x), ay = Float(a.y), bx = Float(b.x), by = Float(b.y)
    let ang = atan2(by - ay, bx - ax), ux = cos(ang), uy = sin(ang), px = -uy, py = ux
    let hb = P(bx - ux * s * 0.3, by - uy * s * 0.3)
    let head = mask(poly([b, P(Float(hb.x) + px * s * 0.13, Float(hb.y) + py * s * 0.13), P(Float(hb.x) + ux * s * 0.05, Float(hb.y) + uy * s * 0.05),
                          P(Float(hb.x) - px * s * 0.13, Float(hb.y) - py * s * 0.13)]))
    let shaft = mask(line([a, hb], s * 0.06))
    var fl = Field()
    for side: Float in [-1, 1] {
        fl = plus(fl, mask(smooth([P(ax + ux * s * 0.02, ay + uy * s * 0.02), P(ax + ux * s * 0.3, ay + uy * s * 0.3),
                                   P(ax + ux * s * 0.1 + px * side * s * 0.11, ay + uy * s * 0.1 + py * side * s * 0.11),
                                   P(ax - ux * s * 0.03 + px * side * s * 0.1, ay - uy * s * 0.03 + py * side * s * 0.1)])))
    }
    darkEdge(plus(plus(head, shaft), fl), width: 4, alpha: 0.8)
    lit(fl, dome(fl, 6), depth: 12, Surface(colour: { _, _ in Col(0xE6DED0) }, spec: 0.1))
    lit(shaft, dome(shaft, 4), depth: 10, Surface(colour: { _, _ in Col(0xA8743E) }, spec: 0.3))
    lit(head, dome(head, 8), depth: 20, Surface(colour: { _, _ in Col(0x9AA6B6) }, ambient: 0.45, diffuse: 0.6, spec: 1.2, gloss: 30))
}

// MARK: - the legacies

func accelix() {
    // a golden streak of speed: a blazing point racing right, its light smeared out behind it in a
    // sweeping swoosh of motion-blurred trails that flicker and thin away
    let n = Noise(21)
    let hx: Float = 386, hy: Float = 200, L: Float = 360
    let ramp = Ramp(stops: [(0, Col(0xB86A08), 0), (0.16, Col(0xD88A10), 0.55), (0.34, Col(0xEE9A14), 0.95),
                            (0.56, Col(0xFFC438), 1), (0.78, Col(0xFFE896), 1), (1, WHITE, 1)])
    var heat = Field()
    for i in 0..<(N * N) {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let u = (hx - x) / L                                  // 0 at the head, 1 at the tail
        if u < -0.3 || u > 1.1 { continue }
        let uc = max(0, u)
        let v = (y - hy - 150 * uc * uc) / 150               // the trail sweeps down behind it
        let w = 0.3 + 0.34 * uc
        let body = 1 - abs(v + n.fbm(u * 2 + 4, 0.5, 3) * 0.1) / w
        let streaks = n.fbm(u * 1.3 + 2, v * 6, 4) * 0.9 + n.fbm(u * 2.4, v * 20, 3) * 0.35
        let trail = (body * 0.85 + streaks * (0.45 + 0.5 * uc) * smoothstep(-0.7, 0.1, body)) * pow(clamp01(1 - uc), 1.0) - uc * 0.18
        let r = hypot(x - hx, y - hy)
        let I = clamp01(max(trail * smoothstep(-0.1, 0.03, u), max(0, exp(-r / 42) * 1.55 - 0.15)))
        heat.v[i] = I
        if I > 0.01 {
            let (c, al) = ramp.at(I)
            cv.over(i, c, al)
        }
    }
    glow(heat, Col(0xFFA010), radius: 14, 0.8)
    glow(heat, Col(0xFF8A00), radius: 40, 0.45)
    shine(blur(mask(circle(hx, hy, 26)), 12), WHITE, 1)
    var rng = RNG(s: 9)
    for _ in 0..<12 {
        let u = 0.15 + rng.next() * 0.75, x = hx - u * L
        let y = hy + 150 * u * u + (rng.next() - 0.5) * 2 * (50 + 90 * u)
        streak(P(x - 20 - 30 * (1 - u), y), P(x, y), 5, Col(0xFFB020))
    }
}

func avex() {
    // a white wing raised up and to the right: flight feathers fanning from the wrist, shorter ones
    // hanging from the arm, soft coverts over their roots; every feather lit on its own, its barbs showing
    let n = Noise(31)
    let shoulder = P(92, 312), c1 = P(100, 196), c2 = P(178, 114), wrist = P(286, 110)
    func arm(_ t: Float) -> CGPoint { bez(shoulder, c1, c2, wrist, t) }
    var feathers: [(CGPath, Float, CGPoint, Float, Int)] = []   // path, angle, root, length, row
    let primaries: [(Float, Float)] = [(45, 0.74), (32, 0.83), (19, 0.92), (6, 0.98), (-7, 1.0), (-20, 0.9)]
    for (a, l) in primaries {
        let root = P(Float(wrist.x) - 8 + a * 0.4, Float(wrist.y) + 6 + a * 0.5)
        feathers.append((placed(featherPath(220 * l, 56), Float(root.x), Float(root.y), a), a, root, 220 * l, 0))
    }
    for t: Float in [0.86, 0.7, 0.54, 0.38, 0.22, 0.08] {
        let a = 72 - 22 * t, root = arm(t), l = 150 + 40 * t
        feathers.append((placed(featherPath(l, 60), Float(root.x), Float(root.y), a), a, root, l, 1))
    }
    for t: Float in [1.0, 0.84, 0.68, 0.52, 0.36, 0.2, 0.05] {
        let a = 66 - 26 * t, root = arm(t), l = 88 + 30 * t
        feathers.append((placed(featherPath(l, 54), Float(root.x), Float(root.y), a), a, root, l, 2))
    }
    let armPath = taper([shoulder, arm(0.33), arm(0.66), P(Float(wrist.x) + 18, Float(wrist.y) - 4)], 76, 46)
    var whole = mask(armPath)
    for f in feathers { whole = plus(whole, mask(f.0)) }
    glow(whole, Col(0x9FDCFF), radius: 34, 0.55)
    darkEdge(whole, width: 5, alpha: 0.75, colour: Col(0x0E1626))
    let rows = [Col(0xC4D4EA), Col(0xDCE8F6), Col(0xF2F7FF)]
    for (k, f) in feathers.enumerated() {
        let fm = roughen(mask(f.0), 2.2, scale: 9, seed: UInt64(k + 1))
        let ca = cos(rad(f.1)), sa = sin(rad(f.1)), rx = Float(f.2.x), ry = Float(f.2.y), len = f.3
        let base = rows[f.4]
        lit(fm, blur(fm, 7), depth: 18, Surface(colour: { x, y in
            let along = (x - rx) * ca + (y - ry) * sa, across = -(x - rx) * sa + (y - ry) * ca
            let barbs = n.fbm(along / 26 + abs(across) / 5, across / 40, 3)
            let tip = clamp01(along / len)
            return base.mix(WHITE, tip * 0.35) * (0.9 + 0.12 * barbs)
        }, ambient: 0.55, diffuse: 0.55, spec: 0.12, gloss: 8, rim: 0.25))
        let shaft = mask(placed(line([P(6, 0), P(len * 0.86, 1)], 2.6), rx, ry, f.1))
        paint(times(shaft, fm), Col(0x8496B4), 0.6)
    }
    // the arm: soft down, small feathers lying over each other like scales
    let armMask = roughen(mask(armPath), 4, scale: 12, seed: 77)
    let scales = field { x, y in let (f1, _) = n.cells(x / 15 + 0.3 * y / 15, y / 13); return 1 - f1 }
    let armHeight = zip(blur(armMask, 18), scales) { d, sc in d + sc * 0.05 * d }
    lit(armMask, armHeight, depth: 40, Surface(colour: { x, y in Col(0xF2F6FF) * (0.93 + 0.09 * n.fbm(x / 8, y / 8, 3)) },
                                              ambient: 0.6, diffuse: 0.5, spec: 0.15, rim: 0.2))
}

func glacen() {
    // a cluster of ice crystals growing up out of frost, cold mist curling round their feet
    let bx: Float = C, by: Float = 404
    let shards: [(Float, Float, Float, Float)] = [   // x offset, angle, length, width
        (-36, -44, 210, 64), (34, 42, 200, 62), (-14, -16, 316, 88), (18, 12, 280, 82),
        (-64, -66, 130, 48), (64, 64, 136, 48), (0, 2, 150, 60),
    ]
    var all = Field()
    for s in shards { all = plus(all, mask(shardPath(bx + s.0, by, s.2, s.3, s.1))) }
    let base = roughen(mask(ellipse(bx, by + 8, 150, 40)), 10, scale: 24, seed: 8)
    all = plus(all, base)
    glow(all, Col(0x7FD4FF), radius: 34, 0.85)
    darkEdge(all, width: 5, alpha: 0.75, colour: Col(0x06182A))
    for (k, s) in shards.enumerated() {
        let m = roughen(mask(shardPath(bx + s.0, by, s.2, s.3, s.1)), 2.5, scale: 14, seed: UInt64(20 + k))
        ice(m, from: P(bx + s.0, by), to: shardTip(bx + s.0, by, s.2, s.1), seed: UInt64(40 + k), alpha: 0.92)
    }
    let n = Noise(9)
    lit(base, blur(base, 14), depth: 30, Surface(colour: { x, y in Col(0xE6F6FF) * (0.92 + 0.1 * n.fbm(x / 12, y / 12, 3)) },
                                               ambient: 0.62, diffuse: 0.45, spec: 0.3, rim: 0.3, rimColour: Col(0xBFEFFF)))
    let mist = field { x, y in
        let d = hypot((x - bx) / 200, (y - by + 10) / 60)
        return clamp01((1 - d) * 1.4) * smoothstep(0.0, 0.6, 0.5 + 0.5 * n.fbm(x / 40, y / 22, 4))
    }
    shine(mist, Col(0xDDF6FF), 0.55)
    sparkle(C - 70, 150, 26, Col(0xDFF6FF))
    sparkle(C + 96, 210, 18, Col(0xDFF6FF))
}

func kineticDetonation() {
    // an explosion: billowing fire bursting out round a white-hot heart, dark smoke rolling at its
    // edge, shattered rock flung out in every direction trailing heat
    let n = Noise(41)
    let ramp = Ramp(stops: [(0, Col(0x1A1410), 0), (0.06, Col(0x2E2420), 0.85), (0.15, Col(0x4E2818), 1), (0.27, Col(0xB0340C), 1),
                            (0.44, Col(0xFF6E1A), 1), (0.62, Col(0xFFAE40), 1), (0.8, Col(0xFFE29A), 1), (1, WHITE, 1)])
    var rng = RNG(s: 77)
    var debris: [(Float, Float, Float, Float)] = []   // angle, distance, radius, trail length
    for k in 0..<8 {
        let a = Float(k) * 45 + 10 + (rng.next() - 0.5) * 30
        debris.append((a, 176 + rng.next() * 56, 8 + rng.next() * 8, 70 + rng.next() * 50))
    }
    for d in debris {
        let ux = cos(rad(d.0)), uy = sin(rad(d.0))
        let x = C + ux * d.1, y = C + uy * d.1
        streak(P(x - ux * d.3, y - uy * d.3), P(x, y), d.2 * 1.6, Col(0xFF6A1A))
    }
    var heat = Field()
    for i in 0..<(N * N) {
        let dx = Float(i % N) + 0.5 - C, dy = Float(i / N) + 0.5 - C
        let r = max(0.001, (dx * dx + dy * dy).squareRoot())
        let ux = dx / r, uy = dy / r
        let jets = pow(n.ridged(ux * 3.2 + 11, uy * 3.2 - 4, 3), 3)
        let R = 128 + 50 * n.fbm(ux * 1.6 + 3, uy * 1.6 - 2, 4) + 60 * jets
        let billow = n.fbm(Float(i % N) / 44, Float(i / N) / 44, 5)
        let I = clamp01(1.08 - r / R + billow * 0.28)
        heat.v[i] = I
        if I > 0.01 {
            let (c, al) = ramp.at(I)
            cv.over(i, c, al)
        }
    }
    glow(heat, Col(0xFF6A1A), radius: 22, 0.8)
    glow(heat, Col(0xFF4A00), radius: 50, 0.5)
    shine(blur(mask(circle(C, C, 50)), 26), WHITE, 0.8)
    for d in debris {
        let x = C + cos(rad(d.0)) * d.1, y = C + sin(rad(d.0)) * d.1
        let rock = roughen(mask(rockPath(x, y, d.2, seed: UInt64(d.1))), 1.5, scale: 6)
        darkEdge(rock, width: 3, alpha: 0.7)
        stone(rock, base: Col(0x4A3A32), seed: UInt64(d.0 + 400), radius: 5, rimColour: Col(0xFF9A4A))
    }
}

func lumen() {
    fire(C, 436, width: 320, height: 380, seed: 2)
    ember(124, 140, 7)
    ember(396, 98, 6)
    ember(416, 200, 5)
}

func novis() {
    // a figure of pale shimmering light, as if made of bent air, fading away from the feet up
    let n = Noise(51)
    let f = roughen(mask(figurePath(C, 44, 416)), 3, scale: 16, seed: 5)
    glow(f, Col(0xBFD8F2), radius: 26, 0.75)
    darkEdge(f, width: 4, alpha: 0.55, colour: Col(0x142030))
    glassy(f, dome(f, 14), depth: 32, tint: { x, y in Col(0xCFE2F6).mix(Col(0x7FA4D0), clamp01(0.5 + 0.6 * n.fbm(x / 40, y / 90, 4))) }, body: 0.5)
    shine(times(f, field { x, y in smoothstep(0.6, 0.92, 0.5 + 0.5 * n.fbm((x + y * 0.5) / 22, y / 140, 3)) }), WHITE, 0.55)
    shine(rim(f, 6), WHITE, 0.9)
    fadeAway(C, 250, C, 452)
    specks(f, from: 290, to: 470, horizontal: false, seed: 11)
    sparkle(C + 112, 108, 26, Col(0xE6F2FF))
}

func noxen() {
    // a cat's eye glowing green in the dark: a slit pupil, a fiery iris, wet and gleaming
    let n = Noise(61)
    let lid = CGMutablePath()
    lid.move(to: P(40, C))
    lid.addCurve(to: P(472, C - 4), control1: P(150, 96), control2: P(366, 92))
    lid.addCurve(to: P(40, C), control1: P(366, 412), control2: P(150, 412))
    lid.closeSubpath()
    let eye = roughen(mask(lid), 3, scale: 30, seed: 12)
    glow(eye, Col(0x7BE37A), radius: 40, 0.6)
    darkEdge(eye, width: 9, alpha: 0.95, colour: Col(0x040A06))
    paint(eye) { x, y in Col(0x16241A).mix(Col(0x050A06), clamp01((y - 100) / 300)) }
    let irisR: Float = 118
    let ramp = Ramp(stops: [(0, Col(0xFFF6B0), 1), (0.25, Col(0xD8FF7A), 1), (0.55, Col(0x7ADC4A), 1), (0.85, Col(0x2A8A26), 1), (1, Col(0x0A3A0E), 1)])
    var iris = Field()
    for i in 0..<(N * N) where eye.v[i] > 0.01 {
        let dx = Float(i % N) + 0.5 - C, dy = Float(i / N) + 0.5 - C
        let r = (dx * dx + dy * dy).squareRoot()
        if r > irisR + 2 { continue }
        let a = atan2(dy, dx)
        let fibres = n.fbm(a * 9, r / 14, 4)
        let t = clamp01(r / irisR + fibres * 0.12)
        var (c, _) = ramp.at(t)
        c = c * (0.85 + 0.3 * n.ridged(a * 16, r / 30, 3))
        let cover = clamp01(irisR + 1 - r) * eye.v[i]
        iris.v[i] = cover
        cv.over(i, c, cover)
    }
    glow(iris, Col(0x6BFF5A), radius: 30, 0.5)
    let pupil = roughen(mask(ellipse(C, C, 20, 96)), 1.5, scale: 20, seed: 3)
    glow(pupil, BLACK, radius: 10, 0)
    paint(blur(pupil, 5), Col(0x020402), 0.7)
    paint(pupil, Col(0x010201))
    paint(times(eye, field { x, y in clamp01(1 - (y - 96) / 120) }), BLACK, 0.55)
    shine(blur(mask(rotated(ellipse(C - 48, C - 50, 30, 18), -30, C - 48, C - 50)), 4), WHITE, 0.95)
    shine(blur(mask(circle(C + 40, C + 48, 8)), 3), WHITE, 0.6)
    shine(times(rim(eye, 10), field { _, y in clamp01((y - C) / 160) }), Col(0x9AE88A), 0.4)
}

func pondus() {
    // a boulder of impossibly dense violet stone, crystals breaking through it, the ground sagging
    // under its weight
    let n = Noise(71)
    paint(blur(mask(ellipse(C, 416, 176, 30)), 14), BLACK, 0.6)
    for (r, a): (Float, Float) in [(200, 0.55), (236, 0.3)] {
        glow(strokeMask(ellipse(C, 418, r, r * 0.17), 4), Col(0xA98BFF), radius: 5, a)
    }
    let rock = roughen(mask(rockPath(C, 250, 176, seed: 5)), 12, scale: 40, seed: 6)
    glow(rock, Col(0xA98BFF), radius: 30, 0.5)
    darkEdge(rock, width: 6, alpha: 0.85, colour: Col(0x0A0614))
    stone(rock, base: Col(0x5A4E78), seed: 72, radius: 40, rimColour: Col(0xC8B4FF))
    let veins = times(rock, field { x, y in smoothstep(0.74, 0.9, n.ridged(x / 80, y / 80, 4)) })
    glow(veins, Col(0xA98BFF), radius: 8, 1.1)
    shine(veins, Col(0xE6DCFF), 0.9)
    for (x, y, l, a): (Float, Float, Float, Float) in [(C - 40, 120, 90, -18), (C + 10, 108, 120, 8), (C + 64, 128, 80, 30)] {
        let m = mask(shardPath(x, y + 40, l, l * 0.36, a))
        darkEdge(m, width: 3, alpha: 0.6)
        ice(m, from: P(x, y + 40), to: shardTip(x, y + 40, l, a), seed: UInt64(x), tint: Col(0xA98BFF))
        glow(m, Col(0xA98BFF), radius: 14, 0.6)
    }
}

func regeneras() {
    // a living heart, glossy and warm, healing light spiralling round it
    let n = Noise(81)
    let heart = roughen(mask(heartPath()), 3, scale: 50, seed: 7)
    stream(arc(C, 290, 230, 70, 200, 340, tilt: -14), 4, 16, Col(0xFF9AC0), 0.8, seed: 3)
    glow(heart, Col(0xFF7FA8), radius: 34, 0.85)
    darkEdge(heart, width: 6, alpha: 0.8, colour: Col(0x2A0410))
    let deep = blur(heart, 50)
    lit(heart, dome(heart, 48), depth: 120, Surface(colour: { x, y in
        Col(0xA80C34).mix(Col(0xFF4C7C), clamp01(deep.at(x, y) * 1.1 - 0.15)) * (0.95 + 0.08 * n.fbm(x / 26, y / 26, 3))
    }, ambient: 0.45, diffuse: 0.7, spec: 0.9, gloss: 36, rim: 0.35, rimColour: Col(0xFF9AC0)))
    shine(blur(mask(rotated(ellipse(150, 176, 54, 24), -32, 150, 176)), 10), WHITE, 0.6)
    stream(arc(C, 290, 230, 70, 340, 470, tilt: -14), 16, 4, Col(0xFF9AC0), 1, seed: 4)
    sparkle(382, 92, 30, Col(0xFFD6E6))
    sparkle(96, 330, 20, Col(0xFFD6E6))
    sparkle(420, 300, 16, Col(0xFFD6E6))
}

func sturma() {
    // a black storm cloud, lightning tearing out of it, the cloud lit from inside by the flash
    var rng = RNG(s: 17)
    let trunk = boltPoints(P(262, 250), P(206, 476), rough: 46, &rng)
    let fork = boltPoints(trunk[trunk.count / 2], P(320, 430), rough: 30, &rng, detail: 5)
    let twig = boltPoints(trunk[trunk.count / 3], P(150, 380), rough: 20, &rng, detail: 5)
    lightningBolt([(trunk, 13), (fork, 7), (twig, 4)])
    let c = cloud([(136, 222, 80), (226, 170, 102), (330, 188, 92), (396, 240, 62), (108, 272, 56), (250, 258, 84), (330, 270, 64)],
                  seed: 13, storm: true)
    shine(times(c, blur(mask(circle(256, 280, 80)), 44)), Col(0xE8EEFF), 0.45)
}

func submari() {
    // air bubbles rising through deep water, a stream of tiny ones trailing after them
    var all = Field()
    let bubbles: [(Float, Float, Float)] = [(210, 316, 126), (366, 166, 70), (190, 104, 42), (330, 62, 22), (404, 300, 30), (120, 200, 20)]
    for b in bubbles { all = plus(all, mask(circle(b.0, b.1, b.2))) }
    glow(all, Col(0x3FB2E0), radius: 30, 0.55)
    darkEdge(all, width: 4, alpha: 0.55, colour: Col(0x04182A))
    for b in bubbles { bubble(b.0, b.1, b.2, tint: Col(0x48BEEC)) }
    var rng = RNG(s: 5)
    for k in 0..<10 {
        let y = 460 - Float(k) * 30, x = 320 + sin(Float(k) * 1.3) * 14 + rng.next() * 6
        bubble(x, y, 5 + rng.next() * 5, tint: Col(0x7FD8FF))
    }
}

func telekinesis() {
    // a rock held up in the air by the mind, violet streams of force wound round it
    let violet = Col(0xC77BE8)
    glow(blur(mask(ellipse(C, 430, 150, 26)), 10), violet, radius: 20, 0.8)
    stream(arc(C, 240, 196, 60, 180, 360, tilt: -12), 4, 14, violet, 0.8, seed: 1)
    stream(arc(C, 250, 176, 92, 200, 340, tilt: 24), 3, 10, violet, 0.6, seed: 2)
    let rock = roughen(mask(rockPath(C, 236, 118, seed: 9)), 6, scale: 26, seed: 9)
    glow(rock, violet, radius: 30, 0.8)
    darkEdge(rock, width: 6, alpha: 0.85, colour: Col(0x0C0614))
    stone(rock, base: Col(0x7A7486), seed: 33, radius: 30, rimColour: Col(0xE0B4FF))
    stream(arc(C, 240, 196, 60, 0, 180, tilt: -12), 14, 4, violet, 1, seed: 3)
    stream(arc(C, 250, 176, 92, 20, 160, tilt: 24), 10, 3, violet, 0.9, seed: 4)
    for (x, y, r): (Float, Float, Float) in [(110, 140, 9), (402, 120, 7), (420, 330, 8), (96, 350, 6), (C, 400, 7)] {
        let m = roughen(mask(rockPath(x, y, r, seed: UInt64(x))), 1.5, scale: 6)
        glow(m, violet, radius: 10, 1)
        stone(m, base: Col(0x8A8496), seed: UInt64(y), radius: 4)
    }
}

func teletras() {
    // a swirling portal: violet arms spiralling into a white-hot heart
    let v = vortex(C, C, 214, seed: 7)
    glow(v, Col(0x9B5CF0), radius: 30, 0.7)
    shine(blur(mask(circle(C, C, 40)), 20), WHITE, 0.9)
    sparkle(C + 166, C - 150, 24, Col(0xD8C0FF))
    sparkle(C - 170, C + 146, 18, Col(0xD8C0FF))
}

func ximic() {
    // a glass prism: one white beam in, every colour fanning out
    let tri = roughen(mask(poly([P(C - 16, 66), P(C + 150, 370), P(C - 182, 370)])), 2, scale: 30)
    let entry = P(C - 100, 232), exit = P(C + 70, 226)
    let beam = mask(taper([P(28, 300), entry], 16, 12))
    glow(beam, WHITE, radius: 14, 0.8)
    shine(beam, WHITE, 1)
    var spectrum = Field()
    for i in 0..<(N * N) {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let dx = x - Float(exit.x), dy = y - Float(exit.y)
        if dx < 0 { continue }
        let a = atan2(dy, dx) * 180 / .pi
        let t = (a + 28) / 56
        if t < -0.1 || t > 1.1 { continue }
        let fade = (1 - smoothstep(70, 180, dx)) * smoothstep(0, 40, dx)
        let edge = smoothstep(-0.1, 0.04, t) * (1 - smoothstep(0.96, 1.1, t))
        let hue = clamp01(t)
        let c = Ramp(stops: [(0, Col(0xFF3030), 1), (0.2, Col(0xFF9A2E), 1), (0.4, Col(0xFFEA3A), 1), (0.6, Col(0x40E06A), 1),
                             (0.8, Col(0x3A8AFF), 1), (1, Col(0x9A4AF0), 1)]).at(hue).0
        spectrum.v[i] = fade * edge
        cv.add(i, c, fade * edge * 0.95)
    }
    glow(spectrum, Col(0xFFFFFF), radius: 16, 0.2)
    glow(tri, WHITE, radius: 26, 0.45)
    darkEdge(tri, width: 5, alpha: 0.75, colour: Col(0x101626))
    glassy(tri, dome(tri, 18), depth: 40, tint: { x, y in Col(0xE4EEFA).mix(Col(0x9AB2D6), clamp01((y - 66) / 300)) }, body: 0.22)
    shine(rim(tri, 6), WHITE, 1)
    shine(rim(tri, 16), Col(0xCFE2FF), 0.35)
    shine(blur(mask(taper([entry, P(C - 30, 230)], 12, 5)), 4), WHITE, 0.75)
    let ex = Float(entry.x), ey = Float(entry.y), xx = Float(exit.x), xy = Float(exit.y)
    let inside = Ramp(stops: [(0, Col(0xFF4040), 1), (0.25, Col(0xFFB03A), 1), (0.5, Col(0xF0F060), 1), (0.72, Col(0x50E080), 1), (1, Col(0x5A7AFF), 1)])
    for i in 0..<(N * N) where tri.v[i] > 0.5 {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let along = (x - ex) / (xx - ex)
        if along < 0 || along > 1 { continue }
        let half = 3 + 20 * along, t = (y - (ey + (xy - ey) * along)) / half
        if abs(t) > 1.2 { continue }
        let k = (1 - smoothstep(0.8, 1.2, abs(t))) * (0.25 + 0.45 * along)
        cv.add(i, inside.at(clamp01(t * 0.5 + 0.5)).0, k)
    }
}

// MARK: - the abilities

func iceball() {
    // a ball of ice, frosted and cracked, a crust of spikes round it, cold mist curling off
    let n = Noise(91)
    var m = Field()
    for i in 0..<(N * N) {
        let dx = Float(i % N) + 0.5 - C, dy = Float(i / N) + 0.5 - C
        let r = (dx * dx + dy * dy).squareRoot()
        let a = atan2(dy, dx)
        let R = 168 + 22 * pow(n.ridged(cos(a) * 4 + 3, sin(a) * 4, 3), 4) + 6 * n.fbm(cos(a) * 9, sin(a) * 9, 2)
        m.v[i] = clamp01(R - r)
    }
    m = roughen(m, 3, scale: 12, seed: 2)
    glow(m, Col(0x7FD4FF), radius: 40, 0.85)
    darkEdge(m, width: 6, alpha: 0.8, colour: Col(0x06182A))
    let h = zip(blur(m, 60), field { x, y in n.fbm(x / 20, y / 20, 3) }) { d, f in d + f * 0.03 * d }
    lit(m, h, depth: 150, Surface(colour: { x, y in
        let (f1, f2) = n.cells(x / 46, y / 46)
        let crack = 1 - smoothstep(0.0, 0.06, f2 - f1)
        let frost = smoothstep(0.2, 0.8, 0.5 + 0.5 * n.fbm(x / 18, y / 18, 4))
        return Col(0x5AB4EA).mix(Col(0xD4F2FF), frost * 0.7).mix(WHITE, crack * 0.8)
    }, ambient: 0.55, diffuse: 0.55, spec: 0.9, gloss: 30, rim: 0.6, rimColour: Col(0xDFF8FF)))
    shine(rim(m, 10), WHITE, 0.5)
    let mist = field { x, y in
        let d = hypot(x - C, y - C)
        return clamp01((d - 150) / 60) * clamp01((250 - d) / 50) * smoothstep(0.1, 0.7, 0.5 + 0.5 * n.fbm(x / 30, y / 30, 4))
    }
    shine(mist, Col(0xE6F8FF), 0.5)
    sparkle(C + 112, C - 118, 28, Col(0xE6F8FF))
}

func icicles() {
    // spikes of ice bursting up out of the frozen ground
    func spike(_ x: Float, _ base: Float, _ h: Float, _ w: Float, _ lean: Float) -> CGPath {
        let p = CGMutablePath()
        p.move(to: P(x - w / 2, base))
        p.addCurve(to: P(x + lean, base - h), control1: P(x - w * 0.42, base - h * 0.42), control2: P(x + lean - w * 0.08, base - h * 0.82))
        p.addCurve(to: P(x + w / 2, base), control1: P(x + lean + w * 0.08, base - h * 0.82), control2: P(x + w * 0.42, base - h * 0.42))
        p.closeSubpath()
        return p
    }
    let spikes: [(Float, Float, Float, Float)] = [(-132, 200, 92, -30), (126, 236, 98, 26), (-60, 150, 70, -14), (66, 170, 74, 12), (0, 372, 124, 4)]
    var all = Field()
    for s in spikes { all = plus(all, mask(spike(C + s.0, 424, s.1, s.2, s.3))) }
    let ground = roughen(mask(smooth([P(C - 214, 424), P(C - 120, 396), P(C, 402), P(C + 120, 394), P(C + 218, 420), P(C + 150, 456), P(C, 462), P(C - 150, 456)])), 8, scale: 20, seed: 4)
    all = plus(all, ground)
    glow(all, Col(0x7FD4FF), radius: 34, 0.8)
    darkEdge(all, width: 5, alpha: 0.8, colour: Col(0x06182A))
    for (k, s) in spikes.enumerated() {
        let m = roughen(mask(spike(C + s.0, 424, s.1, s.2, s.3)), 2.5, scale: 14, seed: UInt64(k + 3))
        if k == spikes.count - 1 { darkEdge(m, width: 4, alpha: 0.6, colour: Col(0x06182A)) }
        ice(m, from: P(C + s.0, 424), to: P(C + s.0 + s.3, 424 - s.1), seed: UInt64(60 + k))
    }
    let n = Noise(4)
    lit(ground, blur(ground, 12), depth: 26, Surface(colour: { x, y in Col(0xE8F6FF) * (0.92 + 0.1 * n.fbm(x / 10, y / 10, 3)) },
                                                   ambient: 0.62, diffuse: 0.45, spec: 0.25, rim: 0.3, rimColour: Col(0xBFEFFF)))
    sparkle(C - 150, 150, 22, Col(0xE6F8FF))
    sparkle(C + 64, 70, 18, Col(0xE6F8FF))
}

func iceHands() {
    // a hand turned to clear, cracked ice, crystals growing out of every fingertip
    let n = Noise(101)
    let cx: Float = C + 10, cy: Float = 322, s: Float = 330
    let hand = roughen(mask(handPath(cx, cy, s)), 3, scale: 16, seed: 21)
    let lengths: [Float] = [0.31, 0.38, 0.36, 0.28], fan: [Float] = [-10, -3, 4, 12]
    var tips: [(Float, Float, Float)] = []
    for i in 0..<4 {
        let x = cx - 0.15 * s + Float(i) * 0.105 * s, y = cy - 0.06 * s, a = rad(fan[i]), l = lengths[i] * s - 16
        tips.append((x + sin(a) * l, y - cos(a) * l, fan[i]))
    }
    tips.append((cx - 0.33 * s, cy - 0.07 * s, -56))
    var shards: [(Float, Float, Float, Float, Float)] = []   // x, y, length, width, angle
    for (k, t) in tips.enumerated() {
        shards.append((t.0, t.1, 64 + Float(k % 3) * 16, 26, t.2 - 9))
        shards.append((t.0, t.1 + 6, 40 + Float(k % 2) * 12, 18, t.2 + 22))
    }
    var all = hand
    for sh in shards { all = plus(all, mask(shardPath(sh.0, sh.1, sh.2, sh.3, sh.4))) }
    glow(all, Col(0x7FD4FF), radius: 34, 0.85)
    darkEdge(all, width: 5, alpha: 0.8, colour: Col(0x06182A))
    for (k, sh) in shards.enumerated() {
        let m = roughen(mask(shardPath(sh.0, sh.1, sh.2, sh.3, sh.4)), 1.5, scale: 10, seed: UInt64(k + 3))
        ice(m, from: P(sh.0, sh.1), to: shardTip(sh.0, sh.1, sh.2, sh.4), seed: UInt64(70 + k))
    }
    glassy(hand, dome(hand, 14), depth: 30, tint: { x, y in
        let frost = smoothstep(0.2, 0.8, 0.5 + 0.5 * n.fbm(x / 18, y / 18, 4))
        return Col(0x4CB0EA).mix(Col(0xE0F6FF), frost * 0.65)
    }, body: 0.74)
    shine(times(hand, field { x, y in let (f1, f2) = n.cells(x / 40, y / 40); return 1 - smoothstep(0, 0.05, f2 - f1) }), WHITE, 0.55)
    shine(rim(hand, 6), WHITE, 0.75)
    sparkle(C + 150, 70, 22, Col(0xE6F8FF))
}

func freezeWater() {
    // a breaking wave, its crest frozen solid into ice in mid-air, frozen spray flying off it
    let n = Noise(111)
    let w = CGMutablePath()
    w.move(to: P(40, 452))
    w.addCurve(to: P(246, 140), control1: P(66, 300), control2: P(138, 150))
    w.addCurve(to: P(458, 228), control1: P(358, 126), control2: P(454, 168))
    w.addCurve(to: P(352, 256), control1: P(460, 272), control2: P(394, 286))
    w.addCurve(to: P(472, 452), control1: P(318, 332), control2: P(404, 432))
    w.closeSubpath()
    let wave = roughen(mask(w), 5, scale: 26, seed: 31)
    glow(wave, Col(0x7FD4FF), radius: 30, 0.6)
    darkEdge(wave, width: 6, alpha: 0.85, colour: Col(0x04182A))
    lit(wave, dome(wave, 34), depth: 80, Surface(colour: { x, y in
        let t = clamp01((y - 130) / 320)
        let foam = smoothstep(0.55, 0.85, 0.5 + 0.5 * n.fbm(x / 16, y / 30, 4)) * (1 - t)
        return Col(0x48C8F0).mix(Col(0x0A3A78), t).mix(WHITE, foam * 0.6)
    }, ambient: 0.5, diffuse: 0.6, spec: 0.9, gloss: 40, rim: 0.3, rimColour: Col(0xBFF0FF)))
    let frozen = times(wave, roughen(mask(poly([P(150, 100), P(480, 100), P(480, 300), P(392, 340), P(330, 262), P(268, 252), P(214, 196)])), 8, scale: 18, seed: 32))
    ice(frozen, from: P(250, 300), to: P(420, 140), seed: 33, tint: Col(0xA8E6FF))
    let n2 = Noise(34)
    shine(times(frozen, field { x, y in let (f1, f2) = n2.cells(x / 36, y / 36); return 1 - smoothstep(0, 0.05, f2 - f1) }), WHITE, 0.7)
    for (x, y, a, l): (Float, Float, Float, Float) in [(420, 120, 40, 40), (460, 170, 70, 32), (370, 96, 10, 36)] {
        let m = mask(shardPath(x, y, l, l * 0.4, a))
        darkEdge(m, width: 3, alpha: 0.6, colour: Col(0x06182A))
        ice(m, from: P(x, y), to: shardTip(x, y, l, a), seed: UInt64(y))
    }
    sparkle(300, 130, 26, Col(0xE6F8FF))
}

func kineticCharge() {
    // a pebble charged with force: dark stone split by glowing seams, sparks crackling round it
    let n = Noise(121)
    let rock = roughen(mask(rockPath(C, C, 150, seed: 14)), 8, scale: 30, seed: 14)
    glow(rock, Col(0xFF6A3D), radius: 44, 0.9)
    darkEdge(rock, width: 6, alpha: 0.85, colour: Col(0x0E0604))
    stone(rock, base: Col(0x4E4440), seed: 122, radius: 36, rimColour: Col(0xFF9A5A))
    let seams = times(rock, field { x, y in
        let (f1, f2) = n.cells(x / 70 + 0.3, y / 70)
        return (1 - smoothstep(0.0, 0.08, f2 - f1)) * clamp01(1.4 - hypot(x - C, y - C) / 140)
    })
    glow(seams, Col(0xFF5A1D), radius: 10, 1.2)
    shine(seams, Col(0xFFC070), 1)
    shine(map(seams) { $0 * $0 }, WHITE, 0.7)
    var rng = RNG(s: 23)
    for k in 0..<5 {
        let a = Float(k) * 72 + 20, r0: Float = 150, r1: Float = 210
        let p0 = P(C + cos(rad(a)) * r0, C + sin(rad(a)) * r0), p1 = P(C + cos(rad(a + 14)) * r1, C + sin(rad(a + 14)) * r1)
        let spark = boltPoints(p0, p1, rough: 18, &rng, detail: 4)
        let path = CGMutablePath()
        path.addLines(between: spark)
        let m = strokeMask(path, 3)
        glow(m, Col(0xFF8A3D), radius: 8, 1)
        shine(m, Col(0xFFE0B0), 1)
    }
}

func fireball() {
    // a ball of fire hurtling up and to the right, its flames streaming out behind it
    fire(318, 200, width: 250, height: 390, seed: 6, angle: -135)
    let core = mask(circle(322, 194, 70))
    glow(core, Col(0xFFC040), radius: 40, 1)
    shine(blur(core, 24), WHITE, 0.9)
    shine(blur(mask(circle(330, 184, 36)), 14), WHITE, 1)
    ember(436, 108, 7)
    ember(410, 330, 6)
}

func flamingHands() {
    // a hand wreathed in fire, the flames torn up past its fingers
    fire(C, 446, width: 380, height: 420, seed: 9)
    let hand = roughen(mask(handPath(C + 8, 318, 300)), 2.5, scale: 16, seed: 22)
    firelit(hand)
    fire(C, 476, width: 230, height: 150, seed: 10, glowing: 0.4)
    ember(90, 130, 8)
    ember(420, 96, 7)
}

func humanFireball() {
    // a person swallowed by fire, standing in the flames
    fire(C, 456, width: 370, height: 440, seed: 2)
    let f = roughen(mask(figurePath(C, 112, 360)), 2.5, scale: 16, seed: 23)
    firelit(f)
    fire(C, 484, width: 250, height: 170, seed: 12, glowing: 0.4)
}

func invisibility() {
    // a figure vanishing from sight: whole on the left, dissolving into specks of light on the right
    let n = Noise(131)
    let f = roughen(mask(figurePath(C, 44, 416)), 3, scale: 16, seed: 5)
    glow(f, Col(0xBFD8F2), radius: 26, 0.65)
    darkEdge(f, width: 4, alpha: 0.6, colour: Col(0x142030))
    lit(f, dome(f, 14), depth: 32, Surface(colour: { x, y in Col(0xD2E2F4) * (0.94 + 0.08 * n.fbm(x / 30, y / 30, 3)) },
                                         ambient: 0.55, diffuse: 0.55, spec: 0.5, gloss: 20, rim: 0.4, rimColour: Col(0xEAF4FF)))
    shine(rim(f, 6), WHITE, 0.6)
    fadeAway(C - 50, C, C + 70, C)
    specks(f, from: C - 20, to: C + 160, horizontal: true, seed: 7)
}

func skin() {
    // a shield of violet crystal scales, hard as the skin it gives you, rimmed in steel
    let n = Noise(141)
    let s = CGMutablePath()
    s.move(to: P(C, 52))
    s.addCurve(to: P(430, 112), control1: P(316, 92), control2: P(380, 108))
    s.addCurve(to: P(C, 466), control1: P(436, 300), control2: P(350, 410))
    s.addCurve(to: P(82, 112), control1: P(162, 410), control2: P(76, 300))
    s.addCurve(to: P(C, 52), control1: P(132, 108), control2: P(196, 92))
    s.closeSubpath()
    let shield = roughen(mask(s), 2, scale: 40, seed: 2)
    let face = map(blur(map(shield) { $0 > 0.5 ? 1 : 0 }, 22)) { smoothstep(0.88, 0.96, $0) }
    glow(shield, Col(0xA98BFF), radius: 30, 0.6)
    darkEdge(shield, width: 6, alpha: 0.85, colour: Col(0x0A0814))
    lit(shield, dome(shield, 10), depth: 26, Surface(colour: { x, y in Col(0x9AA2B8) * (0.9 + 0.15 * n.fbm(x / 8, y / 60, 3)) },
                                                   ambient: 0.4, diffuse: 0.7, spec: 1.1, gloss: 26, rim: 0.4))
    var scales = Field(), ids = Field()
    for i in 0..<(N * N) where face.v[i] > 0.002 {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let (f1, f2) = n.cells(x / 38, y / 34)
        scales.v[i] = smoothstep(0.0, 0.28, f2 - f1) * 0.6 + (1 - f1) * 0.4
        ids.v[i] = f1
    }
    lit(face, times(scales, face), depth: 40, Surface(colour: { x, y in
        Col(0x5A3AB8).mix(Col(0xB49AFF), clamp01(0.4 + 0.5 * n.fbm(x / 60, y / 60, 3)))
    }, ambient: 0.4, diffuse: 0.75, spec: 1.0, gloss: 30, rim: 0.3, rimColour: Col(0xD8CCFF)))
    shine(times(face, field { x, y in let (f1, f2) = n.cells(x / 38, y / 34); return 1 - smoothstep(0, 0.05, f2 - f1) }), Col(0xE6DCFF), 0.25)
    sparkle(C - 70, 150, 22, WHITE)
}

func intangibility() {
    // a person passing straight through a brick wall, the bricks showing through their body
    let n = Noise(151)
    let wall = roughen(mask(CGPath(rect: CGRect(x: 56, y: 170, width: 400, height: 252), transform: nil)), 4, scale: 30, seed: 3)
    darkEdge(wall, width: 6, alpha: 0.85, colour: Col(0x0A0812))
    var bricks = Field()
    for i in 0..<(N * N) where wall.v[i] > 0.002 {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let row = Int((y - 170) / 42), off: Float = row % 2 == 0 ? 0 : 40
        let bx = (x - 56 + off).truncatingRemainder(dividingBy: 80), by = (y - 170).truncatingRemainder(dividingBy: 42)
        let edge = min(min(bx, 80 - bx), min(by, 42 - by))
        bricks.v[i] = smoothstep(2, 9, edge) * (0.9 + 0.1 * n.fbm(x / 10, y / 10, 2))
    }
    lit(wall, bricks, depth: 18, Surface(colour: { x, y in
        Col(0x7A6E86).mix(Col(0x9A8EA8), clamp01(0.5 + 0.6 * n.fbm(x / 30, y / 18, 3)))
    }, ambient: 0.45, diffuse: 0.7, spec: 0.1, rim: 0.1))
    let f = roughen(mask(figurePath(C, 44, 424)), 3, scale: 16, seed: 15)
    let violet = Col(0xA98BFF)
    glow(f, violet, radius: 30, 0.9)
    for r: Float in [14, 30] {
        glow(times(wall, strokeMask(CGPath(rect: .zero, transform: nil), 1)), violet, radius: 1, 0)
        let ring = zip(blur(f, r), f) { b, m in clamp01(b * 3 - m * 3) * (1 - m) }
        shine(times(ring, wall), Col(0xC8B4FF), r < 20 ? 0.6 : 0.3)
    }
    paint(f, Col(0x6A48C8), 0.4)
    shine(f, Col(0x8A6AE8), 0.35)
    shine(times(f, field { x, y in smoothstep(0.6, 0.9, 0.5 + 0.5 * n.fbm(x / 20, y / 60, 3)) }), WHITE, 0.4)
    shine(rim(f, 7), WHITE, 1)
}

func lightning() {
    // a great forked bolt of lightning splitting the sky
    var rng = RNG(s: 3)
    let trunk = boltPoints(P(318, 40), P(196, 474), rough: 70, &rng, detail: 7)
    let a = boltPoints(trunk[trunk.count / 3], P(90, 200), rough: 40, &rng)
    let b = boltPoints(trunk[trunk.count * 3 / 5], P(420, 360), rough: 40, &rng)
    let c = boltPoints(a[a.count / 2], P(70, 300), rough: 24, &rng, detail: 5)
    let d = boltPoints(trunk[trunk.count / 6], P(430, 140), rough: 24, &rng, detail: 5)
    glow(blur(mask(circle(300, 120, 120)), 60), Col(0x9AB4FF), radius: 40, 0.35)
    lightningBolt([(trunk, 20), (a, 9), (b, 9), (c, 5), (d, 5)])
}

func weather() {
    // the sun breaking out from behind a rain cloud, rain falling
    let n = Noise(161)
    let sunX: Float = 330, sunY: Float = 176
    let rays = field { x, y in
        let dx = x - sunX, dy = y - sunY, r = hypot(dx, dy), a = atan2(dy, dx)
        let beams = smoothstep(0.35, 1, 0.5 + 0.5 * sin(a * 14 + n.fbm(a * 3, 0.5, 2) * 2)) * (0.6 + 0.5 * n.fbm(a * 9, r / 80, 2))
        return clamp01(1.0 - r / 165) * beams * smoothstep(70, 110, r)
    }
    glow(rays, Col(0xFFC21A), radius: 6, 0.9)
    shine(rays, Col(0xFFE070), 0.7)
    var corona = Field()
    for i in 0..<(N * N) {
        let r = hypot(Float(i % N) + 0.5 - sunX, Float(i / N) + 0.5 - sunY)
        corona.v[i] = clamp01(1.15 - r / 84)
    }
    let sun = map(corona) { clamp01($0 * 8) }
    glow(sun, Col(0xFFB000), radius: 46, 1.1)
    lit(sun, dome(sun, 40), depth: 90, Surface(colour: { x, y in
        Col(0xFFB628).mix(Col(0xFFF6CC), clamp01(1.1 - hypot(x - sunX + 26, y - sunY + 26) / 110)) * (0.96 + 0.06 * n.fbm(x / 12, y / 12, 3))
    }, ambient: 0.9, diffuse: 0.3, spec: 0.3, rim: 0.3, rimColour: Col(0xFFE48A)))
    for (x, y): (Float, Float) in [(130, 404), (196, 436), (262, 404), (328, 432)] {
        let d = mask(taper([P(x + 10, y - 40), P(x - 4, y + 20)], 3, 10))
        darkEdge(d, width: 3, alpha: 0.5, colour: Col(0x04182A))
        glassy(d, dome(d, 4), depth: 10, tint: { _, _ in Col(0x48A8F0) }, body: 0.8)
    }
    _ = cloud([(120, 300, 64), (204, 262, 92), (294, 280, 78), (352, 316, 56), (190, 330, 70), (280, 336, 60)], seed: 162, storm: false)
}

func push() {
    // a blast of force rolling outward from a point in rippling waves, rocks flung away before it
    let violet = Col(0xC77BE8)
    let n = Noise(191)
    let sx: Float = 112, sy: Float = C
    let ramp = Ramp(stops: [(0, Col(0x3A1460), 0), (0.25, Col(0x8A3AC0), 0.7), (0.55, violet, 1), (0.8, Col(0xEACCFF), 1), (1, WHITE, 1)])
    var waves = Field()
    for i in 0..<(N * N) {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let dx = x - sx, dy = y - sy, r = hypot(dx, dy), a = atan2(dy, dx)
        let cone = 1 - smoothstep(0.5, 0.95, abs(a))
        if cone <= 0 || r < 40 { continue }
        let warp = n.fbm(a * 3 + 2, r / 60, 3) * 18
        var w: Float = 0
        for (k, R) in [Float(118), 200, 290].enumerated() {
            let d = r + warp - R, t: Float = 9 + Float(k) * 5
            w += (d > 0 ? exp(-d * d / (t * t * 0.3)) : exp(d / (t * 2.4))) * (1 - Float(k) * 0.2)
        }
        let I = clamp01(w * cone * clamp01(1.35 - r / 380) * (0.65 + 0.55 * n.fbm(a * 10, r / 26, 3)))
        waves.v[i] = I
        if I > 0.01 {
            let (c, al) = ramp.at(I)
            cv.over(i, c, al)
        }
    }
    glow(waves, violet, radius: 16, 0.7)
    let core = mask(circle(sx, sy, 40))
    glow(core, violet, radius: 40, 1.2)
    shine(blur(core, 16), Col(0xF4E4FF), 1)
    for (x, y, r): (Float, Float, Float) in [(436, 170, 20), (452, 312, 16), (360, 104, 12), (376, 412, 13)] {
        let ux = (x - sx) / hypot(x - sx, y - sy), uy = (y - sy) / hypot(x - sx, y - sy)
        streak(P(x - ux * 90, y - uy * 90), P(x, y), r * 1.6, violet)
        let m = roughen(mask(rockPath(x, y, r, seed: UInt64(x))), 2, scale: 8)
        darkEdge(m, width: 3, alpha: 0.7)
        stone(m, base: Col(0x8A8496), seed: UInt64(y), radius: 6, rimColour: Col(0xE0B4FF))
    }
}

func pull() {
    // force dragging everything in to one point: strands of energy spiralling in from the right, rocks
    // hauled along with them
    let violet = Col(0xC77BE8)
    let n = Noise(201)
    let cx: Float = 150, cy: Float = C
    let ramp = Ramp(stops: [(0, Col(0x3A1460), 0), (0.25, Col(0x8A3AC0), 0.7), (0.55, violet, 1), (0.8, Col(0xEACCFF), 1), (1, WHITE, 1)])
    var f = Field()
    for i in 0..<(N * N) {
        let x = Float(i % N) + 0.5, y = Float(i / N) + 0.5
        let dx = x - cx, dy = y - cy, r = hypot(dx, dy), a = atan2(dy, dx)
        if r > 380 { continue }
        let lr = log(max(r, 4) / 20)
        let s = a + lr * 0.55
        let strands = pow(0.5 + 0.5 * sin(s * 9 + n.fbm(s * 2, lr * 1.5, 3) * 3), 5)
        let pulse = 0.55 + 0.6 * n.fbm(s * 4, lr * 5 + 1, 3)
        let side = smoothstep(-0.3, 0.5, cos(a))
        let I = clamp01(strands * pulse * side * clamp01(1.2 - r / 340) * smoothstep(16, 70, r) + exp(-r / 24) * 1.3)
        f.v[i] = I
        if I > 0.01 {
            let (c, al) = ramp.at(I)
            cv.over(i, c, al)
        }
    }
    glow(f, violet, radius: 14, 0.7)
    shine(blur(mask(circle(cx, cy, 30)), 12), WHITE, 1)
    for (x, y, r): (Float, Float, Float) in [(412, 150, 20), (424, 352, 17), (330, 430, 12), (318, 84, 12)] {
        let ux = (x - cx) / hypot(x - cx, y - cy), uy = (y - cy) / hypot(x - cx, y - cy)
        streak(P(x + ux * 84, y + uy * 84), P(x, y), r * 1.6, violet)
        let m = roughen(mask(rockPath(x, y, r, seed: UInt64(x + y))), 2, scale: 8)
        darkEdge(m, width: 3, alpha: 0.7)
        stone(m, base: Col(0x8A8496), seed: UInt64(y), radius: 6, rimColour: Col(0xE0B4FF))
    }
}

func move() {
    // a great rock lifted off the ground by the mind, force streaming up beneath it
    let violet = Col(0xC77BE8)
    let n = Noise(171)
    glow(blur(mask(ellipse(C, 432, 150, 24)), 8), violet, radius: 20, 0.9)
    shine(strokeMask(ellipse(C, 432, 130, 20), 4), Col(0xE8C8FF), 0.7)
    let beams = field { x, y in
        guard y > 250 && y < 436 else { return 0 }
        let w = 1 - abs(x - C) / 130
        return clamp01(w) * smoothstep(0.45, 0.85, 0.5 + 0.5 * n.fbm(x / 14, y / 90 + 3, 3)) * smoothstep(250, 330, y)
    }
    glow(beams, violet, radius: 10, 0.7)
    shine(beams, Col(0xE8C8FF), 0.6)
    let rock = roughen(mask(rockPath(C, 196, 140, seed: 21)), 8, scale: 30, seed: 21)
    glow(rock, violet, radius: 34, 0.9)
    darkEdge(rock, width: 6, alpha: 0.85, colour: Col(0x0C0614))
    stone(rock, base: Col(0x7E7888), seed: 172, radius: 34, rimColour: Col(0xE0B4FF))
    for (x, y): (Float, Float) in [(C - 120, 300), (C + 110, 320), (C - 40, 360), (C + 50, 380)] {
        let m = roughen(mask(rockPath(x, y, 9, seed: UInt64(x))), 1.5, scale: 6)
        glow(m, violet, radius: 10, 0.9)
        stone(m, base: Col(0x8A8496), seed: UInt64(y), radius: 4)
    }
}

func deflect() {
    // an arrow glancing off a rippling wall of force
    let violet = Col(0xC77BE8)
    let n = Noise(181)
    let wall = roughen(mask(ellipse(338, 250, 104, 196)), 4, scale: 30, seed: 4)
    let hit = P(250, 282)
    glow(wall, violet, radius: 34, 0.9)
    darkEdge(wall, width: 5, alpha: 0.6, colour: Col(0x14081E))
    let ripples = field { x, y in
        let d = hypot(x - Float(hit.x), y - Float(hit.y))
        return (0.5 + 0.5 * sin(d / 9)) * clamp01(1 - d / 220)
    }
    glassy(wall, zip(dome(wall, 30), ripples) { $0 + $1 * 0.06 }, depth: 70, tint: { x, y in
        violet.mix(Col(0x7A3ACA), clamp01(0.5 + 0.5 * n.fbm(x / 40, y / 40, 3)))
    }, body: 0.55)
    shine(times(wall, map(ripples) { smoothstep(0.75, 1, $0) }), Col(0xF0D8FF), 0.6)
    shine(rim(wall, 8), Col(0xF0D8FF), 0.9)
    arrow(P(40, 444), P(234, 296), 210)
    arrow(P(220, 250), P(84, 66), 200)
    glow(mask(circle(Float(hit.x), Float(hit.y), 30)), WHITE, radius: 26, 1)
    sparkle(Float(hit.x), Float(hit.y), 46, Col(0xF0D8FF))
}

func teleport() {
    // a person stepping out of a swirling portal
    let portal = vortex(164, C, 198, seed: 19, sx: 0.5, sy: 1)
    glow(portal, Col(0x9B5CF0), radius: 30, 0.7)
    let f = roughen(mask(figurePath(318, 82, 380)), 2.5, scale: 16, seed: 25)
    let out = times(f, field { x, _ in smoothstep(176, 200, x) })
    glow(out, Col(0x9B5CF0), radius: 18, 0.6)
    darkEdge(out, width: 5, alpha: 0.85, colour: Col(0x0C0418))
    lit(out, dome(out, 12), depth: 28, Surface(colour: { _, _ in Col(0x4A2C86) }, ambient: 0.5, diffuse: 0.6, spec: 0.3,
                                             gloss: 14, rim: 1.0, rimColour: Col(0xD8B8FF)))
    shine(times(rim(out, 7), field { x, _ in clamp01(1 - (x - 190) / 120) }), Col(0xE8D0FF), 1)
    sparkle(414, 106, 22, Col(0xD8C0FF))
    sparkle(250, 444, 16, Col(0xD8C0FF))
}

// MARK: - writing them out

let ICONS: [(String, () -> Void)] = [
    ("accelix", accelix), ("avex", avex), ("glacen", glacen), ("kinetic_detonation", kineticDetonation),
    ("lumen", lumen), ("novis", novis), ("noxen", noxen), ("pondus", pondus), ("regeneras", regeneras),
    ("sturma", sturma), ("submari", submari), ("telekinesis", telekinesis), ("teletras", teletras), ("ximic", ximic),
    ("glacen.iceball", iceball), ("glacen.icicles", icicles), ("glacen.ice_hands", iceHands),
    ("glacen.freeze_water", freezeWater), ("kinetic_detonation.charge", kineticCharge),
    ("lumen.fireball", fireball), ("lumen.flaming_hands", flamingHands), ("lumen.human_fireball", humanFireball),
    ("novis.invisibility", invisibility), ("pondus.impenetrable_skin", skin), ("pondus.intangibility", intangibility),
    ("sturma.lightning", lightning), ("sturma.weather", weather), ("telekinesis.push", push), ("telekinesis.pull", pull),
    ("telekinesis.move", move), ("telekinesis.deflect", deflect), ("teletras.teleport", teleport),
]
/// A passive ability uses its legacy's picture.
let PASSIVES = ["accelix.speed": "accelix", "avex.flight": "avex", "noxen.sight": "noxen",
                "regeneras.healing": "regeneras", "submari.breathing": "submari"]

func shrink(_ big: CGImage) -> CGImage {
    // halve, then fit into 90% of the texture: a clear border all round
    func context(_ size: Int) -> CGContext {
        let c = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0, space: SRGB,
                          bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
        c.interpolationQuality = .high
        return c
    }
    let half = context(256)
    half.draw(big, in: CGRect(x: 0, y: 0, width: 256, height: 256))
    let small = context(OUT)
    let inner = CGFloat(OUT) * 0.9, o = (CGFloat(OUT) - inner) / 2
    small.draw(half.makeImage()!, in: CGRect(x: o, y: o, width: inner, height: inner))
    return small.makeImage()!
}

func writePNG(_ img: CGImage, _ path: String) {
    let dest = CGImageDestinationCreateWithURL(URL(fileURLWithPath: path) as CFURL, UTType.png.identifier as CFString, 1, nil)!
    CGImageDestinationAddImage(dest, img, nil)
    CGImageDestinationFinalize(dest)
}

let here = FileManager.default.currentDirectoryPath
let outDir = here + "/src/main/resources/assets/lorienlegacies/textures/gui/icons"
guard FileManager.default.fileExists(atPath: outDir) else {
    print("run this from the project folder (no \(outDir))")
    exit(1)
}
let only = Set(CommandLine.arguments.dropFirst())
let bigDir = here + "/build/icons_big"
if !only.isEmpty { try? FileManager.default.createDirectory(atPath: bigDir, withIntermediateDirectories: true) }
var made: [(String, CGImage)] = []
for (name, paintIt) in ICONS where only.isEmpty || only.contains(name) {
    cv = Canvas()
    paintIt()
    softenBorder()
    let big = cv.image()
    let img = shrink(big)
    writePNG(img, "\(outDir)/\(name).png")
    if !only.isEmpty { writePNG(big, "\(bigDir)/\(name).png") }
    made.append((name, img))
    for (passive, legacy) in PASSIVES where legacy == name {
        writePNG(img, "\(outDir)/\(passive).png")
    }
}

// the contact sheet: each icon large on a sky blue and on a dark tile, and at menu size in the corner
let cols = 8, cell = 168
let rows = (made.count + cols - 1) / cols
let sheetW = cols * cell * 2, sheetH = rows * cell
let sheet = CGContext(data: nil, width: sheetW, height: sheetH, bitsPerComponent: 8, bytesPerRow: 0, space: SRGB,
                      bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
sheet.interpolationQuality = .high
for (k, (_, img)) in made.enumerated() {
    for (half, bg) in [0x78AAE6, 0x181A22].enumerated() {
        let x = CGFloat((k % cols) * cell + half * cols * cell)
        let y = CGFloat(sheetH - (k / cols + 1) * cell)
        let c = Col(bg)
        sheet.setFillColor(CGColor(colorSpace: SRGB, components: [CGFloat(c.r), CGFloat(c.g), CGFloat(c.b), 1])!)
        sheet.fill(CGRect(x: x, y: y, width: CGFloat(cell), height: CGFloat(cell)))
        sheet.draw(img, in: CGRect(x: x + 4, y: y + 36, width: 128, height: 128))
        sheet.draw(img, in: CGRect(x: x + CGFloat(cell) - 36, y: y + 4, width: 32, height: 32))
    }
}
writePNG(sheet.makeImage()!, here + "/tools/icons_preview.png")
print("wrote \(made.count) icons")
