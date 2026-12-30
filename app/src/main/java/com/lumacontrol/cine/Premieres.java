package com.lumacontrol.cine;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/** Top estrenos. Keep the artwork, title and badges on separate layers. */
final class Premieres extends LinearLayout {
    static final int HOLD = 5200;
    // A slow push and a horizontal pan. The latter stays within the enlarged crop.
    static float scaleAt(float progress) { return 1.03f + .16f * progress; }
    static float panAt(float progress) { return -.009f + .064f * progress; }
    // Keep the upper part of the frame in view as the zoom grows, even for faces near the top.
    static float verticalAt(float progress) { return (scaleAt(progress) - 1f) * .40f; }
    private final HomeActivity home;
    private final ExecutorService images;
    private final LinearLayout row;
    private final HorizontalScrollView rail;
    private final boolean auto;
    private final int width, height, step;
    private final Rect visible = new Rect();
    private final AccessibilityManager accessibility;
    private boolean touching, running;
    private int current = -1;
    private final Runnable advance = this::advanceSlide;

    private void advanceSlide() {
        sync();
        if (!running) return;
        move(current + 1);
        postDelayed(advance, HOLD);
    }
    private final Runnable snap = () -> move(current);
    private final ViewTreeObserver.OnScrollChangedListener visibility = this::sync;
    private ValueAnimator slide;

    static int width(Context c) { return c.getResources().getDisplayMetrics().widthPixels * 87 / 100; }
    static int height(Context c, int w) { return Math.max(w * 9 / 16, Ui.dp(c, 148 + 72 * Math.max(0, c.getResources().getConfiguration().fontScale - 1))); }

    Premieres(HomeActivity a, List<JSONObject> items, ExecutorService images) {
        super(a);
        home = a;
        auto = CineWidget.opt(a,"premieres_motion",true);
        this.images = images;
        accessibility = a.getSystemService(AccessibilityManager.class);
        width = width(a);
        height = height(a, width);
        step = width + dp(10);
        setOrientation(VERTICAL);
        rail = new HorizontalScrollView(a) {
            @Override public void fling(int velocity) {
                // A quick swipe advances a single title even when the drag was short.
                int next = (int) Math.round((getScrollX() + Math.signum(velocity) * step * .38) / step);
                post(() -> { if (isAttachedToWindow() && !touching) move(Math.min(row.getChildCount() - 1, Math.max(0, next))); });
            }
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    touching = true;
                    stopSlide();
                    removeCallbacksFromStrip();
                    sync();
                }
                boolean handled = super.dispatchTouchEvent(e);
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    touching = false;
                    Premieres.this.postDelayed(snap, 90);
                    sync();
                }
                return handled;
            }
        };
        rail.setHorizontalScrollBarEnabled(false);
        rail.setOverScrollMode(OVER_SCROLL_NEVER);
        row = new LinearLayout(a);
        int right = Math.max(0, a.getResources().getDisplayMetrics().widthPixels - width - dp(16));
        row.setPadding(dp(16), 0, right, 0);
        rail.addView(row);
        addView(rail, new LayoutParams(-1, height));
        for (JSONObject it : items) {
            LayoutParams lp = new LayoutParams(width, height);
            if (row.getChildCount() > 0) lp.leftMargin = dp(10);
            row.addView(new Card(it), lp);
        }
        rail.setOnScrollChangeListener((v,x,y,old,oy) -> select(Math.round((float) x / step)));
    }

    private int dp(float x) { return Ui.dp(home, x); }
    private Card card(int i) { return (Card) row.getChildAt(i); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(visibility);
        // A newly added rail may not have bounds yet when its first posted callback runs.
        post(this::sync);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w > 0 && h > 0) post(this::sync);
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnScrollChangedListener(visibility);
        running = false;
        removeCallbacksFromStrip();
        stopSlide();
        if (current >= 0) card(current).rest();
        super.onDetachedFromWindow();
    }

    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); sync(); }
    @Override protected void onWindowVisibilityChanged(int state) { super.onWindowVisibilityChanged(state); if (rail != null) sync(); }

    private void removeCallbacksFromStrip() { removeCallbacks(advance); removeCallbacks(snap); }
    private void stopSlide() {
        if (slide != null) { slide.cancel(); slide = null; }
        rail.animate().cancel();
        rail.setAlpha(1f);
    }

    private boolean motion() { return auto && Fx.moves() && (accessibility == null || !accessibility.isTouchExplorationEnabled()); }

    private void sync() {
        if (!isAttachedToWindow()) return;
        boolean active = getWindowVisibility() == VISIBLE && hasWindowFocus() && rail.getGlobalVisibleRect(visible);
        if (active && current < 0 && row.getChildCount()>0) select(0);
        boolean canMove = motion() && row.getChildCount() > 0;
        boolean play = active && canMove && !touching && visible.height() >= height / 2;
        if (play == running) return;
        running = play;
        removeCallbacks(advance);
        if (play) {
            if (row.getChildCount()>1) postDelayed(advance, HOLD);
            card(current).drift();
        } else {
            if (current >= 0) card(current).rest();
            if (!active || !canMove) {
                stopSlide();
                if (!touching && current >= 0) rail.scrollTo(current * step, 0);
            }
        }
    }

    private void select(int index) {
        if (index == current || index < 0 || index >= row.getChildCount()) return;
        if (current >= 0) card(current).leave();
        current = index;
        card(index).load();
        if (index + 1 < row.getChildCount()) card(index + 1).load();
        if (index > 0) card(index - 1).load();
        if (running) card(index).drift();
    }

    private void move(int index) {
        if (touching || !isAttachedToWindow() || !hasWindowFocus()) return;
        removeCallbacks(snap);
        stopSlide();
        int target = index * step;
        if (index == row.getChildCount()) {
            if (motion()) rail.animate().alpha(.1f).setDuration(160).withEndAction(() -> {
                rail.scrollTo(0, 0);
                rail.animate().alpha(1f).setDuration(240).start();
            }).start();
            else rail.scrollTo(0, 0);
        } else if (!motion()) rail.scrollTo(target, 0);
        else if (target != rail.getScrollX()) {
            slide = ValueAnimator.ofInt(rail.getScrollX(), target);
            slide.setDuration(Math.abs(rail.getScrollX() - target) < step / 2 ? 210 : 680);
            slide.addUpdateListener(v -> rail.scrollTo((int) v.getAnimatedValue(), 0));
            slide.start();
        }
    }

    private final class Card extends FrameLayout {
        final ImageView background, logo;
        final TextView title, meta;
        final JSONObject item;
        final boolean upcoming;
        boolean requested;
        Card(JSONObject it) {
            super(home);
            item = it;
            setBackground(Ui.round(Ui.HOLE, dp(14)));
            setClipToOutline(true);
            background = new ImageView(home);
            background.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (motion()) frame(0f);
            addView(background, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(home);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xF0050506,0x43050506,0x08050506}));
            addView(shade, new FrameLayout.LayoutParams(-1, -1));
            View side = new View(home);
            side.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x65050506,0x00050506}));
            addView(side, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout text = new LinearLayout(home);
            text.setOrientation(VERTICAL);
            text.setPadding(dp(15),0,dp(38),dp(13));
            title = Ui.over(Ui.bold(home, it.optString("title"), 21));
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.addView(title);
            logo = new ImageView(home);
            logo.setScaleType(ImageView.ScaleType.FIT_START);
            logo.setAdjustViewBounds(true);
            logo.setMaxWidth(width * 54 / 100);
            logo.setMaxHeight(height * 40 / 100);
            logo.setContentDescription(it.optString("title"));
            logo.setVisibility(GONE);
            text.addView(logo, new LinearLayout.LayoutParams(-2, -2));
            upcoming = it.optString("date").compareTo(LocalDate.now().toString()) > 0;
            meta = Ui.text(home, upcoming ? "Próximamente" + "  ·  " + LibraryActivity.dayLabel(it.optString("date")) : it.optString("year"), 13, Ui.WHITE);
            meta.setPadding(0,dp(6),0,0);
            meta.setMaxLines(2);
            text.addView(meta);
            addView(text, new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
            setTag(it);
            Ui.decorate(home, this, it);
            setOnClickListener(v -> Ui.open(home, it));
        }

        void load() {
            if (requested) return;
            requested = true;
            String path = item.optString("backdrop").isEmpty() ? item.optString("poster") : item.optString("backdrop");
            images.submit(() -> {
                Bitmap b = Img.get(home, path, "w780", width);
                if (b != null) home.h.post(() -> {
                    if (!isAttachedToWindow()) return;
                    background.setImageBitmap(b);
                    if (running && card(current) == this) drift();
                });
            });
            images.submit(() -> {
                JSONObject d = Tmdb.premiere(home, item.optInt("id"));
                Bitmap b = Img.get(home, d.optString("logo"), "w500", width * 54 / 100);
                home.h.post(() -> {
                    if (!isAttachedToWindow()) return;
                    if (d.optInt("minutes") > 0 && !upcoming) {
                        String year = item.optString("year");
                        meta.setText((year.isEmpty() ? "" : year + "  ·  ") + d.optInt("minutes") + " min");
                    }
                    if (b != null) {
                        title.setVisibility(GONE);
                        logo.setImageBitmap(b);
                        logo.setVisibility(VISIBLE);
                        if (running && card(current) == this) {
                            logo.setAlpha(0f);
                            logo.setTranslationY(dp(6));
                            logo.animate().alpha(1).translationY(0).setDuration(320).start();
                        }
                    }
                });
            });
        }

        private ValueAnimator camera;
        private float progress;

        private void frame(float t) {
            progress=t;
            float scale=scaleAt(t);
            background.setScaleX(scale);
            background.setScaleY(scale);
            background.setTranslationX(width * panAt(t));
            background.setTranslationY(height * verticalAt(t));
        }

        void drift() {
            if (background.getDrawable()==null || !motion()) return;
            rest();
            if (progress>=1f) return;
            camera=ValueAnimator.ofFloat(progress,1f);
            camera.setDuration(Math.round(HOLD * (1f-progress)));
            camera.setInterpolator(new android.view.animation.LinearInterpolator());
            camera.addUpdateListener(v -> frame((float)v.getAnimatedValue()));
            camera.start();
        }

        // Freeze on touch, lost focus or when the header is off screen.
        void rest() {
            if (camera!=null) { camera.cancel(); camera=null; }
            if (!motion()) {
                background.setScaleX(1f);
                background.setScaleY(1f);
                background.setTranslationX(0f);
                background.setTranslationY(0f);
                progress=0f;
            }
        }

        void leave() {
            rest();
            if (!motion() || progress==0f) return;
            // Finish the outgoing slide before resetting it for a future pass.
            camera=ValueAnimator.ofFloat(progress,0f);
            camera.setDuration(360);
            camera.addUpdateListener(v -> frame((float)v.getAnimatedValue()));
            camera.start();
        }
    }
}
