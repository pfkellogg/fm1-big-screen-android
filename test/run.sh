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
java -cp build/test com.pfkellogg.fm1mirror.MidiSplitTest
