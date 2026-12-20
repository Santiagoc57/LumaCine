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
    final ExecutorService work = Executors.newFixedThreadPool(5), imgs = Executors.newFixedThreadPool(5);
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
        if (!BuildConfig.VERSION_NAME.equals(Store.s(this, "news_seen"))) {
            Store.put(this, "news_seen", BuildConfig.VERSION_NAME);
            new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!isFinishing()) WidgetSettingsActivity.news(this); }, 1500);
        }
        Ui.pullToRefresh(this, sv, () -> {
            if (App.online(this)) {
                java.io.File[] fs = getCacheDir().listFiles();
                if (fs != null) for (java.io.File f : fs) if (f.getName().startsWith("sec_") && System.currentTimeMillis() - f.lastModified() > 5 * 60_000L) f.delete();
            }
            build();
        });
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
        if (built == 0 || now - built > 30 * 60_000L || box.getChildCount() == 0 || Store.s(this, "home_built").isEmpty()) { built = now; Store.put(this, "home_built", "1"); build(); }
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    /** Every home section: id, name, how to add it. Order and visibility come from «Personalizar el inicio». */
    static final String[][] SECTIONS = {
            {"top", "Top estrenos en el mundo"}, {"ask", "¿Qué quieres ver? (IA)"}, {"tonight", "Para esta noche"}, {"lists", "Tus listas elegidas"},
            {"pending", "Pendientes por ver"}, {"foryou", "Para ti"}, {"cines", "En cines en Colombia"}, {"soon", "Próximamente en cines"},
            {"newplat", "Nuevo en plataformas"}, {"rated", "Las que calificaste"},
            {"bestmv", "Lo mejor"},
            {"box", "Éxitos de taquilla del año"}, {"month", "Lo más visto del mes"}};

    /** Once: the old separate rows (series, documentaries) now live inside «Nuevo en plataformas» and «Lo mejor»; they stay visible if any of them was, where the first one stood. */
    static String[] merged(String order, String hidden) {
        List<String> o = new ArrayList<>(java.util.Arrays.asList(order.split(","))), hid = new ArrayList<>(java.util.Arrays.asList(hidden.split(",")));
        for (String[] g : new String[][]{{"newplat", "newtv"}, {"bestmv", "docs", "besttv"}}) {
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
            String[] m = merged(Store.s(c, "home_order"), Store.s(c, "home_hidden"));
            Store.put(c, "home_order", m[0]);
            Store.put(c, "home_hidden", m[1]);
            Store.put(c, "home_merged", "1");
        }
        List<String> out = new ArrayList<>(), known = new ArrayList<>();
        for (String[] s : SECTIONS) known.add(s[0]);
        for (String id : Store.s(c, "home_order").split(",")) if (known.contains(id) && !out.contains(id)) out.add(id);
        for (String[] s : SECTIONS) if (!out.contains(s[0])) out.add(s[0]);
        return out;
    }

    static boolean hidden(android.content.Context c, String id) { return ("," + Store.s(c, "home_hidden") + ",").contains("," + id + ","); }

    void build() {
        box.removeAllViews();
        new Thread(() -> { Ui.loadMine(this); runOnUiThread(() -> Ui.redecorate(box)); }).start();
        topBar();
        if (!App.online(this)) {
            TextView off = Ui.text(this, "Sin conexión · te muestro lo último guardado", 13, 0xFFFACC15);
            off.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);
            box.addView(off);
        }
        for (String id : order(this)) if (!hidden(this, id)) add(id);
    }

    void add(String id) {
        String region = Store.s(this, "country", "CO");
        String today = LocalDate.now().toString();
        int y = LocalDate.now().getYear();
        switch (id) {
            case "top": carousel("Top estrenos en el mundo", "/trending/movie/week"); break;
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
            case "pending": row("Pendientes por ver", null, () -> {
                List<JSONObject> mine = new ArrayList<>(Store.list(this));
                Collections.shuffle(mine, new Random(LocalDate.now().toEpochDay()));
                mine.removeIf(x -> Taste.no(this).contains(Store.key(x)));
                mine = Plat.first(this, mine);
                return mine.subList(0, Math.min(20, mine.size()));
            }, ListActivity.of(this, "Pendientes por ver", "mine", "", "")); break;
            case "foryou": row("Para ti", null, () -> Tmdb.forYou(this), null); break;
            case "cines": sec("En cines en Colombia", "/movie/now_playing?region=" + region, "movie"); break;
            case "soon": sec("Próximamente en cines", "/movie/upcoming?region=" + region, "movie"); break;
            case "newplat": {
                String plat = "watch_region=" + region + "&with_watch_monetization_types=flatrate" + Plat.filter(this) + "&sort_by=popularity.desc", since = LocalDate.now().minusDays(240).toString(), year = LocalDate.now().minusDays(365).toString();
                multi("Nuevo en plataformas", new String[][]{
                        {"Películas", "/discover/movie?" + plat + "&primary_release_date.gte=" + since + "&primary_release_date.lte=" + today, "movie"},
                        {"Series", "/discover/tv?" + plat + "&first_air_date.gte=" + year, "tv"},
                        {"Documentales", "/discover/movie?with_genres=99&" + plat + "&primary_release_date.gte=" + year + "&primary_release_date.lte=" + today, "movie"}});
                break;
            }
            case "rated": row("Las que calificaste", null, () -> Tmdb.ratedRecent(this), ListActivity.of(this, "Las que calificaste", "rated", "", "")); break;
            case "bestmv": multi("Lo mejor", new String[][]{{"Películas", "/movie/top_rated", "movie"}, {"Series", "/tv/top_rated", "tv"},
                    {"Documentales", "/discover/movie?with_genres=99&sort_by=vote_average.desc&vote_count.gte=400", "movie"}}); break;
            case "box": sec("Éxitos de taquilla " + y, "/discover/movie?sort_by=revenue.desc&primary_release_year=" + y, "movie"); break;
            case "month": sec("Lo más visto del mes", "/discover/movie?sort_by=popularity.desc&primary_release_date.gte=" + LocalDate.now().minusDays(30) + "&primary_release_date.lte=" + today, "movie"); break;
        }
    }

    void askPill() {
        TextView t = Ui.text(this, "✨  ¿Qué quieres ver hoy? Cuéntale a la IA", 14, Ui.FG);
        t.setBackground(Ui.round(0xFF14532D, Ui.dp(this, 22)));
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
        t.setOnClickListener(v -> startActivity(new Intent(this, AskActivity.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), 0);
        box.addView(t, lp);
    }

    void sec(String name, String path, String type) {
        row(name, null, () -> Tmdb.section(this, "s" + Integer.toHexString(path.hashCode()), path, type), ListActivity.of(this, name, "section", path, type));
    }

    /** One row with its own tabs (films, series, documentaries): {tab, TMDB path, type}. «Ver todo» keeps the same tabs. */
    void multi(String name, String[][] tabs) {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setVisibility(View.GONE);
        box.addView(sec);
        int[] cur = {Math.min(tabs.length - 1, Pick.ipref(this, "tab_" + name, 0))};
        String[] flat = new String[tabs.length];
        for (int i = 0; i < flat.length; i++) flat[i] = String.join("\n", tabs[i]);
        Intent more = ListActivity.of(this, name, "section", tabs[0][1], tabs[0][2]).putExtra("tabs", flat);
        header(sec, name, more, () -> more.putExtra("tab", cur[0]).putExtra("path", tabs[cur[0]][1]).putExtra("type", tabs[cur[0]][2]));
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        sec.addView(seg);
        FrameLayout row = new FrameLayout(this);
        sec.addView(row);
        Runnable[] load = {null}, chips = {null};
        chips[0] = () -> {
            seg.removeAllViews();
            for (int i = 0; i < tabs.length; i++) {
                int k = i;
                TextView t = Ui.text(this, tabs[i][0], 13, i == cur[0] ? 0xFFFFFFFF : Ui.SOFT);
                t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
                t.setBackground(Ui.round(i == cur[0] ? 0xFF166534 : Ui.CARD, Ui.dp(this, 18)));
                t.setOnClickListener(v -> { if (cur[0] == k) return; cur[0] = k; Store.put(this, "tab_" + name, String.valueOf(k)); chips[0].run(); load[0].run(); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.rightMargin = Ui.dp(this, 8);
                seg.addView(t, lp);
            }
        };
        load[0] = () -> {
            int k = cur[0];
            work.submit(() -> {
                List<JSONObject> l = Tmdb.section(this, "s" + Integer.toHexString(tabs[k][1].hashCode()), tabs[k][1], tabs[k][2]), sorted = applySort(this, name, l, false);
                h.post(() -> {
                    if (cur[0] != k || isDestroyed()) return;
                    row.removeAllViews();
                    if (sorted.isEmpty()) {
                        if (sec.getVisibility() == View.GONE && !l.isEmpty()) sec.setVisibility(View.VISIBLE);
                        TextView none = Ui.text(this, "Nada por ahora", 13, Ui.DIM);
                        none.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), 0, Ui.dp(this, 8));
                        row.addView(none);
                        return;
                    }
                    row.addView(posters(sorted));
                    sec.setVisibility(View.VISIBLE);
                });
            });
        };
        chips[0].run();
        load[0].run();
    }

    View posters(List<JSONObject> l) {
        String design = Store.s(this, "home_design", "normal");
        return design.equals("wide") ? wideRow(l) : Ui.posterRow(this, imgs, h, l, design.equals("big") ? 140 : design.equals("small") ? 92 : 112, it -> Ui.go(this, it));
    }

    /** One pill: search text on the left, camera and AI icons inside it on the right. */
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
        bar.addView(icon(R.drawable.ic_image, "Buscar con una foto", v -> startActivity(new Intent(this, ListActivity.class).putExtra("src", "search").putExtra("photo", true))));
        bar.addView(icon(R.drawable.ic_sparkle, "¿Qué quieres ver? (IA)", v -> startActivity(new Intent(this, AskActivity.class))));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16), 0);
        box.addView(bar, lp);
    }

    ImageView icon(int res, String desc, View.OnClickListener l) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        i.setColorFilter(0xFFD4D4D8);
        int p = Ui.dp(this, 10);
        i.setPadding(p, p, p, p);
        i.setContentDescription(desc);
        i.setOnClickListener(l);
        i.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        return i;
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
                    TextView sub = Ui.text(this, it.optString("year"), 12, Ui.SOFT);
                    txt.addView(sub);
                    // the score is already in the corner; here, how long it is
                    imgs.submit(() -> { int m = Tmdb.minutes(this, it.optInt("id")); if (m > 0) h.post(() -> sub.setText(it.optString("year") + "  ·  " + m + " min")); });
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
        if (!Store.s(this, "rowtypes_Para esta noche").isEmpty() || !Store.s(this, "rowgen_Para esta noche").isEmpty()) {
            List<JSONObject> cand = applySort(this, "Para esta noche", Store.list(this));
            if (Store.s(this, "rowsort_Para esta noche", "0").equals("0")) Collections.shuffle(cand, new Random(LocalDate.now().toEpochDay()));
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

    static boolean typeOk(JSONObject x, String types) {
        if (types.isEmpty()) return true;
        boolean doc = Pick.has(x, 99), ani = Pick.has(x, 16), tv = Pick.tv(x);
        if (types.contains("Documentales") && doc) return true;
        if (types.contains("Animación") && ani) return true;
        if (types.contains("Series") && tv && !doc && !ani) return true;
        return types.contains("Películas") && !tv && !doc && !ani;
    }

    static List<JSONObject> applySort(android.content.Context c, String name, List<JSONObject> in) { return applySort(c, name, in, true); }

    static List<JSONObject> applySort(android.content.Context c, String name, List<JSONObject> in, boolean byType) {
        List<JSONObject> l = new ArrayList<>();
        String types = Store.s(c, "rowtypes_" + name), gen = Store.s(c, "rowgen_" + name);
        for (JSONObject x : in) {
            if (byType && !typeOk(x, types)) continue;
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
        for (String t : TYPES) tb.add(check(tg, t, ct.contains(t)));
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

    void header(LinearLayout sec, String name, Intent more) { header(sec, name, more, () -> { }); }

    void header(LinearLayout sec, String name, Intent more, Runnable before) {
        LinearLayout hd = new LinearLayout(this);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.setPadding(Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16), Ui.dp(this, 10));
        TextView t = Ui.mono(this, name);
        t.setTextColor(Ui.SOFT);
        // tap the name: sort and filter this row
        t.setOnClickListener(v -> editRow(name));
        hd.addView(t);
        // keep it pressed to sort or filter this row
        hd.setOnLongClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); editRow(name); return true; });
        hd.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (more != null) {
            TextView all = Ui.text(this, "Para esta noche".equals(name) ? "¿Qué veo hoy? ›" : "Ver todo ›", 13, Ui.LIVE);
            hd.addView(all);
            all.setOnClickListener(v -> { before.run(); startActivity(more); });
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
            List<JSONObject> sorted = applySort(this, name, items);
            if (sorted.isEmpty()) return;
            h.post(() -> {
                header(sec, name, more);
                sec.addView(posters(sorted));
                sec.setVisibility(View.VISIBLE);
            });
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
            f.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 12)));
            f.setClipToOutline(true);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(img, new android.widget.FrameLayout.LayoutParams(-1, -1));
            View sh = new View(this);
            sh.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xDD000000}));
            f.addView(sh, new android.widget.FrameLayout.LayoutParams(-1, -1));
            TextView t = Ui.bold(this, it.optString("title"), 14);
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
