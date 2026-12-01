package com.ayman.carhome;

import android.content.SharedPreferences;

/** The sidebar shortcuts that can be independently shown or hidden in dashboard Settings. */
enum SidebarIcon {
    PRAYER("prayer", "Prayer times", R.id.dockPrayer, true),
    MESSAGES("messages", "Messages", R.id.dockMessagesSlot, true),
    CAMERA("camera", "Camera", R.id.dockCam, false),
    X("x", "X", R.id.dockX, true),
    CONVERT("location", "Location to DD", R.id.btnConvert, true),
    APPS("apps", "All apps", R.id.btnApps, true);

    final String label;
    final int viewId;
    private final String key;
    private final boolean defaultVisible;

    SidebarIcon(String key, String label, int viewId, boolean defaultVisible) {
        this.key = "sidebar_show_" + key;
        this.label = label;
        this.viewId = viewId;
        this.defaultVisible = defaultVisible;
    }

    boolean isVisible(SharedPreferences prefs) {
        return prefs.getBoolean(key, defaultVisible);
    }

    void setVisible(SharedPreferences prefs, boolean visible) {
        prefs.edit().putBoolean(key, visible).apply();
    }
}
