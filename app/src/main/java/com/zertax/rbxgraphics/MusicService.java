package com.zertax.rbxgraphics;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.util.Log;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import rikka.shizuku.Shizuku;

/** User-started foreground service. Between visits it holds no decoder, audio focus or wake lock. */
public final class MusicService extends Service {
    static final String AUTO_DETECT = "autoRobloxMusic";
    private static final int NOTIFICATION_ID = 102;
    private static final int IDLE_POLL_MS = 2_500;
    private static final int EXIT_LIMIT_MS = 5_200;
    private static final String STOP = "stop", DUCK = "duck";
    private static MusicService active;

    private record Visit(String pid, long start, StartupDetector detector, StartupDetector.Transition entry) {
        Visit(String pid, long start) {
            this(pid, start, new StartupDetector(), new StartupDetector.Transition());
        }
    }

    private record Track(String source, int start, int end) {
        static Track selected(SharedPreferences prefs) {
            return new Track(prefs.getString("song", ""), prefs.getInt("fromSec", 0), prefs.getInt("toSec", 0));
        }
    }

    private enum Notice {
        ROBLOX("Esperando el menú de Roblox…"),
        SHIZUKU("Esperando conexión con Shizuku…"),
        AUDIO("Música de Roblox activa");

        final String label;
        Notice(String label) { this.label = label; }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::poll;
    private final Runnable expired = this::stopImmediately;
    private final Runnable exitTick = this::drainExit;
    private final Shizuku.OnBinderReceivedListener binder = Bridge::binderReady;
    private final Shizuku.OnBinderDeadListener dead = Bridge::binderLost;
    private SharedPreferences prefs;
    private ExecutorService worker;
    private PowerManager power;
    private KeyguardManager keyguard;
    private Visit visit;
    private long started;
    private boolean closing, polling, manualDuck, menuEnded, focusBlocked, forPreview, fadingExit, stopAfterExit;
    private long exitDeadline;
    private int sceneLevel = 100;
    private Notice notice;
    private ClipPlayer player;
    private PlaybackFocus focus;
    private TransitionPlayback transition;
    private Track currentTrack, savedTrack;
    private int savedPosition = -1;

    private final BroadcastReceiver screenEvents = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                if (!automatic() || closing) stopImmediately();
                else {
                    main.removeCallbacks(poll);
                    if (visit != null && !polling) visit.entry().disarm();
                    waitFor(Notice.ROBLOX);
                }
            } else schedule(0);
        }
    };

    static boolean running() { return active != null && !active.closing; }

    static void requestStop() {
        if (active != null) active.finishSession();
    }

    static void stopForPreview() {
        if (active == null || active.closing) return;
        if (!active.automatic()) {
            active.stopImmediately();
            return;
        }
        active.forPreview = true;
        active.waitFor(Notice.ROBLOX);
    }

    static void previewEnded() {
        if (active == null || !active.forPreview) return;
        active.forPreview = false;
        active.schedule(0);
    }

    static void audioChanged() {
        if (active == null || active.closing) return;
        active.releaseAudio(false);
        active.menuEnded = active.focusBlocked = false;
        active.schedule(0);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Lang.init(this);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        power = getSystemService(PowerManager.class);
        keyguard = getSystemService(KeyguardManager.class);
        IntentFilter screens = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        screens.addAction(Intent.ACTION_SCREEN_ON);
        screens.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenEvents, screens, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenEvents, screens);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("music", Lang.t("Música de inicio"), NotificationManager.IMPORTANCE_LOW));
        Shizuku.addBinderReceivedListenerSticky(binder);
        Shizuku.addBinderDeadListener(dead);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? STOP : intent.getAction();
        if (STOP.equals(action)) {
            prefs.edit().putBoolean(AUTO_DETECT, false).apply();
            finishSession();
        } else if (DUCK.equals(action)) {
            if (running() && notice == Notice.AUDIO && player != null) {
                manualDuck = !manualDuck;
                syncVolume();
                getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, notification(notice));
            } else if (worker == null && !closing) stopImmediately();
        } else if (worker == null || closing) {
            releaseAudio(false);
            closing = polling = forPreview = false;
            visit = null;
            savedTrack = null;
            menuEnded = focusBlocked = false;
            active = this;
            started = SystemClock.elapsedRealtime();
            notice = null;
            showNotice(Bridge.serviceIsAlive() ? Notice.ROBLOX : Notice.SHIZUKU);
            worker = Executors.newSingleThreadExecutor();
            schedule(0);
        }
        return START_NOT_STICKY;
    }

    private boolean automatic() { return prefs.getBoolean(AUTO_DETECT, false); }

    private boolean tooHot() {
        Float temperature = MainActivity.battery(this);
        return temperature != null && temperature >= 45;
    }

    private boolean hasMenuTrack() {
        return prefs.getBoolean("music", false) && !Track.selected(prefs).source().isEmpty();
    }

    private boolean hasCue() {
        return prefs.getBoolean("transitionEnabled", false) && !ClipPlayer.transitionSource(prefs).isEmpty();
    }

    private void schedule(int delay) {
        main.removeCallbacks(poll);
        if (!closing && !polling && !fadingExit && worker != null && power.isInteractive()) main.postDelayed(poll, delay);
    }

    private boolean screenAvailable() {
        return power.isInteractive() && !keyguard.isKeyguardLocked();
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (notice == Notice.AUDIO) schedule(0);
    }

    private void poll() {
        if (closing || worker == null) return;
        if (tooHot()) {
            Log.i("RbxMusic", "Stopped at battery temperature limit");
            stopImmediately();
            return;
        }
        if (!screenAvailable() || forPreview) {
            if (automatic()) {
                if (visit != null) visit.entry().disarm();
                waitFor(Notice.ROBLOX);
                if (forPreview) schedule(IDLE_POLL_MS);
            } else stopImmediately();
            return;
        }
        if (!Bridge.serviceIsAlive()) Bridge.refresh();
        if (!Bridge.serviceIsAlive() && automatic()) {
            waitFor(Notice.SHIZUKU);
            schedule(IDLE_POLL_MS);
            return;
        }
        Visit previous = visit;
        ExecutorService request = worker;
        polling = true;
        main.postDelayed(expired, 12_000);
        request.execute(() -> readState(previous, request));
    }

    private void readState(Visit previous, ExecutorService request) {
        String sample;
        try {
            sample = Bridge.require().readPlaybackState();
        } catch (Exception unavailable) {
            sample = "UNKNOWN";
        }
        long now = SystemClock.elapsedRealtime();
        String pid = StartupDetector.pidOf(sample);
        Visit observed = pid != null && (previous == null || !pid.equals(previous.pid()))
                ? new Visit(pid, now) : previous;
        if (observed == null || sample.equals("AWAY")) {
            boolean away = sample.equals("AWAY");
            main.post(() -> observationWithoutRoblox(request, away));
            return;
        }
        StartupDetector detector = observed.detector();
        boolean enabled = prefs.getBoolean("autoReduce", false);
        Boolean audible = null;
        if (detector.pollAudio(sample, enabled)) {
            try { audible = Bridge.require().hasGameAudio(pid); }
            catch (Exception ignored) { audible = false; }
        }
        boolean wasPending = detector.pendingReturn();
        StartupDetector.Action action = detector.music(sample, now - observed.start(), enabled, audible);
        if (!wasPending && detector.pendingReturn()) Log.i("RbxMusicTiming", "candidate " + now);
        if (wasPending && !detector.pendingReturn() && action == StartupDetector.Action.PLAY)
            Log.i("RbxMusicTiming", "menu " + now);
        boolean atMenu = detector.atMenu();
        StartupDetector.Transition.Decision decision = observed.entry().observe(sample, atMenu);
        int delay = detector.pollDelay();
        main.post(() -> applyObservation(request, observed, action, decision, atMenu, delay));
    }

    private boolean completedPoll(ExecutorService request) {
        if (closing || worker != request) return false;
        main.removeCallbacks(expired);
        polling = false;
        return true;
    }

    private void observationWithoutRoblox(ExecutorService request, boolean confirmedAway) {
        if (!completedPoll(request)) return;
        if (automatic()) {
            if (confirmedAway && screenAvailable() && !forPreview) away();
            else {
                if (confirmedAway && visit != null) visit.entry().disarm();
                waitFor(Notice.ROBLOX);
            }
            schedule(IDLE_POLL_MS);
        } else if (visit != null || SystemClock.elapsedRealtime() - started >= 12_000) finishSession();
        else schedule(350);
    }

    private void away() {
        if (visit != null) visit.entry().disarm();
        menuEnded = focusBlocked = false;
        beginExit(false);
    }

    private void applyObservation(ExecutorService request, Visit observed, StartupDetector.Action action,
                                  StartupDetector.Transition.Decision decision, boolean atMenu, int delay) {
        if (!completedPoll(request)) return;
        if (forPreview || !screenAvailable()) {
            if (automatic()) {
                observed.entry().disarm();
                waitFor(Notice.ROBLOX);
                visit = observed;
                if (forPreview) schedule(IDLE_POLL_MS);
            } else stopImmediately();
            return;
        }
        if (visit != observed) {
            if (hasPlayingAudio()) {
                away();
                return;
            }
            releaseAudio(true);
            visit = observed;
            menuEnded = focusBlocked = false;
        }
        if (action == StartupDetector.Action.STOP) {
            if (automatic()) {
                waitFor(Notice.ROBLOX);
                schedule(IDLE_POLL_MS);
            } else finishSession();
            return;
        }
        if (tooHot()) {
            stopImmediately();
            return;
        }
        if (focusBlocked) {
            schedule(IDLE_POLL_MS);
            return;
        }
        boolean menu = action == StartupDetector.Action.PLAY || action == StartupDetector.Action.REDUCE;
        if (menu && atMenu && !menuEnded) prepareMenu();
        if (closing) return;

        if (hasCue() && decision == StartupDetector.Transition.Decision.START) {
            prepareTransition();
            if (transition != null) {
                showNotice(Notice.AUDIO);
                transition.start();
            }
            else applyMenuAction(action);
        } else if (hasCue() && decision == StartupDetector.Transition.Decision.KEEP) {
            if (transition == null && player != null) player.silence(true, true);
        } else {
            if (transition != null && (transition.started() || (!menu && action != StartupDetector.Action.WAIT) || !hasCue())) {
                if (!menu && transition.blending() && player != null) player.silence(false, true);
                cancelTransition(menu);
            }
            applyMenuAction(action);
            if (menu && decision == StartupDetector.Transition.Decision.NORMAL && atMenu) prepareTransition();
        }
        if (action == StartupDetector.Action.FADE || action == StartupDetector.Action.PAUSE) menuEnded = false;
        schedule(delay);
    }

    private void prepareMenu() {
        if (player != null || !hasMenuTrack()) return;
        showNotice(Notice.AUDIO);
        if (focus == null) focus = new PlaybackFocus(this);
        currentTrack = Track.selected(prefs);
        int seek = !prefs.getBoolean("restartSong", true) && currentTrack.equals(savedTrack) ? savedPosition : -1;
        player = new ClipPlayer(this, prefs, this::menuFinished, this::menuFailed, false, focus);
        player.enableTiming();
        player.prepareAt(seek);
    }

    private void menuFinished() {
        if (closing) return;
        menuEnded = true;
        savedTrack = null;
        cancelTransition(false);
        dropPlayer(false);
        if (!automatic() && !hasCue()) finishSession();
        else showNotice(Notice.ROBLOX);
    }

    private void menuFailed() {
        if (closing) return;
        focusBlocked = true;
        if (automatic()) {
            waitFor(Notice.ROBLOX);
            schedule(IDLE_POLL_MS);
        }
        else finishSession();
    }

    private void prepareTransition() {
        if (transition != null || !hasCue() || focusBlocked) return;
        if (focus == null) focus = new PlaybackFocus(this);
        transition = new TransitionPlayback(this, prefs, player, focus, () -> {});
        transition.prepare();
    }

    private void applyMenuAction(StartupDetector.Action action) {
        if (player == null) return;
        switch (action) {
            case PLAY, REDUCE -> {
                sceneLevel = action == StartupDetector.Action.REDUCE ? prefs.getInt("reducedPercent", 20) : 100;
                syncVolume();
                player.play();
            }
            case FADE, PAUSE -> player.silence(true, true);
            case UNKNOWN -> player.silence(true, false);
            default -> { }
        }
    }

    private void syncVolume() {
        if (player != null) player.reduce(manualDuck ? prefs.getInt("reducedPercent", 20) : sceneLevel);
    }

    private void waitFor(Notice next) {
        releaseAudio(true);
        showNotice(next);
    }

    private void dropPlayer(boolean remember) {
        if (player == null) return;
        if (remember) {
            savedTrack = currentTrack;
            savedPosition = player.positionForResume();
        }
        player.release();
        currentTrack = null;
        player = null;
    }

    private void cancelTransition(boolean recoverMenu) {
        if (transition != null) transition.close(recoverMenu);
        transition = null;
    }

    private void releaseAudio(boolean remember) {
        main.removeCallbacks(exitTick);
        fadingExit = stopAfterExit = false;
        cancelTransition(false);
        dropPlayer(remember);
        focus = null;
        sceneLevel = 100;
        manualDuck = false;
    }

    private void finishSession() {
        if (closing) return;
        closing = true;
        releaseWorker();
        beginExit(true);
    }

    private boolean hasPlayingAudio() {
        return (player != null && player.playing()) || (transition != null && transition.playing());
    }

    private void beginExit(boolean stopService) {
        if (!fadingExit) {
            fadingExit = true;
            exitDeadline = SystemClock.elapsedRealtime() + EXIT_LIMIT_MS;
            main.removeCallbacks(poll);
            if (transition != null) transition.fadeForExit();
            if (player != null) player.silence(true, false);
        }
        stopAfterExit |= stopService;
        main.removeCallbacks(exitTick);
        drainExit();
    }

    private void drainExit() {
        if (!fadingExit) return;
        if (tooHot()) {
            stopImmediately();
            return;
        }
        if (screenAvailable() && (focus == null || !focus.inCall()) && hasPlayingAudio()
                && SystemClock.elapsedRealtime() < exitDeadline) {
            main.postDelayed(exitTick, 100);
            return;
        }
        boolean stop = stopAfterExit;
        releaseAudio(!stop);
        if (stop) stopSelf();
        else {
            showNotice(Notice.ROBLOX);
            schedule(IDLE_POLL_MS);
        }
    }

    private void stopImmediately() {
        closing = true;
        releaseWorker();
        releaseAudio(false);
        stopSelf();
    }

    private void releaseWorker() {
        main.removeCallbacksAndMessages(null);
        if (worker != null) worker.shutdownNow();
        worker = null;
    }

    private void showNotice(Notice next) {
        if (notice == next) return;
        notice = next;
        if (Build.VERSION.SDK_INT >= 34) {
            int type = next == Notice.AUDIO ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    : ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
            startForeground(NOTIFICATION_ID, notification(next), type);
        } else if (Build.VERSION.SDK_INT >= 29) {
            int type = next == Notice.AUDIO ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    : ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE;
            startForeground(NOTIFICATION_ID, notification(next), type);
        } else startForeground(NOTIFICATION_ID, notification(next));
        Log.i("RbxMusic", "state=" + next.name());
    }

    private Notification notification(Notice state) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notification = new Notification.Builder(this, "music")
                .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(Lang.t("RbxGraphics · Música de inicio"))
                .setContentText(Lang.t(state.label)).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true);
        if (state == Notice.AUDIO && hasMenuTrack())
            notification.addAction(new Notification.Action.Builder(android.R.drawable.ic_lock_silent_mode,
                    manualDuck ? Lang.t("Recuperar volumen") : Lang.t("Reducir volumen"), pending(DUCK, 1)).build());
        return notification.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,
                Lang.t("Detener"), pending(STOP, 0)).build()).build();
    }

    private PendingIntent pending(String action, int id) {
        return PendingIntent.getService(this, id, new Intent(this, MusicService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    @Override public void onDestroy() {
        if (active == this) active = null;
        releaseWorker();
        releaseAudio(false);
        Shizuku.removeBinderReceivedListener(binder);
        Shizuku.removeBinderDeadListener(dead);
        unregisterReceiver(screenEvents);
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
