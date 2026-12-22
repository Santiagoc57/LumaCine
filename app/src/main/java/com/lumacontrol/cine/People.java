package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Actors and directors you follow: a notice the day a film or series of theirs comes out. Kept in pref «people». */
final class People {
    static final String CH = "actores";

    static synchronized List<JSONObject> all(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(Store.s(c, "people", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i)); } catch (Exception ignored) { }
        return l;
    }

    static boolean has(Context c, int id) { for (JSONObject p : all(c)) if (p.optInt("id") == id) return true; return false; }

    static synchronized void follow(Context c, int id, String name, String photo, boolean on) {
        List<JSONObject> l = all(c);
        l.removeIf(p -> p.optInt("id") == id);
        if (on) try { l.add(new JSONObject().put("type", "person").put("id", id).put("title", name).put("poster", photo).put("since", LocalDate.now().toString())); } catch (Exception ignored) { }
        Store.put(c, "people", new JSONArray(l).toString());
    }

    /** Keeps what was found without undoing a follow or unfollow made meanwhile. */
    private static synchronized void note(Context c, int id, String next, Set<String> told) {
        List<JSONObject> l = all(c);
        for (JSONObject p : l) if (p.optInt("id") == id) try { p.put("next", next).put("told", String.join(",", told)); } catch (Exception ignored) { }
        Store.put(c, "people", new JSONArray(l).toString());
    }

    /** Out now or tomorrow, after you followed them, and at most two weeks late (TMDB sometimes hears about it afterwards). */
    static boolean fresh(LocalDate day, LocalDate since, LocalDate today) {
        return !day.isBefore(since) && !day.isBefore(today.minusDays(14)) && !day.isAfter(today.plusDays(1));
    }

    /** Real work, not a talk show, the news, a gala or old footage of them. */
    static boolean counts(String character, List<Integer> genres) {
        return !character.matches("(?i).*(\\bself\\b|himself|herself|themselves|archive|[ée]l mismo|ella misma|s[íi] mism[oa]).*")
                && !genres.contains(10767) && !genres.contains(10763) && !genres.contains(10764);
    }

    static void check(Context c) { for (JSONObject p : all(c)) try { one(c, p); } catch (Exception ignored) { } }

    static void one(Context c, JSONObject p) throws Exception {
        LocalDate today = LocalDate.now(), since = LocalDate.parse(p.optString("since")), best = null;
        Set<String> told = new HashSet<>(java.util.Arrays.asList(p.optString("told").split(","))), seen = new HashSet<>();
        told.remove("");
        String next = "";
        JSONObject cr = Tmdb.get(c, "/person/" + p.optInt("id") + "/combined_credits");
        for (String part : new String[]{"cast", "crew"}) {
            JSONArray a = cr.optJSONArray(part);
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                if (part.equals("crew") && !x.optString("job").matches("Director|Creator")) continue;
                boolean tv = "tv".equals(x.optString("media_type"));
                JSONArray ga = x.optJSONArray("genre_ids");
                List<Integer> g = new ArrayList<>();
                for (int j = 0; ga != null && j < ga.length(); j++) g.add(ga.optInt(j));
                if (!counts(x.optString("character"), g)) continue;
                LocalDate d;
                try { d = LocalDate.parse(x.optString(tv ? "first_air_date" : "release_date")); } catch (Exception e) { continue; }
                // a film may open here months after its first showing elsewhere
                if (d.isBefore(today.minusDays(150))) continue;
                JSONObject it = Tmdb.item(tv ? "tv" : "movie", x);
                if (!seen.add(Store.key(it)) || told.contains(Store.key(it))) continue;
                if (!tv && !d.isAfter(today.plusDays(1))) d = here(c, it.optInt("id"), d);
                if (d.isAfter(today) && (best == null || d.isBefore(best))) { best = d; next = it.optString("title") + "|" + d; }
                if (!fresh(d, since, today) || !CineWidget.opt(c, "n_" + CH, true)) continue;
                boolean late = d.isBefore(today);
                Remind.queue(c, "pp" + Store.key(it), CH, it, (late ? "Ya salió" : "Hoy sale") + (tv ? " su serie nueva" : " su película nueva") + ": " + p.optString("title"), late ? today : d);
                told.add(Store.key(it));
            }
        }
        note(c, p.optInt("id"), next, told);
    }

    /** The day it opens in your country, or the first one anywhere. */
    private static LocalDate here(Context c, int id, LocalDate first) {
        try {
            JSONArray r = Tmdb.get(c, "/movie/" + id + "/release_dates").getJSONArray("results");
            for (int i = 0; i < r.length(); i++) if (Store.country(c).equals(r.getJSONObject(i).optString("iso_3166_1")))
                return LocalDate.parse(r.getJSONObject(i).getJSONArray("release_dates").getJSONObject(0).getString("release_date").substring(0, 10));
        } catch (Exception ignored) { }
        return first;
    }

    /** «Próxima: Dune: Parte tres · Viernes 18 de diciembre». */
    static String line(JSONObject p) {
        String n = p.optString("next");
        int k = n.lastIndexOf('|');
        return k < 0 ? "Te aviso cuando saque algo" : "Próximo: " + n.substring(0, k) + " · " + LibraryActivity.dayLabel(n.substring(k + 1));
    }
}
