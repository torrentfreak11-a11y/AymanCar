package com.ayman.carhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import java.util.List;
import java.util.Locale;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

/** "Location → DD": share a place from Google Maps here, press Convert, then Copy. Works offline when the share contains coordinates. */
public class ConvertActivity extends Activity {

    private SharedPreferences prefs;
    private EditText input;
    private TextView result, status;
    private LinearLayout actions, recent, cands;
    private double[] last;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        prefs = Prefs.get(this);
        d = getResources().getDisplayMetrics().density;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF000000);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        int pad = (int) (24 * d);
        box.setPadding(pad, pad, pad, pad);
        sv.addView(box);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(text("Location → DD", 30, true, 0xFFFFFFFF), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(button("Paste", 0xFF232831, v -> paste()));
        bar.addView(space(10));
        bar.addView(button("✕", 0xFF232831, v -> finish()));
        box.addView(bar);

        input = new EditText(this);
        input.setHint("Share a place from Google Maps, or paste a link / plus code / coordinates");
        input.setHintTextColor(0xFF5A606B);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(18);
        input.setMinLines(3);
        input.setMaxLines(5);
        input.setGravity(Gravity.TOP | Gravity.START);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF15171C);
        g.setCornerRadius(16 * d);
        g.setStroke((int) d, 0xFF2C313A);
        input.setBackground(g);
        int p = (int) (16 * d);
        input.setPadding(p, p, p, p);
        addSpaced(box, input, 16);

        TextView convert = button("Convert", 0xFF0A84FF, v -> convert());
        convert.setTextSize(26);
        convert.setGravity(Gravity.CENTER);
        convert.setPadding(0, (int) (20 * d), 0, (int) (20 * d));
        addSpaced(box, convert, 14);

        result = text("", 40, true, 0xFFFFFFFF);
        result.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        result.setGravity(Gravity.CENTER);
        result.setTextIsSelectable(true);
        addSpaced(box, result, 20);

        status = text("", 16, false, 0xFF8E95A3);
        status.setGravity(Gravity.CENTER);
        addSpaced(box, status, 4);

        cands = new LinearLayout(this);
        cands.setOrientation(LinearLayout.VERTICAL);
        addSpaced(box, cands, 8);

        actions = new LinearLayout(this);
        actions.setVisibility(View.GONE);
        TextView copy = button("Copy", 0xFF30D158, v -> copy(Geo.format(last)));
        copy.setTextSize(26);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(0, (int) (20 * d), 0, (int) (20 * d));
        actions.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2));
        actions.addView(space(10));
        actions.addView(bigSmall("Navigate", v -> navigate(last)), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        actions.addView(space(10));
        actions.addView(bigSmall("Set Home", v -> saveAs("home", "Home")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        actions.addView(space(10));
        actions.addView(bigSmall("Set Work", v -> saveAs("work", "Work")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        addSpaced(box, actions, 16);

        TextView tip = text("Exact & offline: in Google Maps tap the place, copy its Plus Code (like PQXH+VH Riyadh), then Paste here. "
                + "Or long-press the exact spot to drop a pin and share that.", 15, false, 0xFF6B717C);
        addSpaced(box, tip, 20);

        addSpaced(box, text("RECENT (tap to copy)", 14, true, 0xFF8E95A3), 28);
        recent = new LinearLayout(this);
        recent.setOrientation(LinearLayout.VERTICAL);
        addSpaced(box, recent, 6);

        setContentView(sv);
        handleIntent(getIntent());
        drawRecent();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        StringBuilder b = new StringBuilder();
        CharSequence sub = i.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
        CharSequence txt = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (sub != null) b.append(sub).append('\n');
        if (txt != null) b.append(txt);
        input.setText(b.toString().trim());
        result.setText("");
        status.setText("Press Convert");
        actions.setVisibility(View.GONE);
    }

    private double[] ref() {
        for (String k : new String[]{"w_ll", "home", "work"}) {
            double[] p = Geo.parse(prefs.getString(k, ""), 24.7136, 46.6753);
            if (p != null) return p;
        }
        return new double[]{24.7136, 46.6753}; // Riyadh
    }

    /** Where you are now (last known), else Home — used to sanity-check results. */
    private double[] here() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                Location best = null;
                for (String pr : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                    Location l = lm.getLastKnownLocation(pr);
                    if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                }
                if (best != null) return new double[]{best.getLatitude(), best.getLongitude()};
            } catch (Exception ignored) { }
        }
        return ref();
    }

    private void convert() {
        String t = input.getText().toString();
        cands.removeAllViews();
        double[] r = ref();
        double[] p = Geo.parse(t, r[0], r[1]);
        if (p != null) {
            String how = t.contains("+") && !t.contains("http") ? "from the plus code" : "from the coordinates in the text";
            show(p, "Converted offline ✓ (" + how + ")");
            return;
        }
        String url = Geo.firstUrl(t);
        String text = label(t);
        if (url == null && text.isEmpty()) { fail("No location found in that text"); return; }
        status.setTextColor(0xFF8E95A3);
        status.setText("Looking it up (needs internet)…");
        result.setText("…");
        result.setTextColor(0xFFFFFFFF);
        actions.setVisibility(View.GONE);
        double[] me = here();
        new Thread(() -> {
            double[] exact = null;
            boolean offline = false;
            String query = null;
            if (url != null) {
                try { exact = Geo.resolve(url); query = Geo.lastQuery; } catch (Exception e) { offline = true; }
            }
            List<Geo.Place> found = new java.util.ArrayList<>();
            if (exact == null && !offline) {
                String name = query != null ? query : t.replaceAll("https?://\\S+", " ").replace('\n', ' ').trim();
                found.addAll(Geo.searchOsm(name, me[0], me[1]));
                found.addAll(geocodeAll(name));
                found.sort((x, y) -> Double.compare(Geo.km(me, new double[]{x.lat, x.lng}), Geo.km(me, new double[]{y.lat, y.lng})));
            }
            final double[] fe = exact;
            final boolean off = offline;
            runOnUiThread(() -> {
                if (fe != null) { show(fe, "Converted ✓ (exact, from the Google Maps link)"); return; }
                if (off) { fail("No internet. Short links (maps.app.goo.gl) need internet once.\nUse the Plus Code instead — it converts offline (see the tip below)."); return; }
                if (found.isEmpty()) { fail("Couldn't find this place. Use its Plus Code (tip below)."); return; }
                result.setText("Pick the right one ↓");
                result.setTextColor(0xFFFFD60A);
                status.setTextColor(0xFF8E95A3);
                status.setText("This link has no coordinates, so I searched the name on OpenStreetMap. Check the name and distance:");
                showCandidates(found, me);
            });
        }).start();
    }

    private void showCandidates(List<Geo.Place> list, double[] me) {
        cands.removeAllViews();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int shown = 0;
        for (Geo.Place pl : list) {
            String key = String.format(Locale.US, "%.4f,%.4f", pl.lat, pl.lng);
            if (!seen.add(key) || shown >= 6) continue;
            shown++;
            double k = Geo.km(me, new double[]{pl.lat, pl.lng});
            String line = pl.name + "   ·   " + (k < 1 ? "<1 km" : String.format(Locale.US, "%.1f km", k))
                    + (pl.address.isEmpty() ? "" : "\n" + pl.address) + "\n" + pl.source;
            TextView row = text(line, 18, false, 0xFFFFFFFF);
            GradientDrawable g = new GradientDrawable();
            g.setColor(k > 300 ? 0xFF2A1A1A : 0xFF1A2230);
            g.setCornerRadius(14 * d);
            row.setBackground(g);
            int pd = (int) (16 * d);
            row.setPadding(pd, pd, pd, pd);
            double[] c = {pl.lat, pl.lng};
            row.setOnClickListener(v -> { cands.removeAllViews(); show(c, "Picked: " + pl.name); });
            addSpaced(cands, row, 8);
        }
    }

    private List<Geo.Place> geocodeAll(String name) {
        List<Geo.Place> out = new java.util.ArrayList<>();
        if (name == null || name.trim().isEmpty() || !Geocoder.isPresent()) return out;
        try {
            @SuppressWarnings("deprecation")
            List<Address> list = new Geocoder(this, Locale.getDefault()).getFromLocationName(name, 5);
            if (list != null) for (Address a : list) {
                if (!a.hasLatitude() || !a.hasLongitude()) continue;
                String addr = a.getMaxAddressLineIndex() >= 0 ? a.getAddressLine(0) : "";
                String nm = a.getFeatureName() != null ? a.getFeatureName() : name;
                out.add(new Geo.Place(nm, addr == null ? "" : addr, a.getLatitude(), a.getLongitude(), "Android geocoder"));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private void show(double[] p, String msg) {
        last = p;
        String dd = Geo.format(p);
        result.setText(dd);
        result.setTextColor(0xFFFFFFFF);
        double k = Geo.km(here(), p);
        String dist = k < 1 ? "  ·  less than 1 km away" : String.format(Locale.US, "  ·  ≈ %.0f km away", k);
        if (k > 300) {
            status.setText("⚠ " + msg + dist + "\nThat is far — check it before you navigate.");
            status.setTextColor(0xFFFFD60A);
        } else {
            status.setText(msg + dist);
            status.setTextColor(0xFF8E95A3);
        }
        actions.setVisibility(View.VISIBLE);
        addRecent(dd, label(input.getText().toString()));
    }

    private void fail(String msg) {
        last = null;
        result.setText("—");
        result.setTextColor(0xFFFF453A);
        status.setTextColor(0xFF8E95A3);
        status.setText(msg);
        actions.setVisibility(View.GONE);
    }

    /** First non-link line of the shared text, e.g. the place name. */
    private static String label(String t) {
        for (String line : t.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty() && !s.startsWith("http") && Geo.parse(s, 0, 0) == null) return s.length() > 40 ? s.substring(0, 40) + "…" : s;
        }
        return "";
    }

    private void copy(String dd) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("location", dd));
        Toast.makeText(this, "Copied: " + dd, Toast.LENGTH_SHORT).show();
    }

    private void paste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence c = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            input.setText(c);
            status.setText("Press Convert");
        }
    }

    private void navigate(double[] p) {
        if (p == null) return;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + p[0] + "," + p[1] + "&mode=d"));
        i.setPackage("com.google.android.apps.maps");
        try { startActivity(i); } catch (ActivityNotFoundException e) {
            i.setPackage(null);
            try { startActivity(i); } catch (ActivityNotFoundException ignored) { }
        }
    }

    private void saveAs(String key, String name) {
        if (last == null) return;
        prefs.edit().putString(key, Geo.format(last)).apply();
        Toast.makeText(this, name + " saved: " + Geo.format(last), Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ recent list

    private void addRecent(String dd, String label) {
        try {
            JSONArray a = new JSONArray(prefs.getString("dd_recent", "[]"));
            JSONArray out = new JSONArray();
            out.put(dd + "|" + label);
            for (int i = 0; i < a.length() && out.length() < 10; i++) {
                if (!a.getString(i).startsWith(dd + "|")) out.put(a.getString(i));
            }
            prefs.edit().putString("dd_recent", out.toString()).apply();
        } catch (Exception ignored) { }
        drawRecent();
    }

    private void drawRecent() {
        recent.removeAllViews();
        try {
            JSONArray a = new JSONArray(prefs.getString("dd_recent", "[]"));
            for (int i = 0; i < a.length(); i++) {
                String[] parts = a.getString(i).split("\\|", 2);
                String dd = parts[0], lbl = parts.length > 1 ? parts[1] : "";
                TextView row = text(dd + (lbl.isEmpty() ? "" : "   ·   " + lbl), 19, false, 0xFFFFFFFF);
                GradientDrawable g = new GradientDrawable();
                g.setColor(0xFF15171C);
                g.setCornerRadius(14 * d);
                row.setBackground(g);
                int p = (int) (16 * d);
                row.setPadding(p, p, p, p);
                row.setOnClickListener(v -> copy(dd));
                addSpaced(recent, row, 8);
            }
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ helpers

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private TextView button(String s, int bg, View.OnClickListener l) {
        TextView b = text(s, 19, true, 0xFFFFFFFF);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(18 * d);
        b.setBackground(g);
        b.setPadding((int) (22 * d), (int) (14 * d), (int) (22 * d), (int) (14 * d));
        b.setOnClickListener(l);
        return b;
    }

    private TextView bigSmall(String s, View.OnClickListener l) {
        TextView b = button(s, 0xFF232831, l);
        b.setGravity(Gravity.CENTER);
        b.setPadding((int) (6 * d), 0, (int) (6 * d), 0);
        return b;
    }

    private View space(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams((int) (dp * d), 1));
        return v;
    }

    private void addSpaced(LinearLayout parent, View v, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (topDp * d);
        parent.addView(v, lp);
    }
}
