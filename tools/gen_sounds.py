#!/usr/bin/env python3
"""Makes the mod's sounds from scratch (no recordings): the radial menu's hum and Lumen's fire.

Run from the project folder:  python3 tools/gen_sounds.py [menu] [lumen] [name ...]
With no names every sound is made; otherwise only the groups or sounds named (e.g. "lumen/explode1").
Synthesizes WAVs, then encodes them to Ogg Vorbis (the only format Minecraft plays) with oggenc from
vorbis-tools (Homebrew: brew install vorbis-tools). macOS's own afconvert can read Ogg Vorbis but not
write it. Everything is mono, so Minecraft can place it in the world.

The hum (menu/choose.ogg, "menu.choose") is normalised loud; sounds.json plays it at volume 0.35 (0.25 until
the user asked for it "a little bit louder", 4 Dec 2026).

Lumen's fire (lumen/*.ogg) is built like real fire sounds: a roar of low, turbulent noise, a hiss on top,
crackles (sharp random clicks, the way wood and air pockets pop), whooshes (noise through a moving band
filter) and a short reverb. Every sound draws from its own random seed, so changing one never changes
another. Each sound's volume in sounds.json is set against the others by ear.
"""
import math
import os
import random
import struct
import subprocess
import sys
import tempfile
import wave

HERE = os.path.dirname(__file__)
SOUNDS_DIR = os.path.join(HERE, "..", "src", "main", "resources", "assets", "lorienlegacies", "sounds")
RATE = 44100


def hum(seconds=0.42, base=146.83):
    """A soft, warm "mmm": a low note with gentle overtones and a slightly detuned twin (the slow
    beating makes it sound alive), rising a touch as it starts, fading out smoothly."""
    rnd = random.Random(3)
    n = int(seconds * RATE)
    partials = [(0.5, 0.22), (1.0, 1.0), (2.0, 0.32), (3.0, 0.10), (4.0, 0.04)]
    phases = [rnd.random() * 2 * math.pi for _ in partials]
    samples = []
    phase = [0.0] * len(partials)
    twin = [0.0] * len(partials)
    for i in range(n):
        t = i / RATE
        glide = 1.0 + 0.025 * min(1.0, t / 0.09)          # the note settles a little upward, like a voice
        attack = min(1.0, t / 0.03)
        attack = attack * attack * (3 - 2 * attack)        # smooth start, no click
        release = min(1.0, (seconds - t) / 0.22)
        env = attack * (release ** 1.6) * math.exp(-t * 1.8)
        v = 0.0
        for k, (mult, amp) in enumerate(partials):
            f = base * mult * glide
            phase[k] += 2 * math.pi * f / RATE
            twin[k] += 2 * math.pi * f * 1.006 / RATE
            v += amp * (math.sin(phase[k] + phases[k]) + 0.6 * math.sin(twin[k] + phases[k] * 0.5))
        samples.append(v * env)
    peak = max(abs(x) for x in samples) or 1.0
    return [x / peak * 0.7 for x in samples]


# ============================================================================== DSP for the fire sounds

def samples(seconds):
    return int(seconds * RATE)


def noise(n, rnd):
    return [rnd.uniform(-1.0, 1.0) for _ in range(n)]


def biquad(x, kind, freq, q=0.707, step=32):
    """An RBJ biquad (lowpass, highpass or bandpass); freq and q may be functions of time in seconds."""
    y = [0.0] * len(x)
    x1 = x2 = y1 = y2 = 0.0
    b0 = b1 = b2 = a1 = a2 = 0.0
    moving = callable(freq) or callable(q)
    for i, xi in enumerate(x):
        if i == 0 or (moving and i % step == 0):
            t = i / RATE
            f = freq(t) if callable(freq) else freq
            qq = q(t) if callable(q) else q
            f = min(max(f, 10.0), RATE * 0.45)
            w = 2 * math.pi * f / RATE
            cw, sw = math.cos(w), math.sin(w)
            alpha = sw / (2 * qq)
            a0 = 1 + alpha
            if kind == "low":
                b0, b1, b2 = (1 - cw) / 2, 1 - cw, (1 - cw) / 2
            elif kind == "high":
                b0, b1, b2 = (1 + cw) / 2, -(1 + cw), (1 + cw) / 2
            else:
                b0, b1, b2 = alpha, 0.0, -alpha
            a1, a2 = -2 * cw, 1 - alpha
            b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0
        yi = b0 * xi + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2, x1, y2, y1 = x1, xi, y1, yi
        y[i] = yi
    return y


def low(x, f, q=0.707):
    return biquad(x, "low", f, q)


def high(x, f, q=0.707):
    return biquad(x, "high", f, q)


def band(x, f, q=1.0):
    return biquad(x, "band", f, q)


def wobble(n, rate, rnd, depth=1.0):
    """Slow random wandering in 0..1 around 1-depth/2..1 (the turbulence that makes a flame breathe)."""
    k = max(2, int(n / RATE * rate) + 3)
    pts = [rnd.random() for _ in range(k)]
    out = [0.0] * n
    for i in range(n):
        f = i / RATE * rate
        j = int(f)
        u = f - j
        u = u * u * (3 - 2 * u)
        v = pts[j] + (pts[j + 1] - pts[j]) * u
        out[i] = 1 - depth + depth * v
    return out


def env(n, fn):
    return [fn(i / RATE) for i in range(n)]


def mul(*xs):
    out = list(xs[0])
    for x in xs[1:]:
        for i in range(len(out)):
            out[i] *= x[i]
    return out


def scale(x, k):
    return [v * k for v in x]


def mix(n, *parts):
    """Adds (signal, gain, start seconds) parts into n samples."""
    out = [0.0] * n
    for sig, gain, at in parts:
        o = samples(at)
        for i, v in enumerate(sig):
            if 0 <= o + i < n:
                out[o + i] += v * gain
    return out


def norm(x, peak=1.0):
    m = max(abs(v) for v in x) or 1.0
    return [v / m * peak for v in x]


def attack_decay(attack, tau, hold=0.0):
    def fn(t):
        if t < attack:
            u = t / attack
            return u * u * (3 - 2 * u)
        if t < attack + hold:
            return 1.0
        return math.exp(-(t - attack - hold) / tau)
    return fn


def crackles(n, rate, rnd, start=0.0, bright=3200.0, size=1.0):
    """Fire crackling: sharp clicks at random moments (rate per second, may change with time), mostly
    small with now and then a loud pop, each a few milliseconds of noise dying away."""
    out = [0.0] * n
    t = start
    while True:
        r = rate(t) if callable(rate) else rate
        if r <= 0.01:
            t += 0.01
            if t * RATE >= n:
                break
            continue
        t += rnd.expovariate(r)
        i0 = int(t * RATE)
        if i0 >= n:
            break
        amp = min(1.0, 0.12 * rnd.paretovariate(2.0)) * size
        tau = rnd.uniform(0.0004, 0.0018) * (1.6 if amp > 0.5 else 1.0)
        length = int(tau * 6 * RATE)
        for k in range(length):
            if i0 + k < n:
                out[i0 + k] += rnd.uniform(-1, 1) * amp * math.exp(-k / (tau * RATE))
    return band(out, bright, 0.6)


def reverb(x, seconds, mix_=0.2, damp=0.35):
    """A small Schroeder reverb: four damped combs and two allpasses (the air and ground around it)."""
    n = len(x) + samples(seconds)
    dry = x + [0.0] * (n - len(x))
    wet = [0.0] * n
    for delay_ms, fb in ((29.7, 0.0), (37.1, 0.0), (41.1, 0.0), (43.7, 0.0)):
        d = samples(delay_ms / 1000)
        g = 10 ** (-3 * (delay_ms / 1000) / seconds)
        buf = [0.0] * n
        lp = 0.0
        for i in range(n):
            back = buf[i - d] if i >= d else 0.0
            lp = back * (1 - damp) + lp * damp
            buf[i] = dry[i] + lp * g
            wet[i] += back
    for delay_ms, g in ((5.0, 0.7), (1.7, 0.7)):
        d = samples(delay_ms / 1000)
        out = [0.0] * n
        for i in range(n):
            xd = wet[i - d] if i >= d else 0.0
            yd = out[i - d] if i >= d else 0.0
            out[i] = -g * wet[i] + xd + g * yd
        wet = out
    wet = norm(wet, max(abs(v) for v in x) or 1.0)
    return [dry[i] + wet[i] * mix_ for i in range(n)]


def soft_clip(x, drive):
    k = math.tanh(drive)
    return [math.tanh(v * drive) / k for v in x]


def fade(x, fin=0.002, fout=0.02):
    x = list(x)
    a, b = samples(fin), samples(fout)
    for i in range(min(a, len(x))):
        x[i] *= i / a
    for i in range(min(b, len(x))):
        x[len(x) - 1 - i] *= i / b
    return x


def loop(make, seconds, cross):
    """A seamless loop: makes seconds + cross, then crossfades the extra end into the start."""
    n, c = samples(seconds), samples(cross)
    x = make(seconds + cross)
    x += [0.0] * (n + c - len(x))
    out = x[:n]
    for i in range(c):
        w = i / c
        out[i] = x[i] * math.sin(w * math.pi / 2) + x[n + i] * math.cos(w * math.pi / 2)
    return out


# ============================================================================== Lumen's fire

def ignite():
    """Fire catching on the hand: a breath of gas, a rising whoomp as it takes, then the roar settling."""
    rnd = random.Random(11)
    n = samples(0.62)
    gas = mul(high(noise(n, rnd), 3000), env(n, lambda t: min(1, t / 0.08) * math.exp(-max(0, t - 0.08) / 0.1)))
    whoomp = band(noise(n, rnd), lambda t: 180 + 1300 * min(1, t / 0.22) ** 0.7, 1.1)
    whoomp = mul(whoomp, env(n, attack_decay(0.07, 0.16, 0.04)))
    body = mul(low(noise(n, rnd), 260), env(n, attack_decay(0.06, 0.2)))
    thump = [math.sin(2 * math.pi * (70 - 25 * min(1, t / 0.12)) * t) * math.exp(-t / 0.06)
             for t in (i / RATE for i in range(samples(0.18)))]
    roar = mul(low(noise(n, rnd), 900), wobble(n, 12, rnd, 0.6),
               env(n, lambda t: 0 if t < 0.1 else min(1, (t - 0.1) / 0.06) * math.exp(-(t - 0.16) / 0.2)))
    crack = crackles(n, lambda t: 0 if t < 0.1 else 45 * math.exp(-(t - 0.1) / 0.25), rnd)
    x = mix(n, (gas, 0.12, 0), (whoomp, 1.6, 0), (body, 1.1, 0), (thump, 0.5, 0.04), (roar, 0.8, 0), (crack, 0.9, 0))
    return reverb(norm(x), 0.25, 0.12)


def pop():
    """The flames drawing together and the ball lifting off: a soft, airy "fup"."""
    rnd = random.Random(22)
    n = samples(0.3)
    puff = mul(low(noise(n, rnd), lambda t: 300 + 600 * min(1, t / 0.05)), env(n, attack_decay(0.008, 0.05)))
    bloop = mul(band(noise(n, rnd), lambda t: 220 + 160 * min(1, t / 0.06), 4.0), env(n, attack_decay(0.01, 0.06)))
    crack = crackles(n, lambda t: 18 if t < 0.15 else 0, rnd, size=0.6)
    x = mix(n, (puff, 1.0, 0), (bloop, 2.2, 0), (crack, 0.5, 0.02))
    return fade(norm(x), 0.001, 0.08)


def hover_loop():
    """A living flame held above the hand: a soft breathing roar, a flutter, a few quiet crackles."""
    rnd = random.Random(33)

    def make(seconds):
        n = samples(seconds)
        rumble = mul(low(noise(n, rnd), 380), wobble(n, 5, rnd, 0.45))
        flutter = mul(band(noise(n, rnd), 700, 0.8), wobble(n, 11, rnd, 0.7))
        hiss = mul(high(noise(n, rnd), 4000), wobble(n, 7, rnd, 0.5))
        crack = crackles(n, 9, rnd, size=0.5)
        return mix(n, (rumble, 1.0, 0), (flutter, 0.45, 0), (hiss, 0.06, 0), (crack, 0.35, 0))

    return norm(loop(make, 2.4, 0.4))


def throw():
    """The ball flung off the hand: a fast fiery whoosh with a low push under it."""
    rnd = random.Random(44)
    n = samples(0.6)

    def centre(t):
        if t < 0.1:
            return 350 + (2200 - 350) * (t / 0.1) ** 0.8
        return 600 + 1600 * math.exp(-(t - 0.1) / 0.12)

    whoosh = mul(band(noise(n, rnd), centre, 1.4), env(n, attack_decay(0.075, 0.12)), wobble(n, 25, rnd, 0.35))
    push = mul(low(noise(n, rnd), 200), env(n, attack_decay(0.03, 0.08)))
    roar = mul(low(noise(n, rnd), 1100), env(n, attack_decay(0.06, 0.15)), wobble(n, 14, rnd, 0.5))
    crack = crackles(n, lambda t: 30 * math.exp(-t / 0.2), rnd, size=0.6)
    x = mix(n, (whoosh, 1.5, 0), (push, 0.9, 0.04), (roar, 0.6, 0), (crack, 0.5, 0))
    return reverb(fade(norm(x), 0.002, 0.1), 0.3, 0.1)


def fly_loop():
    """A ball of fire rushing through the air: a roar torn by the wind, flapping flames, hiss, crackle.
    In game its pitch follows the Doppler shift and its loudness the distance."""
    rnd = random.Random(55)

    def make(seconds):
        n = samples(seconds)
        roar = mul(low(noise(n, rnd), 1200), wobble(n, 9, rnd, 0.5))
        flap = mul(band(noise(n, rnd), 420, 0.7), wobble(n, 18, rnd, 0.8))
        hiss = mul(high(noise(n, rnd), 3500), wobble(n, 25, rnd, 0.6))
        crack = crackles(n, 25, rnd, size=0.7)
        return mix(n, (roar, 1.0, 0), (flap, 0.7, 0), (hiss, 0.12, 0), (crack, 0.45, 0))

    return norm(loop(make, 1.6, 0.3))


def explode(seed):
    """The fireball bursting: a deep thump, a rushing whoomph of flame, a roar that dies away full of
    crackles, and the air ringing round it."""
    rnd = random.Random(seed)
    n = samples(2.2)
    thump = [math.sin(2 * math.pi * (75 - 43 * min(1, t / 0.35)) * t) * attack_decay(0.004, 0.18)(t)
             for t in (i / RATE for i in range(samples(0.8)))]

    def rush_centre(t):
        if t < 0.08:
            return 120 + 2080 * (t / 0.08)
        return 500 + 1700 * math.exp(-(t - 0.08) / 0.18)

    rush = mul(band(noise(n, rnd), rush_centre, 0.9), env(n, attack_decay(0.012, 0.35)))
    body = mul(low(noise(n, rnd), 600), wobble(n, 7, rnd, 0.5), env(n, attack_decay(0.05, 0.55)))
    crack = crackles(n, lambda t: 220 * math.exp(-t / 0.5), rnd, size=1.0)
    pops = crackles(n, lambda t: 25 * math.exp(-t / 0.7), rnd, bright=900, size=1.2)
    x = mix(n, (thump, 1.2, 0), (rush, 1.4, 0), (body, 1.2, 0), (crack, 0.9, 0.01), (pops, 0.6, 0.02))
    x = soft_clip(norm(x), 1.6)
    return fade(reverb(x, 1.2, 0.22, 0.5), 0.0, 0.3)


def burn():
    """A mob wrapped in fire: a roar full of crackling, fading as it chars."""
    rnd = random.Random(66)
    n = samples(1.5)
    roar = mul(low(noise(n, rnd), 900), wobble(n, 10, rnd, 0.55),
               env(n, lambda t: min(1, t / 0.05) * (1 if t < 0.6 else math.exp(-(t - 0.6) / 0.3))))
    crack = crackles(n, lambda t: 140 * (1 if t < 0.5 else math.exp(-(t - 0.5) / 0.35)), rnd)
    hiss = mul(high(noise(n, rnd), 4000), env(n, lambda t: math.exp(-t / 0.6)))
    x = mix(n, (roar, 1.0, 0), (crack, 1.0, 0), (hiss, 0.15, 0))
    return fade(norm(x), 0.005, 0.2)


def crumble():
    """The ash body bursting apart: a soft dry rush and thousands of grains of charcoal crumbling."""
    rnd = random.Random(77)
    n = samples(1.2)
    rush = mul(low(high(noise(n, rnd), 1500), 7000), env(n, attack_decay(0.005, 0.12)))
    whump = mul(low(noise(n, rnd), 150), env(n, attack_decay(0.006, 0.06)))
    grains = [0.0] * n
    for _ in range(900):
        t = min(1.1, rnd.expovariate(1 / 0.22) + 0.01)
        i0 = samples(t)
        length = rnd.randint(40, 140)
        amp = rnd.uniform(0.05, 0.35) * math.exp(-t / 0.5)
        for k in range(length):
            if i0 + k < n:
                grains[i0 + k] += rnd.uniform(-1, 1) * amp * (1 - k / length)
    grains = band(grains, 4200, 0.7)
    crunch = crackles(n, lambda t: 60 * math.exp(-t / 0.25), rnd, bright=900, size=0.7)
    x = mix(n, (rush, 0.7, 0), (whump, 0.8, 0), (grains, 1.4, 0), (crunch, 0.6, 0.01))
    return fade(norm(x), 0.002, 0.25)


def melt():
    """An iron golem melting: metal sizzling and bubbling, a deep groan as it sags, then a heavy slump."""
    rnd = random.Random(88)
    n = samples(2.5)
    sizzle = mul(high(noise(n, rnd), 3500), wobble(n, 40, rnd, 0.7),
                 env(n, lambda t: min(1, t / 0.15) * (1 if t < 2.0 else math.exp(-(t - 2.0) / 0.2))))
    bubbles = [0.0] * n
    for _ in range(34):
        t0 = rnd.uniform(0.1, 2.2)
        f0 = rnd.uniform(170, 430)
        dur = rnd.uniform(0.03, 0.06)
        i0 = samples(t0)
        phase = 0.0
        for k in range(samples(dur)):
            tt = k / RATE
            phase += 2 * math.pi * f0 * (1 + 0.6 * tt / dur) / RATE
            if i0 + k < n:
                bubbles[i0 + k] += math.sin(phase) * math.sin(math.pi * tt / dur) * rnd.uniform(0.3, 1.0)
    groan = [0.0] * n
    for f, a in ((62, 1.0), (97, 0.6), (141, 0.45), (203, 0.25)):
        ph = rnd.uniform(0, 6.28)
        for i in range(n):
            t = i / RATE
            ph += 2 * math.pi * f * (1 - 0.08 * t / 2.5) / RATE
            groan[i] += a * math.sin(ph)
    groan = mul(low(groan, 400), wobble(n, 1.5, rnd, 0.6), env(n, lambda t: min(1, t / 0.4) * math.exp(-max(0, t - 1.6) / 0.3)))
    slump = mul(low(noise(n, rnd), 250), env(n, lambda t: 0 if t < 1.9 else attack_decay(0.01, 0.1)(t - 1.9)))
    x = mix(n, (sizzle, 0.35, 0), (bubbles, 0.5, 0), (groan, 0.55, 0), (slump, 1.0, 0))
    return fade(reverb(norm(x), 0.5, 0.12), 0.01, 0.3)


def cool():
    """The puddle hardening: steam hissing away, and the faint ticks of iron shrinking as it cools."""
    rnd = random.Random(99)
    n = samples(2.8)
    hiss = mul(high(noise(n, rnd), 2500), wobble(n, 15, rnd, 0.5), env(n, attack_decay(0.05, 0.8)))
    ticks = [0.0] * n
    for _ in range(9):
        t0 = rnd.uniform(0.3, 2.5)
        i0 = samples(t0)
        amp = rnd.uniform(0.15, 0.35)
        for f, d in ((rnd.uniform(2000, 3000), 0.04), (rnd.uniform(3600, 5500), 0.02)):
            for k in range(samples(d * 5)):
                if i0 + k < n:
                    ticks[i0 + k] += amp * math.sin(2 * math.pi * f * k / RATE) * math.exp(-k / (d * RATE))
    x = mix(n, (hiss, 1.0, 0), (ticks, 0.8, 0))
    return fade(norm(x), 0.005, 0.3)


def fizzle():
    """A fireball dying (in water, or burnt out): a sharp hiss that sputters away into steam."""
    rnd = random.Random(111)
    n = samples(0.9)
    hiss = mul(high(noise(n, rnd), 2000), env(n, attack_decay(0.01, 0.25)))
    sputter = [1.0 if v > 0.45 else 0.3 for v in wobble(n, 30, rnd)]
    psh = mul(low(noise(n, rnd), 800), env(n, attack_decay(0.01, 0.12)))
    crack = crackles(n, lambda t: 40 * math.exp(-t / 0.2), rnd, size=0.6)
    x = mix(n, (mul(hiss, sputter), 1.0, 0), (psh, 0.6, 0), (crack, 0.4, 0))
    return fade(norm(x), 0.002, 0.2)


def block_catch(seed):
    """A block catching fire from a blast (piece 14): a soft whoomp as the flames take, a few crackles after."""
    rnd = random.Random(seed)
    n = samples(0.5)
    whoomp = band(noise(n, rnd), lambda t: 160 + 900 * min(1, t / 0.12) ** 0.7, 1.2)
    whoomp = mul(whoomp, env(n, attack_decay(0.035, 0.12, 0.02)))
    body = mul(low(noise(n, rnd), 240), env(n, attack_decay(0.03, 0.14)))
    crack = crackles(n, lambda t: 0 if t < 0.06 else 30 * math.exp(-(t - 0.06) / 0.2), rnd, size=0.7)
    x = mix(n, (whoomp, 1.4, 0), (body, 0.9, 0), (crack, 0.7, 0))
    return reverb(fade(norm(x), 0.002, 0.12), 0.2, 0.1)


def block_burn_loop():
    """Blocks burning (piece 14): the deep crackling roar of a building on fire, wood popping and snapping in it."""
    rnd = random.Random(88)

    def make(seconds):
        n = samples(seconds)
        roar = mul(low(noise(n, rnd), 520), wobble(n, 4, rnd, 0.5))
        flutter = mul(band(noise(n, rnd), 900, 0.7), wobble(n, 9, rnd, 0.6))
        hiss = mul(high(noise(n, rnd), 3500), wobble(n, 6, rnd, 0.4))
        crack = crackles(n, 55, rnd, size=0.8)
        pops = crackles(n, 6, rnd, bright=1200, size=1.6)
        return mix(n, (roar, 1.0, 0), (flutter, 0.5, 0), (hiss, 0.08, 0), (crack, 0.8, 0), (pops, 0.6, 0))

    return norm(loop(make, 3.2, 0.5))


def block_crumble(seed):
    """A burned block falling to ash (piece 14): a dull settling thump, a dry rush, grains of charcoal crumbling."""
    rnd = random.Random(seed)
    n = samples(0.8)
    thump = mul(low(noise(n, rnd), 120), env(n, attack_decay(0.008, 0.07)))
    rush = mul(low(high(noise(n, rnd), 1200), 6000), env(n, attack_decay(0.01, 0.15)))
    grains = [0.0] * n
    for _ in range(500):
        t = min(0.75, rnd.expovariate(1 / 0.16) + 0.01)
        i0 = samples(t)
        length = rnd.randint(40, 120)
        amp = rnd.uniform(0.05, 0.3) * math.exp(-t / 0.35)
        for k in range(length):
            if i0 + k < n:
                grains[i0 + k] += rnd.uniform(-1, 1) * amp * (1 - k / length)
    grains = band(grains, 3600, 0.7)
    crunch = crackles(n, lambda t: 50 * math.exp(-t / 0.18), rnd, bright=800, size=0.8)
    x = mix(n, (thump, 0.9, 0), (rush, 0.6, 0), (grains, 1.3, 0), (crunch, 0.6, 0.01))
    return fade(norm(x), 0.002, 0.2)


SOUNDS = {
    "menu/choose": hum,
    "lumen/ignite": ignite,
    "lumen/pop": pop,
    "lumen/hover": hover_loop,
    "lumen/throw": throw,
    "lumen/fly": fly_loop,
    "lumen/explode1": lambda: explode(121),
    "lumen/explode2": lambda: explode(122),
    "lumen/burn": burn,
    "lumen/crumble": crumble,
    "lumen/melt": melt,
    "lumen/cool": cool,
    "lumen/fizzle": fizzle,
    "lumen/block_catch1": lambda: block_catch(131),
    "lumen/block_catch2": lambda: block_catch(132),
    "lumen/block_burn": block_burn_loop,
    "lumen/block_crumble1": lambda: block_crumble(141),
    "lumen/block_crumble2": lambda: block_crumble(142),
}


def write(name, data, peak=0.7):
    out = os.path.join(SOUNDS_DIR, name + ".ogg")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    data = norm(data, peak) if name != "menu/choose" else data
    with tempfile.TemporaryDirectory() as tmp:
        wav_path = os.path.join(tmp, "sound.wav")
        with wave.open(wav_path, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(max(-1.0, min(1.0, x)) * 32767)) for x in data))
        subprocess.run(["oggenc", "-Q", "-q", "6", "-o", out, wav_path], check=True)
    print("wrote", os.path.relpath(out))


def main():
    wanted = sys.argv[1:]
    for name, make in SOUNDS.items():
        if not wanted or any(name == w or name.startswith(w + "/") for w in wanted):
            write(name, make())


if __name__ == "__main__":
    main()
