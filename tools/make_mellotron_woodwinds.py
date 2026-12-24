# make_mellotron_woodwinds.py: six more woodwinds for FM-1 Big Screen, made from scratch (no recordings, so no rights
# questions), one strip per key over the Mellotron's 35 keys, G2 (MIDI 43) to F5 (77), 8 seconds each, the way the
# flute, oboe and clarinet are:
#   altoflute        the alto flute (in G): rounder and breathier than the flute, a softer start
#   bassflute        the bass flute: mostly air and fundamental, a slow swell, the pads' soft "thock"
#   contrabassflute  the contrabass flute: huge, hollow and windy, the keys knock, the tone takes its time
#   lowflutes        Low Flutes: alto + bass + contrabass flutes stacked an octave apart, for deep, dark chords
#   coranglais       the cor anglais (English horn): an oboe's reed through a bulb bell, darker, sadder, less vibrato
#   bassoon          the bassoon: a double reed down low, a weak fundamental, a buzzy middle, a woody "honk"
# Each note is played the same every build (its own seed), keyed at the pitch you play (as all our sounds are).
#   python tools/make_mellotron_woodwinds.py                 all six
#   python tools/make_mellotron_woodwinds.py bassoon         the ones named
# Written as 16-bit mono WAV at 44100 Hz to samples/<id>/043.wav ... 077.wav.
import os, sys, numpy as np, soundfile as sf
from scipy.signal import butter, lfilter

RATE, SECONDS = 44100, 8.0
ROOT = os.path.join(os.path.dirname(__file__), "..", "samples")

def bandpass(x, lo, hi, order=2):
    b, a = butter(order, [max(lo, 20) / (RATE / 2), min(hi / (RATE / 2), 0.99)], btype="band")
    return lfilter(b, a, x)

def lowpass(x, hz, order=1):
    b, a = butter(order, min(hz / (RATE / 2), 0.99))
    return lfilter(b, a, x)

def norm(x):
    return x / (np.abs(x).max() + 1e-9)

def smooth_noise(n, hz, r):
    return norm(lowpass(r.standard_normal(n), hz, 2))

def tape(x, t, gain, top=9000):
    """The Mellotron tape, as for every sound: a little saturation, the top rolling off, the strip running out."""
    x = np.tanh(1.5 * norm(x)) / np.tanh(1.5)
    x = lowpass(x, top, 2)
    out_tail = np.clip((SECONDS - t) / 0.35, 0, 1)
    return norm(x) * 0.7 * gain * out_tail

def wow_of(t, me):
    p1, p2, p3 = me.uniform(0, 6.28, 3)
    return 0.0012 * np.sin(2 * np.pi * 0.55 * t + p1) + 0.0005 * np.sin(2 * np.pi * 1.3 * t + p2) \
        + 0.0005 * np.sin(2 * np.pi * 7.0 * t + p3)

# ------------------------------------------------------------------------------------------------------ the flutes ---
# size: 0 = alto, 1 = bass, 2 = contrabass. The bigger the flute: more air for the tone, a darker tone (fewer harmonics,
# the 2nd weak), a slower start and a longer swell, a slower, shallower vibrato, a deeper body, and the pads' knock.
FLUTES = {
    #                  air  chiff  attack swell  vib Hz  cents  h2    h3    harmonics  body (Hz)       knock  level
    "altoflute":       (0.22, 0.14, 0.10, 0.9,   5.0,   10.0,  0.55, 0.30, 6,         (450, 950),     0.10, -0.5),
    "bassflute":       (0.36, 0.10, 0.16, 1.4,   4.6,    7.0,  0.35, 0.22, 5,         (260, 700),     0.22, -1.0),
    "contrabassflute": (0.55, 0.08, 0.24, 2.0,   4.2,    4.0,  0.22, 0.16, 4,         (150, 450),     0.38, -1.5),
}

WIND = {"altoflute": (450, 3500), "bassflute": (300, 2300), "contrabassflute": (200, 1500)}
TOP = {"altoflute": 7500, "bassflute": 5500, "contrabassflute": 4200, "lowflutes": 6000, "coranglais": 7000, "bassoon": 5000}

def flute(name, midi, me=None, wow=None):
    air, chiff_amt, attack, swell_s, vrate0, vcents, h2, h3, nh, (blo, bhi), knock_amt, level = FLUTES[name]
    n = int(RATE * SECONDS)
    t = np.arange(n) / RATE
    hi = np.clip((midi - 50) / 27, 0, 1)
    me = me or np.random.default_rng(sum(map(ord, name)) * 100 + midi)
    f0 = 440.0 * 2 ** ((midi - 69 + np.clip(me.normal(0, 2.3), -5, 5) / 100) / 12)
    wow = wow_of(t, me) if wow is None else wow
    # the vibrato: slow and never quite even, sets in late; big flutes barely use it
    vrate = (vrate0 + me.normal(0, 0.12)) * (1 + 0.06 * smooth_noise(n, 0.4, me))
    vph = 2 * np.pi * np.cumsum(vrate) / RATE + me.uniform(0, 6.28)
    vdepth = np.clip((t - 0.35 - 0.3 * me.random()) / 0.9, 0, 1)
    cents = vcents * (1 + 0.1 * me.normal()) * vdepth * np.sin(vph) + 2.0 * smooth_noise(n, 0.6, me)
    scoop = -12 * (1 + 0.4 * me.random()) * np.exp(-t / (0.05 + 0.03 * me.random()))   # the lip finding the note
    phase = 2 * np.pi * np.cumsum(f0 * 2 ** ((cents + scoop) / 1200) * (1 + wow)) / RATE
    # the tone: the fundamental first, a few soft harmonics (fewer the bigger the flute), a touch brighter up high
    amps = [1.0, h2 * (1 + 0.6 * hi), h3 * (1 + 0.4 * hi)] + [0.5 * h3 / k for k in range(2, nh - 1)]
    tone = sum(a * np.sin((k + 1) * phase + me.uniform(0, 6.28)) for k, a in enumerate(amps) if (k + 1) * f0 < 12000)
    # the air: some wraps the first harmonics (the note's own breathy hum), the rest is wind across the hole
    hum = sum(g * bandpass(me.standard_normal(n), k * f0 * 0.9, k * f0 * 1.1) for k, g in ((1, 1.0), (2, 0.5), (3, 0.25)))
    wlo, whi = WIND[name]                                                     # bigger flute: lower, darker wind
    wind = bandpass(me.standard_normal(n), wlo * (1 + 0.5 * hi), whi * (1 + 0.5 * hi))
    breath = 0.65 * norm(hum) + 0.35 * norm(wind) * (1 + 0.3 * smooth_noise(n, 1.5, me))
    # the player: speaks softly, swells into the note; the air pulses with the vibrato
    att = attack * (1 + 0.3 * (1 - hi)) * (0.85 + 0.3 * me.random())
    sw = swell_s * (0.7 + 0.6 * me.random()) * (1.2 - 0.4 * hi)
    env = np.clip(t / att, 0, 1) ** 1.5 * (0.6 + 0.4 * np.clip(t / sw, 0, 1) ** 0.7) \
        - 0.08 * np.clip((t - 5.0) / 3.0, 0, 1)
    pulse = 1 + 0.25 * vdepth * np.sin(vph - 0.6) * (vcents / 10)
    air_env = np.clip(t / (att * 0.5), 0, 1) * (0.8 + 0.2 * np.clip(1 - t / 2, 0, 1))   # air leads the tone
    x = norm(tone) * env * pulse + air * (1.4 - 0.5 * hi) * breath * air_env * (0.75 + 0.25 * pulse)
    # the chiff (the air catching the edge) and the key: a padded thock, lower and louder the bigger the flute
    ch = norm(bandpass(me.standard_normal(n), min(f0 * 2, 5000), min(f0 * 6, TOP[name])))
    x = x + chiff_amt * ch * np.exp(-t / 0.05) * np.clip(t / 0.01, 0, 1)
    knock_f = (220 if name == "contrabassflute" else 330 if name == "bassflute" else 480) * (1 + 0.1 * me.normal())
    knock = np.sin(2 * np.pi * knock_f * t) * np.exp(-t / 0.018) + 0.6 * norm(bandpass(me.standard_normal(n), 150, 1200)) * np.exp(-t / 0.008)
    x = norm(x) + knock_amt * knock * (1.1 - 0.4 * hi)
    # the tube: a hollow resonance low in the body
    x = x + 0.35 * bandpass(x, blo, bhi) + 0.10 * bandpass(x, 1800, 3200)
    x = lowpass(x, TOP[name] * (1 + 0.4 * hi), 2)
    b, a = butter(2, max(f0 * 0.5, 30) / (RATE / 2), btype="high")
    x = lfilter(b, a, x)
    return x, t, 10 ** ((level - 3.0 * (1 - hi) + me.normal(0, 0.5)) / 20)

def low_flutes(midi):
    """Low Flutes: the three big flutes on one key, an octave apart (the key, an octave down, two down), each its own
    player (its own tuning, vibrato, breath, a hair late), the lowest a little softer so the chord stays clear."""
    me = np.random.default_rng(9100 + midi)
    t = np.arange(int(RATE * SECONDS)) / RATE
    wow = wow_of(t, me)                                  # one tape for all three
    x = np.zeros_like(t)
    for name, down, g in (("altoflute", 0, 1.0), ("bassflute", 12, 0.85), ("contrabassflute", 24, 0.6)):
        m = midi - down
        y, _, _ = flute(name, m, np.random.default_rng(sum(map(ord, name)) * 77 + midi), wow)
        late = int(RATE * 0.02 * me.random() * (down / 12))
        x += g * np.concatenate([np.zeros(late), norm(y)[:len(y) - late]])
    hi = np.clip((midi - 50) / 27, 0, 1)
    return x, t, 10 ** ((-0.5 - 2.0 * (1 - hi) + me.normal(0, 0.4)) / 20)

# ------------------------------------------------------------------------------------------------- double reeds ---
# The reed makes a bright, buzzy pulse (nearly every harmonic), the bore and bell then shape it: each instrument has
# fixed resonances (formants) that stay put whatever note is played; that is what makes an oboe an oboe and a bassoon a
# bassoon. formants = [(centre Hz, width Hz, gain)], fund = the fundamental's share, tilt = how fast the top falls.
REEDS = {
    #             formants                                                  fund  tilt  vib Hz cents  starts  attack  noise  level
    "coranglais": ([(950, 380, 1.0), (2050, 500, 0.45), (3400, 700, 0.15)], 0.55, 0.55, 5.0,   9,     0.6,    0.06,   0.025, -1.0),
    "bassoon":    ([(470, 220, 1.0), (1150, 350, 0.55), (2400, 600, 0.18)], 0.35, 0.45, 4.8,   8,     0.7,    0.05,   0.030,  0.0),
}

def reed(name, midi):
    formants, fund, tilt, vr, vc, vs, attack, noise_amt, level = REEDS[name]
    n = int(RATE * SECONDS)
    t = np.arange(n) / RATE
    hi = np.clip((midi - 50) / 27, 0, 1)
    me = np.random.default_rng(sum(map(ord, name)) * 100 + midi)
    f0 = 440.0 * 2 ** ((midi - 69 + np.clip(me.normal(0, 2.0), -5, 5) / 100) / 12)
    wow = wow_of(t, me)
    vph = 2 * np.pi * np.cumsum((vr + 0.2 * me.normal()) * (1 + 0.05 * smooth_noise(n, 0.5, me))) / RATE + me.uniform(0, 6.28)
    vdepth = vc * (1 + 0.15 * me.normal()) * np.clip((t - vs - 0.3 * me.random()) / 0.8, 0, 1)
    start_c = -15 * (1 + 0.3 * me.random()) * np.exp(-t / 0.03)           # the reed biting into the note
    cents = start_c + vdepth * np.sin(vph) + 2.0 * smooth_noise(n, 0.7, me)
    phase = 2 * np.pi * np.cumsum(f0 * 2 ** (cents / 1200) * (1 + wow)) / RATE
    att = attack * (1 + 0.4 * (1 - hi)) * (0.85 + 0.3 * me.random())
    env = np.clip(t / att, 0, 1) ** 1.4 * (0.88 + 0.12 * np.clip(t / (0.7 + 0.5 * me.random()), 0, 1)) \
        - 0.06 * np.clip((t - 5.0) / 3.0, 0, 1)
    amp = env * (1 + 0.02 * smooth_noise(n, 4.0, me)) * (1 + 0.12 * np.clip(vdepth / 10, 0, 1) * np.sin(vph - 0.5))
    bright = np.clip(amp, 0, 1) ** 1.3                                    # the reed opens up as the note fills
    x = np.zeros(n)
    for k in range(1, 60):
        fk = k * f0
        if fk > 11000:
            break
        a = (fund if k == 1 else 1.0) / k ** (tilt + 0.25 * (1 - bright))
        a *= 0.05 + sum(g * np.exp(-((fk - c) / w) ** 2) for c, w, g in formants)   # the bore and bell
        x += a * np.sin(k * phase + me.uniform(0, 6.28)) * (1 + 0.04 * k ** 0.5 * smooth_noise(n, 12 + 2 * k, me))
    x = norm(x) * amp
    # the reed's own rasp, riding the note, and a little breath at the start
    rasp = norm(bandpass(me.standard_normal(n), formants[0][0], formants[1][0] * 2.5))
    x = x + noise_amt * rasp * (0.4 + 0.6 * amp) + 0.06 * rasp * np.exp(-t / 0.04) * np.clip(t / 0.005, 0, 1)
    if name == "bassoon":   # the long wooden bore: a woody honk low down, and the wing joint's hollow
        x = x + 0.25 * (1 - 0.5 * hi) * bandpass(x, 300, 650) + 0.10 * bandpass(x, 900, 1400)
    else:                   # the bulb bell: takes the edge off the oboe, a darker, covered middle
        x = x + 0.20 * bandpass(x, 700, 1200) - 0.10 * bandpass(x, 2800, 4500)
    x = lowpass(x, TOP[name] * (1 + 0.3 * hi), 2)
    b, a = butter(2, max(f0 * 0.5, 30) / (RATE / 2), btype="high")
    x = lfilter(b, a, x)
    return x, t, 10 ** ((level - 2.5 * (1 - hi) + me.normal(0, 0.5)) / 20)

MAKERS = {
    "altoflute": lambda m: flute("altoflute", m),
    "bassflute": lambda m: flute("bassflute", m),
    "contrabassflute": lambda m: flute("contrabassflute", m),
    "lowflutes": low_flutes,
    "coranglais": lambda m: reed("coranglais", m),
    "bassoon": lambda m: reed("bassoon", m),
}
NAMES = {"altoflute": "Alto Flute", "bassflute": "Bass Flute", "contrabassflute": "Contrabass Flute",
         "lowflutes": "Low Flutes", "coranglais": "Cor Anglais", "bassoon": "Bassoon"}

def note(name, midi):
    x, t, gain = MAKERS[name](midi)
    return tape(x, t, gain, top=TOP[name] + 1500)

if __name__ == "__main__":
    for name in sys.argv[1:] or list(MAKERS):
        out = os.path.join(ROOT, name)
        os.makedirs(out, exist_ok=True)
        for midi in range(43, 78):
            sf.write(os.path.join(out, f"{midi:03d}.wav"), note(name, midi).astype(np.float32), RATE, subtype="PCM_16")
        print("wrote", name)
