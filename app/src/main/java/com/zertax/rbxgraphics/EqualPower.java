package com.zertax.rbxgraphics;

/** Constant power weights with attenuation only when correlated samples could clip. */
final class EqualPower {
    final float outgoing, incoming;

    EqualPower(float progress,float menuVolume,float cueVolume) {
        double angle=Math.max(0,Math.min(1,progress))*Math.PI/2;
        float out=(float)Math.cos(angle), in=(float)Math.sin(angle);
        float peak=Math.max(1,out*menuVolume+in*cueVolume);
        outgoing=out/peak;
        incoming=in/peak;
    }
}
