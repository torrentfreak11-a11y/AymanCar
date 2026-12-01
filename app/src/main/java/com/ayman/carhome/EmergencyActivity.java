package com.ayman.carhome;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** An offline, full-screen card containing only the owner's configured emergency information. */
public class EmergencyActivity extends Activity {
    private static final int REQUEST_CALL = 1;
    private String pendingNumber;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) pendingNumber = state.getString("pendingNumber");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff1b0a10);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setPadding(dp(28), dp(20), dp(28), dp(20));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));

        body.addView(text(getString(R.string.emergency_label), 22, 850, 0xffff9298, View.TEXT_DIRECTION_RTL));
        if (!getString(R.string.emergency_name_ar).isEmpty()) {
            body.addView(text(getString(R.string.emergency_name_ar), 43, 850, Color.WHITE, View.TEXT_DIRECTION_RTL));
            body.addView(text(getString(R.string.emergency_name_en), 26, 700, 0xffffeeee, View.TEXT_DIRECTION_LTR));
            String iqama = getString(R.string.emergency_iqama);
            TextView iqamaLine = text("رقم الإقامة  \u200E" + iqama, 28, 800, 0xffffabb0, View.TEXT_DIRECTION_RTL);
            body.addView(iqamaLine);
        }

        boolean wideCards = getResources().getConfiguration().screenWidthDp >= 800;
        String[] contacts = getResources().getStringArray(R.array.emergency_contacts);
        for (int i = 0; i < contacts.length; i += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            body.addView(row, new LinearLayout.LayoutParams(-1, -2));
            for (int j = i; j + 1 < Math.min(i + 4, contacts.length); j += 2) {
                String name = contacts[j];
                String number = contacts[j + 1];
                LinearLayout card = new LinearLayout(this) {
                    @Override public CharSequence getAccessibilityClassName() {
                        return Button.class.getName();
                    }
                };
                GradientDrawable cardBackground = round(0xff45212b);
                cardBackground.setStroke(dp(1), 0xff925360);
                card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ff9298),
                        cardBackground, null));
                card.setOrientation(wideCards ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER);
                card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                card.setMinimumHeight(dp(78));
                card.setPadding(dp(12), dp(9), dp(12), dp(9));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                lp.setMargins(dp(5), dp(8), dp(5), 0);
                row.addView(card, lp);
                LinearLayout details = new LinearLayout(this);
                details.setOrientation(LinearLayout.VERTICAL);
                details.setGravity(Gravity.CENTER);
                details.addView(text(name, 23, 750, 0xffffdadc, View.TEXT_DIRECTION_RTL));
                details.addView(text(number, 30, 850, Color.WHITE, View.TEXT_DIRECTION_LTR));
                card.addView(details, wideCards ? new LinearLayout.LayoutParams(0, -2, 1)
                        : new LinearLayout.LayoutParams(-1, -2));
                LinearLayout.LayoutParams badgeLayout = new LinearLayout.LayoutParams(dp(99), dp(48));
                if (!wideCards) badgeLayout.topMargin = dp(5);
                card.addView(callBadge(), badgeLayout);
                card.setContentDescription("اتصل بـ " + name);
                card.setOnClickListener(v -> call(number));
                card.setFocusable(true);
            }
        }

        TextView close = text("×", 28, 850, Color.WHITE, View.TEXT_DIRECTION_LTR);
        close.setBackground(round(0xff6c2936));
        close.setContentDescription("إغلاق");
        close.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP | Gravity.LEFT);
        closeParams.setMargins(dp(12), dp(12), 0, 0);
        root.addView(close, closeParams);
        setContentView(root);
        hideBars();
    }

    private View callBadge() {
        LinearLayout badge = new LinearLayout(this);
        badge.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable background = round(0xff17603e);
        background.setStroke(dp(1), 0xff69c796);
        badge.setBackground(background);
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_phone);
        icon.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        LinearLayout.LayoutParams iconLayout = new LinearLayout.LayoutParams(dp(23), dp(23));
        iconLayout.setMarginEnd(dp(7));
        badge.addView(icon, iconLayout);
        badge.addView(text("اتصال", 20, 850, Color.WHITE, View.TEXT_DIRECTION_RTL));
        return badge;
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("pendingNumber", pendingNumber);
    }

    private void call(String number) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingNumber = number;
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, REQUEST_CALL);
            return;
        }
        try {
            startActivity(PhoneActivity.directCallIntent(number));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "المكالمات غير متاحة على الجهاز", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != REQUEST_CALL) return;
        String number = pendingNumber;
        pendingNumber = null;
        if (number != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            call(number);
        } else {
            Toast.makeText(this, "اسمح بإذن المكالمات للاتصال من شاشة الطوارئ", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) hideBars();
    }

    private void hideBars() {
        if (android.os.Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            WindowInsetsController controller = getWindow().getInsetsController();
            controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.systemBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private TextView text(String content, int size, int weight, int color, int direction) {
        TextView label = new TextView(this);
        label.setText(content);
        label.setTypeface(EmergencyButton.typeface(this, weight));
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTextDirection(direction);
        label.setGravity(Gravity.CENTER);
        label.setIncludeFontPadding(false);
        return label;
    }

    private GradientDrawable round(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(14));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
