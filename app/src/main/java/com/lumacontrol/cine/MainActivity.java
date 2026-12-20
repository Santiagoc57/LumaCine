package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import org.json.JSONObject;
import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Executors.newSingleThreadExecutor(), imgs = Executors.newFixedThreadPool(3), voice = Executors.newSingleThreadExecutor();
    JSONObject cur;
    MediaPlayer player;
    TextToSpeech tts;
    ScrollView scroll;
    ImageView backdrop;
    TextView title, label, meta, people, overview;
    LinearLayout providers;
    TextView status, gridLabel, moreHead;
    LinearLayout facts;
    ImageView bNarrate;
    LinearLayout cast, more;
    JSONObject state;
    final ExecutorService extra = Executors.newFixedThreadPool(4);
    LinearLayout ratings, chips;
    GridLayout grid;
    EditText search;

    int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        hero = Hero.next;
        Hero.next = null;
        page = (android.widget.FrameLayout) ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        if (hero != null) hero.enter(page);
        scroll = findViewById(R.id.scroll);
        backdrop = findViewById(R.id.backdrop);
        title = findViewById(R.id.title);
        label = findViewById(R.id.label);
        meta = findViewById(R.id.meta);
        people = findViewById(R.id.people);
        providers = findViewById(R.id.providers);
        overview = findViewById(R.id.overview);
        cast = findViewById(R.id.cast);
        more = findViewById(R.id.more);
        moreHead = findViewById(R.id.more_head);
        facts = findViewById(R.id.facts);
        status = findViewById(R.id.status);
        gridLabel = findViewById(R.id.grid_label);
        ratings = findViewById(R.id.ratings);
        chips = findViewById(R.id.chips);
        grid = findViewById(R.id.grid);
        search = findViewById(R.id.search);
        bNarrate = findViewById(R.id.b_narrate);
        findViewById(R.id.settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.top_search).setOnClickListener(v -> startActivity(new Intent(this, ListActivity.class).putExtra("src", "search")));
        findViewById(R.id.fab).setOnClickListener(v -> toggleFab());
        findViewById(R.id.fab_shade).setOnClickListener(v -> toggleFab());
        findViewById(R.id.top_share).setOnClickListener(v -> { if (cur != null) ShareCard.share(this, cur); });
        findViewById(R.id.m_remind).setOnClickListener(v -> { toggleFab(); if (cur != null) Remind.ask(this, java.util.Collections.singletonList(cur)); });
        findViewById(R.id.top_bell).setOnClickListener(v -> { if (cur != null) Remind.ask(this, java.util.Collections.singletonList(cur)); });
        findViewById(R.id.m_pin).setOnClickListener(v -> {
            toggleFab();
            if (cur == null) return;
            Store.saveItem(this, cur);
            Store.put(this, "w_pinned", Store.key(cur));
            Store.put(this, "w_pinned_json", cur.toString());
            Store.put(this, "w_current", Store.key(cur));
            work.submit(() -> CineWidget.refresh(this));
            android.widget.Toast.makeText(this, "Fijada en el widget principal", android.widget.Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.m_share).setOnClickListener(v -> { toggleFab(); if (cur != null) ShareCard.share(this, cur); });
        findViewById(R.id.m_list).setOnClickListener(v -> { toggleFab(); if (cur != null) pickList(cur); });
        findViewById(R.id.m_watch).setOnClickListener(v -> { toggleFab(); toggleWatch(); });
        findViewById(R.id.m_seen).setOnClickListener(v -> { toggleFab(); askSeen(); });
        findViewById(R.id.top_home).setOnClickListener(v -> startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        findViewById(R.id.tab_info).setOnClickListener(v -> tab(true));
        findViewById(R.id.tab_cast).setOnClickListener(v -> tab(false));
        findViewById(R.id.b_trailer).setOnClickListener(v -> trailer());
        findViewById(R.id.tab_rev).setOnClickListener(v -> tab(2));
        findViewById(R.id.tab_cine).setOnClickListener(v -> tab(3));
        findViewById(R.id.top_back).setOnClickListener(v -> finish());
        android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                if (e1 == null || Math.abs(vx) < Math.abs(vy) * 1.5f || Math.abs(e2.getX() - e1.getX()) < dp(60)) return false;
                stopVoice();
                neighbour(vx < 0 ? 1 : -1);
                return true;
            }
        });
        ((View) backdrop.getParent()).setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        bNarrate.setOnClickListener(v -> narrate());
        // the message line only takes room when it says something
        status.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable s) { status.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE); }
        });
        // «+» steps aside going down, so it never covers the last row, and returns going up
        View fab = findViewById(R.id.fab);
        int[] lastY = {0};
        boolean[] away = {false};
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (Math.abs(y - lastY[0]) < dp(12) && y > dp(24)) return;
            boolean go = y > lastY[0] && y > dp(24);
            lastY[0] = y;
            if (go == away[0] || findViewById(R.id.fab_menu).getVisibility() == View.VISIBLE) return;
            away[0] = go;
            fab.animate().translationY(go ? dp(96) : 0).setDuration(180).start();
        });
        around = Ui.ctx;
        Ui.ctx = null;
        findViewById(R.id.top_share).setVisibility(View.GONE);
        search.setText(Store.s(this, "query"));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable s) { Store.put(MainActivity.this, "query", s.toString()); renderGrid(); }
        });
        search.setOnEditorActionListener((v, id, e) -> { if (id == EditorInfo.IME_ACTION_SEARCH) aiSearch(search.getText().toString()); return true; });
    }

    Hero hero;
    android.widget.FrameLayout page;

    @Override public void finish() {
        if (hero != null && cur != null && hero.leave(page, Store.key(cur), () -> { super.finish(); overridePendingTransition(0, 0); })) return;
        super.finish();
        overridePendingTransition(0, android.R.anim.fade_out);
    }

    /** Titles of the row/grid this one was opened from (swipe moves through them). */
    List<JSONObject> around;

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); Hero.next = null; hero = null; if (Ui.ctx != null) { around = Ui.ctx; Ui.ctx = null; } }

    /** Next (dir 1) or previous (-1) title of the row you came from; nothing if there's none. */
    void neighbour(int dir) {
        if (around == null || cur == null) return;
        int k = -1;
        for (int i = 0; i < around.size(); i++) if (Store.key(around.get(i)).equals(Store.key(cur))) { k = i; break; }
        if (k < 0) return;
        for (int n = k + dir; n >= 0 && n < around.size(); n += dir) {
            JSONObject x = around.get(n);
            if ("person".equals(x.optString("type"))) continue;
            JSONObject mine = Store.find(this, Store.key(x));
            select(mine != null ? mine : x);
            return;
        }
    }

    /** The title the widget showed: from your list, or the one the widget kept (pinned or from another source). */
    JSONObject byKey(String key) {
        JSONObject m = Store.find(this, key);
        if (m != null) return m;
        for (String p : new String[]{"w_shown_json", "w_current_json", "w_pinned_json"}) {
            try { JSONObject x = new JSONObject(Store.s(this, p, "{}")); if (key.equals(Store.key(x))) return x; } catch (Exception ignored) { }
        }
        return null;
    }

    @Override protected void onResume() {
        super.onResume();
        if (!Tmdb.connected(this)) {
            title.setText("Conecta tu lista");
            meta.setText("Toca el engranaje: pon tu clave de TMDB y conecta la cuenta donde Cinematics guarda tu lista.");
            return;
        }
        Intent i = getIntent();
        String key = i.getStringExtra("key"), itemJson = i.getStringExtra("item");
        i.removeExtra("item");
        boolean narrate = i.getBooleanExtra("narrate", false), seenAsk = i.getBooleanExtra("seen", false);
        i.removeExtra("seen");
        i.removeExtra("key");
        i.removeExtra("narrate");
        if (key != null) Store.put(this, "current", key);
        buildChips();
        JSONObject given = null;
        try { if (itemJson != null) { given = new JSONObject(itemJson); JSONObject mine = Store.find(this, Store.key(given)); if (mine != null) given = mine; } } catch (Exception ignored) { }
        if (given != null) { tab(true); select(given); }
        else if (key != null && byKey(key) != null) { tab(true); select(byKey(key)); }
        else if (key != null || cur == null) select(Pick.tonight(this));
        else show();
        renderGrid();
        if (i.getBooleanExtra("focusSearch", false)) { i.removeExtra("focusSearch"); h.postDelayed(() -> findViewById(R.id.top_search).performClick(), 300); }
        if (narrate) narrate();
        if (seenAsk) askSeen();
        if (Tmdb.stale(this) || Store.list(this).isEmpty()) sync();
    }

    @Override protected void onDestroy() { stopVoice(); if (tts != null) tts.shutdown(); cineWork.shutdownNow(); if (cineWeb != null) cineWeb.destroy(); super.onDestroy(); }

    void sync() {
        status.setText("Sincronizando tu lista…");
        work.submit(() -> {
            try {
                int n = Tmdb.sync(this);
                h.post(() -> {
                    status.setText(n + " títulos en tu lista · " + Store.s(this, "user"));
                    if (cur == null) select(Pick.tonight(this));
                    buildChips();
                    renderGrid();
                });
                CineWidget.refresh(this);
            } catch (Exception e) {
                h.post(() -> status.setText("No se pudo sincronizar: " + e.getMessage()));
            }
        });
    }

    void select(JSONObject it) {
        cur = it;
        ((TextView) findViewById(R.id.tab_rev)).setText(it != null && Pick.tv(it) ? "EPISODIOS" : "IMÁGENES");
        state = null;
        clearCine();
        ((LinearLayout) findViewById(R.id.saga)).removeAllViews();
        more.removeAllViews();
        moreHead.setVisibility(View.GONE);
        if (it != null && Store.find(this, Store.key(it)) != null) Store.put(this, "current", Store.key(it));
        backdrop.setImageDrawable(null);
        show();
        scroll.smoothScrollTo(0, 0);
        if (it == null) return;
        final JSONObject item = it;
        work.submit(() -> {
            try { Tmdb.details(this, item); } catch (Exception e) { h.post(() -> status.setText("Sin detalles: " + e.getMessage())); }
            h.post(() -> { if (item == cur) show(); });
            // the rest in parallel, each paints when it arrives
            extra.submit(() -> {
                Ratings.fill(this, item);
                if (Store.find(this, Store.key(item)) != null) Store.saveItem(this, item);
                h.post(() -> { if (item == cur) show(); });
            });
            extra.submit(() -> loadState(item));
            cineWork.submit(() -> loadCine(item));
            extra.submit(() -> { org.json.JSONArray m = Tmdb.moreBy(this, item); h.post(() -> renderMore(item, m)); });
            extra.submit(() -> {
                try {
                    JSONObject media = Tmdb.get(this, "/" + item.optString("type") + "/" + item.optInt("id") + "?append_to_response=images&include_image_language=null,es,en");
                    h.post(() -> renderThird(item, media));
                } catch (Exception ignored) { }
            });
        });
        imgs.submit(() -> {
            String chosen = Store.s(this, "bg_" + Store.key(item));
            String path = !chosen.isEmpty() ? chosen : item.optString("backdrop").isEmpty() ? item.optString("poster") : item.optString("backdrop");
            Bitmap bm = Img.get(this, path, "w1280", 1080);
            h.post(() -> { if (item == cur && bm != null) backdrop.setImageBitmap(bm); });
        });
    }

    void show() {
        if (cur == null) {
            title.setText("Tu lista está vacía");
            meta.setText("Agrega títulos a tu watchlist en Cinematics y vuelve.");
            return;
        }
        title.setText(cur.optString("title"));
        label.setText(Pick.label(cur));
        meta.setText(Pick.meta(cur) + "   ⓘ");
        meta.setOnClickListener(v -> infoSheet());
        JSONObject dd = cur.optJSONObject("details");
        String dir = dd == null ? "" : dd.optString("director");
        people.setText(dir.isEmpty() ? "" : (Pick.tv(cur) ? "Creada por " : "Dirigida por ") + dir);
        providers.removeAllViews();
        overview.setText(cur.optString("overview"));
        overview.setMaxLines(4);
        overview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        overview.setOnClickListener(v -> overview.setMaxLines(overview.getMaxLines() == 4 ? 100 : 4));
        ratings.removeAllViews();
        String[] r = Pick.rates(cur);
        String mine = "—";
        if (state != null && state.optInt("id") == cur.optInt("id")) {
            Object rated = state.opt("rated");
            if (rated instanceof JSONObject) mine = String.valueOf(((JSONObject) rated).optDouble("value")).replace(".0", "");
        }
        double tv = cur.optDouble("tmdbVote", 0);
        String[] vals = {mine, tv > 0 ? Ui.num(tv) : "—", r[0], r[1], r[2], r[3]};
        String[] kinds = {"mine", "tmdb", "imdb", "rt", "meta", "fa"};
        for (int i = 0; i < vals.length; i++)
        {
            // no FilmAffinity score: no empty icon
            if (kinds[i].equals("fa") && vals[i].equals("—")) continue;
            LinearLayout col = Ui.rating(this, kinds[i], vals[i]);
            if (i == 0) {
                String mood = Store.mood(this, cur);
                if (!mood.isEmpty()) ((TextView) col.getChildAt(1)).setText(((TextView) col.getChildAt(1)).getText() + " " + mood.split(" ")[0]);
            }
            ratings.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            final String k = kinds[i];
            col.setOnClickListener(v -> openRating(k));
        }
        renderFacts(cur.optJSONObject("details"));
        JSONObject d = cur.optJSONObject("details");
        findViewById(R.id.b_trailer).setVisibility(d != null && !d.optString("trailer").isEmpty() ? View.VISIBLE : View.GONE);
        renderCast(d == null ? null : d.optJSONArray("people"));
    }

    void renderCast(org.json.JSONArray a) {
        cast.removeAllViews();
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            ImageView iv = new ImageView(this);
            iv.setBackgroundResource(R.drawable.circle_bg);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            row.addView(iv, new LinearLayout.LayoutParams(dp(64), dp(64)));
            TextView n = Ui.bold(this, p.optString("name"), 15);
            n.setPadding(dp(14), 0, dp(8), 0);
            row.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            TextView role = Ui.text(this, p.optString("role").isEmpty() ? "" : "como " + p.optString("role"), 12, Ui.DIM);
            role.setMaxLines(2);
            role.setGravity(Gravity.RIGHT);
            row.addView(role, new LinearLayout.LayoutParams(dp(130), -2));
            cast.addView(row);
            int pid = p.optInt("id");
            if (pid > 0) row.setOnClickListener(v -> startActivity(new Intent(this, PersonActivity.class).putExtra("id", pid)));
            String photo = p.optString("photo");
            if (!photo.isEmpty()) imgs.submit(() -> { Bitmap bm = Img.get(this, photo, "w185", dp(64)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        }
    }

    void openRating(String k) {
        if (cur == null) return;
        JSONObject d = cur.optJSONObject("details");
        String u = null;
        if (k.equals("fa")) { JSONObject fa = cur.optJSONObject("fa"); u = fa != null && !fa.optString("url").isEmpty() ? fa.optString("url") : Ratings.searchUrl(cur); }
        else if (k.equals("imdb") && d != null && !d.optString("imdb").isEmpty()) u = "https://www.imdb.com/title/" + d.optString("imdb") + "/";
        else if (k.equals("tmdb")) u = "https://www.themoviedb.org/" + cur.optString("type") + "/" + cur.optInt("id");
        else if (k.equals("rt") || k.equals("meta")) { tab(2); scroll.smoothScrollTo(0, findViewById(R.id.tab_info).getTop()); return; }
        else if (k.equals("mine")) { askSeen(); return; }
        if (u != null) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
    }

    static String providerUrl(String name, String title) {
        String q = Uri.encode(title), n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("netflix")) return "https://www.netflix.com/search?q=" + q;
        if (n.contains("amazon") || n.contains("prime")) return "https://www.primevideo.com/search/ref=atv_nb_sug?phrase=" + q;
        if (n.contains("disney")) return "https://www.disneyplus.com/search?q=" + q;
        if (n.equals("max") || n.contains("hbo")) return "https://play.max.com/search?q=" + q;
        if (n.contains("apple")) return "https://tv.apple.com/search?term=" + q;
        if (n.contains("mubi")) return "https://mubi.com/search/films?query=" + q;
        if (n.contains("paramount")) return "https://www.paramountplus.com/search/?q=" + q;
        if (n.contains("claro")) return "https://www.clarovideo.com/colombia/search?q=" + q;
        if (n.contains("google")) return "https://play.google.com/store/search?c=movies&q=" + q;
        if (n.contains("youtube")) return "https://www.youtube.com/results?search_query=" + q;
        return null;
    }

    void renderProviders(JSONObject d) {
        providers.removeAllViews();
        org.json.JSONArray a = d == null ? null : d.optJSONArray("providers");
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            String n = x.optString("name");
            TextView t = Ui.text(this, "▶  " + n + ("incluida".equals(x.optString("kind")) ? "" : " · " + x.optString("kind")), 13, "incluida".equals(x.optString("kind")) ? Ui.LIVE : Ui.SOFT);
            t.setBackground(Ui.round(Ui.CARD, dp(18)));
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            providers.addView(t, lp);
            String u = providerUrl(n, cur.optString("title"));
            String fallback = d.optString("provLink");
            t.setOnClickListener(v -> { String go = u != null ? u : fallback; if (!go.isEmpty()) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(go))); });
        }
    }

    /** Third tab: Episodios for series (by season), Imágenes for films (scenes and posters). */
    void renderThird(JSONObject item, JSONObject media) {
        if (item != cur) return;
        boolean tv = Pick.tv(item);
        ((TextView) findViewById(R.id.tab_rev)).setText(tv ? "EPISODIOS" : "IMÁGENES");
        LinearLayout box = findViewById(R.id.reviews);
        box.removeAllViews();
        if (tv) {
            org.json.JSONArray seasons = media.optJSONArray("seasons");
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            hs.addView(chips);
            hs.setPadding(0, dp(14), 0, dp(6));
            box.addView(hs);
            LinearLayout eps = new LinearLayout(this);
            eps.setOrientation(LinearLayout.VERTICAL);
            box.addView(eps);
            int last = -1;
            java.util.List<TextView> all = new java.util.ArrayList<>();
            for (int i = 0; seasons != null && i < seasons.length(); i++) {
                JSONObject se = seasons.optJSONObject(i);
                int n = se.optInt("season_number");
                if (n == 0 && seasons.length() > 1) continue;
                TextView c = Ui.text(this, n == 0 ? "Especiales" : "Temporada " + n, 13, Ui.FG);
                c.setPadding(dp(14), dp(7), dp(14), dp(7));
                c.setBackground(Ui.outline(this, 16));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.rightMargin = dp(8);
                chips.addView(c, lp);
                all.add(c);
                c.setOnClickListener(v -> {
                    for (TextView o : all) o.setBackground(Ui.outline(this, 16));
                    c.setBackground(Ui.round(0xFF166534, dp(16)));
                    loadSeason(item, n, eps);
                });
                if (!se.optString("air_date").isEmpty() && se.optString("air_date").compareTo(java.time.LocalDate.now().toString()) <= 0) last = all.size() - 1;
            }
            if (!all.isEmpty()) all.get(Math.max(0, last)).performClick();
        } else {
            // the saga is about the film, not a picture of it: it goes in Información
            LinearLayout info = findViewById(R.id.saga);
            info.removeAllViews();
            JSONObject col = media.optJSONObject("belongs_to_collection");
            if (col != null) {
                TextView sh = Ui.mono(this, "Saga · " + col.optString("name"));
                sh.setPadding(0, dp(16), 0, dp(8));
                info.addView(sh);
                LinearLayout row = new LinearLayout(this);
                info.addView(row);
                work.submit(() -> {
                    try {
                        org.json.JSONArray parts = Tmdb.get(this, "/collection/" + col.optInt("id")).optJSONArray("parts");
                        java.util.List<JSONObject> l = new java.util.ArrayList<>();
                        for (int i = 0; parts != null && i < parts.length(); i++) if (!parts.getJSONObject(i).optString("poster_path").isEmpty()) l.add(Tmdb.item("movie", parts.getJSONObject(i)));
                        l.sort((a, b) -> a.optString("year").compareTo(b.optString("year")));
                        h.post(() -> { if (item == cur) row.addView(Ui.posterRow(this, imgs, h, l, 96, it -> select(it))); });
                    } catch (Exception ignored) { }
                });
            }
        }
        gallery(item, media, box);
    }

    void loadSeason(JSONObject item, int n, LinearLayout eps) {
        eps.removeAllViews();
        eps.addView(Ui.mono(this, "Cargando…"));
        work.submit(() -> {
            try {
                org.json.JSONArray a = Tmdb.get(this, "/tv/" + item.optInt("id") + "/season/" + n).optJSONArray("episodes");
                h.post(() -> {
                    if (item != cur) return;
                    eps.removeAllViews();
                    String today = java.time.LocalDate.now().toString();
                    for (int i = 0; a != null && i < a.length(); i++) {
                        JSONObject e = a.optJSONObject(i);
                        LinearLayout r = new LinearLayout(this);
                        r.setPadding(0, dp(10), 0, dp(10));
                        ImageView still = new ImageView(this);
                        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        still.setBackground(Ui.round(Ui.CARD, dp(8)));
                        still.setClipToOutline(true);
                        r.addView(still, new LinearLayout.LayoutParams(dp(120), dp(68)));
                        LinearLayout col = new LinearLayout(this);
                        col.setOrientation(LinearLayout.VERTICAL);
                        col.setPadding(dp(12), 0, 0, 0);
                        TextView t = Ui.bold(this, e.optInt("episode_number") + ". " + e.optString("name"), 14);
                        t.setMaxLines(2);
                        col.addView(t);
                        String date = e.optString("air_date");
                        boolean future = !date.isEmpty() && date.compareTo(today) > 0;
                        String meta = (date.isEmpty() ? "" : DiaryActivity.MONTHS[Integer.parseInt(date.substring(5, 7)) - 1].substring(0, 3).toLowerCase() + " " + Integer.parseInt(date.substring(8)) + ", " + date.substring(0, 4))
                                + (e.optInt("runtime") > 0 ? " · " + e.optInt("runtime") + " min" : "")
                                + (e.optDouble("vote_average") > 0 && !future ? " · ★ " + String.format(java.util.Locale.US, "%.1f", e.optDouble("vote_average")) : "");
                        col.addView(Ui.text(this, future ? "Sale el " + meta : meta, 12, future ? Ui.LIVE : Ui.DIM));
                        TextView ov = Ui.text(this, e.optString("overview"), 12, Ui.SOFT);
                        ov.setMaxLines(2);
                        ov.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        ov.setOnClickListener(v -> ov.setMaxLines(ov.getMaxLines() == 2 ? 40 : 2));
                        if (!e.optString("overview").isEmpty()) col.addView(ov);
                        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
                        eps.addView(r);
                        String sp = e.optString("still_path");
                        if (!sp.isEmpty()) imgs.submit(() -> { Bitmap b = Img.get(this, sp, "w300", dp(120)); h.post(() -> { if (b != null) still.setImageBitmap(b); }); });
                    }
                    if (a == null || a.length() == 0) eps.addView(Ui.text(this, "Sin episodios publicados todavía.", 13, Ui.SOFT));
                });
            } catch (Exception e) { h.post(() -> { eps.removeAllViews(); eps.addView(Ui.text(this, "No se pudieron cargar los episodios.", 13, Ui.SOFT)); }); }
        });
    }

    /** Scenes two by two, then posters three by three. Tap to see it big; keep pressed to make it this title's background. */
    void gallery(JSONObject item, JSONObject media, LinearLayout box) {
        JSONObject im = media.optJSONObject("images");
        java.util.List<String> wide = paths(im, "backdrops"), tall = paths(im, "posters"), all = new java.util.ArrayList<>(wide);
        all.addAll(tall);
        if (all.isEmpty()) { if (!Pick.tv(item)) { TextView none = Ui.text(this, "Aún no hay imágenes de este título.", 14, Ui.SOFT); none.setPadding(0, dp(16), 0, 0); box.addView(none); } return; }
        int w = Math.min(12, wide.size()), t = Math.min(12, tall.size());
        View sp = new View(this);
        box.addView(sp, new LinearLayout.LayoutParams(1, dp(8)));
        LinearLayout a = column(box), b = column(box);
        photos(item, a, wide.subList(0, w), all, wide.size(), 2);
        photos(item, b, tall.subList(0, t), all, wide.size(), 3);
        if (w + t < all.size()) {
            TextView more = Ui.bold(this, "Ver las " + all.size() + " imágenes", 14);
            more.setTextColor(Ui.LIVE);
            more.setGravity(android.view.Gravity.CENTER);
            more.setPadding(0, dp(16), 0, dp(16));
            more.setOnClickListener(v -> {
                box.removeView(more);
                a.removeAllViews();
                b.removeAllViews();
                photos(item, a, wide, all, wide.size(), 2);
                photos(item, b, tall, all, wide.size(), 3);
            });
            box.addView(more);
        }
        if (!Store.s(this, "bg_" + Store.key(item)).isEmpty()) {
            TextView reset = Ui.text(this, "Volver al fondo original", 13, Ui.LIVE);
            reset.setGravity(android.view.Gravity.CENTER);
            reset.setPadding(0, dp(10), 0, dp(10));
            reset.setOnClickListener(v -> { Store.put(this, "bg_" + Store.key(item), ""); select(item); });
            box.addView(reset);
        }
    }

    private LinearLayout column(LinearLayout box) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        box.addView(c);
        return c;
    }

    /** At most 60 of each: some titles have hundreds. */
    static java.util.List<String> paths(JSONObject images, String kind) {
        java.util.List<String> l = new java.util.ArrayList<>();
        org.json.JSONArray a = images == null ? null : images.optJSONArray(kind);
        for (int i = 0; a != null && i < a.length() && l.size() < 60; i++) { String p = a.optJSONObject(i).optString("file_path"); if (!p.isEmpty() && !l.contains(p)) l.add(p); }
        return l;
    }

    void photos(JSONObject item, LinearLayout into, java.util.List<String> l, java.util.List<String> all, int wides, int cols) {
        int gap = dp(8), full = getResources().getDisplayMetrics().widthPixels - dp(32), w = (full - gap * (cols - 1)) / cols, hgt = cols == 2 ? w * 9 / 16 : w * 3 / 2;
        LinearLayout row = null;
        for (int i = 0; i < l.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.topMargin = gap;
                into.addView(row, rl);
            }
            String path = l.get(i);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(Ui.CARD, dp(10)));
            iv.setClipToOutline(true);
            iv.setContentDescription("Imagen " + (all.indexOf(path) + 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, hgt);
            if (i % cols > 0) lp.leftMargin = gap;
            row.addView(iv, lp);
            iv.setOnClickListener(v -> big(item, all, wides, all.indexOf(path)));
            iv.setOnLongClickListener(v -> { background(item, path); return true; });
            imgs.submit(() -> { Bitmap b = Img.get(this, path, cols == 2 ? "w300" : "w185", w); h.post(() -> { if (b != null) iv.setImageBitmap(b); }); });
        }
    }

    void background(JSONObject item, String path) {
        Store.put(this, "bg_" + Store.key(item), path);
        Remind.toast(this, "Fondo cambiado");
        extra.submit(() -> { Bitmap b = Img.get(this, path, "w1280", 1080); h.post(() -> { if (item == cur && b != null) { backdrop.setImageBitmap(b); scroll.smoothScrollTo(0, 0); } }); });
    }

    /** One picture filling the screen: swipe for the next, tap to close, keep pressed for background. */
    void big(JSONObject item, java.util.List<String> all, int wides, int start) {
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(iv, new android.widget.FrameLayout.LayoutParams(-1, -1));
        TextView n = Ui.text(this, "", 13, Ui.SOFT);
        n.setGravity(android.view.Gravity.CENTER);
        android.widget.FrameLayout.LayoutParams nl = new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM);
        nl.bottomMargin = dp(28);
        root.addView(n, nl);
        int[] at = {start};
        Runnable show = () -> {
            int k = at[0];
            String path = all.get(k);
            n.setText((k + 1) + " de " + all.size() + "\nMantén presionada para usarla de fondo");
            iv.setImageBitmap(null);
            extra.submit(() -> {
                Bitmap small = Img.get(this, path, k < wides ? "w300" : "w185", dp(176));
                h.post(() -> { if (at[0] == k && iv.getDrawable() == null) iv.setImageBitmap(small); });
                Bitmap b = Img.get(this, path, k < wides ? "w1280" : "w780", 1080);
                h.post(() -> { if (at[0] == k && b != null) iv.setImageBitmap(b); });
            });
        };
        android.view.GestureDetector g = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(android.view.MotionEvent e) { d.dismiss(); return true; }
            @Override public void onLongPress(android.view.MotionEvent e) { background(item, all.get(at[0])); d.dismiss(); }
            @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) < Math.abs(vy)) { d.dismiss(); return true; }
                int to = at[0] + (vx < 0 ? 1 : -1);
                if (to >= 0 && to < all.size()) { at[0] = to; show.run(); }
                return true;
            }
        });
        root.setOnTouchListener((v, e) -> g.onTouchEvent(e));
        d.setContentView(root);
        show.run();
        d.show();
    }

    void renderReviews(JSONObject item, org.json.JSONArray a) {
        if (item != cur) return;
        LinearLayout box = findViewById(R.id.reviews);
        box.removeAllViews();
        String[] r = Pick.rates(item);
        View sp = new View(this);
        box.addView(sp, new LinearLayout.LayoutParams(1, dp(10)));
        if (a.length() == 0) { box.addView(Ui.text(this, "Aún no hay críticas en TMDB para este título.", 14, Ui.SOFT)); return; }
        for (int i = 0; i < Math.min(8, a.length()); i++) {
            JSONObject x = a.optJSONObject(i);
            JSONObject ad = x.optJSONObject("author_details");
            double rating = ad == null ? 0 : ad.optDouble("rating", 0);
            TextView who = Ui.bold(this, x.optString("author") + (rating > 0 ? "   ★ " + String.valueOf(rating).replace(".0", "") : ""), 14);
            who.setPadding(0, dp(16), 0, dp(4));
            box.addView(who);
            TextView body = Ui.text(this, x.optString("es", x.optString("content")).replaceAll("<[^>]+>", "").replaceAll("[*_]{1,3}", ""), 13, Ui.SOFT);
            body.setLineSpacing(0, 1.2f);
            body.setMaxLines(5);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            body.setOnClickListener(v -> body.setMaxLines(body.getMaxLines() == 5 ? 400 : 5));
            box.addView(body);
        }
    }

    void tab(boolean info) { tab(info ? 0 : 1); }

    void tab(int which) {
        tabNow = which;
        if (which == 3) drawCine(null);
        int[] ids = {R.id.tab_info, R.id.tab_cast, R.id.tab_rev, R.id.tab_cine};
        View[] boxes = {findViewById(R.id.info_box), cast, findViewById(R.id.reviews), findViewById(R.id.cine_box)};
        for (int i = 0; i < 4; i++) {
            boxes[i].setVisibility(i == which ? View.VISIBLE : View.GONE);
            TextView t = findViewById(ids[i]);
            t.setTextColor(i == which ? Ui.FG : Ui.DIM);
            t.setBackgroundResource(i == which ? R.drawable.tab_on : 0);
        }
    }

    // ---------- Cartelera: only when the film is on at a Cine Colombia in Medellín ----------
    /** Cinemas that have it: {slug, its path in their site}. */
    final java.util.List<String[]> cines = new java.util.ArrayList<>();
    android.webkit.WebView cineWeb;
    int tabNow;
    final java.util.concurrent.ExecutorService cineWork = java.util.concurrent.Executors.newSingleThreadExecutor();

    void clearCine() {
        if (tabNow == 3) tab(0);
        cines.clear();
        if (cineWeb != null) { ((android.view.ViewGroup) cineWeb.getParent()).removeView(cineWeb); cineWeb.destroy(); cineWeb = null; }
        ((LinearLayout) findViewById(R.id.cine_box)).removeAllViews();
        findViewById(R.id.tab_cine).setVisibility(View.GONE);
        tabSizes(false);
    }

    /** Four names fit by giving each the room its letters need. */
    void tabSizes(boolean four) {
        for (int id : new int[]{R.id.tab_info, R.id.tab_cast, R.id.tab_rev, R.id.tab_cine}) {
            TextView t = findViewById(id);
            ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = four ? t.length() + 2 : 1;
            t.setTextSize(four ? 11 : 12);
            t.setLetterSpacing(four ? 0.03f : 0.12f);
            t.setSingleLine(true);
            t.requestLayout();
        }
    }

    void loadCine(JSONObject item) {
        if (Pick.tv(item) || !"CO".equalsIgnoreCase(Store.s(this, "country", "CO"))) return;
        String mine = Cartelera.slug(this);
        java.util.List<String> order = new java.util.ArrayList<>();
        order.add(mine);
        // the other five only for something recent: an old film is hardly ever on
        String y = item.optString("year");
        if (!y.isEmpty() && y.compareTo(String.valueOf(java.time.LocalDate.now().getYear() - 1)) >= 0) for (String[] c : Cartelera.CINES) if (!c[0].equals(mine)) order.add(c[0]);
        for (String slug : order) {
            if (isDestroyed() || item != cur) return;
            JSONObject x = Cartelera.at(this, slug, item);
            if (x == null) continue;
            h.post(() -> {
                if (item != cur || isDestroyed()) return;
                cines.add(new String[]{slug, x.optString("cinePath"), x.optString("cineDay")});
                findViewById(R.id.tab_cine).setVisibility(View.VISIBLE);
                tabSizes(true);
                if (tabNow == 3) drawCine(null);
            });
        }
    }

    /** The cinemas on top; below, the chosen one's own page already at this film's hours. */
    void drawCine(String slug) {
        LinearLayout box = findViewById(R.id.cine_box);
        boolean fresh = slug != null || cineWeb == null;
        String[] on = cines.get(0);
        for (String[] c : cines) if (c[0].equals(slug == null ? box.getTag() : slug)) on = c;
        box.setTag(on[0]);
        if (fresh && cineWeb != null) { box.removeView(cineWeb); cineWeb.destroy(); cineWeb = null; }
        if (box.getChildCount() > 0 && box.getChildAt(0) != cineWeb) box.removeViewAt(0);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        if (on[2].compareTo(java.time.LocalDate.now().toString()) > 0) {
            TextView soon = Ui.bold(this, "Estreno: " + LibraryActivity.dayLabel(on[2]), 14);
            soon.setPadding(0, dp(14), 0, 0);
            top.addView(soon);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setPadding(0, dp(14), 0, dp(12));
        LinearLayout chips = new LinearLayout(this);
        hs.addView(chips);
        for (String[] c : cines) {
            TextView t = Ui.text(this, Cartelera.name(c[0]), 13, Ui.FG);
            t.setPadding(dp(14), dp(7), dp(14), dp(7));
            t.setBackground(c == on ? Ui.round(0xFF166534, dp(16)) : Ui.outline(this, 16));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            chips.addView(t, lp);
            t.setOnClickListener(v -> drawCine(c[0]));
        }
        top.addView(hs);
        box.addView(top, 0);
        if (!fresh) return;
        cineWeb = WebActivity.page(this, Cartelera.SITE + on[0], on[1]);
        cineWeb.setBackground(Ui.round(Ui.CARD, dp(16)));
        cineWeb.setClipToOutline(true);
        // inside this page the finger moves the cinema's page, not ours
        cineWeb.setOnTouchListener((v, e) -> { v.getParent().requestDisallowInterceptTouchEvent(true); return false; });
        box.addView(cineWeb, new LinearLayout.LayoutParams(-1, dp(440)));
    }

    void fact(String k, String v) {
        if (v == null || v.isEmpty() || v.equals("0")) return;
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView a = Ui.text(this, k, 13, Ui.DIM);
        row.addView(a, new LinearLayout.LayoutParams(dp(130), -2));
        TextView b = Ui.text(this, v, 13, Ui.FG);
        row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        if (v.startsWith("http")) { b.setTextColor(Ui.LIVE); b.setOnClickListener(x -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(v)))); }
        facts.addView(row);
    }

    static String money(long v) { return v <= 0 ? "" : "US$" + String.format(java.util.Locale.ROOT, "%,d", v).replace(',', '.'); }

    void renderFacts(JSONObject d) {
        facts.removeAllViews();
        if (d == null) return;
        if (!d.optString("tagline").isEmpty()) {
            TextView t = Ui.text(this, "“" + d.optString("tagline") + "”", 14, Ui.SOFT);
            t.setTypeface(null, Typeface.ITALIC);
            t.setPadding(0, 0, 0, dp(4));
            facts.addView(t);
        }
        org.json.JSONArray prov = d.optJSONArray("providers");
        if (prov != null && prov.length() > 0) {
            facts.addView(head("Dónde ver"));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            hs.addView(row);
            java.util.Set<String> my = Plat.mine(this);
            int[] at = {0};
            for (int i = 0; i < prov.length(); i++) {
                JSONObject x = prov.optJSONObject(i);
                if (x.optString("name").toLowerCase().contains("channel")) continue;
                boolean own = my.contains(Plat.clean(x.optString("name")));
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                ImageView iv = new ImageView(this);
                iv.setBackground(Ui.round(Ui.CARD, dp(12)));
                iv.setClipToOutline(true);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                col.addView(iv, new LinearLayout.LayoutParams(dp(52), dp(52)));
                boolean inc = "incluida".equals(x.optString("kind"));
                TextView k = Ui.text(this, own ? "La tienes" : inc ? "" : x.optString("kind"), 10, own ? Ui.LIVE : Ui.DIM);
                k.setPadding(0, dp(4), 0, 0);
                col.addView(k);
                row.addView(col, own ? at[0]++ : row.getChildCount(), new LinearLayout.LayoutParams(dp(66), -2));
                String u = providerUrl(x.optString("name"), cur.optString("title")), fb = d.optString("provLink");
                col.setOnClickListener(v -> { String go = u != null ? u : fb; if (!go.isEmpty()) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(go))); });
                String logo = x.optString("logo");
                if (!logo.isEmpty()) imgs.submit(() -> { Bitmap bm = Img.get(this, logo, "w92", dp(52)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
            }
            facts.addView(hs);
        }
        org.json.JSONArray crew = Pick.crew(d.optJSONArray("crew"));
        if (crew != null && crew.length() > 0) {
            facts.addView(head("Equipo destacado"));
            GridLayout g = new GridLayout(this);
            g.setColumnCount(2);
            int w = (getResources().getDisplayMetrics().widthPixels - dp(32)) / 2;
            for (int i = 0; i < crew.length(); i++) {
                JSONObject x = crew.optJSONObject(i);
                LinearLayout c = new LinearLayout(this);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setPadding(0, dp(6), dp(8), dp(6));
                c.addView(Ui.bold(this, x.optString("name"), 14));
                c.addView(Ui.text(this, x.optString("job"), 12, Ui.DIM));
                int pid = x.optInt("id");
                if (pid > 0) c.setOnClickListener(v -> startActivity(new Intent(this, PersonActivity.class).putExtra("id", pid)));
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                lp.width = w;
                g.addView(c, lp);
            }
            facts.addView(g);
        }
        org.json.JSONArray recs = d.optJSONArray("recs");
        if (recs != null && recs.length() > 0) {
            facts.addView(head("Relacionadas"));
            java.util.List<JSONObject> l = new java.util.ArrayList<>();
            for (int i = 0; i < recs.length(); i++) l.add(recs.optJSONObject(i));
            HorizontalScrollView row = Ui.posterRow(this, imgs, h, l, 104, it -> { stopVoice(); JSONObject mine = Store.find(this, Store.key(it)); select(mine != null ? mine : it); scroll.smoothScrollTo(0, 0); });
            row.setPadding(0, 0, 0, 0);
            ((LinearLayout) row.getChildAt(0)).setPadding(0, 0, 0, 0);
            facts.addView(row);
        }
    }

    TextView head(String t) {
        TextView v = Ui.bold(this, t, 17);
        v.setPadding(0, dp(22), 0, dp(10));
        return v;
    }

    static final java.util.Map<String, String> LANGS = new java.util.HashMap<>();
    static { String[] l = {"en", "Inglés", "es", "Español", "fr", "Francés", "it", "Italiano", "de", "Alemán", "ja", "Japonés", "ko", "Coreano", "pt", "Portugués", "zh", "Chino", "ru", "Ruso", "sv", "Sueco", "da", "Danés", "no", "Noruego", "hi", "Hindi", "pl", "Polaco", "tr", "Turco"}; for (int i = 0; i < l.length; i += 2) LANGS.put(l[i], l[i + 1]); }
    static final java.util.Map<String, String> FLAGS = new java.util.HashMap<>();
    static { FLAGS.put("CO", "🇨🇴 Colombia"); FLAGS.put("US", "🇺🇸 Estados Unidos"); FLAGS.put("ES", "🇪🇸 España"); FLAGS.put("MX", "🇲🇽 México"); }

    static String niceDate(String iso) {
        try { java.time.LocalDate d = java.time.LocalDate.parse(iso); return d.getDayOfMonth() + " de " + d.getMonth().getDisplayName(java.time.format.TextStyle.FULL, new java.util.Locale("es")) + " de " + d.getYear(); }
        catch (Exception e) { return iso; }
    }

    /** ⓘ sheet: technical data, release dates by country, studios. */
    void infoSheet() {
        if (cur == null) return;
        JSONObject d = cur.optJSONObject("details");
        if (d == null) return;
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(20));
        sv.addView(box);
        TextView t = Ui.bold(this, cur.optString("title"), 18);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(10));
        box.addView(t);
        int rt = Pick.runtime(cur);
        infoRow(box, "Duración", rt > 0 ? (rt / 60 > 0 ? rt / 60 + "h " : "") + rt % 60 + "m" : "");
        infoRow(box, "Idioma original", LANGS.getOrDefault(d.optString("lang"), d.optString("lang").toUpperCase()));
        infoRow(box, "Título original", d.optString("original"));
        infoRow(box, "País", Pick.join(d.optJSONArray("countries"), ", "));
        infoRow(box, "Presupuesto", money(d.optLong("budget")));
        infoRow(box, "Recaudación", money(d.optLong("revenue")));
        if (Pick.tv(cur)) { infoRow(box, "Temporadas", String.valueOf(d.optInt("seasons"))); infoRow(box, "Episodios", String.valueOf(d.optInt("episodes"))); infoRow(box, "Cadena", Pick.join(d.optJSONArray("networks"), ", ")); }
        infoRow(box, "Estado", d.optString("status").replace("Released", "Estrenada").replace("Ended", "Terminada").replace("Returning Series", "En emisión").replace("Canceled", "Cancelada").replace("In Production", "En producción").replace("Post Production", "Posproducción"));
        org.json.JSONArray rel = d.optJSONArray("releases");
        if (rel != null && rel.length() > 0) {
            box.addView(head("Estrenos"));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            hs.addView(row);
            java.util.Set<String> shown = new java.util.HashSet<>();
            for (int i = 0; i < rel.length(); i++) {
                JSONObject x = rel.optJSONObject(i);
                if (!shown.add(x.optString("country") + x.optString("kind"))) continue;
                LinearLayout c = new LinearLayout(this);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setBackground(Ui.round(Ui.CARD, dp(12)));
                c.setPadding(dp(14), dp(10), dp(14), dp(10));
                c.addView(Ui.text(this, FLAGS.getOrDefault(x.optString("country"), x.optString("country")), 12, Ui.DIM));
                c.addView(Ui.bold(this, niceDate(x.optString("date")), 15));
                c.addView(Ui.text(this, x.optString("kind"), 12, Ui.DIM));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.rightMargin = dp(8);
                row.addView(c, lp);
            }
            box.addView(hs);
        }
        org.json.JSONArray comp = d.optJSONArray("companies");
        if (comp != null && comp.length() > 0) {
            box.addView(head("Estudios"));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            hs.addView(row);
            for (int i = 0; i < comp.length(); i++) {
                TextView c = Ui.text(this, comp.optString(i), 13, Ui.FG);
                c.setBackground(Ui.round(Ui.CARD, dp(8)));
                c.setPadding(dp(12), dp(7), dp(12), dp(7));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.rightMargin = dp(8);
                row.addView(c, lp);
            }
            box.addView(hs);
        }
        android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        sv.setBackground(Ui.round(0xFF141416, dp(20)));
        dlg.setContentView(sv);
        dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dlg.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels - dp(24), -2);
        dlg.show();
    }

    void infoRow(LinearLayout box, String k, String v) {
        if (v == null || v.isEmpty() || v.equals("0")) return;
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, dp(12), 0, dp(12));
        r.addView(Ui.text(this, k, 14, Ui.DIM), new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = Ui.bold(this, v, 14);
        b.setGravity(Gravity.RIGHT);
        r.addView(b, new LinearLayout.LayoutParams(0, -2, 1.3f));
        box.addView(r);
        View line = new View(this);
        line.setBackgroundColor(0xFF27272A);
        box.addView(line, new LinearLayout.LayoutParams(-1, 1));
    }

    void renderMore(JSONObject item, org.json.JSONArray a) {
        if (item != cur) return;
        more.removeAllViews();
        JSONObject d = item.optJSONObject("details");
        String who = d == null ? "" : d.optString("director").split(",")[0];
        moreHead.setText(a.length() == 0 || who.isEmpty() ? "" : "Más de " + who);
        moreHead.setVisibility(a.length() == 0 ? View.GONE : View.VISIBLE);
        int w = dp(104);
        for (int i = 0; i < a.length(); i++) {
            JSONObject it = a.optJSONObject(i);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            ImageView iv = new ImageView(this);
            iv.setBackgroundResource(R.drawable.poster_bg);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            col.addView(iv, new LinearLayout.LayoutParams(w, w * 3 / 2));
            TextView t = new TextView(this);
            t.setText(it.optString("title"));
            t.setTextColor(0xFFF4F4F5);
            t.setTextSize(12);
            t.setMaxLines(1);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView y = new TextView(this);
            y.setText(it.optString("year"));
            y.setTextColor(0xFFA1A1AA);
            y.setTextSize(11);
            col.addView(t, new LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT));
            col.addView(y);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);
            more.addView(col, lp);
            col.setOnClickListener(v -> {
                JSONObject mine = Store.find(this, Store.key(it));
                stopVoice();
                select(mine != null ? mine : it);
            });
            imgs.submit(() -> { Bitmap bm = Img.get(this, it.optString("poster"), "w342", w); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        }
    }

    /** Plays the YouTube trailer in a small window inside the app; "Abrir en YouTube" if it can't be embedded. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    void trailer() {
        JSONObject d = cur == null ? null : cur.optJSONObject("details");
        if (d == null || d.optString("trailer").isEmpty()) return;
        String key = d.optString("trailer");
        android.webkit.WebView web = new android.webkit.WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        web.setWebChromeClient(new android.webkit.WebChromeClient());
        web.setBackgroundColor(0xFF000000);
        String html = "<html><body style='margin:0;background:#000'><iframe width='100%' height='100%' style='position:absolute;inset:0;border:0' "
                + "src='https://www.youtube.com/embed/" + key + "?autoplay=1&playsinline=1&rel=0&hl=es&cc_lang_pref=es&cc_load_policy=1' allow='autoplay; encrypted-media; picture-in-picture' allowfullscreen></iframe></body></html>";
        web.loadDataWithBaseURL("https://lumacine.app", html, "text/html", "utf-8", null);
        int w = getResources().getDisplayMetrics().widthPixels - dp(32);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.addView(web, new android.widget.FrameLayout.LayoutParams(w, w * 9 / 16));
        stopVoice();
        android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setView(box)
                .setNegativeButton("Cerrar", null)
                .setPositiveButton("Abrir en YouTube", (x, y) -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + key))))
                .create();
        dlg.setOnDismissListener(x -> web.destroy());
        dlg.show();
    }

    void toggleFab() {
        View m = findViewById(R.id.fab_menu), sh = findViewById(R.id.fab_shade);
        boolean open = m.getVisibility() != View.VISIBLE;
        m.setVisibility(open ? View.VISIBLE : View.GONE);
        sh.setVisibility(open ? View.VISIBLE : View.GONE);
        findViewById(R.id.fab).animate().rotation(open ? 45 : 0).setDuration(150).start();
        if (open) {
            boolean wl = state != null && state.optBoolean("watchlist");
            ((TextView) ((LinearLayout) findViewById(R.id.m_watch)).getChildAt(0)).setText(wl ? "Quitar de la watchlist" : "Añadir a la watchlist");
            boolean seen = state != null && state.opt("rated") instanceof JSONObject;
            boolean rem = cur != null && Remind.any(this, cur);
            boolean pin = cur != null && Store.key(cur).equals(Store.s(this, "w_pinned"));
            ((TextView) ((LinearLayout) findViewById(R.id.m_remind)).getChildAt(0)).setText(rem ? "Cambiar o quitar el aviso" : "Avisarme…");
            mark(R.id.m_watch, wl); mark(R.id.m_seen, seen); mark(R.id.m_remind, rem); mark(R.id.m_pin, pin);
        }
    }

    /** Marked actions show a green filled circle with a dark icon. */
    void mark(int id, boolean on) {
        ImageView i = (ImageView) ((LinearLayout) findViewById(id)).getChildAt(1);
        i.setBackgroundTintList(on ? android.content.res.ColorStateList.valueOf(Ui.LIVE) : null);
        if (on) i.setColorFilter(0xFF050506); else i.clearColorFilter();
    }

    void toggleWatch() {
        if (cur == null) return;
        final JSONObject item = cur;
        boolean on = state != null && state.optBoolean("watchlist");
        work.submit(() -> {
            try {
                Tmdb.watchlist(this, item, !on);
                if (on) Ui.WATCH.remove(Store.key(item)); else Ui.WATCH.add(Store.key(item));
                loadState(item);
                h.post(() -> Remind.toast(this, on ? "Quitada de la watchlist" : "Añadida a la watchlist"));
            } catch (Exception e) { h.post(() -> Remind.toast(this, "No se pudo: " + e.getMessage())); }
        });
    }

    void pickList(JSONObject item) {
        Lists.pick(this, "Añadir a…", new java.util.HashSet<>(), l -> Lists.run(this, java.util.Collections.singletonList(item), "", l, false, () -> { }));
    }

    void loadState(JSONObject item) {
        try {
            JSONObject st = Tmdb.state(this, item);
            h.post(() -> { if (item == cur) { state = st; show(); } });
        } catch (Exception ignored) { }
    }

    void buildChips() {
        chips.removeAllViews();
        for (String[] ch : Pick.chips(this)) {
            TextView t = new TextView(this, null, 0, R.style.Pill);
            t.setText(ch[1]);
            t.setTag(ch[0]);
            t.setOnClickListener(v -> { Store.put(this, "chip", (String) v.getTag()); renderGrid(); });
            chips.addView(t, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    void renderGrid() {
        if (chips.getChildCount() == 0) buildChips();
        String chip = Store.s(this, "chip"), q = Store.s(this, "query").trim();
        for (int i = 0; i < chips.getChildCount(); i++) {
            TextView t = (TextView) chips.getChildAt(i);
            boolean on = chip.equals(t.getTag());
            t.setBackgroundResource(on ? R.drawable.pill_on : R.drawable.pill);
            t.setTextColor(on ? 0xFF050506 : 0xFFF4F4F5);
        }
        List<JSONObject> l = Pick.explore(this);
        gridLabel.setText((Math.min(9, l.size()) + " de " + l.size() + (q.isEmpty() ? "" : " · " + q)).toUpperCase());
        grid.removeAllViews();
        int w = (getResources().getDisplayMetrics().widthPixels - dp(32) - dp(12)) / 3;
        for (int i = 0; i < Math.min(9, l.size()); i++) {
            JSONObject it = l.get(i);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundResource(R.drawable.poster_bg);
            iv.setClipToOutline(true);
            iv.setContentDescription(it.optString("title"));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.height = w * 3 / 2;
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            grid.addView(iv, lp);
            iv.setOnClickListener(v -> { stopVoice(); select(it); });
            imgs.submit(() -> {
                Bitmap bm = Img.get(this, it.optString("poster"), "w342", w);
                h.post(() -> { if (bm != null) iv.setImageBitmap(bm); });
            });
        }
    }

    void aiSearch(String q) {
        if (q.trim().isEmpty()) return;
        gridLabel.setText("BUSCANDO CON IA…");
        voice.submit(() -> {
            try {
                List<String> ids = Narrator.search(this, q);
                Store.put(this, "ai_q", q.trim());
                Store.put(this, "ai_ids", android.text.TextUtils.join(",", ids));
                h.post(this::renderGrid);
            } catch (Exception e) {
                h.post(() -> gridLabel.setText(("No se pudo: " + e.getMessage()).toUpperCase()));
            }
        });
    }

    void narrate() {
        if (cur == null) return;
        if (player != null || (tts != null && tts.isSpeaking())) { stopVoice(); return; }
        final JSONObject item = cur;
        bNarrate.setAlpha(0.5f);
        voice.submit(() -> {
            try {
                File f = Narrator.audio(this, item);
                h.post(() -> {
                    bNarrate.setAlpha(1f);
                    if (item != cur) return;
                    try {
                        player = new MediaPlayer();
                        player.setDataSource(f.getPath());
                        player.prepare();
                        player.setOnCompletionListener(m -> stopVoice());
                        player.start();
                        float sp = Narrator.speed(f);
                        if (sp != 1f) try { player.setPlaybackParams(player.getPlaybackParams().setSpeed(sp)); } catch (Exception ignored) { }
                        bNarrate.setImageResource(R.drawable.ic_stop);
                    } catch (Exception e) { stopVoice(); status.setText("No se pudo reproducir"); }
                });
            } catch (Exception e) {
                // OpenAI voice unavailable (no key, no connection…): read the text with the phone's own voice.
                String t;
                try { t = Narrator.text(this, item); } catch (Exception e2) { t = ""; }
                final String say = t;
                h.post(() -> {
                    bNarrate.setAlpha(1f);
                    if (say.isEmpty()) { status.setText(e.getMessage()); return; }
                    speakLocal(say);
                });
            }
        });
    }

    void speakLocal(String t) {
        bNarrate.setImageResource(R.drawable.ic_stop);
        if (tts != null) { tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "cine"); return; }
        tts = new TextToSpeech(this, st -> {
            if (st != TextToSpeech.SUCCESS) { stopVoice(); return; }
            tts.setLanguage(new Locale("es", "US"));
            tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "cine");
        });
    }

    void askSeen() {
        if (cur == null) return;
        final JSONObject item = cur;
        JSONObject r = state == null ? null : state.optJSONObject("rated");
        Double known = Ui.MINE.get(Store.key(item));
        double now = r != null ? r.optDouble("value", 0) : known == null ? 0 : known;
        RateSheet.show(this, item.optString("title"), now, score -> {
            askMood(item);
            status.setText("Guardando en TMDB…");
            stopVoice();
            work.submit(() -> {
                String p = Tmdb.markSeen(this, item, score);
                h.post(() -> {
                    status.setText(p.isEmpty() ? "Listo: «" + item.optString("title") + "» pasó a vistas" + (score > 0 ? " con " + RateSheet.num(score) : "") + "."
                            : "Guardado, pero falló:" + " " + p);
                    // stay on the film you just rated
                    if (item == cur) { show(); extra.submit(() -> loadState(item)); }
                    renderGrid();
                });
                CineWidget.refresh(this);
            });
        }, () -> work.submit(() -> {
            String msg = "Valoración eliminada.";
            try { Tmdb.unrate(this, item); } catch (Exception e) { msg = "No se pudo eliminar: " + e.getMessage(); }
            String m = msg;
            h.post(() -> { status.setText(m); android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_SHORT).show(); if (item == cur) extra.submit(() -> loadState(item)); });
        }));
    }

    static final String[] MOODS = {"❤️ La amé", "😂 Divertida", "🤯 Wow", "😢 Triste", "😱 Tensa", "🤔 Me dejó pensando", "😌 Reconfortante", "😐 Indiferente", "🥱 Aburrida"};

    /** Like Cinematics' private notes: how the film made you feel, kept on the phone. */
    void askMood(JSONObject item) {
        Ui.dialog(this, "¿Cómo te hizo sentir?")
                .setItems(MOODS, (d, w) -> Store.setMood(this, item, MOODS[w]))
                .setNegativeButton("Omitir", null)
                .show();
    }

    void stopVoice() {
        if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
        if (tts != null) tts.stop();
        if (bNarrate != null) { bNarrate.setImageResource(R.drawable.ic_sparkle); bNarrate.setAlpha(1f); }
    }
}
