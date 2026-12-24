# make_mellotron_basses.py: eight analog-style synth basses for FM-1 Big Screen, made from scratch (no recordings, no
# one else's presets): the classic three-oscillator, ladder-filter recipe (a Moog-style 24 dB transistor ladder,
# tools/ladder/ladder.c), one strip per key over the 35 keys G2 (MIDI 43) to F5 (77), 8 seconds each, like every sound
# in the app. Notes below G2 play an octave's strip re-pitched (the apps and the Play page do it), so the low end is
# there too; set the FM-1 an octave or two down to play them where a bass lives.
#   modelbass    Model Bass: two saws and a square an octave under, the filter opening on each note: the classic
#   funkbass     Funk Pluck: a quick, resonant "bwow", short and tight
#   subbass      Sub Bass: round and deep, a triangle and a sine, almost no edge
#   squelchbass  Squelch Bass: one saw, the resonance high, the filter sweeping down hard
#   growlbass    Growl Bass: detuned saws, driven, the filter wobbling
#   pulsebass    Pulse Bass: a narrow pulse and its octave, bright and punchy (eighties synthwave)
#   rubberbass   Rubber Bass: soft, the pitch dropping into each note, bouncy
#   fatbass      Fat Bass: three wide saws and a sub, slow to open, warm and huge
#   berlinbass   Berlin Bass: the mid-eighties FM "fretless" ballad bass (the kind of DX7-style preset heard on movie love
#                themes of 1986): FM, not the ladder: a sine carrier and a modulator whose index swells and settles on
#                each note (the fretless "mwah"), a slide into the note, a slow vibrato that comes in late, a chorus
#   python tools/make_mellotron_basses.py            all eight
#   python tools/make_mellotron_basses.py subbass    the ones named
# Written as 16-bit mono WAV at 44100 Hz to samples/<id>/043.wav ... 077.wav.
import ctypes, os, subprocess, sys
import numpy as np, soundfile as sf

RATE, SECONDS = 44100, 8.0
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "samples")
LIB = os.path.join(HERE, "ladder", "ladder.dylib" if sys.platform == "darwin" else "ladder.so")
if not os.path.exists(LIB):
    subprocess.run(["cc", "-O3", "-shared", "-fPIC", "-o", LIB, os.path.join(HERE, "ladder", "ladder.c"), "-lm"], check=True)
_lad = ctypes.CDLL(LIB).ladder
_P = ctypes.POINTER(ctypes.c_double)
_lad.argtypes = [_P, _P, ctypes.c_int, _P, ctypes.c_double, ctypes.c_double, ctypes.c_double]

def ladder(x, cutoff, res, drive):
    x = np.ascontiguousarray(x, dtype=np.float64); c = np.ascontiguousarray(cutoff, dtype=np.float64)
    y = np.zeros_like(x)
    _lad(x.ctypes.data_as(_P), y.ctypes.data_as(_P), len(x), c.ctypes.data_as(_P), res, drive, float(RATE))
    return y

# ----------------------------------------------------------------------------------------------- the oscillators ---
def _blep(p, dt):
    """PolyBLEP: rounds off the jump of a saw/pulse so it doesn't alias (p = phase 0..1, dt = step per sample)."""
    y = np.zeros_like(p)
    a = p < dt; t = p[a] / dt[a]; y[a] = t + t - t * t - 1
    b = p > 1 - dt; t = (p[b] - 1) / dt[b]; y[b] = t * t + t + t + 1
    return y

def phase_of(freq, start):
    dt = freq / RATE
    return (start + np.cumsum(dt)) % 1.0, dt

def saw(freq, start=0.0):
    p, dt = phase_of(freq, start)
    return 2 * p - 1 - _blep(p, dt)

def pulse(freq, width=0.5, start=0.0):
    p, dt = phase_of(freq, start)
    q = (p + 1 - width) % 1.0
    return (2 * p - 1 - _blep(p, dt)) - (2 * q - 1 - _blep(q, dt))

def tri(freq, start=0.0):
    p, _ = phase_of(freq, start)
    return 4 * np.abs(p - 0.5) - 1                       # (a triangle's harmonics fall fast: no need to round it)

def sine(freq, start=0.0):
    p, _ = phase_of(freq, start)
    return np.sin(2 * np.pi * p)

def env(t, a, d, s, curve=4.0):
    """attack (linear), then an exponential fall to the sustain level, held while the key is (the app does release)"""
    up = np.clip(t / max(a, 1e-4), 0, 1)
    down = s + (1 - s) * np.exp(-np.clip(t - a, 0, None) * curve / max(d, 1e-4))
    return np.where(t < a, up, down)

# ---------------------------------------------------------------------------------------------------- the recipes ---
# oscs: (wave, octave, cents, level[, pulse width]); cut = filter cutoff at rest (Hz, at A2 110 Hz), amt = how far the
# filter envelope opens it (octaves), fenv/aenv = (attack, decay, sustain), track = key tracking (0 none .. 1 full)
R = {
    "modelbass":   dict(oscs=[("saw", 0, 0, 1.0), ("saw", 0, 5, 0.8), ("pulse", -1, 0, 0.6)], cut=170, amt=3.6, res=0.30,
                        drive=1.6, fenv=(0.002, 0.40, 0.22), aenv=(0.002, 1.4, 0.80), track=0.5),
    "funkbass":    dict(oscs=[("pulse", 0, 0, 1.0, 0.5), ("saw", 0, -4, 0.6)], cut=130, amt=4.6, res=0.58,
                        drive=1.4, fenv=(0.001, 0.13, 0.04), aenv=(0.001, 0.55, 0.45), track=0.5),
    "subbass":     dict(oscs=[("tri", 0, 0, 1.0), ("sine", -1, 0, 0.7)], cut=420, amt=0.4, res=0.0,
                        drive=1.1, fenv=(0.005, 0.30, 0.6), aenv=(0.006, 2.0, 0.92), track=0.8),
    "squelchbass": dict(oscs=[("saw", 0, 0, 1.0)], cut=110, amt=5.2, res=0.80,
                        drive=2.6, fenv=(0.001, 0.26, 0.08), aenv=(0.001, 0.9, 0.65), track=0.6),
    "growlbass":   dict(oscs=[("saw", 0, -11, 1.0), ("saw", 0, 11, 1.0), ("pulse", -1, 0, 0.5)], cut=260, amt=1.8, res=0.42,
                        drive=3.2, fenv=(0.004, 0.5, 0.4), aenv=(0.003, 2.0, 0.85), track=0.5, wobble=(2.6, 1.3)),
    "pulsebass":   dict(oscs=[("pulse", 0, 0, 1.0, 0.22), ("pulse", 1, 3, 0.45, 0.30)], cut=240, amt=3.2, res=0.28,
                        drive=1.5, fenv=(0.001, 0.22, 0.25), aenv=(0.001, 1.2, 0.80), track=0.6),
    "rubberbass":  dict(oscs=[("tri", 0, 0, 1.0), ("pulse", 0, 0, 0.35, 0.5)], cut=380, amt=1.6, res=0.22,
                        drive=1.3, fenv=(0.002, 0.30, 0.2), aenv=(0.002, 0.95, 0.30), track=0.6, drop=(120, 0.06)),
    "fatbass":     dict(oscs=[("saw", 0, -14, 1.0), ("saw", 0, 0, 1.0), ("saw", 0, 13, 1.0), ("pulse", -1, 0, 0.8)],
                        cut=300, amt=2.4, res=0.15, drive=1.9, fenv=(0.09, 1.6, 0.45), aenv=(0.012, 2.5, 0.88), track=0.5),
    "berlinbass":  dict(oscs=[], cut=0, amt=0, res=0, drive=1.0, fenv=(0, 1, 1), aenv=(0.012, 4.0, 0.85), track=0,
                        fm=dict(ratio=1.0, ratio2=3.0, index=(1.2, 3.4, 0.25, 1.6, 1.4), index2=0.35, slide=(-60, 0.09),
                                vib=(5.2, 14, 0.45)), chorus=(0.55, 0.45)),
}
NAMES = {"modelbass": "Model Bass", "funkbass": "Funk Pluck", "subbass": "Sub Bass", "squelchbass": "Squelch Bass",
         "growlbass": "Growl Bass", "pulsebass": "Pulse Bass", "rubberbass": "Rubber Bass", "fatbass": "Fat Bass", "berlinbass": "Berlin Bass"}

def chorus(y, t, hz, mix):
    """a Juno-style chorus: the note read back through two delays swinging 2-6 ms, mixed in (a mono strip)"""
    idx = np.arange(len(y), dtype=np.float64); out = y.copy()
    for ph in (0.0, np.pi):
        d = (0.004 + 0.0018 * np.sin(2 * np.pi * hz * t + ph)) * RATE
        out = out + mix * 0.5 * np.interp(idx - d, idx, y, left=0.0)
    return out

def finish(y, t):
    y = y - np.convolve(y, np.ones(256) / 256, mode="same")
    y = np.tanh(1.3 * y / (np.abs(y).max() + 1e-9)) / np.tanh(1.3)
    out_tail = np.clip((SECONDS - t) / 0.35, 0, 1)
    y = y * (0.16 / (np.sqrt(np.mean(y[: int(1.5 * RATE)] ** 2)) + 1e-9))
    return y / max(1.0, np.abs(y).max() / 0.89) * out_tail

def fm_note(r, t, f0, me, drift):
    """two-operator FM (plus a quiet third for the string's edge): carrier at f0, modulator at ratio x f0. The index
    (how bright) starts at a, rises to b in rise s (the finger pressing: "mwah"), falls to c x b over fall s, rests at
    hold; the pitch slides up into the note; vibrato fades in late. All by phase, so it stays in tune."""
    F = r["fm"]
    a, b, rise, fall, hold = F["index"]
    c, sl = F["slide"]
    vr, vc, vs = F["vib"]
    pitch = drift * 2 ** ((c * np.exp(-t / sl) + vc * np.clip((t - vs) / 0.8, 0, 1) * np.sin(2 * np.pi * vr * t + me.uniform(0, 6.28))) / 1200)
    ph = 2 * np.pi * np.cumsum(f0 * pitch) / RATE
    idx = np.where(t < rise, a + (b - a) * t / rise, hold + (b - hold) * np.exp(-(t - rise) / fall))
    idx = idx * (f0 / 110.0) ** -0.25                      # a little less bright up high, as a bass string
    mod = np.sin(F["ratio"] * ph + me.uniform(0, 6.28)) + F["index2"] * np.sin(F["ratio2"] * ph)
    y = np.sin(ph + idx * mod)
    y = y * env(t, *r["aenv"])
    if "chorus" in r:
        y = chorus(y, t, *r["chorus"])
    return finish(y, t)

def note(name, midi):
    r = R[name]
    n = int(RATE * SECONDS); t = np.arange(n) / RATE
    me = np.random.default_rng(sum(map(ord, name)) * 100 + midi)
    f0 = 440.0 * 2 ** ((midi - 69) / 12)
    drift = 1 + 0.0007 * np.sin(2 * np.pi * (0.2 + 0.1 * me.random()) * t + me.uniform(0, 6.28))   # analog drift
    if "drop" in r:                                      # the pitch falling into the note (cents, seconds)
        c, s = r["drop"]; drift = drift * 2 ** (c * np.exp(-t / s) / 1200)
    if "fm" in r:
        return fm_note(r, t, f0, me, drift)
    x = np.zeros(n)
    for o in r["oscs"]:
        wave, octv, cents, lvl = o[:4]
        f = f0 * 2 ** (octv + (cents + me.normal(0, 1.0)) / 1200) * drift
        st = me.random()
        x += lvl * {"saw": lambda: saw(f, st), "pulse": lambda: pulse(f, o[4] if len(o) > 4 else 0.5, st),
                    "tri": lambda: tri(f, st), "sine": lambda: sine(f, st)}[wave]()
    x /= sum(o[3] for o in r["oscs"])
    fe = env(t, *r["fenv"])
    cut = r["cut"] * (f0 / 110.0) ** r["track"] * 2 ** (r["amt"] * fe)
    if "wobble" in r:
        hz, octs = r["wobble"]; cut = cut * 2 ** (octs * 0.5 * (1 - np.cos(2 * np.pi * hz * t)) * np.clip(t / 0.4, 0, 1))
    y = ladder(x * 0.8, cut, r["res"], r["drive"])
    y = y * env(t, *r["aenv"])
    if "chorus" in r:
        y = chorus(y, t, *r["chorus"])
    y = y - np.convolve(y, np.ones(256) / 256, mode="same")          # no DC (the drive leaves some)
    y = np.tanh(1.3 * y / (np.abs(y).max() + 1e-9)) / np.tanh(1.3)   # a little console warmth
    out_tail = np.clip((SECONDS - t) / 0.35, 0, 1)
    peak_ref = np.sqrt(np.mean(y[: int(1.5 * RATE)] ** 2)) + 1e-9    # even loudness over the attack and first second
    gain = 0.16 / peak_ref
    y = y * gain
    y = y / max(1.0, np.abs(y).max() / 0.89)
    return y * out_tail

if __name__ == "__main__":
    for name in sys.argv[1:] or list(R):
        out = os.path.join(ROOT, name)
        os.makedirs(out, exist_ok=True)
        for midi in range(43, 78):
            sf.write(os.path.join(out, f"{midi:03d}.wav"), note(name, midi).astype(np.float32), RATE, subtype="PCM_16")
        print("wrote", name, flush=True)
