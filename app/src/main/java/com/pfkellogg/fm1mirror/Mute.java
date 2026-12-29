package com.pfkellogg.fm1mirror;

/**
 * Mute FM-1, as the desktop app's (main.rs mute_way, knobs.rs follow_master): the FM-1's own speaker and headphones
 * silent. Our Big Screen builds take MASTER at 0 and keep it until its real knob is turned; fm1-base's mirror (version 7)
 * has a mute of its own; SHRUB has a setting on the FM-1. No Android here, so it's tested on the computer (test/MuteTest).
 */
final class Mute {
    static final int NONE = 0, MASTER = 1, OWN = 2, SHRUB = 3;
    /** How far the real MASTER knob moves (0..1023) before it takes over from the app: SLOOP's own margin. */
    static final int POT_MOVE = 24;

    /** base: fm1-base's mirror (its USB sound follows MASTER, so MASTER is no mute); op7: it can mute; panel: it takes our knobs. */
    static int way(boolean base, boolean op7, boolean shrub, boolean panel) {
        return base ? (op7 ? OWN : NONE) : shrub ? SHRUB : panel ? MASTER : NONE;
    }

    /** Where the real MASTER knob is, from a build that says so (F0 7D 'B' 'S' 0A lo hi F7), or -1. */
    static int realMaster(byte[] m) {
        if (m.length != 8 || m[0] != (byte) 0xF0 || m[1] != 0x7D || m[2] != 'B' || m[3] != 'S' || m[4] != 0x0A || m[7] != (byte) 0xF7) return -1;
        return Math.min(1023, (m[5] & 127) | (m[6] & 127) << 7);
    }

    private boolean on, held;
    private int master = 512, back = 512, pot = -1, heldAt = -1;

    synchronized boolean on() {
        return on;
    }

    /** Muted: MASTER goes to 0 (send it). */
    synchronized void mute() {
        if (on) return;
        back = master > 0 ? master : 512;
        on = true;
        hold(0);
    }

    /** Heard again: the MASTER to send, or -1 if it wasn't muted. */
    synchronized int unmute() {
        if (!on) return -1;
        on = false;
        hold(back);
        return back;
    }

    private void hold(int v) {
        master = v;
        held = true;
        heldAt = pot;
    }

    /** MASTER turned in the app (the big knob, the Shuttle): above 0, the FM-1 has its sound back. */
    synchronized void turned(int v) {
        hold(v);
        if (v > 0) on = false;
    }

    /** The real knob's place: it takes over once it's turned, not for its wobble. */
    synchronized void real(int v) {
        pot = v;
        if (held) {
            if (heldAt < 0) {
                heldAt = v;
                return;
            }
            if (Math.abs(v - heldAt) <= POT_MOVE) return;
            held = false;
            on = false;
        }
        master = v;
    }

    /** A new link: another FM-1, perhaps. */
    synchronized void clear() {
        on = held = false;
        master = back = 512;
        pot = heldAt = -1;
    }
}
