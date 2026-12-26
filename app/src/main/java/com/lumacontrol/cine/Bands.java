package com.lumacontrol.cine;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/** One section yes and one no over a grey that goes from edge to edge. It's painted behind the whole page, looking at where the headings are, so it stays right when a section comes, goes or moves. */
final class Bands extends Drawable {
    /** The heading of a section (see Ui.section): where a band begins. */
    static final class Head extends LinearLayout {
        /** Its cards already keep it apart: no grey, and it doesn't count for the turns. */
        boolean plain;
        Head(Context c) { super(c); setOrientation(VERTICAL); }
    }

    private final ViewGroup page;
    private final int first;
    private final Paint paint = new Paint();
    private int n, from;

    private Bands(ViewGroup page, int first) { this.page = page; this.first = first; }

    /** first: 0, the first section already grey; 1, the second. */
    static void on(ViewGroup page, int first) {
        Bands b = new Bands(page, first);
        page.setBackground(b);
        page.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> b.invalidateSelf());
    }

    static boolean grey(int section, int first) { return section >= first && (section - first) % 2 == 0; }

    @Override public void draw(Canvas c) {
        paint.setColor(Ui.BAND);
        n = 0;
        from = -1;
        look(page, 0, c);
        if (from >= 0) c.drawRect(0, from, page.getWidth(), page.getHeight(), paint);
    }

    private void look(ViewGroup g, int y, Canvas c) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            int at = y + v.getTop();
            if (v instanceof Head) {
                View line = ((Head) v).getChildAt(0);
                if (line.getVisibility() != View.GONE) at += line.getTop();
                if (from >= 0) c.drawRect(0, from, page.getWidth(), at, paint);
                from = !((Head) v).plain && grey(n++, first) ? at : -1;
            } else if (v instanceof LinearLayout && ((LinearLayout) v).getOrientation() == LinearLayout.VERTICAL) look((ViewGroup) v, at, c);
        }
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
