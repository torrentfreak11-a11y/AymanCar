package com.ayman.carhome;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;

/** Android's persistent, user-approved force-lock permission for the dashboard. */
public final class ScreenLockAdmin extends DeviceAdminReceiver {
    static ComponentName component(Context context) {
        return new ComponentName(context, ScreenLockAdmin.class);
    }

    static boolean lock(Context context) {
        DevicePolicyManager policy = context.getSystemService(DevicePolicyManager.class);
        if (policy == null || !policy.isAdminActive(component(context))) return false;
        try {
            policy.lockNow();
            return true;
        } catch (SecurityException unavailable) {
            android.util.Log.w("DashboardPower", "Screen lock permission was revoked", unavailable);
            return false;
        }
    }
}
