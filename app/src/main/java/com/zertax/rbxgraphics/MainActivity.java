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
 private TextView status,temperature,grassLabel,feedback; private Spinner api,msaa,texture,lod; private SeekBar grass; private Switch grassOverride,gray;
 private boolean busy; private android.content.SharedPreferences prefs;
 private final Shizuku.OnRequestPermissionResultListener permission=(r,g)->{if(r==4){if(g==PackageManager.PERMISSION_GRANTED)connect();else message(Lang.t("Permiso rechazado."));}};
 private final Shizuku.OnBinderReceivedListener binder=()->{connect();};
 private final Shizuku.OnBinderDeadListener dead=()->{Bridge.dead();updateStatus();};
 private final Runnable ticker=new Runnable(){public void run(){updateStatus();h.postDelayed(this,1500);}};
 static int dp(Context c,float x){return (int)(x*c.getResources().getDisplayMetrics().density+.5f);}
 int d(float x){return dp(this,x);}
 static GradientDrawable rounded(int c,int radius){GradientDrawable b=new GradientDrawable();b.setColor(c);b.setCornerRadius(radius);return b;}
 static Float battery(Context c){Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));if(i==null||!i.hasExtra(BatteryManager.EXTRA_TEMPERATURE))return null;int v=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1000);return v<=-1000?null:v/10f;}
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("settings",MODE_PRIVATE);Lang.init(this);shortcut=new HomeShortcut(this,prefs);build();Shizuku.addRequestPermissionResultListener(permission);Shizuku.addBinderReceivedListenerSticky(binder);Shizuku.addBinderDeadListener(dead);h.post(ticker);
  if(b==null && (getIntent().getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)==0 && shortcut.requested(getIntent())){
   setIntent(new Intent());
   h.post(()->quickStart(24));
  }
 }
 private TextView txt(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 private TextView heading(String s,int size){TextView t=txt(s,size,INK);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private LinearLayout vertical(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
 private LinearLayout card(LinearLayout root,String title,String desc){LinearLayout c=vertical();c.setPadding(d(17),d(15),d(17),d(15));c.setBackground(rounded(CARD,d(18)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=d(12);root.addView(c,p);c.addView(heading(title,18));TextView subt=txt(desc,13,MUTED);subt.setPadding(0,d(5),0,d(8));c.addView(subt);return c;}
 private Button button(String text,Runnable click){Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextColor(INK);b.setTextSize(14);b.setOnClickListener(v->click.run());return b;}
 private Spinner spinner(LinearLayout c,String label,String... choices){c.addView(txt(label,14,INK));Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices);s.setAdapter(a);c.addView(s,new LinearLayout.LayoutParams(-1,d(49)));return s;}
 private Switch sw(LinearLayout c,String label){Switch s=new Switch(this);s.setText(label);s.setTextColor(INK);s.setPadding(0,d(7),0,d(7));c.addView(s);return s;}
 private TextView songLabel;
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
   if(!on)stopMusic();
  });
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
  editor.addView(txt(Lang.t("Desactiva el reinicio para continuar desde la pausa. Los cambios se guardan automáticamente."),13,MUTED));
  previewButton=button(Lang.t("Vista previa"),this::togglePreview);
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
  return ("volume".equals(key)||"reducedPercent".equals(key))?v+" %":String.format(java.util.Locale.getDefault(),"%.1f s",v/10f);
 }
 private void togglePreview(){
  if(preview!=null){fadePreview();return;}
  if(!prefs.contains("song")){message(Lang.t("Importa un audio primero."));return;}
  stopMusic();
  previewButton.setText(Lang.t("Detener vista previa"));
  ClipPlayer current=preview=new ClipPlayer(this,prefs,this::stopPreview,this::stopPreview);
  current.prepare();
  current.play();
 }
 private void fadePreview(){
  if(preview==null)return;
  previewButton.setText(Lang.t("Bajando volumen…"));
  previewButton.setEnabled(false);
  preview.finish(this::stopPreview);
 }
 private void stopPreview(){
  if(preview==null)return;
  preview.release();
  preview=null;
  previewButton.setEnabled(true);
  previewButton.setText(Lang.t("Vista previa"));
 }
 @Override protected void onStop(){shortcut.stop();stopPreview();super.onStop();}
 private void stopMusic(){fadePreview();MusicService.requestStop();}
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if((request==HomeShortcut.IMAGE||request==HomeShortcut.AUDIO)&&result==RESULT_OK&&data!=null&&data.getData()!=null){
   try{shortcut.select(request==HomeShortcut.IMAGE?HomeShortcut.ICON:HomeShortcut.SOUND,data.getData());shortcutState();}
   catch(RuntimeException e){message(Lang.t("No se pudo abrir el archivo."));}
   return;
  }
  if(request==77 && result==RESULT_OK && data!=null && data.getData()!=null){export(data.getData());return;}
  if(request!=76||result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  try{
   if(!"content".equals(uri.getScheme()))throw new SecurityException();
   getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
  }catch(SecurityException e){message(Lang.t("No se pudo conservar acceso al audio."));return;}
  String old=prefs.getString("song",null);
  stopMusic();
  if(!uri.toString().equals(old)){
   fromField.setText("0");
   toField.setText("0");
  }
  prefs.edit().putString("song",uri.toString()).apply();
  songLabel.setText(Lang.t("Audio seleccionado"));
  if(old!=null&&!old.equals(uri.toString())&&!old.equals(prefs.getString(HomeShortcut.SOUND,null)))try{
   getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);
  }catch(SecurityException ignored){}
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
  if(!prefs.contains("api")){message(Lang.t("Primero aplica un perfil en RbxGraphics."));return;}
  if(MonitorService.active){message(Lang.t("Detén el monitor primero"));return;}
  if(GameMode.pending(this)){message(Lang.t("Restaura el modo anterior"));return;}
  if(getPackageManager().getLaunchIntentForPackage("com.roblox.client")==null){message(Lang.t("Roblox no está instalado."));return;}
  if(Bridge.remote==null){
   connect();
   if(retries>0)h.postDelayed(()->quickStart(retries-1),250);
   else message(Lang.t("Conecta Shizuku primero."));
   return;
  }
  apply(true);
 }
 private volatile boolean resumed;
 @Override protected void onPause(){resumed=false;super.onPause();}
 private LinearLayout history;
 private void benchmarkCard(LinearLayout root){
  LinearLayout c=card(root,"Benchmark",Lang.t("Abre una experiencia y toca el contador para iniciar o pausar. Se omiten las cargas detectadas."));
  Spinner duration=spinner(c,Lang.t("Duración"),"30 s","60 s","120 s");
  Switch standard=sw(c,Lang.t("Sin límite adicional · modo estándar"));
  c.addView(txt(Lang.t("Temporal para Roblox. No eleva los límites del juego o del dispositivo."),13,MUTED));
  c.addView(button(Lang.t("Iniciar prueba"),()->startMonitor(30<<duration.getSelectedItemPosition(),standard.isChecked())));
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
 private void build(){
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);LinearLayout root=vertical();root.setPadding(d(18),d(20),d(18),d(20));scroll.addView(root);setContentView(scroll);
  TextView kicker=txt("ZERTAX  /  LABS  •  0.1.7 ALPHA",11,MINT);kicker.setLetterSpacing(.12f);root.addView(kicker);root.addView(heading("RbxGraphics",32));root.addView(txt(Lang.t("Control gráfico y métricas de Roblox · Android"),14,MUTED));
  language(root);
  LinearLayout connection=card(root,Lang.t("Conexión al dispositivo"),Lang.t("Permiso ADB mediante Shizuku. No modifica el APK."));status=txt(Lang.t("Esperando Shizuku…"),15,MINT);connection.addView(status);temperature=txt(Lang.t("Batería: —"),15,MUTED);connection.addView(temperature);connection.addView(button(Lang.t("Conectar / autorizar Shizuku"),this::authorize));
  benchmarkCard(root);
  shortcutCard(root);
  LinearLayout profiles=card(root,Lang.t("Perfiles"),Lang.t("Puntos de partida; puedes cambiar cualquier ajuste antes de aplicar."));LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);String[] names={Lang.t("Rendimiento"),Lang.t("Equilibrado"),Lang.t("Original")};for(int i=0;i<3;i++){final int k=i;Button b=button(names[i],()->profile(k));b.setTextSize(11);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));}profiles.addView(row);
  LinearLayout render=card(root,Lang.t("Motor de renderizado"),Lang.t("OpenGL ES comprobado en Moto G54. Vulkan también fue la opción automática."));api=spinner(render,Lang.t("API gráfica"),Lang.t("Automático"),"Vulkan","OpenGL ES");
  LinearLayout env=card(root,Lang.t("Entorno"),Lang.t("Césped comprobado en el Moto G54. Con 0 se ocultó el césped del terreno."));grassOverride=sw(env,Lang.t("Personalizar distancia del césped"));grassLabel=txt("40 studs",16,MINT);env.addView(grassLabel);grass=new SeekBar(this);grass.setMax(300);grass.setProgress(40);env.addView(grass);grass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean from){grassLabel.setText(p+" studs");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});grassOverride.setOnCheckedChangeListener((b,v)->grass.setEnabled(v));gray=sw(env,Lang.t("Cielo gris"));
  LinearLayout exp=card(root,Lang.t("Laboratorio · experimental"),Lang.t("Texturas y MSAA sin confirmar. Materiales, sombras y posprocesamiento sin control directo permitido."));msaa=spinner(exp,Lang.t("Antialiasing solicitado"),Lang.t("Original"),"1x","2x","4x","8x");texture=spinner(exp,Lang.t("Texturas solicitadas"),Lang.t("Original"),Lang.t("0 · Baja"),"1","2",Lang.t("3 · Alta"));
  LinearLayout geometry=card(root,Lang.t("Calidad geométrica (LOD)"),Lang.t("Efecto desconocido en Android. Solo afecta a geometría CSG compatible. Los valores propuestos necesitan pruebas en Android."));lod=spinner(geometry,Lang.t("Detalle de geometría"),Lang.t("Original"),Lang.t("Reducción moderada"),Lang.t("Reducción alta"));
  card(root,Lang.t("Límite de FPS"),Lang.t("Usa el selector de Roblox. La clave de FPS no figura en la lista permitida."));
  LinearLayout monitor=card(root,Lang.t("Monitor en directo"),Lang.t("FPS sobre el juego. Arrastra para mover el contador; ocúltalo o detenlo desde la notificación. Pausa preventiva a 45 °C de batería."));monitor.addView(button(Lang.t("Activar contador flotante"),()->startMonitor(0,false)));monitor.addView(button(Lang.t("Detener contador"),()->stopService(new Intent(this,MonitorService.class))));monitor.addView(button(Lang.t("Consultar API real de Roblox"),()->job(()->new GraphicsReport(getAssets().open("graphics.rules")).diagnostic(Bridge.graphicsLog()).split("\n")[0])));
  LinearLayout diagnostics=card(root,Lang.t("Diagnóstico gráfico avanzado"),
      Lang.t("Datos de Logcat. El nivel interno puede llegar con retraso y no equivale al selector manual. El porcentaje se calcula por píxeles. Sin evidencia aparece «Desconocido»."));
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
  musicCard(root);
  LinearLayout actions=card(root,Lang.t("Aplicar ajustes"),Lang.t("Guarda el JSON y cierra Roblox. Se conserva una copia de la configuración anterior al primer cambio."));Button apply=button(Lang.t("Aplicar y cerrar Roblox"),()->new AlertDialog.Builder(this).setTitle(Lang.t("Aplicar configuración")).setMessage(Lang.t("Se cerrará Roblox y se reemplazará su JSON de pruebas. Guarda tu partida primero.")).setNegativeButton(Lang.t("Cancelar"),null).setPositiveButton(Lang.t("Aplicar"),(a,b)->apply(false)).show());apply.setBackground(rounded(0xff237d62,d(12)));actions.addView(apply);actions.addView(button(Lang.t("Abrir Roblox"),this::openRoblox));actions.addView(button(Lang.t("Restaurar copia original"),()->new AlertDialog.Builder(this).setTitle(Lang.t("Restaurar")).setMessage(Lang.t("Se restaurará el archivo anterior y se cerrará Roblox.")).setNegativeButton(Lang.t("Cancelar"),null).setPositiveButton(Lang.t("Restaurar"),(a,b)->restore()).show()));feedback=txt(Lang.t("Cambios manuales: ninguno."),13,MUTED);actions.addView(feedback);root.addView(txt(Lang.t("No afiliado a Roblox Corporation. No incluye inyección, ejecutores ni bypass. FPS experimental."),12,MUTED));
  api.setSelection(prefs.getInt("api",0));grassOverride.setChecked(prefs.getBoolean("grassEnabled",false));grass.setEnabled(grassOverride.isChecked());grass.setProgress(prefs.getInt("grass",40));gray.setChecked(prefs.getBoolean("gray",false));msaa.setSelection(prefs.getInt("msaa",0));texture.setSelection(prefs.getInt("texture",0));lod.setSelection(prefs.getInt("lod",0));
 }
 private void profile(int p){api.setSelection(p==2?0:1);grassOverride.setChecked(p!=2);grass.setProgress(p==0?0:40);gray.setChecked(p==0);msaa.setSelection(0);texture.setSelection(0);lod.setSelection(0);message(Lang.t("Perfil listo. Aplica para guardar los cambios."));}
 private void updateStatus(){if(status==null)return;boolean ready=Bridge.remote!=null;status.setText(ready?Lang.t("●  Shizuku conectado"):Shizuku.pingBinder()?Lang.t("○  Autoriza o conecta Shizuku"):Lang.t("○  Shizuku no está iniciado"));status.setTextColor(ready?MINT:MUTED);Float v=battery(this);temperature.setText(v==null?Lang.t("Batería: sin lectura"):String.format(java.util.Locale.getDefault(),Lang.t("Batería: %.1f °C%s"),v,v>=45?Lang.t(" · Pausa recomendada"):""));temperature.setTextColor(v!=null&&v>=45?0xffffa075:MUTED);}
 private void message(String s){if(feedback!=null)feedback.setText(s);Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 private void connect(){try{Bridge.connect();}catch(Exception e){message(e.getMessage());}updateStatus();}
 private void authorize(){try{if(!Shizuku.pingBinder()){message(Lang.t("Abre Shizuku e inicia el servicio con depuración inalámbrica."));return;}if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){if(Shizuku.shouldShowRequestPermissionRationale()){message(Lang.t("Autoriza RbxGraphics desde Shizuku."));return;}Shizuku.requestPermission(4);}else connect();}catch(Exception e){message(e.toString());}}
 interface Work{String run()throws Exception;}
 private void job(Work work){if(busy){message(Lang.t("Espera la operación anterior."));return;}busy=true;feedback.setText(Lang.t("Trabajando…"));worker.execute(()->{String r;try{r=work.run();}catch(Exception e){r="Error: "+e.getMessage();}String finalR=r;runOnUiThread(()->{busy=false;message(Lang.report(finalR));});});}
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
 private void apply(boolean quick){
  if(busy){message(Lang.t("Espera la operación anterior."));return;}
  Float t=battery(this);
  if(t!=null&&t>=45){message(Lang.t("Batería caliente. Deja enfriar el teléfono antes de aplicar."));return;}
  if(!quick)saveProfile();
  int a=prefs.getInt("api",0),g=prefs.getBoolean("grassEnabled",false)?prefs.getInt("grass",40):-1;
  int m=prefs.getInt("msaa",0),x=prefs.getInt("texture",0),l=prefs.getInt("lod",0);
  boolean sky=prefs.getBoolean("gray",false);
  String[] names={"auto","vulkan","opengl"};
  int[] samples={0,1,2,4,8};
  job(()->{
   IGraphicsService s=Bridge.require();
   if(!prefs.getBoolean("hasBackup",false)){
    String original=s.readConfig();
    if(!prefs.edit().putBoolean("hasBackup",true).putBoolean("backupExists",original!=null)
        .putString("backup",original==null?"":original).commit())
     throw new IllegalStateException(Lang.t("No se pudo guardar la copia"));
   }
   String before=quick?null:captureBefore();
   Float now=battery(this);
   if(now!=null&&now>=45)return Lang.t("Batería caliente. Aplicación cancelada.");
   if(quick && (!resumed||isFinishing()||isDestroyed()))return Lang.t("Cancelar");
   String saved=s.applyConfig(names[a],g<0?-1:g/2,g,sky,samples[m],x-1,0,l);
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
 private void restore(){job(()->{if(!prefs.getBoolean("hasBackup",false))return Lang.t("No hay copia de seguridad.");String original=prefs.getBoolean("backupExists",false)?prefs.getString("backup",""):null;String s=Bridge.require().restoreConfig(original);prefs.edit().remove("before").remove("hasBackup").remove("backupExists").remove("backup").apply();return s;});}
 private void openRoblox(){stopPreview();Intent i=getPackageManager().getLaunchIntentForPackage("com.roblox.client");if(i==null){message(Lang.t("Roblox no está instalado."));return;}if(prefs.getBoolean("music",false)){if(prefs.contains("song"))try{startForegroundService(new Intent(this,MusicService.class));}catch(RuntimeException e){message(Lang.t("No se pudo iniciar la música."));}else message(Lang.t("Importa un audio primero."));}startActivity(i);}
 private void startMonitor(int seconds,boolean standard){
 if(MonitorService.active){message(Lang.t("Detén el monitor primero"));return;}
 if(GameMode.pending(this)){message(Lang.t("Restaura el modo anterior"));return;}
 if(Bridge.remote==null){message(Lang.t("Conecta Shizuku primero."));return;}Float t=battery(this);if(t!=null&&t>=45){message(Lang.t("Deja enfriar el teléfono primero."));return;}if(!Settings.canDrawOverlays(this)){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));message(Lang.t("Activa el permiso de superposición y vuelve a tocar el botón."));return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8);message(Lang.t("Concede notificaciones y vuelve a activar el monitor."));return;}startForegroundService(new Intent(this,MonitorService.class).putExtra("seconds",seconds).putExtra("standard",standard));message(Lang.t("Monitor activado. Abre Roblox."));}
 @Override protected void onDestroy(){h.removeCallbacks(ticker);Shizuku.removeRequestPermissionResultListener(permission);Shizuku.removeBinderReceivedListener(binder);Shizuku.removeBinderDeadListener(dead);worker.shutdown();super.onDestroy();}
}
