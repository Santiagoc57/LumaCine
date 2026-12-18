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
import org.json.JSONArray;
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
            bar.setBackground(Ui.round(0xFF1C1C1F, Ui.dp(a, 20)));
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
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout acts = new LinearLayout(a);
            acts.setPadding(0, Ui.dp(a, 10), 0, 0);
            hs.addView(acts);
            bar.addView(hs);
            act(acts, R.drawable.ic_eye, "Quiero verlas", () -> each(it -> { Tmdb.watchlist(a, it, true); Ui.WATCH.add(Store.key(it)); }), "Añadidas a tu watchlist");
            act(acts, R.drawable.ic_heart, "Favoritas", () -> each(it -> Tmdb.favorite(a, it, true)), "Añadidas a favoritos");
            act(acts, R.drawable.ic_list, "A una lista…", this::toList, null);
            act(acts, R.drawable.ic_check, "Ya las vi", () -> each(it -> Tmdb.markSeen(a, it, 0)), "Marcadas como vistas");
            act(acts, R.drawable.ic_close, "Quitar de watchlist", () -> each(it -> { Tmdb.watchlist(a, it, false); Ui.WATCH.remove(Store.key(it)); }), "Quitadas de la watchlist");
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.setMargins(Ui.dp(a, 12), 0, Ui.dp(a, 12), Ui.dp(a, 90));
            root.addView(bar, lp);
        }
        count.setText(picked.size() + (picked.size() == 1 ? " seleccionada" : " seleccionadas"));
    }

    interface Each { void run(JSONObject it) throws Exception; }

    void each(Each e) throws Exception { for (JSONObject it : new ArrayList<>(picked.values())) e.run(it); }

    interface Job { void run() throws Exception; }

    /** Pill with a flat white icon (same set as the + menu) and its label. */
    void act(LinearLayout acts, int icon, String label, Job job, String done) {
        TextView t = Ui.text(a, label, 13, Ui.FG);
        android.graphics.drawable.Drawable d = a.getDrawable(icon).mutate();
        d.setTint(Ui.FG);
        d.setBounds(0, 0, Ui.dp(a, 16), Ui.dp(a, 16));
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(Ui.dp(a, 8));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setBackground(Ui.outline(a, 16));
        t.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(a, 8);
        acts.addView(t, lp);
        t.setOnClickListener(v -> run(job, done));
    }

    void run(Job job, String done) {
        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().submit(() -> {
            String msg;
            try { job.run(); msg = done; } catch (Exception e) { msg = "No se pudo: " + e.getMessage(); }
            String m = msg;
            h.post(() -> { if (m != null) Toast.makeText(a, m, Toast.LENGTH_SHORT).show(); if (m != null) clear(); });
        });
    }

    void toList() {
        try {
            JSONArray l = new JSONArray(Store.s(a, "lists_json", "[]"));
            String[] names = new String[l.length()], ids = new String[l.length()];
            for (int i = 0; i < l.length(); i++) { names[i] = l.getJSONObject(i).optString("name"); ids[i] = l.getJSONObject(i).optString("id"); }
            new Handler(Looper.getMainLooper()).post(() -> new android.app.AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Añadir a…")
                    .setItems(names, (d, w) -> run(() -> each(it -> { if (!Pick.tv(it)) Tmdb.addToList(a, ids[w], it); }), "Añadidas a «" + names[w] + "» (solo películas)"))
                    .show());
        } catch (Exception ignored) { }
    }
}
