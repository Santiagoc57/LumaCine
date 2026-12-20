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

/** The rating panel: big number, a word for it, and ten stars you tap or drag, half a star at a time (what TMDB accepts). */
final class RateSheet {
    static final int STAR = 0xFFFB923C, OFF = 0xFF4A2F1C;
    static final String[] WORDS = {"Sin calificar", "Pésima", "Muy mala", "Mala", "Floja", "Regular", "Pasable", "Buena", "Muy buena", "¡Magnífica!", "¡Obra maestra!"};

    interface Save { void to(double score); }

    /** 8.5 counts as a 9 for the word; 0 is «sin calificar». */
    static String word(double v) { return WORDS[(int) Math.max(0, Math.min(10, Math.round(v)))]; }

    /** Where you touch → stars, in halves, never less than half. */
    static double at(float x, float width) { return Math.max(0.5, Math.min(10, Math.ceil(x / width * 20) / 2)); }

    static String num(double v) { return v == Math.floor(v) ? String.valueOf((int) v) : String.valueOf(v); }

    static void show(Activity a, String title, double now, Save save, Runnable remove) {
        Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.CARD, 0);
        float r = Ui.dp(a, 28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        box.setPadding(Ui.dp(a, 24), Ui.dp(a, 10), Ui.dp(a, 24), Ui.dp(a, 28));
        View grip = new View(a);
        grip.setBackground(Ui.round(0xFF3F3F46, Ui.dp(a, 2)));
        box.addView(grip, new LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 4)));
        TextView t = Ui.bold(a, title, 18), n = Ui.text(a, "", 64, STAR), w = Ui.text(a, "", 16, Ui.DIM);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 18));
        n.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        for (TextView x : new TextView[]{t, n, w}) x.setGravity(Gravity.CENTER);
        box.addView(t);
        box.addView(n);
        box.addView(w);
        double[] v = {now};
        TextView ok = Ui.text(a, "Guardar", 16, 0xFF1C1207);
        ok.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        Runnable draw = () -> { n.setText(v[0] > 0 ? num(v[0]) : "–"); w.setText(word(v[0])); ok.setText(v[0] > 0 ? "Guardar" : "Ya la vi, sin calificar"); };
        draw.run();
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Ui.dp(a, 56));
        sl.setMargins(0, Ui.dp(a, 24), 0, Ui.dp(a, 18));
        box.addView(new Stars(a, v, draw), sl);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(Ui.round(STAR, Ui.dp(a, 24)));
        ok.setOnClickListener(x -> { d.dismiss(); save.to(v[0]); });
        box.addView(ok, new LinearLayout.LayoutParams(-1, Ui.dp(a, 48)));
        if (now > 0) {
            TextView del = Ui.text(a, "Eliminar valoración", 15, 0xFFFDBAB0);
            del.setGravity(Gravity.CENTER);
            del.setPadding(Ui.dp(a, 20), Ui.dp(a, 18), Ui.dp(a, 20), Ui.dp(a, 4));
            del.setOnClickListener(x -> { d.dismiss(); remove.run(); });
            box.addView(del);
        }
        d.setContentView(box);
        Window win = d.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        win.setGravity(Gravity.BOTTOM);
        win.setWindowAnimations(android.R.style.Animation_InputMethod);
        d.show();
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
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
                p.setColor(OFF);
                c.drawPath(star, p);
                double fill = Math.max(0, Math.min(1, v[0] - i));
                if (fill <= 0) continue;
                c.save();
                c.clipRect(cx - cell / 2, 0, (float) (cx - cell / 2 + cell * fill), getHeight());
                p.setStyle(Paint.Style.FILL_AND_STROKE);
                p.setColor(STAR);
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
