package com.ayman.carhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.TimeZone;

/** Offline prayer times, Umm al-Qura style (Fajr 18.5°, Isha 90 min after Maghrib, 120 in Ramadan). */
final class Prayer {

    static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};

    static final String[] ARABIC = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"};
    private Prayer() {}

    static double[] location(Context context) {
        SharedPreferences prefs = Prefs.get(context);
        for (String key : new String[]{"w_ll", "home", "work"}) {
            double[] coordinates = Geo.parse(prefs.getString(key, ""), 24.7136, 46.6753);
            if (coordinates != null) return coordinates;
        }
        return new double[]{24.7136, 46.6753};
    }

    private static double fix(double a, double b) { a = a - b * Math.floor(a / b); return a < 0 ? a + b : a; }
    private static double sin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double tan(double d) { return Math.tan(Math.toRadians(d)); }
    private static double asin(double x) { return Math.toDegrees(Math.asin(x)); }
    private static double acos(double x) { return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, x)))); }
    private static double atan2(double y, double x) { return Math.toDegrees(Math.atan2(y, x)); }
    private static double acot(double x) { return Math.toDegrees(Math.atan(1 / x)); }

    /** Times in local hours (e.g. 15.25 = 15:15) for the given day: Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha. */
    static double[] times(Calendar day, double lat, double lng) {
        int y = day.get(Calendar.YEAR), m = day.get(Calendar.MONTH) + 1, d = day.get(Calendar.DAY_OF_MONTH);
        double tz = TimeZone.getDefault().getOffset(day.getTimeInMillis()) / 3600000.0;
        if (m <= 2) { y -= 1; m += 12; }
        double A = Math.floor(y / 100.0), B = 2 - A + Math.floor(A / 4);
        double jd = Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + B - 1524.5 - lng / (15 * 24.0);

        double fajr = angleTime(jd, 5 / 24.0, 18.5, lat, true);
        double sunrise = angleTime(jd, 6 / 24.0, 0.833, lat, true);
        double dhuhr = midDay(jd, 12 / 24.0);
        double asr = asrTime(jd, 13 / 24.0, lat);
        double maghrib = angleTime(jd, 18 / 24.0, 0.833, lat, false);
        boolean ramadan = isRamadan(day);
        double isha = maghrib + (ramadan ? 2.0 : 1.5);
        double adj = tz - lng / 15.0;
        return new double[]{fajr + adj, sunrise + adj, dhuhr + adj, asr + adj, maghrib + adj, isha + adj};
    }

    private static double[] sun(double jd) {
        double D = jd - 2451545.0;
        double g = fix(357.529 + 0.98560028 * D, 360), q = fix(280.459 + 0.98564736 * D, 360);
        double L = fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360);
        double e = 23.439 - 0.00000036 * D;
        double RA = atan2(cos(e) * sin(L), cos(L)) / 15.0;
        double eqt = q / 15.0 - fix(RA, 24);
        double decl = asin(sin(e) * sin(L));
        return new double[]{decl, eqt};
    }

    private static double midDay(double jd, double t) {
        return fix(12 - sun(jd + t)[1], 24);
    }

    private static double angleTime(double jd, double t, double angle, double lat, boolean beforeNoon) {
        double decl = sun(jd + t)[0];
        double noon = midDay(jd, t);
        double T = acos((-sin(angle) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat))) / 15.0;
        return noon + (beforeNoon ? -T : T);
    }

    private static double asrTime(double jd, double t, double lat) {
        double decl = sun(jd + t)[0];
        double angle = -acot(1 + tan(Math.abs(lat - decl)));
        return angleTime(jd, t, angle, lat, false);
    }

    private static boolean isRamadan(Calendar day) {
        try {
            android.icu.util.IslamicCalendar ic = new android.icu.util.IslamicCalendar();
            ic.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            ic.setTimeInMillis(day.getTimeInMillis());
            return ic.get(android.icu.util.Calendar.MONTH) == 8;
        } catch (Throwable t) {
            return false;
        }
    }

    /** {index into NAMES, minutes from now} for the next prayer (skips Sunrise). */
    static int[] next(double lat, double lng) {
        Calendar now = Calendar.getInstance();
        double h = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60.0;
        double[] t = times(now, lat, lng);
        for (int i = 0; i < 6; i++) {
            if (i == 1) continue;
            if (t[i] > h) return new int[]{i, (int) Math.round((t[i] - h) * 60)};
        }
        Calendar tm = (Calendar) now.clone();
        tm.add(Calendar.DAY_OF_MONTH, 1);
        double[] t2 = times(tm, lat, lng);
        return new int[]{0, (int) Math.round((t2[0] + 24 - h) * 60)};
    }

    static String clock(double hours, boolean h24) {
        int mins = (int) Math.round(fix(hours, 24) * 60) % (24 * 60);
        int hh = mins / 60, mm = mins % 60;
        if (h24) return String.format(java.util.Locale.US, "%02d:%02d", hh, mm);
        int h12 = hh % 12 == 0 ? 12 : hh % 12;
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, mm, hh < 12 ? "AM" : "PM");
    }
}
