package com.pfkellogg.fm1mirror;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The app's words in other languages, as the desktop app's (src/i18n.rs, the same words): {@code tr("Full screen")}
 * gives them in the language picked (long-press the look button › Language), or as they are (English) when a table
 * has no entry. The tables (I18nEs … I18nIt) are keyed by the exact English text. Firmware, sound and preset names,
 * note names, port names and the spoken words (TextToSpeech) stay as they are.
 */
final class I18n {
    private I18n() {}

    /** The languages, in their own names: {settings key, name}. 0 is English. */
    static final String[][] LANGS = {
            {"en", "English"},
            {"es", "Español"},
            {"pt", "Português"},
            {"fr", "Français"},
            {"de", "Deutsch"},
            {"it", "Italiano"},
    };

    /** The language in use (an index into LANGS) and the one picked ("auto": the device's own). */
    private static volatile int lang = system();
    private static volatile String choice = "auto";
    @SuppressWarnings("unchecked")
    private static final Map<String, String>[] MAPS = new Map[LANGS.length];

    private static Map<String, String> table(int l) {
        if (l <= 0 || l >= LANGS.length) return null;
        synchronized (MAPS) {
            if (MAPS[l] == null) {
                String[] pairs = l == 1 ? I18nEs.T : l == 2 ? I18nPt.T : l == 3 ? I18nFr.T : l == 4 ? I18nDe.T : I18nIt.T;
                Map<String, String> m = new HashMap<>(pairs.length);
                for (int i = 0; i + 1 < pairs.length; i += 2) m.put(pairs[i], pairs[i + 1]);
                MAPS[l] = m;
            }
            return MAPS[l];
        }
    }

    /** {@code s} in the language in use (as it is when there's no translation, or it's null). Also for words made
     *  earlier (an install step or an error kept as text): translated when they're one of the table's. */
    static String tr(String s) {
        if (s == null) return null;
        Map<String, String> t = table(lang);
        if (t == null) return s;
        String o = t.get(s);
        return o != null ? o : s;
    }

    /** A template with {} holes, translated, then filled in order: {@code trf("Keys: {}", name)}. */
    static String trf(String template, Object... args) {
        String t = tr(template);
        StringBuilder out = new StringBuilder(t.length() + 16);
        int from = 0, a = 0;
        for (int i; (i = t.indexOf("{}", from)) >= 0; from = i + 2) {
            out.append(t, from, i);
            if (a < args.length) out.append(args[a++]);
        }
        return out.append(t, from, t.length()).toString();
    }

    /** The setting: "auto" or a language's key. */
    static String choice() {
        return choice;
    }

    /** The language in use, an index into LANGS. */
    static int current() {
        return lang;
    }

    /** Picks the language: "auto" (the device's own, English when it's none of these) or a key from LANGS. */
    static void set(String c) {
        int i = index(c);
        choice = i < 0 ? "auto" : LANGS[i][0];
        lang = i < 0 ? system() : i;
    }

    private static int index(String key) {
        for (int i = 0; i < LANGS.length; i++) if (LANGS[i][0].equals(key)) return i;
        return -1;
    }

    /** The device's language (an index into LANGS): what "auto" picks. English when it's none of ours. */
    static int system() {
        int i = index(Locale.getDefault().getLanguage().toLowerCase(Locale.ROOT));
        return Math.max(0, i);
    }
}
