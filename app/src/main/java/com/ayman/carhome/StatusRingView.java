package com.ayman.carhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Arrays;
import java.util.Locale;

/** The approved cartouche artwork with live status indicators painted between its layers. */
public class StatusRingView extends View {
    private static final int GOLD = 0xffe6b660;
    private static final int PALE = 0xffffe19b;
    private static final int GRAY = 0xff575353;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final float DESIGN_HEIGHT = 650;
    private final RectF artwork = new RectF(0, 0, 180, 578);
    private final RectF battery = new RectF(56, 47, 124, 164);
    private final Path clip = new Path();
    private final Path bolt = new Path();
    private final Path[] waves = new Path[3];
    private static final int BATTERY = 1, EYE = 2, WIFI = 3, NETWORK = 4;
    private static final int WIFI_ACTION = View.generateViewId(), AIRPLANE_ACTION = View.generateViewId();
    private final Bitmap shell, flightArt, eyeArt;
    private Runnable wifiTap, networkTap;
    private int pressedZone, activePointer = -1, animatedZone;
    private float reveal;
    private ValueAnimator movement;
    private TextView eyeMessage;
    private ViewGroup eyeMessageHost;
    private int percent = -1;
    private int wifi = -1;
    private int[] cellular = {-1};
    private String[] operators = {""};
    private boolean charging, airplane;
    private String percentText = "–";
    private final Rect baseStripe = new Rect(68, 1092, 292, 1126);
    private final RectF stripeDestination = new RectF();
    private final android.text.TextPaint carrierMeasure = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface carrierFace = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private Shader fill;

    public StatusRingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        shell = BitmapFactory.decodeResource(getResources(), R.drawable.status_cartouche_shell);
        flightArt = BitmapFactory.decodeResource(getResources(), R.drawable.status_cartouche_flight);
        eyeArt = BitmapFactory.decodeResource(getResources(), R.drawable.status_cartouche_eye);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        clip.addRoundRect(battery, 33, 33, Path.Direction.CW);
        bolt.moveTo(93, 108);
        bolt.lineTo(81, 124);
        bolt.lineTo(88, 124);
        bolt.lineTo(85, 136);
        bolt.lineTo(100, 118);
        bolt.lineTo(92, 118);
        bolt.close();
        waves[0] = arc(81, 335, 86, 330, 94, 330, 99, 335);
        waves[1] = arc(72, 324, 82, 314, 98, 314, 108, 324);
        waves[2] = arc(62, 312, 77, 297, 103, 297, 118, 312);
        updateDescription();
    }

    private static Path arc(float x, float y, float a, float b, float c, float d, float e, float f) {
        Path path = new Path();
        path.moveTo(x, y);
        path.cubicTo(a, b, c, d, e, f);
        return path;
    }

    void setBattery(int newPercent, boolean isCharging) {
        if (percent == newPercent && charging == isCharging) return;
        percent = newPercent;
        charging = isCharging;
        percentText = percent < 0 ? "–" : percent + "%";
        int top = percent > 50 ? 0xff68d67f : percent > 20 ? 0xfff9cc41 : 0xfffc6657;
        int bottom = percent > 50 ? 0xff216e39 : percent > 20 ? 0xff9d6912 : 0xff8a2427;
        if (percent > 0) fill = new LinearGradient(0, fillTop(), 0, battery.bottom, top, bottom, Shader.TileMode.CLAMP);
        changed();
    }

    void setSignal(int wifiLevel, int[] cellLevels, boolean airplaneMode, String[] names) {
        if (wifi == wifiLevel && airplane == airplaneMode
                && Arrays.equals(cellular, cellLevels) && Arrays.equals(operators, names)) return;
        wifi = wifiLevel;
        cellular = cellLevels.clone();
        operators = names.clone();
        airplane = airplaneMode;
        changed();
    }

    private void changed() {
        updateDescription();
        invalidate();
    }

    private void updateDescription() {
        String wlan = wifi < 0 ? "Wi-Fi disconnected" : "Wi-Fi " + wifi + " of 3";
        StringBuilder status = new StringBuilder(String.format(Locale.US, "Battery %s%s. %s. ",
                percentText, charging ? ", charging" : "", wlan));
        if (airplane) status.append("Airplane mode. ");
        for (int i = 0; i < cellular.length; i++) {
            if (!airplane) {
                if (cellular.length > 1) status.append("SIM ").append(i + 1).append(" ");
                status.append(cellular[i] < 0 ? "No cellular signal" : "Cellular " + cellular[i] + " of 4").append(". ");
            }
            if (!operators[i].isEmpty()) status.append("Network ").append(operators[i]).append(". ");
        }
        setContentDescription(status.toString().trim());
    }

    void setActions(Runnable wifiAction, Runnable airplaneAction) {
        wifiTap = wifiAction;
        networkTap = airplaneAction;
    }

    private float scale() {
        return Math.min(getWidth() / artwork.width(), getHeight() / DESIGN_HEIGHT);
    }

    private int touchZone(float x, float y) {
        float scale = scale();
        if (scale <= 0) return 0;
        x = (x - (getWidth() - artwork.width() * scale) / 2f) / scale;
        y = (y - (getHeight() - DESIGN_HEIGHT * scale) / 2f) / scale;
        if (x < 12 || x > 168) return 0;
        if (y >= 23 && y < 176) return BATTERY;
        if (y >= 180 && y < 281) return EYE;
        if (y >= 286 && y < 375) return WIFI;
        return y >= 387 && y < 620 ? NETWORK : 0;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressedZone = touchZone(event.getX(), event.getY());
                if (pressedZone == 0) return false;
                activePointer = event.getPointerId(0);
                getParent().requestDisallowInterceptTouchEvent(true);
                if (pressedZone == BATTERY || pressedZone == EYE) animatePress(pressedZone, true);
                if (pressedZone == EYE) showEyeMessage();
                return true;
            case MotionEvent.ACTION_MOVE:
                int index = event.findPointerIndex(activePointer);
                if (index < 0 || touchZone(event.getX(index), event.getY(index)) != pressedZone) clearPress();
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == activePointer) clearPress();
                return true;
            case MotionEvent.ACTION_UP:
                int zone = pressedZone;
                clearPress();
                if (zone == touchZone(event.getX(), event.getY()) && (zone == WIFI || zone == NETWORK)) {
                    performClick();
                    runAction(zone);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                clearPress();
                return true;
            default:
                return activePointer >= 0;
        }
    }

    private void clearPress() {
        if (pressedZone == EYE) hideEyeMessage();
        if (pressedZone == BATTERY || pressedZone == EYE) animatePress(pressedZone, false);
        pressedZone = 0;
        activePointer = -1;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
    }

    private void showEyeMessage() {
        if (!(getRootView() instanceof ViewGroup host) || host.getWidth() == 0 || host.getHeight() == 0) return;
        if (eyeMessage == null) {
            eyeMessage = new TextView(getContext());
            eyeMessage.setText(R.string.cartouche_eye_message);
            eyeMessage.setTypeface(EmergencyButton.typeface(getContext(), 750));
            eyeMessage.setTextSize(24);
            eyeMessage.setTextColor(PALE);
            eyeMessage.setGravity(Gravity.CENTER);
            eyeMessage.setTextDirection(TEXT_DIRECTION_RTL);
            eyeMessage.setPadding(dp(18), dp(6), dp(18), dp(6));
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xe9151010);
            background.setCornerRadius(dp(16));
            background.setStroke(dp(1), 0xbbe6b660);
            eyeMessage.setBackground(background);
            eyeMessage.setElevation(dp(5));
        }
        hideEyeMessage();
        int margin = dp(12);
        eyeMessage.measure(MeasureSpec.makeMeasureSpec(host.getWidth() - 2 * margin, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int[] viewPosition = new int[2], hostPosition = new int[2];
        getLocationInWindow(viewPosition);
        host.getLocationInWindow(hostPosition);
        float scale = scale();
        int eyeLeft = viewPosition[0] - hostPosition[0] + Math.round((getWidth() - artwork.width() * scale) / 2f + 38 * scale);
        int eyeY = viewPosition[1] - hostPosition[1] + Math.round((getHeight() - DESIGN_HEIGHT * scale) / 2f + 223 * scale);
        int width = eyeMessage.getMeasuredWidth(), height = eyeMessage.getMeasuredHeight();
        int left = Math.max(margin, Math.min(eyeLeft - width - margin, host.getWidth() - width - margin));
        int top = Math.max(margin, Math.min(eyeY - height / 2, host.getHeight() - height - margin));
        eyeMessageHost = host;
        host.getOverlay().add(eyeMessage);
        eyeMessage.layout(left, top, left + width, top + height);
        announceForAccessibility(eyeMessage.getText());
    }

    private void hideEyeMessage() {
        if (eyeMessageHost == null) return;
        eyeMessageHost.getOverlay().remove(eyeMessage);
        eyeMessageHost = null;
    }

    private int dp(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private void animatePress(int zone, boolean down) {
        if (movement != null) movement.cancel();
        if (animatedZone != zone) reveal = 0;
        animatedZone = zone;
        movement = ValueAnimator.ofFloat(reveal, down ? 1 : 0);
        movement.setDuration(down ? 190 : 220);
        movement.setInterpolator(new DecelerateInterpolator());
        movement.addUpdateListener(value -> {
            reveal = (float) value.getAnimatedValue();
            invalidate();
        });
        movement.start();
    }

    private void runAction(int zone) {
        Runnable action = zone == WIFI ? wifiTap : networkTap;
        if (action != null) action.run();
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(WIFI_ACTION, "Toggle Wi-Fi"));
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AIRPLANE_ACTION,
                airplane ? "Turn off airplane mode" : "Turn on airplane mode"));
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == WIFI_ACTION || action == AIRPLANE_ACTION) {
            runAction(action == WIFI_ACTION ? WIFI : NETWORK);
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    @Override protected void onDetachedFromWindow() {
        hideEyeMessage();
        if (movement != null) movement.cancel();
        reveal = 0;
        pressedZone = 0;
        activePointer = -1;
        super.onDetachedFromWindow();
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus && pressedZone == EYE) clearPress();
    }

    private float fillTop() {
        return battery.bottom - battery.height() * percent / 100f;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = scale();
        canvas.save();
        canvas.translate((getWidth() - artwork.width() * scale) / 2f, (getHeight() - DESIGN_HEIGHT * scale) / 2f);
        canvas.scale(scale, scale);

        paint.setColor(0xffffffff);
        boolean hasOperatorNames = cellular.length > 1 || !operators[0].isEmpty();
        if (hasOperatorNames) {
            canvas.save();
            canvas.clipRect(0, 0, 180, 545);
            canvas.drawBitmap(shell, null, artwork, paint);
            canvas.restore();
        } else {
            canvas.drawBitmap(shell, null, artwork, paint);
        }
        float batteryReveal = animatedZone == BATTERY ? reveal : 0;
        if (batteryReveal == 0) drawBattery(canvas);
        float eyeReveal = animatedZone == EYE ? reveal : 0;
        if (eyeReveal == 0) drawEye(canvas, 0);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4.7f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.save();
        canvas.translate(0, 8);
        for (int i = 0; i < waves.length; i++) {
            paint.setColor(wifi <= i ? GRAY : i == 0 ? PALE : GOLD);
            canvas.drawPath(waves[i], paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(wifi >= 0 ? PALE : GRAY);
        canvas.drawCircle(90, 346.5f, 3.5f, paint);
        canvas.restore();
        if (airplane) {
            paint.setColor(0xffffffff);
            canvas.drawBitmap(flightArt, null, artwork, paint);
        } else {
            for (int i = 0; i < cellular.length; i++) {
                float center = cellular.length == 1 ? 90 : 69 + 42 * i;
                drawSignalDots(canvas, center, cellular[i]);
            }
        }
        if (hasOperatorNames) for (int i = 0; i < operators.length; i++) {
            drawOperatorStripe(canvas, operators[i], 562 + i * 37);
        }
        if (batteryReveal > 0) {
            canvas.save();
            canvas.translate(-170 * batteryReveal, 0);
            float zoom = 1 + .5f * batteryReveal;
            canvas.scale(zoom, zoom, battery.centerX(), battery.centerY());
            drawBattery(canvas);
            canvas.restore();
        }
        if (eyeReveal > 0) drawEye(canvas, eyeReveal);
        canvas.restore();
    }

    private final Path eyeOpening = eyeOpening();

    private static Path eyeOpening() {
        Path shape = new Path();
        shape.moveTo(47, 215);
        shape.cubicTo(64, 214, 70, 207, 90, 206);
        shape.cubicTo(107, 206, 115, 215, 132, 215);
        shape.lineTo(132, 224);
        shape.cubicTo(120, 224, 114, 230, 105, 232);
        shape.cubicTo(83, 237, 66, 231, 47, 223);
        shape.close();
        return shape;
    }

    private void drawEye(Canvas canvas, float progress) {
        paint.setColor(0xffffffff);
        if (progress == 0) {
            canvas.drawBitmap(eyeArt, null, artwork, paint);
            return;
        }

        canvas.save();
        // Keep the whole glyph inside the view so the hardware canvas can draw the wink.
        canvas.translate(-16 * progress, 0);
        paint.setAlpha(255);
        canvas.save();
        canvas.clipOutPath(eyeOpening);
        canvas.drawBitmap(eyeArt, null, artwork, paint);
        canvas.restore();
        canvas.save();
        canvas.clipPath(eyeOpening);
        // Keep the pupil in the original artwork and squeeze the opening into a partial wink.
        canvas.scale(1f, 1f - .60f * progress, 90f, 220f);
        canvas.clipPath(eyeOpening);
        canvas.drawBitmap(eyeArt, null, artwork, paint);
        canvas.restore();
        paint.setAlpha(255);
        canvas.restore();
    }

    private void drawSignalDots(Canvas canvas, float center, int level) {
        for (int dot = 0; dot < 4; dot++) {
            boolean illuminated = level >= 4 - dot;
            float y = 407 + dot * 25;
            paint.setColor(illuminated ? GOLD : GRAY);
            canvas.drawCircle(center, y, 6, paint);
            if (illuminated) {
                paint.setColor(PALE);
                canvas.drawOval(center - 3, y - 4.5f, center + 2.5f, y - 2.1f, paint);
            }
        }
    }

    private void drawOperatorStripe(Canvas canvas, String name, float centerY) {
        carrierMeasure.setTypeface(carrierFace);
        carrierMeasure.setTextSize(31);
        float width = carrierMeasure.measureText(name);
        if (width > 118) carrierMeasure.setTextSize(Math.max(22, 31 * 118 / width));
        CharSequence display = android.text.TextUtils.ellipsize(name, carrierMeasure, 118,
                android.text.TextUtils.TruncateAt.END);
        float halfGap = name.isEmpty() ? 0 : carrierMeasure.measureText(display, 0, display.length()) / 2 + 8;
        stripeDestination.set(11, centerY - 8, 169, centerY + 8);
        paint.setColor(0xffffffff);
        canvas.save();
        if (halfGap > 0) canvas.clipOutRect(90 - halfGap, centerY - 10, 90 + halfGap, centerY + 10);
        canvas.drawBitmap(shell, baseStripe, stripeDestination, paint);
        canvas.restore();
        if (name.isEmpty()) return;
        paint.setTypeface(carrierFace);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(carrierMeasure.getTextSize());
        paint.setColor(PALE);
        canvas.drawText(display, 0, display.length(), 90, centerY - (paint.ascent() + paint.descent()) / 2, paint);
    }

    private void drawBattery(Canvas canvas) {
        paint.setColor(0xe1282525);
        canvas.drawRoundRect(battery, 33, 33, paint);
        if (percent > 0) {
            canvas.save();
            canvas.clipPath(clip);
            paint.setShader(fill);
            canvas.drawRect(battery.left, fillTop(), battery.right, battery.bottom, paint);
            paint.setShader(null);
            canvas.restore();
        }
        paint.setColor(0xffe0b15f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        canvas.drawRoundRect(battery, 33, 33, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(2.6f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(80, 171, 100, 171, paint);
        paint.setTypeface(carrierFace);
        paint.setTextSize(percent == 100 ? 30 : 35);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xfffff9eb);
        paint.setShadowLayer(1.4f, 0, 1.4f, 0xe018100e);
        float width = paint.measureText(percentText);
        if (width > 62) paint.setTextScaleX(62 / width);
        canvas.drawText(percentText, 90, charging ? 97 : 105, paint);
        paint.setTextScaleX(1);
        paint.clearShadowLayer();
        if (charging) {
            paint.setColor(PALE);
            paint.setShadowLayer(4, 0, 0, 0x99ffad30);
            canvas.drawPath(bolt, paint);
            paint.clearShadowLayer();
        }
    }
}


