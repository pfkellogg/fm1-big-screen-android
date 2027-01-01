package com.pfkellogg.fm1mirror;

import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * (From MIDI Spyglass, for FM-1 Big Screen + Spyglass: the FM-1 FM-1 Big Screen has open is left to it, and "FM-1" under
 * TO plays it through FM-1 Big Screen's link, `fm1Out`.)
 * The MIDI devices, in pairs as in the desktop app (and Synth Spyglass): a keyboard (FROM) and the synths it plays
 * (TO). Several pairs play at once; the spyglass shows one at a time. Every device that sends MIDI is opened to
 * listen (its own Played), so a pair's keyboard is shown as soon as it's picked; a device's MIDI in is opened only
 * when it's a TO (Android lets one app at a time have it); an FM-1 ticked under TO also gets the hello, about once a
 * second, that makes its Big Screen firmware say the sound playing ("T1 FM6 PIANO 1"). Devices that come and go are picked up as
 * they do.
 */
final class Inputs {
    /** A pair: a keyboard ("" is the first keyboard) and the devices it plays. */
    static final class Route {
        String from = "";
        final Set<String> to = new TreeSet<>();
        /** Its own FM-1 track (its own sound): 1, 2, 3 (SLOOP's tracks, on that channel), 10 the drums; APP_SOUND the
         *  app's own sound (the Mellotron sound picked); 0 as the MIDI menu's channel says. */
        int track;
    }

    static final int APP_SOUND = 100;

    /** A keyboard's own track (0: none). */
    int trackOf(String from) {
        for (Route r : routes) if (r.from.equals(from)) return r.track;
        return 0;
    }

    /** A keyboard plays one of the FM-1's tracks: the FM-1 stays up even with the Mellotron on. */
    boolean anyFm1Track() {
        for (Route r : routes) if (r.track > 0 && r.track != APP_SOUND) return true;
        return false;
    }

    final List<Route> routes = new ArrayList<>();

    /** The FM-1 under TO: FM-1 Big Screen's own link to it (it has the FM-1 open for its screen). */
    static final String FM1 = "FM-1";
    /** The piano built into this app (Synth), out of this device's speakers. */
    static final String PIANO = "Piano (built in)";
    volatile Synth synth;
    /** Where FM-1 Big Screen's link sends (null while there's no FM-1), and the device it has open (skipped here). */
    volatile java.util.function.BiConsumer<byte[], Integer> fm1Out;
    volatile int fm1Id = -1;
    /** Told (on the UI thread) the name of a hardware synth just plugged into USB: one that takes MIDI in and isn't an FM-1 or a keyboard. */
    volatile java.util.function.Consumer<String> onNewSynth;
    /** Told the name of a MIDI keyboard just plugged in (a device that sends MIDI and isn't a synth). */
    volatile java.util.function.Consumer<String> onNewKeyboard;
    /** The devices already here (by name): only one plugged in after that is "new". */
    private final Set<String> present = new java.util.HashSet<>();

    private final MidiManager mm;
    private final Runnable changed;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<Integer, Dev> open = new HashMap<>();
    /** How many times in a row a device (by id) couldn't be opened. */
    private final Map<Integer, Integer> failed = new HashMap<>();
    /** The TO devices' MIDI ins open now, by name (read from MIDI threads). */
    private final Map<String, MidiInputPort> sinks = new ConcurrentHashMap<>();

    /** One open device: what's played on it, and where it goes (null: it isn't a pair's keyboard). */
    private final class Dev implements Closeable {
        final MidiDeviceInfo info;
        final String name;
        final MidiDevice device;
        final Played played = new Played();
        final Controls controls;
        final List<MidiOutputPort> ports = new ArrayList<>();
        volatile Set<String> targets;
        MidiInputPort in;

        Dev(MidiDeviceInfo info, MidiDevice device) {
            this.info = info;
            this.name = name(info);
            this.controls = new Controls(this.name);
            this.device = device;
        }

        void closeIn() {
            if (in == null) return;
            sinks.remove(name, in);
            notesOff(in);
            try {
                in.close();
            } catch (IOException ignored) {
            }
            in = null;
        }

        @Override
        public void close() {
            closeIn();
            for (MidiOutputPort p : ports) {
                try {
                    p.close();
                } catch (IOException ignored) {
                }
            }
            try {
                device.close();
            } catch (IOException ignored) {
            }
        }
    }

    private final MidiManager.DeviceCallback watch = new MidiManager.DeviceCallback() {
        @Override
        public void onDeviceAdded(MidiDeviceInfo info) {
            String n = name(info);
            boolean fresh = present.add(n);
            consider(info);
            java.util.function.Consumer<String> tell = onNewSynth;
            if (fresh && tell != null && isSynth(info)) tell.accept(n);
            java.util.function.Consumer<String> kb = onNewKeyboard;
            if (fresh && kb != null && !isSynth(info) && !isSelf(info) && info.getOutputPortCount() > 0 && !isFm1(n.toLowerCase(Locale.US))
                    && info.getType() != MidiDeviceInfo.TYPE_VIRTUAL) kb.accept(n);
        }

        @Override
        public void onDeviceRemoved(MidiDeviceInfo info) {
            present.remove(name(info));
            failed.remove(info.getId());
            Dev d = open.remove(info.getId());
            if (d != null) d.close();
            apply();
        }
    };

    /** Controllers: keyboards and pads that only send (their names), never called a synth. */
    private static final String[] CONTROLLERS = {"minilab", "keystation", "launchkey", "launchpad", "oxygen", "keystep", "keylab", "nektar", "impact",
            "mpk", "midiplus", "kontrol", "controller", "shuttle", "pad"};

    /** A hardware synth: a USB device that takes MIDI in, not an FM-1 (the link has that) nor a controller. */
    static boolean isSynth(MidiDeviceInfo i) {
        if (i.getType() != MidiDeviceInfo.TYPE_USB || i.getInputPortCount() == 0 || isSelf(i)) return false;
        String n = name(i).toLowerCase(Locale.US);
        if (isFm1(n)) return false;
        for (String c : CONTROLLERS) if (n.contains(c)) return false;
        return true;
    }

    Inputs(MidiManager mm, Runnable changed) {
        this.mm = mm;
        MM = mm;
        this.changed = changed;
    }

    private static final byte[] HELLO = {(byte) 0xf0, 0x7d, 'F', 'S', 0, (byte) 0xf7};
    private static final String[] FM1_HINTS = {"fm-1", "fm1", "felucca", "melodee", "choralroot", "loom-8", "jiant", "splfm"};

    static boolean isFm1(String name) {
        String n = name.toLowerCase(Locale.US);
        for (String h : FM1_HINTS) if (n.contains(h)) return true;
        return false;
    }

    /** Hello to each FM-1, about once a second (it stops saying its sound three seconds after the last). */
    private final Runnable greet = new Runnable() {
        @Override
        public void run() {
            for (Dev d : open.values()) {
                if (d.in == null || !isFm1(d.name)) continue;
                try {
                    d.in.send(HELLO, 0, HELLO.length);
                } catch (IOException ignored) {
                }
            }
            ui.postDelayed(this, 900);
        }
    };

    void start() {
        for (MidiDeviceInfo i : mm.getDevices()) present.add(name(i));
        mm.registerDeviceCallback(watch, ui);
        for (MidiDeviceInfo i : mm.getDevices()) consider(i);
        ui.post(greet);
    }

    void stop() {
        ui.removeCallbacks(greet);
        mm.unregisterDeviceCallback(watch);
        for (Dev d : open.values()) d.close();
        open.clear();
        sinks.clear();
    }

    // ---- what there is

    /** How a device ranks for being the first keyboard: keyboards, then other devices, then other apps' ports. */
    private static int rank(MidiDeviceInfo i, String name) {
        String n = name.toLowerCase(Locale.US);
        if (i.getType() == MidiDeviceInfo.TYPE_VIRTUAL) return 2;
        for (String h : new String[] {"key", "piano", "minilab", "launch", "oxygen", "keystep", "akai", "arturia", "novation", "m-audio", "roland", "yamaha", "casio", "korg", "nektar", "alesis"})
            if (n.contains(h)) return 0;
        return 1;
    }

    private List<MidiDeviceInfo> sorted(boolean sends) {
        List<MidiDeviceInfo> found = new ArrayList<>();
        for (MidiDeviceInfo i : mm.getDevices()) {
            if (isSelf(i)) continue;
            if (sends ? i.getOutputPortCount() > 0 : i.getInputPortCount() > 0) found.add(i);
        }
        Collections.sort(found, (a, b) -> {
            int r = Integer.compare(rank(a, name(a)), rank(b, name(b)));
            return r != 0 ? r : name(a).compareTo(name(b));
        });
        return found;
    }

    /** The keyboards (devices that send MIDI), keyboards first. Each name once: Android can list one device twice (a
     *  firmware that restarts its USB, a stale entry after a replug), and the routes go by name anyway. */
    List<String> froms() {
        List<String> n = new ArrayList<>();
        for (MidiDeviceInfo i : sorted(true)) if (i.getId() != fm1Id && !n.contains(name(i))) n.add(name(i));
        return n;
    }

    /** The devices that can be played (they take MIDI in): the FM-1 first, through FM-1 Big Screen's link. */
    List<String> tos() {
        List<String> n = new ArrayList<>();
        n.add(FM1);
        n.add(PIANO);
        for (MidiDeviceInfo i : sorted(false)) if (i.getId() != fm1Id && !n.contains(name(i))) n.add(name(i));
        return n;
    }

    /** FM-1 Big Screen linked to (or lost) an FM-1: its device is left to FM-1 Big Screen, or comes back here. */
    void setFm1(int id, java.util.function.BiConsumer<byte[], Integer> out) {
        fm1Out = out;
        if (id == fm1Id) return;
        int was = fm1Id;
        fm1Id = id;
        Dev d = open.remove(id);
        if (d != null) d.close();
        if (was >= 0) for (MidiDeviceInfo i : mm.getDevices()) if (i.getId() == was) consider(i);
        apply();
    }

    /** The keyboard a pair means, among those there are now ("" is the first keyboard); null if none. */
    String inputOf(Route r) {
        List<String> f = froms();
        if (r.from.isEmpty()) {     // "any keyboard": a keyboard, never another FM-1 (it would play this FM-1 by itself)
            for (String n : f) if (!isFm1(n)) return n;
            return null;
        }
        return f.contains(r.from) ? r.from : null;
    }

    /** What's been played on a keyboard (null while it isn't open). */
    Played played(String name) {
        for (Dev d : open.values()) if (d.name.equals(name)) return d.played;
        return null;
    }

    /** A pair's TO devices whose MIDI in is open now. */
    List<String> playingTo(Route r) {
        List<String> n = new ArrayList<>();
        for (String t : r.to) if (sinks.containsKey(t) || (t.equals(FM1) && fm1Out != null) || (t.equals(PIANO) && synth != null)) n.add(t);
        if (n.isEmpty() && synth != null) n.add(PIANO);   // (nothing else here: the built-in piano plays)
        return n;
    }

    /** The keyboard (of a pair) touched last: its controls show beside the FM-1's screen. */
    volatile String touched;

    /** Its controls; null if it isn't open, or isn't a pair's keyboard any more. */
    Controls controls(String name) {
        for (Dev d : open.values()) if (d.name.equals(name) && d.targets != null) return d.controls;
        return null;
    }

    /** The sound an FM-1 says it's playing, while it keeps saying it. */
    String fm1Sound() {
        for (Dev d : open.values()) {
            String s = d.played.fm1Sound();
            if (s != null) return s;
        }
        return null;
    }

    // ---- opening and closing

    private void consider(MidiDeviceInfo info) {
        if (isSelf(info) || open.containsKey(info.getId()) || info.getId() == fm1Id) return;
        if (info.getOutputPortCount() == 0 && info.getInputPortCount() == 0) return;
        mm.openDevice(info, device -> {
            if (device == null) {
                // Android didn't manage it this time (just plugged in, or the app just started): again, while it's here
                int n = failed.merge(info.getId(), 1, Integer::sum);
                if (n <= 10) ui.postDelayed(() -> {
                    for (MidiDeviceInfo i : mm.getDevices()) if (i.getId() == info.getId()) consider(i);
                }, 1000);
                android.util.Log.i("FM1Mirror", "couldn't open " + name(info) + ", try " + n);
                return;
            }
            failed.remove(info.getId());
            if (open.containsKey(info.getId())) {
                try {
                    device.close();
                } catch (IOException ignored) {
                }
                return;
            }
            Dev d = new Dev(info, device);
            for (int k = 0; k < info.getOutputPortCount(); k++) {
                MidiOutputPort port = device.openOutputPort(k);
                if (port == null) continue;
                Played.Stream stream = d.played.stream(d.name);
                final boolean transport = Controls.isTransport(d.name, k);
                final Controls.Stream shown = k == 0 || transport ? d.controls.new Stream(transport) : null;
                final MidiSplit split = new MidiSplit();
                port.connect(new MidiReceiver() {
                    @Override
                    public void onSend(byte[] data, int offset, int count, long timestamp) {
                        Set<String> to = d.targets;
                        if (shown != null && shown.feed(data, offset, count) && to != null) touched = d.name;
                        if (transport) return;   // (a Keystation's Play, Stop...: shown, not notes to play)
                        split.feed(data, offset, count);
                        if (to != null) {
                            clock(d.name, to, split.clock);
                            forward(d.name, to, split.rest, 0, split.rest.length);
                        }
                        stream.feed(data, offset, count);
                    }
                });
                d.ports.add(port);
            }
            open.put(info.getId(), d);
            apply();
        }, ui);
    }

    /**
     * Makes the open devices match the pairs: each keyboard's targets, and the MIDI ins of every TO (and FM-1, for
     * the hello) open, the rest closed. Call after changing `routes`.
     */
    void apply() {
        Map<String, Set<String>> wants = new HashMap<>();
        Set<String> allTo = new TreeSet<>();
        for (Route r : routes) {
            String in = inputOf(r);
            if (in == null) continue;
            Set<String> t = wants.get(in);
            if (t == null) wants.put(in, t = new TreeSet<>());
            t.addAll(r.to);
            allTo.addAll(r.to);
        }
        for (Dev d : open.values()) {
            Set<String> t = wants.get(d.name);
            d.targets = t == null ? null : Collections.unmodifiableSet(new TreeSet<>(t));
            // Only a TO's MIDI in: Android lets one app at a time send to a device, and FM-1 Big Screen needs the FM-1's for its
            // screen. (Its hellos make the FM-1 say its sound to every app listening, so the name still comes.)
            boolean need = d.info.getInputPortCount() > 0 && allTo.contains(d.name);
            if (need && d.in == null) d.in = d.device.openInputPort(0);
            else if (!need) d.closeIn();
            if (d.in != null && allTo.contains(d.name)) sinks.put(d.name, d.in);
            else sinks.remove(d.name);
        }
        changed.run();
    }

    /**
     * The keyboard's clock and transport (start, stop), as they came, to the FM-1s it plays: they follow it when their
     * firmware is set to (SLOOP: GLO > SYSTEM > SYNC = USB). The other TO devices and the app's own sounds don't get it.
     */
    private void clock(String from, Set<String> to, byte[] c) {
        if (c.length == 0) return;
        for (String t : to) {
            if (t.equals(from)) continue;
            if (t.equals(FM1)) {
                java.util.function.BiConsumer<byte[], Integer> out = fm1Out;
                if (out != null) out.accept(c.clone(), 0);
            } else if (isFm1(t)) {
                MidiInputPort in = sinks.get(t);
                if (in == null) continue;
                try {
                    in.send(c, 0, c.length);
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * What goes on to the TO devices: everything but clock and the like (see clock), and SysEx; to an FM-1 on channel 1, where
     * it listens; never back to the device it came from.
     */
    private void forward(String from, Set<String> to, byte[] data, int offset, int count) {
        if (count == 0 || (data[offset] & 0xff) >= 0xf0) return;
        byte[] m = java.util.Arrays.copyOfRange(data, offset, offset + count);
        // The Mellotron on: the keyboard plays it, and its notes stay off the FM-1 (see Mellotron.withoutNotes).
        // A keyboard with its own track: an FM-1 track plays only the FM-1; the app's sound plays only the Mellotron.
        int track = trackOf(from);
        Mellotron mel = Mellotron.active;
        byte[] toFm1 = m;
        if (track == APP_SOUND) {
            if (mel != null) mel.keys(m, 0, m.length);
            toFm1 = Mellotron.withoutNotes(m);
        } else if (mel != null && track == 0) {
            mel.keys(m, 0, m.length);
            if (MainActivity.fm1Down) toFm1 = Mellotron.withoutNotes(m); // (FM-1 light lit: the notes go to the FM-1 too)
        }
        final int fm1Track = track == APP_SOUND ? 0 : track;
        byte[] one = null;
        boolean heard = false;   // something played it: a synth, the FM-1 or the piano
        for (String t : to) {
            if (t.equals(from)) continue;
            if (t.equals(PIANO)) {
                Synth p = synth;
                if (p != null) p.midi(m);
                heard |= p != null;
                continue;
            }
            if (t.equals(FM1)) {
                java.util.function.BiConsumer<byte[], Integer> out = fm1Out;
                if (out != null && toFm1.length > 0) out.accept(toFm1.clone(), fm1Track);   // (FM-1 Big Screen puts it on the FM-1's channel)
                heard |= out != null;
                continue;
            }
            MidiInputPort in = sinks.get(t);
            if (in == null) continue;
            heard = true;
            byte[] out = m;
            if (isFm1(t)) {
                if (toFm1.length == 0) continue;
                if (one == null) {
                    one = toFm1.clone();
                    for (int i = 0; i < one.length; i++) {
                        int b = one[i] & 0xff;
                        if (b >= 0x80 && b < 0xf0) one[i] = (byte) (b & 0xf0);
                    }
                }
                out = one;
            }
            try {
                in.send(out, 0, out.length);
            } catch (IOException ignored) {
            }
        }
        // No hardware synth here: don't wait for one, the built-in AIK Piano plays.
        Synth p = synth;
        if (!heard && p != null) p.midi(m);
    }

    /** The keyboard on the screen: plays what `r` plays (the FM-1, or the built-in piano when there's nothing else). */
    void virtual(Route r, byte[] m) {
        Set<String> to = r != null && !r.to.isEmpty() ? r.to : Collections.singleton(FM1);
        forward("Keyboard on the screen", to, m, 0, m.length);
    }

    private static void notesOff(MidiInputPort in) {
        try {
            for (int ch = 0; ch < 16; ch++) in.send(new byte[] {(byte) (0xb0 | ch), 123, 0}, 0, 3);
        } catch (IOException ignored) {
        }
    }

    private static boolean isSelf(MidiDeviceInfo i) {
        Bundle p = i.getProperties();
        return p != null && "com.pfkellogg.midispyglass".equals(p.getString(MidiDeviceInfo.PROPERTY_NAME));
    }

    private static String baseName(MidiDeviceInfo i) {
        Bundle p = i.getProperties();
        String n = p == null ? null : p.getString(MidiDeviceInfo.PROPERTY_NAME);
        if (n == null || n.isEmpty()) n = p == null ? null : p.getString(MidiDeviceInfo.PROPERTY_PRODUCT);
        if (n == null || n.isEmpty()) n = "MIDI device " + i.getId();
        return n;
    }

    /** A USB device's address (/dev/bus/usb/001/004): two plugged in have two. */
    private static String usbAddress(MidiDeviceInfo i) {
        if (i.getType() != MidiDeviceInfo.TYPE_USB) return null;
        Bundle p = i.getProperties();
        Object d = p == null ? null : p.getParcelable(MidiDeviceInfo.PROPERTY_USB_DEVICE);
        return d instanceof android.hardware.usb.UsbDevice ? ((android.hardware.usb.UsbDevice) d).getDeviceName() : null;
    }

    /** For telling apart two devices with the same name. */
    private static volatile MidiManager MM;

    /** Each other FM-1's tab name ("FM-1 2"), by its name here: set with the tabs, shown in the MIDI list. */
    static final java.util.Map<String, String> LABELS = new java.util.concurrent.ConcurrentHashMap<>();


    static String name(MidiDeviceInfo i) {
        String n = baseName(i);
        // Two different devices with one name (DARK-1 and PERF-1 both say "RedtailWorks HYP-1 FM-1"): the second is
        // "... 2", by its USB address, so each can be picked. One device Android lists twice keeps its one name.
        String at = usbAddress(i);
        MidiManager m = MM;
        if (at != null && m != null) {
            java.util.TreeSet<String> addresses = new java.util.TreeSet<>();
            for (MidiDeviceInfo o : m.getDevices()) {
                String oa = usbAddress(o);
                if (oa != null && baseName(o).equals(n)) addresses.add(oa);
            }
            addresses.add(at);
            int k = addresses.headSet(at).size();
            if (k > 0) n = n + " " + (k + 1);
        }
        String how = i.getType() == MidiDeviceInfo.TYPE_BLUETOOTH ? "Bluetooth" : i.getType() == MidiDeviceInfo.TYPE_USB ? "USB" : "app";
        return n + " (" + how + ")";
    }
}
