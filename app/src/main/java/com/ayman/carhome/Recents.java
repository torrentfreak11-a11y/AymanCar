package com.ayman.carhome;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** People who recently messaged/called on Messenger, learned from its notifications. */
final class Recents {
    static final String MESSENGER = "com.facebook.orca";

    /** The calling app chosen in Settings (Messenger by default). */
    static String social(Context c) { return Prefs.pkg(c, Prefs.WA); }

    static String socialLabel(Context c) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(social(c), 0)));
        } catch (Exception e) { return "Messenger"; }
    }
    private static String key(Context c) {
        String p = social(c);
        return MESSENGER.equals(p) ? "msgr_recent" : "msgr_recent_" + p;
    }
    private static final int MAX = 20;

    static final class Person {
        final String name, shortcutId;
        final long time;
        Person(String name, String shortcutId, long time) { this.name = name; this.shortcutId = shortcutId; this.time = time; }
    }

    private Recents() {}

    static synchronized void add(Context c, String name, String shortcutId) {
        if (name == null || name.trim().isEmpty()) return;
        List<Person> list = load(c);
        name = name.trim();
        if (shortcutId == null) {
            for (Person person : list) {
                if (!person.name.equalsIgnoreCase(name) || person.shortcutId == null) continue;
                if (shortcutId != null && !shortcutId.equals(person.shortcutId)) return;
                shortcutId = person.shortcutId;
            }
        }
        List<Person> out = new ArrayList<>();
        out.add(new Person(name, shortcutId, System.currentTimeMillis()));
        for (Person p : list) {
            boolean same = shortcutId != null ? shortcutId.equals(p.shortcutId)
                    || (p.shortcutId == null && p.name.equalsIgnoreCase(name))
                    : p.shortcutId == null && p.name.equalsIgnoreCase(name);
            if (!same && out.size() < MAX) out.add(p);
        }
        JSONArray a = new JSONArray();
        try {
            for (Person p : out) {
                JSONObject o = new JSONObject();
                o.put("n", p.name);
                o.put("s", p.shortcutId == null ? "" : p.shortcutId);
                o.put("t", p.time);
                a.put(o);
            }
        } catch (Exception ignored) { }
        Prefs.get(c).edit().putString(key(c), a.toString()).apply();
    }

    static synchronized List<Person> load(Context c) {
        List<Person> list = new ArrayList<>();
        SharedPreferences sp = Prefs.get(c);
        try {
            JSONArray a = new JSONArray(sp.getString(key(c), "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String s = o.optString("s", "");
                list.add(new Person(o.optString("n"), s.isEmpty() ? null : s, o.optLong("t")));
            }
        } catch (Exception ignored) { }
        return list;
    }
}
