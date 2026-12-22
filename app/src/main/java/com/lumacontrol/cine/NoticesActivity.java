package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Notices by kind — premieres, new episodes, your reminders — each with its switch and what's coming. */
public class NoticesActivity extends Activity {
    LinearLayout body;
    final java.util.concurrent.ExecutorService imgs = java.util.concurrent.Executors.newFixedThreadPool(3);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
        Ui.jump(this);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = Ui.glassBtn(this, R.drawable.ic_back, "Volver", v -> finish());
        ((LinearLayout.LayoutParams) back.getLayoutParams()).leftMargin = 0;
        bar.addView(back);
        TextView t = Ui.bold(this, "Avisos y recordatorios", 20);
        t.setPadding(Ui.dp(this, 14), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(Ui.glassBtn(this, R.drawable.ic_refresh, "Buscar estrenos y capítulos ahora", v -> {
            Remind.toast(this, "Revisando…");
            new Thread(() -> { try { NotifyJob.check(getApplicationContext()); } catch (Exception ignored) { } runOnUiThread(() -> { if (!isDestroyed()) { draw(); Remind.toast(this, "Todo al día"); } }); }).start();
        }));
        box.addView(bar);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        box.addView(body);
    }

    @Override protected void onResume() { super.onResume(); draw(); }

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    void draw() {
        body.removeAllViews();
        LinearLayout when = new LinearLayout(this);
        when.setOrientation(LinearLayout.VERTICAL);
        when.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        when.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.topMargin = Ui.dp(this, 16);
        body.addView(when, wl);
        Ui.option(this, when, "Hora de los avisos", "Te llegan a las " + Remind.hour(Remind.time(this)), () -> Remind.pickTime(this, Remind.time(this), n -> { Remind.retime(this, n); draw(); }));
        section("Estrenos", Remind.PREM, "Películas de tus listas que llegan a cines o plataformas", false);
        section("Nuevos episodios", Remind.EPS, "Series de tus listas con capítulo ese día", true);
        section("Actores y directores", People.CH, "Película o serie nueva de quienes sigues", null);
        if (Cartelera.here(this)) section("Miércoles de cine", Cartelera.CH, Cartelera.slug(this).isEmpty() ? "Elige tu Cine Colombia y te aviso si hay una muy buena" : "A las 9 y a las 12, la mejor de Cine Colombia " + Cartelera.name(this), null);
        section("Recordatorios", Remind.MINE, "Los que pides al mantener presionado un póster", null);
    }

    void section(String name, String ch, String what, Boolean tv) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 14);
        body.addView(card, lp);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.bold(this, name, 16));
        txt.addView(Ui.text(this, what, 12, Ui.DIM));
        top.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this);
        s.setContentDescription(name);
        s.setChecked(CineWidget.opt(this, "n_" + ch, true));
        s.setOnCheckedChangeListener((x, on) -> { Store.put(this, "n_" + ch, on ? "1" : "0"); if (ch.equals(Cartelera.CH)) Cartelera.arm(this); });
        top.addView(s);
        card.addView(top);
        List<JSONObject> coming = new ArrayList<>();
        for (JSONObject x : Remind.all(this)) if (ch.equals(x.optString("ch"))) coming.add(x);
        java.util.Set<String> shown = new java.util.HashSet<>();
        for (JSONObject x : coming) {
            JSONObject it = x.optJSONObject("item");
            shown.add(Store.key(it));
            LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochMilli(x.optLong("at")), ZoneId.systemDefault());
            row(card, it, LibraryActivity.dayLabel(at.toLocalDate().toString()) + " · " + Remind.hour(at.toLocalTime()), () -> { Remind.remove(this, x.optString("tag")); draw(); });
        }
        // what you follow and still has no date
        if (tv != null) for (String k : Store.s(this, "remind").split(",")) {
            if (k.isEmpty() || shown.contains(k) || k.startsWith("tv") != tv) continue;
            try {
                JSONObject it = new JSONObject(Store.s(this, "remind_" + k, "{}"));
                if (it.optInt("id") > 0) row(card, it, tv ? "Cada capítulo nuevo" : "El día del estreno", () -> { Remind.clear(this, it); draw(); });
            } catch (Exception ignored) { }
        }
        if (tv != null) {
            TextView add = Ui.bold(this, tv ? "+ Añadir una serie" : "+ Añadir una película", 14);
            add.setTextColor(Ui.LIVE);
            add.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
            add.setOnClickListener(v -> Finder.one(this, tv ? "Avisarme de una serie" : "Avisarme de un estreno", tv, tv ? "/tv/on_the_air" : "/discover/movie?sort_by=popularity.desc&primary_release_date.gte=" + java.time.LocalDate.now(), it -> {
                Remind.follow(this, java.util.Collections.singletonList(it), tv);
                draw();
                // its date takes a moment to arrive
                body.postDelayed(() -> { if (!isDestroyed()) draw(); }, 3000);
            }));
            card.addView(add);
        }
        if (ch.equals(People.CH)) {
            for (JSONObject p : People.all(this)) row(card, p, People.line(p), () -> { People.follow(this, p.optInt("id"), "", "", false); draw(); });
            TextView add = Ui.bold(this, "+ Buscar a alguien", 14);
            add.setTextColor(Ui.LIVE);
            add.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
            add.setOnClickListener(v -> startActivity(new android.content.Intent(this, ListActivity.class).putExtra("src", "search")));
            card.addView(add);
        }
        if (ch.equals(Cartelera.CH)) {
            TextView see = Ui.bold(this, Cartelera.slug(this).isEmpty() ? "Elegir mi cine ›" : "Ver la cartelera y los horarios ›", 14);
            see.setTextColor(Ui.LIVE);
            see.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
            see.setOnClickListener(v -> startActivity(new android.content.Intent(this, CarteleraActivity.class)));
            card.addView(see);
        }
        if (card.getChildCount() == 1) {
            TextView none = Ui.text(this, "Nada pendiente por ahora", 13, Ui.DIM);
            none.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));
            card.addView(none);
        }
    }

    void row(LinearLayout card, JSONObject it, String when, Runnable off) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(this, 12), 0, 0);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.PANEL, Ui.dp(this, 6)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 54)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        TextView t = Ui.bold(this, it.optString("title"), 14);
        t.setMaxLines(2);
        col.addView(t);
        col.addView(Ui.text(this, when, 12, Ui.SOFT));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView x = new ImageView(this);
        x.setImageResource(R.drawable.ic_close);
        x.setColorFilter(Ui.DIM);
        x.setContentDescription("Quitar el aviso de " + it.optString("title"));
        int p = Ui.dp(this, 12);
        x.setPadding(p, p, p, p);
        x.setOnClickListener(v -> off.run());
        r.addView(x, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        r.setOnClickListener(v -> { Ui.lastTap = iv; Ui.go(this, it); });
        card.addView(r);
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w185", Ui.dp(this, 36)); runOnUiThread(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
    }
}
