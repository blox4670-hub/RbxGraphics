package com.zertax.rbxgraphics;

/** Times are milliseconds. A zero end means the end of the source. */
final class AudioClip {
    final int start, end, fadeIn, fadeOut;

    AudioClip(int duration, int from, int to, int in, int out) {
        start = from;
        end = to == 0 ? duration : to;
        if (start < 0 || start >= end || end > duration)
            throw new IllegalArgumentException("Revisa inicio y fin. Duración del audio: "+duration/1000.0+" s.");
        fadeIn = Math.max(0,Math.min(5000,in));
        fadeOut = Math.max(0,Math.min(5000,out));
    }

    float gain(long elapsed, int position) {
        float attack = fadeIn == 0 ? 1 : (float)elapsed/fadeIn;
        float release = fadeOut == 0 ? 1 : (float)(end-position)/fadeOut;
        return Math.max(0,Math.min(1,Math.min(attack,release)));
    }

    int entry(int saved, boolean restart) {
        return restart || saved < start || saved >= end ? start : saved;
    }
}
