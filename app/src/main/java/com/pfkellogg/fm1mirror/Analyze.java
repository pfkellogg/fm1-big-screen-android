package com.pfkellogg.fm1mirror;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Analyze a song (the desktop app's src/analyze.rs on Android): open a music file, mark in and out on its waveform, and
 * the app finds its key, tempo and chords, shows them on a timeline under the waveform, and says in plain words what
 * makes the progression work. "Use these chords" makes them the Chords panel's progression. The sound is decoded with
 * MediaCodec; the analysis itself (AnalyzeMath, below) is pure Java with the desktop's algorithm and constants.
 */
final class Analyze {
    private static final int LISTEN_RATE = 22050;
    private static final int MAX_SECS = 12 * 60;
    private static final int AMBER = 0xffffc428;

    private final Context ctx;
    private final ChordsPanel cp;
    private final Handler main = new Handler(Looper.getMainLooper());

    // the song
    private String name;
    private float[] low;            // mono at AnalyzeMath.RATE: analyze and draw
    private short[] full;           // mono at LISTEN_RATE: listen
    private float[] peaks;
    private float a, b;             // the marked part, seconds
    private boolean looping;
    private AnalyzeMath.Result result;
    private int generation;         // a newer load or analysis makes an older one's answer stale
    private boolean loading, working;

    // the player
    private volatile boolean playing;
    private Thread playThread;
    private AudioTrack track;
    private volatile int playA, playLen;    // samples at LISTEN_RATE
    private volatile boolean playLoop;

    // the views
    private LinearLayout root, results;
    private TextView songName, hint, error, timeLabel, busyLabel;
    private ProgressBar busySpin;
    private LinearLayout busyRow;
    private Wave wave;
    private Timeline timeline;
    private Button playButton, analyzeButton, useButton;
    private ProgressBar listenSpin;
    private TextView listenLabel;
    private CheckBox loopBox;
    private LinearLayout partRow;

    Analyze(Context ctx, ChordsPanel cp) {
        this.ctx = ctx;
        this.cp = cp;
    }

    private String tr(String s) {
        return cp.tr(s);
    }

    // ---------------------------------------------------------------- the layout

    View view() {
        if (root != null) return root;
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(cp.heading(tr("Analyze a song")));
        LinearLayout open = cp.row();
        Button ob = cp.small(tr("Open a song\u2026"), v -> cp.host.pickAudio(this::load), tr("MP3, M4A, WAV, FLAC or OGG"));
        open.addView(ob);
        root.addView(open);

        busyRow = cp.row();
        busySpin = new ProgressBar(ctx, null, android.R.attr.progressBarStyleSmall);
        busyRow.addView(busySpin);
        busyLabel = cp.text(tr("Reading the song\u2026"), 15, 0xffd0d0d0);
        busyLabel.setPadding(cp.dp(8), cp.dp(4), cp.dp(8), cp.dp(4));
        busyRow.addView(busyLabel);
        busyRow.setVisibility(View.GONE);
        root.addView(busyRow);

        error = cp.text("", 15, AMBER);
        error.setVisibility(View.GONE);
        root.addView(error);
        hint = cp.text(tr("Open a song, mark the part you love, and see its chords and why they work."), 14, 0xffaaaaaa);
        root.addView(hint);
        songName = cp.text("", 15, Color.WHITE);
        root.addView(songName);

        wave = new Wave(ctx);
        wave.setContentDescription(tr("Drag the green (in) and red (out) lines"));
        root.addView(wave, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cp.dp(64)));
        timeline = new Timeline(ctx);
        timeline.setContentDescription(tr("Tap a chord to hear it on the FM-1 (purple: outside the key)"));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cp.dp(38));
        tlp.topMargin = cp.dp(4);
        root.addView(timeline, tlp);

        Cards.Flow part = new Cards.Flow(ctx);
        timeLabel = cp.text("", 15, Color.WHITE);
        part.addView(timeLabel, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        playButton = cp.small("\u25B6 " + tr("Play the part"), v -> { if (playing) stopPlaying(); else play(); refresh(); }, null);
        part.addView(playButton, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        loopBox = cp.check(tr("Loop"), looping, on -> { looping = on; playLoop = on; });
        part.addView(loopBox, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        analyzeButton = cp.small(tr("Analyze"), v -> run(), tr("Find the key, the tempo and the chords of the marked part"));
        analyzeButton.setTypeface(Typeface.DEFAULT_BOLD);
        part.addView(analyzeButton, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        listenSpin = new ProgressBar(ctx, null, android.R.attr.progressBarStyleSmall);
        part.addView(listenSpin, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        listenLabel = cp.text(tr("Listening\u2026"), 15, 0xffd0d0d0);
        part.addView(listenLabel, cp.margins(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        partRow = new LinearLayout(ctx);
        partRow.setOrientation(LinearLayout.VERTICAL);
        partRow.addView(part, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(partRow);

        LinearLayout use = cp.row();
        useButton = cp.small(tr("Use these chords"), v -> useThem(),
                tr("Make them the progression above (the loop if there is one), at the song's tempo and key: then Play with the band"));
        use.addView(useButton);
        root.addView(use);
        results = new LinearLayout(ctx);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);
        refresh();
        return root;
    }

    /** Stops the sound (the panel closed). */
    void stop() {
        stopPlaying();
        main.removeCallbacks(tick);
        if (root != null) refresh();
    }

    private void refresh() {
        if (root == null) return;
        boolean have = low != null;
        busyRow.setVisibility(loading ? View.VISIBLE : View.GONE);
        hint.setVisibility(have ? View.GONE : View.VISIBLE);
        songName.setVisibility(have ? View.VISIBLE : View.GONE);
        songName.setText(name == null ? "" : name);
        wave.setVisibility(have ? View.VISIBLE : View.GONE);
        partRow.setVisibility(have ? View.VISIBLE : View.GONE);
        timeLabel.setText(mmss(a) + " \u2013 " + mmss(b));
        playButton.setText(playing ? "\u25A0 " + tr("Stop") : "\u25B6 " + tr("Play the part"));
        analyzeButton.setVisibility(working ? View.GONE : View.VISIBLE);
        listenSpin.setVisibility(working ? View.VISIBLE : View.GONE);
        listenLabel.setVisibility(working ? View.VISIBLE : View.GONE);
        boolean res = have && result != null;
        timeline.setVisibility(res && !result.segs.isEmpty() ? View.VISIBLE : View.GONE);
        useButton.setVisibility(res && (!result.loop.isEmpty() || !result.segs.isEmpty()) ? View.VISIBLE : View.GONE);
        wave.invalidate();
        timeline.invalidate();
    }

    private void showResults() {
        results.removeAllViews();
        if (result == null) return;
        TextView h = cp.text(tr("What makes it work"), 17, Color.WHITE);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, cp.dp(10), 0, cp.dp(2));
        results.addView(h);
        for (String[] line : result.report) {
            TextView t = cp.text(line[0], 16, 0xffffd278);
            t.setPadding(0, cp.dp(6), cp.dp(8), 0);
            results.addView(t);
            TextView e = cp.text(line[1], 14, 0xffc8c8c8);
            e.setPadding(0, cp.dp(1), cp.dp(8), cp.dp(2));
            results.addView(e);
        }
        TextView f = cp.text(tr("An estimate from the sound: check it by ear (tap a chord to hear it)."), 13, 0xff8c8c8c);
        f.setPadding(0, cp.dp(10), cp.dp(8), cp.dp(4));
        results.addView(f);
    }

    private void showError(String e) {
        error.setText(e == null ? "" : e);
        error.setVisibility(e == null ? View.GONE : View.VISIBLE);
    }

    private void useThem() {
        if (result == null) return;
        List<ChordTheory.Step> v = new ArrayList<>();
        if (!result.loop.isEmpty()) {
            for (ChordTheory.Step s : result.loop) v.add(new ChordTheory.Step(s.chord, s.beats));
        } else {
            for (AnalyzeMath.Seg s : result.segs) {
                if (s.chord == null) continue;
                v.add(new ChordTheory.Step(s.chord, Math.max(1, Math.min(8, s.beats))));
                if (v.size() >= 32) break;
            }
        }
        if (!v.isEmpty()) cp.setProgression(v, Math.round(result.bpm), result.key);
    }

    static String mmss(float t) {
        return String.format(Locale.US, "%d:%04.1f", (int) (t / 60), t % 60);
    }

    // ---------------------------------------------------------------- reading a song

    private void load(Uri uri) {
        if (uri == null) return;
        stopPlaying();
        final int gen = ++generation;
        loading = true;
        working = false;
        showError(null);
        refresh();
        new Thread(() -> {
            String err = null;
            Decoded d = null;
            try {
                d = decode(uri);
                if (d.low.length < AnalyzeMath.RATE) err = tr("The file is too short");
            } catch (OutOfMemoryError e) {
                err = tr("This song is too big to read here");
            } catch (Exception e) {
                err = e.getMessage() != null ? e.getMessage() : tr("This kind of file can't be read (try MP3, M4A, WAV, AIFF, FLAC or OGG)");
            }
            final String fe = err;
            final Decoded fd = d;
            main.post(() -> {
                if (gen != generation) return;
                loading = false;
                if (fe != null) {
                    showError(fe);
                } else {
                    low = fd.low;
                    full = fd.full;
                    name = fd.name;
                    peaks = AnalyzeMath.peaks(low, 1200);
                    a = 0;
                    b = Math.min(secs(), 60f);
                    result = null;
                    showResults();
                }
                refresh();
            });
        }, "Analyze-read").start();
    }

    private float secs() {
        return low == null ? 0 : low.length / (float) AnalyzeMath.RATE;
    }

    private static final class Decoded {
        String name;
        float[] low;
        short[] full;
    }

    /** The file as one channel: 11025 Hz floats to analyze and draw, 22050 Hz shorts to listen to (12 minutes at most). */
    private Decoded decode(Uri uri) throws Exception {
        String unreadable = tr("This kind of file can't be read (try MP3, M4A, WAV, AIFF, FLAC or OGG)");
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
        try {
            try {
                ex.setDataSource(ctx, uri, null);
            } catch (Exception e) {
                throw new Exception(unreadable);
            }
            int ti = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { ti = i; fmt = f; break; }
            }
            if (ti < 0) throw new Exception(tr("No sound in this file"));
            ex.selectTrack(ti);
            try {
                dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
                dec.configure(fmt, null, null, 0);
                dec.start();
            } catch (Exception e) {
                throw new Exception(tr("This file's sound format isn't supported"));
            }
            int rate = fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
            boolean floats = false;
            long durUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
            int guess = (int) Math.min(MAX_SECS, Math.max(10, durUs / 1_000_000L + 2));
            AnalyzeMath.Resampler toLow = null, toFull = null;
            float[] lowBuf = new float[guess * AnalyzeMath.RATE];
            short[] fullBuf = new short[guess * LISTEN_RATE];
            int[] nLow = {0}, nFull = {0};
            final int capLow = MAX_SECS * AnalyzeMath.RATE;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            float[] mono = new float[0];
            long idle = 0;
            while (!outDone) {
                if (!inDone) {
                    int ii = dec.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer in = dec.getInputBuffer(ii);
                        int size = in == null ? -1 : ex.readSampleData(in, 0);
                        if (size < 0) {
                            dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            dec.queueInputBuffer(ii, 0, size, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int oi = dec.dequeueOutputBuffer(info, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) floats = of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT;
                } else if (oi >= 0) {
                    idle = 0;
                    ByteBuffer out = dec.getOutputBuffer(oi);
                    if (out != null && info.size > 0) {
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        ByteBuffer o = out.slice().order(ByteOrder.nativeOrder());
                        int ch = Math.max(1, channels);
                        int frames = info.size / ((floats ? 4 : 2) * ch);
                        if (mono.length < frames) mono = new float[frames];
                        if (floats) {
                            java.nio.FloatBuffer fb = o.asFloatBuffer();
                            for (int f = 0; f < frames; f++) {
                                float s = 0;
                                for (int c = 0; c < ch; c++) s += fb.get(f * ch + c);
                                mono[f] = s / ch;
                            }
                        } else {
                            java.nio.ShortBuffer sb = o.asShortBuffer();
                            for (int f = 0; f < frames; f++) {
                                float s = 0;
                                for (int c = 0; c < ch; c++) s += sb.get(f * ch + c);
                                mono[f] = s / (ch * 32768f);
                            }
                        }
                        if (toLow == null) {
                            toLow = new AnalyzeMath.Resampler(rate, AnalyzeMath.RATE);
                            toFull = new AnalyzeMath.Resampler(rate, LISTEN_RATE);
                        }
                        for (int f = 0; f < frames; f++) {
                            lowBuf = push(toLow, mono[f], lowBuf, nLow);
                            fullBuf = pushShort(toFull, mono[f], fullBuf, nFull);
                        }
                    }
                    dec.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                    if (nLow[0] >= capLow) outDone = true;          // 12 minutes is plenty
                } else if (inDone && ++idle > 300) {
                    outDone = true;                                  // (a decoder that never says it's done)
                }
            }
            if (toLow != null) {
                float[] rest = toLow.finish();
                for (float v : rest) { lowBuf = grow(lowBuf, nLow[0] + 1); lowBuf[nLow[0]++] = v; }
                float[] rest2 = toFull.finish();
                for (float v : rest2) { fullBuf = growShort(fullBuf, nFull[0] + 1); fullBuf[nFull[0]++] = toShort(v); }
            }
            Decoded d = new Decoded();
            d.low = Arrays.copyOf(lowBuf, Math.min(nLow[0], capLow));
            d.full = Arrays.copyOf(fullBuf, Math.min(nFull[0], MAX_SECS * LISTEN_RATE));
            d.name = displayName(uri);
            return d;
        } finally {
            if (dec != null) {
                try { dec.stop(); } catch (Exception ignored) { }
                try { dec.release(); } catch (Exception ignored) { }
            }
            ex.release();
        }
    }

    private static float[] push(AnalyzeMath.Resampler r, float v, float[] buf, int[] n) {
        float[] got = r.push(v);
        if (got == null) return buf;
        for (float g : got) {
            buf = grow(buf, n[0] + 1);
            buf[n[0]++] = g;
        }
        return buf;
    }

    private static short[] pushShort(AnalyzeMath.Resampler r, float v, short[] buf, int[] n) {
        float[] got = r.push(v);
        if (got == null) return buf;
        for (float g : got) {
            buf = growShort(buf, n[0] + 1);
            buf[n[0]++] = toShort(g);
        }
        return buf;
    }

    private static short toShort(float v) {
        return (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767f)));
    }

    private static float[] grow(float[] b, int need) {
        return need <= b.length ? b : Arrays.copyOf(b, Math.max(need, b.length + b.length / 2 + 1024));
    }

    private static short[] growShort(short[] b, int need) {
        return need <= b.length ? b : Arrays.copyOf(b, Math.max(need, b.length + b.length / 2 + 1024));
    }

    private String displayName(Uri uri) {
        String n = null;
        try (Cursor c = ctx.getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) n = c.getString(0);
        } catch (Exception ignored) {
        }
        if (n == null) n = uri.getLastPathSegment();
        if (n == null) n = "";
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    // ---------------------------------------------------------------- the analysis

    private void run() {
        if (low == null || working) return;
        int ia = (int) (a * AnalyzeMath.RATE), ib = Math.min((int) (b * AnalyzeMath.RATE), low.length);
        if (ib <= ia) return;
        final float[] x = Arrays.copyOfRange(low, ia, ib);
        final float start = a;
        final int gen = ++generation;
        working = true;
        showError(null);
        refresh();
        UnaryOperator<String> t = this::tr;
        new Thread(() -> {
            AnalyzeMath.Result r;
            try {
                r = AnalyzeMath.analyze(x, start, t);
            } catch (Throwable e) {
                r = new AnalyzeMath.Result();
                r.error = String.valueOf(e.getMessage());
            }
            final AnalyzeMath.Result fr = r;
            main.post(() -> {
                if (gen != generation) return;
                working = false;
                if (fr.error != null) showError(fr.error);
                else { result = fr; showResults(); }
                refresh();
            });
        }, "Analyze-listen").start();
    }

    // ---------------------------------------------------------------- the player

    private void play() {
        if (full == null) return;
        stopPlaying();
        int pa = Math.max(0, Math.min(full.length - 1, (int) (a * LISTEN_RATE)));
        int pb = Math.max(pa + 1, Math.min(full.length, (int) (b * LISTEN_RATE)));
        playA = pa;
        playLen = pb - pa;
        playLoop = looping;
        int min = AudioTrack.getMinBufferSize(LISTEN_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(LISTEN_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(Math.max(min, 8192) * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();
        } catch (Exception e) {
            showError(tr("The sound output can't be opened"));
            track = null;
            return;
        }
        playing = true;
        final AudioTrack tk = track;
        final short[] data = full;
        playThread = new Thread(() -> {
            int i = 0;                  // samples written of the part
            short[] chunk = new short[2048];
            while (playing) {
                int len = playLen;
                int at = i % len;
                if (!playLoop && i >= len) break;
                int n = Math.min(chunk.length, len - at);
                System.arraycopy(data, playA + at, chunk, 0, n);
                int w = tk.write(chunk, 0, n);
                if (w <= 0) break;
                i += w;
            }
            if (playing && !playLoop) {
                // let the end sound out, then say it's done
                long until = System.currentTimeMillis() + 3000;
                while (playing && head(tk) < i && System.currentTimeMillis() < until) {
                    try { Thread.sleep(20); } catch (InterruptedException e) { break; }
                }
                main.post(() -> { if (track == tk) { stopPlaying(); refresh(); } });
            }
        }, "Analyze-play");
        playThread.start();
        main.removeCallbacks(tick);
        main.post(tick);
    }

    private static long head(AudioTrack t) {
        try { return t.getPlaybackHeadPosition() & 0xffffffffL; } catch (Exception e) { return Long.MAX_VALUE; }
    }

    private void stopPlaying() {
        playing = false;
        AudioTrack t = track;
        track = null;
        if (t != null) {
            try { t.pause(); t.flush(); } catch (Exception ignored) { }
            Thread th = playThread;
            if (th != null) { try { th.join(300); } catch (InterruptedException ignored) { } }
            try { t.release(); } catch (Exception ignored) { }
        }
        playThread = null;
    }

    /** Where it's playing, in seconds of the song. */
    private float now() {
        AudioTrack t = track;
        if (!playing || t == null || playLen <= 0) return -1;
        long h = head(t);
        long at = playLoop ? h % playLen : Math.min(h, playLen);
        return (playA + at) / (float) LISTEN_RATE;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            wave.invalidate();
            timeline.invalidate();
            main.postDelayed(this, 50);
        }
    };

    // ---------------------------------------------------------------- the waveform and the chords

    /** The waveform, the marked part tinted, the green in line and the red out line (drag the nearer one). */
    private final class Wave extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private int drag = -1;

        Wave(Context c) {
            super(c);
        }

        private float xOf(float t) {
            float total = Math.max(0.01f, secs());
            return getWidth() * Math.max(0, Math.min(1, t / total));
        }

        private float tOf(float x) {
            return Math.max(0, Math.min(1, x / Math.max(1, getWidth()))) * secs();
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xff1c1c1c);
            r.set(0, 0, w, h);
            cv.drawRoundRect(r, cp.dp(4), cp.dp(4), p);
            if (peaks == null) return;
            p.setColor(Color.argb(40, 214, 132, 52));
            cv.drawRect(xOf(a), 0, xOf(b), h, p);
            p.setColor(0xff8c8c8c);
            p.setStrokeWidth(Math.max(1, w / peaks.length));
            int n = peaks.length;
            for (int i = 0; i < n; i++) {
                float x = w * i / n, ph = peaks[i] * h * 0.45f;
                cv.drawLine(x, h / 2 - ph, x, h / 2 + ph, p);
            }
            p.setStrokeWidth(cp.dp(2));
            p.setColor(Color.rgb(90, 200, 120));
            cv.drawLine(xOf(a), 0, xOf(a), h, p);
            p.setColor(Color.rgb(230, 90, 80));
            cv.drawLine(xOf(b), 0, xOf(b), h, p);
            float t = now();
            if (t >= 0) {
                p.setStrokeWidth(cp.dp(1.5f));
                p.setColor(Color.WHITE);
                cv.drawLine(xOf(t), 0, xOf(t), h, p);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (low == null) return false;
            float total = secs();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    drag = Math.abs(e.getX() - xOf(a)) < Math.abs(e.getX() - xOf(b)) ? 0 : 1;
                    // fall through: the line jumps to the finger
                case MotionEvent.ACTION_MOVE: {
                    float t = tOf(e.getX());
                    if (drag == 0) a = Math.max(0, Math.min(t, b - 1));
                    else if (drag == 1) b = Math.min(total, Math.max(t, a + 1));
                    timeLabel.setText(mmss(a) + " \u2013 " + mmss(b));
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    drag = -1;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    if (playing) play();        // play the new part
                    refresh();
                    return true;
            }
            return false;
        }
    }

    /** The analyzed part's chords, coloured by kind (purple: outside the key), lit while playing; tap one to hear it. */
    private final class Timeline extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Timeline(Context c) {
            super(c);
            p.setTextAlign(Paint.Align.CENTER);
        }

        private float t0() { return result == null || result.segs.isEmpty() ? 0 : result.segs.get(0).start; }

        private float span() {
            if (result == null || result.segs.isEmpty()) return 1;
            return Math.max(0.1f, result.segs.get(result.segs.size() - 1).end - t0());
        }

        private float cx(float t) {
            return getWidth() * Math.max(0, Math.min(1, (t - t0()) / span()));
        }

        @Override protected void onDraw(Canvas cv) {
            if (result == null) return;
            float h = getHeight(), now = now();
            float px = cp.dp(0.5f), py = cp.dp(1);
            for (AnalyzeMath.Seg sg : result.segs) {
                if (sg.chord == null) continue;
                r.set(cx(sg.start) + px, py, cx(sg.end) - px, h - py);
                int col;
                if (!sg.chord.inKey(result.key)) col = Color.rgb(150, 110, 200);
                else {
                    int k = sg.chord.kind();
                    col = k == ChordTheory.MAJOR ? Color.rgb(214, 132, 52) : k == ChordTheory.MINOR ? Color.rgb(60, 120, 200) : Color.rgb(110, 110, 110);
                }
                boolean lit = now >= 0 && now >= sg.start && now < sg.end;
                p.setColor(lit ? Color.rgb(255, 210, 60) : col);
                cv.drawRoundRect(r, cp.dp(2), cp.dp(2), p);
                if (r.width() > cp.dp(16)) {
                    String n = sg.chord.name();
                    p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, r.width() > cp.dp(30) ? 13 : 10, getResources().getDisplayMetrics()));
                    if (p.measureText(n) <= r.width() - 2) {
                        p.setColor(Color.BLACK);
                        cv.drawText(n, r.centerX(), r.centerY() - (p.descent() + p.ascent()) / 2, p);
                    }
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (result == null) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float at = t0() + e.getX() / Math.max(1, getWidth()) * span();
                for (AnalyzeMath.Seg s : result.segs)
                    if (at >= s.start && at < s.end) {
                        if (s.chord != null) cp.hear(s.chord);
                        break;
                    }
                performClick();
                return true;
            }
            return true;
        }

        @Override public boolean performClick() {
            return super.performClick();
        }
    }
}

// ==== ANALYZE MATH BEGIN (pure Java, no Android: the desktop's src/analyze.rs)

/** Key, tempo and chords of a part of a song, and why the progression works: the desktop's algorithm and constants. */
final class AnalyzeMath {
    private AnalyzeMath() {
    }

    /** Analysis rate: enough for chords (up to ~2 kHz) and beats. */
    static final int RATE = 11025;

    static final class Seg {
        float start, end;
        ChordTheory.Chord chord;       // null: no chord
        int beats;
        int state;
    }

    static final class Result {
        ChordTheory.Key key;
        float bpm;
        List<Seg> segs = new ArrayList<>();
        /** the loop the song keeps coming back to, if any */
        List<ChordTheory.Step> loop = new ArrayList<>();
        int repeats;
        List<String[]> report = new ArrayList<>();
        String error;
    }

    private static final int[][] SHAPES = {
            {0, 4, 7}, {0, 3, 7}, {0, 4, 7, 10}, {0, 4, 7, 11}, {0, 3, 7, 10}, {0, 3, 6}, {0, 5, 7}, {0, 3, 6, 10},
    };
    private static final float[] PENALTY = {0.0f, 0.0f, 0.07f, 0.08f, 0.06f, 0.05f, 0.05f, 0.06f};

    // ---------------------------------------------------------------- sound helpers

    /** Down to `to` Hz as the desktop's resample(): a box filter as wide as the step, then linear steps; streamed. */
    static final class Resampler {
        private final double step;
        private final int w, ringSize;
        private final float[] ring;
        private long n, i;              // inputs seen, outputs made
        private final boolean same;

        Resampler(int from, int to) {
            same = from == to;
            step = (double) from / to;
            w = Math.max(1, (int) Math.ceil(step));
            ringSize = Math.max(64, w * 4);
            ring = new float[ringSize];
        }

        private float avg(long a, long b) {
            double s = 0;
            for (long k = a; k < b; k++) s += ring[(int) (k % ringSize)];
            return (float) (s / Math.max(1, b - a));
        }

        /** The outputs this input completes (null when none). */
        float[] push(float v) {
            if (same) { n++; i++; return new float[] {v}; }
            ring[(int) (n % ringSize)] = v;
            n++;
            float[] out = null;
            int k = 0;
            while (true) {
                long c = (long) (i * step);
                long b = c + w - w / 2;
                if (b > n) break;
                long a = Math.max(0, c - w / 2);
                if (out == null) out = new float[4];
                if (k == out.length) out = Arrays.copyOf(out, k * 2);
                out[k++] = avg(a, b);
                i++;
            }
            return out == null ? null : Arrays.copyOf(out, k);
        }

        /** The last outputs (their windows cut at the end). */
        float[] finish() {
            if (same) return new float[0];
            long total = (long) (n / step);
            List<Float> v = new ArrayList<>();
            while (i < total) {
                long c = (long) (i * step);
                long a = Math.max(0, c - w / 2), b = Math.min(c + w - w / 2, n);
                v.add(avg(Math.max(a, n - ringSize + 1), b));
                i++;
            }
            float[] r = new float[v.size()];
            for (int k = 0; k < r.length; k++) r[k] = v.get(k);
            return r;
        }
    }

    /** The whole array resampled (for tests). */
    static float[] resample(float[] x, int from, int to) {
        if (from == to) return x.clone();
        Resampler r = new Resampler(from, to);
        float[] out = new float[(int) (x.length / ((double) from / to)) + 8];
        int k = 0;
        for (float v : x) {
            float[] g = r.push(v);
            if (g != null) for (float q : g) out[k++] = q;
        }
        for (float q : r.finish()) out[k++] = q;
        return Arrays.copyOf(out, k);
    }

    static float[] peaks(float[] x, int n) {
        int per = Math.max(1, x.length / n);
        int count = (x.length + per - 1) / per;
        float[] v = new float[count];
        float top = 1e-6f;
        for (int c = 0; c < count; c++) {
            float m = 0;
            for (int i = c * per; i < Math.min(x.length, (c + 1) * per); i++) m = Math.max(m, Math.abs(x[i]));
            v[c] = m;
            top = Math.max(top, m);
        }
        for (int c = 0; c < count; c++) v[c] /= top;
        return v;
    }

    /** A radix-2 FFT in place (n a power of two). */
    static final class Fft {
        final int n;
        private final float[] cos, sin;
        private final int[] rev;

        Fft(int n) {
            this.n = n;
            cos = new float[n / 2];
            sin = new float[n / 2];
            for (int i = 0; i < n / 2; i++) {
                double a = -2 * Math.PI * i / n;
                cos[i] = (float) Math.cos(a);
                sin[i] = (float) Math.sin(a);
            }
            rev = new int[n];
            int bits = Integer.numberOfTrailingZeros(n);
            for (int i = 0; i < n; i++) rev[i] = Integer.reverse(i) >>> (32 - bits);
        }

        void run(float[] re, float[] im) {
            for (int i = 0; i < n; i++) {
                int j = rev[i];
                if (j > i) {
                    float t = re[i]; re[i] = re[j]; re[j] = t;
                    t = im[i]; im[i] = im[j]; im[j] = t;
                }
            }
            for (int size = 2; size <= n; size <<= 1) {
                int half = size >> 1, stride = n / size;
                for (int s = 0; s < n; s += size)
                    for (int k = 0; k < half; k++) {
                        float wr = cos[k * stride], wi = sin[k * stride];
                        int p = s + k, q = p + half;
                        float xr = re[q] * wr - im[q] * wi, xi = re[q] * wi + im[q] * wr;
                        re[q] = re[p] - xr;
                        im[q] = im[p] - xi;
                        re[p] += xr;
                        im[p] += xi;
                    }
            }
        }
    }

    private static float[] hann(int n) {
        float[] w = new float[n];
        for (int i = 0; i < n; i++) w[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / n));
        return w;
    }

    // ---------------------------------------------------------------- chroma, onsets, beats

    /** 12 pitch-class energies for each frame, plus a bass chroma, from a short-time spectrum. */
    static final class Chroma {
        List<float[]> frames = new ArrayList<>(), bass = new ArrayList<>();
        List<Float> energy = new ArrayList<>();
        int hop;
    }

    static Chroma chroma(float[] x) {
        int n = 4096, hop = 1024;
        Fft fft = new Fft(n);
        float[] win = hann(n);
        // each bin's pitch class and weight (60 Hz .. 2 kHz), bass up to 250 Hz
        List<int[]> mapI = new ArrayList<>();       // {bin, midi, low}
        List<Float> mapW = new ArrayList<>();
        for (int b = 1; b < n / 2; b++) {
            float f = b * (float) RATE / n;
            if (!(f >= 55.0f && f < 2100.0f)) continue;
            float midi = (float) (69.0 + 12.0 * (Math.log(f / 440.0) / Math.log(2)));
            float near = Math.round(midi);
            float off = Math.abs(midi - near);
            if (off > 0.4f) continue;
            float w = (float) Math.exp(-(off * off) / (2.0 * 0.15 * 0.15));
            mapI.add(new int[] {b, (int) near, f < 250.0f ? 1 : 0});
            mapW.add(w);
        }
        int m = mapI.size();
        int[] mb = new int[m], mm = new int[m];
        boolean[] ml = new boolean[m];
        float[] mw = new float[m];
        for (int k = 0; k < m; k++) { mb[k] = mapI.get(k)[0]; mm[k] = Math.min(127, mapI.get(k)[1]); ml[k] = mapI.get(k)[2] == 1; mw[k] = mapW.get(k); }
        Chroma out = new Chroma();
        out.hop = hop;
        float[] re = new float[n], im = new float[n];
        float[] semi = new float[128];
        boolean[] lowSemi = new boolean[128];
        for (int i = 0; i + n <= x.length; i += hop) {
            for (int k = 0; k < n; k++) { re[k] = x[i + k] * win[k]; im[k] = 0; }
            fft.run(re, im);
            // energy per semitone, then the overtones taken away (a note's 3rd harmonic is 19 semitones up, its 5th 28):
            // otherwise E's overtone B turns C into Cmaj7
            Arrays.fill(semi, 0);
            Arrays.fill(lowSemi, false);
            float e = 0;
            for (int k = 0; k < m; k++) {
                int b = mb[k];
                float mag = (float) Math.sqrt(re[b] * re[b] + im[b] * im[b]);
                semi[mm[k]] += (float) Math.log(1.0f + 20.0f * mag) * mw[k];
                if (ml[k]) lowSemi[mm[k]] = true;
                e += mag * mag;
            }
            float[] c = new float[12], bc = new float[12];
            for (int s = 0; s < 128; s++) {
                float v = semi[s];
                if (s >= 19) v -= 0.55f * semi[s - 19];
                if (s >= 28) v -= 0.35f * semi[s - 28];
                v = Math.max(v, 0);
                c[s % 12] += v;
                if (lowSemi[s]) bc[s % 12] += v;
            }
            out.frames.add(c);
            out.bass.add(bc);
            out.energy.add((float) Math.sqrt(e));
        }
        return out;
    }

    /** Onset strength every 256 samples (spectral flux), for the beats. */
    static float[] onsets(float[] x) {
        int n = 1024, hop = 256;
        Fft fft = new Fft(n);
        float[] win = hann(n);
        float[] prev = new float[n / 2];
        float[] re = new float[n], im = new float[n];
        int count = x.length >= n ? (x.length - n) / hop + 1 : 0;
        float[] out = new float[count];
        for (int f = 0; f < count; f++) {
            int i = f * hop;
            for (int k = 0; k < n; k++) { re[k] = x[i + k] * win[k]; im[k] = 0; }
            fft.run(re, im);
            float flux = 0;
            for (int b = 1; b < n / 2; b++) {
                float mg = (float) Math.log(1.0f + 100.0f * (float) Math.sqrt(re[b] * re[b] + im[b] * im[b]));
                flux += Math.max(mg - prev[b], 0);
                prev[b] = mg;
            }
            out[f] = flux;
        }
        // take away the slow trend, keep the peaks
        int w = 16;
        float[] o = new float[count];
        for (int i = 0; i < count; i++) {
            int a = Math.max(0, i - w), b = Math.min(count, i + w);
            float s = 0;
            for (int k = a; k < b; k++) s += out[k];
            o[i] = Math.max(out[i] - s / (b - a), 0);
        }
        return o;
    }

    /** Tempo (autocorrelation, leaning towards 110 BPM) and beat times (dynamic programming, Ellis 2007), in seconds. */
    static float beats(float[] o, int hop, List<Float> times) {
        float fps = RATE / (float) hop;
        int lo = (int) (fps * 60.0f / 190.0f), hi = (int) (fps * 60.0f / 55.0f);
        int bestLag = 0;
        float bestS = 0;
        for (int lag = lo; lag <= Math.min(hi, Math.max(0, o.length - 1)); lag++) {
            float s = 0;
            for (int i = lag; i < o.length; i++) s += o[i] * o[i - lag];
            s /= (o.length - lag);
            float bpm = 60.0f * fps / lag;
            double l2 = Math.log(bpm / 110.0) / Math.log(2) / 0.9;
            float wgt = (float) Math.exp(-0.5 * l2 * l2);
            if (s * wgt > bestS) { bestLag = lag; bestS = s * wgt; }
        }
        float period = Math.max(bestLag, 1);
        float bpm = 60.0f * fps / period;
        // dynamic programming
        int n = o.length;
        if (n == 0) return bpm;
        float[] score = new float[n];
        int[] back = new int[n];
        float alpha = 100.0f;
        for (int t = 0; t < n; t++) {
            int a = (int) Math.max(t - 2.0f * period, 0.0f), b = (int) Math.max(t - period / 2.0f, 0.0f);
            int bp = -1;
            float bs = 0;
            for (int p = a; p < b; p++) {
                float d = (float) Math.log((t - p) / period);
                float s = score[p] - alpha * d * d;
                if (bp == -1 || s > bs) { bp = p; bs = s; }
            }
            score[t] = o[t] + (bp != -1 ? bs : 0);
            back[t] = bp;
        }
        int tail = Math.max(0, n - (int) period * 2);
        int t = tail;
        for (int k = tail; k < n; k++) if (score[k] >= score[t]) t = k;   // the last of the best, as Rust's max_by
        List<Float> v = new ArrayList<>();
        while (t != -1 && v.size() < 100000) { v.add(t / fps); t = back[t]; }
        for (int k = v.size() - 1; k >= 0; k--) times.add(v.get(k));
        return bpm;
    }

    private static void norm(float[] v) {
        float s = 0;
        for (float x : v) s += x * x;
        s = (float) Math.sqrt(s);
        if (s > 1e-9f) for (int i = 0; i < v.length; i++) v[i] /= s;
    }

    // ---------------------------------------------------------------- the key

    /** The key (major or minor) from the song's notes (Krumhansl–Kessler profiles). */
    static ChordTheory.Key findKey(float[] total) {
        final float[] MAJ = {6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f};
        final float[] MIN = {6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f};
        int bestR = 0, bestM = 0;
        float best = -Float.MAX_VALUE;
        for (int r = 0; r < 12; r++)
            for (int m = 0; m < 2; m++) {
                float[] p = m == 0 ? MAJ : MIN;
                float mx = 0, my = 0;
                for (int i = 0; i < 12; i++) { mx += total[i]; my += p[i]; }
                mx /= 12;
                my /= 12;
                float sxy = 0, sx = 0, sy = 0;
                for (int i = 0; i < 12; i++) {
                    float a = total[(i + r) % 12] - mx, b = p[i] - my;
                    sxy += a * b;
                    sx += a * a;
                    sy += b * b;
                }
                float c = sxy / Math.max((float) Math.sqrt(sx * sy), 1e-9f);
                if (c > best) { best = c; bestR = r; bestM = m; }
            }
        return new ChordTheory.Key(bestR, bestM);
    }

    private static boolean isChord(ChordTheory.Chord c, int root, boolean minor) {
        return c != null && c.root == root && (c.kind() == ChordTheory.MINOR) == minor;
    }

    /** A major key and its relative minor share every note: pick the one whose home chord the part leans on (its beats,
     *  plus a bonus for starting and ending on it). */
    static ChordTheory.Key relativeChoice(ChordTheory.Key k, List<Seg> segs) {
        ChordTheory.Key maj = k.mode == 0 ? k : new ChordTheory.Key((k.root + 3) % 12, 0);
        ChordTheory.Key min = k.mode == 0 ? new ChordTheory.Key((k.root + 9) % 12, 1) : k;
        float wm = weight(segs, maj.root, false), wn = weight(segs, min.root, true);
        if (wm > wn * 1.1f) return maj;
        if (wn > wm * 1.1f) return min;
        return k;
    }

    private static float weight(List<Seg> segs, int root, boolean minor) {
        float w = 0;
        Seg first = null, last = null;
        for (Seg s : segs) {
            if (isChord(s.chord, root, minor)) w += s.beats;
            if (s.chord != null) { if (first == null) first = s; last = s; }
        }
        if (first != null && isChord(first.chord, root, minor)) w += 4;
        if (last != null && isChord(last.chord, root, minor)) w += 6;
        return w;
    }

    // ---------------------------------------------------------------- the chords

    /** Chords per beat (template match + a bass hint), smoothed (Viterbi), joined into segments. */
    static Result analyze(float[] x, float startSecs, UnaryOperator<String> tr) {
        Result res = new Result();
        if (x.length < RATE * 4) { res.error = tr.apply("Mark at least 4 seconds"); return res; }
        Chroma ch = chroma(x);
        float[] o = onsets(x);
        List<Float> bt = new ArrayList<>();
        float bpm = beats(o, 256, bt);
        float secs = x.length / (float) RATE;
        if (bt.size() < 4) {
            bt.clear();
            int count = (int) (secs * bpm / 60.0f);
            for (int i = 0; i < count; i++) bt.add(i * 60.0f / bpm);
        }
        if (!bt.isEmpty() && bt.get(0) > 0.3f) bt.add(0, 0.0f);
        bt.add(secs);
        float fsec = ch.hop / (float) RATE;
        float loud = 0;
        for (float e : ch.energy) loud = Math.max(loud, e);
        int nf = ch.frames.size();
        // the states: "no chord", then 12 roots x shapes
        int ns = 1 + 12 * SHAPES.length;
        float[][] templates = new float[ns][12];
        for (int s = 1; s < ns; s++) {
            int r = (s - 1) / SHAPES.length, si = (s - 1) % SHAPES.length;
            for (int k = 0; k < SHAPES[si].length; k++) templates[s][(r + SHAPES[si][k]) % 12] = k == 0 ? 1.0f : 0.85f;
            norm(templates[s]);
        }
        List<float[]> emis = new ArrayList<>();
        List<float[]> spans = new ArrayList<>();
        float[] total = new float[12];
        for (int wi = 0; wi + 1 < bt.size(); wi++) {
            float w0 = bt.get(wi), w1 = bt.get(wi + 1);
            int a0 = (int) Math.max((w0 - fsec * 2.0f) / fsec, 0.0f), b0 = (int) Math.max((w1 - fsec * 2.0f) / fsec, 0.0f);
            int a = Math.min(a0, Math.max(0, nf - 1)), b = Math.min(Math.max(b0, a0 + 1), nf);
            float[] c = new float[12], bc = new float[12];
            float e = 0;
            for (int f = a; f < b; f++) {
                float[] fr = ch.frames.get(f), fb = ch.bass.get(f);
                for (int k = 0; k < 12; k++) { c[k] += fr[k]; bc[k] += fb[k]; }
                e = Math.max(e, ch.energy.get(f));
            }
            for (int k = 0; k < 12; k++) total[k] += c[k];
            // take away the floor, so a busy mix still points at its chord
            float floor = Float.MAX_VALUE;
            for (float v : c) floor = Math.min(floor, v);
            for (int k = 0; k < 12; k++) c[k] -= floor * 0.8f;
            norm(c);
            norm(bc);
            boolean quiet = e < loud * 0.04f;
            float[] em = new float[ns];
            em[0] = quiet ? 1.0f : 0.35f;
            for (int s = 1; s < ns; s++) {
                int r = (s - 1) / SHAPES.length, si = (s - 1) % SHAPES.length;
                float d = 0;
                for (int k = 0; k < 12; k++) d += c[k] * templates[s][k];
                em[s] = d - PENALTY[si] + 0.12f * bc[r];
            }
            emis.add(em);
            spans.add(new float[] {w0, w1});
        }
        // Viterbi: staying on a chord is favoured
        float stay = 0.16f;
        int T = emis.size();
        float[] score = emis.get(0).clone();
        int[][] back = new int[T][ns];
        for (int t = 1; t < T; t++) {
            int bi = 0;
            float bv = -Float.MAX_VALUE;
            for (int i = 0; i < ns; i++) if (score[i] > bv) { bi = i; bv = score[i]; }
            float[] next = new float[ns];
            float[] et = emis.get(t);
            for (int s = 0; s < ns; s++) {
                int from;
                float v;
                if (score[s] + stay >= bv) { from = s; v = score[s] + stay; } else { from = bi; v = bv; }
                next[s] = v + et[s];
                back[t][s] = from;
            }
            score = next;
        }
        int s = 0;
        float sv = -Float.MAX_VALUE;
        for (int i = 0; i < ns; i++) if (score[i] > sv) { s = i; sv = score[i]; }
        int[] path = new int[T];
        for (int t = T - 1; t >= 0; t--) { path[t] = s; s = back[t][s]; }
        // segments
        List<Seg> segs = res.segs;
        for (int t = 0; t < T; t++) {
            int st = path[t];
            Seg last = segs.isEmpty() ? null : segs.get(segs.size() - 1);
            if (last != null && last.state == st) {
                last.end = spans.get(t)[1];
                last.beats++;
            } else {
                Seg g = new Seg();
                g.state = st;
                g.start = spans.get(t)[0];
                g.end = spans.get(t)[1];
                g.beats = 1;
                if (st > 0) g.chord = new ChordTheory.Chord((st - 1) / SHAPES.length, SHAPES[(st - 1) % SHAPES.length]);
                segs.add(g);
            }
        }
        for (Seg g : segs) { g.start += startSecs; g.end += startSecs; }
        res.key = relativeChoice(findKey(total), segs);
        res.bpm = bpm;
        res.repeats = findLoop(segs, res.key, res.loop);
        res.report = explain(segs, res.key, bpm, res.loop, res.repeats, tr);
        return res;
    }

    /** The chord pattern the song repeats most (2..8 chords), started on the home chord if it's in it. */
    static int findLoop(List<Seg> segs, ChordTheory.Key key, List<ChordTheory.Step> lp) {
        List<ChordTheory.Step> seq = new ArrayList<>();
        for (Seg s : segs) if (s.chord != null) seq.add(new ChordTheory.Step(s.chord, s.beats));
        List<String> names = new ArrayList<>();
        for (ChordTheory.Step st : seq) names.add(st.chord.name());
        int bCov = 0, bLen = 0, bSt = 0, bCount = 0;
        for (int len = 2; len <= Math.min(8, names.size() / 2); len++) {
            for (int st = 0; st < Math.max(0, names.size() - len); st++) {
                List<String> pat = names.subList(st, st + len);
                // a loop that just repeats one chord isn't a loop
                boolean same = true;
                for (String n : pat) if (!n.equals(pat.get(0))) same = false;
                if (same) continue;
                int count = 0, i = 0;
                while (i + len <= names.size()) {
                    if (names.subList(i, i + len).equals(pat)) { count++; i += len; } else i++;
                }
                if (count >= 2 && (count * len > bCov || (count * len == bCov && len < bLen))) {
                    bCov = count * len; bLen = len; bSt = st; bCount = count;
                }
            }
        }
        if (bCov == 0) return 0;
        List<ChordTheory.Step> v = new ArrayList<>(seq.subList(bSt, bSt + bLen));
        int h = -1;
        for (int i = 0; i < v.size(); i++) if (v.get(i).chord.root == key.root) { h = i; break; }
        if (h > 0) java.util.Collections.rotate(v, -h);
        lp.addAll(v);
        return bCount;
    }

    private static String romanOrName(ChordTheory.Chord c, ChordTheory.Key key) {
        String r = c.roman(key);
        return r.isEmpty() ? c.name() : r;
    }

    private static boolean startsWith(int[] t, int... p) {
        if (t.length < p.length) return false;
        for (int i = 0; i < p.length; i++) if (t[i] != p[i]) return false;
        return true;
    }

    /** Plain triad numerals for matching famous loops (sevenths read as triads). */
    static String plain(ChordTheory.Chord c, ChordTheory.Key key) {
        int[] t;
        if (c.kind() == ChordTheory.MINOR) t = new int[] {0, 3, 7};
        else if (startsWith(c.tones, 0, 3, 6)) t = new int[] {0, 3, 6};
        else if (startsWith(c.tones, 0, 4)) t = new int[] {0, 4, 7};
        else t = c.tones.clone();
        return new ChordTheory.Chord(c.root, t).roman(key);
    }

    /** A template with {} holes, translated, then filled in order (as I18n.trf). */
    private static String tf(UnaryOperator<String> tr, String template, Object... args) {
        String t = tr.apply(template);
        StringBuilder out = new StringBuilder(t.length() + 16);
        int from = 0, a = 0;
        for (int i; (i = t.indexOf("{}", from)) >= 0; from = i + 2) {
            out.append(t, from, i);
            if (a < args.length) out.append(args[a++]);
        }
        return out.append(t, from, t.length()).toString();
    }

    private static final String[][] FAMOUS = {
            {"I V vi IV", "The pop axis", "The \"four chords\" behind hundreds of hits: home, lift, a touch of sadness (vi), then the warm IV that leads home again."},
            {"vi IV I V", "The pop axis, sad side first", "The same four chords started on vi: it feels darker and more emotional, then brightens."},
            {"I vi IV V", "The 50s progression", "Doo-wop's loop: sweet and nostalgic, the V at the end pulls you back to the start."},
            {"ii V I", "The ii\u2013V\u2013I", "Jazz's favourite way home: each chord's root falls a fifth to the next, the strongest pull there is."},
            {"I IV V", "Three chords and the truth", "Blues, rock and folk: home, away, tension, home. Simple and strong."},
            {"I IV", "A two-chord vamp", "Just two chords rocking back and forth: the groove and the melody carry the song."},
            {"i bVII bVI V", "The Andalusian cadence", "A minor bass line walking down four steps to a major V: flamenco, drama, \"Hit the Road Jack\"."},
            {"i bVI bIII bVII", "The epic minor loop", "Minor, then three big major chords: heroic and cinematic, loved in film music and anthems."},
            {"i bVII bVI bVII", "The minor rock loop", "A minor home with two borrowed major chords around it: dark but driving."},
            {"I bVII IV", "The Mixolydian rock move", "The bVII borrowed from Mixolydian: open, bluesy, a classic-rock sound."},
            {"i iv", "A minor vamp", "Two minor chords swaying: moody and hypnotic, it puts the groove in front."},
            {"I V vi iii IV I IV V", "Pachelbel's Canon", "The canon's bass walks down by step; countless songs borrow it for its calm, inevitable feel."},
            {"vi V IV V", "The minor pop climb", "From vi up through V and IV and back: restless and yearning."},
    };

    private static final String[][] MOVES = {
            {"i iv V", "i \u2013 iv \u2013 V: the minor key's story", "Home, a darker step away, then the major V full of tension that must go home. Boleros, tangos and ballads live on it."},
            {"iv V i", "iv \u2013 V \u2013 i: the minor cadence", "Away, tension, home: the minor key's strongest ending."},
            {"ii V I", "ii \u2013 V \u2013 I", "Jazz's favourite way home: roots falling by fifths."},
            {"IV V I", "IV \u2013 V \u2013 I", "The classic major-key ending: away, tension, home."},
            {"ii\u00f87 V i", "ii \u2013 V \u2013 i in minor", "The minor version of jazz's ii\u2013V\u2013I: dark and smooth."},
    };

    private static boolean window3(List<String> pl, String[] pat) {
        for (int i = 0; i + 3 <= pl.size(); i++)
            if (pl.get(i).equals(pat[0]) && pl.get(i + 1).equals(pat[1]) && pl.get(i + 2).equals(pat[2])) return true;
        return false;
    }

    private static boolean equalsTones(int[] t, int... p) {
        return Arrays.equals(t, p);
    }

    /** What makes it work, in plain words: {headline, explanation}. */
    static List<String[]> explain(List<Seg> segs, ChordTheory.Key key, float bpm, List<ChordTheory.Step> lp, int repeats, UnaryOperator<String> tr) {
        List<String[]> r = new ArrayList<>();
        List<ChordTheory.Chord> chords = new ArrayList<>();
        for (Seg s : segs) if (s.chord != null) chords.add(s.chord);
        if (chords.isEmpty()) {
            r.add(new String[] {tr.apply("No chords heard"), tr.apply("Try a part of the song where the instruments play together.")});
            return r;
        }
        List<ChordTheory.Chord> distinct = new ArrayList<>();
        for (ChordTheory.Chord c : chords) if (!distinct.contains(c)) distinct.add(c);
        String few = distinct.size() <= 4 ? "Few chords leave room for the melody and make the song easy to remember: most hits use three or four."
                : distinct.size() <= 7 ? "A handful of chords, mostly from the key: familiar, with a few colours."
                : "Many chords: rich harmony, the kind you hear in jazz, soul and film music.";
        r.add(new String[] {tf(tr, "Key of {} \u00b7 about {} BPM", key.name(), String.format(Locale.US, "%.0f", bpm)),
                tf(tr, "{} different chords in this part. {}", distinct.size(), tr.apply(few))});
        // the loop and the famous patterns
        if (!lp.isEmpty()) {
            List<String> names = new ArrayList<>(), rn = new ArrayList<>(), pl = new ArrayList<>();
            for (ChordTheory.Step s : lp) {
                names.add(s.chord.name());
                rn.add(romanOrName(s.chord, key));
                pl.add(plain(s.chord, key));
            }
            r.add(new String[] {tf(tr, "The loop: {}  ({})", String.join(" \u2013 ", names), String.join(" \u2013 ", rn)),
                    tf(tr, "It comes round {} times here. Repetition is the hook: your ear learns the loop, then enjoys knowing what comes next.", repeats)});
            for (String[] f : FAMOUS) {
                String[] pat = f[0].split(" ");
                int n = pat.length;
                boolean rot = false;
                if (pl.size() == n) {
                    for (int ro = 0; ro < n && !rot; ro++) {
                        boolean all = true;
                        for (int i = 0; i < n; i++) if (!pl.get((i + ro) % n).equals(pat[i])) { all = false; break; }
                        rot = all;
                    }
                }
                if (rot) r.add(new String[] {tr.apply(f[1]), tr.apply(f[2])});
                else if (n == 3 && pl.size() >= 3 && window3(pl, pat) && f[1].equals("The ii\u2013V\u2013I")) r.add(new String[] {tr.apply(f[1]), tr.apply(f[2])});
            }
        }
        // well-known three-chord moves anywhere in the part
        {
            List<String> pl = new ArrayList<>();
            for (ChordTheory.Chord c : chords) {
                String p = plain(c, key);
                if (pl.isEmpty() || !pl.get(pl.size() - 1).equals(p)) pl.add(p);
            }
            for (String[] mv : MOVES) {
                String t = tr.apply(mv[1]);
                boolean said = false;
                for (String[] h : r) if (h[0].equals(t)) said = true;
                if (window3(pl, mv[0].split(" ")) && !said) r.add(new String[] {t, tr.apply(mv[2])});
            }
        }
        // borrowed chords
        List<String> said = new ArrayList<>();
        for (ChordTheory.Chord c : distinct) {
            if (c.inKey(key)) continue;
            // G and G7 are one idea
            String fam = c.root + "/" + (c.kind() == ChordTheory.MINOR) + "/" + equalsTones(c.tones, 0, 4, 7, 10);
            if (said.contains(fam)) continue;
            said.add(fam);
            String rn = c.roman(key);
            int off = (c.root + 12 - key.root) % 12;
            int kind = c.kind();
            String why = "";
            if (key.mode == 0 && off == 5 && kind == ChordTheory.MINOR) why = "the iv borrowed from the minor key: the bittersweet \"sigh\" before going home (Beatles, Radiohead, Coldplay).";
            else if (key.mode == 0 && off == 10) why = "the bVII borrowed from the minor key or Mixolydian: rock's favourite surprise, open and bold.";
            else if (key.mode == 0 && off == 8) why = "the bVI borrowed from the minor key: a big, cinematic lift, as if the sun breaks through.";
            else if (key.mode == 0 && off == 3) why = "the bIII borrowed from the minor key: a bluesy, rocky colour.";
            else if (key.mode == 1 && off == 7 && kind == ChordTheory.MAJOR) why = "the major V in a minor key (from harmonic minor): a strong pull back to the minor home.";
            else if (key.mode == 1 && off == 5 && kind == ChordTheory.MAJOR) why = "the major IV in a minor key (from Dorian): a hopeful, soulful lift.";
            else if (key.mode == 1 && off == 0 && kind == ChordTheory.MAJOR) why = "the major I in a minor key (a Picardy third): a sudden brightness, often right before a new section or at the very end.";
            else if (key.mode == 1 && off == 2 && kind == ChordTheory.MAJOR) why = "the major II in a minor key: the V of V, it pushes hard towards the dominant.";
            else if (off == 1) why = "the bII (Neapolitan): dark, dramatic, classical.";
            // a major chord a fifth above a chord that follows it: a secondary dominant
            ChordTheory.Chord leads = null;
            for (int i = 0; i + 1 < segs.size(); i++)
                if (c.equals(segs.get(i).chord)) { leads = segs.get(i + 1).chord; break; }
            boolean secondary = kind == ChordTheory.MAJOR && leads != null && (c.root + 12 - leads.root) % 12 == 7 && leads.inKey(key) && leads.root != key.root;
            if (secondary) {
                r.add(new String[] {tf(tr, "{} leads to {} (V of {})", c.name(), leads.name(), plain(leads, key)),
                        tf(tr, "{} isn't in the key: it's the dominant of {}, borrowed for a moment so {} feels like a new home. A secondary dominant: the trick that makes progressions feel like they're going somewhere.", c.name(), leads.name(), leads.name())});
            } else if (!why.isEmpty()) {
                r.add(new String[] {tf(tr, "Borrowed chord: {} ({})", c.name(), rn), tf(tr, "{} is {}", c.name(), tr.apply(why))});
            } else {
                r.add(new String[] {tf(tr, "Outside the key: {} ({})", c.name(), rn.isEmpty() ? "?" : rn),
                        tf(tr, "{} has a note outside {}: a colour that catches the ear.", c.name(), key.name())});
            }
        }
        // cadences
        boolean tonicMajor = key.mode == 0;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i + 1 < chords.size(); i++) {
            ChordTheory.Chord w0 = chords.get(i), w1 = chords.get(i + 1);
            int a = (w0.root + 12 - key.root) % 12, b = (w1.root + 12 - key.root) % 12;
            String t = null, e = null;
            if (a == 7 && b == 0 && w0.kind() == ChordTheory.MAJOR) {
                t = tonicMajor ? "Perfect cadence: V to I" : "Perfect cadence: V to i";
                e = "The dominant resolves home: the most satisfying \"full stop\" in music.";
            } else if (a == 5 && b == 0) {
                t = tonicMajor ? "Plagal cadence: IV to I" : "Plagal cadence: iv to i";
                e = "The \"amen\" ending: gentle, warm, a hymn's way home.";
            } else if (a == 7 && b == 9 && tonicMajor) {
                t = "Deceptive cadence: V to vi";
                e = "You expect home and get the sad vi instead: a small surprise that keeps the song going.";
            } else if (a == 2 && b == 7) {
                t = "ii to V";
                e = "The ii sets up the V: half of jazz's ii\u2013V\u2013I, smooth because the root falls a fifth.";
            }
            if (t != null && seen.add(t)) r.add(new String[] {tr.apply(t), tr.apply(e)});
        }
        // colours
        boolean maj7 = false, m7 = false, dom7 = false;
        for (ChordTheory.Chord c : distinct) {
            if (c.name().endsWith("maj7")) maj7 = true;
            if (equalsTones(c.tones, 0, 3, 7, 10)) m7 = true;
            if (equalsTones(c.tones, 0, 4, 7, 10)) dom7 = true;
        }
        if (maj7) r.add(new String[] {tr.apply("Major sevenths"), tr.apply("maj7 chords add a dreamy, jazzy shimmer: the major chord with a note just below the octave.")});
        if (m7) r.add(new String[] {tr.apply("Minor sevenths"), tr.apply("m7 chords soften the minor chord: smooth and soulful (R&B, neo-soul, bossa).")});
        if (dom7) r.add(new String[] {tr.apply("Dominant sevenths"), tr.apply("The 7 chord has a tritone inside that wants to resolve: bluesy, and it pushes to the next chord.")});
        // bass line
        int[] roots = new int[chords.size()];
        for (int i = 0; i < roots.length; i++) roots[i] = chords.get(i).root;
        boolean stepDown = false;
        for (int i = 0; i + 4 <= roots.length && !stepDown; i++) {
            boolean all = true;
            for (int j = i; j < i + 3; j++) {
                int d = Math.floorMod(roots[j] - roots[j + 1], 12);
                if (d != 1 && d != 2) { all = false; break; }
            }
            stepDown = all;
        }
        if (stepDown) r.add(new String[] {tr.apply("A bass line walking down"), tr.apply("The chord roots fall step by step: an easy, inevitable feel your ear follows without thinking.")});
        int fifths = 0;
        for (int i = 0; i + 1 < roots.length; i++) if (Math.floorMod(roots[i] - roots[i + 1], 12) == 7) fifths++;
        if (fifths * 3 >= Math.max(roots.length, 1) && roots.length > 3)
            r.add(new String[] {tr.apply("Falling fifths"), tr.apply("Many roots fall a fifth (or rise a fourth) to the next: the strongest chord move there is, used since Bach.")});
        // harmonic rhythm
        int sum = 0, cnt = 0;
        for (Seg s : segs) if (s.chord != null) { sum += s.beats; cnt++; }
        if (cnt > 0) {
            float avg = sum / (float) cnt;
            String how = avg >= 7.0f ? "about every two bars: relaxed, room to breathe"
                    : avg >= 3.5f ? "about once a bar: the steady pulse of most pop and rock"
                    : avg >= 1.8f ? "about every two beats: busy and lively"
                    : "on almost every beat: fast harmony that keeps the ear moving";
            r.add(new String[] {tr.apply("How often the chords change"), tf(tr, "The chords change {}.", tr.apply(how))});
        }
        return r;
    }
}

// ==== ANALYZE MATH END
