package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/** Long-press a poster to start picking several; a bar offers what to do with them. */
final class Selection {
    final Activity a;
    final FrameLayout root;
    final Map<String, JSONObject> picked = new LinkedHashMap<>();
    final Map<String, View> views = new LinkedHashMap<>();
    /** The list being looked at (if any): its titles can be moved or taken out. */
    String list = "";
    Runnable after;
    LinearLayout bar;
    TextView count;

    Selection(Activity a, FrameLayout root) { this.a = a; this.root = root; }

    boolean active() { return !picked.isEmpty(); }

    void toggle(View v, JSONObject it) {
        String k = Store.key(it);
        if (picked.remove(k) != null) { mark(v, false); views.remove(k); }
        else { picked.put(k, it); views.put(k, v); mark(v, true); v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); }
        show();
    }

    /** Chosen: the poster turns green with a thick border and a big check; a row also gets a green background. */
    static void mark(View v, boolean on) {
        if (!(v instanceof LinearLayout)) return;
        LinearLayout l = (LinearLayout) v;
        l.getChildAt(0).setForeground(on ? new Tick(l.getContext()) : null);
        if (l.getOrientation() == LinearLayout.HORIZONTAL) l.setBackground(on ? Ui.round(Ui.TINT, Ui.dp(l.getContext(), 12)) : null);
        else if (l.getChildCount() > 1 && l.getChildAt(1) instanceof TextView) ((TextView) l.getChildAt(1)).setTextColor(on ? Ui.LIVE : Ui.FG);
    }

    static final class Tick extends android.graphics.drawable.Drawable {
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final float dp;

        Tick(android.content.Context c) { dp = Ui.dp(c, 100) / 100f; }

        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            float r = 8 * dp, w = 3 * dp, k = Math.min(b.width() * 0.22f, 22 * dp), x = b.exactCenterX(), y = b.exactCenterY();
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(0x8C15803D);
            c.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, p);
            p.setColor(Ui.LIVE);
            c.drawCircle(x, y, k, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(w);
            c.drawRoundRect(b.left + w / 2, b.top + w / 2, b.right - w / 2, b.bottom - w / 2, r - w / 2, r - w / 2, p);
            p.setColor(0xFFFFFFFF);
            p.setStrokeWidth(k * 0.2f);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            android.graphics.Path t = new android.graphics.Path();
            t.moveTo(x - k * 0.42f, y + k * 0.02f);
            t.lineTo(x - k * 0.1f, y + k * 0.34f);
            t.lineTo(x + k * 0.44f, y - k * 0.3f);
            c.drawPath(t, p);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    void clear() {
        for (View v : views.values()) mark(v, false);
        picked.clear();
        views.clear();
        show();
    }

    void show() {
        if (picked.isEmpty()) { if (bar != null) { root.removeView(bar); bar = null; } return; }
        if (bar == null) {
            bar = new LinearLayout(a);
            bar.setOrientation(LinearLayout.VERTICAL);
            bar.setBackground(Ui.round(Ui.PANEL, Ui.dp(a, 20)));
            bar.setElevation(Ui.dp(a, 12));
            bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
            LinearLayout top = new LinearLayout(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            count = Ui.bold(a, "", 15);
            top.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
            TextView x = Ui.text(a, "Cancelar", 14, Ui.DIM);
            x.setOnClickListener(v -> clear());
            top.addView(x);
            bar.addView(top);
            LinearLayout acts = new LinearLayout(a);
            acts.setPadding(0, Ui.dp(a, 12), 0, 0);
            bar.addView(acts);
            if (!list.isEmpty()) {
                act(acts, R.drawable.ic_move, "Mover a otra lista", () -> Lists.pick(a, "Mover a…", new java.util.HashSet<>(java.util.Arrays.asList(list)), to -> { List<JSONObject> l = new ArrayList<>(picked.values()); clear(); Lists.run(a, l, list, to, true, after); }));
                act(acts, R.drawable.ic_check, "Marcar como visto", () -> run(() -> markSelected(), "Agregadas a Visto"));
                act(acts, R.drawable.ic_trash, "Quitar de la lista", () -> run(() -> each(it -> Tmdb.removeFromList(a, list, it)), "Quitadas de la lista"));
            } else {
                act(acts, R.drawable.ic_eye, "Añadir a la Watchlist", () -> run(() -> each(it -> { Tmdb.watchlist(a, it, true); Ui.WATCH.add(Store.key(it)); }), "Agregadas a tu Watchlist"));
                act(acts, R.drawable.ic_list, "Añadir a una lista", () -> Lists.pick(a, "Añadir a…", new java.util.HashSet<>(), to -> { List<JSONObject> l = new ArrayList<>(picked.values()); clear(); Lists.run(a, l, "", to, false, () -> { }); }));
                act(acts, R.drawable.ic_check, "Marcar como visto", () -> run(() -> markSelected(), "Agregadas a Visto"));
                act(acts, R.drawable.ic_trash, "Quitar de la Watchlist", () -> run(() -> each(it -> { Tmdb.watchlist(a, it, false); Ui.WATCH.remove(Store.key(it)); }), "Quitadas de tu Watchlist"));
            }
            act(acts, R.drawable.ic_bell, "Avisarme", () -> { List<JSONObject> l = new ArrayList<>(picked.values()); clear(); Remind.ask(a, l); });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.setMargins(Ui.dp(a, 12), 0, Ui.dp(a, 12), Ui.dp(a, 96));
            bar.setElevation(Ui.dp(a, 12)); // over the floating «+»
            root.addView(bar, lp);
        }
        count.setText(picked.size() + (picked.size() == 1 ? " seleccionada" : " seleccionadas"));
    }

    interface Each { void run(JSONObject it) throws Exception; }

    void each(Each e) throws Exception { for (JSONObject it : new ArrayList<>(picked.values())) e.run(it); }

    void markSelected() throws Exception {
        int partial = 0;
        for (JSONObject it : new ArrayList<>(picked.values())) if (!Tmdb.markSeen(a, it, 0).isEmpty()) partial++;
        if (partial > 0) throw new Exception("Sincronización incompleta en" + " " + partial);
    }

    interface Job { void run() throws Exception; }

    /** Icon-only button; its name is read aloud and shows if you keep it pressed. */
    void act(LinearLayout acts, int icon, String label, Runnable go) {
        android.widget.ImageView b = Ui.glassBtn(a, icon, label, v -> go.run());
        b.setTooltipText(label);
        int p = Ui.dp(a, 12);
        b.setPadding(p, p, p, p);
        LinearLayout slot = new LinearLayout(a);
        slot.setGravity(Gravity.CENTER);
        slot.addView(b, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
        acts.addView(slot, new LinearLayout.LayoutParams(0, -2, 1));
    }

    void run(Job job, String done) {
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String msg;
            try { job.run(); msg = done; } catch (Exception e) { msg = "No se pudo: " + e.getMessage(); }
            String m = msg;
            h.post(() -> { JSONObject one = picked.size() == 1 ? picked.values().iterator().next() : null; clear(); Ui.redecorate(root); if (after != null) after.run(); Notice.show(a, one, one == null ? m : m.replaceFirst("das ", "da "));  });
        }, "selection").start();
    }
}
