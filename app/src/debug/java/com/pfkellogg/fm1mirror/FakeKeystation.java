package com.pfkellogg.fm1mirror;

import java.io.IOException;

/** Debug builds only, off in the manifest: a pretend Keystation 49, with its transport port. */
public class FakeKeystation extends FakeKeyboard {
    @Override
    void step(int i) throws IOException {
        if (i % 4 == 0) send(0, 0xbd, 1, 40);
        else if (i % 4 == 1) send(0, 0xed, 0, 90);
        else if (i % 4 == 2) send(1, 0x90, 94, 127);
        else send(0, 0xbd, 7, 96);
    }
}
