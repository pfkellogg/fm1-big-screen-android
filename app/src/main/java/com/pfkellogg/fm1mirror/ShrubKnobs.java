package com.pfkellogg.fm1mirror;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * SHRUB's four big knobs at once (the desktop's shrubknobs.rs). SHRUB sends its picture round and round, close to 5 seconds
 * a lap, so a knob turned here stood still until the lap came by. Here the page on the picture is known by its name and the
 * labels under its knobs (shrubknobs.txt, made from SHRUB V2.84's own pages in an emulator); the new value goes as the
 * knob's own MIDI CC, which SHRUB takes at any time, and the knob is drawn there right away until SHRUB's picture agrees.
 * A knob with no CC of its own (WARP, MIX...) turns by remote clicks as before. Two of those are drawn at once too: SLOT on
 * the SAVE page, MONO/POLY on VOICING. On SAVE the line at the top (REPLACES) is covered until SHRUB's own picture has the
 * new slot: the old slot's REPLACES INIT beside a new number would say a slot is free when it isn't.
 * No Android here, so it's tested on the computer (test/ShrubKnobsTest).
 */
final class ShrubKnobs {
    private static final class Page { String id; byte[] head; byte[][] label = new byte[4][]; int[] cc = new int[4]; boolean[] named = new boolean[4]; }
    private static List<Page> pages;
    private static byte[][] nums, save, foot, voice;

    private static synchronized void load() {
        if (pages != null) return;
        List<Page> ps = new ArrayList<>();
        List<byte[]> n = new ArrayList<>(), s = new ArrayList<>(), f = new ArrayList<>(), v = new ArrayList<>();
        try (InputStream in = ShrubKnobs.class.getResourceAsStream("shrubknobs.txt");
             BufferedReader r = new BufferedReader(new InputStreamReader(in, "US-ASCII"))) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] w = l.split(" ");
                if (w[0].equals("P")) {
                    Page p = new Page();
                    p.id = w[1];
                    p.head = hex(w[2]);
                    for (int k = 0; k < 4; k++) {
                        p.label[k] = hex(w[3 + 3 * k]);
                        p.cc[k] = Integer.parseInt(w[4 + 3 * k]);
                        p.named[k] = w[5 + 3 * k].equals("1");
                    }
                    ps.add(p);
                } else (w[0].equals("N") ? n : w[0].equals("S") ? s : w[0].equals("F") ? f : v).add(hex(w[1]));
            }
        } catch (Exception e) {
            ps.clear();                                    // (no page is known then: every knob turns by clicks, as before)
        }
        nums = n.toArray(new byte[0][]);
        save = s.toArray(new byte[0][]);
        foot = f.toArray(new byte[0][]);
        voice = v.toArray(new byte[0][]);
        pages = ps;
    }

    private static byte[] hex(String s) {
        byte[] b = new byte[s.length()];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Character.digit(s.charAt(i), 16);
        return b;
    }

    static int rgb(int c) {
        int r = c >> 11 & 31, g = c >> 5 & 63, b = c & 31;
        return (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
    }
    private static int lum(int[] px, int x, int y) {
        int c = rgb(px[y * Codec.SIZE + x]);
        return Math.max(c >> 16, Math.max(c >> 8 & 255, c & 255));
    }

    /** The lit pixels of a box, 4 to a digit. */
    private static byte[] bits(int[] px, int x0, int y0, int w, int h, int over) {
        byte[] out = new byte[w * h / 4];
        for (int i = 0; i < out.length * 4; i++)
            if (lum(px, x0 + i % w, y0 + i / w) > over) out[i / 4] |= (byte) (8 >> (i & 3));
        return out;
    }
    private static int apart(byte[] a, byte[] b) {
        if (a.length != b.length) return Integer.MAX_VALUE;
        int n = 0;
        for (int i = 0; i < a.length; i++) n += Integer.bitCount(a[i] ^ b[i]);
        return n;
    }
    /** Which of `of` the pixels b are, from 0; or -1. */
    private static int which(byte[] b, byte[][] of) {
        int best = Integer.MAX_VALUE, next = Integer.MAX_VALUE, at = -1;
        for (int i = 0; i < of.length; i++) {
            int d = apart(b, of[i]);
            if (d < best) { next = best; best = d; at = i; } else if (d < next) next = d;
        }
        return best <= 3 && next > best ? at : -1;
    }

    /** The preset number HOME shows, from 0; SAVE's slot at the top (REPLACES is on the same rows) and under the knob;
     *  VOICING's KNOB 1: 0 POLY, 1 MONO. -1: not there. */
    static int slot(int[] px) { load(); return which(bits(px, 6, 26, 32, 13, 110), nums); }
    static int saveTop(int[] px) { load(); return which(bits(px, 58, 27, 24, 11, 110), save); }
    static int saveFoot(int[] px) { load(); return which(bits(px, 18, 224, 24, 13, 110), foot); }
    static int voice(int[] px) { load(); return which(bits(px, 10, 224, 40, 13, 110), voice); }

    private static final int[] NO_CC = {0, 0, 0, 0}, MACRO_CC = {16, 17, 18, 19};

    private static boolean headed(int[] px, String id) {
        byte[] h = bits(px, 6, 3, 88, 16, 110);
        for (Page p : pages) if (p.id.equals(id) && apart(h, p.head) <= 8) return true;
        return false;
    }

    /** The page on the picture ("" if not known), and in `cc` the CC of each of its knobs (0: none). */
    static String page(int[] px, int[] cc) {
        load();
        System.arraycopy(NO_CC, 0, cc, 0, 4);
        for (String id : new String[] {"SAVE", "VOICING"})  // (by the name alone: the label of the knob turned last is whiter)
            if (headed(px, id)) return id;
        byte[][] l = new byte[4][];
        for (int n = 0; n < 4; n++) l[n] = bits(px, n * 60, 207, 60, 15, 100);
        byte[] head = bits(px, 6, 3, 88, 16, 110);
        boolean home = slot(px) >= 0, other = false;
        Page best = null;
        int bestD = 11;
        for (Page p : pages) {
            for (int n = 0; n < 4; n++) if (p.named[n] && apart(l[n], p.label[n]) <= 10) other = true;
            if (!(p.id.equals("HOME") ? home : apart(head, p.head) <= 8)) continue;
            int d = 0;
            for (int n = 0; n < 4; n++) d = Math.max(d, apart(l[n], p.label[n]));
            if (d < bestD) { bestD = d; best = p; }
        }
        if (best != null) {
            System.arraycopy(best.cc, 0, cc, 0, 4);
            return best.id;
        }
        // HOME's other knobs are the four macros, under names of the sound's own
        if (!home || other) return "";
        for (int n = 0; n < 4; n++) if (value(px, n) < 0) return "";
        System.arraycopy(MACRO_CC, 0, cc, 0, 4);
        return "MACROS";
    }

    /** Where knob n (0 to 3) of the picture points, 0 to 127; -1 where no knob is drawn. */
    static int value(int[] px, int n) {
        int cx = 30 + 60 * n, cy = 180, nc = 0, nr = 0;
        int[] cap = new int[35 * 35], ring = new int[35 * 35];
        for (int y = cy - 17; y <= cy + 17; y++)
            for (int x = cx - 17; x <= cx + 17; x++) {
                int d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy);
                if (d2 < 81) cap[nc++] = lum(px, x, y);
                else if (d2 >= 256 && d2 < 289 && y <= cy + 8) ring[nr++] = lum(px, x, y);
            }
        Arrays.sort(cap, 0, nc);
        Arrays.sort(ring, 0, nr);
        int c = cap[nc / 2], r = ring[nr / 2];
        if (c < 50 || r < 20 || r > 48 || c < r + 12) return -1;
        int over = Math.max(c + 38, Math.min(170, c + 70)), sx = 0, sy = 0, lit = 0;
        for (int y = cy - 13; y <= cy + 13; y++)
            for (int x = cx - 13; x <= cx + 13; x++)
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) < 196 && lum(px, x, y) > over) {
                    sx += x - cx;
                    sy += y - cy;
                    lit++;
                }
        if (lit < 5) return -1;
        return (int) Math.max(0, Math.min(127, Math.round((Math.toDegrees(Math.atan2(sx, -sy)) + 135) / 270 * 127)));
    }

    /** The colour of knob n's ring: its most colourful pixel inside the blue ring SHRUB puts round a knob that something else
     *  moves too. A knob at its lowest has no ring to see: then as the other knobs'. */
    static int ring(int[] px, int n) {
        for (int k = -1; k < 4; k++) {
            int cx = 30 + 60 * (k < 0 ? n : k), cy = 180, most = 60, col = 0;
            for (int y = cy - 22; y <= cy + 18; y++)
                for (int x = cx - 22; x <= cx + 22; x++) {
                    int d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy);
                    if (d2 < 400 || d2 > 484) continue;
                    int c = rgb(px[y * Codec.SIZE + x]), r = c >> 16, g = c >> 8 & 255, b = c & 255;
                    int s = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                    if (s > most && !(b > 200 && r < 90)) { most = s; col = 0xff000000 | c; }
                }
            if (col != 0) return col;
        }
        return 0xffd05880;
    }

    // ---- the knobs turned from here ----

    /** Each knob's value sent and not yet so on SHRUB's picture (-1: none), and when. */
    private final int[] turned = {-1, -1, -1, -1};
    private final long[] at = new long[4];
    /** How often SLOT's or POLY's missing clicks were sent again (SHRUB loses some while it's busy sending its picture). */
    private int again;
    private String page = "";
    /** The macros' page has no names to know it by: believed once the picture has been round. */
    private long macrosSince;
    private final int[] cc = new int[4];

    boolean waiting() { return turned[0] >= 0 || turned[1] >= 0 || turned[2] >= 0 || turned[3] >= 0; }
    void forget() { Arrays.fill(turned, -1); page = ""; macrosSince = 0; }

    /** Looks at the picture; the page on it. (Every second or two as well, for the macros' page.) */
    String look(int[] px, long now) {
        String id = page(px, cc);
        if (!id.equals("MACROS")) macrosSince = 0;
        else if (macrosSince == 0) macrosSince = now;
        if (!id.isEmpty() && !id.equals(page)) {
            page = id;
            Arrays.fill(turned, -1);
        }
        return id;
    }
    private boolean soft() { return page.equals("SAVE") || page.equals("VOICING"); }

    /** How far a finger goes for one step of knob n, in dp: a CC knob has 128 steps, a click knob far fewer. */
    float dpAStep(int[] px, int n, long now) {
        String id = look(px, now);
        if (id.equals("SAVE") && n == 0) return 5;
        return cc[n] != 0 ? 2.5f : 16;
    }

    /** A turn of KNOB 1 to 4 as the CC that does the same on the page shown; null: send the turn itself. */
    byte[] instead(int[] px, byte[] m, long now) {
        if (m.length != 8 || (m[0] & 255) != 0xF0 || m[1] != 0x7D || m[2] != 'F' || m[3] != 'S' || m[4] != 4 || m[5] < 2 || m[5] > 5) return null;
        int n = m[5] - 2, clicks = m[6] >= 64 ? m[6] - 128 : m[6];
        String id = look(px, now);
        if (id.isEmpty()) return null;
        if (soft()) {                                      // the clicks go as they are, and what they do is drawn at once
            if (n != 0) return null;
            int from = turned[0] >= 0 ? turned[0] : id.equals("SAVE") ? saveFoot(px) : voice(px);
            if (from < 0) return null;
            turned[0] = Math.max(0, Math.min(id.equals("SAVE") ? 127 : 1, from + clicks));
            at[0] = now;
            again = 0;
            return null;
        }
        if (cc[n] == 0 || id.equals("MACROS") && now - macrosSince < 6000) return null;
        int from = turned[n] >= 0 ? turned[n] : value(px, n);
        if (from < 0) return null;
        turned[n] = Math.max(0, Math.min(127, from + clicks));
        at[n] = now;
        return new byte[] {(byte) 0xB0, (byte) cc[n], (byte) turned[n]};
    }

    /** SLOT or POLY not where it was turned to, a whole lap of SHRUB's picture later: the turn that is missing, to send now. */
    byte[] missing(int[] px, long now) {
        if (turned[0] < 0 || again >= 2 || now - at[0] < 6000 || !soft() || !headed(px, page)) return null;
        int is = page.equals("SAVE") ? saveFoot(px) : voice(px);
        if (is < 0 || is == turned[0] || page.equals("SAVE") && saveTop(px) != is) return null;
        again++;
        at[0] = now;
        return Panel.turn(2, turned[0] - is);
    }

    /** What to draw over knob n now: {where it points 0 to 127}, or null (SHRUB's picture says the same, or had its time). */
    int[] shown(int[] px, int n, long now) {
        int v = turned[n];
        if (v < 0) return null;
        long age = now - at[n];
        boolean done;
        if (soft()) {
            done = age > 6500 || (page.equals("SAVE") ? saveTop(px) == v && saveFoot(px) == v : voice(px) == v);
        } else {
            int s = value(px, n);
            done = age > 12000 || age > 1200 && (s < 0 || Math.abs(s - v) <= 4);
        }
        if (done) {
            turned[n] = -1;
            return null;
        }
        return new int[] {page.equals("VOICING") ? v * 127 : v};
    }
    /** The words under knob n. */
    String says(int n) {
        int v = turned[n];
        return page.equals("SAVE") ? String.format(java.util.Locale.US, "%03d", v + 1) : page.equals("VOICING") ? (v == 0 ? "POLY" : "MONO") : Math.round(v / 1.27f) + "%";
    }
    /** SAVE's top line still says another slot than the one turned to: cover it. */
    boolean checking(int[] px) { return page.equals("SAVE") && turned[0] >= 0 && saveTop(px) != turned[0]; }
}
