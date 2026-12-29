package com.pfkellogg.fm1mirror;

import android.util.Log;

import java.io.IOException;

/**
 * Debug builds only, off in the manifest: a pretend keyboard that sends a MIDI clock while it plays. Again and again:
 * START, 480 pulses at 120 BPM (10 s) with a note a beat, STOP, 3 s of nothing. Simulator counts what comes through
 * (adb logcat -s ClockTest).
 */
public class FakeClock extends FakeKeyboard {
    private long at;

    @Override
    void step(int i) throws IOException {
        int k = i % 482;
        if (k == 0) {
            at = System.nanoTime() + 3_000_000_000L;
            sleep();
            send(0, 0xfa);
            return;
        }
        if (k == 481) {
            send(0, 0xfc);
            Log.i("ClockTest", "sent: 1 start, 480 clock, 20 notes on, 1 stop");
            return;
        }
        at += 20_833_333L;   // (24 a beat at 120 BPM)
        sleep();
        int p = (k - 1) % 48;
        if (p == 0) send(0, 0xf8, 0x90, 60, 100);        // a clock and a note in one piece
        else if (p == 12) send(0, 0x80, 0xf8, 60, 0);    // a clock in the middle of a note off
        else if (p == 24) {
            send(0, 0xf8);
            send(0, 0x90, 64, 100);
        } else if (p == 36) {
            send(0, 0xf8);
            send(0, 0x80, 64, 0);
        } else send(0, 0xf8);
    }

    private void sleep() {
        long ms = (at - System.nanoTime()) / 1_000_000L;
        try {
            if (ms > 0) Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    long pause() {
        return 0;
    }
}
