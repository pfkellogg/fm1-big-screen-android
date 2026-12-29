package com.pfkellogg.fm1mirror;

import java.util.Arrays;

/**
 * One keyboard's MIDI, taken apart: the clock and transport (F8 clock, FA start, FB continue, FC stop), which only the
 * FM-1 gets, and everything else but SysEx (that's how the FM-1 is updated) and other system messages. Real-time bytes
 * may come alone, several in one piece, or in the middle of any other message. One per keyboard port: a SysEx may go
 * over several pieces.
 */
final class MidiSplit {
    private static final byte[] NONE = new byte[0];
    private boolean system;   // inside a SysEx or another system message: its data bytes are nobody's
    byte[] clock = NONE;      // what the last feed() held of each
    byte[] rest = NONE;

    void feed(byte[] data, int offset, int count) {
        byte[] c = new byte[count], r = new byte[count];
        int nc = 0, nr = 0;
        for (int i = offset; i < offset + count; i++) {
            int b = data[i] & 0xff;
            if (b >= 0xf8) {
                if (b == 0xf8 || b == 0xfa || b == 0xfb || b == 0xfc) c[nc++] = data[i];
            } else if (b >= 0x80) {
                system = b >= 0xf0;
                if (!system) r[nr++] = data[i];
            } else if (!system) {
                r[nr++] = data[i];
            }
        }
        clock = nc == 0 ? NONE : Arrays.copyOf(c, nc);
        rest = nr == 0 ? NONE : Arrays.copyOf(r, nr);
    }
}
