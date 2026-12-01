package com.ayman.carhome;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.icu.text.SimpleDateFormat;
import android.icu.util.ULocale;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Full-screen prayer times (landscape, Arabic), in the style Ayman sent. Works offline. */
public class PrayerActivity extends Activity {

    private static final String[] AR = Prayer.ARABIC;
    private static final int[] ICONS = {R.drawable.ic_p_fajr, R.drawable.ic_p_sunrise, R.drawable.ic_p_dhuhr, R.drawable.ic_p_asr, R.drawable.ic_p_maghrib, R.drawable.ic_p_isha};
    private static final int[] DOTS = {2, 0, 2, 0, 1, 3};          // sunnah rak'ah pairs shown as dots, like the design
    private static final String[] SUNNAH = {"سنة الفجر", "", "سنة الظهر", "", "سنة المغرب", "سنة العشاء"};

    // theme colours — dark at night, mint/light by day (switches itself at sunrise / maghrib)
    private int BG, CARD, HEAD, CHIP, HCHIP, TEXT, SUB, ACCENT, RED = 0xFFE5735F, TRACK, CDBG, NEXTBG, DOTC;
    private boolean dayMode;

    private void applyTheme(boolean day) {
        dayMode = day;
        if (day) {
            BG = 0xFFC6E2DA; CARD = 0xFFDDEEEA; HEAD = 0xFFF4F5F5; CHIP = 0xFFCAD8D5; HCHIP = 0xFFE8ECEC;
            TEXT = 0xFF464B53; SUB = 0xFF7D838C; ACCENT = 0xFF4F8C84; TRACK = 0xFFD8D9DD;
            CDBG = 0xFFD3E2DF; NEXTBG = 0xFFE8F4F1; DOTC = 0xFFB9BFC2;
        } else {
            BG = 0xFF111214; CARD = 0xFF1E1F22; HEAD = 0xFF1E1F22; CHIP = 0xFF2C2D31; HCHIP = 0xFF2A2B2F;
            TEXT = 0xFFE9EAEC; SUB = 0xFF9A9CA1; ACCENT = 0xFF8FB8B5; TRACK = 0xFF3A3B3F;
            CDBG = 0xFF2A3133; NEXTBG = 0xFF243032; DOTC = 0xFF5C5E63;
        }
    }

    /** Day = between sunrise and maghrib (the light design), otherwise the dark one. */
    private boolean isDayNow() {
        int forced = getIntent().getIntExtra("demo_theme", -1);
        if (forced >= 0) return forced == 1;
        double[] t = Prayer.times(Calendar.getInstance(), lat, lng);
        double n = nowHours();
        return n >= t[1] && n < t[4];
    }

    private SharedPreferences prefs;
    private float d;
    private double lat, lng;
    private final Handler h = new Handler(Looper.getMainLooper());

    private TextView tvPlace, tvDate, tvPct, tvNextName, tvNextTime, tvCountdown, tvNextChip, tvSunnah, tvSunnahChip;
    private ImageView ivNext;
    private View progressFill;
    private FrameLayout progressBox;
    private final LinearLayout[] cards = new LinearLayout[6];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = Prefs.get(this);
        d = getResources().getDisplayMetrics().density;
        double[] ll = Prayer.location(this);
        lat = ll[0];
        lng = ll[1];
        applyTheme(isDayNow());
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = (int) (18 * d);
        root.setPadding(pad, pad, pad, pad);

        // top bar
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mosque = new ImageView(this);
        mosque.setImageResource(R.drawable.ic_mosque);
        mosque.setColorFilter(ACCENT);
        bar.addView(mosque, new LinearLayout.LayoutParams((int) (36 * d), (int) (36 * d)));
        TextView title = text("مواقيت الصلاة", 26, true, TEXT);
        title.setPadding((int) (12 * d), 0, (int) (12 * d), 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView close = text("✕", 22, true, TEXT);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(CHIP, 40));
        close.setOnClickListener(v -> finish());
        bar.addView(close, new LinearLayout.LayoutParams((int) (56 * d), (int) (56 * d)));
        root.addView(bar);

        LinearLayout cols = new LinearLayout(this);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        cl.topMargin = (int) (14 * d);
        root.addView(cols, cl);

        // right column (RTL start): header, next prayer, sunnah
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        cols.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f));

        LinearLayout header = card();
        header.setBackground(round(HEAD, 28));
        tvPlace = text("…", 18, false, SUB);
        LinearLayout placeRow = chipRow(R.drawable.ic_place, tvPlace);
        header.addView(placeRow, matchWrap());
        tvDate = text("", 26, true, TEXT);
        tvDate.setGravity(Gravity.CENTER);
        addTop(header, tvDate, 18);
        LinearLayout pr = new LinearLayout(this);
        pr.setGravity(Gravity.CENTER_VERTICAL);
        pr.addView(text("التقدم اليومي", 22, false, TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        tvPct = text("٠٪", 20, true, RED);
        pr.addView(tvPct);
        addTop(header, pr, 18);
        progressBox = new FrameLayout(this);
        progressBox.setBackground(round(TRACK, 20));
        progressFill = new View(this);
        progressFill.setBackground(round(ACCENT, 20));
        progressBox.addView(progressFill, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (14 * d));
        pl.topMargin = (int) (12 * d);
        header.addView(progressBox, pl);
        right.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.15f));

        LinearLayout next = card();
        next.setOrientation(LinearLayout.HORIZONTAL);
        next.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout nl = new LinearLayout(this);
        nl.setOrientation(LinearLayout.VERTICAL);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        ivNext = new ImageView(this);
        ivNext.setColorFilter(TEXT);
        nameRow.addView(ivNext, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
        tvNextName = text("", 44, true, TEXT);
        tvNextName.setPadding((int) (12 * d), 0, 0, 0);
        nameRow.addView(tvNextName);
        nl.addView(nameRow);
        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView clk = new ImageView(this);
        clk.setImageResource(R.drawable.ic_clock);
        clk.setColorFilter(SUB);
        timeRow.addView(clk, new LinearLayout.LayoutParams((int) (28 * d), (int) (28 * d)));
        tvNextTime = text("", 22, false, TEXT);
        tvNextTime.setPadding((int) (8 * d), 0, (int) (18 * d), 0);
        timeRow.addView(tvNextTime);
        tvCountdown = text("", 22, true, ACCENT);
        tvCountdown.setBackground(round(CDBG, 14));
        tvCountdown.setPadding((int) (16 * d), (int) (6 * d), (int) (16 * d), (int) (6 * d));
        timeRow.addView(tvCountdown);
        addTop(nl, timeRow, 10);
        next.addView(nl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        tvNextChip = text("", 19, false, SUB);
        tvNextChip.setBackground(round(CHIP, 18));
        tvNextChip.setPadding((int) (20 * d), (int) (14 * d), (int) (20 * d), (int) (14 * d));
        tvNextChip.setCompoundDrawablePadding((int) (8 * d));
        next.addView(tvNextChip);
        addTopWeighted(right, next, 12, 1.1f);

        LinearLayout sun = card();
        sun.setOrientation(LinearLayout.HORIZONTAL);
        sun.setGravity(Gravity.CENTER_VERTICAL);
        tvSunnah = text("", 22, false, SUB);
        sun.addView(tvSunnah, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        tvSunnahChip = text("", 18, false, SUB);
        tvSunnahChip.setBackground(round(CHIP, 18));
        tvSunnahChip.setPadding((int) (18 * d), (int) (10 * d), (int) (18 * d), (int) (10 * d));
        sun.addView(tvSunnahChip);
        addTopWeighted(right, sun, 12, 0.55f);

        // left column: the six times as cards (3 rows × 2)
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        gl.setMarginStart((int) (14 * d));
        cols.addView(grid, gl);
        for (int row = 0; row < 3; row++) {
            LinearLayout r = new LinearLayout(this);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            if (row > 0) rl.topMargin = (int) (12 * d);
            grid.addView(r, rl);
            for (int col = 0; col < 2; col++) {
                int i = row * 2 + col;
                LinearLayout c = card();
                c.setGravity(Gravity.CENTER);
                cards[i] = c;
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (col > 0) p.setMarginStart((int) (12 * d));
                r.addView(c, p);
                final int idx = i;
                c.setOnClickListener(v -> togglePrayed(idx));
            }
        }
        setContentView(root);
        loadPlace();
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (isDayNow() != dayMode) { recreate(); return; }
            render();
            h.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------------ data

    private void loadPlace() {
        tvPlace.setText(prefs.getString("place_ar", "الرياض، المملكة العربية السعودية"));
        new Thread(() -> {
            try {
                @SuppressWarnings("deprecation")
                List<Address> a = new Geocoder(this, new Locale("ar")).getFromLocation(lat, lng, 1);
                if (a != null && !a.isEmpty()) {
                    String city = a.get(0).getLocality() != null ? a.get(0).getLocality() : a.get(0).getAdminArea();
                    String place = (city != null ? city + "، " : "") + a.get(0).getCountryName();
                    prefs.edit().putString("place_ar", place).apply();
                    runOnUiThread(() -> tvPlace.setText(place));
                }
            } catch (Exception ignored) { }
        }).start();
    }

    private String dayKey() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "prayed_%04d%02d%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private void togglePrayed(int i) {
        if (i == 1) return;  // sunrise is not a prayer
        double nowH = nowHours();
        double[] t = Prayer.times(Calendar.getInstance(), lat, lng);
        if (t[i] > nowH) return;  // not yet time
        int mask = prefs.getInt(dayKey(), 0) ^ (1 << i);
        prefs.edit().putInt(dayKey(), mask).apply();
        render();
    }

    private static double nowHours() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0 + c.get(Calendar.SECOND) / 3600.0;
    }

    // ------------------------------------------------------------------ render

    private void render() {
        Calendar now = Calendar.getInstance();
        double nowH = nowHours();
        double[] t = Prayer.times(now, lat, lng);
        int mask = prefs.getInt(dayKey(), 0);

        String day = new SimpleDateFormat("EEEE", new ULocale("ar")).format(now.getTime());
        String hij = new SimpleDateFormat("d MMMM y", new ULocale("ar_SA@calendar=islamic-umalqura")).format(now.getTime());
        String greg = new SimpleDateFormat("d MMMM y", new ULocale("ar_EG")).format(now.getTime());
        tvDate.setText(day + "  •  " + hij + "  •  " + greg);

        int done = 0;
        for (int i : new int[]{0, 2, 3, 4, 5}) if ((mask & (1 << i)) != 0) done++;
        int pct = done * 100 / 5;
        tvPct.setText(ar(pct + "%"));
        progressBox.post(() -> {
            ViewGroup.LayoutParams lp = progressFill.getLayoutParams();
            lp.width = progressBox.getWidth() * pct / 100;
            progressFill.setLayoutParams(lp);
        });

        // next prayer (skip sunrise)
        int ni = -1;
        for (int i : new int[]{0, 2, 3, 4, 5}) if (t[i] > nowH) { ni = i; break; }
        double nt;
        if (ni < 0) {
            Calendar tm = (Calendar) now.clone();
            tm.add(Calendar.DAY_OF_MONTH, 1);
            ni = 0;
            nt = Prayer.times(tm, lat, lng)[0] + 24;
        } else nt = t[ni];
        int secs = (int) Math.round((nt - nowH) * 3600);
        ivNext.setImageResource(ICONS[ni]);
        tvNextName.setText(AR[ni]);
        tvNextTime.setText(arClock(nt));
        tvCountdown.setText("متبقي " + ar(String.format(Locale.US, "%02d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60)));
        tvNextChip.setText("لم يؤذن بعد");
        tvNextChip.setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(R.drawable.ic_lock, SUB), null, null, null);

        // sunnah for the coming prayer
        String sn = SUNNAH[ni];
        tvSunnah.setText(sn.isEmpty() ? "لا سنة راتبة قبل " + AR[ni] : sn);
        tvSunnahChip.setText(sn.isEmpty() ? "—" : "لم يحن وقتها بعد");
        tvSunnahChip.setCompoundDrawablesRelativeWithIntrinsicBounds(sn.isEmpty() ? null : tinted(R.drawable.ic_lock, SUB), null, null, null);
        tvSunnahChip.setCompoundDrawablePadding((int) (8 * d));

        for (int i = 0; i < 6; i++) fillCard(cards[i], i, t[i], i == ni, t[i] <= nowH, (mask & (1 << i)) != 0);
    }

    private void fillCard(LinearLayout c, int i, double time, boolean isNext, boolean passed, boolean prayed) {
        c.removeAllViews();
        c.setBackground(round(isNext ? NEXTBG : CARD, 28));
        int col = isNext ? ACCENT : (prayed ? TEXT : SUB);
        TextView name = text(AR[i], 26, true, col);
        name.setGravity(Gravity.CENTER);
        c.addView(name);
        ImageView iv = new ImageView(this);
        iv.setImageResource(ICONS[i]);
        iv.setColorFilter(col);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d));
        ip.topMargin = (int) (8 * d);
        c.addView(iv, ip);
        TextView tm = text(arClock(time), 24, true, col);
        tm.setGravity(Gravity.CENTER);
        addTop(c, tm, 6);
        String dots = "";
        for (int k = 0; k < DOTS[i]; k++) dots += "●";
        TextView dt = text(prayed ? "✓ تمت" : dots, prayed ? 16 : 11, prayed, prayed ? 0xFF30D158 : DOTC);
        dt.setLetterSpacing(0.4f);
        dt.setGravity(Gravity.CENTER);
        addTop(c, dt, 4);
        c.setAlpha(passed && !prayed && i != 1 && !isNext ? 0.85f : 1f);
    }

    // ------------------------------------------------------------------ helpers

    private static String ar(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= '0' && ch <= '9') b.append((char) ('٠' + (ch - '0')));
            else if (ch == '%') b.append('٪');
            else b.append(ch);
        }
        return b.toString();
    }

    private static String arClock(double hours) {
        int mins = (int) Math.round(((hours % 24) + 24) % 24 * 60) % (24 * 60);
        int hh = mins / 60, mm = mins % 60;
        int h12 = hh % 12 == 0 ? 12 : hh % 12;
        return ar(String.format(Locale.US, "%d:%02d", h12, mm)) + (hh < 12 ? " ص" : " م");
    }

    private android.graphics.drawable.Drawable tinted(int res, int color) {
        android.graphics.drawable.Drawable dr = getDrawable(res).mutate();
        dr.setTint(color);
        int s = (int) (22 * d);
        dr.setBounds(0, 0, s, s);
        return dr;
    }

    private LinearLayout chipRow(int icon, TextView tv) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(round(HCHIP, 30));
        r.setPadding((int) (18 * d), (int) (10 * d), (int) (18 * d), (int) (10 * d));
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(SUB);
        r.addView(iv, new LinearLayout.LayoutParams((int) (24 * d), (int) (24 * d)));
        tv.setPadding((int) (10 * d), 0, 0, 0);
        r.addView(tv);
        return r;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 28));
        int p = (int) (20 * d);
        c.setPadding(p, p, p, p);
        return c;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * d);
        return g;
    }

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void addTop(LinearLayout parent, View v, int dp) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = (int) (dp * d);
        parent.addView(v, lp);
    }

    private void addTopWeighted(LinearLayout parent, View v, int dp, float weight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight);
        lp.topMargin = (int) (dp * d);
        parent.addView(v, lp);
    }
}
