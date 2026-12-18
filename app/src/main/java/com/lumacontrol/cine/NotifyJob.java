package com.lumacontrol.cine;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Twice a day: new episodes of your series today, and films from your lists that open in Colombian cinemas today. */
public class NotifyJob extends JobService {
    static final int JOB = 57;
    static final String CH = "estrenos";

    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (!CineWidget.opt(c, "n_notify", true)) { js.cancel(JOB); return; }
        if (js.getPendingJob(JOB) != null) return;
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, NotifyJob.class))
                .setPeriodic(12 * 3600_000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(false)
                .build());
    }

    static boolean reminded(Context c, JSONObject it) { return ("," + Store.s(c, "remind") + ",").contains("," + Store.key(it) + ","); }

    static void setRemind(Context c, JSONObject it, boolean on) {
        java.util.LinkedHashSet<String> s = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(c, "remind").split(",")));
        s.remove("");
        if (on) { s.add(Store.key(it)); Store.saveItem(c, it); Store.put(c, "remind_" + Store.key(it), it.toString()); }
        else s.remove(Store.key(it));
        Store.put(c, "remind", android.text.TextUtils.join(",", s));
    }

    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            try { check(getApplicationContext()); } catch (Exception ignored) { }
            // FilmAffinity for 3 more titles of your lists (every 12 h ≈ 6 a day, inside the free quota)
            try { Ratings.trickle(getApplicationContext(), 3); } catch (Exception ignored) { }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return true; }

    static void check(Context c) {
        if (!Tmdb.connected(c) || !CineWidget.opt(c, "n_notify", true)) return;
        String today = LocalDate.now().toString();
        Set<String> done = new HashSet<>(java.util.Arrays.asList(Store.s(c, "notified").split(",")));
        List<String> keep = new ArrayList<>();
        for (String d : done) if (d.endsWith(today)) keep.add(d);
        // series
        Set<Integer> seen = new HashSet<>();
        List<JSONObject> series = new ArrayList<>();
        for (JSONObject it : Store.list(c)) if (Pick.tv(it)) series.add(it);
        series.addAll(Tmdb.pages(c, "acct_watchlist_t", Tmdb.acct(c, "watchlist/tv"), "tv", 3));
        for (JSONObject s : series) {
            if (!seen.add(s.optInt("id"))) continue;
            JSONObject ep = Tmdb.nextEpisode(c, s.optInt("id"));
            if (ep == null || !today.equals(ep.optString("air_date"))) continue;
            String tag = "tv" + s.optInt("id") + "@" + today;
            if (done.contains(tag)) continue;
            keep.add(tag);
            post(c, s, s.optString("title"), "Hoy sale T" + ep.optInt("season_number") + " · E" + ep.optInt("episode_number")
                    + (ep.optString("name").isEmpty() ? "" : ": " + ep.optString("name")));
        }
        // films opening in Colombia today
        for (JSONObject it : Store.list(c)) {
            if (Pick.tv(it)) continue;
            JSONObject d = it.optJSONObject("details");
            JSONArray rel = d == null ? null : d.optJSONArray("releases");
            if (rel == null) continue;
            for (int i = 0; i < rel.length(); i++) {
                JSONObject r = rel.optJSONObject(i);
                if (!"CO".equals(r.optString("country")) || !today.equals(r.optString("date"))) continue;
                String tag = "mv" + it.optInt("id") + "@" + today;
                if (done.contains(tag)) continue;
                keep.add(tag);
                post(c, it, it.optString("title"), "Hoy se estrena en Colombia (" + r.optString("kind").toLowerCase() + ")");
            }
        }
        // titles you asked to be reminded of: release in Colombia (or worldwide) today, or next episode today
        for (String k : Store.s(c, "remind").split(",")) {
            if (k.isEmpty()) continue;
            try {
                JSONObject it = new JSONObject(Store.s(c, "remind_" + k, "{}"));
                String tag = "rm" + k + "@" + today;
                if (done.contains(tag) || it.optInt("id") == 0) continue;
                String when = "";
                if (Pick.tv(it)) { JSONObject ep = Tmdb.nextEpisode(c, it.optInt("id")); if (ep != null) when = ep.optString("air_date"); }
                else {
                    JSONObject d = Tmdb.get(c, "/movie/" + it.optInt("id") + "/release_dates");
                    when = Tmdb.get(c, "/movie/" + it.optInt("id")).optString("release_date");
                    JSONArray res = d.optJSONArray("results");
                    for (int i = 0; res != null && i < res.length(); i++) if ("CO".equals(res.getJSONObject(i).optString("iso_3166_1"))) {
                        JSONArray rd = res.getJSONObject(i).optJSONArray("release_dates");
                        if (rd != null && rd.length() > 0) when = rd.getJSONObject(0).optString("release_date").substring(0, 10);
                    }
                }
                if (today.equals(when)) { keep.add(tag); post(c, it, it.optString("title"), Pick.tv(it) ? "Hoy sale un capítulo nuevo" : "¡Hoy es el estreno!"); }
            } catch (Exception ignored) { }
        }
        // pending titles that just arrived on a streaming platform in Colombia (40 per run, rotating)
        List<JSONObject> l = Store.list(c);
        int start = 0;
        try { start = Integer.parseInt(Store.s(c, "prov_off", "0")); } catch (Exception ignored) { }
        for (int i = 0; i < Math.min(40, l.size()); i++) {
            JSONObject it = l.get((start + i) % l.size());
            String pk = "prov_" + Store.key(it), before = Store.s(c, pk);
            List<String> now = Tmdb.flatrateNow(c, it);
            String joined = android.text.TextUtils.join("|", now);
            if (!before.isEmpty()) for (String n : now) if (!("|" + before + "|").contains("|" + n + "|") && !"-".equals(n)) {
                post(c, it, it.optString("title"), "Ya está en " + n);
                break;
            }
            Store.put(c, pk, joined.isEmpty() ? "-" : joined);
        }
        if (!l.isEmpty()) Store.put(c, "prov_off", String.valueOf((start + 40) % l.size()));
        Store.put(c, "notified", android.text.TextUtils.join(",", keep));
    }

    static void post(Context c, JSONObject it, String title, String text) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Estrenos y capítulos", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("item", it.toString());
        PendingIntent pi = PendingIntent.getActivity(c, it.optInt("id"), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_film)
                .setColor(0xFF22C55E)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true);
        android.graphics.Bitmap img = Img.get(c, it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop"), "w780", 720);
        if (img != null) b.setLargeIcon(img).setStyle(new Notification.BigPictureStyle().bigPicture(img).setSummaryText(text));
        try { nm.notify(it.optInt("id"), b.build()); } catch (SecurityException ignored) { }
    }
}
