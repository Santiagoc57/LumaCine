package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The first minutes: your account, what you like, what you've seen, where you watch and the AI. Can be seen again from Ayuda; nothing changes there unless you touch it. */
public class WelcomeActivity extends Welcome {
    static final int HELLO = 0, ACCOUNT = 1, GENRES = 2, SEEN = 3, PLACES = 4, AI = 5, DONE = 6;
    static final int ENOUGH = 3;
    static final String[] EMOJI = {"💥", "🧭", "🎨", "😂", "🕵️", "🎥", "🎭", "👨‍👩‍👧", "🐉", "🏛️", "👻", "🎵", "🔍", "💘", "🚀", "😱", "🪖", "🤠"};
    /** What gets saved from here goes on even if you're already at Inicio. */
    static final ExecutorService SAVE = Ui.pool(1);

    final Set<Integer> genres = new LinkedHashSet<>();
    String genresWere = "";
    /** 1 = seen, 2 = loved. */
    final Map<String, Integer> marks = new LinkedHashMap<>();
    final List<JSONObject> titles = new ArrayList<>();
    String titlesFor = "?";
    /** Posters for the pass: your favourites. */
    final List<String> lovedArt = new ArrayList<>();
    volatile boolean busy;
    private boolean fromExplore;
    private JSONObject pendingMovie;

    static void start(Activity a, boolean fresh) {
        Intent i = new Intent(a, WelcomeActivity.class);
        if (fresh) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        a.startActivity(i);
        if (fresh) a.finish();
    }

    @Override int pages() { return DONE + 1; }
    @Override int accent() { return Ui.LIVE; }
    @Override int ink() { return 0xFF052E16; }
    @Override Backdrop backdrop() { return new Wall(this); }
    @Override boolean skippable(int p) { return p != ACCOUNT || (!fromExplore && Tmdb.connected(this)); }
    @Override View make(int p) { return p == HELLO ? hello() : p == ACCOUNT ? account() : p == GENRES ? genres() : p == SEEN ? seen() : p == PLACES ? places() : p == AI ? ai() : done(); }
    /** Connected but the app was closed halfway: straight to what's left. */
    @Override int first() { return fromExplore ? ACCOUNT : Tmdb.connected(this) && !Store.s(this, "welcome").isEmpty() ? GENRES : HELLO; }

    @Override protected void onCreate(Bundle b) {
        fromExplore = getIntent().getBooleanExtra("fromExplore", false);
        if (fromExplore && getIntent().hasExtra("pending")) {
            try { pendingMovie = GuestCatalog.pending(new JSONObject(getIntent().getStringExtra("pending"))); }
            catch (Exception ignored) { }
        }
        if (!Tmdb.connected(this)) Store.put(this, "welcome", "1");
        if (Store.s(this, "country").isEmpty()) guessCountry();
        // someone new doesn't need to know what changed
        if (Store.s(this, "news_seen").isEmpty()) Store.put(this, "news_seen", BuildConfig.VERSION_NAME);
        genresWere = Store.s(this, "fav_genres");
        for (String g : genresWere.split(",")) if (!g.isEmpty()) genres.add(Integer.parseInt(g));
        super.onCreate(b);
        auth(getIntent());
    }

    void guessCountry() {
        String c = "";
        try { c = getSystemService(android.telephony.TelephonyManager.class).getSimCountryIso(); } catch (Exception ignored) { }
        if (c == null || c.isEmpty()) c = Locale.getDefault().getCountry();
        c = c.toUpperCase(Locale.ROOT);
        for (String[] x : SettingsActivity.COUNTRIES) if (x[0].equals(c)) Store.put(this, "country", c);
    }

    // ---------- 0: hello ----------
    View hello() {
        boolean on = Tmdb.connected(this);
        next(on ? "Continuar" : "Explorar películas", true, () -> {
            if (on) show(ACCOUNT);
            else {
                startActivity(new Intent(this, ExploreActivity.class));
                finish();
            }
        });
        View intro = cover("MOVIE FILMS", new String[][]{{"🍿", "Guarda lo que quieres ver y califica lo que viste"}, {"✨", "Te digo qué ver esta noche y en qué plataforma está"}, {"🔔", "Te aviso de estrenos y capítulos nuevos"}},
                on ? "Tu cuenta de TMDB ya está conectada." : "Explora sin cuenta. Para recuperar tus listas, entra con Google. No necesitas una clave de TMDB.");
        if (!on) link((LinearLayout)intro.findViewWithTag("in"),"Mi biblioteca",() -> GoogleLibraryActivity.open(this,null,""));
        return intro;
    }

    // ---------- 1: the account ----------
    TextView accState, syncStatus;
    private boolean syncing;
    private int syncedCount = -1;
    private boolean syncFailed;

    View account() {
        View[] out = new View[1];
        boolean on = Tmdb.connected(this), key = Tmdb.available(this);
        LinearLayout in = page("Tu cuenta", on
                ? "Tus listas y valoraciones de TMDB están vinculadas a esta cuenta. Tu diario y tus ajustes se guardan en el teléfono."
                : "Usa la cuenta de TMDB donde guardas tus películas. Si ya tienes una Watchlist, la app la consulta al conectar.", true, out);
        if (on) {
            LinearLayout c = box(in);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(dp(16), dp(28), dp(16), dp(28));
            ImageView ok = check(72);
            c.addView(ok, new LinearLayout.LayoutParams(dp(72), dp(72)));
            pop(ok, 250);
            TextView t = Ui.bold(this, "Cuenta conectada", 20);
            t.setPadding(0, dp(14), 0, dp(2));
            c.addView(t);
            TextView who = Ui.text(this, "Entraste como " + Store.s(this, "user"), 14, Ui.DIM);
            c.addView(who);
            for (TextView x : new TextView[]{t, who}) x.setGravity(Gravity.CENTER_HORIZONTAL);
            syncStatus = link(c, "", () -> { if (syncFailed) syncLibrary(); });
            syncStatus.setGravity(Gravity.CENTER);
            showSync();
            LinearLayout history = box(in);
            history.addView(bold("¿Ya tienes un historial?", 17, FG));
            TextView help = text("Puedes traer un CSV de Letterboxd o IMDb. Para empezar de cero, continúa y marca las películas que ya viste.", 15, SOFT);
            help.setPadding(0, dp(8), 0, 0);
            history.addView(help);
            link(history, "Traer mi historial", () -> {
                if (!syncing && !busy) startActivity(new Intent(this, ImportActivity.class));
                else Remind.toast(this, "Espera a que termine la sincronización.");
            });
            link(history, "Copia de seguridad o cambio de teléfono", () -> {
                if (!syncing && !busy) startActivity(new Intent(this, WidgetSettingsActivity.class).putExtra("part", "data"));
                else Remind.toast(this, "Espera a que termine la sincronización.");
            });
            if (fromExplore && pendingMovie != null) {
                link(in, "Continuar sin guardar", () -> { if (!busy) end(); });
                next("Guardar en Watchlist" + " · " + pendingMovie.optString("title"), true, this::savePending);
            } else if (fromExplore) {
                link(in, "Personalizar mis recomendaciones", () -> show(GENRES));
                next("Ir a Inicio", true, this::end);
            } else next("Continuar", true, () -> show(GENRES));
            return out[0];
        }
        LinearLayout c = box(in);
        if (!key) {
            c.addView(Ui.bold(this, "Clave de API de TMDB", 17));
            c.addView(Ui.text(this, "Esta versión local necesita una clave personal para sincronizar dentro de la app. Puedes explorar sin ella o guardar desde la web de TMDB.", 14, Ui.SOFT));
            link(c, "Crear cuenta en TMDB ›", () -> web("https://www.themoviedb.org/signup"));
            link(c, "Obtener mi clave de API en TMDB ›", () -> web(SettingsActivity.TMDB));
            EditText e = field(c, "Pegar la clave aquí", true);
            accState = state(c);
            next("Usar esta clave", true, () -> tryKey(e.getText().toString().trim()));
            return out[0];
        }
        c.addView(Ui.bold(this, "Ya casi", 17));
        if (Tmdb.managed(this)) c.addView(Ui.text(this, "La conexión pasa por el servicio de MOVIE FILMS. No necesitas una clave de API personal.", 14, Ui.SOFT));
        TextView t = Ui.text(this, "Se abre TMDB en el navegador: entra con tu cuenta, toca «Aprobar» y vuelves aquí solo.", 14, Ui.SOFT);
        t.setPadding(0, dp(4), 0, 0);
        c.addView(t);
        accState = state(c);
        LinearLayout o = box(in);
        o.addView(Ui.bold(this, "¿No tienes cuenta?", 17));
        TextView t2 = Ui.text(this, "Créala gratis, confirma el correo que te llega y vuelve aquí.", 14, Ui.SOFT);
        t2.setPadding(0, dp(4), 0, 0);
        o.addView(t2);
        link(o, "Crear mi cuenta gratis ›", () -> web("https://www.themoviedb.org/signup"));
        if (!Tmdb.managed(this)) link(in, "Cambiar la clave", () -> { Store.put(this, "tmdb", ""); show(ACCOUNT); });
        next("Entrar con TMDB", true, this::login);
        return out[0];
    }

    /** Kept only if TMDB knows it. */
    void tryKey(String k) {
        if (busy) return;
        if (!k.matches("[0-9a-fA-F]{32}")) { say(accState, "Pega la clave corta de TMDB.", WRONG); return; }
        busy = true;
        say(accState, "Comprobando…", SOFT);
        work.submit(() -> {
            String err = null;
            try { Net.get(Tmdb.API + "/configuration?api_key=" + Net.enc(k)); } catch (Exception e) { err = String.valueOf(e.getMessage()); }
            String fe = err;
            h.post(() -> {
                busy = false;
                if (fe == null) { Store.put(this, "tmdb", k); if (step == ACCOUNT) show(ACCOUNT); }
                else say(accState, SettingsActivity.refused(fe) ? "✕ TMDB no reconoce esa clave. Revísala." : "✕ No se pudo comprobar. Revisa tu internet.", WRONG);
            });
        });
    }

    void login() {
        if (busy) return;
        busy = true;
        say(accState, "Abriendo TMDB…", SOFT);
        work.submit(() -> {
            try {
                String t = Tmdb.newToken(this);
                Store.put(this, "req_token", t);
                h.post(() -> { busy = false; web("https://www.themoviedb.org/authenticate/" + t + "?redirect_to=lumacine://auth"); });
            } catch (Exception e) { h.post(() -> { busy = false; say(accState, SettingsActivity.refused(e.getMessage()) ? "✕ TMDB no reconoce la clave. Cámbiala abajo." : "✕ No se pudo abrir TMDB. Revisa tu internet.", WRONG); }); }
        });
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); auth(i); }

    /** Back from TMDB. */
    void auth(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"lumacine".equals(u.getScheme()) || !"auth".equals(u.getHost()) || Tmdb.connected(this)) return;
        i.setData(null);
        if (step != ACCOUNT) show(ACCOUNT);
        String returned = u.getQueryParameter("request_token");
        if (returned != null && !returned.equals(Store.s(this, "req_token"))) {
            say(accState, "No se pudo conectar. Inténtalo otra vez", WRONG);
            return;
        }
        if (!"true".equals(u.getQueryParameter("approved"))) { say(accState, "✕ No aprobaste el acceso en TMDB. Inténtalo otra vez.", WRONG); return; }
        finishLogin(true);
    }

    /** Back without the automatic return: try anyway, quietly. */
    @Override protected void onRestart() {
        super.onRestart();
        if (step == ACCOUNT) h.postDelayed(() -> { if (!Tmdb.connected(this) && !Store.s(this, "req_token").isEmpty()) finishLogin(false); }, 1200);
    }

    void finishLogin(boolean loud) {
        if (busy || Tmdb.connected(this) || Store.s(this, "req_token").isEmpty()) return;
        busy = true;
        if (loud) say(accState, "Conectando…", SOFT);
        work.submit(() -> {
            try {
                Tmdb.finishLogin(this, Store.s(this, "req_token"));
                Store.put(this, "req_token", "");
                Store.put(this, "tmdb_bad", "");
                h.post(() -> {
                    busy = false;
                    if (isDestroyed() || isFinishing() || !Profiles.current(this)) return;
                    syncLibrary();
                    if (step == ACCOUNT) show(ACCOUNT);
                });
            } catch (Exception e) { h.post(() -> { busy = false; if (loud) say(accState, "✕ No se pudo conectar. Inténtalo otra vez.", WRONG); }); }
        });
    }

    @Override public void onBackPressed() {
        if (fromExplore && step == ACCOUNT) {
            if (busy) return;
            if (Tmdb.connected(this)) end();
            else {
                Store.put(this, "welcome", "");
                Store.put(this, "req_token", "");
                finish();
            }
        } else super.onBackPressed();
    }

    /** Sending a second tap is safe: set Watchlist to true, never toggle an existing entry. */
    private void savePending() {
        if (busy || pendingMovie == null || !Tmdb.connected(this)) return;
        busy = true;
        JSONObject item = pendingMovie;
        Context owner = Profiles.capture(this);
        next("Guardando…", false, () -> {});
        SAVE.submit(() -> {
            try {
                if (!Profiles.current(owner)) return;
                Tmdb.watchlist(owner, item, true);
                h.post(() -> {
                    if (isDestroyed() || isFinishing() || !Profiles.current(owner)) return;
                    busy = false;
                    Remind.toast(this, "Guardada en Watchlist");
                    Store.put(this, "welcome", "");
                    Intent home = new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    Intent film = new Intent(this, MainActivity.class).putExtra("item", item.toString());
                    startActivities(new Intent[]{home, film});
                    finish();
                });
            } catch (Exception e) {
                h.post(() -> {
                    if (isDestroyed() || isFinishing() || !Profiles.current(owner)) return;
                    busy = false;
                    Remind.toast(this, "No se pudo guardar la película. Inténtalo otra vez.");
                    next("Reintentar", true, this::savePending);
                });
            }
        });
    }

    /** Start the first sync once per login. Moving on does not cancel it or block the other steps. */
    private void syncLibrary() {
        if (syncing || !Tmdb.connected(this)) return;
        Context c = Profiles.capture(this);
        syncing = true;
        syncFailed = false;
        showSync();
        SAVE.submit(() -> {
            int count = -1;
            try { count = Tmdb.sync(c); } catch (Exception ignored) { }
            int result = count;
            h.post(() -> {
                if (isDestroyed() || isFinishing() || !Profiles.current(c)) return;
                syncing = false;
                syncedCount = result;
                syncFailed = result < 0;
                if (step == ACCOUNT) showSync();
            });
            if (result >= 0 && pendingMovie == null && Profiles.current(c)) Ui.loadMine(c);
        });
    }

    private void showSync() {
        if (syncStatus == null) return;
        syncStatus.setVisibility(syncing || syncFailed || syncedCount >= 0 ? View.VISIBLE : View.GONE);
        syncStatus.setClickable(syncFailed);
        syncStatus.setFocusable(syncFailed);
        syncStatus.setTextColor(syncFailed ? WRONG : SOFT);
        syncStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        syncStatus.setText(syncing ? "Sincronizando tu lista…" : syncFailed ? "No se pudo sincronizar. Toca para reintentar."
                : syncedCount == 0 ? "Sin pendientes. Añade una película desde Inicio."
                : "Pendientes sincronizados" + " · " + syncedCount);
    }

    // ---------- 2: genres ----------
    View genres() {
        View[] out = new View[1];
        LinearLayout in = page("¿Qué te gusta?", "Elige al menos " + ENOUGH + ". Con eso te recomiendo desde hoy.", true, out);
        Flow f = new Flow(this, dp(10));
        List<Integer> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < ListActivity.GID.length; i++) { ids.add(ListActivity.GID[i]); names.add(EMOJI[i] + "  " + ListActivity.GNAME[i]); }
        chips(f, ids, names, genres, this::genreNext);
        in.addView(f);
        genreNext();
        return out[0];
    }

    void genreNext() {
        int n = genres.size();
        next(n >= ENOUGH ? "Continuar" : n == 0 ? "Elige " + ENOUGH : "Te faltan " + (ENOUGH - n), n >= ENOUGH, () -> {
            String now = csv(genres);
            if (!now.equals(genresWere)) { genresWere = now; Store.put(this, "fav_genres", now); Tmdb.recFile(this).delete(); Store.put(this, "home_built", ""); }
            show(SEEN);
        });
    }

    static String csv(Collection<Integer> l) { StringBuilder b = new StringBuilder(); for (int x : l) b.append(b.length() == 0 ? "" : ",").append(x); return b.toString(); }

    // ---------- 3: what you've seen ----------
    View seen() {
        View[] out = new View[1];
        LinearLayout in = page("¿Cuáles ya viste?", "Un toque: la vi. Dos toques: me encantó, y queda con un 9 en tu cuenta.", false, out);
        GridView g = new GridView(this);
        g.setNumColumns(3);
        g.setHorizontalSpacing(dp(10));
        g.setVerticalSpacing(dp(10));
        g.setVerticalScrollBarEnabled(false);
        g.setSelector(new android.graphics.drawable.ColorDrawable(0));
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return titles.size(); }
            @Override public Object getItem(int i) { return titles.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup p) { Poster t = v instanceof Poster ? (Poster) v : new Poster(WelcomeActivity.this); t.bind(titles.get(i)); return t; }
        };
        g.setAdapter(ad);
        g.setOnItemClickListener((p, v, i, id) -> {
            String k = Store.key(titles.get(i));
            int m = (marks.getOrDefault(k, 0) + 1) % 3;
            if (m == 0) marks.remove(k); else marks.put(k, m);
            ((Poster) v).mark(m, true);
            seenNext();
        });
        in.addView(g, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView wait = Ui.text(this, "Buscando títulos…", 14, Ui.DIM);
        in.addView(wait, 2);
        link(in, "¿Vienes de Letterboxd o IMDb? Importa tu historial ›", () -> startActivity(new Intent(this, ImportActivity.class)));
        seenNext();
        String want = csv(genres);
        if (want.equals(titlesFor) && !titles.isEmpty()) wait.setVisibility(View.GONE);
        else work.submit(() -> {
            List<JSONObject> l = known(want);
            h.post(() -> {
                if (isDestroyed()) return;
                titles.clear();
                titles.addAll(l);
                titlesFor = want;
                wait.setVisibility(l.isEmpty() ? View.VISIBLE : View.GONE);
                if (l.isEmpty()) wait.setText("No pude traer títulos. Revisa tu internet o salta este paso.");
                ad.notifyDataSetChanged();
                rise(g, 0);
            });
        });
        return out[0];
    }

    /** The best known of your genres, films and series taking turns, without what's already marked. */
    List<JSONObject> known(String gen) {
        List<List<JSONObject>> rows = new ArrayList<>();
        for (String g : gen.split(",")) if (!g.isEmpty()) rows.add(Tmdb.section(this, "known_" + g, "/discover/movie?sort_by=vote_count.desc&with_genres=" + g, "movie"));
        rows.add(Tmdb.section(this, "known_all", "/discover/movie?sort_by=vote_count.desc", "movie"));
        rows.add(Tmdb.section(this, "known_tv", "/discover/tv?sort_by=vote_count.desc", "tv"));
        rows.add(Tmdb.section(this, "known_tv2", "/discover/tv?sort_by=vote_count.desc&page=2", "tv"));
        return mix(rows, 90, x -> Ui.seen(x));
    }

    static List<JSONObject> mix(List<List<JSONObject>> rows, int max, java.util.function.Predicate<JSONObject> out) {
        Map<String, JSONObject> l = new LinkedHashMap<>();
        for (int i = 0; i < 40; i++) for (List<JSONObject> r : rows) if (i < r.size() && l.size() < max && !out.test(r.get(i))) l.putIfAbsent(Store.key(r.get(i)), r.get(i));
        return new ArrayList<>(l.values());
    }

    void seenNext() {
        int n = marks.size();
        next(n == 0 ? "Ninguna, continuar" : "Guardar " + n + " y continuar", true, () -> { saveSeen(); show(PLACES); });
    }

    void saveSeen() {
        if (marks.isEmpty()) return;
        List<JSONObject> all = new ArrayList<>(), loved = new ArrayList<>();
        for (JSONObject x : titles) { int m = marks.getOrDefault(Store.key(x), 0); if (m > 0) all.add(x); if (m == 2) loved.add(x); }
        for (JSONObject x : loved) if (lovedArt.size() < 5) lovedArt.add(x.optString("poster"));
        for (JSONObject x : all) if (lovedArt.size() < 5 && !lovedArt.contains(x.optString("poster"))) lovedArt.add(x.optString("poster"));
        titles.removeAll(all);
        marks.clear();
        Context c = getApplicationContext();
        SAVE.submit(() -> {
            int bad = 0;
            Tmdb.before(c, all);
            for (JSONObject x : loved) try { Tmdb.rate(c, x.optString("type"), x.optInt("id"), 9); Ui.MINE.put(Store.key(x), 9.0); } catch (Exception e) { bad++; }
            Tmdb.ratedChanged(c);
            Tmdb.recFile(c).delete();
            Store.put(c, "home_built", "");
            Ui.touched();
            int fb = bad;
            if (bad > 0) h.post(() -> toast(fb == 1 ? "Una nota no llegó a TMDB; quedó como vista" : fb + " notas no llegaron a TMDB; quedaron como vistas"));
        });
    }

    /** One poster of the grid: a check if you saw it, a heart if you loved it. */
    final class Poster extends FrameLayout {
        final ImageView iv = new ImageView(getContext()), m = new ImageView(getContext());
        final View shade = new View(getContext());
        String key = "";

        Poster(Context c) {
            super(c);
            setBackground(Ui.round(Ui.CARD, dp(12)));
            setClipToOutline(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(iv, new LayoutParams(-1, -1));
            addView(shade, new LayoutParams(-1, -1));
            m.setPadding(dp(13), dp(13), dp(13), dp(13));
            m.setColorFilter(Color.WHITE);
            addView(m, new LayoutParams(dp(52), dp(52), Gravity.CENTER));
        }

        @Override protected void onMeasure(int w, int hh) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w) * 3 / 2, MeasureSpec.EXACTLY)); }

        void bind(JSONObject x) {
            String k = Store.key(x);
            if (!k.equals(key)) {
                key = k;
                iv.setImageBitmap(null);
                work.submit(() -> { Bitmap b = Img.get(WelcomeActivity.this, x.optString("poster"), "w342", dp(120)); h.post(() -> { if (b != null && k.equals(key)) { iv.setImageBitmap(b); iv.setAlpha(0f); iv.animate().alpha(1).setDuration(250); } }); });
            }
            setTag(x.optString("title"));
            mark(marks.getOrDefault(k, 0), false);
        }

        void mark(int how, boolean move) {
            setContentDescription(getTag() + (how == 1 ? ", la vi" : how == 2 ? ", me encantó" : ""));
            shade.setBackgroundColor(how == 0 ? 0 : 0x99000000);
            m.setVisibility(how == 0 ? GONE : VISIBLE);
            m.setImageResource(how == 2 ? R.drawable.ic_heart : R.drawable.ic_check);
            m.setBackground(Ui.round(how == 2 ? 0xFFE11D48 : 0xFF16A34A, dp(26)));
            m.animate().cancel();
            m.setScaleX(1);
            m.setScaleY(1);
            if (move) { tap(this); if (how > 0) pop(m, 0); }
        }
    }

    // ---------- 4: where you watch ----------
    final Set<String> plat = new LinkedHashSet<>();
    Map<String, Set<Integer>> platIds = new LinkedHashMap<>();

    View places() {
        View[] out = new View[1];
        LinearLayout in = page("¿Dónde ves?", "Primero te muestro lo que ya está incluido en lo que pagas.", true, out);
        Flow f = new Flow(this, dp(10));
        in.addView(f);
        f.setMinimumHeight(dp(60));
        LinearLayout c = box(in);
        ((LinearLayout.LayoutParams) c.getLayoutParams()).topMargin = dp(20);
        TextView[] v = new TextView[2];
        v[0] = Ui.option(this, c, "País", SettingsActivity.countryName(this), () -> SettingsActivity.chooseCountry(this, () -> show(PLACES)));
        if (Cartelera.here(this)) v[1] = Ui.option(this, c, "Tu Cine Colombia (opcional)", Cartelera.slug(this).isEmpty() ? "Para ver su cartelera aquí" : Cartelera.name(this), () -> Cartelera.choose(this, () -> v[1].setText(Cartelera.name(this))));
        plat.clear();
        plat.addAll(Plat.mine(this));
        Set<String> were = new LinkedHashSet<>(plat);
        next("Continuar", true, () -> { if (!plat.equals(were) && !platIds.isEmpty()) Plat.save(this, plat, platIds); show(AI); });
        TextView wait = Ui.text(this, "Buscando las de tu país…", 14, Ui.DIM);
        f.addView(wait);
        work.submit(() -> {
            Map<String, Set<Integer>> ids = null;
            try { ids = Plat.load(this); } catch (Exception ignored) { }
            Map<String, Set<Integer>> got = ids;
            h.post(() -> {
                if (isDestroyed() || f.getParent() == null) return;
                if (got == null) { wait.setText("No pude traerlas. Las eliges después en Perfil."); return; }
                platIds = got;
                f.removeAllViews();
                List<String> names = new ArrayList<>(plat);
                for (String n : got.keySet()) if (!names.contains(n) && names.size() < 14) names.add(n);
                chips(f, names, names, plat, () -> { });
            });
        });
        return out[0];
    }

    // ---------- 5: the AI ----------
    View ai() {
        View[] out = new View[1];
        LinearLayout in = page("Dale cerebro", "Con una IA le cuentas qué quieres ver y te lo busca. Puedes dejarlo para después.", true, out);
        plan(in, "Gratis", "Google Gemini", "Sin tarjeta. Pides qué ver con tus palabras, reconoce películas en una foto, arma listas y traduce reseñas. La narración usa la voz del teléfono.",
                "1. Toca «Abrir la página» y entra con tu cuenta de Google.\n2. Toca «Create API key» y cópiala.\n3. Pégala aquí.\n\nEn el plan gratis, Google puede usar lo que la app le manda (títulos, notas y las fotos que busques) para mejorar sus productos.",
                "https://aistudio.google.com/apikey", "gemini");
        plan(in, "Pro", "OpenAI", "Todo lo anterior, con voces más naturales para la narración y portadas de listas hechas con IA. Pagas por uso en tu cuenta.",
                "1. Toca «Abrir la página» y entra con tu cuenta.\n2. Crea una clave y cópiala.\n3. Pégala aquí.", "https://platform.openai.com/api-keys", "openai");
        next(Narrator.on(this) ? "Continuar" : "Seguir sin IA", true, () -> show(DONE));
        return out[0];
    }

    void plan(LinearLayout in, String tag, String name, String what, String steps, String url, String pref) {
        LinearLayout c = box(in), head = new LinearLayout(this), more = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.bold(this, tag, 12), st;
        boolean free = pref.equals("gemini");
        t.setTextColor(free ? 0xFF052E16 : 0xFF451A03);
        t.setBackground(Ui.round(free ? Ui.LIVE : 0xFFFBBF24, dp(10)));
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        TextView n = Ui.bold(this, name, 18);
        n.setPadding(dp(10), 0, 0, 0);
        head.addView(t);
        head.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron);
        head.addView(ch, new LinearLayout.LayoutParams(dp(20), dp(20)));
        c.addView(head);
        TextView w = Ui.text(this, what, 14, Ui.SOFT);
        w.setPadding(0, dp(10), 0, 0);
        c.addView(w);
        st = Ui.bold(this, Store.s(this, pref).isEmpty() ? "" : "✓ Ya tiene clave", 14);
        st.setTextColor(0xFF4ADE80);
        st.setPadding(0, dp(8), 0, 0);
        st.setVisibility(Store.s(this, pref).isEmpty() ? View.GONE : View.VISIBLE);
        c.addView(st);
        more.setOrientation(LinearLayout.VERTICAL);
        more.setPadding(0, dp(14), 0, 0);
        more.setVisibility(View.GONE);
        c.addView(more);
        c.setOnClickListener(v -> { boolean on = more.getVisibility() == View.GONE; more.setVisibility(on ? View.VISIBLE : View.GONE); ch.animate().rotation(on ? 90 : 0).setDuration(200); if (on) rise(more, 0); });
        more.addView(Ui.text(this, steps, 14, Ui.SOFT));
        link(more, "Abrir la página ›", () -> web(url));
        EditText e = field(more, "Pegar la clave aquí", true);
        link(more, "Conectar", () -> {
            String k = e.getText().toString().trim();
            if (k.isEmpty()) return;
            st.setVisibility(View.VISIBLE);
            st.setTextColor(Ui.SOFT);
            st.setText("Comprobando…");
            work.submit(() -> {
                String err = null;
                try { Narrator.ping(pref, k); } catch (Exception x) { err = String.valueOf(x.getMessage()); }
                String fe = err;
                h.post(() -> {
                    if (isDestroyed()) return;
                    st.setTextColor(fe == null ? 0xFF4ADE80 : 0xFFFCA5A5);
                    st.setText(fe == null ? "✓ Conectada" : Narrator.badKey(fe) ? "✕ No aceptan esa clave. Si la acabas de crear, espera un minuto." : "✕ No se pudo comprobar. Revisa tu internet.");
                    if (fe != null) return;
                    Store.put(this, pref, k);
                    Store.put(this, pref + "_bad", "");
                    pop(st, 0);
                    more.setVisibility(View.GONE);
                    ch.setRotation(0);
                    if (step == AI) next("Continuar", true, () -> show(DONE));
                });
            });
        });
    }

    // ---------- 6: ready ----------
    View done() {
        Pass p = new Pass(this);
        String user = Store.s(this, "user");
        p.brand = "MOVIE FILMS";
        p.kind = "FUNCIÓN PRIVADA";
        p.name = user.isEmpty() ? "Cinéfilo" : user;
        p.code = csv(genres);
        List<String> g = new ArrayList<>();
        for (int i = 0; i < ListActivity.GID.length; i++) if (genres.contains(ListActivity.GID[i]) && g.size() < 4) g.add(ListActivity.GNAME[i]);
        List<String> on = new ArrayList<>(Plat.mine(this));
        List<String[]> rows = new ArrayList<>();
        if (!g.isEmpty()) rows.add(new String[]{"Le gusta", String.join(", ", g)});
        if (!on.isEmpty()) rows.add(new String[]{"Ve en", String.join(", ", on.subList(0, Math.min(3, on.size())))});
        rows.add(new String[]{"Con", Narrator.on(this) ? "IA para elegir qué ver" : "Su propio criterio"});
        p.rows = rows.toArray(new String[0][]);
        int n = Ui.SEEN.size() + (int) Ui.MINE.keySet().stream().filter(k -> !Ui.SEEN.contains(k)).count();
        p.stub = new String[][]{{"Vistas", String.valueOf(n)}, {"Desde", String.valueOf(java.time.LocalDate.now().getYear())}};
        p.pics = new Bitmap[5];
        List<String> art = new ArrayList<>(lovedArt);
        for (String x : Wall.P) if (art.size() < 5) art.add("/" + x + ".jpg");
        for (int i = 0; i < 5; i++) { int k = i; work.submit(() -> { Bitmap b = Img.load(this, art.get(k), "w342", 342); h.post(() -> { p.pics[k] = b; p.invalidate(); }); }); }
        android.appwidget.AppWidgetManager m = getSystemService(android.appwidget.AppWidgetManager.class);
        android.content.ComponentName w = new android.content.ComponentName(this, CineWidget.class);
        boolean pin = m.isRequestPinAppWidgetSupported() && m.getAppWidgetIds(w).length == 0;
        return finale("Tu entrada está lista", "Muévela para verla brillar y tira del talón para entrar", p, "Entrar a mi cine", () -> sharePass(p, "MOVIE FILMS"), pin ? () -> m.requestPinAppWidget(w, null, null) : null, "Poner el widget");
    }

    void end() {
        boolean first = !Store.s(this, "welcome").isEmpty();
        Store.put(this, "welcome", "");
        if (first) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    /** Well-known posters drifting behind, tilted. */
    static final class Wall extends Backdrop {
        static final String[] P = GuestCatalog.ART;
        final Bitmap[] pics = new Bitmap[P.length];
        final float[] fade = new float[P.length];
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), g = new Paint();
        final RectF r = new RectF();
        final Path clip = new Path();
        final ExecutorService load = Ui.pool(4);

        Wall(Context c) {
            super(c);
            for (int i = 0; i < P.length; i++) { int k = i; load.submit(() -> { Bitmap b = Img.load(c, "/" + P[k] + ".jpg", "w342", 342); post(() -> { pics[k] = b; invalidate(); }); }); }
            load.shutdown();
        }

        @Override protected void onSizeChanged(int w, int hh, int ow, int oh) {
            g.setShader(new LinearGradient(0, 0, 0, hh, new int[]{0x66050506, 0x33050506, 0xE6050506, 0xFF050506}, new float[]{0, 0.25f, 0.6f, 0.78f}, Shader.TileMode.CLAMP));
        }

        @Override void paint(Canvas c, int w, int hh, float s) {
                float gap = Ui.dp(getContext(), 10), pw = w / 2.7f, ph = pw * 1.5f, step = ph + gap;
                int per = P.length / 4;
                c.save();
                c.rotate(-9, w / 2f, hh / 3f);
                for (int col = 0; col < 4; col++) {
                    float off = (s * Ui.dp(getContext(), 14) * (col % 2 == 0 ? 1 : -1) + col * step * 0.37f) % (step * per);
                    for (int i = -per; i < per * 2; i++) {
                        float x = -pw * 0.55f + col * (pw + gap), y = i * step + off - step;
                        if (y > hh || y + ph < -step) continue;
                        int k = col * per + Math.floorMod(i, per);
                        r.set(x, y, x + pw, y + ph);
                        if (pics[k] == null) { p.setColor(0xFF141417); c.drawRoundRect(r, gap, gap, p); continue; }
                        fade[k] = Math.min(1, fade[k] + (MOVES ? 0.02f : 1));
                        p.setAlpha((int) (255 * fade[k]));
                        c.save();
                        clip.reset();
                        clip.addRoundRect(r, gap, gap, Path.Direction.CW);
                        c.clipPath(clip);
                        c.drawBitmap(pics[k], null, r, p);
                        c.restore();
                        p.setAlpha(255);
                    }
                }
                c.restore();
                c.drawRect(0, 0, w, hh, g);
        }
    }
}
