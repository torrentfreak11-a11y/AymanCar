package com.ayman.carhome;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** In-app favourites and shortcuts to the native phone screens. */
public class PhoneActivity extends Activity {

    private static final int[] COLORS = {0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F, 0xFFFF9F0A, 0xFF30D158, 0xFF64D2FF, 0xFFFF453A, 0xFF5E5CE6};
    private static final int REQ = 21, REQ_CALL = 23;
    static final String SHOW_MISSED = "show_missed";
    private static final int FAVORITES = 0, MISSED = 1, RECENT = 2, CONTACTS = 3, KEYPAD = 4;
    private static final String[] TAB_LABELS = {"Favourites", "Missed calls", "Recent", "Contacts", "Keypad"};
    private static final String SAMSUNG_PHONE = "com.samsung.android.dialer";
    private static final String SAMSUNG_CONTACTS = "com.samsung.android.app.contacts";
    private static final String SAMSUNG_SHOW_MISSED = "com.samsung.dialer.action.SHOW_MISSEDCALL";
    private final ExecutorService phoneReader = Executors.newSingleThreadExecutor();
    private CancellationSignal pendingRead;

    static final class Fav { String name, number, photo; }

    private LinearLayout grid;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        int pad = (int) (16 * d);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.icon_phone);
        bar.addView(logo, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding((int) (14 * d), 0, 0, 0);
        titles.addView(text("Phone", 30, true, 0xFFFFFFFF));
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(chip("✕", v -> finish()));
        root.addView(bar);

        LinearLayout tabBar = new LinearLayout(this);
        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int tab = i;
            TextView button = chip(TAB_LABELS[i], v -> openPhoneScreen(tab));
            button.setGravity(Gravity.CENTER);
            button.setTextSize(18);
            button.setPadding(dp(4), dp(5), dp(4), dp(5));
            LinearLayout.LayoutParams item = new LinearLayout.LayoutParams(0, dp(56), 1);
            if (i > 0) item.setMarginStart(dp(6));
            tabBar.addView(button, item);
            button.setSelected(i == FAVORITES);
            if (i == FAVORITES) {
                button.setTextColor(0xff9bddff);
                button.setBackgroundResource(R.drawable.bg_dashboard_call_shortcut);
            }
        }
        LinearLayout.LayoutParams tabLayout = new LinearLayout.LayoutParams(-1, -2);
        tabLayout.topMargin = dp(12);
        root.addView(tabBar, tabLayout);

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        gl.topMargin = (int) (14 * d);
        root.addView(grid, gl);
        setContentView(root);
        if (savedInstanceState == null && getIntent().getBooleanExtra(SHOW_MISSED, false)) {
            root.post(() -> openPhoneScreen(MISSED));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        showFavorites();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        showFavorites();
    }

    @Override protected void onDestroy() {
        cancelRead();
        phoneReader.shutdownNow();
        super.onDestroy();
    }

    private void cancelRead() {
        if (pendingRead != null) pendingRead.cancel();
        pendingRead = null;
    }

    private void showFavorites() {
        cancelRead();
        if (has(Manifest.permission.READ_CONTACTS) || Demo.on) readTab(this::load, this::render);
        else showMessage("Allow contacts to show your favourites.", Manifest.permission.READ_CONTACTS, REQ);
    }

    private void openPhoneScreen(int tab) {
        if (tab == FAVORITES) {
            showFavorites();
            return;
        }

        TelecomManager telecom = getSystemService(TelecomManager.class);
        String systemDialer = telecom == null ? null : Build.VERSION.SDK_INT >= 29
                ? telecom.getSystemDialerPackage() : telecom.getDefaultDialerPackage();
        boolean samsung = SAMSUNG_PHONE.equals(systemDialer);
        if (tab == CONTACTS) {
            Intent contacts = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS);
            if (samsung && open(new Intent(contacts).setPackage(SAMSUNG_CONTACTS))) return;
            if (open(contacts)) return;
        } else {
            Intent request;
            if (tab == KEYPAD) {
                request = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:"));
            } else {
                request = new Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE);
                if (tab == MISSED) request.putExtra(CallLog.Calls.EXTRA_CALL_TYPE_FILTER, CallLog.Calls.MISSED_TYPE);
                if (samsung) {
                    Intent history = tab == MISSED ? new Intent(SAMSUNG_SHOW_MISSED) : new Intent(request);
                    // Samsung's existing Phone task keeps its previous history filter on a new intent.
                    history.setPackage(SAMSUNG_PHONE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    if (open(history)) return;
                }
            }
            if (systemDialer != null && open(new Intent(request).setPackage(systemDialer))) return;
            if (open(request)) return;
        }
        Toast.makeText(this, "This phone screen isn't available on this device.", Toast.LENGTH_SHORT).show();
    }

    private boolean open(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException error) {
            return false;
        }
    }

    private boolean has(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private <T> void readTab(java.util.function.Function<CancellationSignal, T> read,
                             java.util.function.Consumer<T> display) {
        CancellationSignal signal = new CancellationSignal();
        pendingRead = signal;
        showMessage("Loading…", null, 0);
        phoneReader.execute(() -> {
            try {
                if (signal.isCanceled()) return;
                T data = read.apply(signal);
                runOnUiThread(() -> {
                    if (pendingRead == signal && !isFinishing()) display.accept(data);
                });
            } catch (RuntimeException error) {
                if (signal.isCanceled()) return;
                android.util.Log.w("DashboardPhone", "Failed to read phone data", error);
                runOnUiThread(() -> {
                    if (pendingRead != signal || isFinishing()) return;
                    showMessage("Phone data couldn't be loaded.", null, 0);
                    grid.addView(chip("Try again", v -> showFavorites()));
                });
            }
        });
    }

    private int dp(float size) { return Math.round(size * d); }

    private void showMessage(String message, String permission, int request) {
        grid.removeAllViews();
        TextView label = text(message, 21, false, 0xffc9ced6);
        label.setGravity(Gravity.CENTER);
        grid.addView(label, new LinearLayout.LayoutParams(-1, 0, 1));
        if (permission != null) grid.addView(chip("Allow access", v -> requestPermissions(new String[]{permission}, request)));
    }

    private List<Fav> load(CancellationSignal signal) {
        List<Fav> out = new ArrayList<>();
        if (Demo.on) {
            for (String n : Demo.PEOPLE) { Fav f = new Fav(); f.name = n; f.number = ""; out.add(f); }
            return out;
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return out;
        Set<Long> seen = new HashSet<>();
        String[] cols = {ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY};
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols,
                ContactsContract.CommonDataKinds.Phone.STARRED + "=1", null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC, " + ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC", signal)) {
            while (c != null && c.moveToNext() && out.size() < 12) {
                long id = c.getLong(0);
                if (!seen.add(id)) continue;
                Fav f = new Fav();
                f.number = c.getString(2);
                f.name = c.getString(1);
                if (f.name == null || f.name.isEmpty()) f.name = f.number == null ? "Unknown contact" : f.number;
                f.photo = c.getString(3);
                out.add(f);
            }
        }
        return out;
    }

    private void render(List<Fav> list) {
        grid.removeAllViews();
        if (list.isEmpty()) {
            showMessage("No starred contacts yet.", null, 0);
            grid.addView(chip("View contacts", v -> openPhoneScreen(CONTACTS)));
            return;
        }
        for (int row = 0; row < 3; row++) {
            LinearLayout r = new LinearLayout(this);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            if (row > 0) rl.topMargin = (int) (12 * d);
            grid.addView(r, rl);
            for (int col = 0; col < 4; col++) {
                int i = row * 4 + col;
                View cell = i < list.size() ? card(list.get(i)) : new View(this);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (col > 0) cl.leftMargin = (int) (12 * d);
                r.addView(cell, cl);
            }
        }
    }

    private View card(Fav f) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackgroundResource(R.drawable.bg_tile);
        int p = (int) (10 * d);
        c.setPadding(p, p, p, p);
        int s = (int) (78 * d);
        Bitmap bmp = null;
        if (f.photo != null) {
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(f.photo))) { bmp = BitmapFactory.decodeStream(in); } catch (Exception ignored) { }
        }
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            iv.setBackground(oval);
            iv.setClipToOutline(true);
            c.addView(iv, new LinearLayout.LayoutParams(s, s));
        } else {
            TextView av = text(initials(f.name), 32, true, 0xFFFFFFFF);
            av.setGravity(Gravity.CENTER);
            GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            oval.setColor(COLORS[Math.abs(f.name.hashCode()) % COLORS.length]);
            av.setBackground(oval);
            c.addView(av, new LinearLayout.LayoutParams(s, s));
        }
        TextView name = text(f.name, 21, true, 0xFFFFFFFF);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = (int) (8 * d);
        c.addView(name, nl);
        c.setOnClickListener(v -> call(f.number));
        return c;
    }

    private void call(String number) {
        if (!isCallable(number)) return;
        if (has(Manifest.permission.CALL_PHONE)) {
            try {
                startActivity(directCallIntent(number));
                return;
            } catch (ActivityNotFoundException | SecurityException error) {
                Toast.makeText(this, "Calls aren't available on this tablet.", Toast.LENGTH_SHORT).show();
            }
        } else requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, REQ_CALL);
    }

    static Intent directCallIntent(String number) {
        return new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null));
    }

    private static boolean isCallable(String number) {
        return number != null && !number.trim().isEmpty() && !"-1".equals(number)
                && !"-2".equals(number) && !"-3".equals(number);
    }

    private static String initials(String n) {
        if (n == null) return "?";
        String[] parts = n.trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) b.appendCodePoint(part.codePointAt(0));
            if (b.length() >= 2) break;
        }
        return b.toString().toUpperCase(Locale.getDefault());
    }

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private TextView chip(String s, View.OnClickListener l) {
        TextView b = text(s, 19, true, 0xFFFFFFFF);
        b.setBackgroundResource(R.drawable.bg_chip);
        b.setPadding((int) (22 * d), (int) (14 * d), (int) (22 * d), (int) (14 * d));
        b.setOnClickListener(l);
        return b;
    }
}

