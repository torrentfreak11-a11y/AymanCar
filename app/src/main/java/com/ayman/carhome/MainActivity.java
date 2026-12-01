package com.ayman.carhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.Manifest;
import android.animation.ObjectAnimator;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationManager;
import android.location.LocationListener;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.ScrollView;
import android.provider.ContactsContract;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import java.io.InputStream;
import android.net.wifi.WifiManager;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import android.icu.text.SimpleDateFormat;
import android.icu.util.ULocale;
import android.media.AudioManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView tvTime, tvDateG, tvDateH, tvGreeting, tvCar, tvTitle, tvArtist, tvNow, tvAvatar, tvDockName;
    private TextView tvWTemp, tvWTime, tvWDate, tvWHijri, tvStyleDots;
    private View styleStandby, styleWeather;
    private ClockFace[] faces;
    private static final int STYLES = 6;
    private WeatherView weatherView;
    private VolumeView volume;
    private SeekView seek;
    private StatusRingView statusRing;
    private AirplaneControl powerControl;
    private boolean powerActionPending;
    private AnkhPowerButton ankhPower;
    private int clockStyle;
    private int ticks;
    private long lastWeatherFetch;
    private View clockSep;
    private ImageView ivArt;
    private ImageButton btnPlay;

    private SharedPreferences prefs;
    private MediaSessionManager msm;
    private MediaController controller;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean receiversOn = false;

    private SimpleDateFormat fmtG, fmtH;

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);
        configureAnkhPower();
        prefs = Prefs.get(this);
        // Ayman's saved places (decimal coordinates work offline)
        SharedPreferences.Editor first = prefs.edit();
        if (prefs.getString("home", "").isEmpty() && !getString(R.string.def_home).isEmpty()) first.putString("home", getString(R.string.def_home));
        if (prefs.getString("work", "").isEmpty() && !getString(R.string.def_work).isEmpty()) first.putString("work", getString(R.string.def_work));
        first.apply();
        msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);

        fmtG = new SimpleDateFormat("EEEE, d MMMM yyyy", new ULocale("en_US"));
        fmtH = new SimpleDateFormat("d MMMM y", new ULocale("en_US@calendar=islamic-umalqura"));

        tvTime = findViewById(R.id.tvTime);
        tvDateG = findViewById(R.id.tvDateG);
        tvDateH = findViewById(R.id.tvDateH);
        clockSep = findViewById(R.id.clockSep);
        tvGreeting = findViewById(R.id.tvGreeting);
        tvCar = findViewById(R.id.tvCar);
        tvTitle = findViewById(R.id.tvTitle);
        tvArtist = findViewById(R.id.tvArtist);
        tvNow = findViewById(R.id.tvNow);
        tvAvatar = findViewById(R.id.tvAvatar);
        tvDockName = findViewById(R.id.tvDockName);
        ivArt = findViewById(R.id.ivArt);
        ivArt.setClipToOutline(true);
        btnPlay = findViewById(R.id.btnPlay);
        seek = findViewById(R.id.seek);
        seek.setOnSeek(ms -> { if (controller != null) controller.getTransportControls().seekTo(ms); });
        volume = findViewById(R.id.volume);
        volume.bindMuteButton(findViewById(R.id.btnVolumeMute));
        statusRing = findViewById(R.id.statusRing);
        statusRing.setActions(this::toggleWifi, this::confirmAirplaneMode);
        styleStandby = findViewById(R.id.styleStandby);
        styleWeather = findViewById(R.id.styleWeather);
        weatherView = findViewById(R.id.weatherView);
        tvWTemp = findViewById(R.id.tvWTemp);
        tvWTime = findViewById(R.id.tvWTime);
        tvWDate = findViewById(R.id.tvWDate);
        tvWHijri = findViewById(R.id.tvWHijri);
        faces = new ClockFace[]{findViewById(R.id.faceFloat), findViewById(R.id.faceAnalog), findViewById(R.id.faceSolar), findViewById(R.id.faceCalendar)};
        tvStyleDots = findViewById(R.id.tvStyleDots);
        View clock = findViewById(R.id.clockCard);
        clock.setClipToOutline(true);
        // swipe left/right (or tap) to change the clock face; long-press for settings
        android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(android.view.MotionEvent e) { setClockStyle((clockStyle + 1) % STYLES); return true; }
            @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) < Math.abs(vy)) return false;
                setClockStyle((clockStyle + (vx < 0 ? 1 : STYLES - 1)) % STYLES);
                return true;
            }
            @Override public void onLongPress(android.view.MotionEvent e) { openSettings(); }
        });
        clock.setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        clockStyle = Math.min(prefs.getInt("clockStyle", 0), STYLES - 1);

        // Big buttons: tap opens the chosen app, long-press changes it
        bindCategory(R.id.tileMaps, Prefs.MAPS);
        bindDock(R.id.tileMusic, "yt");   // big tile is YouTube now; the player still uses the chosen music app
        findViewById(R.id.tileMsgr).setOnClickListener(v -> startActivity(new Intent(this, MessengerActivity.class)));
        findViewById(R.id.tileMsgr).setOnLongClickListener(v -> {
            if (!AppPicker.launch(this, Recents.social(this))) toast(Recents.socialLabel(this) + " is not installed");
            return true;
        });
        findViewById(R.id.tilePhone).setOnClickListener(v -> startActivity(new Intent(this, PhoneActivity.class)
                .putExtra(PhoneActivity.SHOW_MISSED, missedCount > 0)));
        findViewById(R.id.tilePhone).setOnLongClickListener(v -> { openSettings(); return true; });

        findViewById(R.id.chipHome).setOnClickListener(v -> navigateTo("home"));
        findViewById(R.id.chipWork).setOnClickListener(v -> navigateTo("work"));
        findViewById(R.id.emergencyButton).setOnClickListener(v -> startActivity(new Intent(this, EmergencyActivity.class)));
        findViewById(R.id.emergencySwipeButton).setOnClickListener(v -> startActivity(new Intent(this, EmergencyActivity.class)));

        // Music controls — work without leaving this screen
        btnPlay.setOnClickListener(v -> playPause());
        findViewById(R.id.btnNext).setOnClickListener(v -> skip(true));
        findViewById(R.id.btnPrev).setOnClickListener(v -> skip(false));
        setupMediaGestures();
        findViewById(R.id.btnLyrics).setOnClickListener(v -> toggleLyrics());
        findViewById(R.id.btnHideLyrics).setOnClickListener(v -> toggleLyrics());

        findViewById(R.id.btnApps).setOnClickListener(v -> startActivity(new Intent(this, AppsActivity.class)));
        findViewById(R.id.btnSettings).setOnClickListener(v -> openSettings());
        findViewById(R.id.btnConvert).setOnClickListener(v -> startActivity(new Intent(this, ConvertActivity.class)));
        findViewById(R.id.dockPrayer).setOnClickListener(v -> startActivity(new Intent(this, PrayerActivity.class)));
        bindDock(R.id.dockMsgs, "msgs");
        bindDock(R.id.dockCam, "cam");
        bindDock(R.id.dockX, "x");
        setupHeroSwipe();
        lockLandscape();
        tvAvatar.setOnClickListener(v -> openSettings());
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (heroPage != 0 && !Demo.on) showHeroPage(heroPage);   // new suggestions every time the launcher comes back
        if (prefs.getBoolean("start_demo", false)) { prefs.edit().remove("start_demo").apply(); handler.postDelayed(this::startDemo, 800); }
        applyPrefs();
        setClockStyle(clockStyle);
        updateClock();
        updateSignal();
        updateMissed();
        updateNotificationBadges();
        registerReceivers();
        startDrivingMonitor(true);
        PrayerAlerts.schedule(this);
        askForDashboardPermissions();
        connectMedia();
        handler.post(progressTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ankhPower.cancelTaps();
        handler.removeCallbacks(progressTick);
        handler.removeCallbacks(lyricsTick);
        weatherView.setRunning(false);
        for (ClockFace f : faces) f.setRunning(false);
        unregisterReceivers();
        stopDrivingMonitor();
        releaseClockChime();
        disconnectMedia();
    }

    @Override protected void onDestroy() {
        if (powerControl != null) powerControl.close();
        if (directAirplane != null) directAirplane.close();
        if (airplaneDialog != null) airplaneDialog.dismiss();
        if (lyricsScrollAnimation != null) lyricsScrollAnimation.cancel();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
        else if (ankhPower != null) ankhPower.cancelTaps();
    }

    private void configureAnkhPower() {
        FrameLayout surface = findViewById(R.id.dashboardSurface);
        ankhPower = findViewById(R.id.ankhPowerButton);
        ankhPower.setActions(() -> runPowerAction(false), () -> runPowerAction(true));
        applyDashboardGlass(surface);
        findViewById(R.id.ivIdle).setAlpha(.62f);
        findViewById(R.id.ivTrackBackdrop).setAlpha(.72f);
        surface.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                positionAnkhPower(surface));
    }

    private void positionAnkhPower(FrameLayout surface) {
        int shortSide = Math.min(surface.getWidth(), surface.getHeight());
        if (shortSide == 0) return;
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        int physicalDiameter = Math.round(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_IN, .65f, metrics));
        int diameter = Math.min(physicalDiameter, Math.round(shortSide * .46f));
        int radius = diameter / 2;
        int clearCorner = Math.max(0, radius - Math.round(6 * metrics.density));
        int controlsInset = Math.max(Math.round(10 * metrics.density), clearCorner);
        View mainFooter = findViewById(R.id.heroHomeFooter);
        if (mainFooter.getPaddingEnd() != controlsInset) {
            mainFooter.setPaddingRelative(mainFooter.getPaddingStart(), mainFooter.getPaddingTop(),
                    controlsInset, mainFooter.getPaddingBottom());
        }
        View swipeSOS = findViewById(R.id.emergencySwipeButton);
        android.view.ViewGroup.MarginLayoutParams swipeParams =
                (android.view.ViewGroup.MarginLayoutParams) swipeSOS.getLayoutParams();
        if (swipeParams.getMarginEnd() != controlsInset) {
            swipeParams.setMarginEnd(controlsInset);
            swipeSOS.setLayoutParams(swipeParams);
        }
        android.graphics.Rect hero = dashboardBounds(surface, R.id.heroQuarter);
        android.graphics.Rect clock = dashboardBounds(surface, R.id.clockCard);
        android.graphics.Rect media = dashboardBounds(surface, R.id.mediaCard);
        int left = (hero.right + clock.left - diameter) / 2;
        int top = (hero.bottom + media.top - diameter) / 2;
        MonthCalendarView calendar = findViewById(R.id.faceCalendar);
        calendar.setPowerCornerClearance(Math.max(0, clock.bottom - top));
        FrameLayout.LayoutParams position = (FrameLayout.LayoutParams) ankhPower.getLayoutParams();
        if (position.width != diameter || position.leftMargin != left || position.topMargin != top) {
            position.width = position.height = diameter;
            position.leftMargin = left;
            position.topMargin = top;
            ankhPower.setLayoutParams(position);
        }
    }

    private android.graphics.Rect dashboardBounds(FrameLayout surface, int id) {
        View panel = findViewById(id);
        android.graphics.Rect bounds = new android.graphics.Rect(0, 0, panel.getWidth(), panel.getHeight());
        surface.offsetDescendantRectToMyCoords(panel, bounds);
        return bounds;
    }

    private void applyDashboardGlass(View view) {
        if (view instanceof EmergencyButton emergency) {
            emergency.useTranslucentSurface();
        } else if (view.getBackground() instanceof android.graphics.drawable.GradientDrawable background) {
            android.graphics.drawable.GradientDrawable shape =
                    (android.graphics.drawable.GradientDrawable) background.mutate();
            android.content.res.ColorStateList colors = shape.getColor();
            boolean isPanel = view.getId() == R.id.heroQuarter || view.getId() == R.id.clockCard
                    || view.getId() == R.id.communicationQuarter || view.getId() == R.id.mediaCard
                    || view.getId() == R.id.dashboardDock;
            if (colors != null) {
                int color = colors.getDefaultColor();
                int limit = isPanel ? 82 : 107;
                if (android.graphics.Color.alpha(color) > limit) shape.setColor(colors.withAlpha(limit));
                int stroke = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
                shape.setStroke(stroke, isPanel ? 0x68c8b598 : 0x72c8b598);
            } else if (isPanel) {
                shape.setColor(0x53171b23);
                shape.setStroke(Math.max(1, Math.round(getResources().getDisplayMetrics().density)), 0x68c8b598);
            } else {
                shape.setAlpha(178);
            }
        }
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) applyDashboardGlass(group.getChildAt(i));
        }
    }

    private void runPowerAction(boolean menu) {
        if (powerActionPending) return;
        if (!menu && ScreenLockAdmin.lock(this)) return;
        if (CallHelperService.performPowerAction(menu)) return;
        if (powerControl == null) powerControl = new AirplaneControl(this, "power_control");
        powerActionPending = true;
        powerControl.power(menu, result -> {
            powerActionPending = false;
            if (isFinishing() || isDestroyed() || result == AirplaneControl.Result.CHANGED) return;
            if (CallHelperService.performPowerAction(menu)) return;
            if (!menu) {
                if (ScreenLockAdmin.lock(this)) return;
                showAirplaneCard("تفعيل إطفاء الشاشة",
                        "فعّل إذن قفل الشاشة مرة واحدة. بعدها مفتاح الحياة يقفل الشاشة حتى بعد إعادة تشغيل التابلت أو توقّف Shizuku.",
                        "تفعيل", () -> {
                            Intent permission = new Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, ScreenLockAdmin.component(this))
                                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                            getString(R.string.screen_lock_description));
                            try { startActivity(permission); }
                            catch (android.content.ActivityNotFoundException unavailable) {
                                toast("إذن قفل الشاشة غير متاح على الجهاز. فعّل Dashboard controls من إمكانية الوصول.");
                            }
                        });
            } else {
                showAirplaneCard("تفعيل قائمة الطاقة",
                        "فعّل Dashboard controls من إمكانية الوصول لفتح قائمة إيقاف التشغيل وإعادة التشغيل بالثلاث لمسات.",
                        "فتح", () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            }
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // This is the home screen: Back does nothing here.
    }

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    private void applyPrefs() {
        java.io.File carF = new java.io.File(getFilesDir(), "car.png");
        ImageView ivCar = findViewById(R.id.ivCar);
        if (carF.exists()) ivCar.setImageBitmap(BitmapFactory.decodeFile(carF.getAbsolutePath()));
        else ivCar.setImageResource(R.drawable.car_photo);

        int tint = prefs.getInt("tint", 0xFFFF9F0A);
        tvTime.setTextColor(tint);
        clockSep.setBackgroundColor(tint);
        // Hijri line: the clock colour mixed with white
        tvDateH.setTextColor(Color.rgb(
                (Color.red(tint) + 255 * 2) / 3, (Color.green(tint) + 255 * 2) / 3, (Color.blue(tint) + 255 * 2) / 3));
        String car = prefs.getString("car", getString(R.string.def_car)).toUpperCase(Locale.US);
        String nick = prefs.getString("nick", getString(R.string.def_nick));
        SpannableStringBuilder sb = new SpannableStringBuilder(car);
        if (!nick.isEmpty()) {
            sb.append("  ");
            int st = sb.length();
            sb.append(nick);
            sb.setSpan(new ForegroundColorSpan(0xFFDC143C), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new RelativeSizeSpan(1.35f), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        tvCar.setText(sb);
        String name = prefs.getString("name", getString(R.string.def_name));
        if (Demo.on) {   // demo tour: generic person + the current demo car
            name = Demo.NAME;
            String[] dc = Demo.CARS[Demo.car % Demo.CARS.length];
            SpannableStringBuilder db = new SpannableStringBuilder(dc[1] + "  ");
            int st = db.length();
            db.append(dc[2]);
            db.setSpan(new ForegroundColorSpan(0xFFDC143C), st, db.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            db.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), st, db.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            db.setSpan(new RelativeSizeSpan(1.35f), st, db.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tvCar.setText(db);
            Bitmap cb = Demo.carImg[Demo.car % Demo.CARS.length];
            if (cb != null) ivCar.setImageBitmap(cb); else ivCar.setImageResource(R.drawable.car_photo);
            ivCar.setClipToOutline(true);
            findViewById(R.id.ivAvatar).setVisibility(View.GONE);
        }
        tvDockName.setText(name.toUpperCase(Locale.US));
        tvAvatar.setText(name.isEmpty() ? "A" : name.substring(0, 1).toUpperCase(Locale.US));
        if (!Demo.on) loadAccountPhoto();
        refreshDockIcons();
    }

    // ------------------------------------------------------------------ side-bar apps

    private static final int[] DOCK_IDS = {R.id.dockMsgs, R.id.dockCam, R.id.dockX};
    private static final String[] DOCK_CATS = {"msgs", "cam", "x"};

    private String dockPkg(String cat) {
        String saved = prefs.getString("pkg_" + cat, null);
        if (saved != null) return saved;
        PackageManager pm = getPackageManager();
        switch (cat) {
            case "msgs": {
                String sms = android.provider.Telephony.Sms.getDefaultSmsPackage(this);
                return sms != null ? sms : "com.samsung.android.messaging";
            }
            case "cam": {
                android.content.pm.ResolveInfo ri = pm.resolveActivity(new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0);
                return ri != null && ri.activityInfo != null ? ri.activityInfo.packageName : "com.sec.android.app.camera";
            }
            case "yt": return "com.google.android.youtube";
            case "x": return "com.twitter.android";
        }
        return null;
    }

    private void bindDock(int id, String cat) {
        View v = findViewById(id);
        v.setOnClickListener(x -> {
            if (!AppPicker.launch(this, dockPkg(cat))) AppPicker.show(this, cat, true, this::refreshDockIcons);
        });
        v.setOnLongClickListener(x -> { AppPicker.show(this, cat, false, this::refreshDockIcons); return true; });
    }

    private void refreshDockIcons() {
        for (int i = 0; i < DOCK_IDS.length; i++) {
            ImageView iv = findViewById(DOCK_IDS[i]);
            try {
                iv.setImageDrawable(getPackageManager().getApplicationIcon(dockPkg(DOCK_CATS[i])));
                iv.setAlpha(1f);
            } catch (Exception e) {
                iv.setImageResource(R.drawable.ic_apps);
                iv.setAlpha(0.35f);
            }
        }
        for (SidebarIcon shortcut : SidebarIcon.values()) {
            findViewById(shortcut.viewId).setVisibility(shortcut.isVisible(prefs) ? View.VISIBLE : View.GONE);
        }
        // the four big tiles use the real app icons
        String dialer = null;
        try { dialer = ((android.telecom.TelecomManager) getSystemService(Context.TELECOM_SERVICE)).getDefaultDialerPackage(); } catch (Exception ignored) { }
        nativeIcon(R.id.icMusic, dockPkg("yt"), R.drawable.icon_music);
        nativeIcon(R.id.icMaps, Prefs.pkg(this, Prefs.MAPS), R.drawable.icon_maps);
        nativeIcon(R.id.icMsgr, Recents.social(this), R.drawable.icon_messenger);
        ((TextView) findViewById(R.id.tvMsgrLabel)).setText(Recents.socialLabel(this));
        nativeIcon(R.id.icPhone, dialer != null ? dialer : "com.samsung.android.dialer", R.drawable.icon_phone);
    }

    private void nativeIcon(int viewId, String pkg, int fallback) {
        ImageView iv = findViewById(viewId);
        try { iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg)); }
        catch (Exception e) { iv.setImageResource(fallback); }
    }

    /** Keep the whole tablet in landscape (other apps too). Uses root; turn off in Settings. */
    private void lockLandscape() {
        if (!prefs.getBoolean("lock_land", true)) return;
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        new Thread(() -> {
            try {
                Runtime.getRuntime().exec(new String[]{"su", "-c",
                        "settings put system accelerometer_rotation 0 && settings put system user_rotation " + rot}).waitFor();
            } catch (Exception ignored) { }
        }).start();
    }

    // ------------------------------------------------------------------ car card ⇄ watch page

    private boolean watchShown;

    private void setupHeroSwipe() {
        View frame = findViewById(R.id.heroFrame);
        android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) < Math.abs(vy)) return false;
                showHeroPage((heroPage + (vx < 0 ? 1 : 3)) % 4);
                return true;
            }
            @Override public boolean onSingleTapUp(android.view.MotionEvent e) {
                if (heroPage == 2) { openPoster(); return true; }
                if (heroPage == 3) { openNews(); return true; }
                return false;
            }
        });
        frame.setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        findViewById(R.id.heroCard).setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        findViewById(R.id.watchPage).setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        findViewById(R.id.posterPage).setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        findViewById(R.id.newsPage).setOnTouchListener((v, e) -> gd.onTouchEvent(e));
    }

    private int heroPage;

    /** 0 = car card, 1 = the three streaming apps, 2 = one wide rotating poster, 3 = car news. */
    private void showHeroPage(int page) {
        heroPage = page;
        watchShown = page == 1;
        findViewById(R.id.heroHomeFooter).setVisibility(page == 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.emergencySwipeButton).setVisibility(page == 0 ? View.GONE : View.VISIBLE);
        findViewById(R.id.heroCard).setVisibility(page == 0 ? View.VISIBLE : View.GONE);
        LinearLayout wp = findViewById(R.id.watchPage);
        wp.setVisibility(page == 1 ? View.VISIBLE : View.GONE);
        FrameLayout pp = findViewById(R.id.posterPage);
        pp.setVisibility(page == 2 ? View.VISIBLE : View.GONE);
        FrameLayout np = findViewById(R.id.newsPage);
        np.setVisibility(page == 3 ? View.VISIBLE : View.GONE);
        StringBuilder dots = new StringBuilder();
        for (int k = 0; k < 4; k++) dots.append(k == page ? "● " : "○ ");
        ((TextView) findViewById(R.id.heroDots)).setText(dots.toString().trim());
        if (newsTick != null) watchH.removeCallbacks(newsTick);
        if (page == 3) buildNewsPage(np);
        if (page == 1) buildWatchPage(wp);
        if (posterTick != null) watchH.removeCallbacks(posterTick);
        if (page == 2) buildPosterPage(pp);
    }

    // ------------------------------------------------------------------ demo tour (for promo videos)

    private final List<Object[]> demoSteps = new ArrayList<>();
    private int demoIdx, styleBeforeDemo;

    private void step(String shot, int ms, Runnable r) { demoSteps.add(new Object[]{shot, ms, r}); }

    /** Runs through every screen with generic data, recording the screen and saving stills to /sdcard/DriveDash/. */
    private static final int REQ_CAPTURE = 41;

    /** Ask Android's screen-recording permission first (no root needed), then run the tour. */
    private void startDemo() {
        android.media.projection.MediaProjectionManager mpm = getSystemService(android.media.projection.MediaProjectionManager.class);
        try { startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE); }
        catch (Exception e) { toast("Screen recording is not available"); }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) { toast("Recording not allowed — tour cancelled"); return; }
        RecService.log.setLength(0);
        Intent si = new Intent(this, RecService.class).putExtra("code", resultCode).putExtra("data", data);
        startForegroundService(si);
        handler.postDelayed(this::runDemo, 1500);
    }

    private void runDemo() {
        toast("Preparing the demo tour…");
        styleBeforeDemo = clockStyle;
        new Thread(() -> {
            Demo.prepare(this);
            Demo.log.setLength(0);
            Demo.on = true;
            runOnUiThread(() -> {
                demoSteps.clear();
                demoIdx = 0;
                showHeroPage(0);
                String[] faces = {"digital", "float", "analog", "solar", "weather", "calendar"};
                for (int i = 0; i < 6; i++) {
                    final int k = i;
                    step(String.format(Locale.US, "%02d_car%d_clock_%s", i + 1, k, faces[k]), 4500, () -> { Demo.car = k; applyPrefs(); setClockStyle(k); });
                }
                for (int i = 6; i < 10; i++) {
                    final int k = i;
                    step(String.format(Locale.US, "%02d_car%d", i + 1, k), 2500, () -> { Demo.car = k; applyPrefs(); setClockStyle(k == 9 ? 0 : 2); });
                }
                step("11_streaming_apps", 7000, () -> showHeroPage(1));
                step("12_poster", 8000, () -> showHeroPage(2));
                step("13_poster", 8000, () -> { });
                step("14_poster", 8000, () -> { });
                step("15_news", 9000, () -> showHeroPage(3));
                step("16_news", 9000, () -> { });
                step("17_news", 9000, () -> { });
                step("18_prayer_night", 6000, () -> { showHeroPage(0); startActivity(new Intent(this, PrayerActivity.class).putExtra("demo_theme", 0)); });
                step("19_prayer_day", 6000, () -> startActivity(new Intent(this, PrayerActivity.class).putExtra("demo_theme", 1).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
                step("20_speed_dial", 6000, () -> startActivity(new Intent(this, MessengerActivity.class)));
                step("21_phone_favourites", 6000, () -> startActivity(new Intent(this, PhoneActivity.class)));
                step("22_dashboard", 6000, () -> { startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); Demo.car = 0; applyPrefs(); setClockStyle(4); });
                step("23_dashboard_analog", 5000, () -> setClockStyle(2));
                handler.postDelayed(this::nextDemoStep, 1200);
            });
        }).start();
    }

    private void nextDemoStep() {
        if (demoIdx >= demoSteps.size()) { endDemo(); return; }
        Object[] st = demoSteps.get(demoIdx++);
        ((Runnable) st[2]).run();
        final String name = (String) st[0];
        handler.postDelayed(this::nextDemoStep, (Integer) st[1]);
    }

    private void endDemo() {
        Demo.on = false;
        stopService(new Intent(this, RecService.class));
        handler.postDelayed(() -> {
            prefs.edit().putString("demo_log", RecService.log.toString()).apply();
            toast(RecService.log.indexOf("saved") >= 0 ? "Demo video saved in Movies/DriveDash" : "Demo video failed — see Settings");
        }, 4000);
        applyPrefs();
        setClockStyle(styleBeforeDemo);
        showHeroPage(0);
    }

    // ------------------------------------------------------------------ car news page

    private static final String[] NEWS_HEAD = {"CAR NEWS", "NEW RELEASES", "MODEL YEAR ", "COMING NEXT · MODEL YEAR "};
    private static final int[] NEWS_COL = {0xFFFFFFFF, 0xFFFFC56B, 0xFF8FB8B5, 0xFFE5735F};
    private final List<List<CarNews.Item>> newsLists = new ArrayList<>();
    private Runnable newsTick;
    private int newsStep, newsGen;
    private CarNews.Item newsNow;
    private ImageView newsImg;
    private TextView newsHead, newsTitle, newsSrc, newsDots;
    private View newsContent;

    private void buildNewsPage(FrameLayout page) {
        float d = getResources().getDisplayMetrics().density;
        if (newsImg == null) {
            page.setClipToOutline(true);
            newsImg = new ImageView(this);
            newsImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            page.addView(newsImg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View shade = new View(this);
            shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x88000000, 0x00000000, 0x22000000, 0xE6000000}));
            applyDashboardGlass(shade);
            page.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            int pd = (int) (20 * d);
            col.setPadding(pd, pd, pd, (int) (34 * d));
            newsContent = col;
            page.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout top = new LinearLayout(this);
            top.setGravity(android.view.Gravity.CENTER_VERTICAL);
            ImageView ic = new ImageView(this);
            ic.setImageResource(R.drawable.ic_car_news);
            top.addView(ic, new LinearLayout.LayoutParams((int) (34 * d), (int) (34 * d)));
            newsHead = new TextView(this);
            newsHead.setTextSize(18);
            newsHead.setTypeface(null, android.graphics.Typeface.BOLD);
            newsHead.setLetterSpacing(0.12f);
            newsHead.setPadding((int) (10 * d), 0, 0, 0);
            newsHead.setShadowLayer(8, 0, 1, 0xCC000000);
            top.addView(newsHead);
            col.addView(top);
            col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
            newsTitle = new TextView(this);
            newsTitle.setTextColor(0xFFFFFFFF);
            newsTitle.setTextSize(28);
            newsTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            newsTitle.setMaxLines(3);
            newsTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            newsTitle.setShadowLayer(10, 0, 2, 0xDD000000);
            col.addView(newsTitle);
            newsSrc = new TextView(this);
            newsSrc.setTextColor(0xFFC9CED6);
            newsSrc.setTextSize(15);
            newsSrc.setPadding(0, (int) (6 * d), 0, 0);
            col.addView(newsSrc);
            newsDots = new TextView(this);
            newsDots.setTextColor(0x99FFFFFF);
            newsDots.setTextSize(12);
            newsDots.setLetterSpacing(0.3f);
            newsDots.setPadding(0, (int) (8 * d), 0, 0);
            col.addView(newsDots);
            newsTitle.setText("Loading car news…");
        }
        newsStep = 0;
        final int gen = ++newsGen;
        new Thread(() -> {
            List<List<CarNews.Item>> quick = CarNews.load(this, false);
            boolean hq = false;
            for (List<CarNews.Item> l : quick) if (!l.isEmpty()) hq = true;
            final boolean fhq = hq;
            if (fhq) runOnUiThread(() -> startNews(gen, quick));
            List<List<CarNews.Item>> fresh = CarNews.load(this, true);
            runOnUiThread(() -> {
                if (gen != newsGen) return;
                if (fhq) { synchronized (newsLists) { newsLists.clear(); newsLists.addAll(fresh); } }
                else startNews(gen, fresh);
            });
        }).start();
    }

    private void startNews(int gen, List<List<CarNews.Item>> lists) {
        if (gen != newsGen) return;
        synchronized (newsLists) { newsLists.clear(); newsLists.addAll(lists); }
        if (newsTick != null) watchH.removeCallbacks(newsTick);
        newsTick = new Runnable() {
            @Override public void run() {
                if (heroPage != 3) return;
                nextNews();
                watchH.postDelayed(this, 8000);
            }
        };
        watchH.post(newsTick);
    }

    /** Next category in turn (news → new releases → this model year → next model year), 8 s each, cross-faded. */
    private void nextNews() {
        CarNews.Item it = null;
        int cat = 0;
        synchronized (newsLists) {
            if (newsLists.isEmpty()) return;
            for (int tries = 0; tries < 4 && it == null; tries++) {
                cat = newsStep % 4;
                List<CarNews.Item> l = newsLists.get(cat);
                if (!l.isEmpty()) it = l.get((newsStep / 4) % l.size());
                newsStep++;
            }
        }
        if (it == null) { newsTitle.setText("No internet yet — car news appears once the tablet is online"); newsSrc.setText(""); return; }
        final CarNews.Item fi = it;
        final int fc = cat;
        new Thread(() -> {
            Bitmap bm = Suggest.image(this, fi.img, 1400);
            runOnUiThread(() -> {
                if (heroPage != 3) return;
                Runnable swap = () -> {
                    newsNow = fi;
                    if (bm != null) newsImg.setImageBitmap(bm);
                    int y = Calendar.getInstance().get(Calendar.YEAR);
                    newsHead.setText(fc == 2 ? NEWS_HEAD[2] + y : fc == 3 ? NEWS_HEAD[3] + (y + 1) : NEWS_HEAD[fc]);
                    newsHead.setTextColor(NEWS_COL[fc]);
                    newsTitle.setText(fi.title);
                    newsSrc.setText(fi.source);
                    StringBuilder dots = new StringBuilder();
                    for (int k = 0; k < 4; k++) dots.append(k == fc ? "●" : "○");
                    newsDots.setText(dots);
                    newsContent.setTranslationY(16 * getResources().getDisplayMetrics().density);
                    newsContent.animate().alpha(1f).translationY(0).setDuration(600).start();
                    newsImg.setScaleX(1.06f);
                    newsImg.setScaleY(1.06f);
                    newsImg.animate().alpha(.70f).setDuration(700).start();
                    newsImg.animate().scaleX(1f).scaleY(1f).setDuration(8000).start();
                };
                if (newsNow == null) { newsContent.setAlpha(0f); newsImg.setAlpha(0f); swap.run(); }
                else {
                    newsImg.animate().alpha(0f).setDuration(450).start();
                    newsContent.animate().alpha(0f).setDuration(450).withEndAction(swap).start();
                }
            });
        }).start();
    }

    private void openNews() {
        if (newsNow == null || newsNow.link.isEmpty()) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(newsNow.link))); } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ wide poster page

    private static final String[] AFF_CATS = {"nfx", "atp", "amp", "theaters", "soon"};
    private static final String[] AFF_HEAD = {"POPULAR ON", "POPULAR ON", "POPULAR ON", "POPULAR", "COMING SOON"};
    private static final String[] AFF_NAME = {"NETFLIX", "Apple TV", "Prime Video", "in Theatres", "to Theatres"};
    private static final String[] AFF_PKG = {"com.netflix.mediaclient", "com.apple.atve.androidtv.appletv", "com.amazon.avod.thirdpartyclient", null, null};
    private static final int[] AFF_COL = {0xFFE50914, 0xFFFFFFFF, 0xFF1A98FF, 0xFFFFC56B, 0xFF8FB8B5};
    private Runnable posterTick;
    private int posterGen;
    private final List<List<Suggest.Item>> affLists = new ArrayList<>();
    private int affStep;
    private Suggest.Item affNow;
    private boolean affWide;
    private int affCatNow;
    private ImageView affBlur, affPoster, affLogo;
    private TextView affHead, affName, affTitle, affSub, affDots;
    private View affContent;

    private void buildPosterPage(FrameLayout page) {
        float d = getResources().getDisplayMetrics().density;
        if (affBlur == null) {
            page.setClipToOutline(true);
            affBlur = new ImageView(this);
            affBlur.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (Build.VERSION.SDK_INT >= 31) affBlur.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(36 * d, 36 * d, android.graphics.Shader.TileMode.CLAMP));
            affBlur.setAlpha(0.55f);
            page.addView(affBlur, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View shade = new View(this);
            shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x11000000, 0x55000000, 0xB8000000}));
            applyDashboardGlass(shade);
            page.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout row = new LinearLayout(this);
            int pd = (int) (18 * d);
            row.setPadding(pd, pd, pd, pd);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            affContent = row;
            page.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            affPoster = new ImageView(this);
            affPoster.setAdjustViewBounds(true);
            affPoster.setScaleType(ImageView.ScaleType.FIT_CENTER);
            affPoster.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 14 * d); }
            });
            affPoster.setClipToOutline(true);
            affPoster.setElevation(10 * d);
            row.addView(affPoster, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            cl.setMarginStart((int) (22 * d));
            row.addView(col, cl);
            LinearLayout logoRow = new LinearLayout(this);
            logoRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            affLogo = new ImageView(this);
            logoRow.addView(affLogo, new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d)));
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            names.setPadding((int) (12 * d), 0, 0, 0);
            affHead = new TextView(this);
            affHead.setTextColor(0xCCFFFFFF);
            affHead.setTextSize(13);
            affHead.setLetterSpacing(0.15f);
            names.addView(affHead);
            affName = new TextView(this);
            affName.setTextSize(24);
            affName.setTypeface(null, android.graphics.Typeface.BOLD);
            names.addView(affName);
            logoRow.addView(names);
            col.addView(logoRow);
            col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
            affTitle = new TextView(this);
            affTitle.setTextColor(0xFFFFFFFF);
            affTitle.setTextSize(34);
            affTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            affTitle.setMaxLines(3);
            affTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            affTitle.setShadowLayer(10, 0, 2, 0xCC000000);
            col.addView(affTitle);
            affSub = new TextView(this);
            affSub.setTextColor(0xFFC9CED6);
            affSub.setTextSize(17);
            affSub.setPadding(0, (int) (6 * d), 0, 0);
            col.addView(affSub);
            affDots = new TextView(this);
            affDots.setTextColor(0x99FFFFFF);
            affDots.setTextSize(12);
            affDots.setLetterSpacing(0.3f);
            affDots.setPadding(0, (int) (14 * d), 0, 0);
            col.addView(affDots);
            affTitle.setText("Loading suggestions…");
        }
        affStep = 0;
        final int gen = ++posterGen;
        new Thread(() -> {
            // 1) instantly from the saved pool (new random order every time), 2) then refresh from the internet
            List<List<Suggest.Item>> quick = new ArrayList<>();
            for (String c : AFF_CATS) quick.add(Suggest.loadPosters(this, c, false));
            boolean haveQuick = false;
            for (List<Suggest.Item> l : quick) if (!l.isEmpty()) haveQuick = true;
            final boolean hq = haveQuick;
            if (hq) runOnUiThread(() -> {
                if (gen != posterGen) return;
                synchronized (affLists) { affLists.clear(); affLists.addAll(quick); }
                if (posterTick != null) watchH.removeCallbacks(posterTick);
                posterTick = new Runnable() {
                    @Override public void run() {
                        if (heroPage != 2) return;
                        nextPoster();
                        watchH.postDelayed(this, 7000);
                    }
                };
                watchH.post(posterTick);
            });
            List<List<Suggest.Item>> all = new ArrayList<>();
            for (String c : AFF_CATS) all.add(Suggest.loadPosters(this, c, true));
            runOnUiThread(() -> {
                if (gen != posterGen) return;
                synchronized (affLists) { affLists.clear(); affLists.addAll(all); }
                if (hq) return;   // already rotating; the bigger fresh pool is used from the next poster on
                posterTick = new Runnable() {
                    @Override public void run() {
                        if (heroPage != 2) return;
                        nextPoster();
                        watchH.postDelayed(this, 7000);
                    }
                };
                watchH.post(posterTick);
            });
        }).start();
    }

    /** Next category in turn (Netflix → Apple TV → Prime → theatres → coming soon), next title in it, cross-faded. */
    private void nextPoster() {
        Suggest.Item it = null;
        int cat = 0;
        synchronized (affLists) {
            if (affLists.isEmpty()) return;
            for (int tries = 0; tries < 5 && it == null; tries++) {
                cat = affStep % 5;
                List<Suggest.Item> l = affLists.get(cat);
                if (!l.isEmpty()) it = l.get((affStep / 5) % l.size());
                affStep++;
            }
        }
        if (it == null) { affTitle.setText("No internet yet — suggestions appear once the tablet is online"); affSub.setText(""); return; }
        final Suggest.Item fi = it;
        final int fc = cat;
        new Thread(() -> {
            Bitmap bm = Suggest.image(this, fi.img, 900);
            String wideUrl = Suggest.wide(this, fi);
            Bitmap wideBm = wideUrl.isEmpty() ? null : Suggest.image(this, wideUrl, 1400);
            runOnUiThread(() -> {
                if (heroPage != 2) return;
                Runnable swap = () -> {
                    affNow = fi;
                    affCatNow = fc;
                    affPoster.setImageBitmap(bm);
                    affBlur.setImageBitmap(wideBm != null ? wideBm : bm);
                    affWide = wideBm != null;
                    if (Build.VERSION.SDK_INT >= 31) affBlur.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                            (affWide ? 3.5f : 14) * getResources().getDisplayMetrics().density, (affWide ? 3.5f : 14) * getResources().getDisplayMetrics().density,
                            android.graphics.Shader.TileMode.CLAMP));
                    affHead.setText(AFF_HEAD[fc]);
                    affName.setText(AFF_NAME[fc]);
                    affName.setTextColor(AFF_COL[fc]);
                    android.graphics.drawable.Drawable logo = null;
                    if (AFF_PKG[fc] != null) {
                        String pk = AFF_PKG[fc];
                        for (AppPicker.App a : AppPicker.load(this)) if (a.label.toLowerCase(Locale.US).contains(AFF_NAME[fc].toLowerCase(Locale.US))) { pk = a.pkg; break; }
                        try { logo = getPackageManager().getApplicationIcon(pk); } catch (Exception ignored) { }
                    }
                    if (logo != null) { affLogo.setImageDrawable(logo); affLogo.clearColorFilter(); }
                    else { affLogo.setImageResource(R.drawable.ic_movie); affLogo.setColorFilter(AFF_COL[fc]); }
                    affTitle.setText(fi.title);
                    affSub.setText(fi.sub);
                    StringBuilder dots = new StringBuilder();
                    for (int k = 0; k < 5; k++) dots.append(k == fc ? "●" : "○");
                    affDots.setText(dots);
                    affContent.setTranslationX(24 * getResources().getDisplayMetrics().density);
                    affContent.animate().alpha(1f).translationX(0).setDuration(600).start();
                    affBlur.animate().alpha(affWide ? .72f : .58f).setDuration(800).start();
                };
                if (affNow == null) { affContent.setAlpha(0f); affBlur.setAlpha(0f); swap.run(); }
                else {
                    affBlur.animate().alpha(0f).setDuration(450).start();
                    affContent.animate().alpha(0f).translationX(-24 * getResources().getDisplayMetrics().density).setDuration(450).withEndAction(swap).start();
                }
            });
        }).start();
    }

    /** Tap: open that service's app; theatres / coming soon open the film's page. */
    private void openPoster() {
        if (affNow == null) return;
        if (AFF_PKG[affCatNow] != null) {
            String pk = AFF_PKG[affCatNow];
            for (AppPicker.App a : AppPicker.load(this)) if (a.label.toLowerCase(Locale.US).contains(AFF_NAME[affCatNow].toLowerCase(Locale.US))) { pk = a.pkg; break; }
            if (AppPicker.launch(this, pk)) return;
        }
        if (!affNow.url.isEmpty()) try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(affNow.url))); } catch (Exception ignored) { }
    }

    private final Handler watchH = new Handler(Looper.getMainLooper());
    private Runnable watchTick;

    /** Netflix, Apple TV and Prime Video cards; each card's background cycles through what's popular on that service. */
    private void buildWatchPage(LinearLayout page) {
        page.removeAllViews();
        if (watchTick != null) watchH.removeCallbacks(watchTick);
        float d = getResources().getDisplayMetrics().density;
        TextView title = new TextView(this);
        title.setText("Watch  ·  only when parked");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(24);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        page.addView(title);
        LinearLayout row = new LinearLayout(this);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rl.topMargin = (int) (12 * d);
        page.addView(row, rl);
        String[][] apps = {{"Netflix", "com.netflix.mediaclient", "nfx"}, {"Apple TV", "com.apple.atve.androidtv.appletv", "atp"}, {"Prime Video", "com.amazon.avod.thirdpartyclient", "amp"}};
        List<AppPicker.App> installed = AppPicker.load(this);
        android.content.pm.LauncherApps la = (android.content.pm.LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
        final ImageView[] bgs = new ImageView[3];
        final TextView[] titles = new TextView[3];
        final List<List<Suggest.Item>> lists = new ArrayList<>();
        for (int i = 0; i < apps.length; i++) {
            lists.add(new ArrayList<>());
            String pkg = apps[i][1];
            for (AppPicker.App a : installed) if (a.label.toLowerCase(Locale.US).contains(apps[i][0].toLowerCase(Locale.US))) { pkg = a.pkg; break; }
            FrameLayout card = new FrameLayout(this);
            card.setBackgroundResource(R.drawable.bg_tile);
            applyDashboardGlass(card);
            card.setClipToOutline(true);
        card.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top == oldBottom - oldTop) return;
            float density = getResources().getDisplayMetrics().density;
            float height = (bottom - top) / density;
            size(R.id.btnPlay, Math.max(72, Math.min(112, Math.round(height * .37f))), density);
            size(R.id.btnPrev, Math.max(62, Math.min(96, Math.round(height * .32f))), density);
            size(R.id.btnNext, Math.max(62, Math.min(96, Math.round(height * .32f))), density);
        });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (i > 0) cl.setMarginStart((int) (10 * d));
            row.addView(card, cl);

            ImageView bg = new ImageView(this);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(bg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            bgs[i] = bg;
            View shade = new View(this);
            shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x99000000, 0x11000000, 0xE6000000}));
            applyDashboardGlass(shade);
            card.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            int p = (int) (12 * d);
            col.setPadding(p, p, p, p);
            card.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout top = new LinearLayout(this);
            top.setGravity(android.view.Gravity.CENTER_VERTICAL);
            ImageView iv = new ImageView(this);
            boolean ok = true;
            try { iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg)); } catch (Exception e) { iv.setImageResource(R.drawable.ic_apps); ok = false; }
            top.addView(iv, new LinearLayout.LayoutParams((int) (40 * d), (int) (40 * d)));
            TextView name = new TextView(this);
            name.setText(ok ? apps[i][0] : apps[i][0] + " (not installed)");
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(15);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            name.setPadding((int) (8 * d), 0, 0, 0);
            name.setShadowLayer(6, 0, 1, 0xCC000000);
            top.addView(name);
            col.addView(top);
            col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
            TextView pop = new TextView(this);
            pop.setText("POPULAR ON " + apps[i][0].toUpperCase(Locale.US));
            pop.setTextColor(0xFFFFC56B);
            pop.setTextSize(11);
            pop.setLetterSpacing(0.12f);
            col.addView(pop);
            TextView mt = new TextView(this);
            mt.setText("…");
            mt.setTextColor(0xFFFFFFFF);
            mt.setTextSize(20);
            mt.setTypeface(null, android.graphics.Typeface.BOLD);
            mt.setMaxLines(2);
            mt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mt.setShadowLayer(8, 0, 2, 0xCC000000);
            col.addView(mt);
            titles[i] = mt;
            final String fp = pkg;
            card.setOnClickListener(v -> AppPicker.launch(this, fp));
            // shortcuts the app publishes for launchers (continue watching / downloads / search)
            try {
                if (ok && la != null && la.hasShortcutHostPermission()) {
                    android.content.pm.LauncherApps.ShortcutQuery q = new android.content.pm.LauncherApps.ShortcutQuery();
                    q.setPackage(pkg);
                    q.setQueryFlags(android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            | android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                            | android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
                    List<android.content.pm.ShortcutInfo> list = la.getShortcuts(q, android.os.Process.myUserHandle());
                    if (list != null && !list.isEmpty()) {
                        LinearLayout chips = new LinearLayout(this);
                        int n = 0;
                        for (android.content.pm.ShortcutInfo si : list) {
                            if (n >= 2 || si.getShortLabel() == null) continue;
                            n++;
                            TextView chip = new TextView(this);
                            chip.setText(si.getShortLabel());
                            chip.setTextColor(0xFFFFFFFF);
                            chip.setTextSize(12);
                            chip.setMaxLines(1);
                            chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
                            chip.setGravity(android.view.Gravity.CENTER);
                            chip.setBackgroundResource(R.drawable.bg_chip);
                            applyDashboardGlass(chip);
                            chip.setPadding((int) (8 * d), (int) (5 * d), (int) (8 * d), (int) (5 * d));
                            chip.setOnClickListener(v -> { try { la.startShortcut(si, null, null); } catch (Exception ignored) { } });
                            LinearLayout.LayoutParams chl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                            if (n > 1) chl.setMarginStart((int) (6 * d));
                            chips.addView(chip, chl);
                        }
                        LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        cpl.topMargin = (int) (8 * d);
                        if (n > 0) col.addView(chips, cpl);
                    }
                }
            } catch (Exception ignored) { }
        }
        // load the lists in the background, then rotate one movie every 7 s on each card
        new Thread(() -> {
            for (int i = 0; i < 3; i++) {
                List<Suggest.Item> l = Suggest.load(this, apps[i][2], false);
                if (l.isEmpty()) l = Suggest.load(this, apps[i][2], true);
                synchronized (lists) { lists.set(i, l); }
            }
            // refresh the pools from the internet in the background; next movies come from the fresh lists
            new Thread(() -> {
                for (int i = 0; i < 3; i++) {
                    List<Suggest.Item> l = Suggest.load(this, apps[i][2], true);
                    if (!l.isEmpty()) synchronized (lists) { lists.set(i, l); }
                }
            }).start();
            final int[] pos = new int[3];
            watchTick = new Runnable() {
                @Override public void run() {
                    if (!watchShown) return;
                    for (int i = 0; i < 3; i++) {
                        List<Suggest.Item> l;
                        synchronized (lists) { l = lists.get(i); }
                        if (l.isEmpty()) { titles[i].setText("Open " + apps[i][0]); continue; }
                        Suggest.Item it = l.get(pos[i] % l.size());
                        pos[i]++;
                        final int k = i;
                        new Thread(() -> {
                            Bitmap bm = Suggest.image(MainActivity.this, it.img);
                            runOnUiThread(() -> {
                                titles[k].setText(it.title);
                                if (bm != null) {
                                    bgs[k].animate().alpha(0f).setDuration(350).withEndAction(() -> {
                                        bgs[k].setImageBitmap(bm);
                                        bgs[k].animate().alpha(.70f).setDuration(500).start();
                                    }).start();
                                }
                            });
                        }).start();
                    }
                    watchH.postDelayed(this, 7000);
                }
            };
            runOnUiThread(() -> watchH.post(watchTick));
        }).start();
    }

    // ------------------------------------------------------------------ idle music look

    private boolean idleLook;

    private boolean controlsVisible;

    private void setupMediaGestures() {
        View card = findViewById(R.id.mediaCard);
        card.setClipToOutline(true);
        card.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top == oldBottom - oldTop) return;
            float density = getResources().getDisplayMetrics().density;
            float height = (bottom - top) / density;
            size(R.id.btnPlay, Math.max(72, Math.min(112, Math.round(height * .37f))), density);
            size(R.id.btnPrev, Math.max(62, Math.min(96, Math.round(height * .32f))), density);
            size(R.id.btnNext, Math.max(62, Math.min(96, Math.round(height * .32f))), density);
        });
        GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                card.performClick();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                openPlayer();
                return true;
            }
        });
        card.setOnClickListener(v -> {
            controlsVisible = !controlsVisible;
            updateMediaVisibility();
        });
        View.OnTouchListener touch = (v, event) -> gestures.onTouchEvent(event);
        card.setOnTouchListener(touch);
        findViewById(R.id.mediaTop).setOnTouchListener(touch);
        findViewById(R.id.mediaInfo).setOnTouchListener(touch);
        findViewById(R.id.ivIdle).setOnTouchListener(touch);
        findViewById(R.id.lyricsScroll).setOnTouchListener((v, event) -> {
            gestures.onTouchEvent(event);
            return false;
        });
    }

    private void updateMediaVisibility() {
        findViewById(R.id.mediaControls).setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
        seek.setVisibility(controlsVisible && !idleLook ? View.VISIBLE : View.GONE);
        findViewById(R.id.mediaInfo).setVisibility(!idleLook && !lyricsShown ? View.VISIBLE : View.INVISIBLE);
        ScrollView lyrics = findViewById(R.id.lyricsScroll);
        lyrics.setVisibility(lyricsShown ? View.VISIBLE : View.GONE);
        updateMediaArtScrim();
        findViewById(R.id.btnHideLyrics).setVisibility(lyricsShown ? View.VISIBLE : View.GONE);
        TextView button = findViewById(R.id.btnLyrics);
        button.setVisibility(!lyricsShown && !idleLook && (availableLyrics != null || lyricsTrack != null) ? View.VISIBLE : View.GONE);
        button.setText(lyricsLoading ? "Finding lyrics…" : "Show lyrics");
        TextView lines = findViewById(R.id.lyricsText);
        int bottomSpace = Math.round((controlsVisible ? 145 : 44) * getResources().getDisplayMetrics().density);
        lines.setPadding(lines.getPaddingLeft(), lines.getPaddingTop(), lines.getPaddingRight(), bottomSpace);
    }

    /** Nothing playing: show the Aymoona picture behind the controls. */
    private void setIdleLook(boolean idle) {
        View pic = findViewById(R.id.ivIdle), card = findViewById(R.id.mediaCard);
        pic.setVisibility(idle ? View.VISIBLE : View.GONE);
        if (idle == idleLook && card.getTag() != null) return;
        idleLook = idle;
        card.setTag("set");
        // see-through ringed buttons, same big size whether something plays or not
        ImageButton bp = findViewById(R.id.btnPrev), bn = findViewById(R.id.btnNext);
        bp.setBackgroundResource(R.drawable.bg_glass);
        bn.setBackgroundResource(R.drawable.bg_glass);
        btnPlay.setBackgroundResource(R.drawable.bg_glass_play);
        btnPlay.setColorFilter(0xFFFFFFFF);
        for (View button : new View[]{bp, bn, btnPlay}) applyDashboardGlass(button);
    }

    private void size(int id, int dp, float d) {
        View v = findViewById(id);
        android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
        lp.width = lp.height = (int) (dp * d);
        int pad = (int) (dp * d * 0.26f);
        v.setPadding(pad, pad, pad, pad);
        v.setLayoutParams(lp);
    }

    // ------------------------------------------------------------------ missed calls on the Phone tile

    private int missedCount;
    private static final int REQ_CALLLOG = 9;

    /** New (unseen) missed calls from the call log; they clear once you look at them in the Phone app. */
    private void updateMissed() {
        View badge = findViewById(R.id.missedBadge);
        TextView caller = findViewById(R.id.tvMissed);
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            if (!prefs.getBoolean("asked_calllog", false)) {
                prefs.edit().putBoolean("asked_calllog", true).apply();
                requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, REQ_CALLLOG);
            }
            badge.setVisibility(View.GONE);
            return;
        }
        String last = null;
        int count = 0;
        try (Cursor c = getContentResolver().query(android.provider.CallLog.Calls.CONTENT_URI,
                new String[]{android.provider.CallLog.Calls.CACHED_NAME, android.provider.CallLog.Calls.NUMBER},
                android.provider.CallLog.Calls.TYPE + "=" + android.provider.CallLog.Calls.MISSED_TYPE + " AND " + android.provider.CallLog.Calls.NEW + "=1",
                null, android.provider.CallLog.Calls.DATE + " DESC")) {
            if (c != null) {
                count = c.getCount();
                if (c.moveToFirst()) {
                    last = c.getString(0);
                    if (last == null || last.isEmpty()) last = c.getString(1);
                }
            }
        } catch (Exception ignored) { }
        missedCount = count;
        if (Demo.on) { count = 3; last = "Mom"; }
        float dd = getResources().getDisplayMetrics().density;
        ImageView ip = findViewById(R.id.icPhone);
        ViewGroup.LayoutParams lp = ip.getLayoutParams();
        int want = (int) ((count > 0 ? 64 : 104) * dd);
        if (lp.width != want) { lp.width = want; lp.height = want; ip.setLayoutParams(lp); }
        ((TextView) findViewById(R.id.tvPhoneLabel)).setTextSize(count > 0 ? 18 : 22);
        if (count > 0) {
            caller.setText(last == null || last.isEmpty() ? "Unknown caller" : last);
            badge.setVisibility(View.VISIBLE);
        } else {
            badge.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------------ account photo

    private static final int REQ_CONTACTS = 8;

    /** The tablet owner's photo ("My profile" in Contacts, the same photo the account shows in Settings). */
    private static Bitmap suBitmap(String path) {
        try {
            java.lang.Process pr = Runtime.getRuntime().exec(new String[]{"su", "-c", "cat '" + path + "'"});
            Bitmap b;
            try (InputStream in = pr.getInputStream()) { b = BitmapFactory.decodeStream(in); }
            pr.waitFor();
            return b;
        } catch (Exception e) { return null; }
    }

    private static String suOut(String cmd) {
        try {
            java.lang.Process pr = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(pr.getInputStream()))) {
                String l; while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            pr.waitFor();
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private void loadAccountPhoto() {
        ImageView iv = findViewById(R.id.ivAvatar);
        new Thread(() -> {
            Bitmap bmp = null;
            String src = "none";
            // 1) a photo chosen in Ayman Car settings always wins
            java.io.File picked = new java.io.File(getFilesDir(), "avatar.png");
            if (picked.exists()) { bmp = BitmapFactory.decodeFile(picked.getAbsolutePath()); if (bmp != null) src = "picked in Settings"; }
            // 2) Android user photo (needs root)
            if (bmp == null) { bmp = suBitmap("/data/system/users/0/photo.png"); if (bmp != null) src = "user photo"; }
            // 3) Samsung account picture (what One UI Settings shows at the top) — search its app data with root
            if (bmp == null) {
                String list = suOut("for d in /data/user/0/com.osp.app.signin /data/user_de/0/com.osp.app.signin "
                        + "/data/user/0/com.samsung.android.mobileservice /data/user/0/com.samsung.android.scloud "
                        + "/data/user/0/com.samsung.android.app.contacts /data/user/0/com.android.settings; do "
                        + "find $d -type f -size +3k -size -4000k 2>/dev/null; done");
                List<String> files = new ArrayList<>();
                for (String f : list.split("\n")) {
                    f = f.trim();
                    if (f.isEmpty() || f.endsWith(".db") || f.endsWith(".xml") || f.endsWith(".so") || f.endsWith(".jar")
                            || f.endsWith("-wal") || f.endsWith("-journal") || f.endsWith(".json") || f.contains("/code_cache/")) continue;
                    String lf = f.toLowerCase(Locale.US);
                    boolean hint = lf.contains("profile") || lf.contains("photo") || lf.contains("avatar") || lf.contains("image") || lf.contains("picture");
                    if (hint) files.add(0, f); else files.add(f);
                }
                int tries = 0;
                for (String f : files) {
                    if (++tries > 40) break;
                    Bitmap b = suBitmap(f);
                    if (b == null) continue;
                    float ratio = b.getWidth() / (float) b.getHeight();
                    if (b.getWidth() >= 64 && ratio > 0.8f && ratio < 1.25f) { bmp = b; src = f; break; }
                }
            }
            // 4) "My profile" in Contacts
            if (bmp == null && checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                try (Cursor c = getContentResolver().query(ContactsContract.Profile.CONTENT_URI,
                        new String[]{ContactsContract.Profile.PHOTO_URI, ContactsContract.Profile.PHOTO_THUMBNAIL_URI}, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        String uri = c.getString(0);
                        if (uri == null) uri = c.getString(1);
                        if (uri != null) try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) { bmp = BitmapFactory.decodeStream(in); if (bmp != null) src = "contacts profile"; }
                    }
                } catch (Exception ignored) { }
            }
            prefs.edit().putString("avatar_src", src).apply();
            final Bitmap fb = bmp;
            runOnUiThread(() -> {
                if (fb != null) { iv.setImageBitmap(fb); iv.setClipToOutline(true); iv.setVisibility(View.VISIBLE); }
                else iv.setVisibility(View.GONE);
            });
        }).start();
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED && !prefs.getBoolean("asked_contacts", false)) {
            prefs.edit().putBoolean("asked_contacts", true).apply();
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}, REQ_CONTACTS);
        }
    }

    // ------------------------------------------------------------------ clock, dates, battery

    private void updateClock() {
        Calendar c = Calendar.getInstance();
        Date d = c.getTime();
        boolean h24 = prefs.getBoolean("h24", false);
        int hr = h24 ? c.get(Calendar.HOUR_OF_DAY) : c.get(Calendar.HOUR);
        if (!h24 && hr == 0) hr = 12;
        String hh = h24 ? String.format(Locale.US, "%02d", hr) : String.valueOf(hr);
        tvTime.setText(hh + ":" + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE)));
        tvDateG.setText(fmtG.format(d));
        tvDateH.setText(fmtH.format(d) + " AH");
        int hod = c.get(Calendar.HOUR_OF_DAY);
        String hello = (hod >= 4 && hod < 12) ? "Good morning" : (hod >= 12 && hod < 17) ? "Good afternoon" : "Good evening";
        tvGreeting.setText(hello + ", " + (Demo.on ? Demo.NAME : prefs.getString("greet", getString(R.string.def_greet))));
        // weather style
        String t = tvTime.getText().toString();
        tvWTime.setText(t);
        tvWDate.setText(fmtG.format(d));
        tvWHijri.setText(fmtH.format(d) + " AH");
        if (faces != null) for (ClockFace f : faces) if (f.getVisibility() == View.VISIBLE) f.invalidate();
    }

    private long lastChimeHour = Long.MIN_VALUE;
    private MediaPlayer clockChime;
    private static final int REQ_DASHBOARD_PERMISSIONS = 25;

    private void askForDashboardPermissions() {
        if (locationPromptPending) return;
        List<String> requests = new ArrayList<>();
        SharedPreferences.Editor edit = prefs.edit();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("prayer_notifications_prompted", false)) {
            requests.add(Manifest.permission.POST_NOTIFICATIONS);
            edit.putBoolean("prayer_notifications_prompted", true);
        }
        if (hasMultipleModems() && checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("dual_sim_permission_prompted", false)) {
            requests.add(Manifest.permission.READ_PHONE_STATE);
            edit.putBoolean("dual_sim_permission_prompted", true);
        }
        if (!requests.isEmpty()) {
            edit.apply();
            requestPermissions(requests.toArray(new String[0]), REQ_DASHBOARD_PERMISSIONS);
        }
    }

    @SuppressWarnings("deprecation")
    private boolean hasMultipleModems() {
        TelephonyManager manager = getSystemService(TelephonyManager.class);
        if (manager == null) return false;
        try {
            return (Build.VERSION.SDK_INT >= 30 ? manager.getActiveModemCount() : manager.getPhoneCount()) > 1;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private void playHourlyChime() {
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.MINUTE) != 0 || Demo.on) return;
        long hour = (now.getTimeInMillis() + now.get(Calendar.ZONE_OFFSET) + now.get(Calendar.DST_OFFSET)) / 3_600_000L;
        if (hour == lastChimeHour) return;
        lastChimeHour = hour;
        releaseClockChime();
        try {
            AudioAttributes sound = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            clockChime = MediaPlayer.create(this, R.raw.clock_chime, sound, 0);
            if (clockChime == null) return;
            clockChime.setOnCompletionListener(player -> releaseClockChime());
            clockChime.setVolume(.60f, .60f);
            clockChime.start();
        } catch (RuntimeException ignored) {
            releaseClockChime();
        }
    }

    private void releaseClockChime() {
        if (clockChime == null) return;
        clockChime.release();
        clockChime = null;
    }

    private void updateBattery(Intent b) {
        if (b == null) return;
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        if (level < 0 || scale <= 0) return;
        statusRing.setBattery(Math.min(100, level * 100 / scale), status == BatteryManager.BATTERY_STATUS_CHARGING);
    }

    /** Update the radio indicators from system state without launching a settings screen. */
    @SuppressWarnings("deprecation")
    private void updateSignal() {
        boolean airplane = Settings.Global.getInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
        int wifi = -1;
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            android.net.wifi.WifiInfo info = wm == null || !wm.isWifiEnabled() ? null : wm.getConnectionInfo();
            if (info != null && info.getSupplicantState() == android.net.wifi.SupplicantState.COMPLETED) {
                int rssi = info.getRssi();
                wifi = rssi >= -55 ? 3 : rssi >= -67 ? 2 : rssi >= -78 ? 1 : 0;
            }
        } catch (RuntimeException ignored) { }
        TelephonyManager phone = getSystemService(TelephonyManager.class);
        List<SubscriptionInfo> activeSubscriptions = activeSubscriptions();
        int count = Math.max(1, Math.min(2, activeSubscriptions.size()));
        int[] levels = new int[count];
        String[] operators = new String[count];
        for (int i = 0; i < count; i++) {
            SubscriptionInfo sim = activeSubscriptions.isEmpty() ? null : activeSubscriptions.get(i);
            TelephonyManager radio = phone;
            levels[i] = -1;
            operators[i] = "";
            if (phone == null) continue;
            try {
                if (sim != null) radio = phone.createForSubscriptionId(sim.getSubscriptionId());
                String operator = airplane ? "" : radio.getNetworkOperatorName();
                if (operator == null || operator.trim().isEmpty()) operator = radio.getSimOperatorName();
                if ((operator == null || operator.trim().isEmpty()) && sim != null && sim.getCarrierName() != null) {
                    operator = sim.getCarrierName().toString();
                }
                if (sim != null && (operator == null || operator.trim().isEmpty())) operator = "SIM " + (i + 1);
                operators[i] = operator == null ? "" : operator.trim();
                if (!airplane && Build.VERSION.SDK_INT >= 28
                        && (sim != null || radio.getSimState() == TelephonyManager.SIM_STATE_READY)) {
                    SignalStrength signal = radio.getSignalStrength();
                    if (signal != null) levels[i] = signal.getLevel();
                }
            } catch (RuntimeException ignored) { }
        }
        statusRing.setSignal(wifi, levels, airplane, operators);
    }

    private List<SubscriptionInfo> activeSubscriptions() {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return java.util.Collections.emptyList();
        }
        SubscriptionManager manager = getSystemService(SubscriptionManager.class);
        if (manager == null) return java.util.Collections.emptyList();
        try {
            List<SubscriptionInfo> active = manager.getActiveSubscriptionInfoList();
            if (active == null) return java.util.Collections.emptyList();
            List<SubscriptionInfo> ordered = new ArrayList<>(active);
            ordered.sort(java.util.Comparator.comparingInt(SubscriptionInfo::getSimSlotIndex));
            return ordered;
        } catch (RuntimeException ignored) {
            return java.util.Collections.emptyList();
        }
    }

    private static final String WIFI_CONTROL_PACKAGE = "com.ayman.carhome.wificontrol";
    private boolean wifiTogglePending;

    @SuppressWarnings("deprecation")
    private void toggleWifi() {
        if (wifiTogglePending) return;
        WifiManager wifi = getApplicationContext().getSystemService(WifiManager.class);
        if (wifi == null) {
            toast("Wi-Fi unavailable");
            return;
        }
        int state = wifi.getWifiState();
        if (state == WifiManager.WIFI_STATE_ENABLING || state == WifiManager.WIFI_STATE_DISABLING) return;
        boolean enabled = state != WifiManager.WIFI_STATE_ENABLED;
        try {
            if (wifi.setWifiEnabled(enabled)) return;
        } catch (SecurityException ignored) { }
        Intent command = new Intent("com.ayman.carhome.action.SET_WIFI")
                .setClassName(WIFI_CONTROL_PACKAGE, WIFI_CONTROL_PACKAGE + ".WifiToggleReceiver")
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra("enabled", enabled);
        wifiTogglePending = true;
        try {
            sendOrderedBroadcast(command, null, new BroadcastReceiver() {
                @Override public void onReceive(Context context, Intent intent) {
                    wifiTogglePending = false;
                    if (getResultCode() == RESULT_OK) updateSignal();
                    else toast("Direct Wi-Fi control is unavailable");
                }
            }, handler, RESULT_CANCELED, null, null);
        } catch (SecurityException denied) {
            wifiTogglePending = false;
            toast("Direct Wi-Fi control is unavailable");
        }
    }

    private AirplaneControl directAirplane;
    private android.app.Dialog airplaneDialog;

    private void confirmAirplaneMode() {
        boolean on = Settings.Global.getInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        showAirplaneCard(on ? "Turn off airplane mode?" : "Turn on airplane mode?",
                on ? "Reconnect the tablet to the mobile network." : "Disconnect the tablet from the mobile network.",
                on ? "Turn off" : "Turn on", () -> changeAirplaneMode(!on));
    }

    private void changeAirplaneMode(boolean enabled) {
        if (directAirplane == null) directAirplane = new AirplaneControl(this);
        directAirplane.setEnabled(enabled, result -> {
            if (isFinishing() || isDestroyed()) return;
            if (result == AirplaneControl.Result.CHANGED) {
                updateSignal();
                handler.postDelayed(this::updateSignal, 400);
                return;
            }
            String message;
            if (result == AirplaneControl.Result.SERVICE_UNAVAILABLE) {
                message = "Start Shizuku, then try again to let AymanCar change airplane mode directly.";
            } else if (result == AirplaneControl.Result.PERMISSION_DENIED) {
                message = "Allow AymanCar in Shizuku before using direct airplane mode control.";
            } else {
                message = "Android did not change airplane mode. Please try again.";
            }
            showAirplaneCard("Airplane mode", message, "OK", null);
        });
    }

    private void showAirplaneCard(String heading, String message, String accept, Runnable confirmed) {
        if (airplaneDialog != null) airplaneDialog.dismiss();
        android.app.Dialog dialog = new android.app.Dialog(this);
        airplaneDialog = dialog;
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_dashboard_call_shortcut);
        card.setPadding(dpForAirplane(24), dpForAirplane(17), dpForAirplane(24), dpForAirplane(15));
        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextSize(25);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xffffe19b);
        card.addView(title);
        TextView explanation = new TextView(this);
        explanation.setText(message);
        explanation.setTextSize(17);
        explanation.setTextColor(Color.WHITE);
        explanation.setPadding(0, dpForAirplane(8), 0, dpForAirplane(12));
        card.addView(explanation);
        LinearLayout choices = new LinearLayout(this);
        choices.setGravity(android.view.Gravity.END);
        card.addView(choices, new LinearLayout.LayoutParams(-1, -2));
        if (confirmed != null) addAirplaneChoice(choices, "Cancel", dialog::dismiss);
        addAirplaneChoice(choices, accept, () -> {
            dialog.dismiss();
            if (confirmed != null) confirmed.run();
        });
        dialog.setOnDismissListener(d -> {
            if (airplaneDialog == dialog) airplaneDialog = null;
        });
        dialog.setContentView(card);
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(Math.min(dpForAirplane(460), getResources().getDisplayMetrics().widthPixels - dpForAirplane(30)), -2);
        }
    }

    private void addAirplaneChoice(LinearLayout row, String label, Runnable action) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextSize(17);
        button.setTextColor(Color.WHITE);
        button.setGravity(android.view.Gravity.CENTER);
        button.setPadding(dpForAirplane(18), 0, dpForAirplane(18), 0);
        button.setBackgroundResource(R.drawable.bg_chip);
        button.setFocusable(true);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dpForAirplane(48));
        lp.setMarginStart(dpForAirplane(8));
        row.addView(button, lp);
    }

    private int dpForAirplane(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            switch (intent.getAction()) {
                case Intent.ACTION_BATTERY_CHANGED:
                    updateBattery(intent);
                    break;
                case Intent.ACTION_AIRPLANE_MODE_CHANGED:
                case WifiManager.NETWORK_STATE_CHANGED_ACTION:
                case WifiManager.RSSI_CHANGED_ACTION:
                case WifiManager.WIFI_STATE_CHANGED_ACTION:
                    updateSignal();
                    break;
                case Intent.ACTION_TIME_TICK:
                    updateClock();
                    playHourlyChime();
                    break;
                default:
                    updateClock();
            }
        }
    };

    private void registerReceivers() {
        if (receiversOn) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.RSSI_CHANGED_ACTION);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        Intent sticky = Build.VERSION.SDK_INT >= 33
                ? registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                : registerReceiver(receiver, filter);
        updateBattery(sticky);
        receiversOn = true;
    }

    private void unregisterReceivers() {
        if (!receiversOn) return;
        try { unregisterReceiver(receiver); } catch (IllegalArgumentException ignored) { }
        receiversOn = false;
    }

    private void updateNotificationBadges() {
        showNotificationCount(R.id.msgsBadge, MediaListener.countFor(dockPkg("msgs")));
        showNotificationCount(R.id.msgrBadge, MediaListener.countFor(Recents.social(this)));
    }

    private void showNotificationCount(int id, int count) {
        TextView badge = findViewById(id);
        if (count == 0) {
            badge.setVisibility(View.GONE);
            return;
        }
        String text = String.valueOf(count);
        if (!text.contentEquals(badge.getText())) badge.setText(text);
        badge.setVisibility(View.VISIBLE);
    }

    private static final float DRIVING_START_METRES_PER_SECOND = 2.8f;
    private static final float DRIVING_STOP_METRES_PER_SECOND = 0.8f;
    private LocationManager drivingLocationManager;
    private boolean driving, locationPromptPending;
    private int movingFixes;
    private long stationarySince = -1;
    private final LocationListener drivingLocation = new LocationListener() {
        @Override public void onLocationChanged(Location location) { onDrivingLocation(location); }
        @Override public void onProviderEnabled(String provider) { }
        @Override public void onProviderDisabled(String provider) { }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
    };

    private void onDrivingLocation(Location location) {
        if (Demo.on || !location.hasSpeed()) return;
        long age = SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
        if (age < 0 || age > 10_000_000_000L || (location.hasAccuracy() && location.getAccuracy() > 60)) return;
        if (location.getSpeed() >= DRIVING_START_METRES_PER_SECOND) {
            stationarySince = -1;
            if (!driving && ++movingFixes >= 2) {
                driving = true;
                displayClockStyle(5);
            }
        } else {
            movingFixes = 0;
            if (location.getSpeed() <= DRIVING_STOP_METRES_PER_SECOND && driving) {
                long now = SystemClock.elapsedRealtime();
                if (stationarySince < 0) stationarySince = now;
                if (now - stationarySince >= 30_000) {
                    driving = false;
                    displayClockStyle(prefs.getInt("clockStyle", 0));
                }
            } else {
                stationarySince = -1;
            }
        }
    }

    private void startDrivingMonitor(boolean allowPrompt) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (allowPrompt) askForDashboardLocation();
            return;
        }
        if (drivingLocationManager != null) return;
        LocationManager manager = getSystemService(LocationManager.class);
        if (manager == null) return;
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, drivingLocation);
            drivingLocationManager = manager;
        } catch (IllegalArgumentException | SecurityException ignored) { }
    }

    private void stopDrivingMonitor() {
        if (drivingLocationManager == null) return;
        drivingLocationManager.removeUpdates(drivingLocation);
        drivingLocationManager = null;
        movingFixes = 0;
        stationarySince = -1;
    }

    private void askForDashboardLocation() {
        if (locationPromptPending || prefs.getBoolean("dashboard_location_prompted", false)) return;
        locationPromptPending = true;
        prefs.edit().putBoolean("dashboard_location_prompted", true).apply();
        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
    }

    // ------------------------------------------------------------------ clock styles

    // order: 0 Digital · 1 Float · 2 Analog · 3 Solar · 4 Weather · 5 Calendar
    private void setClockStyle(int st) {
        if (driving && !Demo.on) {
            displayClockStyle(5);
            return;
        }
        prefs.edit().putInt("clockStyle", st).apply();
        displayClockStyle(st);
    }

    private void displayClockStyle(int st) {
        st = Math.max(0, Math.min(st, STYLES - 1));
        clockStyle = st;
        styleStandby.setVisibility(st == 0 ? View.VISIBLE : View.GONE);
        styleWeather.setVisibility(st == 4 ? View.VISIBLE : View.GONE);
        int[] faceIdx = {1, 2, 3, 5};
        for (int i = 0; i < faces.length; i++) {
            boolean on = st == faceIdx[i];
            faces[i].setVisibility(on ? View.VISIBLE : View.GONE);
            faces[i].setRunning(on);
        }
        StringBuilder dots = new StringBuilder();
        for (int i = 0; i < STYLES; i++) dots.append(i == st ? "● " : "○ ");
        tvStyleDots.setText(dots.toString().trim());
        weatherView.setRunning(st == 4);
        if (st == 4) {
            showCachedWeather();
            if (System.currentTimeMillis() - lastWeatherFetch > 20 * 60 * 1000L) fetchWeather();
        }
    }

    private void showCachedWeather() {
        int code = prefs.getInt("w_code", -1);
        if (code < 0) { weatherView.setWeather(WeatherView.CLEAR, isDayNow()); tvWTemp.setText("Weather loading…"); return; }
        weatherView.setWeather(WeatherView.kindFor(code), prefs.getBoolean("w_day", isDayNow()));
        tvWTemp.setText(Math.round(prefs.getFloat("w_temp", 0)) + "°  " + WeatherView.label(code));
    }

    private static boolean isDayNow() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= 6 && h < 18;
    }

    private static final int REQ_LOC = 7;

    private void fetchWeather() {
        lastWeatherFetch = System.currentTimeMillis();
        double[] ll = location();
        if (ll == null) return;
        final double lat = ll[0], lon = ll[1];
        new Thread(() -> {
            try {
                URL u = new URL(String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code,is_day",
                        lat, lon));
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                StringBuilder b = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) b.append(line);
                }
                JSONObject cur = new JSONObject(b.toString()).getJSONObject("current");
                float temp = (float) cur.getDouble("temperature_2m");
                int code = cur.getInt("weather_code");
                boolean day = cur.optInt("is_day", 1) == 1;
                prefs.edit().putFloat("w_temp", temp).putInt("w_code", code).putBoolean("w_day", day).apply();
                runOnUiThread(this::showCachedWeather);
            } catch (Exception e) {
                lastWeatherFetch = System.currentTimeMillis() - 18 * 60 * 1000L; // retry in ~2 minutes
            }
        }).start();
    }

    /** Last known position; asks for location permission the first time. Falls back to the Home coordinates. */
    private double[] location() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askForDashboardLocation();
        } else {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                Location best = null;
                for (String pr : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                    Location l = lm.getLastKnownLocation(pr);
                    if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                }
                if (best != null) {
                    String coordinates = best.getLatitude() + "," + best.getLongitude();
                    if (!coordinates.equals(prefs.getString("w_ll", ""))) {
                        prefs.edit().putString("w_ll", coordinates).apply();
                        PrayerAlerts.schedule(this);
                    }
                    return new double[]{best.getLatitude(), best.getLongitude()};
                }
            } catch (SecurityException | IllegalArgumentException ignored) { }
        }
        for (String k : new String[]{"w_ll", "home", "work"}) {
            String v = prefs.getString(k, "").trim();
            if (isCoords(v)) {
                String[] parts = v.split(",");
                return new double[]{Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim())};
            }
        }
        return null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOC) {
            locationPromptPending = false;
            startDrivingMonitor(false);
            if (clockStyle == 4) fetchWeather();
            askForDashboardPermissions();
        }
        if (requestCode == REQ_DASHBOARD_PERMISSIONS) updateSignal();
        if (requestCode == REQ_CONTACTS) loadAccountPhoto();
        if (requestCode == REQ_CALLLOG) updateMissed();
    }

    // ------------------------------------------------------------------ app buttons

    private void bindCategory(int id, String cat) {
        View v = findViewById(id);
        v.setOnClickListener(x -> openCategory(cat));
        v.setOnLongClickListener(x -> { AppPicker.show(this, cat, false, this::refreshDockIcons); return true; });
    }

    private void openCategory(String cat) {
        if (!AppPicker.launch(this, Prefs.pkg(this, cat))) AppPicker.show(this, cat, true, null);
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    // ------------------------------------------------------------------ phone + favourites

    private void showPhoneDialog() {
        final List<String> names = new ArrayList<>();
        final List<String> nums = new ArrayList<>();
        for (int i = 1; i <= Prefs.FAVS; i++) {
            String n = prefs.getString("fav" + i + "_n", "").trim();
            String p = prefs.getString("fav" + i + "_p", "").trim();
            if (!p.isEmpty()) { names.add(n.isEmpty() ? p : n); nums.add(p); }
        }
        names.add("☎  Dial pad");
        names.add("✎  Edit favourites");
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Phone")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which < nums.size()) contactActions(names.get(which), nums.get(which));
                    else if (which == nums.size()) dial("");
                    else openSettings();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void contactActions(String name, String number) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(name)
                .setItems(new String[]{"📞  Call", "💬  WhatsApp"}, (d, which) -> {
                    if (which == 0) dial(number);
                    else openWhatsApp(number);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void dial(String number) {
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
        } catch (ActivityNotFoundException e) {
            toast("No phone app on this tablet");
        }
    }

    private void openWhatsApp(String number) {
        String digits = number.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) digits = digits.substring(2);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits));
        i.setPackage(Prefs.pkg(this, Prefs.WA));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            i.setPackage(null);
            try { startActivity(i); } catch (ActivityNotFoundException e2) { toast("WhatsApp is not installed"); }
        }
    }

    // ------------------------------------------------------------------ navigation

    private static boolean isCoords(String s) {
        return s.matches("\\s*-?\\d+(\\.\\d+)?\\s*,\\s*-?\\d+(\\.\\d+)?\\s*");
    }

    private void navigateTo(String key) {
        String dst = prefs.getString(key, "").trim();
        if (dst.isEmpty()) {
            toast("Add your " + ("home".equals(key) ? "Home" : "Work") + " location in Settings");
            openSettings();
            return;
        }
        boolean coords = isCoords(dst);
        String q = coords ? dst.replace(" ", "") : Uri.encode(dst);
        String pkg = Prefs.pkg(this, Prefs.MAPS);
        Intent i;
        if ("com.waze".equals(pkg)) {
            i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?" + (coords ? "ll=" : "q=") + q + "&navigate=yes"));
            i.setPackage("com.waze");
        } else {
            i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + q + "&mode=d"));
            i.setPackage("com.google.android.apps.maps");
        }
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            i.setPackage(null);
            try { startActivity(i); } catch (ActivityNotFoundException e2) { toast("No maps app installed"); }
        }
    }

    // ------------------------------------------------------------------ music (media session)

    private ComponentName listener() {
        return new ComponentName(this, MediaListener.class);
    }

    private boolean hasMusicAccess() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(getPackageName());
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = this::pickController;

    private final MediaController.Callback mediaCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { renderMedia(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { renderMedia(); }
        @Override public void onSessionDestroyed() { setController(null); }
    };

    private void connectMedia() {
        if (msm == null || !hasMusicAccess()) { setController(null); return; }
        try {
            msm.addOnActiveSessionsChangedListener(sessionsChanged, listener(), handler);
            pickController(msm.getActiveSessions(listener()));
        } catch (SecurityException e) {
            setController(null);
        }
    }

    private void disconnectMedia() {
        try { if (msm != null) msm.removeOnActiveSessionsChangedListener(sessionsChanged); } catch (Exception ignored) { }
        setController(null);
    }

    /** Prefer the chosen player while it is active; otherwise follow the media playing now. */
    private void pickController(List<MediaController> list) {
        MediaController preferred = null, active = null;
        String want = Prefs.pkg(this, Prefs.MUSIC);
        if (list != null) for (MediaController candidate : list) {
            boolean chosen = candidate.getPackageName().equals(want);
            if (chosen) preferred = candidate;
            PlaybackState state = candidate.getPlaybackState();
            if (state == null || (state.getState() != PlaybackState.STATE_PLAYING
                    && state.getState() != PlaybackState.STATE_BUFFERING)) continue;
            if (chosen) { active = candidate; break; }
            if (active == null) active = candidate;
        }
        MediaController best = active != null ? active : preferred;
        if (browserCtl != null && (want == null || !want.equals(browserCtl.getPackageName()))) browserCtl = null;
        if (best == null && browserCtl != null) best = browserCtl;
        if (controller != null && best != null && controller.getSessionToken().equals(best.getSessionToken())) return;
        setController(best);
    }

    private android.media.browse.MediaBrowser browser;
    private MediaController browserCtl;

    /**
     * Nothing from the chosen app is active yet: connect to its media service and press play there,
     * so it resumes its own last song (YouTube Music, Spotify, Anghami… all support this).
     * Falls back to a media-button aimed only at that app.
     */
    private void wakeMusicApp(int keyCode) {
        String pkg = Prefs.pkg(this, Prefs.MUSIC);
        if (pkg == null) { openCategory(Prefs.MUSIC); return; }
        android.content.ComponentName svc = null;
        List<android.content.pm.ResolveInfo> rs = getPackageManager().queryIntentServices(
                new Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0);
        if (rs != null && !rs.isEmpty()) svc = new android.content.ComponentName(pkg, rs.get(0).serviceInfo.name);
        if (svc == null) { mediaButtonTo(pkg, keyCode); return; }
        if (browser != null) try { browser.disconnect(); } catch (Exception ignored) { }
        final android.media.browse.MediaBrowser[] holder = new android.media.browse.MediaBrowser[1];
        holder[0] = new android.media.browse.MediaBrowser(this, svc, new android.media.browse.MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() {
                try {
                    browserCtl = new MediaController(MainActivity.this, holder[0].getSessionToken());
                    MediaController.TransportControls tc = browserCtl.getTransportControls();
                    if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) tc.skipToNext();
                    else if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) tc.skipToPrevious();
                    else tc.play();
                    setController(browserCtl);
                } catch (Exception e) { mediaButtonTo(pkg, keyCode); }
            }
            @Override public void onConnectionFailed() { mediaButtonTo(pkg, keyCode); }
            @Override public void onConnectionSuspended() { browserCtl = null; }
        }, null);
        browser = holder[0];
        try { browser.connect(); } catch (Exception e) { mediaButtonTo(pkg, keyCode); }
        handler.postDelayed(() -> {
            if (msm != null && hasMusicAccess()) try { pickController(msm.getActiveSessions(listener())); } catch (SecurityException ignored) { }
        }, 1500);
    }

    private void mediaButtonTo(String pkg, int keyCode) {
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg);
            i.putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(action, keyCode));
            try { sendBroadcast(i); } catch (Exception ignored) { }
        }
        handler.postDelayed(() -> {
            if (msm != null && hasMusicAccess()) try { pickController(msm.getActiveSessions(listener())); } catch (SecurityException ignored) { }
        }, 1500);
    }

    private void setController(MediaController c) {
        if (controller != null) {
            try { controller.unregisterCallback(mediaCallback); } catch (Exception ignored) { }
        }
        controller = c;
        if (c != null) c.registerCallback(mediaCallback, handler);
        renderMedia();
    }

    private boolean isPlaying() {
        if (controller == null) return false;
        PlaybackState s = controller.getPlaybackState();
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    private void renderMedia() {
        setIdleLook(controller == null && hasMusicAccess());
        if (controller == null) {
            setLyricsTrack(null, null);
            tvNow.setText("MUSIC");
            tvTitle.setText("Nothing playing");
            tvArtist.setText("Double-tap to open your player");
            showMediaArt(null, null);
            btnPlay.setImageResource(R.drawable.ic_play);
            seek.setProgress(0, 0);
            return;
        }
        MediaMetadata m = controller.getMetadata();
        String pkg = controller.getPackageName();
        setLyricsTrack(pkg, m);
        String title = null, artist = null;
        Bitmap art = null;
        if (m != null) {
            title = m.getString(MediaMetadata.METADATA_KEY_TITLE);
            artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null) artist = m.getString(MediaMetadata.METADATA_KEY_ALBUM);
            art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        }
        tvNow.setText("NOW PLAYING · " + appLabel(pkg).toUpperCase(Locale.US));
        tvTitle.setText(title != null ? title : appLabel(pkg));
        tvArtist.setText(artist != null ? artist : "");
        showMediaArt(art, pkg);
        btnPlay.setImageResource(isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        updateProgress();
    }

    private void showMediaArt(Bitmap art, String pkg) {
        ImageView backdrop = findViewById(R.id.ivTrackBackdrop);
        boolean hasArtwork = art != null;
        backdrop.setImageBitmap(art);
        backdrop.setVisibility(hasArtwork ? View.VISIBLE : View.GONE);
        updateMediaArtScrim();
        findViewById(R.id.mediaArtSpace).setVisibility(hasArtwork ? View.VISIBLE : View.GONE);
        ivArt.setVisibility(hasArtwork ? View.GONE : View.VISIBLE);
        if (!hasArtwork) setArtIcon(pkg);
    }

    private void updateMediaArtScrim() {
        boolean hasArtwork = findViewById(R.id.ivTrackBackdrop).getVisibility() == View.VISIBLE;
        findViewById(R.id.mediaArtScrim).setVisibility(hasArtwork && !lyricsShown ? View.VISIBLE : View.GONE);
    }

    private void setArtIcon(String pkg) {
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        ivArt.setPadding(pad, pad, pad, pad);
        if (pkg != null) {
            try {
                ivArt.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
                return;
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        ivArt.setImageResource(R.drawable.ic_music);
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    private void updateProgress() {
        if (controller == null) { seek.setProgress(0, 0); return; }
        MediaMetadata m = controller.getMetadata();
        PlaybackState st = controller.getPlaybackState();
        long dur = m != null ? m.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0;
        if (st == null || dur <= 0) { seek.setProgress(0, 0); return; }
        seek.setProgress(Math.min(dur, playbackPosition(st)), dur);
    }

    private long playbackPosition(PlaybackState state) {
        if (state == null) return 0;
        long position = state.getPosition();
        if (state.getState() == PlaybackState.STATE_PLAYING && state.getLastPositionUpdateTime() > 0) {
            position += (long) ((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime()) * state.getPlaybackSpeed());
        }
        return Math.max(0, position);
    }

    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            updateProgress();
            volume.refresh();
            updateNotificationBadges();
            if (++ticks % 3 == 0) updateSignal();
            if (ticks % 10 == 0) {
                updateMissed();
                if (msm != null && hasMusicAccess()) {
                    try { pickController(msm.getActiveSessions(listener())); } catch (SecurityException ignored) { }
                }
            }
            if (clockStyle == 4 && System.currentTimeMillis() - lastWeatherFetch > 20 * 60 * 1000L) fetchWeather();
            handler.postDelayed(this, 1000);
        }
    };

    private void playPause() {
        if (controller != null) {
            if (isPlaying()) controller.getTransportControls().pause();
            else controller.getTransportControls().play();
        } else {
            // Nothing from the chosen app is active: make that app resume its own last song
            wakeMusicApp(KeyEvent.KEYCODE_MEDIA_PLAY);
        }
    }

    private void skip(boolean next) {
        if (controller != null) {
            if (next) controller.getTransportControls().skipToNext();
            else controller.getTransportControls().skipToPrevious();
        } else {
            wakeMusicApp(next ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        }
    }

    private void sendMediaKey(int code) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private void openPlayer() {
        if (controller != null && AppPicker.launch(this, controller.getPackageName())) return;
        openCategory(Prefs.MUSIC);
    }

    private MediaLyrics.Track lyricsTrack;
    private String lyricsKey;
    private MediaLyrics.Timed availableLyrics;
    private boolean lyricsShown, lyricsLoading;
    private int lyricsRequest;
    private int highlightedCue = Integer.MIN_VALUE;
    private android.animation.ValueAnimator lyricsScrollAnimation;
    private ForegroundColorSpan lyricsHighlight;
    private final Runnable lyricsTick = new Runnable() {
        @Override public void run() {
            if (!lyricsShown) return;
            updateLyricsHighlight();
            handler.postDelayed(this, 180);
        }
    };

    private void setLyricsTrack(String pkg, MediaMetadata metadata) {
        MediaLyrics.Track track = MediaLyrics.track(metadata);
        MediaLyrics.Timed embedded = MediaLyrics.embedded(metadata);
        String mediaId = metadata == null ? null : metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
        String key = pkg == null ? null : pkg + "|" + (track == null ? "" : track.key()) + "|" + mediaId;
        if (!java.util.Objects.equals(key, lyricsKey)) {
            lyricsRequest++;
            lyricsKey = key;
            lyricsShown = false;
            handler.removeCallbacks(lyricsTick);
            lyricsLoading = false;
            availableLyrics = embedded;
        } else if (availableLyrics == null) {
            availableLyrics = embedded;
        }
        lyricsTrack = track;
        updateMediaVisibility();
    }

    private void toggleLyrics() {
        if (lyricsShown) {
            lyricsShown = false;
            handler.removeCallbacks(lyricsTick);
            updateMediaVisibility();
            return;
        }
        if (availableLyrics != null) {
            showLyrics();
            return;
        }
        if (lyricsTrack == null || lyricsLoading) return;
        MediaLyrics.Track track = lyricsTrack;
        int request = ++lyricsRequest;
        lyricsLoading = true;
        updateMediaVisibility();
        MediaLyricsCache.load(this, track, true, result -> {
            if (request != lyricsRequest || isFinishing() || isDestroyed()) return;
            lyricsLoading = false;
            availableLyrics = result;
            if (result == null) {
                updateMediaVisibility();
                toast("Synced lyrics unavailable for this track");
            } else {
                showLyrics();
            }
        });
    }

    private void showLyrics() {
        lyricsShown = true;
        highlightedCue = Integer.MIN_VALUE;
        LyricsTextView lines = findViewById(R.id.lyricsText);
        lines.setText(availableLyrics.text(), TextView.BufferType.SPANNABLE);
        lines.showCue(-1, -1);
        lyricsHighlight = new ForegroundColorSpan(0xfffff6df);
        ((ScrollView) findViewById(R.id.lyricsScroll)).scrollTo(0, 0);
        updateMediaVisibility();
        handler.removeCallbacks(lyricsTick);
        lyricsTick.run();
    }

    private void updateLyricsHighlight() {
        if (availableLyrics == null || controller == null) return;
        int current = availableLyrics.indexAt(playbackPosition(controller.getPlaybackState()));
        if (current == highlightedCue) return;
        highlightedCue = current;
        LyricsTextView text = findViewById(R.id.lyricsText);
        ScrollView scroll = findViewById(R.id.lyricsScroll);
        if (!(text.getText() instanceof android.text.Spannable)) return;
        android.text.Spannable words = (android.text.Spannable) text.getText();
        if (lyricsHighlight == null) return;
        words.removeSpan(lyricsHighlight);
        MediaLyrics.Cue cue = current >= 0 ? availableLyrics.cues().get(current) : null;
        if (cue != null && cue.start() >= 0 && cue.end() > cue.start()) {
            words.setSpan(lyricsHighlight, cue.start(), cue.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.showCue(cue.start(), cue.end());
        } else text.showCue(-1, -1);
        scroll.post(() -> {
            if (!lyricsShown || current != highlightedCue || text.getLayout() == null) return;
            if (cue != null && cue.start() < 0) return;
            int target = 0;
            if (cue != null) {
                android.text.Layout layout = text.getLayout();
                int line = layout.getLineForOffset(cue.start());
                int y = text.getTop() + text.getTotalPaddingTop() + layout.getLineTop(line);
                target = Math.min(Math.max(0, text.getHeight() - scroll.getHeight()), Math.max(0, y - scroll.getHeight() / 3));
            }
            if (lyricsScrollAnimation != null) lyricsScrollAnimation.cancel();
            if (target == scroll.getScrollY()) return;
            lyricsScrollAnimation = android.animation.ValueAnimator.ofInt(scroll.getScrollY(), target);
            lyricsScrollAnimation.setDuration(360);
            lyricsScrollAnimation.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            lyricsScrollAnimation.addUpdateListener(animator -> {
                if (lyricsShown) scroll.scrollTo(0, (int) animator.getAnimatedValue());
            });
            lyricsScrollAnimation.start();
        });
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}


