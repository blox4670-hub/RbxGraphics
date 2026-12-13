package com.zertax.rbxgraphics;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;
import java.util.Locale;
import java.util.concurrent.*;

public final class MonitorService extends Service {
 private final Handler h=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private WindowManager wm;
 private WindowManager.LayoutParams params;
 private TextView box;
 private boolean visible;
 static volatile boolean active;
 private volatile boolean running;
 private boolean initialized;
 private volatile int generation;
 private long latest=0;
 private double min=Double.MAX_VALUE,max=0,sum=0;
 private int samples;
 private static final String CHANNEL="rbx_monitor";
 private static final String STOP="stop",TOGGLE="toggle_overlay";
 private float downX,downY;
 private int startX,startY;
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){
  String action=i==null?null:i.getAction();
  if(STOP.equals(action)){stopSelf();return START_NOT_STICKY;}
  if(TOGGLE.equals(action)){
   if(running){if(visible)hideOverlay();else if(!showOverlay()){stopSelf();return START_NOT_STICKY;}updateNotification();}
   else stopSelf();
   return START_NOT_STICKY;
  }
  int seconds=i==null?0:i.getIntExtra("seconds",0);
  if(running && (seconds!=0 || bench!=null)){
   android.widget.Toast.makeText(this,Lang.t("Detén el monitor primero"),android.widget.Toast.LENGTH_LONG).show();
   return START_NOT_STICKY;
  }
  if(seconds!=0){bench=new Benchmark(seconds);bench.standard=i.getBooleanExtra("standard",false);started=SystemClock.elapsedRealtime();}
  if(running){if(!visible&&!showOverlay()){stopSelf();return START_NOT_STICKY;}updateNotification();return START_NOT_STICKY;}
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CHANNEL,Lang.t("Monitor de FPS"),NotificationManager.IMPORTANCE_LOW));
  startForeground(100,notification(Lang.t("Esperando Roblox…")));
  if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
  wm=getSystemService(WindowManager.class);
  box=new TextView(this);
  box.setTextColor(0xff78e0b1);box.setTextSize(13);
  box.setPadding(d(10),d(6),d(10),d(6));
  box.setBackground(MainActivity.rounded(0xed10141e,d(8)));
  box.setText(Lang.t("FPS — · Batería —"));
  box.setContentDescription(Lang.t("Contador de FPS flotante. Arrastra para moverlo."));
  params=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
  // Origin is the physical right edge: positive x moves the window left.
  params.gravity=Gravity.TOP|Gravity.RIGHT;
  SharedPreferences prefs=getSharedPreferences("overlay_position",MODE_PRIVATE);
  params.x=prefs.getInt("x",d(12));params.y=prefs.getInt("y",d(55));params.alpha=.78f;
  if(bench!=null)box.setOnClickListener(v->{
   generation++;
   String pending=confirmState;
   if(measuring && pending!=null){
    confirmed=pending;
    confirmState=null;
   }else{
    confirmed=null;
    measuring=!measuring;
   }
   box.setText(Lang.t(measuring?"En espera":"Toca para iniciar"));
  });
  box.setOnTouchListener((v,event)->{
   switch(event.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     downX=event.getRawX(); downY=event.getRawY();startX=params.x;startY=params.y;return true;
    case MotionEvent.ACTION_MOVE:
     params.x=startX-Math.round(event.getRawX()-downX);
     params.y=startY+Math.round(event.getRawY()-downY);
     clampAndUpdate();return true;
    case MotionEvent.ACTION_UP:
     if(bench!=null && Math.hypot(event.getRawX()-downX,event.getRawY()-downY)
          <ViewConfiguration.get(this).getScaledTouchSlop()){
      v.performClick();
      return true;
     }
     // Fall through to persist the new position.
    case MotionEvent.ACTION_CANCEL:
     getSharedPreferences("overlay_position",MODE_PRIVATE).edit().putInt("x",params.x).putInt("y",params.y).apply();
     return true;
    default:return true;
   }
  });
  if(!showOverlay()){stopSelf();return START_NOT_STICKY;}
  active=true;running=true;updateNotification();h.post(tick);return START_NOT_STICKY;
 }
 private int d(int n){return MainActivity.dp(this,n);}
 private boolean showOverlay(){
  if(visible)return true;
  if(!Settings.canDrawOverlays(this)||wm==null||box==null)return false;
  try{wm.addView(box,params);visible=true;box.post(this::clampAndUpdate);return true;}
  catch(RuntimeException e){return false;}
 }
 private void hideOverlay(){
  if(!visible)return;
  visible=false;
  try{wm.removeViewImmediate(box);}catch(RuntimeException ignored){}
 }
 @SuppressWarnings("deprecation")
 private void clampAndUpdate(){
  if(!visible||box==null||params==null)return;
  Point screen=new Point();wm.getDefaultDisplay().getSize(screen);
  params.x=Math.max(0,Math.min(params.x,Math.max(0,screen.x-box.getWidth())));
  params.y=Math.max(0,Math.min(params.y,Math.max(0,screen.y-box.getHeight())));
  try{wm.updateViewLayout(box,params);}catch(RuntimeException ignored){}
 }
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);h.post(this::clampAndUpdate);}
 private PendingIntent action(String action,int request){
  return PendingIntent.getService(this,request,new Intent(this,MonitorService.class).setAction(action),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 private Notification notification(String detail){
  return new Notification.Builder(this,CHANNEL).setContentTitle("RbxGraphics · monitor")
      .setContentText(detail).setSmallIcon(android.R.drawable.ic_menu_info_details).setOngoing(true)
      .addAction(android.R.drawable.ic_menu_view,visible?Lang.t("Ocultar"):Lang.t("Mostrar"),action(TOGGLE,2))
      .addAction(android.R.drawable.ic_menu_close_clear_cancel,Lang.t("Detener"),action(STOP,1)).build();
 }
 private void updateNotification(){
  getSystemService(NotificationManager.class).notify(100,notification(visible?Lang.t("Arrastra el contador para moverlo."):Lang.t("Contador oculto · monitoreo activo")));
 }
 private volatile boolean measuring;
 private volatile String confirmState, confirmed;
 private Benchmark bench;
 private long started;
 private long nextCapture;
 private volatile boolean capturing;
 private final ExecutorService capture=Executors.newSingleThreadExecutor();
 private void captureGraphics(){
  long now=SystemClock.elapsedRealtime();
  if(now<nextCapture || capturing)return;
  capturing=true;
  nextCapture=now+5000;
  capture.execute(()->{try{Bridge.graphicsLog();}catch(Exception ignored){}finally{capturing=false;}});
 }
 private String measure(Float temp) throws Exception {
  IGraphicsService remote=Bridge.require();
  if(SystemClock.elapsedRealtime()-started>360000){
   finishRun("Tiempo agotado");
   return "";
  }
  if(!initialized){
   if(bench.standard){
    try{GameMode.standard(this);}
    catch(Exception e){finishRun("Game Mode no disponible");return "";}
   }
   initialized=true;
  }
  int epoch=generation;
  if(!measuring){
   bench.sample("AWAY","",System.nanoTime(),null,-1);
   return "Benchmark · "+bench.seconds()+" s\n"+Lang.t("Toca para iniciar");
  }
  String state=remote.readPlaybackState();
  boolean open=state.matches("[0-9]+ OPEN");
  if(!open)confirmed=null;
  boolean manual=open && state.equals(confirmed);
  confirmState=open && !manual?state:null;
  if(!manual && !state.matches("[0-9]+ GAME")){
   bench.sample("AWAY","",System.nanoTime(),null,-1);
   return "Benchmark · "+bench.seconds()+" s\n"+Lang.t(open?"¿En partida? Toca para confirmar":"Esperando partida confirmada");
  }
  if(manual)state=state.replace(" OPEN"," MANUAL");
  String data=remote.readFrameData();
  ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
  getSystemService(ActivityManager.class).getMemoryInfo(info);
  boolean active=bench.sample(measuring && epoch==generation?state:"AWAY",data,System.nanoTime(),temp,info.availMem/1048576);
  if(bench.done()){
   if(running) Results.save(this,bench);
   finishRun("Prueba guardada");
  }
  return "Benchmark · "+bench.seconds()+" s · "+(active && !bench.graph.isEmpty()?
    String.format(Locale.ROOT,"%.1f FPS",bench.graph.get(bench.graph.size()-1))
    :Lang.t("En espera"))+"\nRAM "+info.availMem/1048576+" MiB";
 }
 private void finishRun(String text){
  h.post(()->{
   if(!running)return;
   android.widget.Toast.makeText(this,Lang.t(text),android.widget.Toast.LENGTH_LONG).show();
   running=false;
   stopSelf();
  });
 }
 private final Runnable tick=new Runnable(){public void run(){
  if(!running)return;
  Float temp=MainActivity.battery(MonitorService.this);
  if(temp!=null&&temp>=45){thermalNotice();stopSelf();return;}
  captureGraphics();
  worker.execute(()->{
   String label;
   try{
    if(bench!=null)label=measure(temp);else {
    FrameMath.Sample s=FrameMath.parse(Bridge.require().readFrameData());
    if(!FrameMath.fresh(s,latest,System.nanoTime())){label=Lang.t("FPS — · sin cuadros nuevos");}
    else{
     latest=s.latest;min=Math.min(min,s.fps);max=Math.max(max,s.fps);sum+=s.fps;samples++;
     label=String.format(Locale.getDefault(),Lang.t("%.1f FPS · %.1f ms\nMedia %.1f | mín %.1f | máx %.1f"),s.fps,s.ms,sum/samples,min,max);
    }
    }
   }catch(Exception e){if(bench!=null){finishRun("Prueba interrumpida");return;}label=Lang.t("FPS — · conexión no disponible");}
   String text=label+(temp==null?Lang.t("\nBatería —"):String.format(Locale.getDefault(),Lang.t("\nBatería %.1f °C"),temp));
   h.post(()->{
    if(!running)return;
    box.setText(text);
    if(visible)box.post(MonitorService.this::clampAndUpdate);
    h.postDelayed(tick,bench==null?2000:300);
   });
  });
 }};
 private void thermalNotice(){
  android.widget.Toast.makeText(this,Lang.t("Batería ≥45 °C. Monitor detenido: deja enfriar el teléfono."),android.widget.Toast.LENGTH_LONG).show();
  getSystemService(NotificationManager.class).notify(101,new Notification.Builder(this,CHANNEL)
   .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle(Lang.t("Pausa térmica de RbxGraphics"))
   .setContentText(Lang.t("Monitor detenido. Cierra el juego y deja enfriar el teléfono.")).setAutoCancel(true).build());
 }
 @Override public void onDestroy(){
  running=false;h.removeCallbacksAndMessages(null);capture.shutdownNow();hideOverlay();
  // Serialize restoration behind any in-flight mode change, including cancellation.
  if(bench!=null && bench.standard){
   worker.execute(()->{
    try{GameMode.restore(getApplicationContext());}
    catch(Exception e){h.post(()->android.widget.Toast.makeText(getApplicationContext(),
       Lang.t("Restaura el modo anterior"),android.widget.Toast.LENGTH_LONG).show());}
    finally{active=false;}
   });
   worker.shutdown();
  }else{active=false;worker.shutdownNow();}
  stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
 }
}
