package com.pfkellogg.fm1mirror;

public class MuteTest {
    static void eq(Object a, Object b, String w) { if (!a.equals(b)) throw new AssertionError(w + ": " + a + " != " + b); }
    public static void main(String[] x) {
        eq(Mute.way(false, false, false, true), Mute.MASTER, "our builds");
        eq(Mute.way(true, false, false, true), Mute.NONE, "fm1-base without a mute");
        eq(Mute.way(true, true, false, true), Mute.OWN, "fm1-base with one");
        eq(Mute.way(false, false, true, true), Mute.SHRUB, "SHRUB");
        eq(Mute.way(false, false, false, false), Mute.NONE, "nothing known");
        eq(Mute.realMaster(new byte[] {(byte) 0xF0, 0x7D, 'B', 'S', 0x0A, 5, 6, (byte) 0xF7}), 5 + 6 * 128, "the knob's place");
        eq(Mute.realMaster(new byte[] {(byte) 0xF0, 0x7D, 'F', 'S', 6, 5, 6, (byte) 0xF7}), -1, "another message");
        Mute m = new Mute();
        m.real(800);
        m.mute(); m.real(810); m.real(790);
        eq(m.on(), true, "the knob's wobble doesn't unmute");
        eq(m.unmute(), 800, "back where it was");
        eq(m.unmute(), -1, "nothing to do twice");
        m.mute(); m.real(700);
        eq(m.on(), false, "the real knob turned: heard");
        m.mute(); eq(m.unmute(), 700, "and that's the new place");
        m.mute(); m.turned(300);
        eq(m.on(), false, "turned in the app: heard");
        m.mute(); m.turned(0);
        eq(m.on(), true, "still at 0");
        eq(m.unmute(), 300, "300 again");
        Mute n = new Mute(); // an older build that never says where its knob is
        n.mute(); n.real(600);
        eq(n.on(), true, "its first word isn't a turn");
        eq(n.unmute(), 512, "half way");
        System.out.println("MuteTest OK");
    }
}
