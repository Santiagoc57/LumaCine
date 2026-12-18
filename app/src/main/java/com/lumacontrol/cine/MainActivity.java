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
    TextView title, label, meta, people, providers, overview, why, status, gridLabel, bNarrate;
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
        why = findViewById(R.id.why);
        status = findViewById(R.id.status);
        gridLabel = findViewById(R.id.grid_label);
        ratings = findViewById(R.id.ratings);
        chips = findViewById(R.id.chips);
        grid = findViewById(R.id.grid);
        search = findViewById(R.id.search);
        bNarrate = findViewById(R.id.b_narrate);
        findViewById(R.id.settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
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
        if (it != null) Store.put(this, "current", Store.key(it));
        backdrop.setImageDrawable(null);
        show();
        scroll.smoothScrollTo(0, 0);
        if (it == null) return;
        final JSONObject item = it;
        work.submit(() -> {
            try { Tmdb.details(this, item); } catch (Exception e) { h.post(() -> status.setText("Sin detalles: " + e.getMessage())); }
            Ratings.fill(this, item);
            Store.saveItem(this, item);
            h.post(() -> { if (item == cur) show(); });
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
        String w = cur.optString("why");
        why.setText(w);
        why.setVisibility(w.isEmpty() ? View.GONE : View.VISIBLE);
        ratings.removeAllViews();
        String[] r = Pick.rates(cur), names = {"IMDb", "R. Tomatoes", "Metascore", "FilmAffinity"};
        for (int i = 0; i < 4; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView v = new TextView(this);
            v.setText(r[i]);
            v.setTextColor(0xFFF4F4F5);
            v.setTextSize(20);
            v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            TextView n = new TextView(this);
            n.setText(names[i]);
            n.setTextColor(0xFFA1A1AA);
            n.setTextSize(11);
            col.addView(v);
            col.addView(n);
            ratings.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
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
        bNarrate.setText("Preparando…");
        voice.submit(() -> {
            try {
                File f = Narrator.audio(this, item);
                h.post(() -> {
                    if (item != cur) { bNarrate.setText("▶  Narrar"); return; }
                    show();
                    try {
                        player = new MediaPlayer();
                        player.setDataSource(f.getPath());
                        player.prepare();
                        player.setOnCompletionListener(m -> stopVoice());
                        player.start();
                        bNarrate.setText("■  Detener");
                    } catch (Exception e) { stopVoice(); status.setText("No se pudo reproducir"); }
                });
            } catch (Exception e) {
                // OpenAI voice unavailable (e.g. gpt-4o-mini-tts shuts down on 2027-01-06): read the text with the phone's own voice.
                String t;
                try { t = Narrator.text(this, item); } catch (Exception e2) { t = ""; }
                final String say = t;
                h.post(() -> {
                    if (say.isEmpty()) { bNarrate.setText("▶  Narrar"); status.setText(e.getMessage()); return; }
                    show();
                    speakLocal(say);
                });
            }
        });
    }

    void speakLocal(String t) {
        bNarrate.setText("■  Detener");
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
        if (bNarrate != null) bNarrate.setText("▶  Narrar");
    }
}
