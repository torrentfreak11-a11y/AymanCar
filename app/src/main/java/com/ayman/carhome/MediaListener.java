package com.ayman.carhome;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * Android only lets an app read and control the music that is playing (YouTube Music, Spotify...)
 * after the user grants "notification access" to a listener like this one.
 * It also remembers who wrote/called on Messenger, for the speed-dial screen.
 */
public class MediaListener extends NotificationListenerService {
    private static volatile Map<String, Integer> activeCounts = Collections.emptyMap();
    private static final Map<String, ConversationNotice> conversationNotices = new LinkedHashMap<>();
    private boolean listening;
    private MediaSessionManager sessions;
    private ConnectivityManager connectivity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<MediaSession.Token, Watched> watched = new HashMap<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionChanges = this::watchSessions;
    private final ConnectivityManager.NetworkCallback onlineAgain = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                handler.post(() -> {
                    if (listening) for (Watched item : watched.values()) prefetch(item.controller());
                });
            }
        }
    };

    private record Watched(MediaController controller, MediaController.Callback callback) { }
    private record ConversationNotice(String app, String name, String shortcutId, PendingIntent open) { }

    static PendingIntent conversationIntent(String app, String name, String shortcutId) {
        ConversationNotice match = null;
        for (ConversationNotice notice : conversationNotices.values()) {
            if (!app.equals(notice.app())) continue;
            if (shortcutId != null && notice.shortcutId() != null) {
                if (shortcutId.equals(notice.shortcutId())) match = notice;
                continue;
            }
            if (shortcutId != null || !name.equalsIgnoreCase(notice.name())) continue;
            if (match != null && !match.open().equals(notice.open())
                    && (match.shortcutId() == null || !match.shortcutId().equals(notice.shortcutId()))) return null;
            match = notice;
        }
        return match == null ? null : match.open();
    }

    static int countFor(String pkg) {
        return pkg == null ? 0 : activeCounts.getOrDefault(pkg, 0);
    }

    @Override public void onListenerConnected() {
        if (listening) return;
        listening = true;
        refreshCounts(true);
        sessions = getSystemService(MediaSessionManager.class);
        if (sessions != null) {
            ComponentName component = new ComponentName(this, MediaListener.class);
            try {
                sessions.addOnActiveSessionsChangedListener(sessionChanges, component, handler);
                watchSessions(sessions.getActiveSessions(component));
            } catch (SecurityException ignored) { }
        }
        connectivity = getSystemService(ConnectivityManager.class);
        if (connectivity != null) {
            try { connectivity.registerDefaultNetworkCallback(onlineAgain); }
            catch (RuntimeException ignored) { connectivity = null; }
        }
    }

    @Override public void onListenerDisconnected() {
        stopMonitoring();
    }

    @Override public void onDestroy() {
        stopMonitoring();
        super.onDestroy();
    }

    private void stopMonitoring() {
        listening = false;
        activeCounts = Collections.emptyMap();
        conversationNotices.clear();
        if (sessions != null) try { sessions.removeOnActiveSessionsChangedListener(sessionChanges); } catch (RuntimeException ignored) { }
        sessions = null;
        if (connectivity != null) try { connectivity.unregisterNetworkCallback(onlineAgain); } catch (RuntimeException ignored) { }
        connectivity = null;
        for (Watched item : watched.values()) item.controller().unregisterCallback(item.callback());
        watched.clear();
    }

    private void watchSessions(List<MediaController> active) {
        if (!listening) return;
        Set<MediaSession.Token> present = new HashSet<>();
        if (active != null) for (MediaController controller : active) {
            MediaSession.Token token = controller.getSessionToken();
            present.add(token);
            if (watched.containsKey(token)) continue;
            MediaController.Callback callback = new MediaController.Callback() {
                @Override public void onMetadataChanged(MediaMetadata metadata) { prefetch(controller); }
                @Override public void onPlaybackStateChanged(PlaybackState state) { prefetch(controller); }
            };
            controller.registerCallback(callback, handler);
            watched.put(token, new Watched(controller, callback));
            prefetch(controller);
        }
        Iterator<Map.Entry<MediaSession.Token, Watched>> entries = watched.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<MediaSession.Token, Watched> entry = entries.next();
            if (present.contains(entry.getKey())) continue;
            Watched item = entry.getValue();
            item.controller().unregisterCallback(item.callback());
            entries.remove();
        }
    }

    private void prefetch(MediaController controller) {
        if (!listening) return;
        PlaybackState state = controller.getPlaybackState();
        if (state == null || state.getState() != PlaybackState.STATE_PLAYING) return;
        MediaMetadata metadata = controller.getMetadata();
        MediaLyrics.Track track = MediaLyrics.track(metadata);
        if (track != null) MediaLyricsCache.prefetch(this, track, MediaLyrics.embedded(metadata));
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        refreshCounts(false);
    }

    private void refreshCounts(boolean restoreConversations) {
        if (!listening) return;
        StatusBarNotification[] active;
        try { active = getActiveNotifications(); } catch (SecurityException ignored) { return; }
        Map<String, Integer> counts = new HashMap<>();
        if (active != null) for (int i = active.length - 1; i >= 0; i--) {
            StatusBarNotification entry = active[i];
            if (restoreConversations) rememberConversation(entry, false);
            Notification notification = entry.getNotification();
            if (notification == null || (notification.flags &
                    (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_ONGOING_EVENT)) != 0) continue;
            counts.merge(entry.getPackageName(), 1, Integer::sum);
        }
        activeCounts = counts;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        refreshCounts(false);
        rememberConversation(sbn, true);
    }

    private void rememberConversation(StatusBarNotification sbn, boolean updateRecents) {
        if (sbn == null || !Recents.social(this).equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Bundle ex = n.extras;
        if (ex == null) return;
        CharSequence title = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        if (title == null) title = ex.getCharSequence(Notification.EXTRA_TITLE);
        if (title == null) return;
        String shortcut = n.getShortcutId();
        String name = title.toString().trim();
        if (name.isEmpty() || name.toLowerCase(java.util.Locale.ROOT).contains("chat heads")
                || name.equalsIgnoreCase(Recents.socialLabel(this))) return;
        if (updateRecents) Recents.add(this, name, shortcut);
        PendingIntent open = n.contentIntent;
        if (open == null || !sbn.getPackageName().equals(open.getCreatorPackage())
                || (Build.VERSION.SDK_INT >= 31 && !open.isActivity())) return;
        if (shortcut == null && !Notification.CATEGORY_MESSAGE.equals(n.category)
                && !Notification.MessagingStyle.class.getName().equals(ex.getString(Notification.EXTRA_TEMPLATE))) return;
        conversationNotices.remove(sbn.getKey());
        conversationNotices.put(sbn.getKey(), new ConversationNotice(sbn.getPackageName(), name, shortcut, open));
        if (conversationNotices.size() > 40) {
            Iterator<String> oldest = conversationNotices.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }
}

