package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Band: a backing band for the Chords progression, the desktop app's src/band.rs on Android (as Mingus's Backing Track
 * Generator and Virtual Drummer). Drums and a base line play on this device (Rich: the General MIDI synth with the
 * GeneralUser GS SoundFont), the chords on the FM-1 itself (or on this device's piano), in a style: Rock, Pop, Funk,
 * Swing, Bossa, Latin, Reggae, Ballad, My groove (a 16-step drum grid of your own) or Euclid (each drum's hits spread
 * round a circle). A sequencer thread keeps time, placing the synth's notes to the sample in the audio loop and
 * sending the FM-1's when they're heard (the audio's own clock says when that is), moved by the FM-1 timing slider.
 * The pattern tables are the desktop's: keep the two the same.
 */
final class Band {
    static final String[] STYLES = {"Rock", "Pop", "Funk", "Swing", "Bossa", "Latin", "Reggae", "Ballad", "My groove", "Euclid"};
    static final int ON_FM1 = 0, ON_PIANO = 1, ON_OFF = 2;

    // ---------------------------------------------------------------- the styles (src/band.rs)

    private static final int KICK = 36, SNARE = 38, STICK = 37, CLAP = 39, HAT = 42, PEDAL = 44, OPEN = 46, RIDE = 51,
            SHAKER = 70, BELL = 56, CLAVE = 75, CONGA_HI = 62, CONGA_LO = 64;

    /** A style: drum lines (GM note and 16 steps: 'X' accent, 'x' hit, 'o' ghost, '.' rest); base notes (step, length
     *  in 16ths, tone: 'R' root, '5' fifth, '8' octave, '3' third, 'A' a step towards the next chord's root, 'L' a note
     *  of the scale above the root); the chord's hits (step, length); held chords strike again on every chord change. */
    private static final class Style {
        final int[] drumNotes;
        final String[] drumSteps;
        final int[][] bass;        // {step, length, tone}
        final int[][] comp;        // {step, length}
        final boolean held, swing;
        final int bassProgram;

        Style(Object[] drums, int[][] bass, int[][] comp, boolean held, boolean swing, int bassProgram) {
            drumNotes = new int[drums.length / 2];
            drumSteps = new String[drums.length / 2];
            for (int i = 0; i < drumNotes.length; i++) {
                drumNotes[i] = (Integer) drums[2 * i];
                drumSteps[i] = (String) drums[2 * i + 1];
            }
            this.bass = bass;
            this.comp = comp;
            this.held = held;
            this.swing = swing;
            this.bassProgram = bassProgram;
        }
    }

    private static final Style ROCK = new Style(
            new Object[] {KICK, "x.......x.x.....", SNARE, "....X.......X...", HAT, "x.x.x.x.x.x.x.x."},
            new int[][] {{0, 2, 'R'}, {2, 2, 'R'}, {4, 2, 'R'}, {6, 2, 'R'}, {8, 2, 'R'}, {10, 2, 'R'}, {12, 2, '5'}, {14, 2, 'A'}},
            new int[][] {{0, 7}, {8, 7}}, true, false, 33);
    private static final Style POP = new Style(
            new Object[] {KICK, "x.....x...x.....", SNARE, "....X.......X...", HAT, "xoxoxoxoxoxoxoxo"},
            new int[][] {{0, 6, 'R'}, {6, 2, 'R'}, {8, 4, '5'}, {12, 2, '8'}, {14, 2, 'A'}},
            new int[][] {{0, 6}, {6, 2}, {8, 8}}, true, false, 33);
    private static final Style FUNK = new Style(
            new Object[] {KICK, "x..x..x...x..x..", SNARE, "....X..o.o..X..o", HAT, "xxxxxxxXxxxxxxxX", OPEN, "...............x"},
            new int[][] {{0, 2, 'R'}, {3, 1, 'R'}, {6, 2, '8'}, {7, 1, '5'}, {10, 2, 'R'}, {13, 1, '3'}, {14, 2, 'A'}},
            new int[][] {{2, 1}, {6, 1}, {10, 1}, {13, 1}}, false, false, 36);
    private static final Style SWING = new Style(
            new Object[] {RIDE, "x...x.x.x...x.x.", PEDAL, "....x.......x...", KICK, "o...o...o...o..."},
            new int[][] {{0, 4, 'R'}, {4, 4, '3'}, {8, 4, '5'}, {12, 4, 'A'}},
            new int[][] {{0, 3}, {6, 2}}, false, true, 32);
    private static final Style BOSSA = new Style(
            new Object[] {STICK, "x..x..x...x..x..", KICK, "x..xx..xx..xx..x", HAT, "o.o.o.o.o.o.o.o.", SHAKER, "xoxoxoxoxoxoxoxo"},
            new int[][] {{0, 3, 'R'}, {3, 5, '5'}, {8, 3, 'R'}, {11, 5, '5'}},
            new int[][] {{0, 2}, {3, 2}, {6, 2}, {10, 2}, {13, 2}}, false, false, 32);
    private static final Style LATIN = new Style(
            new Object[] {BELL, "x...x...x...x...", CLAVE, "x..x..x...x.x...", CONGA_HI, "..x...xx..x...xx", CONGA_LO, "......x.......x.", KICK, "......x.......x."},
            new int[][] {{6, 6, 'R'}, {12, 4, '5'}},
            new int[][] {{0, 1}, {2, 1}, {5, 1}, {7, 1}, {8, 1}, {10, 1}, {13, 1}, {15, 1}}, false, false, 33);
    private static final Style REGGAE = new Style(
            new Object[] {KICK, "........x.......", STICK, "........x.......", HAT, "..x...x...x...x."},
            new int[][] {{0, 4, 'R'}, {6, 2, '8'}, {10, 2, '5'}, {12, 4, 'R'}},
            new int[][] {{4, 1}, {12, 1}}, false, false, 33);
    private static final Style BALLAD = new Style(
            new Object[] {KICK, "o.......o.......", STICK, "....x.......x...", HAT, "o.o.o.o.o.o.o.o."},
            new int[][] {{0, 8, 'R'}, {8, 8, '5'}},
            new int[][] {{0, 16}}, true, false, 32);

    /** My groove plays Rock's base and chords, Euclid Pop's (as on the desktop). */
    private static Style style(int i) {
        Style[] all = {ROCK, POP, FUNK, SWING, BOSSA, LATIN, REGGAE, BALLAD, ROCK, POP};
        return all[Math.max(0, Math.min(9, i))];
    }

    /** My groove's instruments (rows of the grid), and Euclid's. */
    static final String[] GROOVE_NAMES = {"Kick", "Snare", "Clap", "Hat", "Open hat", "Ride"};
    static final int[] GROOVE_NOTES = {KICK, SNARE, CLAP, HAT, OPEN, RIDE};

    static int vel(char c) {
        return c == 'X' ? 118 : c == 'x' ? 96 : c == 'o' ? 52 : 0;
    }

    static int[][] defaultGroove() {
        String[] rows = {"x.....x...x.....", "....X.......X...", "................", "x.x.x.x.x.x.x.x.", "..............x.", "................"};
        int[][] g = new int[6][16];
        for (int r = 0; r < 6; r++) for (int i = 0; i < 16; i++) g[r][i] = vel(rows[r].charAt(i));
        return g;
    }

    static int[][] defaultEuclid() {
        return new int[][] {{5, 0}, {2, 4}, {0, 0}, {11, 0}, {3, 2}, {0, 0}};
    }

    /** A Euclidean rhythm (Toussaint): `hits` spread as evenly as they go over 16 steps, turned `rotate` steps. */
    static boolean[] euclid(int hits, int rotate) {
        int k = Math.max(0, Math.min(16, hits));
        boolean[] a = new boolean[16];
        for (int i = 0; i < 16; i++) a[i] = k > 0 && ((i + rotate) * k) % 16 < k;
        return a;
    }

    /** The base note for a tone of the chord (E1..D#2 for the root). */
    static int bassNote(ChordTheory.Chord c, ChordTheory.Chord next, char tone) {
        int r = 28 + (c.root + 12 - 4) % 12;
        int n;
        switch (tone) {
            case '5': {
                int f = 7;
                for (int t : c.tones) if (t == 7 || t == 6 || t == 8) { f = t; break; }
                n = r + f;
                break;
            }
            case '8': n = r + 12; break;
            case '3': n = r + (c.tones.length > 1 ? c.tones[1] : 4); break;
            case 'L': n = r + 2; break;
            case 'A': {
                int nr = 28 + (next.root + 12 - 4) % 12;
                n = nr == r ? r + 7 : nr > r ? nr - 1 : nr + 1;
                break;
            }
            default: n = r;
        }
        return Math.max(24, Math.min(60, n));
    }

    private static int sixteenths(List<ChordTheory.Step> steps) {
        int t = 0;
        for (ChordTheory.Step s : steps) t += s.beats * 4;
        return t;
    }

    /** The step sounding at 16th `k` (looping), or -1 with no progression. */
    private static int chordAt(List<ChordTheory.Step> steps, long k) {
        long total = sixteenths(steps);
        if (total == 0) return -1;
        long kk = k % total;
        for (int i = 0; i < steps.size(); i++) {
            long len = steps.get(i).beats * 4L;
            if (kk < len) return i;
            kk -= len;
        }
        return -1;
    }

    /** True when 16th `k` is the first of its chord. */
    private static boolean changeAt(List<ChordTheory.Step> steps, long k) {
        long total = sixteenths(steps);
        if (total == 0) return false;
        long kk = k % total;
        for (ChordTheory.Step s : steps) {
            long len = s.beats * 4L;
            if (kk < len) return kk == 0;
            kk -= len;
        }
        return false;
    }

    /** What the band plays: the screen copies it every quarter second; the sequencer reads it on each beat. */
    private static final class Song {
        List<ChordTheory.Step> steps = new ArrayList<>();
        int bpm = 90, inversion, octave, style, chords = ON_FM1, fm1Delay = 25;
        boolean drums = true, bass = true;
        int[][] groove = defaultGroove(), euclid = defaultEuclid();
    }

    // ---------------------------------------------------------------- the band itself

    private final Context ctx;
    private final ChordsPanel cp;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();

    // the screen's choices (on the screen's thread)
    private int styleIx, chordsOn = ON_FM1, delay = 25;
    private boolean drums = true, bass = true, countIn = true;
    private final int[][] groove = defaultGroove(), euclidSet = defaultEuclid();
    private final int[] volumes = {100, 100, 90};   // drums, base, piano (0..127)

    private volatile Song song = new Song();
    private volatile boolean playing;
    private volatile int run;         // each Play's number: a sequencer still letting go of the last one stops itself
    private Rich rich;                // used by the audio thread only, once open
    private Audio audio;              // the sound out, while it plays (guarded by lock)
    private int bandStep = -1;

    // the view
    private LinearLayout box, grooveBox, euclidBox;
    private Button playButton;
    private final List<Button> styleButtons = new ArrayList<>(), chordButtons = new ArrayList<>();
    private TextView error, delayLabel;
    private Button getRich;
    private boolean ticking;

    Band(Context ctx, ChordsPanel cp) {
        this.ctx = ctx.getApplicationContext();
        this.cp = cp;
    }

    boolean playing() {
        return playing;
    }

    private String tr(String s) {
        return cp.tr(s);
    }

    // ---------------------------------------------------------------- the view (as the desktop's band_ui)

    View view() {
        if (box != null) return box;
        box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(cp.heading(tr("Band")));

        Cards.Flow styles = new Cards.Flow(ctx);
        for (int i = 0; i < STYLES.length; i++) {
            final int k = i;
            Button b = cp.small(tr(STYLES[i]), v -> { styleIx = k; refresh(); }, null);
            styleButtons.add(b);
            styles.addView(b);
        }
        box.addView(styles);

        LinearLayout play = cp.row();
        playButton = cp.small("\u25B6 " + tr("Play with the band"), v -> { if (playing) stop(); else start(); },
                tr("Drums and base on this device, the chords on the FM-1: play along on the FM-1's keys"));
        play.addView(playButton);
        box.addView(play);
        // what stops the band, right under its button (a message further down goes unseen)
        error = cp.text("", 13, 0xffffc428);
        error.setVisibility(View.GONE);
        box.addView(error);
        getRich = cp.small(tr("Download the Rich sounds (32 MB)"), v -> cp.host.getRich(() -> { showError(null); start(); }), null);
        getRich.setVisibility(View.GONE);
        LinearLayout gr = cp.row();
        gr.addView(getRich);
        box.addView(gr);

        Cards.Flow what = new Cards.Flow(ctx);
        what.addView(cp.check(tr("Drums"), drums, on -> { drums = on; snap(); }));
        android.view.View bassBox = cp.check(tr("Bass"), bass, on -> { bass = on; snap(); });
        bassBox.setContentDescription(tr("Base"));   // (written Bass; spoken "base", as the instrument, not the fish)
        what.addView(bassBox);
        TextView chordsOnLabel = cp.text(tr("Chords on"), 16, 0xffd0d0d0);
        chordsOnLabel.setPadding(cp.dp(16), cp.dp(10), cp.dp(4), 0);   // (apart from the Bass box, level with the buttons)
        what.addView(chordsOnLabel);
        String[] places = {"FM-1", "Piano", "Off"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            Button b = cp.small(tr(places[i]), v -> { chordsOn = k; refresh(); }, null);
            chordButtons.add(b);
            what.addView(b);
        }
        android.widget.CheckBox ci = cp.check(tr("Count in"), countIn, on -> countIn = on);
        ci.setContentDescription(tr("Count in") + ". " + tr("One bar of sticks before the band starts"));
        what.addView(ci);
        box.addView(what);

        LinearLayout levels = cp.row();
        String[] names = {"Drums", "Bass", "Piano"};
        String[] said = {"Drums", "Base", "Piano"};   // (spoken: "base", the instrument)
        for (int i = 0; i < 3; i++) {
            final int k = i;
            levels.addView(cp.text(tr(names[i]), 13, 0xffd0d0d0));
            SeekBar s = new SeekBar(ctx);
            ProLook.slider(s, ctx.getResources().getDisplayMetrics().density);
            s.setMax(127);
            s.setProgress(volumes[i]);
            s.setContentDescription(tr(said[i]));
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar b, int p, boolean user) { setVolume(k, p); }
                @Override public void onStartTrackingTouch(SeekBar b) {}
                @Override public void onStopTrackingTouch(SeekBar b) {}
            });
            levels.addView(s, new LinearLayout.LayoutParams(0, cp.dp(40), 1f));
        }
        box.addView(levels);

        LinearLayout timing = cp.row();
        TextView tl = cp.text(tr("FM-1 timing"), 13, 0xffd0d0d0);
        tl.setContentDescription(tr("FM-1 timing") + ". " + tr("If the FM-1's chords sound early or late against the drums, move this"));
        timing.addView(tl);
        SeekBar d = new SeekBar(ctx);
        ProLook.slider(d, ctx.getResources().getDisplayMetrics().density);
        d.setMax(300);
        d.setProgress(delay + 150);
        d.setContentDescription(tr("FM-1 timing"));
        delayLabel = cp.text("", 13, Color.WHITE);
        d.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) { delay = p - 150; showDelay(); snap(); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        timing.addView(d, new LinearLayout.LayoutParams(0, cp.dp(40), 1f));
        timing.addView(delayLabel);
        showDelay();
        box.addView(timing);

        grooveBox = new LinearLayout(ctx);
        grooveBox.setOrientation(LinearLayout.VERTICAL);
        grooveBox.addView(cp.text(tr("My groove: tap a step to add a hit, again for an accent, again to clear"), 13, 0xffaaaaaa));
        grooveBox.addView(new Grid(ctx), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cp.dp(6 * 30)));
        box.addView(grooveBox);

        euclidBox = new LinearLayout(ctx);
        euclidBox.setOrientation(LinearLayout.VERTICAL);
        euclidBox.addView(cp.text(tr("Euclid: each drum's hits spread as evenly as they go round a circle of 16 steps; turn the circle to move the accent"), 13, 0xffaaaaaa));
        for (int line = 0; line < 3; line++) {
            LinearLayout r = cp.row();
            for (int row = line * 2; row < line * 2 + 2; row++) r.addView(euclidCell(row), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            euclidBox.addView(r);
        }
        box.addView(euclidBox);


        box.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { if (!ticking) { ticking = true; main.post(tick); } }
            @Override public void onViewDetachedFromWindow(View v) { ticking = false; main.removeCallbacks(tick); }
        });
        refresh();
        return box;
    }

    private View euclidCell(int row) {
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        Circle circle = new Circle(ctx, row);
        cell.addView(circle, new LinearLayout.LayoutParams(cp.dp(72), cp.dp(72)));
        LinearLayout r = cp.row();
        r.addView(cp.text(tr(GROOVE_NAMES[row]), 13, Color.WHITE));
        r.addView(cp.small("\u2212", v -> { euclidSet[row][0] = Math.max(0, euclidSet[row][0] - 1); circle.changed(); }, tr(GROOVE_NAMES[row]) + ": " + tr("fewer hits")));
        r.addView(cp.small("+", v -> { euclidSet[row][0] = Math.min(16, euclidSet[row][0] + 1); circle.changed(); }, tr(GROOVE_NAMES[row]) + ": " + tr("more hits")));
        r.addView(cp.small("\u21BB", v -> { euclidSet[row][1] = (euclidSet[row][1] + 1) % 16; circle.changed(); }, tr("Turn the pattern one step")));
        cell.addView(r);
        return cell;
    }

    private void showDelay() {
        if (delayLabel != null) delayLabel.setText((delay > 0 ? "+" : "") + delay + " ms");
    }

    private void refresh() {
        if (box == null) return;
        for (int i = 0; i < styleButtons.size(); i++) styleButtons.get(i).setTextColor(i == styleIx ? ChordsPanel.GOLD : Color.WHITE);
        for (int i = 0; i < chordButtons.size(); i++) chordButtons.get(i).setTextColor(i == chordsOn ? ChordsPanel.GOLD : Color.WHITE);
        grooveBox.setVisibility(styleIx == 8 ? View.VISIBLE : View.GONE);
        euclidBox.setVisibility(styleIx == 9 ? View.VISIBLE : View.GONE);
        boolean can = playing || !cp.steps().isEmpty() || styleIx >= 8;
        playButton.setText(playing ? "\u25A0 " + tr("Stop the band") : "\u25B6 " + tr("Play with the band"));
        playButton.setEnabled(can);
        playButton.setAlpha(can ? 1f : 0.45f);
        snap();
    }

    private void showError(String e) {
        if (error == null) return;
        error.setText(e == null ? "" : e);
        error.setVisibility(e == null ? View.GONE : View.VISIBLE);
        if (getRich != null) getRich.setVisibility(e != null && !Rich.downloaded(ctx) && Rich.supported() ? View.VISIBLE : View.GONE);
    }

    /** The progression and the choices, copied for the sequencer (on the screen's thread). */
    private void snap() {
        Song s = new Song();
        s.steps = cp.steps();
        s.bpm = cp.bpm();
        s.inversion = cp.inversion();
        s.octave = cp.octave();
        s.style = styleIx;
        s.drums = drums;
        s.bass = bass;
        s.chords = chordsOn;
        s.fm1Delay = delay;
        for (int r = 0; r < 6; r++) {
            s.groove[r] = groove[r].clone();
            s.euclid[r] = euclidSet[r].clone();
        }
        song = s;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!ticking) return;
            refresh();
            main.postDelayed(this, 250);
        }
    };

    private void setVolume(int i, int v) {
        volumes[i] = v;
        Audio a;
        synchronized (lock) { a = audio; }
        if (a != null) a.send(0, 0xB0 | new int[] {9, 1, 0}[i], 7, v);
    }

    // ---------------------------------------------------------------- play and stop

    private void start() {
        if (playing) return;
        snap();
        Song s = song;
        if (s.steps.isEmpty() && s.style < 8) return;
        boolean wants = s.drums || s.bass || s.chords == ON_PIANO;
        if (wants && !Rich.downloaded(ctx)) {
            showError(tr("The drums and base need the Rich sounds (GeneralUser GS): Sound menu > Rich > Download."));
            return;
        }
        boolean synth = wants || (countIn && Rich.downloaded(ctx));
        boolean sticks = countIn && synth;
        showError(null);
        playing = true;
        final int me = ++run;
        refresh();
        new Thread(() -> {
            Clock clock;
            if (synth) {
                clock = openAudio();
                if (clock == null) {
                    playing = false;
                    main.post(() -> { showError(tr("The synth didn't start")); refresh(); });
                    return;
                }
            } else {
                clock = new Quiet(Mellotron.outRate(ctx));
            }
            if (playing && run == me) sequencer(clock, sticks, me);
            else if (clock instanceof Audio) ((Audio) clock).letRing();
        }, "Band").start();
    }

    /** Stops the band: every note let go, the FM-1's too. */
    void stop() {
        playing = false;
        main.post(this::refresh);
    }

    /** Rich (the SoundFont read: ~1 s, off the screen's thread) and the sound out, running. */
    private Audio openAudio() {
        synchronized (lock) {
            if (rich == null) rich = Rich.open(ctx, Mellotron.outRate(ctx));
            if (rich == null) return null;
            main.removeCallbacks(closeRich);
            if (audio == null) {
                audio = new Audio(Mellotron.outRate(ctx));
                for (int i = 0; i < 3; i++) audio.send(0, 0xB0 | new int[] {9, 1, 0}[i], 7, volumes[i]);
                audio.start();
            }
            audio.keep();
            return audio;
        }
    }

    /** A minute after the band last played, the SoundFont's 32 MB go back. */
    private final Runnable closeRich = () -> {
        synchronized (lock) {
            if (audio == null && rich != null && !playing) {
                rich.close();
                rich = null;
            }
        }
    };

    // ---------------------------------------------------------------- the clock and the sound

    /** Where the band's time comes from: the audio's own samples, or (no synth) the device's clock at that rate. */
    private interface Clock {
        int rate();
        /** The sample being made now. */
        long now();
        /** When (System.nanoTime) sample `s` is heard. */
        long heard(long s);
        /** A message for the synth at sample `at` (0: at once). */
        void send(long at, int status, int d1, int d2);
    }

    /** No synth: the chords on the FM-1 alone, on the device's clock. */
    private static final class Quiet implements Clock {
        final int rate;
        final long t0 = System.nanoTime();

        Quiet(int rate) {
            this.rate = rate;
        }

        @Override public int rate() { return rate; }
        @Override public long now() { return (System.nanoTime() - t0) * rate / 1_000_000_000L; }
        @Override public long heard(long s) { return t0 + s * 1_000_000_000L / rate; }
        @Override public void send(long at, int status, int d1, int d2) {}
    }

    /** A synth message due at a sample (seq keeps the order of ones due together: a note's off before its next on). */
    private static final class Ev implements Comparable<Ev> {
        final long at, seq;
        final int status, d1, d2;

        Ev(long at, long seq, int status, int d1, int d2) {
            this.at = at;
            this.seq = seq;
            this.status = status;
            this.d1 = d1;
            this.d2 = d2;
        }

        @Override public int compareTo(Ev o) {
            return at != o.at ? Long.compare(at, o.at) : Long.compare(seq, o.seq);
        }
    }

    /** The sound out: Rich rendered in blocks, each message placed at its sample, as Mellotron's player does it (the
     *  device's own rate, low latency, audio priority). It rings on two seconds after the band stops, then closes. */
    private final class Audio extends Thread implements Clock {
        static final int BLOCK = 256;
        final int rate;
        final PriorityQueue<Ev> queue = new PriorityQueue<>();
        long seq;
        volatile long made;                                   // samples made so far
        volatile long[] anchor = {0, System.nanoTime()};      // {sample, nanoTime it's heard}
        long until = Long.MAX_VALUE;                          // (guarded by lock) samples to make before closing

        Audio(int rate) {
            super("Band sound");
            this.rate = rate;
        }

        @Override public int rate() { return rate; }
        @Override public long now() { return made; }

        @Override public long heard(long s) {
            long[] a = anchor;
            return a[1] + (s - a[0]) * 1_000_000_000L / rate;
        }

        @Override public void send(long at, int status, int d1, int d2) {
            synchronized (queue) { queue.add(new Ev(at, seq++, status, d1, d2)); }
        }

        void keep() { until = Long.MAX_VALUE; }

        void letRing() {
            synchronized (lock) { if (!playing) until = made + 2L * rate; }
        }

        private AudioTrack track() {
            int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            int size = Math.max(4 * min, BLOCK * 32);
            AudioTrack t;
            if (Build.VERSION.SDK_INT >= 26) {
                t = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STREAM)
                        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
            } else {
                t = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT, size, AudioTrack.MODE_STREAM);
            }
            AudioDeviceInfo own = Mellotron.ownOutput(ctx);
            if (own != null) t.setPreferredDevice(own);
            return t;
        }

        @Override public void run() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
            AudioTrack track = track();
            track.play();
            float[] mix = new float[BLOCK], part = new float[BLOCK];
            short[] st = new short[2 * BLOCK];
            AudioTimestamp ts = new AudioTimestamp();
            long nextStamp = 0;
            try {
                while (true) {
                    synchronized (lock) {
                        if (made >= until) {
                            audio = null;
                            main.postDelayed(closeRich, 60_000);
                            break;
                        }
                    }
                    long from = made;
                    int done = 0;
                    while (true) {
                        Ev e;
                        synchronized (queue) {
                            e = queue.peek();
                            if (e != null && e.at < from + BLOCK) queue.poll();
                            else e = null;
                        }
                        int upto = e == null ? BLOCK : (int) Math.max(done, Math.min(BLOCK, e.at - from));
                        if (upto > done) {
                            rich.render(part, upto - done);
                            System.arraycopy(part, 0, mix, done, upto - done);
                            done = upto;
                        }
                        if (e == null) break;
                        rich.midi(e.status, e.d1, e.d2);
                    }
                    for (int k = 0; k < BLOCK; k++) {
                        // half Rich's level: the desktop's band plays the synth at 3, Rich's own sounds at 6
                        float v = mix[k] * 0.5f;
                        short sv = (short) ((v > 1f ? 1f : v < -1f ? -1f : v) * 32767);
                        st[2 * k] = sv;
                        st[2 * k + 1] = sv;
                    }
                    made = from + BLOCK;
                    track.write(st, 0, 2 * BLOCK);
                    // when the samples are heard: the track's own timestamp (or, until it has one, where it is now)
                    long now = System.nanoTime();
                    if (now > nextStamp) {
                        nextStamp = now + 50_000_000L;
                        if (Build.VERSION.SDK_INT >= 19 && track.getTimestamp(ts) && ts.nanoTime > 0) {
                            anchor = new long[] {ts.framePosition, ts.nanoTime};
                        } else {
                            anchor = new long[] {track.getPlaybackHeadPosition() & 0xffffffffL, now};
                        }
                    }
                }
            } finally {
                try { track.stop(); } catch (IllegalStateException ignored) {}
                track.release();
            }
        }
    }

    // ---------------------------------------------------------------- the sequencer (src/band.rs: sequencer)

    /** A note to let go: the 16th it ends on, its channel, the note, and whether it's on the FM-1. */
    private static final class Off {
        final long end;
        final int ch, note;
        final boolean fm1;

        Off(long end, int ch, int note, boolean fm1) {
            this.end = end;
            this.ch = ch;
            this.note = note;
            this.fm1 = fm1;
        }
    }

    private void sendFm1(int[] m) {
        cp.host.bandMidi(new byte[] {(byte) m[0], (byte) m[1], (byte) m[2]});
    }

    private void at(int i) {
        if (i == bandStep) return;
        bandStep = i;
        main.post(() -> cp.bandAt(i));
    }

    private void drums(Clock q, Song song, Style st, int s, long at) {
        if (!song.drums) return;
        if (song.style == 8) {
            for (int row = 0; row < 6; row++) {
                int v = song.groove[row][s];
                if (v > 0) q.send(at, 0x99, GROOVE_NOTES[row], v);
            }
        } else if (song.style == 9) {
            for (int row = 0; row < 6; row++) {
                boolean[] pat = euclid(song.euclid[row][0], song.euclid[row][1]);
                // the first hit of the pattern a little louder, so its shape is heard
                int first = -1;
                for (int i = 0; i < 16; i++) if (pat[i]) { first = i; break; }
                if (pat[s]) q.send(at, 0x99, GROOVE_NOTES[row], first == s ? 112 : 90);
            }
        } else {
            for (int i = 0; i < st.drumNotes.length; i++) {
                int v = vel(st.drumSteps[i].charAt(s));
                if (v > 0) q.send(at, 0x99, st.drumNotes[i], v);
            }
        }
    }

    private void sequencer(Clock q, boolean countIn, int me) {
        final int rate = q.rate();
        final long ahead = rate * 60L / 1000;                        // 60 ms ahead
        final long start = q.now() + rate * 120L / 1000;
        // the FM-1's messages: {nanoTime due, seq, status, note, velocity}, sent when due
        List<long[]> fm1 = new ArrayList<>();
        long fseq = 0;
        List<Off> offs = new ArrayList<>();
        int progSet = -1;
        long lead = countIn ? 16 : 0;
        long k = 0;                                                  // the next 16th to schedule
        Song song = this.song;
        double tk = start;                                           // its sample without swing
        while (playing && run == me) {
            long nowNs = System.nanoTime();
            // the FM-1's notes, when due (in time order; the same time keeps the order they were put in)
            fm1.sort((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
            while (!fm1.isEmpty() && fm1.get(0)[0] <= nowNs) {
                long[] m = fm1.remove(0);
                sendFm1(new int[] {(int) m[2], (int) m[3], (int) m[4]});
            }
            if (tk > q.now() + ahead) {
                try { Thread.sleep(1); } catch (InterruptedException e) { break; }
                continue;
            }
            if (k % 4 == 0) song = this.song;                        // tempo and choices take effect on the beat
            double sixteenth = rate * 60.0 / Math.max(20, song.bpm) / 4.0;
            Style st = style(song.style);
            int s = (int) (k % 16);
            double swingOff = st.swing && s % 4 == 2 ? sixteenth * 0.66 : 0;
            long at = (long) (tk + swingOff);
            long fm1At = q.heard(at) + song.fm1Delay * 1_000_000L;
            // notes ending now
            for (int i = 0; i < offs.size(); ) {
                Off o = offs.get(i);
                if (o.end <= k) {
                    if (o.fm1) fm1.add(new long[] {fm1At, fseq++, 0x80, o.note, 0});
                    else q.send(at, 0x80 | o.ch, o.note, 0);
                    offs.remove(i);
                } else i++;
            }
            List<ChordTheory.Step> steps = song.steps;
            int idx = k < lead ? -1 : chordAt(steps, k - lead);
            if (k < lead) {
                if (k % 4 == 0) q.send(at, 0x99, STICK, k == 0 ? 110 : 80);
            } else if (idx >= 0) {
                ChordTheory.Chord chord = steps.get(idx).chord, next = steps.get((idx + 1) % steps.size()).chord;
                boolean change = changeAt(steps, k - lead);
                at(idx);
                if (progSet != st.bassProgram) {
                    progSet = st.bassProgram;
                    q.send(at, 0xC1, st.bassProgram, 0);
                    q.send(at, 0xC0, 0, 0);
                }
                drums(q, song, st, s, at);
                if (song.bass) {
                    for (int[] b : st.bass) {
                        if (b[0] == s) {
                            int n = bassNote(chord, next, (char) b[2]);
                            q.send(at, 0x91, n, b[0] == 0 ? 104 : 90);
                            offs.add(new Off(k + b[1], 1, n, false));
                        }
                    }
                }
                if (song.chords != ON_OFF) {
                    int len = -1;
                    for (int[] c : st.comp) if (c[0] == s) { len = c[1]; break; }
                    if (len < 0 && change && st.held) len = 8;
                    if (len > 0) {
                        // a chord's notes never outlast the chord
                        long total = Math.max(1, sixteenths(steps));
                        long kk = (k - lead) % total, left = 0;
                        for (ChordTheory.Step st2 : steps) {
                            long l = st2.beats * 4L;
                            if (kk < l) { left = l - kk; break; }
                            kk -= l;
                        }
                        long ln = Math.min(len, Math.max(1, left));
                        // what's still sounding from the last chord stops first
                        for (int i = 0; i < offs.size(); ) {
                            Off o = offs.get(i);
                            if (o.ch == 0) {
                                if (o.fm1) fm1.add(new long[] {fm1At, fseq++, 0x80, o.note, 0});
                                else q.send(at, 0x80, o.note, 0);
                                offs.remove(i);
                            } else i++;
                        }
                        for (int n : chord.voicing(song.inversion, song.octave, false)) {
                            if (song.chords == ON_FM1) {
                                fm1.add(new long[] {fm1At, fseq++, 0x90, n, 92});
                                offs.add(new Off(k + ln, 0, n, true));
                            } else {
                                q.send(at, 0x90, n, 84);
                                offs.add(new Off(k + ln, 0, n, false));
                            }
                        }
                    }
                }
            } else {
                // no progression: the drums alone (My groove and Euclid too: the desktop's left them silent)
                drums(q, song, st, s, at);
            }
            k++;
            tk += sixteenth;
        }
        // stopped: let go of everything
        for (Off o : offs) {
            if (o.fm1) sendFm1(new int[] {0x80, o.note, 0});
            else q.send(0, 0x80 | o.ch, o.note, 0);
        }
        offs.clear();
        for (long[] m : fm1) if ((m[2] & 0xF0) == 0x80) sendFm1(new int[] {(int) m[2], (int) m[3], (int) m[4]});
        fm1.clear();
        if (run == me) {
            bandStep = -2;
            at(-1);
        }
        if (q instanceof Audio) ((Audio) q).letRing();
    }

    // ---------------------------------------------------------------- My groove's grid and Euclid's circles

    private static final int HIT = 0xffd68434, ACCENT = 0xffffc428;

    /** My groove: six rows of 16 steps; tap a step for a hit, again for an accent, again to clear. With a remote, the
     *  arrows move a white frame and OK taps. */
    private final class Grid extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private int fr, fc;          // the frame (a remote's arrows)

        Grid(Context c) {
            super(c);
            setFocusable(true);
            setContentDescription(tr("My groove: tap a step to add a hit, again for an accent, again to clear"));
        }

        private float label() { return cp.dp(72); }

        @Override protected void onDraw(Canvas cv) {
            float lw = label(), cw = (getWidth() - lw) / 16f, rh = getHeight() / 6f;
            p.setTextSize(cp.dp(13));
            for (int row = 0; row < 6; row++) {
                p.setColor(Color.WHITE);
                cv.drawText(tr(GROOVE_NAMES[row]), 0, row * rh + rh * 0.65f, p);
                for (int st = 0; st < 16; st++) {
                    int v = groove[row][st];
                    p.setColor(v == 0 ? (st % 4 == 0 ? 0xff464646 : 0xff2d2d2d) : v <= 100 ? HIT : ACCENT);
                    r.set(lw + st * cw + 1.5f, row * rh + 1.5f, lw + (st + 1) * cw - 1.5f, (row + 1) * rh - 1.5f);
                    cv.drawRoundRect(r, 3, 3, p);
                    if (isFocused() && row == fr && st == fc) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(cp.dp(2));
                        p.setColor(Color.WHITE);
                        cv.drawRoundRect(r, 3, 3, p);
                        p.setStyle(Paint.Style.FILL);
                    }
                }
            }
        }

        private void tap(int row, int st) {
            int v = groove[row][st];
            groove[row][st] = v == 0 ? 96 : v <= 100 ? 118 : 0;
            snap();
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
                float lw = label();
                if (e.getX() >= lw) {
                    int st = (int) ((e.getX() - lw) / ((getWidth() - lw) / 16f));
                    int row = (int) (e.getY() / (getHeight() / 6f));
                    if (st >= 0 && st < 16 && row >= 0 && row < 6) tap(row, st);
                }
                return true;
            }
            return e.getAction() == MotionEvent.ACTION_MOVE || super.onTouchEvent(e);
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (fc == 0) return false; fc--; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (fc == 15) return false; fc++; break;
                case KeyEvent.KEYCODE_DPAD_UP: if (fr == 0) return false; fr--; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (fr == 5) return false; fr++; break;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: tap(fr, fc); return true;
                default: return super.onKeyDown(code, e);
            }
            invalidate();
            return true;
        }

        @Override protected void onFocusChanged(boolean f, int dir, android.graphics.Rect prev) {
            super.onFocusChanged(f, dir, prev);
            invalidate();
        }
    }

    /** One drum's Euclid circle: 16 dots round it, its hits joined into a shape, the number of hits in the middle. */
    private final class Circle extends View {
        private final int row;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();

        Circle(Context c, int row) {
            super(c);
            this.row = row;
            describe();
        }

        void changed() {
            snap();
            describe();
            invalidate();
        }

        private void describe() {
            setContentDescription(tr(GROOVE_NAMES[row]) + ": " + euclidSet[row][0] + " " + tr("hits"));
        }

        @Override protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, rad = Math.min(cx, cy) - cp.dp(6);
            int h = euclidSet[row][0], rot = euclidSet[row][1];
            boolean[] pat = euclid(h, rot);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(cp.dp(1));
            p.setColor(0xff505050);
            cv.drawCircle(cx, cy, rad, p);
            float[] xs = new float[16], ys = new float[16];
            for (int i = 0; i < 16; i++) {
                double a = i / 16.0 * Math.PI * 2;
                xs[i] = cx + (float) Math.sin(a) * rad;
                ys[i] = cy - (float) Math.cos(a) * rad;
            }
            shape.reset();
            int n = 0;
            for (int i = 0; i < 16; i++) {
                if (!pat[i]) continue;
                if (n++ == 0) shape.moveTo(xs[i], ys[i]); else shape.lineTo(xs[i], ys[i]);
            }
            if (n >= 2) {
                shape.close();
                p.setStrokeWidth(cp.dp(2));
                p.setColor(HIT);
                cv.drawPath(shape, p);
            }
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 16; i++) {
                p.setColor(pat[i] ? ACCENT : 0xff5a5a5a);
                cv.drawCircle(xs[i], ys[i], cp.dp(pat[i] ? 4 : 2), p);
            }
            p.setColor(Color.WHITE);
            p.setTextSize(cp.dp(14));
            p.setTextAlign(Paint.Align.CENTER);
            cv.drawText(String.valueOf(h), cx, cy - (p.descent() + p.ascent()) / 2, p);
        }
    }
}
