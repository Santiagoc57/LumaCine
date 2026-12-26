package com.lumacontrol.cine;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Small effects drawn by hand (no libraries). With Android's animations switched off everything stays still. */
final class Fx {
    private Fx() { }
    static boolean moves() { return ValueAnimator.areAnimatorsEnabled(); }
    private static float dp(View v) { return v.getResources().getDisplayMetrics().density; }
    private static int alpha(int color, float a) { return color & 0xFFFFFF | Math.round(Math.max(0, Math.min(1, a)) * 255) << 24; }

    // ---------- a ball of dots that turns while something thinks ----------
    static final class Orb extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final int a, b;
        Orb(Context c, int from, int to) { super(c); a = from; b = to; }
        private int mix(float k) { return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k)); }
        @Override protected void onDraw(Canvas c) {
            float t = moves() ? android.os.SystemClock.uptimeMillis() % 3600_000 / 1000f : 1, w = getWidth(), h = getHeight(), R = Math.min(w, h) * .38f;
            p.setShader(new RadialGradient(w / 2, h / 2, R * 1.3f, alpha(b, .35f), alpha(b, 0), Shader.TileMode.CLAMP)); c.drawCircle(w / 2, h / 2, R * 1.3f, p); p.setShader(null);
            for (int i = 0; i < 150; i++) {
                double y = 1 - 2 * (i + .5) / 150, q = Math.sqrt(1 - y * y), f = i * 2.39996 + t * .9;
                float wave = 1 + .1f * (float) Math.sin(t * 2.6 + y * 4 + i % 3), x = (float) (Math.cos(f) * q) * wave, z = (float) (Math.sin(f) * q) * wave;
                float tilt = .4f, yy = (float) y * wave * (float) Math.cos(tilt) - z * (float) Math.sin(tilt), zz = (float) y * wave * (float) Math.sin(tilt) + z * (float) Math.cos(tilt), near = (zz + 1.1f) / 2.2f;
                p.setColor(alpha(mix((float) (y + 1) / 2), .2f + .8f * near)); c.drawCircle(w / 2 + x * R, h / 2 + yy * R, R * (.014f + .034f * near), p);
            }
            if (moves() && isShown()) postInvalidateOnAnimation();
        }
    }

    // ---------- under the finger ----------
    /** A poster that leans towards the finger, like a card held by its middle. */
    static void tilt(View v) { v.setOnTouchListener((x, e) -> {
        int a = e.getActionMasked(); if (!moves()) return false;
        if (a == MotionEvent.ACTION_DOWN) { x.setCameraDistance(7000 * dp(x)); x.animate().cancel(); x.animate().rotationY((e.getX() / x.getWidth() - .5f) * 34).rotationX((.5f - e.getY() / x.getHeight()) * 26).scaleX(.95f).scaleY(.95f).setInterpolator(null).setDuration(110).start(); }
        else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) x.animate().rotationY(0).rotationX(0).scaleX(1).scaleY(1).setInterpolator(new android.view.animation.OvershootInterpolator(3)).setDuration(420).start();
        return false;
    }); }

    /** 0 before a, 1 after b, in proportion between them. */
    static float part(float v, float a, float b) { return Math.max(0, Math.min(1, (v - a) / (b - a))); }

    // ---------- a spring ----------
    /** Pulls a number towards where it should be, going a little past it before it stops. */
    static final class Spring implements android.view.Choreographer.FrameCallback {
        /** Stiffness and brake: with these it swings about twice. */
        static final float K = 420, C = 17;
        float pos, vel, goal; private final float still; private final Runnable draw; private boolean on; private long last;
        Spring(float at, float still, Runnable draw) { pos = goal = at; this.still = still; this.draw = draw; }
        void to(float g) { goal = g; go(); }
        /** Pushed out of place, but never further than «max». */
        void push(float d, float max) { pos = Math.max(goal - max, Math.min(goal + max, pos + d)); go(); }
        private void go() { if (!moves()) { pos = goal; vel = 0; draw.run(); return; } if (on) return; on = true; last = 0; android.view.Choreographer.getInstance().postFrameCallback(this); }
        /** True once it has stopped. */
        boolean step(float sec) { for (int i = 0; i < 4; i++) { float t = sec / 4; vel += ((goal - pos) * K - vel * C) * t; pos += vel * t; } if (Math.abs(goal - pos) > still || Math.abs(vel) > still * 20) return false; pos = goal; vel = 0; return true; }
        @Override public void doFrame(long now) {
            boolean end = step(last == 0 ? .016f : Math.min(.032f, (now - last) / 1e9f)); last = now; draw.run();
            if (end) on = false; else android.view.Choreographer.getInstance().postFrameCallback(this);
        }
    }

    // ---------- the «+» ----------
    /** Always there: it arrives with a bounce, sinks under the finger, turns into a ✕ and hangs back a little when the page moves. */
    static final class Plus {
        private final View f; private final float far; private final Spring size, lag, turn; private final android.widget.ScrollView sv; private int y; private boolean open, gone;
        Plus(View f, android.widget.ScrollView sv) {
            this.f = f; this.sv = sv; far = 12 * dp(f); size = new Spring(moves() ? 0 : 1, .002f, this::draw); lag = new Spring(0, .3f, this::draw); turn = new Spring(0, .2f, this::draw);
            draw(); f.postDelayed(() -> size.to(gone ? 0 : 1), 260);
            f.setOnTouchListener((v, e) -> { int a = e.getActionMasked(); if (gone) return true; if (a == MotionEvent.ACTION_DOWN) size.to(.82f); else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) size.to(1); return false; });
            sv.getViewTreeObserver().addOnScrollChangedListener(() -> { int d = sv.getScrollY() - y; y += d; if (d != 0 && !open) lag.push(-d * .2f, far); end(); });
        }
        /** At the very bottom it leaves, so the page needs no hole for it; it comes back as soon as you go up. Where nothing scrolls, it stays. */
        private void end() {
            boolean g = !open && sv.getScrollY() > 0 && sv.getChildAt(0) != null && sv.getScrollY() + sv.getHeight() >= sv.getChildAt(0).getHeight() + sv.getPaddingTop() + sv.getPaddingBottom() - 4 * dp(f);
            if (g != gone) { gone = g; f.setClickable(!g); size.to(g ? 0 : 1); }
        }
        void open(boolean o) { open = o; turn.to(o ? 45 : 0); }
        private void draw() { float k = Math.abs(lag.pos) / far; f.setTranslationY(lag.pos); float z = Math.max(0, size.pos); f.setScaleX(z * (1 - .08f * k)); f.setScaleY(z * (1 + .08f * k)); f.setRotation(turn.pos); }
    }

    /** The options of the «+» come out one after another from the button, and leave together. */
    static void fan(android.view.ViewGroup m, boolean open) {
        int n = m.getChildCount();
        if (open) m.setVisibility(View.VISIBLE);
        for (int i = 0; i < n; i++) {
            View v = m.getChildAt(i); v.animate().cancel(); v.setPivotX(v.getWidth()); v.setPivotY(v.getHeight());
            if (open) { v.setAlpha(0); v.setScaleX(.7f); v.setScaleY(.7f); v.setTranslationY(26 * dp(v)); v.animate().alpha(1).scaleX(1).scaleY(1).translationY(0).setStartDelay((n - 1 - i) * 28L).setDuration(340).setInterpolator(new android.view.animation.OvershootInterpolator(1.9f)).withEndAction(null).start(); }
            else v.animate().alpha(0).scaleX(.85f).scaleY(.85f).setStartDelay(0).setDuration(110).setInterpolator(null).withEndAction(i == 0 ? () -> m.setVisibility(View.GONE) : null).start();
        }
    }

    static void fade(View v, boolean in) {
        v.animate().cancel();
        if (in) { if (v.getVisibility() != View.VISIBLE) v.setAlpha(0); v.setVisibility(View.VISIBLE); v.animate().alpha(1).setDuration(160).withEndAction(null).start(); }
        else v.animate().alpha(0).setDuration(130).withEndAction(() -> v.setVisibility(View.GONE)).start();
    }
}
