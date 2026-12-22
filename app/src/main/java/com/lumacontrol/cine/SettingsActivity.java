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
            {"tmdb4", "Token de lectura de TMDB", "", "secret"},
            {"omdb", "Clave de OMDb", "", "secret"},
            {"openai", "Clave de OpenAI", "", "secret"},
            {"rapid", "Clave de RapidAPI", "", "secret"}};
    /** Values that were defaults before and are now discontinued: cleared so the new default applies. */
    static final java.util.List<String> OLD = java.util.Arrays.asList("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1", "gpt-4o-mini-tts");
    final EditText[] edits = new EditText[FIELDS.length];
    Conn tmdb, series, omdb, fa, ai;
    android.media.MediaPlayer player;
    static final String[][] COUNTRIES = {{"CO", "Colombia"}, {"AR", "Argentina"}, {"BO", "Bolivia"}, {"BR", "Brasil"}, {"CL", "Chile"}, {"CR", "Costa Rica"}, {"EC", "Ecuador"}, {"SV", "El Salvador"}, {"ES", "España"}, {"US", "Estados Unidos"},
            {"GT", "Guatemala"}, {"HN", "Honduras"}, {"MX", "México"}, {"NI", "Nicaragua"}, {"PA", "Panamá"}, {"PY", "Paraguay"}, {"PE", "Perú"}, {"DO", "República Dominicana"}, {"UY", "Uruguay"}, {"VE", "Venezuela"}};
    static final String[] VOICES = {"coral", "marin", "shimmer", "sage", "alloy"};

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

    /** One setting with its name on top; the keys are covered so they don't end up in a screenshot. */
    void field(LinearLayout to, String id) {
        for (int i = 0; i < FIELDS.length; i++) {
            if (!FIELDS[i][0].equals(id)) continue;
            to.addView(text(FIELDS[i][1], 12, 0xFFA1A1AA));
            EditText e = new EditText(this);
            e.setSingleLine(true);
            e.setTextSize(15);
            e.setTextColor(0xFFF4F4F5);
            e.setHintTextColor(0xFF71717A);
            e.setHint(FIELDS[i][2].isEmpty() ? "Pegar aquí" : FIELDS[i][2]);
            e.setBackground(Ui.outline(this, 22));
            e.setPadding(dp(16), 0, dp(16), 0);
            e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            if (!FIELDS[i][3].isEmpty()) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            String val = Store.s(this, id);
            e.setText(OLD.contains(val) ? "" : val);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46));
            lp.setMargins(0, dp(4), 0, dp(12));
            to.addView(e, lp);
            edits[i] = e;
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setFocusableInTouchMode(true);
        col.setPadding(dp(16), dp(16), dp(16), dp(32));
        sv.addView(col);
        boolean keys = "keys".equals(getIntent().getStringExtra("part"));
        col.addView(Ui.backBar(this, keys ? "Claves, voz y país" : "Cuenta de TMDB"));
        setContentView(sv);
        Ui.jump(this);
        if (keys) {
            omdb = new Conn(col, "Notas de IMDb y Rotten", 18);
            steps(omdb.more, "Trae las notas de IMDb, Rotten Tomatoes y Metascore. La clave es gratis: pídela en OMDb y te llega al correo.");
            field(omdb.more, "omdb");
            buttons(omdb.more, "https://www.omdbapi.com/apikey.aspx", "Comprobar", this::checkOmdb);
            fa = new Conn(col, "Nota de FilmAffinity", 12);
            steps(fa.more, "Viene por RapidAPI, que da unas pocas consultas gratis; por eso no se gasta una en comprobarla: aquí ves cómo le fue la última vez.");
            field(fa.more, "rapid");
            buttons(fa.more, "https://rapidapi.com/developer/apps", "Guardar", this::checkFa);
            ai = new Conn(col, "Inteligencia artificial", 12);
            steps(ai.more, "OpenAI hace la narración, «¿Qué veo hoy?», buscar con foto y traducir reseñas. Se paga por uso en tu cuenta de OpenAI.");
            field(ai.more, "openai");
            buttons(ai.more, "https://platform.openai.com/api-keys", "Comprobar", this::checkAi);
            LinearLayout more = Ui.card(this, col, "Voz y país");
            TextView[] v = new TextView[2];
            v[0] = Ui.option(this, more, "Voz de la narración", voiceName(Narrator.voice(this)), () -> voices(v[0]));
            v[1] = Ui.option(this, more, "País de las plataformas", country(), () -> Ui.choose(this, "¿En qué país estás?", COUNTRIES, Store.s(this, "country", "CO").toUpperCase(java.util.Locale.ROOT), x -> { Store.put(this, "country", x); v[1].setText(country()); }));
            TextView safe = text("Las claves se guardan solo en este teléfono.", 12, 0xFF71717A);
            safe.setPadding(dp(4), dp(14), 0, 0);
            col.addView(safe);
            checkOmdb();
            checkFa();
            checkAi();
            return;
        }
        tmdb = new Conn(col, "Tu cuenta", 18);
        LinearLayout r1 = new LinearLayout(this);
        TextView sync = pill("Sincronizar ahora", false);
        r1.addView(sync);
        r1.setPadding(dp(52), dp(12), 0, 0);
        tmdb.quick = r1;
        tmdb.box.addView(r1, 1);
        steps(tmdb.more, "1. Toca «Abrir la página» y copia tu «Clave de la API» (la corta).\n2. Pégala aquí.\n3. Toca «Conectar» y aprueba en TMDB.");
        field(tmdb.more, "tmdb");
        buttons(tmdb.more, TMDB, "Conectar", this::connect);

        series = new Conn(col, "Series en tus listas", 12);
        steps(series.more, "Hace que las series que guardas aquí también queden en TMDB, y trae la fecha de tus notas para tu año en cine.\n\n1. Toca «Abrir la página» y copia el «Token de acceso de lectura a la API» (el largo, empieza por eyJ).\n2. Pégalo aquí.\n3. Toca «Conectar» y aprueba en TMDB.");
        field(series.more, "tmdb4");
        buttons(series.more, TMDB, "Conectar", this::connect4);

        TextView legal = text("Las claves se guardan solo en este teléfono.\nEste producto usa la API de TMDB pero no está avalado ni certificado por TMDB.", 12, 0xFF71717A);
        legal.setPadding(dp(4), dp(20), 0, 0);
        col.addView(legal);
        sync.setOnClickListener(v -> { save(); doSync(); });
        check();
        check4();
        handle(getIntent());
    }

    static final int OK = 0, BAD = 1, OFF = 2, BUSY = 3;

    /** One connection: a round mark (green check, red cross, grey), its name and how it is; the key and the steps open with a tap. */
    final class Conn {
        final LinearLayout box, more;
        final ImageView mark, arrow;
        final TextView state;
        View quick;

        Conn(LinearLayout to, String name, int above) {
            box = new LinearLayout(SettingsActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(Ui.round(Ui.CARD, dp(18)));
            box.setPadding(dp(16), dp(16), dp(16), dp(16));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = dp(above);
            to.addView(box, bl);
            LinearLayout head = new LinearLayout(SettingsActivity.this);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            mark = new ImageView(SettingsActivity.this);
            mark.setPadding(dp(9), dp(9), dp(9), dp(9));
            head.addView(mark, new LinearLayout.LayoutParams(dp(38), dp(38)));
            LinearLayout t = new LinearLayout(SettingsActivity.this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(14), 0, dp(8), 0);
            t.addView(Ui.bold(SettingsActivity.this, name, 16));
            state = text("", 13, Ui.DIM);
            t.addView(state);
            head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            arrow = new ImageView(SettingsActivity.this);
            arrow.setImageResource(R.drawable.ic_chevron);
            head.addView(arrow, new LinearLayout.LayoutParams(dp(20), dp(20)));
            head.setOnClickListener(v -> open(more().getVisibility() != View.VISIBLE));
            box.addView(head);
            more = new LinearLayout(SettingsActivity.this);
            more.setOrientation(LinearLayout.VERTICAL);
            more.setPadding(0, dp(16), 0, 0);
            box.addView(more);
            open(false);
        }

        LinearLayout more() { return more; }

        void open(boolean on) { more.setVisibility(on ? View.VISIBLE : View.GONE); arrow.setRotation(on ? 90 : 0); }

        void set(int how, String what) {
            mark.setImageResource(how == OK ? R.drawable.ic_check : how == BAD ? R.drawable.ic_close : how == BUSY ? R.drawable.ic_refresh : R.drawable.ic_cloud);
            mark.setColorFilter(how == OK || how == BAD ? 0xFFFFFFFF : Ui.SOFT);
            mark.setBackground(Ui.round(how == OK ? 0xFF16A34A : how == BAD ? 0xFFDC2626 : 0xFF2A2A2F, dp(19)));
            mark.setContentDescription(how == OK ? "Conectada" : how == BAD ? "Error" : how == BUSY ? "Un momento" : "Sin conectar");
            state.setText(what);
            state.setTextColor(how == OK ? 0xFF4ADE80 : how == BAD ? 0xFFFCA5A5 : Ui.DIM);
            if (quick != null) quick.setVisibility(how == OK ? View.VISIBLE : View.GONE);
        }
    }

    void steps(LinearLayout to, String what) {
        TextView t = text(what, 13, 0xFFA1A1AA);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, 0, 0, dp(14));
        to.addView(t);
    }

    static final String TMDB = "https://www.themoviedb.org/settings/api";

    void buttons(LinearLayout to, String url, String name, Runnable go) {
        LinearLayout r = new LinearLayout(this);
        TextView page = pill("Abrir la página", false), con = pill(name, true);
        page.setOnClickListener(v -> { save(); startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); });
        con.setOnClickListener(v -> { save(); go.run(); });
        r.addView(page);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = dp(10);
        r.addView(con, cl);
        to.addView(r);
    }

    /** What went wrong: TMDB said no (true), or it couldn't be asked. */
    static boolean refused(String error) { return error != null && (error.startsWith("HTTP 401") || error.startsWith("HTTP 403") || error.startsWith("HTTP 404")); }

    interface Test { void run() throws Exception; }

    /** A key's state: asks its service, and remembers a refusal so Perfil can warn. */
    void test(Conn c, String key, String ok, Test t) {
        if (Store.s(this, key).isEmpty()) { Store.put(this, key + "_bad", ""); c.set(OFF, "Sin clave. Toca para ponerla"); return; }
        c.set(BUSY, "Comprobando…");
        new Thread(() -> {
            try {
                t.run();
                Store.put(this, key + "_bad", "");
                h.post(() -> { c.set(OK, ok); });
            } catch (Exception e) {
                String m = String.valueOf(e.getMessage());
                boolean no = refused(m), limit = m.contains("limit") || m.startsWith("HTTP 429");
                Store.put(this, key + "_bad", no && !limit ? "1" : "");
                h.post(() -> {
                    if (limit) c.set(OFF, "La clave sirve, pero ya gastó las consultas de hoy");
                    else if (no) { c.set(BAD, "No aceptan esta clave. Revísala"); c.open(true); }
                    else c.set(OFF, "No se pudo comprobar. Revisa tu internet");
                });
            }
        }).start();
    }

    void checkOmdb() { test(omdb, "omdb", "Funcionando", () -> Net.get("https://www.omdbapi.com/?i=tt0111161&apikey=" + Net.enc(Store.s(this, "omdb")))); }

    void checkAi() { test(ai, "openai", "Funcionando", () -> Net.get(Narrator.API + "models", "Authorization", "Bearer " + Store.s(this, "openai"))); }

    void checkFa() {
        String err = Store.s(this, "fa_err");
        long pause = 0;
        try { pause = Long.parseLong(Store.s(this, "fa_pause", "0")); } catch (NumberFormatException ignored) { }
        boolean no = refused(err);
        Store.put(this, "rapid_bad", no && !Store.s(this, "rapid").isEmpty() ? "1" : "");
        if (Store.s(this, "rapid").isEmpty()) fa.set(OFF, "Sin clave. Toca para ponerla");
        else if (pause > System.currentTimeMillis()) fa.set(OFF, "En pausa: gastó las consultas gratis. Sigue sola mañana");
        else if (no) { fa.set(BAD, "No aceptan esta clave. Revísala"); fa.open(true); }
        else fa.set(OK, Ratings.faCache(this).length() == 0 ? "Lista para usarse" : "Funcionando");
    }

    static String voiceName(String v) { return v.isEmpty() ? v : v.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + v.substring(1); }

    String country() {
        String now = Store.s(this, "country", "CO").toUpperCase(java.util.Locale.ROOT);
        for (String[] x : COUNTRIES) if (x[0].equals(now)) return x[1];
        return now;
    }

    /** Each tap picks the voice and lets you hear it. */
    void voices(TextView value) {
        java.util.List<String> l = new java.util.ArrayList<>(java.util.Arrays.asList(VOICES));
        String now = Narrator.voice(this);
        if (!l.contains(now)) l.add(0, now);
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = voiceName(l.get(i));
        Ui.dialog(this, "Toca una voz para oírla").setSingleChoiceItems(names, l.indexOf(now), (d, w) -> {
            Store.put(this, "voice", l.get(w));
            value.setText(names[w]);
            hear(l.get(w));
        }).setPositiveButton("Listo", null).setOnDismissListener(d -> quiet()).show();
    }

    String wanted = "";

    void hear(String voice) {
        quiet();
        wanted = voice;
        new Thread(() -> {
            try {
                java.io.File f = Narrator.sample(this, voice);
                h.post(() -> {
                    if (isDestroyed() || !wanted.equals(voice)) return;
                    try {
                        quiet();
                        player = new android.media.MediaPlayer();
                        player.setDataSource(f.getPath());
                        player.prepare();
                        player.start();
                    } catch (Exception e) { f.delete(); }
                });
            } catch (Exception e) { h.post(() -> { if (!isDestroyed()) Remind.toast(this, Store.s(this, "openai").isEmpty() ? "Para oírla falta la clave de OpenAI" : "No se pudo traer la muestra"); }); }
        }).start();
    }

    void quiet() { wanted = ""; if (player != null) { player.release(); player = null; } }

    /** Asks TMDB whether the connection still works, instead of just trusting that it was made once. */
    void check() {
        if (!Tmdb.connected(this)) { tmdb.set(OFF, "Sin conectar. Toca para empezar"); tmdb.open(true); return; }
        tmdb.set(BUSY, "Comprobando…");
        new Thread(() -> {
            try {
                Tmdb.get(this, "/account?session_id=" + Store.s(this, "session"));
                Store.put(this, "tmdb_bad", "");
                h.post(() -> tmdb.set(OK, "Conectada como " + Store.s(this, "user")));
            } catch (Exception e) {
                boolean no = refused(e.getMessage());
                if (no) Store.put(this, "tmdb_bad", "1");
                h.post(() -> { if (no) { tmdb.set(BAD, "TMDB ya no acepta la conexión. Conéctala otra vez"); tmdb.open(true); } else tmdb.set(OFF, "No se pudo comprobar. Revisa tu internet"); });
            }
        }).start();
    }

    void check4() {
        if (!V4.on(this)) { series.set(OFF, "Sin conectar: quedan solo en esta app"); return; }
        series.set(BUSY, "Comprobando…");
        new Thread(() -> {
            try {
                V4.check(this);
                Store.put(this, "v4_bad", "");
                h.post(() -> series.set(OK, "Conectadas: también quedan en TMDB"));
            } catch (Exception e) {
                boolean no = refused(e.getMessage());
                if (no) Store.put(this, "v4_bad", "1");
                h.post(() -> { if (no) { series.set(BAD, "TMDB ya no acepta el permiso. Conéctalas otra vez"); series.open(true); } else series.set(OFF, "No se pudo comprobar. Revisa tu internet"); });
            }
        }).start();
    }

    void connect() {
        if (Store.s(this, "tmdb").isEmpty()) { tmdb.set(BAD, "Falta pegar la clave de la API"); return; }
        tmdb.set(BUSY, "Abriendo TMDB…");
        new Thread(() -> {
            try {
                String t = Tmdb.newToken(this);
                Store.put(this, "req_token", t);
                h.post(() -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org/authenticate/" + t + "?redirect_to=lumacine://auth"))));
            } catch (Exception e) { h.post(() -> tmdb.set(BAD, refused(e.getMessage()) ? "TMDB no reconoce esa clave. Revísala" : "No se pudo abrir TMDB. Revisa tu internet")); }
        }).start();
    }

    void connect4() {
        if (!Store.s(this, "tmdb4").startsWith("eyJ")) { series.set(BAD, "Ese no es el token: es el largo, empieza por eyJ"); return; }
        series.set(BUSY, "Abriendo TMDB…");
        new Thread(() -> {
            try { String url = V4.begin(this); h.post(() -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)))); }
            catch (Exception e) { h.post(() -> series.set(BAD, String.valueOf(e.getMessage()).startsWith("TMDB") ? "TMDB no reconoce ese token. Revísalo" : "No se pudo abrir TMDB. Revisa tu internet")); }
        }).start();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        // another part was asked for, or TMDB comes back while the keys are showing
        if (i.getData() == null || series == null) { setIntent(i); recreate(); } else handle(i);
    }

    @Override protected void onPause() { save(); quiet(); super.onPause(); }

    void save() {
        for (int i = 0; i < FIELDS.length; i++) if (edits[i] != null) {
            String now = edits[i].getText().toString().trim(), id = FIELDS[i][0];
            if (now.equals(Store.s(this, id))) continue;
            Store.put(this, id, now);
            if (id.equals("rapid")) { Store.put(this, "fa_err", ""); Store.put(this, "fa_pause", "0"); }
        }
    }

    void handle(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"lumacine".equals(u.getScheme())) return;
        i.setData(null);
        if ("auth4".equals(u.getHost())) { finish4(); return; }
        if (!"true".equals(u.getQueryParameter("approved"))) { tmdb.set(BAD, "No aprobaste el acceso en TMDB"); return; }
        tmdb.set(BUSY, "Conectando…");
        new Thread(() -> {
            try {
                Tmdb.finishLogin(this, Store.s(this, "req_token"));
                Store.put(this, "tmdb_bad", "");
                h.post(() -> { tmdb.open(false); doSync(); });
            } catch (Exception e) { h.post(() -> tmdb.set(BAD, "No se pudo conectar. Inténtalo otra vez")); }
        }).start();
    }

    volatile boolean busy4;

    void finish4() {
        if (busy4 || Store.s(this, "v4req").isEmpty()) return;
        busy4 = true;
        series.set(BUSY, "Conectando…");
        new Thread(() -> {
            try {
                V4.finish(this);
                int n = V4.push(this);
                Store.put(this, "v4_bad", "");
                h.post(() -> { series.open(false); series.set(OK, n > 0 ? "Conectadas. Mandé " + n + (n == 1 ? " serie" : " series") + " a TMDB" : "Conectadas: también quedan en TMDB"); });
                V4.ratedDates(this);
            } catch (Exception e) { h.post(() -> { if (V4.on(this)) check4(); else series.set(BAD, "No se pudo conectar. ¿La aprobaste en TMDB?"); }); }
            busy4 = false;
        }).start();
    }

    /** Back from the browser without the automatic return: try anyway. */
    @Override protected void onRestart() {
        super.onRestart();
        h.postDelayed(() -> { if (!isDestroyed() && series != null && !Store.s(this, "v4req").isEmpty()) finish4(); }, 1200);
    }

    void doSync() {
        if (!Tmdb.connected(this)) { check(); return; }
        tmdb.set(BUSY, "Trayendo tus listas…");
        new Thread(() -> {
            try {
                int n = Tmdb.sync(this);
                CineWidget.refresh(this);
                h.post(() -> tmdb.set(OK, "Al día: " + n + " títulos por ver"));
            } catch (Exception e) { h.post(this::check); }
        }).start();
    }
}
