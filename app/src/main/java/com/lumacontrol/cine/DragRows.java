package com.lumacontrol.cine;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.List;

/** Rows you reorder by dragging: at once from the ≡, or keeping the row pressed. Every row is as tall as the rest. */
@SuppressLint({"ViewConstructor", "ClickableViewAccessibility"})
final class DragRows extends LinearLayout {
    final int rowH;
    final Runnable moved;
    private View held;
    private int from;
    private float startY, lastY, scrolled;

    /** «moved» runs when a row is let go in another place. */
    DragRows(Context c, Runnable moved) {
        super(c);
        setOrientation(VERTICAL);
        setClipChildren(false);
        rowH = Ui.dp(c, 54);
        this.moved = moved;
    }

    void add(String id, String name, View content) {
        FrameLayout row = new FrameLayout(getContext());
        row.setTag(id);
        LinearLayout in = new LinearLayout(getContext());
        in.setGravity(Gravity.CENTER_VERTICAL);
        in.addView(content, new LayoutParams(0, -1, 1));
        ImageView grip = new ImageView(getContext());
        grip.setImageResource(R.drawable.ic_menu);
        grip.setColorFilter(Ui.SOFT);
        grip.setContentDescription("Arrastrar para mover " + name);
        int p = Ui.dp(getContext(), 11);
        grip.setPadding(p, p, p, p);
        in.addView(grip, new LayoutParams(Ui.dp(getContext(), 46), Ui.dp(getContext(), 46)));
        row.addView(in, new FrameLayout.LayoutParams(-1, -1));
        View line = new View(getContext());
        line.setBackgroundColor(0xFF27272A);
        row.addView(line, new FrameLayout.LayoutParams(-1, 1, Gravity.BOTTOM));
        addView(row, new LayoutParams(-1, rowH));
        grip.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { lastY = e.getRawY(); hold(row); return true; }
            return follow(e);
        });
        content.setOnLongClickListener(v -> { hold(row); return true; });
        content.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) lastY = e.getRawY();
            return held == row && follow(e);
        });
    }

    List<String> ids() { List<String> l = new ArrayList<>(); for (int i = 0; i < getChildCount(); i++) l.add(String.valueOf(getChildAt(i).getTag())); return l; }

    /** Where a row belongs, from how far it was dragged. */
    static int slot(int from, float dy, int rowH, int n) { return Math.max(0, Math.min(n - 1, Math.round(from + dy / rowH))); }

    private void hold(View row) {
        if (held != null) return;
        held = row;
        from = indexOfChild(row);
        startY = lastY;
        scrolled = 0;
        row.setBackground(Ui.round(0xFF14532D, Ui.dp(getContext(), 10)));
        row.setTranslationZ(Ui.dp(getContext(), 8));
        row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        getParent().requestDisallowInterceptTouchEvent(true);
        postOnAnimation(edge);
    }

    private boolean follow(MotionEvent e) {
        if (held == null) return false;
        int a = e.getActionMasked();
        lastY = e.getRawY();
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) drop(); else place();
        return true;
    }

    private void place() {
        float dy = lastY - startY + scrolled;
        int now = indexOfChild(held), to = slot(from, dy, rowH, getChildCount());
        // the neighbours jump over, never the one under the finger (moving it would end the touch)
        while (now < to) { View o = getChildAt(now + 1); removeViewAt(now + 1); addView(o, now); now++; slide(o, rowH); }
        while (now > to) { View o = getChildAt(now - 1); removeViewAt(now - 1); addView(o, now); now--; slide(o, -rowH); }
        held.setTranslationY(Math.max(-now * rowH, Math.min((getChildCount() - 1 - now) * rowH, from * rowH + dy - now * rowH)));
    }

    private static void slide(View o, int by) { o.setTranslationY(by); o.animate().translationY(0).setDuration(140).start(); }

    private void drop() {
        View row = held;
        held = null;
        removeCallbacks(edge);
        row.animate().translationY(0).setDuration(140).start();
        row.setTranslationZ(0);
        row.setBackground(null);
        if (indexOfChild(row) != from) moved.run();
    }

    /** Near the top or bottom, the page moves on its own. */
    private final Runnable edge = new Runnable() {
        @Override public void run() {
            if (held == null) return;
            ViewParent p = getParent();
            while (p != null && !(p instanceof ScrollView)) p = p.getParent();
            if (p != null) {
                ScrollView sv = (ScrollView) p;
                int[] at = new int[2];
                sv.getLocationOnScreen(at);
                int zone = Ui.dp(getContext(), 56), step = lastY < at[1] + zone ? -Ui.dp(getContext(), 7) : lastY > at[1] + sv.getHeight() - zone ? Ui.dp(getContext(), 7) : 0;
                if (step != 0) { int was = sv.getScrollY(); sv.scrollBy(0, step); scrolled += sv.getScrollY() - was; place(); }
            }
            postOnAnimation(this);
        }
    };
}
