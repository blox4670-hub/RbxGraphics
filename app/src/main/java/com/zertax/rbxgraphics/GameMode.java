package com.zertax.rbxgraphics;

import android.content.Context;
import android.content.SharedPreferences;

final class GameMode {
    private static final String KEY="savedGameMode";
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("settings",0);
    }
    static boolean pending(Context c){return prefs(c).contains(KEY);}

    // The only change is selecting an existing mode. Never rewrite custom
    // interventions, device_config, display refresh rates or game preferences.
    static synchronized void standard(Context c) throws Exception {
        if(pending(c))throw new IllegalStateException(Lang.t("Restaura el modo anterior"));
        IGraphicsService service=Bridge.require();
        String mode=service.gameMode();
        if(mode.equals("standard"))return;
        if(!prefs(c).edit().putString(KEY,mode).commit())throw new IllegalStateException();
        service.selectMode(mode,"standard");
    }
    static synchronized void restore(Context c) throws Exception {
        String old=prefs(c).getString(KEY,null);
        if(old==null)return;
        IGraphicsService service=Bridge.require();
        if(!old.equals(service.gameMode()))service.selectMode("standard",old);
        if(!prefs(c).edit().remove(KEY).commit())throw new IllegalStateException();
    }
}
