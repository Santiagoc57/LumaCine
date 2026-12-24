package com.lumacontrol.cine;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.function.IntConsumer;

/** The pictures on top of a title: they follow your finger, with a small dot for each. Past the last one, «beyond» decides. */
final class Slides implements View.OnTouchListener {
    static final int MAX = 8;
    final ImageView now, side;
    final FrameLayout box;
    final LinearLayout dots;
    final ExecutorService work;
    final IntConsumer beyond;
    List<String> paths = new ArrayList<>();
    int at, sideAt = -1;
    private float x0, y0;
    private boolean drag;
    private VelocityTracker speed;

    Slides(ImageView now, LinearLayout dots, ExecutorService work, IntConsumer beyond) {
        this.now = now;
        this.dots = dots;
        this.work = work;
        this.beyond = beyond;
        box = (FrameLayout) now.getParent();
        side = new ImageView(now.getContext());
        side.setScaleType(ImageView.ScaleType.CENTER_CROP);
        side.setBackgroundColor(Ui.CARD);
        side.setVisibility(View.GONE);
        // under the shades, like the first one
        box.addView(side, box.indexOfChild(now) + 1, new FrameLayout.LayoutParams(-1, -1));
        box.setOnTouchListener(this);
    }

    /** The one showing first, then the rest without repeating it. */
    static List<String> order(String first, List<String> rest) {
        List<String> l = new ArrayList<>();
        if (first != null && !first.isEmpty()) l.add(first);
        for (String p : rest) if (l.size() < MAX && !l.contains(p)) l.add(p);
        return l;
    }

    void clear() { set(new ArrayList<>()); }

    void set(List<String> l) {
        settle();
        paths = l;
        at = 0;
        dots.removeAllViews();
        dots.setVisibility(l.size() < 2 ? View.GONE : View.VISIBLE);
        if (l.size() < 2) return;
        for (int i = 0; i < l.size(); i++) {
            View d = new View(dots.getContext());
            d.setBackground(Ui.round(0xFFFFFFFF, px(3)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(6), px(6));
            lp.setMargins(px(3), 0, px(3), 0);
            dots.addView(d, lp);
        }
        mark();
    }

    private int px(int dp) { return Ui.dp(now.getContext(), dp); }

    private void mark() {
        for (int i = 0; i < dots.getChildCount(); i++) dots.getChildAt(i).setAlpha(i == at ? 1f : 0.4f);
        dots.setContentDescription("Imagen " + (at + 1) + " de " + paths.size());
    }

    /** Ends whatever was moving, where it was going. */
    private void settle() {
        now.animate().cancel();
        side.animate().cancel();
        now.setTranslationX(0);
        side.setVisibility(View.GONE);
        side.setImageDrawable(null);
        sideAt = -1;
    }

    private void load(int k) {
        List<String> from = paths;
        String p = paths.get(k);
        work.submit(() -> {
            Bitmap b = Img.get(now.getContext(), p, "w1280", 1080);
            now.post(() -> {
                if (b == null || from != paths) return;
                if (sideAt == k) side.setImageBitmap(b);
                else if (at == k) now.setImageBitmap(b);
            });
        });
    }

    private boolean has(int dir) { return at + dir >= 0 && at + dir < paths.size(); }

    private void move(float dx) {
        int dir = dx < 0 ? 1 : -1;
        if (!has(dir)) { side.setVisibility(View.GONE); sideAt = -1; now.setTranslationX(dx * 0.2f); return; }
        if (sideAt != at + dir) {
            sideAt = at + dir;
            side.setImageDrawable(null);
            side.setVisibility(View.VISIBLE);
            load(sideAt);
        }
        now.setTranslationX(dx);
        side.setTranslationX(dx + dir * box.getWidth());
    }

    @Override public boolean onTouch(View v, MotionEvent e) {
        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (sideAt >= 0) land();
                x0 = e.getRawX();
                y0 = e.getRawY();
                drag = false;
                if (speed != null) speed.recycle();
                speed = VelocityTracker.obtain();
                speed.addMovement(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (speed != null) speed.addMovement(e);
                if (!drag && Math.abs(dx) > ViewConfiguration.get(v.getContext()).getScaledTouchSlop() && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                    drag = true;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (drag) move(dx);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                float vx = 0;
                if (speed != null) { speed.addMovement(e); speed.computeCurrentVelocity(1000); vx = speed.getXVelocity(); speed.recycle(); speed = null; }
                if (!drag) return true;
                drag = false;
                int dir = dx < 0 ? 1 : -1;
                boolean go = e.getActionMasked() == MotionEvent.ACTION_UP && (Math.abs(dx) > box.getWidth() * 0.3f || Math.abs(vx) > px(400) && vx * dx > 0 && Math.abs(dx) > px(24));
                release(dir, go);
                return true;
            default: return true;
        }
    }

    private boolean going;

    private void release(int dir, boolean go) {
        int w = box.getWidth();
        PathInterpolator ease = new PathInterpolator(0.2f, 0f, 0f, 1f);
        if (!has(dir)) {
            now.animate().translationX(0).setDuration(200).setInterpolator(ease).start();
            if (go) beyond.accept(dir);
            return;
        }
        going = go;
        side.animate().translationX(go ? 0 : dir * w).setDuration(240).setInterpolator(ease).start();
        now.animate().translationX(go ? -dir * w : 0).setDuration(240).setInterpolator(ease).withEndAction(this::land).start();
    }

    private void land() {
        if (sideAt < 0) return;
        int to = sideAt;
        boolean did = going;
        going = false;
        if (did) {
            at = to;
            now.setImageDrawable(side.getDrawable());
            mark();
        }
        settle();
        if (did && has(1)) { int k = at + 1; String p = paths.get(k); work.submit(() -> { Img.get(now.getContext(), p, "w1280", 1080); }); }
    }
}
