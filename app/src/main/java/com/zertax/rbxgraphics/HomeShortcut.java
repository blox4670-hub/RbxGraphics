package com.zertax.rbxgraphics;

import android.app.Activity;
import android.content.*;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.media.MediaPlayer;
import android.media.AudioManager;
import android.media.AudioFocusRequest;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;

final class HomeShortcut {
    static final int IMAGE=81, AUDIO=82;
    static final String ICON="shortcutIcon", SOUND="shortcutSound";
    private static final String ID="launch_saved", ACTION="com.zertax.rbxgraphics.LAUNCH_SAVED";
    private final Activity host;
    private final SharedPreferences settings;
    private MediaPlayer player;
    private AudioFocusRequest focus;
    private final Handler handler=new Handler(Looper.getMainLooper());

    HomeShortcut(Activity host,SharedPreferences settings){
        this.host=host;
        this.settings=settings;
    }

    boolean requested(Intent intent){
        // An arbitrary caller cannot request a config write through the exported launcher.
        String key=settings.getString("pinKey",null);
        return ACTION.equals(intent.getAction()) && key!=null && key.equals(intent.getStringExtra("pinKey"));
    }

    void choose(int code){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(code==IMAGE?"image/*":"audio/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        host.startActivityForResult(pick,code);
    }

    void select(String key,Uri uri){
        ContentResolver resolver=host.getContentResolver();
        if(uri!=null){
            if(!"content".equals(uri.getScheme()))throw new SecurityException();
            resolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        String old=settings.getString(key,null);
        settings.edit().putString(key,uri==null?null:uri.toString()).apply();
        if(old!=null && !old.equals(settings.getString(key,null)) &&
           !old.equals(settings.getString("song",null)) &&
           !old.equals(settings.getString("transitionSong",null)))try{
            resolver.releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }catch(SecurityException ignored){}
    }

    private Icon icon() throws IOException {
        String source=settings.getString(ICON,null);
        if(source==null)return Icon.createWithResource(host,R.mipmap.ic_launcher);
        Uri uri=Uri.parse(source);
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        try(InputStream in=host.getContentResolver().openInputStream(uri)){
            BitmapFactory.decodeStream(in,null,options);
        }
        options.inJustDecodeBounds=false;
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>512)options.inSampleSize*=2;
        Bitmap bitmap;
        try(InputStream in=host.getContentResolver().openInputStream(uri)){
            bitmap=BitmapFactory.decodeStream(in,null,options);
        }
        if(bitmap==null)throw new IOException();
        return Icon.createWithBitmap(android.media.ThumbnailUtils.extractThumbnail(bitmap,192,192));
    }

    void pin(String name){
        try{
            ShortcutManager manager=host.getSystemService(ShortcutManager.class);
            if(manager==null || !manager.isRequestPinShortcutSupported())throw new IllegalStateException();
            String key=settings.getString("pinKey",null);
            if(key==null)key=UUID.randomUUID().toString();
            Intent launch=new Intent(host,MainActivity.class).setAction(ACTION)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("pinKey",key);
            ShortcutInfo shortcut=new ShortcutInfo.Builder(host,ID)
                .setShortLabel(name.isEmpty()?"RbxGraphics":name).setIcon(icon()).setIntent(launch).build();
            if(!settings.edit().putString("pinKey",key).putString("pinName",name).commit())throw new IOException();
            for(ShortcutInfo old:manager.getPinnedShortcuts())if(ID.equals(old.getId())){
                if(!manager.updateShortcuts(Collections.singletonList(shortcut)))throw new IllegalStateException();
                notice(Lang.t("Acceso directo actualizado"));
                return;
            }
            if(!manager.requestPinShortcut(shortcut,null))throw new IllegalStateException();
        }catch(IOException | RuntimeException e){notice(Lang.t("Revisa el icono y el lanzador de Android."));}
    }

    void notice(String text){Toast.makeText(host,text,Toast.LENGTH_LONG).show();}
    void stop(){
        handler.removeCallbacksAndMessages(null);
        if(player!=null){player.release();player=null;}
        if(focus!=null){
            host.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
            focus=null;
        }
    }
    void play(Runnable next){
        stop();
        String source=settings.getString(SOUND,null);
        if(source==null){next.run();return;}
        AudioManager audio=host.getSystemService(AudioManager.class);
        if(audio.getMode()!=AudioManager.MODE_NORMAL){next.run();return;}
        MediaPlayer current=player=new MediaPlayer();
        Runnable finish=()->{
            if(player!=current)return;
            stop();
            if(!host.isFinishing() && !host.isDestroyed())next.run();
        };
        Runnable fail=()->{
            if(player==current)notice(Lang.t("No se pudo reproducir el audio."));
            finish.run();
        };
        try{
            AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            current.setAudioAttributes(attrs);
            current.setDataSource(host,Uri.parse(source));
            current.setOnCompletionListener(p->finish.run());
            current.setOnErrorListener((p,w,e)->{fail.run();return true;});
            current.setOnPreparedListener(p->{
                if(player!=p)return;
                handler.removeCallbacks(fail);
                focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs).setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(change->{
                        if(change<0 && current==player)finish.run();
                    },handler).build();
                if(audio.getMode()!=AudioManager.MODE_NORMAL ||
                        audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                    finish.run();
                    return;
                }
                p.setVolume(.4f,.4f);
                p.start();
                handler.postDelayed(finish,3000);
            });
            handler.postDelayed(fail,4000);
            current.prepareAsync();
        }catch(IOException | RuntimeException e){fail.run();}
    }
}
