package com.pfkellogg.fm1mirror;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** SHRUB's own pages (a folder of NAME.rgba, 240 x 240, from the emulator; without one only the first checks run). */
public class ShrubKnobsTest {
    static void eq(Object a, Object b, String w) { if (!String.valueOf(a).equals(String.valueOf(b))) throw new AssertionError(w + ": " + a + " != " + b); }
    static String dir;
    static int[] load(String n) throws Exception {
        byte[] b = Files.readAllBytes(new File(dir, n + ".rgba").toPath());
        int[] px = new int[Codec.SIZE * Codec.SIZE];
        for (int i = 0; i < px.length; i++) px[i] = (b[4 * i] & 255) >> 3 << 11 | (b[4 * i + 1] & 255) >> 2 << 5 | (b[4 * i + 2] & 255) >> 3;
        return px;
    }
    static byte[] turn(int e, int n) { return Panel.turn(e, n); }
    static String s(byte[] b) { return b == null ? "null" : Arrays.toString(b); }

    public static void main(String[] a) throws Exception {
        int[] black = new int[Codec.SIZE * Codec.SIZE];
        ShrubKnobs k = new ShrubKnobs();
        eq(s(k.instead(black, turn(2, 3), 0)), "null", "an unknown picture turns by clicks");
        eq(k.waiting(), false, "and draws nothing");
        if (a.length == 0) { System.out.println("ShrubKnobs: no pages given"); return; }
        dir = a[0];
        int seen = 0;
        for (String f : new File(dir).list()) {
            String n = f.replace(".rgba", ""), want = n.split("_")[0], got = ShrubKnobs.page(load(n), new int[4]);
            seen++;
            if (want.startsWith("num")) {
                eq(ShrubKnobs.slot(load(n)) + 1, Integer.parseInt(want.substring(3)), n);
                eq(got.equals("HOME") || got.equals("MACROS"), true, n);
            } else eq(got, want, n);
            if (want.equals("SAVE")) {
                eq(ShrubKnobs.saveTop(load(n)) + 1, n.substring(5), n);
                eq(ShrubKnobs.saveFoot(load(n)) + 1, n.substring(5), n);
            }
            if (want.equals("VOICING")) eq(ShrubKnobs.voice(load(n)), n.endsWith("m") ? 1 : 0, n);
        }
        int[] home = load("HOME");
        int v = ShrubKnobs.value(home, 0);
        eq(s(k.instead(home, turn(2, 5), 0)), Arrays.toString(new byte[] {(byte) 0xB0, 74, (byte) (v + 5)}), "CUTOFF");
        eq(s(k.instead(home, turn(2, 63), 0)), Arrays.toString(new byte[] {(byte) 0xB0, 74, 127}), "the most");
        eq(s(k.instead(home, turn(2, -63), 0)), Arrays.toString(new byte[] {(byte) 0xB0, 74, 64}), "on from the value sent");
        eq(k.says(0), "50%", "its words");
        eq(k.shown(home, 0, 100)[0], 64, "drawn at once");
        eq(k.shown(home, 0, 12001) == null, true, "SHRUB's picture wins in the end");
        int[] s1 = load("SAVE_1"), s107 = load("SAVE_107"), half = s1.clone();
        System.arraycopy(s107, 240 * 120, half, 240 * 120, 240 * 120);
        k = new ShrubKnobs();
        eq(s(k.instead(s1, turn(2, 63), 0)), "null", "SLOT's clicks go as they are");
        k.instead(s1, turn(2, 43), 0);
        eq(k.says(0) + k.checking(s1), "107true", "the slot at once, REPLACES covered");
        eq(k.shown(half, 0, 2000) != null && k.checking(half), true, "still, with the old line at the top");
        eq(k.shown(s107, 0, 4000) == null, true, "SHRUB agrees");
        int[] s91 = load("SAVE_91"), s106 = load("SAVE_106");
        k = new ShrubKnobs();
        k.instead(s91, turn(2, 20), 0);
        eq(s(k.missing(s106, 3000)), "null", "not yet");
        eq(s(k.missing(s106, 6000)), s(turn(2, 5)), "the lost clicks again");
        eq(s(k.missing(s106, 7000)), "null", "once a lap");
        eq(s(k.missing(s106, 12000)), s(turn(2, 5)), "and once more");
        eq(s(k.missing(s106, 18000)), "null", "then no more");
        k = new ShrubKnobs();
        k.instead(load("VOICING_2m"), turn(2, -1), 0);
        eq(k.says(0), "POLY", "POLY at once");
        for (int n = 0; n < 4; n++) { int c = ShrubKnobs.ring(home, n); eq((c >> 16 & 255) > (c & 255), true, "the ring's own colour"); }
        System.out.println("ShrubKnobs: " + seen + " pages, all right");
    }
}
