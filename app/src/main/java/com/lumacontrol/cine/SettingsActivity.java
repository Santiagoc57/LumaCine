package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.widget.*;

/** Keys (stored only on this phone) and the TMDB login that brings in the Cinematics list. */
public class SettingsActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    static final String[][] FIELDS = {
            {"tmdb", "Clave API de TMDB (v3)", "", "secret"},
            {"omdb", "Clave de OMDb (IMDb, Rotten, Metascore)", "", "secret"},
            {"openai", "Clave de OpenAI (narración y búsqueda)", "", "secret"},
            {"country", "País para plataformas", "CO", ""},
            {"model", "Modelo de texto", "gpt-6-luna", ""},
            {"tts", "Modelo de voz", "gpt-4o-mini-tts", ""},
            {"voice", "Voz (marin, cedar, coral, nova…)", "marin", ""}};
    /** Values that were defaults before and are now discontinued: cleared so the new default applies. */
    static final java.util.List<String> OLD = java.util.Arrays.asList("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1");
    final EditText[] edits = new EditText[FIELDS.length];
    TextView status;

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
        col.addView(text("\nLas claves se guardan solo en este teléfono. Cinematics guarda tu lista en tu cuenta de TMDB: al conectar, "
                + "TMDB te pide aprobar el acceso y vuelves aquí.\n\nEste producto usa la API de TMDB pero no está avalado ni certificado por TMDB.", 12, 0xFF71717A));
        setContentView(sv);
        showStatus();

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

    void handle(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"lumacine".equals(u.getScheme())) return;
        i.setData(null);
        if (!"true".equals(u.getQueryParameter("approved"))) { status.setText("TMDB no aprobó el acceso."); return; }
        status.setText("Conectando…");
        new Thread(() -> {
            try {
                Tmdb.finishLogin(this, Store.s(this, "req_token"));
                h.post(this::doSync);
            } catch (Exception e) { h.post(() -> status.setText("No se pudo conectar: " + e.getMessage())); }
        }).start();
    }

    void doSync() {
        if (!Tmdb.connected(this)) { showStatus(); return; }
        status.setText("Trayendo tu lista…");
        new Thread(() -> {
            try {
                int n = Tmdb.sync(this);
                CineWidget.refresh(this);
                h.post(() -> status.setText("Listo: " + n + " títulos de " + Store.s(this, "user") + "."));
            } catch (Exception e) { h.post(() -> status.setText("No se pudo: " + e.getMessage())); }
        }).start();
    }
}
