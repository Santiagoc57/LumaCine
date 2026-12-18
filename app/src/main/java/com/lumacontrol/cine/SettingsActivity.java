package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.*;

/** Keys (stored only on this phone) and the TMDB login that brings in the Cinematics list. */
public class SettingsActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    static final String[][] FIELDS = {
            {"tmdb", "Clave API de TMDB (v3)", "", "secret"},
            {"tmdb4", "Token de lectura de TMDB (para mandar series a tus listas)", "", "secret"},
            {"omdb", "Clave de OMDb (IMDb, Rotten, Metascore)", "", "secret"},
            {"openai", "Clave de OpenAI (narración y búsqueda)", "", "secret"},
            {"rapid", "Clave de RapidAPI (nota de FilmAffinity)", "", "secret"},
            {"country", "País para plataformas", "CO", ""},
            {"model", "Modelo de texto", "gpt-6-luna", ""},
            {"tts", "Modelo de voz", "gpt-audio-1.5", ""},
            {"voice", "Voz (coral, marin, nova, shimmer…)", "coral", ""}};
    /** Values that were defaults before and are now discontinued: cleared so the new default applies. */
    static final java.util.List<String> OLD = java.util.Arrays.asList("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1", "gpt-4o-mini-tts");
    final EditText[] edits = new EditText[FIELDS.length];
    TextView status, status4;
    LinearLayout listsBox;

    int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    TextView pill(String s, boolean on) {
        TextView t = new TextView(this, null, 0, on ? R.style.PillOn : R.style.Pill);
        t.setText(s);
        t.setTextSize(14);
        t.setPadding(dp(16), dp(11), dp(16), dp(11));
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(24), dp(16), dp(32));
        sv.addView(col);
        TextView mono = text("LUMA CINE · AJUSTES", 11, 0xFFA1A1AA);
        mono.setTypeface(android.graphics.Typeface.MONOSPACE);
        mono.setLetterSpacing(0.16f);
        col.addView(mono);
        TextView head = text("Tu lista,\nsin adivinar.", 30, 0xFFF4F4F5);
        head.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        head.setPadding(0, dp(8), 0, dp(16));
        col.addView(head);
        for (int i = 0; i < FIELDS.length; i++) {
            col.addView(text(FIELDS[i][1], 12, 0xFFA1A1AA));
            EditText e = new EditText(this);
            e.setSingleLine(true);
            e.setTextColor(0xFFF4F4F5);
            e.setHintTextColor(0xFF52525B);
            e.setHint(FIELDS[i][2].isEmpty() ? "pegar aquí" : FIELDS[i][2]);
            e.setBackgroundResource(R.drawable.search_bg);
            e.setPadding(dp(16), 0, dp(16), 0);
            if (!FIELDS[i][3].isEmpty()) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            String val = Store.s(this, FIELDS[i][0]);
            if (OLD.contains(val)) val = "";
            e.setText(val);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
            lp.setMargins(0, dp(4), 0, dp(12));
            col.addView(e, lp);
            edits[i] = e;
        }
        LinearLayout row = new LinearLayout(this);
        TextView connect = pill("Conectar TMDB", true), sync = pill("Sincronizar", false), back = pill("Listo", false);
        row.addView(connect);
        row.addView(sync);
        row.addView(back);
        col.addView(row);
        status = text("", 13, 0xFFA1A1AA);
        status.setPadding(0, dp(14), 0, 0);
        col.addView(status);
        TextView sh = text("\nSERIES EN TUS LISTAS", 11, 0xFFA1A1AA);
        sh.setTypeface(android.graphics.Typeface.MONOSPACE);
        sh.setLetterSpacing(0.16f);
        col.addView(sh);
        col.addView(text("Para que las series que agregas aquí salgan también en TMDB y Cinematics:\n1. Abre la página de tu clave y copia el «Token de acceso de lectura a la API» (el largo, empieza por eyJ).\n2. Pégalo arriba, en «Token de lectura de TMDB».\n3. Toca «Conectar series» y apruébalo en TMDB.", 12, 0xFF71717A));
        LinearLayout r4 = new LinearLayout(this);
        r4.setPadding(0, dp(10), 0, 0);
        TextView page = pill("Abrir la página", false), con4 = pill("Conectar series", true);
        r4.addView(page);
        r4.addView(con4);
        col.addView(r4);
        status4 = text(V4.on(this) ? "✓ Series conectadas." : "Sin conectar: las series quedan solo en esta app.", 13, 0xFFA1A1AA);
        status4.setPadding(0, dp(10), 0, 0);
        col.addView(status4);
        page.setOnClickListener(v -> { save(); startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org/settings/api"))); });
        con4.setOnClickListener(v -> {
            save();
            if (!Store.s(this, "tmdb4").startsWith("eyJ")) { status4.setText("Primero pega arriba el token de lectura (el largo, empieza por eyJ)."); return; }
            status4.setText("Abriendo TMDB…");
            new Thread(() -> {
                try { String url = V4.begin(this); h.post(() -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)))); }
                catch (Exception e) { h.post(() -> status4.setText("No se pudo: " + e.getMessage())); }
            }).start();
        });
        TextView lh = text("\nTUS LISTAS DE TMDB", 11, 0xFFA1A1AA);
        lh.setTypeface(android.graphics.Typeface.MONOSPACE);
        lh.setLetterSpacing(0.16f);
        col.addView(lh);
        col.addView(text("Marca las que quieres que te recomiende. Elige cuál es tu lista de vistas: «Ya la vi» manda ahí la película.", 12, 0xFF71717A));
        listsBox = new LinearLayout(this);
        listsBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(listsBox);
        col.addView(text("\nLas claves se guardan solo en este teléfono. Cinematics guarda tu lista en tu cuenta de TMDB: al conectar, "
                + "TMDB te pide aprobar el acceso y vuelves aquí.\n\nEste producto usa la API de TMDB pero no está avalado ni certificado por TMDB.", 12, 0xFF71717A));
        setContentView(sv);
        showStatus();
        renderLists();
        if (Tmdb.connected(this)) loadLists();

        connect.setOnClickListener(v -> {
            save();
            if (Store.s(this, "tmdb").isEmpty()) { status.setText("Primero pon la clave API de TMDB."); return; }
            status.setText("Abriendo TMDB…");
            new Thread(() -> {
                try {
                    String t = Tmdb.newToken(this);
                    Store.put(this, "req_token", t);
                    h.post(() -> startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.themoviedb.org/authenticate/" + t + "?redirect_to=lumacine://auth"))));
                } catch (Exception e) { h.post(() -> status.setText("No se pudo: " + e.getMessage())); }
            }).start();
        });
        sync.setOnClickListener(v -> { save(); doSync(); });
        back.setOnClickListener(v -> { save(); finish(); });
        handle(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handle(i); }

    @Override protected void onPause() { save(); super.onPause(); }

    void save() { for (int i = 0; i < FIELDS.length; i++) Store.put(this, FIELDS[i][0], edits[i].getText().toString().trim()); }

    void showStatus() {
        status.setText(Tmdb.connected(this) ? "Conectado a TMDB como " + Store.s(this, "user") + "." : "Sin conectar.");
    }

    void loadLists() {
        new Thread(() -> {
            try { Tmdb.lists(this); h.post(this::renderLists); } catch (Exception ignored) { }
        }).start();
    }

    void renderLists() {
        listsBox.removeAllViews();
        if (!Tmdb.connected(this)) return;
        org.json.JSONArray a;
        try { a = new org.json.JSONArray(Store.s(this, "lists_json", "[]")); } catch (Exception e) { a = new org.json.JSONArray(); }
        java.util.List<String> src = Tmdb.sources(this);
        java.util.List<String[]> all = new java.util.ArrayList<>();
        all.add(new String[]{"w", "Watchlist (lo que marcas en Cinematics)"});
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONObject x = a.optJSONObject(i);
            all.add(new String[]{x.optString("id"), x.optString("name") + " · " + x.optInt("count")});
        }
        String seenList = Store.s(this, "seen_list");
        for (String[] l : all) {
            CheckBox cb = new CheckBox(this);
            cb.setText(l[1]);
            cb.setTextColor(0xFFF4F4F5);
            cb.setChecked(src.contains(l[0]));
            cb.setOnCheckedChangeListener((b, on) -> {
                java.util.List<String> cur = Tmdb.sources(this);
                cur.remove(l[0]);
                if (on) cur.add(l[0]);
                Store.put(this, "sources", android.text.TextUtils.join(",", cur));
                Store.put(this, "chip", "");
                Store.put(this, "synced", "0");
            });
            listsBox.addView(cb);
        }
        listsBox.addView(text("\nLista de vistas", 12, 0xFFA1A1AA));
        RadioGroup rg = new RadioGroup(this);
        RadioButton none = new RadioButton(this);
        none.setText("Ninguna (solo calificar y quitar de la lista)");
        none.setTextColor(0xFFF4F4F5);
        none.setId(View.generateViewId());
        rg.addView(none);
        if (seenList.isEmpty()) none.setChecked(true);
        none.setOnCheckedChangeListener((b, on) -> { if (on) Store.put(this, "seen_list", ""); });
        for (int i = 1; i < all.size(); i++) {
            String[] l = all.get(i);
            RadioButton rb = new RadioButton(this);
            rb.setText(l[1]);
            rb.setTextColor(0xFFF4F4F5);
            rb.setId(View.generateViewId());
            rg.addView(rb);
            if (l[0].equals(seenList)) rb.setChecked(true);
            rb.setOnCheckedChangeListener((b, on) -> { if (on) { Store.put(this, "seen_list", l[0]); Store.put(this, "synced", "0"); } });
        }
        listsBox.addView(rg);
    }

    void handle(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"lumacine".equals(u.getScheme())) return;
        i.setData(null);
        if ("auth4".equals(u.getHost())) { finish4(); return; }
        if (!"true".equals(u.getQueryParameter("approved"))) { status.setText("TMDB no aprobó el acceso."); return; }
        status.setText("Conectando…");
        new Thread(() -> {
            try {
                Tmdb.finishLogin(this, Store.s(this, "req_token"));
                h.post(this::doSync);
            } catch (Exception e) { h.post(() -> status.setText("No se pudo conectar: " + e.getMessage())); }
        }).start();
    }

    volatile boolean busy4;

    void finish4() {
        if (busy4 || Store.s(this, "v4req").isEmpty()) return;
        busy4 = true;
        status4.setText("Conectando…");
        new Thread(() -> {
            try {
                V4.finish(this);
                int n = V4.push(this);
                h.post(() -> status4.setText("✓ Series conectadas." + (n > 0 ? " Mandé a TMDB " + n + (n == 1 ? " serie" : " series") + " que tenías solo aquí." : "")));
            } catch (Exception e) { h.post(() -> status4.setText("No se pudo conectar (¿lo aprobaste?): " + e.getMessage())); }
            busy4 = false;
        }).start();
    }

    /** Back from the browser without the automatic return: try anyway. */
    @Override protected void onRestart() {
        super.onRestart();
        h.postDelayed(() -> { if (!isDestroyed() && !Store.s(this, "v4req").isEmpty()) finish4(); }, 1200);
    }

    void doSync() {
        if (!Tmdb.connected(this)) { showStatus(); return; }
        status.setText("Trayendo tu lista…");
        new Thread(() -> {
            try {
                int n = Tmdb.sync(this);
                CineWidget.refresh(this);
                h.post(() -> { status.setText("Listo: " + n + " títulos para recomendarte."); renderLists(); });
            } catch (Exception e) { h.post(() -> status.setText("No se pudo: " + e.getMessage())); }
        }).start();
    }
}
