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
 private volatile boolean running;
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
  if(running){if(!visible&&!showOverlay()){stopSelf();return START_NOT_STICKY;}updateNotification();return START_NOT_STICKY;}
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Monitor de FPS",NotificationManager.IMPORTANCE_LOW));
  startForeground(100,notification("Esperando Roblox…"));
  if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
  wm=getSystemService(WindowManager.class);
  box=new TextView(this);
  box.setTextColor(0xff78e0b1);box.setTextSize(13);
  box.setPadding(d(10),d(6),d(10),d(6));
  box.setBackground(MainActivity.rounded(0xed10141e,d(8)));
  box.setText("FPS — · Batería —");
  box.setContentDescription("Contador de FPS flotante. Arrastra para moverlo.");
  params=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
  // Origin is the physical right edge: positive x moves the window left.
  params.gravity=Gravity.TOP|Gravity.RIGHT;
  SharedPreferences prefs=getSharedPreferences("overlay_position",MODE_PRIVATE);
  params.x=prefs.getInt("x",d(12));params.y=prefs.getInt("y",d(55));params.alpha=.78f;
  box.setOnTouchListener((v,event)->{
   switch(event.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     downX=event.getRawX(); downY=event.getRawY();startX=params.x;startY=params.y;return true;
    case MotionEvent.ACTION_MOVE:
     params.x=startX-Math.round(event.getRawX()-downX);
     params.y=startY+Math.round(event.getRawY()-downY);
     clampAndUpdate();return true;
    case MotionEvent.ACTION_UP:
    case MotionEvent.ACTION_CANCEL:
     getSharedPreferences("overlay_position",MODE_PRIVATE).edit().putInt("x",params.x).putInt("y",params.y).apply();
     return true;
    default:return true;
   }
  });
  if(!showOverlay()){stopSelf();return START_NOT_STICKY;}
  running=true;updateNotification();h.post(tick);return START_NOT_STICKY;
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
      .addAction(android.R.drawable.ic_menu_view,visible?"Ocultar":"Mostrar",action(TOGGLE,2))
      .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Detener",action(STOP,1)).build();
 }
 private void updateNotification(){
  getSystemService(NotificationManager.class).notify(100,notification(visible?"Arrastra el contador para moverlo.":"Contador oculto · monitoreo activo"));
 }
 private final Runnable tick=new Runnable(){public void run(){
  if(!running)return;
  Float temp=MainActivity.battery(MonitorService.this);
  if(temp!=null&&temp>=45){thermalNotice();stopSelf();return;}
  worker.execute(()->{
   String label;
   try{
    FrameMath.Sample s=FrameMath.parse(Bridge.require().readFrameData());
    if(!FrameMath.fresh(s,latest,System.nanoTime())){label="FPS — · sin cuadros nuevos";}
    else{
     latest=s.latest;min=Math.min(min,s.fps);max=Math.max(max,s.fps);sum+=s.fps;samples++;
     label=String.format(Locale.getDefault(),"%.1f FPS · %.1f ms\nMedia %.1f | mín %.1f | máx %.1f",s.fps,s.ms,sum/samples,min,max);
    }
   }catch(Exception e){label="FPS — · conexión no disponible";}
   String text=label+(temp==null?"\nBatería —":String.format(Locale.getDefault(),"\nBatería %.1f °C",temp));
   h.post(()->{
    if(!running)return;
    box.setText(text);
    if(visible)box.post(MonitorService.this::clampAndUpdate);
    h.postDelayed(tick,2000);
   });
  });
 }};
 private void thermalNotice(){
  android.widget.Toast.makeText(this,"Batería ≥45 °C. Monitor detenido: deja enfriar el teléfono.",android.widget.Toast.LENGTH_LONG).show();
  getSystemService(NotificationManager.class).notify(101,new Notification.Builder(this,CHANNEL)
   .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Pausa térmica de RbxGraphics")
   .setContentText("Monitor detenido. Cierra el juego y deja enfriar el teléfono.").setAutoCancel(true).build());
 }
 @Override public void onDestroy(){
  running=false;h.removeCallbacksAndMessages(null);worker.shutdownNow();hideOverlay();
  stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
 }
}
