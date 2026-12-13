package com.zertax.rbxgraphics;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import java.util.concurrent.*;

public final class MusicService extends Service {
    private final Handler main = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private ClipPlayer player;
    private static MusicService active;
    private boolean closing;
    private int session;
    private boolean manualDuck;
    private int sceneLevel=100;
    private Runnable pendingPoll;
    private boolean orientationChanged;

    private void syncVolume(){
        if(player!=null)player.reduce(manualDuck?prefs.getInt("reducedPercent",20):sceneLevel);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(closing || watcher==null)return;
        // Orientation only wakes the detector. It never authorizes playback.
        if(pendingPoll!=null){
            main.removeCallbacks(pendingPoll);
            pendingPoll.run();
        }else orientationChanged=true;
    }

    static void requestStop() {
        if (active!=null) active.finishSession();
    }

    private void finishSession() {
        if (closing) return;
        closing=true;
        if (watcher!=null) watcher.shutdownNow();
        main.removeCallbacks(expired);
        if (player==null) stopSelf(session);
        else player.finish(()->stopSelf(session));
    }
    private final Runnable expired = this::stopSelf;
    private ScheduledExecutorService watcher;

    public IBinder onBind(Intent intent) { return null; }

    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
    }

    public int onStartCommand(Intent intent, int flags, int id) {
        session=id;
        if (intent == null || "stop".equals(intent.getAction())) {
            finishSession();
            return START_NOT_STICKY;
        }
        if("duck".equals(intent.getAction())){
            if(player==null || closing){stopSelf();return START_NOT_STICKY;}
            manualDuck=!manualDuck;
            syncVolume();
            getSystemService(NotificationManager.class).notify(102,notification());
            return START_NOT_STICKY;
        }
        release();
        manualDuck=false;
        sceneLevel=100;
        closing=false;
        active=this;
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("music",Lang.t("Música de inicio"),NotificationManager.IMPORTANCE_LOW));
        startForeground(102,notification());
        if (Bridge.remote == null) {
            Toast.makeText(this,Lang.t("Conecta Shizuku para reproducir música de inicio."),Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        ClipPlayer current = player = new ClipPlayer(this,prefs,()->{},this::stopSelf);
        current.enableTiming();
        current.prepare();
        main.postDelayed(expired,6000);
        watcher = Executors.newSingleThreadScheduledExecutor();
        poll(current,new StartupDetector(),SystemClock.elapsedRealtime(),0,id);
        return START_NOT_STICKY;
    }

    private Notification notification(){
        PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,MusicService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent duck=PendingIntent.getService(this,1,new Intent(this,MusicService.class).setAction("duck"),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"music")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(Lang.t("RbxGraphics · Música de inicio"))
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_lock_silent_mode,
                manualDuck?Lang.t("Recuperar volumen"):Lang.t("Reducir volumen"),duck).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,Lang.t("Detener"),stop).build())
            .setOnlyAlertOnce(true).setOngoing(true).build();
    }

    private void poll(ClipPlayer current, StartupDetector detector, long start, int delay, int id) {
        if(delay>0){
            pendingPoll=()->{
                pendingPoll=null;
                if(player==current && !closing)poll(current,detector,start,0,id);
            };
            main.postDelayed(pendingPoll,delay);
            return;
        }
        watcher.schedule(()->{
            String sample;
            try {
                sample=Bridge.require().readPlaybackState();
            } catch (Exception unavailable) {
                sample="UNKNOWN";
            }
            boolean enabled=prefs.getBoolean("autoReduce",false);
            Boolean audible=null;
            if(detector.pollAudio(sample,enabled)){
                try{audible=Bridge.require().hasGameAudio(sample.split(" ")[0]);}
                catch(Exception ignored){audible=false;}
            }
            boolean wasPending=detector.pendingReturn();
            StartupDetector.Action action=detector.music(sample,SystemClock.elapsedRealtime()-start,enabled,audible);
            long observed=SystemClock.elapsedRealtime();
            if(!wasPending && detector.pendingReturn())android.util.Log.i("RbxMusicTiming","candidate "+observed);
            if(wasPending && !detector.pendingReturn() && action==StartupDetector.Action.PLAY)
                android.util.Log.i("RbxMusicTiming","menu "+observed);
            int next=detector.pollDelay();
            main.post(()->{
                if (player!=current || closing) return;
                main.removeCallbacks(expired);
                switch (action) {
                    case STOP:
                        finishSession();
                        return;
                    case PLAY:
                    case REDUCE:
                        sceneLevel=action==StartupDetector.Action.REDUCE ? prefs.getInt("reducedPercent",20) : 100;
                        syncVolume();
                        current.play();
                        break;
                    case FADE:
                    case PAUSE: current.silence(true,true); break;
                    case UNKNOWN: current.silence(true,false); break;
                    case WAIT: break;
                }
                main.postDelayed(expired,next+6000);
                int wait=orientationChanged?Math.min(next,170):next;
                orientationChanged=false;
                poll(current,detector,start,wait,id);
            });
        },delay,TimeUnit.MILLISECONDS);
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        if (watcher!=null) watcher.shutdownNow();
        if (player!=null) player.release();
        pendingPoll=null;
        orientationChanged=false;
        player=null;
        watcher=null;
    }

    public void onDestroy() {
        if (active==this) active=null;
        release();
        super.onDestroy();
    }
}
