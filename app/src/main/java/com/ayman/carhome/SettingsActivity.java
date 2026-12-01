package com.ayman.carhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Map;

public class SettingsActivity extends Activity {

    private static final int[] TINTS = {0xFFFF9F0A, 0xFFFF453A, 0xFFFFFFFF, 0xFF64D2FF, 0xFF30D158, 0xFFBF5AF2};

    private SharedPreferences prefs;
    private final Map<String, EditText> fields = new LinkedHashMap<>();
    private LinearLayout box;
    private LinearLayout tintRow;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Prefs.get(this);
        d = getResources().getDisplayMetrics().density;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF000000);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        int pad = (int) (28 * d);
        box.setPadding(pad, pad, pad, pad);
        sv.addView(box);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text("Settings  ·  v" + BuildConfig.VERSION_NAME + "", 30, true, 0xFFFFFFFF);
        bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView done = button("Done ✓", v -> finish());
        bar.addView(done);
        box.addView(bar);

        section("YOU AND YOUR CAR");
        field("name", "Your name (side bar)", getString(R.string.def_name), InputType.TYPE_CLASS_TEXT);
        field("greet", "Name in the greeting", getString(R.string.def_greet), InputType.TYPE_CLASS_TEXT);
        field("car", "Car", getString(R.string.def_car), InputType.TYPE_CLASS_TEXT);
        addSpaced(button("Car photo: choose one (side view, transparent PNG looks best)", v -> pick(32)), 8);
        addSpaced(button("Number plate photo: choose one" + (new java.io.File(getFilesDir(), "plate.png").exists() ? "   ·   (long-press to remove)" : ""), v -> pick(33)), 8);
        field("nick", "Car nickname (crimson)", getString(R.string.def_nick), InputType.TYPE_CLASS_TEXT);

        section("DESTINATIONS — coordinates work offline (e.g. 24.7136, 46.6753)");
        field("home", "Home", getString(R.string.def_home), InputType.TYPE_CLASS_TEXT);
        field("work", "Work", getString(R.string.def_work), InputType.TYPE_CLASS_TEXT);

        section("FAVOURITE CONTACTS (shown on the Phone button)");
        for (int i = 1; i <= Prefs.FAVS; i++) {
            LinearLayout row = new LinearLayout(this);
            row.addView(input("fav" + i + "_n", "Name " + i, "", InputType.TYPE_CLASS_TEXT),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMarginStart((int) (10 * d));
            EditText num = input("fav" + i + "_p", "Number", "", InputType.TYPE_CLASS_PHONE);
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
            row.addView(num, lp);
            addSpaced(row, 8);
        }

        section("CLOCK");
        tintRow = new LinearLayout(this);
        drawTints();
        addSpaced(tintRow, 8);
        Switch h24 = new Switch(this);
        h24.setText("24-hour clock");
        h24.setTextColor(0xFFFFFFFF);
        h24.setTextSize(19);
        h24.setChecked(prefs.getBoolean("h24", false));
        h24.setOnCheckedChangeListener((b, on) -> prefs.edit().putBoolean("h24", on).apply());
        addSpaced(h24, 12);
        Switch land = new Switch(this);
        land.setText("Keep the tablet in landscape (all apps)");
        land.setTextColor(0xFFFFFFFF);
        land.setTextSize(19);
        land.setChecked(prefs.getBoolean("lock_land", true));
        land.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean("lock_land", on).apply();
            if (!on) {
                try { Runtime.getRuntime().exec(new String[]{"su", "-c", "settings put system accelerometer_rotation 1"}); } catch (Exception ignored) { }
            }
        });
        addSpaced(land, 12);

        section("BUTTON APPS (or long-press a button)");
        for (String cat : new String[]{Prefs.MAPS, Prefs.MUSIC, Prefs.WA}) {
            addSpaced(button(Prefs.catName(cat) + ":  " + label(Prefs.pkg(this, cat)),
                    v -> AppPicker.show(this, cat, false, this::recreate)), 8);
        }

        section("SIDE-BAR ICONS");
        for (SidebarIcon shortcut : SidebarIcon.values()) {
            Switch visible = new Switch(this);
            visible.setText(shortcut.label);
            visible.setTextColor(0xFFFFFFFF);
            visible.setTextSize(19);
            visible.setMinHeight((int) (46 * d));
            visible.setChecked(shortcut.isVisible(prefs));
            visible.setOnCheckedChangeListener((button, show) -> shortcut.setVisible(prefs, show));
            addSpaced(visible, 4);
        }

        section("SETUP");
        addSpaced(button("Dashboard controls · one-tap calls",
                v -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS)), 8);
        addSpaced(button("①  Enable music controls (notification access)",
                v -> open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)), 8);
        addSpaced(button("②  Set " + getString(R.string.app_name) + " as the home screen",
                v -> open(Settings.ACTION_HOME_SETTINGS)), 8);
        addSpaced(button("Tablet settings", v -> open(Settings.ACTION_SETTINGS)), 8);
        addSpaced(button("Side-bar photo: choose one (if the account photo doesn't show)", v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            try { startActivityForResult(i, 31); } catch (ActivityNotFoundException e) { Toast.makeText(this, "No gallery app", Toast.LENGTH_SHORT).show(); }
        }), 8);
        addSpaced(text("Side-bar photo source now: " + prefs.getString("avatar_src", "not checked yet"), 15, false, 0xFF8A93A3), 6);

        section("PROMO");
        addSpaced(button("🎬  Record a demo tour (generic data, saves a screen video to Movies/DriveDash)", v -> {
            prefs.edit().putBoolean("start_demo", true).apply();
            finish();
        }), 8);

        String dl = prefs.getString("demo_log", "");
        if (!dl.isEmpty()) addSpaced(text("Last demo tour:\n" + dl, 13, false, 0xFF8A93A3), 6);

        section("SUPPORT");
        addSpaced(button("☕  Buy the developer a coffee", v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(getString(R.string.coffee_url)))); } catch (Exception ignored) { }
        }), 8);

        setContentView(sv);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == 32 || requestCode == 33) {   // car / plate photo: keep proportions, max 1200 px wide
            try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
                android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in);
                if (b == null) return;
                if (b.getWidth() > 1200) b = android.graphics.Bitmap.createScaledBitmap(b, 1200, b.getHeight() * 1200 / b.getWidth(), true);
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(getFilesDir(), requestCode == 32 ? "car.png" : "plate.png"))) {
                    b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
                }
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                recreate();
            } catch (Exception e) { Toast.makeText(this, "Couldn't use that photo", Toast.LENGTH_SHORT).show(); }
            return;
        }
        if (requestCode != 31) return;
        try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in);
            if (b == null) return;
            int s = Math.min(b.getWidth(), b.getHeight());
            android.graphics.Bitmap sq = android.graphics.Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(sq, 256, 256, true);
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "avatar.png"))) {
                small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            }
            Toast.makeText(this, "Photo saved", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't use that photo", Toast.LENGTH_SHORT).show();
        }
    }

    private void pick(int code) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        try { startActivityForResult(i, code); } catch (ActivityNotFoundException e) { Toast.makeText(this, "No gallery app", Toast.LENGTH_SHORT).show(); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        SharedPreferences.Editor e = prefs.edit();
        for (Map.Entry<String, EditText> f : fields.entrySet()) e.putString(f.getKey(), f.getValue().getText().toString().trim());
        e.apply();
    }

    // ------------------------------------------------------------------ helpers

    private String label(String pkg) {
        if (pkg == null) return "—";
        try {
            return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return "not installed";
        }
    }

    private void open(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "This setting is not available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void drawTints() {
        tintRow.removeAllViews();
        int cur = prefs.getInt("tint", TINTS[0]);
        for (int c : TINTS) {
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c);
            if (c == cur) g.setStroke((int) (4 * d), 0xFF0A84FF);
            dot.setBackground(g);
            dot.setOnClickListener(v -> { prefs.edit().putInt("tint", c).apply(); drawTints(); });
            int s = (int) (52 * d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.setMarginEnd((int) (14 * d));
            tintRow.addView(dot, lp);
        }
    }

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private void section(String title) {
        TextView t = text(title, 15, true, 0xFF8E95A3);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (26 * d);
        lp.bottomMargin = (int) (8 * d);
        box.addView(t, lp);
    }

    private void field(String key, String label, String def, int type) {
        addSpaced(text(label, 17, false, 0xFFFFFFFF), 4);
        addSpaced(input(key, label, def, type), 4);
    }

    private EditText input(String key, String hint, String def, int type) {
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setHintTextColor(0xFF5A606B);
        e.setTextColor(0xFFFFFFFF);
        e.setTextSize(19);
        e.setText(prefs.getString(key, def));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF15171C);
        g.setCornerRadius(14 * d);
        g.setStroke((int) d, 0xFF2C313A);
        e.setBackground(g);
        int p = (int) (14 * d);
        e.setPadding(p, p, p, p);
        fields.put(key, e);
        return e;
    }

    private TextView button(String s, View.OnClickListener l) {
        TextView b = text(s, 19, true, 0xFFFFFFFF);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF232831);
        g.setCornerRadius(16 * d);
        b.setBackground(g);
        int p = (int) (16 * d);
        b.setPadding((int) (22 * d), p, (int) (22 * d), p);
        b.setOnClickListener(l);
        return b;
    }

    private void addSpaced(View v, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (topDp * d);
        box.addView(v, lp);
    }
}

