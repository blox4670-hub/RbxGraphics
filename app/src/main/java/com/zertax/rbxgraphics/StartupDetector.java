package com.zertax.rbxgraphics;

import java.util.regex.Pattern;

/** One instance per launch. Never infer gameplay from FPS or physical rotation. */
final class StartupDetector {
    enum Action { WAIT, PLAY, FADE, PAUSE, UNKNOWN, STOP }
    private String pid;
    private boolean inGame;
    private long menuSince = -1;
    private int failures;

    private static final Pattern RESUMED = Pattern.compile(
        "(?m)^\\s*(?:topResumedActivity|mResumedActivity|ResumedActivity)[:= ]+ActivityRecord\\{[^\\n]*? u\\d+ ([^/ ]+)/");
    private static final Pattern APP_PROCESS = Pattern.compile(
        "(?m)app=ProcessRecord\\{[^\\n]*? (\\d+):com\\.roblox\\.client/");

    static String foreground(String activities) {
        java.util.regex.Matcher top = RESUMED.matcher(activities);
        if (!top.find()) return "UNKNOWN";
        if (!"com.roblox.client".equals(top.group(1))) return "AWAY";
        java.util.regex.Matcher app = APP_PROCESS.matcher(activities);
        return app.find() ? app.group(1) : "UNKNOWN";
    }

    static String signal(String logs, String pid) {
        String state = "OPEN";
        boolean leave = false, portrait = false;
        Pattern own = Pattern.compile("^\\S+\\s+\\S+\\s+" + Pattern.quote(pid) + "\\s+\\d+\\s+\\w\\s+");
        for (String line : logs.split("\\n")) {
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
                continue;
            }
            if (!own.matcher(line).find()) continue;
            if (line.contains("wm_on_create_called:") && line.contains("com.roblox.client.ActivityNativeMain")) {
                state = "OPEN";
                portrait = leave = false;
                continue;
            }
            if (!line.contains("Roblox ") && !line.contains("Roblox:")) continue;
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
        return leave && portrait ? "MENU" : state;
    }

    int pollDelay() {
        return menuSince >= 0 ? 250 : 900;
    }

    Action update(String sample, long elapsed) {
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
            return signal.equals("LOADING") ? Action.FADE : Action.PAUSE;
        }
        // A short app-shell transition can also occur between experiences.
        if (inGame && (signal.equals("MENU") || signal.equals("RETURN"))) {
            if (menuSince < 0) menuSince = elapsed;
            if (elapsed-menuSince >= (signal.equals("MENU") ? 200 : 650)) {
                inGame=false;
                menuSince=-1;
            }
        } else menuSince = -1;
        return inGame ? Action.PAUSE : Action.PLAY;
    }
}
