package com.ayman.carhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Lists installed apps and lets the user choose which one a button opens (like AGAMA). */
final class AppPicker {

    static final class App {
        final String label, pkg;
        final Drawable icon;
        App(String label, String pkg, Drawable icon) { this.label = label; this.pkg = pkg; this.icon = icon; }
    }

    private AppPicker() {}

    static List<App> load(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
        List<App> out = new ArrayList<>();
        for (ResolveInfo ri : ris) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            boolean dup = false;
            for (App a : out) if (a.pkg.equals(pkg)) { dup = true; break; }
            if (dup) continue;
            out.add(new App(String.valueOf(ri.loadLabel(pm)), pkg, ri.loadIcon(pm)));
        }
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    /** Ask which app a category button should open; save it and optionally open it. */
    static void show(Activity act, String cat, boolean launchAfter, Runnable onSaved) {
        List<App> apps = load(act);
        if (Prefs.WA.equals(cat)) {   // only apps that can make calls
            List<App> calls = new ArrayList<>();
            for (App a : apps) if (Prefs.isSocial(a.pkg)) calls.add(a);
            apps = calls;
        }
        final List<App> fApps = apps;
        AppsAdapter ad = new AppsAdapter(act, fApps, 44, 19, true);
        new AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Choose app for " + Prefs.catName(cat))
                .setAdapter(ad, (d, which) -> {
                    App a = fApps.get(which);
                    Prefs.get(act).edit().putString("pkg_" + cat, a.pkg).apply();
                    if (onSaved != null) onSaved.run();
                    if (launchAfter) launch(act, a.pkg);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    static boolean launch(Context c, String pkg) {
        if (pkg == null) return false;
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
        return true;
    }

    /** Simple icon + label list/grid adapter built in code (no layout files). */
    static final class AppsAdapter extends BaseAdapter {
        private final Context c;
        private final List<App> apps;
        private final int iconDp, textSp;
        private final boolean row;

        AppsAdapter(Context c, List<App> apps, int iconDp, int textSp, boolean row) {
            this.c = c; this.apps = apps; this.iconDp = iconDp; this.textSp = textSp; this.row = row;
        }

        @Override public int getCount() { return apps.size(); }
        @Override public Object getItem(int p) { return apps.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            float d = c.getResources().getDisplayMetrics().density;
            LinearLayout ll;
            ImageView iv;
            TextView tv;
            if (convert instanceof LinearLayout) {
                ll = (LinearLayout) convert;
                iv = (ImageView) ll.getChildAt(0);
                tv = (TextView) ll.getChildAt(1);
            } else {
                ll = new LinearLayout(c);
                ll.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                ll.setGravity(row ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
                int pad = (int) ((row ? 12 : 14) * d);
                ll.setPadding(pad * 2, pad, pad * 2, pad);
                iv = new ImageView(c);
                int s = (int) (iconDp * d);
                ll.addView(iv, new LinearLayout.LayoutParams(s, s));
                tv = new TextView(c);
                tv.setTextColor(0xFFFFFFFF);
                tv.setTextSize(textSp);
                tv.setMaxLines(row ? 1 : 2);
                tv.setGravity(row ? Gravity.START : Gravity.CENTER_HORIZONTAL);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        row ? 0 : ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (row) { lp.weight = 1; lp.setMarginStart((int) (16 * d)); } else lp.topMargin = (int) (8 * d);
                ll.addView(tv, lp);
            }
            App a = apps.get(pos);
            iv.setImageDrawable(a.icon);
            tv.setText(a.label);
            return ll;
        }
    }
}
