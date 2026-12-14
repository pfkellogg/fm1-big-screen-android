package com.pfkellogg.fm1mirror;

/** Volume Clamping's messages (as the desktop app's volclamp.rs tests). */
public class VolClampTest {
    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) System.exit(1);
    }

    public static void main(String[] args) {
        check(java.util.Arrays.equals(VolClamp.ASK, new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 0x0F, (byte) 0xF7}), "ask");
        check(VolClamp.set(33)[5] == 33 && VolClamp.set(0)[5] == 0 && VolClamp.set(100)[5] == 0 && VolClamp.set(5)[5] == 0, "set");
        check(VolClamp.answer(VolClamp.set(45)) == 45 && VolClamp.answer(VolClamp.set(0)) == VolClamp.OFF, "answers");
        check(VolClamp.answer(VolClamp.ASK) == VolClamp.UNKNOWN && VolClamp.answer(new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 0x0F, 5, (byte) 0xF7}) == VolClamp.UNKNOWN
                && VolClamp.answer(new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 0x0B, 5, (byte) 0xF7}) == VolClamp.UNKNOWN, "not answers");
        int[] c = VolClamp.choices();
        check(c.length == 18 && c[0] == 10 && c[17] == 95, "the menu: 10..95 in fives");
        check(VolClamp.name(0).equals("OFF") && VolClamp.name(33).equals("33%"), "names");
    }
}
