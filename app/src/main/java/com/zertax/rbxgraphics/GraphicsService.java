package com.zertax.rbxgraphics;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import android.os.RemoteException;
import java.util.regex.*;

/** The Shizuku service exposes only fixed Roblox operations, not arbitrary shell execution. */
public final class GraphicsService extends IGraphicsService.Stub {
 private static final File CONFIG=new File("/data/local/tmp/ClientAppSettings.json");
 private static final String ROBLOX="com.roblox.client";
 @Override public synchronized String gameMode() throws RemoteException {
  try {
   String modes=run("/system/bin/cmd","game","list-modes",ROBLOX);
   Matcher match=Pattern.compile("current mode: (standard|custom|performance|battery),").matcher(modes);
   if(!match.find())throw new IOException("Game Mode unavailable");
   return match.group(1);
  }catch(Exception e){throw error(e);}
 }
 @Override public synchronized void selectMode(String expected,String mode) throws RemoteException {
  try {
   if(!mode.matches("standard|custom|performance|battery") || !gameMode().equals(expected))
    throw new IOException("Game Mode changed");
   run("/system/bin/cmd","game","mode",mode,ROBLOX);
   if(!gameMode().equals(mode))throw new IOException("Game Mode unavailable");
  }catch(Exception e){throw error(e);}
 }
 private String layer; private long lastFrame;
 public GraphicsService(){}
 @Override public void destroy(){synchronized(playbackLock){closeStream();}expiry.shutdownNow();System.exit(0);}
 private static RemoteException error(Exception e){return new RemoteException(e.toString());}
 private static String run(String... args) throws Exception {
  Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
  ByteArrayOutputStream b=new ByteArrayOutputStream();
  Thread reader=new Thread(()->{try(InputStream in=p.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(b.size()<1_000_000)b.write(buf,0,n);}}catch(IOException ignored){}});
  reader.start(); if(!p.waitFor(8,TimeUnit.SECONDS)){p.destroyForcibly();reader.join(500);throw new IOException("Comando agotó el tiempo");} reader.join(1000);
  String out=new String(b.toByteArray(),StandardCharsets.UTF_8); if(p.exitValue()!=0)throw new IOException(out.trim()); return out;
 }
 @Override public String readConfig() throws RemoteException {try{if(!CONFIG.exists())return null; if(CONFIG.length()>65536)throw new IOException("Configuración demasiado grande");try(InputStream in=new FileInputStream(CONFIG)){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}catch(Exception e){throw error(e);}}
 private String write(String json) throws Exception {
  // The current file is backed up by the app before replacement.
  if(json==null){if(CONFIG.exists()&&!CONFIG.delete())throw new IOException("No se pudo restaurar el estado sin archivo");}
  else {if(json.length()>65536)throw new IOException("Archivo demasiado grande"); try(FileOutputStream f=new FileOutputStream(CONFIG)){f.write(json.getBytes(StandardCharsets.UTF_8));} if(!json.equals(readConfig()))throw new IOException("No se pudo verificar el archivo");}
  run("/system/bin/am","force-stop","com.roblox.client"); layer=null; return json==null?"Restaurado: sin archivo":"Archivo guardado y verificado. Roblox cerrado.";
 }
 @Override public synchronized String applyConfig(String api,int min,int max,boolean gray,int msaa,int texture,int targetFps,int lod) throws RemoteException {try{
  if(!api.equals("auto")&&!api.equals("vulkan")&&!api.equals("opengl"))throw new IllegalArgumentException("API inválida");
  if((!(min==-1&&max==-1)&&(min<0||max<min||max>1000))||!(msaa==0||msaa==1||msaa==2||msaa==4||msaa==8)||texture< -1||texture>3)throw new IllegalArgumentException("Valores inválidos");
  if(targetFps!=0)throw new IllegalArgumentException("Objetivo FPS inválido");
  if(lod<0||lod>2)throw new IllegalArgumentException("LOD inválido");
  JSONObject j=new JSONObject(); if(!api.equals("auto")){j.put("FFlagDebugGraphicsPreferVulkan",api.equals("vulkan")?"True":"False");j.put("FFlagDebugGraphicsPreferOpenGL",api.equals("opengl")?"True":"False");}
  if(max!=-1){j.put("FIntFRMMinGrassDistance",String.valueOf(min));j.put("FIntFRMMaxGrassDistance",String.valueOf(max));}
  if(gray)j.put("FFlagDebugSkyGray","True");if(msaa>0)j.put("FIntDebugForceMSAASamples",String.valueOf(msaa));if(texture>=0){j.put("DFFlagTextureQualityOverrideEnabled","True");j.put("DFIntTextureQualityOverride",String.valueOf(texture));}
  if(lod!=0){
   int[] distances=lod==1?new int[]{125,250,375,500}:new int[]{50,100,150,200};
   String prefix="DFIntCSGLevelOfDetailSwitchingDistance";
   String[] suffixes={"","L12","L23","L34"};
   for(int i=0;i<suffixes.length;i++)j.put(prefix+suffixes[i],distances[i]);
  }
  return write(j.toString());
 }catch(Exception e){throw error(e);}}
 @Override public synchronized String restoreConfig(String original) throws RemoteException {try{return write(original);}catch(Exception e){throw error(e);}}
 private String findLayer(String list){
  Pattern pat=Pattern.compile("SurfaceView\\[com\\.roblox\\.client/[^\\]]+\\]\\(BLAST\\)(?:#[0-9]+)?");
  Matcher m=pat.matcher(list);String best=null;long bestId=-1;
  while(m.find()){String s=m.group();int h=s.lastIndexOf('#');long id=h>=0?Long.parseLong(s.substring(h+1)):0;if(id>=bestId){best=s;bestId=id;}}return best;
 }
 @Override public synchronized String readFrameData() throws RemoteException {try{
  if(layer!=null){String data=run("/system/bin/dumpsys","SurfaceFlinger","--latency",layer);FrameMath.Sample sample=FrameMath.parse(data);if(sample!=null&&sample.latest!=lastFrame){lastFrame=sample.latest;return data;}}
  layer=findLayer(run("/system/bin/dumpsys","SurfaceFlinger","--list"));if(layer==null)return "";
  String data=run("/system/bin/dumpsys","SurfaceFlinger","--latency",layer);FrameMath.Sample sample=FrameMath.parse(data);if(sample!=null)lastFrame=sample.latest;return data;
 }catch(Exception e){layer=null;throw error(e);}}
 @Override public String readRenderer() throws RemoteException{try{
  String pid=run("/system/bin/pidof","-s","com.roblox.client").trim();if(!pid.matches("[0-9]+"))return "Roblox no está abierto";
  String logs=run("/system/bin/logcat","-d","--pid="+pid,"-s","Roblox");String result="API aún no identificada";
  for(String line:logs.split("\\R")){if(line.contains("Vulkan Device:")&&!line.contains("Vendor")&&!line.contains("Driver")&&!line.contains("API"))result="Vulkan · "+line.substring(line.indexOf("Vulkan Device:")+14).trim();if(line.contains("GL Version:"))result=line.substring(line.indexOf("GL Version:")+12).trim();}return result;
 }catch(Exception e){return "Sin datos de renderizado";}}
 @Override public boolean hasGameAudio(String pid){
  if(pid==null || !pid.matches("[1-9][0-9]{0,8}"))return false;
  try{
   if(!pid.equals(run("/system/bin/pidof","-s",ROBLOX).trim()))return false;
   // Fixed filter on the shell side. No historical events or app-supplied arguments.
   String players=run("/system/bin/sh","-c",
     "/system/bin/dumpsys -t 1 audio | /system/bin/grep -E '^[[:space:]]*AudioPlaybackConfiguration[[:space:]]+piid:'");
   return GameAudio.active(players,pid);
  }catch(Exception unavailable){return false;}
 }
 private String[] logArgs(String mode,String since){
  java.util.List<String> args=new java.util.ArrayList<>();
  args.add("/system/bin/logcat");args.add(mode);
  if(since!=null)args.add(since);
  java.util.Collections.addAll(args,"-b","main","-b","events","-v","threadtime",
      "-e","ActivityNativeMain|GameJoinUtil|Successfully joined game|Connection accepted from|Joining game |startGameWithJoinScript|leaveUGCGame|returnToAppShell|Teleporting to|TeleportStarted|startTeleport",
      "-s","Roblox:V","wm_set_requested_orientation:I","wm_on_create_called:I");
  return args.toArray(new String[0]);
 }
 private Process stream;
 private String streamPid;
 private StartupDetector.Events liveEvents;
 private long lastUse;
 private final java.util.concurrent.ScheduledExecutorService expiry=
     java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
 private void expireStream(Process process){
  expiry.schedule(()->{
   synchronized(playbackLock){
    if(process!=stream)return;
    if(System.nanoTime()-lastUse>=4_000_000_000L)closeStream();
    else expireStream(process);
   }
  },4,TimeUnit.SECONDS);
 }
 private void closeStream(){
  if(stream!=null)stream.destroyForcibly();
  stream=null;streamPid=null;liveEvents=null;
 }
 private String playback;
 private long sampledAt;
 private final Object playbackLock=new Object();
 @Override public String readPlaybackState() throws RemoteException {
  synchronized(playbackLock){
   if(playback!=null && System.nanoTime()-sampledAt<150_000_000L)return playback;
   playback=queryPlayback();
   sampledAt=System.nanoTime();
   return playback;
  }
 }
 private String queryPlayback() throws RemoteException {
  try {
   String activities=run("/system/bin/dumpsys","activity","activities");
   String pid=StartupDetector.foreground(activities);
   if(!pid.matches("[0-9]+")){closeStream();return pid;}
   lastUse=System.nanoTime();
   if(stream==null || !stream.isAlive() || !pid.equals(streamPid)){
    closeStream();
    // Replay events since the start of the initial snapshot so no exit is
    // missed while the process starts. Repeated state markers are idempotent.
    String since=new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date());
    StartupDetector.Events events=new StartupDetector.Events(pid);
    String initial=run(logArgs("-d",null));
    for(String line:initial.split("\n"))events.accept(line);
    try{
     Process process=new ProcessBuilder(logArgs("-T",since)).start();
     stream=process;
     streamPid=pid;
     liveEvents=events;
     Thread reader=new Thread(()->{
      try(BufferedReader in=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8))){
       String line;
       while((line=in.readLine())!=null)events.accept(line);
      }catch(IOException ignored){}finally{process.destroyForcibly();}
     },"RobloxEvents");
     reader.setDaemon(true);
     reader.start();
     expireStream(process);
    }catch(IOException unavailable){return pid+" "+events.state();}
   }
   return pid+" "+liveEvents.state();
  }catch(Exception e){throw error(e);}
 }
 @Override public String readGraphicsLog(){return DiagnosticLog.read();}
}
