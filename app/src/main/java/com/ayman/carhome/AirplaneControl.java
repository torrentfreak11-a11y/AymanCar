package com.ayman.carhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;

import java.util.function.Consumer;

import rikka.shizuku.Shizuku;

final class AirplaneControl {
    enum Result { CHANGED, SERVICE_UNAVAILABLE, PERMISSION_DENIED, FAILED }

    private static final int PERMISSION_REQUEST = 714;
    private static final long CALL_TIMEOUT = 9_000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Shizuku.UserServiceArgs args;
    private Consumer<Result> callback;
    private RemoteAction requestedAction;
    private boolean bound;

    private interface RemoteAction {
        boolean run(IAirplaneControl service) throws RemoteException;
    }

    AirplaneControl(Context context) {
        this(context, "airplane_control");
    }

    AirplaneControl(Context context, String processName) {
        args = new Shizuku.UserServiceArgs(new ComponentName(context, AirplaneControlService.class))
                .processNameSuffix(processName).tag(processName).daemon(false).version(3);
    }

    private final Runnable timeout = () -> finish(Result.FAILED);
    private final Shizuku.OnRequestPermissionResultListener permissions = (request, result) -> {
        if (request != PERMISSION_REQUEST || callback == null) return;
        if (result == PackageManager.PERMISSION_GRANTED) bind();
        else finish(Result.PERMISSION_DENIED);
    };

    private ServiceConnection connection;

    private ServiceConnection connectionFor(Consumer<Result> owner, RemoteAction action) {
        return new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName component, IBinder binder) {
            if (callback != owner) return;
            new Thread(() -> {
                Result answer = Result.FAILED;
                try {
                    if (action.run(IAirplaneControl.Stub.asInterface(binder))) answer = Result.CHANGED;
                } catch (android.os.RemoteException | RuntimeException ignored) { }
                Result result = answer;
                handler.post(() -> {
                    if (callback == owner) finish(result);
                });
            }, "dashboard-device-action").start();
        }

        @Override public void onServiceDisconnected(ComponentName component) {
            if (callback == owner) finish(Result.FAILED);
        }
        };
    }

    void setEnabled(boolean enabled, Consumer<Result> result) {
        request(service -> service.setEnabled(enabled), result);
    }

    void power(boolean menu, Consumer<Result> result) {
        request(menu ? IAirplaneControl::showPowerMenu : IAirplaneControl::sleepScreen, result);
    }

    private void request(RemoteAction action, Consumer<Result> result) {
        if (callback != null) return;
        requestedAction = action;
        callback = result;
        try {
            if (!Shizuku.pingBinder()) {
                finish(Result.SERVICE_UNAVAILABLE);
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bind();
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                finish(Result.PERMISSION_DENIED);
            } else {
                Shizuku.addRequestPermissionResultListener(permissions);
                Shizuku.requestPermission(PERMISSION_REQUEST);
            }
        } catch (RuntimeException ignored) {
            finish(Result.SERVICE_UNAVAILABLE);
        }
    }

    private void bind() {
        try {
            bound = true;
            connection = connectionFor(callback, requestedAction);
            Shizuku.bindUserService(args, connection);
            handler.postDelayed(timeout, CALL_TIMEOUT);
        } catch (RuntimeException ignored) {
            finish(Result.FAILED);
        }
    }

    void close() {
        finish(null);
    }

    private void finish(Result result) {
        Consumer<Result> completion = callback;
        callback = null;
        requestedAction = null;
        handler.removeCallbacks(timeout);
        Shizuku.removeRequestPermissionResultListener(permissions);
        if (bound) {
            bound = false;
            try { Shizuku.unbindUserService(args, connection, false); } catch (RuntimeException ignored) { }
            connection = null;
        }
        if (result != null && completion != null) completion.accept(result);
    }
}
