package com.zertax.rbxgraphics;
import android.content.*;
import android.os.*;
import android.content.pm.PackageManager;
import rikka.shizuku.Shizuku;
final class Bridge {
 static volatile IGraphicsService remote;
 static boolean binding;
 static final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName("com.zertax.rbxgraphics",GraphicsService.class.getName())).processNameSuffix("graphics").daemon(false).version(14);
 static final ServiceConnection connection=new ServiceConnection(){public void onServiceConnected(ComponentName n,IBinder b){remote=IGraphicsService.Stub.asInterface(b);binding=false;}public void onServiceDisconnected(ComponentName n){remote=null;binding=false;}};
 static void connect(){if(!Shizuku.pingBinder())return;if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)return;if(Shizuku.getUid()!=2000)throw new IllegalStateException(Lang.t("Inicia Shizuku mediante ADB, no root"));if(remote!=null&&!remote.asBinder().isBinderAlive())dead();if(remote==null&&!binding){binding=true;try{Shizuku.bindUserService(args,connection);}catch(RuntimeException e){binding=false;throw e;}}}
 static void dead(){remote=null;binding=false;}
 static String graphicsLog() {
  if (!Shizuku.pingBinder()) throw new IllegalStateException(Lang.t("Shizuku no está iniciado o se desconectó."));
  if (Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)
   throw new SecurityException(Lang.t("Autoriza RbxGraphics en Shizuku."));
  if (Shizuku.getUid()!=2000) throw new IllegalStateException(Lang.t("Inicia Shizuku mediante ADB, sin root."));
  IGraphicsService service=remote;
  if (service==null || !service.asBinder().isBinderAlive())
   throw new IllegalStateException(Lang.t("Servicio desconectado. Pulsa Conectar / autorizar Shizuku."));
  try { return service.readGraphicsLog(); }
  catch (RemoteException e) {
   throw new IllegalStateException(Lang.t("Error de comunicación con Shizuku. Vuelve a conectar el servicio. ")+e);
  }
 }
 static IGraphicsService require(){IGraphicsService r=remote;if(r==null)throw new IllegalStateException(Lang.t("Conecta Shizuku primero"));return r;}
}
