package com.ayman.carhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.AudioManager;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

/** Vertical music volume control with a separate mute button. */
public class VolumeView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final AudioManager audio;
    private final float density;
    private TextView muteButton;
    private int level = -1, max = 15, pointer = -1, lastAudible = -1;
    private boolean muted;
    private float expansion;
    private ValueAnimator animator;

    public VolumeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        audio = context.getSystemService(AudioManager.class);
        density = getResources().getDisplayMetrics().density;
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        refresh();
    }

    void bindMuteButton(TextView button) {
        muteButton = button;
        button.setOnClickListener(v -> {
            if (audio == null) return;
            refresh();
            if (muted || level == 0) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                            lastAudible > 0 ? lastAudible : Math.max(1, Math.round(max / 3f)), 0);
                }
            } else {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
            }
            refresh();
        });
        updateMuteLabel();
    }

    public void refresh() {
        if (audio == null) return;
        int limit = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        boolean isMuted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        if (current > 0 && !isMuted) lastAudible = current;
        if (level == current && max == limit && muted == isMuted) return;
        level = current;
        max = limit;
        muted = isMuted;
        setContentDescription("Media volume " + percent() + " percent");
        updateMuteLabel();
        invalidate();
    }

    private void updateMuteLabel() {
        if (muteButton == null) return;
        boolean off = muted || level == 0;
        muteButton.setText(off ? "Unmute" : "Mute");
        muteButton.setSelected(off);
    }

    private int percent() {
        return muted ? 0 : Math.round(Math.max(0, level) * 100f / max);
    }

    private float railTop() {
        return Math.min(getHeight() * .34f, 56 * density);
    }

    private float railBottom() {
        return Math.max(railTop() + 1, getHeight() - 16 * density);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float center = getWidth() / 2f;
        float railHalfWidth = (8 + 5 * expansion) * density;
        float top = railTop() - 5 * expansion * density;
        float bottom = railBottom() + 5 * expansion * density;
        paint.setColor(0xff374658);
        canvas.drawRoundRect(center - railHalfWidth, top, center + railHalfWidth, bottom, railHalfWidth, railHalfWidth, paint);
        float fillHeight = (bottom - top) * percent() / 100f;
        if (fillHeight > 0) {
            paint.setColor(0xff65c7e8);
            canvas.drawRoundRect(center - railHalfWidth, bottom - fillHeight, center + railHalfWidth, bottom,
                    railHalfWidth, railHalfWidth, paint);
        }
        paint.setColor(0xfff3f7ff);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize((26 + 3 * expansion) * density);
        canvas.drawText(String.valueOf(percent()), center,
                Math.min(35 * density, railTop() * .76f), paint);
    }

    private void setLevel(int value) {
        if (audio == null) return;
        if (value > 0 && muted) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
        if (value != level || muted) audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
        refresh();
    }

    private void slideTo(float y) {
        float fraction = 1 - (y - railTop()) / (railBottom() - railTop());
        setLevel(Math.round(Math.max(0, Math.min(1, fraction)) * max));
    }

    private void expand(boolean held) {
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(expansion, held ? 1 : 0);
        animator.setDuration(held ? 135 : 185);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            expansion = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void endDrag() {
        if (pointer == -1) return;
        pointer = -1;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        expand(false);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pointer = event.getPointerId(0);
                getParent().requestDisallowInterceptTouchEvent(true);
                expand(true);
                slideTo(event.getY());
                return true;
            case MotionEvent.ACTION_MOVE:
                int index = event.findPointerIndex(pointer);
                if (index >= 0) slideTo(event.getY(index));
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == pointer) endDrag();
                return true;
            case MotionEvent.ACTION_UP:
                if (pointer != -1) {
                    slideTo(event.getY());
                    performClick();
                }
                endDrag();
                return true;
            case MotionEvent.ACTION_CANCEL:
                endDrag();
                return true;
            default:
                return true;
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                0, max, muted ? 0 : Math.max(0, level)));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && args != null) {
            setLevel(Math.round(Math.max(0, Math.min(max, args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)))));
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }

    @Override protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        pointer = -1;
        expansion = 0;
        super.onDetachedFromWindow();
    }
}
