package com.zertax.rbxgraphics;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;
import rikka.shizuku.Shizuku;

/** Main-thread Shizuku lifecycle. Workers only consume a live service snapshot. */
final class Bridge {
    private static final String TAG = "RbxShizuku";
    private static final long BINDER_WAIT_MS = 4_000;
    private static final long HANDSHAKE_WAIT_MS = 8_000;
    private static final long BIND_WAIT_MS = 10_000;
    private static final long PERMISSION_WAIT_MS = 60_000;
    private static final int REQUEST_PERMISSION = 4;

    enum Status {
        WAITING_FOR_BINDER("Esperando el Binder de Shizuku…"),
        NO_BINDER("Shizuku no iniciado o Binder no recibido."),
        HANDSHAKE("Binder recibido. Esperando respuesta de Shizuku…"),
        PERMISSION_REQUIRED("Falta autorizar RbxGraphics en Shizuku."),
        PERMISSION_PENDING("Esperando confirmación del permiso de Shizuku…"),
        CONNECTING("Esperando conexión con el servicio gráfico…"),
        CONNECTED("●  Shizuku conectado"),
        BACKEND_UNSUPPORTED("Inicia Shizuku mediante ADB, sin root."),
        OLD_SERVER("La versión de Shizuku no admite este servicio."),
        SERVICE_TIMEOUT("Shizuku está activo y tiene permiso, pero el servicio gráfico no respondió. Pulsa Conectar para reintentar."),
        COMMUNICATION_ERROR("Error de comunicación con Shizuku. Pulsa Conectar para reintentar.");

        final String label;
        Status(String label) { this.label = label; }
    }

    private static final Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
        new ComponentName(BuildConfig.APPLICATION_ID, GraphicsService.class.getName()))
        .processNameSuffix("graphics").daemon(false).version(16);

    private static volatile IGraphicsService remote;
    private static volatile Status status = Status.WAITING_FOR_BINDER;
    private static IBinder observedBinder, readyBinder;
    private static Attempt activeAttempt;
    private static boolean failed, retried;
    private static long waitUntil, handshakeUntil, permissionUntil, retryAt;

    private Bridge() {}

    static Status status() { return status; }

    static void resume() {
        waitUntil = SystemClock.elapsedRealtime() + BINDER_WAIT_MS;
        retry();
    }

    static void binderReady() {
        IBinder binder = Shizuku.getBinder();
        if (binder != readyBinder) {
            observedBinder = readyBinder = binder;
            resetConnection();
            Log.i(TAG, "manager binder ready");
        }
        refresh();
    }

    static void binderLost() {
        observedBinder = readyBinder = null;
        resetConnection();
        waitUntil = SystemClock.elapsedRealtime() + BINDER_WAIT_MS;
        Log.w(TAG, "manager binder lost");
        setStatus(Status.WAITING_FOR_BINDER);
    }

    static void permissionResult(int request, int grant) {
        if (request != REQUEST_PERMISSION) return;
        permissionUntil = 0;
        Log.i(TAG, grant == PackageManager.PERMISSION_GRANTED ? "permission granted" : "permission denied");
        refresh();
    }

    static String authorize() {
        resume();
        if (status == Status.NO_BINDER || status == Status.WAITING_FOR_BINDER)
            return Lang.t("Abre Shizuku e inicia el servicio con depuración inalámbrica.");
        if (status != Status.PERMISSION_REQUIRED) return null;
        try {
            if (Shizuku.shouldShowRequestPermissionRationale())
                return Lang.t("Autoriza RbxGraphics desde Shizuku.");
            permissionUntil = SystemClock.elapsedRealtime() + PERMISSION_WAIT_MS;
            Shizuku.requestPermission(REQUEST_PERMISSION);
            setStatus(Status.PERMISSION_PENDING);
        } catch (RuntimeException error) {
            permissionUntil = 0;
            fail("permission request", error);
        }
        return null;
    }

    private static void retry() {
        failed = retried = false;
        retryAt = 0;
        if (observedBinder != null && observedBinder != readyBinder)
            handshakeUntil = SystemClock.elapsedRealtime() + HANDSHAKE_WAIT_MS;
        refresh();
    }

    static void refresh() {
        IBinder binder = Shizuku.getBinder();
        long now = SystemClock.elapsedRealtime();
        if (binder == null || !binder.isBinderAlive()) {
            if (observedBinder != null) binderLost();
            setStatus(now < waitUntil ? Status.WAITING_FOR_BINDER : Status.NO_BINDER);
            return;
        }
        if (binder != observedBinder) {
            resetConnection();
            observedBinder = binder;
            readyBinder = null;
            handshakeUntil = now + HANDSHAKE_WAIT_MS;
            Log.i(TAG, "manager binder awaiting handshake");
        }
        // A raw Binder can be alive before the Shizuku client handshake is finished.
        if (binder != readyBinder) {
            if (now >= handshakeUntil) {
                if (status != Status.COMMUNICATION_ERROR) Log.w(TAG, "manager handshake timed out");
                setStatus(Status.COMMUNICATION_ERROR);
            } else setStatus(Status.HANDSHAKE);
            return;
        }
        if (activeAttempt != null && remote != null && !serviceIsAlive()) {
            activeAttempt.onServiceDisconnected(null);
            return;
        }
        if (failed) {
            if (retryAt == 0 || now < retryAt) return;
            failed = false;
            retryAt = 0;
            retried = true;
        }
        try {
            if (Shizuku.isPreV11() || Shizuku.getVersion() < 11) {
                setStatus(Status.OLD_SERVER);
                return;
            }
            if (Shizuku.getUid() != 2000) {
                setStatus(Status.BACKEND_UNSUPPORTED);
                return;
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                if (activeAttempt != null) detach();
                setStatus(now < permissionUntil ? Status.PERMISSION_PENDING : Status.PERMISSION_REQUIRED);
                return;
            }
            permissionUntil = 0;
            if (serviceIsAlive()) {
                setStatus(Status.CONNECTED);
                return;
            }
            if (activeAttempt != null) {
                if (now >= activeAttempt.deadline) {
                    Log.w(TAG, "authorized manager did not deliver the graphics service binder");
                    detach();
                    failed = true;
                    retryAt = 0;
                    setStatus(Status.SERVICE_TIMEOUT);
                }
                return;
            }
            activeAttempt = new Attempt(now + BIND_WAIT_MS);
            setStatus(Status.CONNECTING);
            Shizuku.bindUserService(args, activeAttempt);
        } catch (RuntimeException error) {
            fail("manager or graphics service call", error);
        }
    }

    private static final class Attempt implements ServiceConnection {
        final long deadline;

        Attempt(long deadline) { this.deadline = deadline; }

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (activeAttempt != this) return;
            if (binder == null || !binder.isBinderAlive()) {
                fail("graphics service delivered an invalid binder", null);
                return;
            }
            remote = IGraphicsService.Stub.asInterface(binder);
            failed = false;
            retryAt = 0;
            setStatus(Status.CONNECTED);
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            if (activeAttempt != this) return;
            remote = null;
            activeAttempt = null;
            failed = true;
            retryAt = retried ? 0 : SystemClock.elapsedRealtime() + 3_000;
            Log.w(TAG, "graphics service binder lost");
            setStatus(Status.COMMUNICATION_ERROR);
        }
    }

    private static void detach() {
        remote = null;
        Attempt old = activeAttempt;
        activeAttempt = null;
        if (old == null || readyBinder == null || !readyBinder.isBinderAlive()) return;
        try {
            Shizuku.unbindUserService(args, old, false);
        } catch (RuntimeException error) {
            Log.w(TAG, "detach callback: " + error.getClass().getSimpleName());
        }
    }

    private static void resetConnection() {
        detach();
        failed = retried = false;
        retryAt = permissionUntil = 0;
    }

    private static void fail(String event, RuntimeException error) {
        Log.w(TAG, error == null ? event : event + ": " + error.getClass().getSimpleName());
        detach();
        failed = true;
        retryAt = 0;
        setStatus(Status.COMMUNICATION_ERROR);
    }

    private static void setStatus(Status next) {
        if (status != next) {
            status = next;
            Log.i(TAG, "state=" + next.name());
        }
    }

    static boolean serviceIsAlive() {
        IGraphicsService service = remote;
        IBinder server = Shizuku.getBinder();
        return service != null && service.asBinder().isBinderAlive()
            && server != null && server.isBinderAlive();
    }

    static IGraphicsService require() {
        IGraphicsService service = remote;
        IBinder server = Shizuku.getBinder();
        if (service == null || !service.asBinder().isBinderAlive()
            || server == null || !server.isBinderAlive())
            throw new IllegalStateException(Lang.t(status.label));
        return service;
    }

    static String graphicsLog() {
        try {
            return require().readGraphicsLog();
        } catch (RemoteException error) {
            Log.w(TAG, "read graphics log: " + error.getClass().getSimpleName());
            throw new IllegalStateException(Lang.t(Status.COMMUNICATION_ERROR.label), error);
        }
    }
}
