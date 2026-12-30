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
public class ListActivity extends Base {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Ui.pool(2), imgs = Ui.pool(4), finds = Ui.pool(3);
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
    WatchFilters watch;
    LinearLayout sorts, loneFilter;
    int cols = 3; TextView sortLabel; EditText qField;
    List<JSONObject> items = new ArrayList<>();
    int sort = 0;
    volatile int gen = 0;
    static final String[] SORTS = {"Aleatorio", "Mejor nota", "Más nuevas", "Más antiguas", "Más cortas", "A–Z"};

    static Intent of(Context c, String title, String src, String path, String type) {
        return new Intent(c, ListActivity.class).putExtra("title", title).putExtra("src", src).putExtra("path", path).putExtra("type", type);
    }

    /** Everything someone took part in. role: 0 all, 1 acted, 2 directed, 3 the rest. */
    static Intent person(Context c, int id, String name, int role) { return of(c, name, "credits", String.valueOf(id), "").putExtra("role", role); }

    static final String[] ROLES = {"Todo", "Actuó", "Dirigió", "Otros"};
    static final String ROLE_KEY = " ado";
    int role;
    boolean failed;

    boolean credits() { return "credits".equals(getIntent().getStringExtra("src")); }

    /** How the cards look; each place (lists, search, people) remembers its own. */
    static final int DETAILS = 3, SCENES = 4;
    /** Their numbers are the ones already saved on the phones (1 and 2 were the big and the tiny posters, no longer there). */
    static final int[] STYLE_IDS = {0, DETAILS, SCENES};
    static final String[] STYLES = {"Carteles", "Con detalles", "Escenas"};

    /** Which of STYLE_IDS a saved number is; posters if it no longer exists. */
    static int styleAt(int id) { for (int i = 0; i < STYLE_IDS.length; i++) if (STYLE_IDS[i] == id) return i; return 0; }

    int style = 0;

    static int styleIcon(int s) { return s == DETAILS ? R.drawable.ic_list : s == SCENES ? R.drawable.ic_image : R.drawable.ic_grid; }

    void setStyle(int s) { style = s; rows = s == DETAILS; viewBtn.setImageResource(styleIcon(s)); viewBtn.setContentDescription("Estilo de las tarjetas: " + STYLES[styleAt(s)]); }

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
            q.setTextSize(Ui.sp(16));
            q.setSingleLine(true);
            q.setBackground(Ui.outline(this, 22));
            q.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 46), 0);
            android.widget.FrameLayout qf = new android.widget.FrameLayout(this);
            qf.addView(q, new android.widget.FrameLayout.LayoutParams(-1, -1));
            // only while there's something to erase
            ImageView wipe = icon(R.drawable.ic_close, false, v -> { q.setText(""); typeNow(); });
            wipe.setContentDescription("Borrar lo escrito");
            wipe.setColorFilter(Ui.SOFT);
            int wp = Ui.dp(this, 13);
            wipe.setPadding(wp, wp, wp, wp);
            wipe.setVisibility(View.GONE);
            qf.addView(wipe, new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44), Gravity.END));
            bar.addView(qf, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
            ImageView ph = icon(R.drawable.ic_photo, false, v -> photo());
            ph.setContentDescription("Buscar con una foto");
            ph.setColorFilter(Ui.SOFT);
            ph.setBackground(Ui.outline(this, 22));
            ((LinearLayout.LayoutParams) ph.getLayoutParams()).leftMargin = Ui.dp(this, 10);
            bar.addView(ph);
            q.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
                public void onTextChanged(CharSequence s, int a, int c, int d) { }
                public void afterTextChanged(Editable s) {
                    wipe.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                    int my = ++gen;
                    String t = s.toString().trim();
                    boolean had = suggest(t);
                    h.postDelayed(() -> { if (my == gen) runSearch(t, my); }, had && Suggest.ASKED.containsKey(t.toLowerCase(java.util.Locale.ROOT)) ? 0 : 160);
                }
            });
            q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            q.setOnEditorActionListener((v, i, e) -> { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(q.getWindowToken(), 0); return true; });
            if (getIntent().getBooleanExtra("photo", false) && b == null) { getIntent().removeExtra("photo"); photo(); }
            else if (getIntent().hasExtra("q")) { q.setText(getIntent().getStringExtra("q")); q.setSelection(q.length()); }
            else typeNow();
        } else {
            TextView t = Ui.bold(this, "list".equals(src) ? "" : getIntent().getStringExtra("title"), 22);
            t.setPadding(Ui.dp(this, 6), 0, 0, 0);
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (search) new Thread(() -> Suggest.load(getApplicationContext())).start();
        role = getIntent().getIntExtra("role", 0);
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
        if (search) {
            kindPills = new Pills(this);
            kindPills.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, 0);
            box.addView(kindPills);
            drawKinds();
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
        if (!"people".equals(src)) {
            // the search remembers its own way of showing, posters to begin with
            String keep = search ? "search_rows" : "view_rows";
            String own = credits() ? "style_people" : search ? "style_search" : "style_lists";
            ImageView vw = viewBtn = icon(R.drawable.ic_grid, false, null);
            vw.setColorFilter(Ui.SOFT);
            // before there were only two: posters and details
            setStyle(STYLE_IDS[styleAt(Pick.ipref(this, own, !credits() && "1".equals(Store.s(this, keep)) ? DETAILS : 0))]);
            vw.setOnClickListener(v -> Ui.dialog(this, "Estilo de las tarjetas").setSingleChoiceItems(STYLES, styleAt(style), (d, k) -> {
                d.dismiss();
                int w = STYLE_IDS[k];
                if (w == style) return;
                Store.put(this, own, String.valueOf(w));
                setStyle(w);
                paint(shownList);
            }).show());
            crow.addView(vw, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        }
        loneFilter = new LinearLayout(this);
        crow.addView(loneFilter);
        box.addView(crow);
        if ("mine".equals(src)) {
            watch=new WatchFilters(this,box);
            sortLabel.setMinHeight(Ui.dp(this,48));
            sortLabel.setMaxWidth(Ui.dp(this,163));
            sortLabel.setGravity(Gravity.CENTER);
        }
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
            h.post(() -> { if (isDestroyed()) return; items = l; sort = -1; render(); if (failed) count.setText("No se pudo cargar. Revisa tu internet."); logos(); });
        });
        else idle();
    }

    /** Cursor and keyboard ready in the search box. */
    void typeNow() {
        qField.requestFocus();
        h.postDelayed(() -> { if (!isDestroyed()) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(qField, 0); }, 200);
    }

    /** What the search shows: one of these at a time. */
    static final String[] KINDS = {"Todo", "Películas", "Series", "Documentales", "Personas", "Listas"};
    static final int PEOPLE = 4, LISTS = 5;
    Pills kindPills;
    ImageView viewBtn;
    int kind = 0;
    boolean idling;
    List<JSONObject> lists = new ArrayList<>();
    String listsFor;

    void drawKinds() { if (kindPills != null) kindPills.set(KINDS, kind, k -> { kind = k; ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(qField.getWindowToken(), 0); if (k == LISTS) popLists(); else if (idling) week(); else render(); }); }

    /** Other people's lists: the best known, or the ones about what's typed. */
    void popLists() {
        clearYearAction();
        String q = qField.getText().toString().trim(), t = q.length() < 2 ? "" : q;
        if (t.equals(listsFor)) { render(); return; }
        listsFor = t;
        lists = new ArrayList<>();
        grid.removeAllViews();
        count.setText("Buscando listas…");
        work.submit(() -> {
            List<JSONObject> l = Pop.find(this, t);
            h.post(() -> { if (isDestroyed() || !t.equals(listsFor)) return; lists = l; if (l.isEmpty()) listsFor = null; if (kind == LISTS) { render(); if (l.isEmpty()) count.setText(t.isEmpty() ? "No se pudieron traer las listas" : "No hay listas con ese nombre"); } });
        });
    }

    /** One list: its name and how many it has on the left, three of its posters fanned on the right. */
    View listCard(JSONObject x) {
        boolean saga = x.optBoolean("saga");
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 18)));
        c.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 6), 0);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView n = Ui.bold(this, x.optString("name"), 16);
        n.setMaxLines(3);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n);
        TextView m = Ui.text(this, saga ? "Saga completa" : Lists.titles(x.optInt("count")), 13, Ui.DIM);
        m.setPadding(0, Ui.dp(this, 4), 0, 0);
        t.addView(m);
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.FrameLayout fan = new android.widget.FrameLayout(this);
        fan.setClipChildren(false);
        ImageView[] iv = new ImageView[3];
        for (int i = 0; i < 3; i++) {
            iv[i] = new ImageView(this);
            iv[i].setScaleType(ImageView.ScaleType.CENTER_CROP);
            android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.HOLE, Ui.dp(this, 8));
            iv[i].setBackground(bg);
            iv[i].setClipToOutline(true);
            iv[i].setElevation(Ui.dp(this, 3 - i));
            iv[i].setRotation(new float[]{-6, 0, 6}[i]);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 90), Gravity.CENTER_VERTICAL);
            lp.leftMargin = Ui.dp(this, 8 + i * 34);
            fan.addView(iv[i], lp);
        }
        c.addView(fan, new LinearLayout.LayoutParams(Ui.dp(this, 146), Ui.dp(this, 122)));
        c.setOnClickListener(v -> { startActivity(of(this, x.optString("name"), "pop", x.optString("id"), saga ? "saga" : "")); });
        imgs.submit(() -> {
            java.io.File f = new java.io.File(getCacheDir(), "popc_" + (saga ? "s" : "") + x.optString("id") + ".json");
            List<JSONObject> l = f.exists() ? Smart.saved(f) : new ArrayList<>();
            if (l.isEmpty()) {
                for (JSONObject y : saga ? Pop.titles(this, x.optString("id"), true) : Tmdb.listItems(this, x.optString("id"), 1)) if (!y.optString("poster").isEmpty() && l.size() < 3) l.add(y);
                if (!l.isEmpty()) Store.write(f, new org.json.JSONArray(l).toString());
            }
            for (int i = 0; i < Math.min(3, l.size()); i++) {
                android.graphics.Bitmap b = Img.get(this, l.get(i).optString("poster"), "w185", Ui.dp(this, 60));
                int k = i;
                h.post(() -> { if (b != null) iv[k].setImageBitmap(b); });
            }
        });
        return c;
    }

    /** Nothing typed yet: your last search, then what people are watching this week. */
    private void clearYearAction() {
        count.setOnClickListener(null);
        count.setClickable(false);
        count.setMinimumHeight(0);
        count.setTextColor(Ui.SOFT);
    }

    void idle() {
        clearYearAction();
        int my = ++gen;
        idling = true;
        items = new ArrayList<>();
        studio = "";
        grid.removeAllViews();
        count.setText("");
        drawKinds();
        if (kind == LISTS) popLists(); else week();
    }

    final java.util.Map<Integer, List<JSONObject>> weekly = new java.util.HashMap<>();

    /** What's popular this week of the kind you're looking at. */
    void week() {
        int my = gen, k = kind;
        List<JSONObject> had = weekly.get(k);
        if (had != null) { items = had; render(); return; }
        items = new ArrayList<>();
        grid.removeAllViews();
        count.setText("Cargando…");
        work.submit(() -> {
            List<JSONObject> l;
            String since = java.time.LocalDate.now().minusYears(2).toString();
            if (k == 1) l = Tmdb.pages(this, "week_m", "/trending/movie/week", "movie", 3);
            else if (k == 2) l = Tmdb.pages(this, "week_t", "/trending/tv/week", "tv", 3);
            else if (k == 3) l = HomeActivity.mix(java.util.Arrays.asList(Tmdb.pages(this, "week_docm", "/discover/movie?with_genres=99&sort_by=popularity.desc&vote_count.gte=3&primary_release_date.gte=" + since, "movie", 2), Tmdb.pages(this, "week_doct", "/discover/tv?with_genres=99&sort_by=popularity.desc&vote_count.gte=3&first_air_date.gte=" + since, "tv", 2)));
            else if (k == PEOPLE) { l = Tmdb.people(this, "/trending/person/week"); l.addAll(Tmdb.people(this, "/trending/person/week?page=2")); l.removeIf(x -> !Tmdb.latin(x.optString("title"))); }
            else l = Tmdb.popular(this);
            h.post(() -> {
                if (isDestroyed()) return;
                if (!l.isEmpty()) weekly.put(k, l);
                if (my != gen || k != kind || !idling) return;
                items = l;
                sort = -1;
                render();
            });
        });
    }

    /** Like Cinematics: poster, year, name, genres, both scores, heart, eye and ⋮, and a faint line below. */
    View wideRow(JSONObject it, List<JSONObject> all) {
        String k = Store.key(it);
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, 6)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 126)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), 0, 0, 0);
        LinearLayout top = new LinearLayout(this);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(0, Ui.dp(this, 2), 0, 0);
        txt.addView(Ui.text(this, it.optString("year") + (Pick.tv(it) ? " · Serie" : "") + (onPlat() && !Logos.name(this, it).isEmpty() ? " · " + Logos.name(this, it) : ""), 13, Ui.DIM));
        TextView t = Ui.text(this, it.optString("title"), 17, Ui.FG);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txt.addView(t);
        top.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView dots = Ui.bold(this, "⋮", 22);
        dots.setGravity(Gravity.CENTER);
        dots.setContentDescription("Más opciones");
        dots.setOnClickListener(v -> more(it));
        top.addView(dots, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        col.addView(top);
        TextView g = Ui.text(this, it.has("because") ? "Porque te gustó " + it.optString("because") : credits() && !it.optString("role").isEmpty() ? it.optString("role") : android.text.TextUtils.join(", ", Pick.genres(it)), 14, Ui.DIM);
        g.setMaxLines(1);
        g.setEllipsize(android.text.TextUtils.TruncateAt.END);
        g.setPadding(0, Ui.dp(this, 4), 0, 0);
        col.addView(g);
        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout low = new LinearLayout(this);
        low.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark = Ui.text(this, "TM\nDB", 8, Ui.LIVE);
        mark.setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL));
        mark.setIncludeFontPadding(false);
        mark.setLineSpacing(0, 0.95f);
        mark.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable edge = Ui.round(0, Ui.dp(this, 5));
        edge.setStroke(Ui.dp(this, 1.6f), Ui.LIVE);
        mark.setBackground(edge);
        low.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 25), Ui.dp(this, 25)));
        TextView n = Ui.text(this, it.optDouble("tmdbVote", 0) > 0 ? Ui.num(it.optDouble("tmdbVote")) : "–", 15, Ui.FG);
        n.setPadding(Ui.dp(this, 7), 0, Ui.dp(this, 14), 0);
        low.addView(n);
        Double mine = it.has("mine") ? Double.valueOf(it.optDouble("mine")) : Ui.MINE.get(k);
        boolean none = mine == null || mine <= 0;
        LinearLayout me = new LinearLayout(this);
        me.setGravity(Gravity.CENTER_VERTICAL);
        TextView star = Ui.text(this, "★", 21, none ? Ui.LIVE : Ui.GOLD);
        star.setIncludeFontPadding(false);
        me.addView(star);
        TextView own = Ui.text(this, none ? "–" : Ui.num(mine), 15, none ? Ui.DIM : Ui.FG);
        own.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 8), 0);
        me.addView(own);
        me.setContentDescription("Tu nota");
        me.setOnClickListener(v -> rate(it));
        low.addView(me, new LinearLayout.LayoutParams(-2, Ui.dp(this, 40)));
        low.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        toggle(low, it, true);
        toggle(low, it, false);
        col.addView(low);
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        col.setMinimumHeight(Ui.dp(this, 126));
        r.setOnClickListener(v -> { if (Ui.sel != null && Ui.sel.active()) { Ui.sel.toggle(r, it); return; } Ui.lastTap = iv; Ui.ctx = all; Ui.go(this, it); });
        r.setOnLongClickListener(v -> { if (Ui.sel == null) return false; Ui.sel.toggle(r, it); return true; });
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w342", Ui.dp(this, 84)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        LinearLayout whole = new LinearLayout(this);
        whole.setOrientation(LinearLayout.VERTICAL);
        whole.addView(r);
        whole.addView(Ui.rule(this, 0));
        return whole;
    }

    /** The heart (favourites) and the eye (watchlist): lit if it's there; a tap changes it. */
    void toggle(LinearLayout row, JSONObject it, boolean fav) {
        String k = Store.key(it);
        java.util.Set<String> in = fav ? Ui.FAVS : Ui.WATCH;
        ImageView b = new ImageView(this);
        b.setImageResource(fav ? R.drawable.ic_heart : R.drawable.ic_eye);
        b.setContentDescription(fav ? "Favoritos" : "Watchlist");
        int p = Ui.dp(this, 8);
        b.setPadding(p, p, p, p);
        Runnable draw = () -> b.setColorFilter(in.contains(k) ? Ui.LIVE : Ui.GREY);
        draw.run();
        b.setOnClickListener(v -> {
            b.setAlpha(0.4f);
            Notice.mark(this, it, fav, !in.contains(k), () -> { b.setAlpha(1f); draw.run(); });
        });
        row.addView(b, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
    }

    void rate(JSONObject it) {
        Double now = Ui.MINE.get(Store.key(it));
        boolean wasSeen = Ui.seen(it);
        RateSheet.show(this, it.optString("title"), now == null ? it.optDouble("mine", 0) : now, score -> MainActivity.WRITES.submit(() -> {
            String p = Tmdb.markSeen(this, it, score);
            h.post(() -> {
                if (isDestroyed()) return;
                String message = p.isEmpty() ? (score > 0 ? "Agregada a Visto con " + RateSheet.num(score) : "Agregada a Visto") : "Guardada en Visto, pero falló: " + p;
                if (!wasSeen) Notice.show(this, it, message, "Deshacer", (Runnable) () -> unmark(it, true));
                else Notice.show(this, it, message, "Cambiar nota", (Runnable) () -> rate(it));
                again();
            });
            CineWidget.refresh(this);
        }), () -> unmark(it, false), Ui.seen(it) ? () -> unmark(it, true) : null);
    }

    int marks;

    /** The marks again, without losing your place. */
    private void again() {
        marks = Ui.changes;
        if (qField != null && kind == LISTS) return;
        if (!rows) { Ui.redecorate(grid); return; }
        int n = grid.getChildCount();
        grid.removeAllViews();
        moreTiles(n);
    }

    final Runnable redraw = this::again;

    @Override protected void onPause() { super.onPause(); if (Ui.live == redraw) Ui.live = null; }

    private void unmark(JSONObject it, boolean seen) {
        MainActivity.WRITES.submit(() -> {
            String m = seen ? "Quitada de Visto" : "Nota eliminada; sigue en Visto";
            try { if (seen) Tmdb.unsee(this, it); else { Ui.SEEN.add(Store.key(it)); Tmdb.unrate(this, it); } } catch (Exception e) { m = "No se pudo: " + e.getMessage(); }
            String fm = m;
            h.post(() -> { if (isDestroyed()) return; Notice.show(this, it, fm); again(); });
            CineWidget.refresh(this);
        });
    }

    void more(JSONObject it) {
        String id = getIntent().getStringExtra("path");
        List<JSONObject> one = java.util.Collections.singletonList(it);
        List<String> t = new ArrayList<>();
        List<Runnable> go = new ArrayList<>();
        t.add(Ui.seen(it) ? "Vista: cambiar la nota" : "Ya la vi, calificar"); go.add(() -> rate(it));
        boolean w8 = Ui.WATCH.contains(Store.key(it));
        t.add(w8 ? "Quitar de la Watchlist" : "Añadir a la Watchlist"); go.add(() -> Notice.mark(this, it, false, !w8, this::again));
        t.add("Avisarme…"); go.add(() -> Remind.ask(this, one));
        t.add("Añadir a una lista"); go.add(() -> Lists.add(this, it));
        if (isList()) {
            t.add("Mover a otra lista"); go.add(() -> Lists.pick(this, "Mover a…", new java.util.HashSet<>(java.util.Arrays.asList(id)), l -> Lists.run(this, one, id, l, true, this::reloadList)));
            t.add("Quitar de esta lista"); go.add(() -> work.submit(() -> {
                try {
                    Tmdb.removeFromList(this, id, it);
                    h.post(() -> { reloadList(); Notice.show(this, it, "Quitada de esta lista", "Deshacer", (Runnable) () -> work.submit(() -> { try { Tmdb.addToList(this, id, it); h.post(this::reloadList); } catch (Exception e) { h.post(() -> Remind.toast(this, "No se pudo: " + e.getMessage())); } })); });
                } catch (Exception e) { h.post(() -> Remind.toast(this, "No se pudo: " + e.getMessage())); }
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

    /** Someone in the search: small photo, name and what they do. */
    View result(JSONObject it, List<JSONObject> all) {
        boolean person = "person".equals(it.optString("type"));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, person ? 24 : 6)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, person ? 48 : 72)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 10), 0);
        TextView t = Ui.bold(this, it.optString("title"), 15);
        t.setMaxLines(2);
        col.addView(t);
        String kind = person ? it.optString("year").isEmpty() ? "Persona" : it.optString("year") : Pick.tv(it) ? "Serie" : "Película";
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
            if (it.optDouble("tmdbVote", 0) > 0) r.addView(Ui.chip(this, Ui.num(it.optDouble("tmdbVote")), Ui.GREEN));
        }
        r.setOnClickListener(v -> {
            if (Ui.sel != null && Ui.sel.active() && !person) { Ui.sel.toggle(r, it); return; }
            Ui.lastTap = iv;
            Ui.ctx = all;
            Ui.go(this, it);
        });
        if (!person) r.setOnLongClickListener(v -> { if (Ui.sel == null) return false; Ui.sel.toggle(r, it); return true; });
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w185", Ui.dp(this, 48)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        return r;
    }

    @Override protected void onResume() { super.onResume(); Ui.live = redraw; if (marks != Ui.changes) again(); Ui.sel = new Selection(this, root); if (isList()) { Ui.sel.list = getIntent().getStringExtra("path"); Ui.sel.after = this::reloadList; } }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); finds.shutdownNow(); super.onDestroy(); }

    List<JSONObject> load(String src) {
        String path = getIntent().getStringExtra("path"), type = getIntent().getStringExtra("type");
        switch (src) {
            case "mine": return Tmdb.toWatch(this,watch.ordered);
            case "credits":
                try { return People.credits(People.creditsOf(this, Integer.parseInt(path))); }
                catch (Exception e) { failed = true; return new ArrayList<>(); }
            case "pop": return Pop.titles(this, path, "saga".equals(type));
            case "people": return Tmdb.people(this, path);
            case "acct": return Tmdb.account(this, path);
            case "rated": return Tmdb.watched(this, false);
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

    /** With every letter, before asking anyone: what this phone already knows by that name. True if there's something. */
    private boolean suggest(String q) {
        if (q.length() < 2 || kind == LISTS || kind == PEOPLE) return false;
        long t0 = android.os.SystemClock.elapsedRealtime();
        List<JSONObject> l = Suggest.now(q, 18);
        Pace.put(this, "hint", android.os.SystemClock.elapsedRealtime() - t0);
        if (l.isEmpty()) return false;
        idling = false;
        studio = "";
        drawKinds();
        found(l);
        return true;
    }

    /** Draws only if it isn't what's already there. */
    private void found(List<JSONObject> l) {
        StringBuilder k = new StringBuilder().append(kind).append(style).append(qField == null ? "" : qField.getText().toString());
        for (JSONObject x : l) k.append(' ').append(x.optString("type")).append(x.optInt("id"));
        boolean same = k.toString().equals(onScreen) && items.size() == l.size() && grid.getChildCount() > 0;
        onScreen = k.toString();
        if (same) { items = l; return; }
        items = l;
        sort = -1;
        render();
    }

    private String onScreen = "";

    void runSearch(String q, int my) {
        if (q.length() < 2) { onScreen = ""; idle(); return; }
        boolean before = !idling && !items.isEmpty();
        idling = false;
        // with something already on screen, it stays until the rest arrives
        if (kind == LISTS) popLists(); else if (!before) count.setText("Buscando…");
        finds.submit(() -> {
            if (my != gen) return;
            boolean known = Studio.known(q);
            boolean asked = !Suggest.ASKED.containsKey(q.toLowerCase(java.util.Locale.ROOT));
            long t0 = android.os.SystemClock.elapsedRealtime();
            List<JSONObject> world = Tmdb.searchAll(this, q), out = new ArrayList<>(world);
            if (asked && !world.isEmpty()) Pace.put(this, "find", android.os.SystemClock.elapsedRealtime() - t0);
            if (my != gen) return;
            if (new Suggest.Query(q).dated()) {
                java.util.Set<String> keys = new java.util.HashSet<>();
                for (JSONObject x : world) keys.add(Store.key(x));
                for (JSONObject x : Suggest.now(q, 24)) if (keys.add(Store.key(x))) out.add(x);
                List<JSONObject> ranked = Suggest.sort(out, q);
                h.post(() -> answer(my, ranked, false, ""));
                return;
            }
            // smart: if what you typed is a person's name (and not a title), show people
            String qn = Suggest.plain(q);
            boolean title = false, person = false, anyTitle = false;
            for (JSONObject x : out) {
                int t = Suggest.tier(Suggest.plain(x.optString("title")), qn);
                if ("person".equals(x.optString("type"))) { if (t == 6 || t == 5 && qn.length() >= 4) person = true; }
                else { anyTitle = true; if (t == 6 || Suggest.plain(x.optString("title")).startsWith(qn + " ")) title = true; }
            }
            if (Suggest.surname(world, qn)) { person = true; title = false; }
            // your own titles found by something else (who directed them, a subject), and what's known here when TMDB doesn't understand a slip
            java.util.Set<String> had = new java.util.HashSet<>();
            for (JSONObject x : out) had.add(Store.key(x));
            int at = 0;
            while (at < out.size() && !"person".equals(out.get(at).optString("type"))) at++;
            List<JSONObject> more = new ArrayList<>();
            for (JSONObject x : Suggest.now(q, 12)) if (had.add(Store.key(x))) more.add(x);
            for (JSONObject x : Store.list(this)) if (more.size() < 24 && Pick.matches(x, q) && had.add(Store.key(x))) more.add(x);
            out.addAll(at, more);
            boolean persons = !known && (person && !title || !anyTitle && more.isEmpty() && !out.isEmpty()), hit = title, who = person;
            h.post(() -> answer(my, out, persons, ""));
            // a studio: its films first; a lesser-known one, after the titles
            if (!known && (hit || q.length() < 4)) return;
            List<JSONObject> made = Studio.titles(this, q);
            if (made.isEmpty() || my != gen) return;
            List<JSONObject> all = known ? Studio.first(made, out) : Studio.first(out, made);
            h.post(() -> answer(my, all, persons && who, made.size() + " de " + q));
        });
    }

    private void answer(int my, List<JSONObject> l, boolean persons, String who) {
        if (my != gen || isDestroyed()) return;
        studio = who;
        if (persons && kind == 0) kind = PEOPLE; else if (!persons && kind == PEOPLE) kind = 0;
        drawKinds();
        if (kind != LISTS) { found(l); if (l.isEmpty()) render(); }
    }

    void buildSorts() {
        int[] cats = cats();
        if (sorts != null) kindsBar(cats);
        if (loneFilter != null) loneFilter.removeAllViews();
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        boolean active = !genres.isEmpty() || person > 0 || !platName.isEmpty() || mode > 0 || credits() && filter > 0 || qField == null && !Store.s(this, catKey()).isEmpty();
        ImageView fi = icon(R.drawable.ic_filter, active, v -> filterSheet());
        fi.setContentDescription("Filtrar");
        tools.addView(fi);
        // the filter is always in the same place: the count's line
        if (loneFilter != null) loneFilter.addView(tools, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        if (sortLabel != null) sortLabel.setText((watch != null ? watch.label() : byPlat ? "Plataforma" : discover() ? DSORT[dsort] : sort < 0 ? first() : SORTS[sort]) + "  ↓");
    }

    Pills kindTabs;

    /** Kinds are icons that open when chosen; tabs with a name of their own («En Colombia») stay as text. */
    void kindsBar(int[] cats) {
        if (credits()) { rolesBar(); return; }
        String[] ts = tabs();
        boolean one = ts == null && cats.length == 1;
        ((View) sorts.getParent()).setVisibility(one ? View.GONE : View.VISIBLE);
        if (one) return;
        String[] names = new String[ts != null ? ts.length : cats.length];
        int on = getIntent().getIntExtra("tab", 0);
        boolean kinds = true;
        for (int i = 0; i < names.length; i++) {
            names[i] = ts != null ? ts[i].split("\n")[0] : FILTERS[cats[i]];
            if (ts == null && cats[i] == filter) on = i;
            if (!java.util.Arrays.asList(FILTERS).contains(names[i])) kinds = false;
        }
        if (kinds) {
            if (kindTabs == null) { sorts.removeAllViews(); kindTabs = new Pills(this); sorts.addView(kindTabs); }
            kindTabs.setVisibility(ts == null && items.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            kindTabs.set(names, on, k -> { if (ts != null) tab(k); else { filter = cats[k]; render(); } });
            return;
        }
        sorts.removeAllViews();
        sorts.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.setBackground(Ui.outline(this, 24));
        for (int i = 0; i < names.length; i++) { int k = i; segItem(seg, names[i], i == on, () -> tab(k)); }
        sorts.addView(seg, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
    }

    /** For a person: what they did in each title, only the ones they have. */
    void rolesBar() {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < ROLES.length; i++) if (i == 0 || People.did(items, ROLE_KEY.substring(i, i + 1)) > 0) l.add(i);
        // one kind of work was asked for: nothing to choose here
        ((View) sorts.getParent()).setVisibility(l.size() < 3 || getIntent().hasExtra("work") ? View.GONE : View.VISIBLE);
        if (!l.contains(role) && !items.isEmpty()) role = 0;
        sorts.removeAllViews();
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.setBackground(Ui.outline(this, 24));
        for (int i : l) segItem(seg, ROLES[i], i == role, () -> { if (role != i) { role = i; render(); } });
        sorts.addView(seg, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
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
        if (credits()) return new int[]{0, 1, 2, 3, 4};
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
        if (on) { t.setBackground(Ui.round(Ui.PICKED, Ui.dp(this, 19))); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); }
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
        kind = 0;
        idling = false;
        drawKinds();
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

    /** What no order at all means here: the best match, or the last you added. */
    String first() { if (credits()) return "Más conocidas"; String q = String.valueOf(getIntent().getStringExtra("src")); return q.matches("mine|rated|acct") ? "Recientes" : "Relevancia"; }

    static String[] withRelevance(String first) {
        String[] o = new String[SORTS.length + 1];
        o[0] = first;
        System.arraycopy(SORTS, 0, o, 1, SORTS.length);
        return o;
    }

    void askSort() {
        if (watch!=null) { watch.choose(); return; }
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
        else if (credits()) {
            // how long they last isn't known here
            int[] by = {-1, 1, 2, 3, 5, 0};
            Ui.dialog(this, "Ordenar por").setItems(new String[]{"Más conocidas", SORTS[1], SORTS[2], SORTS[3], SORTS[5], SORTS[0]}, (d, w) -> { sort = by[w]; render(); }).show();
        }
        else Ui.dialog(this, "Ordenar por").setItems(withRelevance(first()), (d, w) -> { sort = w - 1; render(); }).show();
    }

    void filterSheet() {
        List<String> opts = new ArrayList<>();
        if (credits()) opts.add("Ver: " + FILTERS[filter]);
        else if (tabs() == null && qField == null) opts.add("Categorías");
        if (modes() != null) opts.add("Mostrar: " + modes()[mode].split("\n")[0]);
        if (onPlat()) opts.add(platName.isEmpty() ? "Plataforma" : "Quitar plataforma: " + platName);
        opts.add("Géneros" + (genres.isEmpty() ? "" : " · " + genres.size()));
        opts.add(person > 0 ? "Quitar filtro: " + personName : "Actor o director");
        if (!genres.isEmpty() || person > 0 || !platName.isEmpty() || credits() && filter > 0) opts.add("Limpiar todo");
        Ui.dialog(this, "Filtrar")
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    String o = opts.get(w);
                    if (o.equals("Categorías")) askCats();
                    else if (o.startsWith("Ver: ")) Ui.dialog(this, "¿Qué quieres ver aquí?").setSingleChoiceItems(FILTERS, filter, (d2, w2) -> { d2.dismiss(); filter = w2; render(); }).show();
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
        too.setText("Cambiarlo también en TMDB");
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
        TextView name = Ui.over(Ui.bold(this, shown(this, id, getIntent().getStringExtra("title")), 26));
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        count = Ui.text(this, "Cargando…", 13, Ui.HAZE);
        txt.addView(name);
        txt.addView(count);
        android.widget.FrameLayout.LayoutParams tl = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        f.addView(txt, tl);
        // full width, edge to edge, with the back arrow on top (like the detail)
        f.setBackgroundColor(0xFF141417);
        ImageView back = Ui.glassBtn(this, R.drawable.ic_back, "Volver", v -> finish()), pen = Ui.glass(Ui.glassBtn(this, R.drawable.ic_edit, "Editar la lista", null));
        Ui.glass(back);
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
                java.io.File ai = new java.io.File(Profiles.files(this), "cover_" + id + ".png");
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
            java.io.File ai = new java.io.File(Profiles.files(this), "cover_" + id + ".png");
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
                        for (int i = 0; i < names.length; i++) names[i] = ppl.get(i).optString("name") + "  ·  " + People.dept(ppl.get(i).optString("known_for_department"));
                        new android.app.AlertDialog.Builder(this, Ui.alert())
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
        String work = getIntent().getStringExtra("work");
        if (work != null && !x.optString("jobs").contains(work)) return false;
        if (credits() && role > 0 && x.optString("did").indexOf(ROLE_KEY.charAt(role)) < 0) return false;
        if (person > 0 && !(discover() && !getIntent().getStringExtra("path").contains("/tv")) && !personKeys.contains(Store.key(x))) return false;
        if (!discover() && !genres.isEmpty()) { boolean any = false; for (int g : genres) if (Pick.has(x, g)) any = true; if (!any) return false; }
        if (qField != null) {
            boolean who = "person".equals(x.optString("type"));
            return kind == PEOPLE ? who : kind == 1 ? !who && !Pick.tv(x) : kind == 2 ? Pick.tv(x) : kind != 3 || Pick.has(x, 99);
        }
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
        boolean search = qField != null;
        if (search) viewBtn.setVisibility(kind == LISTS ? View.GONE : View.VISIBLE);
        if (search && kind == LISTS) {
            sortLabel.setText("");
            loneFilter.removeAllViews();
            count.setText(lists.isEmpty() ? "Buscando listas…" : listsFor == null || listsFor.isEmpty() ? "Listas populares" : lists.size() == 1 ? "1 lista" : lists.size() + " listas");
            imgsQueueReset();
            grid.removeAllViews();
            grid.setColumnCount(1);
            shownList = new ArrayList<>();
            for (JSONObject x : lists) { GridLayout.LayoutParams lp = wide(); lp.bottomMargin = Ui.dp(this, 10); grid.addView(listCard(x), lp); }
            return;
        }
        cats();
        List<JSONObject> l = new ArrayList<>();
        for (JSONObject x : items) if (passes(x)) l.add(x);
        if (watch!=null) l=watch.apply(l);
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
        if (sorts != null || search) buildSorts();
        String src = getIntent().getStringExtra("src");
        int who = 0;
        for (JSONObject x : l) if ("person".equals(x.optString("type"))) who++;
        if (search) {
            Suggest.Query typed = new Suggest.Query(qField.getText().toString());
            boolean canRemoveYear = typed.dated() && !idling;
            count.setOnClickListener(canRemoveYear ? v -> {
                qField.setText(typed.title);
                qField.setSelection(typed.title.length());
            } : null);
            count.setClickable(canRemoveYear);
            count.setTextColor(canRemoveYear ? Ui.LIVE : Ui.SOFT);
        }
        if (search) count.setText(l.isEmpty() ? ("Sin resultados") : idling ? "Populares esta semana" : kind == PEOPLE ? who + (who == 1 ? " persona" : " personas") : Lists.titles(l.size() - who) + (studio.isEmpty() ? "" : " · " + studio));
        else count.setText((("rated".equals(src) || "mine".equals(src) || "acct".equals(src)) && l.size() == items.size() || credits() && !l.isEmpty() ? split(l) : Lists.titles(l.size())) + (mode > 0 ? " · " + modes()[mode].split("\n")[0] : platName.isEmpty() ? "" : " · " + platName));
        if (search && count.isClickable()) {
            count.append("  ·  " + "Quitar año");
            count.setMinimumHeight(Ui.dp(this, 48));
            count.setGravity(Gravity.CENTER_VERTICAL);
        } else if (search) count.setMinimumHeight(0);
        paint(l);
    }

    /** One row per title with its details and buttons. */
    boolean rows;

    void paint(List<JSONObject> l) {
        cols = style == 0 ? 3 : 1;
        grid.removeAllViews();
        grid.setColumnCount(cols);
        int w = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 24) - Ui.dp(this, 10) * (cols - 1)) / cols;
        shownList = l; tileW = w;
        imgsQueueReset();
        moreTiles(qField != null ? 18 : 36);
    }

    /** A wide picture of the film with its name below. */
    View scene(JSONObject it, List<JSONObject> all) {
        int w = wide().width;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setTag(it);
        c.setPadding(0, 0, 0, Ui.dp(this, 20));
        android.widget.FrameLayout fr = new android.widget.FrameLayout(this);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 14)));
        iv.setClipToOutline(true);
        fr.addView(iv, new android.widget.FrameLayout.LayoutParams(-1, w * 9 / 16));
        Ui.decorate(this, fr, it);
        c.addView(fr, new LinearLayout.LayoutParams(-1, -2));
        TextView t = Ui.bold(this, it.optString("title"), 16);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, Ui.dp(this, 8), 0, 0);
        c.addView(t);
        String more = credits() ? it.optString("role") : android.text.TextUtils.join(", ", Pick.genres(it)), y = it.optString("year") + (Pick.tv(it) ? " · Serie" : "");
        TextView m = Ui.text(this, y + (y.isEmpty() || more.isEmpty() ? "" : " · ") + more, 13, Ui.DIM);
        m.setMaxLines(1);
        m.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(m);
        c.setOnClickListener(v -> { if (Ui.sel != null && Ui.sel.active()) { Ui.sel.toggle(c, it); return; } Ui.lastTap = fr; Ui.ctx = all; Ui.go(this, it); });
        c.setOnLongClickListener(v -> { if (Ui.sel == null) return false; Ui.sel.toggle(c, it); return true; });
        String wideOne = it.optString("backdrop"), path = wideOne.isEmpty() ? it.optString("poster") : wideOne;
        if (!path.isEmpty()) {
            android.animation.ObjectAnimator an = Ui.pulse(iv);
            imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, path, "w780", w); h.post(() -> Ui.loaded(iv, an, bm)); });
        }
        return c;
    }

    List<JSONObject> shownList = new ArrayList<>();
    int tileW;

    /** Posters are added 36 at a time as you get near the end: big lists open at once. */
    void moreTiles(int n) {
        int from = grid.getChildCount();
        List<JSONObject> l = shownList;
        for (int i = from; i < Math.min(from + n, l.size()); i++) {
            if (rows && "person".equals(l.get(i).optString("type"))) { grid.addView(result(l.get(i), l), wide()); continue; }
            if (rows) { grid.addView(wideRow(l.get(i), l), wide()); continue; }
            if (style == SCENES) { grid.addView("person".equals(l.get(i).optString("type")) ? result(l.get(i), l) : scene(l.get(i), l), wide()); continue; }
            LinearLayout t = Ui.tile(this, imgs, h, l.get(i), tileW, it -> { Ui.ctx = l; Ui.go(this, it); });
            if (qField != null && Pick.tv(l.get(i))) ((TextView) t.getChildAt(2)).setText(l.get(i).optString("year") + " · serie");
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = tileW;
            lp.setMargins(i % cols == 0 ? 0 : Ui.dp(this, 10), 0, 0, Ui.dp(this, 14));
            grid.addView(t, lp);
        }
    }

    /** «685 películas · 82 series», to compare with Cinematics. */
    static String split(List<JSONObject> l) {
        int tv = 0;
        for (JSONObject x : l) if (Pick.tv(x)) tv++;
        int mv = l.size() - tv;
        String a = mv + (mv == 1 ? " película" : " películas"), b = tv + (tv == 1 ? " serie" : " series");
        return tv == 0 ? a : mv == 0 ? b : a + " · " + b;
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
                }, 180);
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
