package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.util.SparseArray;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

/**
 * Big Knobs and Key Lights (the same as the Mac app's src/knobs.rs), for players who can't see the FM-1's knobs and
 * lights well: fingers cover the lit keys.
 * <ul>
 * <li>Big Screen builds from aikellogg.com: to the FM-1 {@code F0 7D 'F' 'S' 04 e n F7} turns encoder e (0 SELECT,
 *     1 ALGORITHM, 2..5 KNOB 1..4, 6 PRESETS) n clicks (7-bit signed), {@code 06 lo hi} sets MASTER (0..1023) until
 *     its real knob moves, {@code 07 id down} presses or lets go of button id (0..13) or key 14 + k; from the FM-1
 *     {@code 05 k0..k3 b0 b1 [g0..g3 h0 h1]}: the lit keys and buttons, then the glowing ones.</li>
 * <li>Charles Vestal's fm1-base firmwares with their mirror on: his own input reports and remote (Fm1Base).</li>
 * </ul>
 * The view: the buttons and 27 keys (F3 .. G5) above, lit amber, glowing soft amber, played blue; touch them and the
 * real ones are pressed (holds and several fingers too); the eight knobs below, dragged to turn.
 */
final class Panel {
    private Panel() {}

    static final String[] NAMES = {"SELECT", "ALGORITHM", "KNOB 1", "KNOB 2", "KNOB 3", "KNOB 4", "PRESETS", "MASTER"};
    static final String[] BUTTONS = {"OCT-", "OCT+", "FX", "SEL", "ENV", "LFO", "EDIT", "GLO", "HOME", "SAVE", "ARP", "SEQ", "PLAY", "REC"};
    private static final int[] BUTTON_ROW = {0, 1, 8, 6, 3, 4, 5, 2, 7, 10, 11, 9, 13, 12};
    /** What each knob and button does (the Mac app's KNOB_TIPS / BUTTON_TIPS, the same words), translated with
     *  I18n.tr: a mouse's hover tooltip and what TalkBack says. The printed names stay as they are; KNOB 1..4 change
     *  with the page (and the firmware), so they're said in general. */
    static final String[] KNOB_TIPS = {
            "SELECT: turns the page or moves along the choices",
            "ALGORITHM: the FM algorithm (how the operators connect)",
            "KNOB 1: the first of four knobs; what it changes depends on the page shown",
            "KNOB 2: the second of four knobs; what it changes depends on the page shown",
            "KNOB 3: the third of four knobs; what it changes depends on the page shown",
            "KNOB 4: the fourth of four knobs; what it changes depends on the page shown",
            "PRESETS: pick a sound",
            "MASTER: master volume",
    };
    /** By button id, as BUTTONS. */
    static final String[] BUTTON_TIPS = {
            "OCT-: the keys an octave down",
            "OCT+: the keys an octave up",
            "FX: effects",
            "SEL: select or confirm, as the screen says",
            "ENV: the envelope (attack, decay, sustain, release)",
            "LFO: the LFO, for vibrato and tremolo",
            "EDIT: edit the sound",
            "GLO: global settings",
            "HOME: back to the main page",
            "SAVE: save your changes",
            "ARP: arpeggiator",
            "SEQ: step sequencer",
            "PLAY: start or stop",
            "REC: record",
    };
    /** A virtual id (buttons 0..13 by id, knobs KNOB_ID + 0..7): its tip in the language in use. */
    static String tip(int vid) {
        return I18n.tr(vid >= KNOB_ID ? KNOB_TIPS[vid - KNOB_ID] : BUTTON_TIPS[vid]);
    }
    /** "MASTER: master volume" as TalkBack says it: "MASTER, master volume". */
    static String spoken(int vid) {
        String t = tip(vid);
        int c = t.indexOf(':');
        return c < 0 ? t : t.substring(0, c).trim() + ", " + t.substring(c + 1).trim();
    }
    static final int KNOB_ID = 100;

    /** The lights: lit and glowing, keys (27 bits) and buttons (14 bits). */
    static final class Lights {
        final int keys, btns, glowKeys, glowBtns;

        Lights(int keys, int btns, int glowKeys, int glowBtns) {
            this.keys = keys;
            this.btns = btns;
            this.glowKeys = glowKeys;
            this.glowBtns = glowBtns;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Lights)) return false;
            Lights l = (Lights) o;
            return keys == l.keys && btns == l.btns && glowKeys == l.glowKeys && glowBtns == l.glowBtns;
        }

        @Override
        public int hashCode() {
            return keys * 31 + btns * 17 + glowKeys * 7 + glowBtns;
        }
    }

    static byte[] turn(int e, int clicks) {
        int n = Math.max(-63, Math.min(63, clicks));
        return new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 4, (byte) (e & 7), (byte) (n & 127), (byte) 0xF7};
    }

    static byte[] master(int v) {
        v = Math.max(0, Math.min(1023, v));
        return new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 6, (byte) (v & 127), (byte) (v >> 7), (byte) 0xF7};
    }

    static byte[] press(int id, boolean down) {
        return new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 7, (byte) Math.min(40, id), (byte) (down ? 1 : 0), (byte) 0xF7};
    }

    /** Key Lights from a Big Screen build, or null. */
    static Lights lights(byte[] m) {
        int n = m.length;
        if ((n != 12 && n != 18) || m[0] != (byte) 0xF0 || m[1] != 0x7D || m[2] != 'F' || m[3] != 'S' || m[4] != 5
                || m[n - 1] != (byte) 0xF7) return null;
        int k = bits27(m, 5), b = bits14(m, 9);
        return n == 18 ? new Lights(k, b, bits27(m, 11), bits14(m, 15)) : new Lights(k, b, 0, 0);
    }

    private static int bits27(byte[] m, int at) {
        return ((m[at] & 127) | (m[at + 1] & 127) << 7 | (m[at + 2] & 127) << 14 | (m[at + 3] & 127) << 21) & ((1 << 27) - 1);
    }

    private static int bits14(byte[] m, int at) {
        return ((m[at] & 127) | (m[at + 1] & 127) << 7) & 0x3FFF;
    }

    /** The 27 keys the notes being played fall on, folded in by octaves (F3 = 53 .. G5 = 79). */
    static int playedKeys(int[] notes) {
        int m = 0;
        for (int n : notes) {
            while (n < 53) n += 12;
            while (n > 79) n -= 12;
            m |= 1 << (n - 53);
        }
        return m;
    }

    /** Where the view's touches go: a message for the FM-1 (Big Screen build's own; MainActivity turns them into Charles's). */
    interface Out {
        void send(byte[] m);
    }

    static class PanelView extends View {
        boolean showLights = true, showKnobs = true;
        /** Volume Clamping on: PLAY drawn red when it isn't lit, as the FM-1's PLAY glows red. */
        boolean playRed;
        /** Knobs over the FM-1's screen's empty sides (landscape: 4 down each side; portrait: a row below it), never
         *  taking room from the screen; touches elsewhere go through to the screen. */
        boolean overlay;
        private Lights lights;
        private int played;
        private final Out out;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;
        // touches: pointer id -> what it holds ("b" + id / "k" + id: a button or key; "n" + i: a knob, with its last y)
        private final SparseArray<int[]> touch = new SparseArray<>(); // {kind 0 press / 1 knob, id, lastX, lastY}
        /** A knob finger, exact: {lastX, lastY, startX, startY, moved (1 once past the dead zone)}. */
        private final SparseArray<float[]> knobTouch = new SparseArray<>();
        private final float[] left = new float[8], angle = new float[8];
        private float masterV = 512;
        private long masterAt;
        private int held; // keys and buttons held (bit id: 0..13 buttons, 14..40 keys)
        private long heldHi;

        // A TV remote (no touch): a knob or a button / key chosen with the arrows (a blue ring), left / right turn a knob,
        // OK presses (held: held)
        private int knobSel, rowSel /* 0 buttons, 1 keys */, btnSel, keySel = 7 /* C4 */, okHeld = -1;

        PanelView(Context c, Out out) {
            super(c);
            this.out = out;
            dp = c.getResources().getDisplayMetrics().density;
            setFocusable(true);
            setOnFocusChangeListener((v, has) -> invalidate());
        }

        // ---- what each knob and button does: a mouse's tooltip (Android 8+), and TalkBack reads it (virtual views).
        // A finger's long-press shows no tooltip (onTouchEvent is ours), so holding a key or button is as before.
        private int tipShown = -1, hovered = -1, a11yFocus = -1;

        /** The knob or button under (x, y) as a virtual id, or -1 (a piano key, or nothing). */
        private int vidAt(float x, float y) {
            int[] w = at(x, y);
            if (w == null || (w[0] == 0 && w[1] >= 14) || (w[0] == 1 && !knobsShown())) return -1;
            return w[0] == 1 ? KNOB_ID + w[1] : w[1];
        }

        private boolean knobsShown() {
            return showKnobs && (!overlay || knobsFit());
        }

        private RectF vidRect(int vid) {
            if (vid < KNOB_ID) {
                for (int j = 0; j < 14; j++) if (BUTTON_ROW[j] == vid) return buttonRect(j);
                return new RectF();
            }
            float[] ce = knobCentre(vid - KNOB_ID);
            float rr = knobCell() * 0.5f;
            return new RectF(ce[0] - rr, ce[1] - rr, ce[0] + rr, ce[1] + rr);
        }

        @Override
        public boolean onHoverEvent(MotionEvent e) {
            if (Build.VERSION.SDK_INT >= 26) {
                int a = e.getActionMasked();
                int vid = a == MotionEvent.ACTION_HOVER_EXIT ? -1 : vidAt(e.getX(), e.getY());
                if (vid != tipShown) {             // a new one: the old tip goes, this one shows where the mouse is
                    tipShown = vid;
                    setTooltipText(null);
                    if (vid >= 0) setTooltipText(tip(vid));
                }
            }
            return super.onHoverEvent(e);
        }

        @Override
        protected boolean dispatchHoverEvent(MotionEvent e) {
            AccessibilityManager am = (AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am == null || !am.isEnabled() || !am.isTouchExplorationEnabled()) return super.dispatchHoverEvent(e);
            int a = e.getActionMasked();
            int vid = a == MotionEvent.ACTION_HOVER_EXIT ? -1 : vidAt(e.getX(), e.getY());
            if (vid != hovered) {
                int was = hovered;
                hovered = vid;
                if (vid >= 0) a11yEvent(vid, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
                if (was >= 0) a11yEvent(was, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
            }
            return vid >= 0 || super.dispatchHoverEvent(e);
        }

        private void a11yEvent(int vid, int type) {
            AccessibilityManager am = (AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am == null || !am.isEnabled() || getParent() == null) return;
            AccessibilityEvent ev = AccessibilityEvent.obtain(type);
            ev.setPackageName(getContext().getPackageName());
            ev.setClassName(vid >= KNOB_ID ? "android.widget.SeekBar" : "android.widget.Button");
            ev.setSource(this, vid);
            ev.setEnabled(true);
            ev.setContentDescription(spoken(vid));
            getParent().requestSendAccessibilityEvent(this, ev);
        }

        private AccessibilityNodeProvider provider;

        @Override
        public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            if (provider == null) provider = new AccessibilityNodeProvider() {
                @Override
                public AccessibilityNodeInfo createAccessibilityNodeInfo(int vid) {
                    if (vid == View.NO_ID) {
                        AccessibilityNodeInfo host = AccessibilityNodeInfo.obtain(PanelView.this);
                        onInitializeAccessibilityNodeInfo(host);
                        if (showLights) for (int j = 0; j < 14; j++) host.addChild(PanelView.this, BUTTON_ROW[j]);
                        if (knobsShown()) for (int i = 0; i < 8; i++) host.addChild(PanelView.this, KNOB_ID + i);
                        return host;
                    }
                    boolean knob = vid >= KNOB_ID;
                    if (knob ? vid >= KNOB_ID + 8 || !knobsShown() : vid < 0 || vid >= 14 || !showLights) return null;
                    AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(PanelView.this, vid);
                    n.setPackageName(getContext().getPackageName());
                    n.setClassName(knob ? "android.widget.SeekBar" : "android.widget.Button");
                    n.setParent(PanelView.this);
                    n.setContentDescription(spoken(vid));
                    RectF f = vidRect(vid);
                    Rect b = new Rect(Math.round(f.left), Math.round(f.top), Math.round(f.right), Math.round(f.bottom));
                    n.setBoundsInParent(b);
                    int[] on = new int[2];
                    getLocationOnScreen(on);
                    b.offset(on[0], on[1]);
                    n.setBoundsInScreen(b);
                    n.setVisibleToUser(isShown());
                    n.setEnabled(true);
                    if (knob) {
                        n.setScrollable(true);
                        n.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                        n.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                    } else {
                        n.setClickable(true);
                        n.addAction(AccessibilityNodeInfo.ACTION_CLICK);
                    }
                    n.setAccessibilityFocused(a11yFocus == vid);
                    n.addAction(a11yFocus == vid ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                            : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
                    return n;
                }

                @Override
                public boolean performAction(int vid, int action, Bundle args) {
                    if (vid == View.NO_ID) return performAccessibilityAction(action, args);
                    switch (action) {
                        case AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS:
                            if (a11yFocus == vid) return false;
                            a11yFocus = vid;
                            a11yEvent(vid, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
                            return true;
                        case AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS:
                            if (a11yFocus != vid) return false;
                            a11yFocus = -1;
                            a11yEvent(vid, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
                            return true;
                        case AccessibilityNodeInfo.ACTION_CLICK:      // a button: pressed for a moment, as a tap
                            if (vid >= KNOB_ID) return false;
                            setHeld(vid, true);
                            postDelayed(() -> { setHeld(vid, false); invalidate(); }, 150);
                            invalidate();
                            a11yEvent(vid, AccessibilityEvent.TYPE_VIEW_CLICKED);
                            return true;
                        case AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:  // a knob: one click clockwise, or back
                        case AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:
                            if (vid < KNOB_ID) return false;
                            knob(vid - KNOB_ID, action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 12f : -12f);
                            invalidate();
                            return true;
                        default:
                            return false;
                    }
                }
            };
            return provider;
        }

        @Override
        public boolean onKeyDown(int code, KeyEvent e) {
            if (overlay) {
                if (!knobsFit() || !showKnobs) return super.onKeyDown(code, e);
                switch (code) {
                    case KeyEvent.KEYCODE_DPAD_LEFT: knob(knobSel, -12f); invalidate(); return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: knob(knobSel, 12f); invalidate(); return true;
                    case KeyEvent.KEYCODE_DPAD_UP: if (knobSel == 0) return false; knobSel--; invalidate(); return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN: if (knobSel == 7) return false; knobSel++; invalidate(); return true;
                    default: return super.onKeyDown(code, e);
                }
            }
            if (!showLights) return super.onKeyDown(code, e);
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (rowSel == 0) btnSel = Math.max(0, btnSel - 1); else keySel = Math.max(0, keySel - 1);
                    invalidate();
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (rowSel == 0) btnSel = Math.min(13, btnSel + 1); else keySel = Math.min(26, keySel + 1);
                    invalidate();
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (rowSel == 0) return false;
                    rowSel = 0;
                    btnSel = Math.round(keyRect(keySel).centerX() / (getWidth() / 14f) - 0.5f);
                    btnSel = Math.max(0, Math.min(13, btnSel));
                    invalidate();
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (rowSel == 1) return false;
                    rowSel = 1;
                    float x = buttonRect(btnSel).centerX();
                    int best = 0;
                    for (int k = 1; k < 27; k++)
                        if (Math.abs(keyRect(k).centerX() - x) < Math.abs(keyRect(best).centerX() - x)) best = k;
                    keySel = best;
                    invalidate();
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (e.getRepeatCount() == 0) {
                        okHeld = rowSel == 0 ? BUTTON_ROW[btnSel] : 14 + keySel;
                        setHeld(okHeld, true);
                        invalidate();
                    }
                    return true;
                default:
                    return super.onKeyDown(code, e);
            }
        }

        @Override
        public boolean onKeyUp(int code, KeyEvent e) {
            if (okHeld >= 0 && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                setHeld(okHeld, false);
                okHeld = -1;
                invalidate();
                return true;
            }
            return super.onKeyUp(code, e);
        }

        /** The knobs over the screen's sides, see-through, or the strip under it. */
        void asOverlay() {
            overlay = true;
            showLights = false;
            setBackgroundColor(0);
        }

        void asStrip() {
            showKnobs = false;
            setBackgroundColor(0xff121212);
        }

        boolean hasLights() {
            return lights != null;
        }

        void setLights(Lights l) {
            lights = l;
            postInvalidateOnAnimation();
        }

        void setPlayed(int p) {
            if (p != played) {
                played = p;
                postInvalidateOnAnimation();
            }
        }

        /** The height it wants: the strip and the knobs, each when shown. */
        int wanted() {
            return (int) ((showLights ? 92 : 0) * dp + (!overlay && showKnobs ? 110 : 0) * dp);
        }

        private float lightsH() {
            return showLights ? 92 * dp : 0;
        }

        // ---- layout
        private RectF buttonRect(int j) {
            float w = getWidth() / 14f, h = 24 * dp;
            return new RectF(w * j + 2 * dp, 3 * dp, w * (j + 1) - 2 * dp, 3 * dp + h);
        }

        private float keysTop() {
            return 30 * dp;
        }

        private float keysH() {
            return lightsH() - keysTop() - 4 * dp;
        }

        private final int[] whiteOf = new int[27];
        private final boolean[] isBlack = new boolean[27];
        {
            int w = 0;
            for (int k = 0; k < 27; k++) {
                int pc = (5 + k) % 12;
                isBlack[k] = pc == 1 || pc == 3 || pc == 6 || pc == 8 || pc == 10;
                whiteOf[k] = w;
                if (!isBlack[k]) w++;
            }
        }

        private RectF keyRect(int k) {
            float ww = getWidth() / 16f, top = keysTop(), h = keysH();
            if (isBlack[k]) return new RectF(ww * whiteOf[k] - ww * 0.32f, top, ww * whiteOf[k] + ww * 0.32f, top + h * 0.6f);
            return new RectF(ww * whiteOf[k] + 1.5f * dp, top, ww * (whiteOf[k] + 1) - 1.5f * dp, top + h);
        }

        private float knobCell() {
            if (overlay) {
                float w = getWidth(), h = getHeight();
                if (w > h) return Math.min((w - h) / 2f, Math.min(h / 4f, 130 * dp));      // a side column
                return Math.min(w / 8f, Math.min((h - w) / 2f, 110 * dp));                 // a row below
            }
            return Math.min(getWidth() / 8f, 110 * dp);
        }

        private float[] knobCentre(int i) {
            float cell = knobCell();
            if (overlay) {
                float w = getWidth(), h = getHeight();
                if (w > h) {                               // 4 down the left, 4 down the right of the square screen
                    float side = (w - h) / 2f, y0 = h / 2f - cell * 2;
                    float x = i < 4 ? side / 2f : w - side / 2f;
                    return new float[] {x, y0 + cell * (i % 4 + 0.45f)};
                }
                float x0 = w / 2f - cell * 4, y = h - (h - w) / 4f;
                return new float[] {x0 + cell * (i + 0.5f), y};
            }
            float x0 = getWidth() / 2f - cell * 4;
            return new float[] {x0 + cell * (i + 0.5f), lightsH() + 44 * dp};
        }

        /** Room beside (or below) the screen for knobs a finger can turn. */
        boolean knobsFit() {
            return knobCell() >= 56 * dp;
        }

        /** What's under (x, y): {0, id} a button or key, {1, i} a knob, or null. */
        private int[] at(float x, float y) {
            if (showLights && y < lightsH()) {
                for (int j = 0; j < 14; j++)
                    if (buttonRect(j).contains(x, y)) return new int[] {0, BUTTON_ROW[j]};
                for (int pass = 0; pass < 2; pass++) // black keys first
                    for (int k = 0; k < 27; k++)
                        if (isBlack[k] == (pass == 0) && keyRect(k).contains(x, y)) return new int[] {0, 14 + k};
                return null;
            }
            if (showKnobs && (overlay || y >= lightsH())) {
                float rr = knobCell() * 0.5f;
                for (int i = 0; i < 8; i++) {
                    float[] ce = knobCentre(i);
                    if (Math.hypot(x - ce[0], y - ce[1]) <= rr) return new int[] {1, i};
                }
            }
            return null;
        }

        private boolean isHeld(int id) {
            return id < 32 ? (held >> id & 1) == 1 : (heldHi >> (id - 32) & 1) == 1;
        }

        private void setHeld(int id, boolean on) {
            if (isHeld(id) == on) return;
            if (id < 32) held = on ? held | 1 << id : held & ~(1 << id);
            else heldHi = on ? heldHi | 1L << (id - 32) : heldHi & ~(1L << (id - 32));
            out.send(press(id, on));
        }

        /** Lets go of every button and key held from the screen (a touch Android took away, e.g. its navigation
         *  gesture at the bottom edge: the finger's lift never comes, and the FM-1 would keep the key held). */
        void releaseAll() {
            touch.clear();
            for (int id = 0; id < 64; id++)
                if (isHeld(id)) setHeld(id, false);
            invalidate();
        }

        @Override
        public void onWindowFocusChanged(boolean has) {
            super.onWindowFocusChanged(has);
            if (!has) releaseAll();
        }

        @Override
        public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            if (!visible) releaseAll();
        }

        @Override
        protected void onDetachedFromWindow() {
            releaseAll();
            super.onDetachedFromWindow();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN && (held != 0 || heldHi != 0))
                releaseAll();                              // a new first finger: nothing can still be held from before
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
                int i = e.getActionIndex(), pid = e.getPointerId(i);
                int[] w = at(e.getX(i), e.getY(i));
                if (w == null && overlay && touch.size() == 0 && a == MotionEvent.ACTION_DOWN)
                    return false;                          // not a knob: the screen's (a tap for full screen)
                if (w != null) {
                    touch.put(pid, new int[] {w[0], w[1], (int) e.getX(i), (int) e.getY(i)});
                    if (w[0] == 0) setHeld(w[1], true);
                    else knobTouch.put(pid, new float[] {e.getX(i), e.getY(i), e.getX(i), e.getY(i), 0});
                }
            } else if (a == MotionEvent.ACTION_MOVE) {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int[] t = touch.get(e.getPointerId(i));
                    float[] k = knobTouch.get(e.getPointerId(i));
                    if (t == null || t[0] != 1 || k == null) continue;
                    float x = e.getX(i), y = e.getY(i);
                    // A touch screen: a finger wobbles. Nothing turns until it has clearly moved (a dead zone), then
                    // only the way it mostly goes counts (up or right: clockwise), not both added together.
                    if (k[4] == 0) {
                        if (Math.hypot(x - k[2], y - k[3]) < 8 * dp) continue;
                        k[4] = 1;
                        k[0] = x;
                        k[1] = y;
                        continue;
                    }
                    float dx = x - k[0], dy = k[1] - y;
                    float d = Math.abs(dx) > Math.abs(dy) ? dx : dy;
                    k[0] = x;
                    k[1] = y;
                    knob(t[1], d / dp);
                }
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP || a == MotionEvent.ACTION_CANCEL) {
                int from = a == MotionEvent.ACTION_CANCEL ? 0 : e.getActionIndex();
                int to = a == MotionEvent.ACTION_CANCEL ? e.getPointerCount() : from + 1;
                for (int i = from; i < to; i++) {
                    int pid = e.getPointerId(i);
                    int[] t = touch.get(pid);
                    if (t != null && t[0] == 0) setHeld(t[1], false);
                    float[] k = knobTouch.get(pid);
                    // a tap on a knob, no drag: one click, exactly (right half: clockwise, left half: back)
                    if (t != null && t[0] == 1 && k != null && k[4] == 0 && a != MotionEvent.ACTION_CANCEL)
                        tapKnob(t[1], k[2] >= knobCentre(t[1])[0] ? 1 : -1);
                    knobTouch.remove(pid);
                    touch.remove(pid);
                }
            }
            invalidate();
            return true;
        }

        /** One exact click of knob i (dir 1 or -1); MASTER a small step. */
        private void tapKnob(int i, int dir) {
            if (i == 7) {
                knob(7, dir * 10.24f / 2.5f);           // 1% of the way
                return;
            }
            left[i] = 0;
            out.send(turn(i, dir));
            angle[i] += dir * 18f;
        }

        /** Knob i dragged d points (up or right: clockwise). */
        private void knob(int i, float d) {
            if (i == 7) {
                masterV = Math.max(0, Math.min(1023, masterV + d * 2.5f));
                long now = System.currentTimeMillis();
                if (now - masterAt >= 30) {
                    masterAt = now;
                    out.send(master(Math.round(masterV)));
                }
                angle[7] = (masterV / 1023f - 0.5f) * 270f;
                return;
            }
            left[i] += d;
            int clicks = (int) (left[i] / 16f);           // 16 points a click: slow and steady on a touch screen
            if (clicks != 0) {
                left[i] -= clicks * 16f;
                out.send(turn(i, clicks));
                angle[i] += clicks * 18f;
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            Lights l = lights != null ? lights : new Lights(0, 0, 0, 0);
            if (showLights) {
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(12 * dp);
                for (int j = 0; j < 14; j++) {
                    int id = BUTTON_ROW[j];
                    boolean on = (l.btns >> id & 1) == 1 || isHeld(id), dim = (l.glowBtns >> id & 1) == 1;
                    RectF b = buttonRect(j);
                    boolean red = playRed && id == 12 && !on;
                    // flat, in SHRUB's own colours (its editor): slate with grey-blue letters, on = near black with yellow
                    paint.setColor(red ? 0xffaa1919 : on ? 0xff0f1417 : dim ? 0xff1e2224 : 0xff2a333a);
                    c.drawRoundRect(b, 2 * dp, 2 * dp, paint);
                    paint.setColor(red ? 0xffffffff : on ? 0xfffcde67 : dim ? 0xffbea550 : 0xff8f9ba6);
                    c.drawText(BUTTONS[id], b.centerX(), b.centerY() + 4 * dp, paint);
                }
                for (int pass = 0; pass < 2; pass++) // white keys, then black over them
                    for (int k = 0; k < 27; k++) {
                        if (isBlack[k] != (pass == 1)) continue;
                        boolean on = (l.keys >> k & 1) == 1 || isHeld(14 + k), play = (played >> k & 1) == 1,
                                dim = (l.glowKeys >> k & 1) == 1;
                        int col = isBlack[k] ? (on ? 0xffffaa28 : play ? 0xff3c82f0 : dim ? 0xff78551e : 0xff191919)
                                : (on ? 0xffffd678 : play ? 0xff6eafff : dim ? 0xfff5deaa : 0xffc8c8c8);
                        paint.setColor(col);
                        c.drawRoundRect(keyRect(k), 4 * dp, 4 * dp, paint);
                    }
                if (isFocused()) {                         // the remote's choice
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3 * dp);
                    paint.setColor(0xff4da3ff);
                    c.drawRoundRect(rowSel == 0 ? buttonRect(btnSel) : keyRect(keySel), 6 * dp, 6 * dp, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            if (showKnobs && (!overlay || knobsFit())) {
                float rr = Math.max(14 * dp, knobCell() * (overlay ? 0.32f : 0.3f));
                paint.setTextAlign(Paint.Align.CENTER);
                for (int i = 0; i < 8; i++) {
                    float[] ce = knobCentre(i);
                    Panel.drawKnob(c, paint, ce[0], ce[1], rr, angle[i], dp);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xffc9ced9);
                    paint.setTextSize(11 * dp);
                    c.drawText(NAMES[i], ce[0], ce[1] + rr + 13 * dp, paint);
                    if (isFocused() && i == knobSel) {     // the remote's knob
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(4 * dp);
                        paint.setColor(0xff4da3ff);
                        c.drawCircle(ce[0], ce[1], rr + 6 * dp, paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                }
            }
        }
    }

    /** A knob as on the wooden Big Screen (the desktop's 1.4.0): dark, lit from the upper left, a round gold pointer
     *  (deg: 0 straight up, clockwise). Also ControlsView's dials. */
    static void drawKnob(Canvas c, Paint paint, float cx, float cy, float r, float deg, float dp) {
        // as SHRUB draws its knobs (the desktop's 1.4.9): a black ring with a dark track, an orange arc up to where it
        // points, a small dot at each end of the sweep, a FLAT slate top with a light line round its edge, a white pointer
        float at = ((deg + 135f) % 270f + 270f) % 270f - 135f;   // folded into the 270-degree sweep (encoders turn without end)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff0b0c0e);
        c.drawCircle(cx, cy, r, paint);
        float ring = r * 0.80f, tw = Math.max(2 * dp, r * 0.13f);
        RectF ov = new RectF(cx - ring, cy - ring, cx + ring, cy + ring);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(tw);
        paint.setColor(0xff22252a);
        c.drawArc(ov, 135, 270, false, paint);                   // (Android angles: 0 = right, clockwise; 135 = lower left)
        if (at > -134.5f) {
            paint.setColor(0xfff0821e);
            c.drawArc(ov, 135, at + 135, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff5a626c);
        for (double e : new double[] {135, 45}) {
            double a = Math.toRadians(e);
            c.drawCircle(cx + (float) Math.cos(a) * r * 0.97f, cy + (float) Math.sin(a) * r * 0.97f, Math.max(1.5f * dp / 2, r * 0.06f), paint);
        }
        float face = r * 0.64f;
        paint.setColor(0xff444c57);
        c.drawCircle(cx, cy, face, paint);
        paint.setStyle(Paint.Style.STROKE);
        float edge = Math.max(1.5f, r * 0.035f);
        paint.setStrokeWidth(edge);
        paint.setColor(0xff8293a4);
        c.drawCircle(cx, cy, face - edge / 2, paint);
        double a = Math.toRadians(at - 90);
        float ux = (float) Math.cos(a), uy = (float) Math.sin(a), w = Math.max(2 * dp, r * 0.12f);
        paint.setColor(0xffffffff);
        paint.setStrokeWidth(w);
        paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx + ux * face * 0.20f, cy + uy * face * 0.20f, cx + ux * face * 0.80f, cy + uy * face * 0.80f, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
    }

    private static int mix(int a, int b, float t) {
        return (int) (a + (b - a) * t);
    }
}
