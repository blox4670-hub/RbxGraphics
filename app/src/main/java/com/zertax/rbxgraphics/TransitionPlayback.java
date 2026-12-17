package com.zertax.rbxgraphics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** Prepares the cue while the menu plays and coordinates both tracks on the main thread. */
final class TransitionPlayback {
    static final String DURATION="transitionCrossfade";
    static final int DEFAULT_TENTHS=20;
    private static final int MAX_START_WAIT_MS=2500;

    private final Handler main=new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final ClipPlayer menu;
    private final ClipPlayer cue;
    private final Runnable done;
    private final Runnable update=this::update;
    private boolean started, closed, overlapping, exiting;
    private int length, lastElapsed;
    private long deadline;

    TransitionPlayback(Context context,SharedPreferences prefs,ClipPlayer menu,
                       PlaybackFocus focus,Runnable done) {
        this.prefs=prefs;
        this.menu=menu;
        this.done=done;
        cue=new ClipPlayer(context,prefs,this::complete,this::complete,true,focus);
    }

    void prepare(){cue.prepare();}
    boolean started(){return started;}
    boolean blending(){return overlapping;}
    boolean playing(){return !closed && cue.playing();}

    /** Freeze the crossfade gains while the two existing envelopes fade out. */
    void fadeForExit() {
        if(closed || exiting)return;
        exiting=true;
        main.removeCallbacks(update);
        if(menu!=null)menu.cancelHandoff();
        cue.silence(true,false);
    }

    void start() {
        if(started)return;
        started=true;
        if(closed){
            if(menu!=null)menu.silence(true,true);
            return;
        }
        int requested=100*Math.max(0,Math.min(50,prefs.getInt(DURATION,DEFAULT_TENTHS)));
        if(menu==null || !menu.playing()){
            if(menu!=null)menu.silence(false,true);
            cue.play();
        }else if(requested==0){
            menu.handOff(cue::play);
        }else{
            length=requested;
            overlapping=true;
            cue.mix(0);
            deadline=SystemClock.elapsedRealtime()+MAX_START_WAIT_MS;
            cue.play();
            if(!closed)main.post(update);
        }
    }

    private void update() {
        if(closed || !overlapping)return;
        int elapsed=cue.elapsed();
        long now=SystemClock.elapsedRealtime();
        if(elapsed>lastElapsed)deadline=now+MAX_START_WAIT_MS;
        lastElapsed=elapsed;
        if(now>=deadline){
            complete();
            return;
        }
        if(elapsed>0){
            // Stop the blend before either selected excerpt runs out.
            length=Math.min(length,elapsed+Math.min(menu.remaining(),cue.remaining()));
            float progress=Math.min(1,elapsed/(float)length);
            EqualPower mix=new EqualPower(progress,menu.level(),cue.level());
            menu.mix(mix.outgoing);
            cue.mix(mix.incoming);
            if(progress>=1){
                overlapping=false;
                menu.silence(false,true);
                menu.clearMix(false);
                cue.clearMix(false);
                return;
            }
        }
        main.postDelayed(update,16);
    }

    void finish() {
        if(closed)return;
        main.removeCallbacks(update);
        if(menu!=null && menu.playing())menu.silence(true,false);
        if(cue.playing())cue.finish(this::complete);
        else complete();
    }

    private void complete() {
        if(closed)return;
        if(exiting){
            cue.release();
            return;
        }
        if(started && menu!=null){
            // Finish the outgoing track if the clip ended or lost focus during the overlap.
            if(overlapping)menu.silence(false,true);
            else menu.silence(true,true);
        }
        close(false);
        done.run();
    }

    void close(boolean recoverMenu) {
        if(closed)return;
        closed=true;
        overlapping=false;
        main.removeCallbacks(update);
        cue.release();
        if(menu!=null){
            menu.cancelHandoff();
            menu.clearMix(recoverMenu);
        }
    }
}
