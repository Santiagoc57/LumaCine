package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;

/** IMDb, Rotten Tomatoes and Metascore from OMDb; FilmAffinity read from its page, one title at a time, cached a week. */
final class Ratings {
    static final long WEEK = 7L * 86400_000L;

    static final long MONTH = 30L * 86400_000L;
    static final String FA_HOST = "filmaffinity-data-api.p.rapidapi.com";

    static void fill(Context c, JSONObject it) { fill(c, it, true); }

    /** withFa=false for the widget: FilmAffinity (RapidAPI) has a small quota, so it's only asked when you open a title. */
    static void fill(Context c, JSONObject it, boolean withFa) {
        omdb(c, it);
        if (withFa) filmaffinity(c, it);
    }

    static void omdb(Context c, JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        String key = Store.s(c, "omdb");
        JSONObject old = it.optJSONObject("ratings");
        boolean stale = old != null && System.currentTimeMillis() - it.optLong("ratingsAt") > (old.has("imdb") ? MONTH : WEEK);
        if ((old != null && old.length() > 0 && !stale) || (old != null && old.length() == 0 && System.currentTimeMillis() - it.optLong("ratingsAt") < 7 * 86400_000L) || d == null || key.isEmpty() || d.optString("imdb").isEmpty()) return;
        try {
            JSONObject r = new JSONObject(Net.get("https://www.omdbapi.com/?i=" + d.optString("imdb") + "&apikey=" + Net.enc(key)));
            JSONObject out = new JSONObject();
            JSONArray a = r.optJSONArray("Ratings");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                String src = x.optString("Source"), v = x.optString("Value");
                if (src.startsWith("Internet")) out.put("imdb", v.replace("/10", ""));
                else if (src.startsWith("Rotten")) out.put("rt", v);
                else if (src.startsWith("Metacritic")) out.put("meta", v.replace("/100", ""));
            }
            if (out.length() == 0 && !r.optString("imdbRating").isEmpty() && !"N/A".equals(r.optString("imdbRating")))
                out.put("imdb", r.optString("imdbRating"));
            it.put("ratings", out).put("ratingsAt", System.currentTimeMillis());
        } catch (Exception ignored) { }
    }

    static boolean hasVote(JSONObject it) {
        return !it.isNull("tmdbVote") && it.optDouble("tmdbVote", -1) >= 0
                && (it.has("tmdbVotes") ? it.optInt("tmdbVotes") > 0 : it.optDouble("tmdbVote", 0) > 0);
    }

    static String tmdbUrl(JSONObject it) {
        return "https://www.themoviedb.org/" + (Pick.tv(it) ? "tv" : "movie") + "/" + it.optInt("id");
    }

    static boolean trusted(JSONObject fa) {
        if (fa == null || fa.optInt("match") != 2) return false;
        long age = System.currentTimeMillis() - fa.optLong("t");
        return age >= 0 && age < (Tmdb.s(fa, "v").isEmpty() ? 2 * WEEK : MONTH);
    }

    static String searchUrl(JSONObject it) {
        JSONObject fa = it.optJSONObject("fa");
        if (trusted(fa) && fa.optString("url").matches("https://(www[.])?filmaffinity[.]com/[a-z]{2}/film[0-9]+[.]html")) return fa.optString("url");
        return "https://www.filmaffinity.com/es/search.php?stype=title&stext=" + Net.enc(it.optString("title") + " " + it.optString("year"));
    }

    /**
     * FilmAffinity blocks direct reads, so the rating comes from the "FilmAffinity Data API" on RapidAPI
     * (free plan: 200 requests a month). One search per title, cached 30 days, only for titles you open or the widget shows.
     */
    /** Reuse only identity-checked results within their validity window. */
    static synchronized JSONObject faCache(Context c) {
        try { return new JSONObject(Store.read(new java.io.File(c.getFilesDir(), "fa_cache.json"))); } catch (Exception e) { return new JSONObject(); }
    }

    static synchronized void faRemember(Context c, String key, JSONObject fa) {
        try { JSONObject m = faCache(c); m.put(key, fa); Store.write(new java.io.File(c.getFilesDir(), "fa_cache.json"), m.toString()); } catch (Exception ignored) { }
    }

    /** Fills FilmAffinity for a few titles of your lists at a time (background job), without going over the free quota. */
    static void trickle(Context c, int n) {
        if (Store.s(c, "rapid").isEmpty()) return;
        JSONObject cache = faCache(c);
        int done = 0;
        for (JSONObject it : Store.list(c)) {
            if (done >= n) break;
            if (trusted(cache.optJSONObject(Store.key(it)))) continue;
            JSONObject fa = it.optJSONObject("fa");
            if (trusted(fa)) { faRemember(c, Store.key(it), fa); continue; }
            long pause = 0;
            try { pause = Long.parseLong(Store.s(c, "fa_pause", "0")); } catch (Exception ignored) { }
            if (System.currentTimeMillis() < pause) return;
            filmaffinity(c, it);
            done++;
            if (it.has("fa")) Store.saveItem(c, it);
        }
    }

    static void filmaffinity(Context c, JSONObject it) {
        JSONObject fa = it.optJSONObject("fa");
        JSONObject known = faCache(c).optJSONObject(Store.key(it));
        if (trusted(known)) {
            try { it.put("fa", known); } catch (Exception ignored) { }
            return;
        }
        if (trusted(fa)) { faRemember(c, Store.key(it), fa); return; }
        it.remove("fa");
        String key = Store.s(c, "rapid");
        if (key.isEmpty()) return;
        long pause = 0;
        try { pause = Long.parseLong(Store.s(c, "fa_pause", "0")); } catch (Exception ignored) { }
        if (System.currentTimeMillis() < pause) return;
        try {
            JSONObject best = search(key, it.optString("title"), it);
            JSONObject d = it.optJSONObject("details");
            String orig = d == null ? "" : d.optString("original");
            if (best == null && !orig.isEmpty() && !orig.equalsIgnoreCase(it.optString("title"))) best = search(key, orig, it);
            if (best == WARMING) return;
            JSONObject out = new JSONObject().put("match", 2).put("src", "rapid").put("t", System.currentTimeMillis()).put("v", "").put("url", "");
            if (best != null) {
                String v = best.isNull("rating") ? "" : best.optString("rating");
                if (v.replace(",", ".").matches("(?:[0-9](?:[.][0-9]+)?|10(?:[.]0+)?)"))
                    out.put("v", v).put("url", Tmdb.s(best, "fa_url"));
            }
            it.put("fa", out);
            faRemember(c, Store.key(it), out);
            Store.put(c, "fa_err", best == null ? "sin resultado: " + it.optString("title") : "");
        } catch (Exception e) {
            if (String.valueOf(e.getMessage()).contains("429")) Store.put(c, "fa_pause", String.valueOf(System.currentTimeMillis() + 24 * 3600_000L));
            Store.put(c, "fa_err", String.valueOf(e.getMessage()).replaceAll("(?i)key[^,]*", "key")); }
    }

    static final JSONObject WARMING = new JSONObject();

    private static JSONObject search(String key, String q, JSONObject it) throws Exception {
        JSONObject r = new JSONObject(Net.get("https://" + FA_HOST + "/v1/search?lang=es&cache_bd=true&search=" + Net.enc(q),
                "X-RapidAPI-Key", key, "X-RapidAPI-Host", FA_HOST));
        if (r.optBoolean("warming")) return WARMING;
        JSONArray res = r.optJSONArray("results");
        return match(res, it);
    }

    /** An ambiguous year or incompatible title is not a match, even for a single candidate. */
    static JSONObject match(JSONArray results, JSONObject it) {
        String year = Tmdb.s(it, "year");
        if (results == null || !year.matches("[0-9]{4}")) return null;
        String display = Suggest.plain(it.optString("title")), original = Suggest.plain(Suggest.original(it));
        JSONObject found = null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject x = results.optJSONObject(i);
            if (x == null || !Tmdb.s(x, "year").matches(year + "(?:[^0-9].*)?")) continue;
            String name = Suggest.plain(Tmdb.s(x, "title"));
            if (name.isEmpty() || !(name.equals(display) || name.equals(original))) continue;
            String kind = Pick.norm(Tmdb.s(x, "type"));
            if (!kind.isEmpty() && !(Pick.tv(it) ? kind.matches("tv|serie.*|tv series|show") : kind.matches("movie|film|pelicula"))) continue;
            if (found != null) return null;
            found = x;
        }
        return found;
    }
}
