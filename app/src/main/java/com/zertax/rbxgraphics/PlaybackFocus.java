package com.zertax.rbxgraphics;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** One Android focus request for all tracks in a playback session. */
final class PlaybackFocus {
    private final AudioManager audio;
    private final AudioFocusRequest request;
    private final Set<ClipPlayer> clients=new LinkedHashSet<>();
    private boolean available;

    PlaybackFocus(Context context) {
        audio=context.getSystemService(AudioManager.class);
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(this::changed,new Handler(Looper.getMainLooper())).build();
    }

    AudioAttributes attributes() { return request.getAudioAttributes(); }

    boolean inCall() { return audio.getMode()!=AudioManager.MODE_NORMAL; }

    boolean acquire(ClipPlayer player) {
        if(clients.isEmpty()){
            available=audio.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        if(!available)return false;
        clients.add(player);
        return true;
    }

    void drop(ClipPlayer player) {
        if(clients.remove(player) && clients.isEmpty()){
            available=false;
            audio.abandonAudioFocusRequest(request);
        }
    }

    private void changed(int change) {
        available=change==AudioManager.AUDIOFOCUS_GAIN;
        for(ClipPlayer client:new ArrayList<>(clients)){
            if(clients.contains(client))client.focusChanged(change);
        }
    }
}
