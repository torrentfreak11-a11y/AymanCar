package com.ayman.carhome;

import android.content.Context;
import android.graphics.Typeface;
import android.icu.text.SimpleDateFormat;
import android.icu.util.ULocale;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Base for the StandBy-style clock faces: animation loop + shared date helpers. */
public abstract class ClockFace extends View {

    private boolean running;
    protected final float d;
    protected static final Typeface ROUND_BLACK = Typeface.create("sans-serif-black", Typeface.BOLD);
    protected static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    protected static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private static final SimpleDateFormat HIJRI = new SimpleDateFormat("d MMMM y", new ULocale("en_US@calendar=islamic-umalqura"));

    public ClockFace(Context c) { super(c); d = c.getResources().getDisplayMetrics().density; }
    public ClockFace(Context c, AttributeSet a) { super(c, a); d = c.getResources().getDisplayMetrics().density; }

    /** Milliseconds between frames while visible. */
    protected abstract long frameMs();

    public void setRunning(boolean r) {
        running = r;
        if (r) invalidate();
    }

    /** Call at the end of onDraw. */
    protected void next() {
        if (running) postInvalidateDelayed(frameMs());
    }

    protected boolean h24() {
        return Prefs.get(getContext()).getBoolean("h24", false);
    }

    protected static String hijri(Date d) {
        return HIJRI.format(d) + " AH";
    }

    protected String timeText(Calendar c) {
        int h = h24() ? c.get(Calendar.HOUR_OF_DAY) : c.get(Calendar.HOUR);
        if (!h24() && h == 0) h = 12;
        return (h24() ? String.format(Locale.US, "%02d", h) : String.valueOf(h)) + ":" + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE));
    }

    protected static String fmt(String pattern, Date d) {
        return new java.text.SimpleDateFormat(pattern, Locale.US).format(d);
    }
}
