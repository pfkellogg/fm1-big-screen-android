package com.pfkellogg.fm1mirror;

import static com.pfkellogg.fm1mirror.I18n.tr;
import static com.pfkellogg.fm1mirror.I18n.trf;

import java.util.Arrays;
import java.util.Locale;

/**
 * What a keyboard's own knobs, sliders, wheels and buttons say (as the desktop app's src/controls.rs), for
 * ControlsView beside the FM-1's screen: a MiniLab 3's knobs and sliders with what its little screen says, a
 * Keystation's volume, pitch, mod and transport, and for any other keyboard what it has sent so far.
 * The MiniLab doesn't send its little screen's text: it's worked out from what was touched.
 * Fed from MIDI threads, read from the screen's: every method that touches the state is synchronized.
 */
final class Controls {
    static final int OTHER = 0, KEYSTATION = 1, MINILAB = 2;

    /** MiniLab 3: what its knobs 1..8 and sliders 1..4 send in its two own programs. */
    private static final int[][] KNOBS = {{74, 71, 76, 77, 93, 18, 19, 16}, {86, 87, 89, 90, 110, 111, 116, 117}};
    private static final int[][] SLIDERS = {{82, 83, 85, 17}, {14, 15, 30, 31}};
    private static final String[] PROGRAMS = {"Arturia", "DAW"};
    /** The transport, as Mackie Control notes 91..99. */
    private static final String[] MACKIE = {"<<", ">>", "Stop", "Play", "Rec", "Up", "Down", "Left", "Right"};
    /** The MiniLab's own: CC 105..109. */
    private static final String[] ML_TRANSPORT = {"Loop", "Stop", "Play", "Rec", "Tap"};

    final int layout;
    final String name;
    private final int[] cc = new int[128];          // -1: not heard yet, so not known
    private float bend;                             // -1 .. 1
    private int program;                            // an index into PROGRAMS (a MiniLab's; its normal one until it says)
    private String head = "", value = "", button;
    private long at, buttonAt;

    Controls(String device) {
        layout = isMiniLab(device) ? MINILAB : device.toLowerCase(Locale.US).contains("keystation") ? KEYSTATION : OTHER;
        int p = device.indexOf(" (");
        String n = p > 0 ? device.substring(0, p) : device;
        name = layout == MINILAB ? "MiniLab 3" : n;
        Arrays.fill(cc, -1);
    }

    static boolean isMiniLab(String device) {
        return device.toLowerCase(Locale.US).replace(" ", "").contains("minilab3");
    }

    /** A Keystation's second port: its transport buttons (notes that must not be played). */
    static boolean isTransport(String device, int port) {
        return port > 0 && device.toLowerCase(Locale.US).contains("keystation");
    }

    /** One port's bytes, as they come (running status, SysEx in pieces). */
    final class Stream {
        private final boolean transport;
        private final byte[] m = new byte[16];
        private int have;
        private boolean sysex;

        Stream(boolean transport) {
            this.transport = transport;
        }

        /** True if something to show came. */
        boolean feed(byte[] d, int offset, int count) {
            boolean any = false;
            for (int i = offset; i < offset + count; i++) {
                int b = d[i] & 0xff;
                if (b >= 0xf8) continue;                 // clock and the like
                if (b == 0xf7) {
                    if (sysex) any |= sysex(m, have);
                    sysex = false;
                    have = 0;
                } else if (b >= 0x80) {
                    sysex = b == 0xf0;
                    m[0] = (byte) b;
                    have = b < 0xf0 || sysex ? 1 : 0;
                } else if (have > 0) {
                    if (have < m.length) m[have++] = (byte) b;
                    if (sysex) continue;
                    int type = m[0] & 0xf0;
                    if (have == (type == 0xc0 || type == 0xd0 ? 2 : 3)) {
                        if (have == 3) any |= message(m[0] & 0xff, m[1], m[2], transport);
                        have = 1;                        // (running status)
                    }
                }
            }
            return any;
        }
    }

    private synchronized void say(String h, String v) {
        head = h;
        value = v;
        at = System.currentTimeMillis();
    }

    /** "Program chosen" on a MiniLab 3 (Shift + pad 3): F0 00 20 6B 7F 42 02 00 40 62 p F7, p 1 Arturia, 2 DAW. */
    private synchronized boolean sysex(byte[] m, int n) {
        byte[] want = {(byte) 0xf0, 0, 0x20, 0x6b, 0x7f, 0x42, 2, 0, 0x40, 0x62};
        if (layout != MINILAB || n != 11) return false;
        for (int i = 0; i < want.length; i++) if (m[i] != want[i]) return false;
        if (m[10] != 1 && m[10] != 2) return false;
        program = m[10] - 1;
        say(tr("Program"), PROGRAMS[program]);
        return true;
    }

    private synchronized boolean message(int status, int a, int b, boolean transport) {
        switch (status & 0xf0) {
            case 0x90:
                if (transport) {
                    if (a < 91 || a > 99) return false;
                    if (b > 0) press(MACKIE[a - 91]);
                    return true;
                }
                if (b == 0) return false;
                if (layout == MINILAB && (status & 15) == 9 && a >= 36 && a < 52)
                    say(trf("Pad {}", (a - 36) % 8 + 1 + (a >= 44 ? " B" : "")), String.valueOf(b));
                else say(note(a), String.valueOf(b));
                return true;
            case 0xb0:
                if (transport) return false;
                controller(a, b);
                return true;
            case 0xe0:
                bend = ((a | b << 7) - 8192) / 8192f;
                say(tr("Pitch"), String.format(Locale.US, "%+d", Math.round(bend * 100)));
                return true;
            default:
                return false;
        }
    }

    static String note(int n) {
        return new String[] {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"}[n % 12] + (n / 12 - 1);
    }

    private static int find(int[] a, int x) {
        for (int i = 0; i < a.length; i++) if (a[i] == x) return i;
        return -1;
    }

    private void controller(int c, int v) {
        cc[c] = v;
        if (layout == MINILAB) {
            for (int p = 0; p < 2; p++) {
                int k = find(KNOBS[p], c), s = find(SLIDERS[p], c);
                if (k < 0 && s < 0) continue;
                program = p;                             // (only that program sends it)
                say(k >= 0 ? trf("Knob {}", k + 1) : trf("Slider {}", s + 1), String.valueOf(v));
                return;
            }
            if (c >= 105 && c <= 109) {
                if (v > 0) press(ML_TRANSPORT[c - 105]);
                return;
            }
            if (c == 28 || c == 114) {
                say(tr("Main knob"), v > 64 ? "+" : "-");
                return;
            }
            if (c == 115 || c == 118) {
                if (v > 0) say(tr("Main knob"), tr("Pressed"));
                return;
            }
        }
        say(c == 1 ? tr("Mod") : c == 7 ? tr("Volume") : c == 64 ? tr("Pedal") : "CC " + c, String.valueOf(v));
    }

    synchronized void press(String b) {
        button = b;
        buttonAt = System.currentTimeMillis();
        say(tr(b), "");
    }

    // ---- moved on the screen: what to send, as the keyboard would have

    synchronized byte[] set(int c, float v) {
        int x = Math.max(0, Math.min(127, Math.round(v * 127)));
        if (cc[c] == x) return null;
        controller(c, x);
        return new byte[] {(byte) 0xb0, (byte) c, (byte) x};
    }

    synchronized byte[] bendTo(float v) {                // 0 .. 1, its rest at 0.5
        int w = Math.max(0, Math.min(16383, Math.round(v * 16384)));
        message(0xe0, w & 127, w >> 7, false);
        return new byte[] {(byte) 0xe0, (byte) (w & 127), (byte) (w >> 7)};
    }

    // ---- read by the view

    synchronized int[] knobs() { return KNOBS[program]; }
    synchronized int[] sliders() { return SLIDERS[program]; }
    /** A controller's place, 0 .. 1, or -1 while it isn't known. */
    synchronized float value(int c) { return cc[c] < 0 ? -1 : cc[c] / 127f; }
    synchronized float bend() { return (bend + 1) / 2; }
    synchronized String program() { return layout == MINILAB ? PROGRAMS[program] : null; }
    synchronized String head() { return head; }
    synchronized String value() { return value; }
    synchronized long at() { return at; }
    synchronized String button() { return System.currentTimeMillis() - buttonAt < 1500 ? button : null; }
}
