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
import java.util.concurrent.Executors;

/** «¿Qué veo hoy?»: your time, a genre and your platforms → three of your pending titles, with why. */
public class TodayActivity extends Activity {
    static final int[] MIN = {0, 60, 90, 120, 150};
    static final String[] TIME = {"Sin límite", "1 h", "1 h 30", "2 h", "2 h 30"};
    final ExecutorService work = Executors.newFixedThreadPool(6), imgs = Executors.newFixedThreadPool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    final Set<String> gen = new LinkedHashSet<>(), plat = new LinkedHashSet<>(), told = new LinkedHashSet<>();
    int time = 3;
    LinearLayout out, platBox;
    TextView status, go;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
        box.addView(Ui.backBar(this, "¿Qué veo hoy?"));
        try { time = Integer.parseInt(Store.s(this, "today_time", "3")); } catch (Exception ignored) { }
        plat.addAll(Plat.mine(this));
        if (plat.isEmpty()) for (String x : Store.s(this, "today_plat").split("\\|")) if (!x.isEmpty()) plat.add(x);
        box.addView(label("Tengo"));
        LinearLayout times = chips(box);
        Runnable[] draw = {null};
        draw[0] = () -> { times.removeAllViews(); for (int i = 0; i < TIME.length; i++) { int k = i; chip(times, TIME[i], time == i, v -> { time = k; Store.put(this, "today_time", String.valueOf(k)); draw[0].run(); }); } };
        draw[0].run();
        box.addView(label("Género"));
        LinearLayout gs = chips(box);
        toggles(gs, java.util.Arrays.asList(ListActivity.GNAME), gen, () -> { });
        platBox = new LinearLayout(this);
        platBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(platBox);
        // only platforms where something of yours really is, the fullest first
        Map<String, Integer> n = new LinkedHashMap<>();
        for (JSONObject it : Store.list(this)) for (String x : Plat.where(it)) n.merge(x, 1, Integer::sum);
        List<String> names = new ArrayList<>(n.keySet());
        names.sort((x, y) -> n.get(y) - n.get(x));
        plat.retainAll(names);
        if (!names.isEmpty()) {
            platBox.addView(label("Plataformas"));
            toggles(chips(platBox), names.subList(0, Math.min(10, names.size())), plat, () -> { if (Plat.mine(this).isEmpty()) Store.put(this, "today_plat", String.join("|", plat)); });
        }
        go = Ui.bold(this, "Dame tres opciones", 15);
        go.setTextColor(Ui.BG);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 24)));
        go.setOnClickListener(v -> pick());
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        gl.topMargin = Ui.dp(this, 24);
        box.addView(go, gl);
        status = Ui.text(this, "", 13, Ui.SOFT);
        status.setPadding(0, Ui.dp(this, 14), 0, 0);
        box.addView(status);
        out = new LinearLayout(this);
        out.setOrientation(LinearLayout.VERTICAL);
        box.addView(out);
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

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
        c.setBackground(Ui.round(on ? 0xFF166534 : Ui.CARD, Ui.dp(this, 20)));
        c.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        r.addView(c, lp);
    }

    void toggles(LinearLayout r, List<String> names, Set<String> on, Runnable changed) {
        r.removeAllViews();
        for (String n : names) chip(r, n, on.contains(n), v -> { if (!on.remove(n)) on.add(n); changed.run(); toggles(r, names, on, changed); });
    }

    /** Fits the time you have; a series counts one episode, and an unknown length only fits without a limit. */
    static boolean fits(int runtime, int max) { return max == 0 || runtime > 0 && runtime <= max + 5; }

    boolean genre(JSONObject it) {
        if (gen.isEmpty()) return true;
        for (int i = 0; i < ListActivity.GID.length; i++) if (gen.contains(ListActivity.GNAME[i]) && Pick.has(it, ListActivity.GID[i])) return true;
        // series have their own joint genres on TMDB
        return Pick.tv(it) && (gen.contains("Ciencia ficción") || gen.contains("Fantasía")) && Pick.has(it, 10765)
                || Pick.tv(it) && (gen.contains("Acción") || gen.contains("Aventura")) && Pick.has(it, 10759)
                || Pick.tv(it) && gen.contains("Bélica") && Pick.has(it, 10768);
    }

    static String length(JSONObject it) {
        int m = Pick.runtime(it);
        String t = m <= 0 ? "" : m < 60 ? m + " min" : m / 60 + " h" + (m % 60 > 0 ? " " + m % 60 + " min" : "");
        return Pick.tv(it) ? t.isEmpty() ? Pick.length(it) : t + " por capítulo" : t;
    }

    void pick() {
        out.removeAllViews();
        go.setEnabled(false);
        go.setAlpha(0.5f);
        reserve.clear();
        status.setText("Mirando tus pendientes…");
        Set<String> gSnap = new LinkedHashSet<>(gen), pSnap = new LinkedHashSet<>(plat);
        new Thread(() -> {
            List<JSONObject> l = new ArrayList<>();
            Set<String> no = Taste.no(this);
            Taste taste = Taste.of(this);
            for (JSONObject it : Store.list(this)) if (!Ui.seen(it) && !no.contains(Store.key(it)) && genre(it)) l.add(it);
            Collections.shuffle(l);
            // what looks like what you score high goes first, with some chance left in
            java.util.Map<String, Double> pts = new java.util.HashMap<>();
            for (JSONObject it : l) pts.put(Store.key(it), taste.fit(it) * 1.5 + it.optDouble("tmdbVote", 0) / 3 + Math.random());
            l.sort((x, y) -> Double.compare(pts.get(Store.key(y)), pts.get(Store.key(x))));
            // length and platforms come with the details: ask TMDB only for some of those that don't have them yet
            List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
            for (JSONObject it : l) if (it.optJSONObject("details") == null && fs.size() < 40) try { fs.add(work.submit(() -> { try { Tmdb.details(this, it); Store.saveItem(this, it); } catch (Exception ignored) { } })); } catch (Exception e) { return; }
            for (java.util.concurrent.Future<?> f : fs) try { f.get(); } catch (Exception ignored) { }
            List<JSONObject> ok = new ArrayList<>(), other = new ArrayList<>();
            for (JSONObject it : l) {
                if (!fits(Pick.runtime(it), MIN[time])) continue;
                if (!pSnap.isEmpty() && Collections.disjoint(Plat.where(it), pSnap)) { other.add(it); continue; }
                ok.add(it);
            }
            // too few on your platforms: complete with others, saying so
            int here = ok.size();
            if (here < 3) ok.addAll(other.subList(0, Math.min(3 - here, other.size())));
            // not the same three every time
            List<JSONObject> fresh = new ArrayList<>(ok);
            fresh.removeIf(x -> told.contains(Store.key(x)));
            if (fresh.size() < 3) { told.clear(); fresh = new ArrayList<>(ok); }
            List<JSONObject> cand = new ArrayList<>(fresh.subList(0, Math.min(30, fresh.size())));
            if (cand.isEmpty()) {
                done(new ArrayList<>(), new JSONObject(), l.isEmpty() && !gSnap.isEmpty() ? "No tienes pendientes de ese género." : "Nada de tus pendientes cumple todo eso. Prueba con más tiempo u otra plataforma.");
                return;
            }
            List<JSONObject> three = new ArrayList<>();
            JSONObject why = new JSONObject();
            if (!Store.s(this, "openai").isEmpty()) try {
                h.post(() -> status.setText("Escogiendo las tres mejores…"));
                StringBuilder b = new StringBuilder();
                for (JSONObject it : cand) b.append(Store.key(it)).append(" | ").append(it.optString("title")).append(" (").append(it.optString("year")).append(") | ").append(length(it)).append(" | ")
                        .append(String.join(", ", Pick.genres(it))).append(" | nota ").append(Ui.num(it.optDouble("tmdbVote", 0))).append('\n');
                JSONArray a = new JSONObject(Narrator.chat(this, "De esta lista de pendientes escoge 3 para ver hoy: buenas y distintas entre sí. Para cada una da una razón corta (máximo 18 palabras), concreta, en español latino neutro y sin spoilers. "
                        + "Ten en cuenta sus gustos. " + taste.summary() + " "
                        + "Responde solo JSON {\"items\":[{\"id\":\"tipo:número tal como aparece\",\"why\":\"...\"}]}", b.toString(), true)).optJSONArray("items");
                for (int i = 0; a != null && i < a.length() && three.size() < 3; i++) for (JSONObject it : cand)
                    if (Store.key(it).equals(a.getJSONObject(i).optString("id")) && !three.contains(it)) { three.add(it); why.put(Store.key(it), a.getJSONObject(i).optString("why")); }
            } catch (Exception ignored) { }
            for (JSONObject it : cand) if (three.size() < 3 && !three.contains(it)) three.add(it);
            for (JSONObject it : three) told.add(Store.key(it));
            for (JSONObject it : cand) if (!three.contains(it)) reserve.add(it);
            done(three, why, here < 3 && ok.size() > here ? (here == 0 ? "Nada que cumpla" : here == 1 ? "Solo una" : "Solo dos") + " en tus plataformas; completé con otras" : ok.size() > 3 ? "De " + ok.size() + " que cumplen" : "");
        }).start();
    }

    void done(List<JSONObject> l, JSONObject why, String msg) {
        h.post(() -> {
            if (isDestroyed()) return;
            go.setEnabled(true);
            go.setAlpha(1f);
            go.setText(l.isEmpty() ? "Dame tres opciones" : "Otras tres");
            status.setText(msg);
            for (JSONObject it : l) out.addView(card(it, why.optString(Store.key(it)), l));
            again();
        });
    }

    /** Next ones in line, for when you say «esta no». */
    final List<JSONObject> reserve = Collections.synchronizedList(new ArrayList<>());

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
        t.setOnClickListener(v -> { Store.put(this, "today_no", ""); again(); Remind.toast(this, "Listo, pueden volver a salir"); });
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
        col.addView(t);
        List<String> w = Plat.where(it), m = new ArrayList<>();
        for (String x : new String[]{it.optString("year"), length(it)}) if (!x.isEmpty()) m.add(x);
        col.addView(Ui.text(this, String.join(" · ", m), 13, Ui.SOFT));
        // the ones you asked for go first
        w.sort((x, y) -> (plat.contains(x) ? 0 : 1) - (plat.contains(y) ? 0 : 1));
        col.addView(Ui.text(this, w.isEmpty() ? "No está incluida en plataformas" : "En " + String.join(", ", w.subList(0, Math.min(2, w.size()))), 13, w.isEmpty() ? Ui.DIM : Ui.LIVE));
        List<String> g = Pick.genres(it);
        String local = why.isEmpty() ? Taste.of(this).why(it) : why;
        TextView y = Ui.text(this, local.isEmpty() ? (g.isEmpty() ? "" : String.join(", ", g.subList(0, Math.min(2, g.size()))) + " · ") + "nota " + Ui.num(it.optDouble("tmdbVote", 0)) + " en TMDB" : local, 14, Ui.FG);
        y.setPadding(0, Ui.dp(this, 8), 0, 0);
        col.addView(y);
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        r.setOnClickListener(v -> { Ui.lastTap = iv; Ui.ctx = all; Ui.open(this, it); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 12);
        r.setLayoutParams(lp);
        TextView no = Ui.bold(this, "Esta no", 13);
        no.setTextColor(Ui.DIM);
        no.setPadding(0, Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 4));
        no.setContentDescription("Esta no: " + it.optString("title"));
        no.setOnClickListener(v -> {
            Taste.refuse(this, it);
            int at = out.indexOfChild(r);
            out.removeView(r);
            if (!reserve.isEmpty()) { JSONObject n = reserve.remove(0); told.add(Store.key(n)); out.addView(card(n, "", all), at); }
            again();
        });
        col.addView(no);
        imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, it.optString("poster"), "w342", Ui.dp(this, 84)); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        return r;
    }
}
