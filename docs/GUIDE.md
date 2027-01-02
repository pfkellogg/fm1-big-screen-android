# FM-1 Big Screen for Android: the full guide

[← Back to the short page](../README.md)

**💻 Computer version (Mac, Windows, Linux): [pfkellogg/fm1-big-screen](https://github.com/pfkellogg/fm1-big-screen).** All downloads, for every device (computer, Android tablet, Fire Stick, onn TV stick), are in one place there: [Download](https://github.com/pfkellogg/fm1-big-screen#download-free-for-every-device). This page keeps the Android app's code and its own releases.

*Formerly called FM-1 Mirror: same app, new name.*

☕ If this helps you make music, you can [buy me a coffee on Ko-fi](https://ko-fi.com/aikellogg).

The M-VAVE FM-1's tiny 1.54-inch screen, **big on an Android tablet or phone**, live, over USB or
**Bluetooth**. Play the FM-1 from a USB keyboard through the same app, and watch every note or chord
you play, on the keyboard or on the FM-1's own keys, in a **spyglass** beside the screen. And from 1.6.8, a built-in
**Mellotron** (flute, strings, choir) that the FM-1's own keys play, out of the tablet.

![FM-1 Big Screen + Spyglass on a tablet: the FM-1's screen big, and the spyglass showing A3](screenshot.png)

It combines two free apps for Android: [FM-1 Big Screen](https://github.com/pfkellogg/fm1-big-screen) (the
big screen) and [Synth Spyglass](https://github.com/pfkellogg/synth-spyglass-android) (the notes). On
Android only one app at a time can play the FM-1, so the two can't run together; this one does both.

**Watch it:** [FM-1 Mirror + Spyglass for Android: Big Screen, MIDI Bridge & Note Spyglass, All in One](https://youtu.be/XDqrabQf5uY) (2:03), and what's new: [FM-1 Mirror's Big Update: Smooth, a Floating Spyglass, and Melodee on a Big Screen](https://youtu.be/Cve21r8oZJs) (on the Mac, but the Android app has the same Smooth, bigger staff, hide-mirror and firmware name).

Questions, or something not working? Write to me: **pfkellogg@gmail.com**

**No FM-1?** [MIDI Spyglass](https://github.com/pfkellogg/midi-spyglass) is the spyglass on its own, for any MIDI keyboard: the notes and chords, the staff, the waveform, and FROM → TO pairs that play your synths (Mac, Windows, Linux and Android; [video](https://youtu.be/GMLf3W4oTp4)).

> **SHRUB is no longer supported (December 30, 2026).** SHRUB is a wonderful synth, but it is not built to share its screen in an optimized way, so its picture arrives slowly. It may still show in this app, but it will not be fixed or improved here any more. For SHRUB, please use Steve Duda's own [online editor](https://shrub.audio/editor/), or his [plug-in](https://shrub.audio/plugin/) in your favorite DAW. The older notes about SHRUB on this page are kept as history.

## New in 1.7.22: SPLFM-MINI1

**SPLFM-MINI1** ([splntrAVdesigns/splfm-mini1](https://github.com/splntrAVdesigns/splfm-mini1)) is a new synth firmware for the FM-1, by SPLNTR. The app now finds the FM-1 when it runs it. Big Screen is already inside that firmware.

## New in 1.7.21: the FM-1's screen stays visible on a phone

With an older Big Screen firmware, a phone held upright showed a tall yellow message where the FM-1's screen should be. Now the
message is short, its button is under it, and the **X** closes it for that firmware. The yellow **Get Knobs and Lights** button
still takes you to the new version. Thanks to dalento for the report. Tested on an emulated phone with a pretend FM-1.

## New in 1.7.20: SHRUB's knobs move at once

SHRUB sends its whole picture in about 5 seconds, so a knob you turned here used to move on the screen seconds later. Now it moves at once, with its number, and the sound follows.

- Drag a knob on SHRUB's picture with your finger, up or right for more, or turn the big knob.
- While you turn, the knob shows a percent. SHRUB's own number (Hz, seconds) comes with its picture.
- Some knobs, such as WARP and MIX, still wait for SHRUB's picture, and a new page still takes up to 5 seconds or so.
- On the SAVE page the slot number moves at once too. The app writes CHECKING... until SHRUB says whether that slot is in use, so wait for that before you save.
- MONO / POLY changes at once.
- A turn of the slot or of MONO / POLY that SHRUB misses is sent again.

Tested on an Android tablet with a pretend FM-1 that shows SHRUB's pages. The same knobs in the desktop app (1.4.32) were tested on a real FM-1 with SHRUB V2.84.

## New in 1.7.19: which version you have

Press **More…**: the app's version is at the top. It is also at the bottom of the help page shown while there is no screen.

## New in 1.7.18: SMK-37 with SHRUB

The app now finds an SMK-37 (Pro, Elite, MKE-P37) and shows its screen, when the firmware on it sends one. Steve Duda's [SHRUB](https://shrub.audio) for the SMK-37 does. It never installs anything on an SMK-37. Tested with SHRUB V2.84 for the SMK-37 Pro in an emulator, not yet on a real SMK-37.

## New in 1.7.17: Mute FM-1

**Mute FM-1**, in the bar beside Knobs and Lights, silences the FM-1's own speaker and headphones. Its sound still comes over USB. Press it again, turn the FM-1's MASTER knob or close the app, and you hear the FM-1 again; nothing in your sounds or projects changes. While it's muted the button is red.

- With our newest SLOOP Big Screen there's nothing to set up. With an older one, set USB AUDIO to FULL on the FM-1 first (hold HOME, SELECT to AUDIO, KNOB 2 to FULL), or the sound over USB goes quiet too.
- SHRUB has its own setting: the button tells you the steps. A firmware that can't be muted from here leaves the button dim: plug something into the FM-1's headphone jack instead.

## New in 1.7.16: your controller's MIDI clock goes through

On a Fire Stick, tablet or phone, a MIDI keyboard or controller that sends a clock now passes it on to the FM-1, with start and stop, at the same time as its notes and knobs. (Before, the clock was dropped there.) The FM-1's firmware has to follow it: on SLOOP, set **GLO > SYSTEM > SYNC** to **USB**. Tried on a Fire TV Stick 4K with a pretend keyboard and a pretend FM-1 (every pulse came through), not yet with a real controller and FM-1.

## New in 1.7.15: music styles and new places in the Slot Editor

For an FM-1 with SLOOP. The same as the computer version's 1.4.23, by touch:

- **Seventeen music styles**: one key plays your sound in that style's rhythm. Reggae, Reggaeton, Salsa, Tango, Bolero, Waltz, Disco, Rap, R&B, Soul, Jazz, Country, Honky-tonk, Rockabilly, Heavy metal, Chamber music and Opera.
- **New places**: Arena, Small club and Woodstock. (Giant bird is gone.)
- **Mix anything**: places, music, Studio Effects and guitars all work together. Tap a button again to turn it off.
- The **Sitar** can be downloaded from **Put another sound here**. The guitar Stevie is now **Stevie Ray**.
- A music style plays once each time you press a key, so the app keeps fewer, longer recordings for it.
- Only on the computer for now: **Who plays together?**, **Play it on the FM-1**, and the map of the FM-1's memory.

## New in 1.7.14: the Slot Editor, for SLOOP

SLOOP keeps four sounds of your own in the FM-1, in four **slots** (USR1 to USR4). The **Slots** button, under the bug, opens them:

- **Pick a slot, press play and turn the effects on**, as many together as you like. You hear it at once on this device. **Before** and **After** let you compare.
- **Put another sound here**: a sound file, the AIK Grand Piano, a Mellotron, a Rich instrument, or eight real birds, a key each. The app makes it small enough to fit, and tells you what it did.
- **Record the FM-1**: all four tracks together become one sound in one slot.
- **Save** puts it in the FM-1 and checks every bit of it. **Undo** brings the original back, even another day (the original is kept on the device that changed it).
- It works by touch, and with a TV's remote.

It needs the USB cable for now. The work is done by the desktop app's own code (`slots-jni`; `tools/sync_slots.sh` copies it, `tools/build_slots.sh` tests and builds it).

## New in 1.7.8: SHRUB's lesson macros follow the course

- **SHRUB macros, fixed:** the macros for lessons 1, 3, 11 and 15 now press GLO three times to reach GLOBAL (SHRUB's GLO goes VOICING, MAIN OUT, then GLOBAL: they stopped on MAIN OUT before). Thanks to John Ghadimi for spotting it.
- **"1. Get SHRUB on your FM-1"** is now the first lesson macro, as in [FM-1 Academy's SHRUB course](https://aikellogg.com/#/shrub-course).
- The same as the computer version's 1.4.6.

## New in 1.7.7: six woodwinds and eight synth basses, by name

- **Six woodwinds** (Sound › Get sounds…): Alto Flute, Bass Flute, Contrabass Flute, **Low Flutes** (the three big flutes an octave apart on every key, for deep, dark chords), Cor Anglais and Bassoon. Made from scratch by a program, not one recording. Video: [6 New Woodwinds](https://youtu.be/8VSDkwWfaUw).
- **Eight synth basses**: Model Bass, Funk Pluck, Sub Bass, Squelch Bass, Growl Bass, Pulse Bass, Rubber Bass and Fat Bass: up to three oscillators into a Moog-style ladder filter, made from scratch. Set the FM-1 an octave or two down to play them where a bass lives.
- The Sound menu shows every downloaded sound by its own name ("Mellotron Alto Flute", "Model Bass"), not its file name. The sounds download in any version; this one names them properly.
- The same as the computer version's 1.4.5.

## New in 1.7.6: the Juno Chorus

- **Juno Chorus** (the Sound menu): the famous stereo chorus of the Roland Juno-60 synthesizer (1982), on the FM-1's own sound, with any firmware. The Juno-60's three buttons: **I** (slow and wide), **II** (faster and deeper) and **I+II** (a quick shimmer), plus **Off**. The **Amount** slider sets how much chorus you hear (gold, big, and the TV remote's left and right move it 5% a press). It hears the FM-1's sound over its USB cable and plays it in stereo from the tablet, Fire Stick or onn TV stick, so plug the FM-1 in with USB. For the cleanest sound, turn the FM-1's own volume down and listen to the tablet, Fire Stick or onn TV stick alone.
- The same chorus as the computer version's 1.4.4.

## New in 1.7.5

- **Macros** (the FM-1 card): one tap does the presses for you, with each press shown big and gold, and said with Speak on. SHRUB has one for each lesson of FM-1 Academy's SHRUB course ("7. The filter"), plus Play and Perform; SLOOP has its own. The same macros as the computer version. No macro ever presses SAVE. SHRUB never says its name, so the app knows it by its screen pages, as the computer version does.
- **The bug button** (under the person button, top right): the debugger takes the window, dark like the Big Screen. Every message between the app and the FM-1, decoded, with macro steps marked ("macro 3. Find your way around: press ENV"). A **protocol analyzer** on top: the bytes each way, each kind of message, and how many screen pictures changed nothing, with suggestions (send a row only when it changed; FM-1 Squeeze for flash, RAM, the pool and sounds). **Copy report** copies it all. Back with **Back to the Big Screen** or Back.

## New in 1.7.4

- Stuck on Wi-Fi with the FM-1 plugged in by USB: fixed. If the app joined the FM-1 over Wi-Fi before the phone noticed the cable, it stayed on Wi-Fi. Now USB always wins: plug in, and it moves over to the cable.

## New in 1.7.3

- Fire Stick with no FM-1 plugged in: it now shows the No FM-1 yet page, the Get a Big Screen firmware button and the button bar, the same as the onn TV stick, instead of piano keys a remote can't play. Plug in a MIDI keyboard and the built-in piano plays as before.

## New in 1.7.2

- No more crash on TV boxes without Android's MIDI service, such as the onn Google TV box: it uses straight USB there again (1.6.42 to 1.7.1 closed at start on them).

## New in 1.7.1

- The spyglass, turned on, goes beside the FM-1's screen (in 1.7.0 it landed over it), and steps aside again when the figure button makes the screen bigger.

## New in 1.7.0: a new look, as on the wooden Big Screen

- **Four groups:** the buttons at the bottom are sorted into Screen, Sound, FM-1, and Language and help, each with its name in gold.
- **Fewer, bigger buttons:** the ones you use most are on the bar, about 70% bigger; the rest (MIDI, Mirror, Smooth, Color, Speak, Bluetooth, Volume clamping and more) open, big, from **More…**.
- **Switches you can see:** a switch that's on is lit teal with a small green light.
- **Real-looking controls:** dark knobs with gold pointers, faders like a MiniLab's, buttons that light up yellow.
- **The figure button** (top right): just the FM-1's screen, as big as it goes, or the whole app. With several FM-1s, all their screens in a grid.
- **The spyglass** no longer covers the FM-1's screen: it starts in the empty room at its right.
- The FM-1's screen keeps its size, the TV remote reaches every button, and everything else works as in 1.6.42, with the same settings. Want the old look back? Install [1.6.42](https://github.com/pfkellogg/fm1-big-screen-android/releases/tag/v1.6.42).

## What's new about it

The FM-1 doesn't normally share its screen with anything. What I added is a small piece of intelligence inside its
firmware: **the FM-1 sends its display only when my app asks for it.** About once a second the app says "I'm watching";
while it does, the FM-1 sends each part of the screen it redraws, and when the app goes quiet the FM-1 stops. With no app
asking it sends nothing, and it plays exactly as before.

That's why the firmware matters: the regular releases of SLOOP, JIANT, Melodee and the others don't have this part, so
there's nothing to show. Their **Big Screen** versions are the same firmwares with this one small addition (free, MIT
licensed, so any firmware author can include it; it's offered to M-VAVE, SLOOP, Erik37 and NACHTFAHRT).

On the other end, my app catches the screen and makes it readable: as big as you like, smoothed and sharpened, in
high-contrast colours if you want, with the spyglass for notes and chords beside it. FM-1 Big Screen runs on Mac, Windows,
Linux and Android, and iPhone and iPad are coming.

### Each keyboard its own sound, and several FM-1s (1.6.38 to 1.6.40)

Video: [FM-1 Big Screen - Features](https://youtu.be/xZdgauVCSk4) (shown on the Mac: one track per keyboard, the app's sitar, Ableton Live, FL Studio and GarageBand playing the FM-1 track by track, and FM-1 Knobs). Also in [Español](https://youtu.be/Lg2SYPOCkr4), [Deutsch](https://youtu.be/XmeniVWFvqc) and [日本語](https://youtu.be/BZkk6NAmtUo); [Short](https://youtube.com/shorts/nabxU0B1HXI).

- **Each keyboard plays its own sound** (1.6.40). In the **MIDI** menu, under each keyboard
  ticked: **1 2 3 Dr** pick the FM-1 track it plays (on SLOOP, channels 1, 2, 3 play tracks 1, 2, 3; 10 the drums), and
  with a sound from this device picked (Violin, say) a button for that sound. It says where the sound comes from: *Its
  sound: FM-1 track 1*. Tap the lit button again: off. While a keyboard plays one of the FM-1's tracks, the FM-1 stays
  up even with the Mellotron on.
- **Another FM-1 plugged in doesn't play yours by itself** (1.6.39): ticked as a keyboard, it starts with nothing
  under it, so its notes and its sequencer don't reach the app's FM-1 unless you tick it.
- **An FM-1 shows the firmware it runs** when its USB name is another one's (a firmware built from HYP-1 or Felucca
  keeps that name): *RedtailWorks HYP-1 FM-1 (USB) · DARK-1*.
- **Each device listed once** (1.6.38).
- The FM-1 the app shows the screen of isn't in the list as a keyboard: it's the **FM-1 (this app's FM-1)** under each
  keyboard.

### Speak the screen (new in 1.6.27, for blind and low-vision players)

Tap **Speak** on the bar (or press **V** on a keyboard) and the app reads the FM-1's screen out loud: the whole
screen once, then only what changes (turn to a new sound and you hear its name). **R** reads the whole screen again.
It stays on: on when you closed the app, on again when you open it (1.6.28). With TalkBack (or VoiceView on a Fire TV) on, it speaks through it, in your own voice
and speed; otherwise in the device's voice. The words are found by Google's ML Kit text recognition, built into the
app: on the device, nothing sent anywhere, no Google Play needed (it works on a Fire Stick).

### Volume Clamping: kids can't blast it (new in 1.6.30)

The FM-1 is loud, and its MASTER knob is easy to turn all the way up. **Volume Clamping** sets a top limit: MASTER's
whole travel is spread over 0 up to the limit, so the FM-1 is never louder than that, whoever turns the knob. It's kept
on the FM-1 itself, so it stays after a power-off and with nothing plugged in.

- **From the app:** the **Volume clamping** button in the bar: **OFF**, or **10%** to **95%** in steps of 5. It only
  shows when the FM-1's firmware has Volume Clamping.
- **On the FM-1:** hold **ENV + LFO** for a second, then turn **MASTER**: the screen shows **VOL CLAMP nn%**; let go to
  set it. MASTER all the way up turns it **OFF**.
- **A red light:** while it's on, the app shows a red **"Volume clamping on: nn%"** (top left in full screen), and the
  FM-1's **PLAY** button glows dim red (drawn red on the Lights strip too). Change it on the FM-1 and the app follows.
- **Firmware needed:** our [SLOOP Big Screen build](https://aikellogg.com/#/bigscreen-fws) with Volume Clamping
  (SLOOP 2.8.5 by isod89; Volume Clamping is our addition). It caps the speaker and the 3.5 mm output, not the USB
  audio stream.

Video: [Volume Clamping: Kids Can't Blast It](https://youtu.be/Mkve1UoV2so)

### Birds of the World (new in 1.6.29)

For the free [BIG SCREEN BIRDS OF THE WORLD](https://aikellogg.com/birds/) firmware (27 bird songs traced from real
recordings; [source](https://github.com/pfkellogg/fm1-birds)). With a Birds FM-1 plugged in:

- **Get bird pack** (in the bar, or **Sound › Get sounds… › Birds of the World**, about 6 MB): each bird's real
  recording, its photo and its names, from Wikimedia Commons (public domain, CC0, CC BY or CC BY-SA), credited in the
  pack's `CREDITS.md`.
- **REAL:** press **SEL** on the FM-1 and the tablet or TV plays the bird's real recording, the stretch the FM-1's
  whistles were traced from.
- **The spyglass shows the bird** on show: photo, rank, English and Spanish names.
- **Upload bird song:** pick any bird recording; it's traced and sent to the FM-1 as **YOUR BIRD** (OCT+ after #27).

### The Lookout (new in 1.6.22)

**Nobody waits.** Open the app with nothing plugged in and it plays at once:

- **No synth?** The built-in **AIK Piano** plays what your keyboard plays, out of this device's speakers (on a Fire TV,
  the TV's). It's a grand piano inside the app: the Salamander Grand Piano, the same recordings as our free FM-1 piano AIK GRAND.
- **No MIDI keyboard?** A **keyboard on the screen** (two octaves, black keys too): touch it, or with a TV remote press
  Left and Right to pick a key (it's outlined in yellow) and OK to play it; Rewind and Fast-forward change the octave.
- **An FM-1 but no MIDI keyboard?** **Lights** comes on by itself: the FM-1's own keys, under its screen, light up blue
  as you play them (Big Screen firmwares with Key Lights). It goes off again when a keyboard is plugged in, unless you set it yourself.
- **Four AIK Piano flavors** (the **Sound** menu › **AIK Piano flavor: … ›**, or MIDI… › **AIK Piano: … (change)**; remembered). They tune the built-in **AIK Piano** and the **AIK Grand Piano** sound
  (the Sound menu's piano, which plays with the FM-1), and the spyglass says which ("AIK Piano · Rick's flavor"):
  - **Regular**: equal temperament, today's tuning.
  - **Stretched**: like a piano tuner leaves a real piano, the lows a little flat and the highs a little sharp (the Railsback curve).
  - **Rick's flavor**: quarter-comma meantone on C, for Rick Doss, whose favorite it is: pure major thirds, sweet in C and nearby keys, and the G#–Eb "wolf" fifth.
  - **Adaptive** (pure in every key): it follows what you play, like Rick's Roland: the notes you hold are found as a chord
    and tuned pure from its root, thirds and fifths pure in every key, no wolf. The root stays at equal temperament, so
    the piano never drifts; a held note glides the few cents to its new place when the chord changes.
  A4 stays at 440 in all four. Hear the first three: https://youtu.be/MuuqBqdE2Kc
- **The Lookout:** the app keeps watching. Plug in an **FM-1** or **any USB synth** and a big **"New hardware synth found"**
  fills the screen for a few seconds; the synth is added to what your keyboard plays (MIDI… to change). Plug in a
  keyboard and **"New MIDI keyboard found"** says so, and the keyboard on the screen steps aside.
- If an FM-1 is plugged in but another app has it open, the screen says so (Android lets one app at a time use it).

## Download

**Two versions: Basic and Max.** From 1.6.11. Pick one; either can be swapped for the other later (it installs over it).

| Version | What's in it | File | Size |
|---|---|---|---|
| **Max (with Mellotrons)** | Everything, with a Mellotron's **flute, strings and choir built in**, ready to play from the FM-1's keys | [**FM-1-Mirror-Spyglass-android.apk**](https://github.com/pfkellogg/fm1-big-screen-android/releases/latest/download/FM-1-Mirror-Spyglass-android.apk) | about 32 MB |
| **Basic** | Bare bones: the big screen, the spyglass and the built-in piano. Mellotron sounds (and every new one we make) download only if you want them | [**FM-1-Mirror-Spyglass-android-lite.apk**](https://github.com/pfkellogg/fm1-big-screen-android/releases/latest/download/FM-1-Mirror-Spyglass-android-lite.apk) | about 3.4 MB |

**Several FM-1s on one tablet?** ⚠️ **Not thoroughly tested yet.** That's [1.6.20, a pre-release](https://github.com/pfkellogg/fm1-big-screen-android/releases/tag/v1.6.20) (only tried with one FM-1 so far). **If you have just one FM-1, use the downloads above** (the latest release, 1.6.19). Tell us how several FM-1s go.

In the files, Basic is the one ending in **-lite**.

(Android 7.1 or newer: tablets, phones, and from 1.5.0 a **Fire TV Stick 4K**, see [On a TV](#on-a-tv-fire-tv-stick-4k))

**Mellotron sounds, in both versions:** tap the **Sound** button (from 1.6.16; before it, long-press the Mellotron button),
then **Get sounds…**, for the list of sounds online, and tap one to download it; a downloaded sound can be removed
there too. The list has **45 sounds**: the **AIK Grand Piano** (made from the [Salamander Grand Piano](https://github.com/sfzinstruments/SalamanderGrandPiano) by Alexander Holm, CC-BY 3.0), 31 Mellotron-style ones (flute, strings, choir, shakuhachi, flugelhorn, trumpet, violin, brass, sitar, French horn, harmonica, alto sax, clarinet, oboe, accordion, vibraphone, triangle, Tibetan bells and Triangle Bells, the triangle frequency-modulated by the bells, plus FM Electric Piano, FM Tubular Bells, Glass Choir, Crystal Strings, Glass Harmonica, the Taj Mahal Flute, and the woodwinds Alto Flute, Bass Flute, Contrabass Flute, Low Flutes, Cor Anglais and Bassoon) and 8 analog-style synth basses (Model Bass, Funk Pluck, Sub Bass, Squelch Bass, Growl Bass, Pulse Bass, Rubber Bass, Fat Bass: up to three oscillators into a Moog-style ladder filter) the Berlin Bass (an FM fretless bass, eighties ballad style), and four physically modelled bowed strings (Modeled Violin, Viola, Cello and Double Bass: a bowed-string waveguide; set the FM-1 an octave or two down to play them where a bass lives), all made from scratch by programs (free to use in your own music),
plus **Rich** (GeneralUser GS). New sounds are added to that list (sounds/sounds.json in this repo), so they appear
without an app update. Everything is also in [one download](https://github.com/pfkellogg/fm1-big-screen-android/releases/download/sounds-9/fm1-big-screen-sounds.zip),
and playable with no app at [aikellogg.com/#/play](https://aikellogg.com/#/play) (Chrome on a computer or Android, the FM-1 plugged in).

Open the link on the tablet or phone and tap the file when it has downloaded. It isn't from Google
Play, so Android asks first: allow your browser to **install unknown apps**, then tap **Install**.

> **Not the green "Code" button.** GitHub's green **Code → Download ZIP** gives the app's source
> code, which doesn't install. Use the link above, or **Releases** on the right of the page.

Already have FM-1 Big Screen for Android? This installs over it, as an update.

## Plugging it in

The tablet's USB-C port takes a small **USB hub**. Into the hub:

- the **M-VAVE FM-1**, with its USB cable
- the **keyboard** (any USB MIDI keyboard), or a USB MIDI interface whose MIDI IN comes from another
  instrument or a sequencer

The FM-1's sound still comes out of its own headphone jack, as always.

**A plain hub, without its own power, is the safe choice.** Many tablets can either charge or run a hub,
not both at once: a hub that sends power into the tablet can leave it charging and seeing nothing (tested
2026-11-14 on a K6m tablet). The tablet then powers the hub; the FM-1 runs on its own battery and a small
keyboard takes little, but the tablet doesn't charge while you play. If you try a hub with a power input,
plug the hub into the tablet first and its power in after.

**Nothing shows up, not even the FM-1 plugged straight in?** Restart the tablet with the FM-1 plugged in:
its USB port can get stuck after a hub that charged it.

## The FM-1's screen: one-time setup

The FM-1 doesn't normally send its screen anywhere, so it needs the **FM-1 Big Screen** firmware: M-VAVE's
free Official Open firmware plus one small addition that sends the screen over the USB cable. Open the
app with the FM-1 plugged in and it tells you which firmware the FM-1 has and what to do. With the
firmware it came with, it's two steps:

1. **M-VAVE's Official Open firmware**, from M-VAVE's
   [FM1 Workbench](https://open.m-vave.com/fm1-workbench) page in Chrome (a computer is easiest):
   **Device update › Recovery & force update**, tick **Force flash**, **Connect device**, tick
   **I have backed up…**, **Force flash**. This replaces the FM-1's sounds with M-VAVE's: if you made
   your own, save them first on the page's **Projects & sounds** tab.
2. Plug the FM-1 back into the tablet: the app offers **Install Big Screen** (about 2 minutes). Keep the
   FM-1 plugged in and on until it's done.

**Coming from M-VAVE's V16:** the FM-1 keeps V16's updater, which names itself `ota-FM-1_016`. This app finds it
from 1.4.0; **older versions looked only for V15's updater**, said the connection was lost partway through the
install, and left the FM-1 waiting in its updater (M-Upgrade or M-VAVE's page finishes it). With an older version,
put the original V15 back first (**Recovery & force update › Restore original V15**). Thanks to a viewer who
reported it.

Tested with FM-1 Big Screen 1.3.0 on a Mac, on a real FM-1 that had been on V16 (2026-11-04): V16, then Official Open, then Big Screen, with no lost connection. Not yet tested from V16 on Android. Installing Big Screen replaces V16. [The results](https://github.com/pfkellogg/fm1-big-screen/blob/master/docs/V16-TEST.md), and [the video](https://youtu.be/WOjvFdw5KMA).

Going back is easy: on the same page, **Device update › Start update** puts back M-VAVE's own Official
Open firmware, and **Recovery & force update › Restore original V15** the firmware it came with.

## Using it

- **The screen** fills the middle, live: turn a knob, press a button, play a note, and it changes with
  the little one. **Full screen** (tap the screen to come back), and **Color** for other looks: Bright
  color (lifts dark colours like purple so they can be read), Yellow on black, White on black, Black on
  white.
- **MIDI** (called **Keys** before 1.5.0): the keyboard plugged in plays the FM-1 through the app. From 1.5.0
  it works like [MIDI Spyglass](https://github.com/pfkellogg/midi-spyglass): tap **MIDI** (or the spyglass's
  dial) for the connections, in pairs. Tick a keyboard (FROM), and under it what it plays (TO):
  - **FM-1**: this app's FM-1 (ticked for a new keyboard; your old Keys choice becomes the first pair).
  - **AIK Piano (built in)**, from 1.5.1 (called Piano until 1.6.22; with no synth here it plays by itself, see The Lookout): a grand piano inside the app (the Salamander Grand Piano), out of the
    tablet's or TV's speakers. It follows how hard you play and the sustain pedal. For when there's no FM-1,
    or to play both.
  - Other MIDI devices and apps, such as Synth Spyglass's "Mac (Wi-Fi)".
  - Several keyboards can each have a pair; ◀ ▶ on the dial (or the remote) shows the next in the spyglass.
    From 1.5.5, when the pair showing has no keyboard plugged in (you swapped keyboards), the spyglass moves to a pair
    whose keyboard is: before, it kept following the missing one and showed no notes and no waveform.
  - **The show goes on:** a keyboard plays and shows in the spyglass with or without an FM-1, and anything
    plugged in (the FM-1, a keyboard) is picked up the moment it arrives. There's no "Waiting" screen over
    the spyglass.
  - Everything to the FM-1 is moved to **channel 1** by default, where the FM-1 listens: a keyboard knocked onto another
    channel (a Keystation came set to 13) would be silent otherwise. **Channel to the FM-1** in the MIDI menu picks another (1 to 16:
    e.g. 3 for [ChoralRoot's MIDI Keys](https://github.com/pfkellogg/ChoralRootFM1/blob/big-screen/BIG_SCREEN.md#playing-it-from-a-usb-keyboard),
    its chord engine from the keyboard), or **as they come**, for a sequencer playing the FM-1's tracks on their
    own channels.
  - **Clock goes through too**, with start and stop, to the FM-1 (up to 1.7.15 only where Android has no MIDI service, such as an onn box:
    on a Fire Stick, tablet or phone it was dropped). The FM-1 follows it when its firmware is set to: on SLOOP, **GLO > SYSTEM > SYNC** to
    **USB**. SysEx never does: that's how the FM-1 is updated.
- **The title** names the firmware the FM-1 says it runs (**SLOOP 2.8.4**), from 1.4.1. Firmware that doesn't say, like M-VAVE's Open, keeps the usual title.
- **Your keyboard's own controls, beside the FM-1's screen** (1.6.35; the screen stays the same size): a **MiniLab 3** is
  taken by itself when it's plugged in (untick it in **MIDI** and it stays off until it's plugged in again): its 8 knobs
  and 4 sliders on the left, and on the right, big, its program (Arturia / DAW), what was touched last and its value. A
  **Keystation** shows its volume, pitch and mod, with **Stop / Play / Rec** for the FM-1. Touch moves them. With
  **Knobs** on, the FM-1's own knobs have the sides. A keyboard Android fails to open is tried again.
  Watch it: [Your MIDI Keyboard's Knobs Beside the Screen](https://youtu.be/t82dDfEfYfU) (2:13), or the
  [44-second Short](https://youtube.com/shorts/f-JgMmpTZGg).
- **Hide mirror / Show mirror** hides the FM-1's screen, to keep only the spyglass. **Smooth** (on to begin with, every time the app starts, from 1.6.3) takes the jaggies off the FM-1's text and lines; off shows exactly what the FM-1 sends. From 1.6.2 it's smooth *and* sharp, as on the Mac (a Lanczos enlargement and a firm sharpening), also on firmwares that shade their screens with dots (Erik37); it redoes only the parts of the screen that changed, so a small tablet keeps up (from 1.6.36 each changed spot by itself: turning a knob takes about 30 ms on our small tablet instead of about 350, so the picture no longer falls behind; from 1.6.37 it never falls behind on busy screens either: when nearly the whole screen moves, frame after frame, as on DARK-1, the plain picture shows at once, softened, and Smooth comes back as soon as the screen calms down: about 16 ms late instead of about 300 on our small tablet).
- **Bigger and even, from 1.6.4:** the FM-1's screen is drawn at a whole number of pixels per FM-1 pixel (3×, 4×, …), so dotted pictures such as Erik37's piano stay even instead of streaky. On a TV the button bar hides after 5 seconds without a remote press, which leaves room for 4× (960×960) on a 1080p TV; any button on the remote brings it back (that first press only shows the bar). For the sharpest picture on a Fire TV, set Settings → Display & Sounds → Display → **Calibrate Display** to the full screen, if your TV doesn't cut off the edges: otherwise Fire TV shrinks everything by a few percent and the pixels come out uneven again.
- **The colour button** (Color, Bright color, Yellow on black, White on black, Black on white): Bright color lifts dim text and lines on a dark background so they can be read. From 1.6.6 it leaves pictures, panels and dotted backgrounds in their own colours, so Erik37's piano or Skiff Atlatl's orange bar look as the firmware draws them (before, Bright color washed Erik37's piano out to a white piano). From 1.6.31 it also leaves near-black backgrounds dark, so PERF-1's filter and LFO graphs don't turn grey.
- **Spyglass:** a round brass eyepiece beside the screen with the note or chord you play
  ("A3 220.0 Hz", the pitch to one decimal from 1.5.0, "C major", "E + G · minor 3rd"), the notes on a grand staff, and how hard you hit the
  key. On top of it, the **sound playing** (`T1 FM6 ICE BELL`), when the firmware says it
  (since 1.4.0: [JIANT FM + Big Screen](https://github.com/pfkellogg/JIANT/blob/big-screen/BIG_SCREEN.md) does,
  others don't yet, and then there's nothing on top). Drag it to move it; pinch it, or tap it and drag the grip on its rim, to resize it; tap it and
  **✕** to put it away.
  - **The FM-1's own keys** show too, once its **KEY OUT** is on (once, it's remembered): on the FM-1,
    press **SEQ**, turn **ALGO** to page **6/8 MIDI TRACK**, and turn **K4 (KEY OUT)** to **ON**
    (**K3, OUT PORT**, on **USB+BLE**).
  From 1.4.1 a note or chord clears 3 seconds after the last key comes up, leaving empty staves over "play a note", and the glass shows the **waveform** of the FM-1's real sound beside the staff, over USB (not Bluetooth). Android asks once to record audio, because it counts any audio input as the microphone: the app listens only to the FM-1. It finds the FM-1's sound by its name, also, from 1.5.3, when a community firmware names it after itself (Erik37's is "ERIK37"; SLOOP, Skiff and LOOM-8 too). From 1.5.4 the mirror itself finds the FM-1 under those names too, over USB MIDI.

  Only one app can hold the FM-1's MIDI input at a time: if another MIDI app is running in the background (Synth Spyglass's service, say, or a learning app like flowkey), FM-1 Big Screen can't connect, and with the spyglass on, the mirror's place says "No FM-1 yet". Close the other app first.
- **Mellotron, from 1.6.8:** the **Mellotron** button turns a Mellotron on: the FM-1's own keys play it, out of the
  tablet's or TV's own sound, while the FM-1 plays its own sound too (turn the FM-1 down to hear only the Mellotron).
  From 1.6.9 the button steps through its three classic sounds, **flute**, **strings** and **choir**, then off (it
  remembers the last). From 1.6.10 a keyboard plugged in plays it too: while the Mellotron is on, the keyboard's notes play
  it instead of the FM-1 (no FM-1 piano under it), and its knobs and pedal still go to the FM-1. The flute is now **v7** (2026-11-23): less hiss, a reedier low end, livelier vibrato; Basic downloads it as the new flute (version 2 in the sounds list), and the [Mellotron Flute Lab](https://aikellogg.com/#/flute-lab) puts its whole recipe on sliders. The flute was tuned in 1.6.9 against a real Mellotron flute, by ear and by measurement (its
  recordings aren't in the app): a wooden, hollow tone with the breath inside it, and the flute player's vibrato, about
  5 times a second, in pitch and loudness.
  Like the real instrument, every key has a recording of its own (35 keys, G2 to F5), each 8 seconds long, and a key held
  longer simply runs out; it doesn't follow how hard you play. Notes above or below are moved by octaves into those 35
  keys, and the tape machine adds its slow wow and quick flutter. It needs the FM-1's **KEY OUT** on (see the spyglass,
  above); SLOOP 2.8.5 sends its keys as it comes. The sound goes to the headphone jack when something is plugged into
  it, else to HDMI (a TV), else to the speaker, and never back over USB to the FM-1: some tablets' USB sound clicks.
  Works with any firmware that sends its keys over USB, Big Screen or not, with nothing to install on the FM-1. All three
  sounds are made from scratch by programs (tools/make_mellotron_flute.py and make_mellotron_sounds.py, no recordings),
  so they're free to use in your own music and videos.
- **Update FM-1** shows in the bar when this app has a newer Big Screen firmware than the FM-1 runs
  (over USB only; about 2 minutes, your sounds and projects stay).
- **Playing alongside another app (flowkey, say), from 1.6.0:** on a tablet or phone, switch to the other app and FM-1 Big Screen
  plays on in the background: your keyboard keeps playing the FM-1, and the other app hears the same keyboard. "FM-1 Big Screen
  is on" shows in the notifications (tap it to come back; **Quit** closes the app); Android asks once to allow it. Behind
  the other app it only passes the keyboard on: it doesn't ask for the FM-1's screen or record its sound, so there's less
  for the tablet to do. **Back** in FM-1 Big Screen, or swiping it away from the recent apps, lets go of the FM-1 completely.
  From 1.6.1 a TV (Google TV, Fire TV) plays on in the background too; it shows no notification there, so open
  FM-1 Big Screen and press Back to let go (a Fire TV Stick, with little memory, may still close it now and then). The other app should only listen to the FM-1, not
  play it: only one app at a time can send to it.
  Two apps side by side need split screen, which Android Go tablets (small memory) don't have: there, swipe between them.
  Android uses one USB sound device at a time: with the FM-1 plugged in, the other app's sound may go into the FM-1 and come out of its headphone jack, not out of a USB sound adapter.

## On a TV (Fire TV Stick 4K)

From 1.5.0 the app runs on a **Fire TV Stick 4K** (Fire OS 6, Android 7.1), and shows the FM-1's screen and
the spyglass on the TV. Tested 2026-11-10 with SLOOP + Big Screen and an Arturia MiniLab 3.

- **Plugging in:** a **powered OTG hub** in the Fire TV Stick's micro-USB port, with the FM-1 and the
  keyboard in the hub. The hub powers the stick, so its power adapter must be on. If nothing shows after the
  stick restarts, unplug the hub's cable from the stick and plug it back in.
- **Installing:** sideload the APK (for example with the Downloader app, or `adb install`). It shows under
  **App Library › Installed on this TV**.
- **The icon:** Fire OS 6 drew the default green Android robot for the app (its launcher took the adaptive icon,
  which Android 7.1 can't draw). From the next release the app has plain picture icons only, and the build keeps its
  resource file names (`android.enableResourceOptimizations=false`). The Fire TV may show its old saved picture until
  the app is reinstalled.
- **The remote:** **Up** goes to the buttons at the top (the one you're on turns white with a blue edge, from
  1.5.2), **◀ ▶** moves between them, **OK** presses one, **Down** goes back to the spyglass. On the
  spyglass, **OK** opens the MIDI connections and **◀ ▶** shows the next pair.
- The edges keep clear of the TV's overscan, so the buttons and the bottom of the screen aren't cut off.
- **No FM-1 with you?** Tick **Piano (built in)** under the keyboard: it plays out of the TV.
- Some TV boxes (an onn Google TV box) have no Android MIDI service: there the app talks to USB MIDI
  directly, for the FM-1 and one keyboard (`UsbMidi.java`). The onn tested couldn't be a USB host at all,
  though.

## Over Bluetooth

No cable to the FM-1: it can sit across the room on its battery. It needs the Big Screen firmware
from this app's 1.3 or later (an older one sends its screen over USB only; plug it in once and tap
**Update FM-1**).

1. On the FM-1, hold **HOME** and press **GLO**: the **BLUETOOTH** page. **K1 BLUETOOTH** on **ON**,
   **K3 BLE ROLE** on **DEVICE**. It says **WAITING FOR DEVICE**.
2. Unplug the FM-1's USB cable (or never plug it in). The app says **No FM-1 yet** (with the spyglass off): tap
   **Find the FM-1 over Bluetooth**, and **Allow** Nearby devices. It finds **FM1 Community_BLE**,
   connects, and the title says **Bluetooth**.
3. From then on it connects by itself whenever the FM-1 isn't plugged in. Plug it in, and the app moves
   to USB (faster); firmware is only ever installed over USB.

The FM-1 takes one Bluetooth connection at a time: close this app before connecting a computer
([FM-1 Big Screen](https://github.com/pfkellogg/fm1-big-screen) on a Mac works over Bluetooth too), and the
other way round.

From 1.4.3 the **BT** button at the top shows the Bluetooth connection: **BT: on** (connected here),
**BT: trying** (this tablet can't reach the FM-1), **BT: busy** (another app on this tablet has it) or
**BT: off** (you disconnected it here). Tap it to **Disconnect**, **Connect again** or **Forget this FM-1**.

**BT: trying, and the FM-1's BLUETOOTH page says MIDI READY?** Another device has the FM-1. A TV box,
phone or computer that once **paired** with it keeps reconnecting in the background, even while its
Bluetooth menu says "Disconnected". Forget (unpair) **FM1 Community_BLE** on that device: on Google TV,
**Settings › Remotes & Accessories › FM1 Community_BLE › Forget**.

## Over Wi-Fi (test release)

**New in 1.6.42.** No cable and no router: the FM-1 makes its own Wi-Fi network, and the tablet joins it. It needs a
firmware built with Wi-Fi. The first one is **BIG SCREEN CLASSICAL WI-FI 1.0**, a test release:
[download it here](https://github.com/pfkellogg/fm1-base-wifi/releases/tag/classical-wifi-1.0). Other firmwares that
use the Big Screen protocol get Wi-Fi in the coming days. It's built on fm1-base by Charles Vestal, with the Wi-Fi of
Henri David ([pull request #132](https://github.com/charlesvestal/fm1-base/pull/132)). Android 10 or later.
Videos: [it's released](https://youtu.be/R1bAme6J7SI) · [6 steps in a minute](https://youtube.com/shorts/StJhXzjcPKk) · [on a tablet](https://youtu.be/vjTz3CrxP-o)

1. Switch the FM-1 on. For a minute, the bottom of its screen shows its network's name (**WI-FI FM1-** and four
   characters) and an 8-digit **PASSWORD**. Hold PLAY for 2 seconds to show them again.
2. On the tablet, join that network with that password (Android's Wi-Fi settings, or tap **Wi-Fi…** at the top of
   the app and type them; Android then asks once to **Connect**).
3. The FM-1 shows **WI-FI: HOLD PLAY** and the app says, big and out loud, **Hold PLAY on the FM-1 for 2 seconds**.
   Hold PLAY for 2 seconds: this tablet is let in (a quick press still plays the music, so a stray device on the
   network can't take PLAY away mid-set). Until then the FM-1 takes nothing from this tablet. (Or type the code shown
   under it in the app's box and tap **Connect**.)
4. A small **green light marked Wi-Fi** beside the FM-1's screen says the screen comes over Wi-Fi. The on-screen
   keys, knobs and buttons play the FM-1 over Wi-Fi too, and so does a keyboard plugged into the tablet; the
   spyglass names each note you play.

The FM-1 serves up to four paired devices over Wi-Fi at once (two tablets and a Mac, say; each types the code once), plus one on its cable. Every
key release is sent twice, and the FM-1 lets go of every key if the app goes quiet for 3 seconds, so a lost
message can't leave a note ringing.

**A VPN on the tablet (Tailscale, say) blocks it:** the button says **Wi-Fi: VPN**. Leave the app out of the VPN
(Tailscale: **Settings › Excluded apps**).

Why Wi-Fi rather than Bluetooth for the screen: Bluetooth MIDI carries about 10 KB/s at best, and a busy FM-1
screen needs up to about 100 KB/s, which we measured going through over Wi-Fi with room to spare; a message from
the tablet reached the FM-1 and came back in about 3 ms. The FM-1 has one radio for both, and Wi-Fi
firmwares keep Bluetooth off.

## If there's no sound

- **The keyboard's volume slider** (a Keystation has one) sets the FM-1's volume. Slid down, the FM-1
  plays silently; turning the FM-1's preset knob loads the preset's own volume, which is why that seems
  to fix it. Keep the slider up.
- **Close Synth Spyglass and MIDI Bridge.** If one of them is on, it holds the FM-1 and this app shows
  "No FM-1 yet".
- **Nothing ticked under TO?** Tap **MIDI** and tick **FM-1** (or **Piano (built in)**) under your keyboard.
- **The FM-1's volume and headphone cable**, as always.

## Build it yourself

Java 17 and the Android SDK:

```
./gradlew assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk
```

`test/run.sh` checks the screen and updater messages on a computer, no tablet needed. Debug builds
include a pretend FM-1 ("FM1 Simulator") for trying the app without one.

## Other firmwares: ChoralRoot, JIANT FM and Skiff

The screen messages work with any FM-1 firmware that sends them (the screen part is MIT). The first community firmware
with it: **ChoralRoot + FM-1 Big Screen** ([pfkellogg/ChoralRootFM1](https://github.com/pfkellogg/ChoralRootFM1/blob/big-screen/BIG_SCREEN.md)),
Quixotic7's chord instrument with 32 lines added. Over USB; "Update FM-1" doesn't show on it (it would replace it).

The second: **JIANT FM + FM-1 Big Screen** ([pfkellogg/JIANT](https://github.com/pfkellogg/JIANT/blob/big-screen/BIG_SCREEN.md)),
juanjiant's music system (synths, drums, a sequencer, songs), V10.49 with 38 lines added. Also over USB only, and
"Update FM-1" doesn't show on it either. JIANT has daily builds; ours stays at V10.49 until the screen is added to a newer one. Watch it: [JIANT FM on a Big Screen](https://youtu.be/7o5s0EDJX5c).
JIANT also says which sound is playing, shown on top of the spyglass, and the app finds it by its own USB name,
"JIANT" (both since 1.4.0; earlier versions kept waiting for the FM-1).

The third: **Skiff + FM-1 Big Screen** ([pfkellogg/skiff](https://github.com/pfkellogg/skiff/blob/big-screen/BIG_SCREEN.md)),
illuminus5's six-track groovebox, Skiff 2.1.1 with about 37 lines added, and the sound playing on the spyglass too. USB only.
All three come from Leo Kuroshita's Felucca, and so do 23 of the 25 most popular FM-1 firmwares
([FIRMWARE_FAMILY.md](https://github.com/pfkellogg/skiff/blob/big-screen/FIRMWARE_FAMILY.md)). Watch it: [Skiff on a Big Screen + the FM-1 Firmware Family Tree](https://youtu.be/lmMT-FtAoSE).

The fourth: **[SLOOP + FM-1 Big Screen](https://github.com/pfkellogg/sloop-fm1/blob/big-screen/BIG_SCREEN.md)**, isod89's live groovebox and the most starred FM-1 firmware, SLOOP 2.8.5 with about 40 lines added, and the sound playing on the spyglass too. Tested on a real FM-1 (2026-11-07) on a Mac. Download it from its [Releases](https://github.com/pfkellogg/sloop-fm1/releases). Watch it: [SLOOP on a Big Screen](https://youtu.be/Pd4Bm6JvtkU).

The fifth: **[Melodee + FM-1 Big Screen](https://github.com/pfkellogg/melodee/blob/big-screen/BIG_SCREEN.md)**, keremimo's multi-engine synth and sequencer, Melodee 1.6.1 with the mirror added, and the sound playing on the spyglass too. USB only. Tested on a real FM-1 (2026-11-07) on a Mac and an Android tablet. Download it from its [Releases](https://github.com/pfkellogg/melodee/releases). Plain Melodee doesn't send its screen: it's fine to keep using it, and you only need this build to see it here. Watch it: [FM-1 Mirror's Big Update: Smooth, a Floating Spyglass, and Melodee on a Big Screen](https://youtu.be/Cve21r8oZJs).

The sixth: **[Erik37 + FM-1 Big Screen](https://github.com/pfkellogg/erik37/blob/big-screen/BIG_SCREEN.md)**, genkigenki's grand piano firmware, Erik37 1.3 with the mirror added, and the sound playing on the spyglass too. USB only (Erik37 builds without Bluetooth). Tested on a real FM-1 (2026-11-14). The code is public; there's no download while it's offered to genkigenki ([pull request #13](https://github.com/genkigenki/erik37/pull/13)). Watch it: [FM-1 Big Screen: Sharper Text, Erik37's Damper Sound, and Coming to iPhone & iPad](https://youtu.be/S677yseRAsM).

The seventh: **[NACHTFAHRT + FM-1 Big Screen](https://github.com/pfkellogg/fm1-nachtfahrt/blob/big-screen/BIG_SCREEN.md)**, Cranky Man's generative Berlin School instrument, NACHTFAHRT 1.0 with the mirror added, and the piece playing on the spyglass. USB only. Tested on a real FM-1 (2026-11-17). The code is public; no download while it's offered to Cranky Man ([pull request #9](https://github.com/FartyPants/fm1-nachtfahrt/pull/9)). Its sibling NACHTBAR (a tenor sax in a late-night jazz bar) hasn't published its source yet; it's asked for ([issue #3](https://github.com/FartyPants/fm1-nachtbar/issues/3)) so it can get the same. Watch it: [NACHTBAR, and NACHTFAHRT on a Big Screen (Before/After)](https://youtu.be/TzhZUkLPeHU).

**Built in by its author.** **[Skiff Atlatl](https://github.com/LIkst4/skiff-atlatl)** 1.2 by LIkst4, a six-track groovebox forked from Skiff, has the screen part in its own release: install it as it is, from its [Releases](https://github.com/LIkst4/skiff-atlatl/releases), and FM-1 Big Screen shows it big. No Big Screen version needed. Thank you, LIkst4! Tested on a real FM-1 (2026-11-21). The app names it "Skiff Atlatl" from Mac 1.3.15 and Android 1.6.5 (earlier versions call it "Skiff").

**Sweeten** (from 1.3.22 and Android 1.6.13; in the **Sound** menu from 1.6.16) makes the Mellotron sound the way a good stereo does: a little warmth and air, soft tape saturation, stereo width (a slow chorus) and a small room. Remembered. The same recipe is on the [Flute Lab](https://aikellogg.com). Video, with real recordings of the Mellotron flute squeezed into 79 KB on the FM-1 itself: [A Mellotron Flute Squeezed into 79 KB on the M-VAVE FM-1](https://youtu.be/I_IcpR6xEdA).

**Big Knobs and Key Lights** (Android 1.6.14, Mac 1.3.23): **Knobs: on** puts the FM-1's eight knobs big in the empty space beside its screen (the screen keeps its size): drag one, up for clockwise, and the real one turns (several at once with several fingers); MASTER holds until the FM-1's own MASTER knob moves. **Lights: on** adds a slim strip under the screen with the FM-1's buttons and 27 keys, lit (amber) and glowing (soft amber) as on the FM-1, the notes you play in blue; touch a button or key on it and the real one is pressed (hold one and press another: combinations work). **Every key plays** (fixed after 1.6.25): firmwares that read the keys' velocity (BIG SCREEN CLASSICAL, SFX and other fm1-base builds with velocity) dropped touches on the keys the FM-1 reads by touch, the lower ones on most FM-1s; the strip now also sends the keys held through fm1-base's console remote, which those firmwares take ([charlesvestal/fm1-base#105](https://github.com/charlesvestal/fm1-base/issues/105)). For Charles Vestal's fm1-base firmwares with their mirror on (Polly, LOOM-8 up to 0.18.2 and others: his own messages, thank you Charles) and the new Big Screen builds from [aikellogg.com](https://aikellogg.com).

**1.6.19: SHRUB's knobs and buttons.** SHRUB now takes the app's Big Knobs and button presses too (Steve Duda's newest SHRUB), so Knobs and Lights show for it again; it's named as a firmware with its own Big Screen, so the "older Big Screen" note never shows for it.

**1.6.18: SHRUB on the big screen.** Steve Duda (Xfer Records) added FM-1 Big Screen to SHRUB himself, in its own way: its screen shows big. A firmware whose author added the screen like this, and that doesn't take the app's knobs and buttons, gets no "older Big Screen" note and no Knobs or Lights that would do nothing.

**1.6.17: after a flash, you hear the new firmware first.** When a different firmware connects than last time, the app's own sound (Rich or a Mellotron) turns off, so it never plays over the new firmware's sound, and a message says so: turn it back on in the **Sound** menu. The same firmware again changes nothing.

**1.6.20: several FM-1s at once** (⚠️ **not thoroughly tested**: a pre-release; with one FM-1, use 1.6.19, the latest release). Plug in two or more (a USB hub): each is linked and shown. A row of **tabs** appears (**FM-1 1**, **FM-1 2**, … with the firmware each runs): the yellow one is the FM-1 the buttons, Big Knobs, Key Lights and the keyboard work with; tap another to switch (the app moves over to it in a second or two). **Side by side** shows every FM-1's screen at once, the one picked framed in yellow; tap a screen to pick it. **LOCKED: knobs move all** sends every Big Knob turn and Key Lights press to all the FM-1s together; **Unlocked: one FM-1** only to the one picked (turning a physical knob on one FM-1 doesn't move the others). Unplug one and the others go on. Firmware installs only with one FM-1 plugged in. With one FM-1 nothing changes.

**1.6.16: Rich sounds and one Sound menu.** **Rich sounds**: a real sampled instrument for the sound the FM-1 is playing, out of the tablet or TV, the way the Mellotron is (the FM-1's 1 MB of flash has no room for samples). It is the desktop app's synth, [rustysynth](https://github.com/sinshu/rustysynth) (MIT, sinshu), built for Android (rich-jni: arm64 tablets and phones, and 32-bit Fire TV sticks), playing [GeneralUser GS](https://github.com/mrbumpy409/GeneralUser-GS) by S. Christian Collins (128 General MIDI instruments, free to use; a 32 MB download, **Sound › Get sounds… › Rich sounds**). **Auto** follows the sound the FM-1's firmware names (B3 ORGAN: a Drawbar Organ, a Percussive Organ with PERC on, a Rock Organ with OD on; a sound named FLUTE, STRINGS, PIANO: that instrument), or pick one of the 128 under **Rich's instrument**. Keys play it as hard as they're played. The **Sound** button replaces the Mellotron button (which stepped through the sounds, then off), the FM-1 / Mellotron lights and the Sweeten light: tap it (on a TV, OK) for **FM-1 only**, **Rich sounds**, a **Mellotron**, **Hear the FM-1 too**, **Sweeten**, **Rich's instrument** and **Get sounds…**. The bar's buttons get a little more room, so no label is cut short ("Mirr…"), and the app's title hides when there's no room for all of it.

**1.6.15:** the FM-1's screen fills all the room again (Smooth on: any size, not just whole steps); the bar always fits on one row (shorter Mirror / Smooth / Knobs / Lights buttons, bright when on, dimmed when off; smaller text before anything is cut off) and its buttons are rounded. **On a TV**, the remote works the knobs and the strip: arrow down to the knobs (up / down picks one, left / right turns it) or to the strip (left / right along the buttons or keys, up / down between them, OK presses, held OK holds). An FM-1 whose firmware has no Big Screen shows **You need to install a Big Screen firmware of your choice** with a big button to [aikellogg.com](https://aikellogg.com/#/make-big-screen) (and **No FM-1 yet** has it too); a firmware with the older Big Screen (the screen only) says its new version brings Big Knobs and Key Lights.

**Big Screen version 2.** David Konsumer's [bigscreen.h](https://github.com/konsumer/foma/tree/main/bigscreen) (MIT) is the next version of the Big Screen protocol: the FM-1 sends only the parts of the screen that changed, compressed, and says when a frame is whole, so the picture never shows half a frame (about 0.7 KB a frame instead of 1.8 KB, and half the lag). The app asks for version 2 first and falls back to version 1 by itself, so every Big Screen firmware keeps working (checked with SLOOP on a real FM-1); firmware using bigscreen.h (fomajam, and the ones that switch to it) shows whole frames. Our decoder matches bigscreen.h's own output pixel for pixel. Thank you, David!

**Firmware built on fm1-base, with its own mirror.** Charles Vestal's [fm1-base](https://github.com/charlesvestal/fm1-base) has a screen mirror of its own (his protocol, not Big Screen's). From 1.6.7 (and Mac 1.3.17) FM-1 Big Screen understands it too, so firmware built on fm1-base with that mirror turned on (`mirror = true`) shows big with nothing else to install, for example Polly, LOOM-8 (0.13 to 0.18.2), Ocarina, Mutable Dreams, ECHOFIELD, JAMTRACK, Kris Jangle and LOAF BREAKER. Thank you, Charles! Tested on a real FM-1 with Polly 0.6.4 (2026-11-21) on a Mac and a Fire TV Stick. **LOOM-8 0.13 to 0.18.2 only:** from 0.19 (27 Nov 2026) LOOM-8 builds with its mirror off (its RAM went to new engines), so it sends no screen and nothing can show it; use [LOOM-8 0.18.2](https://github.com/charlesvestal/fm1-loom/releases/tag/v0.18.2) for Big Screen.

**Offered to the authors.** The screen part is offered to each firmware's own author, so it can be in their official releases: M-VAVE's Official Open ([m-vave/fm1_open#24](https://github.com/m-vave/fm1_open/pull/24), tested on a real FM-1), SLOOP ([isod89/sloop-fm1#263](https://github.com/isod89/sloop-fm1/pull/263)), Erik37 ([#13](https://github.com/genkigenki/erik37/pull/13)) and NACHTFAHRT ([#9](https://github.com/FartyPants/fm1-nachtfahrt/pull/9)). Melodee's author is happy with the separate build (no room in Melodee itself for now).

**The spyglass works with any firmware.** It needs no change to the firmware and no Big Screen: it shows the notes played through FM-1 Big Screen (a keyboard on **MIDI**), on the staff, with the waveform of the FM-1's real sound. With a firmware that doesn't send its screen (NACHTBAR, say) the spyglass still works. On its own, for any MIDI keyboard, it's [MIDI Spyglass](https://github.com/pfkellogg/midi-spyglass).

**LOOM-8** ([Charles Vestal's groovebox](https://github.com/charlesvestal/fm1-loom)) mirrors its own screen: from LOOM-8 0.13, its [Mirror page](https://charlesvestal.github.io/fm1-loom/mirror/) (Chrome or Edge, over USB) shows it and lets you play the panel from there. It speaks its own messages, not FM-1 Big Screen's, and there's no Big Screen build of it here: Charles prefers one LOOM-8, so use its page.

With Keys on SLOOP, a keyboard plays track 1 only: FM-1 Big Screen on a Mac sends it on channel 1, while the FM-1's own keys play the selected track. Tested 2026-11-04: on track 1 both play the same sound. To have the keyboard follow the selected track, SLOOP's manual gives GLO > MIDI 2 > IN = CH 1 (not tested yet). Tested with FM-1 Big Screen on a Mac.

### Newer FM-1s (a different flash chip)

FM-1s sold from late 2026 have a different memory chip (UCUN UC25HQ80, ID `0xB36014`; the first ones have a Puya P25Q80,
`0x856014`). You can't tell them apart by the logo or the colour: [M-Flasher](https://github.com/jvitkauskas/m-flasher) reads the chip and says which one yours has.
On a newer FM-1:

- **SLOOP + Big Screen** (2.8.5), **Melodee + Big Screen** (1.6.1) and **Erik37 + Big Screen** (1.3) know the new chip: saving works.
- **NACHTFAHRT** (and so NACHTFAHRT + Big Screen) has a report on its own tracker that it doesn't work properly on newer FM-1s.
- **ChoralRoot, JIANT FM and Skiff + Big Screen** don't know it yet. They don't damage anything, but they keep your
  work in memory only: it's gone when you switch off, and installing another firmware from them may fail. Their own
  authors have fixed it (ChoralRoot 0.32, Skiff 2.2, JIANT in its newest test builds), and these Big Screen builds will
  follow. Until then, on a newer FM-1, use those firmwares without the big screen, or SLOOP or Melodee with it.
- If an FM-1 doesn't start after an install, [M-Flasher](https://github.com/jvitkauskas/m-flasher) or M-VAVE's recovery can put a firmware back.

Not yet tested by us on a newer FM-1 (2026-11-08).

## For firmware authors

Want your FM-1 firmware to show big here, smoothly? **[Fix your firmware](https://aikellogg.com/#/fix-your-firmware)**
on aikellogg.com has the best-practice guide for FM-1 Big Screen (send only what changed, never drop: wait for the
link, keep your picture, light the keys and read the knobs through the platform) and a free form: send us your
firmware's repository and we send you the fix. Video: [Best Practice Guide for FM-1 Big Screen](https://youtu.be/En7lYeFrhkk).
Every FM-1 firmware with a Big Screen build: [Big Screen FWs](https://aikellogg.com/#/bigscreen-fws), updated every night
from The Firmware Hub.

## For the curious

Plain Java, Android's own MIDI, no other libraries.

- `Codec.java`: the screen messages. The app sends `F0 7D 'F' 'S' 00 F7` about once a second (`01` to
  have the whole screen sent again); the FM-1 sends each row it paints as
  `F0 7D 'F' 'S' 01 row col <runs> F7`, each run a count and an RGB565 colour. Firmware that knows it
  also sends the sound playing, `F0 7D 'F' 'S' 02 <name> F7` (ASCII), after each hello and when it changes.
  Also M-VAVE's updater messages.
- `Installer.java`: the Big Screen installer, a port of M-VAVE's own web updater.
- `Inputs.java`: the MIDI connections in pairs (from MIDI Spyglass), with "FM-1" meaning this app's own
  link. `Synth.java`: the built-in piano. `UsbMidi.java`: USB MIDI without Android's MIDI service.
  `Played.java`: what's played, for the spyglass. `Ble.java`: the FM-1 over Bluetooth MIDI.
- `Glass.java`, `Gm.java`: the spyglass, from MIDI Spyglass. `StaffView.java`, `Chord.java`, `NoteNames.java`: the staff, the chord
  names and note names, from Synth Spyglass for Android.
- `firmware/`: the Big Screen firmware package the app installs, built from
  [pfkellogg/fm1_open, branch `screen-out`](https://github.com/pfkellogg/fm1_open/tree/screen-out).
  Its screen part is MIT licensed, so any FM-1 firmware can use it.

## License

GPL-3.0 (see LICENSE), like M-VAVE's FM1 Open application code it builds on. © 2026 Patrick F.
Kellogg. The built-in piano's samples: the Salamander Grand Piano by Alexander Holm, CC BY 3.0. The Mellotron's flute,
**A Contour ShuttleXpress (or ShuttlePRO) as a knob remote** (from 1.6.21, a pre-release; built, not yet tried on Android, tested in the desktop app with a real ShuttleXpress): plug it into the tablet's USB (a hub for the FM-1 and the Shuttle together) and allow it when Android asks. ([video](https://youtu.be/mReQ0qHMnH4)) The **inner dial** turns the chosen knob, one notch = one click of the real knob; the **outer ring** turns it fast (further = faster). **Button 1 / 2**: previous / next knob; **hold 1**: says which FM-1 and knob you're on; **hold 2**: speech on or off. **Button 3**: SEL, pressed as long as you hold it. **Button 4**: the next FM-1 (**hold 4**: Side by side or one at a time). **Button 5**: the lock. Everything is said out loud (the tablet's voice) and shown big.

strings, choir and the other Mellotron-style sounds are generated by programs (tools/make_mellotron_*.py, no recordings), part of this project. M-VAVE and FM-1 are M-VAVE's names; this app isn't an M-VAVE product.
