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
    LinearLayout sorts;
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

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        int p = Ui.dp(this, 10);
        back.setPadding(p, p, p, p);
        back.setOnClickListener(v -> finish());
        if (getIntent().getStringExtra("nav") == null) bar.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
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
            q.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 76), 0);
            android.widget.FrameLayout qf = new android.widget.FrameLayout(this);
            qf.addView(q, new android.widget.FrameLayout.LayoutParams(-1, -1));
            LinearLayout kinds = new LinearLayout(this);
            kinds.setGravity(Gravity.CENTER_VERTICAL);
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
            if (getIntent().getBooleanExtra("photo", false)) h.post(this::photoMenu);
            else q.requestFocus();
            h.postDelayed(() -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(q, 0), 200);
        } else {
            TextView t = Ui.bold(this, "list".equals(src) ? "" : getIntent().getStringExtra("title"), 22);
            t.setPadding(Ui.dp(this, 6), 0, 0, 0);
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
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
        count = Ui.text(this, "Cargando…", 14, Ui.SOFT);
        crow.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        sortLabel = Ui.text(this, "", 14, Ui.SOFT);
        sortLabel.setOnClickListener(v -> askSort());
        crow.addView(sortLabel);
        box.addView(crow);
        grid = new GridLayout(this);
        grid.setColumnCount(3);
        box.addView(grid);
        if (!search) work.submit(() -> {
            new Thread(() -> { Ui.loadMine(this); runOnUiThread(() -> Ui.redecorate(grid)); }).start();
            List<JSONObject> l = load(src);
            h.post(() -> { items = l; if ("mine".equals(src)) sort = 0; else sort = -1; render(); });
        });
        else count.setText("");
    }

    @Override protected void onResume() { super.onResume(); Ui.sel = new Selection(this, root); }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    List<JSONObject> load(String src) {
        String path = getIntent().getStringExtra("path"), type = getIntent().getStringExtra("type");
        switch (src) {
            case "mine": return new ArrayList<>(Store.list(this));
            case "people": return Tmdb.people(this, path);
            case "acct": {
                List<JSONObject> l = Tmdb.pages(this, "acct_" + path + "_m", Tmdb.acct(this, path + "/movies"), "movie", 5);
                l.addAll(Tmdb.pages(this, "acct_" + path + "_t", Tmdb.acct(this, path + "/tv"), "tv", 5));
                return l;
            }
            case "rated": return Tmdb.rated(this);
            case "smart": return Smart.items(this, Smart.get(this, path), false);
            case "list": {
                // page 1, then 4 pages at a time
                List<JSONObject> out = new ArrayList<>();
                java.util.Set<String> seen = new java.util.HashSet<>();
                List<JSONObject> first = Tmdb.listItems(this, path, 1);
                for (JSONObject x : first) if (seen.add(Store.key(x))) out.add(x);
                boolean more = first.size() >= 20;
                for (int pg = 2; more && pg <= 20; pg += 4) {
                    List<java.util.concurrent.Future<List<JSONObject>>> fs = new ArrayList<>();
                    for (int k = pg; k < pg + 4 && k <= 20; k++) { int kk = k; fs.add(Tmdb.PAGES.submit(() -> Tmdb.listItems(this, path, kk))); }
                    for (java.util.concurrent.Future<List<JSONObject>> f : fs) {
                        List<JSONObject> l;
                        try { l = f.get(); } catch (Exception e) { l = new ArrayList<>(); }
                        int before = out.size();
                        for (JSONObject x : l) if (seen.add(Store.key(x))) out.add(x);
                        if (l.size() < 20 || out.size() == before) more = false;
                    }
                }
                return out;
            }
            default: return Tmdb.pages(this, "grid_" + Integer.toHexString(path.hashCode()), path, type, 4);
        }
    }

    void runSearch(String q, int my) {
        if (q.length() < 2) { grid.removeAllViews(); count.setText(""); return; }
        count.setText("Buscando…");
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
            List<JSONObject> f = out;
            h.post(() -> { if (my != gen) return; items = f; sort = -1; peopleTab = people; typeIcons(); render(); if (f.isEmpty()) count.setText("Sin resultados"); });
        });
    }

    void buildSorts() {
        sorts.removeAllViews();
        sorts.setGravity(Gravity.CENTER_VERTICAL);
        boolean search = "search".equals(getIntent().getStringExtra("src"));
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.setBackground(Ui.outline(this, 24));
        if (search) {
            segItem(seg, "Títulos", !peopleTab, () -> { peopleTab = false; render(); });
            segItem(seg, "Personas", peopleTab, () -> { peopleTab = true; render(); });
        } else {
            boolean tab = getIntent().getStringExtra("nav") != null;
            int[] opts = tab ? new int[]{0, 3, 4} : new int[]{0, 1, 2};
            for (int i : opts) segItem(seg, FILTERS[i].equals("Documentales") ? "Docs" : FILTERS[i], filter == i, () -> { filter = i; render(); });
        }
        sorts.addView(seg, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
        if (search) { if (sortLabel != null) sortLabel.setText(""); return; }
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setBackground(Ui.outline(this, 23));
        tools.setGravity(Gravity.CENTER);
        boolean active = !genres.isEmpty() || person > 0 || filter >= 3 && getIntent().getStringExtra("nav") == null;
        tools.addView(icon(R.drawable.ic_filter, active, v -> filterSheet()));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46));
        tl.leftMargin = Ui.dp(this, 10);
        sorts.addView(tools, tl);
        if (sortLabel != null) sortLabel.setText((discover() ? DSORT[dsort] : sort < 0 ? "Relevancia" : SORTS[sort]) + "  ↓");
    }

    void segItem(LinearLayout seg, String label, boolean on, Runnable go) {
        TextView t = Ui.text(this, label, 14, on ? 0xFFFFFFFF : Ui.SOFT);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        if (on) { t.setBackground(Ui.round(0xFF166534, Ui.dp(this, 19))); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); }
        t.setOnClickListener(v -> go.run());
        seg.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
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
    void photoMenu() {
        Ui.dialog(this, "Buscar con una foto")
                .setItems(new String[]{"Tomar foto (póster, TV, cartelera…)", "Elegir de la galería o una captura"}, (d, w) -> {
                    if (w == 0) {
                        android.net.Uri out = android.net.Uri.parse("content://" + ShareProvider.AUTH + "/snap.jpg");
                        Intent cam = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, out)
                                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        cam.setClipData(android.content.ClipData.newRawUri("snap", out));
                        try { startActivityForResult(cam, 31); } catch (Exception e) { count.setText("No encontré la cámara"); }
                    } else startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 32);
                }).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK) return;
        android.net.Uri u = req == 31 ? android.net.Uri.fromFile(new java.io.File(new java.io.File(getCacheDir(), "share"), "snap.jpg")) : data == null ? null : data.getData();
        if (u == null) return;
        count.setText("La IA está mirando la foto…");
        peopleTab = false;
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
                    JSONObject it = Tmdb.byTitle(this, x.optString("title"), x.optString("year"));
                    if (it != null && seen.add(Store.key(it))) found.add(it);
                }
                h.post(() -> {
                    items = found; sort = -1; render();
                    if (found.isEmpty()) { count.setText("No reconocí ninguna película o serie en la foto"); return; }
                    count.setText(found.size() + " encontradas en la foto");
                    offerAdd(found);
                });
            } catch (Exception e) { h.post(() -> count.setText("No se pudo leer la foto: " + e.getMessage())); }
        });
    }

    /** Pick which of the recognised titles go to your watchlist. */
    void offerAdd(List<JSONObject> found) {
        String[] names = new String[found.size()];
        boolean[] on = new boolean[found.size()];
        for (int i = 0; i < names.length; i++) {
            JSONObject it = found.get(i);
            names[i] = it.optString("title") + (it.optString("year").isEmpty() ? "" : " (" + it.optString("year") + ")") + (Pick.tv(it) ? " · serie" : "");
            on[i] = !Ui.WATCH.contains(Store.key(it));
        }
        Ui.dialog(this, "Agregar a tu watchlist")
                .setMultiChoiceItems(names, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Agregar", (d, w) -> work.submit(() -> {
                    int n = 0;
                    for (int i = 0; i < on.length; i++) if (on[i]) {
                        try { Tmdb.watchlist(this, found.get(i), true); Ui.WATCH.add(Store.key(found.get(i))); n++; } catch (Exception ignored) { }
                    }
                    int added = n;
                    h.post(() -> { count.setText(added + " agregadas a tu watchlist"); render(); });
                }))
                .setNegativeButton("Solo ver", null)
                .show();
    }

    static String[] withRelevance() {
        String[] o = new String[SORTS.length + 1];
        o[0] = "Relevancia";
        System.arraycopy(SORTS, 0, o, 1, SORTS.length);
        return o;
    }

    void askSort() {
        if (discover()) Ui.dialog(this, "Ordenar por").setSingleChoiceItems(DSORT, dsort, (d, w) -> { dsort = w; d.dismiss(); reload(); }).show();
        else Ui.dialog(this, "Ordenar por").setItems(withRelevance(), (d, w) -> { sort = w - 1; render(); }).show();
    }

    void filterSheet() {
        boolean tab = getIntent().getStringExtra("nav") != null;
        List<String> opts = new ArrayList<>();
        if (!tab) { opts.add((filter == 3 ? "✓ " : "") + "Solo documentales"); opts.add((filter == 4 ? "✓ " : "") + "Solo animación"); }
        opts.add("Géneros" + (genres.isEmpty() ? "" : " · " + genres.size()));
        opts.add(person > 0 ? "Quitar filtro: " + personName : "Actor o director");
        if (!genres.isEmpty() || person > 0 || filter > 0) opts.add("Limpiar todo");
        Ui.dialog(this, "Filtrar")
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    String o = opts.get(w);
                    if (o.endsWith("documentales")) { filter = filter == 3 ? 0 : 3; render(); }
                    else if (o.endsWith("animación")) { filter = filter == 4 ? 0 : 4; render(); }
                    else if (o.startsWith("Géneros")) genresDialog();
                    else if (o.startsWith("Quitar")) { person = 0; personName = ""; personKeys.clear(); if (discover()) reload(); else render(); }
                    else if (o.startsWith("Actor")) askPerson();
                    else { filter = 0; genres.clear(); person = 0; personName = ""; personKeys.clear(); if (discover()) reload(); else render(); }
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

    /** Small glass button next to the list's name. */
    ImageView headBtn(LinearLayout row, int res, String desc) {
        ImageView b = new ImageView(this);
        b.setImageResource(res);
        b.setColorFilter(0xFFF5F5F4);
        b.setBackgroundResource(R.drawable.glass);
        int p = Ui.dp(this, 7);
        b.setPadding(p, p, p, p);
        b.setContentDescription(desc);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        lp.leftMargin = Ui.dp(this, 8);
        row.addView(b, lp);
        return b;
    }

    void listHeader(LinearLayout box, String id) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(img, new android.widget.FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xEE0B0B0C}));
        f.addView(shade, new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 14));
        TextView name = Ui.bold(this, shown(this, id, getIntent().getStringExtra("title")), 26);
        TextView desc = Ui.text(this, "", 13, Ui.SOFT);
        desc.setMaxLines(3);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView cover = headBtn(nameRow, R.drawable.ic_sparkle, "Portada con IA");
        ImageView pin = headBtn(nameRow, R.drawable.ic_home, "Mostrar en el inicio");
        headBtn(nameRow, R.drawable.ic_edit, "Cambiar el nombre").setOnClickListener(v -> rename(id, name));
        headBtn(nameRow, R.drawable.ic_share, "Compartir la lista").setOnClickListener(v -> ShareCard.shareList(this, name.getText().toString(), id, items));
        txt.addView(nameRow);
        txt.addView(desc);
        android.widget.FrameLayout.LayoutParams tl = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        f.addView(txt, tl);
        // full width, edge to edge, with the back arrow on top (like the detail)
        f.setBackgroundColor(Ui.CARD);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setBackgroundResource(R.drawable.glass);
        int bp = Ui.dp(this, 7);
        back.setPadding(bp, bp, bp, bp);
        back.setOnClickListener(v -> finish());
        android.widget.FrameLayout.LayoutParams bl = new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        bl.leftMargin = Ui.dp(this, 16); bl.topMargin = Ui.dp(this, 16);
        f.addView(back, bl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, getResources().getDisplayMetrics().widthPixels * 2 / 3);
        lp.leftMargin = -Ui.dp(this, 12); lp.rightMargin = -Ui.dp(this, 12); lp.topMargin = -Ui.dp(this, 8);
        box.addView(f, lp);
        boolean smart = Smart.is(id);
        java.util.Set<String> onHome = new java.util.HashSet<>(java.util.Arrays.asList(Store.s(this, "home_lists").split(",")));
        pin.setColorFilter(onHome.contains(id) ? Ui.LIVE : 0xFFF5F5F4);
        pin.setOnClickListener(v -> {
            java.util.Set<String> cur = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_lists").split(",")));
            cur.remove("");
            if (!cur.remove(id)) cur.add(id);
            boolean on = cur.contains(id);
            Store.put(this, "home_lists", android.text.TextUtils.join(",", cur));
            Store.put(this, "home_built", "");
            pin.setColorFilter(on ? Ui.LIVE : 0xFFF5F5F4);
            android.widget.Toast.makeText(this, on ? "Ahora sale en el inicio" : "Ya no sale en el inicio", android.widget.Toast.LENGTH_SHORT).show();
        });
        TextView note = Ui.text(this, "", 12, Ui.SOFT);
        note.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, 0);
        note.setVisibility(View.GONE);
        boolean[] making = {false};
        Runnable make = () -> {
            if (making[0]) return;
            making[0] = true;
            cover.setColorFilter(Ui.LIVE);
            note.setText("Creando la portada… tarda cerca de un minuto");
            note.setVisibility(View.VISIBLE);
            android.animation.ObjectAnimator an = Ui.pulse(img);
            // its own thread: the list keeps loading meanwhile
            new Thread(() -> {
                android.graphics.Bitmap bm = null;
                String err = null;
                try { bm = Narrator.cover(this, name.getText().toString(), id); } catch (Exception e) { err = e.getMessage(); }
                android.graphics.Bitmap fb = bm;
                String fe = err;
                h.post(() -> {
                    making[0] = false;
                    an.cancel();
                    img.setAlpha(1f);
                    cover.setColorFilter(0xFFF5F5F4);
                    if (fb != null) { img.setImageBitmap(fb); note.setVisibility(View.GONE); }
                    else note.setText("No se pudo crear la portada: " + fe);
                });
            }).start();
        };
        cover.setOnClickListener(v -> {
            if (making[0]) return;
            if (!new java.io.File(getFilesDir(), "cover_" + id + ".png").exists()) { make.run(); return; }
            Ui.dialog(this, "¿Crear otra portada?").setMessage("Reemplaza la que tienes ahora.").setPositiveButton("Crear", (x, w) -> make.run()).setNegativeButton("Cancelar", null).show();
        });
        LinearLayout acts2 = new LinearLayout(this);
        JSONObject sm0 = smart ? Smart.get(this, id) : null;
        if (sm0 != null) {
            Runnable again = () -> {
                count.setText("person".equals(sm0.optString("kind")) ? "Buscando lo de esta persona…" : "La IA está armando la lista…");
                work.submit(() -> {
                    try { List<JSONObject> l = Smart.ask(this, Smart.get(this, id)); h.post(() -> { items = l; render(); }); }
                    catch (Exception e) { h.post(() -> { render(); android.widget.Toast.makeText(this, "No se pudo actualizar: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); }); }
                });
            };
            TextView src = Ui.text(this, Smart.fromName(sm0) + " ▾", 13, Ui.LIVE);
            src.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, 0);
            src.setOnClickListener(v -> Ui.dialog(this, "¿Con qué la armo?").setItems(Smart.FROM_NAME, (x, w) -> {
                Smart.setFrom(this, id, Smart.FROM[w]);
                src.setText(Smart.FROM_NAME[w] + " ▾");
                again.run();
            }).show());
            acts2.addView(src);
            TextView upd = Ui.text(this, "↻ Actualizar", 13, Ui.LIVE);
            upd.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), 0, 0);
            upd.setOnClickListener(v -> again.run());
            acts2.addView(upd);
            TextView del = Ui.text(this, "Borrar", 13, Ui.DIM);
            del.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), 0, 0);
            del.setOnClickListener(v -> Ui.dialog(this, "¿Borrar esta lista inteligente?").setPositiveButton("Borrar", (x, w) -> { Smart.delete(this, id); finish(); }).setNegativeButton("Cancelar", null).show());
            acts2.addView(del);
        }
        if (sm0 != null) box.addView(acts2);
        box.addView(note);
        if (getIntent().getBooleanExtra("make_cover", false)) { getIntent().removeExtra("make_cover"); h.post(make); }
        if (smart) {
            work.submit(() -> {
                java.io.File ai = new java.io.File(getFilesDir(), "cover_" + id + ".png");
                android.graphics.Bitmap b = ai.exists() ? android.graphics.BitmapFactory.decodeFile(ai.getPath()) : null;
                if (b == null) for (JSONObject x : Smart.items(this, Smart.get(this, id), false)) if (!x.optString("backdrop").isEmpty()) { b = Img.get(this, x.optString("backdrop"), "w1280", 1080); break; }
                android.graphics.Bitmap fb = b;
                JSONObject sm = Smart.get(this, id);
                String d = sm == null ? "" : "person".equals(sm.optString("kind")) ? "✨ Lista inteligente: se actualiza sola cada semana." : "✨ Lista inteligente armada por la IA: " + sm.optString("query");
                h.post(() -> { if (fb != null && !making[0]) img.setImageBitmap(fb); desc.setText(d); });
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
            String d = info.optString("description");
            android.graphics.Bitmap fb = b;
            h.post(() -> { if (fb != null) img.setImageBitmap(fb); desc.setText(d); desc.setVisibility(d.isEmpty() ? View.GONE : View.VISIBLE); });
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
        String base = getIntent().getStringExtra("path").replaceAll("[&?]sort_by=[^&]*", "").replaceAll("[&?]with_genres=[^&]*", "");
        String key = DSORT_KEY[dsort];
        if (key.equals("primary_release_date.desc") && base.contains("/tv")) key = "first_air_date.desc";
        if (key.equals("title.asc") && base.contains("/tv")) key = "name.asc";
        String path = base + (base.contains("?") ? "&" : "?") + "sort_by=" + key + (key.startsWith("vote_average") ? "&vote_count.gte=300" : "")
                + (genres.isEmpty() ? "" : "&with_genres=" + android.text.TextUtils.join("|", genres))
                + (person > 0 && !base.contains("/tv") ? "&with_people=" + person : "");
        String type = getIntent().getStringExtra("type");
        count.setText("Cargando…");
        buildSorts();
        work.submit(() -> {
            List<JSONObject> l = Tmdb.pages(this, "grid_" + Integer.toHexString(path.hashCode()), path, type, 4);
            h.post(() -> { items = l; sort = -1; render(); });
        });
    }

    boolean passes(JSONObject x) {
        if (person > 0 && !(discover() && !getIntent().getStringExtra("path").contains("/tv")) && !personKeys.contains(Store.key(x))) return false;
        if (!discover() && !genres.isEmpty()) { boolean any = false; for (int g : genres) if (Pick.has(x, g)) any = true; if (!any) return false; }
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
        if (sorts != null) buildSorts();
        count.setText(search ? (items.isEmpty() ? count.getText() : l.size() + (peopleTab ? " personas" : " títulos · tus listas primero")) : l.size() + " títulos");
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
            LinearLayout t = Ui.tile(this, imgs, h, l.get(i), tileW, it -> { Ui.ctx = l; Ui.go(this, it); });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = tileW;
            lp.setMargins(i % cols == 0 ? 0 : Ui.dp(this, 10), 0, 0, Ui.dp(this, 14));
            grid.addView(t, lp);
        }
        if (isList() && grid.getChildCount() == l.size()) plusTile(l.size());
    }

    boolean isList() { String s = getIntent().getStringExtra("src"); return "list".equals(s) || "smart".equals(s); }

    /** The «+» after the last poster: add films or series to this list. */
    void plusTile(int i) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.setBackground(Ui.outline(this, 8));
        f.setContentDescription("Agregar película o serie");
        ImageView p = new ImageView(this);
        p.setImageResource(R.drawable.ic_plus);
        p.setColorFilter(Ui.LIVE);
        f.addView(p, new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34), Gravity.CENTER));
        f.setOnClickListener(v -> addTitles());
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = tileW;
        lp.height = tileW * 3 / 2;
        lp.setMargins(i % cols == 0 ? 0 : Ui.dp(this, 10), 0, 0, Ui.dp(this, 14));
        grid.addView(f, lp);
    }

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
        f.addView(q, new LinearLayout.LayoutParams(-1, -2));
        TextView info = Ui.text(this, "Toca un póster para agregarlo; tócalo otra vez para quitarlo.", 12, Ui.SOFT);
        info.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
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
                    if (t.length() < 2) { g.removeAllViews(); return; }
                    info.setText("Buscando…");
                    work.submit(() -> {
                        List<JSONObject> r = Tmdb.searchAll(ListActivity.this, t);
                        r.removeIf(x -> "person".equals(x.optString("type")));
                        h.post(() -> {
                            if (my != turn[0] || isDestroyed()) return;
                            info.setText(r.isEmpty() ? "No encontré nada con ese nombre." : "Toca un póster para agregarlo; tócalo otra vez para quitarlo.");
                            g.removeAllViews();
                            int w = (f.getWidth() - Ui.dp(ListActivity.this, 40 + 16)) / 3;
                            for (int i = 0; i < Math.min(30, r.size()); i++) {
                                JSONObject it = r.get(i);
                                LinearLayout[] col = {null};
                                col[0] = Ui.tile(ListActivity.this, imgs, h, it, w, x -> toggleIn(id, it, col[0], in, added, info, changed));
                                col[0].setOnLongClickListener(null);
                                col[0].setLongClickable(false);
                                if (Pick.tv(it)) ((TextView) col[0].getChildAt(2)).setText(it.optString("year") + " · serie");
                                tick(col[0], in.contains(Store.key(it)));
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
        android.app.AlertDialog d = Ui.dialog(this, "Agregar a la lista").setView(f).setPositiveButton("Listo", null).show();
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
        info.setText(put ? "Agregando…" : "Quitando…");
        work.submit(() -> {
            String err = null;
            try { if (put) Tmdb.addToList(this, id, it); else Tmdb.removeFromList(this, id, it); } catch (Exception e) { err = e.getMessage(); }
            String fe = err;
            h.post(() -> {
                col.setEnabled(true);
                if (fe != null) { info.setText("No se pudo: " + fe); return; }
                if (put) { in.add(k); added.add(k); } else { in.remove(k); added.remove(k); }
                changed[0] = true;
                tick(col, put);
                info.setText((put ? "✓ Agregada: " : "Quitada: ") + t + (put && Pick.tv(it) && !Smart.is(id) && !V4.on(this) ? " · solo en esta app (en Ajustes puedes conectar las series con TMDB)" : ""));
            });
        });
    }

    /** Green check over a poster that's in the list. */
    void tick(LinearLayout col, boolean on) {
        android.widget.FrameLayout fr = (android.widget.FrameLayout) col.getChildAt(0);
        View old = fr.findViewWithTag("tick");
        if (old != null) fr.removeView(old);
        if (!on) return;
        ImageView c = new ImageView(this);
        c.setTag("tick");
        c.setImageResource(R.drawable.ic_check);
        c.setColorFilter(0xFFFFFFFF);
        c.setBackground(Ui.round(0xFF16A34A, Ui.dp(this, 15)));
        int p = Ui.dp(this, 5);
        c.setPadding(p, p, p, p);
        fr.addView(c, new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30), Gravity.CENTER));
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
