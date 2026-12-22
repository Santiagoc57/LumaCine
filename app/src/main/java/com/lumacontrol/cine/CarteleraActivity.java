package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.List;

/** What's on at your cinema, with scores; the hours open in the cinema's own page. */
public class CarteleraActivity extends Activity {
    final java.util.concurrent.ExecutorService imgs = java.util.concurrent.Executors.newFixedThreadPool(3);
    LinearLayout body;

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
        box.addView(Ui.backBar(this, "Cartelera"));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        box.addView(body);
        load();
    }

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    void load() {
        body.removeAllViews();
        if (Cartelera.slug(this).isEmpty()) {
            TextView t = Ui.text(this, "Elige tu Cine Colombia y aquí verás lo que hay, con sus notas.", 15, Ui.SOFT), b = Ui.bold(this, "Elegir mi cine", 14);
            t.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 16));
            body.addView(t);
            b.setTextColor(0xFF052E16);
            b.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 22)));
            b.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
            b.setOnClickListener(v -> Cartelera.choose(this, this::load));
            body.addView(b, new LinearLayout.LayoutParams(-2, -2));
            return;
        }
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
        TextView cine = Ui.bold(this, "Cine Colombia " + Cartelera.name(this) + "  ▾", 16);
        cine.setOnClickListener(v -> Cartelera.choose(this, this::load));
        top.addView(cine, new LinearLayout.LayoutParams(0, -2, 1));
        TextView hours = Ui.bold(this, "Ver horarios", 14);
        hours.setTextColor(0xFF052E16);
        hours.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 20)));
        hours.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
        hours.setOnClickListener(v -> startActivity(new Intent(this, WebActivity.class).putExtra("url", Cartelera.url(this))));
        top.addView(hours);
        body.addView(top);
        Switch s = new Switch(this);
        s.setText("Avísame los miércoles a las 9 y a las 12 si hay una muy buena");
        s.setTextColor(Ui.SOFT);
        s.setTextSize(14);
        s.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        s.setChecked(CineWidget.opt(this, "n_" + Cartelera.CH, true));
        s.setOnCheckedChangeListener((x, on) -> { Store.put(this, "n_" + Cartelera.CH, on ? "1" : "0"); Cartelera.arm(this); if (on) Remind.permission(this); });
        body.addView(s);
        TextView wait = Ui.text(this, "Cargando…", 14, Ui.DIM);
        wait.setPadding(0, Ui.dp(this, 12), 0, 0);
        body.addView(wait);
        String my = Cartelera.slug(this);
        imgs.submit(() -> {
            try {
                List<JSONObject> l = Cartelera.films(this);
                JSONObject best = Cartelera.best(this);
                runOnUiThread(() -> {
                    if (isDestroyed() || !my.equals(Cartelera.slug(this))) return;
                    body.removeView(wait);
                    for (JSONObject x : l) body.addView(row(x, best != null && Store.key(best).equals(Store.key(x))));
                });
            } catch (Exception e) { runOnUiThread(() -> wait.setText("No se pudo leer la cartelera: " + e.getMessage() + ". Prueba con «Ver horarios».")); }
        });
    }

    View row(JSONObject it, boolean best) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 8)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 80), Ui.dp(this, 120)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), 0, 0, 0);
        if (best) { TextView t = Ui.bold(this, "La que te recomiendo", 12); t.setTextColor(Ui.LIVE); col.addView(t); }
        col.addView(Ui.bold(this, it.optString("title"), 17));
        String day = it.optString("cineDay");
        boolean soon = day.compareTo(java.time.LocalDate.now().toString()) > 0;
        TextView m = Ui.text(this, it.optString("cineLen") + (soon ? " · Estreno: " + LibraryActivity.dayLabel(day) : "") + (Ui.seen(it) ? " · Ya la viste" : ""), 13, Ui.DIM);
        col.addView(m);
        if (it.optDouble("tmdbVote", 0) > 0) {
            TextView v = Ui.bold(this, Ui.num(it.optDouble("tmdbVote")) + " en TMDB", 13);
            v.setTextColor(Ui.LIVE);
            v.setPadding(0, Ui.dp(this, 4), 0, 0);
            col.addView(v);
        }
        TextView o = Ui.text(this, it.optString("overview"), 12, Ui.SOFT);
        o.setMaxLines(2);
        o.setEllipsize(android.text.TextUtils.TruncateAt.END);
        o.setPadding(0, Ui.dp(this, 4), 0, 0);
        col.addView(o);
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        if (it.optInt("id") > 0) r.setOnClickListener(v -> { Ui.lastTap = iv; Ui.go(this, it); });
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w342", Ui.dp(this, 80)); runOnUiThread(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        return r;
    }
}
