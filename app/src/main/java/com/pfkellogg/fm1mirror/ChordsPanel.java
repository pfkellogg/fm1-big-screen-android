package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Chords: the desktop app's chord helper (src/chords.rs) on Android. Pick a key and a mode; the palette shows its
 * chords coloured by kind (orange major, blue minor, grey the rest), a filled dot when every note is in the home key
 * and a hollow one when a note is borrowed, with Roman numerals. Touch a chord to hear it on the FM-1 (it sounds while
 * held; with a TV remote, OK plays it for a moment). Step round the circle of fifths or change the mode to borrow.
 * Build a progression, play and loop it, save it as a MIDI file. Match what I played; the guide keyboard colours each
 * note played: root, chord note, a note of the key, outside the key. The music is ChordTheory's.
 */
final class ChordsPanel {
    interface Host {
        void midi(byte[] m);             // to the FM-1, as the keyboard on the screen sends it
        int[] keysDown();                // keys held now (a keyboard or the FM-1's own)
        String tr(String s);
        void saveMidi(byte[] file, String name);
        boolean connected();
        /** Ask for a music file (MP3, M4A, WAV, FLAC, OGG): `got` gets its Uri, on the screen's thread. */
        default void pickAudio(java.util.function.Consumer<android.net.Uri> got) {}
        /** Ask for the microphone once: `granted` runs (on the screen's thread) when it's allowed. */
        default void askMic(Runnable granted) {}
        /** Download the Rich sounds (the band's drums and base), then run `done` */
        default void getRich(Runnable done) {}
        /** The FM-1's link is a Felucca-family firmware (screen keys on channel 16): see MainActivity.toFm1 */
        default void bandMidi(byte[] m) { midi(m); }
        /** A chord training question: heard, but kept out of the spyglass (its chord name would give the answer away) */
        default void quizMidi(byte[] m) { bandMidi(m); }
    }

    static final int ORANGE = 0xffd68434, BLUE = 0xff4676c8, GREY = 0xff6e6e6e, GOLD = 0xffffd60a;
    static final int[] ROLE_COLOUR = {0xffffc428, 0xff5ad278, 0xff6ea0ff, 0xffeb5050};

    private final Context c;
    final Host host;
    private final Handler main = new Handler();
    final LinearLayout view;

    private ChordTheory.Key home = new ChordTheory.Key(0, 0), shown = home;
    private int inversion, octave, bpm = 90;
    private boolean bass, addOnTap, looping = true;
    private final List<ChordTheory.Step> steps = new ArrayList<>();
    private final List<Integer> sounding = new ArrayList<>();
    private ChordTheory.Chord current;
    private int playingStep = -1;
    private long stepSince;
    private final List<long[]> heard = new ArrayList<>();   // {note, when}
    private int[] lastDown = new int[0];

    private TextView keyLabel, homeLine, status, nowLine;
    private LinearLayout palette, progression, suggestions;
    private Button playButton, rootButton, modeButton;
    private final Button[] invButtons = new Button[4];
    private TextView octLabel;
    private Guide guide;
    private boolean alive;

    ChordsPanel(Context c, Host host) {
        this.c = c;
        this.host = host;
        view = new LinearLayout(c);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(14), dp(6), dp(14), dp(18));
        build();
    }

    String tr(String s) {
        return host.tr(s);
    }

    // ---------------------------------------------------------------- the layout

    private void build() {
        LinearLayout keyRow = row();
        keyLabel = text(tr("Key"), 18, Color.WHITE);
        keyRow.addView(keyLabel);
        keyRow.addView(small("\u25C0", v -> { shown = shown.fifths(-1); refresh(); }, tr("A fifth down")));
        rootButton = small("C", v -> { shown = new ChordTheory.Key(shown.root + 1, shown.mode); refresh(); }, tr("Next root note"));
        keyRow.addView(rootButton);
        modeButton = small("Major", v -> { shown = new ChordTheory.Key(shown.root, (shown.mode + 1) % ChordTheory.MODES.length); refresh(); }, tr("Next mode"));
        keyRow.addView(modeButton);
        keyRow.addView(small("\u25B6", v -> { shown = shown.fifths(1); refresh(); }, tr("A fifth up")));
        view.addView(keyRow);

        LinearLayout homeRow = row();
        homeLine = text("", 16, 0xffd0d0d0);
        homeRow.addView(homeLine);
        homeRow.addView(small(tr("Make this home"), v -> { home = shown; refresh(); }, null));
        homeRow.addView(small(tr("Back home"), v -> { shown = home; refresh(); }, null));
        view.addView(homeRow);
        view.addView(text(tr("\u25CF every note in the home key   \u25CB a borrowed note"), 13, 0xffa0a0a0));

        palette = new LinearLayout(c);
        palette.setOrientation(LinearLayout.VERTICAL);
        view.addView(palette);

        LinearLayout inv = row();
        inv.addView(text(tr("Inversion"), 16, 0xffd0d0d0));
        String[] names = {tr("Root"), "1st", "2nd", "3rd"};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            invButtons[i] = small(names[i], v -> { inversion = k; refresh(); }, null);
            inv.addView(invButtons[i]);
        }
        view.addView(inv);
        LinearLayout oct = row();
        oct.addView(text(tr("Octave"), 16, 0xffd0d0d0));
        oct.addView(small("\u2212", v -> { octave = Math.max(-2, octave - 1); refresh(); }, tr("An octave down")));
        octLabel = text("+0", 16, Color.WHITE);
        oct.addView(octLabel);
        oct.addView(small("+", v -> { octave = Math.min(2, octave + 1); refresh(); }, tr("An octave up")));
        CheckBox b = check(tr("Bass note"), bass, on -> bass = on);
        oct.addView(b);
        view.addView(oct);

        view.addView(heading(tr("Progression")));
        view.addView(check(tr("Tapping a chord adds it"), addOnTap, on -> { addOnTap = on; refresh(); }));
        progression = new LinearLayout(c);
        progression.setOrientation(LinearLayout.VERTICAL);
        view.addView(progression);
        LinearLayout play = row();
        playButton = small("\u25B6 " + tr("Play"), v -> { if (playingStep >= 0) stop(); else start(); }, null);
        play.addView(playButton);
        play.addView(check(tr("Loop"), looping, on -> looping = on));
        play.addView(small("\u2212", v -> { bpm = Math.max(40, bpm - 5); refresh(); }, tr("Slower")));
        status = text("90 BPM", 16, Color.WHITE);
        play.addView(status);
        play.addView(small("+", v -> { bpm = Math.min(200, bpm + 5); refresh(); }, tr("Faster")));
        view.addView(play);
        // Clear sits with Save: on the play row it had no room left and stood its letters on end
        LinearLayout save = row();
        save.addView(small(tr("Save as a MIDI file\u2026"), v -> {
            if (steps.isEmpty()) return;
            String when = new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm", java.util.Locale.US).format(new java.util.Date());
            host.saveMidi(ChordTheory.midiFile(steps, bpm, inversion, octave, bass), "FM-1 Big Screen chords " + when + ".mid");
        }, null));
        save.addView(small(tr("Clear"), v -> { stop(); steps.clear(); refresh(); }, null));
        view.addView(save);

        view.addView(heading(tr("Match what I played")));
        LinearLayout m = row();
        m.addView(small(tr("Find chords for my notes"), v -> suggest(), null));
        nowLine = text("", 16, 0xffd0d0d0);
        m.addView(nowLine);
        view.addView(m);
        suggestions = row();
        view.addView(suggestions);

        view.addView(heading(tr("Guide: your notes against the chord")));
        guide = new Guide(c);
        view.addView(guide, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(90)));
        LinearLayout legend = row();
        String[] roles = {tr("root"), tr("chord note"), tr("in the key: a passing note"), tr("outside the key")};
        for (int i = 0; i < 4; i++) legend.addView(text("\u25A0 " + roles[i] + "   ", 13, ROLE_COLOUR[i]));
        view.addView(legend);
        view.addView(text(tr("Tip: bass lines love the root; arpeggios use the chord notes; melodies are mostly chord notes with a few passing notes between."), 13, 0xffa0a0a0));
        refresh();
    }

    /** Starts the clock (the dialog shown). */
    void opened() {
        alive = true;
        main.post(tick);
    }

    /** Stops everything sounding (the dialog closed). */
    void close() {
        alive = false;
        stop();
        allOff();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!alive) return;
            step();
            listen();
            guide.invalidate();
            main.postDelayed(this, 20);
        }
    };

    // ---------------------------------------------------------------- what's on screen now

    private void refresh() {
        rootButton.setText(ChordTheory.NOTE_NAMES[shown.root]);
        modeButton.setText(tr(ChordTheory.MODE_NAMES[shown.mode]));
        homeLine.setText(shown.equals(home) ? tr("Home key:") + " " + home.name() : tr("Borrowing from") + " " + shown.name() + "   ");
        homeLine.setTextColor(shown.equals(home) ? 0xffd0d0d0 : GOLD);
        for (int i = 0; i < 4; i++) {
            boolean on = inversion == i;
            invButtons[i].setTextColor(on ? GOLD : Color.WHITE);
        }
        octLabel.setText((octave >= 0 ? "+" : "") + octave);
        status.setText(bpm + " BPM");
        playButton.setText(playingStep >= 0 ? "\u25A0 " + tr("Stop") : "\u25B6 " + tr("Play"));

        palette.removeAllViews();
        List<List<ChordTheory.Chord>> rows = shown.palette();
        for (int r = 0; r < rows.size(); r++) {
            palette.addView(text(tr(ChordTheory.Key.ROWS[r]), 14, 0xffbdbdbd));
            Cards.Flow f = new Cards.Flow(c);
            for (ChordTheory.Chord ch : rows.get(r)) f.addView(chordButton(ch, ch.roman(home)));
            palette.addView(f);
        }

        progression.removeAllViews();
        if (steps.isEmpty()) {
            progression.addView(text(addOnTap ? tr("Tap chords to add them.") : tr("Tick \"Tapping a chord adds it\", then tap chords."), 15, 0xffbdbdbd));
        } else {
            Cards.Flow f = new Cards.Flow(c);
            for (int i = 0; i < steps.size(); i++) {
                final int k = i;
                ChordTheory.Step s = steps.get(i);
                Button b = new Button(c);
                b.setAllCaps(false);
                b.setText(s.chord.name() + " \u00B7 " + s.beats);
                b.setSingleLine(true);
                b.setMinWidth(dp(64));
                b.setMinimumWidth(dp(64));
                b.setPadding(dp(10), 0, dp(10), 0);
                b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                b.setTextColor(Color.WHITE);
                b.setBackground(look(k == playingStep || k == bandStep ? 0xffc8a000 : colour(s.chord), false));
                b.setContentDescription(s.chord.name() + ", " + s.beats + " " + tr("beats") + ". " + tr("Tap: change its length. Hold: remove it."));
                b.setOnClickListener(v -> { s.beats = s.beats >= 8 ? 1 : s.beats * 2; refresh(); });
                b.setOnLongClickListener(v -> { steps.remove(k); if (playingStep >= steps.size()) stop(); refresh(); return true; });
                f.addView(b, margins(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
            }
            progression.addView(f);
            progression.addView(text(tr("Tap a chord: 1, 2, 4 or 8 beats. Hold it: remove it."), 13, 0xffa0a0a0));
        }
    }

    int colour(ChordTheory.Chord ch) {
        int k = ch.kind();
        return k == ChordTheory.MAJOR ? ORANGE : k == ChordTheory.MINOR ? BLUE : GREY;
    }

    private Button chordButton(ChordTheory.Chord ch, String roman) {
        Button b = new Button(c);
        b.setAllCaps(false);
        boolean inHome = ch.inKey(home);
        b.setText(ch.name() + (inHome ? " \u25CF" : " \u25CB") + "\n" + roman);
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(4), dp(2), dp(4), dp(2));
        b.setBackground(look(colour(ch), ch.equals(current)));
        b.setContentDescription(ch.name() + ", " + roman + (inHome ? "" : ", " + tr("borrowed")));
        b.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                pressed(ch);
                v.setPressed(true);
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                if (playingStep < 0) allOff();
                return true;
            }
            return false;
        });
        b.setOnClickListener(v -> {                      // a TV remote's OK (touch is handled above)
            pressed(ch);
            main.postDelayed(() -> { if (playingStep < 0) allOff(); }, 900);
        });
        b.setLayoutParams(margins(dp(70), dp(56)));
        return b;
    }

    private void pressed(ChordTheory.Chord ch) {
        if (!host.connected()) {
            nowLine.setText(tr("Plug in the FM-1 to hear the chords on it."));
        }
        stop();
        allOff();
        current = ch;
        on(ch.voicing(inversion, octave, bass));
        if (addOnTap) steps.add(new ChordTheory.Step(ch, 4));
        refresh();
    }

    // ---------------------------------------------------------------- for the Band, the analyzer and the courses

    /** The progression as it is now (a copy). */
    List<ChordTheory.Step> steps() { List<ChordTheory.Step> v = new ArrayList<>(); for (ChordTheory.Step s : steps) v.add(new ChordTheory.Step(s.chord, s.beats)); return v; }
    int bpm() { return bpm; }
    int inversion() { return inversion; }
    int octave() { return octave; }
    /** The step the Band is playing (lit in the progression), or -1. */
    void bandAt(int i) { if (i != bandStep) { bandStep = i; view.post(this::refresh); } }
    private int bandStep = -1;
    /** Make these the progression, at this tempo, in this key (the analyzer's Use these chords). */
    void setProgression(List<ChordTheory.Step> v, int bpm, ChordTheory.Key key) {
        stop(); allOff();
        steps.clear(); steps.addAll(v);
        this.bpm = Math.max(40, Math.min(200, bpm));
        home = key; shown = key;
        refresh();
    }
    /** A chord heard for a moment (the analyzer's timeline). */
    void hear(ChordTheory.Chord ch) {
        stop(); allOff();
        current = ch;
        on(ch.voicing(inversion, octave, bass));
        view.postDelayed(this::allOff, 1200);
    }
    /** Extra sections under the progression (the Band, Analyze a song, the courses): added by MainActivity. */
    void addSection(View v) { view.addView(v); }

    // ---------------------------------------------------------------- sound

    private void on(int[] notes) {
        for (int n : notes) {
            host.midi(new byte[] {(byte) 0x90, (byte) n, 96});
            sounding.add(n);
        }
    }

    private void allOff() {
        for (int n : sounding) host.midi(new byte[] {(byte) 0x80, (byte) n, 0});
        sounding.clear();
    }

    private void start() {
        if (steps.isEmpty()) return;
        allOff();
        playingStep = 0;
        stepSince = SystemClock.uptimeMillis();
        current = steps.get(0).chord;
        on(current.voicing(inversion, octave, bass));
        refresh();
    }

    private void stop() {
        if (playingStep < 0) return;
        playingStep = -1;
        allOff();
        refresh();
    }

    private void step() {
        if (playingStep < 0) return;
        if (steps.isEmpty()) { stop(); return; }
        long beat = 60000L / Math.max(20, bpm);
        long now = SystemClock.uptimeMillis();
        ChordTheory.Step s = steps.get(Math.min(playingStep, steps.size() - 1));
        if (now - stepSince < s.beats * beat) return;
        allOff();
        int next = playingStep + 1;
        if (next >= steps.size()) {
            if (!looping) { stop(); return; }
            next = 0;
        }
        playingStep = next;
        stepSince += s.beats * beat;
        if (now - stepSince > beat) stepSince = now;      // (a long pause: start the beat now)
        current = steps.get(next).chord;
        on(current.voicing(inversion, octave, bass));
        refresh();
    }

    // ---------------------------------------------------------------- listening

    private void listen() {
        int[] down = host.keysDown();
        long now = SystemClock.uptimeMillis();
        for (int n : down) {
            boolean was = false;
            for (int l : lastDown) if (l == n) was = true;
            if (!was && !sounding.contains(n)) heard.add(new long[] {n, now});
        }
        lastDown = down;
        while (!heard.isEmpty() && now - heard.get(0)[1] > 8000) heard.remove(0);
        List<Integer> mine = new ArrayList<>();
        for (int n : down) if (!sounding.contains(n)) mine.add(n);
        if (mine.size() >= 2) {
            int[] a = new int[mine.size()];
            for (int i = 0; i < a.length; i++) a[i] = mine.get(i);
            String name = Chord.name(a);
            if (name != null && host.connected()) nowLine.setText(tr("Playing now:") + " " + name);
        }
    }

    private void suggest() {
        int[] notes = new int[heard.size()];
        for (int i = 0; i < notes.length; i++) notes[i] = (int) heard.get(i)[0];
        suggestions.removeAllViews();
        if (notes.length == 0) {
            nowLine.setText(tr("Play a few notes first (on your keyboard or the FM-1)."));
            return;
        }
        Cards.Flow f = new Cards.Flow(c);
        for (ChordTheory.Chord ch : ChordTheory.matches(notes, home, 6)) f.addView(chordButton(ch, ch.roman(home)));
        suggestions.addView(f, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** C3 to B4, your notes coloured by how they sit with the chord (folded into these two octaves). */
    private final class Guide extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Guide(Context c) {
            super(c);
        }

        @Override protected void onDraw(Canvas cv) {
            int[] down = host.keysDown();
            boolean[] on = new boolean[24];
            for (int n : down) on[(n >= 48 && n < 72) ? n - 48 : n % 12] = true;
            float w = getWidth() / 14f, h = getHeight();
            int[] white = {0, 2, 4, 5, 7, 9, 11};
            for (int o = 0; o < 2; o++)
                for (int i = 0; i < 7; i++) {
                    int k = o * 12 + white[i];
                    r.set((o * 7 + i) * w + 1, 0, (o * 7 + i + 1) * w - 1, h);
                    p.setColor(on[k] ? ROLE_COLOUR[ChordTheory.role(48 + k, current, home)] : 0xffe8e8e8);
                    cv.drawRoundRect(r, 4, 4, p);
                }
            int[] black = {1, 3, 6, 8, 10};
            float[] at = {1, 2, 4, 5, 6};
            for (int o = 0; o < 2; o++)
                for (int i = 0; i < 5; i++) {
                    int k = o * 12 + black[i];
                    float x = (o * 7 + at[i]) * w;
                    r.set(x - w * 0.3f, 0, x + w * 0.3f, h * 0.6f);
                    p.setColor(on[k] ? ROLE_COLOUR[ChordTheory.role(48 + k, current, home)] : 0xff202020);
                    cv.drawRoundRect(r, 3, 3, p);
                }
        }
    }

    // ---------------------------------------------------------------- little helpers

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    GradientDrawable look(int colour, boolean outlined) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        g.setCornerRadius(dp(6));
        if (outlined) g.setStroke(dp(3), Color.WHITE);
        return g;
    }

    ViewGroup.MarginLayoutParams margins(int w, int h) {
        ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(w, h);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        return lp;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    TextView text(String s, float size, int colour) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTextColor(colour);
        t.setPadding(0, dp(4), dp(8), dp(4));
        return t;
    }

    TextView heading(String s) {
        TextView t = text(s, 18, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(14), 0, dp(2));
        return t;
    }

    Button small(String s, View.OnClickListener l, String spoken) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(s);
        b.setSingleLine(true);
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        b.setTextColor(Color.WHITE);
        b.setBackground(look(0xff2f3540, false));
        b.setPadding(dp(12), dp(4), dp(12), dp(4));
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setStateListAnimator(null);
        if (spoken != null) b.setContentDescription(spoken);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    interface OnCheck {
        void on(boolean v);
    }

    CheckBox check(String s, boolean v, OnCheck l) {
        CheckBox b = new CheckBox(c);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        b.setChecked(v);
        b.setOnCheckedChangeListener((x, on) -> l.on(on));
        return b;
    }
}
