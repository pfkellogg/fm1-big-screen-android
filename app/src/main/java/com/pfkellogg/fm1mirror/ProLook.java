package com.pfkellogg.fm1mirror;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.SeekBar;

/** The studio look the desktop app has (1.4.13): sliders with a rounded dark track that fills in amber up to the value
 *  and a round light knob with an amber ring; buttons dark slate with an amber edge, amber while pressed. A TV
 *  remote's focus stays white with a thick blue edge, so you can always see where you are. */
final class ProLook {
    static final int AMBER = 0xffecb034;
    static final int SLATE = 0xff2c333a;
    static final int TRACK = 0xff2e353c;
    static final int TEXT = 0xffeef1f4;

    private ProLook() {}

    private static GradientDrawable rr(int fill, int edgeW, int edge, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (edgeW > 0) d.setStroke(edgeW, edge);
        d.setCornerRadius(r);
        return d;
    }

    /** A button's background: slate with an amber edge; pressed amber; focused (TV remote) white, thick blue edge. */
    static StateListDrawable button(float dp) {
        float r = 10 * dp;
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, rr(Color.WHITE, Math.round(4 * dp), 0xff2f7cf6, r));
        bg.addState(new int[] {android.R.attr.state_pressed}, rr(AMBER, 0, 0, r));
        bg.addState(new int[] {}, rr(SLATE, Math.round(1.5f * dp), AMBER, r));
        return bg;
    }

    /** The button's letters: light on slate, black while pressed or focused (on amber or white). */
    static ColorStateList buttonText() {
        return new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[] {Color.BLACK, Color.BLACK, TEXT});
    }

    /** Give a SeekBar the studio look. */
    static void slider(SeekBar s, float dp) {
        float r = 4 * dp;
        int h = Math.round(8 * dp);
        GradientDrawable back = rr(TRACK, Math.round(dp), 0xff181c20, r);
        back.setSize(0, h);
        GradientDrawable fill = rr(AMBER, 0, 0, r);
        fill.setSize(0, h);
        LayerDrawable track = new LayerDrawable(new Drawable[] {back, new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        s.setProgressDrawable(track);
        s.setProgressTintList(null);
        s.setProgressBackgroundTintList(null);
        int k = Math.round(26 * dp);
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[] {android.R.attr.state_pressed}, knob(k, Math.round(3 * dp), AMBER));
        thumb.addState(new int[] {android.R.attr.state_focused}, knob(k, Math.round(4 * dp), 0xff2f7cf6));
        thumb.addState(new int[] {}, knob(k, Math.round(2 * dp), AMBER));
        s.setThumb(thumb);
        s.setThumbTintList(null);
        s.setSplitTrack(false);
        s.setScaleY(1f);
        s.setMinimumHeight(Math.round(48 * dp));
        s.setPadding(Math.round(16 * dp), Math.round(10 * dp), Math.round(16 * dp), Math.round(10 * dp));
    }

    private static GradientDrawable knob(int size, int ring, int ringColour) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0xffe8ecf0);
        d.setStroke(ring, ringColour);
        d.setSize(size, size);
        return d;
    }
}
