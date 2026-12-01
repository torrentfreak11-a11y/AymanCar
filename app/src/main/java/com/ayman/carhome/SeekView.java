package com.ayman.carhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/** Song progress bar that grows thick while touched, so it is easy to drag while driving. */
public class SeekView extends View {

    public interface OnSeek { void onSeek(long positionMs); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private long pos, dur;
    private boolean touching;
    private float touchFrac;
    private float grow; // 0 = thin, 1 = big
    private OnSeek listener;

    public SeekView(Context c) { super(c); }
    public SeekView(Context c, AttributeSet a) { super(c, a); }

    public void setOnSeek(OnSeek l) { listener = l; }

    public void setProgress(long positionMs, long durationMs) {
        pos = positionMs;
        dur = durationMs;
        if (!touching) invalidate();
    }

    private static String fmt(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        float target = touching ? 1f : 0f;
        if (Math.abs(grow - target) > 0.01f) { grow += (target - grow) * 0.35f; postInvalidateOnAnimation(); } else grow = target;

        float thick = (6 + grow * 18) * d;
        float cy = h * 0.38f;
        float frac = touching ? touchFrac : (dur > 0 ? Math.min(1f, pos / (float) dur) : 0f);
        r.set(0, cy - thick / 2, w, cy + thick / 2);
        p.setColor(0xFF3A3F48);
        c.drawRoundRect(r, thick / 2, thick / 2, p);
        r.right = Math.max(thick, w * frac);
        p.setColor(0xFFFFFFFF);
        c.drawRoundRect(r, thick / 2, thick / 2, p);

        p.setTextSize((13 + grow * 5) * d);
        p.setColor(touching ? 0xFFFFFFFF : 0xFF8E95A3);
        p.setFakeBoldText(touching);
        float ty = h - 4 * d;
        long shown = touching ? (long) (touchFrac * dur) : pos;
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(dur > 0 ? fmt(shown) : "", 0, ty, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(dur > 0 ? "-" + fmt(dur - shown) : "", w, ty, p);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (dur <= 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                getParent().requestDisallowInterceptTouchEvent(true);
                touching = true;
                touchFrac = Math.max(0f, Math.min(1f, e.getX() / getWidth()));
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (listener != null) listener.onSeek((long) (touchFrac * dur));
                pos = (long) (touchFrac * dur);
                touching = false;
                invalidate();
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                touching = false;
                invalidate();
                return true;
        }
        return true;
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
