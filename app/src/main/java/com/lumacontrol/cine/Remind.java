package com.lumacontrol.cine;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Notices with a day and an hour: the ones you ask for on a title, and the premieres and episodes of your lists. Kept in pref «alarms». */
final class Remind {
    static final String PREM = "estrenos", EPS = "capitulos", MINE = "recordatorios";

    // ---------- when ----------
    static LocalTime time(Context c) {
        try { return LocalTime.parse(Store.s(c, "remind_time", "18:00")); } catch (Exception e) { return LocalTime.of(18, 0); }
    }

    static String hour(LocalTime t) {
        int h = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
        return h + ":" + String.format(Locale.ROOT, "%02d", t.getMinute()) + (t.getHour() < 12 ? " a. m." : " p. m.");
    }

    /** That day at that hour; if it already went by today, in an hour. */
    static LocalDateTime when(LocalDate day, LocalTime t, LocalDateTime now) {
        LocalDateTime w = day.atTime(t);
        return w.isAfter(now) ? w : now.plusHours(1);
    }

    /** Saturday; on a Saturday whose hour went by, Sunday; on Sunday, today. */
    static LocalDate weekend(LocalDateTime now, LocalTime t) {
        LocalDate d = now.toLocalDate();
        if (d.getDayOfWeek() == DayOfWeek.SUNDAY && d.atTime(t).isAfter(now)) return d;
        if (d.getDayOfWeek() == DayOfWeek.SATURDAY) return d.atTime(t).isAfter(now) ? d : d.plusDays(1);
        return d.with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
    }

    // ---------- kept on the phone ----------
    static synchronized List<JSONObject> all(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(Store.s(c, "alarms", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i)); } catch (Exception ignored) { }
        l.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
        return l;
    }

    private static synchronized void save(Context c, List<JSONObject> l) { Store.put(c, "alarms", new JSONArray(l).toString()); arm(c); }

    static synchronized void put(Context c, String tag, String ch, JSONObject it, String text, LocalDateTime at, boolean fixed) {
        try {
            JSONObject small = new JSONObject();
            for (String k : new String[]{"type", "id", "title", "year", "poster", "backdrop", "overview", "genres", "tmdbVote"}) if (it.has(k)) small.put(k, it.get(k));
            List<JSONObject> l = all(c);
            l.removeIf(x -> tag.equals(x.optString("tag")));
            l.add(new JSONObject().put("tag", tag).put("ch", ch).put("item", small).put("text", text).put("fixed", fixed)
                    .put("at", at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));
            save(c, l);
        } catch (Exception ignored) { }
    }

    static synchronized void remove(Context c, String tag) { List<JSONObject> l = all(c); l.removeIf(x -> tag.equals(x.optString("tag"))); save(c, l); }

    /** Found by the twice-a-day check: told once, that day at your hour. */
    static synchronized void queue(Context c, String tag, String ch, JSONObject it, String text, LocalDate day) {
        LocalDate today = LocalDate.now();
        if (day.isBefore(today)) return;
        String full = tag + "@" + day;
        List<String> done = new ArrayList<>(Arrays.asList(Store.s(c, "notified").split(",")));
        done.removeIf(x -> { try { return LocalDate.parse(x.substring(x.lastIndexOf('@') + 1)).isBefore(today); } catch (Exception e) { return true; } });
        if (done.contains(full)) return;
        done.add(full);
        Store.put(c, "notified", String.join(",", done));
        LocalDateTime at = day.atTime(time(c)), now = LocalDateTime.now();
        put(c, full, ch, it, text, at.isAfter(now) ? at : now.plusSeconds(5), false);
    }

    /** Your hour changed: what isn't tied to a moment you picked moves with it. */
    static synchronized void retime(Context c, LocalTime t) {
        Store.put(c, "remind_time", t.toString());
        List<JSONObject> l = all(c);
        for (JSONObject x : l) if (!x.optBoolean("fixed")) try {
            LocalDate d = java.time.Instant.ofEpochMilli(x.optLong("at")).atZone(ZoneId.systemDefault()).toLocalDate();
            LocalDateTime w = d.atTime(t), now = LocalDateTime.now();
            x.put("at", (w.isAfter(now) ? w : now.plusMinutes(1)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        } catch (Exception ignored) { }
        save(c, l);
    }

    // ---------- the alarm ----------
    /** At that very minute; without the permission, Android may take up to an hour. */
    static void at(AlarmManager am, long when, PendingIntent pi) {
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
    }

    static void arm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 61, new Intent(c, RemindReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        List<JSONObject> l = all(c);
        if (l.isEmpty()) { am.cancel(pi); return; }
        at(am, l.get(0).optLong("at"), pi);
    }

    /** Shows what's due and leaves the next one set. */
    static void fire(Context c) {
        List<JSONObject> due = new ArrayList<>();
        synchronized (Remind.class) {
            List<JSONObject> keep = new ArrayList<>();
            for (JSONObject x : all(c)) (x.optLong("at") <= System.currentTimeMillis() + 30_000 ? due : keep).add(x);
            if (due.isEmpty()) { arm(c); return; }
            save(c, keep);
        }
        for (JSONObject x : due) {
            String ch = x.optString("ch");
            if (CineWidget.opt(c, "n_" + ch, true)) NotifyJob.post(c, ch, x.optJSONObject("item"), x.optString("text"));
        }
    }

    // ---------- asking ----------
    static boolean any(Context c, JSONObject it) {
        if (NotifyJob.reminded(c, it)) return true;
        for (JSONObject x : all(c)) if (MINE.equals(x.optString("ch")) && Store.key(it).equals(Store.key(x.optJSONObject("item")))) return true;
        return false;
    }

    static void clear(Context c, JSONObject it) {
        NotifyJob.setRemind(c, it, false);
        synchronized (Remind.class) {
            List<JSONObject> l = all(c);
            l.removeIf(x -> Store.key(it).equals(Store.key(x.optJSONObject("item"))));
            save(c, l);
        }
    }

    static void ask(Activity a, List<JSONObject> items) { ask(a, items, time(a)); }

    /** «¿Cuándo te aviso?» for one or several titles. */
    static void ask(Activity a, List<JSONObject> items, LocalTime t) {
        if (items.isEmpty()) return;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 24), Ui.dp(a, 4), Ui.dp(a, 24), Ui.dp(a, 12));
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(box);
        android.app.AlertDialog d = Ui.dialog(a, items.size() == 1 ? "¿Cuándo te aviso?" : "¿Cuándo te aviso de las " + items.size() + "?").setView(sv).create();
        LinearLayout hr = new LinearLayout(a);
        hr.setGravity(Gravity.CENTER_VERTICAL);
        hr.setBackground(Ui.round(Ui.CARD, Ui.dp(a, 14)));
        hr.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
        hr.addView(Ui.text(a, "Hora", 15, Ui.SOFT), new LinearLayout.LayoutParams(0, -2, 1));
        hr.addView(Ui.text(a, hour(t) + "  ▾", 15, Ui.LIVE));
        hr.setOnClickListener(v -> { d.dismiss(); pickTime(a, t, n -> ask(a, items, n)); });
        box.addView(hr);
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        boolean tv = false, film = false;
        for (JSONObject x : items) if (Pick.tv(x)) tv = true; else if (x.optString("year").isEmpty() || x.optString("year").compareTo(String.valueOf(today.getYear())) >= 0) film = true;
        LocalDateTime tonight = when(today, t, now);
        String first = tonight.toLocalTime().equals(t) && tonight.toLocalDate().equals(today) ? "Hoy a las " + hour(t) : "Hoy, en una hora";
        option(box, first, () -> { d.dismiss(); on(a, items, Arrays.asList(today), t); });
        // on the weekend itself, «hoy» already says it: offer the next one
        LocalDate w0 = weekend(now, t), we = w0.equals(today) ? today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)) : w0;
        option(box, "El finde · " + LibraryActivity.dayLabel(we.toString()).toLowerCase(), () -> { d.dismiss(); on(a, items, Arrays.asList(we), t); });
        option(box, "Elegir días…", () -> { d.dismiss(); days(a, items, t); });
        if (film) option(box, "El día del estreno", () -> { d.dismiss(); follow(a, items, false); });
        if (tv) option(box, "Cada capítulo nuevo", () -> { d.dismiss(); follow(a, items, true); });
        boolean has = false;
        for (JSONObject x : items) if (any(a, x)) has = true;
        if (has) {
            TextView off = option(box, "Quitar los avisos", () -> { d.dismiss(); for (JSONObject x : items) clear(a, x); toast(a, "Avisos quitados"); });
            off.setTextColor(0xFFFDBAB0);
        }
        d.show();
        Ui.panel(a, d);
    }

    private static TextView option(LinearLayout box, String label, Runnable go) {
        TextView t = Ui.text(box.getContext(), label, 16, Ui.FG);
        t.setPadding(Ui.dp(box.getContext(), 4), Ui.dp(box.getContext(), 14), 0, Ui.dp(box.getContext(), 14));
        t.setOnClickListener(v -> go.run());
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    static void pickTime(Activity a, LocalTime t, java.util.function.Consumer<LocalTime> go) {
        new android.app.TimePickerDialog(a, android.R.style.Theme_DeviceDefault_Dialog_Alert, (v, h, m) -> go.accept(LocalTime.of(h, m)), t.getHour(), t.getMinute(), false).show();
    }

    /** The next two weeks to tick, or any other date. */
    private static void days(Activity a, List<JSONObject> items, LocalTime t) {
        LocalDate today = LocalDate.now();
        String[] names = new String[14];
        for (int i = 0; i < names.length; i++) names[i] = LibraryActivity.dayLabel(today.plusDays(i).toString());
        boolean[] on = new boolean[names.length];
        Ui.dialog(a, "¿Qué días?").setMultiChoiceItems(names, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Guardar", (d, w) -> {
                    List<LocalDate> l = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) l.add(today.plusDays(i));
                    if (!l.isEmpty()) on(a, items, l, t);
                })
                .setNeutralButton("Otra fecha…", (d, w) -> {
                    android.app.DatePickerDialog p = new android.app.DatePickerDialog(a, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                            (v, y, m, dd) -> on(a, items, Arrays.asList(LocalDate.of(y, m + 1, dd)), t), today.getYear(), today.getMonthValue() - 1, today.getDayOfMonth());
                    p.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);
                    p.show();
                }).show();
    }

    private static void on(Activity a, List<JSONObject> items, List<LocalDate> days, LocalTime t) {
        LocalDateTime last = null;
        for (JSONObject it : items) for (LocalDate day : days) {
            last = when(day, t, LocalDateTime.now());
            put(a, "me" + Store.key(it) + "@" + last.toLocalDate() + "T" + last.toLocalTime().withSecond(0).withNano(0), MINE, it, Pick.tv(it) ? "Hoy querías ver esta serie" : "Hoy querías ver esta película", last, true);
        }
        if (last == null) return;
        toast(a, days.size() > 1 ? "Te aviso esos " + days.size() + " días a las " + hour(t) : "Te aviso " + LibraryActivity.dayLabel(last.toLocalDate().toString()).toLowerCase() + " a las " + hour(last.toLocalTime()));
        permission(a);
    }

    /** Premieres and episodes: the date comes from TMDB and is checked again twice a day, in case it moves. */
    private static void follow(Activity a, List<JSONObject> items, boolean tv) {
        for (JSONObject it : items) if (Pick.tv(it) == tv) NotifyJob.setRemind(a, it, true);
        NotifyJob.schedule(a);
        permission(a);
        Context c = a.getApplicationContext();
        new Thread(() -> {
            String msg = tv ? "Te aviso de cada capítulo nuevo" : "Te aviso el día del estreno";
            for (JSONObject it : items) if (Pick.tv(it) == tv) {
                LocalDate d = NotifyJob.followed(c, it);
                if (items.size() == 1) msg = tv ? msg + (d == null ? "; todavía no hay fecha del próximo" : ". El próximo: " + LibraryActivity.dayLabel(d.toString()).toLowerCase())
                        : d == null ? "Aún no tiene fecha; te aviso cuando la tenga" : d.isBefore(LocalDate.now()) ? "Ya se estrenó (" + LibraryActivity.dayLabel(d.toString()).toLowerCase() + ")" : msg + ": " + LibraryActivity.dayLabel(d.toString()).toLowerCase();
                if (!tv && d != null && d.isBefore(LocalDate.now())) NotifyJob.setRemind(c, it, false);
            }
            String m = msg;
            a.runOnUiThread(() -> toast(a, m));
        }).start();
    }

    static void permission(Activity a) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
    }

    static void toast(Activity a, String t) { android.widget.Toast.makeText(a, t, android.widget.Toast.LENGTH_LONG).show(); }
}
