package com.ayman.carhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;

import java.util.Calendar;

/** StandBy "Solar": the sky colour follows the time of day and a glowing sun travels round a 24-hour dial. */
public class SolarClockView extends ClockFace {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    // hour -> {top, bottom}
    private static final float[] H = {0, 5, 6.5f, 9, 15, 17.5f, 19, 24};
    private static final int[][] C = {
            {0xFF060B1E, 0xFF141E3C}, {0xFF0B1430, 0xFF27305A}, {0xFF3A3D7A, 0xFFFF9466}, {0xFF2F7BE0, 0xFF86C6FA},
            {0xFF2A73D8, 0xFF7FC0F7}, {0xFF4B3D8F, 0xFFFF7E5F}, {0xFF1C1C48, 0xFF4E3A78}, {0xFF060B1E, 0xFF141E3C}};

    public SolarClockView(Context c) { super(c); }
    public SolarClockView(Context c, AttributeSet a) { super(c, a); }

    @Override protected long frameMs() { return 60; }

    private static int mix(int a, int b, float f) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * f),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * f),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        Calendar cal = Calendar.getInstance();
        float hour = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f;
        int i = 0;
        while (i < H.length - 2 && hour >= H[i + 1]) i++;
        float f = (hour - H[i]) / (H[i + 1] - H[i]);
        int top = mix(C[i][0], C[i + 1][0], f), bottom = mix(C[i][1], C[i + 1][1], f);
        p.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        float R = Math.min(w, h) * 0.40f, cx = w / 2f, cy = h / 2f;
        RectF ring = new RectF(cx - R, cy - R, cx + R, cy + R);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * d);
        p.setColor(0x33FFFFFF);
        c.drawArc(ring, 0, 360, false, p);
        // daylight part of the dial (06:00 – 18:00) a little brighter; 00:00 at the bottom, 12:00 at the top
        p.setStrokeWidth(3.5f * d);
        p.setColor(0x66FFFFFF);
        c.drawArc(ring, 180, 180, false, p);
        for (int k = 0; k < 96; k++) {               // 15-minute marks
            double a = Math.toRadians(90 + k * 3.75);
            boolean hourMark = k % 4 == 0, major = k % 24 == 0;
            float len = (major ? 18 : hourMark ? 11 : 5) * d;
            p.setStrokeWidth((major ? 4f : hourMark ? 2.6f : 1.2f) * d);
            p.setColor(major ? 0xFFFFFFFF : hourMark ? 0xCCFFFFFF : 0x55FFFFFF);
            float r1 = R - len;
            c.drawLine(cx + r1 * (float) Math.cos(a), cy + r1 * (float) Math.sin(a), cx + R * (float) Math.cos(a), cy + R * (float) Math.sin(a), p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(MEDIUM);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(13 * d);
        p.setColor(0xCCFFFFFF);
        String[] lab = {"0", "6", "12", "18"};
        for (int k = 0; k < 4; k++) {
            double a = Math.toRadians(90 + k * 90);
            float rr = R - 32 * d;
            c.drawText(lab[k], cx + rr * (float) Math.cos(a), cy + rr * (float) Math.sin(a) + 5 * d, p);
        }
        p.setStyle(Paint.Style.FILL);

        double a = Math.toRadians(90 + hour * 15);
        float sx = cx + R * (float) Math.cos(a), sy = cy + R * (float) Math.sin(a);
        boolean day = hour >= 6 && hour < 18;
        float pulse = 1f + 0.08f * (float) Math.sin(SystemClock.uptimeMillis() / 700.0);
        int glow = day ? 0xFFFFE08A : 0xFFDCE6FF;
        p.setShader(new RadialGradient(sx, sy, 58 * d * pulse, new int[]{(0xAA << 24) | (glow & 0xFFFFFF), glow & 0xFFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawCircle(sx, sy, 58 * d * pulse, p);
        p.setShader(null);
        p.setColor(day ? 0xFFFFF4C2 : 0xFFF2F2F7);
        c.drawCircle(sx, sy, 22 * d, p);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(LIGHT);
        p.setColor(0xFFFFFFFF);
        p.setTypeface(ROUND_BLACK);
        p.setTextSize(R * 0.58f);
        c.drawText(timeText(cal), cx, cy + R * 0.08f, p);
        p.setTypeface(MEDIUM);
        p.setTextSize(22 * d);
        p.setColor(0xF0FFFFFF);
        c.drawText(fmt("EEEE, d MMMM yyyy", cal.getTime()), cx, cy + R * 0.36f, p);
        p.setTextSize(20 * d);
        p.setColor(0xFFFFE0A3);
        c.drawText(hijri(cal.getTime()), cx, cy + R * 0.36f + 28 * d, p);
        next();
    }
}
