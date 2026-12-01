package com.ayman.carhome;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Completes explicit dashboard actions using the visible controls of the calling app. */
public class CallHelperService extends AccessibilityService {
    private static CallHelperService connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private CallRequest call;
    private int searchStage, backAttempts;
    private long lastSearchStep;
    private long callCooldownUntil;
    private String pendingName = "";

    private record CallRequest(String app, String name, long deadline) { }

    static boolean isConnected() {
        return connected != null;
    }

    static boolean performPowerAction(boolean menu) {
        CallHelperService service = connected;
        if (service == null || (!menu && android.os.Build.VERSION.SDK_INT < 28)) return false;
        try {
            return service.performGlobalAction(menu ? GLOBAL_ACTION_POWER_DIALOG : GLOBAL_ACTION_LOCK_SCREEN);
        } catch (RuntimeException unavailable) {
            android.util.Log.w("DashboardPower", "Accessibility power action unavailable", unavailable);
            return false;
        }
    }

    static boolean requestCall(String packageName, String name) {
        CallHelperService service = connected;
        if (service == null || isCallPending()) return false;
        service.pendingName = name.trim();
        service.call = new CallRequest(packageName, name.trim(), SystemClock.uptimeMillis() + 20_000);
        service.searchStage = 0;
        service.backAttempts = 0;
        service.lastSearchStep = SystemClock.uptimeMillis();
        service.handler.removeCallbacks(service.scanCall);
        service.handler.postDelayed(service.scanCall, 300);
        return true;
    }

    static boolean isCallPending() {
        CallHelperService service = connected;
        return service != null && (service.call != null
                || SystemClock.uptimeMillis() < service.callCooldownUntil);
    }

    static String pendingCallName() {
        return isCallPending() ? connected.pendingName : "";
    }

    static void cancelCall() {
        CallHelperService service = connected;
        if (service == null) return;
        service.call = null;
        service.callCooldownUntil = 0;
        service.pendingName = "";
        service.handler.removeCallbacks(service.scanCall);
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        connected = this;
    }

    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        if (connected == this) connected = null;
        handler.removeCallbacksAndMessages(null);
        call = null;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // The call scan runs only for a dashboard call request.
    }

    @Override public void onInterrupt() {
        handler.removeCallbacksAndMessages(null);
        call = null;
    }

    private final Runnable scanCall = new Runnable() {
        @Override public void run() {
            CallRequest request = call;
            if (request == null) return;
            if (SystemClock.uptimeMillis() >= request.deadline()) {
                call = null;
                android.widget.Toast.makeText(CallHelperService.this,
                        "Couldn't find the audio call button for this favorite.", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }

            AccessibilityNodeInfo root = getRootInActiveWindow();
            List<AccessibilityNodeInfo> nodes = new ArrayList<>();
            Rect window = new Rect();
            if (root != null && root.getPackageName() != null && request.app().contentEquals(root.getPackageName())) {
                root.getBoundsInScreen(window);
                collect(root, nodes, 0);
            }
            boolean matchingChat = false;
            AccessibilityNodeInfo audio = null;
            for (AccessibilityNodeInfo node : nodes) {
                if (!node.isVisibleToUser() || !isNearChatHeader(node, window)) continue;
                if (matchesContact(node, request.name())) matchingChat = true;
                if (isAudioCall(node)) audio = node;
            }
            if (matchingChat && audio != null && searchStage != 2 && searchStage != 3
                    && click(audio, request.app())) {
                call = null;
                callCooldownUntil = SystemClock.uptimeMillis() + 2500;
                return;
            }
            if (Recents.MESSENGER.equals(request.app())) {
                advanceConversationSearch(request, root, nodes, audio);
            }
            handler.postDelayed(this, 220);
        }
    };

    private void advanceConversationSearch(CallRequest request, AccessibilityNodeInfo root,
                                            List<AccessibilityNodeInfo> nodes, AccessibilityNodeInfo audio) {
        long now = SystemClock.uptimeMillis();
        if (now - lastSearchStep < (searchStage == 0 ? 1200 : 650) || searchStage == 4) return;
        if (root == null || root.getPackageName() == null || !request.app().contentEquals(root.getPackageName())) {
            if (searchStage != 0) return;
            Intent launch = getPackageManager().getLaunchIntentForPackage(request.app());
            if (launch == null) return;
            try {
                startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                lastSearchStep = now;
                searchStage = 1;
            } catch (RuntimeException unavailable) {
                cancelCall();
            }
            return;
        }
        if (audio != null) {
            if (backAttempts == 0) {
                performGlobalAction(GLOBAL_ACTION_BACK);
                backAttempts++;
                lastSearchStep = now;
            }
            return;
        }
        AccessibilityNodeInfo editor = null, search = null;
        for (AccessibilityNodeInfo node : nodes) {
            if (!node.isVisibleToUser()) continue;
            String label = label(node);
            boolean searchLabel = label.contains("search") || label.contains("بحث");
            if (node.isEditable() && (searchLabel || searchStage >= 2
                    || "android.widget.AutoCompleteTextView".contentEquals(node.getClassName()))) {
                editor = node;
                break;
            }
            if (searchLabel && node.isEnabled()) search = node;
        }
        if (editor == null) {
            if (search != null && click(search, request.app())) {
                searchStage = 2;
                lastSearchStep = now;
            }
            return;
        }
        if (searchStage < 3) {
            Bundle text = new Bundle();
            text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, request.name());
            if (editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) {
                searchStage = 3;
                lastSearchStep = now;
            }
            return;
        }
        Rect input = new Rect();
        editor.getBoundsInScreen(input);
        int directoryTop = Integer.MAX_VALUE;
        for (AccessibilityNodeInfo node : nodes) {
            if (!node.isVisibleToUser()) continue;
            String value = label(node);
            if (value.contains("more people") || value.contains("أشخاص آخرون")
                    || value.contains("المزيد من الأشخاص") || value.contains("مزيد من الأشخاص")) {
                Rect section = new Rect();
                node.getBoundsInScreen(section);
                if (section.top > input.bottom) directoryTop = Math.min(directoryTop, section.top);
            }
        }
        java.util.Map<String, AccessibilityNodeInfo> matches = new java.util.LinkedHashMap<>();
        for (AccessibilityNodeInfo node : nodes) {
            if (!node.isVisibleToUser() || !matchesContact(node, request.name())) continue;
            Rect bounds = new Rect();
            node.getBoundsInScreen(bounds);
            // Search also lists strangers with the same name under "More people".
            // Only the existing conversation section may complete a favorite's call.
            if (bounds.top <= input.bottom || bounds.top >= directoryTop || bounds.isEmpty()) continue;
            AccessibilityNodeInfo target = clickableParent(node, request.app());
            if (target == null) continue;
            target.getBoundsInScreen(bounds);
            matches.put(bounds.toShortString(), target);
        }
        if (matches.size() > 1) {
            cancelCall();
            android.widget.Toast.makeText(this, "أكثر من حساب بنفس الاسم. اختار الشخص من نتائج Messenger.",
                    android.widget.Toast.LENGTH_LONG).show();
        } else if (matches.size() == 1 && click(matches.values().iterator().next(), request.app())) {
            searchStage = 4;
            lastSearchStep = now;
        }
    }

    private static boolean isNearChatHeader(AccessibilityNodeInfo node, Rect window) {
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        return !window.isEmpty() && !bounds.isEmpty() && bounds.centerY() < window.top + window.height() / 3;
    }

    private static boolean matchesContact(AccessibilityNodeInfo node, String name) {
        CharSequence text = node.getText(), description = node.getContentDescription();
        return (text != null && text.toString().trim().equalsIgnoreCase(name))
                || (description != null && description.toString().trim().equalsIgnoreCase(name));
    }

    private static boolean isAudioCall(AccessibilityNodeInfo node) {
        String label = label(node);
        if (label.contains("video") || label.contains("فيديو") || label.contains("missed") || label.contains("فائتة")) return false;
        return label.contains("audio call") || label.contains("voice call") || label.contains("phone call")
                || label.equals("call") || label.equals("اتصال") || label.contains("مكالمة صوتية")
                || label.contains("اتصال صوتي") || label.contains("audio_call") || label.contains("voice_call");
    }

    private static String label(AccessibilityNodeInfo node) {
        CharSequence description = node.getContentDescription();
        CharSequence text = node.getText();
        String raw = (description != null ? description.toString() : text != null ? text.toString() : node.getViewIdResourceName());
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private static void collect(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> to, int depth) {
        if (node == null || depth > 32 || to.size() > 480) return;
        to.add(node);
        for (int i = 0; i < node.getChildCount(); i++) collect(node.getChild(i), to, depth + 1);
    }

    private static boolean click(AccessibilityNodeInfo node, String expectedPackage) {
        AccessibilityNodeInfo target = clickableParent(node, expectedPackage);
        return target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private static AccessibilityNodeInfo clickableParent(AccessibilityNodeInfo node, String expectedPackage) {
        for (int i = 0; i < 3 && node != null && node.getPackageName() != null && expectedPackage.contentEquals(node.getPackageName()); i++, node = node.getParent()) {
            if (node.isVisibleToUser() && node.isClickable() && node.isEnabled()) {
                return node;
            }
        }
        return null;
    }
}


