package com.pfkellogg.fm1mirror;

/** What a keyboard's controls say (as the desktop app's controls.rs tests). */
public class ControlsTest {
    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) System.exit(1);
    }

    static byte[] b(int... v) {
        byte[] o = new byte[v.length];
        for (int i = 0; i < v.length; i++) o[i] = (byte) v[i];
        return o;
    }

    static boolean feed(Controls.Stream s, int... v) {
        return s.feed(b(v), 0, v.length);
    }

    static boolean says(Controls k, String h, String v) {
        return k.head().equals(h) && k.value().equals(v);
    }

    public static void main(String[] args) {
        I18n.set("en");
        Controls k = new Controls("Minilab3 (USB)");
        Controls.Stream s = k.new Stream(false);
        check(k.layout == Controls.MINILAB && "Arturia".equals(k.program()), "a MiniLab, Arturia from the start");
        check(feed(s, 0xb0, 74, 100) && says(k, "Knob 1", "100"), "knob 1");
        check(feed(s, 0xb0, 74, 100, 71, 5) && says(k, "Knob 2", "5"), "running status");
        check(!feed(s, 0xf0, 0, 0x20, 0x6b, 0x7f, 0x42) && feed(s, 2, 0, 0x40, 0x62, 2, 0xf7) && says(k, "Program", "DAW"), "DAW, its SysEx in two pieces");
        check(feed(s, 0xb0, 31, 5) && says(k, "Slider 4", "5") && "DAW".equals(k.program()), "slider 4");
        check(feed(s, 0x99, 45, 90) && says(k, "Pad 2 B", "90"), "a pad");
        check(feed(s, 0x90, 60, 80) && says(k, "C4", "80"), "a key");
        Controls q = new Controls("Keystation 49 MK3 (USB)");
        Controls.Stream t = q.new Stream(true), u = q.new Stream(false);
        check(q.name.equals("Keystation 49 MK3") && q.program() == null, "a Keystation");
        check(feed(u, 0xbd, 7, 127) && q.value(7) == 1f && says(q, "Volume", "127") && q.value(1) < 0, "its volume");
        check(feed(t, 0x90, 94, 127) && "Play".equals(q.button()), "Play");
        byte[] m = q.bendTo(0.5f);
        check(m[1] == 0 && m[2] == 64 && q.bend() == 0.5f && q.bendTo(1f)[2] == 127, "the pitch wheel, back in the middle");
        check(q.set(7, 1f) == null && q.set(7, 0f)[2] == 0, "only a change is sent");
        check(Controls.isTransport("Keystation 49 MK3 (USB)", 1) && !Controls.isTransport("Keystation 49 MK3 (USB)", 0) && !Controls.isTransport("Minilab3 (USB)", 1), "the transport port");
    }
}
