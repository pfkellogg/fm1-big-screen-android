package com.pfkellogg.fm1mirror;

import android.media.midi.MidiDeviceService;
import android.media.midi.MidiDeviceStatus;
import android.media.midi.MidiReceiver;

import java.io.IOException;

/** Debug builds only, off in the manifest: a pretend MiniLab 3 turning its knobs and sliders (for ControlsView). */
public class FakeKeyboard extends MidiDeviceService {
    private Thread player;

    @Override
    public MidiReceiver[] onGetInputPortReceivers() {
        return new MidiReceiver[0];
    }

    /** One step of the pretend playing. */
    void step(int i) throws IOException {
        int[] cc = {71, 76, 77, 93, 18, 19, 16, 82, 83, 85, 17, 74};
        send(0, 0xb0, cc[i % cc.length], i % cc.length == 11 ? 100 : 20 + i % cc.length * 9);
    }

    /** Milliseconds between steps. */
    long pause() {
        return 150;
    }

    final void send(int port, int... m) throws IOException {
        byte[] b = new byte[m.length];
        for (int k = 0; k < m.length; k++) b[k] = (byte) m[k];
        getOutputPortReceivers()[port].send(b, 0, b.length);
    }

    @Override
    public synchronized void onDeviceStatusChanged(MidiDeviceStatus s) {
        boolean open = s.getOutputPortOpenCount(0) > 0;
        if (open && player == null) {
            player = new Thread(() -> {
                try {
                    for (int i = 0; ; i++) {
                        step(i);
                        Thread.sleep(pause());
                    }
                } catch (IOException | InterruptedException ignored) {
                }
            }, "fake keyboard");
            player.start();
        } else if (!open && player != null) {
            player.interrupt();
            player = null;
        }
    }
}
