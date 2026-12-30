package com.lumacontrol.cine;

import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Diario (what you saw, by month) and Estadísticas (your year: count, hours, genres, directors, moods) with a shareable summary. */
public class DiaryActivity extends Base {
    static final String[] MONTHS = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};
    final ExecutorService imgs = Ui.pool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    LinearLayout body, seg;
    boolean stats, total;
    /** Every score of yours in TMDB, with its date when it's known. */
    List<JSONObject> rated = new ArrayList<>();
    int year = LocalDate.now().getYear();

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
        stats = getIntent().getBooleanExtra("stats", false);
        box.addView(Ui.backBar(this, "Tu cine"));
        seg = new LinearLayout(this);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = Ui.dp(this, 14);
        box.addView(seg, sl);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        box.addView(body);
        draw();
        new Thread(() -> {
            loadRated(Smart.saved(Tmdb.ratedFile(this)), false);
            loadRated(Tmdb.rated(this), true);
        }).start();
    }

    void loadRated(List<JSONObject> l, boolean ask) {
        List<JSONObject> out = dated(this, l, ask);
        h.post(() -> { if (isDestroyed()) return; rated = out; if (stats) draw(); });
    }

    /** Your scores with the day you gave them, when it's known. */
    static List<JSONObject> dated(android.content.Context c, List<JSONObject> l, boolean ask) {
        JSONObject at;
        try { at = ask ? V4.ratedDates(c) : new JSONObject(Store.read(new java.io.File(Profiles.files(c), "rated_at.json"))); } catch (Exception e) { at = new JSONObject(); }
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject x : l) try { out.add(new JSONObject(x.toString()).put("key", Store.key(x)).put("score", x.optDouble("mine", 0)).put("date", at.optString(Store.key(x)))); } catch (Exception ignored) { }
        return out;
    }

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    void draw() {
        seg.removeAllViews();
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.setBackground(Ui.outline(this, 24));
        segItem("Diario", !stats, () -> { stats = false; draw(); });
        segItem("Por año", stats && !total, () -> { stats = true; total = false; draw(); });
        segItem("Todo", stats && total, () -> { stats = true; total = true; draw(); });
        body.removeAllViews();
        if (stats) drawStats(); else drawDiary();
    }

    void segItem(String label, boolean on, Runnable go) {
        TextView t = Ui.text(this, label, 14, on ? 0xFFFFFFFF : Ui.SOFT);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
        if (on) t.setBackground(Ui.round(Ui.PICKED, Ui.dp(this, 20)));
        t.setOnClickListener(v -> go.run());
        seg.addView(t);
    }

    List<JSONObject> entries() { return entries(Store.diary(this)); }

    static List<JSONObject> entries(JSONArray a) {
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(a.optJSONObject(i));
        l.sort((x, y) -> y.optString("date").compareTo(x.optString("date")));
        return l;
    }

    void drawDiary() {
        List<JSONObject> l = entries();
        if (l.isEmpty()) { empty("Aún no hay nada. Cada vez que marques «Ya la vi» queda aquí con la fecha, tu nota y tu emoji."); return; }
        String month = "";
        for (JSONObject e : l) {
            LocalDate d = LocalDate.parse(e.optString("date"));
            String m = MONTHS[d.getMonthValue() - 1] + " " + d.getYear();
            if (!m.equals(month)) {
                month = m;
                TextView mh = Ui.mono(this, m);
                mh.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 8));
                body.addView(mh);
            }
            body.addView(row(e, d));
        }
    }

    View row(JSONObject e, LocalDate d) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        TextView day = Ui.bold(this, String.valueOf(d.getDayOfMonth()), 20);
        day.setGravity(Gravity.CENTER);
        r.addView(day, new LinearLayout.LayoutParams(Ui.dp(this, 40), -2));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 6)));
        iv.setClipToOutline(true);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 69)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 12), 0, 0, 0);
        col.addView(Ui.bold(this, e.optString("title"), 15));
        String meta = e.optString("year") + (e.optDouble("score") > 0 ? "   ★ " + Ui.num(e.optDouble("score")) : "");
        col.addView(Ui.text(this, meta, 12, Ui.DIM));
        String seen = LibraryActivity.dayLabel(e.optString("date"));
        boolean near = seen.equals("Hoy");
        col.addView(Ui.text(this, "Vista " + (near ? "hoy" : "el " + (L.en ? seen : seen.substring(0, 1).toLowerCase() + seen.substring(1))), 12, Ui.SOFT));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mood = Ui.text(this, e.optString("mood").split(" ")[0], 22, Ui.FG);
        r.addView(mood);
        r.setOnClickListener(v -> { Ui.lastTap = iv; Ui.go(this, e); });
        android.animation.ObjectAnimator an = Ui.pulse(iv);
        imgs.submit(() -> { Bitmap b = Img.get(this, e.optString("poster"), "w185", Ui.dp(this, 46)); h.post(() -> Ui.loaded(iv, an, b)); });
        return r;
    }

    void empty(String t) {
        TextView v = Ui.text(this, t, 14, Ui.SOFT);
        v.setPadding(0, Ui.dp(this, 24), 0, 0);
        body.addView(v);
    }

    static class Stats {
        int movies, series, minutes; double scoreSum; int scored;
        final int[] months = new int[12], scores = new int[10], week = new int[7];
        final TreeMap<Integer, Integer> decades = new TreeMap<>();
        int timed, all;
        Map<String, Integer> genres = new HashMap<>(), directors = new HashMap<>(), moods = new HashMap<>();
        List<JSONObject> best = new ArrayList<>();
    }

    Stats compute() { return compute(entries(), rated, year, total); }

    /** The diary knows more (length, director, mood); your TMDB scores complete it. */
    static Stats compute(List<JSONObject> l, List<JSONObject> rated, int year, boolean total) {
        Stats s = new Stats();
        Set<String> have = new HashSet<>();
        for (Iterator<JSONObject> i = l.iterator(); i.hasNext(); ) { JSONObject e = i.next(); if (!have.add(e.optString("key")) && total) i.remove(); }
        for (JSONObject x : rated) if (have.add(x.optString("key"))) l.add(x);
        for (JSONObject e : l) {
            if (!total && !e.optString("date").startsWith(String.valueOf(year))) continue;
            s.all++;
            if (e.optInt("runtime") > 0) s.timed++;
            try { s.decades.merge(Integer.parseInt(e.optString("year")) / 10 * 10, 1, Integer::sum); } catch (NumberFormatException ignored) { }
            if ("tv".equals(e.optString("type"))) s.series++; else s.movies++;
            s.minutes += e.optInt("runtime");
            if (!e.optString("date").isEmpty()) {
                LocalDate day = LocalDate.parse(e.optString("date"));
                s.months[day.getMonthValue() - 1]++;
                s.week[day.getDayOfWeek().getValue() - 1]++;
            }
            if (e.optDouble("score") > 0) s.scores[(int) Math.max(1, Math.min(10, Math.round(e.optDouble("score")))) - 1]++;
            if (e.optDouble("score") > 0) { s.scoreSum += e.optDouble("score"); s.scored++; }
            JSONArray g = e.optJSONArray("genres");
            for (int i = 0; g != null && i < g.length(); i++) {
                int idx = -1;
                for (int k = 0; k < ListActivity.GID.length; k++) if (ListActivity.GID[k] == g.optInt(i)) idx = k;
                if (idx >= 0) s.genres.merge(ListActivity.GNAME[idx], 1, Integer::sum);
            }
            for (String dir : e.optString("director").split(",\\s*")) if (!dir.isEmpty()) s.directors.merge(dir, 1, Integer::sum);
            if (!e.optString("mood").isEmpty()) s.moods.merge(e.optString("mood"), 1, Integer::sum);
            s.best.add(e);
        }
        s.best.sort((x, y) -> Double.compare(y.optDouble("score"), x.optDouble("score")));
        return s;
    }

    static List<Map.Entry<String, Integer>> top(Map<String, Integer> m, int n) {
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> b.getValue() - a.getValue());
        return l.subList(0, Math.min(n, l.size()));
    }

    void drawStats() {
        LinearLayout yr = new LinearLayout(this);
        yr.setGravity(Gravity.CENTER);
        yr.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 4));
        boolean last = year >= LocalDate.now().getYear();
        ImageView prev = Ui.glassBtn(this, R.drawable.ic_back, "Año anterior", v -> { year--; draw(); }), next = Ui.glassBtn(this, R.drawable.ic_back, "Año siguiente", v -> { if (!last) { year++; draw(); } });
        next.setRotation(180);
        next.setAlpha(last ? 0.25f : 1f);
        TextView y = Ui.bold(this, String.valueOf(year), 24);
        y.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 14), 0);
        yr.addView(prev);
        yr.addView(y);
        yr.addView(next);
        if (!total) body.addView(yr);
        if (!total && !V4.on(this)) {
            TextView tip = Ui.text(this, "Para ver también tus años anteriores, conecta «Series en tus listas» ›", 12, Ui.LIVE);
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(0, Ui.dp(this, 10), 0, 0);
            tip.setOnClickListener(v -> startActivity(new android.content.Intent(this, SettingsActivity.class).putExtra("at", "Series en tus listas")));
            body.addView(tip);
        }
        Stats s = compute();
        int movies = s.movies, series = s.series;
        if (total) {
            // everything marked as seen, scored or not
            Set<String> seen = new HashSet<>(Ui.SEEN);
            seen.addAll(Ui.MINE.keySet());
            int tv = 0;
            for (String k : seen) if (k.startsWith("tv:")) tv++;
            series = Math.max(series, tv);
            movies = Math.max(movies, seen.size() - tv);
        }
        int all = movies + series;
        if (all == 0) { empty(total ? "Aún no hay nada visto ni calificado." : "Nada marcado como visto en " + year + "."); return; }

        if (!total) {
            LinearLayout w = new LinearLayout(this);
            w.setGravity(Gravity.CENTER_VERTICAL);
            android.graphics.drawable.GradientDrawable wg = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFFCA8A04, 0xFF15803D, 0xFF0F766E});
            wg.setCornerRadius(Ui.dp(this, 22));
            w.setBackground(wg);
            int q = Ui.dp(this, 18);
            w.setPadding(q, q, q, q);
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.addView(Ui.over(Ui.bold(this, "Tu " + year + " en cine", 21)));
            t.addView(Ui.text(this, "Míralo y compártelo", 14, 0xE6FFFFFF));
            w.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            ImageView pl = new ImageView(this);
            pl.setImageResource(R.drawable.ic_play);
            pl.setColorFilter(0xFFFFFFFF);
            w.addView(pl, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
            w.setOnClickListener(v -> startActivity(new android.content.Intent(this, YearActivity.class).putExtra("year", year)));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
            wl.topMargin = Ui.dp(this, 14);
            body.addView(w, wl);
        }

        // the headline
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFF14532D, 0xFF0A1F12});
        g.setCornerRadius(Ui.dp(this, 22));
        hero.setBackground(g);
        hero.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18));
        TextView n = Ui.over(Ui.bold(this, String.valueOf(all), 60));
        n.setIncludeFontPadding(false);
        hero.addView(n);
        hero.addView(Ui.text(this, (all == 1 ? "título visto" : "títulos vistos") + " · " + movies + (movies == 1 ? " película" : " películas") + " y " + series + (series == 1 ? " serie" : " series"), 14, 0xFFBBF7D0));
        LinearLayout facts = new LinearLayout(this);
        facts.setPadding(0, Ui.dp(this, 18), 0, 0);
        List<Map.Entry<String, Integer>> tops = top(s.genres, 1);
        // hours only when every title's length is known
        if (s.timed < s.all * 0.9) fact(facts, tops.isEmpty() ? "–" : tops.get(0).getKey(), "tu género");
        else fact(facts, s.minutes / 60 + " h", s.minutes >= 1440 ? "unos " + Math.round(s.minutes / 1440f) + " días de cine" : "frente a la pantalla");
        fact(facts, s.scored == 0 ? "–" : "★ " + Ui.num(s.scoreSum / s.scored), "tu nota promedio");
        int wd = 0;
        for (int i = 1; i < 7; i++) if (s.week[i] > s.week[wd]) wd = i;
        Map.Entry<Integer, Integer> dec = null;
        for (Map.Entry<Integer, Integer> e : s.decades.entrySet()) if (dec == null || e.getValue() > dec.getValue()) dec = e;
        if (total) fact(facts, dec == null ? "–" : "Años " + (dec.getKey() < 2000 ? String.valueOf(dec.getKey() % 100) : String.valueOf(dec.getKey())), "tu década");
        else fact(facts, new String[]{"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"}[wd], "tu día de cine");
        hero.addView(facts);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Ui.dp(this, 14);
        body.addView(hero, hl);

        if (total) {
            int[] dv = new int[s.decades.size()];
            String[] dl = new String[dv.length];
            int di = 0;
            for (Map.Entry<Integer, Integer> e : s.decades.entrySet()) { dv[di] = e.getValue(); dl[di++] = e.getKey() < 2000 ? "’" + String.format(Locale.ROOT, "%02d", e.getKey() % 100) : String.valueOf(e.getKey()); }
            if (dv.length > 0) panel("De qué década son").addView(new Columns(this, dv, dl, Ui.LIVE), new LinearLayout.LayoutParams(-1, Ui.dp(this, 130)));
        } else panel("Mes a mes").addView(new Columns(this, s.months, L.en ? new String[]{"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"} : new String[]{"E", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"}, Ui.LIVE), new LinearLayout.LayoutParams(-1, Ui.dp(this, 130)));
        best(s);
        bars("Tus géneros", top(s.genres, 6), s.all);
        if (s.scored > 0) panel("Cómo calificas").addView(new Columns(this, s.scores, new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "10"}, RateSheet.star()), new LinearLayout.LayoutParams(-1, Ui.dp(this, 130)));
        moods(top(s.moods, 4));
        bars("Tus directores", top(s.directors, 5), 0);
    }

    void fact(LinearLayout r, String n, String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.over(Ui.bold(this, n, 18));
        t.setMaxLines(1);
        c.addView(t);
        c.addView(Ui.text(this, label, 11, 0xFFBBF7D0));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
    }

    LinearLayout panel(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 18)));
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 16));
        TextView t = Ui.bold(this, title, 16);
        t.setPadding(0, 0, 0, Ui.dp(this, 12));
        c.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 12);
        body.addView(c, lp);
        return c;
    }

    /** Your best of the year, as posters. */
    void best(Stats s) {
        List<JSONObject> l = new ArrayList<>();
        for (JSONObject e : s.best) if (e.optDouble("score") > 0 && l.size() < 10) l.add(e);
        if (l.isEmpty()) return;
        LinearLayout p = panel(total ? "Tus favoritas de siempre" : "Lo mejor del año");
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        hs.addView(r);
        p.addView(hs);
        for (JSONObject e : l) {
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(Ui.PANEL, Ui.dp(this, 8)));
            iv.setClipToOutline(true);
            iv.setContentDescription(e.optString("title"));
            c.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 126)));
            TextView t = Ui.bold(this, "★ " + RateSheet.num(e.optDouble("score")), 13);
            t.setTextColor(Ui.LIVE);
            t.setPadding(0, Ui.dp(this, 6), 0, 0);
            c.addView(t);
            c.setOnClickListener(v -> { Ui.lastTap = iv; Ui.ctx = l; Ui.go(this, e); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.dp(this, 10);
            r.addView(c, lp);
            imgs.submit(() -> { Bitmap b = Img.get(this, e.optString("poster"), "w342", Ui.dp(this, 84)); h.post(() -> { if (b != null) iv.setImageBitmap(b); }); });
        }
    }

    void moods(List<Map.Entry<String, Integer>> l) {
        if (l.isEmpty()) return;
        LinearLayout r = new LinearLayout(this);
        for (Map.Entry<String, Integer> e : l) {
            String[] p = e.getKey().split(" ", 2);
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            for (TextView x : new TextView[]{Ui.text(this, p[0], 30, Ui.FG), Ui.bold(this, String.valueOf(e.getValue()), 16)}) { x.setGravity(Gravity.CENTER); c.addView(x); }
            TextView t = Ui.text(this, p.length > 1 ? p[1] : "", 11, Ui.DIM);
            t.setGravity(Gravity.CENTER);
            c.addView(t);
            r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        }
        panel("Cómo te dejaron").addView(r);
    }

    /** Name, count and a bar on a track; of = what the whole track means (0: the biggest one). */
    void bars(String title, List<Map.Entry<String, Integer>> l, int of) {
        if (l.isEmpty()) return;
        LinearLayout p = panel(title);
        int max = of > 0 ? of : l.get(0).getValue();
        for (Map.Entry<String, Integer> e : l) {
            LinearLayout r = new LinearLayout(this);
            r.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            TextView n = Ui.text(this, e.getKey(), 14, Ui.FG);
            n.setMaxLines(1);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, of > 0 ? e.getValue() + " · " + Math.round(100f * e.getValue() / of) + " %" : String.valueOf(e.getValue()), 13, Ui.SOFT));
            p.addView(r);
            LinearLayout track = new LinearLayout(this);
            track.setBackground(Ui.round(Ui.PANEL, Ui.dp(this, 3)));
            View bar = new View(this);
            bar.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 3)));
            track.addView(bar, new LinearLayout.LayoutParams(0, -1, e.getValue()));
            track.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(0, max - e.getValue())));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 6));
            lp.bottomMargin = Ui.dp(this, 6);
            p.addView(track, lp);
        }
    }

    /** Small column chart: a number on each column and its label below; empty ones are just a dot of track. */
    static final class Columns extends View {
        final int[] v;
        final String[] labels;
        final int color;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Columns(android.content.Context c, int[] v, String[] labels, int color) {
            super(c);
            this.v = v;
            this.labels = labels;
            this.color = color;
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < v.length; i++) if (v[i] > 0) b.append(labels[i]).append(": ").append(v[i]).append(". ");
            setContentDescription(b);
        }

        @Override protected void onDraw(Canvas c) {
            int max = 1;
            for (int x : v) max = Math.max(max, x);
            float cell = getWidth() / (float) v.length, w = Math.min(cell * 0.58f, Ui.dp(getContext(), 22)), text = Ui.dp(getContext(), 11), base = getHeight() - text * 1.9f, room = base - text * 1.7f, r = Ui.dp(getContext(), 4);
            p.setTextSize(text);
            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < v.length; i++) {
                float x = cell * (i + 0.5f), hh = v[i] == 0 ? Ui.dp(getContext(), 3) : Math.max(r * 2, room * v[i] / max);
                p.setColor(v[i] == 0 ? Ui.BOX : color);
                c.drawRoundRect(x - w / 2, base - hh, x + w / 2, base, v[i] == 0 ? hh / 2 : r, v[i] == 0 ? hh / 2 : r, p);
                if (v[i] > 0) { p.setColor(Ui.FG); c.drawText(String.valueOf(v[i]), x, base - hh - text * 0.5f, p); }
                p.setColor(Ui.DIM);
                c.drawText(labels[i], x, getHeight() - text * 0.3f, p);
            }
        }
    }
}
