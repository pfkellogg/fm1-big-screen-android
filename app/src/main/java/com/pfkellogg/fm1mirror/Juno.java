package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

/**
 * Juno Chorus: the FM-1's sound through the stereo chorus of the Roland Juno-60 (1982), with its three buttons:
 * I, II and I+II (the desktop app's juno.rs, the same numbers). One bucket-brigade delay swept by a triangle:
 * I slowly (0.513 Hz), II faster (0.863 Hz), both between 1.66 and 5.35 ms; I+II a fast, shallow shimmer
 * (9.75 Hz, 3.3 to 3.7 ms). Left = the dry sound plus the swept copy, right = the dry sound minus it. The copy is
 * darkened as the chip's filters do. Any firmware: the FM-1's USB sound comes in (Scope), the chorus plays here.
 */
final class Juno {
    private static final int RATE = 48000;
    private static final float DARK_HZ = 8000f;
    /** 0 off, 1 I, 2 II, 3 I+II (kept in the settings as "juno"). */
    static volatile int mode = 1;
    /** How much of the chorus is heard, 0..1 (the Amount slider; kept as "junoMix"). */
    static volatile float mix = 1f;
    private static Juno running;

    static String modeName(int m) {
        return m == 2 ? "II" : m == 3 ? "I+II" : "I";
    }

    /** (rate Hz, shortest ms, longest ms) for each button. */
    static float[] shape(int m) {
        if (m == 2) return new float[]{0.863f, 1.66f, 5.35f};
        if (m == 3) return new float[]{9.75f, 3.3f, 3.7f};
        return new float[]{0.513f, 1.66f, 5.35f};
    }

    /** The chorus, sample by sample (at RATE). */
    static final class Chorus {
        private final float[] line = new float[(int) (8f * RATE / 1000f) + 4];
        private int at;
        private float phase, lp1, lp2, lo, hi;
        private final float k = (float) (1 - Math.exp(-2 * Math.PI * DARK_HZ / RATE));

        Chorus() {
            float[] s = shape(mode);
            lo = s[1];
            hi = s[2];
        }

        /** One sample in, the swept copy out, with button m. */
        float wet(float x, int m) {
            int n = line.length;
            line[at] = x;
            float[] s = shape(m);
            float g = 1f / (0.05f * RATE);   // a button press glides (~50 ms) instead of clicking
            lo += (s[1] - lo) * g;
            hi += (s[2] - hi) * g;
            phase = (phase + s[0] / RATE) % 1f;
            float tri = phase < 0.5f ? phase * 2f : 2f - phase * 2f;
            float back = (lo + (hi - lo) * tri) * RATE / 1000f;
            float pos = at + n - back;
            int i = (int) Math.floor(pos);
            float f = pos - i;
            float y = line[i % n] + (line[(i + 1) % n] - line[i % n]) * f;
            at = (at + 1) % n;
            y = (float) Math.tanh(y * 1.2f) / 1.2f;
            lp1 += (y - lp1) * k;
            lp2 += (lp1 - lp2) * k;
            return lp2;
        }
    }

    private final Scope scope;
    private final AudioTrack track;
    private final Chorus chorus = new Chorus();
    private short[] out = new short[2048];

    private Juno(Scope scope, AudioTrack track) {
        this.scope = scope;
        this.track = track;
    }

    /** The FM-1 listener the chorus uses, for the spyglass to share while it's on (only one recorder at a time). */
    static synchronized Scope scope() {
        return running == null ? null : running.scope;
    }

    static synchronized boolean isOn() {
        return running != null;
    }

    /** Starts the chorus; null (with why) when the FM-1 sends no sound here or it isn't allowed. */
    static synchronized String start(Context ctx) {
        if (running != null) return null;
        if (!Scope.allowed(ctx)) return "Juno Chorus needs the microphone permission (it hears the FM-1's USB sound)";
        if (Scope.findDevice(ctx) == null) return "This FM-1 sends no sound over USB";
        int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t;
        try {
            t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(Math.max(min, 4096 * 4)).setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
            t.play();
        } catch (RuntimeException e) {
            Log.w("FM1Mirror", "Juno output", e);
            return "Can't open this device's sound";
        }
        Scope s = Scope.shared(ctx);
        if (s == null) {
            t.release();
            return "This FM-1 sends no sound over USB";
        }
        Juno j = new Juno(s, t);
        s.tap = j::take;
        running = j;
        return null;
    }

    static synchronized void stop() {
        if (running == null) return;
        running.scope.tap = null;
        running.scope.close();   // the spyglass opens its own again when it wants one
        try {
            running.track.stop();
        } catch (RuntimeException ignored) {
        }
        running.track.release();
        running = null;
    }

    /** The FM-1's sound as Scope reads it (its thread): through the chorus, out without waiting (dropped if full). */
    private void take(short[] buf, int n) {
        if (out.length < n * 2) out = new short[n * 2];
        int m = mode == 0 ? 1 : mode;
        for (int i = 0; i < n; i++) {
            float x = buf[i] / 32768f;
            float w = chorus.wet(x, m) * mix;
            out[2 * i] = clip(0.7f * (x + w));
            out[2 * i + 1] = clip(0.7f * (x - w));
        }
        try {
            track.write(out, 0, n * 2, AudioTrack.WRITE_NON_BLOCKING);
        } catch (RuntimeException ignored) {
        }
    }

    private static short clip(float v) {
        return (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767f)));
    }
}
