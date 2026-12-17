package com.zertax.rbxgraphics;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
 static final int BG=0xff10141e,CARD=0xff1a2231,INK=0xffecf2fa,MUTED=0xffa3afc2,MINT=0xff78e0b1;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler h=new Handler(Looper.getMainLooper());
 private TextView status,temperature,homeStatus,homeTemperature,grassLabel,orientationLabel; private Spinner api,msaa,texture,lod; private SeekBar grass; private Switch grassOverride,gray;
 private boolean busy; private android.content.SharedPreferences prefs;
 private Dashboard dashboard;
 private static final String ORIENTATION = "appOrientation";
 private enum Orientation {
  VERTICAL("Vertical",ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
  HORIZONTAL("Horizontal",ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
  AUTOMATIC("Automático",ActivityInfo.SCREEN_ORIENTATION_USER);

  final String label;
  final int request;
  Orientation(String label,int request){this.label=label;this.request=request;}
 }
 private final Shizuku.OnRequestPermissionResultListener permission=(request,grant)->{
  Bridge.permissionResult(request,grant);
  updateStatus();
 };
 private final Shizuku.OnBinderReceivedListener binder=()->{Bridge.binderReady();updateStatus();};
 private final Shizuku.OnBinderDeadListener dead=()->{Bridge.binderLost();updateStatus();};
 private final Runnable ticker=new Runnable(){public void run(){Bridge.refresh();updateStatus();h.postDelayed(this,1500);}};
 static int dp(Context c,float x){return (int)(x*c.getResources().getDisplayMetrics().density+.5f);}
 int d(float x){return dp(this,x);}
 static GradientDrawable rounded(int c,int radius){GradientDrawable b=new GradientDrawable();b.setColor(c);b.setCornerRadius(radius);return b;}
 static Float battery(Context c){Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));if(i==null||!i.hasExtra(BatteryManager.EXTRA_TEMPERATURE))return null;int v=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1000);return v<=-1000?null:v/10f;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  prefs=getSharedPreferences("settings",MODE_PRIVATE);
  Lang.init(this);
  shortcut=new HomeShortcut(this,prefs);
  Orientation orientation=chosenOrientation();
  requestOrientation(orientation);
  build(state);
  Shizuku.addRequestPermissionResultListener(permission);
  Shizuku.addBinderReceivedListenerSticky(binder);
  Shizuku.addBinderDeadListener(dead);
  if(state!=null)pendingFlagsExport=state.getString("flagsExport");
  if(state==null && (getIntent().getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)==0 && shortcut.requested(getIntent())){
   setIntent(new Intent());
   h.post(()->quickStart(24));
  }else if(orientation==null){
   chooseOrientation(true);
  }
 }

 @Override public void onConfigurationChanged(Configuration config){
  super.onConfigurationChanged(config);
  if(dashboard!=null)dashboard.adapt(config);
 }

 private Orientation chosenOrientation(){
  String name=prefs.getString(ORIENTATION,"");
  for(Orientation option:Orientation.values())if(option.name().equals(name))return option;
  return null;
 }

 private void requestOrientation(Orientation orientation){
  int request=(orientation==null?Orientation.AUTOMATIC:orientation).request;
  if(getRequestedOrientation()!=request)setRequestedOrientation(request);
 }

 private void chooseOrientation(boolean firstLaunch){
  Orientation[] options=firstLaunch?new Orientation[]{Orientation.VERTICAL,Orientation.HORIZONTAL}:Orientation.values();
  String[] labels=new String[options.length];
  Orientation current=chosenOrientation();
  int selected=-1;
  for(int i=0;i<options.length;i++){
   labels[i]=Lang.t(options[i].label);
   if(options[i]==current)selected=i;
  }
  AlertDialog.Builder dialog=new AlertDialog.Builder(this)
      .setTitle(Lang.t(firstLaunch?"Elige cómo prefieres usar RbxGraphics":"Orientación de RbxGraphics"))
      .setSingleChoiceItems(labels,selected,(window,index)->{
       Orientation choice=options[index];
       prefs.edit().putString(ORIENTATION,choice.name()).apply();
       orientationLabel.setText(Lang.t(choice.label));
       window.dismiss();
       requestOrientation(choice);
      });
  if(firstLaunch)dialog.setCancelable(false);
  else dialog.setNegativeButton(Lang.t("Cancelar"),null);
  dialog.show();
 }
 private TextView txt(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 private TextView heading(String s,int size){TextView t=txt(s,size,INK);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private LinearLayout vertical(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
 private LinearLayout card(LinearLayout root,String title,String desc){
  LinearLayout card=vertical();
  card.setPadding(d(17),d(15),d(17),d(15));
  card.setBackground(rounded(CARD,d(18)));
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
  params.bottomMargin=d(12);
  root.addView(card,params);
  TextView label=heading(title,18);
  label.setPadding(0,0,0,d(8));
  card.addView(label);
  if(!desc.isEmpty()){
   TextView description=txt(desc,13,MUTED);
   description.setPadding(0,0,0,d(8));
   card.addView(description);
  }
  return card;
 }
 private Button button(String text,Runnable click){Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextColor(INK);b.setTextSize(14);b.setOnClickListener(v->click.run());return b;}
 private Spinner spinner(LinearLayout c,String label,String... choices){c.addView(txt(label,14,INK));Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices);s.setAdapter(a);c.addView(s,new LinearLayout.LayoutParams(-1,d(49)));return s;}
 private Switch sw(LinearLayout c,String label){Switch s=new Switch(this);s.setText(label);s.setTextColor(INK);s.setPadding(0,d(7),0,d(7));c.addView(s);return s;}
 private TextView songLabel;
 private Switch autoMusic;
 private static final int AUTO_MUSIC_NOTIFICATIONS=89;
 private void musicCard(LinearLayout root){
  LinearLayout c=card(root,Lang.t("Música de inicio"),Lang.t("Requiere Shizuku para detectar la entrada y la salida de Roblox."));
  songLabel=txt(prefs.contains("song")?Lang.t("Audio seleccionado"):Lang.t("Sin audio"),14,MINT);
  c.addView(songLabel);
  c.addView(button(Lang.t("Importar audio local"),()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
      .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true),76)));
  Switch enabled=sw(c,Lang.t("Reproducir al abrir"));
  enabled.setChecked(prefs.getBoolean("music",false));
  enabled.setOnCheckedChangeListener((v,on)->{
   prefs.edit().putBoolean("music",on).apply();
   MusicService.audioChanged();
   if(on)startAutoMusicIfEnabled();
  });
  autoMusic=sw(c,Lang.t("Detectar Roblox automáticamente"));
  syncAutoMusic();
  autoMusic.setOnCheckedChangeListener((v,on)->{
   if(on==prefs.getBoolean(MusicService.AUTO_DETECT,false))return;
   if(!on){setAutoMusic(false);return;}
   if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
    syncAutoMusic();
    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},AUTO_MUSIC_NOTIFICATIONS);
    return;
   }
   setAutoMusic(true);
  });
  c.addView(txt(Lang.t("Detección experimental del menú. Mantiene una notificación de espera al abrir Roblox desde su icono."),13,MUTED));
  c.addView(button(Lang.t("Detener música"),this::stopMusic));
  option(c,Lang.t("Reducción automática · experimental"),"autoReduce",false);
  slider(c,Lang.t("Volumen reducido"),"reducedPercent",100,20);
  c.addView(txt(Lang.t("Porcentaje de tu música durante una carga con audio de Roblox. Al confirmar la partida, la música se pausa."),13,MUTED));
  c.addView(txt(Lang.t("En Momentos, usa la notificación si Android no solicita bajar el volumen."),13,MUTED));
  LinearLayout editor=card(root,Lang.t("Editar música"),Lang.t("Los tiempos se indican en segundos. Deja el fin en 0 para escuchar hasta el final del archivo."));
  fromField=seconds(editor,Lang.t("Inicio"),"fromSec");
  toField=seconds(editor,Lang.t("Fin"),"toSec");
  slider(editor,Lang.t("Volumen"),"volume",100,40);
  slider(editor,Lang.t("Fundido de entrada"),"fadeIn",50,10);
  slider(editor,Lang.t("Fundido de salida"),"fadeOut",50,10);
  option(editor,Lang.t("Repetir el fragmento"),"loopSong",false);
  option(editor,Lang.t("Reiniciar al volver al menú"),"restartSong",true);
  editor.addView(txt(Lang.t("Desactiva el reinicio para continuar desde la pausa, incluso si vuelves a abrir Roblox durante la espera."),13,MUTED));
  previewButton=button(Lang.t("Vista previa"),this::togglePreview);
  editor.addView(previewButton);
 }
 private ClipPlayer preview;
 private Button previewButton, activePreviewButton;
 private TransitionPlayback transitionPreviewPlayback;
 private long previewDeadline;
 private final Runnable beginPreviewTransition=new Runnable(){
  @Override public void run(){
   if(transitionPreviewPlayback==null)return;
   boolean ready=preview==null || (preview.playing() && (preview.elapsed()>=1400 || preview.remaining()<=900));
   if(ready || SystemClock.elapsedRealtime()>=previewDeadline)transitionPreviewPlayback.start();
   else h.postDelayed(this,25);
  }
 };
 private TextView transitionSourceLabel;
 private static final int PICK_TRANSITION_AUDIO=83;

 private void transitionCard(LinearLayout root){
  LinearLayout card=card(root,Lang.t("Audio de transición · experimental"),
      Lang.t("Reproduce el fragmento una vez al entrar en una experiencia. Requiere Shizuku."));
  option(card,Lang.t("Activar audio de transición"),"transitionEnabled",false);
  transitionSourceLabel=txt("",14,MINT);
  card.addView(transitionSourceLabel);
  updateTransitionSource();
  card.addView(button(Lang.t("Usar canción del menú"),()->setTransitionSource(null)));
  card.addView(button(Lang.t("Importar audio independiente"),()->startActivityForResult(
      new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
          .setType("audio/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true),PICK_TRANSITION_AUDIO)));
  card.addView(txt(Lang.t("Los tiempos se indican en segundos. Deja el fin en 0 para escuchar hasta el final del archivo."),13,MUTED));
  seconds(card,Lang.t("Inicio"),"transitionFrom");
  seconds(card,Lang.t("Fin"),"transitionTo");
  slider(card,Lang.t("Volumen"),"transitionVolume",100,40);
  slider(card,Lang.t("Fundido cruzado"),TransitionPlayback.DURATION,50,TransitionPlayback.DEFAULT_TENTHS);
  slider(card,Lang.t("Fundido de entrada"),"transitionFadeIn",50,10);
  slider(card,Lang.t("Fundido de salida"),"transitionFadeOut",50,10);
  Button transitionPreview=button(Lang.t("Vista previa"),()->{});
  transitionPreview.setOnClickListener(v->togglePreview(transitionPreview,true));
  card.addView(transitionPreview);
 }

 private void updateTransitionSource(){
  String label=prefs.contains("transitionSong")?"Audio independiente seleccionado":"Canción del menú";
  transitionSourceLabel.setText(Lang.t(label));
 }

 private void setTransitionSource(Uri uri){
  String old=prefs.getString("transitionSong",null);
  String current=uri==null?null:uri.toString();
  stopPreview();
  prefs.edit().putString("transitionSong",current).apply();
  releaseUnusedAudio(old);
  updateTransitionSource();
 }

 private void releaseUnusedAudio(String uri){
  if(uri==null || uri.equals(prefs.getString("song",null))
      || uri.equals(prefs.getString("transitionSong",null))
      || uri.equals(prefs.getString(HomeShortcut.SOUND,null))
      || uri.equals(prefs.getString(HomeShortcut.ICON,null)))return;
  try{getContentResolver().releasePersistableUriPermission(Uri.parse(uri),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
  catch(SecurityException ignored){}
 }
 private EditText fromField,toField;

 private EditText seconds(LinearLayout c,String title,String key){
  c.addView(txt(title+" (s)",14,INK));
  EditText field=new EditText(this);
  field.setTextColor(INK);
  field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
  field.setText(String.valueOf(prefs.getInt(key,0)));
  field.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){}
   public void afterTextChanged(android.text.Editable s){
    stopPreview();
    prefs.edit().putInt(key,s.length()==0?0:Integer.parseInt(s.toString())).apply();
   }
  });
  c.addView(field);
  return field;
 }
 private void option(LinearLayout c,String title,String key,boolean initial){
  Switch toggle=sw(c,title);
  toggle.setChecked(prefs.getBoolean(key,initial));
  toggle.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());
 }
 private void slider(LinearLayout c,String title,String key,int max,int initial){
  TextView label=txt("",14,MINT);
  c.addView(label);
  SeekBar bar=new SeekBar(this);
  bar.setMax(max);
  bar.setContentDescription(title);
  int value=prefs.getInt(key,initial);
  bar.setProgress(value);
  label.setText(title+" · "+unit(key,value));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar b,int v,boolean user){
    if(!user)return;
    if(!"volume".equals(key)&&!"reducedPercent".equals(key))stopPreview();
    label.setText(title+" · "+unit(key,v));
    prefs.edit().putInt(key,v).apply();
   }
   public void onStartTrackingTouch(SeekBar b){}
   public void onStopTrackingTouch(SeekBar b){}
  });
  c.addView(bar);
 }
 private String unit(String key,int v){
  return ("volume".equals(key)||"transitionVolume".equals(key)||"reducedPercent".equals(key))?v+" %":String.format(java.util.Locale.getDefault(),"%.1f s",v/10f);
 }

 private void syncAutoMusic(){
  if(autoMusic!=null)autoMusic.setChecked(prefs.getBoolean(MusicService.AUTO_DETECT,false));
 }

 private void setAutoMusic(boolean enabled){
  prefs.edit().putBoolean(MusicService.AUTO_DETECT,enabled).apply();
  if(enabled)startMusicService();
  else MusicService.requestStop();
  syncAutoMusic();
 }

 private void startAutoMusicIfEnabled(){
  if(prefs.getBoolean(MusicService.AUTO_DETECT,false) && !MusicService.running())startMusicService();
 }

 private void startMusicService(){
  try{startForegroundService(new Intent(this,MusicService.class));}
  catch(RuntimeException e){message(Lang.t("No se pudo iniciar la música."));}
 }

 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
  super.onRequestPermissionsResult(request,permissions,results);
  if(request==AUTO_MUSIC_NOTIFICATIONS && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED)
   setAutoMusic(true);
 }
 private void togglePreview(){
  togglePreview(previewButton,false);
 }
 private void togglePreview(Button button,boolean transition){
  if(activePreviewButton==button){fadePreview();return;}
  String source=transition?ClipPlayer.transitionSource(prefs):prefs.getString("song","");
  if(source.isEmpty()){message(Lang.t("Importa un audio primero."));return;}
  stopPreview();
  shortcut.stop();
  MusicService.stopForPreview();
  activePreviewButton=button;
  button.setText(Lang.t("Detener vista previa"));
  PlaybackFocus focus=new PlaybackFocus(this);
  if(!transition || prefs.contains("song")){
   Runnable done=transition?()->{}:this::stopPreview;
   preview=new ClipPlayer(this,prefs,done,this::stopPreview,false,focus);
  }
  if(transition){
   transitionPreviewPlayback=new TransitionPlayback(this,prefs,preview,focus,this::stopPreview);
   transitionPreviewPlayback.prepare();
   previewDeadline=SystemClock.elapsedRealtime()+3000;
   h.post(beginPreviewTransition);
  }
  if(preview!=null){
   preview.prepare();
   if(preview!=null)preview.play();
  }
 }
 private void fadePreview(){
  if(activePreviewButton==null)return;
  h.removeCallbacks(beginPreviewTransition);
  activePreviewButton.setText(Lang.t("Bajando volumen…"));
  activePreviewButton.setEnabled(false);
  if(transitionPreviewPlayback!=null)transitionPreviewPlayback.finish();
  else preview.finish(this::stopPreview);
 }
 private void stopPreview(){
  if(activePreviewButton==null)return;
  h.removeCallbacks(beginPreviewTransition);
  if(transitionPreviewPlayback!=null)transitionPreviewPlayback.close(false);
  transitionPreviewPlayback=null;
  if(preview!=null)preview.release();
  preview=null;
  activePreviewButton.setEnabled(true);
  activePreviewButton.setText(Lang.t("Vista previa"));
  activePreviewButton=null;
  MusicService.previewEnded();
 }
 @Override protected void onStop(){shortcut.stop();stopPreview();super.onStop();}
 private void stopMusic(){fadePreview();setAutoMusic(false);}
 private static final int IMPORT_FLAGS=84, EXPORT_FLAGS=85;
 private static final String SAVED_FLAGS="lastReviewedFlags";
 private enum FlagsPreview { IMPORT, SAVED, EXPORT }
 private String pendingFlagsExport;

 @Override protected void onSaveInstanceState(Bundle state){
  super.onSaveInstanceState(state);
  state.putInt("dashboardSection",dashboard.section().ordinal());
  if(pendingFlagsExport!=null)state.putString("flagsExport",pendingFlagsExport);
 }

 private void flagsCard(LinearLayout root){
  LinearLayout flags=card(root,Lang.t("Configuración JSON"),Lang.t("Revisión local según la lista de Roblox. La lista puede cambiar y no garantiza eficacia ni ausencia de sanciones."));
  flags.addView(txt(Lang.t("Lista oficial revisada el")+" "+FastFlags.REVIEWED,14,MINT));
  flags.addView(button(Lang.t("Importar archivo JSON"),()->pickFlags(new Intent(Intent.ACTION_OPEN_DOCUMENT)
      .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","text/plain","application/octet-stream"}),IMPORT_FLAGS)));
  flags.addView(button(Lang.t("Pegar configuración"),this::pasteFlags));
  flags.addView(button(Lang.t("Abrir JSON guardado"),()->{
   String saved=prefs.getString(SAVED_FLAGS,null);
   if(saved==null){message(Lang.t("Aún no hay un JSON guardado."));return;}
   showFlags(FastFlags.inspect(saved),FlagsPreview.SAVED);
  }));
  flags.addView(button(Lang.t("Exportar perfil de los controles"),()->{
   GraphicsProfile profile=profileOf(api.getSelectedItemPosition(),grassOverride.isChecked()?grass.getProgress():-1,
       gray.isChecked(),msaa.getSelectedItemPosition(),texture.getSelectedItemPosition(),lod.getSelectedItemPosition());
   try{showFlags(FastFlags.inspect(profile.json()),FlagsPreview.EXPORT);}
   catch(org.json.JSONException e){message(Lang.t("Configuración JSON inválida"));}
  }));
  flags.addView(button(Lang.t("Revisar y exportar ajustes activos"),()->job(()->{
   String source=Bridge.require().readConfig();
   if(source==null)return Lang.t("No hay un archivo de configuración activo.");
   FastFlags.Review review=FastFlags.inspect(source);
   runOnUiThread(()->showFlags(review,FlagsPreview.EXPORT));
   return Lang.t("Configuración revisada.");
  })));
 }

 private void pickFlags(Intent intent,int request){
  intent.addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY,true);
  try{startActivityForResult(intent,request);}
  catch(ActivityNotFoundException e){
   if(request==EXPORT_FLAGS)pendingFlagsExport=null;
   message(Lang.t("No se pudo abrir el selector de archivos."));
  }
 }

 private void pasteFlags(){
  EditText editor=new EditText(this);
  editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
      | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  editor.setTypeface(Typeface.MONOSPACE);
  editor.setMinLines(4);
  editor.setMaxLines(10);
  editor.setGravity(Gravity.TOP | Gravity.START);
  editor.setHint("{…}");
  new AlertDialog.Builder(this).setTitle(Lang.t("Pegar configuración")).setView(editor)
      .setNegativeButton(Lang.t("Cancelar"),null)
      .setPositiveButton(Lang.t("Revisar JSON"),(dialog,which)->{
       String source=editor.getText().toString();
       job(()->reviewImportedFlags(source));
      })
      .show();
 }

 private void importFlags(Uri uri){
  job(()->{
   java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
   try(java.io.InputStream input=getContentResolver().openInputStream(uri)){
    if(input==null)return Lang.t("No se pudo abrir el archivo.");
    byte[] buffer=new byte[4096];
    for(int count;(count=input.read(buffer))!=-1;){
     if(data.size()+count>FastFlags.MAX_BYTES)return Lang.t("El JSON supera el límite de 64 KiB.");
     data.write(buffer,0,count);
    }
   }
   String source;
   try{
    source=java.nio.charset.StandardCharsets.UTF_8.newDecoder()
        .decode(java.nio.ByteBuffer.wrap(data.toByteArray())).toString();
   }catch(java.nio.charset.CharacterCodingException e){return Lang.t("El archivo debe estar en UTF-8.");}
   return reviewImportedFlags(source);
  });
 }

 private String reviewImportedFlags(String source){
  FastFlags.Review review=FastFlags.inspect(source);
  runOnUiThread(()->showFlags(review,FlagsPreview.IMPORT));
  return Lang.t("Configuración revisada.");
 }

 private static String displayKey(String key){
  return key.matches("(?:[DFS]?F)(?:Flag|Int|String|Log)[A-Za-z0-9]{1,96}")?key:Lang.t("Campo excluido");
 }

 private String flagStatus(FastFlags.Status status){
  switch(status){
   case ACCEPTED: return Lang.t("Autorizada");
   case NOT_ALLOWED: return Lang.t("Fuera de la lista oficial");
   case INCOMPATIBLE: return Lang.t("Incompatible con Android");
   case BAD_VALUE: return Lang.t("Valor incorrecto");
   case CONFLICT: return Lang.t("Configuración contradictoria");
   default: throw new IllegalArgumentException();
  }
 }

 private void showFlags(FastFlags.Review review,FlagsPreview usage){
  if(isFinishing()||isDestroyed())return;
  ScrollView scroll=new ScrollView(this);
  LinearLayout content=vertical();
  content.setPadding(d(22),d(10),d(22),d(12));
  scroll.addView(content);
  StringBuilder report=new StringBuilder();
  if(review.tooLarge)report.append(Lang.t("El JSON supera el límite de 64 KiB."));
  if(review.invalidSyntax)report.append(String.format(Lang.t("JSON inválido en la línea %1$d, columna %2$d."),review.line,review.column));
  int shown=0;
  for(String name:review.duplicates()){
   if(++shown>80)break;
   report.append(Lang.t("Clave duplicada")).append(" · ").append(displayKey(name)).append('\n');
  }
  for(java.util.Map.Entry<String,FastFlags.Status> item:review.flags().entrySet()){
   if(++shown>80)break;
   report.append(flagStatus(item.getValue())).append(" · ").append(displayKey(item.getKey())).append('\n');
  }
  if(shown>80)report.append(Lang.t("Se muestran solo los primeros 80 resultados.")).append('\n');
  if(!review.usable() && report.length()>0)
   report.append('\n').append(Lang.t("Corrige los errores o incluye al menos un ajuste válido."));
  if(report.length()>0){
   TextView details=new TextView(this);
   details.setText(report);
   details.setTextIsSelectable(true);
   content.addView(details);
  }
  AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(Lang.t("Vista previa del JSON")).setView(scroll)
      .setNegativeButton(Lang.t("Cerrar"),null);
  if(review.usable()){
   String json=review.json();
   TextView preview=new TextView(this);
   preview.setTypeface(Typeface.MONOSPACE);
   preview.setTextIsSelectable(true);
   preview.setText(json);
   content.addView(preview);
   if(usage==FlagsPreview.IMPORT){
    dialog.setPositiveButton(Lang.t("Guardar borrador"),(d,w)->job(()->{
     if(!prefs.edit().putString(SAVED_FLAGS,json).commit())return Lang.t("No se pudo guardar el JSON revisado.");
     runOnUiThread(()->showFlags(FastFlags.inspect(json),FlagsPreview.SAVED));
     return Lang.t("JSON revisado y guardado.");
    }));
   }else if(usage==FlagsPreview.SAVED){
    TextView note=new TextView(this);
    note.setText(appendExternalWarning(Lang.t("Aplicar reemplaza el archivo de ajustes y cierra Roblox. Se conserva la copia original.")));
    content.addView(note);
    dialog.setPositiveButton(Lang.t("Aplicar JSON"),(d,w)->confirmImportedFlags(json));
   }
   dialog.setNeutralButton(Lang.t("Exportar JSON"),(d,w)->exportProfile(json));
  }
  dialog.show();
 }

 private void exportProfile(String json){
  String[] formats={Lang.t("Copiar JSON"),Lang.t("Compartir texto"),Lang.t("Guardar archivo JSON")};
  new AlertDialog.Builder(this).setTitle(Lang.t("Exportar JSON")).setItems(formats,(dialog,index)->{
   if(index==0){
    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("ClientAppSettings.json",json));
    message(Lang.t("JSON copiado."));
   }else if(index==1){
    Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,json);
    startActivity(Intent.createChooser(share,Lang.t("Compartir texto")));
   }else{
    pendingFlagsExport=json;
    pickFlags(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
        .putExtra(Intent.EXTRA_TITLE,"ClientAppSettings.json"),EXPORT_FLAGS);
   }
  }).setNegativeButton(Lang.t("Cancelar"),null).show();
 }

 private void applyImportedFlags(String json){
  if(!canWriteRoblox())return;
  if(MonitorService.active){message(Lang.t("Detén el monitor primero"));return;}
  job(()->{
   if(isTooHot())return Lang.t("Batería caliente. Aplicación cancelada.");
   IGraphicsService service=Bridge.require();
   ensureGraphicsBackup(service);
   if(isTooHot())return Lang.t("Batería caliente. Aplicación cancelada.");
   if(isReadOnly())return Lang.t("La gestión de Roblox está en modo de solo lectura.");
   String saved=service.applyImportedConfig(json);
   prefs.edit().remove("before").apply();
   return saved;
  });
 }

 private void confirmImportedFlags(String json){
  if(!canWriteRoblox())return;
  String warning=Lang.t("Las configuraciones personalizadas pueden causar errores gráficos, problemas de rendimiento o incompatibilidades con Roblox. RbxGraphics verifica las claves según la lista oficial disponible, pero no garantiza su funcionamiento ni la ausencia de sanciones. Al continuar, aceptas los riesgos asociados a los ajustes que decidas aplicar");
  new AlertDialog.Builder(this).setTitle(Lang.t("Aplicar configuración"))
      .setMessage(warning+"\n\n"+appendExternalWarning(Lang.t("Aplicar reemplaza el archivo de ajustes y cierra Roblox. Se conserva la copia original.")))
      .setNegativeButton(Lang.t("Cancelar"),null)
      .setPositiveButton(Lang.t("Aceptar y aplicar"),(dialog,which)->applyImportedFlags(json))
      .show();
 }

 private boolean isTooHot(){
  Float current=battery(this);
  return current!=null && current>=45;
 }

 private void exportFlags(Uri uri,String json){
  job(()->{
   try(java.io.OutputStream output=getContentResolver().openOutputStream(uri,"wt")){
    if(output==null)return Lang.t("No se pudo abrir el archivo.");
    output.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   }
   return Lang.t("JSON guardado.");
  });
 }

 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==IMPORT_FLAGS || request==EXPORT_FLAGS){
   String json=pendingFlagsExport;
   if(request==EXPORT_FLAGS)pendingFlagsExport=null;
   if(result==RESULT_OK && data!=null && data.getData()!=null){
    if(request==IMPORT_FLAGS)importFlags(data.getData());
    else if(json!=null)exportFlags(data.getData(),json);
   }
   return;
  }
  if((request==HomeShortcut.IMAGE||request==HomeShortcut.AUDIO)&&result==RESULT_OK&&data!=null&&data.getData()!=null){
   try{shortcut.select(request==HomeShortcut.IMAGE?HomeShortcut.ICON:HomeShortcut.SOUND,data.getData());shortcutState();}
   catch(RuntimeException e){message(Lang.t("No se pudo abrir el archivo."));}
   return;
  }
  if(request==77 && result==RESULT_OK && data!=null && data.getData()!=null){export(data.getData());return;}
  if((request!=76&&request!=PICK_TRANSITION_AUDIO)||result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  try{
   if(!"content".equals(uri.getScheme()))throw new SecurityException();
   getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
  }catch(SecurityException e){message(Lang.t("No se pudo conservar acceso al audio."));return;}
  if(request==PICK_TRANSITION_AUDIO){setTransitionSource(uri);return;}
  String old=prefs.getString("song",null);
  stopPreview();
  if(!uri.toString().equals(old)){
   fromField.setText("0");
   toField.setText("0");
  }
  prefs.edit().putString("song",uri.toString()).apply();
  MusicService.audioChanged();
  songLabel.setText(Lang.t("Audio seleccionado"));
  releaseUnusedAudio(old);
 }
 private HomeShortcut shortcut;
 private TextView iconState,soundState;
 private void shortcutState(){
  iconState.setText(prefs.contains(HomeShortcut.ICON)?Lang.t("Imagen seleccionada"):Lang.t("Icono Alpha"));
  soundState.setText(prefs.contains(HomeShortcut.SOUND)?Lang.t("Audio seleccionado"):Lang.t("Sin audio"));
 }
 private void shortcutCard(LinearLayout root){
  LinearLayout c=card(root,Lang.t("Acceso directo"),Lang.t("Aplica los últimos ajustes guardados y reinicia Roblox. Guarda tu partida antes de usarlo. Requiere Shizuku."));
  EditText name=new EditText(this);
  name.setHint(Lang.t("Nombre del acceso directo"));
  name.setText(prefs.getString("pinName","RbxGraphics"));
  name.setSingleLine();
  name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
  name.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){}
   public void afterTextChanged(android.text.Editable s){prefs.edit().putString("pinName",s.toString()).apply();}
  });
  c.addView(name);
  iconState=txt("",14,MINT);
  c.addView(iconState);
  c.addView(button(Lang.t("Elegir imagen"),()->shortcut.choose(HomeShortcut.IMAGE)));
  c.addView(button(Lang.t("Usar icono Alpha"),()->{shortcut.select(HomeShortcut.ICON,null);shortcutState();}));
  soundState=txt("",14,MINT);
  c.addView(soundState);
  c.addView(button(Lang.t("Sonido de inicio · hasta 3 s"),()->shortcut.choose(HomeShortcut.AUDIO)));
  c.addView(button(Lang.t("Probar sonido"),()->{stopPreview();shortcut.play(()->{});}));
  c.addView(button(Lang.t("Quitar sonido"),()->{shortcut.stop();shortcut.select(HomeShortcut.SOUND,null);shortcutState();}));
  shortcutState();
  c.addView(button(Lang.t("Guardar perfil y crear o actualizar acceso directo"),()->{saveProfile();shortcut.pin(name.getText().toString().trim());}));
 }
 private void quickStart(int retries){
  if(isFinishing()||isDestroyed()||!resumed)return;
  if(!canWriteRoblox())return;
  if(!prefs.contains("api")){message(Lang.t("Primero aplica un perfil en RbxGraphics."));return;}
  if(MonitorService.active){message(Lang.t("Detén el monitor primero"));return;}
  if(GameMode.pending(this)){message(Lang.t("Restaura el modo anterior"));return;}
  if(getPackageManager().getLaunchIntentForPackage("com.roblox.client")==null){message(Lang.t("Roblox no está instalado."));return;}
  if(!Bridge.serviceIsAlive()){
   Bridge.refresh();
   updateStatus();
   if(retries>0)h.postDelayed(()->quickStart(retries-1),250);
   else message(Lang.t("Conecta Shizuku primero."));
   return;
  }
  if(ExternalTools.fastStrapInstalled(this)){
   new AlertDialog.Builder(this).setTitle(Lang.t("Compatibilidad con otras herramientas"))
       .setMessage(appendExternalWarning(Lang.t("Se cerrará Roblox y se reemplazará su JSON de pruebas. Guarda tu partida primero.")))
       .setNegativeButton(Lang.t("Cancelar"),null).setPositiveButton(Lang.t("Aplicar"),(dialog,which)->apply(true)).show();
  }else apply(true);
 }
 private volatile boolean resumed;
 @Override protected void onPause(){resumed=false;h.removeCallbacks(ticker);super.onPause();}
 private LinearLayout history;
 private void benchmarkCard(LinearLayout root){
  LinearLayout c=card(root,"Benchmark",Lang.t("Abre una experiencia y toca el contador para iniciar o pausar. Se omiten las cargas detectadas. Los FPS pueden diferir del contador nativo."));
  Spinner duration=spinner(c,Lang.t("Duración"),"30 s","60 s","120 s");
  c.addView(button(Lang.t("Iniciar prueba"),()->startMonitor(30<<duration.getSelectedItemPosition())));
  c.addView(button(Lang.t("Cancelar / detener monitor"),()->stopService(new Intent(this,MonitorService.class))));
  c.addView(button(Lang.t("Restaurar Game Mode"),()->job(()->{
   if(MonitorService.active)return Lang.t("Detén el monitor primero");
   if(!GameMode.pending(this))return Lang.t("Sin cambios pendientes");
   GameMode.restore(this);
   return Lang.t("Modo restaurado");
  })));
  history=vertical();
  c.addView(history);
  c.addView(button(Lang.t("Exportar historial CSV"),()->{
   if(Results.history(this).length()==0){message(Lang.t("Sin resultados"));return;}
   startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
      .setType("text/csv").putExtra(Intent.EXTRA_TITLE,"RbxGraphics.csv"),77);
  }));
 }
 @Override protected void onResume(){
  super.onResume();resumed=true;
  stopService(new Intent(this,RobloxOrientationService.class));
  refreshCompatibility();
  Bridge.resume();
  startAutoMusicIfEnabled();
  h.post(ticker);
  showHistory();
 }
 private void showHistory(){
  history.removeAllViews();
  if(GameMode.pending(this))history.addView(txt(Lang.t("Restaura el modo anterior"),14,0xffffb772));
  org.json.JSONArray runs=Results.history(this);
  if(runs.length()==0){history.addView(txt(Lang.t("Sin resultados"),14,MUTED));return;}
  String[] titles=new String[runs.length()];
  for(int i=0;i<titles.length;i++)titles[i]=Results.title(runs.optJSONObject(i));
  Spinner first=spinner(history,Lang.t("Historial"),titles);
  String[] choices=new String[titles.length+1];
  choices[0]=Lang.t("Sin comparación");
  System.arraycopy(titles,0,choices,1,titles.length);
  Spinner second=spinner(history,Lang.t("Comparar con"),choices);
  TextView a=txt("",14,MINT),b=txt("",14,0xffffb772);
  Results.Chart chart=new Results.Chart(this);
  history.addView(a);
  history.addView(chart,new LinearLayout.LayoutParams(-1,d(150)));
  history.addView(b);
  Runnable draw=()->{
   org.json.JSONObject one=runs.optJSONObject(Math.max(0,first.getSelectedItemPosition()));
   org.json.JSONObject two=runs.optJSONObject(second.getSelectedItemPosition()-1);
   chart.show(one,two);
   a.setText(Results.summary(one));
   b.setText(two==null?"":Results.summary(two));
  };
  AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){
   public void onItemSelected(AdapterView<?> v,View item,int index,long id){draw.run();}
   public void onNothingSelected(AdapterView<?> v){}
  };
  first.setOnItemSelectedListener(listener);
  second.setOnItemSelectedListener(listener);
  draw.run();
 }
 private void export(Uri uri){
  job(()->{
   org.json.JSONArray runs=Results.history(this);
   try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
    out.write(Results.csv(runs).getBytes(java.nio.charset.StandardCharsets.UTF_8));
   }
   return Lang.t("CSV guardado");
  });
 }
 private void language(LinearLayout root){
  Spinner s=spinner(root,Lang.t("Idioma"),"Español","English","Português (Brasil)");
  s.setSelection(Lang.index);
  s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   public void onItemSelected(AdapterView<?> v,View item,int index,long id){
    if(index==Lang.index)return;
    prefs.edit().putInt("language",index).apply();
    recreate();
   }
   public void onNothingSelected(AdapterView<?> v){}
  });
 }
 private void build(Bundle state){
  dashboard=new Dashboard(this);
  homePage(dashboard.page(Dashboard.Section.HOME));
  graphicsPage(dashboard.page(Dashboard.Section.GRAPHICS));
  performancePage(dashboard.page(Dashboard.Section.PERFORMANCE));
  LinearLayout audio=dashboard.page(Dashboard.Section.AUDIO);
  musicCard(audio);
  transitionCard(audio);
  shortcutCard(audio);
  compatibilityPage(dashboard.page(Dashboard.Section.COMPATIBILITY));
  settingsPage(dashboard.page(Dashboard.Section.SETTINGS));

  Dashboard.Section[] sections=Dashboard.Section.values();
  int selected=state==null?0:state.getInt("dashboardSection",0);
  dashboard.show(sections[Math.max(0,Math.min(selected,sections.length-1))]);
  dashboard.adapt(getResources().getConfiguration());
  setContentView(dashboard);
 }

 private void homePage(LinearLayout root){
  LinearLayout launch=card(root,"Roblox",Lang.t("Control gráfico y métricas de Roblox · Android"));
  Button open=button(Lang.t("Abrir Roblox"),this::openRoblox);
  open.setBackground(rounded(0xff237d62,d(12)));
  launch.addView(open);
  LinearLayout device=card(root,Lang.t("Conexión al dispositivo"),"");
  homeStatus=txt(Lang.t("Esperando Shizuku…"),15,MINT);
  homeTemperature=txt(Lang.t("Batería: —"),15,MUTED);
  device.addView(homeStatus);
  device.addView(homeTemperature);
  device.addView(button(Lang.t("Compatibilidad y Shizuku"),()->dashboard.show(Dashboard.Section.COMPATIBILITY)));
 }

 private void settingsPage(LinearLayout root){
  LinearLayout preferences=card(root,Lang.t("Preferencias"),"");
  language(preferences);
  Orientation selected=chosenOrientation();
  orientationLabel=txt(Lang.t((selected==null?Orientation.AUTOMATIC:selected).label),15,MINT);
  preferences.addView(button(Lang.t("Orientación de RbxGraphics"),()->chooseOrientation(false)));
  preferences.addView(orientationLabel);
  preferences.addView(txt(Lang.t("Sigue la rotación del sistema cuando eliges Automático."),13,MUTED));
  orientationCard(root);
  root.addView(txt(Lang.t("No afiliado a Roblox Corporation. No incluye inyección, ejecutores ni bypass. FPS experimental."),12,MUTED));
 }

 private Spinner robloxOrientation;
 private TextView orientationResult, externalToolsStatus;

 private void orientationCard(LinearLayout root){
  LinearLayout card=card(root,Lang.t("Orientación de Roblox"),
      Lang.t("Experimental. Se solicita al abrir Roblox desde RbxGraphics. Requiere Shizuku y permiso de superposición."));
  RobloxOrientationService.Mode[] modes=RobloxOrientationService.Mode.values();
  String[] choices=new String[modes.length];
  for(int i=0;i<modes.length;i++)choices[i]=Lang.t(modes[i].label);
  robloxOrientation=spinner(card,Lang.t("Modo de Roblox"),choices);
  robloxOrientation.setSelection(RobloxOrientationService.Mode.selected(prefs).ordinal());
  robloxOrientation.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   @Override public void onItemSelected(AdapterView<?> adapter,View item,int index,long id){
    if(modes[index]==RobloxOrientationService.Mode.selected(prefs))return;
    prefs.edit().putString(RobloxOrientationService.MODE_KEY,modes[index].name())
        .remove(RobloxOrientationService.RESULT_KEY).apply();
    stopService(new Intent(MainActivity.this,RobloxOrientationService.class));
    refreshCompatibility();
   }
   @Override public void onNothingSelected(AdapterView<?> adapter) { }
  });
  orientationResult=txt("",13,MUTED);
  card.addView(orientationResult);
  card.addView(button(Lang.t("Permiso de superposición"),()->startActivity(new Intent(
      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())))));
 }

 private void refreshCompatibility(){
  if(robloxOrientation!=null){
   int mode=RobloxOrientationService.Mode.selected(prefs).ordinal();
   if(robloxOrientation.getSelectedItemPosition()!=mode)robloxOrientation.setSelection(mode);
  }
  if(orientationResult!=null){
   String result=prefs.getString(RobloxOrientationService.RESULT_KEY,"");
   orientationResult.setText(Lang.t(result));
   orientationResult.setVisibility(result.isEmpty()?View.GONE:View.VISIBLE);
  }
  if(externalToolsStatus!=null)externalToolsStatus.setText(Lang.t(ExternalTools.fastStrapInstalled(this)
      ?"FastStrap detectado":"FastStrap no detectado"));
 }

 private void graphicsPage(LinearLayout root){
  LinearLayout profiles=card(root,Lang.t("Perfiles"),Lang.t("Puntos de partida; puedes cambiar cualquier ajuste antes de aplicar."));LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);String[] names={Lang.t("Rendimiento"),Lang.t("Equilibrado"),Lang.t("Original")};for(int i=0;i<3;i++){final int k=i;Button b=button(names[i],()->profile(k));b.setTextSize(11);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));}profiles.addView(row);
  LinearLayout render=card(root,Lang.t("Motor de renderizado"),Lang.t("OpenGL ES comprobado en Moto G54. Vulkan también fue la opción automática."));api=spinner(render,Lang.t("API gráfica"),Lang.t("Automático"),"Vulkan","OpenGL ES");
  LinearLayout env=card(root,Lang.t("Entorno"),Lang.t("Césped comprobado en el Moto G54. Con 0 se ocultó el césped del terreno."));grassOverride=sw(env,Lang.t("Personalizar distancia del césped"));grassLabel=txt("40 studs",16,MINT);env.addView(grassLabel);grass=new SeekBar(this);grass.setMax(300);grass.setProgress(40);env.addView(grass);grass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean from){grassLabel.setText(p+" studs");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});grassOverride.setOnCheckedChangeListener((b,v)->grass.setEnabled(v));gray=sw(env,Lang.t("Cielo gris"));
  LinearLayout exp=card(root,Lang.t("Laboratorio · experimental"),Lang.t("Texturas y MSAA sin confirmar. Materiales, sombras y posprocesamiento sin control directo permitido."));msaa=spinner(exp,Lang.t("Antialiasing solicitado"),Lang.t("Original"),"1x","2x","4x","8x");texture=spinner(exp,Lang.t("Texturas solicitadas"),Lang.t("Original"),Lang.t("0 · Baja"),"1","2",Lang.t("3 · Alta"));
  LinearLayout geometry=card(root,Lang.t("Calidad geométrica (LOD)"),Lang.t("Experimental. Efecto desconocido en Android. Solo afecta a geometría CSG compatible. Los valores propuestos necesitan pruebas en Android."));lod=spinner(geometry,Lang.t("Detalle de geometría"),Lang.t("Original"),Lang.t("Reducción moderada"),Lang.t("Reducción alta"));
  flagsCard(root);
  LinearLayout actions=card(root,Lang.t("Aplicar ajustes"),Lang.t("Guarda el JSON y cierra Roblox. Se conserva una copia de la configuración anterior al primer cambio."));
  Button apply=button(Lang.t("Aplicar y cerrar Roblox"),()->{
   if(!canWriteRoblox())return;
   new AlertDialog.Builder(this)
      .setTitle(Lang.t("Aplicar configuración"))
      .setMessage(appendExternalWarning(Lang.t("Se cerrará Roblox y se reemplazará su JSON de pruebas. Guarda tu partida primero.")))
      .setNegativeButton(Lang.t("Cancelar"),null).setPositiveButton(Lang.t("Aplicar"),(a,b)->apply(false)).show();
  });
  apply.setBackground(rounded(0xff237d62,d(12)));
  actions.addView(apply);
  actions.addView(button(Lang.t("Restaurar copia original"),this::confirmRestore));
  api.setSelection(prefs.getInt("api",0));grassOverride.setChecked(prefs.getBoolean("grassEnabled",false));grass.setEnabled(grassOverride.isChecked());grass.setProgress(prefs.getInt("grass",40));gray.setChecked(prefs.getBoolean("gray",false));msaa.setSelection(prefs.getInt("msaa",0));texture.setSelection(prefs.getInt("texture",0));lod.setSelection(prefs.getInt("lod",0));
 }

 private void performancePage(LinearLayout root){
  LinearLayout monitor=card(root,Lang.t("Monitor en directo"),Lang.t("FPS sobre el juego. Arrastra para mover el contador; ocúltalo o detenlo desde la notificación. Pausa preventiva a 45 °C de batería."));
  monitor.addView(button(Lang.t("Activar contador flotante"),()->startMonitor(0)));
  monitor.addView(button(Lang.t("Detener contador"),()->stopService(new Intent(this,MonitorService.class))));
  benchmarkCard(root);
 }

 private void compatibilityPage(LinearLayout root){
  LinearLayout connection=card(root,Lang.t("Conexión al dispositivo"),Lang.t("Permiso ADB mediante Shizuku. No modifica el APK."));
  status=txt(Lang.t("Esperando Shizuku…"),15,MINT);
  temperature=txt(Lang.t("Batería: —"),15,MUTED);
  connection.addView(status);
  connection.addView(temperature);
  connection.addView(button(Lang.t("Conectar / autorizar Shizuku"),this::authorize));
  connection.addView(txt(Lang.t("Puedes revisar y exportar JSON local y escuchar vistas previas de audio sin Shizuku."),13,MUTED));
  LinearLayout others=card(root,Lang.t("Compatibilidad con otras herramientas"),
      Lang.t("FastStrap y otras herramientas pueden reemplazar el mismo JSON o reiniciar Roblox durante un cambio."));
  externalToolsStatus=txt("",14,MINT);
  others.addView(externalToolsStatus);
  option(others,Lang.t("Solo lectura para ajustes de Roblox"),ExternalTools.READ_ONLY,false);
  others.addView(txt(Lang.t("Bloquea la escritura, la restauración del JSON y los reinicios desde perfiles y accesos directos."),13,MUTED));
  LinearLayout diagnostics=card(root,Lang.t("Diagnóstico gráfico avanzado"),
      Lang.t("Datos de Logcat. El nivel interno puede llegar con retraso y no equivale al selector manual. El porcentaje se calcula por píxeles. Sin evidencia aparece «Desconocido»."));
  diagnostics.addView(button(Lang.t("Consultar API real de Roblox"),()->job(()->new GraphicsReport(getAssets().open("graphics.rules")).diagnostic(Bridge.graphicsLog()).split("\n")[0])));
  TextView report=txt(Lang.t("Abre Roblox y consulta el registro."),14,MINT);
  report.setTextIsSelectable(true);
  report.setLineSpacing(d(4),1);
  diagnostics.addView(report);
  diagnostics.addView(button(Lang.t("Actualizar diagnóstico"),()->{
   if(busy){message(Lang.t("Espera la operación anterior."));return;}
   report.setText(Lang.t("Consultando el proceso y Logcat…"));
   job(()->{
    try {
     String log=Bridge.graphicsLog();
     String result;
     try {
      GraphicsReport parser=new GraphicsReport(getAssets().open("graphics.rules"));
      String current=parser.diagnostic(log);
      result=GraphicsReport.compare(prefs.getString("before",null),current)+audit(parser);
     } catch(IllegalStateException e){throw e;}
       catch(Exception e){throw new IllegalStateException(Lang.t("Error de análisis del registro: ")+e);}
     runOnUiThread(()->report.setText(Lang.report(result)));
     return result.startsWith("Última vista cerrada")?Lang.t("Se muestra la última vista cerrada."):Lang.t("Diagnóstico actualizado.");
    } catch(Exception e){
     String error=(e instanceof SecurityException?Lang.t("Faltan permisos. "):"")
         +(e.getMessage()==null?e.toString():e.getMessage());
     runOnUiThread(()->report.setText(Lang.report(error)));
     return error;
    }
   });
  }));
 }
 private void profile(int p){api.setSelection(p==2?0:1);grassOverride.setChecked(p!=2);grass.setProgress(p==0?0:40);gray.setChecked(p==0);msaa.setSelection(0);texture.setSelection(0);lod.setSelection(0);message(Lang.t("Perfil listo. Aplica para guardar los cambios."));}
 private void updateStatus(){
  if(status==null)return;
  syncAutoMusic();
  Bridge.Status connection=Bridge.status();
  int connectionColor=connection==Bridge.Status.CONNECTED?MINT:
      connection==Bridge.Status.COMMUNICATION_ERROR||connection==Bridge.Status.SERVICE_TIMEOUT?0xffffb772:MUTED;
  status.setText(Lang.t(connection.label));
  homeStatus.setText(status.getText());
  status.setTextColor(connectionColor);
  homeStatus.setTextColor(connectionColor);
  Float current=battery(this);
  temperature.setText(current==null?Lang.t("Batería: sin lectura"):String.format(java.util.Locale.getDefault(),
      Lang.t("Batería: %.1f °C%s"),current,current>=45?Lang.t(" · Pausa recomendada"):""));
  homeTemperature.setText(temperature.getText());
  int batteryColor=current!=null&&current>=45?0xffffb772:MUTED;
  temperature.setTextColor(batteryColor);
  homeTemperature.setTextColor(batteryColor);
 }
 private void message(String s){dashboard.feedback(s);Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 private void authorize(){
  String note=Bridge.authorize();
  if(note!=null)message(note);
  updateStatus();
 }
 interface Work{String run()throws Exception;}
 private void job(Work work){if(busy){message(Lang.t("Espera la operación anterior."));return;}busy=true;dashboard.feedback(Lang.t("Trabajando…"));worker.execute(()->{String r;try{r=work.run();}catch(Exception e){r="Error: "+e.getMessage();}String finalR=r;runOnUiThread(()->{busy=false;message(Lang.report(finalR));});});}
 private String audit(GraphicsReport parser){
  try{
   String config=Bridge.require().readConfig();
   if(config==null)return Lang.t("\n\nSin archivo de ajustes.");
   org.json.JSONObject json=new org.json.JSONObject(config);
   StringBuilder out=new StringBuilder(Lang.t("\n\nFastFlags en disco · coincidir no prueba que Roblox las haya leído."));
   for(java.util.Iterator<String> keys=json.keys();keys.hasNext();){
    String key=keys.next();
    if(!key.matches("D?F(?:Flag|Int)[A-Za-z0-9]{1,80}"))continue;
    String value=json.optString(key);
    if(!value.matches("(?i:true|false)|-?[0-9]{1,10}"))continue;
    out.append("\n").append(key).append(" = ").append(value).append(" · ").append(parser.evidence(key,value));
   }
   if(json.length()==0)out.append(Lang.t("\nSin ajustes."));
   return out.toString();
  }catch(Exception e){return Lang.t("\n\nNo se pudo comprobar el JSON.");}
 }
 private String captureBefore(){
  try{return new GraphicsReport(getAssets().open("graphics.rules")).diagnostic(Bridge.graphicsLog());}
  catch(Exception unavailable){return null;}
 }
 private void saveProfile(){
  prefs.edit().putInt("api",api.getSelectedItemPosition())
   .putBoolean("grassEnabled",grassOverride.isChecked()).putInt("grass",grass.getProgress())
   .putBoolean("gray",gray.isChecked()).putInt("msaa",msaa.getSelectedItemPosition())
   .putInt("texture",texture.getSelectedItemPosition()).putInt("lod",lod.getSelectedItemPosition()).apply();
 }
 private boolean hasGraphicsBackup(){
  return prefs.getBoolean("hasBackup",false);
 }

 private void ensureGraphicsBackup(IGraphicsService service) throws Exception {
   if(!hasGraphicsBackup()){
    String original=service.readConfig();
    if(!prefs.edit().putBoolean("hasBackup",true).putBoolean("backupExists",original!=null)
        .putString("backup",original==null?"":original).commit())
     throw new IllegalStateException(Lang.t("No se pudo guardar la copia"));
   }
 }
 private GraphicsProfile profileOf(int api,int grass,boolean gray,int msaa,int texture,int lod){
  String[] names={"auto","vulkan","opengl"};
  int[] samples={0,1,2,4,8};
  return new GraphicsProfile(names[api],grass<0?-1:grass/2,grass,gray,samples[msaa],texture-1,lod);
 }

 private boolean isReadOnly(){return prefs.getBoolean(ExternalTools.READ_ONLY,false);}

 private boolean canWriteRoblox(){
  if(!isReadOnly())return true;
  message(Lang.t("La gestión de Roblox está en modo de solo lectura."));
  return false;
 }

 private String appendExternalWarning(String text){
  if(!ExternalTools.fastStrapInstalled(this))return text;
  return text+"\n\n"+Lang.t("FastStrap está instalado. Evita aplicar cambios desde ambas herramientas a la vez.");
 }

 private void apply(boolean quick){
  if(!canWriteRoblox())return;
  if(busy){message(Lang.t("Espera la operación anterior."));return;}
  Float t=battery(this);
  if(t!=null&&t>=45){message(Lang.t("Batería caliente. Deja enfriar el teléfono antes de aplicar."));return;}
  if(!quick)saveProfile();
  int a=prefs.getInt("api",0),g=prefs.getBoolean("grassEnabled",false)?prefs.getInt("grass",40):-1;
  int m=prefs.getInt("msaa",0),x=prefs.getInt("texture",0),l=prefs.getInt("lod",0);
  boolean sky=prefs.getBoolean("gray",false);
  GraphicsProfile profile=profileOf(a,g,sky,m,x,l);
  job(()->{
   IGraphicsService s=Bridge.require();
   ensureGraphicsBackup(s);
   String before=quick?null:captureBefore();
   Float now=battery(this);
   if(now!=null&&now>=45)return Lang.t("Batería caliente. Aplicación cancelada.");
   if(quick && (!resumed||isFinishing()||isDestroyed()))return Lang.t("Cancelar");
   if(isReadOnly())return Lang.t("La gestión de Roblox está en modo de solo lectura.");
   String saved=s.applyConfig(profile.api(),profile.minGrass(),profile.maxGrass(),profile.gray(),profile.msaa(),profile.texture(),profile.lod());
   prefs.edit().putString("before",before).apply();
   if(quick){
    runOnUiThread(()->{
     if(resumed&&!isFinishing())shortcut.play(()->{
      Float v=battery(this);
      if(v!=null&&v>=45){message(Lang.t("Deja enfriar el teléfono primero."));return;}
      if(resumed){openRoblox();finish();}
     });
    });
    return saved;
   }
   return saved+(before==null?Lang.t(" Sin diagnóstico previo."):Lang.t(" Abre la experiencia y actualiza el diagnóstico para comparar."));
  });
 }
 private void confirmRestore(){
  if(!canWriteRoblox())return;
  if(!hasGraphicsBackup()){
   new AlertDialog.Builder(this).setTitle(Lang.t("Restaurar"))
       .setMessage(Lang.t("No hay copia de seguridad.")).setNeutralButton(Lang.t("Cerrar"),null).show();
   return;
  }
  new AlertDialog.Builder(this).setTitle(Lang.t("Restaurar"))
      .setMessage(appendExternalWarning(Lang.t("Se restaurará el archivo anterior y se cerrará Roblox.")))
      .setNegativeButton(Lang.t("Cancelar"),null)
      .setPositiveButton(Lang.t("Restaurar"),(dialog,which)->restore()).show();
 }
 private void restore(){
  if(!canWriteRoblox())return;
  job(()->{
   if(isReadOnly())return Lang.t("La gestión de Roblox está en modo de solo lectura.");
   if(isTooHot())return Lang.t("Batería caliente. Aplicación cancelada.");
   if(!prefs.getBoolean("hasBackup",false))return Lang.t("No hay copia de seguridad.");
   String original=prefs.getBoolean("backupExists",false)?prefs.getString("backup",""):null;
   String result=Bridge.require().restoreConfig(original);
   prefs.edit().remove("before").remove("hasBackup").remove("backupExists").remove("backup").apply();
   return result;
  });
 }

 private void requestRobloxOrientation(){
  if(RobloxOrientationService.Mode.selected(prefs)==RobloxOrientationService.Mode.ORIGINAL)return;
  if(isTooHot()){message(Lang.t("Deja enfriar el teléfono primero."));return;}
  if(!Settings.canDrawOverlays(this)||!Bridge.serviceIsAlive()){
   message(Lang.t("Conecta Shizuku y permite la superposición para solicitar la orientación."));
   return;
  }
  try{startForegroundService(new Intent(this,RobloxOrientationService.class));}
  catch(RuntimeException unavailable){message(Lang.t("No se pudo comprobar la orientación de Roblox."));}
 }

 private void openRoblox(){
  stopPreview();
  Intent launch=getPackageManager().getLaunchIntentForPackage("com.roblox.client");
  if(launch==null){message(Lang.t("Roblox no está instalado."));return;}
  boolean menuEnabled=prefs.getBoolean("music",false);
  boolean transitionEnabled=prefs.getBoolean("transitionEnabled",false);
  boolean hasMenu=menuEnabled && prefs.contains("song");
  boolean hasTransition=transitionEnabled && !ClipPlayer.transitionSource(prefs).isEmpty();
  if(hasMenu || hasTransition)startMusicService();
  else if(menuEnabled || transitionEnabled)message(Lang.t("Importa un audio primero."));
  requestRobloxOrientation();
  startActivity(launch);
 }
 private void startMonitor(int seconds){
 if(MonitorService.active){message(Lang.t("Detén el monitor primero"));return;}
 if(GameMode.pending(this)){message(Lang.t("Restaura el modo anterior"));return;}
 if(!Bridge.serviceIsAlive()){message(Lang.t("Conecta Shizuku primero."));return;}Float t=battery(this);if(t!=null&&t>=45){message(Lang.t("Deja enfriar el teléfono primero."));return;}if(!Settings.canDrawOverlays(this)){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));message(Lang.t("Activa el permiso de superposición y vuelve a tocar el botón."));return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8);message(Lang.t("Concede notificaciones y vuelve a activar el monitor."));return;}startForegroundService(new Intent(this,MonitorService.class).putExtra("seconds",seconds));message(Lang.t("Monitor activado. Abre Roblox."));}
 @Override protected void onDestroy(){h.removeCallbacks(ticker);Shizuku.removeRequestPermissionResultListener(permission);Shizuku.removeBinderReceivedListener(binder);Shizuku.removeBinderDeadListener(dead);worker.shutdown();super.onDestroy();}
}
