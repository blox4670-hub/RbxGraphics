package com.zertax.rbxgraphics;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only live game players from the foreground Roblox process. No focus history. */
final class GameAudio {
    private static final Pattern PLAYER = Pattern.compile(
        "(?m)^\\s*AudioPlaybackConfiguration\\s+piid:[^\\r\\n]*?\\bu/pid:\\d+/(\\d+)\\s+state:started\\s+[^\\r\\n]*?\\busage=USAGE_GAME\\b");

    static boolean active(String players, String pid) {
        if(pid==null || !pid.matches("[1-9][0-9]*"))return false;
        Matcher m=PLAYER.matcher(players);
        while(m.find())if(pid.equals(m.group(1)))return true;
        return false;
    }

    // Linear volume multiplier with smooth endpoints, independent of the clip envelope.
    static final class Ramp {
        private float start=1f, target=1f;
        private long changed;
        void reset(int percent,long now){
            start=target=Math.max(0,Math.min(100,percent))/100f;
            changed=now;
        }
        void set(int percent,long now){
            float next=Math.max(0,Math.min(100,percent))/100f;
            if(next==target)return;
            start=value(now);
            target=next;
            changed=now;
        }
        float value(long now){
            float t=Math.max(0f,Math.min(1f,(now-changed)/450f));
            return start+(target-start)*t*t*(3f-2f*t);
        }
        boolean changing(long now){return start!=target && now-changed<450;}
    }
}
