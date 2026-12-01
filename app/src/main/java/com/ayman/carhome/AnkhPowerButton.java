package com.ayman.carhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;

/** Uses the reference photograph inside the exact silhouette of its engraved ankh. */
public final class AnkhPowerButton extends View {
    private static final long TAP_WINDOW_MS = 550;
    private static final int POWER_MENU_ACTION = View.generateViewId();

    private final Bitmap reference;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path silhouette = silhouette();
    private final ColorMatrixColorFilter gold = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
            .255f, .858f, .087f, 0, 5,
            .190f, .641f, .065f, 0, 4,
            .108f, .365f, .037f, 0, 3,
            0, 0, 0, 1, 0
    }));
    private Shader backing;
    private Runnable sleep, menu;
    private int taps;
    private final Runnable completeTaps = () -> {
        int count = taps;
        cancelTaps();
        if (count > 0 && sleep != null) sleep.run();
    };

    public AnkhPowerButton(Context context, AttributeSet attributes) {
        super(context, attributes);
        reference = BitmapFactory.decodeResource(getResources(), R.drawable.ankh_reference);
        setContentDescription("مفتاح الحياة، إطفاء الشاشة");
        setFocusable(true);
        setOnClickListener(v -> {
            taps++;
            removeCallbacks(completeTaps);
            if (taps == 3) {
                cancelTaps();
                if (menu != null) menu.run();
            } else postDelayed(completeTaps, TAP_WINDOW_MS);
            invalidate();
        });
    }

    void setActions(Runnable sleepAction, Runnable menuAction) {
        sleep = sleepAction;
        menu = menuAction;
    }

    void cancelTaps() {
        removeCallbacks(completeTaps);
        taps = 0;
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        cancelTaps();
        super.onDetachedFromWindow();
    }

    @Override public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(POWER_MENU_ACTION, "فتح قائمة الطاقة"));
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == POWER_MENU_ACTION && menu != null) {
            cancelTaps();
            menu.run();
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float radius = Math.min(getWidth(), getHeight()) / 2f;
            float dx = event.getX() - getWidth() / 2f;
            float dy = event.getY() - getHeight() / 2f;
            if (dx * dx + dy * dy > radius * radius) return false;
        }
        return super.onTouchEvent(event);
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (width == 0 || height == 0) return;
        backing = new RadialGradient(width * .43f, height * .34f, width * .70f,
                new int[]{0x5d292013, 0x81110e0b, 0xa0080706}, null, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float center = getWidth() / 2f;
        float radius = Math.min(getWidth(), getHeight()) / 2f;
        float dp = getResources().getDisplayMetrics().density;
        paint.setColor(0x65090807);
        canvas.drawCircle(center, center, radius, paint);
        paint.setShader(backing);
        canvas.drawCircle(center, center, radius - 1.5f * dp, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.7f * dp);
        paint.setColor(taps > 0 || isPressed() ? 0xffffe19b : 0xffe6b660);
        canvas.drawCircle(center, center, radius - 2.7f * dp, paint);
        paint.setStrokeWidth(dp);
        paint.setColor(0x9de6b660);
        canvas.drawCircle(center, center, radius - 5.2f * dp, paint);
        paint.setStyle(Paint.Style.FILL);

        canvas.save();
        canvas.translate(center, center);
        float scale = radius * 1.64f / 1000f;
        canvas.scale(scale, scale);
        canvas.translate(-262, -529);
        canvas.clipPath(silhouette);
        paint.setColorFilter(gold);
        paint.setColor(0xffffffff);
        // The path traces the photo at 3× to keep its subpixel contour and holes.
        canvas.scale(3, 3);
        canvas.translate(-125, -115);
        canvas.drawBitmap(reference, 0, 0, paint);
        paint.setColorFilter(null);
        canvas.restore();
    }

    private static Path silhouette() {
        Path path = new Path();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.moveTo(250, 31);
        path.cubicTo(357, 17, 428, 97, 427, 201);
        path.cubicTo(431, 293, 377, 370, 326, 445);
        path.cubicTo(381, 445, 438, 433, 489, 416);
        path.quadTo(497, 413, 497, 427);
        path.lineTo(499, 541);
        path.quadTo(498, 557, 483, 556);
        path.cubicTo(429, 537, 376, 529, 304, 522);
        path.cubicTo(305, 665, 319, 824, 347, 1011);
        path.quadTo(348, 1026, 335, 1029);
        path.lineTo(173, 1029);
        path.quadTo(156, 1026, 160, 1012);
        path.cubicTo(186, 858, 205, 681, 207, 523);
        path.cubicTo(142, 530, 90, 539, 44, 554);
        path.quadTo(25, 555, 25, 542);
        path.lineTo(30, 418);
        path.quadTo(30, 404, 40, 405);
        path.cubicTo(109, 424, 168, 442, 190, 444);
        path.cubicTo(132, 367, 99, 293, 92, 231);
        path.cubicTo(78, 122, 145, 41, 250, 31);
        path.close();
        path.moveTo(242, 123);
        path.cubicTo(294, 119, 322, 145, 330, 186);
        path.cubicTo(347, 248, 320, 319, 268, 421);
        path.quadTo(261, 435, 249, 410);
        path.cubicTo(205, 354, 181, 283, 177, 230);
        path.cubicTo(170, 174, 191, 130, 242, 123);
        path.close();
        return path;
    }
}
