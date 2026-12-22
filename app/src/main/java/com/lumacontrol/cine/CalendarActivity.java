package com.lumacontrol.cine;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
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

/** Agenda of the next 90 days: films from your lists opening in your country, next episodes of your series, and your reminders. */
public class CalendarActivity extends Activity {
    static final String[] DOW = {"lun", "mar", "mié", "jue", "vie", "sáb", "dom"};
    final ExecutorService work = Executors.newSingleThreadExecutor(), imgs = Executors.newFixedThreadPool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    LinearLayout body;
    TextView status;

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
        box.addView(Ui.backBar(this, "Calendario"));
        status = Ui.mono(this, "Buscando estrenos y capítulos…");
        status.setPadding(0, Ui.dp(this, 14), 0, 0);
        box.addView(status);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        box.addView(body);
        work.submit(this::load);
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    void load() {
        LocalDate today = LocalDate.now(), end = today.plusDays(90);
        TreeMap<String, List<String[]>> days = new TreeMap<>();
        Map<String, JSONObject> items = new HashMap<>();
        List<JSONObject> pool = new ArrayList<>(Store.list(this));
        for (String k : Store.s(this, "remind").split(",")) {
            try { if (!k.isEmpty()) pool.add(new JSONObject(Store.s(this, "remind_" + k, "{}"))); } catch (Exception ignored) { }
        }
        pool.addAll(Tmdb.pages(this, "acct_watchlist_t", Tmdb.acct(this, "watchlist/tv"), "tv", 2));
        pool.addAll(Tmdb.pages(this, "acct_watchlist_m", Tmdb.acct(this, "watchlist/movies"), "movie", 3));
        Set<String> done = new HashSet<>();
        for (JSONObject it : pool) {
            String key = Store.key(it);
            if (it.optInt("id") == 0 || !done.add(key)) continue;
            items.put(key, it);
            if (Pick.tv(it)) {
                JSONObject ep = Tmdb.nextEpisode(this, it.optInt("id"));
                String d = ep == null ? "" : ep.optString("air_date");
                if (in(d, today, end)) days.computeIfAbsent(d, x -> new ArrayList<>()).add(new String[]{key, "T" + ep.optInt("season_number") + " · E" + ep.optInt("episode_number") + (ep.optString("name").isEmpty() ? "" : " · " + ep.optString("name"))});
            } else {
                JSONObject det = it.optJSONObject("details");
                JSONArray rel = det == null ? null : det.optJSONArray("releases");
                String d = "", kind = "Estreno";
                for (int i = 0; rel != null && i < rel.length(); i++) {
                    JSONObject r = rel.optJSONObject(i);
                    if (Store.country(this).equals(r.optString("country")) && in(r.optString("date"), today, end)) { d = r.optString("date"); kind = "Estreno en " + SettingsActivity.countryName(this) + " · " + r.optString("kind").toLowerCase(); break; }
                }
                if (d.isEmpty() && it.optString("year").compareTo(String.valueOf(today.getYear())) >= 0) {
                    try { d = Tmdb.get(this, "/movie/" + it.optInt("id")).optString("release_date"); kind = "Estreno"; } catch (Exception ignored) { }
                }
                if (in(d, today, end)) days.computeIfAbsent(d, x -> new ArrayList<>()).add(new String[]{key, kind});
            }
        }
        h.post(() -> render(days, items));
    }

    static boolean in(String d, LocalDate a, LocalDate b) {
        if (d == null || d.length() < 10) return false;
        try { LocalDate x = LocalDate.parse(d.substring(0, 10)); return !x.isBefore(a) && !x.isAfter(b); } catch (Exception e) { return false; }
    }

    void render(TreeMap<String, List<String[]>> days, Map<String, JSONObject> items) {
        status.setText(days.isEmpty() ? "Nada en los próximos 90 días. Agrega series a tus listas o usa «Avisarme el día del estreno» en el menú +." : "Próximos 90 días");
        String month = "";
        for (Map.Entry<String, List<String[]>> e : days.entrySet()) {
            LocalDate d = LocalDate.parse(e.getKey().substring(0, 10));
            String m = DiaryActivity.MONTHS[d.getMonthValue() - 1] + " " + d.getYear();
            if (!m.equals(month)) {
                month = m;
                TextView mh = Ui.mono(this, m);
                mh.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 6));
                body.addView(mh);
            }
            boolean first = true;
            for (String[] ev : e.getValue()) {
                JSONObject it = items.get(ev[0]);
                LinearLayout r = new LinearLayout(this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
                LinearLayout dcol = new LinearLayout(this);
                dcol.setOrientation(LinearLayout.VERTICAL);
                dcol.setGravity(Gravity.CENTER);
                if (first) {
                    TextView dn = Ui.bold(this, String.valueOf(d.getDayOfMonth()), 20);
                    if (d.equals(LocalDate.now())) dn.setTextColor(Ui.LIVE);
                    dcol.addView(dn);
                    dcol.addView(Ui.text(this, DOW[d.getDayOfWeek().getValue() - 1], 11, Ui.DIM));
                }
                first = false;
                r.addView(dcol, new LinearLayout.LayoutParams(Ui.dp(this, 44), -2));
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 6)));
                iv.setClipToOutline(true);
                r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 69)));
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(Ui.dp(this, 12), 0, 0, 0);
                col.addView(Ui.bold(this, it.optString("title"), 15));
                col.addView(Ui.text(this, ev[1], 12, Pick.tv(it) ? Ui.SOFT : Ui.LIVE));
                r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
                r.setOnClickListener(v -> { Ui.lastTap = iv; Ui.go(this, it); });
                body.addView(r);
                android.animation.ObjectAnimator an = Ui.pulse(iv);
                imgs.submit(() -> { Bitmap b = Img.get(this, it.optString("poster"), "w185", Ui.dp(this, 46)); h.post(() -> Ui.loaded(iv, an, b)); });
            }
        }
    }
}
