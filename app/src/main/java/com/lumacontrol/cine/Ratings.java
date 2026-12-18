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
        boolean stale = old != null && !old.has("imdb") && System.currentTimeMillis() - it.optLong("ratingsAt") > 7 * 86400_000L;
        if ((old != null && old.length() > 0 && !stale) || (old != null && old.length() == 0 && System.currentTimeMillis() - it.optLong("ratingsAt") < 7 * 86400_000L) || d == null || key.isEmpty() || d.optString("imdb").isEmpty()) return;
        try {
            JSONObject r = new JSONObject(Net.get("https://www.omdbapi.com/?i=" + d.optString("imdb") + "&apikey=" + Net.enc(key)));
            JSONObject out = new JSONObject();
            JSONArray a = r.optJSONArray("Ratings");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                String src = x.optString("Source"), v = x.optString("Value");
                if (src.startsWith("Internet")) out.put("imdb", v.replace("/10", "").replace('.', ','));
                else if (src.startsWith("Rotten")) out.put("rt", v);
                else if (src.startsWith("Metacritic")) out.put("meta", v.replace("/100", ""));
            }
            if (out.length() == 0 && !r.optString("imdbRating").isEmpty() && !"N/A".equals(r.optString("imdbRating")))
                out.put("imdb", r.optString("imdbRating").replace('.', ','));
            it.put("ratings", out).put("ratingsAt", System.currentTimeMillis());
        } catch (Exception ignored) { }
    }

    static String searchUrl(JSONObject it) {
        JSONObject fa = it.optJSONObject("fa");
        if (fa != null && !fa.optString("url").isEmpty() && !fa.optString("url").contains("search.php")) return fa.optString("url");
        return "https://www.filmaffinity.com/es/search.php?stype=title&stext=" + Net.enc(it.optString("title") + " " + it.optString("year"));
    }

    /**
     * FilmAffinity blocks direct reads, so the rating comes from the "FilmAffinity Data API" on RapidAPI
     * (free plan: 200 requests a month). One search per title, cached 30 days, only for titles you open or the widget shows.
     */
    /** Every FilmAffinity answer, kept for good on the phone (the score barely moves): the quota goes only to titles never asked. */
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
            if (cache.has(Store.key(it))) continue;
            JSONObject fa = it.optJSONObject("fa");
            if (fa != null && !fa.optString("v").isEmpty()) { faRemember(c, Store.key(it), fa); continue; }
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
        // found once: for good; not found: ask again after 2 weeks
        if (known != null && (!known.optString("v").isEmpty() || System.currentTimeMillis() - known.optLong("t") < 14 * 86400_000L)) {
            try { it.put("fa", known); } catch (Exception ignored) { }
            return;
        }
        if (fa != null && "rapid".equals(fa.optString("src")) && (!fa.optString("v").isEmpty() || System.currentTimeMillis() - fa.optLong("t") < 14 * 86400_000L)) { faRemember(c, Store.key(it), fa); return; }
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
            JSONObject out = new JSONObject().put("src", "rapid").put("t", System.currentTimeMillis()).put("v", "").put("url", "");
            if (best != null) {
                String v = best.isNull("rating") ? "" : best.optString("rating");
                out.put("v", v.replace('.', ',')).put("url", best.isNull("fa_url") ? "" : best.optString("fa_url"));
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
        if (res == null || res.length() == 0) return null;
        int year = 0;
        try { year = Integer.parseInt(it.optString("year")); } catch (Exception ignored) { }
        String want = Pick.norm(q);
        JSONObject best = null;
        int bs = -1;
        for (int i = 0; i < res.length(); i++) {
            JSONObject x = res.getJSONObject(i);
            int s = 0, y = 0;
            try { y = Integer.parseInt(x.optString("year").replaceAll("[^0-9]", "").substring(0, 4)); } catch (Exception ignored) { }
            if (year > 0 && y == year) s += 4; else if (year > 0 && Math.abs(y - year) == 1) s += 2;
            if (Pick.norm(x.optString("title")).equals(want)) s += 3;
            if (s > bs) { bs = s; best = x; }
        }
        return bs >= 3 || res.length() == 1 ? best : null;
    }
}
