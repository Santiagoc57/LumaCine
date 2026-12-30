package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What you tend to like, from your own scores: genres above or below your average, directors of what you scored high. */
final class Taste {
    final Map<Integer, Double> genre = new HashMap<>();
    final Set<String> directors = new HashSet<>();
    final List<String> loved = new ArrayList<>();

    /** Genres you chose at the start that still count. */
    final Set<Integer> fav = new HashSet<>();

    private static Taste last;
    static synchronized void reset() { last = null; }
    private static String stamp = "";

    /** How far from your average a genre is; with few titles it stays near zero. */
    static double weight(double sumDiff, int n) { return sumDiff / (n + 5); }

    /** From 1 with no scores to nothing with 40. */
    static double fade(int scored) { return Math.max(0, 1 - scored / 40.0); }

    static synchronized Taste of(Context c) {
        java.io.File f = Tmdb.ratedFile(c);
        String now = Profiles.scope(c) + "_" + f.length() + "_" + Store.s(c, "diary").length() + "_" + Store.s(c, "fav_genres");
        if (last != null && now.equals(stamp)) return last;
        Taste t = new Taste();
        List<JSONObject> l = Smart.saved(f);
        double sum = 0;
        int n = 0;
        for (JSONObject x : l) if (x.optDouble("mine", 0) > 0) { sum += x.optDouble("mine"); n++; }
        double mean = n == 0 ? 0 : sum / n;
        Map<Integer, double[]> g = new HashMap<>();
        for (JSONObject x : l) {
            double s = x.optDouble("mine", 0);
            if (s <= 0) continue;
            JSONArray a = x.optJSONArray("genres");
            for (int i = 0; a != null && i < a.length(); i++) { double[] v = g.computeIfAbsent(a.optInt(i), k -> new double[2]); v[0] += s - mean; v[1]++; }
            if (s >= 9 && t.loved.size() < 25) t.loved.add(x.optString("title"));
        }
        for (Map.Entry<Integer, double[]> e : g.entrySet()) t.genre.put(e.getKey(), weight(e.getValue()[0], (int) e.getValue()[1]));
        // what you said you like, while there are few scores to know it by
        for (String f0 : Store.s(c, "fav_genres").split(",")) if (!f0.isEmpty() && fade(n) > 0) { t.fav.add(Integer.parseInt(f0)); t.genre.merge(Integer.parseInt(f0), fade(n), Double::sum); }
        JSONArray d = Store.diary(c);
        for (int i = 0; i < d.length(); i++) if (d.optJSONObject(i).optDouble("score", 0) >= 8)
            for (String x : d.optJSONObject(i).optString("director").split(",\\s*")) if (!x.isEmpty()) t.directors.add(x);
        last = t;
        stamp = now;
        return t;
    }

    /** Around -2 to +2: how much it looks like what you score high. */
    double fit(JSONObject it) {
        JSONArray a = it.optJSONArray("genres");
        double s = 0;
        int n = 0;
        for (int i = 0; a != null && i < a.length(); i++) { Double w = genre.get(a.optInt(i)); if (w != null) { s += w; n++; } }
        return (n == 0 ? 0 : s / n) + (director(it).isEmpty() ? 0 : 0.8);
    }

    /** A director of it you've scored high, or empty. */
    String director(JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        if (d != null) for (String x : d.optString("director").split(",\\s*")) if (directors.contains(x)) return x;
        return "";
    }

    /** A short reason without AI. */
    String why(JSONObject it) {
        if (!director(it).isEmpty()) return "De " + director(it) + ", que ya calificaste alto";
        String best = "";
        double w = 0.1;
        boolean said = false;
        for (int i = 0; i < ListActivity.GID.length; i++) { Double x = genre.get(ListActivity.GID[i]); if (x != null && x > w && Pick.has(it, ListActivity.GID[i])) { w = x; best = ListActivity.GNAME[i]; said = fav.contains(ListActivity.GID[i]); } }
        return best.isEmpty() ? "" : (said ? "Te gusta: " : "Sueles calificar bien: ") + best.toLowerCase();
    }

    /** For the AI. */
    String summary() {
        List<String> up = new ArrayList<>(), down = new ArrayList<>();
        for (int i = 0; i < ListActivity.GID.length; i++) {
            Double w = genre.get(ListActivity.GID[i]);
            if (w == null) continue;
            if (w > 0.1) up.add(ListActivity.GNAME[i]);
            if (w < -0.2) down.add(ListActivity.GNAME[i]);
        }
        return (up.isEmpty() ? "" : "Géneros que califica mejor: " + String.join(", ", up) + ". ") + (down.isEmpty() ? "" : "Los que menos le gustan: " + String.join(", ", down) + ". ")
                + (directors.isEmpty() ? "" : "Directores que le gustan: " + String.join(", ", directors) + ". ") + (loved.isEmpty() ? "" : "Le encantaron: " + String.join("; ", loved) + ".");
    }

    // ---------- «esta no» ----------
    static Set<String> no(Context c) { Set<String> s = new LinkedHashSet<>(Arrays.asList(Store.s(c, "today_no").split(","))); s.remove(""); return s; }

    static void refuse(Context c, JSONObject it) { Set<String> s = no(c); s.add(Store.key(it)); Store.put(c, "home_built", ""); Store.put(c, "today_no", String.join(",", s)); }
}
