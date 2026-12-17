package com.zertax.rbxgraphics;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps the platform orientation request confined to a temporary Roblox overlay. */
public final class RobloxOrientationService extends Service {
    static final String MODE_KEY = "robloxOrientation";
    static final String RESULT_KEY = "robloxOrientationResult";
    private static final String STOP = "restoreOrientation";
    private static final int NOTIFICATION_ID = 103;
    private static final long LAUNCH_TIMEOUT = 12_000;
    private static final long ROTATION_TIMEOUT = 3_000;

    enum Mode {
        ORIGINAL("Original", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
        PORTRAIT("Vertical", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
        LANDSCAPE("Horizontal", ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE),
        REVERSE("Horizontal invertida", ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);

        final String label;
        final int orientation;

        Mode(String label, int orientation) {
            this.label = label;
            this.orientation = orientation;
        }

        static Mode selected(SharedPreferences prefs) {
            String stored = prefs.getString(MODE_KEY, "");
            for (Mode mode : values()) if (mode.name().equals(stored)) return mode;
            return ORIGINAL;
        }

        boolean matches(int rotation, boolean naturalPortrait) {
            return switch (this) {
                case ORIGINAL -> true;
                case PORTRAIT -> naturalPortrait ? rotation % 2 == 0 : rotation % 2 == 1;
                case LANDSCAPE -> rotation == (naturalPortrait ? Surface.ROTATION_90 : Surface.ROTATION_0);
                case REVERSE -> rotation == (naturalPortrait ? Surface.ROTATION_270 : Surface.ROTATION_180);
            };
        }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable poll = this::poll;
    private final Runnable expired = () -> finish("No se pudo comprobar la orientación de Roblox.");
    private SharedPreferences prefs;
    private WindowManager windows;
    private View overlay;
    private Mode mode;
    private long launched, mismatchSince;
    private boolean closed, confirmed;
    private int generation;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Lang.init(this);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        windows = getSystemService(WindowManager.class);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || STOP.equals(intent.getAction())) {
            prefs.edit().putString(MODE_KEY, Mode.ORIGINAL.name()).remove(RESULT_KEY).apply();
            finish(null);
            return START_NOT_STICKY;
        }
        removeOverlay();
        main.removeCallbacksAndMessages(null);
        generation++;
        closed = confirmed = false;
        mode = Mode.selected(prefs);
        if (mode == Mode.ORIGINAL) {
            finish(null);
            return START_NOT_STICKY;
        }
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                "roblox_orientation", Lang.t("Orientación de Roblox"), NotificationManager.IMPORTANCE_LOW));
        startForeground(NOTIFICATION_ID, notification(Lang.t("Esperando Roblox…")));
        launched = SystemClock.elapsedRealtime();
        main.post(poll);
        return START_NOT_STICKY;
    }

    private Notification notification(String detail) {
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, RobloxOrientationService.class)
                .setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "roblox_orientation")
                .setSmallIcon(android.R.drawable.ic_menu_always_landscape_portrait)
                .setContentTitle(Lang.t("Orientación de Roblox")).setContentText(detail)
                .setOnlyAlertOnce(true).setOngoing(true)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
                        Lang.t("Restaurar orientación"), stop).build()).build();
    }

    private void poll() {
        if (closed) return;
        if (getSystemService(KeyguardManager.class).isKeyguardLocked()
                || !getSystemService(PowerManager.class).isInteractive()) {
            finish(null);
            return;
        }
        Float battery = MainActivity.battery(this);
        if (battery != null && battery >= 45) {
            finish("Deja enfriar el teléfono primero.");
            return;
        }
        int attempt = generation;
        main.postDelayed(expired, 1_800);
        worker.execute(() -> {
            try {
                boolean foreground = Bridge.require().isRobloxForeground();
                main.post(() -> {
                    if (!closed && generation == attempt) observe(foreground);
                });
            } catch (Exception unavailable) {
                main.post(() -> {
                    if (!closed && generation == attempt) finish("No se pudo comprobar la orientación de Roblox.");
                });
            }
        });
    }

    private void observe(boolean foreground) {
        main.removeCallbacks(expired);
        long now = SystemClock.elapsedRealtime();
        if (!foreground) {
            if (overlay != null || now - launched >= LAUNCH_TIMEOUT) finish(null);
            else main.postDelayed(poll, 350);
            return;
        }
        if (overlay == null && !attachOverlay()) {
            finish("Android no admitió la superposición de orientación.");
            return;
        }
        if (displayMatches()) {
            mismatchSince = now;
            if (!confirmed) {
                confirmed = true;
                record("La pantalla coincide con la orientación solicitada.");
                getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, notification(Lang.t(mode.label)));
            }
        } else if (now - mismatchSince >= ROTATION_TIMEOUT) {
            finish("Android o Roblox mantuvo otra orientación.");
            return;
        }
        main.postDelayed(poll, 500);
    }

    private boolean attachOverlay() {
        if (!Settings.canDrawOverlays(this)) return false;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.alpha = 0.05f;
        params.screenOrientation = mode.orientation;
        params.setTitle("RbxGraphics Roblox orientation");
        try {
            View candidate = new View(this);
            windows.addView(candidate, params);
            overlay = candidate;
            mismatchSince = SystemClock.elapsedRealtime();
            return true;
        } catch (RuntimeException unsupported) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private boolean displayMatches() {
        android.view.Display display = windows.getDefaultDisplay();
        Point size = new Point();
        display.getRealSize(size);
        int rotation = display.getRotation();
        boolean naturalPortrait = rotation % 2 == 0 ? size.y >= size.x : size.x >= size.y;
        return mode.matches(rotation, naturalPortrait);
    }

    private void record(String result) {
        prefs.edit().putString(RESULT_KEY, result).apply();
        android.util.Log.i("RbxOrientation", mode.name() + " " + result);
    }

    private void finish(String result) {
        if (closed) return;
        closed = true;
        main.removeCallbacksAndMessages(null);
        removeOverlay();
        if (result != null) record(result);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void removeOverlay() {
        if (overlay == null) return;
        try { windows.removeViewImmediate(overlay); }
        catch (IllegalArgumentException alreadyDetached) { }
        overlay = null;
    }

    @Override public void onDestroy() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        removeOverlay();
        worker.shutdownNow();
        super.onDestroy();
    }
}
