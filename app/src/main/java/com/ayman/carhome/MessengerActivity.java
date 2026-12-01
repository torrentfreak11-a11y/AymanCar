package com.ayman.carhome;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.Button;
import android.os.Handler;
import android.os.Looper;
import android.app.AlertDialog;
import android.content.Intent;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Driving-friendly Messenger speed dial: the last 9 people, huge buttons. */
public class MessengerActivity extends Activity {

    private static final int[] COLORS = {0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F, 0xFFFF9F0A, 0xFF30D158, 0xFF64D2FF, 0xFFFF453A, 0xFF5E5CE6};
    private static final Pattern MESSENGER_DIRECT_CHAT = Pattern.compile("thread_shortcut_ONE_TO_ONE:([0-9]+):[0-9]+");

    static final class Entry {
        String name;
        ShortcutInfo info;
        String shortcutId;
        Drawable icon;
        long time;
    }

    private LinearLayout grid;
    private LauncherApps la;
    private float d;
    private boolean editing;
    private TextView editChip, subtitle;
    private static final int GOLD = 0xffe6b660;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<CallTile> callTiles = new ArrayList<>();
    private record CallTile(Entry entry, Button button, TextView status) { }
    private final Runnable callProgress = new Runnable() {
        @Override public void run() {
            updateCallState();
            ui.postDelayed(this, 250);
        }
    };
    private final List<String[]> pins = new ArrayList<>();   // {name, shortcutId}

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        d = getResources().getDisplayMetrics().density;
        la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x66060907);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        int pad = (int) (16 * d);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        try { logo.setImageDrawable(getPackageManager().getApplicationIcon(Recents.social(this))); } catch (Exception e) { logo.setImageResource(R.drawable.icon_messenger); }
        bar.addView(logo, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding((int) (14 * d), 0, 0, 0);
        titles.addView(text(Recents.socialLabel(this), 30, true, 0xFFFFFFFF));
        subtitle = text("اضغط زر اتصال بجوار الشخص", 16, false, 0xFFDDD5C4);
        subtitle.setGravity(Gravity.LEFT);
        titles.addView(subtitle);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        editChip = chip("Edit", v -> toggleEdit());
        bar.addView(editChip);
        View gap0 = new View(this);
        bar.addView(gap0, new LinearLayout.LayoutParams((int) (10 * d), 1));
        bar.addView(chip("Open " + Recents.socialLabel(this), v -> openMessenger()));
        View gapI = new View(this);
        bar.addView(gapI, new LinearLayout.LayoutParams((int) (10 * d), 1));
        bar.addView(chip("ⓘ", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Last one-tap call try")
                .setMessage("Helper on: " + (CallHelperService.isConnected() ? "yes" : "NO"))
                .setPositiveButton("OK", null).show()));
        View gap = new View(this);
        bar.addView(gap, new LinearLayout.LayoutParams((int) (10 * d), 1));
        bar.addView(chip("✕", v -> finish()));
        root.addView(bar);

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        gl.topMargin = (int) (14 * d);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(grid, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(sv, gl);
        FrameLayout scene = new FrameLayout(this);
        ImageView wallpaper = new ImageView(this);
        wallpaper.setImageResource(R.drawable.ankh_scenery);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(wallpaper, new FrameLayout.LayoutParams(-1, -1));
        scene.addView(root, new FrameLayout.LayoutParams(-1, -1));
        setContentView(scene);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPins();
        refresh();
        ui.removeCallbacks(callProgress);
        ui.post(callProgress);
    }

    @Override protected void onPause() {
        ui.removeCallbacks(callProgress);
        super.onPause();
    }

    private void refresh() {
        if (Demo.on) {   // demo tour: generic people
            List<Entry> fake = new ArrayList<>();
            for (int i = 0; i < 9; i++) { Entry e = new Entry(); e.name = Demo.PEOPLE[i]; fake.add(e); }
            subtitle.setText("اضغط زر اتصال بجوار الشخص");
            editChip.setText("Edit");
            render(fake);
            return;
        }
        List<Entry> all = load();
        if (!editing) keepConversationShortcuts(all);
        if (editing) {
            subtitle.setText("Tap people to pin them (up to 9) · " + pins.size() + "/9 pinned");
            editChip.setText("Done ✓");
            renderEdit(all);
        } else {
            editChip.setText("Edit");
            subtitle.setText(pins.isEmpty() ? "المحادثات الأخيرة · اضغط Edit لتثبيت المفضّلين" : "اضغط زر اتصال بجوار الشخص");
            if (pins.isEmpty()) {
                render(all.size() > 9 ? all.subList(0, 9) : all);
            } else {
                List<Entry> shown = new ArrayList<>();
                boolean updatedPins = false;
                for (String[] pin : pins) {
                    Entry match = matchPin(pin, all);
                    if (pin[1] == null && match.shortcutId != null) {
                        pin[1] = match.shortcutId;
                        updatedPins = true;
                    }
                    shown.add(match);
                }
                if (updatedPins) savePins();
                render(shown);
            }
        }
    }

    private void toggleEdit() {
        editing = !editing;
        if (!editing) savePins();
        refresh();
    }

    // ------------------------------------------------------------------ pins

    private void loadPins() {
        pins.clear();
        try {
            JSONArray a = new JSONArray(Prefs.get(this).getString(pinsKey(), "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String id = o.optString("s", "");
                pins.add(new String[]{o.optString("n"), id.isEmpty() ? null : id});
            }
        } catch (Exception ignored) { }
    }

    private void savePins() {
        JSONArray a = new JSONArray();
        try {
            for (String[] p : pins) {
                JSONObject o = new JSONObject();
                o.put("n", p[0]);
                o.put("s", p[1] == null ? "" : p[1]);
                a.put(o);
            }
        } catch (Exception ignored) { }
        Prefs.get(this).edit().putString(pinsKey(), a.toString()).apply();
        keepConversationShortcuts(load());
    }

    private void keepConversationShortcuts(List<Entry> available) {
        try {
            if (la == null || !la.hasShortcutHostPermission()) return;
            List<String> ids = new ArrayList<>();
            for (String[] pin : pins) {
                for (Entry entry : available) {
                    if (entry.info == null || !entry.info.isEnabled() || !entry.shortcutId.equals(pin[1])) continue;
                    if (!ids.contains(entry.shortcutId)) ids.add(entry.shortcutId);
                    break;
                }
            }
            // Expired IDs must not make Android reject pinning the remaining valid conversations.
            la.pinShortcuts(Recents.social(this), ids, Process.myUserHandle());
        } catch (SecurityException | IllegalStateException | IllegalArgumentException unavailable) {
            android.util.Log.w("DashboardMessenger", "Conversation shortcuts could not be pinned", unavailable);
        }
    }

    private static Entry matchPin(String[] pin, List<Entry> all) {
        Entry match = null;
        for (Entry entry : all) {
            if (pin[1] != null) {
                if (pin[1].equals(entry.shortcutId)) return entry;
            } else if (pin[0].equalsIgnoreCase(entry.name)) {
                if (match != null) { match = null; break; }
                match = entry;
            }
        }
        if (match != null) return match;
        Entry saved = new Entry();
        saved.name = pin[0];
        saved.shortcutId = pin[1];
        return saved;
    }

    private void renderEdit(List<Entry> all) {
        callTiles.clear();
        grid.removeAllViews();
        // pinned first (in order), then everyone else
        List<Entry> list = new ArrayList<>();
        for (String[] pin : pins) list.add(matchPin(pin, all));
        for (int i = 0; i < Math.min(all.size(), 40); i++) {
            Entry e = all.get(i);
            if (!list.contains(e)) list.add(e);
        }
        if (list.isEmpty()) {
            grid.addView(text("No people yet — chat on " + Recents.socialLabel(this) + " first.", 22, false, 0xFFC9CED6));
            return;
        }
        int rows = (list.size() + 2) / 3;
        for (int row = 0; row < rows; row++) {
            LinearLayout r = new LinearLayout(this);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (120 * d));
            if (row > 0) rl.topMargin = (int) (12 * d);
            grid.addView(r, rl);
            for (int col = 0; col < 3; col++) {
                int i = row * 3 + col;
                View cell;
                if (i < list.size()) {
                    Entry e = list.get(i);
                    int pi = i < pins.size() ? i : -1;
                    cell = editCard(e, i);
                    TextView badge = text(pi >= 0 ? "★ " + (pi + 1) : "☆", 22, true, pi >= 0 ? 0xFFFFD60A : 0xFF6B717C);
                    ((LinearLayout) cell).addView(badge);
                    cell.setAlpha(pi >= 0 ? 1f : 0.75f);
                    cell.setOnClickListener(v -> {
                        if (pi >= 0) pins.remove(pi);
                        else if (pins.size() < 9) pins.add(new String[]{e.name, e.shortcutId});
                        else Toast.makeText(this, "9 people max — unpin someone first", Toast.LENGTH_SHORT).show();
                        refresh();
                    });
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (col > 0) cl.leftMargin = (int) (12 * d);
                r.addView(cell, cl);
            }
        }
    }

    private List<Entry> load() {
        List<Entry> all = new ArrayList<>();
        if (la != null) {
            try {
                if (la.hasShortcutHostPermission()) {
                    LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
                    q.setPackage(Recents.social(this));
                    int flags = LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED;
                    if (Build.VERSION.SDK_INT >= 30) flags |= LauncherApps.ShortcutQuery.FLAG_MATCH_CACHED;
                    q.setQueryFlags(flags);
                    List<ShortcutInfo> list = la.getShortcuts(q, Process.myUserHandle());
                    if (list != null) {
                        int dpi = getResources().getDisplayMetrics().densityDpi;
                        for (ShortcutInfo si : list) {
                            if (!si.isEnabled()) continue;
                            CharSequence label = si.getShortLabel();
                            if (label == null || label.length() == 0) continue;
                            Entry e = new Entry();
                            e.name = label.toString();
                            e.info = si;
                            e.shortcutId = si.getId();
                            e.time = si.getLastChangedTimestamp();
                            try { e.icon = la.getShortcutIconDrawable(si, dpi); } catch (Exception ignored) { }
                            all.add(e);
                        }
                    }
                }
            } catch (SecurityException | IllegalStateException ignored) { }
        }
        for (Recents.Person p : Recents.load(this)) {
            Entry e = new Entry();
            e.name = p.name;
            e.shortcutId = p.shortcutId;
            e.time = p.time;
            all.add(e);
        }
        Collections.sort(all, (a, b) -> Long.compare(b.time, a.time));
        List<Entry> out = new ArrayList<>();
        // Keep distinct conversation IDs even when people share a display name.
        for (Entry e : all) if (e.shortcutId != null) mergeEntry(out, e);
        for (Entry e : all) {
            if (e.shortcutId != null) continue;
            if (out.stream().noneMatch(existing -> existing.name.equalsIgnoreCase(e.name))) out.add(e);
        }
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    private static void mergeEntry(List<Entry> entries, Entry candidate) {
        for (Entry existing : entries) {
            if (!candidate.shortcutId.equals(existing.shortcutId)) continue;
            if (existing.icon == null) existing.icon = candidate.icon;
            if (existing.info == null) existing.info = candidate.info;
            return;
        }
        entries.add(candidate);
    }

    private void render(List<Entry> list) {
        callTiles.clear();
        grid.removeAllViews();
        if (list.isEmpty()) {
            TextView t = text("No recent chats yet.\n\nMake sure " + getString(R.string.app_name) + " is the home screen and has notification access (Settings ① and ②).\nPeople appear here as soon as you chat on " + Recents.socialLabel(this) + ".", 22, false, 0xFFC9CED6);
            t.setGravity(Gravity.CENTER);
            grid.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }
        int count = Math.min(list.size(), 9);
        int rows = (count + 2) / 3;
        for (int row = 0; row < rows; row++) {
            LinearLayout r = new LinearLayout(this);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            if (row > 0) rl.topMargin = (int) (12 * d);
            grid.addView(r, rl);
            r.setMinimumHeight((int) (190 * d));
            for (int col = 0; col < 3; col++) {
                int i = row * 3 + col;
                View cell = i < count ? callCard(list.get(i)) : new View(this);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (col > 0) cl.leftMargin = (int) (12 * d);
                r.addView(cell, cl);
            }
        }
        updateCallState();
    }

    private View editCard(Entry e, int index) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackgroundResource(R.drawable.bg_tile);
        int p = (int) (18 * d);
        c.setPadding(p, p, p, p);
        c.setForeground(getDrawable(android.R.drawable.list_selector_background));

        int s = (int) (84 * d);
        if (e.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(e.icon);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            oval.setColor(0xFF2C313A);
            iv.setBackground(oval);
            iv.setClipToOutline(true);
            c.addView(iv, new LinearLayout.LayoutParams(s, s));
        } else {
            TextView av = text(initials(e.name), 34, true, 0xFFFFFFFF);
            av.setGravity(Gravity.CENTER);
            GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            oval.setColor(COLORS[Math.abs(e.name.hashCode()) % COLORS.length]);
            av.setBackground(oval);
            c.addView(av, new LinearLayout.LayoutParams(s, s));
        }
        TextView name = text(e.name, 24, true, 0xFFFFFFFF);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nl.leftMargin = (int) (16 * d);
        c.addView(name, nl);
        c.setOnClickListener(v -> call(e));
        return c;
    }

    private GradientDrawable glass(int fill, int stroke, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(radius * d);
        bg.setStroke(Math.max(1, (int) d), stroke);
        return bg;
    }

    private View callCard(Entry entry) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding((int) (14*d), (int) (10*d), (int) (14*d), (int) (10*d));
        card.setBackground(glass(0xCE0B100E, 0x66e6b660, 22));
        View avatar;
        if (entry.icon != null) {
            ImageView image = new ImageView(this);
            image.setImageDrawable(entry.icon);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar = image;
        } else {
            TextView initial = text(initials(entry.name), 21, true, GOLD);
            initial.setGravity(Gravity.CENTER);
            avatar = initial;
        }
        GradientDrawable circle = glass(0x33e6b660, 0x88e6b660, 100);
        avatar.setBackground(circle);
        avatar.setClipToOutline(true);
        avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(avatar, new LinearLayout.LayoutParams((int)(42*d), (int)(42*d)));
        TextView name = text(entry.name, 22, true, 0xFFFFF4DC);
        name.setGravity(Gravity.CENTER);
        name.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView status = text("", 13, false, 0xFFD9D4C8);
        status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(status, new LinearLayout.LayoutParams(-1, (int)(24*d)));
        Button button = new Button(this);
        button.setTextSize(17);
        button.setTypeface(EmergencyButton.typeface(this, 700));
        button.setTextColor(0xFFFFFFFF);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding((int)(12*d), 0, (int)(12*d), 0);
        button.setBackgroundTintList(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF),
                glass(0xFF207D4E, 0x6687DFAC, 14), null));
        Drawable phone = getDrawable(R.drawable.ic_phone).mutate();
        phone.setBounds(0, 0, (int)(23*d), (int)(23*d));
        button.setCompoundDrawablesRelative(phone, null, null, null);
        button.setCompoundDrawablePadding((int)(8*d));
        button.setOnClickListener(v -> call(entry));
        card.addView(button, new LinearLayout.LayoutParams(-1, (int)(50*d)));
        callTiles.add(new CallTile(entry, button, status));
        return card;
    }

    private void updateCallState() {
        boolean busy = CallHelperService.isCallPending();
        String pending = CallHelperService.pendingCallName();
        for (CallTile tile : callTiles) {
            boolean active = busy && tile.entry().name.equals(pending);
            if (tile.button().isEnabled() == busy) tile.button().setEnabled(!busy);
            float alpha = busy && !active ? .55f : 1f;
            if (tile.button().getAlpha() != alpha) tile.button().setAlpha(alpha);
            String label = active ? "جاري فتح المكالمة…" : "اتصال " + Recents.socialLabel(this);
            if (!label.contentEquals(tile.button().getText())) {
                tile.button().setText(label);
                tile.button().setContentDescription(label + "، " + tile.entry().name);
            }
            String status = active ? "برجاء الانتظار" : busy ? "مكالمة أخرى قيد الفتح" : "مكالمة صوتية";
            if (!status.contentEquals(tile.status().getText())) tile.status().setText(status);
        }
        if (editChip.isEnabled() == busy) editChip.setEnabled(!busy);
    }

    private static String initials(String n) {
        String[] parts = n.trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) b.appendCodePoint(part.codePointAt(0));
            if (b.length() >= 2) break;
        }
        return b.toString().toUpperCase(Locale.getDefault());
    }

    // ------------------------------------------------------------------ one-tap call

    private void call(Entry entry) {
        if (CallHelperService.isCallPending()) { updateCallState(); return; }
        String selectedApp = Recents.social(this);
        PendingIntent notice = MediaListener.conversationIntent(selectedApp, entry.name, entry.shortcutId);
        Intent directChat = messengerChatIntent(selectedApp, entry.shortcutId);
        boolean canSearch = Recents.MESSENGER.equals(selectedApp);
        if (!hasLauncherShortcut(entry) && notice == null && directChat == null && !canSearch) {
            showUnlinkedFavorite();
            return;
        }
        if (!CallHelperService.requestCall(selectedApp, entry.name)) {
            new AlertDialog.Builder(this)
                    .setTitle("One-tap calls")
                    .setMessage("Enable Dashboard controls in Android Accessibility once. Then tapping a favorite starts its audio call.")
                    .setPositiveButton("Open settings", (dialog, choice) ->
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        updateCallState();
        if (openShortcut(selectedApp, entry)) return;
        if (notice != null) {
            try {
                notice.send();
                return;
            } catch (PendingIntent.CanceledException | SecurityException ignored) { }
        }
        if (directChat != null) {
            try {
                startActivity(directChat);
                return;
            } catch (android.content.ActivityNotFoundException | SecurityException ignored) { }
        }
        if (canSearch && AppPicker.launch(this, selectedApp)) return;
        CallHelperService.cancelCall();
        updateCallState();
        showUnlinkedFavorite();
    }

    private static Intent messengerChatIntent(String app, String shortcutId) {
        if (!Recents.MESSENGER.equals(app) || shortcutId == null) return null;
        Matcher match = MESSENGER_DIRECT_CHAT.matcher(shortcutId);
        if (!match.matches()) return null;
        return new Intent(Intent.ACTION_VIEW, Uri.parse("fb-messenger://user-thread/" + match.group(1)))
                .setPackage(app);
    }

    private boolean hasLauncherShortcut(Entry entry) {
        if (entry.shortcutId == null || la == null) return false;
        try { return la.hasShortcutHostPermission(); }
        catch (SecurityException | IllegalStateException unavailable) { return false; }
    }

    private boolean openShortcut(String selectedApp, Entry entry) {
        if (!hasLauncherShortcut(entry)) return false;
        try {
            if (entry.info != null) {
                la.startShortcut(entry.info, null, null);
            } else {
                la.startShortcut(selectedApp, entry.shortcutId, null, null, Process.myUserHandle());
            }
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private void showUnlinkedFavorite() {
        String app = Recents.socialLabel(this);
        new AlertDialog.Builder(this)
                .setTitle("Conversation link unavailable")
                .setMessage("When this person sends you a new " + app + " message, leave its notification in place and tap their favorite again.")
                .setPositiveButton("OK", null)
                .show();
    }

    /** Pins are kept per app (Messenger keeps the original key). */
    private String pinsKey() {
        String p = Recents.social(this);
        return Recents.MESSENGER.equals(p) ? "msgr_pins" : "msgr_pins_" + p;
    }

    private void openMessenger() {
        if (!AppPicker.launch(this, Recents.social(this))) Toast.makeText(this, Recents.socialLabel(this) + " is not installed", Toast.LENGTH_SHORT).show();
    }

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(EmergencyButton.typeface(this, bold ? 700 : 500));
        return t;
    }

    private TextView chip(String s, View.OnClickListener l) {
        TextView b = text(s, 19, true, 0xFFFFFFFF);
        b.setTextColor(GOLD);
        b.setBackground(glass(0xCC0B100E, 0x66e6b660, 14));
        b.setPadding((int) (22 * d), (int) (14 * d), (int) (22 * d), (int) (14 * d));
        b.setOnClickListener(l);
        return b;
    }
}

