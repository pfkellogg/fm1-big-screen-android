package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;

/**
 * The new look (as the desktop's 1.4.0, the wooden Big Screen): the bar in four cards (Screen, Sound, FM-1, Language
 * and help) with gold names, gray buttons that light up yellow, switches lit teal with a small green light, and the
 * figure button (the FM-1's screen alone, or the whole app). Colours are the desktop's (fm1-mirror src/main.rs).
 */
final class Cards {
    private Cards() {}

    /** The bar's background, the cards, their edge and their gold names. */
    static final int LID_BG = 0xff0b0c0f, CARD = 0xff17181c, CARD_EDGE = 0xff2c2e34, GOLD = 0xffd9b46a;
    /** A plain button: gray, light-gray words; lit (pressed): yellow, dark words. */
    static final int PILL = 0xff2a2c31, PILL_EDGE = 0xff41444c, PILL_ON = 0xfff5d76e, PILL_INK = 0xffd6d9e0, DARK_INK = 0xff1a1a1a;
    /** A switch: teal lit from above when on, dark when off; its light green. */
    static final int TEAL_TOP = 0xff2a8fb0, TEAL_BOT = 0xff1b6580, TEAL_EDGE = 0xff5cc3e0;
    static final int OFF_TOP = 0xff30333a, OFF_BOT = 0xff23252a, OFF_EDGE = 0xff41444c, GREEN = 0xff4ade80;
    /** The remote's focus (a TV), as before: white with a thick blue edge, dark words, so you can see where you are. */
    static final int FOCUS_FILL = Color.WHITE, FOCUS_EDGE = 0xff2f7cf6;
    /** The sides beside the FM-1's screen and its thin gray frame (the full view). */
    static final int SIDES = 0xff15161a, FRAME = 0xff2e2f34;

    private static GradientDrawable round(int fill, int edgeW, int edge, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (edgeW > 0) d.setStroke(edgeW, edge);
        d.setCornerRadius(r);
        return d;
    }

    /** Two tones, lit from above (the top half lighter), a thin edge. */
    private static Drawable litFromAbove(int top, int bot, int edge, float r, int edgeW) {
        GradientDrawable base = round(bot, 0, 0, r);
        GradientDrawable upper = new GradientDrawable();
        upper.setColor(top);
        upper.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        GradientDrawable rim = round(Color.TRANSPARENT, edgeW, edge, r);
        LayerDrawable l = new LayerDrawable(new Drawable[] {base, upper, rim});
        l.setLayerInset(1, edgeW, edgeW, edgeW, 0);
        return new HalfTop(l);
    }

    /** Keeps the second layer (the light) to the top half, whatever the button's height. */
    private static final class HalfTop extends android.graphics.drawable.DrawableWrapper {
        HalfTop(LayerDrawable l) {
            super(l);
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            LayerDrawable l = (LayerDrawable) getDrawable();
            int inset = l.getLayerInsetLeft(1);
            l.setLayerInset(1, inset, inset, inset, b.height() / 2);
            super.onBoundsChange(b);
        }
    }

    private static StateListDrawable states(Drawable focused, Drawable pressed, Drawable normal) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, focused);
        s.addState(new int[] {android.R.attr.state_pressed}, pressed);
        s.addState(new int[] {}, normal);
        return s;
    }

    /** A plain button's look: gray with a thin edge; pressed, lit yellow. */
    static StateListDrawable pill(float dp) {
        return pill(dp, PILL, PILL_EDGE);
    }

    static StateListDrawable pill(float dp, int fill, int edge) {
        float r = 10 * dp;
        return states(round(FOCUS_FILL, Math.round(4 * dp), FOCUS_EDGE, r), round(PILL_ON, 0, 0, r), round(fill, Math.max(1, Math.round(1.5f * dp)), edge, r));
    }

    /** A switch's look: on, teal lit from above with a light edge; off, dark. The same size either way. */
    static StateListDrawable switchLook(float dp, boolean on) {
        float r = 10 * dp;
        int e = Math.max(1, Math.round(1.5f * dp));
        Drawable normal = on ? litFromAbove(TEAL_TOP, TEAL_BOT, TEAL_EDGE, r, e) : litFromAbove(OFF_TOP, OFF_BOT, OFF_EDGE, r, e);
        Drawable pressed = on ? litFromAbove(0xff36a3c6, 0xff22789a, TEAL_EDGE, r, e) : litFromAbove(0xff3a3d45, 0xff2c2e34, 0xff5a5d68, r, e);
        return states(round(FOCUS_FILL, Math.round(4 * dp), FOCUS_EDGE, r), pressed, normal);
    }

    /** Words: light gray (or white on a lit switch); dark on the remote's focus and while pressed yellow. */
    static android.content.res.ColorStateList ink(int normal, int pressed) {
        return new android.content.res.ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[] {DARK_INK, pressed, normal});
    }

    /** A switch's small green light, at its left; when off the same room, empty (a switch never changes size). */
    static Drawable light(float dp, boolean on) {
        int size = Math.round(12 * dp);
        GradientDrawable glow = new GradientDrawable();
        glow.setShape(GradientDrawable.OVAL);
        glow.setColor(on ? Color.argb(60, 74, 222, 128) : Color.TRANSPARENT);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(on ? GREEN : Color.TRANSPARENT);
        LayerDrawable l = new LayerDrawable(new Drawable[] {glow, dot});
        int in = Math.round(2.4f * dp);
        l.setLayerInset(1, in, in, in, in);
        l.setBounds(0, 0, size, size);
        return l;
    }

    /**
     * Its children left to right, onto a new line when the next won't fit (the buttons in a card). Children keep the
     * width their layout params give; margins as in a LinearLayout.
     */
    static final class Flow extends ViewGroup {
        /** How many lines the last measure took. */
        int lines;

        Flow(Context c) {
            super(c);
        }

        @Override
        protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
            return p instanceof MarginLayoutParams;
        }

        @Override
        protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
            return p instanceof MarginLayoutParams ? new MarginLayoutParams((MarginLayoutParams) p) : new MarginLayoutParams(p);
        }

        @Override
        public ViewGroup.LayoutParams generateLayoutParams(android.util.AttributeSet a) {
            return new MarginLayoutParams(getContext(), a);
        }

        @Override
        protected ViewGroup.LayoutParams generateDefaultLayoutParams() {
            return new MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            int room = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
            int x = 0, lineH = 0, h = 0, widest = 0;
            lines = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                measureChildWithMargins(c, MeasureSpec.makeMeasureSpec(room == Integer.MAX_VALUE ? 0 : room, room == Integer.MAX_VALUE ? MeasureSpec.UNSPECIFIED : MeasureSpec.AT_MOST), 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0);
                MarginLayoutParams lp = (MarginLayoutParams) c.getLayoutParams();
                int cw = c.getMeasuredWidth() + lp.leftMargin + lp.rightMargin, ch = c.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
                if (lines == 0) lines = 1;
                if (x > 0 && x + cw > room) {
                    h += lineH;
                    x = 0;
                    lineH = 0;
                    lines++;
                }
                x += cw;
                widest = Math.max(widest, x);
                lineH = Math.max(lineH, ch);
            }
            h += lineH;
            int w = MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(ws) : Math.min(widest, room) + getPaddingLeft() + getPaddingRight();
            setMeasuredDimension(w, resolveSize(h + getPaddingTop() + getPaddingBottom(), hs));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int room = r - l - getPaddingLeft() - getPaddingRight();
            int x = 0, y = getPaddingTop(), lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                MarginLayoutParams lp = (MarginLayoutParams) c.getLayoutParams();
                int cw = c.getMeasuredWidth() + lp.leftMargin + lp.rightMargin, ch = c.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
                if (x > 0 && x + cw > room) {
                    y += lineH;
                    x = 0;
                    lineH = 0;
                }
                lineH = Math.max(lineH, ch);
                int left = getPaddingLeft() + x + lp.leftMargin;
                c.layout(left, y + lp.topMargin, left + c.getMeasuredWidth(), y + lp.topMargin + c.getMeasuredHeight());
                x += cw;
            }
        }
    }

    /** One card: its name in gold capitals at the top, then its buttons (a Flow). */
    static final class Card extends android.widget.LinearLayout {
        final android.widget.TextView name;
        final Flow flow;
        final String english;

        Card(Context c, String english, float dp) {
            super(c);
            this.english = english;
            setOrientation(VERTICAL);
            setBackground(round(CARD, Math.max(1, Math.round(1.5f * dp)), CARD_EDGE, 14 * dp));
            setPadding(Math.round(8 * dp), Math.round(4 * dp), Math.round(8 * dp), Math.round(4 * dp));
            name = new android.widget.TextView(c);
            name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            name.setTextColor(GOLD);
            name.setLetterSpacing(0.13f);
            name.setIncludeFontPadding(false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(Math.round(4 * dp), 0, 0, Math.round(2 * dp));
            name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            addView(name);
            flow = new Flow(c);
            addView(flow, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            retitle();
        }

        /** Its name in the language in use, in capitals. */
        void retitle() {
            String t = I18n.tr(english);
            name.setText(t.toUpperCase(java.util.Locale.getDefault()));
            name.setContentDescription(t);
        }

        /** True when it has something to show (a card with every button hidden is left out). */
        boolean anyShown() {
            for (int i = 0; i < flow.getChildCount(); i++) if (flow.getChildAt(i).getVisibility() != GONE) return true;
            return false;
        }
    }

    /**
     * The figure button, top right of the big screen: a slim figure (simple: the FM-1's screen alone, as big as it
     * goes) or a broad one (full: the whole app), growing or slimming smoothly. Focusable (the remote reaches it).
     */
    static final class FigureButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;
        private boolean simple;
        private float fat = 1f;   // 0: slim (simple), 1: broad (full)
        private long animFrom;
        private float fatFrom;

        FigureButton(Context c, float dp) {
            super(c);
            this.dp = dp;
            setFocusable(true);
            setClickable(true);
        }

        void setSimple(boolean s, boolean animate) {
            if (s == simple && animate) return;
            simple = s;
            fatFrom = fat;
            animFrom = animate ? android.os.SystemClock.uptimeMillis() : 0;
            if (!animate) fat = s ? 0f : 1f;
            invalidate();
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float target = simple ? 0f : 1f;
            if (animFrom != 0) {
                float t = Math.min(1f, (android.os.SystemClock.uptimeMillis() - animFrom) / 350f);
                fat = fatFrom + (target - fatFrom) * t;
                if (t < 1f) postInvalidateOnAnimation();
                else animFrom = 0;
            }
            boolean focus = isFocused(), down = isPressed();
            float e = 1.5f * dp;
            r.set(e / 2, e / 2, getWidth() - e / 2, getHeight() - e / 2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(focus ? FOCUS_FILL : down ? 0xff36383f : 0xff23252a);
            c.drawRoundRect(r, 12 * dp, 12 * dp, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(focus ? 4 * dp : e);
            p.setColor(focus ? FOCUS_EDGE : GOLD);
            c.drawRoundRect(r, 12 * dp, 12 * dp, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(focus ? DARK_INK : PILL_ON);
            float s = getWidth() / (46f * dp), cx = getWidth() / 2f, cy = getHeight() / 2f;
            c.drawCircle(cx, cy - 11 * dp * s, (5 + 1.5f * fat) * dp * s, p);             // the head
            float bw = (6 + 14 * fat) * dp * s, bh = 18 * dp * s, rad = Math.min(bw / 2, 9 * dp * s);
            c.drawRoundRect(cx - bw / 2, cy + 7 * dp * s - bh / 2, cx + bw / 2, cy + 7 * dp * s + bh / 2, rad, rad, p);   // the body: slim to broad
        }
    }

    /** The bug button, under the figure button: opens the debugger in the Big Screen's place (as the desktop's). */
    static final class BugButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;

        BugButton(Context c, float dp) {
            super(c);
            this.dp = dp;
            setFocusable(true);
            setClickable(true);
            setContentDescription("Debugger");
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            boolean focus = isFocused(), down = isPressed();
            float e = 1.5f * dp;
            r.set(e / 2, e / 2, getWidth() - e / 2, getHeight() - e / 2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(focus ? FOCUS_FILL : down ? 0xff36383f : 0xff23252a);
            c.drawRoundRect(r, 12 * dp, 12 * dp, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(focus ? 4 * dp : e);
            p.setColor(focus ? FOCUS_EDGE : GOLD);
            c.drawRoundRect(r, 12 * dp, 12 * dp, p);
            int ink = focus ? DARK_INK : PILL_ON;
            float s = getWidth() / (46f * dp), cx = getWidth() / 2f, cy = getHeight() / 2f + 2 * dp * s;
            p.setColor(ink);
            p.setStrokeWidth(2.2f * dp * s);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = -1; i <= 1; i++) {                                    // six legs
                float y = cy + i * 6 * dp * s;
                c.drawLine(cx - 6 * dp * s, y, cx - 14 * dp * s, y + i * 3 * dp * s - 1 * dp * s, p);
                c.drawLine(cx + 6 * dp * s, y, cx + 14 * dp * s, y + i * 3 * dp * s - 1 * dp * s, p);
            }
            c.drawLine(cx - 3 * dp * s, cy - 12 * dp * s, cx - 7 * dp * s, cy - 18 * dp * s, p);   // feelers
            c.drawLine(cx + 3 * dp * s, cy - 12 * dp * s, cx + 7 * dp * s, cy - 18 * dp * s, p);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy - 10 * dp * s, 4.5f * dp * s, p);                // head
            c.drawOval(cx - 7 * dp * s, cy - 7 * dp * s, cx + 7 * dp * s, cy + 12 * dp * s, p);   // body
            p.setColor(0xff23252a);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * dp * s);
            c.drawLine(cx, cy - 6 * dp * s, cx, cy + 11 * dp * s, p);           // wing line
        }
    }

    /** The Slots button, under the bug: opens the Slot Editor; on its page the same button, at the same place, with an
     *  arrow, goes back. Four slots drawn as bars, the first one gold. */
    static final class SlotsButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;
        private final boolean back;

        SlotsButton(Context c, float dp, boolean back) {
            super(c);
            this.dp = dp;
            this.back = back;
            setFocusable(true);
            setClickable(true);
            setContentDescription(I18n.tr(back ? "Back to the Big Screen" : "Slot Editor"));
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            boolean focus = isFocused(), down = isPressed();
            float e = 1.5f * dp;
            r.set(e / 2, e / 2, getWidth() - e / 2, getHeight() - e / 2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(focus ? FOCUS_FILL : down ? 0xff36383f : 0xff23252a);
            c.drawRoundRect(r, 12 * dp, 12 * dp, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(focus ? 4 * dp : e);
            p.setColor(focus ? FOCUS_EDGE : GOLD);
            c.drawRoundRect(r, 12 * dp, 12 * dp, p);
            float s = getWidth() / 46f, w = getWidth();
            int ink = focus ? DARK_INK : PILL_ON;
            if (back) {
                p.setColor(ink);
                p.setStrokeWidth(4 * s);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(12 * s, 23 * s, 34 * s, 23 * s, p);
                c.drawLine(12 * s, 23 * s, 21 * s, 14 * s, p);
                c.drawLine(12 * s, 23 * s, 21 * s, 32 * s, p);
                return;
            }
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 4; i++) {
                p.setColor(i == 0 ? GOLD : ink);
                r.set(10 * s, (10 + i * 7) * s, w - 10 * s, (15 + i * 7) * s);
                c.drawRoundRect(r, 2 * s, 2 * s, p);
            }
        }
    }
}
