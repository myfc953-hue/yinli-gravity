#!/usr/bin/env python3
"""Generate original offline audio assets for 引力 (Gravity)."""
import math, random, struct, wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / "app" / "src" / "main" / "res" / "raw"
RAW.mkdir(parents=True, exist_ok=True)

def write_wav(name, samples, rate):
    peak = max(1e-9, max(abs(x) for x in samples))
    scale = min(1.0, 0.82 / peak)
    with wave.open(str(RAW / name), "w") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        frames = bytearray()
        for x in samples:
            v = int(max(-1.0, min(1.0, x * scale)) * 32767)
            frames += struct.pack("<h", v)
        w.writeframes(frames)

def midi(n):
    return 440.0 * (2.0 ** ((n - 69) / 12.0))

def pad_chord(duration, notes, rate):
    n = int(duration * rate)
    out = [0.0] * n
    attack = min(0.9, duration * 0.2)
    release = min(1.0, duration * 0.25)
    for note in notes:
        f = midi(note)
        for detune in (-0.0017, 0.0, 0.0021):
            ff = f * (1.0 + detune)
            for i in range(n):
                t = i / rate
                if t < attack:
                    env = t / attack
                elif t > duration - release:
                    env = max(0.0, (duration - t) / release)
                else:
                    env = 1.0
                env = env * env * (3 - 2 * env)
                # warm sine plus quiet second/third partials
                out[i] += (math.sin(2 * math.pi * ff * t) + 0.20 * math.sin(4 * math.pi * ff * t)
                           + 0.06 * math.sin(6 * math.pi * ff * t)) * env * 0.055
    return out

def add_bell(out, start, freq, duration, amp, rate, phase=0.0):
    n = int(duration * rate)
    s = int(start * rate)
    for i in range(n):
        idx = s + i
        if idx >= len(out): break
        t = i / rate
        env = math.exp(-t * 3.1) * (1 - math.exp(-t * 80.0))
        # two harmonics like a soft bell
        out[idx] += amp * env * (math.sin(2 * math.pi * freq * t + phase) + 0.32 * math.sin(4 * math.pi * freq * t) + 0.13 * math.sin(6 * math.pi * freq * t))

def make_music():
    rate = 22050
    chord_len = 6.0
    chords = [
        [48, 55, 60, 64, 67, 71],   # Cmaj9-ish
        [45, 52, 57, 60, 64, 67],   # Am7/9
        [41, 48, 53, 57, 60, 64],   # Fmaj7
        [43, 50, 55, 59, 62, 69],   # Gadd9
    ]
    total = chord_len * len(chords)
    out = [0.0] * int(total * rate)
    for ci, chord in enumerate(chords):
        start = ci * chord_len
        seg = pad_chord(chord_len, chord, rate)
        s = int(start * rate)
        for i, v in enumerate(seg):
            if s + i < len(out):
                out[s + i] += v
        # sparse glass bells over each chord
        notes = [chord[-1] + 12, chord[-2] + 12, chord[-3] + 12, chord[-4] + 12]
        bell_times = [0.7, 2.0, 3.3, 4.5]
        for ti, t in enumerate(bell_times):
            add_bell(out, start + t, midi(notes[ti % len(notes)]), 2.8, 0.037, rate, phase=ti * 0.6)
    # gentle master fade to make the loop click-free
    fade = int(0.35 * rate)
    for i in range(fade):
        k = i / fade
        out[i] *= k
        out[-1 - i] *= k
    write_wav("ambient_loop.wav", out, rate)

def sine_sweep(duration, start_f, end_f, rate, amp=0.3):
    n = int(duration * rate)
    out = []
    phase = 0.0
    for i in range(n):
        k = i / max(1, n - 1)
        f = start_f * (end_f / start_f) ** k
        phase += 2 * math.pi * f / rate
        env = min(1.0, k * 30.0) * (1.0 - k) ** 0.7
        out.append(math.sin(phase) * env * amp)
    return out

def make_sfx():
    rate = 44100
    # click
    n = int(0.055 * rate)
    click = []
    for i in range(n):
        t = i / rate
        click.append(0.28 * math.exp(-t * 80) * math.sin(2 * math.pi * 1150 * t))
    write_wav("sfx_click.wav", click, rate)
    # place
    n = int(0.16 * rate)
    place = []
    for i in range(n):
        t = i / rate
        place.append(0.35 * math.exp(-t * 32) * (math.sin(2 * math.pi * 520 * t) + 0.4 * math.sin(2 * math.pi * 780 * t)))
    write_wav("sfx_place.wav", place, rate)
    # launch: airy whoosh plus rising tone
    n = int(0.30 * rate)
    rnd = random.Random(7)
    launch = []
    lp = 0.0
    for i in range(n):
        t = i / rate
        k = i / max(1, n - 1)
        env = min(1.0, k * 20) * (1 - k) ** 1.4
        noise = rnd.uniform(-1, 1)
        lp = lp * 0.94 + noise * 0.06
        sweep = math.sin(2 * math.pi * (260 + 520 * k) * t)
        launch.append(env * (sweep * 0.22 + lp * 0.28))
    write_wav("sfx_launch.wav", launch, rate)
    # recycle sparkle/descending
    n = int(0.36 * rate)
    rec = [0.0] * n
    for j, f in enumerate([920, 710, 540]):
        add_bell(rec, j * 0.055, f, 0.26, 0.12, rate, phase=j * 0.7)
    write_wav("sfx_recycle.wav", rec, rate)
    # invalid low tap
    n = int(0.12 * rate)
    bad = [0.24 * math.exp(-(i / rate) * 30) * math.sin(2 * math.pi * 190 * (i / rate)) for i in range(n)]
    write_wav("sfx_invalid.wav", bad, rate)
    # move (softer, lower place)
    n = int(0.12 * rate)
    move = [0.26 * math.exp(-(i / rate) * 38) * math.sin(2 * math.pi * 380 * (i / rate)) for i in range(n)]
    write_wav("sfx_move.wav", move, rate)
    # win fanfare
    n = int(1.15 * rate)
    win = [0.0] * n
    for j, note in enumerate([60, 64, 67, 72, 76, 79]):
        add_bell(win, j * 0.13, midi(note), 0.95, 0.10, rate, phase=j * 0.42)
    write_wav("sfx_win.wav", win, rate)

if __name__ == "__main__":
    make_music()
    make_sfx()
    print("audio assets written to", RAW)
