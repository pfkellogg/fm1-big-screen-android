#!/bin/sh
# Checks the screen and updater messages on a computer (no phone needed).
cd "$(dirname "$0")/.." && mkdir -p build/test &&
javac -d build/test app/src/main/java/com/pfkellogg/fm1mirror/Codec.java test/CodecTest.java &&
java -cp build/test com.pfkellogg.fm1mirror.CodecTest firmware &&
javac -d build/test app/src/main/java/com/pfkellogg/fm1mirror/VolClamp.java test/VolClampTest.java &&
java -cp build/test com.pfkellogg.fm1mirror.VolClampTest &&
javac -d build/test app/src/main/java/com/pfkellogg/fm1mirror/Controls.java app/src/main/java/com/pfkellogg/fm1mirror/I18n*.java test/ControlsTest.java &&
java -cp build/test com.pfkellogg.fm1mirror.ControlsTest &&
javac -d build/test app/src/main/java/com/pfkellogg/fm1mirror/MidiSplit.java test/MidiSplitTest.java &&
java -cp build/test com.pfkellogg.fm1mirror.MidiSplitTest &&
mkdir -p build/test/stub && cp app/src/main/resources/com/pfkellogg/fm1mirror/shrubknobs.txt build/test/com/pfkellogg/fm1mirror/ &&
printf 'package com.pfkellogg.fm1mirror;\nfinal class Panel { static byte[] turn(int e, int c) { int n = Math.max(-63, Math.min(63, c)); return new byte[] {(byte) 0xF0, 0x7D, 70, 83, 4, (byte) (e & 7), (byte) (n & 127), (byte) 0xF7}; } }\n' > build/test/stub/Panel.java &&
javac -cp build/test -d build/test build/test/stub/Panel.java app/src/main/java/com/pfkellogg/fm1mirror/ShrubKnobs.java test/ShrubKnobsTest.java &&
java -cp build/test com.pfkellogg.fm1mirror.ShrubKnobsTest $FM1_SHRUB_PAGES
