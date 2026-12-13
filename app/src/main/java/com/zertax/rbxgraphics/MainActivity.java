package com.zertax.rbxgraphics;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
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
 private TextView status,temperature,grassLabel,feedback; private Spinner api,msaa,texture,targetFps,lod; private SeekBar grass; private Switch grassOverride,gray;
 private boolean busy; private android.content.SharedPreferences prefs;
 private final Shizuku.OnRequestPermissionResultListener permission=(r,g)->{if(r==4){if(g==PackageManager.PERMISSION_GRANTED)connect();else message("Permiso rechazado.");}};
 private final Shizuku.OnBinderReceivedListener binder=()->{connect();};
 private final Shizuku.OnBinderDeadListener dead=()->{Bridge.dead();updateStatus();};
 private final Runnable ticker=new Runnable(){public void run(){updateStatus();h.postDelayed(this,1500);}};
 static int dp(Context c,float x){return (int)(x*c.getResources().getDisplayMetrics().density+.5f);}
 int d(float x){return dp(this,x);}
 static GradientDrawable rounded(int c,int radius){GradientDrawable b=new GradientDrawable();b.setColor(c);b.setCornerRadius(radius);return b;}
 static Float battery(Context c){Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));if(i==null||!i.hasExtra(BatteryManager.EXTRA_TEMPERATURE))return null;int v=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1000);return v<=-1000?null:v/10f;}
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("settings",MODE_PRIVATE);build();Shizuku.addRequestPermissionResultListener(permission);Shizuku.addBinderReceivedListenerSticky(binder);Shizuku.addBinderDeadListener(dead);h.post(ticker);}
 private TextView txt(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 private TextView heading(String s,int size){TextView t=txt(s,size,INK);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private LinearLayout vertical(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
 private LinearLayout card(LinearLayout root,String title,String desc){LinearLayout c=vertical();c.setPadding(d(17),d(15),d(17),d(15));c.setBackground(rounded(CARD,d(18)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=d(12);root.addView(c,p);c.addView(heading(title,18));TextView subt=txt(desc,13,MUTED);subt.setPadding(0,d(5),0,d(8));c.addView(subt);return c;}
 private Button button(String text,Runnable click){Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextColor(INK);b.setTextSize(14);b.setOnClickListener(v->click.run());return b;}
 private Spinner spinner(LinearLayout c,String label,String... choices){c.addView(txt(label,14,INK));Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices);s.setAdapter(a);c.addView(s,new LinearLayout.LayoutParams(-1,d(49)));return s;}
 private Switch sw(LinearLayout c,String label){Switch s=new Switch(this);s.setText(label);s.setTextColor(INK);s.setPadding(0,d(7),0,d(7));c.addView(s);return s;}
 private TextView songLabel;
 private void musicCard(LinearLayout root){
  LinearLayout c=card(root,"Música de inicio","Requiere Shizuku para detectar la entrada y la salida de Roblox.");
  songLabel=txt(prefs.contains("song")?"Audio seleccionado":"Sin audio",14,MINT);
  c.addView(songLabel);
  c.addView(button("Importar audio local",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
      .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true),76)));
  Switch enabled=sw(c,"Reproducir al abrir");
  enabled.setChecked(prefs.getBoolean("music",false));
  enabled.setOnCheckedChangeListener((v,on)->{
   prefs.edit().putBoolean("music",on).apply();
   if(!on)stopMusic();
  });
  c.addView(button("Detener música",this::stopMusic));
  LinearLayout editor=card(root,"Editar música","Los tiempos se indican en segundos. Deja el fin en 0 para escuchar hasta el final del archivo.");
  fromField=seconds(editor,"Inicio","fromSec");
  toField=seconds(editor,"Fin","toSec");
  slider(editor,"Volumen","volume",100,40);
  slider(editor,"Fundido de entrada","fadeIn",50,10);
  slider(editor,"Fundido de salida","fadeOut",50,10);
  option(editor,"Repetir el fragmento","loopSong",false);
  option(editor,"Reiniciar al volver al menú","restartSong",true);
  editor.addView(txt("Desactiva el reinicio para continuar desde la pausa. Los cambios se guardan automáticamente.",13,MUTED));
  previewButton=button("Vista previa",this::togglePreview);
  editor.addView(previewButton);
 }
 private ClipPlayer preview;
 private Button previewButton;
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
    if(!"volume".equals(key))stopPreview();
    label.setText(title+" · "+unit(key,v));
    prefs.edit().putInt(key,v).apply();
   }
   public void onStartTrackingTouch(SeekBar b){}
   public void onStopTrackingTouch(SeekBar b){}
  });
  c.addView(bar);
 }
 private String unit(String key,int v){
  return "volume".equals(key)?v+" %":String.format(java.util.Locale.getDefault(),"%.1f s",v/10f);
 }
 private void togglePreview(){
  if(preview!=null){fadePreview();return;}
  if(!prefs.contains("song")){message("Importa un audio primero.");return;}
  stopMusic();
  previewButton.setText("Detener vista previa");
  ClipPlayer current=preview=new ClipPlayer(this,prefs,this::stopPreview,this::stopPreview);
  current.prepare();
  current.play();
 }
 private void fadePreview(){
  if(preview==null)return;
  previewButton.setText("Bajando volumen…");
  previewButton.setEnabled(false);
  preview.finish(this::stopPreview);
 }
 private void stopPreview(){
  if(preview==null)return;
  preview.release();
  preview=null;
  previewButton.setEnabled(true);
  previewButton.setText("Vista previa");
 }
 @Override protected void onStop(){stopPreview();super.onStop();}
 private void stopMusic(){fadePreview();MusicService.requestStop();}
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request!=76||result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  try{
   if(!"content".equals(uri.getScheme()))throw new SecurityException();
   getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
  }catch(SecurityException e){message("No se pudo conservar acceso al audio.");return;}
  String old=prefs.getString("song",null);
  stopMusic();
  if(!uri.toString().equals(old)){
   fromField.setText("0");
   toField.setText("0");
  }
  prefs.edit().putString("song",uri.toString()).apply();
  songLabel.setText("Audio seleccionado");
  if(old!=null&&!old.equals(uri.toString()))try{
   getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);
  }catch(SecurityException ignored){}
 }
 private void build(){
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);LinearLayout root=vertical();root.setPadding(d(18),d(20),d(18),d(20));scroll.addView(root);setContentView(scroll);
  TextView kicker=txt("ZERTAX  /  LABS  •  0.1.6 ALPHA",11,MINT);kicker.setLetterSpacing(.12f);root.addView(kicker);root.addView(heading("RbxGraphics",32));root.addView(txt("Control gráfico y métricas de Roblox · Android",14,MUTED));
  LinearLayout connection=card(root,"Conexión al dispositivo","Permiso ADB mediante Shizuku. No modifica el APK.");status=txt("Esperando Shizuku…",15,MINT);connection.addView(status);temperature=txt("Batería: —",15,MUTED);connection.addView(temperature);connection.addView(button("Conectar / autorizar Shizuku",this::authorize));
  LinearLayout profiles=card(root,"Perfiles","Puntos de partida; puedes cambiar cualquier ajuste antes de aplicar.");LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);String[] names={"Rendimiento","Equilibrado","Original"};for(int i=0;i<3;i++){final int k=i;Button b=button(names[i],()->profile(k));b.setTextSize(11);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));}profiles.addView(row);
  LinearLayout render=card(root,"Motor de renderizado","OpenGL ES comprobado en Moto G54. Vulkan también fue la opción automática.");api=spinner(render,"API gráfica","Automático","Vulkan","OpenGL ES");
  LinearLayout env=card(root,"Entorno","Césped comprobado en el Moto G54. Con 0 se ocultó el césped del terreno.");grassOverride=sw(env,"Personalizar distancia del césped");grassLabel=txt("40 studs",16,MINT);env.addView(grassLabel);grass=new SeekBar(this);grass.setMax(300);grass.setProgress(40);env.addView(grass);grass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean from){grassLabel.setText(p+" studs");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});grassOverride.setOnCheckedChangeListener((b,v)->grass.setEnabled(v));gray=sw(env,"Cielo gris");
  LinearLayout exp=card(root,"Laboratorio · experimental","No está confirmado que estos ajustes tengan efecto en Android. No activan HQ shaders.");msaa=spinner(exp,"Antialiasing solicitado","Original","1x","2x","4x","8x");texture=spinner(exp,"Texturas solicitadas","Original","0 · Baja","1","2","3 · Alta");
  LinearLayout geometry=card(root,"Calidad geométrica (LOD)","Efecto desconocido en Android. Solo afecta a geometría CSG compatible. Los valores propuestos necesitan pruebas en Android.");lod=spinner(geometry,"Detalle de geometría","Original","Reducción moderada","Reducción alta");
  LinearLayout fps=card(root,"Límite de FPS · experimental","Efecto desconocido. Roblox puede ignorar este ajuste. No garantiza más FPS. Para probar valores altos, vigila la temperatura; recomendamos Original o 60 FPS.");targetFps=spinner(fps,"Objetivo solicitado","Original","60 FPS","90 FPS","120 FPS");
  LinearLayout monitor=card(root,"Monitor en directo","FPS sobre el juego. Arrastra para mover el contador; ocúltalo o detenlo desde la notificación. Pausa preventiva a 45 °C de batería.");monitor.addView(button("Activar contador flotante",this::startMonitor));monitor.addView(button("Detener contador",()->stopService(new Intent(this,MonitorService.class))));monitor.addView(button("Consultar API real de Roblox",()->job(()->Bridge.require().readRenderer())));
  LinearLayout diagnostics=card(root,"Diagnóstico gráfico avanzado",
      "Datos de Logcat. El nivel interno puede llegar con retraso y no equivale al selector manual. El porcentaje se calcula por píxeles. Sin evidencia aparece «Desconocido».");
  TextView report=txt("Abre Roblox y consulta el registro.",14,MINT);
  report.setTextIsSelectable(true);
  report.setLineSpacing(d(4),1);
  diagnostics.addView(report);
  diagnostics.addView(button("Actualizar diagnóstico",()->{
   if(busy){message("Espera la operación anterior.");return;}
   report.setText("Consultando el proceso y Logcat…");
   job(()->{
    try {
     String log=Bridge.graphicsLog();
     String result;
     try {
      GraphicsReport parser=new GraphicsReport(getAssets().open("graphics.rules"));
      String current=parser.diagnostic(log);
      result=GraphicsReport.compare(prefs.getString("before",null),current)+audit(parser);
     } catch(IllegalStateException e){throw e;}
       catch(Exception e){throw new IllegalStateException("Error de análisis del registro: "+e);}
     runOnUiThread(()->report.setText(result));
     return result.startsWith("Última vista cerrada")?"Se muestra la última vista cerrada.":"Diagnóstico actualizado.";
    } catch(Exception e){
     String error=(e instanceof SecurityException?"Faltan permisos. ":"")
         +(e.getMessage()==null?e.toString():e.getMessage());
     runOnUiThread(()->report.setText(error));
     return error;
    }
   });
  }));
  musicCard(root);
  LinearLayout actions=card(root,"Aplicar ajustes","Guarda el JSON y cierra Roblox. Se conserva una copia de la configuración anterior al primer cambio.");Button apply=button("Aplicar y cerrar Roblox",()->new AlertDialog.Builder(this).setTitle("Aplicar configuración").setMessage("Se cerrará Roblox y se reemplazará su JSON de pruebas. Guarda tu partida primero.").setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(a,b)->apply()).show());apply.setBackground(rounded(0xff237d62,d(12)));actions.addView(apply);actions.addView(button("Abrir Roblox",this::openRoblox));actions.addView(button("Restaurar copia original",()->new AlertDialog.Builder(this).setTitle("Restaurar").setMessage("Se restaurará el archivo anterior y se cerrará Roblox.").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(a,b)->restore()).show()));feedback=txt("Cambios manuales: ninguno.",13,MUTED);actions.addView(feedback);root.addView(txt("No afiliado a Roblox Corporation. No incluye inyección, ejecutores ni bypass. FPS experimental.",12,MUTED));
  api.setSelection(prefs.getInt("api",0));grassOverride.setChecked(prefs.getBoolean("grassEnabled",false));grass.setEnabled(grassOverride.isChecked());grass.setProgress(prefs.getInt("grass",40));gray.setChecked(prefs.getBoolean("gray",false));msaa.setSelection(prefs.getInt("msaa",0));texture.setSelection(prefs.getInt("texture",0));targetFps.setSelection(prefs.getInt("targetFps",0));lod.setSelection(prefs.getInt("lod",0));
 }
 private void profile(int p){api.setSelection(p==2?0:1);grassOverride.setChecked(p!=2);grass.setProgress(p==0?0:40);gray.setChecked(p==0);msaa.setSelection(0);texture.setSelection(0);targetFps.setSelection(0);lod.setSelection(0);message("Perfil listo. Aplica para guardar los cambios.");}
 private void updateStatus(){if(status==null)return;boolean ready=Bridge.remote!=null;status.setText(ready?"●  Shizuku conectado":Shizuku.pingBinder()?"○  Autoriza o conecta Shizuku":"○  Shizuku no está iniciado");status.setTextColor(ready?MINT:MUTED);Float v=battery(this);temperature.setText(v==null?"Batería: sin lectura":String.format(java.util.Locale.getDefault(),"Batería: %.1f °C%s",v,v>=45?" · Pausa recomendada":""));temperature.setTextColor(v!=null&&v>=45?0xffffa075:MUTED);}
 private void message(String s){if(feedback!=null)feedback.setText(s);Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 private void connect(){try{Bridge.connect();}catch(Exception e){message(e.getMessage());}updateStatus();}
 private void authorize(){try{if(!Shizuku.pingBinder()){message("Abre Shizuku e inicia el servicio con depuración inalámbrica.");return;}if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){if(Shizuku.shouldShowRequestPermissionRationale()){message("Autoriza RbxGraphics desde Shizuku.");return;}Shizuku.requestPermission(4);}else connect();}catch(Exception e){message(e.toString());}}
 interface Work{String run()throws Exception;}
 private void job(Work work){if(busy){message("Espera la operación anterior.");return;}busy=true;feedback.setText("Trabajando…");worker.execute(()->{String r;try{r=work.run();}catch(Exception e){r="Error: "+e.getMessage();}String finalR=r;runOnUiThread(()->{busy=false;message(finalR);});});}
 private String audit(GraphicsReport parser){
  try{
   String config=Bridge.require().readConfig();
   if(config==null)return "\n\nSin archivo de ajustes.";
   org.json.JSONObject json=new org.json.JSONObject(config);
   StringBuilder out=new StringBuilder("\n\nFastFlags en disco · coincidir no prueba que Roblox las haya leído.");
   for(java.util.Iterator<String> keys=json.keys();keys.hasNext();){
    String key=keys.next();
    if(!key.matches("D?F(?:Flag|Int)[A-Za-z0-9]{1,80}"))continue;
    String value=json.optString(key);
    if(!value.matches("(?i:true|false)|-?[0-9]{1,10}"))continue;
    out.append("\n").append(key).append(" = ").append(value).append(" · ").append(parser.evidence(key,value));
   }
   if(json.length()==0)out.append("\nSin ajustes.");
   return out.toString();
  }catch(Exception e){return "\n\nNo se pudo comprobar el JSON.";}
 }
 private String captureBefore(){
  try{return new GraphicsReport(getAssets().open("graphics.rules")).diagnostic(Bridge.graphicsLog());}
  catch(Exception unavailable){return null;}
 }
 private void apply(){Float t=battery(this);if(t!=null&&t>=45){message("Batería caliente. Deja enfriar el teléfono antes de aplicar.");return;}int a=api.getSelectedItemPosition(),g=grassOverride.isChecked()?grass.getProgress():-1,m=msaa.getSelectedItemPosition(),x=texture.getSelectedItemPosition();int f=targetFps.getSelectedItemPosition(),l=lod.getSelectedItemPosition();int[] targets={0,60,90,120};boolean sky=gray.isChecked();String[] names={"auto","vulkan","opengl"};int[] samples={0,1,2,4,8};prefs.edit().putInt("api",a).putBoolean("grassEnabled",g>=0).putInt("grass",Math.max(0,g)).putBoolean("gray",sky).putInt("msaa",m).putInt("texture",x).putInt("targetFps",f).putInt("lod",l).apply();job(()->{IGraphicsService s=Bridge.require();if(!prefs.getBoolean("hasBackup",false)){String original=s.readConfig();if(!prefs.edit().putBoolean("hasBackup",true).putBoolean("backupExists",original!=null).putString("backup",original==null?"":original).commit())throw new IllegalStateException("No se pudo guardar la copia");}String before=captureBefore();
 Float now=battery(this);if(now!=null&&now>=45)return "Batería caliente. Aplicación cancelada.";
 String saved=s.applyConfig(names[a],g<0?-1:g/2,g,sky,samples[m],x-1,targets[f],l);
 prefs.edit().putString("before",before).apply();
 return saved+(before==null?" Sin diagnóstico previo.":" Abre la experiencia y actualiza el diagnóstico para comparar.");});}
 private void restore(){job(()->{if(!prefs.getBoolean("hasBackup",false))return "No hay copia de seguridad.";String original=prefs.getBoolean("backupExists",false)?prefs.getString("backup",""):null;String s=Bridge.require().restoreConfig(original);prefs.edit().remove("before").remove("hasBackup").remove("backupExists").remove("backup").apply();return s;});}
 private void openRoblox(){stopPreview();Intent i=getPackageManager().getLaunchIntentForPackage("com.roblox.client");if(i==null){message("Roblox no está instalado.");return;}if(prefs.getBoolean("music",false)){if(prefs.contains("song"))try{startForegroundService(new Intent(this,MusicService.class));}catch(RuntimeException e){message("No se pudo iniciar la música.");}else message("Importa un audio primero.");}startActivity(i);}
 private void startMonitor(){if(Bridge.remote==null){message("Conecta Shizuku primero.");return;}Float t=battery(this);if(t!=null&&t>=45){message("Deja enfriar el teléfono primero.");return;}if(!Settings.canDrawOverlays(this)){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));message("Activa el permiso de superposición y vuelve a tocar el botón.");return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8);message("Concede notificaciones y vuelve a activar el monitor.");return;}startForegroundService(new Intent(this,MonitorService.class));message("Monitor activado. Abre Roblox.");}
 @Override protected void onDestroy(){h.removeCallbacks(ticker);Shizuku.removeRequestPermissionResultListener(permission);Shizuku.removeBinderReceivedListener(binder);Shizuku.removeBinderDeadListener(dead);worker.shutdown();super.onDestroy();}
}
