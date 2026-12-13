package com.zertax.rbxgraphics;

import static com.zertax.rbxgraphics.StartupDetector.Action.*;

public class GameAudioTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        String row="  AudioPlaybackConfiguration piid:17 deviceId:6 type:AAudio u/pid:10033/1234 state:started attr:AudioAttributes: usage=USAGE_GAME content=CONTENT_TYPE_UNKNOWN";
        check(GameAudio.active(row,"1234"));
        check(!GameAudio.active(row,"234"));
        check(!GameAudio.active(row.replace("started","paused"),"1234"));
        check(!GameAudio.active(row.replace("USAGE_GAME","USAGE_NOTIFICATION"),"1234"));
        check(!GameAudio.active("past: "+row,"1234"));
        check(!GameAudio.active(row.replace("started","paused")+"\n"+row.replace("/1234","/5555"),"1234"));
        check(!GameAudio.active("","1234"));
        StartupDetector detector=new StartupDetector();
        for(int i=0;i<10;i++){
            check(!detector.needsAudio("1234 OPEN",true));
            check(detector.music("1234 OPEN",i*900,true,true)==PLAY);
        }
        check(!detector.needsAudio("1234 LOADING",false));
        check(detector.needsAudio("1234 LOADING",true));
        check(detector.music("1234 LOADING",10000,true,true)==PLAY);
        check(detector.music("1234 LOADING",10900,true,false)==PLAY);
        check(detector.music("1234 LOADING",11800,true,true)==PLAY);
        check(detector.music("1234 LOADING",12700,true,true)==REDUCE);
        int queries=0;
        for(int i=0;i<60;i++)if(detector.pollAudio("1234 LOADING",true))queries++;
        check(queries==22);
        check(!detector.pollAudio("1234 OPEN",true));
        check(detector.pollAudio("1234 LOADING",true));
        check(detector.music("1234 LOADING",13000,true,null)==REDUCE);
        check(detector.music("1234 LOADING",13600,true,false)==REDUCE);
        check(detector.music("1234 LOADING",14500,true,false)==PLAY);
        check(detector.music("1234 GAME",15400,true,false)==PAUSE);
        check(!detector.needsAudio("1234 LOADING",true));
        check(detector.music("1234 LOADING",16300,true,true)==PAUSE);
        check(detector.music("1234 RETURN",18300,true,false)==PAUSE);
        check(detector.music("1234 RETURN",20000,true,false)==PAUSE);
        check(detector.music("1234 MENU",20300,true,true)==PAUSE);
        check(detector.music("1234 MENU",20550,true,true)==PLAY);
        check(detector.music("1234 LOADING",21450,false,true)==FADE);
        check(detector.music("1234 TRANSFER",22350,true,true)==PAUSE);
        check(detector.music("1234 OPEN",23250,true,true)==PAUSE);
        GameAudio.Ramp r=new GameAudio.Ramp();
        r.set(20,100);
        check(r.value(100)==1 && Math.abs(r.value(325)-.6f)<.001);
        r.set(20,325);
        check(Math.abs(r.value(550)-.2f)<.001 && !r.changing(550));
        r.set(100,550);
        float middle=r.value(775);
        r.set(0,775);
        check(middle==r.value(775) && middle>.59 && middle<.61);
        check(r.value(1225)==0);
        r.set(100,1225);
        check(r.value(1675)==1);
        System.out.println("GameAudio: OK");
    }
}
