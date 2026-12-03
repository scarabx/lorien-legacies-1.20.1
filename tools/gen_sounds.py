#!/usr/bin/env python3
"""Makes the mod's sounds from scratch: the hum when you choose on the radial menu.

Run from the project folder:  python3 tools/gen_sounds.py
Synthesizes a WAV, then encodes it to Ogg Vorbis (the only format Minecraft plays) with oggenc from
vorbis-tools (Homebrew: brew install vorbis-tools). macOS's own afconvert can read Ogg Vorbis but not
write it. Writes src/main/resources/assets/lorienlegacies/sounds/menu/choose.ogg, which "menu.choose" in
assets/lorienlegacies/sounds.json plays. The hum is normalised loud; sounds.json plays it at volume 0.25,
about as loud as the Respawn Anchor stand-in it replaced (which was played at 0.35).
"""
import math
import os
import random
import struct
import subprocess
import tempfile
import wave

HERE = os.path.dirname(__file__)
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "lorienlegacies", "sounds", "menu", "choose.ogg")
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


def main():
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    samples = hum()
    with tempfile.TemporaryDirectory() as tmp:
        wav_path = os.path.join(tmp, "choose.wav")
        with wave.open(wav_path, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(x * 32767)) for x in samples))
        subprocess.run(["oggenc", "-q", "6", "-o", OUT, wav_path], check=True)
    print("wrote", os.path.relpath(OUT))


if __name__ == "__main__":
    main()
