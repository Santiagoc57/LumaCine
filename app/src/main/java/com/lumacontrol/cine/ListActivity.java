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
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 40));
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
            q.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_film, 0);
            q.setCompoundDrawablePadding(Ui.dp(this, 8));
            q.setHint("Película, serie o persona…");
            q.setHintTextColor(Ui.DIM);
            q.setTextColor(Ui.FG);
            q.setTextSize(16);
            q.setSingleLine(true);
            q.setBackground(Ui.outline(this, 22));
            q.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
            bar.addView(q, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
            ImageView cam = new ImageView(this);
            cam.setImageResource(R.drawable.ic_camera);
            cam.setBackgroundResource(R.drawable.glass);
            int cp = Ui.dp(this, 10);
            cam.setPadding(cp, cp, cp, cp);
            cam.setContentDescription("Buscar con una foto");
            cam.setOnClickListener(v -> photoMenu());
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
            cl.leftMargin = Ui.dp(this, 8);
            bar.addView(cam, cl);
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
        box.addView(bar);
        if ("list".equals(src)) listHeader(box, getIntent().getStringExtra("path"));

        if (!"people".equals(src)) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            sorts = new LinearLayout(this);
            hs.addView(sorts);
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
            if (Ui.MINE.isEmpty()) Ui.loadMine(this);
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
            case "list": {
                List<JSONObject> out = new ArrayList<>();
                for (int pg = 1; pg <= 20; pg++) {
                    List<JSONObject> l = Tmdb.listItems(this, path, pg);
                    int before = out.size();
                    for (JSONObject x : l) { boolean dup = false; for (JSONObject o : out) if (Store.key(o).equals(Store.key(x))) { dup = true; break; } if (!dup) out.add(x); }
                    if (out.size() == before || l.size() < 20) break;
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
            List<JSONObject> f = out;
            h.post(() -> { if (my != gen) return; items = f; sort = -1; render(); if (f.isEmpty()) count.setText("Sin resultados"); });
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
            if (qField != null) qField.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, peopleTab ? R.drawable.ic_person : R.drawable.ic_film, 0);
        } else {
            boolean tab = getIntent().getStringExtra("nav") != null;
            int[] opts = tab ? new int[]{0, 3, 4} : new int[]{0, 1, 2};
            for (int i : opts) segItem(seg, FILTERS[i].equals("Documentales") ? "Docs" : FILTERS[i], filter == i, () -> { filter = i; render(); });
        }
        sorts.addView(seg);
        if (search) { if (sortLabel != null) sortLabel.setText(""); return; }
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setBackground(Ui.outline(this, 24));
        tools.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        boolean active = !genres.isEmpty() || person > 0 || filter >= 3 && getIntent().getStringExtra("nav") == null;
        tools.addView(icon(R.drawable.ic_filter, active, v -> filterSheet()));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, Ui.dp(this, 46));
        tl.leftMargin = Ui.dp(this, 10);
        sorts.addView(tools, tl);
        if (sortLabel != null) sortLabel.setText((discover() ? DSORT[dsort] : sort < 0 ? "Relevancia" : SORTS[sort]) + "  ↓");
    }

    void segItem(LinearLayout seg, String label, boolean on, Runnable go) {
        TextView t = Ui.text(this, label, 14, on ? 0xFFFFFFFF : Ui.SOFT);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
        if (on) { t.setBackground(Ui.round(0xFF166534, Ui.dp(this, 20))); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); }
        t.setOnClickListener(v -> go.run());
        seg.addView(t);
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
        TextView name = Ui.bold(this, niceName(getIntent().getStringExtra("title")), 26);
        TextView desc = Ui.text(this, "", 13, Ui.SOFT);
        desc.setMaxLines(3);
        txt.addView(name);
        txt.addView(desc);
        android.widget.FrameLayout.LayoutParams tl = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        f.addView(txt, tl);
        android.graphics.drawable.GradientDrawable clip = Ui.round(Ui.CARD, Ui.dp(this, 18));
        f.setBackground(clip);
        f.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 200));
        lp.topMargin = Ui.dp(this, 10);
        box.addView(f, lp);
        java.util.Set<String> onHome = new java.util.HashSet<>(java.util.Arrays.asList(Store.s(this, "home_lists").split(",")));
        TextView pin = Ui.text(this, onHome.contains(id) ? "✓ En el inicio" : "＋ Mostrar en el inicio", 13, Ui.LIVE);
        pin.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
        pin.setOnClickListener(v -> {
            java.util.Set<String> cur = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_lists").split(",")));
            cur.remove("");
            if (!cur.remove(id)) cur.add(id);
            Store.put(this, "home_lists", android.text.TextUtils.join(",", cur));
            Store.put(this, "home_built", "");
            pin.setText(cur.contains(id) ? "✓ En el inicio" : "＋ Mostrar en el inicio");
        });
        LinearLayout acts = new LinearLayout(this);
        acts.addView(pin);
        TextView cover = Ui.text(this, "✨ Portada con IA", 13, Ui.LIVE);
        cover.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), 0, 0);
        cover.setOnClickListener(v -> {
            cover.setText("Creando portada…");
            work.submit(() -> {
                try {
                    android.graphics.Bitmap bm = Narrator.cover(this, niceName(getIntent().getStringExtra("title")), id);
                    h.post(() -> { img.setImageBitmap(bm); cover.setText("✨ Otra portada"); });
                } catch (Exception e) { h.post(() -> cover.setText("No se pudo: " + e.getMessage())); }
            });
        });
        acts.addView(cover);
        box.addView(acts);
        work.submit(() -> {
            JSONObject info = Tmdb.listInfo(this, id);
            String bd = info.optString("backdrop_path");
            org.json.JSONArray it = info.optJSONArray("items");
            if (bd.isEmpty() && it != null) for (int i = 0; i < it.length() && bd.isEmpty(); i++) bd = it.optJSONObject(i).optString("backdrop_path");
            java.io.File ai = new java.io.File(getFilesDir(), "cover_" + id + ".png");
            android.graphics.Bitmap b0 = null;
            android.graphics.Bitmap b = ai.exists() ? android.graphics.BitmapFactory.decodeFile(ai.getPath()) : null;
            if (b == null && bd.isEmpty()) for (JSONObject x : Tmdb.listItems(this, id, 1)) if (bd.isEmpty()) bd = x.optString("backdrop");
            if (b == null) b = Img.get(this, bd, "w1280", 1080);
            String d = info.optString("description");
            android.graphics.Bitmap fb = b;
            h.post(() -> { if (fb != null) img.setImageBitmap(fb); desc.setText(d); desc.setVisibility(d.isEmpty() ? View.GONE : View.VISIBLE); });
        });
    }

    /** «Por ver - WWII» → «WWII»: the list name without the pending prefix. */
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
        for (int i = 0; i < Math.min(300, l.size()); i++) {
            LinearLayout t = Ui.tile(this, imgs, h, l.get(i), w, it -> Ui.go(this, it));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.setMargins(i % cols == 0 ? 0 : Ui.dp(this, 10), 0, 0, Ui.dp(this, 14));
            grid.addView(t, lp);
        }
    }
}
