package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What the search shows while TMDB answers: the titles this phone already knows, best match first. */
final class Suggest {
    /** A title with its names ready to be compared. */
    static final class Known { final JSONObject it; final String name, orig; Known(JSONObject x) { it = x; name = plain(x.optString("title")); orig = plain(original(x)); } }

    static final Map<String, Known> ALL = new ConcurrentHashMap<>();
    /** The last answers, whole: going back a letter costs nothing. */
    static final Map<String, List<JSONObject>> ASKED = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, List<JSONObject>>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<JSONObject>> e) { return size() > 60; }
    });
    private static boolean loaded;
    static synchronized void reset() { loaded = false; ASKED.clear(); ALL.clear(); }

    static String original(JSONObject x) {
        String s = Tmdb.s(x, "orig");
        if (s.isEmpty()) s = Tmdb.s(x, "original");
        return s.isEmpty() ? Tmdb.s(x.optJSONObject("details"), "original") : s;
    }

    static void add(List<JSONObject> l) {
        for (JSONObject x : l) if (x.optInt("id") > 0 && !Tmdb.s(x, "title").isEmpty()) {
            String key = Store.key(x);
            Known previous = ALL.get(key);
            if (previous == null || previous.orig.isEmpty() && !original(x).isEmpty()) ALL.put(key, new Known(x));
        }
    }

    /** Your lists and every list and row kept on the phone. Takes a moment: not from the main thread. */
    static synchronized void load(Context c) {
        if (!Profiles.current(c) || loaded) return;
        loaded = true;
        add(Store.list(c));
        famous(c);
        java.io.File[] fs = Profiles.cache(c).listFiles((d, n) -> n.startsWith("sec_") && n.endsWith(".json"));
        if (fs == null) return;
        java.util.Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (java.io.File f : fs) {
            if (ALL.size() > 6000) return;
            try {
                JSONArray a = new JSONObject(Store.read(f)).optJSONArray("results");
                List<JSONObject> l = new ArrayList<>();
                for (int i = 0; a != null && i < a.length(); i++) {
                    JSONObject x = a.getJSONObject(i);
                    String t = Tmdb.s(x, "media_type");
                    if (t.isEmpty()) t = x.has("title") ? "movie" : x.has("first_air_date") ? "tv" : "";
                    if (t.equals("movie") || t.equals("tv")) l.add(Tmdb.item(t, x).put("orig", Tmdb.s(x, t.equals("movie") ? "original_title" : "original_name")));
                }
                add(l);
            } catch (Exception ignored) { }
        }
    }

    /** The best known films and series of all time (some 700), so any of them comes out even mistyped. Asked once a month. */
    private static void famous(Context c) {
        java.io.File f = new java.io.File(Profiles.cache(c), L.en ? "known_en.json" : "known_es.json");
        try { if (f.exists()) add(items(new JSONArray(Store.read(f)))); } catch (Exception ignored) { }
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 30 * 86400_000L || !App.online(c)) return;
        new Thread(() -> {
            JSONArray all = new JSONArray();
            for (int i = 0; i < 35; i++) {
                String t = i < 25 ? "movie" : "tv";
                try {
                    JSONArray a = Tmdb.get(c, "/discover/" + t + "?sort_by=vote_count.desc&page=" + (i < 25 ? i + 1 : i - 24)).getJSONArray("results");
                    for (int k = 0; k < a.length(); k++) all.put(Tmdb.item(t, a.getJSONObject(k)).put("orig", Tmdb.s(a.getJSONObject(k), t.equals("movie") ? "original_title" : "original_name")));
                } catch (Exception e) { return; }
            }
            add(items(all));
            try { Store.write(f, all.toString()); } catch (Exception ignored) { }
        }, "known").start();
    }

    private static List<JSONObject> items(JSONArray a) { List<JSONObject> l = new ArrayList<>(); for (int i = 0; i < a.length(); i++) l.add(a.optJSONObject(i)); return l; }

    /** «nolan»: someone whose work is much more seen than any title with that word. */
    static boolean surname(List<JSONObject> l, String q) {
        double p = 0, t = 0;
        for (JSONObject x : l) {
            String n = plain(x.optString("title"));
            double v = x.optDouble("votes", 0);
            if ("person".equals(x.optString("type"))) { if ((" " + n + " ").contains(" " + q + " ")) p = Math.max(p, v); }
            else if (n.equals(q) && v >= 500) return false;
            else if (tier(n, q) > 1) t = Math.max(t, v);
        }
        return q.length() > 3 && p >= 2000 && p > 5 * t;
    }

    /** Without accents, signs or the article in front: «The Batman» → «batman». */
    static String plain(String s) {
        String t = Pick.norm(s).replaceAll("[^\\p{L}\\p{N}]+", " ").trim(), u = t.replaceFirst("^(the|a|an|el|la|los|las|un|una) (?=.)", "");
        return u;
    }

    /** How well a name answers what's typed: 6 the same, 5 begins so, 4 a word of it does, 3 all the words are there, 1 with a slip of the finger, 0 no. */
    static int tier(String name, String q) {
        if (name.isEmpty() || q.isEmpty()) return 0;
        if (name.equals(q)) return 6;
        if (name.startsWith(q)) return 5;
        if ((" " + name).contains(" " + q)) return 4;
        if (q.length() > 3 && name.replace(" ", "").startsWith(q.replace(" ", ""))) return 4;
        String[] in = name.split(" ");
        int worst = 3;
        for (String w : q.split(" ")) {
            int best = 0;
            for (String x : in) if (x.startsWith(w)) { best = 3; break; } else if (slip(w, x)) best = 1;
            worst = Math.min(worst, best);
            if (worst == 0) return 0;
        }
        return worst;
    }

    /** One wrong, missing, extra or swapped letter (two in long words) in what's typed so far of that word. */
    static boolean slip(String w, String x) {
        if (w.length() < 4 || x.length() < w.length() - 1 || w.charAt(0) != x.charAt(0)) return false;
        int max = w.length() >= 8 ? 2 : 1;
        for (int n = Math.max(1, w.length() - 1); n <= Math.min(x.length(), w.length() + 1); n++) if (apart(w, x.substring(0, n)) <= max) return true;
        return false;
    }

    private static int apart(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) for (int j = 0; j <= b.length(); j++) {
            if (i == 0 || j == 0) { d[i][j] = i + j; continue; }
            d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
        }
        return d[a.length()][b.length()];
    }

    /** The match counts most; between two that match alike (or nearly), the best known. */
    static double score(int tier, double pop) { return tier + 1.6 * Math.log10(1 + Math.max(0, pop)); }

    /** A year is optional. Keep the literal reading too, e.g. "Wonder Woman 1984". */
    static final class Query {
        private static final java.util.regex.Pattern YEAR = java.util.regex.Pattern.compile(
                "^(.+?)(?:\\s*\\(((?:18|19|20)\\d{2})\\)|[\\s,–-]+((?:18|19|20)\\d{2}))$");
        final String full, title, year, terms, literal;
        Query(String raw) {
            full = raw.trim();
            java.util.regex.Matcher m = YEAR.matcher(full);
            boolean split = m.matches() && !plain(m.group(1)).isEmpty();
            title = split ? m.group(1).trim() : full;
            year = split ? m.group(2) == null ? m.group(3) : m.group(2) : "";
            terms = plain(title);
            literal = split ? plain(full) : terms;
        }
        boolean dated() { return !year.isEmpty(); }
        boolean literal(Known k) { return literal.equals(k.name) || literal.equals(k.orig); }
        boolean yearMatches(Known k) { return year.equals(k.it.optString("year")); }
        double rank(Known k, boolean remote) {
            if (dated() && literal(k)) return 200 + score(6, k.it.optDouble("pop", 5));
            if (dated() && !yearMatches(k)) return -1;
            int t = Math.max(tier(k.name, terms), tier(k.orig, terms));
            // A server match can also be an alternative language absent from the two display names.
            if (t == 0 && !remote) return -1;
            return (t == 6 ? 50 : 0) + score(t, k.it.optDouble("pop", 5));
        }
    }

    static List<JSONObject> now(String typed, int max) {
        Query q = new Query(typed);
        List<Object[]> l = new ArrayList<>();
        for (Known k : ALL.values()) {
            double s = q.rank(k, false);
            if (s >= 0) l.add(new Object[]{s, k.it});
        }
        return best(l, max);
    }

    static List<JSONObject> sort(List<JSONObject> in, String typed) {
        Query q = new Query(typed);
        List<Object[]> l = new ArrayList<>();
        for (JSONObject x : in) {
            double s = q.rank(new Known(x), true);
            if (s >= 0) l.add(new Object[]{s, x});
        }
        return best(l, in.size());
    }

    private static List<JSONObject> best(List<Object[]> l, int max) {
        l.sort((a, b) -> Double.compare((Double) b[0], (Double) a[0]));
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, l.size()); i++) out.add((JSONObject) l.get(i)[1]);
        return out;
    }
}
