package com.pfkellogg.fm1mirror;

import java.io.ByteArrayOutputStream;
import java.util.zip.CRC32;

/** Debug builds only: the pretend FM-1's four slots, answering the Slot Editor as SLOOP does (list, read, begin, write, end, erase). */
final class FakeSlots {
    private final byte[][] slot = new byte[4][0];
    private byte[] coming = new byte[0];

    /** The answer to one message (F0 7D 46 4C ...), or null. */
    synchronized byte[] answer(byte[] m) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0xF0); o.write(0x7D); o.write('F'); o.write('L');
        int c = m[4], s = m.length > 6 ? m[5] : 0;
        o.write(c);
        switch (c) {
            case 15:
                o.write(4); o.write(80);
                for (byte[] b : slot) {
                    o.write(b.length == 0 ? 0 : b[6]);
                    for (int i = 8; b.length > 0 && i < 16 && b[i] != 0; i++) o.write(b[i] & 127);
                    o.write(0); o.write(b.length / 1024);
                }
                break;
            case 34:
                o.write(0); o.write(4);
                for (int i = 0; i < 4; i++) {
                    CRC32 k = new CRC32();
                    k.update(slot[i]);
                    o.write(32 + i); five(o, slot[i].length); five(o, k.getValue());
                }
                break;
            case 35: {
                byte[] b = slot[s - 32];
                int off = 0, n = m[11] | m[12] << 7;
                for (int i = 0; i < 5; i++) off |= m[6 + i] << 7 * i;
                o.write(s); o.write(0); five(o, off); o.write(n & 127); o.write(n >> 7);
                pack(o, b, off, n);
                break;
            }
            case 11: slot[s] = new byte[0]; coming = new byte[512]; java.util.Arrays.fill(coming, (byte) 0xFF); o.write(s); o.write(0); break;
            case 12: {
                int off = m[6] | m[7] << 7 | m[8] << 14;
                byte[] d = unpack(m, 9), all = java.util.Arrays.copyOf(coming, Math.max(coming.length, off + d.length));
                System.arraycopy(d, 0, all, off, d.length);
                coming = all;
                o.write(s); o.write(m[6]); o.write(m[7]); o.write(m[8]); o.write(0);
                break;
            }
            case 13: { byte[] h = unpack(m, 6); System.arraycopy(h, 0, coming, 0, h.length); slot[s] = coming; o.write(s); o.write(0); break; }
            case 14: slot[s] = new byte[0]; o.write(s); o.write(0); break;
            default: return null;
        }
        o.write(0xF7);
        return o.toByteArray();
    }

    private static void five(ByteArrayOutputStream o, long v) { for (int i = 0; i < 5; i++) o.write((int) (v >> 7 * i & 127)); }

    private static void pack(ByteArrayOutputStream o, byte[] b, int off, int n) {
        for (int i = 0; i < n; i += 7) {
            int top = 0, k = Math.min(7, n - i);
            for (int j = 0; j < k; j++) top |= (b[off + i + j] >> 7 & 1) << j;
            o.write(top);
            for (int j = 0; j < k; j++) o.write(b[off + i + j] & 127);
        }
    }

    private static byte[] unpack(byte[] m, int at) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = at; i < m.length - 1; i += 8)
            for (int j = 1; j < 8 && i + j < m.length - 1; j++) o.write(m[i + j] | (m[i] >> j - 1 & 1) << 7);
        return o.toByteArray();
    }
}
