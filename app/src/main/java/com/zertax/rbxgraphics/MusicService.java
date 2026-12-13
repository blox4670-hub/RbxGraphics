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
        release();
        closing=false;
        active=this;
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("music","Música de inicio",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this,0,
            new Intent(this,MusicService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        startForeground(102,new Notification.Builder(this,"music")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("RbxGraphics · Música de inicio")
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Detener",stop).build())
            .setOngoing(true).build());
        if (Bridge.remote == null) {
            Toast.makeText(this,"Conecta Shizuku para reproducir música de inicio.",Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        ClipPlayer current = player = new ClipPlayer(this,prefs,()->{},()->stopSelf(id));
        current.prepare();
        main.postDelayed(expired,6000);
        watcher = Executors.newSingleThreadScheduledExecutor();
        poll(current,new StartupDetector(),SystemClock.elapsedRealtime(),0,id);
        return START_NOT_STICKY;
    }

    private void poll(ClipPlayer current, StartupDetector detector, long start, int delay, int id) {
        watcher.schedule(()->{
            String sample;
            try {
                sample=Bridge.require().readPlaybackState();
            } catch (Exception unavailable) {
                sample="UNKNOWN";
            }
            StartupDetector.Action action=detector.update(sample,SystemClock.elapsedRealtime()-start);
            int next=detector.pollDelay();
            main.post(()->{
                if (player!=current || closing) return;
                main.removeCallbacks(expired);
                switch (action) {
                    case STOP:
                        finishSession();
                        return;
                    case PLAY: current.play(); break;
                    case FADE:
                    case PAUSE: current.silence(true,true); break;
                    case UNKNOWN: current.silence(false,false); break;
                    case WAIT: break;
                }
                main.postDelayed(expired,next+6000);
                poll(current,detector,start,next,id);
            });
        },delay,TimeUnit.MILLISECONDS);
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        if (watcher!=null) watcher.shutdownNow();
        if (player!=null) player.release();
        player=null;
        watcher=null;
    }

    public void onDestroy() {
        if (active==this) active=null;
        release();
        super.onDestroy();
    }
}
