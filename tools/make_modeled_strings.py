# make_modeled_strings.py: four physically modelled bowed strings for FM-1 Big Screen, made from scratch (no
# recordings): a violin, a viola, a cello and a double bass. Each note is a real bowing simulation: the string as a
# digital waveguide with the bow gripping and slipping on it (tools/bowed/bowed.c: McIntyre, Schumacher and Woodhouse's
# model), then the instrument's body (its air and wood resonances and the bridge hill), then a little room.
# One strip per key over the 35 keys G2 (MIDI 43) to F5 (77), 8 seconds each, like every sound. The idea came from
# Slurline Strings, a physically modelled string plugin; ours is our own.
#   modviolin   Modeled Violin: bright, singing, a quick bow and a vibrato that comes in late
#   modviola    Modeled Viola: darker and huskier, a fifth lower in body
#   modcello    Modeled Cello: warm and woody, a slower bow, a wide vibrato
#   modbass     Modeled Double Bass: deep, a heavy bow and a buzzy grip, a slow vibrato
#   python tools/make_modeled_strings.py               all four
#   python tools/make_modeled_strings.py modcello      the ones named
# Written as 16-bit mono WAV at 44100 Hz to samples/<id>/043.wav ... 077.wav.
import ctypes, os, subprocess, sys, numpy as np, soundfile as sf
from scipy.signal import lfilter, butter, fftconvolve

RATE, SECONDS = 44100, 8.0
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "samples")
LIB = os.path.join(HERE, "bowed", "bowed.dylib" if sys.platform == "darwin" else "bowed.so")
if not os.path.exists(LIB) or os.path.getmtime(LIB) < os.path.getmtime(os.path.join(HERE, "bowed", "bowed.c")):
    subprocess.run(["cc", "-O3", "-shared", "-fPIC", "-o", LIB, os.path.join(HERE, "bowed", "bowed.c"), "-lm"], check=True)
_b = ctypes.CDLL(LIB).bowed
_P = ctypes.POINTER(ctypes.c_double)
_b.argtypes = [_P, ctypes.c_int, ctypes.c_double, ctypes.c_double, ctypes.c_double, ctypes.c_double, _P, _P,
               ctypes.c_double, ctypes.c_uint]

def bow(f0, beta, force, vel, pitch, loss, seed):
    n = len(vel); out = np.zeros(n)
    v = np.ascontiguousarray(vel, dtype=np.float64); p = np.ascontiguousarray(pitch, dtype=np.float64)
    _b(out.ctypes.data_as(_P), n, RATE, f0, beta, force, v.ctypes.data_as(_P), p.ctypes.data_as(_P), loss, seed)
    return out

def peak(x, f, db, q):
    """An RBJ peaking filter: one of the body's resonances."""
    A = 10 ** (db / 40); w = 2 * np.pi * f / RATE; al = np.sin(w) / (2 * q)
    b = [1 + al * A, -2 * np.cos(w), 1 - al * A]; a = [1 + al / A, -2 * np.cos(w), 1 - al / A]
    return lfilter(b, a, x)

# the instruments: body resonances (Hz, dB, Q): the air (A0), the wood (T1, B1-, B1+), the bridge hill, then the top
# rolled off; the bow (beta, force, speed, attack s), the string's bridge loss, vibrato (Hz, cents, starts at s)
R = {
    "modviolin": dict(body=[(275, 9, 5), (460, 10, 6), (530, 6, 6), (700, 3, 3), (2500, 7, 1.1), (4500, -4, 1.5)],
                      top=7500, beta=0.12, force=3.0, speed=0.22, attack=0.10, loss=0.40, vib=(5.6, 14, 0.35)),
    "modviola":  dict(body=[(230, 9, 5), (380, 10, 6), (440, 6, 6), (620, 3, 3), (2000, 6, 1.1), (3800, -4, 1.5)],
                      top=6000, beta=0.12, force=3.2, speed=0.22, attack=0.13, loss=0.46, vib=(5.3, 13, 0.38)),
    "modcello":  dict(body=[(100, 9, 4), (175, 9, 5), (215, 6, 5), (420, 3, 3), (1300, 5, 1.0), (2800, -4, 1.5)],
                      top=4500, beta=0.11, force=3.4, speed=0.24, attack=0.16, loss=0.52, vib=(5.0, 16, 0.42)),
    "modbass":   dict(body=[(60, 8, 4), (100, 8, 4), (130, 5, 4), (280, 3, 3), (800, 4, 1.0), (1800, -4, 1.5)],
                      top=3000, beta=0.10, force=3.8, speed=0.26, attack=0.20, loss=0.60, vib=(4.7, 12, 0.5)),
}
NAMES = {"modviolin": "Modeled Violin", "modviola": "Modeled Viola", "modcello": "Modeled Cello",
         "modbass": "Modeled Double Bass"}

def room(x, r):
    """A small wooden hall: a short decaying noise burst as the impulse, mixed in lightly."""
    n = int(0.5 * RATE); t = np.arange(n) / RATE
    ir = r.standard_normal(n) * np.exp(-t / 0.13)
    ir = lfilter(*butter(1, 5000 / (RATE / 2)), ir)
    wet = fftconvolve(x, ir)[: len(x)]
    return x + 0.12 * wet / (np.abs(wet).max() + 1e-9) * np.abs(x).max()

def note(name, midi):
    r = R[name]; me = np.random.default_rng(midi * 7919 + sum(map(ord, name)))
    n = int(SECONDS * RATE); t = np.arange(n) / RATE
    f0 = 440.0 * 2 ** ((midi - 69) / 12)
    # the bow stroke: rises over attack, a slight swell as it settles, keeps going, lifts off at the end
    a = r["attack"]
    vel = r["speed"] * np.clip(t / a, 0, 1) ** 1.5 * (1 + 0.06 * np.clip((t - a) / 1.5, 0, 1))
    vel *= np.clip((SECONDS - 0.25 - t) / 0.3, 0, 1)
    vel *= 1 + 0.02 * np.convolve(me.standard_normal(n), np.ones(2000) / 2000, mode="same") * 10
    # the pitch: a hair flat as the finger lands, then true; vibrato fades in late, its rate wandering a little
    vr, vc, vs = r["vib"]
    depth = vc * np.clip((t - vs) / 0.9, 0, 1)
    rate_w = vr * (1 + 0.04 * np.sin(2 * np.pi * 0.31 * t + me.uniform(0, 6)))
    ph = 2 * np.pi * np.cumsum(rate_w) / RATE
    cents = -12 * np.exp(-t / 0.05) + depth * np.sin(ph)
    pitch = 2 ** (cents / 1200)
    y = bow(f0, r["beta"], r["force"], vel, pitch, r["loss"], midi * 31 + 7)
    for f, db, q in r["body"]:
        y = peak(y, f, db, q)
    y = lfilter(*butter(2, r["top"] / (RATE / 2)), y)
    y = lfilter(*butter(1, max(30, f0 * 0.5) / (RATE / 2), "high"), y)
    y = room(y, me)
    y = y * (0.16 / (np.sqrt(np.mean(y[int(0.3 * RATE): int(2.0 * RATE)] ** 2)) + 1e-9))
    y = np.tanh(y * 1.2) / 1.2
    return y / max(1.0, np.abs(y).max() / 0.89) * np.clip((SECONDS - t) / 0.35, 0, 1)

if __name__ == "__main__":
    for name in sys.argv[1:] or list(R):
        out = os.path.join(ROOT, name)
        os.makedirs(out, exist_ok=True)
        for midi in range(43, 78):
            sf.write(os.path.join(out, f"{midi:03d}.wav"), note(name, midi).astype(np.float32), RATE, subtype="PCM_16")
        print("wrote", name)
