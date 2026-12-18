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

    /** Sources that feed the recommendations: "w" = watchlist, otherwise TMDB list ids. Default: the watchlist. */
    static List<String> sources(Context c) {
        List<String> out = new ArrayList<>();
        for (String x : Store.s(c, "sources", "w").split(",")) if (!x.trim().isEmpty()) out.add(x.trim());
        return out;
    }

    static Set<String> seen(Context c) { return new HashSet<>(Arrays.asList(Store.s(c, "seen").split(","))); }

    /** The user's own TMDB lists, as [{id,name,count}], saved for the settings and the chips. */
    static JSONArray lists(Context c) throws Exception {
        String sid = Store.s(c, "session"), acc = Store.s(c, "account");
        JSONArray out = new JSONArray();
        for (int page = 1; page <= 20; page++) {
            JSONObject r = get(c, "/account/" + acc + "/lists?session_id=" + sid + "&page=" + page);
            JSONArray res = r.optJSONArray("results");
            if (res == null) break;
            for (int i = 0; i < res.length(); i++) {
                JSONObject x = res.getJSONObject(i);
                out.put(new JSONObject().put("id", String.valueOf(x.opt("id"))).put("name", s(x, "name")).put("count", x.optInt("item_count")));
            }
            if (page >= r.optInt("total_pages", 1)) break;
        }
        Store.put(c, "lists_json", out.toString());
        return out;
    }

    static String listName(Context c, String id) {
        if ("w".equals(id)) return "Watchlist";
        try {
            JSONArray a = new JSONArray(Store.s(c, "lists_json", "[]"));
            for (int i = 0; i < a.length(); i++) if (id.equals(a.getJSONObject(i).optString("id"))) return a.getJSONObject(i).optString("name");
        } catch (Exception ignored) { }
        return "Lista";
    }

    private static JSONObject item(String type, JSONObject x) throws JSONException {
        boolean movie = type.equals("movie");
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
        return o;
    }

    private static void add(Map<String, JSONObject> out, Map<String, JSONObject> old, Set<String> seen, JSONObject o, String src) throws JSONException {
        String k = Store.key(o);
        if (seen.contains(k)) return;
        JSONObject cur = out.get(k);
        if (cur == null) {
            cur = o;
            cur.put("lists", new JSONArray());
            JSONObject prev = old.get(k);
            if (prev != null) for (String f : new String[]{"details", "ratings", "fa", "why"}) if (prev.has(f)) cur.put(f, prev.get(f));
            out.put(k, cur);
        }
        cur.getJSONArray("lists").put(src);
    }

    /** Pulls every chosen source (watchlist and/or lists), merges them without repeats and leaves out what you marked as seen. */
    static int sync(Context c) throws Exception {
        String sid = Store.s(c, "session"), acc = Store.s(c, "account");
        Map<String, JSONObject> old = new HashMap<>();
        for (JSONObject o : Store.list(c)) old.put(Store.key(o), o);
        Set<String> seen = seen(c);
        Map<String, JSONObject> out = new LinkedHashMap<>();
        try { lists(c); } catch (Exception ignored) { }
        for (String src : sources(c)) {
            if (src.equals(Store.s(c, "seen_list"))) continue;
            if (src.equals("w")) {
                for (String type : new String[]{"movie", "tv"}) {
                    for (int page = 1; page <= 100; page++) {
                        JSONObject r = get(c, "/account/" + acc + "/watchlist/" + (type.equals("movie") ? "movies" : "tv") + "?session_id=" + sid + "&sort_by=created_at.desc&page=" + page);
                        JSONArray res = r.optJSONArray("results");
                        if (res == null) break;
                        for (int i = 0; i < res.length(); i++) add(out, old, seen, item(type, res.getJSONObject(i)), src);
                        if (page >= r.optInt("total_pages", 1)) break;
                    }
                }
            } else {
                for (int page = 1; page <= 100; page++) {
                    JSONObject r = get(c, "/list/" + src + "?session_id=" + sid + "&page=" + page);
                    JSONArray res = r.optJSONArray("items");
                    if (res == null) break;
                    for (int i = 0; i < res.length(); i++) {
                        JSONObject x = res.getJSONObject(i);
                        String type = "tv".equals(s(x, "media_type")) ? "tv" : "movie";
                        add(out, old, seen, item(type, x), src);
                    }
                    if (page >= r.optInt("total_pages", 1)) break;
                }
            }
        }
        Store.saveList(c, new ArrayList<>(out.values()));
        Store.put(c, "synced", String.valueOf(System.currentTimeMillis()));
        return out.size();
    }

    /**
     * "Ya la vi": rates it on TMDB (Cinematics shows the same rating), adds it to the chosen "seen" list,
     * takes it out of the watchlist / lists it came from, and never recommends it again.
     * TMDB's v3 lists only hold movies, so a series is rated and removed from the watchlist only.
     */
    static String markSeen(Context c, JSONObject it, int score) {
        String sid = Store.s(c, "session"), acc = Store.s(c, "account"), type = it.optString("type");
        int id = it.optInt("id");
        StringBuilder problems = new StringBuilder();
        try {
            if (score > 0) Net.post(url(c, "/" + type + "/" + id + "/rating?session_id=" + sid), new JSONObject().put("value", score).toString());
        } catch (Exception e) { problems.append(" calificación"); }
        String seenList = Store.s(c, "seen_list");
        if (!seenList.isEmpty() && type.equals("movie")) {
            try { Net.post(url(c, "/list/" + seenList + "/add_item?session_id=" + sid), new JSONObject().put("media_id", id).toString()); }
            catch (Exception e) { if (!String.valueOf(e.getMessage()).contains("403")) problems.append(" lista de vistas"); }
        }
        JSONArray ls = it.optJSONArray("lists");
        if (ls != null) for (int i = 0; i < ls.length(); i++) {
            String l = ls.optString(i);
            try {
                if (l.equals("w")) Net.post(url(c, "/account/" + acc + "/watchlist?session_id=" + sid),
                        new JSONObject().put("media_type", type).put("media_id", id).put("watchlist", false).toString());
                else if (type.equals("movie") && !l.equals(seenList)) Net.post(url(c, "/list/" + l + "/remove_item?session_id=" + sid),
                        new JSONObject().put("media_id", id).toString());
            } catch (Exception e) { problems.append(" quitar de ").append(listName(c, l)); }
        }
        Set<String> seen = seen(c);
        seen.add(Store.key(it));
        seen.remove("");
        Store.put(c, "seen", android.text.TextUtils.join(",", seen));
        List<JSONObject> l = Store.list(c);
        List<JSONObject> keep = new ArrayList<>();
        for (JSONObject o : l) if (!Store.key(o).equals(Store.key(it))) keep.add(o);
        Store.saveList(c, keep);
        if (Store.key(it).equals(Store.s(c, "current"))) Store.put(c, "current", "");
        return problems.toString().trim();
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
