package com.ayman.carhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * Soft, slow weather backgrounds in the spirit of the phone weather apps:
 * gradient sky, glowing sun, fluffy clouds that drift, layered rain, twinkling stars, drifting haze.
 */
public class WeatherView extends View {

    public static final int CLEAR = 0, CLOUDS = 1, RAIN = 2, THUNDER = 3, FOG = 4, SNOW = 5;

    private int kind = CLEAR;
    private boolean day = true;
    private boolean running;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint sky = new Paint();
    private final Random rnd = new Random(11);

    private Bitmap cloudNear, cloudFar;
    private static final int DROPS = 90, STARS = 70;
    private final float[] dx = new float[DROPS], dy = new float[DROPS], dz = new float[DROPS];
    private final float[] sx = new float[STARS], sy = new float[STARS], sp = new float[STARS], ss = new float[STARS];
    private long last;
    private float flash;
    private float nextFlash = 3f;

    public WeatherView(Context c) { super(c); init(); }
    public WeatherView(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        for (int i = 0; i < DROPS; i++) { dx[i] = rnd.nextFloat(); dy[i] = rnd.nextFloat(); dz[i] = 0.35f + rnd.nextFloat() * 0.65f; }
        for (int i = 0; i < STARS; i++) { sx[i] = rnd.nextFloat(); sy[i] = rnd.nextFloat() * 0.75f; sp[i] = rnd.nextFloat() * 6.28f; ss[i] = 0.6f + rnd.nextFloat() * 1.4f; }
    }

    public void setWeather(int kind, boolean day) {
        this.kind = kind;
        this.day = day;
        buildSky(getWidth(), getHeight());
        buildClouds(getWidth(), getHeight());
        invalidate();
    }

    public void setRunning(boolean r) {
        running = r;
        last = SystemClock.uptimeMillis();
        if (r) invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        buildSky(w, h);
        buildClouds(w, h);
    }

    private void buildSky(int w, int h) {
        if (h <= 0) return;
        int[] c;
        if (!day) c = kind == CLEAR ? new int[]{0xFF050A1F, 0xFF0D1838, 0xFF1F2A55} : new int[]{0xFF0B1020, 0xFF1A2235, 0xFF2B3346};
        else switch (kind) {
            case CLEAR: c = new int[]{0xFF1565C0, 0xFF3D8BE0, 0xFF8EC5F2}; break;
            case CLOUDS: c = new int[]{0xFF4A6886, 0xFF7090AE, 0xFFA9BED2}; break;
            case RAIN: c = new int[]{0xFF2E3B4B, 0xFF46566A, 0xFF66788C}; break;
            case THUNDER: c = new int[]{0xFF141824, 0xFF262C3D, 0xFF3C4357}; break;
            case FOG: c = new int[]{0xFF8C7B62, 0xFFB09D80, 0xFFD2C4A8}; break; // fog / dust haze
            default: c = new int[]{0xFF6F86A0, 0xFFA7B8CB, 0xFFDCE4EE}; break;
        }
        sky.setShader(new LinearGradient(0, 0, 0, h, c, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
    }

    /** Pre-render two soft cloud bitmaps (blurry puffs made of radial gradients). */
    private void buildClouds(int w, int h) {
        if (w <= 0 || h <= 0) return;
        boolean dark = kind == RAIN || kind == THUNDER || !day;
        cloudNear = makeCloud((int) (w * 0.7f), (int) (h * 0.42f), dark ? 0xFF8C96A4 : 0xFFFFFFFF, 7, 0.95f);
        cloudFar = makeCloud((int) (w * 0.5f), (int) (h * 0.3f), dark ? 0xFF6E7888 : 0xFFE9F1FA, 6, 0.75f);
    }

    private Bitmap makeCloud(int cw, int ch, int color, int puffs, float alpha) {
        if (cw <= 0 || ch <= 0) return null;
        Bitmap b = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(color);
        int rgb = color & 0xFFFFFF;
        for (int i = 0; i < puffs; i++) {
            float x = cw * (0.18f + 0.64f * i / (puffs - 1f)) + (r.nextFloat() - 0.5f) * cw * 0.06f;
            float y = ch * (0.62f - 0.22f * (float) Math.sin(Math.PI * i / (puffs - 1f))) + (r.nextFloat() - 0.5f) * ch * 0.06f;
            float rad = ch * (0.30f + 0.16f * (float) Math.sin(Math.PI * i / (puffs - 1f)));
            int a = (int) (alpha * 235);
            q.setShader(new RadialGradient(x, y, rad, new int[]{(a << 24) | rgb, ((int) (a * 0.75f) << 24) | rgb, rgb},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rad, q);
        }
        return b;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        float t = now / 1000f;
        p.setShader(null);
        p.setAlpha(255);
        c.drawRect(0, 0, w, h, sky);

        if (!day) drawNight(c, w, h, t);
        else if (kind == CLEAR || kind == CLOUDS) drawSun(c, w, h, t, kind == CLOUDS ? 0.6f : 1f);

        if (kind == CLOUDS || kind == RAIN || kind == THUNDER || (kind == CLEAR && day)) {
            int n = kind == CLEAR ? 1 : kind == CLOUDS ? 3 : 4;
            drawClouds(c, w, h, t, n, kind == CLEAR ? 0.55f : 1f);
        }
        if (kind == RAIN || kind == THUNDER) drawRain(c, w, h, dt);
        if (kind == THUNDER) drawLightning(c, w, h, dt);
        if (kind == FOG) drawHaze(c, w, h, t);
        if (kind == SNOW) drawSnow(c, w, h, t, dt);

        // gentle bottom shade so the clock text always reads well
        p.setShader(new LinearGradient(0, h * 0.35f, 0, h, 0x00000000, 0x66000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        if (running) postInvalidateDelayed(33);
    }

    private void drawSun(Canvas c, int w, int h, float t, float strength) {
        float cx = w * 0.80f, cy = h * 0.20f, r = Math.min(w, h) * 0.085f;
        float pulse = 1f + 0.04f * (float) Math.sin(t * 0.8f);
        // wide sky glow
        p.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.75f,
                new int[]{((int) (110 * strength) << 24) | 0xFFF3C4, ((int) (40 * strength) << 24) | 0xFFE7A8, 0x00FFE7A8},
                new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        // halo
        p.setShader(new RadialGradient(cx, cy, r * 3.2f * pulse,
                new int[]{((int) (200 * strength) << 24) | 0xFFF8E1, 0x00FFF8E1}, null, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 3.2f * pulse, p);
        // disc
        p.setShader(new RadialGradient(cx, cy, r, new int[]{0xFFFFFFFF, 0xFFFFF4C2}, null, Shader.TileMode.CLAMP));
        p.setAlpha((int) (255 * strength));
        c.drawCircle(cx, cy, r, p);
        p.setAlpha(255);
        p.setShader(null);
    }

    private void drawNight(Canvas c, int w, int h, float t) {
        p.setShader(null);
        boolean clear = kind == CLEAR || kind == CLOUDS;
        if (clear) {
            for (int i = 0; i < STARS; i++) {
                float a = 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(t * (0.6f + ss[i] * 0.4f) + sp[i]));
                p.setColor(((int) (a * 230) << 24) | 0xFFFFFF);
                c.drawCircle(sx[i] * w, sy[i] * h, ss[i] * getResources().getDisplayMetrics().density * 0.9f, p);
            }
        }
        float cx = w * 0.80f, cy = h * 0.22f, r = Math.min(w, h) * 0.075f;
        p.setShader(new RadialGradient(cx, cy, r * 4f, new int[]{0x55DCE6FF, 0x00DCE6FF}, null, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 4f, p);
        p.setShader(null);
        Path moon = new Path();
        moon.addCircle(cx, cy, r, Path.Direction.CW);
        Path bite = new Path();
        bite.addCircle(cx + r * 0.42f, cy - r * 0.18f, r * 0.88f, Path.Direction.CW);
        moon.op(bite, Path.Op.DIFFERENCE);
        p.setColor(0xFFF6F1DE);
        c.drawPath(moon, p);
        if (kind == CLOUDS) drawClouds(c, w, h, t, 2, 0.6f);
    }

    private void drawClouds(Canvas c, int w, int h, float t, int count, float alpha) {
        if (cloudNear == null || cloudFar == null) return;
        p.setShader(null);
        for (int i = 0; i < count; i++) {
            boolean far = i % 2 == 1;
            Bitmap b = far ? cloudFar : cloudNear;
            float speed = far ? 6f : 11f;                 // pixels per second — slow, like real clouds
            float span = w + b.getWidth();
            float x = ((t * speed + i * span / Math.max(1, count) + i * 137) % span) - b.getWidth();
            float y = h * (far ? 0.04f + 0.10f * i : 0.02f + 0.16f * i);
            p.setAlpha((int) (255 * alpha * (far ? 0.8f : 1f)));
            c.drawBitmap(b, x, y, p);
        }
        p.setAlpha(255);
    }

    private void drawRain(Canvas c, int w, int h, float dt) {
        p.setShader(null);
        p.setStrokeCap(Paint.Cap.ROUND);
        float den = getResources().getDisplayMetrics().density;
        for (int i = 0; i < DROPS; i++) {
            float z = dz[i];
            dy[i] += dt * (0.9f + 1.4f * z);
            if (dy[i] > 1.08f) { dy[i] = -0.08f; dx[i] = rnd.nextFloat() * 1.15f; }
            float x = dx[i] * w - dy[i] * w * 0.08f, y = dy[i] * h;
            float len = (10 + 22 * z) * den;
            p.setStrokeWidth((0.7f + 1.2f * z) * den);
            p.setColor(((int) (40 + 120 * z) << 24) | 0xDDE8F5);
            c.drawLine(x, y, x - len * 0.18f, y + len, p);
        }
    }

    private void drawLightning(Canvas c, int w, int h, float dt) {
        nextFlash -= dt;
        if (nextFlash <= 0) { flash = 1f; nextFlash = 4f + rnd.nextFloat() * 7f; }
        if (flash > 0) {
            p.setShader(null);
            p.setColor(((int) (flash * 150) << 24) | 0xE8EEFF);
            c.drawRect(0, 0, w, h, p);
            flash -= dt * 2.6f;
        }
    }

    private void drawHaze(Canvas c, int w, int h, float t) {
        for (int i = 0; i < 4; i++) {
            float y = h * (0.25f + i * 0.2f);
            float off = (float) Math.sin(t * 0.12f + i * 1.7f) * w * 0.25f;
            p.setShader(new LinearGradient(0, y - h * 0.12f, 0, y + h * 0.12f,
                    new int[]{0x00FFFFFF, 0x3DFFF6E6, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.save();
            c.translate(off, 0);
            c.drawRect(-w * 0.3f, y - h * 0.12f, w * 1.3f, y + h * 0.12f, p);
            c.restore();
        }
        p.setShader(null);
    }

    private void drawSnow(Canvas c, int w, int h, float t, float dt) {
        p.setShader(null);
        float den = getResources().getDisplayMetrics().density;
        for (int i = 0; i < DROPS; i++) {
            float z = dz[i];
            dy[i] += dt * (0.05f + 0.12f * z);
            if (dy[i] > 1.04f) { dy[i] = -0.04f; dx[i] = rnd.nextFloat(); }
            float x = dx[i] * w + (float) Math.sin(t * 0.8f + i) * 14 * den * z;
            p.setColor(((int) (90 + 150 * z) << 24) | 0xFFFFFF);
            c.drawCircle(x, dy[i] * h, (1.2f + 2.4f * z) * den, p);
        }
    }

    /** Open-Meteo (WMO) weather code to an animation kind. */
    public static int kindFor(int code) {
        if (code <= 1) return CLEAR;
        if (code <= 3) return CLOUDS;
        if (code == 45 || code == 48) return FOG;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return SNOW;
        if (code >= 95) return THUNDER;
        if (code >= 51) return RAIN;
        return CLOUDS;
    }

    public static String label(int code) {
        if (code == 0) return "Clear";
        if (code <= 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code >= 95) return "Thunderstorm";
        return "—";
    }
}
