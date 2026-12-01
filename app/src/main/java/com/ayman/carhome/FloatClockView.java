package com.ayman.carhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;

import java.util.Calendar;

/** StandBy "Float": huge rounded digits, each in its own colour gradient, gently floating. */
public class FloatClockView extends ClockFace {

    private static final int[][] PALETTE = {
            {0xFFFF8A65, 0xFFFF4081}, {0xFFFFD54F, 0xFFFF9800}, {0xFF69F0AE, 0xFF00BFA5},
            {0xFF82B1FF, 0xFF7C4DFF}, {0xFFFF80AB, 0xFFEA80FC}};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FloatClockView(Context c) { super(c); }
    public FloatClockView(Context c, AttributeSet a) { super(c, a); }

    @Override protected long frameMs() { return 40; }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        Calendar cal = Calendar.getInstance();
        String time = timeText(cal);
        float t = SystemClock.uptimeMillis() / 1000f;

        p.setTypeface(ROUND_BLACK);
        p.setTextAlign(Paint.Align.LEFT);
        float size = h * 0.56f;
        p.setTextSize(size);
        float total = p.measureText(time);
        if (total > w * 0.92f) { size *= w * 0.92f / total; p.setTextSize(size); total = p.measureText(time); }
        float x = (w - total) / 2f;
        float base = h * 0.58f + size * 0.35f;
        int ci = (cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE)) % PALETTE.length;
        for (int i = 0; i < time.length(); i++) {
            String ch = String.valueOf(time.charAt(i));
            float cw = p.measureText(ch);
            float bob = (float) Math.sin(t * 0.9f + i * 0.9f) * 5 * d;
            if (ch.equals(":")) {
                p.setShader(null);
                p.setColor(0x99FFFFFF);
            } else {
                int[] g = PALETTE[(ci + i) % PALETTE.length];
                p.setShader(new LinearGradient(x, base - size * 0.8f + bob, x + cw, base + bob, g[0], g[1], Shader.TileMode.CLAMP));
            }
            c.drawText(ch, x, base + bob, p);
            x += cw;
        }
        p.setShader(null);
        p.setTypeface(MEDIUM);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(20 * d);
        p.setColor(0xCCFFFFFF);
        c.drawText(fmt("EEEE, d MMMM", cal.getTime()) + "   ·   " + hijri(cal.getTime()), w / 2f, h - 30 * d, p);
        next();
    }
}
