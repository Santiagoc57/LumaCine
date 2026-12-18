package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.*;

/**
 * TMDB: login, the watchlist (Cinematics keeps its list in the user's TMDB account) and details.
 * https://developer.themoviedb.org — "This product uses the TMDB API but is not endorsed or certified by TMDB."
 */
final class Tmdb {
    static final String API = "https://api.themoviedb.org/3";
    static final String IMG = "https://image.tmdb.org/t/p/";

    static String s(JSONObject o, String k) { return o == null || o.isNull(k) ? "" : o.optString(k); }

    static String url(Context c, String path) {
        return API + path + (path.contains("?") ? "&" : "?") + "api_key=" + Store.s(c, "tmdb") + "&language=es-ES";
    }

    static JSONObject get(Context c, String path) throws Exception { return new JSONObject(Net.get(url(c, path))); }

    static String newToken(Context c) throws Exception { return get(c, "/authentication/token/new").getString("request_token"); }

    static void finishLogin(Context c, String token) throws Exception {
        JSONObject s = new JSONObject(Net.post(url(c, "/authentication/session/new"), new JSONObject().put("request_token", token).toString()));
        String sid = s.getString("session_id");
        JSONObject acc = get(c, "/account?session_id=" + sid);
        Store.put(c, "session", sid);
        Store.put(c, "account", String.valueOf(acc.getInt("id")));
        Store.put(c, "user", s(acc, "username"));
    }

    static boolean connected(Context c) { return !Store.s(c, "tmdb").isEmpty() && !Store.s(c, "session").isEmpty(); }

    /** Pulls movies and series from the TMDB watchlist, keeping details already fetched. */
    static int sync(Context c) throws Exception {
        String sid = Store.s(c, "session"), acc = Store.s(c, "account");
        Map<String, JSONObject> old = new HashMap<>();
        for (JSONObject o : Store.list(c)) old.put(Store.key(o), o);
        List<JSONObject> out = new ArrayList<>();
        for (String type : new String[]{"movie", "tv"}) {
            boolean movie = type.equals("movie");
            for (int page = 1; page <= 100; page++) {
                JSONObject r = get(c, "/account/" + acc + "/watchlist/" + (movie ? "movies" : "tv") + "?session_id=" + sid + "&sort_by=created_at.desc&page=" + page);
                JSONArray res = r.optJSONArray("results");
                if (res == null) break;
                for (int i = 0; i < res.length(); i++) {
                    JSONObject x = res.getJSONObject(i);
                    JSONObject o = new JSONObject();
                    o.put("type", type).put("id", x.getInt("id"));
                    o.put("title", s(x, movie ? "title" : "name"));
                    String d = s(x, movie ? "release_date" : "first_air_date");
                    o.put("year", d.length() >= 4 ? d.substring(0, 4) : "");
                    o.put("overview", s(x, "overview"));
                    o.put("poster", s(x, "poster_path"));
                    o.put("backdrop", s(x, "backdrop_path"));
                    JSONArray g = x.optJSONArray("genre_ids");
                    o.put("genres", g == null ? new JSONArray() : g);
                    o.put("tmdbVote", x.optDouble("vote_average", 0));
                    JSONObject prev = old.get(Store.key(o));
                    if (prev != null) for (String k : new String[]{"details", "ratings", "fa", "why"}) if (prev.has(k)) o.put(k, prev.get(k));
                    out.add(o);
                }
                if (page >= r.optInt("total_pages", 1)) break;
            }
        }
        Store.saveList(c, out);
        Store.put(c, "synced", String.valueOf(System.currentTimeMillis()));
        return out.size();
    }

    static boolean stale(Context c) {
        try { return System.currentTimeMillis() - Long.parseLong(Store.s(c, "synced", "0")) > 6 * 3600_000L; } catch (Exception e) { return true; }
    }

    /** Runtime, director, cast, IMDb id and where to watch it, fetched once per title. */
    static void details(Context c, JSONObject it) throws Exception {
        if (it.has("details")) return;
        String type = it.getString("type");
        boolean movie = type.equals("movie");
        JSONObject d = get(c, "/" + type + "/" + it.getInt("id") + "?append_to_response=credits,watch/providers,external_ids");
        JSONObject out = new JSONObject();
        int rt = movie ? d.optInt("runtime", 0) : 0;
        if (!movie) { JSONArray e = d.optJSONArray("episode_run_time"); if (e != null && e.length() > 0) rt = e.optInt(0); }
        out.put("runtime", rt);
        if (!movie) out.put("seasons", d.optInt("number_of_seasons", 0));
        JSONArray gn = new JSONArray();
        JSONArray g = d.optJSONArray("genres");
        if (g != null) for (int i = 0; i < g.length(); i++) gn.put(g.getJSONObject(i).optString("name"));
        out.put("genreNames", gn);
        StringBuilder dir = new StringBuilder();
        JSONObject cr = d.optJSONObject("credits");
        if (movie) {
            JSONArray crew = cr == null ? null : cr.optJSONArray("crew");
            if (crew != null) for (int i = 0; i < crew.length(); i++) {
                JSONObject p = crew.getJSONObject(i);
                if ("Director".equals(p.optString("job"))) { if (dir.length() > 0) dir.append(", "); dir.append(p.optString("name")); }
            }
        } else {
            JSONArray cb = d.optJSONArray("created_by");
            if (cb != null) for (int i = 0; i < cb.length(); i++) { if (dir.length() > 0) dir.append(", "); dir.append(cb.getJSONObject(i).optString("name")); }
        }
        out.put("director", dir.toString());
        JSONArray cast = new JSONArray();
        JSONArray ca = cr == null ? null : cr.optJSONArray("cast");
        if (ca != null) for (int i = 0; i < Math.min(4, ca.length()); i++) cast.put(ca.getJSONObject(i).optString("name"));
        out.put("cast", cast);
        String imdb = s(d.optJSONObject("external_ids"), "imdb_id");
        if (imdb.isEmpty()) imdb = s(d, "imdb_id");
        out.put("imdb", imdb);
        out.put("original", s(d, movie ? "original_title" : "original_name"));
        JSONArray prov = new JSONArray();
        JSONObject wp = d.optJSONObject("watch/providers");
        JSONObject res = wp == null ? null : wp.optJSONObject("results");
        JSONObject cc = res == null ? null : res.optJSONObject(Store.s(c, "country", "CO").toUpperCase(Locale.ROOT));
        if (cc != null) { addProv(prov, cc.optJSONArray("flatrate"), "incluida"); addProv(prov, cc.optJSONArray("rent"), "alquiler"); addProv(prov, cc.optJSONArray("buy"), "compra"); }
        out.put("providers", prov);
        it.put("details", out);
        if (it.optString("overview").isEmpty()) it.put("overview", s(d, "overview"));
        if (it.optString("backdrop").isEmpty()) it.put("backdrop", s(d, "backdrop_path"));
    }

    private static void addProv(JSONArray out, JSONArray a, String kind) throws JSONException {
        if (a == null) return;
        outer:
        for (int i = 0; i < a.length(); i++) {
            String n = a.getJSONObject(i).optString("provider_name");
            for (int j = 0; j < out.length(); j++) if (out.getJSONObject(j).optString("name").equals(n)) continue outer;
            out.put(new JSONObject().put("name", n).put("kind", kind));
        }
    }
}
