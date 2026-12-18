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
public class DiaryActivity extends Activity {
    static final String[] MONTHS = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};
    final ExecutorService imgs = Executors.newFixedThreadPool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    LinearLayout body, seg;
    boolean stats;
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
    }

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    void draw() {
        seg.removeAllViews();
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.setBackground(Ui.outline(this, 24));
        segItem("Diario", !stats, () -> { stats = false; draw(); });
        segItem("Estadísticas " + year, stats, () -> { stats = true; draw(); });
        body.removeAllViews();
        if (stats) drawStats(); else drawDiary();
    }

    void segItem(String label, boolean on, Runnable go) {
        TextView t = Ui.text(this, label, 14, on ? 0xFFFFFFFF : Ui.SOFT);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
        if (on) t.setBackground(Ui.round(0xFF166534, Ui.dp(this, 20)));
        t.setOnClickListener(v -> go.run());
        seg.addView(t);
    }

    List<JSONObject> entries() {
        List<JSONObject> l = new ArrayList<>();
        JSONArray a = Store.diary(this);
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
        String meta = e.optString("year") + (e.optDouble("score") > 0 ? "   ★ " + String.valueOf(e.optDouble("score")).replace(".0", "") : "");
        col.addView(Ui.text(this, meta, 12, Ui.DIM));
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
        Map<String, Integer> genres = new HashMap<>(), directors = new HashMap<>(), moods = new HashMap<>();
        List<JSONObject> best = new ArrayList<>();
    }

    Stats compute() {
        Stats s = new Stats();
        for (JSONObject e : entries()) {
            if (!e.optString("date").startsWith(String.valueOf(year))) continue;
            if ("tv".equals(e.optString("type"))) s.series++; else s.movies++;
            s.minutes += e.optInt("runtime");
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
        yr.setGravity(Gravity.CENTER_VERTICAL);
        yr.setPadding(0, Ui.dp(this, 16), 0, 0);
        TextView prev = Ui.text(this, "‹ " + (year - 1), 14, Ui.LIVE), next = Ui.text(this, (year + 1) + " ›", 14, Ui.LIVE);
        prev.setOnClickListener(v -> { year--; draw(); });
        next.setOnClickListener(v -> { year++; draw(); });
        yr.addView(prev);
        yr.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (year < LocalDate.now().getYear()) yr.addView(next);
        body.addView(yr);
        Stats s = compute();
        if (s.movies + s.series == 0) { empty("Nada marcado como visto en " + year + "."); return; }
        LinearLayout big = new LinearLayout(this);
        big.setPadding(0, Ui.dp(this, 12), 0, 0);
        big.addView(card(String.valueOf(s.movies), "películas"), new LinearLayout.LayoutParams(0, -2, 1));
        big.addView(card(String.valueOf(s.series), "series"), new LinearLayout.LayoutParams(0, -2, 1));
        big.addView(card(String.valueOf(s.minutes / 60), "horas"), new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(big);
        if (s.scored > 0) body.addView(Ui.text(this, "Tu nota promedio: ★ " + String.format(Locale.US, "%.1f", s.scoreSum / s.scored), 14, Ui.SOFT));
        bars("Tus géneros", top(s.genres, 6));
        bars("Tus directores", top(s.directors, 5));
        bars("Cómo te dejaron", top(s.moods, 5));
        TextView share = Ui.text(this, "Compartir mi resumen " + year, 15, Ui.BG);
        share.setGravity(Gravity.CENTER);
        share.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 22)));
        share.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        share.setOnClickListener(v -> shareYear(s));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 24);
        body.addView(share, lp);
    }

    View card(String n, String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackground(Ui.outline(this, 16));
        c.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        TextView t = Ui.bold(this, n, 28);
        t.setTextColor(Ui.LIVE);
        c.addView(t);
        c.addView(Ui.text(this, label, 12, Ui.SOFT));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), Ui.dp(this, 12));
        wrap.addView(c, new LinearLayout.LayoutParams(-1, -2));
        return wrap;
    }

    void bars(String title, List<Map.Entry<String, Integer>> l) {
        if (l.isEmpty()) return;
        TextView t = Ui.mono(this, title);
        t.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
        body.addView(t);
        int max = l.get(0).getValue();
        for (Map.Entry<String, Integer> e : l) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
            TextView n = Ui.text(this, e.getKey(), 13, Ui.FG);
            n.setMaxLines(1);
            r.addView(n, new LinearLayout.LayoutParams(Ui.dp(this, 130), -2));
            View bar = new View(this);
            bar.setBackground(Ui.round(0xFF166534, Ui.dp(this, 4)));
            int w = Math.max(Ui.dp(this, 6), (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 210)) * e.getValue() / max);
            r.addView(bar, new LinearLayout.LayoutParams(w, Ui.dp(this, 10)));
            TextView c = Ui.text(this, "  " + e.getValue(), 12, Ui.DIM);
            r.addView(c);
            body.addView(r);
        }
    }

    void shareYear(Stats s) {
        new Thread(() -> {
            int W = 1080, H = 1920;
            Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            c.drawColor(0xFF0B0B0C);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            // collage of your best-rated posters
            for (int i = 0; i < Math.min(8, s.best.size()); i++) {
                Bitmap b = Img.load(this, s.best.get(i).optString("poster"), "w342", 342);
                if (b == null) continue;
                int col = i % 4, rowi = i / 4;
                c.drawBitmap(b, null, new Rect(col * 270, rowi * 405, col * 270 + 270, rowi * 405 + 405), p);
            }
            Paint g = new Paint();
            g.setShader(new LinearGradient(0, 300, 0, 810, 0x000B0B0C, 0xFF0B0B0C, Shader.TileMode.CLAMP));
            c.drawRect(0, 300, W, 811, g);
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(0xFF22C55E);
            t.setTextSize(44);
            t.setLetterSpacing(0.3f);
            c.drawText("MI " + year + " EN CINE", 80, 900, t);
            t.setLetterSpacing(0);
            t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            t.setColor(0xFFF5F5F4);
            t.setTextSize(150);
            c.drawText(String.valueOf(s.movies), 80, 1080, t);
            c.drawText(String.valueOf(s.series), 420, 1080, t);
            c.drawText(String.valueOf(s.minutes / 60), 760, 1080, t);
            t.setTypeface(Typeface.DEFAULT);
            t.setTextSize(36);
            t.setColor(0xFFA8A29E);
            c.drawText("películas", 80, 1135, t);
            c.drawText("series", 420, 1135, t);
            c.drawText("horas", 760, 1135, t);
            float y = 1260;
            t.setColor(0xFFF5F5F4);
            t.setTextSize(42);
            List<Map.Entry<String, Integer>> gs = top(s.genres, 3), ds = top(s.directors, 2), ms = top(s.moods, 1);
            if (!gs.isEmpty()) { StringBuilder b = new StringBuilder(); for (Map.Entry<String, Integer> e : gs) b.append(b.length() > 0 ? " · " : "").append(e.getKey()); c.drawText("Géneros: " + b, 80, y, t); y += 80; }
            if (!ds.isEmpty()) { StringBuilder b = new StringBuilder(); for (Map.Entry<String, Integer> e : ds) b.append(b.length() > 0 ? " · " : "").append(e.getKey()); c.drawText("Directores: " + b, 80, y, t); y += 80; }
            if (!ms.isEmpty()) { c.drawText("Más veces: " + ms.get(0).getKey(), 80, y, t); y += 80; }
            if (!s.best.isEmpty() && s.best.get(0).optDouble("score") > 0) { t.setColor(0xFFFACC15); c.drawText("La mejor: " + s.best.get(0).optString("title"), 80, y, t); }
            t.setColor(0xFF22C55E);
            t.setTextSize(30);
            t.setLetterSpacing(0.3f);
            c.drawText("LUMA CINE", 80, H - 80, t);
            try {
                java.io.File dir = new java.io.File(getCacheDir(), "share");
                dir.mkdirs();
                java.io.File f = new java.io.File(dir, "resumen_" + year + ".png");
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { out.compress(Bitmap.CompressFormat.PNG, 100, o); }
                android.content.Intent sh = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
                        .putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse("content://" + ShareProvider.AUTH + "/" + f.getName()))
                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> startActivity(android.content.Intent.createChooser(sh, "Compartir resumen")));
            } catch (Exception ignored) { }
        }).start();
    }
}
