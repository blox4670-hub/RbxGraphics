package com.zertax.rbxgraphics;

import static com.zertax.rbxgraphics.StartupDetector.Action.*;

public class StartupDetectorTest {
    static void check(Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(actual+" != "+expected);
    }
    static String sample(String logs) {
        return "1234 "+StartupDetector.signal(logs,"1234");
    }
    private static void transition() {
        StartupDetector.Transition cue=new StartupDetector.Transition();
        var normal=StartupDetector.Transition.Decision.NORMAL;
        var start=StartupDetector.Transition.Decision.START;
        var keep=StartupDetector.Transition.Decision.KEEP;
        check(cue.observe("1234 GAME",false),normal);
        check(cue.observe("1234 OPEN",true),normal);
        check(cue.observe("1234 LOADING",false),start);
        check(cue.observe("1234 LOADING",false),keep);
        check(cue.observe("1234 GAME",false),keep);
        check(cue.observe("1234 TRANSFER",false),normal);
        check(cue.observe("1234 GAME",false),normal);
        check(cue.observe("1234 MENU",false),normal);
        check(cue.observe("1234 MENU",true),normal);
        check(cue.observe("1234 LOADING",false),start);
        check(cue.observe("1234 RETURN",false),normal);
        check(cue.observe("1234 LOADING",false),normal);
        check(cue.observe("1234 RETURN",true),normal);
        check(cue.observe("1234 GAME",false),start);
        check(cue.observe("UNKNOWN",false),normal);
        check(cue.observe("1234 GAME",false),normal);
        check(cue.observe("AWAY",false),normal);
        check(cue.observe("1234 OPEN",true),normal);
        cue.disarm();
        check(cue.observe("1234 GAME",false),normal);
    }

    public static void main(String[] args) {
        transition();
        String activities="  topResumedActivity=ActivityRecord{abc123 u0 com.roblox.client/.ActivityNativeMain t100}\n"
            +"app=ProcessRecord{abc456 1234:com.roblox.client/u0a100}";
        check(StartupDetector.foreground(activities),"1234");
        check(StartupDetector.foreground(activities.replace("client/.", "client.other/.")),"AWAY");
        check(StartupDetector.foreground(""),"UNKNOWN");
        check(StartupDetector.pidOf("4321 OPEN"),"4321");
        check(StartupDetector.pidOf("4321 MENU"),"4321");
        if(StartupDetector.pidOf("AWAY")!=null || StartupDetector.pidOf("4321 UNKNOWN")!=null)
            throw new AssertionError("A new visit requires a usable Roblox signal");

        // Synthetic events matching Android threadtime formatting.
        String create="01-01 10:00:00.000  1234  1234 I wm_on_create_called: [1000,com.roblox.client.ActivityNativeMain,performCreate,72,0]\n";
        String landscape="01-01 10:00:01.000  1010  1011 I wm_set_requested_orientation: [6,com.roblox.client/.ActivityNativeMain]\n";
        String portrait="01-01 10:00:03.000  1010  1011 I wm_set_requested_orientation: [7,com.roblox.client/.ActivityNativeMain]\n";
        String tag="01-01 10:00:02.000  1234  9000 I Roblox  : [FLog::Network] ";
        String join=tag+"Connection accepted from server\n";
        String leave=tag+"returnToAppShell\n";
        StartupDetector d=new StartupDetector();
        check(d.update("AWAY",0),WAIT);
        check(d.update(sample(landscape+create),1000),PLAY);
        check(d.update(sample(create+landscape),2000),FADE);
        check(d.update(sample(create+landscape+join),3000),PAUSE);
        check(d.update(sample(""),4000),PAUSE);
        check(d.update(sample(join+portrait),5000),PAUSE);
        check(d.update(sample(join+leave+portrait),6000),PAUSE);
        check(d.pollDelay(),200);
        check(d.update(sample(join+leave+portrait),6199),PAUSE);
        check(d.pollDelay(),1);
        check(d.update(sample(join+leave+portrait),6200),PLAY);
        check(d.pollDelay(),900);
        check(d.update("AWAY",9000),STOP);
        check(sample(join.replace("1234","4321")),"1234 OPEN");
        check(sample(tag+"Joining game 'a'"),"1234 LOADING");
        check(sample(join),"1234 GAME");
        d=new StartupDetector();
        check(d.update(sample(join),0),PAUSE);
        check(d.update(sample(join),30000),PAUSE);
        check(d.update(sample(join+portrait),3000000),PAUSE);
        check(d.update(sample(join+portrait),3600000),PAUSE);
        check(d.update(sample(join+leave+portrait),3601000),PAUSE);
        String transfer=join+leave+portrait+tag+"TeleportStarted\n";
        check(d.update(sample(transfer),3602000),PAUSE);
        check(d.update(sample(transfer+portrait),3609000),PAUSE);
        check(d.update(sample(transfer+join),3610000),PAUSE);
        check(d.update(sample(transfer+join+leave+portrait),3620000),PAUSE);
        check(d.update(sample(transfer+join+leave+portrait),3623000),PLAY);
        String userOrientation=landscape.replace("[6,", "[2,");
        check(d.update(sample(userOrientation),3630000),FADE);
        check(d.update(sample(userOrientation+portrait),3631000),PAUSE);
        check(d.update(sample(userOrientation+portrait),3631800),PLAY);
        d=new StartupDetector();
        check(d.update("AWAY",12000),STOP);
        check(d.update(sample(""),0),PLAY);
        check(d.update("999 OPEN",1000),STOP);
        check(d.update("UNKNOWN",2000),UNKNOWN);
        check(d.update("UNKNOWN",3000),UNKNOWN);
        check(d.update("UNKNOWN",4000),STOP);
        check(d.update(sample(""),120000),PLAY);
        System.out.println("StartupDetector: OK");
    }
}
