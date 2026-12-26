package com.pfkellogg.fm1mirror;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Melody over chords: a course on how to sing (or play) a melody that fits the chords (the desktop app's
 * src/melody.rs). The FM-1 plays a loop (C – G – Am – F), and each lesson explains one idea in plain words, lets you
 * hear an example, then has you try it: your voice through the device's microphone, or the FM-1's keys. Every note
 * you sing is coloured by how it sits on the chord sounding now: gold the root, green a chord note, blue a note of the
 * key (fine in passing), red outside the key. Octaves don't matter: any octave of the right note counts.
 */
final class MelodyCourse {
    // PURE-BEGIN (the course's rules, no Android: copied out and tested on the Mac)

    static final String[][] LESSONS = {
            {"Why some notes fit",
                    "A chord is three notes sounding together. C major is C, E and G. A melody note that is one of those three notes blends in: it sounds \"right\". "
                            + "That's the whole secret: the safest notes for a melody are the notes of the chord playing at that moment. They're called chord tones.",
                    "Sing or play each note of the chord: its root, its third and its fifth. Each one turns green when you find it."},
            {"Follow the root",
                    "The root is the note a chord is named after: C for C major, G for G, A for A minor, F for F. Singing the root of every chord always fits. "
                            + "It sounds plain, like a bass line, but it's the first step: you're following the chords.",
                    "The loop plays. Sing (or play) the root of each chord while it sounds. The gold note shows which one."},
            {"Move to the nearest note",
                    "Real melodies don't jump to the root each time. They move to the NEAREST chord tone of the next chord: E (in C) moves down to D (in G), "
                            + "then to C (in Am), then stays on C (in F). Small steps sound smooth and singable. Singers call this voice leading.",
                    "Start on E. On every chord change, move to the chord tone nearest to where you are. The target is shown in gold."},
            {"Strong beats and passing notes",
                    "You don't have to sing only chord tones. Between them you can step through any note of the key: those are passing notes. "
                            + "The rule of thumb: land on a chord tone when the chord changes (the strong beat), and pass through other notes on the way.",
                    "Hear four notes over a chord. One is marked: is it a chord tone, or a passing note?"},
            {"Tension and release",
                    "A note that is NOT in the chord creates tension: it leans, it wants to move. When it steps to a chord tone, the tension releases, and that "
                            + "feels good. Hold an F over a C chord and it aches; move it down to E and it settles. Good melodies use a little tension on purpose.",
                    "Hear two endings of the same melody. Which one feels finished?"},
            {"Write a melody",
                    "Pick one note for each chord of the loop. Green notes are chord tones (safe), blue are notes of the key (colour, tension), red are outside the key. "
                            + "Try: mostly green, small steps, and one blue note that steps to a green one. Then hear it with the chords.",
                    "Choose a note for each chord, then press Hear my melody."},
            {"Sing over the loop",
                    "Now sing freely while the loop plays. Watch the colour of your note: stay on gold or green when the chord changes, use blue in between, and "
                            + "if you hit red, step up or down to the nearest green. The score counts how much of the time you fit.",
                    "Sing anything over the loop: aim for green when the chord changes."},
    };

    static final ChordTheory.Key LOOP_KEY = new ChordTheory.Key(0, 0);

    static ChordTheory.Chord[] loopChords() {
        return new ChordTheory.Chord[] {
                new ChordTheory.Chord(0, new int[] {0, 4, 7}), new ChordTheory.Chord(7, new int[] {0, 4, 7}),
                new ChordTheory.Chord(9, new int[] {0, 3, 7}), new ChordTheory.Chord(5, new int[] {0, 4, 7}),
        };
    }

    /** Notes struck together, held `ms` (no notes: a rest). */
    static final class Play {
        final int[] notes;
        final int ms;

        Play(int[] notes, int ms) {
            this.notes = notes;
            this.ms = ms;
        }
    }

    static final class Quiz {
        List<Play> seq = new ArrayList<>();
        String[] answers;
        String line = "";                       // lesson 4: "Over C: E  [F]  G  A"
        int right;
        List<List<Play>> each = new ArrayList<>();
    }

    static final class Rng {
        private long s;

        Rng(long seed) {
            s = seed | 1;
        }

        int rand(int n) {
            s ^= s << 13;
            s ^= s >>> 7;
            s ^= s << 17;
            return (int) Long.remainderUnsigned(s, Math.max(1, n));
        }
    }

    static int[] plus(int[] a, int n) {
        int[] v = java.util.Arrays.copyOf(a, a.length + 1);
        v[a.length] = n;
        return v;
    }

    /** The chord tone of `c` nearest to `from` (pitch classes), the lower one on a tie. */
    static int nearest(int from, ChordTheory.Chord c) {
        int best = -1, bestD = 99;
        for (int p : c.pcs()) {
            int d = Math.floorMod(p - from, 12);
            d = Math.min(d, 12 - d);
            if (d < bestD || (d == bestD && p < best)) {
                best = p;
                bestD = d;
            }
        }
        return best;
    }

    static List<String> writeTips(int[] w, UnaryOperator<String> tr) {
        ChordTheory.Chord[] chords = loopChords();
        int fit = 0;
        List<String> tips = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if (chords[i].has(w[i])) fit++;
            else tips.add("\u2022 " + tr.apply("{n} over {c} is a passing note: it leans; on the next chord step to a green note.")
                    .replace("{n}", ChordTheory.NOTE_NAMES[w[i]]).replace("{c}", chords[i].name()));
        }
        int leaps = 0;
        for (int i = 0; i + 1 < 4; i++) {
            int d = Math.floorMod(w[i] - w[i + 1], 12);
            if (Math.min(d, 12 - d) > 4) leaps++;
        }
        String verdict = fit == 4 ? "Everything fits: safe and singable. Try one blue note for colour."
                : fit == 3 ? "A good balance: mostly fits, one note of colour."
                : fit == 2 ? "Half fit: the other notes add tension; make sure they step to a chord tone."
                : "Most notes clash with their chords: try the green ones.";
        List<String> v = new ArrayList<>();
        v.add(tr.apply("{n} of 4 notes are chord tones.").replace("{n}", "" + fit) + " " + tr.apply(verdict));
        if (leaps > 0) v.add(tr.apply(leaps > 1 ? "{n} big jumps: smaller steps are easier to sing." : "{n} big jump: smaller steps are easier to sing.").replace("{n}", "" + leaps));
        else v.add(tr.apply("Small steps: smooth and easy to sing."));
        v.addAll(tips);
        return v;
    }

    static Quiz passingQuiz(Rng r, UnaryOperator<String> tr) {
        ChordTheory.Chord c = loopChords()[r.rand(4)];
        // four notes stepping through the key; mark one
        int[] scale = LOOP_KEY.pcs();
        int start = r.rand(7);
        int[] notes = new int[4];
        for (int i = 0; i < 4; i++) notes[i] = scale[(start + i) % 7];
        int mark = r.rand(4);
        int[] bass = c.voicing(0, -1, true);
        Quiz q = new Quiz();
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            q.seq.add(new Play(i == 0 ? plus(bass, 60 + notes[i]) : new int[] {60 + notes[i]}, 600));
            String n = ChordTheory.NOTE_NAMES[notes[i]];
            names.append(i > 0 ? "  " : "").append(i == mark ? "[" + n + "]" : n);
        }
        q.right = c.has(notes[mark]) ? 0 : 1;
        q.answers = new String[] {"Chord tone", "Passing note"};
        q.line = tr.apply("Over {c}:").replace("{c}", c.name()) + " " + names;
        return q;
    }

    private static List<Play> phrase(int[] g, int[] c, int end) {
        List<Play> v = new ArrayList<>();
        v.add(new Play(plus(g, 67), 500));
        v.add(new Play(new int[] {65}, 500));
        v.add(new Play(new int[] {64}, 500));
        v.add(new Play(new int[] {62}, 500));
        v.add(new Play(plus(c, end), 1400));
        return v;
    }

    static Quiz endingQuiz(Rng r) {
        // a phrase over G then C; it ends on C (finished) or on F / D / B (not)
        int[] g = new ChordTheory.Chord(7, new int[] {0, 4, 7}).voicing(0, -1, true);
        int[] c = new ChordTheory.Chord(0, new int[] {0, 4, 7}).voicing(0, -1, true);
        int unfinished = new int[] {65, 62, 71}[r.rand(3)];
        List<Play> fin = phrase(g, c, 72), un = phrase(g, c, unfinished);
        Quiz q = new Quiz();
        q.right = r.rand(2);
        if (q.right == 0) { q.each.add(fin); q.each.add(un); }
        else { q.each.add(un); q.each.add(fin); }
        q.seq.addAll(q.each.get(0));
        q.seq.add(new Play(new int[0], 400));
        q.seq.addAll(q.each.get(1));
        q.answers = new String[] {"A is finished", "B is finished"};
        return q;
    }

    /** The fundamental in x[0..len) (mono, `rate`), if it's a clear pitched sound between 50 and 2100 Hz; else -1 (YIN, src/pitch.rs). */
    static float detect(float[] x, int len, float rate) {
        int n = len / 2;
        if (n < 64) return -1;
        double sq = 0;
        for (int i = 0; i < len; i++) sq += x[i] * x[i];
        if (Math.sqrt(sq / len) < 0.003) return -1;      // silence
        int lo = (int) (rate / 2100f), hi = Math.min((int) (rate / 50f), n - 1);
        float[] d = new float[hi + 2];
        for (int tau = 1; tau <= hi + 1; tau++) {
            float s = 0;
            for (int i = 0; i < n; i++) {
                float e = x[i] - x[i + tau];
                s += e * e;
            }
            d[tau] = s;
        }
        // cumulative mean normalised difference
        float run = 0;
        float[] cm = new float[hi + 2];
        cm[0] = 1;
        for (int tau = 1; tau <= hi + 1; tau++) {
            run += d[tau];
            cm[tau] = run > 0 ? d[tau] * tau / run : 1;
        }
        int tau = Math.max(lo, 2);
        while (tau <= hi) {
            if (cm[tau] < 0.15f) {
                while (tau + 1 <= hi && cm[tau + 1] < cm[tau]) tau++;
                // parabolic interpolation
                float a = cm[tau - 1], b = cm[tau], g = cm[tau + 1];
                float den = a - 2 * b + g;
                float t = tau + (Math.abs(den) > 1e-9f ? 0.5f * (a - g) / den : 0);
                return rate / t;
            }
            tau++;
        }
        return -1;
    }

    /** The nearest MIDI note to `hz`, if it's within 40 cents of one; else -1. */
    static int note(float hz) {
        if (hz <= 0) return -1;
        double m = 69 + 12 * (Math.log(hz / 440.0) / Math.log(2));
        double r = Math.rint(m);
        return Math.abs(m - r) < 0.4 && r >= 0 && r < 128 ? (int) r : -1;
    }

    // PURE-END

    private static final int GREEN = 0xff6ed278, GOLD = 0xffffc428, GOLD_TEXT = 0xffffd278, RED_TEXT = 0xffff9678;
    private static final String[] TONE_NAMES = {"root", "third", "fifth", "seventh"};

    private final Context ctx;
    private final ChordsPanel cp;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object token = new Object();
    private final Rng rng = new Rng(System.nanoTime());
    private final List<Integer> sounding = new ArrayList<>();
    private final LinearLayout root;

    private int lesson;
    private boolean useVoice;
    private String error;
    // the loop: started at, and the chord sounding
    private boolean looping;
    private long loopT0;
    private int chordMs = 2400, at;
    private int[] loopNotes = new int[0];
    // lesson state
    private final List<Integer> found = new ArrayList<>();
    private int chordI, hits, tries, target = -1, lastTarget = 4;
    private boolean counted;
    private Quiz quiz;
    private int quizAnswer = -1;
    private final int[] written = {-1, -1, -1, -1};
    private float fitTime, sungTime;
    private long lastFrame = -1;
    private int heard = -1;

    // the microphone
    private static final class Mic {
        volatile boolean run = true;
        volatile int note = -1;
        volatile String name = "";
    }

    private Mic mic;

    // views
    private CheckBox voiceBox;
    private boolean settingBox;
    private TextView micLabel, errorLine, barLabel;
    private NotesBar bar;
    private LinearLayout body;
    // the parts of the body that change as you sing
    private TextView chordLine, bigLine, scoreLine;
    private final TextView[] foundLabels = new TextView[4];
    private View allFound;
    private boolean attached;

    MelodyCourse(Context ctx, ChordsPanel cp) {
        this.ctx = ctx;
        this.cp = cp;
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                attached = true;
                lastFrame = -1;
                main.removeCallbacks(tick);
                main.post(tick);
            }

            @Override public void onViewDetachedFromWindow(View v) {
                attached = false;
                main.removeCallbacks(tick);
                stop();
            }
        });
        build();
    }

    View view() {
        return root;
    }

    /** Stops the loop, anything playing and the microphone. */
    void stop() {
        halt();
        stopMic();
        if (useVoice) {
            useVoice = false;
            if (voiceBox != null) {
                settingBox = true;
                voiceBox.setChecked(false);
                settingBox = false;
            }
            micLabel.setText("");
        }
        if (body != null) buildBody();
    }

    private String tr(String s) {
        return cp.tr(s);
    }

    // ---------------------------------------------------------------- sound

    private void noteOn(int n, int vel) {
        cp.host.midi(new byte[] {(byte) 0x90, (byte) n, (byte) vel});
        sounding.add(n);
    }

    private void noteOff(int n) {
        if (sounding.remove(Integer.valueOf(n))) cp.host.midi(new byte[] {(byte) 0x80, (byte) n, 0});
    }

    /** The loop and anything playing stop (the desktop's stop). */
    private void halt() {
        looping = false;
        main.removeCallbacksAndMessages(token);
        for (int n : sounding) cp.host.midi(new byte[] {(byte) 0x80, (byte) n, 0});
        sounding.clear();
        loopNotes = new int[0];
    }

    private void startLoop() {
        halt();
        looping = true;
        loopT0 = SystemClock.uptimeMillis();
        at = -1;
        hits = 0;
        tries = 0;
        counted = false;
        fitTime = 0;
        sungTime = 0;
        lastTarget = 4;
    }

    private void play(List<Play> seq) {
        halt();
        long t = SystemClock.uptimeMillis();
        for (Play p : seq) {
            final long start = t, end = t + p.ms;
            for (int n : p.notes) {
                int vel = n >= 60 ? 100 : 70;
                main.postAtTime(() -> noteOn(n, vel), token, start);
                main.postAtTime(() -> noteOff(n), token, end - 20);
            }
            t = end;
        }
    }

    /** The loop's chord changes (on the clock). */
    private void loopTick(long now) {
        if (!looping) return;
        int i = (int) ((now - loopT0) / chordMs);
        if (i == at) return;
        // the chord before: did you hit its target?
        if (at != -1 && (lesson == 1 || lesson == 2)) {
            tries++;
            if (counted) hits++;
        }
        counted = false;
        for (int n : loopNotes) noteOff(n);
        at = i;
        ChordTheory.Chord c = loopChords()[i % 4];
        int[] notes = c.voicing(0, -1, true);
        for (int n : notes) noteOn(n, 64);
        loopNotes = notes;
        // the target for this chord
        if (lesson == 1) target = c.root;
        else if (lesson == 2) { target = nearest(lastTarget, c); lastTarget = target; }
        else target = -1;
    }

    private ChordTheory.Chord chord() {
        return loopChords()[(lesson == 0 ? chordI : Math.max(at, 0)) % 4];
    }

    // ---------------------------------------------------------------- the microphone

    private void voice(boolean on) {
        if (settingBox) return;
        useVoice = on;
        error = null;
        if (!on) {
            stopMic();
            micLabel.setText("");
            showError();
            return;
        }
        if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) openMic();
        else {
            micLabel.setText(tr("Allow the microphone to use your voice\u2026"));
            cp.host.askMic(() -> { if (useVoice && mic == null) openMic(); });
        }
    }

    private void micFailed(String why) {
        error = why;
        useVoice = false;
        settingBox = true;
        voiceBox.setChecked(false);
        settingBox = false;
        micLabel.setText("");
        showError();
    }

    @SuppressLint("MissingPermission")
    private void openMic() {
        stopMic();
        final int rate = 44100;
        int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) { micFailed(tr("No microphone found")); return; }
        final AudioRecord rec;
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8192));
        } catch (Exception e) {
            micFailed(tr("The microphone can't be opened"));
            return;
        }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            rec.release();
            micFailed(tr("The microphone can't be opened"));
            return;
        }
        try {
            rec.startRecording();
        } catch (Exception e) {
            rec.release();
            micFailed(tr("The microphone can't be opened"));
            return;
        }
        final Mic m = new Mic();
        AudioDeviceInfo dev = rec.getRoutedDevice();
        m.name = dev != null && dev.getProductName() != null ? dev.getProductName().toString() : tr("Microphone");
        mic = m;
        error = null;
        showError();
        micLabel.setText("\uD83C\uDFA4 " + m.name);
        Thread th = new Thread(() -> {
            short[] buf = new short[1024];
            float[] ring = new float[2048];
            int filled = 0;
            try {
                while (m.run) {
                    int got = rec.read(buf, 0, buf.length);
                    if (got <= 0) {
                        if (got < 0) break;
                        continue;
                    }
                    if (got >= ring.length) {
                        for (int i = 0; i < ring.length; i++) ring[i] = buf[got - ring.length + i] / 32768f;
                    } else {
                        System.arraycopy(ring, got, ring, 0, ring.length - got);
                        for (int i = 0; i < got; i++) ring[ring.length - got + i] = buf[i] / 32768f;
                    }
                    filled = Math.min(ring.length, filled + got);
                    if (filled >= ring.length) m.note = note(detect(ring, ring.length, rate));
                }
            } finally {
                m.note = -1;
                try { rec.stop(); } catch (Exception ignored) { }
                rec.release();
            }
        }, "melody-mic");
        th.setDaemon(true);
        th.start();
    }

    private void stopMic() {
        if (mic != null) mic.run = false;
        mic = null;
    }

    // ---------------------------------------------------------------- the screen

    private void build() {
        root.addView(cp.heading(tr("Sing a melody over chords")));
        Cards.Flow lessons = new Cards.Flow(ctx);
        lessons.setTag("lessons");
        root.addView(lessons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView idea = cp.text("", 15, 0xffe1e1e1);
        idea.setTag("idea");
        root.addView(idea);
        TextView task = cp.text("", 14, GOLD_TEXT);
        task.setTag("task");
        root.addView(task);
        LinearLayout v = cp.row();
        voiceBox = cp.check(tr("Use my voice"), false, this::voice);
        voiceBox.setContentDescription(tr("Use my voice") + ". " + tr("Listen through the device's microphone (it asks once). Off: the FM-1's keys"));
        v.addView(voiceBox);
        micLabel = cp.text("", 13, 0xffa0a0a0);
        v.addView(micLabel);
        root.addView(v);
        errorLine = cp.text("", 14, GOLD);
        errorLine.setVisibility(View.GONE);
        root.addView(errorLine);
        bar = new NotesBar(ctx);
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cp.dp(46)));
        barLabel = cp.text(tr("Sing or play a note\u2026"), 14, 0xff969696);
        root.addView(barLabel);
        body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body);
        lessonChanged();
    }

    private void showError() {
        errorLine.setText(error == null ? "" : error);
        errorLine.setVisibility(error == null ? View.GONE : View.VISIBLE);
    }

    private void lessonChanged() {
        Cards.Flow lessons = root.findViewWithTag("lessons");
        lessons.removeAllViews();
        for (int i = 0; i < LESSONS.length; i++) {
            final int k = i;
            boolean on = lesson == i;
            Button b = cp.small((i + 1) + " " + tr(LESSONS[i][0]), x -> pick(k), null);
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            b.setBackground(cp.look(on ? 0xff4a5a72 : 0xff2f3540, on));
            lessons.addView(b);
        }
        ((TextView) root.findViewWithTag("idea")).setText(tr(LESSONS[lesson][1]));
        ((TextView) root.findViewWithTag("task")).setText(tr(LESSONS[lesson][2]));
        buildBody();
    }

    private void pick(int i) {
        if (lesson == i) return;
        lesson = i;
        halt();
        found.clear();
        chordI = 0;
        quiz = null;
        quizAnswer = -1;
        target = -1;
        lessonChanged();
    }

    private void buildBody() {
        body.removeAllViews();
        chordLine = bigLine = scoreLine = null;
        allFound = null;
        for (int i = 0; i < foundLabels.length; i++) foundLabels[i] = null;
        switch (lesson) {
            case 0: {
                LinearLayout r = cp.row();
                chordLine = cp.text("", 18, Color.WHITE);
                chordLine.setTypeface(Typeface.DEFAULT_BOLD);
                r.addView(chordLine);
                r.addView(cp.small(tr("Hear the chord"), x -> {
                    List<Play> s = new ArrayList<>();
                    s.add(new Play(chord().voicing(0, 0, false), 1500));
                    play(s);
                }, null));
                body.addView(r);
                LinearLayout f = cp.row();
                for (int i = 0; i < chord().pcs().length; i++) {
                    foundLabels[i] = cp.text("", 17, 0xffaaaaaa);
                    foundLabels[i].setPadding(0, cp.dp(4), cp.dp(16), cp.dp(4));
                    f.addView(foundLabels[i]);
                }
                body.addView(f);
                LinearLayout done = new LinearLayout(ctx);
                done.setOrientation(LinearLayout.VERTICAL);
                done.addView(cp.text(tr("All three! Those are the notes that fit this chord."), 15, GREEN));
                done.addView(cp.small(tr("Next chord") + " \u25B6", x -> { chordI++; found.clear(); buildBody(); }, null));
                done.setVisibility(View.GONE);
                allFound = done;
                body.addView(done);
                break;
            }
            case 1:
            case 2: {
                LinearLayout r = cp.row();
                r.addView(startStop());
                if (lesson == 2) r.addView(cp.small(tr("Hear an example"), x -> {
                    // E D C C over the loop
                    List<Play> seq = new ArrayList<>();
                    int last = 4;
                    for (ChordTheory.Chord c : loopChords()) {
                        int t = nearest(last, c);
                        last = t;
                        seq.add(new Play(plus(c.voicing(0, -1, true), 60 + t), 1400));
                    }
                    play(seq);
                    buildBody();
                }, null));
                body.addView(r);
                body.addView(speed());
                bigLine = cp.text("", 22, GOLD);
                bigLine.setTypeface(Typeface.DEFAULT_BOLD);
                body.addView(bigLine);
                scoreLine = cp.text("", 15, Color.WHITE);
                body.addView(scoreLine);
                break;
            }
            case 3:
            case 4: {
                if (quiz == null) {
                    quiz = lesson == 3 ? passingQuiz(rng, this::tr) : endingQuiz(rng);
                    quizAnswer = -1;
                }
                final Quiz q = quiz;
                LinearLayout r = cp.row();
                r.addView(cp.small("\uD83D\uDD01 " + tr("Hear it"), x -> play(q.seq), null));
                if (lesson == 4) {
                    r.addView(cp.small(tr("Ending A"), x -> play(q.each.get(0)), null));
                    r.addView(cp.small(tr("Ending B"), x -> play(q.each.get(1)), null));
                }
                body.addView(r);
                if (lesson == 3) body.addView(cp.text(q.line, 16, Color.WHITE));
                Cards.Flow a = new Cards.Flow(ctx);
                for (int i = 0; i < 2; i++) {
                    final int k = i;
                    int fill = quizAnswer >= 0 && i == q.right ? 0xff3c9650 : quizAnswer == i ? 0xffaa3c32 : 0xff3c3c3c;
                    Button b = cp.small(tr(q.answers[i]), x -> { if (quizAnswer < 0) { quizAnswer = k; buildBody(); } }, null);
                    b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                    b.setMinWidth(cp.dp(130));
                    b.setMinimumWidth(cp.dp(130));
                    b.setBackground(cp.look(fill, false));
                    b.setEnabled(quizAnswer < 0);
                    b.setTextColor(Color.WHITE);
                    a.addView(b);
                }
                body.addView(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                if (quizAnswer >= 0) {
                    boolean ok = quizAnswer == q.right;
                    String why = lesson == 3
                            ? (q.right == 0 ? "It's one of the chord's notes: it blends in." : "It's a note of the key between two chord notes: it passes by.")
                            : "The finished one ends on a chord note (the root here): the tension is gone.";
                    body.addView(cp.text(tr(ok ? "Right!" : "Not quite.") + " " + tr(why), 15, ok ? GREEN : RED_TEXT));
                    body.addView(cp.small(tr("Next") + " \u25B6", x -> { quiz = null; buildBody(); }, null));
                }
                break;
            }
            case 5: {
                ChordTheory.Chord[] cs = loopChords();
                for (int i = 0; i < 4; i++) {
                    final int k = i;
                    final ChordTheory.Chord c = cs[i];
                    Cards.Flow r = new Cards.Flow(ctx);
                    TextView name = cp.text(c.name(), 17, Color.WHITE);
                    name.setTypeface(Typeface.DEFAULT_BOLD);
                    name.setMinWidth(cp.dp(44));
                    name.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    r.addView(name, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, cp.dp(44)));
                    for (int pc : new int[] {0, 2, 4, 5, 7, 9, 11}) {
                        int role = ChordTheory.role(60 + pc, c, LOOP_KEY);
                        Button b = new Button(ctx);
                        b.setAllCaps(false);
                        b.setText(ChordTheory.NOTE_NAMES[pc]);
                        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                        b.setTextColor(Color.BLACK);
                        b.setPadding(0, 0, 0, 0);
                        b.setStateListAnimator(null);
                        b.setBackground(cp.look(ChordsPanel.ROLE_COLOUR[role], written[i] == pc));
                        b.setContentDescription(c.name() + ": " + ChordTheory.NOTE_NAMES[pc] + (written[i] == pc ? ", " + tr("chosen") : ""));
                        b.setOnClickListener(x -> {
                            written[k] = pc;
                            List<Play> s = new ArrayList<>();
                            s.add(new Play(plus(c.voicing(0, -1, true), 60 + pc), 900));
                            play(s);
                            buildBody();
                        });
                        r.addView(b, cp.margins(cp.dp(46), cp.dp(44)));
                    }
                    body.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                boolean all = written[0] >= 0 && written[1] >= 0 && written[2] >= 0 && written[3] >= 0;
                LinearLayout r = cp.row();
                Button hear = cp.small("\u25B6 " + tr("Hear my melody"), x -> {
                    List<Play> seq = new ArrayList<>();
                    for (int rep = 0; rep < 2; rep++)
                        for (int i = 0; i < 4; i++) seq.add(new Play(plus(cs[i].voicing(0, -1, true), 60 + written[i]), 1400));
                    play(seq);
                }, null);
                hear.setEnabled(all);
                hear.setAlpha(all ? 1f : 0.45f);
                r.addView(hear);
                r.addView(cp.small(tr("Clear"), x -> { for (int i = 0; i < 4; i++) written[i] = -1; buildBody(); }, null));
                body.addView(r);
                if (all) for (String t : writeTips(written.clone(), this::tr)) body.addView(cp.text(t, 14, 0xffd2d2d2));
                break;
            }
            default: {
                LinearLayout r = cp.row();
                r.addView(startStop());
                body.addView(r);
                body.addView(speed());
                bigLine = cp.text("", 22, Color.WHITE);
                bigLine.setTypeface(Typeface.DEFAULT_BOLD);
                body.addView(bigLine);
                scoreLine = cp.text("", 16, GREEN);
                body.addView(scoreLine);
            }
        }
        update(false);
    }

    private Button startStop() {
        return cp.small(looping ? "\u25A0 " + tr("Stop") : "\u25B6 " + tr("Start the loop"), x -> {
            if (looping) halt();
            else startLoop();
            buildBody();
        }, null);
    }

    private View speed() {
        LinearLayout r = cp.row();
        TextView label = cp.text(tr("{n} ms a chord").replace("{n}", "" + chordMs), 14, 0xffbdbdbd);
        SeekBar s = new SeekBar(ctx);
        ProLook.slider(s, ctx.getResources().getDisplayMetrics().density);
        s.setMax(2500);
        s.setProgress(chordMs - 1500);
        s.setContentDescription(tr("ms a chord"));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                chordMs = 1500 + p;
                label.setText(tr("{n} ms a chord").replace("{n}", "" + chordMs));
            }

            @Override public void onStartTrackingTouch(SeekBar b) { }

            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        r.addView(s, new LinearLayout.LayoutParams(cp.dp(220), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(label);
        return r;
    }

    // ---------------------------------------------------------------- the clock: the loop, your note, the colours

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!attached) return;
            if (!root.isShown()) {
                if (looping || !sounding.isEmpty() || mic != null) stop();
                lastFrame = -1;
                main.postDelayed(this, 300);
                return;
            }
            update(true);
            main.postDelayed(this, 40);
        }
    };

    private void update(boolean clock) {
        long now = SystemClock.uptimeMillis();
        boolean wasLooping = looping;
        if (clock) loopTick(now);
        // what you're singing or playing now
        int n = -1;
        if (mic != null) n = mic.note;
        else for (int k : cp.host.keysDown()) n = Math.max(n, k);
        heard = n;
        float dt = lastFrame < 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        ChordTheory.Chord chord = chord();

        // the notes bar and its line
        bar.set(chord, n, target);
        String label;
        int colour;
        if (n >= 0) {
            int r = ChordTheory.role(n, chord, LOOP_KEY);
            String[] says = {"the root, fits", "a chord note, fits", "in the key: fine passing through", "outside the key: step to a green note"};
            label = ChordTheory.NOTE_NAMES[n % 12] + ": " + tr(says[r]);
            colour = ChordsPanel.ROLE_COLOUR[r];
        } else {
            label = tr("Sing or play a note\u2026");
            colour = 0xff969696;
        }
        setText(barLabel, label, colour);

        switch (lesson) {
            case 0: {
                if (n >= 0 && chord.has(n % 12) && !found.contains(n % 12)) found.add(n % 12);
                if (chordLine != null) setText(chordLine, tr("Chord:") + " " + chord.name(), Color.WHITE);
                int[] pcs = chord.pcs();
                boolean all = true;
                for (int i = 0; i < pcs.length && i < foundLabels.length; i++) {
                    boolean done = found.contains(pcs[i]);
                    all &= done;
                    if (foundLabels[i] != null) setText(foundLabels[i], (done ? "\u2714 " : "\u25CB ") + ChordTheory.NOTE_NAMES[pcs[i]] + " " + tr(TONE_NAMES[i]), done ? GREEN : 0xffaaaaaa);
                }
                if (allFound != null) allFound.setVisibility(all ? View.VISIBLE : View.GONE);
                break;
            }
            case 1:
            case 2: {
                if (looping) {
                    if (target >= 0 && n >= 0 && n % 12 == target) counted = true;
                    String t = target >= 0 ? ChordTheory.NOTE_NAMES[target] : "\u2013";
                    if (bigLine != null) setText(bigLine, tr("{chord}  to  sing {note}").replace("{chord}", chord.name()).replace("{note}", t), counted ? GREEN : GOLD);
                } else if (bigLine != null) setText(bigLine, "", GOLD);
                if (scoreLine != null) setText(scoreLine, tries > 0 ? tr("{hits} of {tries} chords on target").replace("{hits}", "" + hits).replace("{tries}", "" + tries) : "", Color.WHITE);
                break;
            }
            case 6: {
                if (looping) {
                    if (n >= 0) {
                        sungTime += dt;
                        int r = ChordTheory.role(n, chord, LOOP_KEY);
                        if (r == ChordTheory.ROOT || r == ChordTheory.CHORD_TONE) fitTime += dt;
                    }
                    if (bigLine != null) setText(bigLine, chord.name(), Color.WHITE);
                } else if (bigLine != null) setText(bigLine, "", Color.WHITE);
                if (scoreLine != null) {
                    if (sungTime > 1) {
                        float pct = fitTime / sungTime * 100;
                        setText(scoreLine, tr("On chord notes {pct}% of the time you sang").replace("{pct}", "" + Math.round(pct)), pct > 60 ? GREEN : GOLD);
                    } else setText(scoreLine, "", GREEN);
                }
                break;
            }
            default:
        }
        // (the loop stopped elsewhere: the Start button follows)
        if (wasLooping != looping) buildBody();
    }

    private static void setText(TextView t, String s, int colour) {
        if (!s.contentEquals(t.getText())) t.setText(s);
        if (t.getCurrentTextColor() != colour) t.setTextColor(colour);
    }

    /** One octave of notes, coloured for the chord sounding now, with your note outlined and the target dotted. */
    private final class NotesBar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private ChordTheory.Chord chord;
        private int now = -1, target = -1;

        NotesBar(Context c) {
            super(c);
            p.setTextAlign(Paint.Align.CENTER);
        }

        void set(ChordTheory.Chord chord, int now, int target) {
            if (chord.equals(this.chord) && now == this.now && target == this.target) return;
            this.chord = chord;
            this.now = now;
            this.target = target;
            setContentDescription(chord.name() + (now >= 0 ? ", " + ChordTheory.NOTE_NAMES[now % 12] : ""));
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            if (chord == null) return;
            float cell = Math.min(getWidth() / 12f, cp.dp(52)), h = getHeight(), pad = cp.dp(2);
            p.setTextSize(cp.dp(14));
            for (int pc = 0; pc < 12; pc++) {
                int role = ChordTheory.role(60 + pc, chord, LOOP_KEY);
                int col = ChordsPanel.ROLE_COLOUR[role];
                float x = pc * cell;
                r.set(x + pad, pad, x + cell - pad, h - pad);
                p.setStyle(Paint.Style.FILL);
                p.setColor(role == ChordTheory.OUTSIDE ? 0xff323232 : dim(col));
                cv.drawRoundRect(r, cp.dp(5), cp.dp(5), p);
                p.setColor(Color.WHITE);
                cv.drawText(ChordTheory.NOTE_NAMES[pc], x + cell / 2, h / 2 + cp.dp(5), p);
                if (now >= 0 && now % 12 == pc) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(cp.dp(3));
                    p.setColor(col);
                    r.set(x + cp.dp(2.5f), cp.dp(2.5f), x + cell - cp.dp(2.5f), h - cp.dp(2.5f));
                    cv.drawRoundRect(r, cp.dp(5), cp.dp(5), p);
                    p.setStyle(Paint.Style.FILL);
                }
                if (target == pc) {
                    p.setColor(GOLD);
                    cv.drawCircle(x + cell / 2, h - cp.dp(7), cp.dp(3.5f), p);
                }
            }
        }

        private int dim(int c) {
            return 0xff000000 | ((int) (((c >> 16) & 0xff) * 0.55f) << 16) | ((int) (((c >> 8) & 0xff) * 0.55f) << 8) | (int) ((c & 0xff) * 0.55f);
        }
    }
}
