package com.lumacontrol.cine;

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
    static final int[] MIN = {0, 60, 90, 120, 150, 180};
    static final String[] TIME = {"Sin límite", "1 h", "90 min", "2 h", "2 h 30", "3 h"};
    static final String[][] FROM = {{"both", "Mezclar"}, {"mine", "Watchlist"}, {"new", "Descubrir"}};
    static final String[] MOODS = {"Para reír", "Para llorar", "Que me vuele la cabeza", "Tranquila", "Con adrenalina", "Para ver en pareja", "Basada en hechos reales", "Coreana", "Clásico"};
    final ExecutorService work = Ui.pool(4), imgs = Ui.pool(3), requests = Ui.pool(1);
    final Handler h = new Handler(Looper.getMainLooper());
    final Set<String> gen = new LinkedHashSet<>(), plat = new LinkedHashSet<>(), mood = new LinkedHashSet<>();
    final TonightDeck deck = new TonightDeck();
    final Map<String,String> reasons = new LinkedHashMap<>();
    final Set<String> saved = new LinkedHashSet<>();
    android.widget.EditText q;
    int time = 3;
    volatile int revision;
    LinearLayout out, extra;
    ScrollView screen;
    volatile int generation;
    java.util.concurrent.Future<?> pending;
    TextView status, clock, services, source, genre, refine;
    String origin, owner, empty = "", request = "";
    boolean guest, opened;
    private String region;
    private TextView countryButton;
    private final Map<String,String> serviceNames = new LinkedHashMap<>();
    // Only used by the serial chooser. Forget detail responses with this screen.
    private final Map<String,JSONObject> verified = new LinkedHashMap<>();
    final Runnable local = () -> go("");

    static void start(android.app.Activity a, boolean catalog) {
        a.startActivity(new android.content.Intent(a,TodayActivity.class).putExtra("catalog",catalog));
    }

    private int dp(int n) { return Ui.dp(this, n); }

    private LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    private TextView button(String text, boolean main, Runnable onClick) {
        TextView v = Ui.bold(this, text, 17);
        v.setTextColor(main ? Ui.INK : Ui.FG);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));
        v.setPadding(dp(8),dp(7),dp(8),dp(7));
        v.setBackground(Ui.round(main ? Ui.LIVE : Ui.PANEL, dp(18)));
        v.setFocusable(true);
        v.setOnClickListener(t -> onClick.run());
        return v;
    }

    private TextView part(LinearLayout row, float weight, String title, boolean main, Runnable action) {
        TextView v = button(title, main, action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-1,weight);
        if (row.getChildCount() > 0) lp.leftMargin = dp(7);
        row.addView(v, lp);
        return v;
    }

    private String pref(String key) { return guest ? key + "_catalog_" + owner : key; }
    private boolean active() {
        return !isDestroyed() && !isFinishing() && Profiles.current(this)
                && (!guest || owner.equals(GoogleStore.owner(this)));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Android supplies the launch intent after attachBaseContext has selected the theme.
        guest = getIntent().getBooleanExtra("catalog",false);
        owner = guest ? GoogleStore.owner(this) : "";
        screen = new ScrollView(this);
        screen.setBackgroundColor(Ui.BG);
        LinearLayout box = column();
        box.setPadding(dp(16), dp(6), dp(16), dp(36));
        box.setFocusableInTouchMode(true);
        screen.addView(box);
        setContentView(screen);
        LinearLayout bar = Ui.backBar(this, "¿Qué veo hoy?");
        box.addView(bar);
        try { time = Integer.parseInt(Store.s(this, pref("today_time"), "3")); } catch (Exception ignored) { }
        if (time < 0 || time >= MIN.length) time = 3;
        origin = Store.s(this, pref("today_from"), "both");
        if (guest && owner.isEmpty()) origin = "new";
        if (guest) {
            region=GuestOffers.country(this);
            plat.addAll(GuestOffers.selected(this,region));
            countryButton=button("",false,() -> GuestOffers.chooseCountry(this,this::regionChanged));
            countryButton.setTextSize(Ui.sp(16));
            countryButton.setTextColor(Ui.LIVE);
            countryButton.setBackground(null);
            countryButton.setMaxWidth(dp(142));
            bar.addView(countryButton);
        } else {
            region=Store.country(this);
            plat.addAll(Plat.mine(this));
            if (!Store.s(this, "today_plat").isEmpty()) {
                Store.put(this, "today_plat_" + Store.country(this), Store.s(this, "today_plat"));
                Store.put(this, "today_plat", "");
            }
            if (plat.isEmpty()) for (String x : Store.s(this,"today_plat_" + Store.country(this)).split("\\|")) if (!x.isEmpty()) plat.add(x);
            genre = button("Género", false, () -> select("Género", ListActivity.GNAME, gen));
            genre.setTextSize(Ui.sp(15));
            genre.setBackground(null);
            bar.addView(genre);
        }
        LinearLayout filters = new LinearLayout(this);
        filters.setPadding(0,dp(10),0,0);
        clock = part(filters, .84f, "", false, () ->
            Ui.dialog(this, "Tiempo disponible").setSingleChoiceItems(TIME, time, (d,k) -> {
                d.dismiss(); time = k;
                Store.put(this,pref("today_time"),String.valueOf(k));
                refresh();
            }).show());
        services = part(filters, 1.35f, "", false, this::platforms);
        if (!guest || !owner.isEmpty()) source = part(filters, 1.1f, "", false, () ->
            Ui.choose(this, "Buscar en", FROM, origin, k -> {
                origin = k;
                Store.put(this,pref("today_from"),k);
                refresh();
            }));
        filters.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(filters);
        status = Ui.text(this, "", 15, Ui.SOFT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(dp(2),dp(14),dp(2),dp(12));
        box.addView(status);
        out = column();
        box.addView(out);
        if (!guest) optional(box);
        refresh();
    }

    private void optional(LinearLayout box) {
        extra = column();
        extra.setVisibility(View.GONE);
        refine = button("+  " + "Ánimo o petición especial · IA opcional", false, () -> {
            boolean expand = extra.getVisibility() != View.VISIBLE;
            extra.setVisibility(expand ? View.VISIBLE : View.GONE);
            refine.setText((expand ? "−  " : "+  ") + "Ánimo o petición especial · IA opcional");
            if (expand) screen.post(() -> screen.smoothScrollTo(0,refine.getTop()));
        });
        refine.setTextSize(Ui.sp(15));
        refine.setBackground(null);
        refine.setTextColor(Ui.LIVE);
        box.addView(refine);
        box.addView(extra);
        q = new android.widget.EditText(this);
        q.setHint("Cuéntame qué quieres ver. Ej: un robo muy bien planeado con giros al final");
        q.setTextColor(Ui.FG);
        q.setHintTextColor(Ui.DIM);
        q.setTextSize(Ui.sp(16));
        q.setMinLines(2);
        q.setMaxLines(4);
        q.setBackground(Ui.round(Ui.CARD, dp(16)));
        q.setPadding(dp(14), dp(14), dp(14), dp(14));
        extra.addView(q);
        LinearLayout moods = chips(extra);
        toggles(moods, java.util.Arrays.asList(MOODS), mood);
        TextView hint = Ui.text(this,"La IA recibe tu petición, títulos pendientes y gustos. Para elegir sin IA, deja este apartado vacío.", 15, Ui.SOFT);
        hint.setPadding(0,dp(8),0,dp(12));
        extra.addView(hint);
        extra.addView(button("Consultar con IA", true, () -> {
            String text = (String.join(", ", mood) + " " + q.getText()).trim();
            if (text.isEmpty()) { q.requestFocus(); return; }
            if (!Narrator.on(this)) { Remind.toast(this,"Activa la IA en Perfil o quita la petición y el ánimo para elegir sin IA."); return; }
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(q.getWindowToken(),0);
            deck.shown.clear();
            go(text);
        }));
    }

    private void select(String title, String[] all, Set<String> target) {
        boolean[] on = new boolean[all.length];
        for (int i=0; i<all.length; i++) on[i] = target.contains(all[i]);
        Ui.dialog(this, title).setMultiChoiceItems(all,on,(d,k,yes) -> on[k]=yes)
                .setPositiveButton("Aplicar",(d,w) -> {
                    target.clear();
                    for (int i=0; i<all.length; i++) if (on[i]) target.add(all[i]);
                    refresh();
                }).setNeutralButton("Todas",(d,w) -> { target.clear(); refresh(); })
                .setNegativeButton("Cancelar",null).show();
    }

    private void regionChanged() {
        if (!active()) return;
        region=GuestOffers.country(this);
        serviceNames.clear();
        plat.clear();
        plat.addAll(GuestOffers.selected(this,region));
        refresh();
    }

    private void clearServices() {
        plat.clear();
        GuestOffers.save(this,region,plat);
        refresh();
    }

    private void catalogServices(String market) {
        Map<String,String> available=new LinkedHashMap<>();
        try { available.putAll(GuestOffers.services(market)); } catch (Exception ignored) { }
        h.post(() -> {
            if (!active()) return;
            services.setEnabled(true);
            if (!region.equals(market)) { labels(); return; }
            serviceNames.putAll(available);
            labels();
            if (available.isEmpty()) {
                android.app.AlertDialog.Builder dialog=Ui.dialog(this,"Plataformas")
                        .setMessage("No se pudo leer las plataformas. Revisa tu internet")
                        .setNegativeButton("Cancelar",null).setPositiveButton("Reintentar",(d,w) -> platforms());
                if (!plat.isEmpty()) dialog.setNeutralButton("Todas",(d,w) -> clearServices());
                dialog.show();
                return;
            }
            List<String> ids=new ArrayList<>(available.keySet());
            ids.sort((x,y) -> Boolean.compare(plat.contains(y),plat.contains(x)));
            String[] names=new String[ids.size()];
            boolean[] on=new boolean[ids.size()];
            for (int i=0; i<ids.size(); i++) {
                names[i]=available.get(ids.get(i));
                on[i]=plat.contains(ids.get(i));
            }
            Ui.dialog(this,"Solo con suscripción"+" · "+market)
                    .setMultiChoiceItems(names,on,(d,k,yes) -> {
                        on[k]=yes;
                        int count=0;
                        for (boolean check:on) if (check) count++;
                        if (count>GuestOffers.MAX_SERVICES) {
                            on[k]=false;
                            ((android.app.AlertDialog)d).getListView().setItemChecked(k,false);
                            Remind.toast(this,"Elige hasta 16 plataformas.");
                        }
                    }).setPositiveButton("Aplicar",(d,w) -> {
                        if (!active() || !market.equals(region)) return;
                        plat.clear();
                        for (int i=0;i<ids.size();i++) if (on[i]) plat.add(ids.get(i));
                        GuestOffers.save(this,region,plat);
                        refresh();
                    }).setNeutralButton("Todas",(d,w) -> clearServices()).setNegativeButton("Cancelar",null).show();
        });
    }

    private void platforms() {
        services.setEnabled(false);
        services.setText("Cargando…");
        if (guest) {
            String market=region;
            work.submit(() -> catalogServices(market));
            return;
        }
        work.submit(() -> {
            Set<String> available = new LinkedHashSet<>(Plat.mine(this));
            try { available.addAll(Plat.load(this).keySet()); } catch (Exception ignored) { }
            h.post(() -> {
                if (!active()) return;
                services.setEnabled(true);
                labels();
                Set<String> entries = new LinkedHashSet<>(plat);
                entries.addAll(available);
                if (entries.isEmpty()) { Remind.toast(this,"No se pudo leer las plataformas. Revisa tu internet"); return; }
                select("Incluidas en suscripción" + " · " + Store.country(this), entries.toArray(new String[0]), plat);
            });
        });
    }

    private void labels() {
        clock.setText(TIME[time] + "  ▾");
        clock.setContentDescription("Tiempo disponible" + " · " + TIME[time]);
        if (source != null) for (String[] pair : FROM) if (pair[0].equals(origin)) source.setText(pair[1] + "  ▾");
        if (guest) {
            String country=SettingsActivity.countryName(region);
            countryButton.setText(country+"  ▾");
            countryButton.setContentDescription("País de las plataformas"+" · "+country);
            String label=plat.isEmpty() ? "Plataformas" : plat.size()==1
                    ? serviceNames.getOrDefault(plat.iterator().next(),"1 plataforma") : plat.size()+" "+"plataformas";
            services.setText(label+"  ▾");
            services.setTextColor(plat.isEmpty() ? Ui.FG : Ui.LIVE);
            services.setMaxLines(2);
            services.setEllipsize(android.text.TextUtils.TruncateAt.END);
            services.setContentDescription(plat.isEmpty() ? "Plataformas"+" · "+country : "Plataformas"+" · "+country+" · "+label);
            return;
        }
        String name = plat.isEmpty() ? "Plataformas" : plat.size() == 1 ? plat.iterator().next()
                : Plat.mine(this).equals(plat) ? "Mis plataformas" : plat.size()+" "+ "plataformas";
        services.setText(name + "  ▾");
        services.setContentDescription("Plataformas" + " · " + Store.country(this) + " · " + (plat.isEmpty() ? name : String.join(", ",plat)));
        genre.setText(gen.isEmpty() ? "Género" + "  ▾" : gen.size() == 1 ? gen.iterator().next() + "  ▾" : "Género" + " ("+gen.size()+")");
        genre.setTextColor(gen.isEmpty() ? Ui.SOFT : Ui.LIVE);
    }

    private void refresh() {
        labels();
        if (!guest && Plat.mine(this).isEmpty()) Store.put(this, "today_plat_"+Store.country(this),String.join("|",plat));
        deck.shown.clear();
        h.removeCallbacks(local);
        revision++;
        generation++;
        if (pending != null) pending.cancel(true);
        out.removeAllViews();
        status.setText("Buscando opciones…");
        h.postDelayed(local,150);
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

    void toggles(LinearLayout r, List<String> names, Set<String> on) {
        r.removeAllViews();
        for (String n : names) chip(r, n, on.contains(n), v -> { if (!on.remove(n)) on.add(n); toggles(r, names, on); });
    }

    /** Fits the time you have; a series counts one episode, and an unknown length only fits without a limit. */
    static boolean fits(int runtime, int max) { return max == 0 || runtime > 0 && runtime <= max; }

    static String length(JSONObject it) {
        int m = Pick.runtime(it);
        String t = m <= 0 ? "" : m < 60 ? m + " min" : m / 60 + " h" + (m % 60 > 0 ? " " + m % 60 + " min" : "");
        return Pick.tv(it) ? t.isEmpty() ? Pick.length(it) : t + " por capítulo" : t;
    }

    @Override protected void onResume() {
        super.onResume();
        if (!active()) { finish(); return; }
        if (opened) {
            opened = false;
            if (guest) refresh();
            else if (deck.pruneSeen()) draw();
        }
    }

    private Set<String> refused() {
        if (!guest) return Taste.no(this);
        Set<String> no = new LinkedHashSet<>(java.util.Arrays.asList(Store.s(this,pref("today_no")).split(",")));
        no.remove("");
        return no;
    }

    private void go(String want) {
        if (!active() || guest && !want.isEmpty()) return;
        h.removeCallbacks(local);
        if (pending != null) pending.cancel(true);
        int id = ++generation;
        request = want;
        reasons.clear();
        deck.replace(Collections.emptyList());
        status.setText(want.isEmpty() ? "Buscando opciones…" : "Pensando…");
        out.removeAllViews();
        android.widget.ProgressBar progress = new android.widget.ProgressBar(this);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        out.addView(progress, new LinearLayout.LayoutParams(-1,dp(64)));
        screen.scrollTo(0,0);
        Set<String> skip = refused();
        skip.addAll(deck.shown);
        skip.addAll(deck.skipped);
        Tonight rules = new Tonight(origin, MIN[time], region, gen, plat, skip,guest);
        pending = requests.submit(() -> choose(id,rules,want));
    }

    // Only country, service IDs and time go to Discover. Exclusions and Watchlist
    // membership stay on this device. Check actual subscription IDs on every result.
    private void choose(int id, Tonight rules, String want) {
        Map<String,String> why = new LinkedHashMap<>();
        Set<String> watch = new LinkedHashSet<>(), seen = new LinkedHashSet<>();
        List<JSONObject> good = new ArrayList<>();
        try {
            Map<String,JSONObject> mine = new LinkedHashMap<>();
            boolean partial = false;
            if (guest) {
                if (!owner.isEmpty()) {
                    GoogleShelf shelf = GoogleStore.IO.submit(() -> GoogleStore.load(this,owner).shelf).get();
                    partial = shelf.catalog(mine,seen);
                }
            } else for (JSONObject it : Store.list(this)) mine.put(Store.key(it), it);
            watch.addAll(mine.keySet());
            List<JSONObject> pool = new ArrayList<>();
            Taste taste = guest ? null : Taste.of(this);
            if (want.isEmpty()) {
                if (!rules.from.equals("new")) pool.addAll(mine.values());
                if (!rules.from.equals("mine")) {
                    List<JSONObject> more;
                    if (guest) {
                        try {
                            if (rules.platforms.isEmpty()) more = GuestCatalog.online(this,"");
                            else {
                                JSONObject body=GuestOffers.discoverBody(rules.country,rules.platforms,rules.max,1);
                                more=GuestCatalog.parse(GuestCatalog.request(body),"").items;
                            }
                        } catch (Exception offline) {
                            more=rules.platforms.isEmpty() ? GuestCatalog.local("") : Collections.emptyList();
                            partial=true;
                        }
                    } else {
                        pool.addAll(Smart.saved(Tmdb.recFile(this)));
                        more = Tmdb.section(this,"s"+Integer.toHexString("/trending/movie/week".hashCode()),"/trending/movie/week","movie");
                    }
                    partial |= more.isEmpty();
                    pool.addAll(more);
                }
            } else pool.addAll(ask(id,rules,want,mine,why));
            if (id != generation) return;
            Set<String> keys = new LinkedHashSet<>();
            String today = java.time.LocalDate.now().toString();
            for (java.util.Iterator<JSONObject> iter=pool.iterator(); iter.hasNext();) {
                JSONObject it = iter.next();
                String key = Store.key(it);
                if (!guest && Ui.pending(this,it)) watch.add(key);
                if (!rules.candidate(it,watch.contains(key),guest ? seen.contains(key) : Ui.seen(it))
                        || it.optString("date").compareTo(today)>0 || !keys.add(key)) iter.remove();
            }
            if (want.isEmpty()) {
                Collections.shuffle(pool);
                pool.sort((x,y) -> Double.compare(rank(y,taste),rank(x,taste)));
                pool = TonightDeck.mix(pool,new ArrayList<>(mine.values()),watch);
            }
            int remaining = guest ? 12 : 40;
            List<JSONObject> updated = new ArrayList<>();
            for (int start=0; start<pool.size() && good.size()<4; start+=4) {
                if (id != generation) return;
                if (guest && (remaining<=0 || GuestCatalog.limited() && !rules.platforms.isEmpty())) { partial=true; break; }
                List<JSONObject> batch = new ArrayList<>();
                List<java.util.concurrent.Future<?>> jobs = new ArrayList<>();
                for (int i=start; i<Math.min(start+4,pool.size()); i++) {
                    JSONObject it = new JSONObject(pool.get(i).toString());
                    if (guest) {
                        JSONObject known=verified.get(rules.country+Store.key(it));
                        if (known!=null && GuestOffers.current(known,rules.country)!=null) {
                            batch.add(known);
                            continue;
                        }
                    }
                    boolean fetch = guest || rules.needsVerification(it);
                    if (fetch) {
                        if (remaining-- <= 0) { partial = true; continue; }
                        jobs.add(work.submit(() -> {
                            if (id != generation) return;
                            try {
                                if (guest) GuestCatalog.enrich(this,it,rules.country);
                                else Tmdb.details(this,it);
                            } catch (Exception ignored) { }
                        }));
                        if (!guest) updated.add(it);
                    }
                    batch.add(it);
                }
                for (java.util.concurrent.Future<?> job : jobs) job.get();
                if (id != generation) return;
                for (JSONObject it : batch) {
                    if (guest && GuestOffers.current(it,rules.country)!=null) {
                        if (verified.size()>=36) verified.remove(verified.keySet().iterator().next());
                        verified.put(rules.country+Store.key(it),it);
                    }
                    if (rules.needsVerification(it)) {
                        partial = true;
                        continue;
                    }
                    if (!rules.fits(it) || it.optString("date").compareTo(today)>0 || !guest && Ui.seen(it)) continue;
                    String key = Store.key(it);
                    if (taste != null && why.getOrDefault(key,"").isEmpty()) why.put(key,taste.why(it));
                    good.add(it);
                }
            }
            if (id != generation) return;
            if (!guest && Profiles.current(this)) Store.mergeDetails(this, updated);
            String message = guest && GuestCatalog.limited() ? "El catálogo está ocupado. Espera un momento y vuelve a intentarlo."
                    : partial ? "No pude comprobar más títulos. Reintenta o ajusta los filtros."
                    : rules.from.equals("mine") && mine.isEmpty() ? "Tu Watchlist está vacía. Prueba con Descubrir."
                    : "No encontré más coincidencias. Prueba a cambiar los filtros.";
            show(id,good,why,watch,message);
        } catch (Exception e) {
            if (id == generation) show(id,Collections.emptyList(),why,watch,"No se pudo completar la búsqueda. Vuelve a intentarlo.");
        }
    }

    private double rank(JSONObject it, Taste taste) {
        return (taste == null ? 0 : taste.fit(it)*1.5) + it.optDouble("tmdbVote",0)/3;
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

    private void show(int id, List<JSONObject> good, Map<String,String> why, Set<String> watch, String message) {
        h.post(() -> {
            if (id != generation || !active()) return;
            if (guest) {
                for (JSONObject it:good) {
                    JSONObject offers=GuestOffers.current(it,region);
                    if (offers!=null) serviceNames.putAll(GuestOffers.providers(offers.optJSONArray("flatrate")));
                }
                labels();
            }
            deck.replace(good);
            saved.clear();
            saved.addAll(watch);
            reasons.putAll(why);
            empty = message;
            if (good.isEmpty()) deck.shown.clear();
            draw();
        });
    }

    private void draw() {
        if (!active()) return;
        revision++;
        out.removeAllViews();
        List<JSONObject> links = deck.visible();
        if (!guest) {
            refine.setVisibility(deck.chosen ? View.GONE : View.VISIBLE);
            extra.setVisibility(View.GONE);
            refine.setText("+  " + "Ánimo o petición especial · IA opcional");
        }
        String who = links.isEmpty() ? empty : deck.chosen ? "Para esta noche"
                : saved.contains(Store.key(links.get(0))) ? "De tu Watchlist" : "Para descubrir";
        if (links.isEmpty() && guest && !plat.isEmpty())
            out.addView(quiet("Quitar filtro de plataformas",this::clearServices));
        status.setText(who + (request.isEmpty() || links.isEmpty() ? "" : "  ·  IA"));
        status.setTextColor(links.isEmpty() ? Ui.SOFT : Ui.LIVE);
        if (!links.isEmpty()) {
            JSONObject it = links.get(0);
            out.addView(hero(it,links));
            if (deck.chosen) {
                if (guest) attribution();
                TextView story = Ui.text(this,it.optString("overview"),17,Ui.SOFT);
                story.setPadding(0,dp(16),0,dp(14));
                if (story.length()>0) out.addView(story);
                out.addView(button("Abrir ficha",true,() -> open(it,links,null)));
                out.addView(quiet("Volver a elegir", () -> { deck.chosen=false; draw(); }));
                return;
            }
            LinearLayout actions = new LinearLayout(this);
            actions.setPadding(0,dp(12),0,0);
            part(actions,2,"Me quedo con esta",true,() -> { deck.chosen=true; draw(); });
            part(actions,1,"Hoy no",false,() -> { deck.remove(true); draw(); });
            out.addView(actions);
        }
        if (!deck.chosen && deck.canUndo()) out.addView(quiet("Omitida por hoy  ·  Deshacer", () -> { deck.undo(); draw(); }));
        if (links.size() > 1) {
            out.addView(label(links.size()==2 ? "Otra opción" : "Dos alternativas"));
            for (int i=1; i<links.size(); i++) out.addView(alternative(links.get(i)));
        }
        if (guest && !links.isEmpty()) attribution();
        String next = !request.isEmpty() ? "Pedir otras a la IA" : links.isEmpty() ? "Reintentar" : "Dame otras";
        out.addView(quiet(next, () -> {
            if (links.isEmpty()) deck.shown.clear();
            go(request);
        }));
        if (!links.isEmpty()) {
            JSONObject it = links.get(0);
            TextView dismiss = quiet("No me interesa", () -> Ui.dialog(this, it.optString("title"))
                    .setMessage("Dejaré de recomendarla en este perfil. Tu Watchlist seguirá igual.")
                    .setPositiveButton("No me interesa", (d,w) -> {
                        if (!active()) return;
                        if (guest) {
                            Set<String> no = refused();
                            no.add(Store.key(it));
                            Store.put(this,pref("today_no"),String.join(",",no));
                        } else Taste.refuse(this,it);
                        deck.remove(false);
                        draw();
                    }).setNegativeButton("Cancelar",null).show());
            dismiss.setTextColor(Ui.DIM);
            out.addView(dismiss);
        }
        if (!refused().isEmpty()) out.addView(quiet("Restablecer descartes", () -> {
            Store.put(this,pref("today_no"),"");
            if (!guest) Store.put(this,"home_built","");
            refresh();
        }));
        if (!deck.skipped.isEmpty() && links.isEmpty()) out.addView(quiet("Recuperar las omitidas de hoy", () -> {
            deck.skipped.clear(); refresh();
        }));
        screen.scrollTo(0,0);
    }

    private void attribution() {
        TextView credit=Ui.text(this,"Datos de JustWatch vía TMDB"+" · "+region,14,Ui.DIM);
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(0,dp(10),0,dp(6));
        out.addView(credit);
    }

    private TextView quiet(String text, Runnable action) {
        TextView v = button(text,false,action);
        v.setBackground(null);
        v.setTextColor(Ui.LIVE);
        return v;
    }

    private void open(JSONObject it, List<JSONObject> links, ImageView from) {
        if (guest) {
            GuestDetails.show(this,it,requests,() -> opened=true,this::regionChanged);
        } else {
            opened = true;
            Ui.lastTap = from;
            Ui.ctx = links;
            Ui.open(this,it);
        }
    }

    private String meta(JSONObject it) {
        List<String> bits = new ArrayList<>();
        if (!it.optString("year").isEmpty()) bits.add(it.optString("year"));
        if (!length(it).isEmpty()) bits.add(length(it));
        if (guest) {
            bits.add(GuestOffers.summary(it,region,plat));
            return String.join("  ·  ",bits);
        }
        List<String> where = Plat.where(it,Store.country(this));
        if (!plat.isEmpty()) where.retainAll(plat);
        bits.add(where.isEmpty() ? "Suscripción sin confirmar" : where.get(0));
        return String.join("  ·  ",bits);
    }

    private String reason(JSONObject it, boolean compact) {
        String key = Store.key(it);
        String why = reasons.getOrDefault(key,"");
        List<String> facts = new ArrayList<>();
        if (!why.isEmpty()) facts.add(why);
        else if (saved.contains(key)) facts.add("Está en tu Watchlist");
        else if (!Pick.genres(it).isEmpty()) facts.add(Pick.genres(it).get(0));
        else if (it.optDouble("tmdbVote")>0) facts.add("TMDB " + Ui.num(it.optDouble("tmdbVote")) + "/10");
        if ((!compact || facts.isEmpty()) && MIN[time]>0 && Pick.runtime(it)>0) {
            int left = MIN[time]-Pick.runtime(it);
            facts.add(left == 0 ? "Encaja justo en tu tiempo" : left + " min libres");
        }
        return facts.isEmpty() ? "Una alternativa para descubrir" : String.join("  ·  ",facts);
    }

    private void art(ImageView view, JSONObject it, boolean wide) {
        String bd = it.optString("backdrop"), poster = it.optString("poster");
        String path = wide && !bd.isEmpty() || poster.isEmpty() ? bd : poster;
        if (path.isEmpty()) return;
        int current = revision;
        int width = wide ? Math.min(780,getResources().getDisplayMetrics().widthPixels) : dp(60);
        imgs.submit(() -> {
            if (current != revision) return;
            android.graphics.Bitmap bm = Img.get(this,path,wide ? "w780" : "w185",width);
            h.post(() -> { if (current==revision && active() && bm!=null) view.setImageBitmap(bm); });
        });
    }

    private View hero(JSONObject it, List<JSONObject> links) {
        android.widget.FrameLayout card = new android.widget.FrameLayout(this);
        card.setBackground(Ui.round(0xFF14231F,dp(22)));
        card.setClipToOutline(true);
        card.setMinimumHeight(dp(Math.min(300,Math.max(212,(getResources().getConfiguration().screenWidthDp-32)*2/3))));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(iv,-1,-1);
        art(iv,it,true);
        LinearLayout text = column();
        text.setGravity(Gravity.BOTTOM);
        text.setPadding(dp(17), dp(94), dp(17), dp(16));
        android.graphics.drawable.GradientDrawable shade = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00050808,0xA6050808,0xF2050808,0xFF080B0A});
        text.setBackground(shade);
        TextView title = Ui.bold(this,it.optString("title"),29);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        text.addView(title);
        TextView m = Ui.text(this,meta(it),16,0xFFE1E4E5);
        m.setPadding(0,dp(3),0,dp(8));
        text.addView(m);
        TextView why = Ui.text(this,reason(it,false),16,0xFFA0EBC0);
        text.addView(why);
        card.addView(text,new android.widget.FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        card.setOnClickListener(v -> open(it,links,iv));
        card.setFocusable(true);
        card.setContentDescription("Abrir ficha" + " · " + title.getText() + " · " + m.getText() + " · " + why.getText());
        return card;
    }

    private View alternative(JSONObject it) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(9),dp(9),dp(11),dp(9));
        row.setBackground(Ui.round(Ui.CARD,dp(17)));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.PANEL,dp(10)));
        iv.setClipToOutline(true);
        row.addView(iv,dp(54),dp(76));
        art(iv,it,false);
        LinearLayout col = column();
        col.setPadding(dp(12),0,0,0);
        TextView title = Ui.bold(this,it.optString("title"),19);
        col.addView(title);
        TextView m = Ui.text(this,meta(it),15,Ui.SOFT);
        m.setPadding(0,dp(3),0,dp(3));
        col.addView(m);
        TextView why = Ui.text(this,reason(it,true),15,Ui.LIVE);
        why.setMaxLines(2);
        why.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(why);
        row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(Ui.text(this,"  ›",24,Ui.DIM));
        row.setFocusable(true);
        row.setContentDescription("Elegir" + " · " + title.getText() + " · " + m.getText() + " · " + why.getText());
        row.setOnClickListener(v -> { deck.promote(it); draw(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin = dp(9);
        row.setLayoutParams(lp);
        return row;
    }
}
