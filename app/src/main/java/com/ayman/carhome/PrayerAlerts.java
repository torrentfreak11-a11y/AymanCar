package com.ayman.carhome;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;

/** Schedules the next of the five daily prayers using the same location and calculation as the prayer screen. */
public final class PrayerAlerts extends BroadcastReceiver {
    private static final String DUE = "com.ayman.carhome.action.PRAYER_DUE";
    private static final String LEGACY_CHANNEL = "prayer_times";
    private static final String CHIME_CHANNEL = "prayer_chime";
    private static final String SCHEDULED_AT = "prayer_alarm_at";
    private static final String LAST_ALERT = "prayer_alert_delivered_at";
    private static final long LATE_WINDOW = 30 * 60_000L;
    private static final int NOTIFICATION_ID = 757;

    private record Occurrence(long time, int index) { }

    static void schedule(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications != null && notifications.areNotificationsEnabled()) channelFor(context, notifications);
        schedule(context, false);
    }

    private static void schedule(Context context, boolean replaceOverdue) {
        long now = System.currentTimeMillis();
        long existing = Prefs.get(context).getLong(SCHEDULED_AT, 0);
        if (!replaceOverdue && existing <= now && now - existing < LATE_WINDOW
                && Prefs.get(context).getLong(LAST_ALERT, 0) != existing) return;

        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (manager == null) return;
        double[] coordinates = Prayer.location(context);
        Occurrence next = nextPrayer(now, coordinates[0], coordinates[1]);
        if (next == null) return;
        Intent intent = new Intent(context, PrayerAlerts.class).setAction(DUE)
                .putExtra("time", next.time()).putExtra("prayer", next.index());
        PendingIntent alarm = PendingIntent.getBroadcast(context, NOTIFICATION_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.time(), alarm);
            } catch (SecurityException revoked) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.time(), alarm);
            }
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.time(), alarm);
        }
        Prefs.get(context).edit().putLong(SCHEDULED_AT, next.time()).apply();
    }

    private static Occurrence nextPrayer(long now, double latitude, double longitude) {
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(now);
        day.add(Calendar.DAY_OF_MONTH, -1);
        Occurrence result = null;
        for (int d = 0; d < 4; d++, day.add(Calendar.DAY_OF_MONTH, 1)) {
            Calendar midnight = (Calendar) day.clone();
            midnight.set(Calendar.HOUR_OF_DAY, 0);
            midnight.set(Calendar.MINUTE, 0);
            midnight.set(Calendar.SECOND, 0);
            midnight.set(Calendar.MILLISECOND, 0);
            double[] hours = Prayer.times(day, latitude, longitude);
            for (int i = 0; i < hours.length; i++) {
                if (i == 1 || !Double.isFinite(hours[i])) continue;
                Calendar at = (Calendar) midnight.clone();
                at.add(Calendar.MINUTE, (int) Math.round(hours[i] * 60));
                long timestamp = at.getTimeInMillis();
                if (timestamp > now && (result == null || timestamp < result.time())) {
                    result = new Occurrence(timestamp, i);
                }
            }
        }
        return result;
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (DUE.equals(intent.getAction())) {
            long when = intent.getLongExtra("time", 0);
            int prayer = intent.getIntExtra("prayer", -1);
            long age = System.currentTimeMillis() - when;
            if (prayer >= 0 && prayer < Prayer.ARABIC.length && prayer != 1 && age >= 0 && age < LATE_WINDOW
                    && Prefs.get(context).getLong(LAST_ALERT, 0) != when) {
                Prefs.get(context).edit().putLong(LAST_ALERT, when).apply();
                notifyPrayer(context, when, prayer);
            }
        }
        schedule(context, true);
    }

    private static void notifyPrayer(Context context, long when, int prayer) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return;
        String channel = channelFor(context, manager);
        PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID,
                new Intent(context, PrayerActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String localTime = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(when));
        Notification notification = new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_mosque)
                .setContentTitle("حان وقت صلاة " + Prayer.ARABIC[prayer])
                .setContentText(localTime)
                .setWhen(when)
                .setShowWhen(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        manager.notify(NOTIFICATION_ID, notification);
    }

    private static String channelFor(Context context, NotificationManager manager) {
        if (manager.getNotificationChannel(CHIME_CHANNEL) != null) return CHIME_CHANNEL;
        NotificationChannel legacy = manager.getNotificationChannel(LEGACY_CHANNEL);
        // Android freezes a channel's sound once created. Keep the original when its user set a sound or silenced it.
        if (legacy != null && (legacy.getImportance() != NotificationManager.IMPORTANCE_DEFAULT
                || !Settings.System.DEFAULT_NOTIFICATION_URI.equals(legacy.getSound())
                || (Build.VERSION.SDK_INT >= 29 && legacy.hasUserSetImportance())
                || (Build.VERSION.SDK_INT >= 30 && legacy.hasUserSetSound()))) return LEGACY_CHANNEL;

        NotificationChannel channel = new NotificationChannel(CHIME_CHANNEL, "مواقيت الصلاة", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("تنبيهات دخول أوقات الصلوات الخمس");
        if (legacy != null) {
            channel.setVibrationPattern(legacy.getVibrationPattern());
            channel.enableVibration(legacy.shouldVibrate());
            channel.enableLights(legacy.shouldShowLights());
            channel.setLightColor(legacy.getLightColor());
            channel.setShowBadge(legacy.canShowBadge());
        }
        // Refer to the raw resource by name to keep the channel sound URI stable across updates.
        Uri sound = new Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority(context.getPackageName()).appendPath("raw").appendPath("prayer_welcome").build();
        channel.setSound(sound, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        manager.createNotificationChannel(channel);
        return CHIME_CHANNEL;
    }
}
