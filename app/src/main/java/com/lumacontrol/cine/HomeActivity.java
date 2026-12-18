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
    long built;
    FrameLayout root;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, Ui.dp(this, 40));
        sv.addView(box);
        root = Ui.withNav(this, sv, "home");
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.sel = new Selection(this, root);
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                && Store.s(this, "asked_notif").isEmpty()) {
            Store.put(this, "asked_notif", "1");
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
        try { NotifyJob.schedule(this); } catch (Exception ignored) { }
        if (!Tmdb.connected(this)) { startActivity(new Intent(this, MainActivity.class)); finish(); return; }
        long now = System.currentTimeMillis();
        if (built == 0 || now - built > 30 * 60_000L || box.getChildCount() == 0) { built = now; build(); }
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    void build() {
        box.removeAllViews();
        work.submit(() -> Ui.loadMine(this));
        topBar();
        String region = Store.s(this, "country", "CO");
        String today = LocalDate.now().toString();
        carousel("Top estrenos en el mundo", "/trending/movie/week");
        tonight();
        row("Pendientes por ver", null, () -> {
            List<JSONObject> mine = new ArrayList<>(Store.list(this));
            Collections.shuffle(mine, new Random(LocalDate.now().toEpochDay()));
            return mine.subList(0, Math.min(20, mine.size()));
        }, ListActivity.of(this, "Pendientes por ver", "mine", "", ""));
        row("Para ti", null, () -> Tmdb.forYou(this), null);
        sec("En cines en Colombia", "/movie/now_playing?region=" + region, "movie");
        sec("Próximamente en cines", "/movie/upcoming?region=" + region, "movie");
        sec("Nuevo en plataformas", "/discover/movie?watch_region=" + region + "&with_watch_monetization_types=flatrate&sort_by=popularity.desc&primary_release_date.gte="
                + LocalDate.now().minusDays(240) + "&primary_release_date.lte=" + today, "movie");
        sec("Series nuevas en plataformas", "/discover/tv?watch_region=" + region + "&with_watch_monetization_types=flatrate&sort_by=popularity.desc&first_air_date.gte="
                + LocalDate.now().minusDays(365), "tv");
        row("Las que calificaste", null, () -> Tmdb.rated(this), ListActivity.of(this, "Las que calificaste", "rated", "", ""));
        sec("Mejores documentales", "/discover/movie?with_genres=99&sort_by=vote_average.desc&vote_count.gte=400", "movie");
        sec("Mejores series", "/tv/top_rated", "tv");
        sec("Mejores películas", "/movie/top_rated", "movie");
        int y = LocalDate.now().getYear();
        sec("Éxitos de taquilla " + y, "/discover/movie?sort_by=revenue.desc&primary_release_year=" + y, "movie");
        sec("Lo más visto del mes", "/discover/movie?sort_by=popularity.desc&primary_release_date.gte=" + LocalDate.now().minusDays(30) + "&primary_release_date.lte=" + today, "movie");
    }

    void sec(String name, String path, String type) {
        row(name, null, () -> Tmdb.section(this, "s" + Integer.toHexString(path.hashCode()), path, type), ListActivity.of(this, name, "section", path, type));
    }

    void topBar() {
        TextView search = Ui.text(this, "Busca películas, series o actores", 14, Ui.DIM);
        search.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 22)));
        search.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        search.setCompoundDrawablePadding(Ui.dp(this, 10));
        search.setOnClickListener(v -> startActivity(new Intent(this, ListActivity.class).putExtra("src", "search")));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16), 0);
        box.addView(search, lp);
    }

    /** Wide backdrop cards you swipe sideways: the world's top 10 this week. */
    void carousel(String name, String path) {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        box.addView(sec);
        work.submit(() -> {
            List<JSONObject> l = Tmdb.section(this, "carousel", path, "movie");
            if (l.isEmpty()) return;
            List<JSONObject> top = l.subList(0, Math.min(10, l.size()));
            h.post(() -> {
                header(sec, name, ListActivity.of(this, name, "section", path, "movie"));
                android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(this);
                row.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 6), 0);
                hs.addView(row);
                int w = getResources().getDisplayMetrics().widthPixels * 82 / 100, hh = w * 9 / 16;
                for (int i = 0; i < top.size(); i++) {
                    JSONObject it = top.get(i);
                    FrameLayout card = new FrameLayout(this);
                    ImageView bd = new ImageView(this);
                    bd.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    bd.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 12)));
                    bd.setClipToOutline(true);
                    card.addView(bd, new FrameLayout.LayoutParams(w, hh));
                    ImageView fade = new ImageView(this);
                    fade.setImageResource(R.drawable.fade);
                    fade.setScaleType(ImageView.ScaleType.FIT_XY);
                    fade.setBackground(Ui.round(0, Ui.dp(this, 12)));
                    fade.setClipToOutline(true);
                    card.addView(fade, new FrameLayout.LayoutParams(w, hh));
                    TextView num = Ui.bold(this, String.valueOf(i + 1), 34);
                    num.setTextColor(0xCCF4F4F5);
                    num.setPadding(Ui.dp(this, 12), 0, 0, Ui.dp(this, 6));
                    card.addView(num, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT));
                    LinearLayout txt = new LinearLayout(this);
                    txt.setOrientation(LinearLayout.VERTICAL);
                    txt.setPadding(Ui.dp(this, 52), 0, Ui.dp(this, 12), Ui.dp(this, 12));
                    TextView t = Ui.bold(this, it.optString("title"), 17);
                    t.setMaxLines(1);
                    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    txt.addView(t);
                    txt.addView(Ui.text(this, it.optString("year") + (it.optDouble("tmdbVote", 0) > 0 ? "  ·  " + Ui.num(it.optDouble("tmdbVote")) : ""), 12, Ui.SOFT));
                    card.addView(txt, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
                    Ui.decorate(this, card, it);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, hh);
                    lp.rightMargin = Ui.dp(this, 10);
                    row.addView(card, lp);
                    card.setOnClickListener(v -> Ui.open(this, it));
                    String bp = it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop");
                    imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, bp, "w780", w); h.post(() -> { if (bm != null) bd.setImageBitmap(bm); }); });
                }
                sec.addView(hs);
            });
        });
    }

    /** Up to three picks for tonight from your lists, each with the ✨ button (AI tells you why). */
    void tonight() {
        List<JSONObject> picks = Pick.three(this);
        if (picks.isEmpty()) return;
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        box.addView(sec);
        header(sec, "Para esta noche", null);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 6), 0);
        hs.addView(row);
        int w = getResources().getDisplayMetrics().widthPixels * 80 / 100;
        for (JSONObject it : picks) {
            LinearLayout card = new LinearLayout(this);
            card.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 14)));
            card.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            ImageView p = new ImageView(this);
            p.setScaleType(ImageView.ScaleType.CENTER_CROP);
            p.setBackground(Ui.round(Ui.BG, Ui.dp(this, 8)));
            p.setClipToOutline(true);
            card.addView(p, new LinearLayout.LayoutParams(Ui.dp(this, 70), Ui.dp(this, 105)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(this, 12), 0, 0, 0);
            LinearLayout trow = new LinearLayout(this);
            trow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            ImageView ai = new ImageView(this);
            ai.setImageResource(R.drawable.ic_sparkle);
            ai.setBackgroundResource(R.drawable.fab_bg);
            int pd = Ui.dp(this, 5);
            ai.setPadding(pd, pd, pd, pd);
            ai.setContentDescription("¿Por qué verla?");
            ai.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).putExtra("key", Store.key(it)).putExtra("narrate", true)));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26));
            alp.rightMargin = Ui.dp(this, 8);
            trow.addView(ai, alp);
            TextView t = Ui.bold(this, it.optString("title"), 16);
            t.setMaxLines(2);
            trow.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            col.addView(trow);
            col.addView(Ui.text(this, Pick.meta(it), 12, Ui.SOFT));
            TextView ov = Ui.text(this, it.optString("overview"), 12, Ui.DIM);
            ov.setMaxLines(3);
            ov.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ov.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
            col.addView(ov);
            card.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(picks.size() == 1 ? getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 32) : w, -2);
            lp.rightMargin = Ui.dp(this, 10);
            row.addView(card, lp);
            card.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).putExtra("key", Store.key(it))));
            imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w342", Ui.dp(this, 70)); h.post(() -> { if (bm != null) p.setImageBitmap(bm); }); });
        }
        sec.addView(hs);
    }

    void header(LinearLayout sec, String name, Intent more) {
        LinearLayout hd = new LinearLayout(this);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.setPadding(Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16), Ui.dp(this, 10));
        TextView t = Ui.mono(this, name);
        t.setTextColor(Ui.SOFT);
        hd.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (more != null) {
            TextView all = Ui.text(this, "Ver todo ›", 13, Ui.LIVE);
            hd.addView(all);
            hd.setOnClickListener(v -> startActivity(more));
        }
        sec.addView(hd);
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

    void row(String name, String unused, Loader l, Intent more) {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setVisibility(View.GONE);
        box.addView(sec);
        work.submit(() -> {
            List<JSONObject> items;
            try { items = l.load(); } catch (Exception e) { return; }
            if (items == null || items.isEmpty()) return;
            h.post(() -> {
                header(sec, name, more);
                sec.addView(Ui.posterRow(this, imgs, h, items, 112, it -> Ui.go(this, it)));
                sec.setVisibility(View.VISIBLE);
            });
        });
    }
}
