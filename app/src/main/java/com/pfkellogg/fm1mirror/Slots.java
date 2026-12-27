package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * The Slot Editor's engine on Android: SLOOP's four sample slots read, changed, heard and saved. The work is the
 * desktop app's own code (slots-jni, libslots.so). One thread does all of it; the page (SlotsPage) sends presses with
 * act() and gets the state back on the main thread. What a slot was at first is kept in this app's folder, so Undo
 * always works.
 *
 * Its messages go out through the FM-1's open port, whatever that is: USB now; over Wi-Fi once it's been tested there.
 */
final class Slots {
    interface Seen { void state(JSONObject s, float[] shape); void names(String[] names, int[] recordings); }

    static final boolean NATIVE;
    static {
        boolean ok;
        try {
            System.loadLibrary("slots");
            ok = true;
        } catch (Throwable t) {
            Log.w("FM1Mirror", "slots: no native editor on this device", t);
            ok = false;
        }
        NATIVE = ok;
    }
    private static native void nStart(String dir, int rate);
    private static native String nFixed();
    private static native void nHeard(byte[] m);
    private static native byte[] nTick();
    private static native void nAct(String what, int a, int b);
    private static native void nTake(int key, float[] x, float rate);
    private static native void nBring(String name, boolean kit, int keys);
    private static native String nState();
    private static native float[] nShape();
    private static native float nAt();
    private static native boolean nPull(float[] out, int n);
    private static native void nInput(int rate);
    private static native void nPush(float[] x, int n);

    /** The eight birds, a key each from middle C (the desktop's EIGHT): Loon, Kokako, Cuckoo, Bellbird, Wood Thrush,
     *  Musician Wren, Nightingale, Cardinal. */
    private static final int[] EIGHT = {14, 3, 26, 7, 4, 1, 5, 22};

    private final Context ctx;
    private final Supplier<Fm1Port> port;
    private final Seen seen;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LinkedBlockingQueue<Runnable> todo = new LinkedBlockingQueue<>();
    /** Turns of the same knob waiting: only the newest is done (a slider sends many). */
    private final Map<String, int[]> turns = new LinkedHashMap<>();
    private final Thread worker;
    private volatile boolean running = true;
    private volatile Thread player;
    private volatile Scope mic;
    /** A slot is being written: the page stays, the cable too. */
    volatile boolean writing;
    /** A sound is being read or played to put in the slot (it takes a few seconds). */
    volatile boolean bringing;
    private volatile long namesAt;

    static JSONObject fixed() throws JSONException {
        return new JSONObject(nFixed());
    }

    Slots(Context c, Supplier<Fm1Port> port, Seen seen) {
        ctx = c.getApplicationContext();
        this.port = port;
        this.seen = seen;
        nStart(new File(ctx.getFilesDir(), "slots").getPath(), Mellotron.outRate(ctx));
        worker = new Thread(this::work, "FM-1 slots");
        worker.start();
    }

    void close() {
        running = false;
        worker.interrupt();
        stopMic();
    }

    // ---- what the page asks for

    void act(String what, int a, int b) {
        todo.add(() -> nAct(what, a, b));
    }

    /** A slider's turn: what waits for the same one is forgotten. */
    void turn(String what, int a, int b) {
        synchronized (turns) {
            turns.put(what + "/" + a, new int[] {a, b});
        }
        todo.add(() -> { });                                     // (wakes the worker)
    }

    void askNames() {
        namesAt = 0;
        todo.add(() -> { });
    }

    /** Every SysEx from the FM-1 (MainActivity.onMessage); true when it was the editor's. */
    boolean heard(byte[] m) {
        if (m.length < 7 || (m[0] & 255) != 0xF0 || m[1] != 0x7D || m[2] != 'F' || m[3] != 'L') return false;
        nHeard(m);
        if (m[4] == 15) names(m);
        return m[4] == 15 || (m[4] >= 11 && m[4] <= 14) || m[4] == 34 || m[4] == 35;
    }

    /** The four slots' names (SLOOP's USER_LIST: how many, a slot's KB, then recordings, name, KB of each). */
    private void names(byte[] m) {
        int n = m[5], i = 7, end = m.length - 1;
        String[] names = new String[n];
        int[] recs = new int[n];
        for (int s = 0; s < n; s++) {
            if (i >= end) return;
            recs[s] = m[i++];
            int z = i;
            while (z < end && m[z] != 0) z++;
            if (z + 1 >= end + 1) return;
            names[s] = new String(m, i, z - i, java.nio.charset.StandardCharsets.UTF_8);
            i = z + 2;                                           // (the 0, the KB)
        }
        namesAt = Long.MAX_VALUE;
        main.post(() -> seen.names(names, recs));
    }

    // ---- the thread

    private void work() {
        String last = "";
        long shapeKey = 0;
        while (running) {
            try {
                Runnable r = todo.poll(writing || busy(last) ? 2 : 40, TimeUnit.MILLISECONDS);
                boolean did = r != null;
                while (r != null) {
                    r.run();
                    r = todo.poll();
                }
                synchronized (turns) {
                    for (Iterator<Map.Entry<String, int[]>> it = turns.entrySet().iterator(); it.hasNext(); ) {
                        Map.Entry<String, int[]> e = it.next();
                        it.remove();
                        nAct(e.getKey().substring(0, e.getKey().indexOf('/')), e.getValue()[0], e.getValue()[1]);
                    }
                }
                Fm1Port p = port.get();
                long now = System.currentTimeMillis();
                if (p != null && usable(p) && !busy(last) && now - namesAt > 1500) {
                    namesAt = now;
                    p.send(new byte[] {(byte) 0xF0, 0x7D, 'F', 'L', 15, (byte) 0xF7});
                }
                if (p == null || !usable(p)) nAct("gone", 0, 0);   // (only a transfer minds)
                byte[] m = nTick();
                if (m != null && p != null) p.send(m);
                String s = nState();
                if (!s.equals(last)) {
                    JSONObject o = new JSONObject(s);
                    boolean was = writing;
                    writing = !o.isNull("job") && o.optBoolean("writing");
                    if (was && !writing) namesAt = 0;            // (the slot's name may be another now)
                    if (o.optBoolean("playing")) sound();
                    if (o.isNull("rec")) stopMic();
                    float[] shape = o.isNull("job") ? nShape() : null;
                    last = s;
                    main.post(() -> seen.state(o, shape));
                }
            } catch (InterruptedException e) {
                break;
            } catch (IOException e) {
                nAct("gone", 0, 0);
            } catch (JSONException | RuntimeException e) {
                Log.w("FM1Mirror", "slots", e);
            }
        }
        nAct("stop", 0, 0);
    }

    private static boolean busy(String state) {
        return state.contains("\"job\":") && !state.contains("\"job\":null");
    }

    /** The cable or the FM-1's own Wi-Fi (over Bluetooth it would take minutes). */
    static boolean usable(Fm1Port p) {
        return p != null && (p.info == null || !Ble.isBluetooth(p.info));
    }

    // ---- hearing it, out of this device

    private synchronized void sound() {
        Thread t = player;
        if (t != null && t.isAlive()) return;
        player = new Thread(() -> {
            int rate = Mellotron.outRate(ctx), n = 512;
            int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
            AudioTrack a = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(Math.max(min * 2, n * 8)).setTransferMode(AudioTrack.MODE_STREAM).build();
            try {
                AudioDeviceInfo own = Mellotron.ownOutput(ctx);
                if (own != null) a.setPreferredDevice(own);       // (never the FM-1 itself)
                a.play();
                float[] b = new float[n];
                for (int quiet = 0; running && quiet < rate / n / 2; ) {   // (half a second after the last sound: done)
                    quiet = nPull(b, n) ? 0 : quiet + 1;
                    if (a.write(b, 0, n, AudioTrack.WRITE_BLOCKING) < 0) break;
                }
            } catch (RuntimeException e) {
                Log.w("FM1Mirror", "slots: sound", e);
            } finally {
                a.release();
            }
            synchronized (this) {
                player = null;
            }
        }, "FM-1 slot sound");
        player.setPriority(Thread.MAX_PRIORITY);
        player.start();
    }

    /** Where it plays, 0..1; under 0: it doesn't (or the editor is busy). */
    static float at() {
        return nAt();
    }

    // ---- another sound for the slot

    private void bring(String name, boolean kit, java.util.concurrent.Callable<Integer> takes) {
        bringing = true;
        Thread t = new Thread(() -> {
            try {
                int keys = takes.call();
                todo.add(() -> { nBring(name, kit, keys); bringing = false; });
            } catch (Exception e) {
                Log.w("FM1Mirror", "slots: " + name, e);
                todo.add(() -> { nBring(name, kit, 1); bringing = false; });   // (nothing came: it says so)
            }
        }, "FM-1 slot sound to put in");
        t.start();
    }

    private void take(int key, float[] x, float rate) {
        todo.add(() -> nTake(key, x, rate));
    }

    /** One of Big Screen's own sounds. */
    void bringSound(String id) {
        bring(Mellotron.nameOf(id).replaceFirst("^Mellotron ", ""), false, () -> Mellotron.takes(ctx, id, (k, x) -> take(k, x, 44100)));
    }

    /** One of Rich's 128 instruments: sixteen keys, three seconds each. */
    void bringRich(int program) {
        bring(Gm.name(program), false, () -> {
            Rich r = Rich.open(ctx, 44100);
            if (r == null) throw new IOException("no Rich sounds");
            try {
                r.midi(0xC0, program, 0);
                float[] b = new float[512];
                for (int i = 0; i < 16; i++) {
                    int key = 36 + i * 3;
                    float[] x = new float[44100 * 3];
                    r.midi(0x90, key, 100);
                    for (int at = 0; at < x.length; at += 512) {
                        r.render(b, 512);
                        System.arraycopy(b, 0, x, at, Math.min(512, x.length - at));
                    }
                    take(key, x, 44100);
                    r.midi(0x80, key, 0);
                    r.allOff();
                    for (int at = 0; at < 88200; at += 512) r.render(b, 512);   // (let it ring out)
                }
            } finally {
                r.close();
            }
            return 128;
        });
    }

    private float[] bird(int n, int[] rate) throws IOException {
        for (String e : new String[] {"ogg", "wav"}) {
            File f = new File(Birds.dir(ctx), String.format(java.util.Locale.US, "%02d.%s", n, e));
            if (f.isFile()) return Birds.decodeRaw(ctx, Uri.fromFile(f), rate, 60);
        }
        throw new IOException("no bird " + n);
    }

    void bringBird(int n) {
        String[] name = Birds.name(ctx, n - 1);
        bring(name == null ? "Bird " + n : name[0], false, () -> {
            int[] r = new int[1];
            take(60, bird(n, r), r[0]);
            return 1;
        });
    }

    void bringBirds() {
        bring("BIRDS", true, () -> {
            for (int i = 0; i < EIGHT.length; i++) {
                int[] r = new int[1];
                float[] x = bird(EIGHT[i], r);
                take(60 + i, x, r[0]);
            }
            return 8;
        });
    }

    void bringFile(Uri uri, String name) {
        bring(name, false, () -> {
            int[] r = new int[1];
            float[] x = Birds.decodeRaw(ctx, uri, r, 60);
            take(60, x, r[0]);
            return 1;
        });
    }

    // ---- the FM-1 recorded: all its tracks together

    /** False: this FM-1's sound can't be heard here (no cable, or not allowed). */
    boolean record() {
        Scope s = Scope.shared(ctx);
        if (s == null) return false;
        nInput(Scope.RATE);
        Scope.Tap before = s.tap;                               // (Juno Chorus hears through it too)
        s.tap = (buf, n) -> {
            if (before != null) before.take(buf, n);
            float[] x = new float[n];
            for (int i = 0; i < n; i++) x[i] = buf[i] / 32768f;
            nPush(x, n);
        };
        todo.add(() -> {
            nAct("stop", 0, 0);
            nAct("rec", 0, 0);
            tapBefore = before;
            mic = s;                                             // (from here on, no recording: let go of it)
        });
        return true;
    }

    private volatile Scope.Tap tapBefore;

    private void stopMic() {
        Scope s = mic;
        if (s == null) return;
        mic = null;
        s.tap = tapBefore;
        s.close();
    }
}
