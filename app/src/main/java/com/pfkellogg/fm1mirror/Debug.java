package com.pfkellogg.fm1mirror;

import java.util.ArrayDeque;
import java.util.Locale;

/**
 * The bug button's debugger and protocol analyzer (as the desktop app's debug.rs / debugui.rs): every message between
 * the app and the FM-1, decoded, with macro steps traced, and how much the screen really changed for the bytes it took.
 * Counting is on only while the debugger is open (the picture check reads the screen for each picture message).
 */
final class Debug {
    static volatile boolean on;
    /** A macro step running now: its messages are marked with it ("macro 7. The filter: press EDIT"). */
    static volatile String label;

    static final String[] KINDS = {"Screen pictures", "Button lights", "Presses and knobs", "Notes", "Firmware info", "Other"};
    static final int PICTURE = 0, LIGHTS = 1, PRESS = 2, NOTES = 3, INFO = 4, OTHER = 5;

    // [dir 0 in / 1 out][kind]
    private static final long[][] msgs = new long[2][KINDS.length], bytes = new long[2][KINDS.length];
    private static long pictures, stillPictures, stillBytes, changedPixels, pictureBytes;
    private static long since = System.currentTimeMillis();
    private static final ArrayDeque<String> log = new ArrayDeque<>();
    private static final int LOG = 400;

    static int kind(byte[] m) {
        int n = m.length;
        if (n == 0) return OTHER;
        int s = m[0] & 0xff;
        if (s >= 0x80 && s < 0xb0) return NOTES;
        if (s == 0xf0 && n > 5 && m[1] == 0x7d && m[2] == 'F' && m[3] == 'S') {
            switch (m[4]) {
                case 1: return PICTURE;
                case 4: case 6: case 7: return PRESS;
                case 5: return LIGHTS;
                default: return OTHER;
            }
        }
        if (Codec.firmwareInfo(m) != null) return INFO;
        return OTHER;
    }

    /** A message from the FM-1, before it's applied: a picture is checked against the screen it would paint. */
    static synchronized void in(byte[] m, int[] pixels) {
        if (!on) return;
        int k = kind(m);
        if (k == OTHER && Panel.lights(m) != null) k = LIGHTS;
        count(0, k, m);
        if (k == PICTURE && pixels != null) {
            int changed = changes(pixels, m);
            pictures++;
            pictureBytes += m.length;
            changedPixels += changed;
            if (changed == 0) {
                stillPictures++;
                stillBytes += m.length;
            }
            if (log.isEmpty() || !log.peekLast().contains("picture")) add(0, k, m, changed == 0 ? "picture, changed nothing" : "picture, " + changed + " pixels changed");
        } else add(0, k, m, null);
    }

    static synchronized void out(byte[] m) {
        if (!on) return;
        int k = kind(m);
        count(1, k, m);
        add(1, k, m, null);
    }

    private static void count(int dir, int k, byte[] m) {
        msgs[dir][k]++;
        bytes[dir][k] += m.length;
    }

    /** How many pixels an FS 1 picture message (a row's runs) would change. */
    private static int changes(int[] pixels, byte[] m) {
        int n = m.length, size = Codec.SIZE;
        if (n < 10) return 0;
        int y = (m[5] & 127) | (m[6] & 127) << 7, x = (m[7] & 127) | (m[8] & 127) << 7, c = 0;
        if (y >= size) return 0;
        for (int i = 9; i + 4 <= n - 1; i += 4) {
            int v = ((m[i + 1] & 127) | (m[i + 2] & 127) << 7 | (m[i + 3] & 127) << 14) & 0xffff;
            for (int r = 0; r < (m[i] & 127); r++, x++)
                if (x < size && pixels[y * size + x] != v) c++;
        }
        return c;
    }

    private static void add(int dir, int k, byte[] m, String what) {
        StringBuilder s = new StringBuilder();
        long t = System.currentTimeMillis() - since;
        s.append(String.format(Locale.ROOT, "%7.2f ", t / 1000.0)).append(dir == 0 ? "FM-1 → app  " : "app → FM-1  ");
        s.append(what != null ? what : describe(m, k));
        String l = label;
        if (l != null) s.append("   [macro ").append(l).append(']');
        log.addLast(s.toString());
        while (log.size() > LOG) log.removeFirst();
    }

    private static String describe(byte[] m, int k) {
        if (k == PRESS && m.length >= 8) {
            int id = m[5] & 127;
            if (m[4] == 7) {
                String b = id < Panel.BUTTONS.length ? Panel.BUTTONS[id] : "key " + (id - 13);
                return (m[6] == 1 ? "press " : "let go ") + b;
            }
            if (m[4] == 4) {
                int v = m[6] & 127;
                return "turn " + Panel.NAMES[id & 7] + " " + (v > 63 ? v - 128 : v);
            }
            return "MASTER " + ((m[5] & 127) | (m[6] & 127) << 7);
        }
        if (k == NOTES && m.length >= 3) {
            boolean down = (m[0] & 0xf0) == 0x90 && m[2] != 0;
            return (down ? "note on " : "note off ") + NoteNames.name(m[1] & 127) + "  ch " + ((m[0] & 15) + 1);
        }
        if (k == LIGHTS) return "button lights";
        if (m.length >= 6 && (m[0] & 0xff) == 0xf0 && m[1] == 0x7d && m[2] == 'F' && m[3] == 'S') {
            if (m[4] == 0) return "hello: the app asks for the screen";
            if (m[4] == 2) {
                StringBuilder t = new StringBuilder();
                for (int i = 5; i < m.length - 1; i++) if (m[i] >= 32 && m[i] < 127) t.append((char) m[i]);
                return "who I am: " + t;
            }
        }
        if (k == INFO) return "firmware: " + Codec.firmwareInfo(m);
        StringBuilder h = new StringBuilder(KINDS[k].toLowerCase(Locale.ROOT)).append(": ");
        for (int i = 0; i < Math.min(12, m.length); i++) h.append(String.format(Locale.ROOT, "%02X ", m[i] & 0xff));
        if (m.length > 12) h.append("… (").append(m.length).append(" bytes)");
        return h.toString();
    }

    static synchronized void clear() {
        for (int d = 0; d < 2; d++)
            for (int k = 0; k < KINDS.length; k++) msgs[d][k] = bytes[d][k] = 0;
        pictures = stillPictures = stillBytes = changedPixels = pictureBytes = 0;
        since = System.currentTimeMillis();
        log.clear();
    }

    static synchronized String log() {
        StringBuilder s = new StringBuilder();
        for (String l : log) s.append(l).append('\n');
        return s.toString();
    }

    private static String kb(long b) {
        return b < 2048 ? b + " B" : String.format(Locale.ROOT, "%.1f KB", b / 1024.0);
    }

    /** The one amber line at the top. */
    static synchronized String line() {
        double secs = Math.max(1, (System.currentTimeMillis() - since) / 1000.0);
        long in = 0, out = 0;
        for (int k = 0; k < KINDS.length; k++) {
            in += bytes[0][k];
            out += bytes[1][k];
        }
        String s = String.format(Locale.ROOT, "ANALYZER  in %s/s  out %s/s  ·  %d pictures", kb(Math.round(in / secs)), kb(Math.round(out / secs)), pictures);
        if (pictures > 0)
            s += String.format(Locale.ROOT, "  ·  %d%% of picture bytes changed nothing", Math.round(100.0 * stillBytes / Math.max(1, pictureBytes)));
        return s;
    }

    /** The table, the findings and the suggestions, as text (also what Copy report copies). */
    static synchronized String report() {
        double secs = Math.max(1, (System.currentTimeMillis() - since) / 1000.0);
        StringBuilder s = new StringBuilder();
        s.append(String.format(Locale.ROOT, "Protocol analyzer, %.0f s\n\n", secs));
        s.append(String.format(Locale.ROOT, "%-19s %8s %10s %8s %10s\n", "", "in msgs", "in bytes", "out msgs", "out bytes"));
        long ti = 0, to = 0;
        for (int k = 0; k < KINDS.length; k++) {
            s.append(String.format(Locale.ROOT, "%-19s %8d %10s %8d %10s\n", KINDS[k], msgs[0][k], kb(bytes[0][k]), msgs[1][k], kb(bytes[1][k])));
            ti += bytes[0][k];
            to += bytes[1][k];
        }
        s.append(String.format(Locale.ROOT, "%-19s %8s %10s %8s %10s\n\n", "Total", "", kb(ti), "", kb(to)));
        if (pictures > 0) {
            s.append(String.format(Locale.ROOT, "Pictures: %d, %d changed nothing (%d%% of their bytes, %s).\n", pictures, stillPictures,
                    Math.round(100.0 * stillBytes / Math.max(1, pictureBytes)), kb(stillBytes)));
            if (changedPixels > 0)
                s.append(String.format(Locale.ROOT, "Each changed pixel took %.1f bytes.\n", (double) pictureBytes / changedPixels));
        } else s.append("No screen pictures yet: play or turn a knob.\n");
        s.append("\nSuggestions\n");
        if (stillPictures > 0)
            s.append("• Send a row only when it changed: keep a check sum of each row and skip the rows that are the same. That saves the bytes above that changed nothing.\n");
        s.append("• Flash, RAM, the pool and the sounds: run FM-1 Squeeze (aikellogg.com/#/squeeze): python3 fm1squeeze.py report .\n");
        s.append("• Public builds don't need the developer stuff: USB serial console, debug stats, crash history. The player never sees them.\n");
        return s.toString();
    }
}
