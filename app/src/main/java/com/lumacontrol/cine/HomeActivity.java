package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Home: tonight's pick on top, then rows — your pending list, what's in Colombian cinemas, new on streaming, what you rated, best docs and series. */
public class HomeActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Executors.newFixedThreadPool(3), imgs = Executors.newFixedThreadPool(4);
    LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!Tmdb.connected(this)) { startActivity(new Intent(this, MainActivity.class)); finish(); return; }
        build();
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    void build() {
        box.removeAllViews();
        hero();
        String region = Store.s(this, "country", "CO");
        String today = LocalDate.now().toString(), monthAgo = LocalDate.now().minusDays(45).toString();
        List<JSONObject> mine = new ArrayList<>(Store.list(this));
        Collections.shuffle(mine, new Random(LocalDate.now().toEpochDay()));
        row("Pendientes por ver", () -> mine.subList(0, Math.min(20, mine.size())));
        row("En cines en Colombia", () -> Tmdb.section(this, "cines_" + region, "/movie/now_playing?region=" + region, "movie"));
        row("Próximamente en cines", () -> Tmdb.section(this, "pronto_" + region, "/movie/upcoming?region=" + region, "movie"));
        row("Nuevo en plataformas", () -> Tmdb.section(this, "nuevo_" + region,
                "/discover/movie?watch_region=" + region + "&with_watch_monetization_types=flatrate&sort_by=popularity.desc&primary_release_date.gte="
                        + LocalDate.now().minusDays(120) + "&primary_release_date.lte=" + today + "&vote_count.gte=20", "movie"));
        row("Series nuevas en plataformas", () -> Tmdb.section(this, "nuevo_tv_" + region,
                "/discover/tv?watch_region=" + region + "&with_watch_monetization_types=flatrate&sort_by=popularity.desc&first_air_date.gte=" + monthAgo.substring(0, 4) + "-01-01&vote_count.gte=20", "tv"));
        row("Las que calificaste", () -> Tmdb.rated(this));
        row("Mejores documentales", () -> Tmdb.section(this, "docs", "/discover/movie?with_genres=99&sort_by=vote_average.desc&vote_count.gte=400", "movie"));
        row("Mejores series", () -> Tmdb.section(this, "series", "/tv/top_rated", "tv"));
        row("Tendencia esta semana", () -> Tmdb.section(this, "trend", "/trending/all/week", ""));
    }

    void hero() {
        JSONObject it = Pick.tonight(this);
        FrameLayout fr = new FrameLayout(this);
        int hgt = Ui.dp(this, 340);
        ImageView bd = new ImageView(this);
        bd.setScaleType(ImageView.ScaleType.CENTER_CROP);
        fr.addView(bd, new FrameLayout.LayoutParams(-1, hgt));
        ImageView fade = new ImageView(this);
        fade.setImageResource(R.drawable.fade);
        fade.setScaleType(ImageView.ScaleType.FIT_XY);
        fr.addView(fade, new FrameLayout.LayoutParams(-1, hgt));
        ImageView top = new ImageView(this);
        top.setImageResource(R.drawable.fade_top);
        top.setScaleType(ImageView.ScaleType.FIT_XY);
        fr.addView(top, new FrameLayout.LayoutParams(-1, Ui.dp(this, 110)));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 8), 0);
        TextView brand = Ui.mono(this, "Luma Cine");
        brand.setTextColor(Ui.FG);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(icon(R.drawable.ic_search, v -> startActivity(new Intent(this, MainActivity.class).putExtra("focusSearch", true))));
        bar.addView(icon(R.drawable.ic_settings, v -> startActivity(new Intent(this, SettingsActivity.class))));
        fr.addView(bar, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 14));
        TextView lbl = Ui.mono(this, "Para esta noche");
        lbl.setTextColor(Ui.LIVE);
        txt.addView(lbl);
        TextView ttl = Ui.bold(this, it == null ? "Sincroniza tu lista" : it.optString("title"), 30);
        txt.addView(ttl);
        if (it != null) txt.addView(Ui.text(this, Pick.meta(it), 13, Ui.SOFT));
        fr.addView(txt, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        box.addView(fr, new LinearLayout.LayoutParams(-1, hgt));
        fr.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).putExtra(it == null ? "none" : "key", it == null ? "" : Store.key(it))));
        if (it != null) {
            String path = it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop");
            imgs.submit(() -> { Bitmap bm = Img.get(this, path, "w780", getResources().getDisplayMetrics().widthPixels); h.post(() -> { if (bm != null) bd.setImageBitmap(bm); }); });
        }
    }

    ImageView icon(int res, View.OnClickListener l) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        int p = Ui.dp(this, 11);
        i.setPadding(p, p, p, p);
        i.setOnClickListener(l);
        i.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        return i;
    }

    interface Loader { List<JSONObject> load() throws Exception; }

    void row(String name, Loader l) {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setVisibility(View.GONE);
        box.addView(sec);
        work.submit(() -> {
            List<JSONObject> items;
            try { items = l.load(); } catch (Exception e) { return; }
            if (items == null || items.isEmpty()) return;
            h.post(() -> {
                TextView t = Ui.mono(this, name);
                t.setPadding(Ui.dp(this, 16), Ui.dp(this, 24), 0, Ui.dp(this, 10));
                sec.addView(t);
                sec.addView(Ui.posterRow(this, imgs, h, items, 112, it -> Ui.open(this, it)));
                sec.setVisibility(View.VISIBLE);
            });
        });
    }
}
