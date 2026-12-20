package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full grid for any home row, account list or TMDB list, with sorting; also the worldwide search. */
public class ListActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Executors.newFixedThreadPool(2), imgs = Executors.newFixedThreadPool(4);
    GridLayout grid;
    android.widget.FrameLayout root;
    int filter = 0, dsort = 0;
    int person = 0; String personName = ""; java.util.Set<String> personKeys = new java.util.HashSet<>();
    final java.util.Set<Integer> genres = new java.util.TreeSet<>();
    static final String[] DSORT = {"Popularidad", "Fecha de estreno", "Valoración", "Número de votos", "Recaudación", "Alfabético"};
    static final String[] DSORT_KEY = {"popularity.desc", "primary_release_date.desc", "vote_average.desc", "vote_count.desc", "revenue.desc", "title.asc"};
    static final int[] GID = {28, 12, 16, 35, 80, 99, 18, 10751, 14, 36, 27, 10402, 9648, 10749, 878, 53, 10752, 37};
    static final String[] GNAME = {"Acción", "Aventura", "Animación", "Comedia", "Crimen", "Documental", "Drama", "Familia", "Fantasía", "Historia", "Terror", "Música", "Misterio", "Romance", "Ciencia ficción", "Suspenso", "Bélica", "Western"};
    static final String[] FILTERS = {"Todo", "Películas", "Series", "Documentales", "Animación"};
    TextView count;
    LinearLayout sorts, loneFilter;
    int cols = 3; boolean peopleTab = false; TextView sortLabel; EditText qField;
    List<JSONObject> items = new ArrayList<>();
    int sort = 0, gen = 0;
    static final String[] SORTS = {"Aleatorio", "Mejor nota", "Más nuevas", "Más antiguas", "Más cortas", "A–Z"};

    static Intent of(Context c, String title, String src, String path, String type) {
        return new Intent(c, ListActivity.class).putExtra("title", title).putExtra("src", src).putExtra("path", path).putExtra("type", type);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (grid != null && grid.getChildCount() < shownList.size() && y + v.getHeight() > grid.getBottom() - Ui.dp(this, 900)) moreTiles(36);
        });
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 40));
        box.setClipToPadding(false);
        sv.addView(box);
        String nav = getIntent().getStringExtra("nav");
        root = Ui.withNav(this, sv, nav == null ? "" : nav);
        setContentView(root);
        if (isList()) { box.setPadding(box.getPaddingLeft(), box.getPaddingTop(), box.getPaddingRight(), Ui.dp(this, 84)); Ui.plus(this, root, "Agregar película o serie", this::addTitles); }

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
        if (getIntent().getStringExtra("nav") == null) {
            ImageView back = Ui.back(this);
            ((LinearLayout.LayoutParams) back.getLayoutParams()).rightMargin = Ui.dp(this, 10);
            bar.addView(back);
        }
        String src = getIntent().getStringExtra("src");
        boolean search = "search".equals(src);
        if (search) {
            EditText q = new EditText(this);
            qField = q;
            q.setHint("Película, serie o persona…");
            q.setHintTextColor(Ui.DIM);
            q.setTextColor(Ui.FG);
            q.setTextSize(16);
            q.setSingleLine(true);
            q.setBackground(Ui.outline(this, 22));
            q.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 112), 0);
            android.widget.FrameLayout qf = new android.widget.FrameLayout(this);
            qf.addView(q, new android.widget.FrameLayout.LayoutParams(-1, -1));
            LinearLayout kinds = new LinearLayout(this);
            kinds.setGravity(Gravity.CENTER_VERTICAL);
            ImageView ph = icon(R.drawable.ic_image, false, v -> photo());
            ph.setContentDescription("Buscar con una foto");
            ph.setColorFilter(Ui.SOFT);
            int pp = Ui.dp(this, 6);
            ph.setPadding(pp, pp, pp, pp);
            kinds.addView(ph, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
            icFilm = kindIcon(kinds, R.drawable.ic_film, "Títulos", false);
            icPerson = kindIcon(kinds, R.drawable.ic_person, "Personas", true);
            android.widget.FrameLayout.LayoutParams kl = new android.widget.FrameLayout.LayoutParams(-2, -1, Gravity.END);
            kl.rightMargin = Ui.dp(this, 10);
            qf.addView(kinds, kl);
            bar.addView(qf, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
            typeIcons();
            q.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
                public void onTextChanged(CharSequence s, int a, int c, int d) { }
                public void afterTextChanged(Editable s) {
                    int my = ++gen;
                    h.postDelayed(() -> { if (my == gen) runSearch(s.toString().trim(), my); }, 350);
                }
            });
            q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            q.setOnEditorActionListener((v, i, e) -> { remember(); ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(q.getWindowToken(), 0); return true; });
            cols = 1;
            if (getIntent().getBooleanExtra("photo", false) && b == null) { getIntent().removeExtra("photo"); photo(); }
            else if (getIntent().hasExtra("q")) { q.setText(getIntent().getStringExtra("q")); q.setSelection(q.length()); }
            else typeNow();
        } else {
            TextView t = Ui.bold(this, "list".equals(src) ? "" : getIntent().getStringExtra("title"), 22);
            t.setPadding(Ui.dp(this, 6), 0, 0, 0);
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        dsort = pathSort();
        boolean hero = "list".equals(src) || "smart".equals(src);
        if (hero) listHeader(box, getIntent().getStringExtra("path"));
        else box.addView(bar);

        if (!"people".equals(src) && !search) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            sorts = new LinearLayout(this);
            hs.setFillViewport(true);
            hs.addView(sorts, new android.widget.FrameLayout.LayoutParams(-1, -2));
            hs.setPadding(0, Ui.dp(this, 12), 0, 0);
            box.addView(hs);
            buildSorts();
        }
        LinearLayout crow = new LinearLayout(this);
        crow.setGravity(Gravity.CENTER_VERTICAL);
        crow.setPadding(Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 10));
        if (hero) crow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        else {
            count = Ui.text(this, search ? "" : "Cargando…", 14, Ui.SOFT);
            crow.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        }
        sortLabel = Ui.text(this, "", 14, Ui.SOFT);
        sortLabel.setOnClickListener(v -> askSort());
        crow.addView(sortLabel);
        if (!search && !"people".equals(src)) {
            rows = "1".equals(Store.s(this, "view_rows"));
            ImageView vw = icon(rows ? R.drawable.ic_grid : R.drawable.ic_list, false, null);
            vw.setColorFilter(Ui.SOFT);
            vw.setContentDescription(rows ? "Ver en cuadrícula" : "Ver en lista");
            vw.setOnClickListener(v -> {
                rows = !rows;
                Store.put(this, "view_rows", rows ? "1" : "");
                vw.setImageResource(rows ? R.drawable.ic_grid : R.drawable.ic_list);
                vw.setContentDescription(rows ? "Ver en cuadrícula" : "Ver en lista");
                paint(shownList);
            });
            crow.addView(vw, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        }
        loneFilter = new LinearLayout(this);
        crow.addView(loneFilter);
        box.addView(crow);
        if (search) {
            // no empty gap when there's nothing to say
            crow.setVisibility(View.GONE);
            count.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
                public void onTextChanged(CharSequence s, int a, int c, int d) { }
                public void afterTextChanged(Editable s) { crow.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE); }
            });
        }
        grid = new GridLayout(this);
        grid.setColumnCount(3);
        box.addView(grid);
        if (!search) work.submit(() -> {
            new Thread(() -> { Ui.loadMine(this); runOnUiThread(() -> Ui.redecorate(grid)); }).start();
            List<JSONObject> l = load(src);
            h.post(() -> { if (isDestroyed()) return; items = l; if ("mine".equals(src)) sort = 0; else sort = -1; render(); logos(); });
        });
        else idle();
    }

    /** Cursor and keyboard ready in the search box. */
    void typeNow() {
        qField.requestFocus();
        h.postDelayed(() -> { if (!isDestroyed()) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(qField, 0); }, 200);
    }

    /** What you searched is kept once you use it (open a result or press the search key). */
    void remember() {
        String t = qField == null ? "" : qField.getText().toString().trim();
        if (t.length() >= 2) Store.put(this, "last_search", t);
    }

    /** Nothing typed yet: your last search, then what people are watching this week. */
    void idle() {
        int my = ++gen;
        items = new ArrayList<>();
        shownList = items;
        grid.removeAllViews();
        grid.setColumnCount(1);
        count.setText("");
        String last = Store.s(this, "last_search");
        if (!last.isEmpty()) {
            grid.addView(head("Reciente"));
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            ImageView ck = new ImageView(this);
            ck.setImageResource(R.drawable.ic_clock);
            ck.setColorFilter(Ui.DIM);
            r.addView(ck, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
            TextView t = Ui.text(this, last, 16, Ui.FG);
            t.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), 0, Ui.dp(this, 12));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            ImageView x = icon(R.drawable.ic_close, false, v -> { Store.put(this, "last_search", ""); idle(); });
            x.setColorFilter(Ui.DIM);
            x.setContentDescription("Borrar la búsqueda reciente");
            r.addView(x);
            r.setOnClickListener(v -> { qField.setText(last); qField.setSelection(last.length()); });
            grid.addView(r, wide());
        }
        work.submit(() -> {
            List<JSONObject> l = Tmdb.popular(this);
            h.post(() -> {
                if (my != gen || isDestroyed() || l.isEmpty()) return;
                grid.addView(head("Títulos populares"));
                for (JSONObject it : l) grid.addView(result(it, l), wide());
            });
        });
    }

    /** Like Cinematics: poster, year, name, genres, both scores, eye and ⋮. */
    View wideRow(JSONObject it, List<JSONObject> all) {
        String k = Store.key(it);
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 8)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 132)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), 0, 0, 0);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, it.optString("year") + (Pick.tv(it) ? " · Serie" : "") + (onPlat() && !Logos.name(this, it).isEmpty() ? " · " + Logos.name(this, it) : ""), 13, Ui.DIM), new LinearLayout.LayoutParams(0, -2, 1));
        TextView dots = Ui.bold(this, "⋮", 20);
        dots.setGravity(Gravity.CENTER);
        dots.setContentDescription("Más opciones");
        dots.setOnClickListener(v -> more(it));
        top.addView(dots, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 32)));
        col.addView(top);
        TextView t = Ui.bold(this, it.optString("title"), 16);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(t);
        TextView g = Ui.text(this, it.has("because") ? "Porque te gustó " + it.optString("because") : android.text.TextUtils.join(", ", Pick.genres(it)), 13, Ui.DIM);
        g.setMaxLines(1);
        g.setEllipsize(android.text.TextUtils.TruncateAt.END);
        g.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(g);
        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout low = new LinearLayout(this);
        low.setGravity(Gravity.CENTER_VERTICAL);
        low.addView(Ui.badge(this, "tmdb", ""));
        TextView n = Ui.bold(this, it.optDouble("tmdbVote", 0) > 0 ? Ui.num(it.optDouble("tmdbVote")) : "–", 14);
        n.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 14), 0);
        low.addView(n);
        Double mine = it.has("mine") ? Double.valueOf(it.optDouble("mine")) : Ui.MINE.get(k);
        TextView me = Ui.bold(this, "★ " + (mine == null || mine <= 0 ? "–" : Ui.num(mine)), 15);
        me.setTextColor(mine == null || mine <= 0 ? Ui.DIM : 0xFFFACC15);
        me.setContentDescription("Tu nota");
        me.setPadding(0, Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        me.setOnClickListener(v -> rate(it));
        low.addView(me);
        low.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        eye(low, it);
        col.addView(low);
        r.addView(col, new LinearLayout.LayoutParams(0, Ui.dp(this, 132), 1));
        r.setOnClickListener(v -> { if (Ui.sel != null && Ui.sel.active()) { Ui.sel.toggle(r, it); return; } Ui.lastTap = iv; Ui.ctx = all; Ui.go(this, it); });
        r.setOnLongClickListener(v -> { if (Ui.sel == null) return false; Ui.sel.toggle(r, it); return true; });
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w342", Ui.dp(this, 88)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        return r;
    }

    /** The eye: lit if it's in your watchlist; a tap changes it. */
    void eye(LinearLayout row, JSONObject it) {
        String k = Store.key(it);
        ImageView b = new ImageView(this);
        b.setImageResource(R.drawable.ic_eye);
        b.setContentDescription("Watchlist");
        int p = Ui.dp(this, 9);
        b.setPadding(p, p, p, p);
        Runnable draw = () -> b.setColorFilter(Ui.WATCH.contains(k) ? Ui.LIVE : 0xFF71717A);
        draw.run();
        b.setOnClickListener(v -> {
            boolean on = !Ui.WATCH.contains(k);
            if (on) Ui.WATCH.add(k); else Ui.WATCH.remove(k);
            draw.run();
            work.submit(() -> {
                try { Tmdb.watchlist(this, it, on); }
                catch (Exception e) { if (on) Ui.WATCH.remove(k); else Ui.WATCH.add(k); h.post(() -> { draw.run(); Remind.toast(this, "No se pudo guardar"); }); }
            });
        });
        row.addView(b, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
    }

    void rate(JSONObject it) {
        Double now = Ui.MINE.get(Store.key(it));
        RateSheet.show(this, it.optString("title"), now == null ? it.optDouble("mine", 0) : now, score -> work.submit(() -> {
            String p = Tmdb.markSeen(this, it, score);
            h.post(() -> { Remind.toast(this, p.isEmpty() ? "Guardada en vistas" : "Guardada, pero falló: " + p); if (rows) paint(shownList); });
        }), () -> work.submit(() -> {
            String m = "Valoración eliminada";
            try { Tmdb.unrate(this, it); } catch (Exception e) { m = "No se pudo eliminar: " + e.getMessage(); }
            String fm = m;
            h.post(() -> { Remind.toast(this, fm); if (rows) paint(shownList); });
        }));
    }

    void more(JSONObject it) {
        String id = getIntent().getStringExtra("path");
        List<JSONObject> one = java.util.Collections.singletonList(it);
        List<String> t = new ArrayList<>();
        List<Runnable> go = new ArrayList<>();
        t.add("Ya la vi, calificar"); go.add(() -> rate(it));
        t.add("Avisarme…"); go.add(() -> Remind.ask(this, one));
        t.add("Añadir a una lista"); go.add(() -> Lists.pick(this, "Añadir a…", new java.util.HashSet<>(), l -> Lists.run(this, one, "", l, false, () -> { })));
        if (isList()) {
            t.add("Mover a otra lista"); go.add(() -> Lists.pick(this, "Mover a…", new java.util.HashSet<>(java.util.Arrays.asList(id)), l -> Lists.run(this, one, id, l, true, this::reloadList)));
            t.add("Quitar de esta lista"); go.add(() -> work.submit(() -> {
                try { Tmdb.removeFromList(this, id, it); h.post(this::reloadList); } catch (Exception e) { h.post(() -> Remind.toast(this, "No se pudo: " + e.getMessage())); }
            }));
        }
        Ui.dialog(this, it.optString("title")).setItems(t.toArray(new String[0]), (d, w) -> go.get(w).run()).show();
    }

    GridLayout.LayoutParams wide() {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 32);
        lp.leftMargin = Ui.dp(this, 4);
        return lp;
    }

    TextView head(String t) {
        TextView v = Ui.bold(this, t, 16);
        v.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, Ui.dp(this, 8));
        return v;
    }

    /** A search result: small poster, name, kind and year, score. */
    View result(JSONObject it, List<JSONObject> all) {
        boolean person = "person".equals(it.optString("type"));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.CARD, Ui.dp(this, person ? 24 : 6)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, person ? 48 : 72)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 10), 0);
        TextView t = Ui.bold(this, it.optString("title"), 15);
        t.setMaxLines(2);
        col.addView(t);
        String kind = person ? "Persona" : Pick.tv(it) ? "Serie" : "Película";
        col.addView(Ui.text(this, person || it.optString("year").isEmpty() ? kind : it.optString("year") + " · " + kind, 13, Ui.DIM));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        if (!person) {
            if (Ui.seen(it) || Ui.WATCH.contains(Store.key(it)) || Store.find(this, Store.key(it)) != null) {
                ImageView m = new ImageView(this);
                m.setImageResource(Ui.seen(it) ? R.drawable.ic_check : R.drawable.ic_eye_red);
                if (Ui.seen(it)) m.setColorFilter(Ui.LIVE);
                m.setContentDescription(Ui.seen(it) ? "Ya vista" : "En tus listas");
                LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
                ml.rightMargin = Ui.dp(this, 12);
                r.addView(m, ml);
            }
            if (it.optDouble("tmdbVote", 0) > 0) r.addView(Ui.chip(this, Ui.num(it.optDouble("tmdbVote")), Ui.LIVE));
        }
        r.setOnClickListener(v -> {
            if (Ui.sel != null && Ui.sel.active() && !person) { Ui.sel.toggle(r, it); return; }
            remember();
            Ui.lastTap = iv;
            Ui.ctx = all;
            Ui.go(this, it);
        });
        if (!person) r.setOnLongClickListener(v -> { if (Ui.sel == null) return false; Ui.sel.toggle(r, it); return true; });
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w185", Ui.dp(this, 48)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        return r;
    }

    @Override protected void onResume() { super.onResume(); Ui.sel = new Selection(this, root); if (isList()) { Ui.sel.list = getIntent().getStringExtra("path"); Ui.sel.after = this::reloadList; } }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    List<JSONObject> load(String src) {
        String path = getIntent().getStringExtra("path"), type = getIntent().getStringExtra("type");
        switch (src) {
            case "mine": return new ArrayList<>(Store.list(this));
            case "people": return Tmdb.people(this, path);
            case "acct": {
                List<JSONObject> l = Tmdb.pages(this, "acct_" + path + "_m", Tmdb.acct(this, path + "/movies"), "movie", 500);
                l.addAll(Tmdb.pages(this, "acct_" + path + "_t", Tmdb.acct(this, path + "/tv"), "tv", 500));
                return l;
            }
            case "rated": return Tmdb.rated(this);
            case "foryou": return Tmdb.recommended(this);
            case "smart": return Smart.items(this, Smart.get(this, path), false);
            case "list": return Tmdb.listAll(this, path);
            default: {
                List<JSONObject> l = Tmdb.pages(this, "grid_" + Integer.toHexString(path.hashCode()), path, type, 4);
                return onPlat() ? Logos.mark(l) : l;
            }
        }
    }

    /** «200 de pixar» when what was typed is a studio. */
    String studio = "";

    void runSearch(String q, int my) {
        if (q.length() < 2) { idle(); return; }
        count.setText("");
        work.submit(() -> {
            List<JSONObject> out = new ArrayList<>();
            for (JSONObject it : Store.list(this)) if (Pick.matches(it, q)) out.add(it);
            if (out.size() > 12) out = new ArrayList<>(out.subList(0, 12));
            List<JSONObject> world = Tmdb.searchAll(this, q);
            for (JSONObject w : world) { boolean dup = false; for (JSONObject o : out) if (Store.key(o).equals(Store.key(w))) dup = true; if (!dup) out.add(w); }
            // smart: if what you typed is a person's name (and not a title), show people
            String qn = Pick.norm(q);
            boolean titleHit = false, personHit = false, anyTitle = false;
            for (JSONObject x : out) {
                String n = Pick.norm(x.optString("title"));
                if ("person".equals(x.optString("type"))) { if (n.equals(qn) || (qn.length() >= 4 && n.startsWith(qn))) personHit = true; }
                else { anyTitle = true; if (n.equals(qn) || n.startsWith(qn + " ")) titleHit = true; }
            }
            boolean people = (personHit && !titleHit) || (!anyTitle && !out.isEmpty());
            // a studio: its films first; a lesser-known one, after the titles
            boolean known = Studio.known(q);
            List<JSONObject> made = known || (!titleHit && q.length() >= 4) ? Studio.titles(this, q) : new ArrayList<>();
            if (!made.isEmpty()) { out = known ? Studio.first(made, out) : Studio.first(out, made); if (known) people = false; else if (!personHit) people = false; }
            String who = made.isEmpty() ? "" : made.size() + " de " + q;
            boolean persons = people;
            List<JSONObject> f = out;
            h.post(() -> { if (my != gen) return; studio = who; items = f; sort = -1; peopleTab = persons; typeIcons(); render(); if (f.isEmpty()) count.setText("Sin resultados"); });
        });
    }

    void buildSorts() {
        sorts.removeAllViews();
        sorts.setGravity(Gravity.CENTER_VERTICAL);
        boolean search = "search".equals(getIntent().getStringExtra("src"));
        int[] cats = cats();
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.setBackground(Ui.outline(this, 24));
        if (search) {
            segItem(seg, "Títulos", !peopleTab, () -> { peopleTab = false; render(); });
            segItem(seg, "Personas", peopleTab, () -> { peopleTab = true; render(); });
        } else if (tabs() != null) {
            String[] ts = tabs();
            int on = getIntent().getIntExtra("tab", 0);
            for (int i = 0; i < ts.length; i++) { int k = i; segItem(seg, ts[i].split("\n")[0], i == on, () -> tab(k)); }
        } else {
            for (int i : cats) segItem(seg, FILTERS[i], filter == i, () -> { filter = i; render(); });
        }
        if (!search && tabs() == null && items.isEmpty()) seg.setVisibility(View.INVISIBLE);
        // a single kind needs no tabs: the filter goes down to the count's line
        boolean one = !search && tabs() == null && cats.length == 1 && loneFilter != null;
        ((View) sorts.getParent()).setVisibility(one ? View.GONE : View.VISIBLE);
        if (loneFilter != null) loneFilter.removeAllViews();
        if (!one) sorts.addView(seg, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
        if (search) { if (sortLabel != null) sortLabel.setText(""); return; }
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setGravity(Gravity.CENTER);
        boolean active = !genres.isEmpty() || person > 0 || !platName.isEmpty() || mode > 0 || !Store.s(this, catKey()).isEmpty();
        tools.addView(icon(R.drawable.ic_filter, active, v -> filterSheet()));
        // the filter is always in the same place: the count's line
        if (loneFilter != null) loneFilter.addView(tools, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        if (sortLabel != null) sortLabel.setText((byPlat ? "Plataforma" : discover() ? DSORT[dsort] : sort < 0 ? "Relevancia" : SORTS[sort]) + "  ↓");
    }

    String[] tabs() { return getIntent().getStringArrayExtra("tabs"); }

    void tab(int k) {
        if (k == getIntent().getIntExtra("tab", 0)) return;
        String[] t = tabs()[k].split("\n");
        getIntent().putExtra("tab", k);
        mode = 0;
        platName = ""; platIds = ""; byPlat = false;
        ask(t[1], t[2]);
    }

    // ---------- «Top estrenos»: the same tab seen as the week, the month or the box office ----------
    int mode = 0;

    /** Other views of the first tab: "name\npath\ntype". */
    String[] modes() { return getIntent().getIntExtra("tab", 0) == 0 ? getIntent().getStringArrayExtra("modes") : null; }

    void askMode() {
        String[] m = modes(), names = new String[m.length];
        for (int i = 0; i < m.length; i++) names[i] = m[i].split("\n")[0];
        Ui.dialog(this, "Mostrar").setSingleChoiceItems(names, mode, (d, w) -> {
            d.dismiss();
            if (w == mode) return;
            mode = w;
            String[] t = m[w].split("\n");
            ask(t[1], t[2]);
        }).show();
    }

    // ---------- platforms ----------
    boolean byPlat;
    String platName = "", platIds = "";

    boolean onPlat() { return getIntent().getBooleanExtra("plat", false); }

    /** Logos arrive after the posters. */
    void logos() {
        if (!onPlat()) return;
        List<JSONObject> l = items;
        Logos.fill(this, l, () -> { if (isDestroyed() || items != l) return; if (byPlat) render(); else if (rows) paint(shownList); else Ui.redecorate(grid); });
    }

    void askPlat() {
        java.util.Map<String, java.util.Set<String>> ids = new java.util.TreeMap<>();
        for (JSONObject x : items) for (JSONObject p : Logos.all(x)) ids.computeIfAbsent(p.optString("n"), k -> new java.util.TreeSet<>()).add(String.valueOf(p.optInt("i")));
        if (ids.isEmpty()) { Remind.toast(this, "Aún estoy mirando en qué plataforma está cada una"); return; }
        java.util.Set<String> mine = Plat.mine(this);
        List<String> names = new ArrayList<>();
        for (String n : ids.keySet()) if (mine.contains(n)) names.add(n);
        for (String n : ids.keySet()) if (!mine.contains(n)) names.add(n);
        Ui.dialog(this, "¿Cuál plataforma?").setItems(names.toArray(new String[0]), (d, w) -> {
            platName = names.get(w);
            platIds = String.join("%7C", ids.get(platName));
            byPlat = false;
            reload();
        }).show();
    }

    void ask(String path, String type) {
        getIntent().putExtra("path", path).putExtra("type", type);
        int k = getIntent().getIntExtra("tab", 0), m = mode;
        genres.clear(); person = 0; personName = ""; personKeys.clear();
        sort = -1;
        dsort = pathSort();
        items = new ArrayList<>();
        render();
        count.setText("Cargando…");
        work.submit(() -> {
            List<JSONObject> l = load("section");
            h.post(() -> { if (isDestroyed() || getIntent().getIntExtra("tab", 0) != k || mode != m) return; items = l; render(); logos(); });
        });
    }

    /** The order the section already asks for, so the label says the truth. */
    int pathSort() {
        String p = String.valueOf(getIntent().getStringExtra("path"));
        for (int i = 0; i < DSORT_KEY.length; i++) if (p.contains("sort_by=" + DSORT_KEY[i])) return i;
        return 0;
    }

    String catKey() { return "cats_" + getIntent().getStringExtra("src") + "_" + Integer.toHexString(String.valueOf(getIntent().getStringExtra("path")).hashCode()); }

    /** The tabs of this screen: the ones you chose (remembered), else only the kinds it really has. */
    int[] cats() {
        String own = Store.s(this, catKey());
        int[] out;
        if (!own.isEmpty()) {
            String[] p = own.split(",");
            out = new int[p.length];
            for (int i = 0; i < p.length; i++) out[i] = Integer.parseInt(p[i]);
        } else {
            int tv = 0, doc = 0, ani = 0, n = items.size();
            for (JSONObject x : items) { if (Pick.tv(x)) tv++; if (Pick.has(x, 99)) doc++; if (Pick.has(x, 16)) ani++; }
            // «Mejores documentales» only says «Documentales»: there's nothing else to choose
            out = n > 0 && doc == n ? new int[]{3} : n > 0 && ani == n ? new int[]{4} : n > 0 && doc > 0 && (tv > 0 || "foryou".equals(getIntent().getStringExtra("src"))) ? new int[]{0, 1, 2, 3} : n == 0 || tv > 0 && tv < n ? new int[]{0, 1, 2} : new int[]{tv > 0 ? 2 : 1};
        }
        boolean ok = false;
        // tabs of a joined section each ask TMDB for their own: nothing to filter here
        if (tabs() != null) { filter = 0; return new int[]{0}; }
        for (int i : out) if (i == filter) ok = true;
        if (!ok) filter = out[0];
        return out;
    }

    void askCats() {
        String[] names = {"Películas", "Series", "Documentales", "Animación"};
        boolean[] on = new boolean[4];
        for (int i : cats()) if (i > 0) on[i - 1] = true;
        Ui.dialog(this, "¿Qué quieres ver aquí?").setMultiChoiceItems(names, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Guardar", (d, w) -> {
                    List<String> l = new ArrayList<>();
                    for (int i = 0; i < 4; i++) if (on[i]) l.add(String.valueOf(i + 1));
                    Store.put(this, catKey(), android.text.TextUtils.join(",", l));
                    filter = 0;
                    render();
                })
                .setNeutralButton("Automático", (d, w) -> { Store.put(this, catKey(), ""); filter = 0; render(); }).show();
    }

    void segItem(LinearLayout seg, String label, boolean on, Runnable go) {
        TextView t = Ui.text(this, label, 14, on ? 0xFFFFFFFF : Ui.SOFT);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        if (on) { t.setBackground(Ui.round(0xFF166534, Ui.dp(this, 19))); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); }
        t.setOnClickListener(v -> go.run());
        // longer names get more room, so four tabs fit
        seg.addView(t, new LinearLayout.LayoutParams(0, -1, label.length() + 4));
    }

    ImageView icon(int res, boolean on, View.OnClickListener l) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        if (on) i.setColorFilter(Ui.LIVE);
        int p = Ui.dp(this, 11);
        i.setPadding(p, p, p, p);
        i.setOnClickListener(l);
        i.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        return i;
    }

    ImageView icFilm, icPerson;

    /** Film and person icons inside the search field: the lit one is what you're seeing. */
    ImageView kindIcon(LinearLayout box, int res, String desc, boolean people) {
        ImageView i = new ImageView(this);
        i.setImageResource(res);
        i.setContentDescription(desc);
        int p = Ui.dp(this, 7);
        i.setPadding(p, p, p, p);
        i.setOnClickListener(v -> { peopleTab = people; typeIcons(); render(); });
        box.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        return i;
    }

    void typeIcons() {
        if (icFilm == null) return;
        icFilm.setColorFilter(peopleTab ? 0xFF52525B : Ui.LIVE);
        icPerson.setColorFilter(peopleTab ? Ui.LIVE : 0xFF52525B);
    }

    // ---------- buscar con foto ----------
    /** Straight to your photos. */
    void photo() {
        Intent pick = android.os.Build.VERSION.SDK_INT >= 33 ? new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*")
                : new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(pick, 32); }
        catch (Exception e) { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 32); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 32) return;
        android.net.Uri u = res != RESULT_OK || data == null ? null : data.getData();
        if (u == null) { typeNow(); return; }
        int my = ++gen;
        grid.removeAllViews();
        count.setText("Reconociendo la foto…");
        peopleTab = false;
        typeIcons();
        work.submit(() -> {
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (java.io.InputStream in = getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
                int sample = 1;
                while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= 1280) sample *= 2;
                o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = sample;
                android.graphics.Bitmap bm;
                try (java.io.InputStream in = getContentResolver().openInputStream(u)) { bm = android.graphics.BitmapFactory.decodeStream(in, null, o); }
                org.json.JSONArray a = Narrator.identify(this, bm);
                List<JSONObject> found = new ArrayList<>();
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject x = a.getJSONObject(i);
                    JSONObject it = Tmdb.findTitle(this, x.optString("title"), x.optString("year"), x.optString("type"));
                    if (it != null && seen.add(Store.key(it))) found.add(it);
                }
                h.post(() -> {
                    if (my != gen || isDestroyed()) return;
                    if (found.isEmpty()) { noPhoto("No la reconocí. Escribe el título."); return; }
                    items = found; sort = -1; render();
                    count.setText(found.size() == 1 ? "" : found.size() + " coincidencias en la foto");
                    if (found.size() == 1) Ui.go(this, found.get(0));
                });
            } catch (Exception e) { h.post(() -> { if (my == gen && !isDestroyed()) noPhoto("No se pudo leer la foto: " + e.getMessage()); }); }
        });
    }

    void noPhoto(String why) { idle(); count.setText(why); typeNow(); }

    static String[] withRelevance() {
        String[] o = new String[SORTS.length + 1];
        o[0] = "Relevancia";
        System.arraycopy(SORTS, 0, o, 1, SORTS.length);
        return o;
    }

    void askSort() {
        if (discover()) {
            String[] o = onPlat() ? java.util.Arrays.copyOf(DSORT, DSORT.length + 1) : DSORT;
            if (onPlat()) o[DSORT.length] = "Plataforma";
            Ui.dialog(this, "Ordenar por").setSingleChoiceItems(o, byPlat ? DSORT.length : dsort, (d, w) -> {
                d.dismiss();
                byPlat = w == DSORT.length;
                if (byPlat) { render(); return; }
                dsort = w;
                reload();
            }).show();
        }
        else Ui.dialog(this, "Ordenar por").setItems(withRelevance(), (d, w) -> { sort = w - 1; render(); }).show();
    }

    void filterSheet() {
        List<String> opts = new ArrayList<>();
        if (tabs() == null) opts.add("Categorías");
        if (modes() != null) opts.add("Mostrar: " + modes()[mode].split("\n")[0]);
        if (onPlat()) opts.add(platName.isEmpty() ? "Plataforma" : "Quitar plataforma: " + platName);
        opts.add("Géneros" + (genres.isEmpty() ? "" : " · " + genres.size()));
        opts.add(person > 0 ? "Quitar filtro: " + personName : "Actor o director");
        if (!genres.isEmpty() || person > 0 || !platName.isEmpty()) opts.add("Limpiar todo");
        Ui.dialog(this, "Filtrar")
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    String o = opts.get(w);
                    if (o.equals("Categorías")) askCats();
                    else if (o.startsWith("Mostrar")) askMode();
                    else if (o.equals("Plataforma")) askPlat();
                    else if (o.startsWith("Quitar plataforma")) { platName = ""; platIds = ""; reload(); }
                    else if (o.startsWith("Géneros")) genresDialog();
                    else if (o.startsWith("Quitar")) { person = 0; personName = ""; personKeys.clear(); if (discover()) reload(); else render(); }
                    else if (o.startsWith("Actor")) askPerson();
                    else { filter = 0; platName = ""; platIds = ""; genres.clear(); person = 0; personName = ""; personKeys.clear(); if (discover()) reload(); else render(); }
                }).show();
    }

    void genresDialog() {
        boolean[] on = new boolean[GID.length];
        for (int i = 0; i < GID.length; i++) on[i] = genres.contains(GID[i]);
        Ui.dialog(this, "Géneros")
                .setMultiChoiceItems(GNAME, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Aplicar", (d, w) -> {
                    genres.clear();
                    for (int i = 0; i < GID.length; i++) if (on[i]) genres.add(GID[i]);
                    if (discover()) reload(); else render();
                })
                .setNeutralButton("Limpiar", (d, w) -> { genres.clear(); if (discover()) reload(); else render(); })
                .show();
    }

    void pill(String label, boolean on, android.view.View.OnClickListener l) {
        TextView c = Ui.text(this, label, 13, on ? Ui.BG : Ui.FG);
        c.setBackground(on ? Ui.round(Ui.FG, Ui.dp(this, 16)) : Ui.round(Ui.CARD, Ui.dp(this, 16)));
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        c.setOnClickListener(l);
        sorts.addView(c, lp);
    }

    boolean discover() {
        String p = getIntent().getStringExtra("path");
        return "section".equals(getIntent().getStringExtra("src")) && p != null && p.startsWith("/discover/");
    }

    /** Re-asks TMDB with the chosen order and genres (server-side, so it covers everything, not just what's loaded). */
    /** Big cover for a list: backdrop of its first titles, name, description and «show on home». */
    void rename(String id, TextView name) {
        EditText e = new EditText(this);
        e.setText(name.getText());
        e.setSelectAllOnFocus(true);
        e.setTextColor(Ui.FG);
        LinearLayout f = new LinearLayout(this);
        f.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        f.setOrientation(LinearLayout.VERTICAL);
        f.addView(e, new LinearLayout.LayoutParams(-1, -2));
        android.widget.CheckBox too = new android.widget.CheckBox(this);
        too.setText("Cambiarlo también en TMDB y Cinematics");
        too.setTextColor(Ui.FG);
        too.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        if (V4.on(this) && !Smart.is(id)) f.addView(too);
        Ui.dialog(this, "Nombre de la lista").setView(f).setPositiveButton("Guardar", (x, w) -> {
            String n = e.getText().toString().trim();
            if (n.isEmpty()) return;
            JSONObject sm = Smart.is(id) ? Smart.get(this, id) : null;
            if (sm != null) {
                org.json.JSONArray a = Smart.all(this);
                for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) try { a.optJSONObject(i).put("name", n); } catch (Exception ignored) { }
                Store.put(this, "smart_lists", a.toString());
            } else Store.put(this, "lname_" + id, n);
            Store.put(this, "home_built", "");
            name.setText(n);
            if (too.isChecked()) new Thread(() -> {
                String msg = "Nombre cambiado también en TMDB";
                try { V4.rename(this, id, n); } catch (Exception ex) { msg = "En TMDB no se pudo: " + ex.getMessage(); }
                String m = msg;
                h.post(() -> android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show());
            }).start();
        }).setNegativeButton("Cancelar", null).show();
    }

    /** The pencil: everything you can change of this list. */
    void edit(String id, TextView name, boolean[] making, java.util.function.Consumer<String> make) {
        JSONObject sm = Smart.is(id) ? Smart.get(this, id) : null;
        java.util.Set<String> home = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_lists").split(",")));
        home.remove("");
        List<String> t = new ArrayList<>();
        List<Runnable> go = new ArrayList<>();
        t.add("Cambiar el nombre"); go.add(() -> rename(id, name));
        t.add("Portada"); go.add(() -> {
            if (making[0]) { android.widget.Toast.makeText(this, "Ya se está creando una portada", android.widget.Toast.LENGTH_SHORT).show(); return; }
            Ui.dialog(this, "Portada").setItems(new String[]{"Generar automáticamente", "Generar con un prompt"}, (d, w) -> { if (w == 0) make.accept(""); else prompt(make); }).show();
        });
        t.add(home.contains(id) ? "Quitar del inicio" : "Mostrar en el inicio"); go.add(() -> {
            if (!home.remove(id)) home.add(id);
            Store.put(this, "home_lists", android.text.TextUtils.join(",", home));
            Store.put(this, "home_built", "");
            android.widget.Toast.makeText(this, home.contains(id) ? "Ahora sale en el inicio" : "Ya no sale en el inicio", android.widget.Toast.LENGTH_SHORT).show();
        });
        if (sm != null) {
            t.add("Actualizar los títulos"); go.add(() -> again(id));
            t.add("Se arma con: " + Smart.fromName(sm).toLowerCase()); go.add(() -> Ui.dialog(this, "¿Con qué la armo?").setItems(Smart.FROM_NAME, (x, w) -> { Smart.setFrom(this, id, Smart.FROM[w]); again(id); }).show());
        }
        t.add("Eliminar lista"); go.add(() -> Lists.delete(this, id, name.getText().toString(), this::finish));
        Ui.dialog(this, "Editar lista").setItems(t.toArray(new String[0]), (d, w) -> go.get(w).run()).show();
    }

    void prompt(java.util.function.Consumer<String> make) {
        EditText e = new EditText(this);
        e.setHint("Ej: un teatro antiguo con luz dorada y niebla");
        e.setTextColor(Ui.FG);
        e.setHintTextColor(Ui.DIM);
        LinearLayout f = new LinearLayout(this);
        f.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        f.addView(e, new LinearLayout.LayoutParams(-1, -2));
        Ui.dialog(this, "¿Cómo la quieres?").setView(f).setPositiveButton("Generar", (d, w) -> { String t = e.getText().toString().trim(); if (!t.isEmpty()) make.accept(t); }).setNegativeButton("Cancelar", null).show();
    }

    /** Builds a smart list again. */
    void again(String id) {
        count.setText("Actualizando…");
        work.submit(() -> {
            try { List<JSONObject> l = Smart.ask(this, Smart.get(this, id)); h.post(() -> { items = l; render(); }); }
            catch (Exception e) { h.post(() -> { render(); android.widget.Toast.makeText(this, "No se pudo actualizar: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); }); }
        });
    }

    void listHeader(LinearLayout box, String id) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(img, new android.widget.FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xEE050506}));
        f.addView(shade, new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 14));
        TextView name = Ui.bold(this, shown(this, id, getIntent().getStringExtra("title")), 26);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        count = Ui.text(this, "Cargando…", 13, Ui.SOFT);
        txt.addView(name);
        txt.addView(count);
        android.widget.FrameLayout.LayoutParams tl = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        f.addView(txt, tl);
        // full width, edge to edge, with the back arrow on top (like the detail)
        f.setBackgroundColor(Ui.CARD);
        ImageView back = Ui.glassBtn(this, R.drawable.ic_back, "Volver", v -> finish()), pen = Ui.glassBtn(this, R.drawable.ic_edit, "Editar la lista", null);
        for (ImageView x : new ImageView[]{back, pen}) {
            android.widget.FrameLayout.LayoutParams bl = new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36), Gravity.TOP | (x == back ? Gravity.LEFT : Gravity.RIGHT));
            bl.setMargins(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), 0);
            f.addView(x, bl);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, getResources().getDisplayMetrics().widthPixels * 2 / 3);
        lp.leftMargin = -Ui.dp(this, 12); lp.rightMargin = -Ui.dp(this, 12); lp.topMargin = -Ui.dp(this, 8);
        box.addView(f, lp);
        boolean smart = Smart.is(id);
        TextView note = Ui.text(this, "", 12, Ui.SOFT);
        note.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, 0);
        note.setVisibility(View.GONE);
        boolean[] making = {false};
        java.util.function.Consumer<String> make = own -> {
            if (making[0]) return;
            making[0] = true;
            note.setText("Creando la portada… tarda cerca de un minuto");
            note.setVisibility(View.VISIBLE);
            android.animation.ObjectAnimator an = Ui.pulse(img);
            // its own thread: the list keeps loading meanwhile
            new Thread(() -> {
                android.graphics.Bitmap bm = null;
                String err = null;
                try { bm = Narrator.cover(this, name.getText().toString(), id, own); } catch (Exception e) { err = e.getMessage(); }
                android.graphics.Bitmap fb = bm;
                String fe = err;
                h.post(() -> {
                    making[0] = false;
                    an.cancel();
                    img.setAlpha(1f);
                    if (fb != null) { img.setImageBitmap(fb); note.setVisibility(View.GONE); }
                    else note.setText("No se pudo crear la portada: " + fe);
                });
            }).start();
        };
        pen.setOnClickListener(v -> edit(id, name, making, make));
        box.addView(note);
        if (getIntent().getBooleanExtra("make_cover", false)) { getIntent().removeExtra("make_cover"); h.post(() -> make.accept("")); }
        if (smart) {
            work.submit(() -> {
                java.io.File ai = new java.io.File(getFilesDir(), "cover_" + id + ".png");
                android.graphics.Bitmap b = ai.exists() ? android.graphics.BitmapFactory.decodeFile(ai.getPath()) : null;
                if (b == null) for (JSONObject x : Smart.items(this, Smart.get(this, id), false)) if (!x.optString("backdrop").isEmpty()) { b = Img.get(this, x.optString("backdrop"), "w1280", 1080); break; }
                android.graphics.Bitmap fb = b;
                h.post(() -> { if (fb != null && !making[0]) img.setImageBitmap(fb); });
            });
            return;
        }
        work.submit(() -> {
            JSONObject info = Tmdb.listInfo(this, id);
            String bd = info.optString("backdrop_path");
            org.json.JSONArray it = info.optJSONArray("items");
            if ("null".equals(bd)) bd = "";
            if (bd.isEmpty() && it != null) for (int i = 0; i < it.length() && bd.isEmpty(); i++) { bd = it.optJSONObject(i).optString("backdrop_path"); if ("null".equals(bd)) bd = ""; }
            java.io.File ai = new java.io.File(getFilesDir(), "cover_" + id + ".png");
            android.graphics.Bitmap b0 = null;
            android.graphics.Bitmap b = ai.exists() ? android.graphics.BitmapFactory.decodeFile(ai.getPath()) : null;
            if (b == null && bd.isEmpty()) for (JSONObject x : Tmdb.listItems(this, id, 1)) if (bd.isEmpty()) bd = x.optString("backdrop");
            if (b == null && !bd.isEmpty()) b = Img.get(this, bd, "w1280", 1080);
            if (b == null) for (JSONObject x : Tmdb.listItems(this, id, 1)) if (!x.optString("backdrop").isEmpty()) { b = Img.get(this, x.optString("backdrop"), "w1280", 1080); if (b != null) break; }
            android.graphics.Bitmap fb = b;
            h.post(() -> { if (fb != null && !making[0]) img.setImageBitmap(fb); });
        });
    }

    /** «Por ver - WWII» → «WWII»: the list name without the pending prefix. */
    /** The name you gave a list in the app (pencil), else its TMDB name without «Por ver -». */
    static String shown(android.content.Context c, String id, String fallback) {
        String own = Store.s(c, "lname_" + id);
        return own.isEmpty() ? niceName(fallback) : own;
    }

    static String niceName(String n) { return n == null ? "" : n.replaceFirst("(?i)^\\s*por\\s+ver\\s*[-–:·]\\s*", "").trim(); }

    void askPerson() {
        EditText q = new EditText(this);
        q.setHint("Ej: Nolan, Song Kang-ho…");
        q.setTextColor(Ui.FG);
        q.setHintTextColor(Ui.DIM);
        Ui.dialog(this, "Filtrar por actor o director")
                .setView(q)
                .setPositiveButton("Buscar", (d, w) -> work.submit(() -> {
                    List<JSONObject> ppl = Tmdb.searchPeople(this, q.getText().toString().trim());
                    h.post(() -> {
                        if (ppl.isEmpty()) { count.setText("No encontré a esa persona"); return; }
                        String[] names = new String[ppl.size()];
                        for (int i = 0; i < names.length; i++) names[i] = ppl.get(i).optString("name") + "  ·  " + ppl.get(i).optString("known_for_department").replace("Acting", "Actuación").replace("Directing", "Dirección").replace("Writing", "Guion");
                        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                                .setItems(names, (d2, w2) -> pickPerson(ppl.get(w2))).show();
                    });
                }))
                .show();
    }

    void pickPerson(JSONObject pp) {
        count.setText("Filtrando…");
        work.submit(() -> {
            java.util.Set<String> keys = new java.util.HashSet<>();
            try {
                JSONObject cr = Tmdb.get(this, "/person/" + pp.optInt("id") + "/combined_credits");
                for (String k : new String[]{"cast", "crew"}) {
                    org.json.JSONArray a = cr.optJSONArray(k);
                    if (a != null) for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); keys.add(x.optString("media_type") + ":" + x.optInt("id")); }
                }
            } catch (Exception ignored) { }
            h.post(() -> {
                person = pp.optInt("id"); personName = Tmdb.latin(pp.optString("name")) ? pp.optString("name") : Tmdb.latinName(this, person, pp.optString("name"));
                personKeys = keys;
                if (discover()) reload(); else render();
            });
        });
    }

    void reload() {
        String base = getIntent().getStringExtra("path").replaceAll("[&?]sort_by=[^&]*", "").replaceFirst("&with_genres=[^&]*", "").replaceFirst("\\?with_genres=([^&]*)&?", "?").replaceFirst("\\?$", "");
        // documentaries stay documentaries whatever else you filter
        java.util.regex.Matcher gm = java.util.regex.Pattern.compile("with_genres=([^&]*)").matcher(getIntent().getStringExtra("path"));
        String always = gm.find() ? gm.group(1) : "";
        String key = DSORT_KEY[dsort];
        if (key.equals("primary_release_date.desc") && base.contains("/tv")) key = "first_air_date.desc";
        if (key.equals("title.asc") && base.contains("/tv")) key = "name.asc";
        if (!base.contains("?") && base.contains("&")) base = base.replaceFirst("&", "?");
        String path = base + (base.endsWith("?") ? "" : base.contains("?") ? "&" : "?") + "sort_by=" + key + (key.startsWith("vote_average") ? "&vote_count.gte=300" : "")
                + (always.isEmpty() ? genres.isEmpty() ? "" : "&with_genres=" + android.text.TextUtils.join("|", genres) : "&with_genres=" + always + (genres.isEmpty() ? "" : "," + android.text.TextUtils.join(",", genres)))
                + (person > 0 && !base.contains("/tv") ? "&with_people=" + person : "");
        if (!platIds.isEmpty()) path = path.replaceAll("&with_watch_providers=[^&]*", "") + "&with_watch_providers=" + platIds;
        String ask = path, only = platName;
        String type = getIntent().getStringExtra("type");
        count.setText("Cargando…");
        buildSorts();
        work.submit(() -> {
            List<JSONObject> l = Tmdb.pages(this, "grid_" + Integer.toHexString(ask.hashCode()), ask, type, 4);
            if (onPlat()) for (JSONObject x : Logos.mark(l)) try { x.put("plat", only); } catch (Exception ignored) { }
            h.post(() -> { if (isDestroyed()) return; items = l; sort = -1; render(); logos(); });
        });
    }

    boolean passes(JSONObject x) {
        if (person > 0 && !(discover() && !getIntent().getStringExtra("path").contains("/tv")) && !personKeys.contains(Store.key(x))) return false;
        if (!discover() && !genres.isEmpty()) { boolean any = false; for (int g : genres) if (Pick.has(x, g)) any = true; if (!any) return false; }
        if (qField != null) return true;
        switch (filter) {
            case 1: return !Pick.tv(x);
            case 2: return Pick.tv(x);
            case 3: return Pick.has(x, 99);
            case 4: return Pick.has(x, 16);
            default: return true;
        }
    }

    static int runtime(JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        int r = d == null ? 0 : d.optInt("runtime");
        return r <= 0 ? 9999 : r;
    }

    void render() {
        cats();
        List<JSONObject> l = new ArrayList<>();
        boolean search = "search".equals(getIntent().getStringExtra("src"));
        for (JSONObject x : items) if (passes(x) && (!search || "person".equals(x.optString("type")) == peopleTab)) l.add(x);
        switch (sort) {
            case 0: Collections.shuffle(l, new Random(System.currentTimeMillis() / 60000)); break;
            case 1: l.sort(Comparator.comparingDouble((JSONObject x) -> -x.optDouble("tmdbVote", 0))); break;
            case 2: l.sort(Comparator.comparing((JSONObject x) -> x.optString("year")).reversed()); break;
            case 3: l.sort(Comparator.comparing((JSONObject x) -> x.optString("year").isEmpty() ? "9999" : x.optString("year"))); break;
            case 4: l.sort(Comparator.comparingInt(ListActivity::runtime)); break;
            case 5: l.sort(Comparator.comparing((JSONObject x) -> x.optString("title").toLowerCase())); break;
            default: break;
        }
        if (byPlat) {
            java.util.Set<String> mine = Plat.mine(this);
            java.util.Map<JSONObject, String> on = new java.util.IdentityHashMap<>();
            for (JSONObject x : l) { String n = Logos.name(this, x); on.put(x, n.isEmpty() ? "3" : (mine.contains(n) ? "1" : "2") + n); }
            l.sort(Comparator.comparing(on::get));
        }
        if (sorts != null) buildSorts();
        count.setText(search ? (items.isEmpty() ? count.getText() : (peopleTab ? l.size() + (l.size() == 1 ? " persona" : " personas") : Lists.titles(l.size()) + (studio.isEmpty() ? "" : " · " + studio))) : Lists.titles(l.size()) + ("rated".equals(getIntent().getStringExtra("src")) && l.size() == items.size() ? split(l) : "") + (mode > 0 ? " · " + modes()[mode].split("\n")[0] : platName.isEmpty() ? "" : " · " + platName));
        paint(l);
    }

    /** Posters three by three, or one row per title with its details and buttons. */
    boolean rows;

    void paint(List<JSONObject> l) {
        if (qField == null) cols = rows ? 1 : 3;
        grid.removeAllViews();
        grid.setColumnCount(cols);
        int w = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 24) - Ui.dp(this, 10) * (cols - 1)) / cols;
        shownList = l; tileW = w;
        imgsQueueReset();
        moreTiles(36);
    }

    List<JSONObject> shownList = new ArrayList<>();
    int tileW;

    /** Posters are added 36 at a time as you get near the end: big lists open at once. */
    void moreTiles(int n) {
        int from = grid.getChildCount();
        List<JSONObject> l = shownList;
        for (int i = from; i < Math.min(from + n, l.size()); i++) {
            if (qField != null) { grid.addView(result(l.get(i), l), wide()); continue; }
            if (rows) { grid.addView(wideRow(l.get(i), l), wide()); continue; }
            LinearLayout t = Ui.tile(this, imgs, h, l.get(i), tileW, it -> { Ui.ctx = l; Ui.go(this, it); });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = tileW;
            lp.setMargins(i % cols == 0 ? 0 : Ui.dp(this, 10), 0, 0, Ui.dp(this, 14));
            grid.addView(t, lp);
        }
    }

    /** « · 900 películas y 50 series», to compare with Cinematics. */
    static String split(List<JSONObject> l) {
        int tv = 0;
        for (JSONObject x : l) if (Pick.tv(x)) tv++;
        return " · " + (l.size() - tv) + " películas y " + tv + " series";
    }

    boolean isList() { String s = getIntent().getStringExtra("src"); return "list".equals(s) || "smart".equals(s); }

    /** Search box with posters: tap to add, tap again to undo. Stays open so you can add several. */
    void addTitles() {
        String id = getIntent().getStringExtra("path");
        java.util.Set<String> in = new java.util.HashSet<>(), added = new java.util.HashSet<>();
        for (JSONObject x : items) in.add(Store.key(x));
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        EditText q = new EditText(this);
        q.setHint("Busca una película o serie");
        q.setTextColor(Ui.FG);
        q.setHintTextColor(Ui.DIM);
        q.setSingleLine(true);
        q.setBackground(Ui.outline(this, 22));
        q.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 48), 0);
        // the wait shows inside the box itself
        android.widget.FrameLayout qf = new android.widget.FrameLayout(this);
        qf.addView(q, new android.widget.FrameLayout.LayoutParams(-1, -1));
        android.widget.ProgressBar wait = new android.widget.ProgressBar(this);
        wait.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        wait.setVisibility(View.INVISIBLE);
        android.widget.FrameLayout.LayoutParams wl = new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        wl.rightMargin = Ui.dp(this, 16);
        qf.addView(wait, wl);
        f.addView(qf, new LinearLayout.LayoutParams(-1, Ui.dp(this, 46)));
        TextView info = Ui.text(this, "", 12, Ui.SOFT);
        info.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        f.addView(info);
        ScrollView sv = new ScrollView(this);
        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        sv.addView(g);
        f.addView(sv, new LinearLayout.LayoutParams(-1, Ui.dp(this, 330)));
        boolean[] changed = {false};
        int[] turn = {0};
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable e) {
                int my = ++turn[0];
                String t = e.toString().trim();
                h.postDelayed(() -> {
                    if (my != turn[0] || isDestroyed()) return;
                    if (t.length() < 2) { g.removeAllViews(); wait.setVisibility(View.INVISIBLE); return; }
                    info.setText("");
                    wait.setVisibility(View.VISIBLE);
                    work.submit(() -> {
                        List<JSONObject> r = Tmdb.searchAll(ListActivity.this, t);
                        if (Studio.known(t)) r = Studio.first(Studio.titles(ListActivity.this, t), r);
                        List<JSONObject> found = r;
                        found.removeIf(x -> "person".equals(x.optString("type")));
                        h.post(() -> {
                            if (my != turn[0] || isDestroyed()) return;
                            wait.setVisibility(View.INVISIBLE);
                            info.setText(found.isEmpty() ? "No encontré nada con ese nombre." : "");
                            g.removeAllViews();
                            int w = (f.getWidth() - Ui.dp(ListActivity.this, 40 + 16)) / 3;
                            for (int i = 0; i < Math.min(30, found.size()); i++) {
                                JSONObject it = found.get(i);
                                LinearLayout[] col = {null};
                                col[0] = Ui.tile(ListActivity.this, imgs, h, it, w, x -> toggleIn(id, it, col[0], in, added, info, changed));
                                col[0].setOnLongClickListener(null);
                                col[0].setLongClickable(false);
                                if (Pick.tv(it)) ((TextView) col[0].getChildAt(2)).setText(it.optString("year") + " · serie");
                                Lists.tick(ListActivity.this, col[0], in.contains(Store.key(it)));
                                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                                lp.width = w;
                                lp.setMargins(i % 3 == 0 ? 0 : Ui.dp(ListActivity.this, 8), 0, 0, Ui.dp(ListActivity.this, 12));
                                g.addView(col[0], lp);
                            }
                        });
                    });
                }, 350);
            }
        });
        android.app.AlertDialog d = Ui.dialog(this, "Agregar").setView(f).setPositiveButton("Listo", null).show();
        d.setOnDismissListener(x -> { turn[0]++; if (changed[0]) reloadList(); });
        q.requestFocus();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    void toggleIn(String id, JSONObject it, LinearLayout col, java.util.Set<String> in, java.util.Set<String> added, TextView info, boolean[] changed) {
        String k = Store.key(it), t = it.optString("title");
        boolean put = !in.contains(k);
        // only what you add by hand can be undone here; the rest is just «already there»
        if (!put && !added.contains(k) && !Extras.has(this, id, it)) { info.setText("«" + t + "» ya está en la lista."); return; }
        col.setEnabled(false);
        work.submit(() -> {
            String err = null;
            try { if (put) Tmdb.addToList(this, id, it); else Tmdb.removeFromList(this, id, it); } catch (Exception e) { err = e.getMessage(); }
            String fe = err;
            h.post(() -> {
                col.setEnabled(true);
                if (fe != null) { info.setText("No se pudo: " + fe); return; }
                if (put) { in.add(k); added.add(k); } else { in.remove(k); added.remove(k); }
                changed[0] = true;
                Lists.tick(this, col, put);
                info.setText(put && Pick.tv(it) && !Smart.is(id) && !V4.on(this) ? "«" + t + "» queda solo en esta app: conecta las series en Perfil → Cuenta para que salga en TMDB." : "");
            });
        });
    }

    void reloadList() {
        Store.put(this, "home_built", "");
        work.submit(() -> { List<JSONObject> l = load(getIntent().getStringExtra("src")); h.post(() -> { items = l; render(); }); });
    }

    /** Images still queued for a list that's no longer shown are dropped. */
    void imgsQueueReset() {
        if (imgs instanceof java.util.concurrent.ThreadPoolExecutor) ((java.util.concurrent.ThreadPoolExecutor) imgs).getQueue().clear();
    }
}
