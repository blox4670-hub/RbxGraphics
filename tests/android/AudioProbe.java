package com.zertax.rbxgraphics;

import android.app.Instrumentation;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.media.AudioManager;
import android.media.AudioFocusRequest;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.*;

/** Debug instrumentation only. Uses isolated preferences and a temporary silent WAV. */
public class AudioProbe extends Instrumentation {
    private ClipPlayer player;
    private volatile boolean failed, completed;
    private int position;
    private float gain;
    private boolean playing;

    private boolean measure, audible;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        measure="true".equals(b.getString("measure"));
        audible=measure && "true".equals(b.getString("audible"));
        start();
    }

    private int session;
    private float level;
    private void measureFade(Bundle result) throws Exception {
        long origin=SystemClock.elapsedRealtime();
        StringBuilder trace=new StringBuilder();
        for (int i=0;i<=24;i++) {
            long wait=origin+500*i-SystemClock.elapsedRealtime();
            if (wait>0) SystemClock.sleep(wait);
            if (i==13) runOnMainSync(()->player.finish(()->completed=true));
            if (i==15) runOnMainSync(()->player.silence(true,true));
            runOnMainSync(()->{
                try {
                    MediaPlayer media=(MediaPlayer)field("media");
                    session=media.getAudioSessionId();
                    playing=media.isPlaying();
                    level=(float)field("appliedVolume");
                    position=media.getCurrentPosition();
                } catch(Exception e) { failed=true; }
            });
            trace.append("\n").append(SystemClock.elapsedRealtime()-origin).append(" ms pos=")
                 .append(position).append(" volume=").append(level).append(" playing=").append(playing);
            if (i>0 && i<23 && (!playing || completed)) throw new AssertionError("early pause"+trace);
            if (i>0 && i<23 && i%2==1) {
                try (BufferedReader reader=new BufferedReader(new InputStreamReader(
                    new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                        getUiAutomation().executeShellCommand("dumpsys media.audio_flinger"))))) {
                    String row;
                    while ((row=reader.readLine())!=null) {
                        String[] parts=row.trim().split("\\s+");
                        if (parts.length>18 && row.contains(" "+session+" ") && row.contains("yes"))
                            trace.append(" mixer=").append(row.trim());
                    }
                }
            }
        }
        result.putString("trace",trace.toString());
        if (failed || playing || level!=0 || !completed) throw new AssertionError("fade incomplete");
        result.putString("result","PASS 5s in/out");
    }

    private Object field(String name) throws Exception {
        Field f=ClipPlayer.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(player);
    }

    private void sample(int ms, boolean expected, int low, int high) {
        SystemClock.sleep(ms);
        runOnMainSync(()->{
            try {
                MediaPlayer m=(MediaPlayer)field("media");
                position=m.getCurrentPosition();
                playing=m.isPlaying();
                gain=(float)field("lastGain");
            } catch(Exception e){ failed=true; }
        });
        if (failed || expected!=playing || position<low || position>high)
            throw new AssertionError("position="+position+" playing="+playing+" expected="+low+".."+high);
    }

    private void verifyAndroid(Bundle result) throws Exception {
        android.content.Context app=getTargetContext();
        android.graphics.drawable.Drawable icon=app.getPackageManager().getApplicationIcon(app.getPackageName());
        if (!(icon instanceof android.graphics.drawable.AdaptiveIconDrawable))
            throw new AssertionError("Missing adaptive launcher");
        android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(288,288,android.graphics.Bitmap.Config.ARGB_8888);
        icon.setBounds(0,0,288,288);
        icon.draw(new android.graphics.Canvas(bmp));
        int green=0, navy=0;
        for (int y=52;y<99;y++) for (int x=52;x<99;x++) {
            int color=bmp.getPixel(x,y);
            if (android.graphics.Color.alpha(color)<240) throw new AssertionError("Alpha badge clipped");
            if (android.graphics.Color.green(color)>120) green++;
            else navy++;
        }
        if (green<300 || navy<300) throw new AssertionError("Missing Alpha contrast");
        String report=new GraphicsReport(app.getAssets().open("graphics.rules")).diagnostic(
            "Vulkan Device: Test GPU\nVulkan: swapchain images 3 size 1080x2400\n"+
            "SceneManager: resizing main targets to 965x2146\nqualityLevel=17");
        if (!report.contains("79.9 %") || !report.contains("1–21) · 17")) throw new AssertionError("diagnostic");
        FrameMath.Sample frames=FrameMath.parse("1 1000000000 3\n1 1016666667 3\n1 1033333333 3");
        if (frames==null || Math.abs(frames.fps-60)>.01) throw new AssertionError("fps");
        result.putString("android","PASS adaptive icon, Alpha badge, graphics.rules, FPS calculation");
    }

    @Override public void onStart() {
        Bundle result=new Bundle();
        String key="audio-probe-"+System.nanoTime();
        SharedPreferences p=getTargetContext().getSharedPreferences(key,0);
        File file=new File(getTargetContext().getCacheDir(),key+".wav");
        try {
            verifyAndroid(result);
            int size=16000*(measure?18:6);
            ByteBuffer b=ByteBuffer.allocate(44+size).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes()).putInt(size+36).put("WAVEfmt ".getBytes()).putInt(16)
                .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000)
                .putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(size);
            if (audible) for (int i=0;i<size/2;i++)
                b.putShort((short)(5500*Math.sin(2*Math.PI*330*i/8000)+2500*Math.sin(2*Math.PI*495*i/8000)));
            try (FileOutputStream out=new FileOutputStream(file)) {out.write(b.array());}
            p.edit().putString("song",Uri.fromFile(file).toString()).putInt("fromSec",1)
                .putInt("toSec",4).putInt("volume",0).putBoolean("loopSong",true).commit();
            if (measure) p.edit().putInt("volume",40).putInt("toSec",0).putInt("fadeIn",50)
                .putInt("fadeOut",50).putBoolean("loopSong",false).commit();
            runOnMainSync(()->{
                player=new ClipPlayer(getTargetContext(),p,()->completed=true,()->failed=true);
                player.prepare();
                player.play();
            });
            if (measure) { measureFade(result); return; }
            sample(600,true,1000,1850);
            if (gain<=0 || gain>=1) throw new AssertionError("fade in "+gain);
            AudioManager manager=getTargetContext().getSystemService(AudioManager.class);
            AudioFocusRequest competing=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setOnAudioFocusChangeListener(change->{}).build();
            if (manager.requestAudioFocus(competing)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new AssertionError("competing focus denied");
            try {
                sample(400,false,1000,2000);
            } finally { manager.abandonAudioFocusRequest(competing); }
            sample(450,true,1150,2300);
            runOnMainSync(()->player.silence(true,true));
            sample(500,true,1600,3000);
            if (gain<=0 || gain>=0.6f) throw new AssertionError("fade out "+gain);
            sample(700,false,2000,3600);
            runOnMainSync(player::play);
            sample(450,true,1100,1800);
            runOnMainSync(()->player.silence(false,true));
            sample(100,false,1100,1900);
            int saved=position;
            p.edit().putBoolean("restartSong",false).apply();
            runOnMainSync(player::play);
            sample(500,true,saved+200,saved+850);
            sample(2550,true,1100,2300);
            p.edit().putBoolean("loopSong",false).apply();
            sample(3300,false,3900,4300);
            if (!completed) throw new AssertionError("missing completion");
            result.putString("result","PASS focus loss/gain, trim, fades, pause, restart, resume, loop, end");
        } catch(Throwable e) {
            result.putString("result","FAIL "+e);
        } finally {
            runOnMainSync(()->{if(player!=null)player.release();});
            file.delete();
            getTargetContext().deleteSharedPreferences(key);
            finish(result.getString("result","").startsWith("PASS") ? -1 : 1,result);
        }
    }
}
