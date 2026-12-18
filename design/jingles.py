"""Drei Vorschlaege fuer den Startton (je 2 s, Mono, eigene Synthese)."""
import os, wave
import numpy as np

RATE, LENGTH = 44100, 2.0
HERE = os.path.dirname(os.path.abspath(__file__))
t = np.arange(int(RATE * LENGTH)) / RATE
rng = np.random.default_rng(7)

def env(start, attack, decay):
    x = t - start
    return np.where(x < 0, 0.0, np.minimum(x / attack, 1.0) * np.exp(-np.maximum(x - attack, 0) / decay))

def tone(freq, harmonics=(1, .35, .15), detune=0.004):
    out = 0
    for n, a in enumerate(harmonics, 1):
        for d in (1 - detune, 1, 1 + detune):
            out = out + a * np.sin(2 * np.pi * freq * n * d * t)
    return out / 3

def sweep(f0, f1, start, length):
    """Sinus, dessen Tonhoehe von f0 nach f1 gleitet."""
    x = np.clip((t - start) / length, 0, 1)
    freq = f0 * (f1 / f0) ** x
    on = (t >= start) & (t < start + length)
    return np.sin(2 * np.pi * np.cumsum(freq) / RATE) * on * np.sin(np.pi * x) ** 0.5

def noise(lo, hi):
    spec = np.fft.rfft(rng.standard_normal(len(t)))
    f = np.fft.rfftfreq(len(t), 1 / RATE)
    spec[(f < lo) | (f > hi)] = 0
    out = np.fft.irfft(spec, len(t))
    return out / np.abs(out).max()

def kick(start, gain=1.0):
    x = np.maximum(t - start, 0)
    phase = 2 * np.pi * (45 * x + 90 * 0.05 * (1 - np.exp(-x / 0.05)))
    return gain * np.sin(phase) * env(start, 0.003, 0.28)

def reverb(sig, mix=0.3):
    n = int(RATE * 0.7)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / (RATE * 0.18))
    size = 1 << int(np.ceil(np.log2(len(sig) + n)))
    wet = np.fft.irfft(np.fft.rfft(sig, size) * np.fft.rfft(ir, size), size)[:len(sig)]
    return sig + mix * wet * (np.abs(sig).max() / np.abs(wet).max())

def save(name, sig):
    sig = reverb(sig)
    sig = np.tanh(1.4 * sig / np.abs(sig).max())
    fade = np.clip((LENGTH - t) / 0.25, 0, 1)
    pcm = (sig / np.abs(sig).max() * 0.92 * fade * 32767).astype("<i2")
    with wave.open(os.path.join(HERE, name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(pcm.tobytes())

# A: Kino - Anlauf, tiefer Schlag, breiter Akkord
cinema = noise(400, 6000) * np.clip(t / 0.5, 0, 1) ** 3 * (t < 0.5) * 0.5
cinema += kick(0.5, 1.3) + kick(0.78, 0.9)
for f, a in ((55, .7), (110, .6), (164.8, .45), (220, .4), (329.6, .3), (493.9, .2)):
    cinema += a * tone(f) * env(0.78, 0.12, 0.8)
save("Startton-A-Kino.wav", cinema)

# B: Radio - Sendersuche, Einrasten, Klang
tuning = (noise(900, 4500) * 0.45 * (0.6 + 0.4 * np.sin(2 * np.pi * 11 * t))) * (t < 0.85)
tuning += 0.35 * (sweep(2600, 700, 0.05, 0.35) + sweep(500, 1900, 0.4, 0.3) + sweep(1900, 880, 0.68, 0.17))
tuning += kick(0.86, 1.0)
for i, f in enumerate((440, 554.4, 659.3, 880)):
    tuning += 0.45 * tone(f) * env(0.86 + i * 0.05, 0.01, 0.55)
tuning += 0.4 * tone(110) * env(0.86, 0.02, 0.6)
save("Startton-B-Sendersuche.wav", tuning)

# C: On Air - Zeitzeichen, dann Beat mit Akkord
onair = 0
for s in (0.05, 0.3, 0.55):
    onair = onair + 0.45 * np.sin(2 * np.pi * 1000 * t) * ((t >= s) & (t < s + 0.09))
onair = onair + sweep(200, 3000, 0.62, 0.22) * 0.3 + kick(0.85, 1.4) + kick(1.1, 0.8) + kick(1.35, 1.0)
for f in (130.8, 261.6, 392, 523.3, 659.3):
    onair = onair + 0.3 * tone(f, (1, .5, .3, .2)) * env(0.85, 0.01, 0.6)
onair = onair + noise(6000, 12000) * 0.25 * (env(0.975, 0.002, 0.04) + env(1.225, 0.002, 0.04))
save("Startton-C-OnAir.wav", onair)
