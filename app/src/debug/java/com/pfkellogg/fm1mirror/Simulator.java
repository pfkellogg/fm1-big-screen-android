package com.pfkellogg.fm1mirror;

import android.media.midi.MidiDeviceService;
import android.media.midi.MidiReceiver;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Debug builds only: a pretend FM-1 running Big Screen (like tools/simulate_fm1.py on a computer).
 * Answers "what are you" (17) as FM-1_8000014 and, while it hears hellos, sends a test screen:
 * colour bars, a yellow frame and a moving bar, as rows of at most 70 bytes like the firmware's.
 * With a file named "plain-open" in the app's files folder it sends no screen, like Open firmware
 * without Big Screen (adb shell run-as com.pfkellogg.fm1mirror touch files/plain-open).
 */
public class Simulator extends MidiDeviceService {
    private volatile long heard;
    private Thread painter;
    private final FakeSlots slots = new FakeSlots();

    @Override
    public MidiReceiver[] onGetInputPortReceivers() {
        Codec.Sysex sysex = new Codec.Sysex(this::message);
        return new MidiReceiver[] {new MidiReceiver() {
            @Override
            public void onSend(byte[] data, int offset, int count, long timestamp) {
                sysex.feed(data, offset, count);
                count(data, offset, count);
            }
        }};
    }

    private int starts, clocks, notesOn, notesOff;
    private long lastClock, longest, shortest;

    /** What a keyboard's clock and notes come to (FakeClock sends them): told at each STOP. */
    private void count(byte[] d, int offset, int count) {
        long now = System.nanoTime();
        for (int i = offset; i < offset + count; i++) {
            int b = d[i] & 0xff;
            if (b == 0xb0 && i + 2 < offset + count) android.util.Log.i("ShrubTest", "CC " + d[i + 1] + " = " + d[i + 2]);
            if (b == 0xfa) {
                starts = 1;
                clocks = notesOn = notesOff = 0;
                lastClock = longest = 0;
                shortest = Long.MAX_VALUE;
            } else if (b == 0xf8) {
                clocks++;
                if (lastClock != 0) {
                    longest = Math.max(longest, now - lastClock);
                    shortest = Math.min(shortest, now - lastClock);
                }
                lastClock = now;
            } else if ((b & 0xf0) == 0x90) {
                notesOn++;
                if (starts == 0) android.util.Log.i("ClockTest", "FM-1 got a note, no START yet: " + notesOn + " notes on, " + clocks + " clock");
            } else if ((b & 0xf0) == 0x80) notesOff++;
            else if (b == 0xfc)
                android.util.Log.i("ClockTest", "FM-1 got: " + starts + " start, " + clocks + " clock, " + notesOn + " notes on, " + notesOff
                        + " notes off, 1 stop; pulses " + shortest / 1000 / 1000.0 + " to " + longest / 1000 / 1000.0 + " ms apart");
        }
    }

    /** A file named shrub (a 240 x 240 picture, 16-bit little-endian): that picture instead, a lap in about 5 seconds, as
     *  SHRUB sends its own; the knob turns that come are told (adb logcat -s ShrubTest). */
    private volatile byte[] shrub;
    private byte[] shrub() {
        java.io.File f = new java.io.File(getFilesDir(), "shrub");
        try {
            return shrub = f.exists() ? java.nio.file.Files.readAllBytes(f.toPath()) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private synchronized void message(byte[] m) {
        if (m.length == 8 && m[1] == 0x7d && m[2] == 'F' && m[3] == 'S' && m[4] == 4)
            android.util.Log.i("ShrubTest", "turn " + m[5] + " by " + (m[6] >= 64 ? m[6] - 128 : m[6]));
        if (m.length == 8 && m[1] == 0x7d && m[2] == 'F' && m[3] == 'S' && m[4] == 6) {   // MASTER from the app (Mute FM-1)
            android.util.Log.i("MuteTest", "FM-1 got MASTER " + (m[5] | m[6] << 7));
            return;
        }
        if (m.length == 6 && m[1] == 0x7d && m[2] == 'F' && m[3] == 'S') {
            heard = System.currentTimeMillis();
            if (painter == null && !new java.io.File(getFilesDir(), "plain-open").exists()) {
                painter = new Thread(this::paint, "simulator");
                painter.start();
            }
            return;
        }
        if (m.length > 5 && m[1] == 0x7d && m[2] == 'F' && m[3] == 'L') {
            byte[] b = slots.answer(m);
            if (b != null) send(b);
            return;
        }
        Codec.Reply r = Codec.parse(m);
        if (r != null && r.command == 17) {
            byte[] id = new byte[27];
            byte[] name = "FM-1_8000014".getBytes();
            System.arraycopy(name, 0, id, 0, name.length);
            send(Codec.frame(17, id));
        }
    }

    private void send(byte[] m) {
        try {
            getOutputPortReceivers()[0].send(m, 0, m.length);
        } catch (IOException ignored) {
        }
    }

    private int pixel(int x, int y, int frame) {
        byte[] p = shrub;
        if (p != null) return (p[2 * (y * 240 + x)] & 255) | (p[2 * (y * 240 + x) + 1] & 255) << 8;
        if (x < 4 || y < 4 || x >= 236 || y >= 236) return 0xffe0; // yellow frame
        if (y > 200 && y < 216 && x > 20 && x < 20 + (frame * 7) % 200) return 0x07e0; // moving green bar
        if (y < 60) return new int[] {0xf800, 0x07e0, 0x001f, 0xffff}[x / 60]; // colour bars
        if (y >= 100 && y < 140 && (x / 20 + y / 20) % 2 == 0) return 0xffff; // checks
        return 0;
    }

    private void paint() {
        int frame = 0;
        while (System.currentTimeMillis() - heard < (shrub != null ? 8000 : 3000)) {
            shrub();
            for (int y = 0; y < 240; y++) {
                if (shrub != null) android.os.SystemClock.sleep(19);
                ByteArrayOutputStream m = new ByteArrayOutputStream();
                int x = 0;
                while (x < 240) {
                    int start = x;
                    m.reset();
                    m.write(0xf0); m.write(0x7d); m.write('F'); m.write('S'); m.write(1);
                    m.write(y & 127); m.write(y >> 7); m.write(start & 127); m.write(start >> 7);
                    while (x < 240 && m.size() + 5 <= 70) {
                        int c = pixel(x, y, frame), run = 1;
                        while (x + run < 240 && run < 127 && pixel(x + run, y, frame) == c) run++;
                        m.write(run); m.write(c & 127); m.write((c >> 7) & 127); m.write(c >> 14);
                        x += run;
                    }
                    m.write(0xf7);
                    send(m.toByteArray());
                }
            }
            frame++;
            if (!new java.io.File(getFilesDir(), "older").exists())   // (a file named older: the older Big Screen, no Key Lights)
                send(new byte[] {(byte) 0xf0, 0x7d, 'F', 'S', 5, 0, 0, 0, 0, 0, 0, (byte) 0xf7});   // Key Lights: one of our builds
            if (shrub != null) continue;
            int pot = 700;                                 // its real MASTER knob; "turned" by a file named knob
            if (new java.io.File(getFilesDir(), "knob").exists()) pot = 400;
            send(new byte[] {(byte) 0xf0, 0x7d, 'B', 'S', 0x0a, (byte) (pot & 127), (byte) (pot >> 7), (byte) 0xf7});
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                break;
            }
        }
        synchronized (this) {
            painter = null;
        }
    }
}
