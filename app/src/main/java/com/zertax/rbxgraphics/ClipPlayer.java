package com.zertax.rbxgraphics;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

/** Main-thread player shared by editor preview and Roblox playback. */
final class ClipPlayer {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MediaPlayer media = new MediaPlayer();
    private final SharedPreferences prefs;
    private final Context context;
    private final Runnable done, error;
    private AudioClip clip;
    private boolean released, seeking, playing, wanted, finished, returning;
    private int saved;
    private long began, fading = -1;
    private float lastGain, fadeFrom;
    private final Runnable tick = this::step;

    private final AudioManager audio;
    private final AudioFocusRequest request;
    private boolean focused, awaitingFocus;
    private Runnable afterFade;
    private float appliedVolume;
    private final GameAudio.Ramp reduction=new GameAudio.Ramp();
    private long nextCallCheck;
    private int scenePercent=100;
    private boolean focusDuck;
    private float fadeLimit;
    private int fadeDuration;
    private long startedAt;
    private boolean timing;

    void enableTiming(){timing=true;}
    private void mark(String event){
        if(timing)android.util.Log.i("RbxMusicTiming",event+" "+SystemClock.elapsedRealtime());
    }
    private final Runnable firstProgress=new Runnable(){
        public void run(){
            if(!playing || released || seeking)return;
            if(media.getCurrentPosition()>began){mark("progress");return;}
            if(SystemClock.elapsedRealtime()-startedAt<1500)main.postDelayed(this,20);
        }
    };
    private final Runnable resumeAfterCall=this::begin;

    void reduce(int percent){
        if(released)return;
        long now=SystemClock.elapsedRealtime();
        scenePercent=percent;
        int limit=focusDuck?prefs.getInt("reducedPercent",20):100;
        reduction.set(Math.min(percent,limit),now);
        if(playing && reduction.changing(now)){
            main.removeCallbacks(tick);
            step();
        }
    }

    private boolean callActive(){
        // Includes ringing, cellular and VoIP calls. Never request phone state or audio input.
        return audio.getMode()!=AudioManager.MODE_NORMAL;
    }

    private void focusChanged(int change) {
        if (released || (!focused && !awaitingFocus)) return;
        if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK && focused
             && prefs.getBoolean("autoReduce",false) && !callActive()){
            focusDuck=true;
            mark("duck_request");
            reduce(scenePercent);
            return;
        }
        if (change==AudioManager.AUDIOFOCUS_GAIN) {
            focusDuck=false;
            reduce(scenePercent);
            focused=true;
            awaitingFocus=false;
            if (wanted && !playing && !seeking) begin();
        } else if (change==AudioManager.AUDIOFOCUS_LOSS) {
            wanted=false;
            if (playing) pauseNow();
            abandon();
            error.run();
        } else {
            focused=false;
            awaitingFocus=true;
            if (playing) pauseNow();
            if (!wanted) abandon();
        }
    }

    private void abandon() {
        if (focused || awaitingFocus) {
            focused=awaitingFocus=false;
            focusDuck=false;
            reduction.set(scenePercent,SystemClock.elapsedRealtime());
            audio.abandonAudioFocusRequest(request);
        }
    }

    void finish(Runnable callback) {
        if (released || !playing) {
            callback.run();
            return;
        }
        afterFade=callback;
        silence(true,false);
    }

    private void paused() {
        if (!wanted) abandon();
        Runnable callback=afterFade;
        afterFade=null;
        if (callback!=null) callback.run();
        else if (wanted && !awaitingFocus) {
            wanted=false;
            play();
        }
    }

    ClipPlayer(Context context, SharedPreferences prefs, Runnable done, Runnable error) {
        this.context=context;
        this.prefs=prefs;
        this.done=done;
        this.error=error;
        audio=context.getSystemService(AudioManager.class);
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).setOnAudioFocusChangeListener(this::focusChanged,main)
            .setWillPauseWhenDucked(true).build();
    }

    void prepare() {
        try {
            media.setAudioAttributes(request.getAudioAttributes());
            media.setOnErrorListener((p,w,e)->{ fail(Lang.t("No se pudo reproducir el audio.")); return true; });
            media.setOnCompletionListener(p->{ if (playing && !seeking) end(); });
            media.setOnSeekCompleteListener(p->{
                if (released) return;
                seeking=false;
                if (wanted) begin();
            });
            media.setOnPreparedListener(p->{
                if (released) return;
                try {
                    clip=new AudioClip(p.getDuration(),prefs.getInt("fromSec",0)*1000,
                        prefs.getInt("toSec",0)*1000,prefs.getInt("fadeIn",10)*100,prefs.getInt("fadeOut",10)*100);
                    saved=clip.start;
                    if (wanted) seek();
                } catch (IllegalArgumentException e) { fail(e.getMessage()); }
            });
            media.setDataSource(context,Uri.parse(prefs.getString("song","")));
            media.prepareAsync();
        } catch (Exception e) { fail(Lang.t("Audio inaccesible. Vuelve a importarlo.")); }
    }

    void play() {
        if (released || wanted || afterFade!=null) return;
        wanted=true;
        if(playing && fading>=0 && returning){
            // A very short visit may end while fading. Complete a short tail
            // before seeking, rather than waiting several more seconds.
            long now=SystemClock.elapsedRealtime();
            if(fadeDuration-(now-fading)>120){
                fadeDuration=120;
                fadeFrom=lastGain;
                fading=now;
            }
        }
        if (clip==null || seeking || playing || awaitingFocus) return;
        saved=clip.entry(saved,returning && prefs.getBoolean("restartSong",true));
        returning=false;
        finished=false;
        seek();
    }

    private void seek() {
        seeking=true;
        media.seekTo(saved,MediaPlayer.SEEK_CLOSEST);
    }

    private void begin() {
        if (released || awaitingFocus || !wanted) return;
        main.removeCallbacks(resumeAfterCall);
        if(playing || seeking || clip==null)return;
        if(callActive()){
            main.postDelayed(resumeAfterCall,500);
            return;
        }
        if (!focused && audio.requestAudioFocus(request)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            fail(Lang.t("Android no concedió el foco de audio."));
            return;
        }
        focused=true;
        playing=true;
        began=saved;
        volume(clip.gain(0,saved));
        media.start();
        if(timing){
            startedAt=SystemClock.elapsedRealtime();
            mark("start");
            main.postDelayed(firstProgress,20);
        }
        step();
    }

    void silence(boolean smooth, boolean experience) {
        if (released) return;
        wanted=false;
        main.removeCallbacks(resumeAfterCall);
        returning |= experience;
        if (!playing) { abandon(); return; }
        if (!smooth || clip.fadeOut==0) pauseNow();
        else if (fading<0) {
            fading=SystemClock.elapsedRealtime();
            fadeDuration=clip.fadeOut;
            fadeLimit=reduction.value(fading);
            fadeFrom=lastGain;
            mark("fade");
            main.removeCallbacks(tick);
            step();
        }
    }

    private void pauseNow() {
        main.removeCallbacks(tick);
        volume(0);
        media.pause();
        main.removeCallbacks(firstProgress);
        mark("pause");
        saved=media.getCurrentPosition();
        playing=false;
        fading=-1;
        paused();
    }

    private void volume(float gain) {
        lastGain=gain;
        // MediaPlayer takes linear amplitude. A squared ramp gives more audible level changes.
        float multiplier=reduction.value(SystemClock.elapsedRealtime());
        // Releasing ducking cannot raise the volume during a fade-out.
        if(fading>=0)multiplier=fadeLimit=Math.min(fadeLimit,multiplier);
        appliedVolume=gain*gain*prefs.getInt("volume",40)/100f*multiplier;
        media.setVolume(appliedVolume,appliedVolume);
    }

    private void step() {
        if (!playing || released) return;
        int pos=media.getCurrentPosition();
        if (pos>=clip.end) { end(); return; }
        long now=SystemClock.elapsedRealtime();
        if(now>=nextCallCheck){
            nextCallCheck=now+200;
            if(callActive()){
                abandon();
                pauseNow();
                return;
            }
        }
        float gain=clip.gain(Math.max(0,pos-began),pos);
        if (fading>=0) {
            if (now-fading>=fadeDuration) { pauseNow(); return; }
            gain=Math.min(gain,fadeFrom*(1f-(float)(now-fading)/fadeDuration));
        }
        volume(gain);
        int untilFade=clip.end-pos-clip.fadeOut;
        int delay=(reduction.changing(now) || fading>=0 || pos-began<clip.fadeIn || untilFade<=0) ? 25 : Math.min(200,untilFade);
        main.postDelayed(tick,Math.min(delay,clip.end-pos));
    }

    private void end() {
        main.removeCallbacks(tick);
        playing=false;
        volume(0);
        if (media.isPlaying()) media.pause();
        saved=clip.start;
        fading=-1;
        if (!wanted || afterFade!=null) paused();
        else if (prefs.getBoolean("loopSong",false)) seek();
        else if (wanted) {
            abandon();
            finished=true;
            done.run();
        }
    }

    boolean idle() { return finished || (!playing && !wanted); }

    private void fail(String message) {
        if (released) return;
        Toast.makeText(context,message,Toast.LENGTH_LONG).show();
        release();
        error.run();
    }

    void release() {
        if (released) return;
        released=true;
        playing=false;
        main.removeCallbacksAndMessages(null);
        abandon();
        afterFade=null;
        media.release();
    }
}
