package com.pfkellogg.fm1mirror;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The Slot Editor's page (the desktop's "Effects on your slots"): pick a slot, hear it on this device, turn the
 * effects on together, put another sound in, save it in the FM-1, or undo. The slots stay at the top and Save and
 * Undo at the bottom while the middle scrolls. Back is at the very place of the button that opened it.
 */
final class SlotsPage extends FrameLayout {
    static final int REQ_FILE = 4715;
    private static final int PAPER = 0xff16171b, INK = 0xffe6e6e6, GREY = 0xffa9adb5, GOLD = 0xfff2c04c, RED = 0xffff8a80, GREEN = 0xff70de94, BLUE = 0xff6fa8dc;

    private final MainActivity act;
    private final Supplier<Fm1Port> port;
    private final float dp;
    private final Slots slots;
    private JSONObject fixed;
    private JSONObject s = new JSONObject();
    private String[] names;
    private int[] recs;
    /** What each part was last built for: built again only when that changes (a TV remote's focus stays). */
    private String bringFor = "", songsFor = "", facesFor = "";

    private final Flow slotRow, bringRow, songRow, readyRow, studioRow, guitarRow, faceRow;
    private final LinearLayout body, faders, work, intro, hear;
    private final TextView at, says, made, note;
    private final Wave wave;
    private final Bar progress;
    private final Button save, undo;
    private final Fader[] knobs;
    private final List<Fader> params = new ArrayList<>();
    /** Every chip on the page: whether it's on, asked at each change. */
    private final List<Runnable> chips = new ArrayList<>(), faceChips = new ArrayList<>(), bringChips = new ArrayList<>(), songChips = new ArrayList<>();
    final View back;

    SlotsPage(MainActivity a, Supplier<Fm1Port> port, Runnable close) throws JSONException {
        super(a);
        act = a;
        this.port = port;
        dp = getResources().getDisplayMetrics().density;
        setBackgroundColor(PAPER);
        setClickable(true);
        fixed = Slots.fixed();
        LinearLayout col = column();
        boolean tv = a.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK);
        int edge = tv ? 24 : 0;                                   // (a TV crops the picture's edges)
        col.setPadding(px(14 + edge), px(10 + edge / 2), px(66 + edge), px(10 + edge / 2));   // (the right edge is Back's)
        intro = column();
        intro.addView(text(tr("Slot Editor"), 24, GOLD, true));
        intro.addView(text(tr("USR means user: these four slots are yours to fill. SLOOP's own sounds are built in and stay as they are.") + " " + tr("Pick a slot, press play and try the effects: you hear it here at once. Save puts it in the FM-1."), 16, GREY, false));
        col.addView(intro);
        col.addView(slotRow = new Flow(a));
        for (int i = 0; i < 4; i++) {
            final int n = i;
            Button b = chip(chips, () -> s.optInt("slot", -1) == n && !s.isNull("slot"), () -> open(n));
            b.setMinWidth(px(150));
            slotRow.addView(b);
        }
        col.addView(at = text("", 22, GOLD, true));               // (always in sight: the slot being worked on)
        col.addView(says = text("", 18, GREEN, true));
        col.addView(progress = new Bar(a), new LinearLayout.LayoutParams(px(460), px(14)));

        ScrollView scroll = new ScrollView(a);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setFocusable(false);                               // (its buttons take a remote's focus, not the empty page)
        body = column();
        body.addView(bringRow = new Flow(a));
        body.addView(made = text("", 16, INK, false));
        work = column();
        body.addView(work);
        work.addView(songRow = new Flow(a));
        hear = new LinearLayout(a);                               // (stays in sight: heard while the sliders turn)
        hear.setGravity(Gravity.CENTER_VERTICAL);
        Button play = chip(chips, () -> s.optBoolean("playing"), () -> slotsAct(s.optBoolean("playing") ? "stop" : "play", 0, 0));
        play.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        chips.add(() -> {
            boolean on = s.optBoolean("playing");
            play.setText(on ? "\u275A\u275A" : "\u25B6");
            play.setContentDescription(tr(on ? "Pause" : "Play"));
        });
        play.setMinWidth(px(72));
        hear.addView(play);
        hear.addView(wave = new Wave(a), new LinearLayout.LayoutParams(0, px(64), 1));
        for (int i = 0; i < 2; i++) {
            final boolean plain = i == 0;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = px(6);
            hear.addView(word(chips, plain ? "Before" : "After", () -> s.optBoolean("plain") == plain, () -> slotsAct("plain", plain ? 1 : 0, 0)), lp);
        }

        work.addView(text(tr("Effects: tap any, together too"), 16, GREY, false));
        work.addView(readyRow = new Flow(a));
        JSONArray r = fixed.getJSONArray("ready");
        final int music = fixed.getInt("music");
        final Flow musicRow = new Flow(a);
        for (int i = 0; i < r.length(); i++) {
            final int n = i;
            (i < music ? readyRow : musicRow).addView(word(chips, r.getString(i), () -> (s.optLong("ready") >> n & 1) == 1, () -> slotsAct("try", n, 0)));
        }
        Button none = word(chips, "No effects", () -> false, () -> slotsAct("clear", 0, 0));
        chips.add(() -> able(none, !s.optBoolean("none", true)));
        readyRow.addView(none);
        work.addView(text(tr("Music: one key plays the style"), 16, GREY, false));
        work.addView(musicRow);
        JSONArray k = fixed.getJSONArray("rack");
        int studio = fixed.getInt("studio");
        studioRow = new Flow(a);
        guitarRow = new Flow(a);
        for (int i = 0; i < k.length(); i++) {
            final int kind = i + 1;
            if (k.getString(i).equals("George")) continue;          // (taken out of the Slot Editor; the others keep their numbers)
            (i < studio ? studioRow : guitarRow).addView(word(chips, k.getString(i), () -> (s.optLong("rack") >> kind & 1) == 1, () -> slotsAct("pick", kind, 0)));
        }
        work.addView(text(tr("Studio Effects"), 16, GREY, false));
        work.addView(studioRow);
        work.addView(text(tr("Guitars"), 16, GREY, false));
        work.addView(guitarRow);
        faders = column();
        faders.setBackground(ProLookBox(0xff1f2127));
        faders.setPadding(px(10), px(8), px(10), px(8));
        faders.addView(faceRow = new Flow(a));
        work.addView(faders, margins(0, 8));

        JSONArray kn = fixed.getJSONArray("knobs");
        knobs = new Fader[kn.length()];
        for (int i = 0; i < knobs.length; i++) {
            JSONObject o = kn.getJSONObject(i);
            final int n = i;
            knobs[i] = new Fader(a, o.getString("n"), o.getInt("lo"), o.getInt("hi"), 1, "", o.getString("tip"), v -> slotsTurn("knob", n, v));
        }
        work.addView(pairs(knobs), margins(0, 8));
        Flow more = new Flow(a);
        more.addView(word(chips, "Backwards", () -> s.optBoolean("back"), () -> slotsAct("back", 0, 0)));
        more.addView(word(chips, "Taj Mahal dome", () -> s.optBoolean("taj"), () -> slotsAct("taj", 0, 0)));
        work.addView(more);
        work.addView(note = text(tr("These recordings repeat while a key is held, so LENGTH does nothing here. Play holds the note for two seconds."), 15, GREY, false));
        scroll.addView(body);
        col.addView(hear);
        col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout foot = new LinearLayout(a);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.addView(save = act.button("", v -> { if (ready()) slotsAct("save", 0, 0); }));
        save.setBackground(ProLookBox(GOLD));
        save.setTextColor(Color.BLACK);
        foot.addView(undo = act.button("", v -> { if (ready()) slotsAct("undo", 0, 0); }));
        col.addView(foot);
        addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        back = new Cards.SlotsButton(a, dp, true);
        back.setOnClickListener(v -> close.run());
        addView(back, new LayoutParams(px(46), px(46), Gravity.TOP | Gravity.START));
        slots = new Slots(a, port, new Slots.Seen() {
            @Override public void state(JSONObject o, float[] shape) { s = o; if (shape != null) wave.shape = shape; show(); }
            @Override public void names(String[] n, int[] r) { names = n; recs = r; show(); }
        });
        show();
    }

    /** Back at the place of the button that opened the page (both in this window). */
    void backAt(View opener) {
        int[] o = new int[2], me = new int[2];
        opener.getLocationInWindow(o);
        getLocationInWindow(me);
        back.setX(o[0] - me[0]);
        back.setY(o[1] - me[1]);
    }

    /** A remote's focus onto the page: the slot open or the first, else Back. */
    void land() {
        landed = names != null;
        View v = slotRow.getChildAt(s.isNull("slot") ? 0 : s.optInt("slot"));
        if (!v.isEnabled() || !v.requestFocusFromTouch()) back.requestFocusFromTouch();
    }

    private boolean landed, worked;

    boolean heard(byte[] m) { return slots.heard(m); }
    boolean writing() { return slots.writing; }
    void shown(boolean on) {
        if (!on) { slotsAct("stop", 0, 0); slotsAct("recstop", 0, 0); slotsAct("stop", 0, 0); }
        else { slots.askNames(); show(); post(tick); }
    }
    void close() { slots.close(); }

    private void slotsAct(String w, int a, int b) { slots.act(w, a, b); }
    private void slotsTurn(String w, int a, int b) { slots.turn(w, a, b); }

    private void open(int n) {
        if (!ready()) return;
        if (!s.isNull("slot") && s.optInt("slot", -1) == n) return;
        // (what's changed here and not saved would be gone: ask)
        boolean unsaved = !s.isNull("slot") && s.optInt("slot", -1) >= 0 && !s.optBoolean("saved", true) && (!s.optBoolean("none", true) || !s.isNull("made"));
        if (!unsaved) { slotsAct("open", n, 0); return; }
        act.dialog().setTitle(I18n.trf("USR{} has changes you haven't saved.", s.optInt("slot") + 1))
                .setPositiveButton(I18n.trf("Leave them, open USR{}", n + 1), (d, w) -> slotsAct("open", n, 0))
                .setNegativeButton(tr("Stay here"), null).show();
    }

    /** The FM-1 can be asked now. */
    private boolean ready() { return Slots.usable(port.get()) && s.isNull("job"); }

    /** While the page shows: the cable coming and going, and where the sound is. */
    private final Runnable tick = new Runnable() {
        private boolean was;
        @Override public void run() {
            if (getVisibility() != VISIBLE || !isAttachedToWindow()) return;
            boolean now = Slots.usable(port.get());
            if (now != was) {
                was = now;
                if (!now) names = null;
                slots.askNames();
                show();
            }
            float at = Slots.at();
            if (at > -1.5f && (at >= 0 || wave.at >= 0)) { wave.at = at; wave.invalidate(); }
            postDelayed(this, 40);
        }
    };

    // ---- what the state says, shown

    private void show() {
        Fm1Port p = port.get();
        boolean usb = Slots.usable(p), job = !s.isNull("job") && s.has("job"), slot = s.has("slot") && !s.isNull("slot");
        int n = s.optInt("slot", 0) + 1;
        for (int i = 0; i < 4; i++) {
            Button b = (Button) slotRow.getChildAt(i);
            boolean known = names != null && i < names.length;
            b.setText("USR" + (i + 1) + (known ? "  " + (recs[i] == 0 ? tr("empty") : names[i]) : ""));
            able(b, usb && known && !job);
        }
        if (!landed && names != null && back.isFocused()) land();   // (the names came after the page opened)
        if (worked && !job && !isInTouchMode()) land();          // (the slots rested meanwhile: a remote's focus comes back)
        worked = job;
        String t = s.optString("says", "");
        int c = s.optBoolean("bad") ? RED : GREEN;
        if (job) { t = I18n.trf(s.optBoolean("writing") ? "Saving in USR{}. Keep the FM-1 connected." : "Reading USR{} from the FM-1", n); c = INK; }
        else if (p == null) { t = tr("Connect the FM-1: its cable, or its Wi-Fi."); c = INK; }
        else if (!usb) { t = tr("The Slot Editor needs the USB cable or the FM-1's Wi-Fi: Bluetooth is too slow for it."); c = INK; }
        else if (names == null) { t = tr("Looking for your slots. They work with the SLOOP firmware."); c = INK; }
        else if (getting) { t = tr("Downloading…"); c = INK; }
        else if (slots.bringing) { t = tr("Making it fit"); c = INK; }
        else if (slot && t.isEmpty() && s.optBoolean("earlier") && !s.optBoolean("blank") && !s.optBoolean("broken")) { t = tr("This slot has effects from an earlier visit. Undo brings the original back."); c = INK; }
        else if (!slot && t.isEmpty()) { t = tr("Tap the slot you want to work on."); c = INK; }
        says.setText(tr(t));
        says.setTextColor(c);
        says.setVisibility(t.isEmpty() ? GONE : VISIBLE);
        progress.setVisibility(job ? VISIBLE : GONE);
        progress.part = (float) s.optDouble("job", 0);
        progress.invalidate();

        JSONArray songs = s.optJSONArray("songs");
        boolean has = songs != null && songs.length() > 0;
        boolean can = slot && (s.optBoolean("orig") || s.optBoolean("blank"));
        body.setVisibility(slot && (has || can) ? VISIBLE : INVISIBLE);
        work.setVisibility(has ? VISIBLE : GONE);
        hear.setVisibility(slot && has ? VISIBLE : GONE);
        intro.setVisibility(slot ? GONE : VISIBLE);
        bring(can, job);
        songs(songs);
        faces();
        JSONArray v = s.optJSONArray("v");
        if (v != null) for (int i = 0; i < knobs.length; i++) knobs[i].at(v.optInt(i));
        note.setVisibility(s.optBoolean("ring") ? VISIBLE : GONE);
        JSONObject m = s.optJSONObject("made");
        made.setVisibility(m == null ? GONE : VISIBLE);
        if (m != null) made.setText(m.optString("name") + ". " + m.optString("says"));

        boolean named = slot && names != null && n <= names.length && recs[n - 1] != 0;
        at.setVisibility(slot ? VISIBLE : GONE);
        if (slot) at.setText(I18n.trf("You are working on slot {}", n) + ": " + (named ? names[n - 1] : tr("empty")) + (has && !job && !s.optBoolean("saved") ? "  \u2022  " + tr("not saved yet") : ""));
        boolean saved = s.optBoolean("saved"), broken = s.optBoolean("broken");
        boolean touched = !s.optBoolean("original", true);        // (the slot holds something we put there)
        save.setText(!slot ? tr("Save") : saved && !touched ? tr("Save: pick an effect first") : saved ? I18n.trf("Saved in USR{}", n) : I18n.trf("Save in USR{}", n));
        undo.setText(tr(s.optBoolean("blank") ? "Undo: empty again" : "Undo: the original back"));
        able(save, usb && slot && !job && has && (broken || !saved));
        able(undo, usb && slot && !job && (broken || !s.optBoolean("original", true)));
        for (List<Runnable> l : java.util.Arrays.asList(chips, bringChips, songChips, faceChips)) for (Runnable r : l) r.run();
        wave.invalidate();
    }

    private void songs(JSONArray a) {
        String f = a + "" + s.optBoolean("tuneful");
        if (f.equals(songsFor)) return;
        songsFor = f;
        songRow.removeAllViews();
        songChips.clear();
        if (a == null) return;
        boolean tuneful = s.optBoolean("tuneful");
        if (tuneful) songRow.addView(word(songChips, "Play a tune", () -> s.optBoolean("tune"), () -> slotsAct("tune", 0, 0)));
        for (int i = 0; i < a.length(); i++) {
            final int n = i;
            songRow.addView(word(songChips, a.optString(i), () -> s.optInt("song") == n && !(s.optBoolean("tuneful") && s.optBoolean("tune")), () -> slotsAct("song", n, 0)));
        }
    }

    /** The faders of the Studio Effect or guitar being looked at, and whose others there are. */
    private void faces() {
        int look = s.optInt("look");
        faders.setVisibility(look > 0 ? VISIBLE : GONE);
        JSONArray p = s.optJSONArray("params"), sw = s.optJSONArray("switches"), rack = fixed.optJSONArray("rack");
        String f = look + "/" + s.optLong("rack");
        if (look > 0 && p != null && sw != null && rack != null && !f.equals(facesFor)) {
            facesFor = f;
            faceRow.removeAllViews();
            faceChips.clear();
            if (faders.getChildCount() > 1) faders.removeViews(1, faders.getChildCount() - 1);
            for (int i = 0; i < rack.length(); i++) {
                final int kind = i + 1;
                if ((s.optLong("rack") >> kind & 1) == 1) faceRow.addView(word(faceChips, rack.optString(i), () -> s.optInt("look") == kind, () -> slotsAct("look", kind, 0)));
            }
            for (int i = 0; i < sw.length(); i++) {
                final int n = i;
                faceRow.addView(word(faceChips, sw.optJSONObject(i).optString("n"), () -> {
                    JSONArray w = s.optJSONArray("switches");
                    return w != null && w.optJSONObject(n) != null && w.optJSONObject(n).optBoolean("on");
                }, () -> slotsAct("switch", n, 0)));
            }
            if (look == 7) for (int i = 1; i <= 3; i++) {
                final int mode = i;
                faceRow.addView(word(faceChips, new String[] {"I", "II", "I+II"}[i - 1], () -> s.optInt("juno") == mode, () -> slotsAct("juno", mode, 0)));
            }
            faceRow.addView(word(faceChips, "Reset", () -> false, () -> slotsAct("reset", 0, 0)));
            params.clear();
            Fader[] all = new Fader[p.length()];
            for (int i = 0; i < all.length; i++) {
                JSONObject o = p.optJSONObject(i);
                final int n = i;
                all[i] = new Fader(act, tr(o.optString("n")), (int) o.optDouble("lo"), (int) o.optDouble("hi"), o.optDouble("k", 1), o.optString("u"), "", v -> slotsTurn("param", n, v));
                params.add(all[i]);
            }
            faders.addView(pairs(all));
        }
        for (int i = 0; p != null && i < params.size() && i < p.length(); i++) params.get(i).at(p.optJSONObject(i).optInt("v"));
    }

    // ---- another sound for the slot

    private void bring(boolean can, boolean job) {
        JSONObject m = s.optJSONObject("made");
        boolean rec = !s.isNull("rec") && s.has("rec");
        bringRow.setVisibility(can ? VISIBLE : GONE);
        String f = rec + "/" + (m == null ? "" : m.optInt("takes") + "" + m.optBoolean("kit") + m.optString("name")) + s.optBoolean("other") + s.optBoolean("blank");
        if (!f.equals(bringFor)) {
            bringFor = f;
            bringRow.removeAllViews();
            bringChips.clear();
            if (rec) {
                Button b = word(bringChips, "Stop", () -> true, () -> slotsAct("recstop", 0, 0));
                bringRow.addView(b);
                TextView t = text("", 17, INK, true);
                bringChips.add(() -> {
                    double at = s.optDouble("rec", 0);
                    t.setText(at == 0 ? tr("Play the FM-1: recording starts with its first sound")
                            : I18n.trf("{} of {} seconds", String.format(java.util.Locale.US, "%.1f", at), String.format(java.util.Locale.US, "%.1f", s.optDouble("most", 0))));
                });
                bringRow.addView(t);
                return;
            }
            bringRow.addView(idle(word(bringChips, "\u25CF Record the FM-1", () -> false, this::record)));
            bringRow.addView(idle(word(bringChips, "Put another sound here \u25BE", () -> false, this::choose)));
            if (s.optBoolean("other") && !s.optBoolean("blank")) bringRow.addView(idle(word(bringChips, "The slot's own sound again", () -> false, () -> slotsAct("away", 0, 0))));
            if (m != null) {
                boolean several = m.optInt("takes") > 1 && !m.optBoolean("kit");
                if (several) {
                    bringRow.addView(label("Keys"));
                    for (int k : new int[] {4, 6, 8, 12, 16}) if (k <= m.optInt("takes")) made(String.valueOf(k), "keys", k, k);
                }
                bringRow.addView(label("Quality"));
                made("Best", "rate", 22050, 22050);
                made("Good", "rate", 16000, 16000);
                made("Longest", "rate", 11025, 11025);
                if (several) {
                    bringRow.addView(label("Key held"));
                    made("Repeats", "holds", 1, true);
                    made("Plays once", "holds", 0, false);
                }
            }
        }
    }

    private void made(String t, String what, int v, Object is) {
        bringRow.addView(idle(word(bringChips, t, () -> {
            JSONObject m = s.optJSONObject("made");
            return m != null && is.equals(m.opt(what));
        }, () -> slotsAct(what, v, 0))));
    }

    /** A chip that rests while the FM-1 is being read or written, or a sound is on its way. */
    private Button idle(Button b) {
        bringChips.add(() -> able(b, s.isNull("job") && !slots.bringing && !getting));
        return b;
    }

    private void record() {
        if (!Scope.allowed(act)) { act.askMic(this::record); return; }
        if (!slots.record()) act.toast(tr("The FM-1's sound doesn't come to this device: it needs the USB cable."));
    }

    private void choose() {
        List<String> names = new ArrayList<>();
        List<Runnable> does = new ArrayList<>();
        names.add(tr("A sound file from this device…"));
        does.add(act::pickSlotFile);
        if (Birds.packInstalled(act)) {
            names.add(tr("Eight birds, a key each"));
            does.add(() -> go(slots::bringBirds));
            names.add(tr("One bird…"));
            does.add(this::chooseBird);
        } else {
            names.add(tr("Get the 27 birds (a download)"));
            does.add(() -> get(() -> Birds.getPack(act)));
        }
        if (!Sounds.installed(act).contains("piano")) {
            names.add(tr("Get the AIK Grand Piano (a download)"));
            does.add(() -> get(() -> {
                for (Sounds.Pack p : Sounds.list()) if (p.id.equals("piano")) { Sounds.download(act, p); return; }
                throw new java.io.IOException("not in the list");
            }));
        }
        if (!Sounds.installed(act).contains("sitar")) {
            names.add(tr("Get the Sitar (a download)"));
            does.add(() -> get(() -> {
                for (Sounds.Pack p : Sounds.list()) if (p.id.equals("sitar")) { Sounds.download(act, p); return; }
                throw new java.io.IOException("not in the list");
            }));
        }
        for (String id : Sounds.installed(act)) if (!Rich.ID.equals(id)) { names.add(Mellotron.nameOf(id)); does.add(() -> go(() -> slots.bringSound(id))); }
        if (Rich.downloaded(act)) {
            names.add(tr("Guitars…"));
            does.add(() -> chooseRich(24, 32));
            names.add(tr("Rich: every instrument…"));
            does.add(() -> chooseRich(0, 128));
        }
        pick(tr("Put another sound here"), names, does);
    }

    private interface Getting { void run() throws Exception; }

    /** Something downloaded, said on the page, then the list again with it in. */
    private void get(Getting g) {
        getting = true;
        show();
        new Thread(() -> {
            boolean ok;
            try { g.run(); ok = true; } catch (Exception e) { android.util.Log.w("FM1Mirror", "slots: download", e); ok = false; }
            final boolean here = ok;
            act.runOnUiThread(() -> {
                getting = false;
                show();
                if (getVisibility() != VISIBLE || act.isFinishing()) return;
                if (here) choose(); else act.toast(tr("The download didn't work. Is this device on the internet?"));
            });
        }).start();
    }
    private boolean getting;

    private void go(Runnable r) { slotsAct("stop", 0, 0); r.run(); show(); }

    void file(Uri uri, String name) { go(() -> slots.bringFile(uri, name)); }

    private void chooseBird() {
        List<String> names = new ArrayList<>();
        List<Runnable> does = new ArrayList<>();
        for (int i = 1; i <= 27; i++) {
            final int n = i;
            String[] w = Birds.name(act, i - 1);
            names.add(w == null ? "Bird " + i : w[0]);
            does.add(() -> go(() -> slots.bringBird(n)));
        }
        pick(tr("One bird…"), names, does);
    }

    private void chooseRich(int from, int to) {
        List<String> names = new ArrayList<>();
        List<Runnable> does = new ArrayList<>();
        for (int i = from; i < to; i++) {
            final int n = i;
            names.add(Gm.name(i));
            does.add(() -> go(() -> slots.bringRich(n)));
        }
        pick(tr("Rich: every instrument…"), names, does);
    }

    private void pick(String title, List<String> names, List<Runnable> does) {
        android.widget.ArrayAdapter<String> big = new android.widget.ArrayAdapter<String>(act, android.R.layout.simple_list_item_1, names) {
            @Override public View getView(int i, View v, ViewGroup g) {
                TextView t = (TextView) super.getView(i, v, g);
                t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setPadding(px(24), px(10), px(24), px(10));
                return t;
            }
        };
        act.dialog().setTitle(title).setAdapter(big, (d, w) -> does.get(w).run()).setNegativeButton(tr("Close"), null).show();
    }

    // ---- the pieces

    private static String tr(String t) { return I18n.tr(t); }
    private int px(float v) { return Math.round(v * dp); }
    private static void able(View v, boolean on) { if (v.isEnabled() != on) v.setEnabled(on); v.setAlpha(on ? 1f : 0.4f); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout.LayoutParams margins(int h, int v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(px(h), px(v), px(h), px(v));
        return p;
    }
    private TextView text(String t, float size, int colour, boolean bold) {
        TextView v = new TextView(getContext());
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        v.setTextColor(colour);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(px(4), px(4), px(4), px(4));
        return v;
    }
    private TextView label(String t) {
        TextView v = text(tr(t), 16, GREY, false);
        v.setPadding(px(10), px(14), px(2), px(4));
        return v;
    }
    private android.graphics.drawable.GradientDrawable ProLookBox(int colour) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(colour);
        g.setCornerRadius(px(10));
        return g;
    }

    /** A button that's gold while it's on. */
    private Button chip(List<Runnable> in, BooleanSupplier on, Runnable does) {
        Button b = act.button("", v -> does.run());
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(px(46));
        b.setMinimumHeight(px(46));
        b.setPadding(px(13), px(6), px(13), px(6));
        b.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        android.graphics.drawable.Drawable off = b.getBackground();
        android.graphics.drawable.StateListDrawable lit = new android.graphics.drawable.StateListDrawable();
        android.graphics.drawable.GradientDrawable focus = ProLookBox(Color.WHITE);
        focus.setStroke(px(4), 0xff2f7cf6);
        lit.addState(new int[] {android.R.attr.state_focused}, focus);
        lit.addState(new int[] {}, ProLookBox(GOLD));
        Boolean[] was = {null};
        in.add(() -> {
            boolean now = on.getAsBoolean();
            if (was[0] != null && was[0] == now) return;
            was[0] = now;
            b.setBackground(now ? lit : off);
            b.setPadding(px(13), px(6), px(13), px(6));
            if (now) b.setTextColor(Color.BLACK); else b.setTextColor(ProLook.buttonText());
            b.setSelected(now);                                  // (TalkBack says "selected")
        });
        return b;
    }
    private Button word(List<Runnable> in, String t, BooleanSupplier on, Runnable does) {
        Button b = chip(in, on, does);
        b.setText(tr(t));
        return b;
    }

    /** Faders two abreast (one on a narrow screen). */
    private View pairs(Fader[] all) {
        int across = getResources().getConfiguration().screenWidthDp >= 700 ? 2 : 1;
        LinearLayout col = column();
        LinearLayout row = null;
        for (int i = 0; i < all.length; i++) {
            if (i % across == 0) {
                row = new LinearLayout(getContext());
                col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            row.addView(all[i], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        if (row != null && all.length % across != 0) row.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
        return col;
    }

    /** A knob: its name, the app's slider, its value. */
    static final class Fader extends LinearLayout {
        private final SeekBar bar;
        private final TextView value;
        private final int lo;
        private final double k;
        private final String unit;
        private long heldTill;

        Fader(Context c, String name, int lo, int hi, double k, String unit, String tip, java.util.function.IntConsumer turned) {
            super(c);
            this.lo = lo;
            this.k = k;
            this.unit = unit;
            float dp = c.getResources().getDisplayMetrics().density;
            setGravity(Gravity.CENTER_VERTICAL);
            TextView n = new TextView(c);
            n.setText(name);
            n.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            n.setTypeface(Typeface.DEFAULT_BOLD);
            n.setTextColor(INK);
            addView(n, new LayoutParams(Math.round(104 * dp), ViewGroup.LayoutParams.WRAP_CONTENT));
            bar = new SeekBar(c);
            ProLook.slider(bar, dp);
            bar.setMax(Math.max(1, hi - lo));
            bar.setKeyProgressIncrement(Math.max(1, (hi - lo) / 20));
            bar.setContentDescription(tip.isEmpty() ? name : name + ". " + tip);
            addView(bar, new LayoutParams(0, Math.round(48 * dp), 1));
            value = new TextView(c);
            value.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            value.setTextColor(GOLD);
            value.setTypeface(Typeface.DEFAULT_BOLD);
            addView(value, new LayoutParams(Math.round(76 * dp), ViewGroup.LayoutParams.WRAP_CONTENT));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                    say(p + lo);
                    if (!user) return;
                    heldTill = android.os.SystemClock.uptimeMillis() + 600;
                    turned.accept(p + lo);
                }
                @Override public void onStartTrackingTouch(SeekBar b) { b.getParent().requestDisallowInterceptTouchEvent(true); }
                @Override public void onStopTrackingTouch(SeekBar b) { }
            });
            say(lo);
        }
        private void say(int v) {
            value.setText((k > 1 ? String.format(java.util.Locale.US, "%.1f", v / k) : String.valueOf(v)) + unit);
        }
        /** Put where the editor says, unless a finger is on it (its answers come a little later). */
        void at(int v) {
            if (bar.isPressed() || android.os.SystemClock.uptimeMillis() < heldTill) return;
            if (bar.getProgress() != v - lo) bar.setProgress(v - lo);
            say(v);
        }
    }

    /** The sound's shape, gold as far as it has played. */
    private static final class Wave extends View {
        float[] shape = {};
        float at = -1;
        private final Paint p = new Paint();
        private final RectF r = new RectF();
        Wave(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), dp = getResources().getDisplayMetrics().density;
            p.setColor(0xff1f2127);
            r.set(4 * dp, 0, w - 4 * dp, h);
            c.drawRoundRect(r, 8 * dp, 8 * dp, p);
            float step = (w - 16 * dp) / Math.max(1, shape.length);
            for (int i = 0; i < shape.length; i++) {
                p.setColor(at >= 0 && i <= at * shape.length ? GOLD : BLUE);
                float half = dp + Math.min(1, shape[i]) * (h / 2 - 4 * dp), x = 8 * dp + i * step;
                c.drawRect(x, h / 2 - half, x + Math.max(1, step - 1), h / 2 + half, p);
            }
        }
    }

    private static final class Bar extends View {
        float part;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight();
            p.setColor(0xff2e353c);
            c.drawRoundRect(0, 0, getWidth(), h, h / 2, h / 2, p);
            p.setColor(GOLD);
            c.drawRoundRect(0, 0, Math.max(h, getWidth() * part), h, h / 2, h / 2, p);
        }
    }

    /** Children side by side, on as many lines as they need. */
    static final class Flow extends ViewGroup {
        private final int gap;
        Flow(Context c) { super(c); gap = Math.round(6 * c.getResources().getDisplayMetrics().density); }
        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws);
            setMeasuredDimension(w, place(w, false));
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) { place(r - l, true); }
        private int place(int w, boolean lay) {
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                if (!lay) v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
                int cw = v.getMeasuredWidth(), ch = v.getMeasuredHeight();
                if (x > 0 && x + cw > w) { x = 0; y += line + gap; line = 0; }
                if (lay) v.layout(x, y, x + cw, y + ch);
                x += cw + gap;
                line = Math.max(line, ch);
            }
            return y + line + gap;
        }
    }
}
