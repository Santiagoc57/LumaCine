package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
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
        if (picked.remove(k) != null) { v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f); views.remove(k); }
        else { picked.put(k, it); views.put(k, v); v.setAlpha(0.55f); v.setScaleX(0.93f); v.setScaleY(0.93f); }
        show();
    }

    void clear() {
        for (View v : views.values()) { v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f); }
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
                act(acts, R.drawable.ic_check, "Marcar como visto", () -> run(() -> each(it -> Tmdb.markSeen(a, it, 0)), "Marcadas como vistas"));
                act(acts, R.drawable.ic_trash, "Quitar de la lista", () -> run(() -> each(it -> Tmdb.removeFromList(a, list, it)), "Quitadas de la lista"));
            } else {
                act(acts, R.drawable.ic_eye, "Añadir a la watchlist", () -> run(() -> each(it -> { Tmdb.watchlist(a, it, true); Ui.WATCH.add(Store.key(it)); }), "Añadidas a tu watchlist"));
                act(acts, R.drawable.ic_heart, "Añadir a favoritos", () -> run(() -> each(it -> Tmdb.favorite(a, it, true)), "Añadidas a favoritos"));
                act(acts, R.drawable.ic_list, "Añadir a una lista", () -> Lists.pick(a, "Añadir a…", new java.util.HashSet<>(), to -> { List<JSONObject> l = new ArrayList<>(picked.values()); clear(); Lists.run(a, l, "", to, false, () -> { }); }));
                act(acts, R.drawable.ic_check, "Marcar como visto", () -> run(() -> each(it -> Tmdb.markSeen(a, it, 0)), "Marcadas como vistas"));
                act(acts, R.drawable.ic_trash, "Quitar de la watchlist", () -> run(() -> each(it -> { Tmdb.watchlist(a, it, false); Ui.WATCH.remove(Store.key(it)); }), "Quitadas de la watchlist"));
            }
            act(acts, R.drawable.ic_bell, "Avisarme", () -> { List<JSONObject> l = new ArrayList<>(picked.values()); clear(); Remind.ask(a, l); });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.setMargins(Ui.dp(a, 12), 0, Ui.dp(a, 12), Ui.dp(a, 96));
            root.addView(bar, lp);
        }
        count.setText(picked.size() + (picked.size() == 1 ? " seleccionada" : " seleccionadas"));
    }

    interface Each { void run(JSONObject it) throws Exception; }

    void each(Each e) throws Exception { for (JSONObject it : new ArrayList<>(picked.values())) e.run(it); }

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
        Executors.newSingleThreadExecutor().submit(() -> {
            String msg;
            try { job.run(); msg = done; } catch (Exception e) { msg = "No se pudo: " + e.getMessage(); }
            String m = msg;
            h.post(() -> { if (m != null) Toast.makeText(a, m, Toast.LENGTH_SHORT).show(); if (m != null) { clear(); Ui.redecorate(root); if (after != null) after.run(); } });
        });
    }
}
