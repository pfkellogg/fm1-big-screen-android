package com.pfkellogg.fm1mirror;

/**
 * Volume Clamping: the kid-safe volume cap of our SLOOP Big Screen build (sloop_src branch kid-safe-volume: volcap.c,
 * fm1bs_panel.c FM1BS_VOLCLAMP), as the desktop app's volclamp.rs. MASTER's whole travel is spread over 0 .. the clamp,
 * so the FM-1 is never louder than that, whoever turns the knob.
 *
 * - to the FM-1: F0 7D 'F' 'S' 0F v F7 sets it (v 10..99 %; 0 OFF); F0 7D 'F' 'S' 0F F7 only asks;
 * - from the FM-1: F0 7D 'F' 'S' 0F v F7 (v 0 OFF, 10..99 clamping on), as the answer and again whenever it changes
 *   (also when set on the FM-1 itself: ENV + LFO held 1 s, then MASTER). A firmware without it never answers: the app
 *   then shows no Volume clamping control.
 *
 * On the FM-1, PLAY glows dim red while clamping is on (the app shows a red "Volume clamping on" light, and PLAY red
 * on the Lights strip).
 */
final class VolClamp {
    private VolClamp() {}

    static final byte[] ASK = {(byte) 0xF0, 0x7D, 'F', 'S', 0x0F, (byte) 0xF7};
    /** Not answered: no control. */
    static final int UNKNOWN = -1;
    static final int OFF = 0;

    /** The clamps offered after OFF: 10 % .. 95 % in fives (100 % would be no clamp: that's OFF). */
    static int[] choices() {
        int[] c = new int[18];
        for (int i = 0; i < c.length; i++) c[i] = 10 + 5 * i;
        return c;
    }

    /** Set it: 0 (or anything outside 10..99) = OFF. */
    static byte[] set(int pct) {
        int v = pct >= 10 && pct <= 99 ? pct : 0;
        return new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 0x0F, (byte) v, (byte) 0xF7};
    }

    /** The FM-1's answer, if this is one: OFF (0) or the clamp (10..99); UNKNOWN if it isn't one. */
    static int answer(byte[] m) {
        if (m.length != 7 || m[0] != (byte) 0xF0 || m[1] != 0x7D || m[2] != 'F' || m[3] != 'S' || m[4] != 0x0F
                || m[6] != (byte) 0xF7) return UNKNOWN;
        int v = m[5] & 0xFF;
        return v == 0 ? OFF : v >= 10 && v <= 99 ? v : UNKNOWN;
    }

    /** As the control says it: "OFF" / "33%". */
    static String name(int pct) {
        return pct >= 10 ? pct + "%" : "OFF";
    }
}
