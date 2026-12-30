package com.lumacontrol.cine;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The rating box: ten stars you tap or drag, half a star at a time (what TMDB accepts). */
final class RateSheet {
    /** Green of the stars, and of the empty ones. */
    static int star() { return Ui.light ? 0xFF16A34A : 0xFF22C55E; }
    static int off() { return Ui.light ? 0xFF86CFA0 : 0xFF1F7A45; }

    interface Save { void to(double score); }

    /** Where you touch → stars, in halves, never less than half. */
    static double at(float x, float width) { return Math.max(0.5, Math.min(10, Math.ceil(x / width * 20) / 2)); }

    static String num(double v) { return Ui.num(v); }

    /** «unseen»: for one already marked as seen without a score, to take that back; null if it isn't. */
    static void show(Activity a, String title, double now, Save save, Runnable remove, Runnable unseen) {
        Dialog d = new Dialog(a, Ui.plain());
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.PANEL, Ui.dp(a, 24)));
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 22), Ui.dp(a, 20), Ui.dp(a, 10));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
        TextView n = Ui.bold(a, "", 22);
        n.setTextColor(Ui.LIVE);
        head.addView(Ui.bold(a, "Calificar", 22), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(n);
        box.addView(head);
        TextView t = Ui.text(a, title, 13, Ui.DIM);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(Ui.dp(a, 4), Ui.dp(a, 2), Ui.dp(a, 4), 0);
        box.addView(t);
        if (unseen == null && now <= 0) box.addView(Ui.text(a, "Se marcará como vista y saldrá de Watchlist. Se conservan tus colecciones.", 13, Ui.SOFT));
        double[] v = {now};
        TextView ok = button(a, "Calificar", Ui.LIVE);
        Runnable draw = () -> { n.setText(v[0] > 0 ? num(v[0]) : ""); ok.setEnabled(v[0] > 0); ok.setAlpha(v[0] > 0 ? 1f : 0.4f); };
        draw.run();
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Ui.dp(a, 52));
        sl.setMargins(0, Ui.dp(a, 12), 0, Ui.dp(a, 10));
        box.addView(new Stars(a, v, draw), sl);
        // left: what isn't giving a score; right: cancel and rate
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView other = now > 0 ? button(a, "Quitar nota", Ui.BAD) : unseen != null ? button(a, "No la he visto", Ui.BAD) : button(a, "Solo vista", Ui.SOFT);
        other.setContentDescription(now > 0 ? "Eliminar valoración" : unseen != null ? "Quitar de Visto" : "Ya la vi, sin calificar");
        other.setOnClickListener(x -> { d.dismiss(); if (now > 0) remove.run(); else if (unseen != null) unseen.run(); else save.to(0); });
        TextView no = button(a, "Cancelar", Ui.SOFT);
        no.setOnClickListener(x -> d.dismiss());
        ok.setOnClickListener(x -> { d.dismiss(); save.to(v[0]); });
        row.addView(other);
        row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
        row.addView(no);
        row.addView(ok);
        box.addView(row);
        d.setContentView(box);
        Window win = d.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        d.show();
        win.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 40), Ui.dp(a, 420)), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static TextView button(Context c, String label, int color) {
        TextView t = Ui.bold(c, label, 14);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
        t.setMinHeight(Ui.dp(c, 48));
        return t;
    }

    static final class Stars extends View {
        final double[] v;
        final Runnable changed;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path star = new Path();

        Stars(Context c, double[] v, Runnable changed) {
            super(c);
            this.v = v;
            this.changed = changed;
            p.setStrokeJoin(Paint.Join.ROUND);
            setContentDescription("Estrellas, de media en media");
        }

        @Override protected void onDraw(Canvas c) {
            float cell = getWidth() / 10f, r = cell * 0.40f, cy = getHeight() / 2f;
            for (int i = 0; i < 10; i++) {
                float cx = cell * (i + 0.5f);
                star.rewind();
                for (int k = 0; k < 10; k++) {
                    double an = -Math.PI / 2 + k * Math.PI / 5, q = k % 2 == 0 ? r : r * 0.46;
                    float x = (float) (cx + q * Math.cos(an)), y = (float) (cy + q * Math.sin(an));
                    if (k == 0) star.moveTo(x, y); else star.lineTo(x, y);
                }
                star.close();
                p.setStrokeWidth(cell * 0.07f);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(off());
                c.drawPath(star, p);
                double fill = Math.max(0, Math.min(1, v[0] - i));
                if (fill <= 0) continue;
                c.save();
                c.clipRect(cx - cell / 2, 0, (float) (cx - cell / 2 + cell * fill), getHeight());
                p.setStyle(Paint.Style.FILL_AND_STROKE);
                p.setColor(star());
                c.drawPath(star, p);
                c.restore();
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            double n = at(e.getX(), getWidth());
            if (n != v[0]) { v[0] = n; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); invalidate(); changed.run(); }
            return true;
        }
    }
}
