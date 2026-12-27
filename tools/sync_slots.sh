#!/bin/sh
# The Slot Editor's core is the desktop app's own code: copied here as it is, never changed here.
# Usage: tools/sync_slots.sh [the desktop app's folder]
set -e
here=$(cd "$(dirname "$0")/.." && pwd); from=${1:-$here/../fm1-win-wifi}
for f in slotfx fit rack taj double guitar juno leslie melancholy shimmer sieve studio tapeecho tube; do cp "$from/src/$f.rs" "$here/slots-jni/src/core/$f.rs"; done
awk '/^const GUITAR_SLIDERS/{p=1} p{print} p&&/^\];/{exit}' "$from/src/main.rs" > "$here/slots-jni/src/core/guitar_sliders.in"
awk '/fn fft\(/{p=1} p{print} p&&/^}/{exit}' "$from/src/unleash.rs" > "$here/slots-jni/src/core/fft.in"
