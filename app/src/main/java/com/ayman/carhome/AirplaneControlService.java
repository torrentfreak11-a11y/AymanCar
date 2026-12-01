package com.ayman.carhome;

import java.util.concurrent.TimeUnit;

/** Exposes the fixed, user-initiated dashboard actions through the authorized Shizuku process. */
public final class AirplaneControlService extends IAirplaneControl.Stub {
    @Override public boolean setEnabled(boolean enabled) {
        return run("/system/bin/cmd", "connectivity", "airplane-mode", enabled ? "enable" : "disable");
    }

    @Override public boolean sleepScreen() {
        return run("/system/bin/input", "keyevent", "KEYCODE_SLEEP");
    }

    @Override public boolean showPowerMenu() {
        return run("/system/bin/input", "keyevent", "--longpress", "KEYCODE_POWER");
    }

    private boolean run(String... arguments) {
        Process command = null;
        try {
            command = new ProcessBuilder(arguments).redirectErrorStream(true).start();
            return command.waitFor(4, TimeUnit.SECONDS) && command.exitValue() == 0;
        } catch (java.io.IOException ignored) {
            return false;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (command != null) command.destroy();
        }
    }

    @Override public void destroy() {
        System.exit(0);
    }
}
