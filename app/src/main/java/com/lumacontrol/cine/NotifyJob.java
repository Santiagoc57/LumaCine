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

/** Twice a day: finds new episodes, premieres and arrivals to platforms, and leaves their notice set for your hour (Remind). */
public class NotifyJob extends JobService {
    static final int JOB = 57;

    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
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
            Backup.auto(getApplicationContext(), false);
            // FilmAffinity for 3 more titles of your lists (every 12 h ≈ 6 a day, inside the free quota)
            try { Ratings.trickle(getApplicationContext(), 3); } catch (Exception ignored) { }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return true; }

    /** Day of the next episode or of the premiere (your country first), queueing its notice; null if there's no date yet. */
    static LocalDate followed(Context c, JSONObject it) {
        try {
            if (Pick.tv(it)) {
                JSONObject ep = Tmdb.nextEpisode(c, it.optInt("id"));
                if (ep == null) return null;
                LocalDate d = LocalDate.parse(ep.optString("air_date"));
                episode(c, it, ep, d);
                return d;
            }
            String when = Tmdb.get(c, "/movie/" + it.optInt("id")).optString("release_date");
            JSONArray res = Tmdb.get(c, "/movie/" + it.optInt("id") + "/release_dates").optJSONArray("results");
            for (int i = 0; res != null && i < res.length(); i++) if (Store.country(c).equals(res.getJSONObject(i).optString("iso_3166_1"))) {
                JSONArray rd = res.getJSONObject(i).optJSONArray("release_dates");
                if (rd != null && rd.length() > 0) when = rd.getJSONObject(0).optString("release_date").substring(0, 10);
            }
            if (when.isEmpty() || "null".equals(when)) return null;
            LocalDate d = LocalDate.parse(when);
            Remind.queue(c, "mv" + it.optInt("id"), Remind.PREM, it, "¡Hoy es el estreno!", d);
            return d;
        } catch (Exception e) { return null; }
    }

    private static void episode(Context c, JSONObject s, JSONObject ep, LocalDate day) {
        Remind.queue(c, "tv" + s.optInt("id"), Remind.EPS, s, "Hoy sale T" + ep.optInt("season_number") + " · E" + ep.optInt("episode_number")
                + (ep.optString("name").isEmpty() ? "" : ": " + ep.optString("name")), day);
    }

    static void check(Context c) {
        if (!Tmdb.connected(c)) return;
        LocalDate today = LocalDate.now(), soon = today.plusDays(1);
        // series of your lists: today's and tomorrow's episodes
        Set<Integer> seen = new HashSet<>();
        List<JSONObject> series = new ArrayList<>();
        if (CineWidget.opt(c, "n_" + Remind.EPS, true)) {
            for (JSONObject it : Store.list(c)) if (Pick.tv(it)) series.add(it);
            series.addAll(Tmdb.pages(c, "acct_watchlist_t", Tmdb.acct(c, "watchlist/tv"), "tv", 3));
        }
        for (JSONObject s : series) {
            if (!seen.add(s.optInt("id"))) continue;
            JSONObject ep = Tmdb.nextEpisode(c, s.optInt("id"));
            try { LocalDate d = LocalDate.parse(ep.optString("air_date")); if (!d.isAfter(soon)) episode(c, s, ep, d); } catch (Exception ignored) { }
        }
        // the ones you asked to follow
        for (String k : Store.s(c, "remind").split(",")) {
            if (k.isEmpty()) continue;
            try {
                JSONObject it = new JSONObject(Store.s(c, "remind_" + k, "{}"));
                if (it.optInt("id") == 0) continue;
                LocalDate d = followed(c, it);
                if (!Pick.tv(it) && d != null && d.isBefore(today)) setRemind(c, it, false);
            } catch (Exception ignored) { }
        }
        People.check(c);
        if (!CineWidget.opt(c, "n_" + Remind.PREM, true)) return;
        // films of your lists opening in your country
        for (JSONObject it : Store.list(c)) {
            if (Pick.tv(it)) continue;
            JSONObject d = it.optJSONObject("details");
            JSONArray rel = d == null ? null : d.optJSONArray("releases");
            if (rel == null) continue;
            for (int i = 0; i < rel.length(); i++) {
                JSONObject r = rel.optJSONObject(i);
                if (!Store.country(c).equals(r.optString("country"))) continue;
                try { LocalDate day = LocalDate.parse(r.optString("date")); if (!day.isAfter(soon)) Remind.queue(c, "mv" + it.optInt("id"), Remind.PREM, it, "Hoy se estrena en " + SettingsActivity.countryName(c) + " (" + r.optString("kind").toLowerCase() + ")", day); } catch (Exception ignored) { }
            }
        }
        // pending titles that just arrived on a streaming platform in your country (40 per run, rotating)
        List<JSONObject> l = Store.list(c);
        int start = 0;
        try { start = Integer.parseInt(Store.s(c, "prov_off", "0")); } catch (Exception ignored) { }
        for (int i = 0; i < Math.min(40, l.size()); i++) {
            JSONObject it = l.get((start + i) % l.size());
            String pk = "prov_" + Store.key(it), before = Store.s(c, pk);
            List<String> now = Tmdb.flatrateNow(c, it);
            String joined = android.text.TextUtils.join("|", now);
            if (!before.isEmpty()) for (String n : now) if (!("|" + before + "|").contains("|" + n + "|") && !"-".equals(n)) {
                Remind.queue(c, "pv" + Store.key(it), Remind.PREM, it, "Ya está en " + n, today);
                break;
            }
            Store.put(c, pk, joined.isEmpty() ? "-" : joined);
        }
        if (!l.isEmpty()) Store.put(c, "prov_off", String.valueOf((start + 40) % l.size()));
    }

    private static Notification.Action button(Context c, String what, String label, JSONObject it, String ch) {
        Intent i = new Intent(c, RemindReceiver.class).setAction(what).setData(android.net.Uri.parse("lumacine://" + what + "/" + it.optString("type") + "/" + it.optInt("id")))
                .putExtra("item", it.toString());
        return new Notification.Action.Builder(null, label, PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
    }

    /** Replaces the notice after its «Ya la vi»: a tap opens the stars. */
    static void done(Context c, JSONObject it, String text) {
        PendingIntent pi = PendingIntent.getActivity(c, -it.optInt("id"), new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("item", it.toString()).putExtra("seen", true),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            c.getSystemService(NotificationManager.class).notify(it.optInt("id"), new Notification.Builder(c, Remind.MINE).setSmallIcon(R.drawable.ic_notification).setColor(0xFF22C55E)
                    .setContentTitle(it.optString("title")).setContentText(text).setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).build());
        } catch (SecurityException ignored) { }
    }

    static void post(Context c, String ch, JSONObject it, String text) {
        String title = it.optString("title"), name = ch.equals(Remind.PREM) ? "Estrenos" : ch.equals(Remind.EPS) ? "Nuevos episodios" : ch.equals(People.CH) ? "Actores y directores" : ch.equals(Cartelera.CH) ? "Miércoles de cine" : "Recordatorios";
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(ch, name, NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("item", it.toString());
        PendingIntent pi = PendingIntent.getActivity(c, it.optInt("id"), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, ch)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF22C55E)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true);
        // an episode isn't the whole series: only «mañana» there
        if (!ch.equals(Remind.EPS)) b.addAction(button(c, "seen", "Ya la vi", it, ch));
        if (ch.equals(Cartelera.CH)) b.addAction(new Notification.Action.Builder(null, "Ver horarios", PendingIntent.getActivity(c, 63, new Intent(c, WebActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("url", Cartelera.url(c)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        else b.addAction(button(c, "later", "Recuérdame mañana", it, ch));
        android.graphics.Bitmap img = Img.get(c, it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop"), "w780", 720);
        if (img != null) b.setLargeIcon(img).setStyle(new Notification.BigPictureStyle().bigPicture(img).setSummaryText(text));
        try { nm.notify(it.optInt("id"), b.build()); } catch (SecurityException ignored) { }
    }
}
