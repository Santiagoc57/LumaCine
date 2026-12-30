package com.lumacontrol.cine;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.SystemClock;
import android.widget.ImageView;

/** MOVIE ★ FILMS on a dark surface. Sparkles follow the real star in the fitted artwork. */
final class MovieLogo extends ImageView {
    private static final String KEY = "res:movie_films";
    private static final int PERIOD = 8500, START = 750, GAP = 360, DURATION = 640;
    // Positions from the original 2313 x 360 SVG, including its transparent margins.
    private static final float[] X = {1200f / 2313, 1161.3f / 2313, 1284f / 2313};
    private static final float[] Y = {50.65f / 360, 140.42f / 360, 309.35f / 360};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path glint = new Path();
    private final Rect visible = new Rect();
    private final Shader halo = new RadialGradient(0, 0, 1.4f, 0xb075ffb6, 0x0075ffb6, Shader.TileMode.CLAMP);
    private long epoch;

    // Vertical cuts through the transparent gaps of the supplied SVG, in its 2313-unit viewport.
    // Keep the star at its exact source location so its glints need no separate alignment.
    private static final float[] CUTS = {0,287,535,775,839,1040,1360,1559,1623,1790,2048,2313};
    private static final int STAR = 5;
    // The chosen header has 50-unit capitals, 55-unit tracking and 43 units on
    // either side of a 155-unit star. Map those proportions to our 272-unit star.
    private static final float LETTER_SCALE = .51f, TRACKING = 97f, STAR_GAP = 76f;
    private final boolean header;

    static MovieLogo header(Activity a) { return new MovieLogo(a, true); }

    MovieLogo(Activity a) { this(a, false); }

    private MovieLogo(Activity a, boolean header) {
        super(a);
        this.header = header;
        setContentDescription("MOVIE ★ FILMS");
        setScaleType(ScaleType.FIT_CENTER);
        glint.moveTo(0, -1);
        glint.quadTo(.08f, -.1f, .8f, 0);
        glint.quadTo(.08f, .1f, 0, 1);
        glint.quadTo(-.08f, .1f, -.8f, 0);
        glint.quadTo(-.08f, -.1f, 0, -1);
        glint.close();
        Bitmap hit = Img.MEM.get(KEY);
        if (hit != null) setImageBitmap(hit);
        else new Thread(() -> {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inScaled = false;
            opt.inSampleSize = 4; // 1150 × 179 instead of 4600 × 716.
            Bitmap logo = BitmapFactory.decodeResource(a.getResources(), R.raw.movie_films, opt);
            if (logo == null) return;
            Img.MEM.put(KEY, logo);
            a.runOnUiThread(() -> {
                if (!a.isFinishing() && !a.isDestroyed()) setImageBitmap(logo);
            });
        }, "wordmark").start();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) invalidate();
    }

    static float strength(long phase, int point) {
        long t = phase - START - point * GAP;
        if (t <= 0 || t >= DURATION) return 0;
        double wave = Math.sin(Math.PI * t / DURATION);
        return (float) (wave * wave);
    }

    // Anchor E and F next to the star, then space the other letters outwards.
    static float headerX(int glyph, float x) {
        if (glyph == STAR) return x;
        boolean left = glyph < STAR;
        float wordEdge = left ? 1016f : 1384f;
        float targetEdge = left ? 1064f - STAR_GAP : 1336f + STAR_GAP;
        int gaps = glyph - (left ? STAR - 1 : STAR + 1);
        return targetEdge + (x - wordEdge) * LETTER_SCALE + gaps * (TRACKING - 22f * LETTER_SCALE);
    }

    private void drawHeader(Canvas canvas) {
        android.graphics.drawable.Drawable art = getDrawable();
        if (art == null) return;
        float unit = art.getIntrinsicWidth() / 2313f, middle = art.getIntrinsicHeight() / 2f;
        canvas.save();
        canvas.translate(getPaddingLeft(), getPaddingTop());
        canvas.concat(getImageMatrix());
        for (int i = 0; i < CUTS.length - 1; i++) {
            canvas.save();
            float from = CUTS[i] * unit;
            canvas.translate(headerX(i, CUTS[i]) * unit - from, 0);
            if (i != STAR) canvas.scale(LETTER_SCALE, LETTER_SCALE, from, middle);
            canvas.clipRect(from, 0, CUTS[i + 1] * unit, 2 * middle);
            art.draw(canvas);
            canvas.restore();
        }
        canvas.restore();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (header) drawHeader(canvas);
        else super.onDraw(canvas);
        if (getDrawable() == null || !isShown() || !hasWindowFocus() || !Fx.moves() || !getLocalVisibleRect(visible)) return;
        long now = SystemClock.uptimeMillis();
        if (epoch == 0) epoch = now;
        long phase = (now - epoch) % PERIOD;
        if (phase < START) { postInvalidateDelayed(START - phase); return; }
        if (phase >= START + GAP * (X.length - 1) + DURATION) {
            postInvalidateDelayed(PERIOD - phase + START);
            return;
        }
        float w = getDrawable().getIntrinsicWidth(), h = getDrawable().getIntrinsicHeight();
        if (w <= 0 || h <= 0) return;
        canvas.save();
        canvas.translate(getPaddingLeft(), getPaddingTop());
        canvas.concat(getImageMatrix());
        for (int i = 0; i < X.length; i++) {
            float k = strength(phase, i);
            if (k <= 0) continue;
            float radius = h * (i == 0 ? .21f : .16f) * (.4f + .6f * k);
            canvas.save();
            canvas.translate(w * X[i], h * Y[i]);
            canvas.rotate(22 * (1 - k));
            canvas.scale(radius, radius);
            paint.setShader(halo);
            paint.setAlpha(Math.round(205 * k));
            canvas.drawCircle(0, 0, 1.4f, paint);
            paint.setShader(null);
            paint.setColor(0xffffffff);
            paint.setAlpha(Math.round(255 * k));
            canvas.drawPath(glint, paint);
            canvas.restore();
        }
        canvas.restore();
        postInvalidateOnAnimation();
    }
}
