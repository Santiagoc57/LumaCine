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
public class HomeActivity extends Base {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Ui.pool(5), imgs = Ui.pool(5);
    LinearLayout box;
    long built;
    /** Where the rows begin, after the search. */
    int first;
    FrameLayout root;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, Ui.dp(this, 40));
        Bands.on(box, 1);
        sv.addView(box);
        root = Ui.withNav(this, sv, "home");
        setContentView(root);
        if (App.fresh && android.os.SystemClock.elapsedRealtime() - App.began < 2500) root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                h.post(() -> Pace.put(HomeActivity.this, "open", android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()));
                return true;
            }
        });
        App.fresh = false;
        if (!BuildConfig.VERSION_NAME.equals(Store.s(this, "news_seen"))) {
            Store.put(this, "news_seen", BuildConfig.VERSION_NAME);
            new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!isFinishing()) WidgetSettingsActivity.news(this); }, 1500);
        } else new Handler(Looper.getMainLooper()).postDelayed(() -> Update.auto(this), 1500);
        Ui.pullToRefresh(this, sv, () -> {
            if (App.online(this)) {
                java.io.File[] fs = getCacheDir().listFiles();
                if (fs != null) for (java.io.File f : fs) if (f.getName().startsWith("sec_") && System.currentTimeMillis() - f.lastModified() > 5 * 60_000L) f.delete();
            }
            build();
        });
    }

    int marks;

    void redraw() { marks = Ui.changes; if (box != null) Ui.redecorate(box); }

    @Override protected void onPause() { super.onPause(); if (Ui.live == redraw) Ui.live = null; }

    final Runnable redraw = this::redraw;

    @Override protected void onResume() {
        super.onResume();
        if (!Tmdb.connected(this) || !Store.s(this, "welcome").isEmpty()) { WelcomeActivity.start(this, false); finish(); return; }
        Ui.live = redraw;
        if (marks != Ui.changes) redraw();
        Ui.sel = new Selection(this, root);
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                && Store.s(this, "asked_notif").isEmpty()) {
            Store.put(this, "asked_notif", "1");
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
        try { NotifyJob.schedule(this); Cartelera.arm(this); } catch (Exception ignored) { }
        long now = System.currentTimeMillis();
        if (built == 0 || now - built > 30 * 60_000L || box.getChildCount() == 0 || Store.s(this, "home_built").isEmpty()) { built = now; Store.put(this, "home_built", "1"); build(); }
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    /** Every home section: id, name, how to add it. Order and visibility come from «Personalizar el inicio». */
    static final String[][] SECTIONS = {
            {"top", "Top estrenos"}, {"ask", "¿Qué veo hoy? (IA)"}, {"tonight", "Para esta noche"}, {"lists", "Tus listas elegidas"},
            {"pending", "Watchlist"}, {"foryou", "Recomendados para ti"},
            {"newplat", "Estrenos en plataformas"}, {"rated", "Visto"},
            {"bestmv", "Lo mejor"}};

    static final String[] NEW = {"newplat", "newtv"}, BEST = {"bestmv", "docs", "besttv"}, SOON = {"top", "soon"};

    /** Once: the old separate rows (series, documentaries) now live inside «Estrenos» and «Lo mejor»; they stay visible if any of them was, where the first one stood. */
    static String[] merged(String order, String hidden, String[]... groups) {
        List<String> o = new ArrayList<>(java.util.Arrays.asList(order.split(","))), hid = new ArrayList<>(java.util.Arrays.asList(hidden.split(",")));
        for (String[] g : groups) {
            int at = -1;
            boolean shown = false;
            for (String id : g) {
                if (!hid.contains(id)) { shown = true; if (o.contains(id) && (at < 0 || o.indexOf(id) < at)) at = o.indexOf(id); }
                hid.remove(id);
            }
            if (!shown) hid.add(g[0]);
            if (at >= 0) o.set(at, "*");
            for (String id : g) o.remove(id);
            if (at >= 0) o.set(o.indexOf("*"), g[0]);
        }
        o.remove("");
        hid.remove("");
        return new String[]{String.join(",", o), String.join(",", hid)};
    }

    static List<String> order(android.content.Context c) {
        if (Store.s(c, "home_merged").isEmpty()) {
            String[] m = merged(Store.s(c, "home_order"), Store.s(c, "home_hidden"), NEW, BEST);
            Store.put(c, "home_order", m[0]);
            Store.put(c, "home_hidden", m[1]);
            Store.put(c, "home_merged", "1");
        }
        // later, the films coming soon went into the world's top too
        if (Store.s(c, "home_merged").equals("1")) {
            String[] m = merged(Store.s(c, "home_order"), Store.s(c, "home_hidden"), SOON);
            Store.put(c, "home_order", m[0]);
            Store.put(c, "home_hidden", m[1]);
            Store.put(c, "home_merged", "2");
        }
        // two rows changed their name: their own order and filters go with them
        if (Store.s(c, "home_names").isEmpty()) {
            for (String[] n : new String[][]{{"Pendientes por ver", "Watchlist"}, {"Las que calificaste", "Visto"}}) for (String k : new String[]{"rowsort_", "rowtypes_", "rowgen_"})
                if (!Store.s(c, k + n[0]).isEmpty()) Store.put(c, k + n[1], Store.s(c, k + n[0]));
            Store.put(c, "home_names", "1");
        }
        List<String> out = new ArrayList<>(), known = new ArrayList<>();
        for (String[] s : SECTIONS) known.add(s[0]);
        for (String id : Store.s(c, "home_order").split(",")) if (known.contains(id) && !out.contains(id)) out.add(id);
        for (String[] s : SECTIONS) if (!out.contains(s[0])) out.add(s[0]);
        return out;
    }

    static boolean hidden(android.content.Context c, String id) { return ("," + Store.s(c, "home_hidden") + ",").contains("," + id + ","); }

    private boolean asking;
    /** Just after changing the language: the lists come again from TMDB and the home is built once more. */
    private void relist() {
        if (asking || !Store.s(this, "synced").equals("0") || Store.s(this, "session").isEmpty() || !App.online(this)) return;
        asking = true;
        new Thread(() -> {
            boolean ok = false;
            try { Tmdb.sync(this); ok = true; } catch (Exception ignored) { }
            boolean done = ok;
            runOnUiThread(() -> { asking = false; if (done && !isDestroyed()) build(); });
        }).start();
    }

    // ---------- the shape of what's coming ----------
    /** Rows still loading, and when this home began. */
    private long[] left = {0, 0};

    /** The row takes its place from the start, with its name and grey posters, so nothing moves when the real ones arrive. The ones that had nothing last time wait hidden. */
    private LinearLayout open(String name, Intent more, View shape) {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        box.addView(sec);
        header(sec, name, more);
        shape.setTag("shape");
        sec.addView(shape);
        sec.setTag(left);
        left[0]++;
        if (none(name)) sec.setVisibility(View.GONE); else Ui.pulse(shape);
        return sec;
    }

    /** What was loading is here; null, there's nothing to show. */
    private void fill(LinearLayout sec, String name, View row, boolean sure) {
        if (isDestroyed()) return;
        View shape = sec.findViewWithTag("shape");
        if (shape != null) {
            if (row != null) row.setMinimumHeight(shape.getHeight());
            sec.removeView(shape);
        }
        if (row == null) sec.setVisibility(View.GONE);
        else {
            sec.addView(row);
            sec.setVisibility(View.VISIBLE);
            row.setAlpha(0);
            row.animate().alpha(1).setDuration(200).start();
        }
        if (sure && none(name) != (row == null)) {
            java.util.Set<String> s = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_none").split("\n")));
            s.remove("");
            if (row == null) s.add(name); else s.remove(name);
            Store.put(this, "home_none", String.join("\n", s));
        }
        long[] l = (long[]) sec.getTag();
        if (--l[0] == 0) Pace.put(this, "home", android.os.SystemClock.elapsedRealtime() - l[1]);
    }

    private boolean none(String name) { return ("\n" + Store.s(this, "home_none") + "\n").contains("\n" + name + "\n"); }

    /** Grey posters of the size of the chosen design; h > 0, cards without text below. */
    private View shape(int w, int hh) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(Ui.dp(this, 16), 0, 0, 0);
        boolean text = hh == 0;
        for (int x = 0; x < getResources().getDisplayMetrics().widthPixels; x += w + Ui.dp(this, 10)) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            View p = new View(this);
            p.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, text ? 8 : 12)));
            col.addView(p, new LinearLayout.LayoutParams(w, text ? w * 3 / 2 : hh));
            if (text) {
                // as tall as a title of two lines and the year, measured by the same letters
                FrameLayout f = new FrameLayout(this);
                TextView t = Ui.text(this, "", w < Ui.dp(this, 90) ? 13 : 15, Ui.FG);
                t.setLines(2);
                t.setPadding(0, Ui.dp(this, 8), 0, 0);
                f.addView(t);
                View line = new View(this);
                line.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, 4)));
                FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(w * 3 / 4, Ui.dp(this, 11));
                ll.topMargin = Ui.dp(this, 13);
                f.addView(line, ll);
                col.addView(f, new LinearLayout.LayoutParams(w, -2));
                TextView y = Ui.text(this, "", 13, Ui.DIM);
                y.setPadding(0, Ui.dp(this, 3), 0, 0);
                col.addView(y);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
            lp.rightMargin = Ui.dp(this, 10);
            r.addView(col, lp);
        }
        return r;
    }

    private View shape() {
        String d = Store.s(this, "home_design", "normal");
        return d.equals("wide") ? shape(Ui.dp(this, 240), Ui.dp(this, 135)) : shape(Ui.dp(this, d.equals("big") ? 140 : d.equals("small") ? 92 : 112), 0);
    }

    void build() {
        box.removeAllViews();
        left = new long[]{0, android.os.SystemClock.elapsedRealtime()};
        relist();
        new Thread(() -> { Ui.loadMine(this); runOnUiThread(() -> Ui.redecorate(box)); }).start();
        topBar();
        if (!App.online(this)) {
            TextView off = Ui.text(this, "Sin conexión · te muestro lo último guardado", 13, Ui.GOLD);
            off.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);
            box.addView(off);
        }
        first = box.getChildCount();
        for (String id : order(this)) if (!hidden(this, id)) add(id);
    }

    void add(String id) {
        String region = Store.country(this);
        String today = LocalDate.now().toString();
        int y = LocalDate.now().getYear();
        switch (id) {
            case "top": {
                String from = LocalDate.now().plusDays(1).toString();
                carousel("Top estrenos", new String[][]{
                        {"En el mundo", "/trending/movie/week", "movie"},
                        {region.equals("CO") ? "En Colombia" : "En cines", "/movie/now_playing?region=" + region, "movie"},
                        {"Próximamente", "/discover/movie?region=" + region + "&with_release_type=2%7C3&release_date.gte=" + from + "&sort_by=popularity.desc", "movie"}}, new String[]{
                        "Tendencia de la semana\n/trending/movie/week\nmovie",
                        "Lo más visto del mes\n/discover/movie?sort_by=popularity.desc&primary_release_date.gte=" + LocalDate.now().minusDays(30) + "&primary_release_date.lte=" + today + "\nmovie",
                        "Éxitos de taquilla " + y + "\n/discover/movie?sort_by=revenue.desc&primary_release_year=" + y + "\nmovie"});
                break;
            }
            case "ask": break;
            case "tonight": tonight(); break;
            case "lists":
                for (String lid : Store.s(this, "home_lists").split(",")) {
                    if (lid.isEmpty()) continue;
                    if (Smart.is(lid)) {
                        JSONObject sm = Smart.get(this, lid);
                        if (sm == null) continue;
                        String sn = sm.optString("name");
                        row(sn, null, () -> Smart.items(this, sm, false), ListActivity.of(this, sn, "smart", lid, ""));
                        continue;
                    }
                    String n = ListActivity.shown(this, lid, Tmdb.listName(this, lid));
                    row(n, null, () -> Tmdb.listItems(this, lid, 1), ListActivity.of(this, n, "list", lid, ""));
                }
                break;
            case "pending": row("Watchlist", null, () -> {
                List<JSONObject> mine = Tmdb.toWatch(this);
                Collections.shuffle(mine, new Random(LocalDate.now().toEpochDay()));
                mine.removeIf(x -> Taste.no(this).contains(Store.key(x)));
                mine = Plat.first(this, mine);
                return mine.subList(0, Math.min(20, mine.size()));
            }, ListActivity.of(this, "Watchlist", "mine", "", "")); break;
            case "foryou": row("Recomendados para ti", null, () -> { List<JSONObject> l = Tmdb.recommended(this); return l.subList(0, Math.min(30, l.size())); },
                    ListActivity.of(this, "Recomendados para ti", "foryou", "", "")); break;
            case "newplat": {
                String plat = "watch_region=" + region + "&with_watch_monetization_types=flatrate" + Plat.filter(this) + "&sort_by=popularity.desc", since = LocalDate.now().minusDays(240).toString(), year = LocalDate.now().minusDays(365).toString();
                multi("Estrenos en plataformas", true, new String[][]{
                        {"Películas", "/discover/movie?" + plat + "&primary_release_date.gte=" + since + "&primary_release_date.lte=" + today, "movie"},
                        {"Series", "/discover/tv?" + plat + "&first_air_date.gte=" + year, "tv"},
                        {"Documentales", "/discover/movie?with_genres=99&" + plat + "&primary_release_date.gte=" + year + "&primary_release_date.lte=" + today, "movie"}});
                break;
            }
            case "rated": row("Visto", null, () -> Tmdb.watched(this, true), ListActivity.of(this, "Visto", "rated", "", "")); break;
            case "bestmv": multi("Lo mejor", false, new String[][]{{"Películas", "/movie/top_rated", "movie"}, {"Series", "/tv/top_rated", "tv"},
                    {"Documentales", "/discover/movie?with_genres=99&sort_by=vote_average.desc&vote_count.gte=400", "movie"}}); break;
        }
    }

    void askPill() {
        TextView t = Ui.text(this, "✨  ¿Qué veo hoy? Cuéntale a la IA", 14, Ui.FG);
        t.setBackground(Ui.round(Ui.TINT, Ui.dp(this, 22)));
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
        t.setOnClickListener(v -> startActivity(new Intent(this, TodayActivity.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), 0);
        box.addView(t, lp);
    }

    /** One row mixing films, series and documentaries: {tab, TMDB path, type}. The tabs are only inside «Ver todo». */
    void multi(String name, boolean plat, String[][] tabs) {
        String[] flat = new String[tabs.length];
        for (int i = 0; i < flat.length; i++) flat[i] = String.join("\n", tabs[i]);
        LinearLayout sec = open(name, ListActivity.of(this, name, "section", tabs[0][1], tabs[0][2]).putExtra("tabs", flat).putExtra("plat", plat), shape());
        work.submit(() -> {
            List<List<JSONObject>> all = new ArrayList<>();
            for (String[] t : tabs) all.add(Tmdb.section(this, "s" + Integer.toHexString(t[1].hashCode()), t[1], t[2]));
            List<JSONObject> one = mix(all);
            java.util.Set<String> keys = new java.util.HashSet<>();
            one.removeIf(x -> !keys.add(Store.key(x)));
            List<JSONObject> l = applySort(this, name, one);
            h.post(() -> {
                if (isDestroyed()) return;
                // nothing at all is a connection that failed, not an empty row
                if (l.isEmpty()) { fill(sec, name, null, !one.isEmpty()); return; }
                if (plat) Logos.mark(l);
                View row = posters(l);
                fill(sec, name, row, true);
                if (plat) Logos.fill(this, l, () -> { if (!isDestroyed()) Ui.redecorate(row); });
            });
        });
    }

    /** One of each in turn, without repeats. */
    static <T> List<T> mix(List<List<T>> all) {
        java.util.Set<T> out = new java.util.LinkedHashSet<>();
        int n = 0;
        for (List<T> l : all) n = Math.max(n, l.size());
        for (int i = 0; i < n; i++) for (List<T> l : all) if (i < l.size()) out.add(l.get(i));
        return new ArrayList<>(out);
    }

    View posters(List<JSONObject> l) {
        String design = Store.s(this, "home_design", "normal");
        return design.equals("wide") ? wideRow(l) : Ui.posterRow(this, imgs, h, l, design.equals("big") ? 140 : design.equals("small") ? 92 : 112, it -> Ui.go(this, it));
    }

    /** The search pill and, apart from it, the search by photo. */
    void topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 24)));
        bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 6), 0);
        Intent find = new Intent(this, ListActivity.class).putExtra("src", "search");
        bar.setOnClickListener(v -> startActivity(find));
        TextView search = Ui.text(this, "Busca películas, series o actores", 14, Ui.DIM);
        search.setMaxLines(1);
        search.setEllipsize(android.text.TextUtils.TruncateAt.END);
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        search.setCompoundDrawablePadding(Ui.dp(this, 10));
        search.setOnClickListener(v -> startActivity(find));
        bar.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout top = new LinearLayout(this);
        top.addView(bar, new LinearLayout.LayoutParams(0, -1, 1));
        ImageView ph = icon(R.drawable.ic_image, "Buscar con una foto", v -> startActivity(new Intent(this, ListActivity.class).putExtra("src", "search").putExtra("photo", true)));
        ph.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 24)));
        int pp = Ui.dp(this, 14);
        ph.setPadding(pp, pp, pp, pp);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(Ui.dp(this, 48), -1);
        pl.leftMargin = Ui.dp(this, 10);
        top.addView(ph, pl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16), 0);
        box.addView(top, lp);
    }

    ImageView icon(int res, String desc, View.OnClickListener l) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        i.setColorFilter(Ui.SOFT);
        int p = Ui.dp(this, 10);
        i.setPadding(p, p, p, p);
        i.setContentDescription(desc);
        i.setOnClickListener(l);
        i.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        return i;
    }

    /** Wide backdrop cards you swipe sideways: what the world is watching and what comes soon, in turns. «Ver todo» separates them. */
    void carousel(String name, String[][] tabs, String[] modes) {
        String[] flat = new String[tabs.length];
        for (int i = 0; i < flat.length; i++) flat[i] = String.join("\n", tabs[i]);
        int cw = getResources().getDisplayMetrics().widthPixels * 82 / 100;
        LinearLayout sec = open(name, ListActivity.of(this, name, "section", tabs[0][1], tabs[0][2]).putExtra("tabs", flat).putExtra("modes", modes), shape(cw, cw * 9 / 16));
        work.submit(() -> {
            List<List<JSONObject>> all = new ArrayList<>();
            for (String[] t : tabs) all.add(Tmdb.section(this, "s" + Integer.toHexString(t[1].hashCode()), t[1], t[2]));
            List<JSONObject> l = mix(all);
            java.util.Set<String> keys = new java.util.HashSet<>();
            l.removeIf(x -> !keys.add(Store.key(x)));
            if (l.isEmpty()) { h.post(() -> fill(sec, name, null, false)); return; }
            List<JSONObject> top = new ArrayList<>(l.subList(0, Math.min(16, l.size())));
            h.post(() -> {
                if (isDestroyed()) return;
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
                    bd.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, 12)));
                    bd.setClipToOutline(true);
                    card.addView(bd, new FrameLayout.LayoutParams(w, hh));
                    ImageView fade = new ImageView(this);
                    fade.setImageResource(R.drawable.fade);
                    fade.setScaleType(ImageView.ScaleType.FIT_XY);
                    fade.setBackground(Ui.round(0, Ui.dp(this, 12)));
                    fade.setClipToOutline(true);
                    card.addView(fade, new FrameLayout.LayoutParams(w, hh));
                    LinearLayout txt = new LinearLayout(this);
                    txt.setOrientation(LinearLayout.VERTICAL);
                    txt.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 12), Ui.dp(this, 12));
                    boolean coming = it.optString("date").compareTo(LocalDate.now().toString()) > 0;
                    if (coming) {
                        TextView tag = Ui.bold(this, "Próximamente", 11);
                        tag.setTextColor(Ui.INK);
                        tag.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 10)));
                        tag.setPadding(Ui.dp(this, 9), Ui.dp(this, 3), Ui.dp(this, 9), Ui.dp(this, 3));
                        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
                        tl.bottomMargin = Ui.dp(this, 6);
                        txt.addView(tag, tl);
                    }
                    TextView t = Ui.over(Ui.bold(this, it.optString("title"), 17));
                    t.setMaxLines(1);
                    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    txt.addView(t);
                    TextView sub = Ui.text(this, coming ? LibraryActivity.dayLabel(it.optString("date")) : it.optString("year"), 12, Ui.HAZE);
                    txt.addView(sub);
                    // the score is already in the corner; here, how long it is
                    if (!coming) imgs.submit(() -> { int m = Tmdb.minutes(this, it.optInt("id")); if (m > 0) h.post(() -> sub.setText(it.optString("year") + "  ·  " + m + " min")); });
                    card.addView(txt, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
                    card.setTag(it);
                    Ui.decorate(this, card, it);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, hh);
                    lp.rightMargin = Ui.dp(this, 10);
                    row.addView(card, lp);
                    card.setOnClickListener(v -> Ui.open(this, it));
                    String bp = it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop");
                    imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, bp, "w780", w); h.post(() -> { if (bm != null) bd.setImageBitmap(bm); }); });
                }
                fill(sec, name, hs, true);
            });
        });
    }

    /** Up to three picks for tonight from your lists, each with the ✨ button (AI tells you why). */
    void tonight() {
        List<JSONObject> picks = Pick.three(this);
        if (!Store.s(this, "rowtypes_" + "Para esta noche").isEmpty() || !Store.s(this, "rowgen_" + "Para esta noche").isEmpty()) {
            List<JSONObject> cand = applySort(this, "Para esta noche", Store.list(this));
            if (Store.s(this, "rowsort_" + "Para esta noche", "0").equals("0")) Collections.shuffle(cand, new Random(LocalDate.now().toEpochDay()));
            picks = cand.subList(0, Math.min(3, cand.size()));
        }
        if (picks.isEmpty()) return;
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        box.addView(sec);
        header(sec, "Para esta noche", new Intent(this, TodayActivity.class));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 6), 0);
        hs.addView(row);
        int w = getResources().getDisplayMetrics().widthPixels * 80 / 100;
        for (JSONObject it : picks) {
            LinearLayout card = new LinearLayout(this);
            card.setBackground(Ui.round(Ui.PANEL, Ui.dp(this, 14)));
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
            ai.setBackgroundResource(R.drawable.fab_main);
            ai.setColorFilter(getColor(R.color.on_fab));
            int pd = Ui.dp(this, 4);
            ai.setPadding(pd, pd, pd, pd);
            ai.setContentDescription("¿Por qué verla?");
            ai.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).putExtra("key", Store.key(it)).putExtra("narrate", true)));
            TextView t = Ui.bold(this, it.optString("title"), 16);
            t.setMaxLines(2);
            trow.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
            alp.leftMargin = Ui.dp(this, 8);
            trow.addView(ai, alp);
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

    static final String[] ROW_SORTS = {"Como viene", "Mejor nota", "Más nuevas", "Más antiguas", "Aleatorio", "A–Z"};
    static final String[] TYPES = {"Películas", "Series", "Documentales", "Animación"};

    /** The kinds are kept by their name, in the language of that day: both count. */
    static boolean kept(String types, int kind) { return java.util.regex.Pattern.compile(new String[]{"Pel.culas|Movies", "Series|Shows", "Documentales|Documentaries", "Animaci.n|Animation"}[kind]).matcher(types).find(); }

    static boolean typeOk(JSONObject x, String types) {
        if (types.isEmpty()) return true;
        boolean doc = Pick.has(x, 99), ani = Pick.has(x, 16), tv = Pick.tv(x);
        if (kept(types, 2) && doc) return true;
        if (kept(types, 3) && ani) return true;
        if (kept(types, 1) && tv && !doc && !ani) return true;
        return kept(types, 0) && !tv && !doc && !ani;
    }

    static List<JSONObject> applySort(android.content.Context c, String name, List<JSONObject> in) {
        List<JSONObject> l = new ArrayList<>();
        String types = Store.s(c, "rowtypes_" + name), gen = Store.s(c, "rowgen_" + name);
        for (JSONObject x : in) {
            if (!typeOk(x, types)) continue;
            if (!gen.isEmpty()) { boolean any = false; for (String g : gen.split(",")) if (!g.isEmpty() && Pick.has(x, Integer.parseInt(g))) any = true; if (!any) continue; }
            l.add(x);
        }
        switch (Store.s(c, "rowsort_" + name)) {
            case "1": l.sort((a, b) -> Double.compare(b.optDouble("tmdbVote", 0), a.optDouble("tmdbVote", 0))); break;
            case "2": l.sort((a, b) -> b.optString("year").compareTo(a.optString("year"))); break;
            case "3": l.sort((a, b) -> a.optString("year").compareTo(b.optString("year"))); break;
            case "4": Collections.shuffle(l); break;
            case "5": l.sort((a, b) -> a.optString("title").compareToIgnoreCase(b.optString("title"))); break;
        }
        return l;
    }

    void editRow(String name) {
        ScrollView sv = new ScrollView(this);
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        sv.addView(f);
        f.addView(label("Ordenar por"));
        android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
        String cs = Store.s(this, "rowsort_" + name, "0");
        for (int i = 0; i < ROW_SORTS.length; i++) {
            android.widget.RadioButton r = new android.widget.RadioButton(this);
            r.setText(ROW_SORTS[i]); r.setTextColor(Ui.FG); r.setId(1000 + i);
            r.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            rg.addView(r);
            if (String.valueOf(i).equals(cs)) r.setChecked(true);
        }
        f.addView(rg);
        f.addView(label("Mostrar (vacío = todo)"));
        String ct = Store.s(this, "rowtypes_" + name);
        List<android.widget.CheckBox> tb = new ArrayList<>();
        android.widget.GridLayout tg = twoCols(f);
        for (int i = 0; i < TYPES.length; i++) tb.add(check(tg, TYPES[i], kept(ct, i)));
        f.addView(label("Géneros (vacío = todos)"));
        String cg = "," + Store.s(this, "rowgen_" + name) + ",";
        List<android.widget.CheckBox> gb = new ArrayList<>();
        android.widget.GridLayout gg = twoCols(f);
        for (int i = 0; i < ListActivity.GID.length; i++) gb.add(check(gg, ListActivity.GNAME[i], cg.contains("," + ListActivity.GID[i] + ",")));
        Ui.dialog(this, name).setView(sv)
                .setPositiveButton("Aplicar", (d, w) -> {
                    Store.put(this, "rowsort_" + name, String.valueOf(Math.max(0, rg.getCheckedRadioButtonId() - 1000)));
                    List<String> ts = new ArrayList<>(), gs = new ArrayList<>();
                    for (int i = 0; i < TYPES.length; i++) if (tb.get(i).isChecked()) ts.add(TYPES[i]);
                    for (int i = 0; i < ListActivity.GID.length; i++) if (gb.get(i).isChecked()) gs.add(String.valueOf(ListActivity.GID[i]));
                    Store.put(this, "rowtypes_" + name, android.text.TextUtils.join(",", ts));
                    Store.put(this, "rowgen_" + name, android.text.TextUtils.join(",", gs));
                    build();
                })
                .setNeutralButton("Mover u ocultar secciones", (d, w) -> startActivity(new Intent(this, HomeSettingsActivity.class)))
                .show();
    }

    TextView label(String t) {
        TextView v = Ui.mono(this, t);
        v.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
        return v;
    }

    android.widget.GridLayout twoCols(LinearLayout f) {
        android.widget.GridLayout g = new android.widget.GridLayout(this);
        g.setColumnCount(2);
        f.addView(g, new LinearLayout.LayoutParams(-1, -2));
        return g;
    }

    android.widget.CheckBox check(android.view.ViewGroup f, String t, boolean on) {
        android.widget.CheckBox c = new android.widget.CheckBox(this);
        c.setText(t); c.setTextColor(Ui.FG); c.setChecked(on); c.setMaxLines(1);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        if (f instanceof android.widget.GridLayout) {
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED), android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            f.addView(c, lp);
        } else f.addView(c);
        return c;
    }

    void header(LinearLayout sec, String name, Intent more) {
        LinearLayout top = Ui.section(this, name, more == null ? null : "Para esta noche".equals(name) ? "¿Qué veo hoy?" : "Ver todo", () -> startActivity(more), Ui.dp(this, 16)), hd = (LinearLayout) top.getChildAt(1);
        // nothing above the first one to keep apart
        if (box.indexOfChild(sec) == first) top.getChildAt(0).setVisibility(View.GONE);
        View t = hd.getChildAt(0);
        // tap the name: sort and filter this row
        t.setOnClickListener(v -> editRow(name));
        if ("Recomendados para ti".equals(name)) {
            ImageView ai = icon(R.drawable.ic_sparkle, "¿Qué veo hoy? (IA)", v -> startActivity(new Intent(this, TodayActivity.class)));
            ai.setColorFilter(Ui.LIVE);
            // easy to hit without making the row taller
            LinearLayout.LayoutParams al = (LinearLayout.LayoutParams) ai.getLayoutParams();
            al.topMargin = al.bottomMargin = -Ui.dp(this, 12);
            hd.addView(ai, 1);
        }
        // keep it pressed to sort or filter this row
        hd.setOnLongClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); editRow(name); return true; });
        sec.addView(top);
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
        LinearLayout sec = open(name, more, shape());
        work.submit(() -> {
            List<JSONObject> items;
            try { items = l.load(); } catch (Exception e) { h.post(() -> fill(sec, name, null, false)); return; }
            List<JSONObject> sorted = items == null ? new ArrayList<>() : applySort(this, name, items);
            boolean net = App.online(this);
            h.post(() -> { if (!isDestroyed()) fill(sec, name, sorted.isEmpty() ? null : posters(sorted), net || !sorted.isEmpty()); });
        });
    }

    /** «Ancho» design: backdrop cards with the title, like the top-10 row. */
    View wideRow(List<JSONObject> items) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        r.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 8), 0);
        hs.addView(r);
        int w = Ui.dp(this, 240), hh = Ui.dp(this, 135);
        for (JSONObject it : items) {
            android.widget.FrameLayout f = new android.widget.FrameLayout(this);
            f.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, 12)));
            f.setClipToOutline(true);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(img, new android.widget.FrameLayout.LayoutParams(-1, -1));
            View sh = new View(this);
            sh.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xDD000000}));
            f.addView(sh, new android.widget.FrameLayout.LayoutParams(-1, -1));
            TextView t = Ui.over(Ui.bold(this, it.optString("title"), 14));
            t.setMaxLines(1);
            t.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 8));
            f.addView(t, new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));
            f.setOnClickListener(v -> Ui.go(this, it));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, hh);
            lp.rightMargin = Ui.dp(this, 10);
            r.addView(f, lp);
            String bd = it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop");
            imgs.submit(() -> { android.graphics.Bitmap b = Img.get(this, bd, "w780", 480); h.post(() -> { if (b != null) img.setImageBitmap(b); }); });
        }
        return hs;
    }
}
