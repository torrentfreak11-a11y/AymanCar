package com.ayman.carhome.wificontrol;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;

public final class WifiToggleReceiver extends BroadcastReceiver {
    private static final String ACTION = "com.ayman.carhome.action.SET_WIFI";

    @Override public void onReceive(Context context, Intent intent) {
        if (!ACTION.equals(intent.getAction()) || !intent.hasExtra("enabled")) return;
        WifiManager wifi = context.getApplicationContext().getSystemService(WifiManager.class);
        if (wifi == null) return;
        boolean enabled = intent.getBooleanExtra("enabled", false);
        try {
            if (wifi.isWifiEnabled() == enabled || wifi.setWifiEnabled(enabled)) {
                setResultCode(Activity.RESULT_OK);
            }
        } catch (SecurityException ignored) { }
    }
}
