package com.lumacontrol.cine;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.lang.ref.WeakReference;

/** The poster you tap grows into the detail with a short fade, and shrinks back to the same spot when you close it. */
final class Hero {
    /** Set just before opening a detail; that detail takes it. */
    static Hero next;

    final WeakReference<View> from;
    final Bitmap bmp;
    final String key;
    boolean busy;
    ImageView over;

    private Hero(View v, Bitmap b, String key) { from = new WeakReference<>(v); bmp = b; this.key = key; }

    static Hero of(View v, String key) {
        if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0) v = ((ViewGroup) v).getChildAt(0);
        if (!(v instanceof ImageView) || !v.isAttachedToWindow()) return null;
        ImageView iv = (ImageView) v;
        if (!(iv.getDrawable() instanceof BitmapDrawable) || iv.getWidth() == 0) return null;
        return new Hero(iv, ((BitmapDrawable) iv.getDrawable()).getBitmap(), key);
    }

    /** Where the poster is now, relative to the detail's root; null if it's no longer on screen. */
    private Rect spot(View root) {
        View v = from.get();
        if (v == null || !v.isAttachedToWindow() || v.getWidth() == 0) return null;
        int[] p = new int[2], r = new int[2];
        v.getLocationOnScreen(p);
        ((View) root.getParent()).getLocationOnScreen(r);
        Rect out = new Rect(p[0] - r[0], p[1] - r[1], p[0] - r[0] + v.getWidth(), p[1] - r[1] + v.getHeight());
        return out.bottom < 0 || out.top > root.getHeight() || out.right < 0 || out.left > root.getWidth() ? null : out;
    }

    void enter(FrameLayout root) {
        busy = true;
        over = new ImageView(root.getContext());
        over.setImageBitmap(bmp);
        over.setScaleType(ImageView.ScaleType.CENTER_CROP);
        over.setElevation(100);
        root.addView(over, new FrameLayout.LayoutParams(-1, root.getResources().getDisplayMetrics().widthPixels * 3 / 2));
        root.setVisibility(View.INVISIBLE);
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                root.setVisibility(View.VISIBLE);
                Rect s = spot(root);
                if (s == null) { done(root); return true; }
                run(root, s, true, () -> done(root));
                return true;
            }
        });
    }

    private void done(FrameLayout root) {
        root.removeView(over);
        at(root, new Rect(0, 0, root.getWidth(), root.getHeight()), 1);
        root.setClipBounds(null);
        busy = false;
    }

    /** False if it can't go back to the poster (then the detail closes the usual way). */
    boolean leave(FrameLayout root, String current, Runnable end) {
        Rect s = key.equals(current) ? spot(root) : null;
        if (s == null || busy) return false;
        busy = true;
        over.setAlpha(0f);
        if (over.getParent() == null) root.addView(over);
        run(root, s, false, end);
        return true;
    }

    /** t = 0 on the poster, 1 full screen. */
    private void at(View root, Rect s, float t) {
        float w = root.getWidth(), h = root.getHeight(), k = s.width() / w, sc = k + (1 - k) * t;
        root.setPivotX(0);
        root.setPivotY(0);
        root.setScaleX(sc);
        root.setScaleY(sc);
        root.setTranslationX(s.left * (1 - t));
        root.setTranslationY(s.top * (1 - t));
        float from = s.height() / k;
        root.setClipBounds(new Rect(0, 0, (int) w, (int) (from + (h - from) * t)));
    }

    private void run(FrameLayout root, Rect s, boolean in, Runnable end) {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(in ? 0 : 1, in ? 1 : 0);
        at(root, s, in ? 0 : 1);
        a.setDuration(in ? 280 : 230);
        a.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        a.addUpdateListener(x -> {
            float t = (float) x.getAnimatedValue();
            at(root, s, t);
            over.setAlpha(Math.max(0f, Math.min(1f, 1.25f - t * 1.6f)));
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator x) { end.run(); } });
        a.start();
    }
}
