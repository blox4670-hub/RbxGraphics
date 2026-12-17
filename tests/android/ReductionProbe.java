package com.zertax.rbxgraphics;

import android.app.Instrumentation;
import android.content.SharedPreferences;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.*;

/** Self-contained test APK. Generates a silent WAV and reads only its own gain. */
public final class ReductionProbe extends Instrumentation {
    private ClipPlayer player;
    private volatile boolean failed;
    private float gain;
    private boolean playing;
    private long baseline;
    private StringBuilder trace=new StringBuilder();

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private Object field(String key)throws Exception{
        return field(player,key);
    }
    private Object field(Object object,String key)throws Exception{
        Field f=object.getClass().getDeclaredField(key);
        f.setAccessible(true);
        return f.get(object);
    }
    private void check(int wait,boolean expected,float min,float max){
        SystemClock.sleep(wait);
        runOnMainSync(()->{
            try{
                gain=(float)field("appliedVolume");
                playing=((MediaPlayer)field("media")).isPlaying();
            }catch(Exception e){failed=true;}
        });
        trace.append(" ").append(SystemClock.elapsedRealtime()-baseline).append("ms=").append(gain);
        if(failed || expected!=playing || gain<min || gain>max)throw new AssertionError(trace.toString());
    }
    // Inject detector inputs only in the isolated test process. No Roblox or ADB latency.
    private void measureReturn(String from,String signal)throws Exception{
        StartupDetector detector=new StartupDetector();
        detector.update("1 "+from,0);
        long begin=SystemClock.elapsedRealtime();
        while(detector.update("1 "+signal,SystemClock.elapsedRealtime()-begin)!=StartupDetector.Action.PLAY){
            if(SystemClock.elapsedRealtime()-begin>1500)throw new AssertionError("return timeout");
            SystemClock.sleep(detector.pollDelay());
        }
        long detected=SystemClock.elapsedRealtime();
        runOnMainSync(player::play);
        MediaPlayer media=(MediaPlayer)field("media");
        while(!media.isPlaying() || media.getCurrentPosition()<=0){
            if(SystemClock.elapsedRealtime()-detected>1500)throw new AssertionError("start timeout");
            SystemClock.sleep(10);
        }
        trace.append(" ").append(signal).append(" detection=").append(detected-begin)
            .append("ms positionAfterDetection=").append(SystemClock.elapsedRealtime()-detected).append("ms");
        runOnMainSync(()->player.silence(false,true));
    }
    private void verifyTransition(SharedPreferences prefs, AudioManager audio, AudioFocusRequest other){
        prefs.edit().putInt("transitionFrom",1).putInt("transitionTo",3)
            .putInt("transitionFadeIn",0).putInt("transitionFadeOut",5)
            .putInt("transitionVolume",30).putBoolean("loopSong",true).apply();
        ClipPlayer menu=player;
        runOnMainSync(menu::play);
        check(500,true,.399f,.401f);
        runOnMainSync(()->menu.handOff(()->{
            if(!menu.idle()){failed=true;return;}
            player=new ClipPlayer(getTargetContext(),prefs,()->{},()->failed=true,true);
            player.prepare();
            player.play();
        }));
        try{
            check(600,true,.13f,.27f);
            if(player!=menu)throw new AssertionError("overlapping handoff");
            check(2000,true,.299f,.301f);
            long deadline=SystemClock.elapsedRealtime()+1700;
            boolean[] faded={false};
            while(!faded[0] && SystemClock.elapsedRealtime()<deadline){
                runOnMainSync(()->{
                    try{
                        int position=((MediaPlayer)field("media")).getCurrentPosition();
                        float level=(float)field("appliedVolume");
                        faded[0]=position>=2650 && position<3000 && level>0 && level<.25f;
                    }catch(Exception e){failed=true;}
                });
                SystemClock.sleep(15);
            }
            if(!faded[0])throw new AssertionError("cue faded before its selected end or did not fade");
            check(1000,false,0,0);
            runOnMainSync(player::play);
            check(350,false,0,0);
            runOnMainSync(()->{
                player.release();
                prefs.edit().putString("transitionSong",prefs.getString("song",""))
                    .remove("song").apply();
                player=new ClipPlayer(getTargetContext(),prefs,()->{},()->failed=true,true);
                player.prepare();
                player.play();
            });
            check(450,true,.299f,.301f);
            if(audio.requestAudioFocus(other)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new AssertionError("transition focus test denied");
            try{SystemClock.sleep(250);}
            finally{audio.abandonAudioFocusRequest(other);}
            SystemClock.sleep(350);
            runOnMainSync(()->{
                try { if(!(boolean)field("released"))failed=true; }
                catch(Exception e){failed=true;}
            });
            if(failed)throw new AssertionError("transition must stop on focus loss");
        }finally{
            runOnMainSync(menu::release);
        }
        trace.append(" handoff, clip end, one-shot and focus cancellation OK");
    }

    private void verifyCrossfade(SharedPreferences prefs,AudioManager audio,AudioFocusRequest other) throws Exception{
        prefs.edit().putString("song",prefs.getString("transitionSong",""))
            .putInt("volume",100).putInt("transitionVolume",100)
            .putInt("transitionTo",5).putInt(TransitionPlayback.DURATION,20).apply();
        ClipPlayer[] menu={null};
        TransitionPlayback[] transition={null};
        PlaybackFocus[] focus={null};
        runOnMainSync(()->{
            focus[0]=new PlaybackFocus(getTargetContext());
            menu[0]=new ClipPlayer(getTargetContext(),prefs,()->{},()->failed=true,false,focus[0]);
            transition[0]=new TransitionPlayback(getTargetContext(),prefs,menu[0],focus[0],()->{});
            transition[0].prepare();
            menu[0].prepare();
            menu[0].play();
        });
        try{
            ClipPlayer cue=(ClipPlayer)field(transition[0],"cue");
            long deadline=SystemClock.elapsedRealtime()+2000;
            boolean[] prepared={false};
            while(!prepared[0] && SystemClock.elapsedRealtime()<deadline){
                runOnMainSync(()->prepared[0]=!cue.preparing() && menu[0].playing());
                SystemClock.sleep(20);
            }
            if(!prepared[0])throw new AssertionError("cue not prepared before entry");
            runOnMainSync(transition[0]::start);
            final float[] measured={0f,0f};
            final boolean[] overlap={false};
            deadline=SystemClock.elapsedRealtime()+1900;
            while(!overlap[0] && SystemClock.elapsedRealtime()<deadline){
                runOnMainSync(()->{
                    try{
                        measured[0]=(float)field(menu[0],"appliedVolume");
                        measured[1]=(float)field(cue,"appliedVolume");
                        if(measured[0]+measured[1]>1.00001f)failed=true;
                        int clients=((java.util.Set<?>)field(focus[0],"clients")).size();
                        overlap[0]=menu[0].playing() && cue.playing() && clients==2
                            && measured[0]>.18f && measured[0]<.8f && measured[1]>.18f && measured[1]<.8f;
                    }catch(Exception e){failed=true;}
                });
                SystemClock.sleep(25);
            }
            if(failed || !overlap[0])throw new AssertionError("no overlap at safe volume under shared focus");
            trace.append(" crossfade gains=").append(measured[0]).append(",").append(measured[1]);
            boolean[] cueOnly={false};
            deadline=SystemClock.elapsedRealtime()+2200;
            while(!cueOnly[0] && SystemClock.elapsedRealtime()<deadline){
                runOnMainSync(()->cueOnly[0]=!menu[0].playing() && cue.playing());
                SystemClock.sleep(20);
            }
            if(!cueOnly[0])throw new AssertionError("cue should continue alone");
            if(audio.requestAudioFocus(other)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new AssertionError("crossfade focus test denied");
            try{SystemClock.sleep(350);}
            finally{audio.abandonAudioFocusRequest(other);}
            runOnMainSync(()->{
                if(cue.playing() || menu[0].playing())failed=true;
            });
            if(failed)throw new AssertionError("playback continued after focus loss");
        }finally{
            runOnMainSync(()->{
                transition[0].close(false);
                menu[0].release();
            });
        }
        trace.append(" crossfade OK");
    }

    private void verifyExitFade(SharedPreferences prefs) throws Exception {
        prefs.edit().putInt("fadeOut",20).putInt("transitionFadeOut",20)
            .putInt("transitionTo",0).putInt("transitionFrom",0).apply();
        ClipPlayer[] menu={null};
        TransitionPlayback[] transition={null};
        runOnMainSync(()->{
            PlaybackFocus focus=new PlaybackFocus(getTargetContext());
            menu[0]=new ClipPlayer(getTargetContext(),prefs,()->{},()->failed=true,false,focus);
            transition[0]=new TransitionPlayback(getTargetContext(),prefs,menu[0],focus,()->{});
            transition[0].prepare();
            menu[0].prepare();
            menu[0].play();
        });
        try {
            SystemClock.sleep(650);
            runOnMainSync(transition[0]::start);
            ClipPlayer cue=(ClipPlayer)field(transition[0],"cue");
            long deadline=SystemClock.elapsedRealtime()+1900;
            float[] before={0,0};
            while(SystemClock.elapsedRealtime()<deadline){
                runOnMainSync(()->{
                    try{
                        before[0]=(float)field(menu[0],"appliedVolume");
                        before[1]=(float)field(cue,"appliedVolume");
                    }catch(Exception e){failed=true;}
                });
                if(before[0]>.2f && before[1]>.15f)break;
                SystemClock.sleep(25);
            }
            if(failed || before[0]<=.2f || before[1]<=.15f)throw new AssertionError("exit overlap unavailable");
            runOnMainSync(()->{
                transition[0].fadeForExit();
                menu[0].silence(true,false);
            });
            SystemClock.sleep(450);
            float[] middle={0,0};
            runOnMainSync(()->{
                try{
                    if(!menu[0].playing() || !cue.playing())failed=true;
                    middle[0]=(float)field(menu[0],"appliedVolume");
                    middle[1]=(float)field(cue,"appliedVolume");
                }catch(Exception e){failed=true;}
            });
            if(failed || middle[0]<=0 || middle[1]<=0 || middle[0]>=before[0] || middle[1]>=before[1])
                throw new AssertionError("exit fade did not preserve both tracks");
            SystemClock.sleep(1750);
            runOnMainSync(()->{if(menu[0].playing() || cue.playing())failed=true;});
            if(failed)throw new AssertionError("exit fade did not end");
            trace.append(" exit fade OK");
        } finally {
            runOnMainSync(()->{transition[0].close(false);menu[0].release();});
        }
    }

    @Override public void onStart(){
        Bundle result=new Bundle();
        File file=new File(getTargetContext().getCacheDir(),"silence.wav");
        try{
            ByteBuffer b=ByteBuffer.allocate(44+160000).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes()).putInt(160036).put("WAVEfmt ".getBytes()).putInt(16)
              .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000)
              .putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(160000);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(b.array());}
            SharedPreferences prefs=getTargetContext().getSharedPreferences("test",0);
            prefs.edit().putString("song",Uri.fromFile(file).toString()).putInt("volume",40)
                .putInt("fadeIn",0).putInt("fadeOut",20).putBoolean("autoReduce",true).putInt("reducedPercent",20).commit();
            baseline=SystemClock.elapsedRealtime();
            runOnMainSync(()->{
                player=new ClipPlayer(getTargetContext(),prefs,()->{},()->failed=true);
                player.prepare();
                player.play();
            });
            check(700,true,.399f,.401f);
            runOnMainSync(()->player.reduce(20));
            check(220,true,.09f,.39f);
            check(350,true,.079f,.081f);
            runOnMainSync(()->player.reduce(100));
            check(220,true,.09f,.39f);
            check(350,true,.399f,.401f);
            AudioManager audio=getTargetContext().getSystemService(AudioManager.class);
            AudioFocusRequest other=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setOnAudioFocusChangeListener(change->{}).build();
            if(audio.requestAudioFocus(other)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new AssertionError("competing request denied");
            try{check(450,false,0,0);}finally{audio.abandonAudioFocusRequest(other);}
            check(500,true,.399f,.401f);
            AudioFocusRequest duck=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setOnAudioFocusChangeListener(change->{}).build();
            if(audio.requestAudioFocus(duck)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new AssertionError("duck request denied");
            try{check(600,true,.079f,.081f);}finally{audio.abandonAudioFocusRequest(duck);}
            check(600,true,.399f,.401f);
            runOnMainSync(()->player.silence(true,true));
            check(450,true,.15f,.32f);
            // A second transition and a volume recovery must not restart or cancel the fade.
            runOnMainSync(()->{player.silence(true,true);player.reduce(100);});
            check(600,true,.04f,.15f);
            check(700,true,0,.04f);
            check(400,false,0,0);
            runOnMainSync(player::play);
            check(300,true,.399f,.401f);
            runOnMainSync(()->player.silence(false,true));
            check(100,false,0,0);
            measureReturn("GAME","MENU");
            measureReturn("LOADING","RETURN");
            verifyTransition(prefs,audio,other);
            verifyCrossfade(prefs,audio,other);
            verifyExitFade(prefs);
            prefs.edit().putString("song",Uri.fromFile(file).toString()).putInt("fromSec",0)
                .putInt("toSec",0).putInt("volume",40).putInt("fadeIn",0).apply();
            java.util.concurrent.atomic.AtomicBoolean permanentLoss=new java.util.concurrent.atomic.AtomicBoolean();
            runOnMainSync(()->{
                if(player!=null)player.release();
                player=new ClipPlayer(getTargetContext(),prefs,()->{},()->failed=true);
                player.prepareAt(4000);
                player.play();
            });
            check(650,true,.399f,.401f);
            runOnMainSync(()->{
                if(player.positionForResume()<4000)throw new AssertionError("saved clip position was ignored");
                player.release();
                player=new ClipPlayer(getTargetContext(),prefs,()->{},()->permanentLoss.set(true));
                player.prepare();
                player.play();
            });
            check(650,true,.399f,.401f);
            runOnMainSync(()->{
                if(player.positionForResume()>=4000)throw new AssertionError("restart reused a saved position");
            });
            AudioFocusRequest permanent=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setOnAudioFocusChangeListener(change->{}).build();
            if(audio.requestAudioFocus(permanent)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new AssertionError("permanent focus test denied");
            try{check(600,false,0,0);}finally{audio.abandonAudioFocusRequest(permanent);}
            check(300,false,0,0);
            if(!permanentLoss.get())throw new AssertionError("permanent focus loss was not reported");
            trace.append(" saved position, restart and permanent focus loss OK");
            result.putString("result","PASS"+trace);
        }catch(Throwable e){result.putString("result","FAIL "+e);}
        finally{
            runOnMainSync(()->{if(player!=null)player.release();});
            file.delete();
            getTargetContext().deleteSharedPreferences("test");
            finish(result.getString("result","").startsWith("PASS")?-1:1,result);
        }
    }
}
