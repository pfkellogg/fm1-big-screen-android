package com.pfkellogg.fm1mirror;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The music behind Chords (ChordsPanel): keys and modes, the chords of a key, Roman numerals, voicings, chords that
 * match played notes, how a note sits with a chord, and a MIDI file of a progression. The same rules as the desktop
 * app's src/chords.rs, so both apps show the same chords. Pure: no Android.
 */
final class ChordTheory {
    private ChordTheory() {
    }

    static final String[] NOTE_NAMES = {"C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"};
    static final String[] MODE_NAMES = {"Major", "Minor", "Dorian", "Phrygian", "Lydian", "Mixolydian", "Locrian", "Harmonic minor"};
    static final int[][] MODES = {
            {0, 2, 4, 5, 7, 9, 11}, {0, 2, 3, 5, 7, 8, 10}, {0, 2, 3, 5, 7, 9, 10}, {0, 1, 3, 5, 7, 8, 10},
            {0, 2, 4, 6, 7, 9, 11}, {0, 2, 4, 5, 7, 9, 10}, {0, 1, 3, 5, 6, 8, 10}, {0, 2, 3, 5, 7, 8, 11},
    };

    static final int MAJOR = 0, MINOR = 1, OTHER = 2;

    private static final int[][] SHAPE_TONES = {
            {0, 4, 7}, {0, 3, 7}, {0, 3, 6}, {0, 4, 8},
            {0, 4, 7, 11}, {0, 4, 7, 10}, {0, 3, 7, 10}, {0, 3, 6, 10}, {0, 3, 6, 9}, {0, 3, 7, 11}, {0, 4, 8, 11},
            {0, 2, 7}, {0, 5, 7}, {0, 7}, {0, 4, 7, 14}, {0, 3, 7, 14},
    };
    private static final String[] SHAPE_NAME = {
            "", "m", "dim", "aug", "maj7", "7", "m7", "m7b5", "dim7", "m(maj7)", "maj7#5", "sus2", "sus4", "5", "add9", "m(add9)",
    };
    private static final int[] SHAPE_KIND = {
            MAJOR, MINOR, OTHER, OTHER, MAJOR, MAJOR, MINOR, OTHER, OTHER, MINOR, OTHER, OTHER, OTHER, OTHER, MAJOR, MINOR,
    };

    static final class Chord {
        final int root;
        final int[] tones;

        Chord(int root, int[] tones) {
            this.root = root;
            this.tones = tones;
        }

        private int shape() {
            for (int i = 0; i < SHAPE_TONES.length; i++) if (Arrays.equals(SHAPE_TONES[i], tones)) return i;
            return -1;
        }

        String suffix() {
            int s = shape();
            return s < 0 ? "?" : SHAPE_NAME[s];
        }

        String name() {
            return NOTE_NAMES[root] + suffix();
        }

        int kind() {
            int s = shape();
            return s < 0 ? OTHER : SHAPE_KIND[s];
        }

        int[] pcs() {
            int[] p = new int[tones.length];
            int n = 0;
            for (int t : tones) {
                int v = (root + t) % 12;
                boolean seen = false;
                for (int i = 0; i < n; i++) if (p[i] == v) seen = true;
                if (!seen) p[n++] = v;
            }
            return Arrays.copyOf(p, n);
        }

        boolean has(int pc) {
            for (int p : pcs()) if (p == pc) return true;
            return false;
        }

        /** Every note is in the key's scale. */
        boolean inKey(Key k) {
            int[] s = k.pcs();
            for (int p : pcs()) {
                boolean in = false;
                for (int x : s) if (x == p) in = true;
                if (!in) return false;
            }
            return true;
        }

        /** Roman numeral in the key ("ii", "V7", "bVII", "#iv°"), or "" when none fits. */
        String roman(Key k) {
            final String[] R = {"I", "II", "III", "IV", "V", "VI", "VII"};
            int off = (root + 12 - k.root) % 12;
            int[] scale = MODES[k.mode];
            int deg = indexOf(scale, off);
            String acc = "";
            if (deg < 0) {
                int below = indexOf(scale, (off + 11) % 12), above = indexOf(scale, (off + 1) % 12);
                if (below == 3) { deg = 3; acc = "#"; }
                else if (above >= 0) { deg = above; acc = "b"; }
                else return "";
            }
            String sfx = suffix();
            if (sfx.equals("sus2") || sfx.equals("sus4") || sfx.equals("5")) return acc + R[deg];
            boolean lower = kind() == MINOR || sfx.equals("dim") || sfx.equals("m7b5") || sfx.equals("dim7");
            String base = lower ? R[deg].toLowerCase() : R[deg];
            String tail;
            switch (sfx) {
                case "dim": tail = "°"; break;
                case "aug": tail = "+"; break;
                case "m7b5": tail = "ø7"; break;
                case "dim7": tail = "°7"; break;
                case "m": case "": tail = ""; break;
                case "m7": tail = "7"; break;
                default: tail = sfx;
            }
            return acc + base + tail;
        }

        /** MIDI notes: root position from about C3, turned `inversion` times, moved by `octave`, a low root with `bass`. */
        int[] voicing(int inversion, int octave, boolean bass) {
            int base = 48 + root + octave * 12;
            List<Integer> n = new ArrayList<>();
            for (int t : tones) n.add(base + t);
            int turns = Math.min(inversion, Math.max(0, n.size() - 1));
            for (int i = 0; i < turns; i++) {
                java.util.Collections.sort(n);
                n.add(n.remove(0) + 12);
            }
            java.util.Collections.sort(n);
            if (bass) n.add(0, base - 12);
            List<Integer> ok = new ArrayList<>();
            for (int v : n) if (v >= 0 && v < 128) ok.add(v);
            int[] r = new int[ok.size()];
            for (int i = 0; i < r.length; i++) r[i] = ok.get(i);
            return r;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Chord && ((Chord) o).root == root && Arrays.equals(((Chord) o).tones, tones);
        }

        @Override
        public int hashCode() {
            return root * 31 + Arrays.hashCode(tones);
        }
    }

    static final class Key {
        final int root, mode;

        Key(int root, int mode) {
            this.root = ((root % 12) + 12) % 12;
            this.mode = mode;
        }

        int[] pcs() {
            int[] p = new int[7];
            for (int i = 0; i < 7; i++) p[i] = (root + MODES[mode][i]) % 12;
            return p;
        }

        String name() {
            return NOTE_NAMES[root] + " " + MODE_NAMES[mode].toLowerCase();
        }

        /** Steps round the circle of fifths: +1 a fifth up, -1 a fifth down. */
        Key fifths(int steps) {
            return new Key(root + 7 * steps, mode);
        }

        /** The chord on scale step `deg` by stacking the scale's thirds: 3 notes a triad, 4 a seventh. */
        Chord stacked(int deg, int notes) {
            int[] s = MODES[mode];
            int[] t = new int[notes];
            for (int i = 0; i < notes; i++) t[i] = abs(s, deg + 2 * i) - abs(s, deg);
            return new Chord((root + s[deg]) % 12, t);
        }

        private static int abs(int[] s, int j) {
            return s[j % 7] + 12 * (j / 7);
        }

        static final String[] ROWS = {"Triads", "Sevenths", "Sus and power"};

        /** Rows of chords: triads, sevenths, then the sus and power chords on each step. */
        List<List<Chord>> palette() {
            List<List<Chord>> rows = new ArrayList<>();
            List<Chord> tri = new ArrayList<>(), sev = new ArrayList<>(), col = new ArrayList<>();
            for (int d = 0; d < 7; d++) {
                tri.add(stacked(d, 3));
                sev.add(stacked(d, 4));
            }
            for (int st : MODES[mode]) {
                int r = (root + st) % 12;
                for (int[] t : new int[][] {{0, 2, 7}, {0, 5, 7}, {0, 7}}) {
                    Chord c = new Chord(r, t);
                    if (c.inKey(this) || t.length == 2) col.add(c);
                }
            }
            rows.add(tri);
            rows.add(sev);
            rows.add(col);
            return rows;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key && ((Key) o).root == root && ((Key) o).mode == mode;
        }

        @Override
        public int hashCode() {
            return root * 31 + mode;
        }
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    /** Chords that hold the played notes best (every chord of 3+ notes on every root), the key's chords first on a tie. */
    static List<Chord> matches(int[] played, Key key, int n) {
        boolean[] in = new boolean[12];
        int count = 0;
        for (int p : played) if (!in[p % 12]) { in[p % 12] = true; count++; }
        List<Chord> out = new ArrayList<>();
        if (count == 0) return out;
        List<int[]> scored = new ArrayList<>();      // {score, root, shape}
        for (int root = 0; root < 12; root++)
            for (int s = 0; s < SHAPE_TONES.length; s++) {
                if (SHAPE_TONES[s].length < 3) continue;
                Chord c = new Chord(root, SHAPE_TONES[s]);
                int[] cp = c.pcs();
                int held = 0;
                for (int p : cp) if (in[p]) held++;
                if (held == 0) continue;
                int missing = count - held, extra = cp.length - held;
                int score = held * 10 - missing * 12 - extra * 3 + (in[root] ? 2 : 0) + (c.inKey(key) ? 4 : 0);
                scored.add(new int[] {score, root, s});
            }
        // stable sort, best first (the same order as the desktop's)
        java.util.Collections.sort(scored, (a, b) -> b[0] - a[0]);
        for (int i = 0; i < Math.min(n, scored.size()); i++) out.add(new Chord(scored.get(i)[1], SHAPE_TONES[scored.get(i)[2]]));
        return out;
    }

    static final int ROOT = 0, CHORD_TONE = 1, IN_KEY = 2, OUTSIDE = 3;

    /** How a played note sits with the chord: its root, a chord note, a note of the key, or outside the key. */
    static int role(int note, Chord chord, Key key) {
        int p = note % 12;
        if (chord != null) {
            if (p == chord.root) return ROOT;
            if (chord.has(p)) return CHORD_TONE;
        }
        return indexOf(key.pcs(), p) >= 0 ? IN_KEY : OUTSIDE;
    }

    static final class Step {
        final Chord chord;
        int beats;

        Step(Chord chord, int beats) {
            this.chord = chord;
            this.beats = beats;
        }
    }

    /** A standard MIDI file (format 0, 480 ticks a beat): each chord held its beats. */
    static byte[] midiFile(List<Step> steps, int bpm, int inversion, int octave, boolean bass) {
        ByteArrayOutputStream tr = new ByteArrayOutputStream();
        int us = 60_000_000 / Math.max(1, bpm);
        write(tr, 0x00, 0xFF, 0x51, 0x03, us >> 16, us >> 8, us);
        write(tr, 0x00, 0xFF, 0x03, 0x06);
        for (char ch : "Chords".toCharArray()) tr.write(ch);
        for (Step s : steps) {
            int[] notes = s.chord.voicing(inversion, octave, bass);
            for (int v : notes) { vlq(tr, 0); write(tr, 0x90, v, 96); }
            for (int i = 0; i < notes.length; i++) { vlq(tr, i == 0 ? s.beats * 480 : 0); write(tr, 0x80, notes[i], 0); }
        }
        write(tr, 0x00, 0xFF, 0x2F, 0x00);
        byte[] t = tr.toByteArray();
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        for (char ch : "MThd".toCharArray()) f.write(ch);
        write(f, 0, 0, 0, 6, 0, 0, 0, 1, 0x01, 0xE0);
        for (char ch : "MTrk".toCharArray()) f.write(ch);
        write(f, t.length >> 24, t.length >> 16, t.length >> 8, t.length);
        f.write(t, 0, t.length);
        return f.toByteArray();
    }

    private static void write(ByteArrayOutputStream o, int... b) {
        for (int x : b) o.write(x & 0xFF);
    }

    private static void vlq(ByteArrayOutputStream o, int v) {
        int[] b = new int[5];
        int n = 0;
        b[n++] = v & 0x7F;
        v >>>= 7;
        while (v > 0) { b[n++] = 0x80 | (v & 0x7F); v >>>= 7; }
        for (int i = n - 1; i >= 0; i--) o.write(b[i]);
    }
}
