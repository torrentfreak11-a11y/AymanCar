package com.ayman.carhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;

import java.util.Calendar;

/** StandBy "Calendar": today big on the left, the whole month on the right with today in red. */
public class MonthCalendarView extends ClockFace {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int powerCornerClearance;

    public MonthCalendarView(Context c) { super(c); }
    public MonthCalendarView(Context c, AttributeSet a) { super(c, a); }

    @Override protected long frameMs() { return 1_000; }

    void setPowerCornerClearance(int pixels) {
        if (powerCornerClearance == pixels) return;
        powerCornerClearance = pixels;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        Calendar now = Calendar.getInstance();
        float left = 20 * d;
        float textWidth = w * .44f - left - 8 * d;
        float leftHeight = Math.min(h, Math.max(h * .5f, (h - powerCornerClearance - 10 * d) / .83f));
        String greet = Demo.on ? Demo.NAME : Prefs.get(getContext()).getString("greet", getContext().getString(R.string.def_greet));
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(ROUND_BLACK);
        p.setColor(0xFFFF453A);
        leftLine(c, fmt("EEEE", now.getTime()).toUpperCase(java.util.Locale.getDefault()),
                left, leftHeight * .23f, Math.min(25 * d, leftHeight * .105f), textWidth);
        p.setColor(0xFFFF9F0A);
        leftLine(c, timeText(now), left, leftHeight * .49f, leftHeight * .30f, textWidth);
        p.setTypeface(MEDIUM);
        p.setColor(0xEEFFFFFF);
        leftLine(c, "Drive safely,", left, leftHeight * .67f, Math.min(31 * d, leftHeight * .128f), textWidth);
        leftLine(c, greet + " \u2764\ufe0f", left, leftHeight * .83f, Math.min(34 * d, leftHeight * .139f), textWidth);

        // right: the two dates, big and faded, as the background of the month
        float bx0 = w * 0.44f, bx1 = w - 22 * d, bcx = (bx0 + bx1) / 2f, bw = bx1 - bx0;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(ROUND_BLACK);
        String g = fmt("d MMM yyyy", now.getTime()).toUpperCase();
        p.setTextSize(60 * d);
        float tw = p.measureText(g);
        if (tw > bw) p.setTextSize(60 * d * bw / tw);
        p.setColor(0x26FFFFFF);
        c.drawText(g, bcx, h * 0.47f, p);
        String hj = hijri(now.getTime()).toUpperCase();
        p.setTextSize(48 * d);
        float hw = p.measureText(hj);
        if (hw > bw) p.setTextSize(48 * d * bw / hw);
        p.setColor(0x2EFFC56B);
        c.drawText(hj, bcx, h * 0.80f, p);

        // month grid (week starts on Sunday)
        float gx = w * 0.44f, gw = w - gx - 22 * d;
        float cw = gw / 7f;
        float top = h * 0.17f;
        float rh = (h * 0.80f - top) / 7f;
        String[] days = {"S", "M", "T", "W", "T", "F", "S"};
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(MEDIUM);
        p.setTextSize(14 * d);
        for (int i = 0; i < 7; i++) {
            p.setColor(i >= 5 ? 0xFFFF6961 : 0xFF8E95A3);
            c.drawText(days[i], gx + cw * (i + 0.5f), top, p);
        }
        Calendar m = (Calendar) now.clone();
        m.set(Calendar.DAY_OF_MONTH, 1);
        int offset = m.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;
        int count = now.getActualMaximum(Calendar.DAY_OF_MONTH);
        int today = now.get(Calendar.DAY_OF_MONTH);
        p.setTextSize(17 * d);
        for (int day = 1; day <= count; day++) {
            int idx = offset + day - 1;
            int col = idx % 7, row = idx / 7;
            float x = gx + cw * (col + 0.5f), y = top + rh * (row + 1.1f);
            if (day == today) {
                p.setColor(0xFFFF453A);
                c.drawCircle(x, y - 6 * d, Math.min(cw, rh) * 0.42f, p);
                p.setColor(0xFFFFFFFF);
                p.setTypeface(ROUND_BLACK);
            } else {
                p.setTypeface(MEDIUM);
                p.setColor(col >= 5 ? 0xFF8E95A3 : (day < today ? 0xFF6B717C : 0xFFFFFFFF));
            }
            c.drawText(String.valueOf(day), x, y, p);
        }
        next();
    }
    private void leftLine(Canvas canvas, String text, float center, float baseline, float size, float width) {
        p.setTextSize(size);
        float measured = p.measureText(text);
        if (width > 0 && measured > width) p.setTextSize(size * width / measured);
        canvas.drawText(text, center, baseline, p);
    }
}
