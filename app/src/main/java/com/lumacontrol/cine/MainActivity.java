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
    TextView title, label, meta, people, providers, overview, status, gridLabel, moreHead, castHead;
    ImageView bNarrate;
    LinearLayout cast, more;
    JSONObject state;
    LinearLayout ratings, chips;
    GridLayout grid;
    EditText search;

    int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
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
        castHead = findViewById(R.id.cast_head);
        status = findViewById(R.id.status);
        gridLabel = findViewById(R.id.grid_label);
        ratings = findViewById(R.id.ratings);
        chips = findViewById(R.id.chips);
        grid = findViewById(R.id.grid);
        search = findViewById(R.id.search);
        bNarrate = findViewById(R.id.b_narrate);
        findViewById(R.id.settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.top_search).setOnClickListener(v -> {
            scroll.smoothScrollTo(0, findViewById(R.id.explore_head).getTop());
            search.requestFocus();
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search, 0);
        });
        findViewById(R.id.fab).setOnClickListener(v -> menu());
        findViewById(R.id.b_trailer).setOnClickListener(v -> trailer());
        findViewById(R.id.b_other).setOnClickListener(v -> { stopVoice(); select(Pick.next(this)); });
        findViewById(R.id.b_explore).setOnClickListener(v -> {
            Store.put(this, "shuffle", String.valueOf(System.nanoTime()));
            renderGrid();
            scroll.post(() -> scroll.smoothScrollTo(0, findViewById(R.id.explore_head).getTop()));
        });
        findViewById(R.id.b_fa).setOnClickListener(v -> {
            if (cur == null) return;
            JSONObject fa = cur.optJSONObject("fa");
            String u = fa != null && !fa.optString("url").isEmpty() ? fa.optString("url") : Ratings.searchUrl(cur);
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
        });
        bNarrate.setOnClickListener(v -> narrate());
        findViewById(R.id.b_seen).setOnClickListener(v -> askSeen());
        search.setText(Store.s(this, "query"));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable s) { Store.put(MainActivity.this, "query", s.toString()); renderGrid(); }
        });
        search.setOnEditorActionListener((v, id, e) -> { if (id == EditorInfo.IME_ACTION_SEARCH) aiSearch(search.getText().toString()); return true; });
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }

    @Override protected void onResume() {
        super.onResume();
        if (!Tmdb.connected(this)) {
            title.setText("Conecta tu lista");
            meta.setText("Toca el engranaje: pon tu clave de TMDB y conecta la cuenta donde Cinematics guarda tu lista.");
            return;
        }
        Intent i = getIntent();
        String key = i.getStringExtra("key");
        boolean narrate = i.getBooleanExtra("narrate", false), seenAsk = i.getBooleanExtra("seen", false);
        i.removeExtra("seen");
        i.removeExtra("key");
        i.removeExtra("narrate");
        if (key != null) Store.put(this, "current", key);
        buildChips();
        if (key != null || cur == null) select(Pick.tonight(this));
        else show();
        renderGrid();
        if (narrate) narrate();
        if (seenAsk) askSeen();
        if (Tmdb.stale(this) || Store.list(this).isEmpty()) sync();
    }

    @Override protected void onDestroy() { stopVoice(); if (tts != null) tts.shutdown(); super.onDestroy(); }

    void sync() {
        status.setText("Sincronizando tu lista…");
        work.submit(() -> {
            try {
                int n = Tmdb.sync(this);
                h.post(() -> {
                    status.setText(n + " títulos en tu lista · " + Store.s(this, "user"));
                    if (cur == null || Store.find(this, Store.key(cur)) == null) select(Pick.tonight(this));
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
        state = null;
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
            Ratings.fill(this, item);
            if (Store.find(this, Store.key(item)) != null) Store.saveItem(this, item);
            h.post(() -> { if (item == cur) show(); });
            loadState(item);
            org.json.JSONArray m = Tmdb.moreBy(this, item);
            h.post(() -> renderMore(item, m));
            CineWidget.refresh(this);
        });
        imgs.submit(() -> {
            String path = item.optString("backdrop").isEmpty() ? item.optString("poster") : item.optString("backdrop");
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
        meta.setText(Pick.meta(cur));
        people.setText(Pick.people(cur));
        providers.setText(Pick.providers(cur));
        overview.setText(cur.optString("overview"));
        ratings.removeAllViews();
        String[] r = Pick.rates(cur);
        String mine = "—";
        if (state != null && state.optInt("id") == cur.optInt("id")) {
            Object rated = state.opt("rated");
            if (rated instanceof JSONObject) mine = String.valueOf(((JSONObject) rated).optDouble("value")).replace(".0", "").replace('.', ',');
        }
        double tv = cur.optDouble("tmdbVote", 0);
        String[] vals = {mine, tv > 0 ? String.format(java.util.Locale.ROOT, "%.1f", tv).replace('.', ',') : "—", r[0], r[1], r[2], r[3]};
        String[] names = {"Tu nota", "TMDB", "IMDb", "R. Tomatoes", "Metascore", "FilmAffinity"};
        for (int i = 0; i < vals.length; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView v = new TextView(this);
            v.setText(i == 0 && !mine.equals("—") ? "★ " + mine : vals[i]);
            v.setTextColor(i == 0 && !mine.equals("—") ? 0xFF22C55E : 0xFFF4F4F5);
            v.setTextSize(18);
            v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            TextView n = new TextView(this);
            n.setText(names[i]);
            n.setTextColor(0xFFA1A1AA);
            n.setTextSize(10);
            n.setMaxLines(1);
            col.addView(v);
            col.addView(n);
            ratings.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        JSONObject d = cur.optJSONObject("details");
        findViewById(R.id.b_trailer).setVisibility(d != null && !d.optString("trailer").isEmpty() ? View.VISIBLE : View.GONE);
        renderCast(d == null ? null : d.optJSONArray("people"));
    }

    void renderCast(org.json.JSONArray a) {
        cast.removeAllViews();
        castHead.setVisibility(a == null || a.length() == 0 ? View.GONE : View.VISIBLE);
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(this);
            iv.setBackgroundResource(R.drawable.circle_bg);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            col.addView(iv, new LinearLayout.LayoutParams(dp(72), dp(72)));
            TextView n = new TextView(this);
            n.setText(p.optString("name"));
            n.setTextColor(0xFFF4F4F5);
            n.setTextSize(12);
            n.setGravity(Gravity.CENTER);
            n.setMaxLines(2);
            TextView role = new TextView(this);
            role.setText(p.optString("role"));
            role.setTextColor(0xFFA1A1AA);
            role.setTextSize(11);
            role.setGravity(Gravity.CENTER);
            role.setMaxLines(1);
            role.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(n, new LinearLayout.LayoutParams(dp(88), LinearLayout.LayoutParams.WRAP_CONTENT));
            col.addView(role, new LinearLayout.LayoutParams(dp(88), LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(92), LinearLayout.LayoutParams.WRAP_CONTENT);
            cast.addView(col, lp);
            String photo = p.optString("photo");
            if (!photo.isEmpty()) imgs.submit(() -> { Bitmap bm = Img.get(this, photo, "w185", dp(72)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        }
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

    void trailer() {
        JSONObject d = cur == null ? null : cur.optJSONObject("details");
        if (d == null || d.optString("trailer").isEmpty()) return;
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + d.optString("trailer"))));
    }

    /** Like Cinematics' + button: add to one of your lists, favourites, watchlist, or mark as seen. */
    void menu() {
        if (cur == null) return;
        final JSONObject item = cur;
        boolean fav = state != null && state.optBoolean("favorite"), wl = state != null && state.optBoolean("watchlist");
        String[] opts = {"Añadir a una lista…", fav ? "Quitar de favoritos" : "Añadir a favoritos", wl ? "Quitar de la watchlist" : "Añadir a la watchlist", "✓ Ya la vi"};
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(item.optString("title"))
                .setItems(opts, (dl, which) -> {
                    if (which == 0) pickList(item);
                    else if (which == 3) askSeen();
                    else work.submit(() -> {
                        try {
                            if (which == 1) Tmdb.favorite(this, item, !fav); else Tmdb.watchlist(this, item, !wl);
                            loadState(item);
                            h.post(() -> status.setText("Listo."));
                        } catch (Exception e) { h.post(() -> status.setText("No se pudo: " + e.getMessage())); }
                    });
                }).show();
    }

    void pickList(JSONObject item) {
        org.json.JSONArray a;
        try { a = new org.json.JSONArray(Store.s(this, "lists_json", "[]")); } catch (Exception e) { a = new org.json.JSONArray(); }
        if (a.length() == 0) { status.setText("No tienes listas en TMDB."); return; }
        String[] names = new String[a.length()], ids = new String[a.length()];
        for (int i = 0; i < a.length(); i++) { names[i] = a.optJSONObject(i).optString("name"); ids[i] = a.optJSONObject(i).optString("id"); }
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Añadir a…")
                .setItems(names, (dl, which) -> work.submit(() -> {
                    try {
                        Tmdb.addToList(this, ids[which], item);
                        h.post(() -> status.setText("Añadida a «" + names[which] + "»."));
                    } catch (Exception e) {
                        h.post(() -> status.setText(Pick.tv(item) ? "TMDB solo deja poner películas en listas." : "No se pudo (¿ya estaba?): " + e.getMessage()));
                    }
                })).show();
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
            t.setTextColor(on ? 0xFF0B0B0C : 0xFFF4F4F5);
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
                        bNarrate.setImageResource(R.drawable.ic_stop);
                    } catch (Exception e) { stopVoice(); status.setText("No se pudo reproducir"); }
                });
            } catch (Exception e) {
                // OpenAI voice unavailable (e.g. gpt-4o-mini-tts shuts down on 2027-01-06): read the text with the phone's own voice.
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
            tts.setLanguage(new Locale("es", "CO"));
            tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "cine");
        });
    }

    void askSeen() {
        if (cur == null) return;
        final JSONObject item = cur;
        String[] opts = {"10 · Obra maestra", "9", "8", "7", "6", "5", "4", "3", "2", "1", "Sin calificar"};
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Ya vi «" + item.optString("title") + "». ¿Qué nota le das?")
                .setItems(opts, (d, which) -> {
                    int score = which == 10 ? 0 : 10 - which;
                    status.setText("Guardando en TMDB…");
                    stopVoice();
                    work.submit(() -> {
                        String p = Tmdb.markSeen(this, item, score);
                        h.post(() -> {
                            status.setText(p.isEmpty() ? "Listo: «" + item.optString("title") + "» pasó a vistas" + (score > 0 ? " con " + score : "") + "."
                                    : "Guardado, pero falló:" + " " + p);
                            select(Pick.next(this));
                            renderGrid();
                        });
                        CineWidget.refresh(this);
                    });
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    void stopVoice() {
        if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; }
        if (tts != null) tts.stop();
        if (bNarrate != null) { bNarrate.setImageResource(R.drawable.ic_volume); bNarrate.setAlpha(1f); }
    }
}
