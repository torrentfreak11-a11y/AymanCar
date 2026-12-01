package com.ayman.carhome;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String MAPS = "maps", MUSIC = "music", WA = "wa";
    static final int FAVS = 4;

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("car", Context.MODE_PRIVATE);
    }

    static String defaultPkg(String cat) {
        switch (cat) {
            case MAPS: return "com.google.android.apps.maps";
            case MUSIC: return "com.google.android.apps.youtube.music";
            case WA: return "com.facebook.orca";
            default: return null;
        }
    }

    /** Apps that can place voice calls — the only choices for the Social app button. */
    static final String[] SOCIAL = {"com.facebook.orca", "com.facebook.mlite", "com.whatsapp", "com.whatsapp.w4b",
            "com.instagram.android", "com.instagram.lite", "com.snapchat.android", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.viber.voip", "com.imo.android.imoim", "im.thebot.messenger", "com.skype.raider", "com.microsoft.teams",
            "jp.naver.line.android", "com.discord", "com.google.android.apps.tachyon", "com.facebook.katana", "com.zhiliaoapp.musically",
            "com.kakao.talk", "com.tencent.mm"};

    static boolean isSocial(String pkg) {
        for (String s : SOCIAL) if (s.equals(pkg)) return true;
        return false;
    }

    static String pkg(Context c, String cat) {
        return get(c).getString("pkg_" + cat, defaultPkg(cat));
    }

    static String catName(String cat) {
        switch (cat) {
            case MAPS: return "Maps";
            case MUSIC: return "Music";
            case WA: return "Social app";
            default: return cat;
        }
    }
}
