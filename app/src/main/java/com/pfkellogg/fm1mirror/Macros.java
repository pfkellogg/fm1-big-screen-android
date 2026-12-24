package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.os.Handler;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Macros: one tap does a job that takes many presses on the FM-1. The same files as the desktop app's
 * (fm1-mirror macros/&lt;family&gt;.txt, copied to assets/macros), the same format and the same timing:
 * {@code family}, {@code match}, {@code group}, then {@code macro<TAB>name<TAB>safe|confirm<TAB>about} with its steps
 * under it (tap / hold / release BUTTON, key N, turn KNOB N, wait MS, set global|track ID V, store sound N).
 * Every button held is let go at the end, and when a macro is stopped.
 */
final class Macros {
    static final String[] FILES = {"sloop", "shrub"};
    /** A tap: down this long, then this long before the next step (as the desktop app). */
    private static final int DOWN = 120, GAP = 160;
    private static final int[] WHITE = {0, 2, 4, 6, 7, 9, 11, 12, 14, 16, 18, 19, 21, 23, 24, 26};

    static final class Macro {
        String name, group, about;
        boolean confirm;
        final List<String> steps = new ArrayList<>();
    }

    static final class Family {
        String name = "";
        final List<String> matches = new ArrayList<>();
        final List<Macro> macros = new ArrayList<>();
    }

    /** What a macro sends: a remote message (press / turn, through the app's own path) or a raw one (SLOOP's editor). */
    interface Out {
        void panel(byte[] m);
        void raw(byte[] m);
        /** Said and shown: "press EDIT", "turn KNOB 1 6". */
        void step(String what);
        void done(String name);
    }

    static Family load(Context c, String file) {
        Family f = new Family();
        try (InputStream in = c.getAssets().open("macros/" + file + ".txt")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            String group = "";
            for (String line : b.toString("UTF-8").split("\n")) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] cols = line.split("\t");
                switch (cols[0].trim()) {
                    case "family": f.name = cols.length > 1 ? cols[1] : ""; break;
                    case "group": group = cols.length > 1 ? cols[1] : ""; break;
                    case "match":
                        for (int i = 1; i < cols.length; i++) f.matches.add(cols[i].toUpperCase(Locale.ROOT));
                        break;
                    case "macro": {
                        Macro m = new Macro();
                        m.name = cols.length > 1 ? cols[1] : "";
                        m.group = group;
                        m.confirm = cols.length > 2 && cols[2].equals("confirm");
                        m.about = cols.length > 3 ? cols[3] : "";
                        f.macros.add(m);
                        break;
                    }
                    default:
                        if (!f.macros.isEmpty()) f.macros.get(f.macros.size() - 1).steps.add(t);
                }
            }
        } catch (Exception ignored) {
        }
        return f;
    }

    /** The family for what the FM-1 says it runs ("FELUCCA SLOOP 2.8.5", a USB name, "SHRUB"), or null. */
    static Family forFirmware(Context c, String firmware) {
        if (firmware == null) return null;
        List<String> words = new ArrayList<>();
        for (String w : firmware.toUpperCase(Locale.ROOT).split("[^A-Z0-9-]+")) if (!w.isEmpty()) words.add(w);
        for (String file : FILES) {
            Family f = load(c, file);
            for (String m : f.matches) if (words.contains(m)) return f;
        }
        return null;
    }

    static int button(String name) {
        for (int i = 0; i < Panel.BUTTONS.length; i++) if (Panel.BUTTONS[i].equalsIgnoreCase(name)) return i;
        return -1;
    }

    static int knob(String name) {
        for (int i = 0; i < Panel.NAMES.length; i++) if (Panel.NAMES[i].equalsIgnoreCase(name.replace('_', ' '))) return i;
        return -1;
    }

    /** A key's remote id (14 = F3): by white-key number (1..16) or by name (F3 .. G5, sharps as F#3). */
    static int key(String s) {
        try {
            int n = Integer.parseInt(s);
            return n >= 1 && n <= 16 ? 14 + WHITE[n - 1] : -1;
        } catch (NumberFormatException ignored) {
        }
        s = s.toUpperCase(Locale.ROOT);
        int d = 0;
        while (d < s.length() && !Character.isDigit(s.charAt(d))) d++;
        if (d == 0 || d == s.length()) return -1;
        String[] pcs = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
        int pc = -1;
        for (int i = 0; i < pcs.length; i++) if (pcs[i].equals(s.substring(0, d))) pc = i;
        if (pc < 0) return -1;
        int k = Integer.parseInt(s.substring(d)) * 12 + pc - (3 * 12 + 5);
        return k >= 0 && k < 27 ? 14 + k : -1;
    }

    static byte[] set(int scope, int id, int v) {
        int w = Math.max(0, Math.min(16383, v + 8192));
        return new byte[] {(byte) 0xF0, 0x7D, 'F', 'L', 3, (byte) scope, (byte) id, (byte) (w & 127), (byte) (w >> 7), (byte) 0xF7};
    }

    /** One macro running: its steps on a timeline, sent from the main thread. */
    static final class Run {
        final String name;
        private final Handler h;
        private final Out out;
        private final List<Runnable> posted = new ArrayList<>();
        private final List<Integer> held = new ArrayList<>();
        private boolean stopped;

        Run(Macro m, Handler h, Out out) {
            this.name = m.name;
            this.h = h;
            this.out = out;
            long t = 0;
            List<Integer> hold = new ArrayList<>();
            for (String s : m.steps) {
                String[] w = s.trim().split("\\s+");
                if (w.length == 0) continue;
                switch (w[0]) {
                    case "tap": case "key": {
                        int id = w[0].equals("key") ? key(w[1]) : button(w[1]);
                        if (id < 0) break;
                        String said = w[0].equals("key") ? "key " + w[1] : "press " + w[1];
                        at(t, () -> { out.step(said); press(id, true); });
                        at(t + DOWN, () -> press(id, false));
                        t += DOWN + GAP;
                        break;
                    }
                    case "hold": case "release": {
                        boolean isKey = w.length > 2 && w[1].equals("key");
                        int id = isKey ? key(w[2]) : button(w[1]);
                        if (id < 0) break;
                        boolean down = w[0].equals("hold");
                        String said = (down ? "hold " : "let go ") + (isKey ? "key " + w[2] : w[1]);
                        at(t, () -> { if (down) out.step(said); press(id, down); });
                        if (down) hold.add(id); else hold.remove(Integer.valueOf(id));
                        t += GAP;
                        break;
                    }
                    case "turn": {
                        if (w.length < 3) break;
                        StringBuilder k = new StringBuilder();
                        for (int i = 1; i < w.length - 1; i++) k.append(i > 1 ? " " : "").append(w[i]);
                        int e = knob(k.toString());
                        int n;
                        try { n = Integer.parseInt(w[w.length - 1]); } catch (NumberFormatException x) { break; }
                        if (e < 0) break;
                        String said = "turn " + k + " " + n;
                        at(t, () -> { out.step(said); out.panel(Panel.turn(e, n)); });
                        t += GAP;
                        break;
                    }
                    case "wait":
                        try { t += Long.parseLong(w[1]); } catch (Exception ignored) { }
                        break;
                    case "set":
                        if (w.length == 4) {
                            int sc = w[1].equals("global") ? 1 : 0;
                            int id = Integer.parseInt(w[2]), v = Integer.parseInt(w[3]);
                            at(t, () -> out.raw(set(sc, id, v)));
                            t += GAP;
                        }
                        break;
                    case "store":
                        if (w.length == 3) {
                            int slot = Integer.parseInt(w[2]) - 1;
                            at(t, () -> { out.raw(new byte[] {(byte) 0xF0, 0x7D, 'F', 'L', 19, (byte) slot, 0, (byte) 0xF7}); out.step("store sound " + (slot + 1)); });
                            t += 1200;
                        }
                        break;
                }
            }
            for (int id : hold) at(t, () -> press(id, false));
            at(t + 50, () -> { if (!stopped) { stopped = true; out.done(name); } });
        }

        private void at(long ms, Runnable r) {
            posted.add(r);
            h.postDelayed(r, ms);
        }

        private void press(int id, boolean down) {
            if (stopped) return;
            if (down) held.add(id); else held.remove(Integer.valueOf(id));
            out.panel(Panel.press(id, down));
        }

        boolean running() { return !stopped; }

        /** Stopped part way: everything still held is let go. */
        void stop() {
            if (stopped) return;
            for (Runnable r : posted) h.removeCallbacks(r);
            List<Integer> let = new ArrayList<>(held);
            held.clear();
            for (int id : let) out.panel(Panel.press(id, false));
            stopped = true;
            out.done(name);
        }
    }
}
