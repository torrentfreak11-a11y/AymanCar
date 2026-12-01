package com.ayman.carhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;

import java.util.Calendar;
import java.util.Locale;

/** Analog clock styled like a car's speedometer, with the next prayer and a digital clock inside the dial. */
public class AnalogClockView extends ClockFace {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public AnalogClockView(Context c) { super(c); }
    public AnalogClockView(Context c, AttributeSet a) { super(c, a); }

    @Override protected long frameMs() { return 50; }

    private double[] where() {
        for (String k : new String[]{"w_ll", "home", "work"}) {
            double[] q = Geo.parse(Prefs.get(getContext()).getString(k, ""), 24.7136, 46.6753);
            if (q != null) return q;
        }
        return new double[]{24.7136, 46.6753};
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float R = Math.min(h * 0.45f, w * 0.30f);
        float cx = R + 22 * d, cy = h / 2f;
        Calendar cal = Calendar.getInstance();
        long ms = System.currentTimeMillis();
        float sec = cal.get(Calendar.SECOND) + (ms % 1000) / 1000f;
        float min = cal.get(Calendar.MINUTE) + sec / 60f;
        float hr = cal.get(Calendar.HOUR) + min / 60f;

        // dial face: dark radial like an instrument cluster
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx, cy, R, new int[]{0xFF1C2330, 0xFF0D1118, 0xFF05070A}, new float[]{0f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R, p);
        p.setShader(null);

        // glowing outer arc that fills with the seconds, like a gauge
        r.set(cx - R * 0.97f, cy - R * 0.97f, cx + R * 0.97f, cy + R * 0.97f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5 * d);
        p.setColor(0xFF1E2633);
        c.drawArc(r, 0, 360, false, p);
        c.save();
        c.rotate(-90, cx, cy);
        p.setShader(new SweepGradient(cx, cy, new int[]{0xFF0A84FF, 0xFF4FE3FF, 0xFF0A84FF}, null));
        c.drawArc(r, 0, sec * 6, false, p);
        p.setShader(null);
        c.restore();

        // ticks + numbers
        for (int i = 0; i < 60; i++) {
            boolean major = i % 5 == 0;
            p.setColor(major ? 0xFFFFFFFF : 0xFF5B6470);
            p.setStrokeWidth((major ? 3.4f : 1.5f) * d);
            double a = Math.toRadians(i * 6 - 90);
            float r1 = R * (major ? 0.80f : 0.85f), r2 = R * 0.90f;
            c.drawLine(cx + r1 * (float) Math.cos(a), cy + r1 * (float) Math.sin(a), cx + r2 * (float) Math.cos(a), cy + r2 * (float) Math.sin(a), p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(ROUND_BLACK);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(R * 0.12f);
        p.setColor(0xFFE6E9EE);
        for (int n = 1; n <= 12; n++) {
            double a = Math.toRadians(n * 30 - 90);
            c.drawText(String.valueOf(n), cx + R * 0.66f * (float) Math.cos(a), cy + R * 0.66f * (float) Math.sin(a) + R * 0.042f, p);
        }

        // two cards inside the dial: next prayer (above the centre) and digital time (below)
        double[] ll = where();
        int[] nx = Prayer.next(ll[0], ll[1]);
        double nowH = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0;
        String prayerTime = Prayer.clock(nowH + nx[1] / 60.0, h24());
        String left = nx[1] >= 60 ? String.format(Locale.US, "in %dh %02dm", nx[1] / 60, nx[1] % 60) : String.format(Locale.US, "in %d min", nx[1]);
        card(c, cx, cy - R * 0.33f, R * 0.86f, R * 0.30f, Prayer.NAMES[nx[0]].toUpperCase(Locale.US) + "  " + prayerTime, left, 0xFF30D158);
        card(c, cx, cy + R * 0.33f, R * 0.86f, R * 0.30f, timeText(cal) + String.format(Locale.US, ":%02d", cal.get(Calendar.SECOND)), null, 0xFFFFFFFF);

        // hands: tapered needles
        needle(c, cx, cy, hr * 30, R * 0.50f, R * 0.055f, 0xFFFFFFFF);
        needle(c, cx, cy, min * 6, R * 0.76f, R * 0.04f, 0xFFFFFFFF);
        needle(c, cx, cy, sec * 6, R * 0.86f, R * 0.022f, 0xFFFF453A);
        p.setColor(0xFFFF453A);
        c.drawCircle(cx, cy, 7 * d, p);
        p.setColor(0xFF0D1118);
        c.drawCircle(cx, cy, 2.5f * d, p);

        // date block to the right of the dial
        float x0 = cx + R + 26 * d, tx = (x0 + w) / 2f;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(ROUND_BLACK);
        p.setColor(0xFFFF453A);
        p.setTextSize(22 * d);
        c.drawText(fmt("EEEE", cal.getTime()).toUpperCase(Locale.US), tx, cy - 58 * d, p);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(84 * d);
        c.drawText(String.valueOf(cal.get(Calendar.DAY_OF_MONTH)), tx, cy + 28 * d, p);
        p.setTypeface(MEDIUM);
        p.setTextSize(20 * d);
        p.setColor(0xFFC9CED6);
        c.drawText(fmt("MMMM yyyy", cal.getTime()), tx, cy + 60 * d, p);
        p.setColor(0xFFFFC56B);
        p.setTextSize(17 * d);
        c.drawText(hijri(cal.getTime()), tx, cy + 88 * d, p);
        next();
    }

    private void card(Canvas c, float x, float y, float w, float h, String big, String small, int color) {
        r.set(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCC0B0E13);
        c.drawRoundRect(r, h * 0.3f, h * 0.3f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * d);
        p.setColor(0xFF2A3342);
        c.drawRoundRect(r, h * 0.3f, h * 0.3f, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(ROUND_BLACK);
        p.setColor(color);
        if (small == null) {
            p.setTextSize(h * 0.52f);
            c.drawText(big, x, y + h * 0.18f, p);
        } else {
            p.setTextSize(h * 0.36f);
            c.drawText(big, x, y - h * 0.02f, p);
            p.setTypeface(MEDIUM);
            p.setTextSize(h * 0.26f);
            p.setColor(0xFFC9CED6);
            c.drawText(small, x, y + h * 0.32f, p);
        }
    }

    private void needle(Canvas c, float cx, float cy, float deg, float len, float base, int color) {
        c.save();
        c.rotate(deg, cx, cy);
        Path n = new Path();
        n.moveTo(cx - base / 2, cy + len * 0.12f);
        n.lineTo(cx + base / 2, cy + len * 0.12f);
        n.lineTo(cx + base * 0.18f, cy - len);
        n.lineTo(cx - base * 0.18f, cy - len);
        n.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setShadowLayer(4 * d, 0, 0, 0x88000000);
        c.drawPath(n, p);
        p.clearShadowLayer();
        c.restore();
    }
}
