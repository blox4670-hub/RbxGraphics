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
        Field f=ClipPlayer.class.getDeclaredField(key);
        f.setAccessible(true);
        return f.get(player);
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
