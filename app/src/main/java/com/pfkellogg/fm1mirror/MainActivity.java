package com.pfkellogg.fm1mirror;

import static com.pfkellogg.fm1mirror.I18n.tr;
import static com.pfkellogg.fm1mirror.I18n.trf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * FM-1 Big Screen for Android: the FM-1's screen, big, sent over USB by the FM-1 Big Screen firmware
 * (the desktop app's src/main.rs). Plug the FM-1 into the phone or tablet, open the app.
 * A keyboard plugged in too plays the FM-1 through it (Keys): Android lets only one app send to the FM-1.
 * What it plays shows in the spyglass (Glass), beside the screen. Over Bluetooth too (Ble), when the
 * FM-1 isn't plugged in: the newer Big Screen firmware answers on the port that asked.
 */
public class MainActivity extends Activity {
    static final String WORKBENCH = "https://open.m-vave.com/fm1-workbench";
    /** aikellogg.com's Make a Big Screen: any FM-1 firmware from The Firmware Hub, with Big Screen, Big Knobs and Key Lights. */
    static final String MAKE_BIG_SCREEN = "https://aikellogg.com/#/make-big-screen";
    private static final long HELLO_EVERY = 900, QUIET = 4000;
    private static final int TEXT = Color.WHITE, DIM = 0xffb0b0b0, BG = Color.BLACK;

    private MidiManager mm;
    /** Straight USB, when Android has no MIDI service (an onn Google TV box): see UsbMidi. */
    private android.hardware.usb.UsbManager um;
    /** The keyboard over straight USB, and the USB devices already asked about (when, by device id). */
    private volatile UsbMidi usbKeys;
    private final java.util.Map<Integer, Long> usbAsked = new java.util.concurrent.ConcurrentHashMap<>();
    private SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());

    // Shared with the MIDI threads; guarded by `this`.
    private final int[] pixels = new int[Codec.SIZE * Codec.SIZE];
    private boolean changed;
    /** Big Screen version 2 (konsumer's): the frame being put together, shown whole; INFOs heard (for the Asker). */
    private final BigScreen2.Viewer v2 = new BigScreen2.Viewer();
    private volatile int v2Answers;
    private long lastScreen; // when the last screen message came (0: not since the link opened)
    private String identity;
    /** What a Felucca-family firmware says it is ("FELUCCA SLOOP 2.8.4"): its USB name may only say "Felucca". */
    private String firmware;
    /** The sound playing, when the firmware says it ("T1 FM6 ICE BELL"): on top of the spyglass. */
    private volatile String sound;

    private volatile Fm1Port link;
    /** The tab name of this app's own FM-1 ("FM-1 1 · SLOOP"), for the MIDI list. */
    private volatile String linkLabel;
    /** Test builds only (adb: am start ... --ez grid true): a moving grid, like DARK-1's, with no FM-1. */
    private volatile boolean testGrid;
    private volatile long opened;
    private volatile boolean lost, running;
    /** The FM-1 answered Charles Vestal's mirror (Fm1Base: fm1-base firmware with mirror = true): keep it on. */
    private volatile boolean baseOn;
    /** Big Knobs and Key Lights (Panel): the strip and the knobs under the FM-1's screen, and their buttons. */
    private Panel.PanelView panelView, knobsView;
    private Button knobsButton, lightsButton, staleButton;
    /** When this link's screen first came (0: not yet): a screen with no Key Lights 5 s later is the older,
     *  screen-only Big Screen. staleBox says so, in the strip's place. */
    private volatile long screenSince;
    private LinearLayout staleBox;
    private boolean knobsOn, lightsOn;
    /** The Lookout turned the Lights strip on (an FM-1 and no MIDI keyboard: its keys light up as they're played); off again when a keyboard comes. */
    private boolean lightsAuto;
    /** Which link thread is the live one: leaving and coming back quickly mustn't leave two fighting over the FM-1. */
    private volatile int linkGen;
    /** Playing on behind another app: no screen asked for (the FM-1 stops sending 3 s after the last hello). */
    private volatile boolean behind;
    /** Other FM-1s plugged in at the same time (Extra), each linked and shown; the app's own link is the one picked. */
    private final java.util.List<Extra> extras = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** The FM-1 picked on its tab: the link opens it first. */
    private volatile int preferId = -1;
    /** Every FM-1's screen at once; and the lock (Big Knobs and Key Lights work every FM-1 at once). */
    private volatile boolean sideBySide, locked;
    // A Contour ShuttleXpress / ShuttlePRO as a knob remote (Shuttle.java; the desktop app's shuttle.rs): the knob it
    // turns (0..7, NAMES), the ring's position, its buttons' press times, speech, the big label
    private Shuttle shuttle;
    private int shKnob = 2, shRing = 0, shMaster = 512, shTurned = 0, shTurnedKnob = -1;
    private long shTurnedAt = 0;
    private final long[] shDown = new long[6];
    private final boolean[] shHeld = new boolean[6];
    private boolean shSpeak = true;
    private android.speech.tts.TextToSpeech tts;
    private TextView shLabel;
    private static final String[] SH_NAMES = {"SELECT", "ALGORITHM", "KNOB 1", "KNOB 2", "KNOB 3", "KNOB 4", "PRESETS", "MASTER"};
    private LinearLayout unitsRow;
    private String unitsShown = "";
    private float touchX, touchY;
    /** Side by side: each screen's place and whose it is (null: the one picked), for a tap to pick it. */
    private final java.util.List<android.graphics.RectF> cells = new java.util.ArrayList<>();
    private final java.util.List<Extra> cellOwners = new java.util.ArrayList<>();
    private boolean drawnLinked;
    private volatile Installer installer;
    private volatile boolean keysChanged;
    private final Played played = new Played();
    /** The MIDI connections, in pairs as in MIDI Spyglass (null without Android's MIDI service), and the pair shown. */
    private Inputs inputs;
    private int current;
    /** Something was plugged in: look for the FM-1 at once. */
    private volatile boolean rescan;
    private Glass glass;
    /** The keyboard on the screen (no MIDI keyboard here), and the flash that says something new was plugged in. */
    private VirtualKeys virtualKeys;
    /** The keyboard's own controls beside the FM-1's screen, and (straight USB) the open one's. */
    private ControlsView controlsView;
    private volatile Controls usbControls;
    /** When the FM-1's PLAY was last seen lit: it blinks on each beat while it plays. */
    private volatile long playLit;
    /** Straight USB: a MiniLab 3 was there at the last look. */
    private boolean miniLabHere, labGone;
    private LinearLayout flashBox;
    private TextView flashTitle, flashName, flashNote;
    private long startedAt;
    /** An FM-1 plugged into USB that isn't linked: another app (the Lab, MIDI Bridge…) has it open. */
    private volatile boolean fm1Busy;
    private boolean drawnBusy;
    /** Flashes waiting their turn (two things plugged in at once: each gets its full time). */
    private final java.util.ArrayDeque<String[]> flashes = new java.util.ArrayDeque<>();
    private final Runnable flashOff = () -> {
        if (flashBox == null) return;
        flashBox.setVisibility(View.GONE);
        String[] next = flashes.poll();
        if (next != null) flash(next[0], next[1], next[2]);
    };
    private volatile String build; // the Big Screen build the FM-1 runs (its updater's answer)
    private String bundled = "";   // the build this app installs
    private volatile MidiDevice ble; // held open while the FM-1 is used over Bluetooth
    private volatile boolean bleOpening, bleScanning;
    private volatile long bleTriedAt;
    /** The user disconnected Bluetooth here: don't reconnect until they say so. */
    private volatile boolean bleOff;
    /** An FM-1 that Android lists over Bluetooth while this app isn't the one using it (another app has it). */
    private volatile String bleOther;
    /** The Bluetooth radio link to the FM-1 is up (not just Android trying to reach it). */
    private volatile boolean bleLinked;
    private Button btButton, wifiButton;
    /** Macros (Macros.java): one tap does many presses; the one running, and the family the user picked when the
     *  FM-1 didn't say what it runs (SHRUB often doesn't). */
    private Button macrosButton;
    /** Chords (ChordsPanel): the chord helper, as the desktop's Chords panel; the MIDI file waiting to be saved. */
    private Button chordsButton;
    private byte[] chordsFile;
    private Macros.Run macroRun;
    /** The bug button and the debugger in the Big Screen's place (Debug.java). */
    private Cards.BugButton bug;
    private FrameLayout debugView;
    /** The Slot Editor (SlotsPage.java): its button under the bug, and its page over the whole window. */
    private Cards.SlotsButton slotsButton;
    private volatile SlotsPage slotsPage;
    private ViewGroup underPage;
    private TextView debugLine, debugReport, debugLog;
    private final Runnable debugTick = new Runnable() {
        @Override public void run() {
            if (debugView == null || debugView.getVisibility() != View.VISIBLE) return;
            debugLine.setText(Debug.line());
            debugReport.setText(Debug.report());
            debugLog.setText(Debug.log());
            if (debugLog.getParent() instanceof android.widget.ScrollView) {
                android.widget.ScrollView sv = (android.widget.ScrollView) debugLog.getParent();
                sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));   // (the newest message in sight)
            }
            main.postDelayed(this, 1000);
        }
    };
    private String macroFamilyPick;
    /** A SHRUB page was seen on the screen (ShrubPages): SHRUB is on, though it never says so. */
    private volatile boolean shrubSeen;
    private final Runnable shrubLook = new Runnable() {
        @Override public void run() {
            int[] px = null;
            synchronized (MainActivity.this) {
                if (link != null && lastScreen != 0) px = pixels.clone();
            }
            if (px != null && ShrubPages.button(px) >= 0) shrubSeen = true;
            if (link == null) {
                shrubSeen = false;
                shrubKnobs.forget();
            } else if (px != null && shrubKnobsOn()) {
                shrubKnobs.look(px, android.os.SystemClock.uptimeMillis());
            }
            main.postDelayed(this, 2000);
        }
    };

    // ---- SHRUB's big knobs at once (ShrubKnobs) ----
    private final ShrubKnobs shrubKnobs = new ShrubKnobs();
    /** SHRUB, or a firmware that doesn't say what it is, on the one FM-1 the knobs go to. */
    private boolean shrubKnobsOn() {
        return link != null && !baseOn && (shrubSeen || firmware == null) && !(locked && !extras.isEmpty());
    }
    private int[] picture() {
        synchronized (this) {
            return lastScreen == 0 ? null : pixels.clone();
        }
    }
    /** A knob turned by hand (Big Knobs, the Shuttle, the picture): a turn of KNOB 1 to 4 on a SHRUB page we know goes as the
     *  knob's own CC, and shows at once. */
    private void turnPanel(byte[] m) {
        if (m.length == 8 && m[4] == 4 && shrubKnobsOn()) {
            int[] px = picture();
            byte[] cc = px == null ? null : shrubKnobs.instead(px, m, android.os.SystemClock.uptimeMillis());
            if (screen != null) screen.invalidate();
            if (cc != null) {
                Fm1Port l = link;
                try {
                    if (l != null) l.send(cc);
                } catch (IOException e) {
                    lost = true;
                }
                return;
            }
        }
        sendPanel(m);
    }

    private Codec.Look look = Codec.Look.COLOR;
    private boolean confirming, full;
    private String shown = "";

    private ScreenView screen;
    /** Speak the screen (Speak.java): the FM-1's screen read out loud, for blind and low-vision players. */
    private Speak speakScreen;
    private Button speakButton;
    private LinearLayout bar, panel;
    /** The bar's four cards (the new look, as the desktop's 1.4.0) and its two rows (the second only when narrow). */
    private Cards.Card cardScreen, cardSound, cardFm1, cardHelp;
    private final LinearLayout[] barRows = new LinearLayout[2];
    private android.widget.HorizontalScrollView unitsScroll;
    private Button languageButton;
    /** The figure button and its choice: the FM-1's screen alone, as big as it goes (simple), or the whole app. */
    private Cards.FigureButton figure;
    private boolean simple;
    private FrameLayout stage;
    private ScrollView panelScroll;
    private Button spyglassButton, fullButton, staleGet, staleClose;   // (kept to relabel them when the language changes)
    private TextView staleText;
    private Button lookButton, keysButton, updateButton, mirrorButton, smoothButton, voiceButton, showMirror, mellotronButton;
    /** The built-in Mellotron while it's on: the FM-1's keys play it, out of this device's own sound. */
    private Mellotron mellotron;
    /** The FM-1's screen shows; and with the jaggies taken off (off: exactly as it sends it). */
    private boolean mirrorOn = true, smoothOn = true;
    private TextView title;
    private TextView stepText;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        mm = (MidiManager) getSystemService(Context.MIDI_SERVICE); // (null where Android has no MIDI service)
        um = (android.hardware.usb.UsbManager) getSystemService(Context.USB_SERVICE);
        prefs = getSharedPreferences("mirror", MODE_PRIVATE);
        I18n.set(prefs.getString("language", "auto"));   // the app's words: the device's language, or the one picked
        shSpeak = prefs.getBoolean("voice", false);         // the Voice button: off until turned on
        try {
            look = Codec.Look.valueOf(prefs.getString("look", "COLOR"));
        } catch (IllegalArgumentException ignored) {
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        // the bar, as on the wooden Big Screen (the desktop's 1.4.0): four cards, Screen, Sound, FM-1 and Language and
        // help, each with its name in gold; four across when wide, two rows of two when narrow (fitBar), at the bottom
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(Cards.LID_BG);
        bar.setPadding(dp(8), dp(2), dp(8), dp(2));   // (thin: with the cards the bar is no taller than the old one-row bar)
        cardScreen = new Cards.Card(this, "Screen", dp(1));
        cardSound = new Cards.Card(this, "Sound", dp(1));
        cardFm1 = new Cards.Card(this, "FM-1", dp(1));
        cardHelp = new Cards.Card(this, "Language and help", dp(1));
        for (int i = 0; i < 2; i++) {
            barRows[i] = new LinearLayout(this);
            barRows[i].setOrientation(LinearLayout.HORIZONTAL);
            bar.addView(barRows[i], new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        title = text("FM-1 Big Screen", 15, Cards.PILL_INK);   // what the FM-1 runs, first in the FM-1 card
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(4), 0, dp(4), 0);
        cardFm1.flow.addView(title, new ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        clampLight = clampLightView(16);                  // Volume Clamping on: a red light, always on the first row
        clampLight.setOnClickListener(v -> chooseClamp());
        cardFm1.flow.addView(clampLight);
        updateButton = button(tr("Update FM-1"), v -> confirmUpdate());
        updateButton.setVisibility(View.GONE);
        cardFm1.flow.addView(updateButton);
        bleOff = prefs.getBoolean("bleOff", false);
        if (!prefs.getString("wifiName", "").isEmpty()) // (the FM-1 over Wi-Fi, joined before: Android joins it again when it is on)
            Fm1Wifi.join(this, prefs.getString("wifiName", ""), prefs.getString("wifiPassword", ""));
        btButton = button("BT", v -> manageBle());
        btButton.setVisibility(View.GONE);
        moreItems.add(btButton);
        wifiButton = button("Wi-Fi", v -> {
            Fm1Port l = link;
            if (l != null && l.wifi != null && Fm1Wifi.pairAsk) { // (the code box again, after Not now)
                pairSentAt = 0;
                if (pairDialog == null) askPairCode(l.wifi);
            } else askWifi();
        });
        wifiButton.setVisibility(View.GONE);
        cardFm1.flow.addView(wifiButton);
        macrosButton = button(tr("Macros"), v -> macrosMenu());   // one tap does many presses (as the desktop's Macros panel)
        macrosButton.setContentDescription(tr("Macros: one tap does many presses"));
        cardFm1.flow.addView(macrosButton);
        chordsButton = button(tr("Chords"), v -> chordsMenu());   // the chords of any key, a progression, MIDI file (as the desktop's)
        chordsButton.setContentDescription(tr("Chords: the chords of any key, played on the FM-1"));
        cardFm1.flow.addView(chordsButton);
        try {
            bundled = Codec.buildId(new String(asset("FM1_BIG_SCREEN_V14.build-identity.json")));
        } catch (IOException ignored) {
        }
        mirrorOn = prefs.getBoolean("mirror", true);
        smoothOn = true;                                  // always on at start (the button turns it off until the app closes)
        keysButton = button("MIDI", v -> chooseMidi());
        labelsOf.put(keysButton, new String[] {"MIDI: Keystation 49"}); // (a longer name is cut short)
        moreItems.add(keysButton);
        mirrorButton = button("", v -> setMirror(!mirrorOn));
        labelsOf.put(mirrorButton, new String[] {"Mirror"});
        moreItems.add(mirrorButton);
        smoothButton = button("", v -> toggleSmooth());
        labelsOf.put(smoothButton, new String[] {"Smooth"});
        moreItems.add(smoothButton);
        speakButton = button(tr("Speak"), v -> toggleSpeak()); // reads the FM-1's screen out loud (V; R: all of it again)
        speakButton.setContentDescription(tr("Speak the screen"));
        setSwitch(speakButton, false);
        moreItems.add(speakButton);
        speakScreen = new Speak(speakButton, new Speak.Screen() {
            @Override
            public int[] pixels() {
                int[] test = Speak.testScreen(MainActivity.this); // the ".demo" build only: a saved screen to read
                if (test != null) return test;
                synchronized (MainActivity.this) {
                    return lastScreen == 0 ? null : pixels.clone();
                }
            }

            @Override
            public long painted() {
                synchronized (MainActivity.this) {
                    return lastScreen;
                }
            }
        }, this::speak);
        // on again if it was on when the app last closed (a moment later, once the voice is ready)
        if (prefs.getBoolean("speak", false)) speakButton.postDelayed(() -> { if (!speakScreen.on) toggleSpeak(); }, 1500);
        voiceButton = button(tr("Voice"), v -> toggleVoice());     // says what the Shuttle does out loud (off by default)
        labelsOf.put(voiceButton, new String[] {"Voice"});
        setSwitch(voiceButton, shSpeak);
        voiceButton.setVisibility(View.GONE);                   // shown only while a ShuttleXpress is plugged in
        moreItems.add(voiceButton);
        mellotronButton = button("", v -> soundMenu());          // one Sound menu (as the desktop's, 1.3.26)
        mellotronButton.setOnLongClickListener(v -> {
            soundMenu();
            return true;
        });
        Rich.pick = prefs.getInt("richPick", -1) < 0 ? null : prefs.getInt("richPick", -1);
        cardSound.flow.addView(mellotronButton);
        birdsButton = button(tr("Upload bird song"), v -> { if (Birds.packInstalled(this)) pickBird(); else downloadBirds(); });   // BIG SCREEN BIRDS OF THE WORLD: the bird pack, then YOUR BIRD
        birdsButton.setVisibility(View.GONE);
        moreItems.add(birdsButton);
        // Two lights, stacked: what you hear. Lit (green) = you hear it; tap one to switch it (remembered).
        fm1WithMellotron = prefs.getBoolean("fm1WithMellotron", true);
        lights = new LinearLayout(this);
        lights.setOrientation(LinearLayout.HORIZONTAL);
        lights.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout pair = new LinearLayout(this);
        pair.setOrientation(LinearLayout.VERTICAL);
        Sweeten.on = prefs.getBoolean("sweeten", false);
        Juno.mix = prefs.getFloat("junoMix", 1f);
        fm1Light = light("FM-1", v -> {
            if (mellotronSound.isEmpty()) {
                Toast.makeText(this, tr("You hear the FM-1. While the Mellotron is on, tap this for both sounds or only the Mellotron."), Toast.LENGTH_SHORT).show();
                return;
            }
            fm1WithMellotron = !fm1WithMellotron;
            prefs.edit().putBoolean("fm1WithMellotron", fm1WithMellotron).apply();
            applyFm1Light();
        });
        melLight = light("Mellotron", v -> {
            if (mellotronSound.isEmpty()) nextMellotron();
            else setMellotron("");
        });
        pair.addView(fm1Light);
        pair.addView(melLight);
        lights.addView(pair);
        // Sweeten: the Mellotron as a good stereo makes it (warmth and air, saturation, stereo width, a small room)
        sweetLight = light(tr("Sweeten"), v -> {
            Sweeten.on = !Sweeten.on;
            prefs.edit().putBoolean("sweeten", Sweeten.on).apply();
            showLight(sweetLight, Sweeten.on);
        });
        lights.addView(sweetLight);
        // (the FM-1 / Mellotron lights and Sweeten: in the Sound menu now, "Hear the FM-1 too" and "Sweeten")
        // (1.6.8 remembered just on / off: on was the flute)
        setMellotron(prefs.getString("mellotronSound", prefs.getBoolean("mellotron", false) ? "flute" : ""));
        Demo.startIfDebug(this, played.keys);
        knobsOn = prefs.getBoolean("knobs", false);
        lightsOn = prefs.getBoolean("lights", false);
        knobsButton = button("", v -> {
            knobsOn = !knobsOn;
            prefs.edit().putBoolean("knobs", knobsOn).apply();
            showPanel();
        });
        labelsOf.put(knobsButton, new String[] {"Knobs"});
        staleButton = button(tr("Get Knobs and Lights \u203A"), v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MAKE_BIG_SCREEN))));
        staleButton.setVisibility(View.GONE);
        cardFm1.flow.addView(staleButton);
        cardFm1.flow.addView(knobsButton);
        lightsButton = button("", v -> {
            lightsOn = !lightsOn;
            lightsAuto = false; // (yours now: the Lookout leaves it alone)
            prefs.edit().putBoolean("lights", lightsOn).apply();
            showPanel();
        });
        labelsOf.put(lightsButton, new String[] {"Lights"});
        cardFm1.flow.addView(lightsButton);
        muteButton = button(tr("Mute FM-1"), v -> muteClicked());
        labelsOf.put(muteButton, new String[] {"Mute FM-1", "FM-1 muted"});
        cardFm1.flow.addView(muteButton);
        clampButton = button(trf("Volume clamping: {}", VolClamp.name(VolClamp.OFF)), v -> chooseClamp());   // only with a firmware that has it
        labelsOf.put(clampButton, new String[] {"Volume clamping: 95%"});
        clampButton.setVisibility(View.GONE);
        moreItems.add(clampButton);
        spyglassButton = button(tr("Spyglass"), v -> setGlass(glass == null));
        setSwitch(spyglassButton, false);
        cardScreen.flow.addView(spyglassButton);
        lookButton = button(tr(look.label), v -> nextLook());
        lookButton.setOnLongClickListener(v -> {      // long press: the look and the Language (as the desktop's Look menu)
            lookMenu();
            return true;
        });
        lookButton.setAccessibilityDelegate(new View.AccessibilityDelegate() {   // TalkBack: "double-tap and hold to …"
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK, tr("Screen colors and language")));
            }
        });
        moreItems.add(lookButton);
        fullButton = button(tr("Full screen"), v -> setFull(true));
        cardScreen.flow.addView(fullButton);
        // the app's language: first in its card, in gold, where it's easy to find (as the desktop's)
        languageButton = button(languageName(), v -> languageMenu());
        languageButton.setContentDescription(tr("Language"));
        cardHelp.flow.addView(languageButton, 0);
        // fewer, bigger buttons on the bar (the user's eyes); the rest behind More…, last in Language and help
        moreButton = button(tr("More\u2026"), v -> showMore());
        moreButton.setContentDescription(tr("More buttons"));
        cardHelp.flow.addView(moreButton);
        for (Cards.Card k : cards()) for (int i = 0; i < k.flow.getChildCount(); i++)
            if (k.flow.getChildAt(i) instanceof Button) newLook((Button) k.flow.getChildAt(i));
        moreList = new LinearLayout(this);
        moreList.setOrientation(LinearLayout.VERTICAL);
        moreList.setPadding(dp(16), dp(16), dp(16), dp(16));
        moreList.setBackgroundColor(Cards.LID_BG);
        moreVersion = text(versionLine(), 24, Cards.GOLD);   // which version this is, first in More… (testers need it)
        moreVersion.setTypeface(Typeface.DEFAULT_BOLD);
        moreVersion.setPadding(dp(4), 0, dp(4), dp(10));
        moreList.addView(moreVersion);
        for (Button b : moreItems) {
            newLook(b);
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
            b.setMinHeight(dp(60));
            b.setMinimumHeight(dp(60));
            b.setPadding(dp(20), dp(8), dp(20), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(6), 0, dp(6));
            moreList.addView(b, lp);
        }
        languageButton.setTextColor(Cards.ink(Cards.PILL_ON, Cards.DARK_INK));
        staleButton.setBackground(buttonLook(0xffffd21f, 0xffb89600));   // (the way to Knobs and Lights: yellow, as the desktop's)
        staleButton.setTextColor(Color.BLACK);
        updateButton.setBackground(buttonLook());
        updateButton.setTextColor(ProLook.buttonText());
        sideBySide = prefs.getBoolean("sideBySide", false);
        locked = prefs.getBoolean("locked", false);
        unitsRow = new LinearLayout(this);               // several FM-1s: a tab each, Side by side, the lock
        unitsRow.setOrientation(LinearLayout.HORIZONTAL);
        unitsRow.setGravity(Gravity.CENTER_VERTICAL);
        unitsRow.setPadding(dp(12), 0, dp(12), dp(4));
        unitsRow.setVisibility(View.GONE);
        android.widget.HorizontalScrollView unitsScroll = new android.widget.HorizontalScrollView(this);
        unitsScroll.addView(unitsRow);
        unitsScroll.setBackgroundColor(Cards.LID_BG);
        this.unitsScroll = unitsScroll;
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) bar.post(this::fitBar);
        });
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> bar.post(this::fitBar));   // (a button shown or hidden)

        stage = new FrameLayout(this);
        screen = new ScreenView(this);
        if (getPackageName().endsWith(".demo") && getIntent().getBooleanExtra("grid", false)) startTestGrid();
        screen.setOnTouchListener((v, e) -> {
            touchX = e.getX();
            touchY = e.getY();
            return screen.knobTouch(e);
        });
        screen.setOnClickListener(v -> {
            if (sideBySideNow()) {
                for (int i = 0; i < cells.size(); i++)
                    if (cells.get(i).contains(touchX, touchY)) {
                        Extra e = cellOwners.get(i);
                        if (e != null) pick(e);
                        return;
                    }
                return;
            }
            setFull(!full);
        });
        stage.addView(screen, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Always a way back on the hidden mirror's black screen.
        showMirror = button(tr("Show mirror"), v -> setMirror(true));
        stage.addView(showMirror, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER_HORIZONTAL | android.view.Gravity.BOTTOM));
        clampBadge = clampLightView(20);                  // the red light in full screen (no bar), top left, always in sight
        clampBadge.setBackgroundColor(0xcc000000);
        FrameLayout.LayoutParams cbl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        cbl.setMargins(dp(8), dp(8), 0, 0);
        stage.addView(clampBadge, cbl);
        showMirrors();
        panelScroll = new ScrollView(this);
        panelScroll.setBackgroundColor(BG);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(24), dp(16), dp(24), dp(24));
        panelScroll.addView(panel);
        stage.addView(panelScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        // No MIDI keyboard (and no FM-1 with its own keys): a keyboard on the screen, so nobody waits for one
        virtualKeys = new VirtualKeys(this, m -> {
            played.keys.feed(m, 0, m.length);
            if (inputs != null) inputs.virtual(route(), m);
        });
        virtualKeys.setPadding(dp(16), dp(8), dp(16), dp(16));
        virtualKeys.setVisibility(View.GONE);
        stage.addView(virtualKeys, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, android.view.Gravity.BOTTOM));
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int want = Math.max(dp(110), (b - t) * 3 / 10);
            if (virtualKeys.getLayoutParams().height != want) {
                virtualKeys.getLayoutParams().height = want;
                virtualKeys.post(virtualKeys::requestLayout);
            }
        });
        flashBox = new LinearLayout(this);
        flashBox.setOrientation(LinearLayout.VERTICAL);
        flashBox.setGravity(android.view.Gravity.CENTER);
        flashBox.setBackgroundColor(0xf0000000);
        flashBox.setVisibility(View.GONE);
        flashTitle = text("", 44, 0xffffd60a);
        flashTitle.setGravity(android.view.Gravity.CENTER);
        flashName = text("", 34, TEXT);
        flashName.setGravity(android.view.Gravity.CENTER);
        flashNote = text("", 22, DIM);
        flashNote.setGravity(android.view.Gravity.CENTER);
        flashBox.addView(flashTitle);
        flashBox.addView(flashName);
        flashBox.addView(flashNote);
        stage.addView(flashBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Big Knobs over the screen's empty sides (they take no room from it); Key Lights, a slim strip under it
        knobsView = new Panel.PanelView(this, this::turnPanel);
        knobsView.asOverlay();
        stage.addView(knobsView, stage.indexOfChild(screen) + 1, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        controlsView = new ControlsView(this, new ControlsView.Out() {
            @Override
            public void send(byte[] m) {
                if (inputs != null) inputs.virtual(route(), m);
                else toFm1(m, 0);
            }

            @Override
            public void transport(String b) {
                MainActivity.this.transport(b);
            }
        });
        controlsView.setVisibility(View.GONE);
        stage.addView(controlsView, stage.indexOfChild(knobsView) + 1, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panelView = new Panel.PanelView(this, this::turnPanel) {
            @Override
            protected void onDraw(android.graphics.Canvas c) {
                setPlayed(Panel.playedKeys(played.keysDown()));
                super.onDraw(c);
                if (getVisibility() == View.VISIBLE) postInvalidateDelayed(60); // the notes being played, in blue
            }
        };
        panelView.asStrip();
        root.addView(panelView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        // the older Big Screen (screen only): in the strip's place, the way to its new version
        staleBox = new LinearLayout(this);
        staleBox.setOrientation(LinearLayout.HORIZONTAL);
        // (on a phone held upright the button goes under the words: beside it they stood in a column a few letters wide,
        // so tall that the FM-1's screen had no room left)
        LinearLayout say = new LinearLayout(this) {
            @Override
            protected void onMeasure(int w, int h) {
                boolean narrow = MeasureSpec.getSize(w) < dp(560);
                if (narrow != (getOrientation() == VERTICAL)) {
                    setOrientation(narrow ? VERTICAL : HORIZONTAL);
                    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) staleText.getLayoutParams();
                    p.width = narrow ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
                    p.weight = narrow ? 0 : 1;
                }
                super.onMeasure(w, h);
            }
        };
        say.setGravity(Gravity.CENTER_VERTICAL);
        staleBox.setGravity(Gravity.CENTER_VERTICAL);
        staleBox.setBackgroundColor(0xff121212);
        staleBox.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView st = staleText = text(tr("No Big Knobs or Key Lights yet: this firmware needs its new version."), 18, 0xffffd21f);
        st.setTypeface(Typeface.DEFAULT_BOLD);
        say.addView(st, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        say.addView(staleGet = button(tr("Get it at aikellogg.com \u203A"), v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MAKE_BIG_SCREEN)))));
        staleGet.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);       // (one line on a phone, in every language)
        staleGet.setPadding(dp(10), dp(10), dp(10), dp(10));
        ((LinearLayout.LayoutParams) staleGet.getLayoutParams()).setMargins(0, dp(6), 0, dp(6));
        staleBox.addView(say, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        staleBox.addView(staleClose = button("\u2715", v -> {   // closed for this firmware; the bar's button still leads there
            prefs.edit().putString("staleClosed", firmwareNow()).apply();
            showPanel();
        }));
        staleClose.setMinWidth(dp(56));
        staleClose.setMinimumWidth(dp(56));
        staleClose.setContentDescription(tr("Close"));
        staleBox.setVisibility(View.GONE);
        root.addView(staleBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(unitsScroll);                    // the FM-1s' tabs, then the bar, at the bottom (as the desktop's)
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // the figure button, top right of the big screen: the FM-1's screen alone, or the whole app (remembered)
        figure = new Cards.FigureButton(this, dp(1));
        figure.setOnClickListener(v -> setSimple(!simple));
        simple = prefs.getBoolean("simpleView", false);
        figure.setSimple(simple, false);
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        fl.setMargins(0, dp(10), dp(10), 0);
        stage.addView(figure, stage.indexOfChild(flashBox), fl);   // (under the Lookout's flash, over the rest)
        main.postDelayed(shrubLook, 2000);               // SHRUB known by its pages (for its macros)
        bug = new Cards.BugButton(this, dp(1));          // the bug, under the figure: the debugger
        bug.setOnClickListener(v -> openDebugger());
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        bl.setMargins(0, dp(64), dp(10), 0);
        stage.addView(bug, stage.indexOfChild(flashBox), bl);
        slotsButton = new Cards.SlotsButton(this, dp(1), false);   // under the bug: the Slot Editor (SLOOP's sample slots)
        slotsButton.setOnClickListener(v -> openSlots());
        FrameLayout.LayoutParams sbl = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        sbl.setMargins(0, dp(118), dp(10), 0);
        if (Slots.NATIVE) stage.addView(slotsButton, stage.indexOfChild(flashBox), sbl);
        applyView();
        showPanel();
        // A TV crops the picture's edges (overscan): keep the FM-1's screen, and its bottom row, inside the safe area.
        tv = getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK);
        if (tv)
            root.setPadding(dp(24), dp(12), dp(24), dp(40));
        setContentView(root);
        startShuttle();                               // a Contour ShuttleXpress on USB, if there is one (Shuttle.java)
        wakeBar();
        if (prefs.getBoolean("glass", false)) setGlass(true);
        // Android 13+: ask once to show "FM-1 Big Screen is on" (and its Quit) while it plays on in the background.
        if (android.os.Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotify", false)
                && !getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 9);
        }

        if (mm != null) {
            mm.registerDeviceCallback(new MidiManager.DeviceCallback() {
                @Override
                public void onDeviceAdded(MidiDeviceInfo info) {
                    rescan = true; // (the FM-1 at once, not at the next look)
                }

                @Override
                public void onDeviceRemoved(MidiDeviceInfo info) {
                    if (info == null) { rescan = true; return; } // (some tablets send none: look again instead of crashing)
                    Fm1Port l = link;
                    if (l != null && l.info != null && l.info.getId() == info.getId()) lost = true;
                    for (Extra e : extras) if (e.info != null && e.info.getId() == info.getId()) e.lost = true;
                    MidiDevice b = ble;
                    if (b != null && b.getInfo() != null && b.getInfo().getId() == info.getId()) dropBle();
                }
            }, Fm1Port.callbacks());
            inputs = new Inputs(mm, () -> runOnUiThread(this::showPair));
            inputs.onNewSynth = this::newSynth;
            inputs.onNewKeyboard = n -> {
                if (Controls.isMiniLab(n)) {
                    prefs.edit().remove("minilab_off").apply();      // just plugged in: that's the one to play
                    takeMiniLab(true);
                }
                flash(tr("New MIDI keyboard found"), shortName(n), tr("It plays now"));
            };
            loadRoutes();
            pianoIfWanted();
            current = prefs.getInt("current", 0);
            takeMiniLab(false);
        }
    }

    /** A MiniLab 3 plays the FM-1 by itself, unless it was unticked in MIDI (until it's plugged in again). */
    private void takeMiniLab(boolean fresh) {
        if (inputs == null || prefs.getBoolean("minilab_off", false)) return;
        for (String n : inputs.froms()) {
            if (!Controls.isMiniLab(n)) continue;
            int at = -1;
            for (int i = 0; i < inputs.routes.size(); i++) if (n.equals(inputs.inputOf(inputs.routes.get(i)))) at = i;
            if (at < 0) {
                Inputs.Route r = new Inputs.Route();
                r.from = n;
                r.to.add(Inputs.FM1);
                inputs.routes.add(r);
                at = inputs.routes.size() - 1;
            } else if (!fresh) return;
            current = at;
            inputs.touched = n;
            saveRoutes();
            inputs.apply();
            return;
        }
    }

    /** The controls of the keyboard touched last (or the pair shown), beside the FM-1's screen; Big Knobs has the sides when it's on. */
    private void showControls() {
        Controls c = null;
        if (link != null && mirrorOn && installer == null && !sideBySideNow() && !simpleNow() && knobsView.getVisibility() != View.VISIBLE) {
            if (inputs == null) c = usbControls;
            else {
                if (inputs.touched != null) c = inputs.controls(inputs.touched);
                Inputs.Route r = route();
                String in = c != null || r == null ? null : inputs.inputOf(r);
                if (in != null) c = inputs.controls(in);
            }
        }
        controlsView.show(c, glass);
    }

    private final Runnable controlsTick = new Runnable() {
        @Override
        public void run() {
            showControls();
            main.postDelayed(this, controlsView.getVisibility() == View.VISIBLE ? 50 : 500);
        }
    };

    /** Stop, Play or Rec touched beside the screen. The FM-1's PLAY starts and stops (2.5 s: a beat at 24 BPM). */
    private void transport(String b) {
        final int PLAY = 12, REC = 13;
        boolean playing = System.currentTimeMillis() - playLit < 2500;
        if (b.equals("Play") ? playing : b.equals("Stop") && !playing) return;
        if (!b.equals("Rec")) playLit = playing ? 0 : System.currentTimeMillis();
        int id = b.equals("Rec") ? REC : PLAY;
        sendPanel(Panel.press(id, true));
        main.postDelayed(() -> sendPanel(Panel.press(id, false)), 250);
    }

    private void seeLights(Panel.Lights l) {
        if (l != null && (l.btns & 1 << 12) != 0) playLit = System.currentTimeMillis();
    }

    @Override
    protected void onStart() {
        super.onStart();
        behind = false;
        startedAt = System.currentTimeMillis();
        Background.stop(this);
        if (!running) { // (still running when it played on in the background)
            running = true;
            if (inputs != null) inputs.start(); // the keyboards, FM-1 or not: the show goes on
            final int gen = ++linkGen;
            Thread t = new Thread(() -> keepLinked(gen), "FM-1 link");
            t.setDaemon(true);
            t.start();
        }
        main.removeCallbacks(tick);
        main.post(tick);
        main.removeCallbacks(controlsTick);
        main.post(controlsTick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        main.removeCallbacks(controlsTick);
        main.removeCallbacks(tick);
        // Another app on screen (flowkey, say), on a tablet, phone or TV, with an FM-1 here: keep playing it from the
        // keyboard; the notification keeps Android from closing the app. With no FM-1, or Back pressed: let go.
        if (link != null && !isFinishing()) {
            // Only the keyboard to the FM-1: no screen, no recording its sound (less for the tablet and the FM-1 to do,
            // and the FM-1's USB sound is left alone while another app plays through it).
            behind = true;
            if (glass != null) glass.quiet();
            Background.start(this);
            return;
        }
        letGo();
    }

    // On a TV the bar hides after a few quiet seconds (its room kept, so nothing moves; Full screen gives the FM-1's
    // screen the whole height). Any remote button brings it back; that press only shows the bar, it doesn't also press a button.
    private static final long BAR_SECONDS = 5;
    private boolean tv, barAsleep, swallowUp;
    private View barFocus;
    private final Runnable sleepBar = () -> {
        if (full || barAsleep || panelScroll.getVisibility() == View.VISIBLE || simpleNow()) return;   // (the simple view: no bar to hide)
        View f = getCurrentFocus();
        barFocus = f != null && inBar(f) ? f : null;
        barAsleep = true;
        if (bar.getVisibility() == View.VISIBLE) bar.setVisibility(View.INVISIBLE); // (its room kept: the FM-1's screen doesn't change size when it comes and goes)
    };

    /** A view in the bar's cards. */
    private boolean inBar(View v) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == bar) return true;
        return false;
    }

    /** The remote was used: show the bar (if it slept) and start counting again. */
    private void wakeBar() {
        if (!tv) return;
        main.removeCallbacks(sleepBar);
        if (barAsleep) {
            barAsleep = false;
            if (bar.getVisibility() == View.INVISIBLE) bar.setVisibility(View.VISIBLE);
            if (barFocus != null) barFocus.requestFocus();
        }
        main.postDelayed(sleepBar, BAR_SECONDS * 1000);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        // a computer keyboard: V turns Speak the screen on and off, R reads the whole screen again (as on the desktop)
        if (e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && !e.isCtrlPressed()
                && !(getCurrentFocus() instanceof android.widget.EditText)) {
            if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_V) { toggleSpeak(); return true; }
            if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_R && speakScreen != null && speakScreen.on) { speakScreen.again(); return true; }
        }
        SlotsPage page = slotsPage;
        if (page != null && page.getVisibility() == View.VISIBLE) {
            int k = e.getKeyCode();
            boolean arrow = k >= android.view.KeyEvent.KEYCODE_DPAD_UP && k <= android.view.KeyEvent.KEYCODE_DPAD_CENTER;
            if (arrow && page.findFocus() == null) {         // (opened with a tap: the first arrow lands on the page)
                if (e.getAction() == android.view.KeyEvent.ACTION_DOWN) page.land();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
        if (tv && !full) {
            int k = e.getKeyCode();
            boolean remote = k == android.view.KeyEvent.KEYCODE_DPAD_UP || k == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                    || k == android.view.KeyEvent.KEYCODE_DPAD_LEFT || k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                    || k == android.view.KeyEvent.KEYCODE_DPAD_CENTER || k == android.view.KeyEvent.KEYCODE_ENTER
                    || k == android.view.KeyEvent.KEYCODE_MENU;
            if (remote && e.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                boolean wasAsleep = barAsleep;
                wakeBar();
                if (wasAsleep) {
                    swallowUp = true;
                    return true;
                }
            } else if (remote && e.getAction() == android.view.KeyEvent.ACTION_UP && swallowUp) {
                swallowUp = false;
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onDestroy() {
        if (slotsPage != null) slotsPage.close();
        super.onDestroy();
        Juno.stop();
        if (shuttle != null) shuttle.close();
        if (speakScreen != null) speakScreen.close();
        if (tts != null) tts.shutdown();
        main.removeCallbacks(sleepBar);
        letGo();
        Background.stop(this);
        if (mellotron != null) mellotron.stop();
    }

    /** The notification's Quit: close the app. */
    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (Background.QUIT.equals(intent.getAction())) {
            letGo();
            Background.stop(this);
            finishAndRemoveTask();
        }
    }

    private void letGo() {
        if (!running) return;
        running = false; // the link thread lets go of the FM-1
        if (inputs != null) inputs.stop();
    }

    // ---- the link: open the FM-1, keep saying hello, ask what it is

    /** On a thread of its own: opening waits for Android, and the FM-1 stops sending 3 s after the last hello. */
    /** All notes off in the sounds of this device: the built-in AIK Piano and the Mellotron. */
    private void silenceHere() {
        byte[] off = new byte[48];
        for (int ch = 0; ch < 16; ch++) {
            off[ch * 3] = (byte) (0xb0 | ch);
            off[ch * 3 + 1] = 123;
        }
        Inputs in = inputs;
        if (in != null && in.synth != null) in.synth.midi(off);
        Mellotron mel = Mellotron.active;
        if (mel != null) mel.allOff();
    }

    private void keepLinked(int gen) {
        long lookedAt = 0, helloAt = 0, keysLookedAt = 0, otherAt = 0, baseAt = 0, extrasAt = 0;
        boolean askedIdentity = false, askedBuild = false, askedInfo = false, baseFirst = true;
        // Big Screen version 2 first (whole frames, less to send); version 1 if the firmware doesn't answer.
        BigScreen2.Asker asker = new BigScreen2.Asker();
        int baseAsked = 0;
        final long[] baseAskAt = {1000, 5000, 6000}; // ms after opening: clear of the questions at 2, 3 and 4 s
        Fm1Port told = null;
        boolean downSent = false; // the FM-1 turned down (CC 11) on this link
        Fm1Port heldBy = null; // the link notes went to last time round
        while (running && gen == linkGen) {
            if (link != heldBy) {
                // The FM-1 came or went (a restart over Wi-Fi, a cable): the keys' notes change places between it and
                // the sounds here, so a note started on one would wait for its release on the other: all off, both.
                heldBy = link;
                silenceHere();
                if (heldBy != null) Keys.silence(heldBy);
            }
            if (rescan) {
                rescan = false;
                lookedAt = 0;
            }
            Fm1Port l = link;
            if (l != null && l.usb != null && !l.usb.present(um)) lost = true; // (straight USB: unplugged)
            if (l != null && l.wifi != null && !l.wifi.present()) lost = true; // (Wi-Fi: off the FM-1's network)
            if (l != null && (lost || installing())) {
                link = null;
                unmute(l);
                l.close();
                l = null;
            }
            // Disconnected by the user: let go of the FM-1 over Bluetooth (USB stays).
            if (bleOff && (ble != null || (l != null && Ble.isBluetooth(l.info)))) {
                if (l != null && Ble.isBluetooth(l.info)) {
                    link = null;
                    unmute(l);
                    l.close();
                    l = null;
                }
                dropBle();
            }
            long now = System.currentTimeMillis();
            if (mm != null && now - otherAt >= 2000) {
                otherAt = now;
                bleOther = otherBle(l);
                bleLinked = (ble != null || (l != null && Ble.isBluetooth(l.info)))
                        && Ble.linked(this, prefs.getString("bleAddress", ""));
            }
            // Plugged in while on Bluetooth: USB is much faster, so move over.
            if (l != null && Ble.isBluetooth(l.info) && now - lookedAt >= 2000 && usbFm1()) {
                lookedAt = now;
                link = null;
                unmute(l);
                l.close();
                l = null;
                dropBle();
            }
            // Plugged in while on Wi-Fi (Wi-Fi was picked before the cable showed up): USB always wins, so move over.
            if (l != null && l.wifi != null && now - lookedAt >= 2000 && usbFm1()) {
                lookedAt = now - 2000; // (open the cable on this same pass)
                link = null;
                unmute(l);
                l.close();
                l = null;
            }
            // Not plugged in: open the FM-1 found over Bluetooth before (every 10 s while it isn't there).
            if (mm != null && l == null && !bleOff && !installing() && ble == null && !bleOpening && now - bleTriedAt >= 10000 && !usbFm1()) {
                bleTriedAt = now;
                String address = prefs.getString("bleAddress", "");
                if (!address.isEmpty() && Ble.allowed(this)) {
                    bleOpening = true;
                    Ble.open(this, mm, address, d -> {
                        if (running && d != null) ble = d;
                        else closeQuietly(d);
                        bleOpening = false;
                    });
                }
            }
            if (l == null && !installing() && now - lookedAt >= 2000) {
                lookedAt = now;
                l = openFm1();
                if (l == null && !usbFm1() && extras.isEmpty())
                    l = Fm1Port.openWifi(this, this::onMessage); // (no cable, no Bluetooth: the FM-1's own Wi-Fi)
                if (l == null && !extras.isEmpty()) {
                    // the one picked went and the others are all extras: the first of them becomes the one picked
                    Extra e = extras.remove(0);
                    preferId = e.info.getId();
                    e.close();
                    lookedAt = now - 1500;
                    main.post(this::showUnits);
                }
                if (l != null) {
                    final boolean birdsFw = l.name != null && l.name.toUpperCase(java.util.Locale.US).contains("BIRDS");
                    Birds.active = birdsFw;
                    main.post(() -> { birdsButton.setText(tr(Birds.packInstalled(this) ? "Upload bird song" : "Get bird pack")); birdsButton.setVisibility(birdsFw ? View.VISIBLE : View.GONE); });
                    synchronized (this) {
                        lastScreen = 0;
                        identity = null;
                        firmware = null;
                    }
                    firmwareChecked = false;
                    setSound(null);
                    lost = false;
                    opened = System.currentTimeMillis();
                    askedIdentity = askedBuild = askedInfo = false;
                    asker = new BigScreen2.Asker();
                    baseOn = false;
                    Fm1Base.panel.clear(); // a new link: its lights and remote found again
                    mute.clear();
                    ownMuted = false;
                    if (muteOwed >= 0) {               // it went while muted: its sound back
                        try {
                            l.send(Panel.master(muteOwed));
                            muteOwed = -1;
                        } catch (IOException e) {
                            lost = true;
                        }
                    }
                    screenSince = 0;
                    volClamp = VolClamp.UNKNOWN;   // (asked again once its screen comes)
                    clampAsked = 0;
                    clampAskedAt = 0;
                    main.post(this::showClamp);
                    Fm1Base.lights = null;
                    panelView.setLights(null);
                    baseAsked = 0;
                    baseFirst = true;
                    helloAt = 0;
                    downSent = false;
                    link = l;
                }
            }
            if (l != null && !fm1Down && fm1UpOnce) {
                fm1UpOnce = false;
                downSent = true; // (so it's sent below)
            }
            if (l != null && fm1Down != downSent) {
                try {
                    l.send(fm1Volume(!fm1Down));
                    downSent = fm1Down;
                } catch (IOException e) {
                    lost = true;
                }
            }
            if (l != null) {
                try {
                    if (behind) {
                        asker.wantAll(); // the whole screen again when it's back on screen
                    } else if (now - helloAt >= asker.every(HELLO_EVERY)) {
                        helloAt = now;
                        // The whole screen the first time: someone else may be keeping the mirror on.
                        l.send(asker.next(v2Answers));
                    }
                    // One question at a time: the FM-1's updater drops a second one sent straight after.
                    if (!askedIdentity && now - opened > 2000) {
                        askedIdentity = true;
                        l.send(Codec.frame(17, new byte[0]));
                    }
                    if (!askedBuild && now - opened > 3000) {
                        askedBuild = true;
                        l.send(Codec.frame(49, new byte[0]));
                    }
                    if (!askedInfo && now - opened > 4000) {
                        askedInfo = true;
                        l.send(Codec.ASK_INFO);
                    }
                    // Volume Clamping: asked of our Big Screen builds once the screen comes, 5 times 2 s apart, then
                    // never (a firmware without it doesn't answer and gets no control)
                    if (volClamp == VolClamp.UNKNOWN && !baseOn && screenSince != 0 && clampAsked < 5 && now - clampAskedAt >= 2000) {
                        clampAsked++;
                        clampAskedAt = now;
                        l.send(VolClamp.ASK);
                    }
                    // Charles Vestal's mirror (fm1-base firmware): asked three times; once it answers, kept on every
                    // 2 s (it stops after 6), and the whole screen again when the app comes back to the front.
                    if (baseOn) {
                        byte[] next = Fm1Base.panel.next(); // Big Knobs' turns still waiting for the last answer
                        if (next != null) l.send(next);
                        if (behind) {
                            baseFirst = true;
                        } else if (now - baseAt >= 2000) {
                            baseAt = now;
                            l.send(Fm1Base.request(baseFirst ? 2 : 1));
                            baseFirst = false;
                        }
                    } else if (!behind && baseAsked < baseAskAt.length && now - opened > baseAskAt[baseAsked]) {
                        baseAsked++;
                        l.send(Fm1Base.request(2));
                    }
                } catch (IOException e) {
                    lost = true;
                }
            }
            // Every other FM-1 plugged in: linked and listening (every 2 s)
            if (mm != null && now - extrasAt >= 2000) {
                extrasAt = now;
                keepExtras(l);
            }
            // The pairs (Inputs) hear about the FM-1 coming and going: "FM-1" under TO plays it through this link.
            if (l != told) {
                if (told == null && l != null && System.currentTimeMillis() - startedAt > 4000)
                    main.post(() -> flash(tr("New hardware synth found"), "FM-1", tr("Its screen shows here, and your keyboard plays it")));
                told = l;
                final Fm1Port now1 = l;
                main.post(() -> {
                    if (inputs != null) inputs.setFm1(now1 == null || now1.info == null ? -1 : now1.info.getId(), now1 == null ? null : this::toFm1);
                });
            }
            // Without Android's MIDI service (a Google TV box): the keyboard straight over USB, while the FM-1 is here.
            boolean again = keysChanged;
            if (again) {
                keysChanged = false;
                keysLookedAt = 0;
            }
            UsbMidi uk = usbKeys;
            if (uk != null && (l == null || again || !uk.present(um))) {
                usbKeys = null;
                usbControls = null;
                uk.close();
                if (l != null) Keys.silence(l);
                uk = null;
            }
            if (mm == null && l != null && uk == null && now - keysLookedAt >= 2000) {
                keysLookedAt = now;
                usbKeys = openUsbKeys(l);
            }
            sleep(100);
        }
        UsbMidi uk = usbKeys;
        usbKeys = null;
        if (uk != null) uk.close();
        for (Extra e : extras) e.close();
        extras.clear();
        main.post(this::showUnits);
        Fm1Port l = link;
        link = null;
        if (l != null) {
            unmute(l);
            if (downSent) {
                try {
                    l.send(fm1Volume(true)); // leaving: the FM-1's own sound back up
                } catch (IOException ignored) {
                }
            }
            l.close();
        }
        dropBle();
    }

    // ---- several FM-1s at once

    /** A device's name in the MIDI menu, with the firmware an FM-1 says it runs when its USB name says another one (a
     *  firmware built from Felucca or HYP-1 keeps that name on USB): "RedtailWorks HYP-1 FM-1 (USB) · DARK-1". */
    private String shownName(String from) {
        for (Extra e : extras) {
            if (e.info == null || !Inputs.name(e.info).equals(from)) continue;
            String fw = e.firmware != null ? Codec.firmwareName(e.firmware, e.identity) : null;
            if (fw == null || fw.isEmpty()) {
                String tab = Inputs.LABELS.get(from);     // its tab's name ("FM-1 2"), to match it with the tabs
                return tab == null ? from : from + " \u00B7 " + tab;
            }
            String[] w = fw.trim().split("\\s+");
            String shortFw = w.length > 1 && !w[1].matches("[vV]?[0-9].*") ? w[0] + " " + w[1] : w[0];
            return from.toUpperCase(java.util.Locale.US).contains(w[0].toUpperCase(java.util.Locale.US)) ? from : from + " \u00B7 " + shortFw;
        }
        return from;
    }

    private boolean heldByExtra(MidiDeviceInfo info) {
        for (Extra e : extras) if (e.info.getId() == info.getId()) return true;
        return false;
    }

    /** The other FM-1s on USB: each opened as an Extra (once the app's own link has its one); gone ones let go. */
    private void keepExtras(Fm1Port l) {
        boolean changed = false;
        for (Extra e : extras)
            if (e.lost) {
                extras.remove(e);
                e.close();
                changed = true;
            }
        if (l != null && l.info != null && !installing()) {
            for (MidiDeviceInfo i : Fm1Port.candidates(mm, false)) {
                if (Ble.isBluetooth(i) || i.getId() == l.info.getId() || heldByExtra(i)) continue;
                Extra e = Extra.open(mm, i, () -> { if (sideBySide) screen.postInvalidateOnAnimation(); }, () -> behind);
                if (e != null) {
                    extras.add(e);
                    changed = true;
                }
            }
        }
        // the tabs again when an FM-1 came or went, or said what it runs
        StringBuilder sig = new StringBuilder(String.valueOf(l == null ? "" : l.name)).append(firmware).append(identity);
        for (Extra e : extras) sig.append('|').append(e.info.getId()).append(e.firmware).append(e.identity);
        if (changed || !sig.toString().equals(unitsShown)) {
            unitsShown = sig.toString();
            main.post(this::showUnits);
        }
    }

    /** Works with this FM-1 from now on (its tab, or its screen side by side): the app's own link moves over to it. */
    private void pick(Extra e) {
        if (!extras.remove(e)) return;
        unmute(link);                                // (Mute FM-1 is for the one picked: heard again when let go)
        preferId = e.info.getId();
        Keys.silence(link);                          // no note left hanging on the one let go
        new Thread(() -> {
            e.close();
            lost = true;                             // the link thread opens the one picked (the other becomes an extra)
            rescan = true;
        }, "FM-1 pick").start();
        showUnits();
    }

    private boolean sideBySideNow() {
        return (sideBySide || simpleNow()) && !extras.isEmpty() && mirrorOn;   // (the simple view, several FM-1s: their screens in a grid, as the desktop's)
    }

    /** A tab's name: "FM-1 2 · SHRUB". */
    private static String unitName(int n, String firmware, String identity) {
        String w = firmware != null ? firmware : identity;
        if (w != null) {
            String[] parts = w.trim().split("\\s+");
            w = parts.length > 1 ? parts[0] + " " + parts[1] : parts[0];
        }
        return w == null || w.isEmpty() ? "FM-1 " + n : "FM-1 " + n + " \u00B7 " + w;
    }

    /** The row of tabs (only with two or more FM-1s): the one picked yellow; Side by side; the lock. */
    private void showUnits() {
        unitsRow.removeAllViews();
        if (extras.isEmpty()) {
            unitsRow.setVisibility(View.GONE);
            screen.invalidate();
            return;
        }
        unitsRow.setVisibility(View.VISIBLE);
        java.util.List<Extra> order = new java.util.ArrayList<>(extras);
        order.sort((a, b) -> Integer.compare(a.info.getId(), b.info.getId()));
        Fm1Port l = link;
        int mine = l != null && l.info != null ? l.info.getId() : -1;
        int n = 1;
        boolean placed = false;
        for (int k = 0; k <= order.size(); k++) {
            Extra e = k < order.size() ? order.get(k) : null;
            if (!placed && (e == null || e.info.getId() > mine)) {
                placed = true;
                String f, id;
                synchronized (this) {
                    f = firmware;
                    id = identity;
                }
                String un = unitName(n++, f, id);
                linkLabel = un;
                unitsRow.addView(unitTab(un, true, null));
            }
            if (e != null) {
                String un = unitName(n++, e.firmware, e.identity);
                if (e.info != null) Inputs.LABELS.put(Inputs.name(e.info), un);
                unitsRow.addView(unitTab(un, false, e));
            }
        }
        Button sbs = button(tr("Side by side"), v -> {
            sideBySide = !sideBySide;
            prefs.edit().putBoolean("sideBySide", sideBySide).apply();
            for (Extra x : extras) x.changed = true;
            showUnits();
        });
        setSwitch(sbs, sideBySide);                      // (a switch: lit teal while on)
        switches.remove(sbs);                            // (made again each time: not one of the bar's)
        unitsRow.addView(sbs);
        Button lock = button(tr(locked ? "LOCKED: knobs move all" : "Unlocked: one FM-1"), v -> {
            locked = !locked;
            prefs.edit().putBoolean("locked", locked).apply();
            showUnits();
        });
        if (locked) {
            lock.setBackground(Cards.pill(dp(1), 0xffff9628, 0xffb86a10));
            lock.setTextColor(Cards.ink(Cards.DARK_INK, Cards.DARK_INK));
        } else greyOut(lock);
        unitsRow.addView(lock);
        screen.invalidate();
    }

    private Button unitTab(String name, boolean picked, Extra e) {
        Button b = button(name, v -> { if (e != null) pick(e); });
        if (!picked) greyOut(b);
        else {                                       // the one picked: lit yellow, dark words (as the desktop's tabs)
            b.setBackground(Cards.pill(dp(1), Cards.PILL_ON, Cards.PILL_ON));
            b.setTextColor(Cards.ink(Cards.DARK_INK, Cards.DARK_INK));
        }
        return b;
    }

    /** A tab not picked, the lock while unlocked: gray, light-gray words (the remote's focus still shows). */
    private void greyOut(Button b) {
        b.setBackground(Cards.pill(dp(1)));
        b.setTextColor(Cards.ink(Cards.PILL_INK, Cards.DARK_INK));
    }

    private void dropBle() {
        MidiDevice b = ble;
        ble = null;
        closeQuietly(b);
    }

    private static void closeQuietly(MidiDevice d) {
        try {
            if (d != null) d.close();
        } catch (IOException ignored) {
        }
    }

    /** The name of an FM-1 Android lists over Bluetooth that this app isn't using, or null. */
    private String otherBle(Fm1Port l) {
        MidiDevice mine = ble;
        for (MidiDeviceInfo i : Fm1Port.candidates(mm, true)) {
            if (!Ble.isBluetooth(i)) continue;
            if (l != null && l.info.getId() == i.getId()) continue;
            if (mine != null && mine.getInfo().getId() == i.getId()) continue;
            return Fm1Port.name(i);
        }
        return null;
    }

    /** An FM-1 on USB right now. */
    private boolean usbFm1() {
        for (MidiDeviceInfo i : Fm1Port.candidates(mm, true)) if (!Ble.isBluetooth(i)) return true;
        return false;
    }

    /** While the installer has the FM-1 to itself. */
    private boolean installing() {
        Installer ins = installer;
        return ins != null && !ins.progress.done && ins.progress.error == null;
    }

    /**
     * An FM-1 that names itself first (Open firmware), then one that doesn't (the original), then
     * anything else that might be one (a "USB MIDI" name may as well be a keyboard's interface).
     */
    private Fm1Port openFm1() {
        if (mm == null) return openUsbFm1();
        List<MidiDeviceInfo> all = Fm1Port.candidates(mm, true);
        all.sort((a, b) -> Integer.compare(a.getId() == preferId ? -1 : rank(a), b.getId() == preferId ? -1 : rank(b)));
        for (MidiDeviceInfo info : all) {
            if (bleOff && Ble.isBluetooth(info)) continue;
            if (heldByExtra(info)) continue;
            Fm1Port p = Fm1Port.open(mm, info, this::onMessage, played.fm1);
            if (p != null) return p;
        }
        return null;
    }

    // ---- straight over USB, where Android has no MIDI service (an onn Google TV box): see UsbMidi

    /** The FM-1 among the USB MIDI devices, opened straight over USB; asks for USB permission the first time. */
    private Fm1Port openUsbFm1() {
        for (android.hardware.usb.UsbDevice d : UsbMidi.devices(um)) {
            if (!Codec.isFm1(UsbMidi.name(d))) continue;
            if (!um.hasPermission(d)) {
                askUsb(d);
                continue;
            }
            Fm1Port p = Fm1Port.openUsb(um, d, this::onMessage, played.fm1);
            if (p != null) return p;
        }
        return null;
    }

    /** The keyboard over straight USB ("" any, "-" none, else its name), playing the FM-1 through `l` like Keys. */
    private UsbMidi openUsbKeys(Fm1Port l) {
        String from = prefs.getString("keys", "");
        // a MiniLab 3 is taken by itself, unless another was picked while it was there (until it's plugged in again)
        String lab = null;
        for (android.hardware.usb.UsbDevice d : UsbMidi.devices(um)) if (Controls.isMiniLab(UsbMidi.name(d))) lab = UsbMidi.name(d);
        if (lab != null && !miniLabHere && labGone) prefs.edit().remove("minilab_off").apply();
        miniLabHere = lab != null;
        labGone |= lab == null;
        if (lab != null && !prefs.getBoolean("minilab_off", false)) from = lab;
        if (from.equals("-")) return null;
        for (android.hardware.usb.UsbDevice d : UsbMidi.devices(um)) {
            if (l.usb != null && d.getDeviceId() == l.usb.device.getDeviceId()) continue;
            String n = UsbMidi.name(d);
            if (from.isEmpty() ? Codec.isFm1(n) && !n.toLowerCase().contains("key") : !n.equals(from)) continue;
            if (!um.hasPermission(d)) {
                askUsb(d);
                continue;
            }
            int channel = keysChannel();
            Keys.Filter filter = new Keys.Filter();
            Controls ctl = new Controls(n);
            Controls.Stream shown = ctl.new Stream(false);
            UsbMidi m = UsbMidi.open(um, d, (data, offset, count) -> {
                shown.feed(data, offset, count);
                byte[] pass = filter.pass(data, offset, count, channel);
                if (pass.length == 0) return;
                played.keys.feed(pass, 0, pass.length);
                // the Mellotron on: the keyboard plays it, and its notes stay off the FM-1
                Mellotron mel = Mellotron.active;
                byte[] toFm1 = pass;
                if (mel != null) {
                    mel.keys(pass, 0, pass.length);
                    toFm1 = Mellotron.withoutNotes(pass);
                    if (toFm1.length == 0) return;
                }
                try {
                    l.send(toFm1);
                } catch (IOException ignored) {
                    // the FM-1 went: the link notices
                }
            });
            if (m != null) {
                usbControls = ctl;
                return m;
            }
        }
        return null;
    }

    /** Asks Android for permission to use a USB device (a dialog, answered with the remote); again after 15 s. */
    private void askUsb(android.hardware.usb.UsbDevice d) {
        long now = System.currentTimeMillis();
        Long at = usbAsked.get(d.getDeviceId());
        if (at != null && now - at < 15000) return;
        usbAsked.put(d.getDeviceId(), now);
        android.content.Intent i = new android.content.Intent("com.pfkellogg.fm1mirror.USB_PERMISSION").setPackage(getPackageName());
        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(this, d.getDeviceId(), i, android.app.PendingIntent.FLAG_MUTABLE);
        runOnUiThread(() -> um.requestPermission(d, pi));
    }

    /** USB before Bluetooth; by name within each. */
    private static int rank(MidiDeviceInfo i) {
        String n = Fm1Port.name(i).toLowerCase();
        return (Ble.isBluetooth(i) ? 10 : 0) + (n.contains("fm1") || n.contains("fm-1") ? 0 : n.contains("composite") ? 1 : 2);
    }

    // ---- the keyboard: "" any keyboard plugged in, "-" none, or a device's name

    private MidiDeviceInfo wantedKeys(MidiDeviceInfo fm1) {
        String from = prefs.getString("keys", "");
        if (from.equals("-")) return null;
        for (MidiDeviceInfo i : Keys.sources(mm, fm1))
            if (from.isEmpty() ? Keys.plugged(i) : Fm1Port.name(i).equals(from)) return i;
        return null;
    }

    private void pickKeys() {
        Fm1Port l = link;
        List<String> names = new ArrayList<>();
        if (mm != null) {
            for (MidiDeviceInfo i : Keys.sources(mm, l == null ? null : l.info))
                if (!names.contains(Fm1Port.name(i))) names.add(Fm1Port.name(i));   // (one device listed twice by Android: once)
        } else {
            for (android.hardware.usb.UsbDevice d : UsbMidi.devices(um))
                if ((l == null || l.usb == null || d.getDeviceId() != l.usb.device.getDeviceId()) && !names.contains(UsbMidi.name(d)))
                    names.add(UsbMidi.name(d));
        }
        List<String> items = new ArrayList<>();
        items.add(tr("Any keyboard plugged in"));
        items.addAll(names);
        items.add(tr("None"));
        int ch = keysChannel();
        items.add(trf("Channel: {} (tap to change)", ch == 0 ? tr("as they come") : String.valueOf(ch)));
        int none = items.size() - 2, channels = items.size() - 1;
        dialog()
                .setTitle(tr("Play the FM-1 from"))
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    if (which == channels) {
                        pickChannel();
                        return;
                    }
                    String pick = which == 0 ? "" : which == none ? "-" : names.get(which - 1);
                    boolean other = false;       // another one, with a MiniLab 3 here: it isn't taken by itself then
                    for (String n : names) other |= Controls.isMiniLab(n) && !Controls.isMiniLab(pick);
                    prefs.edit().putString("keys", pick).putBoolean("minilab_off", other).apply();
                    keysChanged = true;
                })
                .show();
    }

    // ---- the MIDI connections, in pairs (as MIDI Spyglass): a keyboard (FROM) and what it plays (TO, the FM-1 first)

    /** The MIDI button and a tap on the spyglass (on a TV: OK): the connections; without a MIDI service, the keyboard. */
    private void chooseMidi() {
        if (inputs == null) pickKeys();
        else chooseInputs();
    }

    /** What "FM-1" under TO plays: on the channel set here (1 by default, where the FM-1 listens). */
    private void toFm1(byte[] m, int track) {
        Fm1Port l = link;
        if (l == null) return;
        int ch = track > 0 ? track : keysChannel();   // (a keyboard's own track: its channel)
        for (int i = 0; i < m.length; i++) {
            int b = m[i] & 0xff;
            if (ch > 0 && b >= 0x80 && b < 0xf0) m[i] = (byte) ((b & 0xf0) | (ch - 1));
        }
        try {
            l.send(m);
        } catch (IOException e) {
            lost = true;
        }
    }

    private void loadRoutes() {
        inputs.routes.clear();
        try {
            org.json.JSONArray a = new org.json.JSONArray(prefs.getString("routes", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                Inputs.Route r = new Inputs.Route();
                r.from = o.optString("from", "");
                r.track = o.optInt("track", 0);
                org.json.JSONArray to = o.optJSONArray("to");
                if (to != null) for (int k = 0; k < to.length(); k++) r.to.add(to.getString(k));
                inputs.routes.add(r);
            }
        } catch (org.json.JSONException ignored) {
        }
        if (!prefs.contains("routes")) {
            // (from Keys: its keyboard, "" any, playing the FM-1; "-" none)
            String from = prefs.getString("keys", "");
            if (!from.equals("-")) {
                Inputs.Route r = new Inputs.Route();
                r.from = from;
                r.to.add(Inputs.FM1);
                inputs.routes.add(r);
            }
        }
    }

    private void saveRoutes() {
        org.json.JSONArray a = new org.json.JSONArray();
        for (Inputs.Route r : inputs.routes) {
            org.json.JSONObject o = new org.json.JSONObject();
            try {
                o.put("from", r.from);
                o.put("to", new org.json.JSONArray(r.to));
                if (r.track > 0) o.put("track", r.track);
            } catch (org.json.JSONException ignored) {
            }
            a.put(o);
        }
        prefs.edit().putString("routes", a.toString()).putInt("current", current).apply();
    }

    private Inputs.Route route() {
        if (inputs == null || inputs.routes.isEmpty()) return null;
        if (current >= inputs.routes.size()) current = 0;
        // A pair whose keyboard isn't plugged in shows nothing: follow one whose keyboard is (keyboards swapped).
        if (inputs.inputOf(inputs.routes.get(current)) == null)
            for (int i = 0; i < inputs.routes.size(); i++)
                if (inputs.inputOf(inputs.routes.get(i)) != null) {
                    current = i;
                    break;
                }
        return inputs.routes.get(current);
    }

    private void nextPair() {
        if (inputs == null || inputs.routes.size() < 2) return;
        current = (current + 1) % inputs.routes.size();
        saveRoutes();
        showPair();
    }

    /**
     * The spyglass shows the pair: its keyboard's notes, in the header its name (with several pairs) and what it plays.
     * No keyboard yet: the FM-1's own keys. Never a "waiting": what isn't there is simply left out.
     */
    private void showPair() {
        showKeys();
        if (glass == null) return;
        if (inputs == null) {
            glass.showPair(played, null, true, false);
            return;
        }
        Inputs.Route r = route();
        String in = r == null ? null : inputs.inputOf(r);
        boolean many = inputs.routes.size() > 1;
        boolean fm1 = r == null || r.to.contains(Inputs.FM1) || (inputs.routes.size() == 1 && r.to.isEmpty());
        Played p = in == null ? null : inputs.played(in);
        // The header says whose with several pairs, and "Piano" when the built-in piano plays (not the FM-1).
        String name = many && in != null ? shortName(in) : null;
        // the AIK Piano playing (picked, or by itself with no synth here): the header's synth line says so, with its flavor
        boolean piano = r != null && ((r.to.contains(Inputs.PIANO) && !r.to.contains(Inputs.FM1))
                || (link == null && inputs.playingTo(r).equals(java.util.Collections.singletonList(Inputs.PIANO))));
        if (r == null && link == null && inputs.synth != null) piano = true;
        // the header's first line: the keyboard playing
        String kb = in != null ? shortName(in) : link != null ? tr("FM-1's own keys") : virtualKeys != null && virtualKeys.getVisibility() == View.VISIBLE ? tr("Keyboard on the screen") : null;
        glass.setHeader(kb, piano ? "AIK Piano \u00b7 " + tr(Synth.SHORT[Synth.tuning]) : null);
        name = null;   // (the keyboard is the first line now)
        glass.showPair(p != null ? p : played, name, fm1, many);
        glass.setIdle(tr("play a note"));
        glass.setAlert(null, null);
    }

    /** "Keystation 49 MK3 (USB)" is "Keystation 49 MK3". */
    private static String shortName(String n) {
        int i = n.indexOf(" (");
        return i > 0 ? n.substring(0, i) : n;
    }

    /** The connections: each keyboard (FROM) with a tick box; ticked, the devices it plays (TO) under it. */
    private void chooseInputs() {
        List<String> froms = inputs.froms();
        for (Inputs.Route r : inputs.routes) if (r.from.isEmpty() && !froms.isEmpty()) r.from = froms.get(0);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(20), dp(10), dp(20), 0);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        fillMidi(list);
        AlertDialog.Builder b = dialog()
                .setTitle(tr("MIDI: keyboards, each with what it plays"))
                .setView(scroll)
                .setPositiveButton(tr("Done"), null);
        if (glass != null) {
            b.setNeutralButton(tr(glass.wave() ? "Hide waveform" : "Show waveform"), (d, w) -> glass.setWave(!glass.wave()));
            b.setNegativeButton(tr(glass.soundOn() ? "Hide sound name" : "Show sound name"), (d, w) -> glass.setSoundOn(!glass.soundOn()));
        }
        b.show();
    }

    private void fillMidi(LinearLayout list) {
        list.removeAllViews();
        List<String> froms = inputs.froms(), tos = inputs.tos();
        if (froms.isEmpty()) {
            TextView t = new TextView(this);
            t.setText(tr("No MIDI keyboards right now. Plug one in, or pair a Bluetooth MIDI one in Android's settings: it shows here at once."));
            list.addView(t);
        }
        for (String from : froms) {
            Inputs.Route found = null;
            for (Inputs.Route r : inputs.routes) if (r.from.equals(from)) found = r;
            final Inputs.Route pair = found;
            android.widget.CheckBox f = new android.widget.CheckBox(this);
            f.setText(shownName(from));
            f.setTextSize(17);
            f.setChecked(pair != null);
            f.setOnCheckedChangeListener((x, on) -> {
                if (Controls.isMiniLab(from)) prefs.edit().putBoolean("minilab_off", !on).apply();
                if (on) inputs.touched = from;
                if (on) {
                    Inputs.Route r = new Inputs.Route();
                    r.from = from;
                    // (playing the FM-1 is what this app is for; but another FM-1 starts unticked: its own notes and
                    // sequencer would play this FM-1 by itself)
                    if (!Inputs.isFm1(from)) r.to.add(Inputs.FM1);
                    inputs.routes.add(r);
                    current = inputs.routes.size() - 1;
                } else {
                    inputs.routes.remove(pair);
                    if (current >= inputs.routes.size()) current = Math.max(0, inputs.routes.size() - 1);
                }
                midiChanged(list);
            });
            list.addView(f);
            if (pair == null) continue;
            list.addView(trackRow(pair, from, list));
            for (String to : tos) {
                if (to.equals(from)) continue;
                android.widget.CheckBox t = new android.widget.CheckBox(this);
                t.setText(to.equals(Inputs.FM1) ? tr("FM-1 (this app's FM-1)") + (extras.isEmpty() || linkLabel == null ? "" : " \u00B7 " + linkLabel)
                        : to.equals(Inputs.PIANO) ? tr("AIK Piano (built in: this device's speakers)") : shownName(to));
                t.setChecked(pair.to.contains(to));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = dp(28);
                t.setLayoutParams(lp);
                t.setOnCheckedChangeListener((x, on) -> {
                    if (on) pair.to.add(to);
                    else pair.to.remove(to);
                    midiChanged(list);
                });
                list.addView(t);
            }
        }
        // The AIK Piano's flavor: Regular, Stretched, or Rick's flavor (quarter-comma meantone)
        TextView tu = text(trf("AIK Piano: {}  (change)", tr(Synth.TUNINGS[Synth.tuning])), 15, TEXT);
        tu.setPadding(0, dp(12), 0, 0);
        tu.setFocusable(true);
        tu.setOnClickListener(v -> {
            Synth.tuning = (Synth.tuning + 1) % Synth.TUNINGS.length;
            prefs.edit().putInt("flavor", Synth.tuning).apply();
            fillMidi(list);
            showPair();
        });
        list.addView(tu);
        int ch = keysChannel();
        TextView c = text(trf("Channel to the FM-1: {}  (change)", ch == 0 ? tr("as they come") : String.valueOf(ch)), 15, TEXT);
        c.setPadding(0, dp(12), 0, dp(8));
        c.setFocusable(true);
        c.setOnClickListener(v -> pickChannel());
        list.addView(c);
    }

    /** A big notice over everything for a few seconds (and said aloud by TalkBack): something new was plugged in. */
    private void flash(String title, String name, String note) {
        if (flashBox == null) return;
        if (flashBox.getVisibility() == View.VISIBLE) {    // one at a time
            flashes.add(new String[] {title, name, note});
            return;
        }
        flashTitle.setText(title);
        flashName.setText(name);
        flashNote.setText(note);
        flashBox.setVisibility(View.VISIBLE);
        flashBox.bringToFront();
        flashBox.announceForAccessibility(title + ": " + name + ". " + note);
        main.removeCallbacks(flashOff);
        main.postDelayed(flashOff, 4000);
    }

    /** A hardware synth plugged into USB: every keyboard plays it from now on (it's ticked under TO), and the flash says so. */
    private void newSynth(String name) {
        if (inputs == null) return;
        if (inputs.routes.isEmpty()) {
            Inputs.Route r = new Inputs.Route();
            r.to.add(Inputs.FM1);
            inputs.routes.add(r);
        }
        for (Inputs.Route r : inputs.routes) r.to.add(name);
        saveRoutes();
        inputs.apply();
        flash(tr("New hardware synth found"), shortName(name), tr("Added: your keyboard plays it now (MIDI… to change)"));
    }

    /** An FM-1 and no MIDI keyboard: the Lights strip (the FM-1's keys, lit blue as they're played) comes on by itself. */
    private void autoLights() {
        boolean want = inputs != null && link != null && inputs.froms().isEmpty();
        if (want && !lightsOn) {
            lightsOn = true;
            lightsAuto = true;
            showPanel();
        } else if (!want && lightsAuto) {
            lightsOn = false;
            lightsAuto = false;
            showPanel();
        }
    }

    /** The keyboard on the screen shows while there's no MIDI keyboard and no FM-1 (whose own keys play). */
    private void showVirtualKeys() {
        if (virtualKeys == null) return;
        // (not on a TV: the remote can't play them, and the page that says what to do shows there instead)
        boolean want = !tv && inputs != null && link == null && installer == null && inputs.froms().isEmpty();
        int vis = want ? View.VISIBLE : View.GONE;
        if (virtualKeys.getVisibility() == vis) return;
        if (!want) virtualKeys.allOff();
        virtualKeys.setVisibility(vis);
        if (want) virtualKeys.bringToFront();
        showPair(); // (the spyglass's first line: "Keyboard on the screen", or the keyboard)
        if (flashBox != null && flashBox.getVisibility() == View.VISIBLE) flashBox.bringToFront();
    }

    /** The built-in AIK Piano: always ready, so with no hardware synth the keys play it at once (nobody waits). */
    private void pianoIfWanted() {
        Synth.tuning = Math.max(0, Math.min(Synth.TUNINGS.length - 1, prefs.getInt("flavor", 0)));
        if (inputs == null || inputs.synth != null) return;
        Synth s = new Synth();
        s.start(this);
        inputs.synth = s;
    }

    /** Under a keyboard ticked in the MIDI menu: its own sound, in big buttons (1 2 3 Dr: the FM-1's tracks; the
     *  app's own sound when one is picked), and where its sound comes from in plain words. Tap the lit one: off. */
    private View trackRow(Inputs.Route pair, String from, LinearLayout list) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(28);
        box.setLayoutParams(lp);
        String app = mellotronSound.isEmpty() ? "" : Mellotron.nameOf(mellotronSound.split(",")[0]);
        int t = pair.track;
        String says = t == Inputs.APP_SOUND ? trf("Its sound: {} (this device)", app)
                : t == 10 ? tr("Its sound: FM-1 drums")
                : t > 0 ? trf("Its sound: FM-1 track {}", String.valueOf(t))
                : tr("Its sound: as set below");
        box.addView(text(says, 15, 0xffecce8c));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        java.util.List<int[]> choices = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int c : new int[] {1, 2, 3, 10}) { choices.add(new int[] {c}); names.add(c == 10 ? "Dr" : String.valueOf(c)); }
        if (!app.isEmpty()) { choices.add(new int[] {Inputs.APP_SOUND}); names.add(app); }
        for (int i = 0; i < choices.size(); i++) {
            int c = choices.get(i)[0];
            android.widget.Button b = new android.widget.Button(this);
            b.setText(names.get(i));
            b.setAllCaps(false);
            b.setTextSize(17);
            boolean on = t == c;
            b.setBackgroundColor(on ? 0xff2a7fff : 0xff3a3a3a);
            b.setTextColor(0xffffffff);
            b.setContentDescription(c == 10 ? tr("FM-1 drums") : c == Inputs.APP_SOUND ? trf("{}, this device", app) : trf("FM-1 track {}", String.valueOf(c)));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            bl.rightMargin = dp(6);
            b.setLayoutParams(bl);
            b.setMinWidth(dp(52));
            b.setOnClickListener(v -> {
                pair.track = on ? 0 : c;
                applyFm1Light();
                midiChanged(list);
            });
            row.addView(b);
        }
        box.addView(row);
        return box;
    }

    private void midiChanged(LinearLayout list) {
        saveRoutes();
        pianoIfWanted();
        inputs.apply();
        list.post(() -> fillMidi(list));
    }

    /** The channel Keys sends on: 1 to 16, or 0 for as they come (an older "everything to channel 1" switch carries over). */
    private int keysChannel() {
        return prefs.getInt("keysChannel", prefs.getBoolean("keysToOne", true) ? 1 : 0);
    }

    private void pickChannel() {
        String[] items = new String[17];
        items[0] = tr("As they come (each note on its own channel)");
        for (int c = 1; c <= 16; c++)
            items[c] = c == 1 ? tr("Channel 1 (the FM-1's own: the usual one)") : trf("Channel {}", c);
        dialog()
                .setTitle(tr("Send the keyboard on"))
                .setSingleChoiceItems(items, keysChannel(), (d, which) -> {
                    prefs.edit().putInt("keysChannel", which).apply();
                    keysChanged = true;
                    d.dismiss();
                })
                .show();
    }

    /** The sound playing (null: not known), shown on top of the spyglass. */
    private void setSound(String name) {
        if (java.util.Objects.equals(name, sound)) return;
        sound = name; // (the spyglass reads it)
        if (speakScreen != null) speakScreen.sound(name);
        Rich.fm1Sound = name == null ? "" : name;                        // Rich's Auto follows it

    }

    /** The spyglass on or off; it stays as it was next time. */
    private void setGlass(boolean on) {
        prefs.edit().putBoolean("glass", on).apply();
        setSwitch(spyglassButton, on);
        if (on == (glass != null)) return;
        if (on) {
            // The FM-1's sound for the spyglass's waveform: Android calls any audio input the microphone.
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 8);
            glass = new Glass(this, prefs, this::chooseMidi, this::nextPair, () -> sound);
            stage.addView(glass);
            glass.setFocusable(true); // (a TV: the remote reaches it; OK opens the MIDI connections)
            if (figure != null) figure.bringToFront();   // (the figure button stays in sight)
            showPair();
            glassAside = true;                                  // (not before it's placed: then off the FM-1's screen)
            stage.post(() -> {
                if (glass == null) return;
                glass.place(stage.getWidth(), stage.getHeight());
                glassAside = false;
                glassAside();
            });
        } else {
            stage.removeView(glass);
            glass = null;
        }
    }

    /** The Keys button says what's playing the FM-1 now. */
    private void showKeys() {
        String s;
        if (inputs != null) {
            Inputs.Route r = route();
            String in = r == null ? null : inputs.inputOf(r);
            s = in != null ? "MIDI: " + shortName(in) : "MIDI…";
        } else {
            UsbMidi uk = usbKeys;
            String from = prefs.getString("keys", "");
            s = uk != null ? trf("Keys: {}", uk.name) : from.equals("-") ? tr("Keys: none") : tr("Keys…");
        }
        if (!s.contentEquals(keysButton.getText())) keysButton.setText(s);
    }


    /** Shows the version 2 frame (call holding this). */
    private void showV2() {
        v2.show(pixels);
        lastScreen = System.currentTimeMillis();
        if (screenSince == 0) screenSince = lastScreen;
        if (!changed) {
            changed = true;
            screen.postInvalidateOnAnimation();
        }
    }

    // ---- BIG SCREEN BIRDS OF THE WORLD (Birds.java): REAL recordings, and Upload bird song (YOUR BIRD)
    private Button birdsButton;
    /** Volume Clamping (VolClamp.java), once our SLOOP Big Screen build answered: OFF (0) or 10..99 %; UNKNOWN: no control. */
    private volatile int volClamp = VolClamp.UNKNOWN;
    private int clampAsked;
    private long clampAskedAt;
    private Button clampButton;
    private TextView clampLight, clampBadge;
    private static final int REQ_BIRD = 4711, REQ_SOUND = 4712, REQ_CHORDS_MIDI = 4713, REQ_CHORDS_AUDIO = 4714;
    /** Chords: the analyzer waiting for its music file, and a course waiting for the microphone */
    private java.util.function.Consumer<Uri> pickedAudio;
    private Runnable micGranted;
    /** A sound file made with Sample Maker (aikellogg.com/#/sample-maker) or any mellotron-<id>.zip. */
    private void pickSoundFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try { startActivityForResult(i, REQ_SOUND); } catch (Exception e) { birdsSay("This device has no file picker"); }
    }
    private void addSoundFile(Uri uri) {
        new Thread(() -> {
            String name = null;
            try (android.database.Cursor c = getContentResolver().query(uri, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Exception ignored) { }
            final String id = Sounds.idFromFileName(name);
            if (id == null) { birdsSay("That file has no sound name: use the file Sample Maker made"); return; }
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) {
                    out.write(buf, 0, r);
                    if (out.size() > (200 << 20)) throw new java.io.IOException("too big");
                }
                birdsSay("Adding " + id + "…");
                Sounds.installZip(this, id, out.toByteArray());
                main.post(() -> {
                    setMellotron(id);                            // play it straight away
                    android.widget.Toast.makeText(this, id + " is ready: pick it in the Sound menu", android.widget.Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                birdsSay("Couldn't add that sound (" + e.getMessage() + ")");
            }
        }, "Add sound").start();
    }
    private void pickBird() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        try { startActivityForResult(i, REQ_BIRD); } catch (Exception e) { birdsSay(tr("This device has no file picker")); }
    }
    private void birdsSay(String s) {
        main.post(() -> android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show());
    }
    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_CHORDS_AUDIO) {
            java.util.function.Consumer<Uri> got = pickedAudio;
            pickedAudio = null;
            if (result == RESULT_OK && data != null && data.getData() != null && got != null) got.accept(data.getData());
            return;
        }
        if (code == REQ_CHORDS_MIDI) {
            byte[] f = chordsFile;
            chordsFile = null;
            if (result == RESULT_OK && data != null && data.getData() != null && f != null) {
                try (java.io.OutputStream o = getContentResolver().openOutputStream(data.getData())) {
                    o.write(f);
                    Toast.makeText(this, tr("Saved the MIDI file"), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, tr("Couldn't save the MIDI file"), Toast.LENGTH_SHORT).show();
                }
            }
            return;
        }
        if (code == SlotsPage.REQ_FILE) {
            if (result == RESULT_OK && data != null && data.getData() != null && slotsPage != null) slotsPage.file(data.getData(), fileName(data.getData()));
            return;
        }
        if (code == REQ_SOUND && result == RESULT_OK && data != null && data.getData() != null) { addSoundFile(data.getData()); return; }
        if (code != REQ_BIRD || result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        new Thread(() -> {
            try {
                birdsSay(tr("Tracing your bird song…"));
                float[] x = Birds.decode(this, uri);
                Birds.Song song = Birds.trace(x);
                if (song == null) { birdsSay(tr("No bird song found in it (too quiet, or no whistles)")); return; }
                Birds.keep(this, x, song);
                String name = "Your Bird";
                String seg = uri.getLastPathSegment();
                if (seg != null) {
                    seg = seg.replaceAll(".*[/:]", "").replaceAll("\\.[A-Za-z0-9]+$", "").replace('_', ' ').replace('-', ' ');
                    if (!seg.isEmpty()) name = seg;
                }
                Fm1Port to = link;
                if (to == null) { birdsSay(tr("The FM-1 isn't connected")); return; }
                birdsSay(tr("Sending it to the FM-1…"));
                for (byte[] f : Birds.frames(song, name)) { to.send(f); Thread.sleep(25); }
            } catch (Exception e) {
                birdsSay(tr("Couldn't use that recording"));
            }
        }).start();
    }

    private void onMessage(byte[] m) {
        if (Debug.on) Debug.in(m, pixels);              // the bug button's debugger (only while it's open)
        SlotsPage sp = slotsPage;
        if (sp != null && sp.heard(m)) return;          // the Slot Editor's answers
        int bs = Birds.shownMsg(m);                   // Birds: the bird on show, for the spyglass
        if (bs >= 0) {
            Birds.setShown(bs);
            if (glass != null) glass.invalidate();
            return;
        }
        int rb = Birds.real(m);
        if (rb >= 0) {
            Birds.playReal(this, rb);
            return;
        }
        int st = Birds.reply(m);
        if (st >= 0) {
            birdsSay(tr(st == 0 ? "Saved on the FM-1: YOUR BIRD (OCT+ after #27)" : st == 1 ? "It didn't arrive whole: upload it again" : "The FM-1 couldn't save it"));
            return;
        }
        int vc = VolClamp.answer(m);                  // Volume Clamping: the answer, and again whenever it changes
        if (vc != VolClamp.UNKNOWN) {
            volClamp = vc;
            main.post(this::showClamp);
            return;
        }
        int pot = Mute.realMaster(m);                 // where the FM-1's MASTER knob is: turned by hand, it's heard again
        if (pot >= 0) {
            mute.real(pot);
            return;
        }
        Panel.Lights lit = Panel.lights(m);
        if (lit != null) {
            seeLights(lit);
            panelView.setLights(lit);
            return;
        }
        String name = Codec.sound(m);
        if (name != null) {
            setSound(name.isEmpty() ? null : name);
            return;
        }
        String info = Codec.firmwareInfo(m);
        if (info != null) {
            synchronized (this) {
                firmware = info;
            }
            return;
        }
        synchronized (this) {
            int got = v2.apply(m, System.currentTimeMillis());
            if (got == BigScreen2.INFO) {
                v2Answers++;
                return;
            }
            if (got == BigScreen2.FRAME) {
                showV2();
                return;
            }
            if (got == BigScreen2.PAINTED) {
                // no SYNC within 60 ms (the screen changes faster than it can be sent): show what came anyway
                if (v2.waitingSince != 0) screen.postDelayed(() -> { synchronized (MainActivity.this) { if (v2.overdue(System.currentTimeMillis())) showV2(); } }, BigScreen2.SHOW_AFTER + 5);
                return;
            }
        }
        synchronized (this) {
            if (Codec.apply(pixels, m)) {
                lastScreen = System.currentTimeMillis();
                if (screenSince == 0) screenSince = lastScreen;
                if (!changed) {
                    changed = true;
                    screen.postInvalidateOnAnimation();
                }
                return;
            }
        }
        synchronized (this) {
            int got = Fm1Base.apply(pixels, m); // Charles Vestal's mirror (fm1-base firmware)
            if (got == Fm1Base.HELLO) {
                baseOn = true;
                return;
            }
            if (got == Fm1Base.LIGHTS) {
                seeLights(Fm1Base.lights);
                panelView.setLights(Fm1Base.lights);
                return;
            }
            if (got == Fm1Base.ANSWERED) {
                Fm1Base.panel.answered();
                return;
            }
            if (got == Fm1Base.PAINTED) {
                lastScreen = System.currentTimeMillis();
                if (!changed) {
                    changed = true;
                    screen.postInvalidateOnAnimation();
                }
                return;
            }
        }
        Codec.Reply r = Codec.parse(m);
        if (r != null && r.command == 17 && Codec.identity(r.data) != null) {
            synchronized (this) {
                identity = Codec.identity(r.data);
            }
        }
        if (r != null && r.command == 49 && Codec.capability(r.data) != null) build = Codec.capability(r.data).build;
    }

    // ---- what to show

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            showKeys();
            update();
            showMute();
            showVirtualKeys();
            autoLights();
            if (flashBox.getVisibility() == View.VISIBLE && stage.getChildAt(stage.getChildCount() - 1) != flashBox) flashBox.bringToFront();
            boolean busy = false;
            if (link == null && mm != null && System.currentTimeMillis() - startedAt > 6000)
                for (MidiDeviceInfo i : mm.getDevices())
                    if (i.getType() == MidiDeviceInfo.TYPE_USB && Codec.isFm1(Inputs.name(i))) busy = true;
            fm1Busy = busy;
            if (busy != drawnBusy) {
                drawnBusy = busy;
                screen.invalidate();
            }
            showLink();
            if (stale() != drawnStale) showPanel(); // (the older Big Screen found, or a new link)
            checkNewFirmware();
            boolean linked = link != null;
            if (linked != drawnLinked) { // the "No FM-1 yet" line comes and goes
                drawnLinked = linked;
                showPair(); // (the spyglass says "AIK Piano" while it plays, the FM-1's sound when it's here)
                screen.invalidate();
            }
            main.postDelayed(this, 300);
        }
    };

    /** The screen, or (when there's no picture) what to do, step by step, in big type. */
    private void update() {
        Installer ins = installer;
        String need = ins != null ? installState(ins) : need();
        boolean picture = need == null;
        screen.setVisibility(picture ? View.VISIBLE : View.GONE);
        if (panelScroll.getVisibility() != (picture ? View.GONE : View.VISIBLE)) {
            panelScroll.setVisibility(picture ? View.GONE : View.VISIBLE);
            applyView();                              // (help on show: the bar too; the simple view after it)
        }
        if (knobsView != null) knobsView.setFocusable(picture); // (the remote never lands on knobs hidden under help)
        if (glass != null) glass.setVisibility(picture ? View.VISIBLE : View.GONE);
        if (picture) {
            shown = "";
            return;
        }
        if (full) setFull(false);
        wakeBar(); // (a page to read and buttons to press: the bar stays up while it's there)
        if (ins != null && stepText != null && need.equals(shown)) {
            stepText.setText(tr(ins.progress.step));
            progressBar.setProgress(ins.progress.percent);
        }
        if (need.equals(shown)) return;
        shown = need;
        panel.removeAllViews();
        stepText = null;
        String[] parts = need.split(":", 2);
        String detail = parts.length > 1 ? parts[1] : "";
        switch (parts[0]) {
            case "plug":
                headingWithBigScreen(tr("No FM-1 yet"));
                if (mm == null || tv) {
                    // A TV box: through a powered OTG hub. No MIDI service (a Google TV box, onn): straight over USB,
                    // and the TV asks once whether the app may use the FM-1.
                    body(tr("Plug the FM-1 into this box's USB port through a powered USB OTG hub (the hub powers the box too), and turn it on."));
                    if (mm == null) body(tr("The first time, the TV asks whether this app may use the FM-1: choose OK with the remote."));
                    break;
                }
                body(tr("Plug it into this phone or tablet with its USB cable (through a USB-C or OTG adapter if the phone needs one), and turn it on."));
                if (bleOff && !prefs.getString("bleAddress", "").isEmpty()) {
                    body(tr("Bluetooth is off in this app: you disconnected it, so the FM-1 is free for other devices."));
                    row(button(tr("Connect over Bluetooth"), v -> setBleOff(false)));
                    break;
                }
                if (bleOther != null) {
                    body(trf("Another app on this tablet has \"{}\" open over Bluetooth. Close that app, or tap BT: busy above.", bleOther));
                    break;
                }
                body(tr(bleScanning ? "Looking for the FM-1 over Bluetooth…"
                        : prefs.getString("bleAddress", "").isEmpty()
                        ? "Or over Bluetooth: turn on the FM-1's Bluetooth MIDI (on its BLUETOOTH page), then:"
                        : "Or over Bluetooth: it connects by itself when the FM-1's Bluetooth MIDI is on (its BLUETOOTH page). A different FM-1?"));
                if (!bleScanning) row(button(tr("Find the FM-1 over Bluetooth"), v -> findBle()));
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    String wifiName = prefs.getString("wifiName", "");
                    String js = Fm1Wifi.joinState;
                    body(tr(wifiName.isEmpty() ? "Or over Wi-Fi, if its firmware has it: hold PLAY on the FM-1 for 2 seconds, and it shows its network name and password on its screen."
                            : js.equals("not found") ? "Over Wi-Fi: \"" + wifiName + "\" wasn't found (or the connection was refused). Is the FM-1 on, and its password right?"
                            : "Over Wi-Fi: joining \"" + wifiName + "\" when it's on…"));
                    row(button(wifiName.isEmpty() ? "Connect over Wi-Fi" : "Wi-Fi network…", v -> askWifi()));
                }
                break;
            case "connecting":
                heading(tr("Connecting to the FM-1…"));
                break;
            case "wifi":
                heading(Fm1Wifi.pairAsk ? "Hold PLAY on the FM-1 for 2 seconds" : "Waiting for the FM-1's screen over Wi-Fi…");
                if (Fm1Wifi.pairAsk) {
                    body("Hold PLAY on the FM-1 for 2 seconds to let this tablet in. Or type the code it shows: tap Wi-Fi: code above.");
                    break;
                }
                body("This tablet is on the FM-1's Wi-Fi network. Its screen comes by itself, usually within a few seconds (a little longer just after the FM-1 is switched on).");
                body("If it doesn't come: move closer to the FM-1, or check that its firmware has the Big Screen over Wi-Fi turned on.");
                break;
            case "original":
                heading(tr("This FM-1 has M-VAVE's original firmware"));
                makeBig();
                body(tr("To show its screen here it needs the FM-1 Big Screen firmware: M-VAVE's free Official Open firmware plus one small addition that sends the screen to this app. Two steps, and you can go back to the original whenever you like."));
                step1();
                break;
            case "bluetooth":
                heading(tr("No screen over Bluetooth yet"));
                body(tr("This FM-1 sends its screen over USB only. The newer Big Screen firmware in this app sends it over Bluetooth too: plug the FM-1 in with its USB cable once, and this app offers to update it (about 2 minutes). Installing over Bluetooth isn't possible."));
                break;
            case "open":
                heading(tr("This FM-1 runs M-VAVE's Open firmware"));
                makeBig();
                body(tr("Install the Big Screen version of it: the same firmware, plus sending its screen to this app. It takes about 2 minutes."));
                if (confirming) {
                    body(tr("Ready? Keep the FM-1 plugged in and on until it's done, keep this app open, and close other apps that use the FM-1. If you made your own sounds or projects, saving them first on M-VAVE's page is always a good idea."));
                    row(button(tr("Install now"), v -> {
                        confirming = false;
                        startInstall();
                    }), button(tr("Cancel"), v -> {
                        confirming = false;
                        shown = "";
                    }));
                } else {
                    row(button(tr("Install Big Screen…"), v -> {
                        confirming = true;
                        shown = "";
                    }));
                }
                break;
            case "updater":
                heading(tr("The FM-1 is waiting in its updater"));
                body(tr("An update stopped partway, so the FM-1 is waiting for the rest of its firmware. Nothing is broken. Keep it plugged in and on, close other apps that use it, and finish installing Big Screen here (about 2 minutes). M-VAVE's page can also finish it."));
                row(button(tr("Finish installing Big Screen"), v -> startInstall()));
                break;
            case "smk":
                heading(tr("This SMK-37 isn't sending its screen"));
                body(tr("Its firmware doesn't send it here. SHRUB's newest version does."));
                body(tr("Nothing in this app installs on an SMK-37."));
                row(button(tr("Use it as a keyboard"), v -> {
                    Fm1Port.smkIsKeyboard = true;
                    lost = true;                         // (the link thread lets go of it: the Keys take it)
                    rescan = true;
                }));
                break;
            case "other":
                heading(tr("This FM-1 runs another firmware"));
                makeBig();
                body(trf("It says it is \"{}\". It's fine to keep using it, and nothing needs changing. This firmware doesn't send its screen, so it can't show here.", detail));
                body(tr("Only if you want to see the screen here: Big Screen replaces this firmware, and it installs over M-VAVE's Official Open firmware, so that comes first."));
                step1();
                break;
            case "unknown":
                Fm1Port ul = link;
                if (ul != null && Ble.isBluetooth(ul.info) && !bleLinked) {
                    heading(tr("Can't reach the FM-1 over Bluetooth"));
                    body(trf("This tablet keeps trying \"{}\", but the FM-1 doesn't answer the radio, so there's no connection yet.", detail));
                    body(tr("On the FM-1, hold HOME and press GLO: BLUETOOTH should be ON and BLE ROLE DEVICE, and it should say WAITING FOR DEVICE. If it says it's connected, another phone, tablet or computer has it: disconnect it there. Turning the FM-1 off and on also helps."));
                    row(button(tr("Stop trying"), v -> setBleOff(true)));
                    break;
                }
                if (ul != null && Ble.isBluetooth(ul.info)) {
                    heading(tr("No answer over Bluetooth yet"));
                    body(trf("Connected to \"{}\" over Bluetooth, but the FM-1 isn't answering: no screen and no firmware name. Your firmware doesn't need changing for this.", detail));
                    body(tr("Try: turn the FM-1's Bluetooth off and on (its BLUETOOTH page), close other apps or devices that use it, or plug it in with its USB cable."));
                    row(button(tr("Disconnect Bluetooth"), v -> setBleOff(true)));
                    break;
                }
                heading(tr("No screen from the FM-1 yet"));
                makeBig();
                body(trf("Connected to \"{}\", but it isn't sending its screen and didn't say which firmware it runs. If you're using a community firmware, it's fine to keep it, and nothing needs changing: it just can't show here.", detail));
                body(tr("Only if you want to see the screen here, or if this FM-1 has M-VAVE's original firmware:"));
                step1();
                break;
            case "installing":
                heading(tr("Installing Big Screen…"));
                stepText = text(tr(ins.progress.step), 22, TEXT);
                panel.addView(stepText);
                progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                progressBar.setMax(100);
                progressBar.setProgress(ins.progress.percent);
                panel.addView(progressBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));
                body(tr("Keep the FM-1 plugged in and on, and keep this app open. The FM-1 restarts by itself at the end (about 2 minutes in all)."));
                break;
            case "failed":
                heading(tr("The install stopped"));
                String why = tr(detail);                    // (the Installer's words: translated when they're the table's)
                body(why.isEmpty() ? "" : Character.toUpperCase(why.charAt(0)) + why.substring(1) + ".");
                body(tr("Leave the FM-1 plugged in and on, close other apps that use it, and tap Try again: it carries on where it stopped. If the FM-1 is plugged in through a hub, plug it straight in. M-VAVE's page (or M-Upgrade on a computer) can also always install firmware on it."));
                row(button(tr("Try again"), v -> startInstall()), button(tr("Close"), v -> installer = null));
                break;
            case "installed":
                heading(tr("Big Screen is installed"));
                body(tr("The FM-1 is coming back; its screen will appear here."));
                row(button("OK", v -> installer = null));
                break;
        }
        if (parts[0].equals("smk")) {
            versionNote();
            return;
        }                                               // (M-VAVE's page is the FM-1's: never for an SMK-37)
        TextView back = text(tr("Going back is easy: on M-VAVE's page, Device update › Start update puts back M-VAVE's own Official Open firmware, and Recovery & force update › Restore original V15 the firmware it came with."), 18, DIM);
        back.setPadding(0, dp(24), 0, 0);
        panel.addView(back);
        versionNote();
    }

    /** "FM-1 Big Screen, version 1.7.19": the app's own version, as Android has it (build.gradle's versionName). */
    private String versionLine() {
        String v;
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            v = "?";
        }
        return trf("FM-1 Big Screen, version {}", v);
    }

    /** The version, last on the page shown while there's no screen. */
    private void versionNote() {
        TextView t = text(versionLine(), 22, Cards.GOLD);
        t.setPadding(0, dp(24), 0, 0);
        panel.addView(t);
    }

    private String installState(Installer ins) {
        if (ins.progress.error != null) return "failed:" + ins.progress.error;
        if (ins.progress.done) {
            if (screenSince(opened) && link != null) {
                installer = null;
                return need();
            }
            return "installed";
        }
        return "installing";
    }

    private synchronized boolean screenSince(long t) { return lastScreen != 0 && lastScreen >= t; }

    /** Why there's no picture, if there isn't one. */
    private String need() {
        Fm1Port l = link;
        // No FM-1 with the spyglass on: no panel in the way, the spyglass goes on with whatever MIDI there is.
        // No FM-1: nobody waits. The built-in AIK Piano plays (and the keyboard on the screen, with no MIDI keyboard);
        // a synth plugged in later is found at once. (With no MIDI service there's no piano: the old page still says what to do.)
        // A TV (Fire Stick) with no FM-1 and no MIDI keyboard: the remote can't play the keys on the screen, so the page
        // that says what to do, as on a box with no MIDI service (onn); a keyboard plugged in brings the piano.
        boolean tvAlone = l == null && tv && (inputs == null || inputs.froms().isEmpty());
        if (l == null && !tvAlone && (glass != null || inputs != null)) return null;
        if (l == null) return "plug:" + (bleOff ? "off" : "") + (bleOther != null ? "busy" : ""); // the panel redraws when Bluetooth changes
        // The FM-1 only sends what changes, so a still screen is quiet: once it has come, keep it.
        if (screenSince(opened)) return null;
        // Over Wi-Fi: only a firmware with the mirror over Wi-Fi makes this network, so no firmware advice (installs
        // need USB anyway); a quiet moment is the FM-1 starting up, or the radio, and the screen comes by itself.
        if (l.wifi != null) return "wifi";
        if (System.currentTimeMillis() - opened < QUIET) return "connecting";
        String id;
        synchronized (this) {
            id = identity;
        }
        if (Codec.isSmk(l.name) || (id != null && Codec.isSmk(id))) return "smk"; // never the FM-1's firmware
        if (id == null) return l.name.toLowerCase().contains("usb composite") ? "original" : "unknown:" + l.name;
        if (Ble.isBluetooth(l.info) && !Codec.isUpdater(id)) return "bluetooth"; // installs need USB
        if (Codec.isOriginal(id)) return "original";
        if (Codec.isOpenFirmware(id)) return "open";
        if (Codec.isUpdater(id)) return "updater";
        return "other:" + id;
    }

    // ---- Bluetooth and the firmware update

    /** The title says when it's over Bluetooth and which firmware says it's running; Update shows when the FM-1 runs another Big Screen build. */
    private void showLink() {
        Fm1Port l = link;
        boolean onBle = l != null && Ble.isBluetooth(l.info);
        String b = build;
        String id, fw;
        synchronized (this) {
            id = identity;
            fw = firmware;
        }
        // Short: the buttons leave the title little room on a tablet.
        String t = onBle ? "Bluetooth" : "FM-1 Big Screen";   // (names: as they are)
        if (l != null && fw != null) t = (onBle ? "BT · " : l.wifi != null ? "Wi-Fi · " : "") + Codec.firmwareName(fw, id);
        if (!t.contentEquals(title.getText())) title.setText(t);
        // Only over M-VAVE's Open firmware: another firmware with the mirror (ChoralRoot + Big Screen) stays.
        boolean offer = l != null && !onBle && installer == null && b != null && !bundled.isEmpty() && !b.equals(bundled)
                && id != null && Codec.isOpenFirmware(id) && screenSince(opened);
        updateButton.setVisibility(offer ? View.VISIBLE : View.GONE);
        // Bluetooth: in use here, used by another app, or switched off here.
        String bt = onBle ? (bleLinked ? "BT: on" : "BT: trying") : bleOther != null ? "BT: busy"
                : bleOff && !prefs.getString("bleAddress", "").isEmpty() ? "BT: off" : null;
        if (bt != null) bt = tr(bt);
        if (bt != null && !bt.contentEquals(btButton.getText())) btButton.setText(bt);
        btButton.setVisibility(bt != null ? View.VISIBLE : View.GONE);
        // Wi-Fi (Android 10 and later): on it, joining it, or a way in while no FM-1 is plugged in.
        boolean onWifi = l != null && l.wifi != null;
        String wf = android.os.Build.VERSION.SDK_INT < 29 || (l != null && !onWifi) ? null
                : onWifi && Fm1Wifi.vpnBlocks && !screenSince(opened) ? "Wi-Fi: VPN" : onWifi ? "Wi-Fi: on"
                : prefs.getString("wifiName", "").isEmpty() ? "Wi-Fi…"
                : Fm1Wifi.joinState.equals("not found") ? "Wi-Fi: not found" : "Wi-Fi: joining";
        if (onWifi && Fm1Wifi.pairAsk) wf = "Wi-Fi: code";
        if (wf != null && !wf.contentEquals(wifiButton.getText())) wifiButton.setText(wf);
        // the FM-1 asks for the code on its screen (pairing): a box for it, again after a wrong one
        if (onWifi && Fm1Wifi.pairAsk) {
            if (pairDialog == null && System.currentTimeMillis() - pairSentAt > 1500) askPairCode(l.wifi);
        } else if (pairDialog != null) {
            pairDialog.dismiss();
            pairDialog = null;
        }
        if (!(onWifi && Fm1Wifi.pairAsk)) pairSaid = false;
        if (onWifi != wifiLamp) { // the lamp beside the screen (ScreenView)
            wifiLamp = onWifi;
            screen.setContentDescription(onWifi ? "The FM-1 is connected over Wi-Fi" : null);
            screen.invalidate();
        }
        wifiButton.setVisibility(wf != null ? View.VISIBLE : View.GONE);
        if (bleLinked != shownLinked) { // the panel says whether the radio link is up
            shownLinked = bleLinked;
            shown = "";
        }
    }

    private boolean shownLinked;
    /** The Wi-Fi code box while it's up; when the last code went. */
    private AlertDialog pairDialog;
    private boolean pairSaid;
    private long pairSentAt;

    /** The FM-1 over Wi-Fi shows WI-FI CODE and four digits at the bottom of its screen: typed here, sent to it. */
    private void askPairCode(Fm1Wifi w) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        TextView big = new TextView(this);
        big.setTextSize(36);
        big.setTypeface(null, android.graphics.Typeface.BOLD);
        big.setTextColor(0xFFFFD25A);
        big.setText("Hold PLAY on the FM-1 for 2 seconds");
        box.addView(big);
        TextView t = new TextView(this);
        t.setTextSize(20);
        t.setText((Fm1Wifi.pairWrong ? "That code didn't match. Look at the FM-1's screen and try again.\n\n" : "")
                + "That lets this tablet in, until the FM-1 is switched off. A quick press still plays the music as always.\n\nOr type the code the FM-1 shows under WI-FI: HOLD PLAY (it changes after a minute):");
        if (!pairSaid) { // (said once: no reading needed)
            pairSaid = true;
            speak("To connect over Wi-Fi, hold PLAY on the FM-1 for two seconds.");
        }
        android.widget.EditText code = new android.widget.EditText(this);
        code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        code.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(4)});
        code.setTextSize(36);
        code.setSingleLine(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        box.addView(t);
        box.addView(code);
        pairDialog = dialog().setTitle("FM-1 Wi-Fi code").setView(box)
                .setPositiveButton("Connect", (d, x) -> {
                    String c = code.getText().toString();
                    pairDialog = null;
                    if (c.length() != 4) return;
                    pairSentAt = System.currentTimeMillis();
                    new Thread(() -> {
                        try {
                            w.sendCode(Integer.parseInt(c));
                        } catch (IOException | NumberFormatException ignored) {
                        }
                    }).start();
                })
                .setNegativeButton("Not now", (d, x) -> { pairDialog = null; pairSentAt = System.currentTimeMillis() + 60000; })
                .setCancelable(false)
                .show();
        code.requestFocus();
        if (pairDialog.getWindow() != null)
            pairDialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    }
    /** The FM-1 comes over Wi-Fi: a big green lamp beside its screen. */
    private boolean wifiLamp;

    /** The FM-1's own Wi-Fi network: its name and password (shown on its screen), saved; Android joins it. */
    private void askWifi() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        android.widget.EditText name = new android.widget.EditText(this), pw = new android.widget.EditText(this);
        name.setHint("Network name, e.g. FM1-0B65");
        name.setSingleLine(true);
        name.setText(prefs.getString("wifiName", ""));
        pw.setHint("Password");
        pw.setSingleLine(true);
        pw.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        pw.setText(prefs.getString("wifiPassword", ""));
        TextView t = new TextView(this);
        t.setText(Fm1Wifi.vpnBlocks
                ? "A VPN on this tablet (Tailscale, say) keeps this app off the FM-1's network. In the VPN app, leave FM-1 Big Screen out (split tunnelling, or excluded apps), or turn the VPN off while you play.\n\nThe FM-1's network name and password, as it shows them on its screen:"
                : "As the FM-1 shows them on its screen. Android asks once whether this app may connect to it.");
        if (android.os.Build.VERSION.SDK_INT >= 26) { // (not offered to a password manager: it's the FM-1's)
            name.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            pw.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        box.addView(t);
        box.addView(name);
        box.addView(pw);
        AlertDialog.Builder b = dialog().setTitle("FM-1 over Wi-Fi").setView(box)
                .setPositiveButton("Connect", (d, w) -> {
                    String n = name.getText().toString().trim(), p = pw.getText().toString().trim();
                    prefs.edit().putString("wifiName", n).putString("wifiPassword", p).apply();
                    Fm1Wifi.join(this, n, p);
                    shown = "";
                })
                .setNegativeButton("Close", null);
        if (!prefs.getString("wifiName", "").isEmpty())
            b.setNeutralButton("Forget", (d, w) -> {
                prefs.edit().remove("wifiName").remove("wifiPassword").apply();
                Fm1Wifi.leave(this);
                shown = "";
            });
        b.show();
    }

    /** The Bluetooth connection: what's using the FM-1, and a way to let go of it. */
    private void manageBle() {
        Fm1Port l = link;
        boolean onBle = l != null && Ble.isBluetooth(l.info);
        String other = bleOther;
        AlertDialog.Builder b = dialog().setTitle(tr("FM-1 over Bluetooth"));
        if (onBle && !bleLinked) {
            b.setMessage(trf("This tablet is trying to reach \"{}\" over Bluetooth, but the FM-1 doesn't answer the radio, so there's no connection yet.", l.name)
                    + "\n\n" + tr("On the FM-1, hold HOME and press GLO: BLUETOOTH should be ON and BLE ROLE DEVICE, and it should say WAITING FOR DEVICE. If it says it's connected, another phone, tablet or computer has it."))
                    .setPositiveButton(tr("Stop trying"), (d, w) -> setBleOff(true))
                    .setNeutralButton(tr("Forget this FM-1"), (d, w) -> forgetBle())
                    .setNegativeButton(tr("Close"), null);
        } else if (onBle) {
            String state = tr(screenSince(opened) ? "Its screen is showing here."
                    : "It isn't answering yet (no screen and no firmware name).");
            b.setMessage(trf("This tablet is connected to \"{}\" over Bluetooth.", l.name) + " " + state
                    + "\n\n" + tr("The FM-1 takes one Bluetooth connection at a time. Disconnect to free it for another device, such as a phone or a Mac."))
                    .setPositiveButton(tr("Disconnect"), (d, w) -> setBleOff(true))
                    .setNeutralButton(tr("Forget this FM-1"), (d, w) -> forgetBle())
                    .setNegativeButton(tr("Close"), null);
        } else if (other != null) {
            b.setMessage(trf("Another app on this tablet has \"{}\" open over Bluetooth, so this app can't use it. Close that app, or disconnect the FM-1 in Bluetooth settings.", other))
                    .setPositiveButton(tr("Bluetooth settings"), (d, w) -> {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
                        } catch (RuntimeException ignored) {
                        }
                    })
                    .setNegativeButton(tr("Close"), null);
        } else {
            b.setMessage(tr("Bluetooth is off in this app: you disconnected it, so it won't reconnect by itself. The FM-1 is free for other devices."))
                    .setPositiveButton(tr("Connect again"), (d, w) -> setBleOff(false))
                    .setNeutralButton(tr("Forget this FM-1"), (d, w) -> forgetBle())
                    .setNegativeButton(tr("Close"), null);
        }
        readable(b.create());
    }

    private void setBleOff(boolean off) {
        bleOff = off;
        prefs.edit().putBoolean("bleOff", off).apply();
        if (!off) bleTriedAt = 0; // connect now
        shown = "";
        Toast.makeText(this, tr(off ? "Disconnected from the FM-1 over Bluetooth." : "Connecting over Bluetooth…"), Toast.LENGTH_SHORT).show();
    }

    /** Disconnects and forgets the FM-1's address: Find the FM-1 over Bluetooth starts again. */
    private void forgetBle() {
        prefs.edit().remove("bleAddress").putBoolean("bleOff", true).apply();
        bleOff = true; // the link thread lets go
        main.postDelayed(() -> {
            bleOff = false;
            prefs.edit().putBoolean("bleOff", false).apply();
            shown = "";
        }, 1500);
        shown = "";
        Toast.makeText(this, tr("Forgot the FM-1 over Bluetooth."), Toast.LENGTH_SHORT).show();
    }

    private void confirmUpdate() {
        AlertDialog dialog = dialog()
                .setTitle(tr("Update the FM-1's Big Screen firmware?"))
                .setMessage(tr("This app has a newer Big Screen firmware: it also sends the screen over Bluetooth. About 2 minutes; keep the FM-1 plugged in and on, and this app open. Your sounds and projects stay."))
                .setPositiveButton(tr("Install now"), (d, w) -> startInstall())
                .setNegativeButton(tr("Not now"), null)
                .create();
        readable(dialog);
    }

    /** Shows a dialog with its buttons big and yellow: the theme's blue-purple on dark is hard to read. */
    private void readable(AlertDialog dialog) {
        dialog.setOnShowListener(d -> {
            for (int which : new int[] {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
                Button b = dialog.getButton(which);
                if (b == null) continue;
                b.setTextColor(0xffffd60a);
                b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
                b.setAllCaps(false);
            }
        });
        dialog.show();
    }

    private void findBle() {
        if (!Ble.allowed(this)) {
            requestPermissions(Ble.permissions(), 7);
            return;
        }
        if (Ble.adapter(this) == null) {
            Toast.makeText(this, tr("Turn on Bluetooth on this tablet first."), Toast.LENGTH_LONG).show();
            return;
        }
        bleScanning = true;
        shown = "";
        Ble.scan(this, 12000, d -> {
            bleScanning = false;
            shown = "";
            if (d == null) {
                Toast.makeText(this, tr("No FM-1 found over Bluetooth. Is its Bluetooth MIDI on, and is it close by?"), Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString("bleAddress", d.getAddress()).putBoolean("bleOff", false).apply();
            bleOff = false;
            dropBle();
            bleTriedAt = 0; // connect now
            Toast.makeText(this, tr("Found the FM-1. Connecting…"), Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == 7 && Ble.allowed(this)) findBle();
        if (code == 10) {
            Runnable r = micGranted;
            micGranted = null;
            if (r != null && results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) r.run();
        }
    }

    private void step1() {
        body(tr("Step 1 · On M-VAVE's FM1 Workbench page (in Chrome or Edge; a computer is easiest), put M-VAVE's free Official Open firmware on it: Device update › Recovery & force update › tick \"Force flash\" › Connect device › tick \"I have backed up…\" › Force flash. It replaces the FM-1's sounds with M-VAVE's: if you made your own, save them first on the page's Projects & sounds tab."));
        row(button(tr("Open M-VAVE's page"), v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(WORKBENCH)))));
        body(tr("Step 2 · Plug the FM-1 back into this phone or tablet: this app will offer to install Big Screen."));
    }

    private void startInstall() {
        byte[] pkg, id;
        try {
            pkg = asset("FM1_BIG_SCREEN_V14.fwsc");
            id = asset("FM1_BIG_SCREEN_V14.build-identity.json");
        } catch (IOException e) {
            return;
        }
        if (mm == null) {
            android.widget.Toast.makeText(this, tr("Installing firmware needs a tablet, phone or computer with USB MIDI."), android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        if (!extras.isEmpty()) {
            android.widget.Toast.makeText(this, tr("To install firmware, leave just that one FM-1 plugged in: with several, it could go to the wrong one."), android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        Installer ins = new Installer(mm, pkg, new String(id));
        installer = ins; // the link thread lets go of the FM-1: the installer has it to itself
        shown = "";
        Thread t = new Thread(ins, "FM-1 install");
        t.setDaemon(true);
        t.start();
    }

    private byte[] asset(String name) throws IOException {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0;) out.write(b, 0, n);
            return out.toByteArray();
        }
    }

    private void setMirror(boolean on) {
        mirrorOn = on;
        prefs.edit().putBoolean("mirror", on).apply();
        showMirrors();
        screen.invalidate();
    }

    private String mellotronSound = "";

    /** The button: steps through the sounds this device has (built in or downloaded), then off. With none yet (the
     *  lite version), it opens the list of sounds to download. A long press always opens the list. */
    private void nextMellotron() {
        java.util.List<String> have = Sounds.installed(this);
        if (have.isEmpty()) {
            openSounds();
            return;
        }
        int i = have.indexOf(mellotronSound);
        setMellotron(i + 1 < have.size() ? have.get(i + 1) : "");
    }

    /** The Sound button's words: what you hear. */
    private String soundLabel() {
        if (mellotronSound.isEmpty()) return trf("Sound: {}", "FM-1");    // (short: the bar has one row; the instrument
        if (Rich.ID.equals(mellotronSound)) return trf("Sound: {}", "Rich");  //  is in the Sound menu)
        return trf("Sound: {}", "piano".equals(mellotronSound) ? "AIK Grand Piano" : mellotronSound);
    }

    /** The Sound menu: what you hear, in one tap (touch or the TV remote). FM-1 only, Rich sounds, a Mellotron; Hear
     *  the FM-1 too; Sweeten; Rich's instrument; Get sounds. */
    private void soundMenu() {
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Runnable> acts = new java.util.ArrayList<>();
        labels.add((mellotronSound.isEmpty() ? "✓ " : "    ") + tr("FM-1 only"));
        acts.add(() -> setMellotron(""));
        for (String id : Sounds.installed(this)) {
            boolean on = id.equals(mellotronSound);
            labels.add((on ? "✓ " : "    ") + (Rich.ID.equals(id) ? tr("Rich sounds") : Mellotron.nameOf(id)));
            acts.add(() -> setMellotron(id));
        }
        if (!mellotronSound.isEmpty()) {
            labels.add(trf("Hear the FM-1 too: {}", tr(fm1WithMellotron ? "on" : "off")));
            acts.add(() -> {
                fm1WithMellotron = !fm1WithMellotron;
                prefs.edit().putBoolean("fm1WithMellotron", fm1WithMellotron).apply();
                applyFm1Light();
                soundMenu();
            });
            labels.add(trf("Sweeten: {}", tr(Sweeten.on ? "on" : "off")));
            acts.add(() -> {
                Sweeten.on = !Sweeten.on;
                prefs.edit().putBoolean("sweeten", Sweeten.on).apply();
                showLight(sweetLight, Sweeten.on);
                soundMenu();
            });
        }
        if (Rich.ID.equals(mellotronSound)) {
            labels.add(trf("Rich's instrument: {} ›", (Rich.pick == null ? "Auto · " : "") + Gm.name(Rich.program())));
            acts.add(this::richInstrument);
        }
        // Juno Chorus: the Juno-60's chorus on the FM-1's own sound; each press goes off, I, II, I+II, off
        labels.add(trf("Juno Chorus: {} ›", Juno.isOn() ? Juno.modeName(Juno.mode) : tr("off")));
        acts.add(this::junoPanel);
        // the AIK Piano's flavor (the built-in AIK Piano and the AIK Grand Piano sound): press to change
        labels.add(trf("AIK Piano flavor: {} ›", tr(Synth.TUNINGS[Synth.tuning])));
        acts.add(() -> {
            Synth.tuning = (Synth.tuning + 1) % Synth.TUNINGS.length;
            prefs.edit().putInt("flavor", Synth.tuning).apply();
            showPair();
            soundMenu();
        });
        labels.add(tr("Get sounds…"));
        acts.add(this::openSounds);
        dialog().setTitle(tr("Sound")).setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(tr("Close"), null).show();
    }

    /** Juno Chorus: the Juno-60's buttons (Off, I, II, I+II) and an Amount slider, big, for touch or the TV remote. */
    private void junoPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {tr("Off"), "I", "II", "I+II"};
        Button[] bs = new Button[4];
        Runnable paint = () -> {
            int now = Juno.isOn() ? Juno.mode : 0;
            for (int i = 0; i < 4; i++) {
                bs[i].setText((i == now ? "✓ " : "") + names[i]);
                bs[i].setTextColor(i == now ? 0xffffd60a : 0xffffffff);
            }
        };
        for (int i = 0; i < 4; i++) {
            Button b = new Button(this);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            b.setAllCaps(false);
            final int m = i;
            b.setOnClickListener(v -> {
                junoSet(m);
                paint.run();
            });
            bs[i] = b;
            row.addView(b, new LinearLayout.LayoutParams(0, dp(64), 1f));
        }
        paint.run();
        box.addView(row);
        TextView amount = new TextView(this);
        amount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        amount.setPadding(0, dp(18), 0, dp(4));
        amount.setText(trf("Amount: {}%", String.valueOf(Math.round(Juno.mix * 100))));
        box.addView(amount);
        android.widget.SeekBar slider = new android.widget.SeekBar(this);
        slider.setMax(100);
        slider.setProgress(Math.round(Juno.mix * 100));
        slider.setKeyProgressIncrement(5);   // the TV remote's left/right: 5% a press
        slider.setMinimumHeight(dp(56));
        android.content.res.ColorStateList gold = android.content.res.ColorStateList.valueOf(0xffffd60a);
        slider.setProgressTintList(gold);    // gold, easy to see, like the app's other lit things
        slider.setThumbTintList(gold);
        slider.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff8a8a8a));
        ProLook.slider(slider, getResources().getDisplayMetrics().density);
        slider.setContentDescription(tr("Juno Chorus amount"));
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int v, boolean user) {
                Juno.mix = v / 100f;
                amount.setText(trf("Amount: {}%", String.valueOf(v)));
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
                prefs.edit().putFloat("junoMix", Juno.mix).apply();
            }
        });
        box.addView(slider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        dialog().setTitle(tr("Juno Chorus")).setView(box)
                .setOnDismissListener(d -> prefs.edit().putFloat("junoMix", Juno.mix).apply())
                .setNegativeButton(tr("Close"), (d, w) -> soundMenu()).show();
    }

    /** Juno Chorus to 0 (off), 1 (I), 2 (II) or 3 (I+II). Shown big and said. */
    private void junoSet(int m) {
        if (m == 0) {
            Juno.stop();
        } else {
            Juno.mode = m;
            if (!Juno.isOn()) {
                String why = Juno.start(this);
                if (why != null) {
                    shShow(tr(why));
                    return;
                }
            }
        }
        String now = Juno.isOn() ? trf("Juno Chorus {}", Juno.modeName(Juno.mode)) : tr("Juno Chorus off");
        shSay(now, now);
    }

    /** Rich's instrument: Auto (follows the sound the FM-1 names) or one of the 128. */
    private void richInstrument() {
        String[] items = new String[129];
        items[0] = trf("Auto · {} (follows the FM-1)", Gm.name(Rich.programFor(Rich.fm1Sound)));
        for (int i = 0; i < 128; i++) items[i + 1] = Gm.name(i);
        int at = Rich.pick == null ? 0 : Rich.pick + 1;
        dialog().setTitle(tr("Rich's instrument")).setSingleChoiceItems(items, at, (d, w) -> {
            Rich.pick = w == 0 ? null : w - 1;
            prefs.edit().putInt("richPick", w == 0 ? -1 : w - 1).apply();
            mellotronButton.setText(soundLabel());
            d.dismiss();
        }).setNegativeButton(tr("Close"), null).show();
    }

    /** The Mellotron playing `sound` ("" for off; remembered): the FM-1's own keys play it, out of this device. */
    private void setMellotron(String sound) {
        if (!Sounds.installed(this).contains(sound)) sound = "";
        if (mellotron != null && !sound.equals(mellotronSound)) {
            played.fm1.tap = null;
            mellotron.stop();
            mellotron = null;
        }
        if (!sound.isEmpty() && mellotron == null) {
            Mellotron m = new Mellotron(sound);
            m.start(this);
            mellotron = m;
            played.fm1.tap = m::midi;
        }
        mellotronSound = sound;
        prefs.edit().putString("mellotronSound", sound).remove("mellotron").apply();
        applyFm1Light();
        mellotronButton.setText(soundLabel());
    }

    // ---- Mute FM-1 (Mute.java): the FM-1's own speaker and headphones silent, as on the desktop

    private Button muteButton;
    private int muteShown = -1;
    private final Mute mute = new Mute();
    /** Muted by fm1-base's own mute (its mirror undoes it by itself when the app goes). */
    private volatile boolean ownMuted;
    /** The FM-1 went while muted (a cable pulled, USB to Wi-Fi): the MASTER to give back at the next link, or -1. */
    private volatile int muteOwed = -1;

    private int muteWay() {
        String id;
        synchronized (this) {
            id = identity;
        }
        boolean shrub = shrubSeen;
        for (String o : OWN_BIG_SCREEN) if (id != null && id.startsWith(o)) shrub = true;
        return link == null ? Mute.NONE : Mute.way(baseOn, Fm1Base.canMute(), shrub, panelView != null && panelView.hasLights());
    }

    private void muteClicked() {
        Fm1Port l = link;
        if (mute.on()) {
            unmute(l);
            toast(tr("FM-1's own sound back on"));
        } else if (l == null) {
            toast(tr("Plug in an FM-1 first"));
        } else {
            switch (muteWay()) {
                case Mute.MASTER:
                    mute.mute();
                    try {
                        l.send(Panel.master(0));
                        toast(tr("FM-1 muted. Press again to hear it"));
                    } catch (IOException e) {
                        lost = true;
                    }
                    break;
                case Mute.OWN:
                    ownMuted = !ownMuted;
                    Fm1Base.panel.mute(ownMuted);
                    toast(tr(ownMuted ? "FM-1 muted. Press again to hear it" : "FM-1's own sound back on"));
                    break;
                case Mute.SHRUB:
                    toast(tr("On SHRUB: press GLO three times, SELECT to PORTS, ALGORITHM to USB LEVEL, then any knob to SPK OFF"));
                    break;
                default:
                    toast(tr("This firmware can't be muted from here. Plug something into the FM-1's headphone jack: that silences its speaker"));
            }
        }
        showMute();
    }

    /** Heard again, where MASTER was (before letting go of an FM-1 too, so it's never left silent). */
    private void unmute(Fm1Port l) {
        int v = mute.unmute();
        if (v < 0) return;
        try {
            if (l == null) throw new IOException();
            l.send(Panel.master(v));
        } catch (IOException e) {
            muteOwed = v;
        }
    }

    /** The button: red while muted, dim with a firmware that can't be muted from here. */
    private void showMute() {
        boolean on = mute.on() || ownMuted;
        int now = on ? 2 : muteWay() != Mute.NONE ? 1 : 0;
        if (now == muteShown) return;
        muteShown = now;
        muteButton.setText(tr(on ? "FM-1 muted" : "Mute FM-1"));
        muteButton.setBackground(on ? buttonLook(0xffb22222, 0xff7a1515) : Cards.pill(dp(1)));
        muteButton.setTextColor(on ? Cards.ink(Color.WHITE, 0xff14161a) : Cards.ink(Cards.PILL_INK, Cards.DARK_INK));
        muteButton.setAlpha(now == 0 ? 0.5f : 1f);
    }

    // ---- the FM-1's own sound while the Mellotron plays

    /** Wanted: the FM-1's own sound down (the link thread sends it, and sends it back up when this goes false or the
     *  app lets go of the FM-1). */
    static volatile boolean fm1Down;
    /** Send "back up" once even if this app didn't turn it down (another app, a computer's, may have): "No", or the
     *  Mellotron off, means the FM-1's own sound is wanted. */
    private volatile boolean fm1UpOnce;

    /** The FM-1's own sound down (0) or back up (127): CC 11, EXPRESSION, on all 16 channels. SLOOP (2.7.1+) takes it
     *  as a gain over every track's LEVEL that isn't saved with the song, so nothing in a project changes and a
     *  restart is full again; firmware that doesn't know it ignores it. */
    static byte[] fm1Volume(boolean up) {
        byte[] m = new byte[16 * 3];
        for (int ch = 0; ch < 16; ch++) {
            m[ch * 3] = (byte) (0xB0 | ch);
            m[ch * 3 + 1] = 11;
            m[ch * 3 + 2] = (byte) (up ? 127 : 0);
        }
        return m;
    }

    /** The FM-1 light while the Mellotron is on: lit = you hear the FM-1 too (both sounds), dark = only the
     *  Mellotron. Remembered, like the Mellotron's own light (its sound). */
    private boolean fm1WithMellotron;
    private TextView fm1Light, melLight, sweetLight;
    private LinearLayout lights;

    /** The FM-1's own sound as its light says: down only while the Mellotron is on and the FM-1 light is dark (back up
     *  is sent even if another app turned it down), and the lights shown. */
    private void applyFm1Light() {
        // (a keyboard playing one of the FM-1's tracks keeps the FM-1 up)
        boolean down = !mellotronSound.isEmpty() && !fm1WithMellotron && (inputs == null || !inputs.anyFm1Track()), was = fm1Down;
        fm1Down = down;
        if (!down && !was) fm1UpOnce = true;
        if (fm1Light != null) {
            showLight(fm1Light, !down);
            showLight(melLight, !mellotronSound.isEmpty());
            if (sweetLight != null) showLight(sweetLight, Sweeten.on);
            // only with a Mellotron to hear: always in Max; in Basic once a sound has been downloaded
            lights.setVisibility(Sounds.installed(this).isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    /** A light with its name: green when lit (you hear it), dark when not. */
    private TextView light(String name, View.OnClickListener l) {
        TextView t = text(name, 16, TEXT);
        t.setSingleLine(true);
        t.setCompoundDrawablePadding(dp(6));
        t.setPadding(dp(6), dp(2), dp(6), dp(2));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(l);
        return t;
    }

    private void showLight(TextView t, boolean lit) {
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(lit ? 0xff28e650 : 0xff373737);
        dot.setStroke(dp(lit ? 2 : 1), lit ? 0x6628ff5a : 0xff5a5a5a);
        dot.setSize(dp(14), dp(14));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
        t.setTextColor(lit ? Color.WHITE : 0xff8a8a8a);
    }

    /** "Mellotron sounds": what's on the list online, each with Download (or Remove, if downloaded). Built-in sounds
     *  can't be removed. Offline: the sounds this device has, and why the list can't be shown. */
    private void openSounds() {
        android.app.ProgressDialog wait = android.app.ProgressDialog.show(this, tr("Mellotron sounds"), tr("Getting the list of sounds…"), true, true);
        new Thread(() -> {
            java.util.List<Sounds.Pack> packs = null;
            String err = null;
            try {
                packs = Sounds.list();
            } catch (java.io.IOException e) {
                err = e.getMessage();
            }
            final java.util.List<Sounds.Pack> list = packs;
            final String why = err;
            main.post(() -> {
                wait.dismiss();
                if (isFinishing()) return;
                showSounds(list, why);
            });
        }, "Sounds list").start();
    }

    private void showSounds(java.util.List<Sounds.Pack> packs, String why) {
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Runnable> acts = new java.util.ArrayList<>();
        java.util.List<String> have = Sounds.installed(this);
        if (packs != null) {
            for (Sounds.Pack p : packs) {
                boolean built = Sounds.bundled(this, p.id), got = Sounds.downloaded(this, p.id);
                String mb = String.format(java.util.Locale.US, "%.1f MB", p.bytes / 1048576.0);
                if (built) {
                    labels.add(p.name + "  (" + tr("built in") + ")");
                    acts.add(null);
                } else if (got) {
                    labels.add(p.name + "  (" + tr("downloaded: tap to remove") + ")");
                    acts.add(() -> removeSound(p));
                } else {
                    labels.add(p.name + "  (" + trf("download, {}", mb) + ")");
                    acts.add(() -> downloadSound(p));
                }
            }
        } else {
            for (String id : have) {
                labels.add(id + "  (" + tr(Sounds.bundled(this, id) ? "built in" : "downloaded") + ")");
                acts.add(null);
            }
        }
        labels.add(0, "Add a sound from a file (Sample Maker, aikellogg.com)");   // mellotron-<id>.zip: 35 FLAC strips
        acts.add(0, this::pickSoundFile);
        if (Rich.supported()) {                                          // Rich sounds: GeneralUser GS, 32 MB (Rich.java)
            labels.add(0, tr(Rich.downloaded(this) ? "Rich sounds, 128 instruments  (downloaded: tap to remove)"
                    : "Rich sounds, 128 instruments  (download, 32 MB)"));
            acts.add(0, Rich.downloaded(this) ? this::removeRich : this::downloadRich);
        }
        labels.add(tr(Birds.packInstalled(this) ? "Birds of the World: real recordings + photos  (downloaded: tap to remove)"   // (Birds.java)
                : "Birds of the World: real recordings + photos  (download, 6 MB)"));
        acts.add(Birds.packInstalled(this) ? () -> { Birds.removePack(this); birdsButton.setText(tr("Get bird pack")); } : this::downloadBirds);
        AlertDialog.Builder b = dialog().setTitle(tr("Sounds"))
                .setNegativeButton(tr("Close"), null);
        if (packs == null)
            b.setMessage(trf("The list of sounds can't be reached now ({}). Check the internet connection and try again.", tr(why))
                    + (have.isEmpty() ? "" : "\n\n" + trf("On this device: {}.", String.join(", ", have))));
        if (!labels.isEmpty())
            b.setItems(labels.toArray(new String[0]), (d, which) -> {
                Runnable r = acts.get(which);
                if (r != null) r.run();
            });
        b.show();
    }

    private void downloadSound(Sounds.Pack p) {
        android.app.ProgressDialog wait = android.app.ProgressDialog.show(this, tr("Mellotron sounds"),
                trf("Downloading {}…", p.name), true, false);
        new Thread(() -> {
            String err = null;
            try {
                Sounds.download(this, p);
            } catch (java.io.IOException e) {
                err = e.getMessage();
            }
            final String why = err;
            main.post(() -> {
                wait.dismiss();
                if (why != null) {
                    dialog().setTitle(tr("Mellotron sounds"))
                            .setMessage(trf("{} couldn't be downloaded ({}). Try again later.", p.name, tr(why)))
                            .setPositiveButton("OK", null).show();
                    return;
                }
                setMellotron(p.id);                              // play it straight away
                android.widget.Toast.makeText(this, trf("{} is ready: pick it in the Sound menu", p.name), android.widget.Toast.LENGTH_LONG).show();
            });
        }, "Sound download").start();
    }

    /** The bird pack (Birds.java): each bird's real recording for SEL's REAL, its photo and names for the spyglass. */
    private void downloadBirds() {
        android.app.ProgressDialog wait = android.app.ProgressDialog.show(this, tr("Birds of the World"),
                tr("Downloading the bird pack (6 MB)…"), true, false);
        new Thread(() -> {
            String err = null;
            try {
                Birds.getPack(this);
            } catch (java.io.IOException e) {
                err = e.getMessage();
            }
            final String why = err;
            main.post(() -> {
                wait.dismiss();
                if (why != null) {
                    dialog().setTitle(tr("Birds of the World"))
                            .setMessage(trf("The bird pack couldn't be downloaded ({}). Try again later.", tr(why)))
                            .setPositiveButton("OK", null).show();
                    return;
                }
                birdsButton.setText(tr("Upload bird song"));
                if (glass != null) glass.invalidate();
                android.widget.Toast.makeText(this, tr("Bird pack ready: SEL on the FM-1 plays each bird's real recording"), android.widget.Toast.LENGTH_LONG).show();
            });
        }, "Birds download").start();
    }

    private void downloadRich() { downloadRich(null); }

    /** `then` null: play the Rich sounds straight away; else run it instead (the band, which keeps the chosen sound) */
    private void downloadRich(Runnable then) {
        android.app.ProgressDialog wait = new android.app.ProgressDialog(this);
        wait.setTitle(tr("Rich sounds"));
        wait.setMessage(tr("Downloading GeneralUser GS (32 MB)…"));
        wait.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        wait.setMax(100);
        wait.setCancelable(false);
        wait.show();
        new Thread(() -> {
            String err = null;
            try {
                Rich.download(this, pc -> main.post(() -> wait.setProgress(Math.max(0, pc))));
            } catch (java.io.IOException e) {
                err = e.getMessage();
            }
            final String why = err;
            main.post(() -> {
                wait.dismiss();
                if (why != null) {
                    dialog().setTitle(tr("Rich sounds"))
                            .setMessage(trf("It couldn't be downloaded ({}). Try again later.", tr(why)))
                            .setPositiveButton("OK", null).show();
                    return;
                }
                if (then != null) { then.run(); return; }
                setMellotron(Rich.ID);                            // play it straight away
                android.widget.Toast.makeText(this, tr("Rich sounds are ready: pick them in the Sound menu"), android.widget.Toast.LENGTH_LONG).show();
            });
        }, "Rich download").start();
    }

    private void removeRich() {
        dialog().setTitle(tr("Remove Rich sounds?"))
                .setMessage(tr("It can be downloaded again from this list any time."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Remove"), (d, w) -> {
                    if (Rich.ID.equals(mellotronSound)) setMellotron("");
                    Rich.remove(this);
                    setMellotron(mellotronSound);
                }).show();
    }

    private void removeSound(Sounds.Pack p) {
        dialog().setTitle(trf("Remove {}?", p.name))
                .setMessage(tr("It can be downloaded again from this list any time."))
                .setNegativeButton(tr("Cancel"), null)
                .setPositiveButton(tr("Remove"), (d, w) -> {
                    if (p.id.equals(mellotronSound)) setMellotron("");
                    Sounds.remove(this, p.id);
                    setMellotron(mellotronSound);                // (the label: "get sounds" when none are left)
                }).show();
    }

    private boolean drawnStale;

    /** What the FM-1 runs, as it says it: identity and name. */
    private synchronized String firmwareNow() {
        return (identity == null ? "" : identity) + "|" + (firmware == null ? "" : firmware);
    }

    /** After a flash: a different firmware than last time turns the app's sound off (it would play over the new
     *  firmware's own sound, and may not suit it). Decided once per link, 5 s after its screen first came, once it has
     *  said what it is; remembered ("lastFirmware"). The same firmware again changes nothing. */
    private volatile boolean firmwareChecked;

    private void checkNewFirmware() {
        long t = screenSince;
        if (firmwareChecked || link == null || t == 0 || System.currentTimeMillis() - t < 5000) return;
        String id, fw;
        synchronized (this) {
            id = identity;
            fw = firmware;
        }
        if (id == null && fw == null) return;
        firmwareChecked = true;
        String now = (id == null ? "" : id) + "|" + (fw == null ? "" : fw);
        String last = prefs.getString("lastFirmware", "");
        if (now.equals(last)) return;
        prefs.edit().putString("lastFirmware", now).apply();
        if (!last.isEmpty() && !mellotronSound.isEmpty()) {
            setMellotron("");
            Toast.makeText(this, tr("New firmware: the app's sound is off, so you hear the FM-1 itself. Turn it on again in the Sound menu."),
                    Toast.LENGTH_LONG).show();
        }
    }

    /** The FM-1's firmware has the older Big Screen: its screen came 5 s ago or more, and no Key Lights (Charles
     *  Vestal's mirror sends its lights its own way: never stale). */
    /** Firmwares whose authors built Big Screen in themselves: never "the older Big Screen". SHRUB (Steve Duda, Xfer). */
    private static final String[] OWN_BIG_SCREEN = {"FM-1_901"};

    private boolean stale() {
        long t = screenSince;
        boolean known; // only a firmware that said what it is (our older builds do; SHRUB, whose author added the screen, doesn't)
        synchronized (this) {
            known = identity != null || firmware != null;
            for (String o : OWN_BIG_SCREEN) if (identity != null && identity.startsWith(o)) known = false;
        }
        return known && link != null && !baseOn && t != 0 && System.currentTimeMillis() - t > 5000 && !panelView.hasLights();
    }

    /** A red light: "Volume clamping on: 33%" (the FM-1's PLAY glows red too). */
    private TextView clampLightView(float size) {
        TextView t = text("", size, Color.WHITE);
        t.setSingleLine(true);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setCompoundDrawablePadding(dp(8));
        t.setPadding(dp(8), dp(4), dp(10), dp(4));
        t.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(0xffeb1e1e);
        dot.setStroke(dp(3), 0x66ff2828);                 // the glow
        dot.setSize(dp(size), dp(size));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
        t.setClickable(true);
        t.setFocusable(true);
        t.setVisibility(View.GONE);
        return t;
    }

    /** Volume Clamping as the FM-1 said it: the menu (only when the firmware has it), the red light, PLAY red. */
    private void showClamp() {
        if (clampButton == null) return;
        int v = volClamp;
        boolean on = v >= 10;
        clampButton.setVisibility(v == VolClamp.UNKNOWN ? View.GONE : View.VISIBLE);
        clampButton.setText(trf("Volume clamping: {}", VolClamp.name(v)));
        String text = trf("Volume clamping on: {}%", v);
        clampLight.setText(text);
        clampLight.setContentDescription(text);
        clampLight.setVisibility(on && !full ? View.VISIBLE : View.GONE);
        clampBadge.setText(text);
        clampBadge.setContentDescription(text);
        clampBadge.setVisibility(on && full ? View.VISIBLE : View.GONE);
        if (on && full) clampBadge.bringToFront();
        if (panelView != null && panelView.playRed != on) {
            panelView.playRed = on;
            panelView.invalidate();
        }
    }

    /** The Volume clamping menu: OFF, 10 %..95 % in fives (and the FM-1's own value if it's another, e.g. 33 %). */
    private void chooseClamp() {
        int cur = volClamp;
        if (cur == VolClamp.UNKNOWN) return;
        java.util.List<Integer> vals = new java.util.ArrayList<>();
        vals.add(VolClamp.OFF);
        boolean listed = cur == VolClamp.OFF;
        for (int c : VolClamp.choices()) {
            if (!listed && cur < c) {
                vals.add(cur);
                listed = true;
            }
            if (c == cur) listed = true;
            vals.add(c);
        }
        if (!listed) vals.add(cur);
        String[] labels = new String[vals.size()];
        int at = 0;
        for (int i = 0; i < labels.length; i++) {
            int x = vals.get(i);
            labels[i] = x == VolClamp.OFF ? tr("OFF (as loud as MASTER goes)") : trf("Never louder than {}%", x);
            if (x == cur) at = i;
        }
        dialog().setTitle(trf("Volume clamping (now {})", VolClamp.name(cur)))
                .setSingleChoiceItems(labels, at, (d, w) -> {
                    d.dismiss();
                    Fm1Port l = link;
                    if (l == null) return;
                    try {
                        l.send(VolClamp.set(vals.get(w)));   // (the FM-1 answers: the light follows its answer)
                    } catch (IOException e) {
                        Toast.makeText(this, tr("Couldn't reach the FM-1"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(tr("Cancel"), null)
                .show();
    }

    /** The strip and the knobs, as their buttons say. */
    private void showPanel() {
        knobsButton.setText(tr("Knobs"));
        lightsButton.setText(tr("Lights"));
        setSwitch(knobsButton, knobsOn);                   // on: lit teal; off: dark
        setSwitch(lightsButton, lightsOn);
        boolean stale = stale();
        panelView.showLights = lightsOn;
        boolean alone = simpleNow();                      // (the figure button's simple view: the FM-1's screen alone)
        panelView.setVisibility(lightsOn && !stale && !alone ? View.VISIBLE : View.GONE);
        knobsView.setVisibility(knobsOn && !stale && !alone ? View.VISIBLE : View.GONE);
        boolean told = (!knobsOn && !lightsOn) || firmwareNow().equals(prefs.getString("staleClosed", ""));
        staleBox.setVisibility(stale && !told && !alone ? View.VISIBLE : View.GONE);
        staleButton.setVisibility(stale && told ? View.VISIBLE : View.GONE);
        drawnStale = stale;
        knobsView.invalidate();
        ViewGroup.LayoutParams lp = panelView.getLayoutParams();
        lp.height = panelView.wanted();
        panelView.setLayoutParams(lp);
        panelView.invalidate();
    }


    // ---- the Contour Shuttle (Shuttle.java): turn the FM-1's knobs with a dial; everything shown big and said out loud ----

    private void startShuttle() {
        if (um == null || shuttle != null) return;
        shuttle = new Shuttle(this, um, new Shuttle.Listener() {
            @Override
            public void dial(int n) {
                shTurn(n);
            }

            @Override
            public void ring(int pos) {
                shRing = pos;
                main.removeCallbacks(shRingTick);
                if (pos != 0) main.post(shRingTick);
            }

            @Override
            public void button(int n, boolean down) {
                shButton(n, down);
            }

            @Override
            public void connected(boolean on) {
                if (voiceButton != null) voiceButton.setVisibility(on ? View.VISIBLE : View.GONE);
                if (on) shSay("Shuttle: " + SH_NAMES[shKnob], "Shuttle connected. " + spoken(SH_NAMES[shKnob]) + ".");
            }
        });
    }

    /** The ring held out: turns the knob again and again, faster the further out (as shuttle.rs's ring_speed). */
    private final Runnable shRingTick = new Runnable() {
        @Override
        public void run() {
            if (shRing == 0) return;
            int a = Math.min(7, Math.abs(shRing));
            int[] every = {0, 320, 220, 150, 110, 80, 60, 45}, clicks = {0, 1, 1, 1, 1, 2, 3, 4};
            shTurn(clicks[a] * Integer.signum(shRing));
            main.postDelayed(this, every[a]);
        }
    };

    private void shTurn(int clicks) {
        if (clicks == 0) return;
        if (shKnob == 7) {
            shMaster = Math.max(0, Math.min(1023, shMaster + clicks * 16));
            sendPanel(Panel.master(shMaster));
        } else {
            turnPanel(Panel.turn(shKnob, clicks));
        }
        long now = android.os.SystemClock.uptimeMillis();
        shTurned = shTurnedKnob == shKnob && now - shTurnedAt < 1500 ? shTurned + clicks : clicks;
        shTurnedKnob = shKnob;
        shTurnedAt = now;
        String all = locked && !extras.isEmpty() ? "  \u00B7  ALL" : "";
        shShow(shKnob == 7 ? "MASTER " + Math.round(shMaster / 10.23) + "%" + all
                : SH_NAMES[shKnob] + "  " + (shTurned > 0 ? "+" : "") + shTurned + all);
    }

    private void shButton(int n, boolean down) {
        if (n == 3) {                                         // SEL, pressed for as long as the button is held
            sendPanel(Panel.press(3, down));
            if (down) shShow("SEL");
            return;
        }
        if (down) {
            shDown[n] = android.os.SystemClock.uptimeMillis();
            shHeld[n] = false;
            main.postDelayed(() -> {
                if (shDown[n] > 0 && !shHeld[n] && android.os.SystemClock.uptimeMillis() - shDown[n] >= 590) {
                    shHeld[n] = true;
                    shHold(n);
                }
            }, 600);
        } else {
            boolean tap = shDown[n] > 0 && !shHeld[n] && android.os.SystemClock.uptimeMillis() - shDown[n] < 600;
            shDown[n] = 0;
            if (tap) shTap(n);
        }
    }

    private void shTap(int n) {
        switch (n) {
            case 1:
            case 2: {
                shKnob = (shKnob + (n == 1 ? 7 : 1)) % 8;
                String name = SH_NAMES[shKnob] + (shKnob == 7 ? " " + Math.round(shMaster / 10.23) + "%" : "");
                shSay(name, spoken(name));
                break;
            }
            case 4: {
                if (extras.isEmpty()) {
                    shSay(tr("Only one FM-1"), "Only one F M 1");
                    break;
                }
                java.util.List<Extra> order = new java.util.ArrayList<>(extras);
                order.sort((a, b) -> Integer.compare(a.info.getId(), b.info.getId()));
                Fm1Port l = link;
                int mine = l != null && l.info != null ? l.info.getId() : -1;
                Extra next = order.get(0);
                for (Extra e : order) if (e.info.getId() > mine) {
                    next = e;
                    break;
                }
                pick(next);
                main.postDelayed(() -> {
                    String[] st = shStatus();
                    shSay(st[0], st[1]);
                }, 900);                                      // once the link has moved over
                break;
            }
            case 5: {
                if (extras.isEmpty()) {
                    shSay(tr("Only one FM-1"), "Only one F M 1: the lock is for several");
                    break;
                }
                locked = !locked;
                prefs.edit().putBoolean("locked", locked).apply();
                showUnits();
                if (locked) shSay(tr("LOCKED: knobs move every FM-1"), "Locked. Knobs move every F M 1.");
                else shSay(tr("Unlocked: only the picked FM-1"), "Unlocked. Only this F M 1.");
                break;
            }
        }
    }

    private void shHold(int n) {
        if (n == 1) {
            String[] st = shStatus();
            shSay(st[0], st[1]);
        } else if (n == 2) {
            toggleVoice();
        } else if (n == 4) {
            if (extras.isEmpty()) {
                shSay(tr("Only one FM-1"), "Only one F M 1");
                return;
            }
            sideBySide = !sideBySide;
            prefs.edit().putBoolean("sideBySide", sideBySide).apply();
            for (Extra x : extras) x.changed = true;
            showUnits();
            String t = sideBySide ? "Side by side" : "One at a time";
            shSay(tr(t), t);                                  // (shown in the language picked, said in English)
        }
    }

    /** Where I am: shown, and said ("F M 1, 2 of 5. Knob 1. Locked."). */
    private String[] shStatus() {
        int total = extras.size() + 1, at = 1;
        Fm1Port l = link;
        int mine = l != null && l.info != null ? l.info.getId() : -1;
        for (Extra e : extras) if (e.info.getId() < mine) at++;
        String f, id;
        synchronized (this) {
            f = firmware;
            id = identity;
        }
        String name = unitName(at, f, id), of = total > 1 ? " of " + total : "", knob = SH_NAMES[shKnob];
        String lock = total > 1 ? (locked ? ". Locked" : ". Unlocked") : "";
        String shownOf = total > 1 ? " " + trf("of {}", total) : "";   // (shown in the language picked, said in English)
        return new String[] {name + shownOf + "  \u00B7  " + knob, spoken(name + of + ". " + knob + lock + ".")};
    }

    /** How a name sounds: "KNOB 1" -> "Knob 1", "FM-1" -> "F M 1". */
    private static String spoken(String t) {
        StringBuilder out = new StringBuilder();
        for (String w : t.replace("FM-1", "F M 1").replace(" \u00B7 ", ", ").split(" ")) {
            int letters = 0;
            boolean upper = true;
            for (char c : w.toCharArray()) {
                if (Character.isLetter(c)) letters++;
                if (Character.isLowerCase(c)) upper = false;
            }
            if (upper && letters > 2 && !w.equals("SLOOP")) w = w.charAt(0) + w.substring(1).toLowerCase();
            out.append(w).append(' ');
        }
        return out.toString().trim();
    }

    /** The Voice button (and holding Shuttle button 2): the spoken words on or off. Kept as a setting. */
    private void toggleVoice() {
        shSpeak = !shSpeak;
        prefs.edit().putBoolean("voice", shSpeak).apply();
        if (voiceButton != null) setSwitch(voiceButton, shSpeak);
        shShow(tr(shSpeak ? "Voice on" : "Voice off"));
        if (tts != null) tts.stop();
        if (shSpeak) speak("Voice on");
    }

    /** The Speak button (or V): the FM-1's screen read out loud, or not. */
    private void toggleSpeak() {
        speakScreen.toggle();
        setSwitch(speakButton, speakScreen.on);
        prefs.edit().putBoolean("speak", speakScreen.on).apply();
    }

    private void shSay(String show, String say) {
        shShow(show);
        if (shSpeak) speak(say);
    }

    private void speak(String text) {
        if (tts == null) {
            tts = new android.speech.tts.TextToSpeech(this, st -> {
                if (st == android.speech.tts.TextToSpeech.SUCCESS) tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "sh");
            });
            return;
        }
        tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "sh");
    }

    private final Runnable shHide = () -> {
        if (shLabel != null) shLabel.setVisibility(View.GONE);
    };

    /** Big, yellow, at the top, for a moment. */
    private void shShow(String text) {
        if (shLabel == null) {
            shLabel = new TextView(this);
            shLabel.setTextColor(0xffffd60a);
            shLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
            shLabel.setTypeface(Typeface.DEFAULT_BOLD);
            shLabel.setPadding(dp(22), dp(10), dp(22), dp(10));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xe6000000);
            bg.setCornerRadius(dp(16));
            bg.setStroke(dp(3), 0xffffd60a);
            shLabel.setBackground(bg);
            shLabel.setSingleLine(true);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            lp.topMargin = dp(36);
            ((FrameLayout) findViewById(android.R.id.content)).addView(shLabel, lp);
        }
        shLabel.setText(text);
        shLabel.setVisibility(View.VISIBLE);
        shLabel.bringToFront();
        main.removeCallbacks(shHide);
        main.postDelayed(shHide, 1800);
    }

    /** The debugger takes the whole window, dark like the Big Screen: the analyzer line, the table and suggestions,
     *  and every message decoded (macro steps marked). Back with the button at the top, or Back. */
    private void openDebugger() {
        if (debugView == null) {
            final int PAPER = 0xff16171b, AMBER = 0xfff5d76e, INK = 0xffe6e6e6, LINE = 0xff36383f;
            debugView = new FrameLayout(this);
            debugView.setBackgroundColor(PAPER);
            debugView.setClickable(true);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(button("\u25C0 " + tr("Back to the Big Screen"), v -> closeDebugger()));
            top.addView(button(tr("Copy report"), v -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("FM-1 protocol analyzer", Debug.report() + "\n" + Debug.log()));
                Toast.makeText(this, tr("Copied"), Toast.LENGTH_SHORT).show();
            }));
            top.addView(button(tr("Start again"), v -> Debug.clear()));
            col.addView(top);
            debugLine = text("", 15, AMBER);
            debugLine.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            debugLine.setPadding(dp(4), dp(8), dp(4), dp(8));
            col.addView(debugLine);
            View rule = new View(this);
            rule.setBackgroundColor(LINE);
            col.addView(rule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            LinearLayout panes = new LinearLayout(this);
            panes.setOrientation(LinearLayout.HORIZONTAL);
            debugReport = text("", 13, INK);
            debugReport.setTypeface(Typeface.MONOSPACE);
            android.widget.ScrollView left = new android.widget.ScrollView(this);
            left.setScrollbarFadingEnabled(false);
            left.addView(debugReport);
            left.setPadding(0, dp(8), dp(12), 0);
            panes.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            debugLog = text("", 12, 0xff9fd3ff);
            debugLog.setTypeface(Typeface.MONOSPACE);
            android.widget.ScrollView right = new android.widget.ScrollView(this);
            right.setScrollbarFadingEnabled(false);
            right.addView(debugLog);
            right.setPadding(dp(12), dp(8), 0, 0);
            panes.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            col.addView(panes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            debugView.addView(col);
            ((FrameLayout) findViewById(android.R.id.content)).addView(debugView,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        Debug.on = true;
        debugView.setVisibility(View.VISIBLE);
        debugView.bringToFront();
        main.removeCallbacks(debugTick);
        main.post(debugTick);
    }

    /** The Slot Editor over the whole window; its Back is where the button that opened it was. */
    private void openSlots() {
        if (slotsPage == null) {
            try {
                slotsPage = new SlotsPage(this, () -> link, this::closeSlots);
            } catch (org.json.JSONException | RuntimeException e) {
                android.util.Log.w("FM1Mirror", "slots", e);
                return;
            }
            ((FrameLayout) findViewById(android.R.id.content)).addView(slotsPage,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        SlotsPage p = slotsPage;
        // (a remote's or keyboard's focus never goes to what's behind the page)
        if (p.getVisibility() != View.VISIBLE || underPage == null) {
            underPage = (ViewGroup) ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
            underPage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        p.setVisibility(View.VISIBLE);
        p.bringToFront();
        p.post(() -> p.backAt(slotsButton));
        p.shown(true);
        p.land();
    }

    private void closeSlots() {
        SlotsPage p = slotsPage;
        if (p == null) return;
        if (p.writing()) { toast(tr("Saving in the FM-1: one moment.")); return; }
        p.shown(false);
        p.setVisibility(View.GONE);
        if (underPage != null) underPage.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        slotsButton.requestFocus();
    }

    void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    /** Android calls the FM-1's USB sound a microphone: asked for, then `then`. */
    void askMic(Runnable then) {
        micGranted = then;
        requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 10);
    }

    void pickSlotFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        try { startActivityForResult(i, SlotsPage.REQ_FILE); } catch (Exception e) { toast(tr("This device has no file picker")); }
    }

    /** A picked file's name, without its ending. */
    private String fileName(Uri uri) {
        String n = null;
        try (android.database.Cursor c = getContentResolver().query(uri, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) n = c.getString(0);
        } catch (RuntimeException ignored) {
        }
        return n == null || n.isEmpty() ? "Sound" : n.replaceAll("\\.[A-Za-z0-9]+$", "");
    }

    private void closeDebugger() {
        Debug.on = false;
        if (debugView != null) debugView.setVisibility(View.GONE);
        main.removeCallbacks(debugTick);
    }

    /** What the FM-1 runs, for the macros: its firmware's name, else its USB name; "" while unknown. */
    private String macroFirmware() {
        String fw, id;
        synchronized (this) {
            fw = firmware;
            id = identity;
        }
        Fm1Port l = link;
        String s = fw != null ? Codec.firmwareName(fw, id) : "";
        if (id != null) s += " " + id;
        if (l != null && l.name != null) s += " " + l.name;
        if (shrubSeen) s += " SHRUB";
        return s;
    }

    /** The Macros panel: the macros for what the FM-1 runs, under their headings (Learn, Play, Perform...). A tap runs
     *  one; each press is shown big and gold, and said with Speak on. Stop lets go of everything held. */
    private void macrosMenu() {
        Macros.Family f = Macros.forFirmware(this, macroFirmware());
        if (f == null && macroFamilyPick != null) f = Macros.load(this, macroFamilyPick);
        if (f == null) {
            String[] names = {"SLOOP", "SHRUB"};
            dialog().setTitle(tr("Which firmware is on your FM-1?"))
                    .setItems(names, (d, w) -> {
                        macroFamilyPick = Macros.FILES[w];
                        macrosMenu();
                    })
                    .setNegativeButton(tr("Close"), null).show();
            return;
        }
        final Macros.Family fam = f;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(6), dp(16), dp(24));
        TextView about = text(tr("One tap does the presses for you: watch each one light up on the Big Screen. No macro ever presses SAVE."), 16, 0xffd0d0d0);
        list.addView(about);
        AlertDialog[] shown = new AlertDialog[1];
        String group = null;
        for (Macros.Macro m : fam.macros) {
            if (!m.group.equals(group)) {
                group = m.group;
                TextView h = text(group, 17, 0xff8a6d00);
                h.setTypeface(Typeface.DEFAULT_BOLD);
                h.setPadding(0, dp(14), 0, dp(2));
                list.addView(h);
            }
            Button b = button(m.name, v -> {
                if (m.confirm) {
                    dialog().setTitle(m.name).setMessage(m.about)
                            .setPositiveButton(tr("Do it"), (d, w) -> { if (shown[0] != null) shown[0].dismiss(); runMacro(m); })
                            .setNegativeButton(tr("Cancel"), null).show();
                } else {
                    if (shown[0] != null) shown[0].dismiss();
                    runMacro(m);
                }
            });
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setContentDescription(m.name + ". " + m.about);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), 0, dp(4));
            list.addView(b, lp);
            TextView a = text(m.about, 14, 0xffbdbdbd);
            a.setPadding(dp(8), 0, dp(8), dp(4));
            list.addView(a);
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setScrollbarFadingEnabled(false);              // (a scroll bar that stays: the list never looks cut off)
        sv.addView(list);
        AlertDialog.Builder d = dialog().setTitle(trf("Macros for {}", fam.name)).setView(sv)
                .setNegativeButton(tr("Close"), null);
        if (macroRun != null && macroRun.running()) d.setNeutralButton(tr("Stop"), (x, w) -> stopMacro());
        shown[0] = d.show();
    }

    /** The Chords panel in a dialog beside nothing: it scrolls, and closing it stops every chord sounding. */
    private void chordsMenu() {
        ChordsPanel cp = new ChordsPanel(this, new ChordsPanel.Host() {
            @Override public void midi(byte[] m) {
                played.keys.feed(m, 0, m.length);        // as the keyboard on the screen: the spyglass shows it too
                if (inputs != null) inputs.virtual(route(), m);
                else toFm1(m, 0);
                if (glass != null) glass.postInvalidate();
            }
            @Override public void quizMidi(byte[] m) {
                // as midi(), but not fed to `played`: the spyglass would name the chord and give the answer away
                Played.Tap t = played.keys.tap;                    // (a synth listening to the keys, Juno, still hears it)
                if (t != null) t.feed(m, 0, m.length);
                if (inputs != null) inputs.virtual(route(), m);
                else toFm1(m, 0);
            }
            @Override public int[] keysDown() { return played.keysDown(); }
            @Override public String tr(String s) { return I18n.tr(s); }
            @Override public boolean connected() { return link != null; }
            @Override public void saveMidi(byte[] file, String name) { saveChordsMidi(file, name); }
            @Override public void pickAudio(java.util.function.Consumer<Uri> got) {
                pickedAudio = got;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
                try { startActivityForResult(i, REQ_CHORDS_AUDIO); }
                catch (Exception e) { pickedAudio = null; Toast.makeText(MainActivity.this, tr("No file picker on this device"), Toast.LENGTH_LONG).show(); }
            }
            @Override public void getRich(Runnable done) { downloadRich(done); }
            @Override public void askMic(Runnable granted) {
                if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) { granted.run(); return; }
                micGranted = granted;
                requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 10);
            }
        });
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setScrollbarFadingEnabled(false);
        // the sections under the progression, as on the desktop (Chords, press H)
        Band band = new Band(this, cp);
        Analyze analyze = new Analyze(this, cp);
        ChordTraining training = new ChordTraining(this, cp);
        MelodyCourse melody = new MelodyCourse(this, cp);
        cp.addSection(band.view());
        cp.addSection(analyze.view());
        cp.addSection(training.view());
        cp.addSection(melody.view());
        sv.addView(cp.view);
        AlertDialog d = dialog().setTitle(tr("Chords")).setView(sv).setNegativeButton(tr("Close"), null).create();
        d.setOnDismissListener(x -> { band.stop(); analyze.stop(); training.stop(); melody.stop(); cp.close(); });
        d.show();
        cp.opened();
    }

    private void saveChordsMidi(byte[] file, String name) {
        chordsFile = file;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/midi");
        i.putExtra(Intent.EXTRA_TITLE, name);
        try {
            startActivityForResult(i, REQ_CHORDS_MIDI);
        } catch (Exception e) {                          // no file picker (a Fire Stick): into the app's Music folder
            chordsFile = null;
            try {
                java.io.File dir = getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC);
                java.io.File f = new java.io.File(dir, name);
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(file); }
                Toast.makeText(this, tr("Saved:") + " " + f.getPath(), Toast.LENGTH_LONG).show();
            } catch (Exception x) {
                Toast.makeText(this, tr("Couldn't save the MIDI file"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void runMacro(Macros.Macro m) {
        stopMacro();
        if (link == null) {
            Toast.makeText(this, tr("Connect your FM-1 first."), Toast.LENGTH_SHORT).show();
            return;
        }
        macrosButton.setText(tr("Stop macro"));
        macrosButton.setOnClickListener(v -> stopMacro());
        shShow(m.name);
        if (speakScreen != null && speakScreen.on) speak(m.name);
        macroRun = new Macros.Run(m, main, new Macros.Out() {
            @Override public void panel(byte[] b) { sendPanel(b); }
            @Override public void raw(byte[] b) {
                Fm1Port l = link;
                if (l == null) return;
                try { l.send(b); } catch (IOException e) { lost = true; }
            }
            @Override public void step(String what) {
                Debug.label = m.name + ": " + what;
                shShow(what);
                if (speakScreen != null && speakScreen.on) speak(what);
            }
            @Override public void done(String name) {
                Debug.label = null;
                macrosButton.setText(tr("Macros"));
                macrosButton.setOnClickListener(v -> macrosMenu());
            }
        });
    }

    private void stopMacro() {
        Macros.Run r = macroRun;
        macroRun = null;
        if (r != null) r.stop();
    }

    /** A Big Knobs / remote press message to the FM-1: as it is to a Big Screen build, as Charles Vestal's remote to fm1-base. */
    private void sendPanel(byte[] m) {
        if (m.length == 8 && m[4] == 7 && m[5] >= 14 && m[6] == 1) {   // a key down: its bird, for the spyglass (Birds)
            Birds.key(m[5] - 14);
            if (glass != null) glass.invalidate();
        }
        if (m.length == 8 && m[4] == 6) mute.turned((m[5] & 127) | (m[6] & 127) << 7);
        Fm1Port l = link;
        if (l == null) return;
        // Over Wi-Fi the FM-1 sends back its screen, not its notes: the spyglass hears the keys played here instead
        // (key 0 = F3, the FM-1's keys at its middle octave; over the cable and Bluetooth the FM-1's own notes come back)
        if (l.wifi != null && m.length == 8 && m[4] == 7 && m[5] >= 14 && m[5] < 14 + 27) {
            int note = 53 + m[5] - 14;
            played.keys.feed(m[6] == 1 ? new byte[] {(byte) 0x90, (byte) note, 100} : new byte[] {(byte) 0x80, (byte) note, 0}, 0, 3);
            if (glass != null) glass.postInvalidate();
        }
        try {
            if (baseOn) {
                Fm1Base.panel.take(m);
                byte[] c = Fm1Base.panel.console();            // keys: also through the console (fm1-base#105)
                if (c != null) l.send(c);
                byte[] f = Fm1Base.panel.next();
                if (f != null) l.send(f);
            } else {
                l.send(m);
            }
        } catch (IOException e) {
            lost = true;
        }
        if (locked)
            for (Extra x : extras) x.sendPanel(m); // locked: every FM-1's knob turns too
    }

    private void toggleSmooth() {
        smoothOn = !smoothOn;
        prefs.edit().putBoolean("smooth", smoothOn).apply();
        synchronized (this) {
            changed = true; // repaint it the other way
        }
        setMirror(true); // it's the mirror that's smooth: show it
    }

    /** The buttons say what they do, and the hidden mirror keeps a way back. */
    private void showMirrors() {
        mirrorButton.setText(tr("Mirror"));                // on: lit teal; off: dark (short: the bar fits)
        smoothButton.setText(tr("Smooth"));
        setSwitch(mirrorButton, mirrorOn);
        setSwitch(smoothButton, smoothOn);
        showMirror.setVisibility(mirrorOn ? View.GONE : View.VISIBLE);
    }

    private void nextLook() {
        Codec.Look[] all = Codec.Look.values();
        setLook(all[(look.ordinal() + 1) % all.length]);
    }

    /** A long press on the look button (as the desktop's Look menu): the screen's colors, and the app's Language. */
    private void lookMenu() {
        Codec.Look[] all = Codec.Look.values();
        String[] items = new String[all.length + 1];
        for (int i = 0; i < all.length; i++) items[i] = (all[i] == look ? "✓ " : "    ") + tr(all[i].label);
        items[all.length] = trf("Language: {} ›", languageName());
        dialog().setTitle(tr("Screen colors and language"))
                .setItems(items, (d, w) -> {
                    if (w < all.length) setLook(all[w]);
                    else languageMenu();
                })
                .setNegativeButton(tr("Close"), null).show();
    }

    /** The language picked: Automatic (the device's own), or one of them in its own name. */
    private String languageName() {
        String c = I18n.choice();
        for (String[] l : I18n.LANGS) if (l[0].equals(c)) return l[1];
        return tr("Automatic") + " (" + I18n.LANGS[I18n.system()][1] + ")";
    }

    /** The Language list: Automatic (the device's language), English, Español, … Kept as "language"; the bar, the
     *  menus and the help change at once. */
    private void languageMenu() {
        String[] items = new String[I18n.LANGS.length + 1];
        items[0] = tr("Automatic") + " (" + I18n.LANGS[I18n.system()][1] + ")";
        int at = 0;
        for (int i = 0; i < I18n.LANGS.length; i++) {
            items[i + 1] = I18n.LANGS[i][1];
            if (I18n.LANGS[i][0].equals(I18n.choice())) at = i + 1;
        }
        dialog().setTitle(tr("Language"))
                .setSingleChoiceItems(items, at, (d, w) -> {
                    String key = w == 0 ? "auto" : I18n.LANGS[w - 1][0];
                    prefs.edit().putString("language", key).apply();
                    I18n.set(key);
                    d.dismiss();
                    relabel();
                })
                .setNegativeButton(tr("Close"), null).show();
    }

    /** Every word on show again in the language in use (the dialogs take it as they open). */
    private void relabel() {
        updateButton.setText(tr("Update FM-1"));
        speakButton.setText(tr("Speak"));
        speakButton.setContentDescription(tr("Speak the screen"));
        voiceButton.setText(tr("Voice"));
        birdsButton.setText(tr(Birds.packInstalled(this) ? "Upload bird song" : "Get bird pack"));
        sweetLight.setText(tr("Sweeten"));
        staleButton.setText(tr("Get Knobs and Lights ›"));
        spyglassButton.setText(tr("Spyglass"));
        lookButton.setText(tr(look.label));
        fullButton.setText(tr("Full screen"));
        languageButton.setText(languageName());
        moreVersion.setText(versionLine());
        for (Cards.Card k : cards()) k.retitle();
        showMirror.setText(tr("Show mirror"));
        staleText.setText(tr("No Big Knobs or Key Lights yet: this firmware needs its new version."));
        staleGet.setText(tr("Get it at aikellogg.com ›"));
        staleClose.setContentDescription(tr("Close"));
        mellotronButton.setText(soundLabel());
        showMirrors();
        showClamp();
        showPanel();
        showLink();
        showUnits();
        showPair();
        shown = "";                                   // (the help page: drawn again)
        update();
        applyView();
        barScale = -1f;                               // (every button sized again for its new words)
        bar.post(this::fitBar);
    }

    private void setLook(Codec.Look l) {
        look = l;
        lookButton.setText(tr(look.label));
        prefs.edit().putString("look", look.name()).apply();
        synchronized (this) {
            changed = true;
        }
        screen.invalidate();
    }

    /** Full screen: only the FM-1's screen, no bar, no system bars. Tap the screen to come back. */
    /** Back (the gesture or the button) leaves full screen first: the bar, tabs and Side by side come back. */
    @Override
    public void onBackPressed() {
        if (debugView != null && debugView.getVisibility() == View.VISIBLE) { closeDebugger(); return; }
        if (slotsPage != null && slotsPage.getVisibility() == View.VISIBLE) { closeSlots(); return; }
        if (full) {
            setFull(false);
            return;
        }
        super.onBackPressed();
    }

    private void setFull(boolean on) {
        if (on && !full) {
            int told = prefs.getInt("fullHint", 0);     // said the first few times only
            if (told < 3) {
                prefs.edit().putInt("fullHint", told + 1).apply();
                Toast.makeText(this, tr("Tap the screen (or go Back) to bring the buttons back"), Toast.LENGTH_LONG).show();
            }
        }
        full = on;
        barAsleep = false;
        applyView();
        showClamp();
        if (on) main.removeCallbacks(sleepBar);
        else wakeBar();
        if (android.os.Build.VERSION.SDK_INT < 30) {
            // (Android 10 and older, e.g. a Fire TV Stick on Fire OS 6: the older flags)
            getWindow().getDecorView().setSystemUiVisibility(on
                    ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    : View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            return;
        }
        WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) {
            if (on) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else {
                c.show(WindowInsets.Type.systemBars());
            }
        }
    }

    // ---- views (sizes in dp, so a big system font size can't overflow them)

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private void heading(String s) {
        TextView t = text(s, 30, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(12), 0, dp(12));
        panel.addView(t);
    }

    /** A heading with, beside it, the big way to a Big Screen firmware (aikellogg.com, Make a Big Screen). */
    private void headingWithBigScreen(String s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text(s, 30, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(12), dp(24), dp(12));
        row.addView(t);
        Button b = button(tr("Get a Big Screen firmware at aikellogg.com \u203A"), v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MAKE_BIG_SCREEN))));
        b.setTextSize(22);
        b.setMinHeight(dp(60));
        b.setPadding(dp(20), dp(8), dp(20), dp(8));
        row.addView(b);
        panel.addView(row);
    }

    /** Any firmware without Big Screen: the big way to one (aikellogg.com, Make a Big Screen). */
    private void makeBig() {
        TextView t = text(tr("You need to install a Big Screen firmware of your choice."), 28, 0xffffd21f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(8), 0, dp(8));
        panel.addView(t);
        Button b = button(tr("Choose one at aikellogg.com  \u203A"), v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MAKE_BIG_SCREEN))));
        b.setTextSize(26);
        b.setMinHeight(dp(64));
        b.setPadding(dp(24), dp(10), dp(24), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        panel.addView(b, lp);
    }

    private void body(String s) {
        TextView t = text(s, 22, TEXT);
        t.setPadding(0, dp(6), 0, dp(6));
        panel.addView(t);
    }

    /** A dialog whose buttons look like the app's own: black bold text on yellow, big (the system's thin blue text
     *  is hard to read). Every dialog in the app is made with this. */
    AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this) {
            @Override
            public AlertDialog create() {
                AlertDialog d = super.create();
                d.setOnShowListener(x -> {
                    for (int which : new int[] {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE}) {
                        Button b = d.getButton(which);
                        if (b == null || b.getVisibility() != View.VISIBLE || b.getText().length() == 0) continue;
                        b.setAllCaps(false);
                        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                        b.setTextColor(ProLook.buttonText());
                        b.setTypeface(Typeface.DEFAULT_BOLD);
                        b.setBackground(buttonLook());
                        b.setPadding(dp(16), dp(8), dp(16), dp(8));
                        if (b.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                            android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) b.getLayoutParams();
                            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
                            b.setLayoutParams(lp);
                        }
                    }
                });
                return d;
            }
        };
    }

    /** The bar's buttons at their usual size (20 dp text) when they fit; else a little smaller, all alike, so nothing is
     *  ever cut off on a narrower screen or with a longer label ("Sound: strings"). */
    private float barScale = -1f;
    /** How the cards were last placed ("wide" / "narrow"): they move only when that changes (the remote's focus stays). */
    private String placed = "";

    /** The labels a button can show (its widest sets its width, so a label changing never moves the bar). */
    private final java.util.Map<Button, String[]> labelsOf = new java.util.HashMap<>();
    /** The bar's switches and whether each is on (lit teal with a green light). */
    private final java.util.Map<Button, Boolean> switches = new java.util.HashMap<>();

    private String[] labels(Button b) {
        if (b == mellotronButton) {
            java.util.List<String> l = new java.util.ArrayList<>();
            for (String x : Sounds.installed(this)) l.add(trf("Sound: {}", Rich.ID.equals(x) ? "Rich" : x));
            l.add(trf("Sound: {}", "FM-1"));
            return l.toArray(new String[0]);
        }
        if (b == lookButton) {
            Codec.Look[] all = Codec.Look.values();
            String[] l = new String[all.length];
            for (int i = 0; i < all.length; i++) l[i] = tr(all[i].label);
            return l;
        }
        if (b == clampButton) return new String[] {trf("Volume clamping: {}", "95%")};
        if (b == languageButton) return new String[] {languageName()};
        String[] l = labelsOf.get(b);
        if (l == null) return new String[] {b.getText().toString()};
        String[] t = new String[l.length];                   // (kept in English: the words in the language in use)
        for (int i = 0; i < l.length; i++) t[i] = tr(l[i]);
        return t;
    }

    private boolean glassAside;

    /** Once a session, with the FM-1's screen on show: a spyglass over it goes to the empty room at its right (dragged
     *  back over it afterwards, it stays there). */
    private void glassAside() {
        if (glassAside || glass == null || screen == null) return;
        int W = stage.getWidth(), H = stage.getHeight();
        int side = Math.min(screen.getWidth(), screen.getHeight());
        if (W <= 0 || side <= 0) return;
        glassAside = true;
        float sl = screen.getLeft() + (screen.getWidth() - side) / 2f, sr = sl + side, st = screen.getTop() + (screen.getHeight() - side) / 2f, sb = st + side;
        int g = glass.size();
        float gx = glass.getX(), gy = glass.getY();
        float ox = Math.max(0, Math.min(gx + g, sr) - Math.max(gx, sl)), oy = Math.max(0, Math.min(gy + g, sb) - Math.max(gy, st));
        if (ox * oy < 0.25f * g * g) return;                    // (mostly off the screen already: where you put it)
        int m = dp(8), room = Math.round(W - sr) - 2 * m;
        if (room < dp(120)) return;                             // (no room at the right: leave it)
        int px = Math.min(Math.min(g, room), H - 2 * m);
        int top = figure != null && figure.getVisibility() == View.VISIBLE ? figure.getBottom() + m : m;
        glass.putAt(sr + m + (room - px) / 2f, Math.max(top, (H - px) / 2f), px);
    }

    private final java.util.List<Button> moreItems = new java.util.ArrayList<>();
    private Button moreButton;
    private LinearLayout moreList;
    private TextView moreVersion;
    private android.app.Dialog moreDialog;

    /** More…: the buttons that aren't on the bar, big, one under the other (the remote's D-pad goes down the list). */
    private void showMore() {
        if (moreDialog == null) {
            ScrollView sc = new ScrollView(this);
            sc.addView(moreList);
            moreDialog = new android.app.Dialog(this);
            moreDialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            moreDialog.setContentView(sc);
            moreDialog.setCanceledOnTouchOutside(true);
        }
        moreDialog.show();
        android.view.Window w = moreDialog.getWindow();
        if (w != null) w.setLayout(Math.min(dp(520), getResources().getDisplayMetrics().widthPixels * 9 / 10), ViewGroup.LayoutParams.WRAP_CONTENT);
        for (Button b : moreItems) if (b.getVisibility() == View.VISIBLE) { b.requestFocus(); break; }
    }

    private Cards.Card[] cards() {
        return new Cards.Card[] {cardScreen, cardSound, cardFm1, cardHelp};
    }

    /** A bar button in the new look: gray, light-gray words, lit yellow when pressed (a switch keeps its own look). */
    private void newLook(Button b) {
        b.setMinHeight(dp(40));
        b.setMinimumHeight(dp(40));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setLayoutParams(new ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Boolean on = switches.get(b);
        if (on != null) {
            switches.remove(b);
            setSwitch(b, on);
            return;
        }
        b.setBackground(Cards.pill(dp(1)));
        b.setTextColor(Cards.ink(Cards.PILL_INK, Cards.DARK_INK));
    }

    /** A switch you can see: on, lit teal with a small green light; off, dark (the light's room kept: same size). */
    private void setSwitch(Button b, boolean on) {
        if (b == null) return;
        Boolean was = switches.put(b, on);
        if (was != null && was == on) return;
        b.setBackground(Cards.switchLook(dp(1), on));
        b.setTextColor(Cards.ink(on ? Color.WHITE : Cards.PILL_INK, on ? Color.WHITE : Cards.PILL_INK));
        b.setCompoundDrawables(Cards.light(dp(1), on), null, null, null);
        b.setCompoundDrawablePadding(dp(5));
        b.setAlpha(1f);
    }

    /** A button's width at scale s: its widest label, its padding, a switch's light. */
    private int widthAt(Button b, android.graphics.Paint paint, float s) {
        float w = 0;
        for (String l : labels(b)) w = Math.max(w, paint.measureText(l));
        w = w * 1.08f + dp(4);                              // slack: exactly the text's width cut its last letters ("Mirr…")
        return Math.round((w + dp(18) * 2) * s) + (switches.containsKey(b) ? dp(12) + dp(5) : 0);
    }

    private int marginAt(float s) {
        return Math.max(dp(2), Math.round(dp(4) * s));
    }

    /** A card's width with every shown button on one line, at scale s. */
    private float needOf(Cards.Card k, android.graphics.Paint paint, float s) {
        return needOf(k, paint, s, true);
    }

    /** (withTitle false: as if what the FM-1 runs weren't shown.) */
    private float needOf(Cards.Card k, android.graphics.Paint paint, float s, boolean withTitle) {
        float need = k.getPaddingLeft() + k.getPaddingRight();
        for (int i = 0; i < k.flow.getChildCount(); i++) {
            View c = k.flow.getChildAt(i);
            if (c == title ? !withTitle : c.getVisibility() == View.GONE) continue;
            if (c instanceof Button) need += widthAt((Button) c, paint, s) + 2 * marginAt(s);
            else {
                c.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) c.getLayoutParams();
                need += c.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            }
        }
        k.name.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return Math.max(need, k.name.getMeasuredWidth() + k.getPaddingLeft() + k.getPaddingRight());
    }

    /** A card's height, its buttons wrapped into `inner` wide, at scale s. */
    private int heightOf(Cards.Card k, android.graphics.Paint paint, float s, float inner) {
        float x = 0;
        int lines = 0;
        for (int i = 0; i < k.flow.getChildCount(); i++) {
            View c = k.flow.getChildAt(i);
            if (c.getVisibility() == View.GONE) continue;
            float w = c instanceof Button ? widthAt((Button) c, paint, s) + 2 * marginAt(s) : c.getMeasuredWidth();
            if (lines == 0) lines = 1;
            if (x > 0 && x + w > inner) {
                lines++;
                x = 0;
            }
            x += w;
        }
        return k.getPaddingTop() + k.getPaddingBottom() + k.name.getMeasuredHeight() + k.name.getPaddingBottom() + lines * (dp(40) + 2 * dp(2));
    }

    /**
     * The cards, as on the desktop: four across when the window is wide (landscape: one line each, each as wide as its
     * buttons need, so the bar is no taller than the old one-row bar and the FM-1's screen keeps its size); two rows of
     * two when narrow (portrait: the buttons wrap, as big as they can be while the FM-1's screen still has the whole
     * width). Smaller, all alike, until everything fits; nothing is cut off.
     */
    private void fitBar() {
        View root = (View) bar.getParent();
        if (root == null || cardScreen == null) return;
        int W = root.getWidth() - root.getPaddingLeft() - root.getPaddingRight(), H = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
        int avail = W - bar.getPaddingLeft() - bar.getPaddingRight();
        if (avail <= 0 || H <= 0) return;
        boolean wide = W > H;
        int gap = dp(8);
        android.graphics.Paint paint = new android.graphics.Paint(mellotronButton.getPaint());
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 20, getResources().getDisplayMetrics()));
        Cards.Card[] ks = cards();
        if (title.getMaxWidth() != dp(wide ? 190 : 260)) title.setMaxWidth(dp(wide ? 190 : 260));
        float s = 1f;
        if (wide) {
            boolean withTitle = true;
            for (int pass = 0; pass < 2; pass++) {
                withTitle = pass == 0;
                for (s = 1f; s > 0.3f; s -= 0.02f) {
                    float need = gap * (ks.length - 1);
                    for (Cards.Card k : ks) need += needOf(k, paint, s, withTitle);
                    if (need <= avail) break;
                }
                // what the FM-1 runs: only while it leaves the buttons readable (squeezed, they were too small)
                if (s >= 0.7f) break;
            }
            int tv = withTitle ? View.VISIBLE : View.GONE;
            if (title.getVisibility() != tv) title.setVisibility(tv);
        } else {
            if (title.getVisibility() != View.VISIBLE) title.setVisibility(View.VISIBLE);
            int others = 0;
            for (View v : new View[] {unitsScroll, panelView, staleBox})
                if (v != null && v.getVisibility() == View.VISIBLE) others += v.getHeight();
            int budget = H - W - others;                        // the bar's room while the screen keeps the whole width
            float inner = (avail - gap) / 2f;
            for (s = 1f; s > 0.6f; s -= 0.05f) {
                int h = bar.getPaddingTop() + bar.getPaddingBottom();
                for (int r = 0; r < 2; r++) {
                    int rowH = 0;
                    for (int j = 0; j < 2; j++) {
                        Cards.Card k = ks[r * 2 + j];
                        needOf(k, paint, s);                    // (measures its words)
                        rowH = Math.max(rowH, heightOf(k, paint, s, inner - k.getPaddingLeft() - k.getPaddingRight()));
                    }
                    h += rowH + 2 * dp(2);
                }
                if (h <= budget) break;
            }
        }
        s = Math.max(s, 0.3f);
        String how = wide ? "wide" : "narrow";
        if (!how.equals(placed)) {                              // the cards to their rows
            placed = how;
            for (LinearLayout row : barRows) row.removeAllViews();
            for (int i = 0; i < ks.length; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                lp.setMargins(i % (wide ? 4 : 2) == 0 ? 0 : gap / 2, dp(2), i % (wide ? 4 : 2) == (wide ? 3 : 1) ? 0 : gap / 2, dp(2));
                barRows[wide ? 0 : i / 2].addView(ks[i], lp);
            }
            barRows[1].setVisibility(wide ? View.GONE : View.VISIBLE);
        }
        for (Cards.Card k : ks) {                               // wide: each card as wide as its buttons need (the rest shared)
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) k.getLayoutParams();
            float weight = wide ? needOf(k, paint, s, title.getVisibility() == View.VISIBLE) : 1f;
            if (Math.abs(lp.weight - weight) > 0.5f) {
                lp.weight = weight;
                k.setLayoutParams(lp);
            }
        }
        boolean same = Math.abs(s - barScale) < 0.005f;
        barScale = s;
        for (Cards.Card k : ks)
            for (int i = 0; i < k.flow.getChildCount(); i++) {
                if (!(k.flow.getChildAt(i) instanceof Button)) continue;
                Button b = (Button) k.flow.getChildAt(i);
                int width = widthAt(b, paint, s), m = marginAt(s);
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) b.getLayoutParams();
                if (same && lp.width == width) continue;
                b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20 * s);
                b.setPadding(Math.round(dp(18) * s), dp(6), Math.round(dp(18) * s), dp(6));
                if (lp.width != width || lp.leftMargin != m) {
                    lp.width = width;
                    lp.setMargins(m, dp(2), m, dp(2));
                    b.setLayoutParams(lp);
                }
            }
    }

    /** What shows: the whole app, or (the figure button) the FM-1's screen alone; full screen hides the bar too. Help
     *  on show (no FM-1 yet, an install) always has the bar: its Wi-Fi and other ways in are there. */
    private void applyView() {
        boolean help = panelScroll != null && panelScroll.getVisibility() == View.VISIBLE;
        boolean alone = simple && !help;
        int want = full || alone ? View.GONE : barAsleep ? View.INVISIBLE : View.VISIBLE;
        if (bar.getVisibility() != want) bar.setVisibility(want);
        if (figure != null) {
            int f = full || help ? View.GONE : View.VISIBLE;   // (always there otherwise: the simple view never leaves you without the bar)
            if (figure.getVisibility() != f) figure.setVisibility(f);
            figure.setContentDescription(tr(simple ? "Simple view: the FM-1's screen alone" : "Full view: the whole app"));
        }
        if (unitsScroll != null) unitsScroll.setVisibility(alone ? View.GONE : View.VISIBLE);
        if (panelView != null) showPanel();
        if (controlsView != null) showControls();
        if (screen != null) screen.invalidate();
    }

    /** The figure button: the FM-1's screen alone, as big as it goes (simple), or the whole app. Remembered. */
    private void setSimple(boolean on) {
        simple = on;
        prefs.edit().putBoolean("simpleView", on).apply();
        figure.setSimple(on, true);
        for (Extra x : extras) x.changed = true;         // (several FM-1s: their screens in a grid)
        glassAside = false;                               // (the screen's size changed: the spyglass off it again)
        applyView();
        if (!on) bar.post(this::fitBar);
    }

    /** The simple view right now (not while help is on show). */
    private boolean simpleNow() {
        return simple && (panelScroll == null || panelScroll.getVisibility() != View.VISIBLE);
    }

    /** Every button's look: rounded yellow, black bold text; pressed a deeper yellow; with the remote's focus on it (a
     *  TV) white with a thick blue edge, so you can see where you are. */
    private android.graphics.drawable.StateListDrawable buttonLook() {
        return ProLook.button(getResources().getDisplayMetrics().density);
    }

    /** A button's look with its own colour (fill, edge): the Wi-Fi light is green while the FM-1 comes over Wi-Fi. */
    private android.graphics.drawable.StateListDrawable buttonLook(int fill, int edge) {
        float r = dp(14);
        android.graphics.drawable.GradientDrawable on = new android.graphics.drawable.GradientDrawable();
        on.setColor(Color.WHITE);
        on.setStroke(dp(4), 0xff2f7cf6);
        on.setCornerRadius(r);
        android.graphics.drawable.GradientDrawable down = new android.graphics.drawable.GradientDrawable();
        down.setColor(0xffe0b800);
        down.setCornerRadius(r);
        android.graphics.drawable.GradientDrawable off = new android.graphics.drawable.GradientDrawable();
        off.setColor(fill);
        off.setStroke(dp(1), edge);
        off.setCornerRadius(r);
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, on);
        bg.addState(new int[] {android.R.attr.state_pressed}, down);
        bg.addState(new int[] {}, off);
        return bg;
    }

    Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        b.setTextColor(ProLook.buttonText());
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(buttonLook());
        b.setStateListAnimator(null);              // (no grey shadow under it)
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(6), dp(6), dp(6), dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private void row(View... views) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : views) r.addView(v);
        panel.addView(r);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    /** Test builds only: DARK-1-like moving perspective grid at ~30 fps, a still bar at the top (small changes when "calm"
     *  is asked: --ez calm true moves only a little cursor). */
    private void startTestGrid() {
        testGrid = true;
        final boolean calm = getIntent().getBooleanExtra("calm", false);
        if (getIntent().getBooleanExtra("old", false)) screen.SMOOTH_BUDGET_MS = Long.MAX_VALUE / 1000000000L;
        Thread t = new Thread(() -> {
            final int n = Codec.SIZE;
            final int[] next = new int[n * n];
            for (int f = 0; ; f++) {
                {
                    for (int y = 0; y < n; y++)
                        for (int x = 0; x < n; x++) {
                            int c = 0xff0a1430;
                            if (y < 30) c = (x / 8 % 2 == 0) ? 0xffffd60a : 0xff202020;
                            else if (!calm && y > 90) {
                                double z = 4000.0 / (y - 80), wx = (x - n / 2) * z / 40;
                                if (((int) (z + f * 0.8) % 10 == 0) || ((int) Math.floor(wx + 1000) % 6 == 0)) c = 0xff40a0ff;
                            } else if (calm && y > 100 && y < 112 && x > 100 && x < 100 + (f % 30) * 3) c = 0xffffffff;
                            next[y * n + x] = c;
                        }
                }
                synchronized (MainActivity.this) {
                    System.arraycopy(next, 0, pixels, 0, next.length);
                    changed = true;
                }
                testFrameAt = android.os.SystemClock.uptimeMillis();
                if (screen != null) screen.postInvalidateOnAnimation();
                try { Thread.sleep(33); } catch (InterruptedException e) { return; }
            }
        }, "TestGrid");
        t.setDaemon(true);
        t.start();
    }
    private volatile long testFrameAt;

    /** The FM-1's 240x240 screen, the biggest square that fits; nearest scaling keeps its letters crisp blocks,
     *  and Smooth draws a bigger, smoothed copy instead. */
    private final class ScreenView extends View {
        private final Bitmap bitmap = Bitmap.createBitmap(Codec.SIZE, Codec.SIZE, Bitmap.Config.ARGB_8888);
        private final int[] argb = new int[Codec.SIZE * Codec.SIZE];
        private final Paint paint = new Paint(), hint = new Paint(), frame = new Paint(Paint.ANTI_ALIAS_FLAG), black = new Paint();
        private final Rect src = new Rect(0, 0, Codec.SIZE, Codec.SIZE), dst = new Rect();
        private final int smoothSize = Codec.SIZE * Codec.SMOOTH_SCALE;
        private final Bitmap smooth = Bitmap.createBitmap(smoothSize, smoothSize, Bitmap.Config.ARGB_8888);
        private final Rect smoothSrc = new Rect(0, 0, smoothSize, smoothSize);
        /** Smooth runs on a thread of its own (a whole screen takes about half a second on a small tablet): the newest
         *  picture waiting for it, the last one it smoothed, its work and the finished copy the screen takes from. */
        private final Object smoothLock = new Object();
        private int[] smoothWant;
        private long smoothWantAt, smoothShownAt;
        private final int[] smoothFrom = new int[Codec.SIZE * Codec.SIZE];
        private boolean smoothedOnce;
        private final int[] smoothWork = new int[smoothSize * smoothSize], smoothDone = new int[smoothSize * smoothSize];
        /** The smooth picture has been drawn once (until then the plain one shows). */
        private boolean smoothReady;
        /** The smooth picture is today's: false while the screen changes too much to smooth in time (DARK-1's moving
         *  grid, a busy animation); the plain picture shows then, softened, and Smooth catches up once it calms. */
        private volatile boolean smoothFresh = true;
        /** How long smoothing takes on this device, ns per FM-1 pixel (measured; starts at a small tablet's). */
        private double smoothNsPerPixel = 6000;
        /** Smoothing one picture may take this long; more and it would show late (1.6.37). */
        private static final long SMOOTH_CALM_MS = 250;
        private long SMOOTH_BUDGET_MS = 120;   // (test builds: --ez old true = 1.6.36's way, never skipped)
        private Thread smoother;

        ScreenView(Context c) {
            super(c);
            paint.setFilterBitmap(false);
            paint.setAntiAlias(false);
            black.setColor(Color.BLACK);
        }

        private void smoothLater(int[] picture) {
            synchronized (smoothLock) {
                smoothWant = picture;
                smoothWantAt = android.os.SystemClock.uptimeMillis();
                smoothLock.notify();
            }
            if (smoother == null) {
                smoother = new Thread(this::smoothing, "Smooth");
                smoother.setDaemon(true);
                smoother.setPriority(Thread.NORM_PRIORITY - 1);
                smoother.start();
            }
        }

        /** Only around what changed since the last one, each spot by itself (1.6.36; before, one box around them all: a knob
         *  turning redid nearly the whole screen, and the picture fell behind). 1.6.37: when a picture would take longer
         *  than SMOOTH_BUDGET_MS to smooth (nearly all of it changing, frame after frame), it isn't smoothed: the plain
         *  picture shows at once, softened, and the newest is smoothed whole after SMOOTH_CALM_MS without such a change. */
        private void smoothing() {
            final int n = Codec.SIZE;
            int[] latest = null;     // the newest picture while Smooth is behind
            long latestAt = 0, aAt;
            long bigAt = 0;          // when the last too-big change came
            while (true) {
                int[] a;
                boolean catchUp = false;
                synchronized (smoothLock) {
                    while (smoothWant == null) {
                        long wait = 0;
                        if (latest != null) {
                            wait = SMOOTH_CALM_MS - (android.os.SystemClock.uptimeMillis() - bigAt);
                            if (wait <= 0) break;
                        }
                        try {
                            smoothLock.wait(Math.max(0, wait));
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (smoothWant != null) {
                        a = smoothWant;
                        aAt = smoothWantAt;
                        smoothWant = null;
                    } else {          // calm again: smooth the newest picture whole
                        a = latest;
                        aAt = latestAt;
                        catchUp = true;
                    }
                }
                java.util.List<int[]> boxes = smoothedOnce && !catchUp && latest == null ? Codec.changes(smoothFrom, a, n)
                        : java.util.Collections.singletonList(new int[] {0, 0, n, n});
                if (boxes.isEmpty()) continue; // nothing changed
                if (smoothedOnce && !catchUp) {
                    // behind already: measure this change against the newest picture (a cursor blinking won't keep
                    // Smooth from catching up; only another big change does)
                    java.util.List<int[]> step = latest != null ? Codec.changes(latest, a, n) : boxes;
                    long area = 0;
                    for (int[] b : step) area += (long) (b[2] - b[0]) * (b[3] - b[1]);
                    boolean tooBig = area * smoothNsPerPixel / 1e6 > SMOOTH_BUDGET_MS;
                    if (tooBig) bigAt = android.os.SystemClock.uptimeMillis();
                    if (tooBig || latest != null) {
                        latest = a;
                        latestAt = aAt;
                        if (smoothFresh) {
                            smoothFresh = false;
                            post(this::invalidate);
                        }
                        continue;
                    }
                }
                long t0 = System.nanoTime();
                smoothedOnce = true;
                latest = null;
                System.arraycopy(a, 0, smoothFrom, 0, a.length);
                long done = 0;
                for (int[] b : boxes) {
                    final int[] r = Codec.smoothInto(a, n, smoothWork, b[0], b[1], b[2], b[3]);
                    done += (long) (b[2] - b[0]) * (b[3] - b[1]);
                    synchronized (smoothDone) {
                        for (int y = r[1]; y < r[3]; y++)
                            System.arraycopy(smoothWork, y * smoothSize + r[0], smoothDone, y * smoothSize + r[0], r[2] - r[0]);
                    }
                    final boolean fresh = b == boxes.get(boxes.size() - 1);
                    final long at = aAt;
                    post(() -> {
                        synchronized (smoothDone) {
                            smooth.setPixels(smoothDone, r[1] * smoothSize + r[0], smoothSize, r[0], r[1], r[2] - r[0], r[3] - r[1]);
                        }
                        smoothReady = true;
                        if (fresh) smoothFresh = true;
                        smoothShownAt = at;
                        invalidate();
                    });
                }
                if (done >= 2000) {   // learn this device's speed from real work (small spots are mostly overhead)
                    double ns = (System.nanoTime() - t0) / (double) done;
                    smoothNsPerPixel = smoothNsPerPixel * 0.7 + ns * 0.3;
                }
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            synchronized (MainActivity.this) {
                if (changed) {
                    changed = false;
                    look.paintAll(pixels, argb, Codec.SIZE);
                    bitmap.setPixels(argb, 0, Codec.SIZE, 0, 0, Codec.SIZE, Codec.SIZE);
                    if (smoothOn) smoothLater(argb.clone());
                }
            }
            canvas.drawColor(BG);
            if (!mirrorOn) return;
            if (link == null && !testGrid) { // (the spyglass is on, so there's no panel saying what to do)
                hint.setColor(0xff9a9a9a);
                hint.setTextSize(dp(20));
                hint.setTextAlign(Paint.Align.CENTER);
                hint.setAntiAlias(true);
                boolean piano = inputs != null;
                if (glass != null && glass.getVisibility() == View.VISIBLE) return;   // (the spyglass's label says it)
                float y = virtualKeys != null && virtualKeys.getVisibility() == View.VISIBLE ? getHeight() * 0.3f : getHeight() / 2f;
                hint.setTextSize(dp(26));
                hint.setColor(0xffffd60a);
                canvas.drawText(tr(piano ? "Playing the built-in AIK Piano" : "No FM-1 yet: plug it in"), getWidth() / 2f, y, hint);
                hint.setTextSize(dp(18));
                hint.setColor(0xffb0b0b0);
                canvas.drawText(tr(piano ? "Plug in an FM-1 or any USB synth: it's found at once" : "It's found at once"), getWidth() / 2f, y + dp(40), hint);
                if (fm1Busy) {
                    hint.setColor(0xffff8a65);
                    canvas.drawText(tr("An FM-1 is plugged in, but another app has it open: close that app"), getWidth() / 2f, y + dp(80), hint);
                }
                return;
            }
            if (sideBySideNow()) {
                drawSideBySide(canvas);
                return;
            }
            int side = Math.min(getWidth(), getHeight());
            // A whole number of screen pixels per FM-1 pixel (3x, 4x, ...): with 3.2x some came out 3 wide and some 4,
            // and dotted pictures (Erik37's piano) looked streaky. Smooth on keeps the same size, so nothing jumps.
            // Big first: Smooth on (the default) fills all the room; Smooth off keeps whole FM-1 pixels (crisp dots) only
            // when that costs under 15% of the size: never the cliff from 2x down to 1x when the room is a bit short.
            int whole = side / Codec.SIZE * Codec.SIZE;
            if (!(smoothOn && smoothReady) && whole >= Codec.SIZE && whole >= side * 0.85f) side = whole;
            int x = (getWidth() - side) / 2, y = (getHeight() - side) / 2;
            dst.set(x, y, x + side, y + side);
            if (!simpleNow()) {   // as on the wooden Big Screen: the sides dark gray, the FM-1's screen in a thin gray frame
                canvas.drawColor(Cards.SIDES);
                frame.setColor(Cards.FRAME);
                float e = dp(5);
                canvas.drawRoundRect(dst.left - e, dst.top - e, dst.right + e, dst.bottom + e, dp(4), dp(4), frame);
                canvas.drawRect(dst, black);
            }
            boolean sm = smoothOn && smoothReady;
            paint.setFilterBitmap(sm);   // (behind: the plain picture, softened by the GPU, at the same size: no lag, no jump)
            boolean now = sm && smoothFresh;
            canvas.drawBitmap(now ? smooth : bitmap, now ? smoothSrc : src, dst, paint);
            if (!glassAside) post(MainActivity.this::glassAside);
            if (testGrid)
                android.util.Log.i("SmoothTest", (now ? "smooth" : "plain") + " age=" + (android.os.SystemClock.uptimeMillis()
                        - (now ? smoothShownAt : testFrameAt)) + " nsPerPx=" + (int) smoothNsPerPixel);
            if (wifiLamp) drawWifiLamp(canvas);
            drawShrubKnobs(canvas);
        }

        // ---- SHRUB's own big knobs on the picture: dragged with a finger, and drawn where they were turned to ----

        private int dragKnob = -1;
        private boolean dragging;
        private float dragX, dragY, dragLeft, dragStep;
        private final Paint kp = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** A finger on one of the four knobs: a drag turns it (up or right: clockwise); a tap is the screen's, as before. */
        boolean knobTouch(android.view.MotionEvent e) {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                dragKnob = -1;
                dragging = false;
                if (!mirrorOn || dst.width() == 0 || sideBySideNow() || !shrubKnobsOn()) return false;
                float u = dst.width() / (float) Codec.SIZE, x = (e.getX() - dst.left) / u, y = (e.getY() - dst.top) / u;
                if (x < 0 || x >= Codec.SIZE || y < 154 || y >= 238) return false;
                int[] px = picture();
                int n = (int) (x / 60);
                if (px == null || ShrubKnobs.value(px, n) < 0) return false;
                dragKnob = n;
                dragStep = shrubKnobs.dpAStep(px, n, android.os.SystemClock.uptimeMillis());
                dragX = e.getX();
                dragY = e.getY();
                dragLeft = 0;
                return false;                              // (still a tap, until it moves)
            }
            if (dragKnob < 0) return false;
            if (a == android.view.MotionEvent.ACTION_MOVE) {
                float dx = e.getX() - dragX, dy = dragY - e.getY();
                if (!dragging) {
                    if (Math.hypot(dx, dy) < dp(8)) return true;
                    dragging = true;                       // (from here it isn't a tap any more)
                    setPressed(false);
                    cancelLongPress();
                } else {
                    dragLeft += (Math.abs(dx) > Math.abs(dy) ? dx : dy) / getResources().getDisplayMetrics().density;
                    int steps = (int) (dragLeft / dragStep);
                    if (steps != 0) {
                        dragLeft -= steps * dragStep;
                        turnPanel(Panel.turn(2 + dragKnob, steps));
                    }
                }
                dragX = e.getX();
                dragY = e.getY();
                return true;
            }
            boolean was = dragging;
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                dragKnob = -1;
                dragging = false;
            }
            if (was) setPressed(false);
            return was;
        }

        private void drawShrubKnobs(Canvas c) {
            if (!shrubKnobs.waiting()) return;
            int[] px = shrubKnobsOn() ? picture() : null;
            if (px == null) {
                shrubKnobs.forget();
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            byte[] again = shrubKnobs.missing(px, now);
            if (again != null) post(() -> sendPanel(again));
            shrubKnobs.look(px, now);
            float u = dst.width() / (float) Codec.SIZE;
            for (int n = 0; n < 4; n++) {
                int[] s = shrubKnobs.shown(px, n, now);
                if (s == null) continue;
                float cx = dst.left + (30 + 60 * n) * u, cy = dst.top + 180 * u, at = s[0] / 127f * 270;
                kp.setStyle(Paint.Style.STROKE);
                kp.setStrokeWidth(6 * u);
                kp.setColor(0xff15171b);
                float r = 20.5f * u;
                c.drawArc(cx - r, cy - r, cx + r, cy + r, 131, 278, false, kp);
                if (s[0] > 0) {
                    r = 21.5f * u;
                    kp.setStrokeWidth(2.5f * u);
                    kp.setColor(ShrubKnobs.ring(px, n));
                    c.drawArc(cx - r, cy - r, cx + r, cy + r, 135, at, false, kp);
                }
                kp.setStyle(Paint.Style.FILL);
                kp.setColor(0xff4a515c);
                c.drawCircle(cx, cy, 14 * u, kp);
                double a = Math.toRadians(at + 135);
                float ux = (float) Math.cos(a) * u, uy = (float) Math.sin(a) * u;
                kp.setColor(0xffffffff);
                kp.setStrokeWidth(3 * u);
                c.drawLine(cx + ux * 5, cy + uy * 5, cx + ux * 12.5f, cy + uy * 12.5f, kp);
                kp.setColor(0xff24272d);
                c.drawRect(cx - 29 * u, dst.top + 223.5f * u, cx + 29 * u, dst.top + 237.5f * u, kp);
                words(c, shrubKnobs.says(n), cx, 230.5f, u, Paint.Align.CENTER, 0xffffffff);
            }
            if (shrubKnobs.checking(px)) {
                kp.setColor(0xff1a1e20);
                c.drawRect(dst.left + 3 * u, dst.top + 24 * u, dst.left + 237 * u, dst.top + 41 * u, kp);
                words(c, "SAVE TO " + shrubKnobs.says(0), dst.left + 8 * u, 32.5f, u, Paint.Align.LEFT, 0xffffffff);
                words(c, "CHECKING...", dst.left + 232 * u, 32.5f, u, Paint.Align.RIGHT, 0xffffd84a);
            }
            if (shrubKnobs.waiting()) postInvalidateDelayed(100);
        }

        private void words(Canvas c, String s, float x, float midY, float u, Paint.Align align, int color) {
            kp.setColor(color);
            kp.setTextSize(13 * u);
            kp.setFakeBoldText(true);
            kp.setTextAlign(align);
            c.drawText(s, x, dst.top + midY * u - (kp.ascent() + kp.descent()) / 2, kp);
        }

        /** The Wi-Fi lamp: a big round green light at the screen's top left, in the black beside it (or over the
         *  screen's corner when there's no room). */
        private void drawWifiLamp(Canvas canvas) {
            float r = dp(5), cx = dst.left - dp(18), cy = dst.top + dp(12);
            if (cx - r * 1.6f < 0) cx = dst.left + dp(30);
            lamp.setStyle(Paint.Style.FILL);
            lamp.setColor(0x3328ff5a);
            canvas.drawCircle(cx, cy, r * 1.6f, lamp);           // the glow
            lamp.setColor(0x6628ff5a);
            canvas.drawCircle(cx, cy, r * 1.3f, lamp);
            lamp.setColor(0xff28e650);
            canvas.drawCircle(cx, cy, r, lamp);
            lamp.setColor(0xffd2ffdc);
            canvas.drawCircle(cx - r * 0.35f, cy - r * 0.35f, r * 0.28f, lamp);   // the shine
            lamp.setColor(0xff78ff8c);
            lamp.setTextSize(dp(10));
            lamp.setTextAlign(Paint.Align.CENTER);
            lamp.setFakeBoldText(true);
            canvas.drawText("Wi-Fi", cx, cy + r * 1.6f + dp(10), lamp);
        }

        private final Paint lamp = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Every FM-1's screen at once, in as many columns as make them biggest; the one picked framed in yellow. */
        private void drawSideBySide(Canvas canvas) {
            java.util.List<Extra> order = new java.util.ArrayList<>(extras);
            order.sort((a, b) -> Integer.compare(a.info.getId(), b.info.getId()));
            Fm1Port l = link;
            int mine = l != null && l.info != null ? l.info.getId() : -1;
            java.util.List<Extra> all = new java.util.ArrayList<>();   // (null: the one picked)
            boolean placed = false;
            for (Extra e : order) {
                if (!placed && e.info.getId() > mine) {
                    all.add(null);
                    placed = true;
                }
                all.add(e);
            }
            if (!placed) all.add(null);
            int n = all.size();
            float w = getWidth(), h = getHeight(), label = dp(30);
            int cols = 1;
            float best = 0;
            for (int c = 1; c <= n; c++) {
                int rows = (n + c - 1) / c;
                float side = Math.min(w / c, (h - label * rows) / rows);
                if (side > best) {
                    best = side;
                    cols = c;
                }
            }
            int rows = (n + cols - 1) / cols;
            float cw = w / cols, ch = h / rows;
            cells.clear();
            cellOwners.clear();
            hint.setTextSize(dp(18));
            hint.setTextAlign(Paint.Align.CENTER);
            hint.setAntiAlias(true);
            paint.setFilterBitmap(true);
            Paint frame = new Paint();
            frame.setStyle(Paint.Style.STROKE);
            frame.setStrokeWidth(dp(4));
            frame.setColor(0xffffd21f);
            String f, id;
            synchronized (MainActivity.this) {
                f = firmware;
                id = identity;
            }
            for (int k = 0; k < n; k++) {
                Extra e = all.get(k);
                float x0 = (k % cols) * cw, y0 = (k / cols) * ch;
                float side = Math.min(cw - dp(12), ch - label - dp(12));
                float sx = x0 + (cw - side) / 2, sy = y0 + label + (ch - label - side) / 2;
                android.graphics.RectF r = new android.graphics.RectF(sx, sy, sx + side, sy + side);
                hint.setColor(e == null ? 0xffffd21f : 0xffc8c8c8);
                canvas.drawText(e == null ? unitName(k + 1, f, id) : unitName(k + 1, e.firmware, e.identity), sx + side / 2, sy - dp(8), hint);
                if (e == null) {
                    canvas.drawBitmap(bitmap, src, r, paint);
                    canvas.drawRect(r.left - dp(4), r.top - dp(4), r.right + dp(4), r.bottom + dp(4), frame);
                } else {
                    e.paint(look);
                    canvas.drawBitmap(e.bitmap, src, r, paint);
                }
                cells.add(new android.graphics.RectF(x0, y0, x0 + cw, y0 + ch));
                cellOwners.add(e);
            }
        }
    }
}
