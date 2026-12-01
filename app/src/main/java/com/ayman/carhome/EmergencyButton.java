package com.ayman.carhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A slow red pulse keeps the foreground label legible at every point in the animation. */
public class EmergencyButton extends FrameLayout {
    private final GradientDrawable surface;
    private final boolean compact;
    private final ValueAnimator pulse;
    private final Paint watermark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect watermarkBounds = new Rect();
    private boolean translucent;

    public EmergencyButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        TypedArray options = context.obtainStyledAttributes(attrs, R.styleable.EmergencyButton);
        compact = options.getBoolean(R.styleable.EmergencyButton_compactEmergency, false);
        options.recycle();
        int border = Math.max(1, Math.round(density));
        surface = new GradientDrawable();
        surface.setColor(compact ? 0xff27171e : 0xffa6232d);
        surface.setStroke(border, compact ? 0xffd3545b : 0xffff8189);
        surface.setCornerRadius(10 * density);
        setBackground(surface);
        setClickable(true);
        setFocusable(true);
        setContentDescription(context.getString(R.string.emergency_label));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setWillNotDraw(compact);
        if (compact) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER);
            row.setLayoutDirection(LAYOUT_DIRECTION_LTR);
            TextView sos = label("SOS", 0xffff6d72, 850, 13, 17);
            row.addView(sos, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, .38f));
            row.addView(label(context.getString(R.string.emergency_label), Color.WHITE, 850, 13, 20),
                    new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, .62f));
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            watermark.setColor(0x43ffffff);
            watermark.setTypeface(typeface(context, 950));
            watermark.setTextSize(100);
            watermark.getTextBounds("SOS", 0, 3, watermarkBounds);
            addView(label(context.getString(R.string.emergency_label), Color.WHITE, 850, 15, 31),
                    new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }
        pulse = compact ? ValueAnimator.ofArgb(0xff98444c, 0xffff6d72) : ValueAnimator.ofArgb(0xff8f1620, 0xffec3944);
        pulse.setDuration(compact ? 1250 : 950);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(a -> {
            int color = (int) a.getAnimatedValue();
            if (compact) surface.setStroke(border, color);
            else surface.setColor(translucent ? (color & 0x00ffffff) | 0x9a000000 : color);
        });
    }

    void useTranslucentSurface() {
        translucent = true;
        surface.setColor(compact ? 0x8027171e : 0x9aa6232d);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (compact) return;
        float width = getWidth(), height = getHeight();
        float scaleX = width * .91f / watermarkBounds.width();
        float scaleY = height * .79f / watermarkBounds.height();
        canvas.save();
        canvas.translate(width / 2f, height / 2f);
        canvas.scale(scaleX, scaleY);
        canvas.drawText("SOS", -watermarkBounds.exactCenterX(), -watermarkBounds.exactCenterY(), watermark);
        canvas.restore();
    }

    private TextView label(String content, int color, int weight, int min, int max) {
        TextView label = new TextView(getContext());
        label.setText(content);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        label.setSingleLine();
        label.setTypeface(typeface(getContext(), weight));
        label.setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, TypedValue.COMPLEX_UNIT_SP);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return label;
    }

    static Typeface typeface(Context context, int weight) {
        return new Typeface.Builder(context.getAssets(), "Cairo.ttf")
                .setFontVariationSettings("'wght' " + weight)
                .build();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        refreshPulse();
    }

    @Override protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        refreshPulse();
    }

    private void refreshPulse() {
        if (pulse == null) return;
        if (isShown() && getWindowVisibility() == View.VISIBLE && ValueAnimator.areAnimatorsEnabled()) {
            if (!pulse.isStarted()) pulse.start();
        } else {
            pulse.cancel();
        }
    }

    @Override protected void onDetachedFromWindow() {
        pulse.cancel();
        super.onDetachedFromWindow();
    }

    @Override public CharSequence getAccessibilityClassName() {
        return "android.widget.Button";
    }
}

