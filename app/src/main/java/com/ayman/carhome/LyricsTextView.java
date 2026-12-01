package com.ayman.carhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.util.AttributeSet;
import android.widget.TextView;

/** Draws a rounded, translucent highlight behind the active cue without changing text layout. */
public class LyricsTextView extends TextView {
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF highlight = new RectF();
    private int cueStart = -1, cueEnd = -1;

    public LyricsTextView(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    void showCue(int start, int end) {
        cueStart = start;
        cueEnd = end;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (layout != null && cueStart >= 0 && cueEnd > cueStart && cueEnd <= length()) {
            int first = layout.getLineForOffset(cueStart);
            int last = layout.getLineForOffset(cueEnd - 1);
            float left = layout.getLineLeft(first);
            float right = layout.getLineRight(first);
            for (int line = first + 1; line <= last; line++) {
                left = Math.min(left, layout.getLineLeft(line));
                right = Math.max(right, layout.getLineRight(line));
            }
            float dp = getResources().getDisplayMetrics().density;
            int x = getCompoundPaddingLeft();
            int y = getTotalPaddingTop();
            highlight.set(x + left - 10 * dp, y + layout.getLineTop(first) - 3 * dp,
                    x + right + 10 * dp, y + layout.getLineBaseline(last)
                            + layout.getLineDescent(last) + 3 * dp);
            highlightPaint.setStyle(Paint.Style.FILL);
            highlightPaint.setColor(0x55f6ce86);
            canvas.drawRoundRect(highlight, 12 * dp, 12 * dp, highlightPaint);
            highlightPaint.setStyle(Paint.Style.STROKE);
            highlightPaint.setStrokeWidth(dp);
            highlightPaint.setColor(0x66fff0cb);
            canvas.drawRoundRect(highlight, 12 * dp, 12 * dp, highlightPaint);
        }
        super.onDraw(canvas);
    }
}
