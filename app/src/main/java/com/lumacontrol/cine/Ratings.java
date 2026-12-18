package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** IMDb, Rotten Tomatoes and Metascore from OMDb; FilmAffinity read from its page, one title at a time, cached a week. */
final class Ratings {
    static final long WEEK = 7L * 86400_000L;

    static void fill(Context c, JSONObject it) {
        omdb(c, it);
        filmaffinity(it);
    }

    static void omdb(Context c, JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        String key = Store.s(c, "omdb");
        if (it.has("ratings") || d == null || key.isEmpty() || d.optString("imdb").isEmpty()) return;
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
            it.put("ratings", out);
        } catch (Exception ignored) { }
    }

    static String searchUrl(JSONObject it) {
        return "https://www.filmaffinity.com/es/search.php?stype=title&stext=" + Net.enc(it.optString("title") + " " + it.optString("year"));
    }

    static void filmaffinity(JSONObject it) {
        JSONObject fa = it.optJSONObject("fa");
        if (fa != null && System.currentTimeMillis() - fa.optLong("t") < WEEK) return;
        JSONObject out = new JSONObject();
        try {
            String search = searchUrl(it);
            out.put("url", search).put("t", System.currentTimeMillis()).put("v", "");
            String html = Net.get(search);
            String v = rating(html);
            if (v == null) {
                Matcher m = Pattern.compile("/es/film(\\d+)\\.html").matcher(html);
                if (m.find()) {
                    String u = "https://www.filmaffinity.com/es/film" + m.group(1) + ".html";
                    out.put("url", u);
                    v = rating(Net.get(u));
                }
            }
            if (v != null) out.put("v", v.replace('.', ','));
        } catch (Exception ignored) { }
        try { it.put("fa", out); } catch (Exception ignored) { }
    }

    static String rating(String html) {
        Matcher m = Pattern.compile("id=\"movie-rat-avg\"[^>]*content=\"([0-9]+[.,]?[0-9]*)\"").matcher(html);
        if (m.find()) return m.group(1);
        m = Pattern.compile("id=\"movie-rat-avg\"[^>]*>\\s*([0-9]+[.,][0-9])").matcher(html);
        return m.find() ? m.group(1) : null;
    }
}
