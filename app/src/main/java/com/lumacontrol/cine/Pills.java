package com.lumacontrol.cine;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Arrays;
import java.util.function.IntConsumer;

/** Round buttons with an icon: the chosen one opens to show its name and the rest stay closed. */
final class Pills extends HorizontalScrollView {
    final LinearLayout row;
    String[] names = {};
    int on = -1;

    Pills(Activity a) {
        super(a);
        setHorizontalScrollBarEnabled(false);
        row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, new LayoutParams(-2, -2));
    }

    /** What fits each name best. */
    static int icon(String n) {
        switch (n) {
            case "Todo": return R.drawable.ic_grid;
            case "Películas": return R.drawable.ic_film;
            case "Series": return R.drawable.ic_tv;
            case "Documentales": case "En el mundo": return R.drawable.ic_compass;
            case "Animación": return R.drawable.ic_sparkle;
            case "Personas": return R.drawable.ic_person;
            case "Listas": return R.drawable.ic_list;
            case "Próximamente": return R.drawable.ic_calendar;
            case "En Colombia": case "En cines": return R.drawable.ic_pin;
            case "Historia": return R.drawable.ic_phone;
            case "Publicación": return R.drawable.ic_image;
            default: return R.drawable.ic_grid;
        }
    }

    /** Same buttons as before: only the opening and closing is drawn. */
    void set(String[] n, int now, IntConsumer go) {
        if (Arrays.equals(n, names) && row.getChildCount() == n.length) { pick(now, true); return; }
        names = n;
        row.removeAllViews();
        for (int i = 0; i < n.length; i++) {
            int k = i;
            LinearLayout b = new LinearLayout(getContext());
            b.setGravity(Gravity.CENTER);
            ImageView ic = new ImageView(getContext());
            ic.setImageResource(icon(n[i]));
            b.addView(ic, new LinearLayout.LayoutParams(Ui.dp(getContext(), 19), Ui.dp(getContext(), 19)));
            TextView t = Ui.over(Ui.bold(getContext(), n[i], 14));
            t.setMaxLines(1);
            t.setPadding(Ui.dp(getContext(), 8), 0, 0, 0);
            b.addView(t);
            b.setContentDescription(n[i]);
            b.setOnClickListener(v -> { if (on == k) return; pick(k, true); go.accept(k); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(getContext(), 42));
            lp.rightMargin = Ui.dp(getContext(), 6);
            row.addView(b, lp);
        }
        pick(now, false);
    }

    void pick(int now, boolean move) {
        if (now == on && row.getChildCount() > 0 && move) return;
        on = now;
        if (move) {
            android.transition.AutoTransition t = new android.transition.AutoTransition();
            t.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
            t.setDuration(180);
            android.transition.TransitionManager.beginDelayedTransition(row, t);
        }
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout b = (LinearLayout) row.getChildAt(i);
            boolean me = i == now;
            b.getChildAt(1).setVisibility(me ? View.VISIBLE : View.GONE);
            ((ImageView) b.getChildAt(0)).setColorFilter(me ? 0xFFFFFFFF : Ui.SOFT);
            b.setBackground(me ? Ui.round(Ui.PICKED, Ui.dp(getContext(), 21)) : Ui.outline(getContext(), 21));
            int side = Ui.dp(getContext(), me ? 16 : 12);
            b.setPadding(side, 0, side, 0);
            b.setSelected(me);
        }
        if (now >= 0 && now < row.getChildCount()) post(() -> { View b = row.getChildAt(now); if (b != null && (b.getRight() > getScrollX() + getWidth() || b.getLeft() < getScrollX())) smoothScrollTo(b.getLeft() - Ui.dp(getContext(), 60), 0); });
    }
}
