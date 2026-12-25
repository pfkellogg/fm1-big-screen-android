package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Chord training: an ear-training course for chords, built in (the desktop app's src/train.rs). The FM-1 plays; you
 * name what you heard. Seven lessons, each unlocked by the one before (8 right of the last 10): major or minor; the
 * four triads; sevenths; inversions; the chord's number in a key (I, ii, iii, IV, V, vi); famous progressions; and
 * play it yourself on the FM-1's keys. A wrong answer plays the right chord and then yours, so you hear the
 * difference. Progress is kept (SharedPreferences "chord-training").
 */
final class ChordTraining {
    // PURE-BEGIN (the course's rules, no Android: copied out and tested on the Mac)

    static final String[][] LESSONS = {
            {"Major or minor?", "The first thing every ear learns: bright (major) or dark (minor)."},
            {"The four triads", "Major, minor, diminished (tense, small) and augmented (dreamy, unresolved)."},
            {"Sevenths", "maj7 (dreamy), 7 (bluesy, wants to move), m7 (smooth), m7b5 (half-diminished, moody)."},
            {"Inversions", "The same chord with a different note at the bottom: root position, 1st or 2nd inversion."},
            {"Which number in the key?", "You hear the key's home chord, then one more: which step of the key is it?"},
            {"Famous progressions", "Four chords in a row: which well-known loop is it?"},
            {"Play it yourself", "The chord's name is shown: play it on the FM-1's keys (any octave, any inversion)."},
    };

    static final String[] PROG_NAMES = {
            "I – V – vi – IV (pop axis)", "I – vi – IV – V (50s)", "vi – IV – I – V (sad pop)",
            "I – IV – V – I (blues/rock)", "ii – V – I – I (jazz)", "I – bVII – IV – I (rock)",
    };
    /** Each progression: {semitones above the key, 1 major / 0 minor}. */
    static final int[][][] PROGS = {
            {{0, 1}, {7, 1}, {9, 0}, {5, 1}},
            {{0, 1}, {9, 0}, {5, 1}, {7, 1}},
            {{9, 0}, {5, 1}, {0, 1}, {7, 1}},
            {{0, 1}, {5, 1}, {7, 1}, {0, 1}},
            {{2, 0}, {7, 1}, {0, 1}, {0, 1}},
            {{0, 1}, {10, 1}, {5, 1}, {0, 1}},
    };

    /** Notes struck together, held `ms`. */
    static final class Play {
        final int[] notes;
        final int ms;

        Play(int[] notes, int ms) {
            this.notes = notes;
            this.ms = ms;
        }
    }

    static final class Question {
        List<Play> plays = new ArrayList<>();       // what to play
        String[] answers;
        int right;
        List<List<Play>> each = new ArrayList<>();  // each answer's sound, to play a wrong one back
        int[] target;                               // lesson 7: the pitch classes to play (else null)
    }

    static final class Course {
        int lesson;
        @SuppressWarnings("unchecked")
        final List<Boolean>[] history = new List[LESSONS.length];
        final boolean[] passed = new boolean[LESSONS.length];
        int streak;
        private long rng;

        Course(long seed) {
            rng = seed | 1;
            for (int i = 0; i < history.length; i++) history[i] = new ArrayList<>();
        }

        int rand(int n) {
            rng ^= rng << 13;
            rng ^= rng >>> 7;
            rng ^= rng << 17;
            return (int) Long.remainderUnsigned(rng, Math.max(1, n));
        }

        boolean unlocked(int i) {
            return i == 0 || passed[i - 1] || passed[i];
        }

        int passedCount() {
            int n = 0;
            for (boolean p : passed) if (p) n++;
            return n;
        }

        /** Remembers an answer; true when it passed the lesson just now. */
        boolean record(boolean right) {
            List<Boolean> h = history[lesson];
            h.add(right);
            if (h.size() > 10) h.remove(0);
            streak = right ? streak + 1 : 0;
            int good = 0;
            for (boolean x : h) if (x) good++;
            if (h.size() >= 10 && good >= 8 && !passed[lesson]) {
                passed[lesson] = true;
                return true;
            }
            return false;
        }

        private static int[] triad(int root, int[] tones, int low) {
            int[] v = new int[tones.length];
            for (int i = 0; i < v.length; i++) v[i] = low + root + tones[i];
            return v;
        }

        private static List<Play> one(int[] notes, int ms) {
            List<Play> v = new ArrayList<>();
            v.add(new Play(notes, ms));
            return v;
        }

        private Question choose(String[] names, int[][] shapes, int root, int low, int ms) {
            Question q = new Question();
            q.right = rand(names.length);
            q.answers = names;
            for (int[] t : shapes) q.each.add(one(triad(root, t, low), ms));
            q.plays = q.each.get(q.right);
            return q;
        }

        Question make() {
            int root = rand(12);
            int low = root > 6 ? 36 : 48;
            switch (lesson) {
                case 0:
                    return choose(new String[] {"Major", "Minor"}, new int[][] {{0, 4, 7}, {0, 3, 7}}, root, low, 1600);
                case 1:
                    return choose(new String[] {"Major", "Minor", "Diminished", "Augmented"},
                            new int[][] {{0, 4, 7}, {0, 3, 7}, {0, 3, 6}, {0, 4, 8}}, root, low, 1600);
                case 2:
                    return choose(new String[] {"maj7", "7", "m7", "m7b5"},
                            new int[][] {{0, 4, 7, 11}, {0, 4, 7, 10}, {0, 3, 7, 10}, {0, 3, 6, 10}}, root, low, 1800);
                case 3: {
                    ChordTheory.Chord c = new ChordTheory.Chord(root, new int[] {0, 4, 7});
                    Question q = new Question();
                    q.answers = new String[] {"Root position", "1st inversion", "2nd inversion"};
                    q.right = rand(3);
                    for (int i = 0; i < 3; i++) q.each.add(one(c.voicing(i, 0, false), 1600));
                    q.plays = q.each.get(q.right);
                    return q;
                }
                case 4: {
                    ChordTheory.Key key = new ChordTheory.Key(root, 0);
                    Question q = new Question();
                    q.answers = new String[] {"I", "ii", "iii", "IV", "V", "vi"};
                    q.right = rand(6);
                    int[] home = key.stacked(0, 3).voicing(0, 0, true);
                    for (int d = 0; d < 6; d++) {
                        List<Play> p = new ArrayList<>();
                        p.add(new Play(home, 1100));
                        p.add(new Play(key.stacked(d, 3).voicing(0, 0, true), 1500));
                        q.each.add(p);
                    }
                    q.plays = q.each.get(q.right);
                    return q;
                }
                case 5: {
                    // four of the progressions, one of them played
                    List<Integer> pool = new ArrayList<>();
                    for (int i = 0; i < PROGS.length; i++) pool.add(i);
                    List<Integer> pick = new ArrayList<>();
                    while (pick.size() < 4) pick.add(pool.remove(rand(pool.size())));
                    Question q = new Question();
                    q.right = rand(4);
                    q.answers = new String[4];
                    for (int k = 0; k < 4; k++) {
                        int p = pick.get(k);
                        q.answers[k] = PROG_NAMES[p];
                        List<Play> seq = new ArrayList<>();
                        for (int[] step : PROGS[p]) {
                            ChordTheory.Chord c = new ChordTheory.Chord((root + step[0]) % 12, step[1] == 1 ? new int[] {0, 4, 7} : new int[] {0, 3, 7});
                            seq.add(new Play(c.voicing(0, 0, true), 800));
                        }
                        q.each.add(seq);
                    }
                    q.plays = q.each.get(q.right);
                    return q;
                }
                default: {
                    String[] sfx = {"", "m", "7"};
                    int[][] shapes = {{0, 4, 7}, {0, 3, 7}, {0, 4, 7, 10}};
                    int s = rand(passed[2] ? 3 : 2);
                    ChordTheory.Chord c = new ChordTheory.Chord(root, shapes[s]);
                    Question q = new Question();
                    q.answers = new String[] {ChordTheory.NOTE_NAMES[root] + sfx[s]};
                    q.right = 0;
                    q.each.add(one(c.voicing(0, 0, false), 1400));
                    q.target = c.pcs();
                    return q;
                }
            }
        }
    }

    // PURE-END

    private static final int GREEN = 0xff6ed278, RED_TEXT = 0xffff9678, GOLD_TEXT = 0xffffd278;

    private final Context ctx;
    private final ChordsPanel cp;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object token = new Object();
    private final SharedPreferences prefs;
    private final Course t = new Course(System.nanoTime());
    private final List<Integer> sounding = new ArrayList<>();
    private final LinearLayout root;

    private Question q;
    private int answered = -1;          // the answer given, or -1
    private boolean answeredRight;
    private String shownNotes = "";
    private long heldOkSince = -1;
    private boolean nextPending;
    private String hint;                // a locked lesson was touched
    private TextView holding;
    private boolean attached;

    ChordTraining(Context ctx, ChordsPanel cp) {
        this.ctx = ctx;
        this.cp = cp;
        prefs = ctx.getSharedPreferences("chord-training", Context.MODE_PRIVATE);
        for (int i = 0; i < LESSONS.length; i++) t.passed[i] = prefs.getBoolean("passed" + i, false);
        t.lesson = Math.max(0, Math.min(LESSONS.length - 1, prefs.getInt("lesson", 0)));
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                attached = true;
                main.removeCallbacks(tick);
                main.post(tick);
            }

            @Override public void onViewDetachedFromWindow(View v) {
                attached = false;
                main.removeCallbacks(tick);
                stop();
            }
        });
        rebuild();
    }

    View view() {
        return root;
    }

    /** Stops everything sounding and any question waiting to come. */
    void stop() {
        main.removeCallbacks(nextQuestion);
        if (nextPending) {
            nextPending = false;
            rebuild();                  // (shows Next, so the course can go on)
        }
        stopSound();
    }

    private String tr(String s) {
        return cp.tr(s);
    }

    private void save() {
        SharedPreferences.Editor e = prefs.edit();
        for (int i = 0; i < LESSONS.length; i++) e.putBoolean("passed" + i, t.passed[i]);
        e.putInt("lesson", t.lesson);
        e.apply();
    }

    // ---------------------------------------------------------------- sound

    private void noteOn(int n) {
        cp.host.quizMidi(new byte[] {(byte) 0x90, (byte) n, 92});
        sounding.add(n);
    }

    private void noteOff(int n) {
        if (sounding.remove(Integer.valueOf(n))) cp.host.quizMidi(new byte[] {(byte) 0x80, (byte) n, 0});
    }

    private void stopSound() {
        main.removeCallbacksAndMessages(token);
        for (int n : sounding) cp.host.quizMidi(new byte[] {(byte) 0x80, (byte) n, 0});
        sounding.clear();
    }

    private void schedule(List<Play> plays) {
        stopSound();
        long at = SystemClock.uptimeMillis();
        for (Play p : plays) {
            final long start = at, end = at + p.ms;
            for (int n : p.notes) {
                main.postAtTime(() -> noteOn(n), token, start);
                main.postAtTime(() -> noteOff(n), token, end - 30);
            }
            at = end + 60;
        }
    }

    private final Runnable nextQuestion = () -> {
        nextPending = false;
        newQuestion();
    };

    private void postNext(long ms) {
        nextPending = true;
        main.removeCallbacks(nextQuestion);
        main.postDelayed(nextQuestion, ms);
    }

    private void newQuestion() {
        main.removeCallbacks(nextQuestion);
        nextPending = false;
        q = t.make();
        answered = -1;
        heldOkSince = -1;
        shownNotes = "";
        if (!q.plays.isEmpty()) schedule(q.plays);
        else stopSound();
        rebuild();
    }

    private void record(boolean right) {
        t.record(right);
        save();
    }

    private void pick(int i) {
        if (!t.unlocked(i)) {
            hint = tr("Pass the lesson before (8 right of the last 10) to open this one");
            rebuild();
            return;
        }
        hint = null;
        if (t.lesson == i) return;
        t.lesson = i;
        q = null;
        answered = -1;
        t.streak = 0;
        main.removeCallbacks(nextQuestion);
        nextPending = false;
        stopSound();
        save();
        rebuild();
    }

    private void answer(int i) {
        if (q == null || answered >= 0) return;
        boolean right = i == q.right;
        answered = i;
        answeredRight = right;
        record(right);
        if (right) postNext(1100);
        else {
            // the right one, then yours
            List<Play> p = new ArrayList<>(q.each.get(q.right));
            p.addAll(q.each.get(i));
            schedule(p);
        }
        rebuild();
    }

    // ---------------------------------------------------------------- the screen

    private void rebuild() {
        root.removeAllViews();
        holding = null;
        LinearLayout head = cp.row();
        head.addView(cp.heading(tr("Chord training")));
        TextView done = cp.text("   " + tr("{done} of {n} lessons passed").replace("{done}", "" + t.passedCount()).replace("{n}", "" + LESSONS.length), 13, 0xffaaaaaa);
        done.setPadding(0, cp.dp(14), 0, cp.dp(2));
        head.addView(done);
        root.addView(head);

        Cards.Flow lessons = new Cards.Flow(ctx);
        for (int i = 0; i < LESSONS.length; i++) {
            final int k = i;
            boolean open = t.unlocked(i), on = t.lesson == i;
            Button b = cp.small((t.passed[i] ? "\u2714 " : "") + (i + 1) + " " + tr(LESSONS[i][0]), v -> pick(k), null);
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            b.setBackground(cp.look(on ? 0xff4a5a72 : 0xff2f3540, on));
            if (!open) {
                b.setAlpha(0.45f);
                b.setContentDescription((i + 1) + " " + tr(LESSONS[i][0]) + ". " + tr("Pass the lesson before (8 right of the last 10) to open this one"));
            }
            lessons.addView(b);
        }
        root.addView(lessons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (hint != null) root.addView(cp.text(hint, 14, GOLD_TEXT));
        root.addView(cp.text(tr(LESSONS[t.lesson][1]), 14, 0xffbebebe));

        if (q == null) {
            Button start = cp.small("\u25B6 " + tr("Start"), v -> newQuestion(), null);
            start.setTypeface(Typeface.DEFAULT_BOLD);
            root.addView(start);
            root.addView(lastTen());
            return;
        }
        if (q.target != null) {
            TextView big = cp.text(tr("Play") + " " + q.answers[0], 26, GOLD_TEXT);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            root.addView(big);
            if (answered < 0) {
                holding = cp.text(tr("Hold the chord's notes on the FM-1\u2026"), 15, Color.WHITE);
                root.addView(holding);
                LinearLayout r = cp.row();
                r.addView(cp.small(tr("Hear it"), v -> schedule(q.each.get(0)), null));
                r.addView(cp.small(tr("Show me"), v -> {
                    StringBuilder names = new StringBuilder();
                    for (int p : q.target) names.append(names.length() > 0 ? " " : "").append(ChordTheory.NOTE_NAMES[p]);
                    shownNotes = names.toString();
                    answered = 0;
                    answeredRight = false;
                    record(false);
                    schedule(q.each.get(0));
                    rebuild();
                }, tr("The notes, then the next chord")));
                root.addView(r);
            }
        } else {
            LinearLayout r = cp.row();
            r.addView(cp.small("\uD83D\uDD01 " + tr("Hear it again"), v -> schedule(q.plays), null));
            r.addView(cp.small(tr("Arpeggio"), v -> {
                List<Play> p = new ArrayList<>();
                for (Play x : q.plays) for (int n : x.notes) p.add(new Play(new int[] {n}, 380));
                schedule(p);
            }, tr("The same notes one at a time")));
            root.addView(r);
            Cards.Flow answers = new Cards.Flow(ctx);
            for (int i = 0; i < q.answers.length; i++) {
                final int k = i;
                int fill = answered >= 0 && i == q.right ? 0xff3c9650 : answered == i && !answeredRight ? 0xffaa3c32 : 0xff3c3c3c;
                Button b = cp.small(tr(q.answers[i]), v -> answer(k), null);
                b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                b.setMinWidth(cp.dp(96));
                b.setMinimumWidth(cp.dp(96));
                b.setBackground(cp.look(fill, false));
                b.setEnabled(answered < 0);
                b.setTextColor(Color.WHITE);
                answers.addView(b);
            }
            root.addView(answers, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (answered >= 0) {
            if (answeredRight) {
                String msg = t.streak >= 3 ? tr("Right! {n} in a row").replace("{n}", "" + t.streak) : tr("Right!");
                root.addView(cp.text(msg, 17, GREEN));
                if (!nextPending) root.addView(cp.small(tr("Next") + " \u25B6", v -> newQuestion(), null));
            } else {
                String msg = q.target != null ? tr("Its notes:") + " " + shownNotes
                        : tr("It was {x}. You heard it, then yours.").replace("{x}", tr(q.answers[q.right]));
                root.addView(cp.text(msg, 16, RED_TEXT));
                root.addView(cp.small(tr("Next") + " \u25B6", v -> newQuestion(), null));
            }
        }
        root.addView(lastTen());
    }

    private View lastTen() {
        LinearLayout r = cp.row();
        r.addView(cp.text(tr("Last 10"), 13, 0xffa0a0a0));
        r.addView(new Dots(ctx, t.history[t.lesson]), new LinearLayout.LayoutParams(cp.dp(160), cp.dp(18)));
        TextView pass = t.passed[t.lesson] ? cp.text("  " + tr("Lesson passed") + " \u2714", 14, GREEN) : cp.text("  " + tr("8 of 10 to pass"), 13, 0xffa0a0a0);
        r.addView(pass);
        return r;
    }

    private static final class Dots extends View {
        private final List<Boolean> h;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Dots(Context c, List<Boolean> h) {
            super(c);
            this.h = new ArrayList<>(h);
            StringBuilder s = new StringBuilder();
            int good = 0;
            for (boolean x : h) if (x) good++;
            s.append(good).append(" / ").append(h.size());
            setContentDescription(s.toString());
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth() / 10f, rad = Math.min(w, getHeight()) * 0.36f;
            for (int i = 0; i < 10; i++) {
                p.setColor(i < h.size() ? (h.get(i) ? 0xff5ac86e : 0xffc85046) : 0xff3c3c3c);
                cv.drawCircle(w * i + w / 2, getHeight() / 2f, rad, p);
            }
        }
    }

    // ---------------------------------------------------------------- the clock (Play it yourself watches the keys)

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!attached) return;
            if (!root.isShown()) {
                if (!sounding.isEmpty() || nextPending) stop();
                main.postDelayed(this, 300);
                return;
            }
            watchKeys();
            main.postDelayed(this, 40);
        }
    };

    private void watchKeys() {
        if (q == null || q.target == null || answered >= 0) return;
        int[] down = cp.host.keysDown();
        boolean[] in = new boolean[12];
        for (int n : down) in[((n % 12) + 12) % 12] = true;
        List<Integer> pcs = new ArrayList<>();
        for (int i = 0; i < 12; i++) if (in[i]) pcs.add(i);
        int[] want = q.target.clone();
        Arrays.sort(want);
        boolean ok = pcs.size() == want.length;
        for (int i = 0; ok && i < want.length; i++) ok = pcs.get(i) == want[i];
        if (ok) {
            long now = SystemClock.uptimeMillis();
            if (heldOkSince < 0) heldOkSince = now;
            if (now - heldOkSince > 350) {
                answered = 0;
                answeredRight = true;
                record(true);
                postNext(1300);
                rebuild();
                return;
            }
        } else heldOkSince = -1;
        if (holding != null) {
            StringBuilder s = new StringBuilder();
            for (int p : pcs) s.append(s.length() > 0 ? " " : "").append(ChordTheory.NOTE_NAMES[p]);
            String line = pcs.isEmpty() ? tr("Hold the chord's notes on the FM-1\u2026") : tr("You're holding") + " " + s;
            if (!line.contentEquals(holding.getText())) holding.setText(line);
        }
    }
}
