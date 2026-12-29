package com.pfkellogg.fm1mirror;

import java.util.Arrays;

public class MidiSplitTest {
    static int n;

    static byte[] b(int... v) {
        byte[] r = new byte[v.length];
        for (int i = 0; i < v.length; i++) r[i] = (byte) v[i];
        return r;
    }

    static void is(MidiSplit s, byte[] in, byte[] clock, byte[] rest) {
        byte[] padded = new byte[in.length + 4];   // (Android hands over a piece of a bigger buffer)
        Arrays.fill(padded, (byte) 0xf8);
        System.arraycopy(in, 0, padded, 2, in.length);
        s.feed(padded, 2, in.length);
        if (!Arrays.equals(s.clock, clock) || !Arrays.equals(s.rest, rest))
            throw new AssertionError("test " + n + ": clock " + Arrays.toString(s.clock) + " rest " + Arrays.toString(s.rest));
        n++;
    }

    public static void main(String[] a) {
        MidiSplit s = new MidiSplit();
        is(s, b(0xf8), b(0xf8), b());
        is(s, b(0xfa), b(0xfa), b());
        is(s, b(0xfb, 0xf8, 0xfc), b(0xfb, 0xf8, 0xfc), b());
        is(s, b(0x90, 60, 100), b(), b(0x90, 60, 100));
        is(s, b(0xf8, 0x90, 60, 100), b(0xf8), b(0x90, 60, 100));      // the note after a clock was lost before
        is(s, b(0x90, 0xf8, 60, 100), b(0xf8), b(0x90, 60, 100));      // in the middle of a note
        is(s, b(62, 100), b(), b(62, 100));                            // running status goes on
        is(s, b(0xfe), b(), b());                                      // active sensing: stays here, as before
        is(s, b(0xf0, 0x7d, 0xf8, 1), b(0xf8), b());                   // a SysEx over two pieces, clock inside
        is(s, b(2, 3, 0xf7), b(), b());
        is(s, b(0xf2, 1, 2), b(), b());                                // song position: not passed, nor its data
        is(s, b(0xb0, 64, 127), b(), b(0xb0, 64, 127));
        System.out.println("clock and notes taken apart: " + n + " checks OK");
    }
}
