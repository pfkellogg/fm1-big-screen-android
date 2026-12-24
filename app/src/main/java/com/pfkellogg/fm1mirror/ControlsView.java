package com.pfkellogg.fm1mirror;

import static com.pfkellogg.fm1mirror.I18n.tr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * The keyboard's own controls (Controls) in the empty room at the sides of the FM-1's screen (above and below it when
 * the tablet is held upright), so the screen never shrinks: the knobs, sliders and wheels on the left, and on the right,
 * big, what its little screen says. Touch moves them; touches elsewhere are the screen's.
 */
final class ControlsView extends View {
    interface Out {
        void send(byte[] m);
        /** "Stop", "Play" or "Rec". */
        void transport(String b);
    }

    private static final int YELLOW = 0xffffd21f, WHITE = 0xffffffff;
    /** The new look's buttons (Cards) and the Ready box's words. */
    private static final int PILL = Cards.PILL, PILL_ON = Cards.PILL_ON, PILL_INK = Cards.PILL_INK, READY = 0xfff5d76e;
    private static final int DIAL = 0, SLIDER = 1, WHEEL = 2, PITCH = 3, BUTTON = 4;

    /** Something to touch. */
    private static final class Part {
        final int kind, cc;
        final String label;
        final RectF r;

        Part(int kind, int cc, String label, RectF r) {
            this.kind = kind;
            this.cc = cc;
            this.label = label;
            this.r = r;
        }
    }

    private final Out out;
    private final float dp;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<Part> parts = new ArrayList<>();
    private final SparseArray<Part> touch = new SparseArray<>();
    private final SparseArray<float[]> from = new SparseArray<>();
    private Controls k;
    /** The spyglass (it floats over the sides): what it covers is left to it. */
    private View over;

    ControlsView(Context c, Out out) {
        super(c);
        this.out = out;
        dp = getResources().getDisplayMetrics().density;
        setFocusable(false);
    }

    void show(Controls c, View over) {
        this.over = over;
        if (c != k) {
            k = c;
            touch.clear();
        }
        int vis = c == null ? GONE : VISIBLE;
        if (getVisibility() != vis) setVisibility(vis);
        if (c != null) setContentDescription(c.name + (c.head().isEmpty() ? "" : ": " + c.head() + " " + c.value()));
        invalidate();
    }

    /** The bigger part of a side that the spyglass leaves free. */
    private RectF free(RectF r) {
        if (over == null || over.getVisibility() != VISIBLE || over.getWidth() == 0) return r;
        RectF g = new RectF(over.getX(), over.getY(), over.getX() + over.getWidth(), over.getY() + over.getHeight());
        if (!RectF.intersects(g, r)) return r;
        RectF[] left = {new RectF(r.left, r.top, r.right, g.top), new RectF(r.left, g.bottom, r.right, r.bottom),
                new RectF(r.left, r.top, g.left, r.bottom), new RectF(g.right, r.top, r.right, r.bottom)};
        RectF best = new RectF();
        for (RectF x : left) if (x.width() > 0 && x.height() > 0 && x.width() * x.height() > best.width() * best.height()) best = x;
        return best;
    }

    private static boolean room(RectF r, float dp, float w, float h) {
        return r.width() >= w * dp && r.height() >= h * dp;
    }

    @Override
    protected void onDraw(Canvas c) {
        Controls k = this.k;
        parts = new ArrayList<>();
        if (k == null) return;
        float w = getWidth(), h = getHeight(), side = Math.min(w, h), gx = (w - side) / 2, gy = (h - side) / 2;
        RectF a = free(w >= h ? new RectF(0, 0, gx, h) : new RectF(0, h - gy, w, h));
        RectF b = free(w >= h ? new RectF(w - gx, 0, w, h) : new RectF(0, 0, w, gy));
        if (room(a, dp, 110, 130)) {
            a.inset(8 * dp, 6 * dp);
            text(c, k.name, a.centerX(), a.top + 15 * dp, 15 * dp, a.width(), 0xffb4b4b4, false);
            a.top += 24 * dp;
            if (k.layout == Controls.MINILAB) miniLab(k, a);
            else wheels(k, a);
            for (Part q : parts) draw(c, k, q);
        }
        if (room(b, dp, 90, 70)) littleScreen(c, k, b);
        if (k.button() != null || System.currentTimeMillis() - k.at() < 1600) postInvalidateDelayed(200); // (its light goes out by itself)
    }

    private void miniLab(Controls k, RectF a) {
        int[] knobs = k.knobs(), sliders = k.sliders();
        float cell = a.width() / 4, r = Math.min(cell * 0.4f, a.height() / 13), row = 2 * r + 24 * dp;
        for (int i = 0; i < 8; i++) {
            float x = a.left + cell * (i % 4 + 0.5f), y = a.top + r + i / 4 * row;
            parts.add(new Part(DIAL, knobs[i], String.valueOf(i + 1), new RectF(x - r, y - r, x + r, y + r)));
        }
        float top = a.top + 2 * row + 4 * dp, bottom = Math.min(a.bottom - 20 * dp, top + 190 * dp), half = Math.min(cell * 0.38f, 22 * dp);
        if (bottom - top < 36 * dp) return;
        for (int i = 0; i < 4; i++) {
            float x = a.left + cell * (i + 0.5f);
            parts.add(new Part(SLIDER, sliders[i], String.valueOf(i + 1), new RectF(x - half, top, x + half, bottom)));
        }
    }

    private void wheels(Controls k, RectF a) {
        boolean buttons = k.layout == Controls.KEYSTATION && a.height() > 170 * dp;
        float cell = a.width() / 3, half = Math.min(cell * 0.38f, 24 * dp);
        float bottom = Math.min(a.bottom - (buttons ? 82 : 22) * dp, a.top + 260 * dp);
        String[] names = {tr("Volume"), tr("Pitch"), tr("Mod")};
        int[] kinds = {SLIDER, PITCH, WHEEL}, ccs = {7, -1, 1};
        for (int i = 0; i < 3; i++) {
            float x = a.left + cell * (i + 0.5f);
            parts.add(new Part(kinds[i], ccs[i], names[i], new RectF(x - half, a.top, x + half, bottom)));
        }
        if (!buttons) return;
        String[] t = {"Stop", "Play", "Rec"};
        for (int i = 0; i < 3; i++)
            parts.add(new Part(BUTTON, -1, t[i], new RectF(a.left + cell * i + 2 * dp, bottom + 28 * dp, a.left + cell * (i + 1) - 2 * dp, bottom + 76 * dp)));
    }

    private void draw(Canvas c, Controls k, Part q) {
        RectF r = q.r;
        boolean held = touch.indexOfValue(q) >= 0;
        if (q.kind == BUTTON) {
            boolean lit = q.label.equals(k.button());
            fill(lit ? 0xff0f1417 : 0xff2a333a);              // flat, in SHRUB's own colours: slate, on = near black
            c.drawRoundRect(r, 2 * dp, 2 * dp, p);
            text(c, tr(q.label), r.centerX(), r.centerY() + 6 * dp, 17 * dp, r.width() - 6 * dp, lit ? 0xfffcde67 : 0xff8f9ba6, true);
            return;
        }
        float v = q.kind == PITCH ? k.bend() : k.value(q.cc);
        boolean known = v >= 0;
        if (q.kind == DIAL) {
            // as on the wooden Big Screen: a dark knob with a gold pointer (straight up until its value is known)
            float rad = r.width() / 2;
            Panel.drawKnob(c, p, r.centerX(), r.centerY(), rad, known ? (v - 0.5f) * 270 : 0, dp);
            if (held) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2 * dp);
                p.setColor(PILL_ON);
                c.drawCircle(r.centerX(), r.centerY(), rad + 3 * dp, p);
            }
        } else {
            // as on the wooden Big Screen: a MiniLab fader, a dark well with tick marks, a black slot, a rubber cap with a white line
            float w = r.width(), ch = Math.max(14 * dp, Math.min(34 * dp, r.height() * 0.2f));
            float y = r.bottom - ch / 2 - (known ? v : 0.5f) * (r.height() - ch);
            fill(0xff1b1c20);
            c.drawRoundRect(r.left, r.top - 4 * dp, r.right, r.bottom + 4 * dp, 9 * dp, 9 * dp, p);
            fill(0xff000000);
            c.drawRoundRect(r.centerX() - 4.5f * dp, r.top, r.centerX() + 4.5f * dp, r.bottom, 4.5f * dp, 4.5f * dp, p);
            fill(0xff3a3c42);
            for (int i = 0; i <= 10; i++) {
                float ty = r.top + i * r.height() / 10;
                for (float x0 : new float[] {r.centerX() - w * 0.37f, r.centerX() + w * 0.22f})
                    c.drawRect(x0, ty - 0.75f * dp, x0 + w * 0.15f, ty + 0.75f * dp, p);
            }
            float cw = w * 0.82f, l = r.centerX() - cw / 2, top = y - ch / 2, rr = 7 * dp;
            fill(0x8c000000);
            c.drawRoundRect(l, top + 4 * dp, l + cw, top + ch + 4 * dp, rr, rr, p);   // its shadow
            fill(0xff1c1d21);
            c.drawRoundRect(l, top, l + cw, top + ch, rr, rr, p);
            fill(held ? 0xff585960 : 0xff3c3d42);
            c.save();
            c.clipRect(l, top, l + cw, y);
            c.drawRoundRect(l, top, l + cw, top + ch, rr, rr, p);
            c.restore();
            fill(known ? 0xfff2f2ee : 0xff828282);
            c.drawRect(l, y - 1.5f * dp, l + cw, y + 1.5f * dp, p);
        }
        text(c, q.label, r.centerX(), r.bottom + 19 * dp, 15 * dp, r.width() * 1.5f, 0xffc9ced9, false);
    }

    private void fill(int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    /** Centred, as big as `size` unless it's wider than `wide`. */
    private void text(Canvas c, String s, float x, float y, float size, float wide, int color, boolean bold) {
        fill(color);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(bold);
        p.setTextSize(size);
        float w = p.measureText(s);
        if (w > wide) p.setTextSize(size * wide / w);
        c.drawText(s, x, y, p);
    }

    private void littleScreen(Canvas c, Controls k, RectF b) {
        float w = Math.min(b.width() - 12 * dp, 320 * dp), h = Math.min(w * 0.95f, b.height() - 10 * dp);
        RectF r = new RectF(b.centerX() - w / 2, b.centerY() - h / 2, b.centerX() + w / 2, b.centerY() + h / 2);
        fill(0xff0c0c0c);
        c.drawRoundRect(r, 12 * dp, 12 * dp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * dp);                          // (the Ready box, as the desktop's: a thin gray edge, gold when fresh)
        p.setColor(System.currentTimeMillis() - k.at() < 1500 ? READY : 0xff555555);
        c.drawRoundRect(r, 12 * dp, 12 * dp, p);
        float x = r.centerX(), wide = w - 16 * dp;
        String m = k.program(), head = k.head(), v = k.value();
        if (m != null) text(c, m, x, r.top + h * 0.22f, h * 0.17f, wide, WHITE, false);
        if (head.isEmpty()) {
            text(c, k.name, x, r.top + h * 0.56f, h * 0.18f, wide, WHITE, true);
            text(c, tr("Ready"), x, r.top + h * 0.82f, h * 0.16f, wide, READY, false);
        } else if (v.isEmpty()) {
            text(c, head, x, r.top + h * 0.64f, h * 0.3f, wide, YELLOW, true);
        } else {
            text(c, head, x, r.top + h * 0.48f, h * 0.2f, wide, YELLOW, true);
            text(c, v, x, r.top + h * 0.88f, h * 0.4f, wide, WHITE, true);
        }
    }

    // ---- touch (several fingers at once)

    private Part at(float x, float y) {
        for (Part q : parts) {
            RectF r = new RectF(q.r);
            r.inset(-5 * dp, -5 * dp);
            if (r.contains(x, y)) return q;
        }
        return null;
    }

    private void move(Part q, float v) {
        byte[] m = q.kind == PITCH ? k.bendTo(v) : k.set(q.cc, v);
        if (m != null) out.send(m);
    }

    private void slide(Part q, float y) {
        move(q, Math.max(0, Math.min(1, (q.r.bottom - 8 * dp - y) / (q.r.height() - 16 * dp))));
    }

    private void letGo(int pid) {
        Part q = touch.get(pid);
        touch.remove(pid);
        from.remove(pid);
        if (q != null && q.kind == PITCH && k != null) move(q, 0.5f);      // (it springs back)
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (k == null) return false;
        int a = e.getActionMasked(), i = e.getActionIndex(), pid = e.getPointerId(i);
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
            Part q = at(e.getX(i), e.getY(i));
            if (q == null) return a != MotionEvent.ACTION_DOWN;            // not a control: the screen's
            touch.put(pid, q);
            from.put(pid, new float[] {e.getX(i), e.getY(i), q.kind == DIAL ? Math.max(k.value(q.cc), k.value(q.cc) < 0 ? 0.5f : 0) : 0});
            if (q.kind == BUTTON) {
                k.press(q.label);
                out.transport(q.label);
            } else if (q.kind != DIAL) slide(q, e.getY(i));
        } else if (a == MotionEvent.ACTION_MOVE) {
            for (int j = 0; j < e.getPointerCount(); j++) {
                Part q = touch.get(e.getPointerId(j));
                if (q == null || q.kind == BUTTON) continue;
                if (q.kind == DIAL) {                                      // up or right: more
                    float[] f = from.get(e.getPointerId(j));
                    move(q, Math.max(0, Math.min(1, f[2] + ((e.getX(j) - f[0]) - (e.getY(j) - f[1])) / (150 * dp))));
                } else slide(q, e.getY(j));
            }
        } else if (a == MotionEvent.ACTION_POINTER_UP) {
            letGo(pid);
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            while (touch.size() > 0) letGo(touch.keyAt(0));
        }
        invalidate();
        return true;
    }
}
