package com.zertax.rbxgraphics;

import java.util.regex.Pattern;

/** One instance per launch. Never infer gameplay from FPS or physical rotation. */
final class StartupDetector {
    enum Action { WAIT, PLAY, REDUCE, FADE, PAUSE, UNKNOWN, STOP }
    private String pid;
    private boolean inGame, confirmed;
    private int activeSamples, quietSamples;
    private boolean reduced;
    private int loadingPolls;

    // Keep Logcat at its usual cadence. After the first four observations,
    // sample audio only once every three polls. Skips are not negative evidence.
    boolean pollAudio(String sample,boolean enabled) {
        if(!needsAudio(sample,enabled)){
            loadingPolls=0;
            return false;
        }
        int count=loadingPolls++;
        return count<4 || count%3==0;
    }

    boolean needsAudio(String sample,boolean enabled) {
        return enabled && !confirmed && sample.matches("[0-9]+ LOADING");
    }

    Action music(String sample,long elapsed,boolean enabled,Boolean active) {
        Action action=update(sample,elapsed);
        if(enabled && !confirmed && action==Action.PAUSE && (sample.endsWith(" RETURN") || sample.endsWith(" MENU")))
            return reduced?Action.REDUCE:Action.PLAY;
        if(!enabled || action!=Action.FADE || confirmed){
            activeSamples=quietSamples=0;
            reduced=false;
            return action;
        }
        // A sound by itself never changes the detector state. Require two
        // consecutive observations in the loading state, in both directions.
        if(active==null)return reduced?Action.REDUCE:Action.PLAY;
        if(active){
            quietSamples=0;
            if(++activeSamples>=2)reduced=true;
        }else{
            activeSamples=0;
            if(++quietSamples>=2)reduced=false;
        }
        return reduced?Action.REDUCE:Action.PLAY;
    }
    private long menuSince = -1;
    private int failures;

    private static final Pattern RESUMED = Pattern.compile(
        "(?m)^\\s*(?:topResumedActivity|mResumedActivity|ResumedActivity)[:= ]+ActivityRecord\\{[^\\n]*? u\\d+ ([^/ ]+)/");
    private static final Pattern APP_PROCESS = Pattern.compile(
        "(?m)app=ProcessRecord\\{[^\\n]*? (\\d+):com\\.roblox\\.client/");
    private static final Pattern PLAYBACK_SAMPLE = Pattern.compile("(\\d+) (?:OPEN|MENU|LOADING|GAME|TRANSFER|RETURN)");

    static String pidOf(String sample) {
        java.util.regex.Matcher match = PLAYBACK_SAMPLE.matcher(sample);
        return match.matches() ? match.group(1) : null;
    }

    static String foreground(String activities) {
        java.util.regex.Matcher top = RESUMED.matcher(activities);
        if (!top.find()) return "UNKNOWN";
        if (!"com.roblox.client".equals(top.group(1))) return "AWAY";
        java.util.regex.Matcher app = APP_PROCESS.matcher(activities);
        return app.find() ? app.group(1) : "UNKNOWN";
    }

    static String signal(String logs, String pid) {
        Events events=new Events(pid);
        for(String line:logs.split("\n"))events.accept(line);
        return events.state();
    }

    // Retain only state, not messages or identifiers from the log.
    static final class Events {
        private String state="OPEN";
        private boolean leave,portrait;
        private final Pattern own;
        Events(String pid){
            own=Pattern.compile("^\\s*\\S+\\s+\\S+\\s+"+Pattern.quote(pid)+"\\s+\\d+\\s+\\w\\s+");
        }
        synchronized void accept(String line){
            if (line.contains("wm_set_requested_orientation:") &&
                    line.contains(",com.roblox.client/.ActivityNativeMain]")) {
                // The G54 requests SENSOR_LANDSCAPE on entry. Portrait alone is ambiguous.
                if (line.contains("[6,") || line.contains("[2,")) {
                    portrait = leave = false;
                    if (!state.equals("GAME") && !state.equals("TRANSFER")) state = "LOADING";
                } else if (line.contains("[7,")) {
                    portrait = true;
                    // A connected game may itself request portrait mode.
                    if (state.equals("LOADING")) state = "RETURN";
                }
                return;
            }
            if (!own.matcher(line).find()) return;
            if (line.contains("wm_on_create_called:") && line.contains("com.roblox.client.ActivityNativeMain")) {
                state = "OPEN";
                portrait = leave = false;
                return;
            }
            if (!line.contains("Roblox ") && !line.contains("Roblox:")) return;
            if (line.contains("GameJoinUtil::joinGamePostSuccess") ||
                    line.contains("Successfully joined game") || line.contains("Connection accepted from")) {
                state = "GAME";
                portrait = leave = false;
            }
            else if (line.contains("Teleporting to") || line.contains("TeleportStarted")
                    || line.contains("startTeleport")) {
                state = "TRANSFER";
                portrait = leave = false;
            } else if (line.contains("Joining game '") || line.contains("GameJoinUtil::joinGame request")
                    || line.contains("startGameWithJoinScript")) {
                if (!state.equals("TRANSFER")) state = "LOADING";
                portrait = leave = false;
            } else if (line.contains("leaveUGCGame") || line.contains("returnToAppShell")) {
                leave = true;
            }
        }
        synchronized String state(){return leave && portrait ? "MENU" : state;}
    }

    private int nextDelay=900;

    int pollDelay() { return nextDelay; }
    boolean pendingReturn(){return menuSince>=0;}
    boolean atMenu(){return pid!=null && !inGame;}

    /** Arm only from a known menu, and spend the cue on the first entry signal. */
    static final class Transition {
        enum Decision { NORMAL, START, KEEP }
        private boolean armed, entering;

        void disarm(){armed=entering=false;}

        Decision observe(String sample, boolean atMenu) {
            int separator=sample.indexOf(' ');
            String signal=separator<0?"":sample.substring(separator+1);
            if (atMenu && (signal.equals("OPEN") || signal.equals("MENU") || signal.equals("RETURN"))) {
                armed=true;
                entering=false;
                return Decision.NORMAL;
            }
            if (signal.equals("LOADING") || signal.equals("GAME")) {
                if (armed) {
                    armed=false;
                    entering=true;
                    return Decision.START;
                }
                return entering?Decision.KEEP:Decision.NORMAL;
            }
            if (signal.equals("TRANSFER")) armed=false;
            entering=false;
            return Decision.NORMAL;
        }
    }

    Action update(String sample, long elapsed) {
        nextDelay=900;
        if (sample.equals("AWAY") && pid != null) return Action.STOP;
        int split = sample.indexOf(' ');
        if (split < 1) {
            menuSince = -1;
            if (pid == null) return elapsed >= 12000 ? Action.STOP : Action.WAIT;
            return ++failures >= 3 ? Action.STOP : Action.UNKNOWN;
        }
        failures = 0;
        String current = sample.substring(0,split);
        if (pid != null && !pid.equals(current)) return Action.STOP;
        pid = current;
        String signal = sample.substring(split+1);
        if (signal.equals("LOADING") || signal.equals("GAME") || signal.equals("TRANSFER")) {
            menuSince = -1;
            inGame = true;
            if(!signal.equals("LOADING"))confirmed=true;
            return confirmed ? Action.PAUSE : Action.FADE;
        }
        // A short app-shell transition can also occur between experiences.
        if (inGame && (signal.equals("MENU") || (!confirmed && signal.equals("RETURN")))) {
            if (menuSince < 0) menuSince = elapsed;
            long remaining=(signal.equals("MENU") ? 200 : 650)-(elapsed-menuSince);
            if (remaining<=0) {
                inGame=false;
                confirmed=false;
                menuSince=-1;
            }else nextDelay=(int)Math.min(250,remaining);
        } else menuSince = -1;
        return inGame ? Action.PAUSE : Action.PLAY;
    }
}
