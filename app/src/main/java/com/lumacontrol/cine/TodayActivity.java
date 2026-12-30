package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/** «¿Qué veo hoy?»: say it in your words or pick a mood, your time, a genre, your platforms and where to look → what to watch, with why. */
public class TodayActivity extends Base {
    static final int[] MIN = {0, 60, 90, 120, 150};
    static final String[] TIME = {"Sin límite", "1 h", "1 h 30", "2 h", "2 h 30"};
    final ExecutorService work = Ui.pool(6), imgs = Ui.pool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    final Set<String> gen = new LinkedHashSet<>(), plat = new LinkedHashSet<>(), told = new LinkedHashSet<>();
    static final String[] MOODS = {"Para reír", "Para llorar", "Que me vuele la cabeza", "Tranquila", "Con adrenalina", "Para ver en pareja", "Basada en hechos reales", "Coreana", "Clásico"};
    static final String[][] FROM = {{"both", "Todo"}, {"mine", "Mi Watchlist"}, {"new", "Cosas nuevas"}};
    final Set<String> mood = new LinkedHashSet<>();
    android.widget.EditText q;
    int time = 3;
    LinearLayout out, platBox;
    ScrollView screen;
    volatile int generation;
    final ExecutorService requests = Ui.pool(1);
    java.util.concurrent.Future<?> pending;
    final List<JSONObject> reserve = new ArrayList<>();
    final Map<String,String> reasons = new LinkedHashMap<>();
    TextView status, go;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = screen = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
        box.addView(Ui.backBar(this, "¿Qué veo hoy?"));
        try { time = Integer.parseInt(Store.s(this, "today_time", "3")); } catch (Exception ignored) { }
        if (time < 0 || time >= MIN.length) time = 3;
        plat.addAll(Plat.mine(this));
        if (!Store.s(this, "today_plat").isEmpty()) {
            Store.put(this, "today_plat_" + Store.country(this), Store.s(this, "today_plat"));
            Store.put(this, "today_plat", "");
        }
        if (plat.isEmpty()) for (String x : Store.s(this, "today_plat_" + Store.country(this)).split("\\|")) if (!x.isEmpty()) plat.add(x);
        box.addView(Ui.text(this, "Hasta tres opciones para el tiempo que tienes.", 15, Ui.SOFT));
        q = new android.widget.EditText(this);
        q.setHint("Cuéntame qué quieres ver. Ej: un robo muy bien planeado con giros al final");
        q.setTextColor(Ui.FG);
        q.setHintTextColor(Ui.DIM);
        q.setTextSize(Ui.sp(15));
        q.setMinLines(2);
        q.setMaxLines(4);
        q.setGravity(Gravity.TOP);
        q.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        q.setPadding(p, p, p, p);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-1, -2);
        ql.topMargin = Ui.dp(this, 16);
        box.setFocusableInTouchMode(true);
        box.addView(label("Buscar en"));
        LinearLayout fr = chips(box);
        Runnable[] df = {null};
        df[0] = () -> { fr.removeAllViews(); for (String[] x : FROM) chip(fr, x[1], x[0].equals(from()), v -> { reset(); Store.put(this, "today_from", x[0]); df[0].run(); }); };
        df[0].run();
        box.addView(label("Tengo"));
        LinearLayout times = chips(box);
        Runnable[] draw = {null};
        draw[0] = () -> { times.removeAllViews(); for (int i = 0; i < TIME.length; i++) { int k = i; chip(times, TIME[i], time == i, v -> { reset(); time = k; Store.put(this, "today_time", String.valueOf(k)); draw[0].run(); }); } };
        draw[0].run();
        box.addView(label("Género"));
        LinearLayout gs = chips(box);
        toggles(gs, java.util.Arrays.asList(ListActivity.GNAME), gen, () -> { });
        platBox = new LinearLayout(this);
        platBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(platBox);
        // Keep explicit services visible even before the first details arrive.
        Map<String, Integer> n = new LinkedHashMap<>();
        for (JSONObject it : Store.list(this)) for (String x : Plat.where(it, Store.country(this))) n.merge(x, 1, Integer::sum);
        List<String> names = new ArrayList<>(n.keySet());
        names.sort((x, y) -> n.get(y) - n.get(x));
        names.removeAll(plat);
        names.addAll(0, plat);
        platformFilters(names);
        TextView refine = label("Ánimo o petición especial · IA opcional");
        box.addView(refine);
        LinearLayout optional = new LinearLayout(this);
        optional.setOrientation(LinearLayout.VERTICAL);
        optional.setVisibility(View.GONE);
        box.addView(optional);
        optional.addView(q, ql);
        LinearLayout moods = chips(optional);
        toggles(moods, java.util.Arrays.asList(MOODS), mood, () -> { });
        optional.addView(Ui.text(this, "La IA recibe tu petición, títulos pendientes y gustos. Para elegir sin IA, deja este apartado vacío.", 13, Ui.DIM));
        refine.setTextColor(Ui.LIVE);
        refine.setText("+  " + "Ánimo o petición especial · IA opcional");
        refine.setOnClickListener(v -> {
            boolean expand = optional.getVisibility() != View.VISIBLE;
            if (!expand && (!mood.isEmpty() || q.length() > 0)) {
                mood.clear();
                q.setText("");
                toggles(moods, java.util.Arrays.asList(MOODS), mood, () -> { });
                reset();
            }
            optional.setVisibility(expand ? View.VISIBLE : View.GONE);
            refine.setText((expand ? "−  " : "+  ") + "Ánimo o petición especial · IA opcional");
        });
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
            public void onTextChanged(CharSequence s, int a, int b, int n) { reset(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        go = Ui.bold(this, "Recomiéndame", 15);
        go.setTextColor(Ui.BG);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 24)));
        go.setOnClickListener(v -> go());
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        gl.topMargin = Ui.dp(this, 24);
        box.addView(go, gl);
        status = Ui.text(this, "", 13, Ui.SOFT);
        status.setPadding(0, Ui.dp(this, 14), 0, 0);
        box.addView(status);
        out = new LinearLayout(this);
        out.setOrientation(LinearLayout.VERTICAL);
        box.addView(out);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        again();
    }

    private void platformFilters(List<String> names) {
        platBox.removeAllViews();
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(label("Plataformas" + " · " + Store.country(this)), new LinearLayout.LayoutParams(0, -2, 1));
        TextView more = Ui.bold(this, names.isEmpty() ? "Elegir plataformas" : "Ver todas", 15);
        more.setTextColor(Ui.LIVE);
        more.setMinHeight(Ui.dp(this, 48));
        more.setGravity(Gravity.CENTER);
        bar.addView(more);
        platBox.addView(bar);
        if (!names.isEmpty()) {
            platBox.addView(Ui.text(this, "Solo en las seleccionadas. Sin selección se aceptan todas.", 13, Ui.DIM));
            toggles(chips(platBox), names, plat, this::rememberServices);
        }
        more.setOnClickListener(v -> {
            more.setEnabled(false);
            more.setText("Cargando…");
            work.submit(() -> {
                List<String> available = new ArrayList<>();
                try { available.addAll(Plat.load(this).keySet()); } catch (Exception ignored) { }
                h.post(() -> {
                    if (isDestroyed() || !Profiles.current(this)) return;
                    more.setEnabled(true);
                    more.setText(names.isEmpty() ? "Elegir plataformas" : "Ver todas");
                    if (available.isEmpty()) { Remind.toast(this, "No se pudo leer las plataformas. Revisa tu internet"); return; }
                    LinkedHashSet<String> entries = new LinkedHashSet<>(plat);
                    entries.addAll(names);
                    entries.addAll(available);
                    String[] all = entries.toArray(new String[0]);
                    boolean[] on = new boolean[all.length];
                    for (int i = 0; i < all.length; i++) on[i] = plat.contains(all[i]);
                    Ui.dialog(this, "Plataformas").setMultiChoiceItems(all, on, (d,k,yes) -> on[k] = yes)
                            .setPositiveButton("Aplicar", (d,w) -> {
                                plat.clear();
                                for (int i = 0; i < all.length; i++) if (on[i]) plat.add(all[i]);
                                reset();
                                rememberServices();
                                List<String> selected = new ArrayList<>(plat);
                                for (String n : names) if (!selected.contains(n)) selected.add(n);
                                platformFilters(selected);
                            }).setNegativeButton("Cancelar", null).show();
                });
            });
        });
    }

    private void rememberServices() {
        if (Plat.mine(this).isEmpty()) Store.put(this, "today_plat_" + Store.country(this), String.join("|", plat));
    }

    @Override protected void onDestroy() {
        generation++;
        if (pending != null) pending.cancel(true);
        requests.shutdownNow();
        work.shutdownNow();
        imgs.shutdownNow();
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    TextView label(String t) {
        TextView v = Ui.bold(this, t, 15);
        v.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 10));
        return v;
    }

    LinearLayout chips(LinearLayout box) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        hs.addView(r);
        box.addView(hs);
        return r;
    }

    void chip(ViewGroup r, String t, boolean on, android.view.View.OnClickListener l) {
        TextView c = Ui.text(this, t, 14, on ? 0xFFFFFFFF : Ui.SOFT);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
        c.setBackground(Ui.round(on ? Ui.PICKED : Ui.CARD, Ui.dp(this, 20)));
        c.setSelected(on);
        c.setMinHeight(Ui.dp(this, 48));
        c.setGravity(Gravity.CENTER);
        c.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        r.addView(c, lp);
    }

    void toggles(LinearLayout r, List<String> names, Set<String> on, Runnable changed) {
        r.removeAllViews();
        for (String n : names) chip(r, n, on.contains(n), v -> { if (!on.remove(n)) on.add(n); reset(); changed.run(); toggles(r, names, on, changed); });
    }

    /** Fits the time you have; a series counts one episode, and an unknown length only fits without a limit. */
    static boolean fits(int runtime, int max) { return max == 0 || runtime > 0 && runtime <= max; }

    static String length(JSONObject it) {
        int m = Pick.runtime(it);
        String t = m <= 0 ? "" : m < 60 ? m + " min" : m / 60 + " h" + (m % 60 > 0 ? " " + m % 60 + " min" : "");
        return Pick.tv(it) ? t.isEmpty() ? Pick.length(it) : t + " por capítulo" : t;
    }

    String from() { return Store.s(this, "today_from", "mine"); }

    private void reset() {
        generation++;
        if (pending != null) pending.cancel(true);
        reserve.clear();
        told.clear();
        reasons.clear();
        if (out == null) return;
        go.setEnabled(true);
        go.setAlpha(1f);
        go.setText("Recomiéndame");
        status.setText("");
        out.removeAllViews();
        again();
    }

    void go() {
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(q.getWindowToken(), 0);
        String want = (String.join(", ", mood) + " " + q.getText().toString()).trim();
        if (!want.isEmpty() && !Narrator.on(this)) {
            status.setText("Activa la IA en Perfil o quita la petición y el ánimo para elegir sin IA.");
            return;
        }
        int id = ++generation;
        go.setEnabled(false);
        go.setAlpha(.5f);
        reserve.clear();
        reasons.clear();
        status.setText(want.isEmpty() ? "Buscando opciones…" : "Pensando…");
        orb();
        Set<String> skip = Taste.no(this);
        skip.addAll(told);
        Tonight rules = new Tonight(from(), MIN[time], Store.country(this), gen, plat, skip);
        pending = requests.submit(() -> choose(id, rules, want));
    }

    /** Turns in the empty space while the answer comes. */
    void orb() {
        out.removeAllViews();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 210));
        lp.topMargin = Ui.dp(this, 18);
        out.addView(new Fx.Orb(this, 0xFF22C55E, 0xFF5EEAD4), lp);
    }

    private void choose(int id, Tonight rules, String want) {
        Map<String,String> why = new LinkedHashMap<>();
        List<JSONObject> good = new ArrayList<>();
        try {
            Map<String,JSONObject> mine = new LinkedHashMap<>();
            for (JSONObject it : Store.list(this)) mine.put(Store.key(it), it);
            List<JSONObject> pool = new ArrayList<>();
            if (want.isEmpty()) {
                pool.addAll(mine.values());
                if (!rules.from.equals("mine")) {
                    pool.addAll(Smart.saved(Tmdb.recFile(this)));
                    pool.addAll(Tmdb.section(this, "s" + Integer.toHexString("/trending/movie/week".hashCode()), "/trending/movie/week", "movie"));
                }
                Taste taste = Taste.of(this);
                Collections.shuffle(pool);
                pool.sort((x,y) -> Double.compare(rank(y, taste), rank(x, taste)));
            } else pool.addAll(ask(id, rules, want, mine, why));
            Set<String> keys = new LinkedHashSet<>();
            pool.removeIf(it -> !rules.candidate(it, mine.containsKey(Store.key(it)) || Ui.pending(this, it))
                    || !keys.add(Store.key(it)));
            // Fetch small batches, count only missing details against the budget and retain a replacement.
            int requested = 0;
            List<JSONObject> updated = new ArrayList<>();
            for (int start = 0; start < pool.size() && good.size() < 6; start += 5) {
                if (id != generation) return;
                List<JSONObject> batch = new ArrayList<>();
                List<java.util.concurrent.Future<?>> jobs = new ArrayList<>();
                for (int i = start; i < Math.min(start + 5, pool.size()); i++) {
                    JSONObject it = new JSONObject(pool.get(i).toString());
                    boolean fetch = !rules.platforms.isEmpty() && !Tmdb.freshOffers(it, rules.country)
                            || rules.max > 0 && Pick.runtime(it) <= 0;
                    if (fetch) {
                        if (requested++ >= 40) continue;
                        jobs.add(work.submit(() -> {
                            if (id != generation) return;
                            try { Tmdb.details(this, it); } catch (Exception ignored) { }
                        }));
                        updated.add(it);
                    }
                    batch.add(it);
                }
                for (java.util.concurrent.Future<?> job : jobs) job.get();
                if (id != generation) return;
                for (JSONObject it : batch) if (rules.fits(it) && (rules.platforms.isEmpty() || Tmdb.freshOffers(it, rules.country))) good.add(it);
            }
            if (id != generation) return;
            Store.mergeDetails(this, updated);
            show(id, good, why, rules.from.equals("mine") && mine.isEmpty() ? "Tu lista está vacía. Prueba con Cosas nuevas."
                    : "No encontré más coincidencias. Prueba a cambiar el tiempo o las plataformas.");
        } catch (Exception e) {
            if (id == generation) show(id, new ArrayList<>(), why, "No se pudo completar la búsqueda. Vuelve a intentarlo.");
        }
    }

    private double rank(JSONObject it, Taste taste) {
        return taste.fit(it) * 1.5 + it.optDouble("tmdbVote", 0) / 3;
    }

    /** Free text is optional. Recheck the identity and the same hard limits as local results. */
    private List<JSONObject> ask(int id, Tonight rules, String want, Map<String,JSONObject> mine, Map<String,String> why) throws Exception {
        StringBuilder pendingTitles = new StringBuilder(), liked = new StringBuilder();
        int count = 0;
        for (JSONObject it : mine.values()) if (count < 250 && !Ui.seen(it) && !rules.skipped.contains(Store.key(it)) && rules.genre(it)) {
            pendingTitles.append(Store.key(it)).append(" | ").append(it.optString("title")).append(" (").append(it.optString("year")).append(")\n");
            count++;
        }
        for (JSONObject r : Tmdb.rated(this)) if (r.optDouble("mine") >= 8 && liked.length() < 1500) liked.append(r.optString("title")).append("; ");
        if (id != generation) return new ArrayList<>();
        String sys = (L.en ? "Suggest up to ten different titles. Give a short reason in English without spoilers. "
                : "Sugiere hasta 10 candidatos distintos para ver hoy. Explica en una frase breve sin spoilers. ")
                + (rules.from.equals("mine") ? "Solo pendientes. " : rules.from.equals("new") ? "Solo títulos fuera de los pendientes. " : "")
                + " " + (rules.max > 0 ? "Máximo" + " " + rules.max + " minutos por película o episodio. " : "")
                + " " + (L.en ? "Use the supplied ID for watchlist items. Only return JSON " : "Si es pendiente copia su id. Devuelve solo JSON ") + "{\"items\":[{\"id\":\"movie:123\",\"title\":\"...\",\"type\":\"movie|tv\",\"year\":\"AAAA\",\"why\":\"...\"}]}";
        String prompt = want + "\n" + rules.genres + "\n" + rules.country + " " + rules.platforms
                + (L.en ? "\nWatchlist:\n" : "\nPendientes:\n") + pendingTitles + (L.en ? "\nI like: " : "\nMe gustan: ") + liked;
        JSONArray a = new JSONObject(Narrator.chat(this, sys, prompt, true)).optJSONArray("items");
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; a != null && i < Math.min(a.length(), 10) && id == generation; i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || Tmdb.s(x, "title").isEmpty() || !Tmdb.s(x, "year").matches("[0-9]{4}")
                    || !Tmdb.s(x, "type").matches("movie|tv")) continue;
            JSONObject it = mine.get(x.optString("id"));
            if (it == null || !Tonight.sameTitle(it, x)) {
                it = null;
                for (JSONObject m : mine.values()) if (Tonight.sameTitle(m, x)) { it = m; break; }
            }
            if (it == null && !rules.from.equals("mine"))
                it = Tmdb.byTitle(this, x.optString("title"), x.optString("year"), x.optString("type"));
            if (it == null || !Tonight.sameTitle(it, x)) continue;
            out.add(it);
            why.put(Store.key(it), Tmdb.s(x, "why"));
        }
        return out;
    }

    private void show(int id, List<JSONObject> good, Map<String,String> why, String empty) {
        h.post(() -> {
            if (id != generation || isDestroyed() || !Profiles.current(this)) return;
            go.setEnabled(true);
            go.setAlpha(1f);
            out.removeAllViews();
            reasons.putAll(why);
            List<JSONObject> visible = new ArrayList<>();
            for (JSONObject it : good) {
                if (visible.size() == 3) reserve.add(it);
                else visible.add(it);
            }
            for (JSONObject it : visible) {
                told.add(Store.key(it));
                out.addView(card(it, why.getOrDefault(Store.key(it), ""), visible));
            }
            status.setText(visible.isEmpty() ? empty : visible.size() == 1 ? "Una opción que encaja" : "Opciones que encajan");
            go.setText(visible.isEmpty() ? "Recomiéndame" : "Dame otras");
            if (visible.isEmpty()) told.clear();
            again();
            screen.post(() -> { if (id == generation) screen.smoothScrollTo(0, go.getTop()); });
        });
    }

    /** At the end: bring back what you turned down. */
    void again() {
        View old = out.findViewWithTag("again");
        if (old != null) out.removeView(old);
        int n = Taste.no(this).size();
        if (n == 0) return;
        TextView t = Ui.text(this, n == 1 ? "Volver a sugerir la que descartaste" : "Volver a sugerir las " + n + " que descartaste", 13, Ui.DIM);
        t.setTag("again");
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 10));
        t.setOnClickListener(v -> { Store.put(this, "today_no", ""); Store.put(this, "home_built", ""); told.clear(); again(); Remind.toast(this, "Listo, pueden volver a salir"); });
        out.addView(t);
    }

    View card(JSONObject it, String why, List<JSONObject> all) {
        LinearLayout r = new LinearLayout(this);
        r.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        r.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.PANEL, Ui.dp(this, 8)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 126)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView t = Ui.bold(this, it.optString("title"), 17);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(t);
        List<String> w = Plat.where(it, Store.country(this)), m = new ArrayList<>();
        for (String x : new String[]{it.optString("year"), length(it)}) if (!x.isEmpty()) m.add(x);
        col.addView(Ui.text(this, String.join(" · ", m), 13, Ui.SOFT));
        // the ones you asked for go first
        w.sort((x, y) -> (plat.contains(x) ? 0 : 1) - (plat.contains(y) ? 0 : 1));
        col.addView(Ui.text(this, w.isEmpty() ? "Suscripción sin confirmar" : "En " + String.join(", ", w.subList(0, Math.min(2, w.size()))), 13, w.isEmpty() ? Ui.DIM : Ui.LIVE));
        List<String> g = Pick.genres(it);
        String local = why.isEmpty() ? Taste.of(this).why(it) : why;
        if (local.isEmpty()) {
            List<String> facts = new ArrayList<>();
            if (Store.find(this, Store.key(it)) != null) facts.add("De tus pendientes");
            if (!g.isEmpty()) facts.add(g.get(0));
            if (MIN[time] > 0 && Pick.runtime(it) > 0) facts.add("Cabe en tu tiempo");
            if (facts.isEmpty() && it.optDouble("tmdbVote") > 0) facts.add("TMDB " + Ui.num(it.optDouble("tmdbVote")) + "/10");
            local = facts.isEmpty() ? "Una alternativa para descubrir" : String.join(" · ", facts);
        }
        TextView y = Ui.text(this, local, 14, Ui.FG);
        y.setPadding(0, Ui.dp(this, 8), 0, 0);
        col.addView(y);
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        r.setOnClickListener(v -> { Ui.lastTap = iv; Ui.ctx = all; Ui.open(this, it); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 12);
        r.setLayoutParams(lp);
        TextView no = Ui.bold(this, "Esta no", 13);
        no.setTextColor(Ui.DIM);
        no.setMinHeight(Ui.dp(this, 48));
        no.setPadding(0, Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 4));
        no.setContentDescription("Esta no: " + it.optString("title"));
        no.setOnClickListener(v -> {
            Taste.refuse(this, it);
            int at = out.indexOfChild(r);
            out.removeView(r);
            all.remove(it);
            if (!reserve.isEmpty()) {
                JSONObject n = reserve.remove(0);
                all.add(at, n);
                told.add(Store.key(n));
                out.addView(card(n, reasons.getOrDefault(Store.key(n), ""), all), at);
            }
            status.setText(all.isEmpty() ? "Puedes pedir otras opciones." : all.size() == 1 ? "Una opción que encaja" : "Opciones que encajan");
            again();
        });
        col.addView(no);
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w342", Ui.dp(this, 84)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        return r;
    }
}
