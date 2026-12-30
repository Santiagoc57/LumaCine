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

    static boolean managed(Context c) {
        return !BuildConfig.CATALOG_ORIGIN.isEmpty() && Store.s(c, "tmdb").isEmpty();
    }

    static boolean available(Context c) { return managed(c) || !Store.s(c, "tmdb").isEmpty(); }

    static String url(Context c, String path) {
        return route(path, Store.s(c, "tmdb"), L.en ? "en-US" : "es-ES");
    }

    static String route(String path, String personal, String language) {
        String sep = path.contains("?") ? "&" : "?";
        if (personal.isEmpty()) return Net.CATALOG + path + sep + "language=" + language;
        return API + path + sep + "api_key=" + Net.enc(personal) + "&language=" + language;
    }

    static JSONObject get(Context c, String path) throws Exception { return new JSONObject(Net.get(url(c, path))); }

    static String newToken(Context c) throws Exception { return get(c, "/authentication/token/new").getString("request_token"); }

    static void finishLogin(Context c, String token) throws Exception {
        JSONObject s = new JSONObject(Net.post(url(c, "/authentication/session/new"), new JSONObject().put("request_token", token).toString()));
        String sid = s.getString("session_id");
        JSONObject acc = get(c, "/account?session_id=" + sid);
        Profiles.login(c, String.valueOf(acc.getInt("id")), s(acc, "username"), sid, token);
        Cloud.start(c);
        CineWidget.refresh(c);
    }

    static boolean connected(Context c) { return available(c) && !Store.s(c, "session").isEmpty() && Store.s(c, "account").matches("[0-9]+"); }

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

    static JSONObject item(String type, JSONObject x) throws JSONException {
        boolean movie = type.equals("movie");
        JSONObject o = new JSONObject();
        o.put("type", type).put("id", x.getInt("id"));
        String original = s(x, movie ? "original_title" : "original_name");
        String display = s(x, movie ? "title" : "name");
        o.put("title", display.isEmpty() ? original : display);
        if (!original.isEmpty()) o.put("orig", original);
        String d = s(x, movie ? "release_date" : "first_air_date");
        o.put("year", d.length() >= 4 ? d.substring(0, 4) : "");
        o.put("date", d);
        o.put("overview", s(x, "overview"));
        o.put("poster", s(x, "poster_path"));
        o.put("backdrop", s(x, "backdrop_path"));
        JSONArray g = x.optJSONArray("genre_ids");
        o.put("genres", g == null ? new JSONArray() : g);
        if (!x.isNull("vote_average")) o.put("tmdbVote", x.optDouble("vote_average", 0));
        if (!x.isNull("vote_count")) o.put("tmdbVotes", x.optInt("vote_count"));
        if (x.has("popularity")) o.put("pop", x.optDouble("popularity", 0));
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
    static int sync(Context context) throws Exception {
        Context c = Profiles.capture(context);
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
                    for (int page = 1; page <= 500; page++) {
                        JSONObject r = get(c, "/account/" + acc + "/watchlist/" + (type.equals("movie") ? "movies" : "tv") + "?session_id=" + sid + "&sort_by=created_at.desc&page=" + page);
                        JSONArray res = r.optJSONArray("results");
                        if (res == null) break;
                        for (int i = 0; i < res.length(); i++) add(out, old, seen, item(type, res.getJSONObject(i)), src);
                        if (page >= r.optInt("total_pages", 1)) break;
                    }
                }
            } else {
                for (int page = 1; page <= 500; page++) {
                    JSONObject r = get(c, "/list/" + src + "?session_id=" + sid + "&page=" + page);
                    JSONArray res = r.optJSONArray("items");
                    if (res == null) break;
                    for (int i = 0; i < res.length(); i++) {
                        JSONObject x = res.getJSONObject(i);
                        String type = "tv".equals(s(x, "media_type")) ? "tv" : "movie";
                        add(out, old, seen, item(type, x), src);
                    }
                    if (page >= listPages(r)) break;
                }
            }
        }
        if (!Profiles.current(c) || !sid.equals(Store.s(c, "session"))) throw new java.io.IOException();
        Store.saveList(c, new ArrayList<>(out.values()));
        Store.put(c, "synced", String.valueOf(System.currentTimeMillis()));
        return out.size();
    }

    private static final Object EDIT = new Object();

    /** Only the chosen seen list and Watchlist are writable here. Other sources stay intact. */
    static String markSeen(Context c, JSONObject it, double score) {
        synchronized (EDIT) { return recordSeen(c, it, score, null); }
    }

    static String importSeen(Context c, JSONObject it, double score, String watched) {
        synchronized (EDIT) { return recordSeen(c, it, score, watched); }
    }

    // null means the user just watched it. Empty means an imported title without a known date.
    private static String recordSeen(Context c, JSONObject it, double score, String watched) {
        if (!Profiles.current(c)) return "Sesión cerrada";
        String sid = Store.s(c, "session"), type = it.optString("type"), key = Store.key(it);
        StringBuilder problems = new StringBuilder();
        JSONObject known = Store.find(c, key);
        boolean editing = Ui.seen(it) && !Ui.again(c, it);
        JSONArray origins = known == null ? null : known.optJSONArray("lists");
        boolean watch = Ui.WATCH.contains(key);
        for (int i = 0; origins != null && i < origins.length(); i++) watch |= "w".equals(origins.optString(i));
        if (score > 0) try {
            Net.post(url(c, "/" + type + "/" + it.optInt("id") + "/rating?session_id=" + sid), new JSONObject().put("value", score).toString());
            if (!Profiles.current(c)) return "Sesión cerrada";
            Ui.MINE.put(key, score);
            Store.put(c, "cache_mine", new JSONObject(new HashMap<>(Ui.MINE)).toString());
            it.put("mine", score);
            ratedChanged(c);
        } catch (Exception e) { problems.append(" calificación"); score = 0; }
        if (watched != null && problems.length() > 0) return problems.toString().trim();
        if (editing) {
            if (watched != null) Store.logSeen(c, it, score, watched);
            else if (score > 0) Store.updateDiaryScore(c, key, score);
            Ui.touched();
            return problems.toString().trim();
        }
        JSONObject undo = new JSONObject();
        try {
            undo.put("local", known != null).put("origins", origins).put("date", watched == null ? java.time.LocalDate.now().toString() : watched).put("seenList", "");
            String target = seenList(c, type);
            if (!target.isEmpty()) {
                addToList(c, target, it);
                undo.put("seenList", target);
            }
        } catch (Exception e) { problems.append(" lista de vistas"); }
        if (watch) try {
            watchlist(c, it, false);
            undo.put("watch", true);
        } catch (Exception e) { problems.append(" quitar de Watchlist"); }
        if (!Profiles.current(c)) return "Sesión cerrada";
        Store.put(c, "undo_seen_" + key, undo.toString());
        Ui.SEEN.add(key);
        Store.put(c, "cache_seen", String.join(",", Ui.SEEN));
        if (watched == null) Store.logSeen(c, it, score);
        else Store.logSeen(c, it, score, watched);
        Set<String> seen = seen(c);
        seen.add(key);
        seen.remove("");
        Store.put(c, "seen", String.join(",", seen));
        Store.pending(c, it, false, null);
        if (key.equals(Store.s(c, "current"))) Store.put(c, "current", "");
        Store.put(c, "home_built", "");
        Ui.touched();
        return problems.toString().trim();
    }

    /** Your «Películas vistas» / «Series vistas» list: the one chosen in Ajustes, else by its name; empty if there's none. */
    static String seenList(Context c, String type) throws Exception {
        boolean movie = "movie".equals(type);
        String pref = movie ? "seen_list" : "seen_list_tv", id = Store.s(c, pref);
        if (id.equals("-")) return "";
        if (!id.isEmpty()) return id;
        JSONArray a = new JSONArray(Store.s(c, "lists_json", "[]"));
        // your list may have either name, whatever the language of the app
        String what = movie ? "(peliculas|movies)" : "(series|shows)", seen = ".*(" + what + " (vistas|watched)|watched " + what + ").*";
        for (int i = 0; i < a.length(); i++) {
            JSONObject l = a.getJSONObject(i);
            String n = Pick.norm(l.optString("name")), own = Pick.norm(Store.s(c, "lname_" + l.optString("id")));
            if (n.matches(seen) || own.matches(seen)) { id = l.optString("id"); break; }
        }
        if (!id.isEmpty()) Store.put(c, pref, id);
        return id;
    }

    static void unrate(Context c, JSONObject it) throws Exception {
        Net.req("DELETE", url(c, "/" + it.optString("type") + "/" + it.optInt("id") + "/rating?session_id=" + Store.s(c, "session")), null);
        if (!Profiles.current(c)) return;
        Ui.MINE.remove(Store.key(it));
        Store.put(c, "cache_mine", new JSONObject(new HashMap<>(Ui.MINE)).toString());
        Store.put(c, "cache_seen", String.join(",", Ui.SEEN));
        Store.updateDiaryScore(c, Store.key(it), 0);
        it.remove("mine");
        ratedChanged(c);
        Ui.touched();
    }

    /** TMDB answers with an error even when it did delete the list, so it's checked by asking for the list again. */
    static void deleteList(Context c, String id) throws Exception {
        if (V4.on(c)) V4.delete(c, id);
        else try { Net.req("DELETE", url(c, "/list/" + id + "?session_id=" + Store.s(c, "session")), null); }
        catch (java.io.IOException e) {
            if (!String.valueOf(e.getMessage()).startsWith("HTTP 5")) throw e;
            JSONArray now = lists(c);
            for (int i = 0; i < now.length(); i++) if (id.equals(now.getJSONObject(i).optString("id"))) throw e;
        }
        lists(c);
    }

    static boolean stale(Context c) {
        try { return System.currentTimeMillis() - Long.parseLong(Store.s(c, "synced", "0")) > 6 * 3600_000L; } catch (Exception e) { return true; }
    }

    /** The same request supplies the title artwork and the running time. Only cache the fields we display. */
    static JSONObject premiere(Context c, int id) {
        String lang = L.en ? "en" : "es";
        java.io.File file = new java.io.File(Profiles.cache(c), "sec_premiere_" + lang + "_" + id + ".json");
        JSONObject saved = new JSONObject();
        try {
            if (file.isFile()) {
                saved = new JSONObject(Store.read(file));
                if (System.currentTimeMillis() - file.lastModified() < 6 * 3600_000L) return saved;
            }
        } catch (Exception ignored) { }
        try {
            JSONObject d = get(c, "/movie/" + id + "?append_to_response=images&include_image_language=" + (L.en ? "en,null" : "es,en,null"));
            JSONObject art = d.optJSONObject("images");
            JSONObject out = new JSONObject().put("minutes", d.optInt("runtime"))
                    .put("logo", titleArt(art == null ? null : art.optJSONArray("logos"), lang));
            if (art != null) Store.write(file, out.toString());
            return out;
        } catch (Exception ignored) { return saved; }
    }

    static String titleArt(JSONArray logos, String lang) {
        String best = "";
        double highest = -1;
        for (int i = 0; logos != null && i < logos.length(); i++) {
            JSONObject x = logos.optJSONObject(i);
            String path = s(x, "file_path"), locale = s(x, "iso_639_1");
            if (!path.matches("/[A-Za-z0-9_-]+[.]png") || x.optInt("width") < 100 || x.optInt("height") <= 0) continue;
            int priority = locale.equals(lang) ? 3 : locale.isEmpty() ? 2 : locale.equals("en") ? 1 : 0;
            if (priority == 0) continue;
            double ratio = (double) x.optInt("width") / x.optInt("height");
            if (ratio < .55 || ratio > 12) continue;
            double score = priority * 100 + (ratio >= 1.4 && ratio <= 6 ? 10 : 0)
                    + Math.min(10, x.optDouble("vote_average", 0)) + Math.log1p(Math.max(0, x.optInt("vote_count")));
            if (score > highest) { highest = score; best = path; }
        }
        return best;
    }

    static boolean freshOffers(JSONObject it, String country) {
        JSONObject d = it.optJSONObject("details");
        if (d == null || !country.equals(d.optString("cc")) || !d.has("providers")) return false;
        long age = System.currentTimeMillis() - d.optLong("checkedAt");
        return age >= 0 && age < 3 * 86400_000L;
    }

    /** Runtime, director, cast, IMDb id and where to watch it, fetched once per title. */
    static void details(Context c, JSONObject it) throws Exception {
        JSONObject have = it.optJSONObject("details");
        String country = Store.country(c);
        if (have != null && have.optInt("v") >= 7 && freshOffers(it, country)) return;
        String type = it.getString("type");
        boolean movie = type.equals("movie");
        JSONObject d = get(c, "/" + type + "/" + it.getInt("id") + "?append_to_response=credits,watch/providers,external_ids,videos,release_dates,recommendations&include_video_language=es,en,null");
        JSONObject out = new JSONObject();
        out.put("v", 7).put("cc", country);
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
        int dirId = 0;
        if (movie) {
            JSONArray crew = cr == null ? null : cr.optJSONArray("crew");
            if (crew != null) for (int i = 0; i < crew.length() && dirId == 0; i++) if ("Director".equals(crew.getJSONObject(i).optString("job"))) dirId = crew.getJSONObject(i).optInt("id");
        } else {
            JSONArray cb = d.optJSONArray("created_by");
            if (cb != null && cb.length() > 0) dirId = cb.getJSONObject(0).optInt("id");
        }
        out.put("directorId", dirId);
        JSONArray people = new JSONArray();
        JSONArray cl = cr == null ? null : cr.optJSONArray("cast");
        if (cl != null) for (int i = 0; i < Math.min(25, cl.length()); i++) {
            JSONObject p = cl.getJSONObject(i);
            people.put(new JSONObject().put("id", p.optInt("id")).put("name", s(p, "name")).put("role", s(p, "character")).put("photo", s(p, "profile_path")));
        }
        out.put("people", people);
        String trailer = "";
        JSONObject vids = d.optJSONObject("videos");
        JSONArray vr = vids == null ? null : vids.optJSONArray("results");
        int best = -1;
        if (vr != null) for (int i = 0; i < vr.length(); i++) {
            JSONObject x = vr.getJSONObject(i);
            if (!"YouTube".equals(x.optString("site"))) continue;
            int sc = ("Trailer".equals(x.optString("type")) ? 4 : "Teaser".equals(x.optString("type")) ? 2 : 0) + ("es".equals(x.optString("iso_639_1")) ? 3 : 0) + (x.optBoolean("official") ? 1 : 0);
            if (sc > best) { best = sc; trailer = x.optString("key"); }
        }
        out.put("trailer", trailer);
        JSONArray crewOut = new JSONArray();
        JSONArray crewAll = cr == null ? null : cr.optJSONArray("crew");
        String[] jobs = {"Director", "Screenplay", "Writer", "Novel", "Producer", "Original Music Composer", "Director of Photography", "Editor"};
        String[] es = {"Dirección", "Guion", "Guion", "Novela", "Producción", "Música", "Fotografía", "Montaje"};
        if (!movie) { JSONArray cb = d.optJSONArray("created_by"); if (cb != null) for (int i = 0; i < cb.length(); i++) crewOut.put(new JSONObject().put("name", s(cb.getJSONObject(i), "name")).put("job", "Creación").put("id", cb.getJSONObject(i).optInt("id"))); }
        for (int j = 0; j < jobs.length && crewAll != null; j++) {
            int n = 0;
            for (int i = 0; i < crewAll.length() && crewOut.length() < 10 && n < 2; i++) {
                JSONObject x = crewAll.getJSONObject(i);
                if (jobs[j].equals(x.optString("job"))) { crewOut.put(new JSONObject().put("name", s(x, "name")).put("job", es[j]).put("id", x.optInt("id"))); n++; }
            }
        }
        out.put("crew", crewOut);
        out.put("lang", s(d, "original_language"));
        JSONArray countries = new JSONArray();
        JSONArray pcs = d.optJSONArray(movie ? "production_countries" : "origin_country");
        if (pcs != null) for (int i = 0; i < pcs.length(); i++) countries.put(pcs.opt(i) instanceof JSONObject ? pcs.getJSONObject(i).optString("name") : pcs.optString(i));
        out.put("countries", countries);
        JSONArray rel = new JSONArray();
        JSONObject rd = d.optJSONObject("release_dates");
        JSONArray rr = rd == null ? null : rd.optJSONArray("results");
        if (rr != null) for (String cc : new LinkedHashSet<>(Arrays.asList(Store.country(c), "CO", "US", "ES", "MX"))) for (int i = 0; i < rr.length(); i++) {
            JSONObject x = rr.getJSONObject(i);
            if (!cc.equals(x.optString("iso_3166_1"))) continue;
            JSONArray l = x.optJSONArray("release_dates");
            if (l != null) for (int k = 0; k < l.length(); k++) {
                int t = l.getJSONObject(k).optInt("type");
                String date = s(l.optJSONObject(k), "release_date");
                if ((t == 3 || t == 4 || t == 2) && date.length() >= 10) { rel.put(new JSONObject().put("country", cc).put("date", date.substring(0, 10)).put("kind", t == 4 ? "Digital" : "Cine")); }
            }
        }
        out.put("releases", rel);
        if (!movie) out.put("firstAir", s(d, "first_air_date")).put("lastAir", s(d, "last_air_date"));
        JSONArray recs = new JSONArray();
        JSONObject rc = d.optJSONObject("recommendations");
        JSONArray rcl = rc == null ? null : rc.optJSONArray("results");
        if (rcl != null) for (int i = 0; i < Math.min(12, rcl.length()); i++) { JSONObject x = rcl.getJSONObject(i); if (!s(x, "poster_path").isEmpty()) recs.put(item(movie ? "movie" : "tv", x)); }
        out.put("recs", recs);
        out.put("budget", d.optLong("budget")).put("revenue", d.optLong("revenue")).put("homepage", s(d, "homepage")).put("status", s(d, "status"));
        out.put("tagline", s(d, "tagline"));
        JSONArray comp = new JSONArray();
        JSONArray pc = d.optJSONArray("production_companies");
        if (pc != null) for (int i = 0; i < Math.min(5, pc.length()); i++) comp.put(pc.getJSONObject(i).optString("name"));
        out.put("companies", comp);
        JSONArray net = new JSONArray();
        JSONArray nw = d.optJSONArray("networks");
        if (nw != null) for (int i = 0; i < nw.length(); i++) net.put(nw.getJSONObject(i).optString("name"));
        out.put("networks", net);
        if (!movie) out.put("episodes", d.optInt("number_of_episodes"));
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
        JSONObject cc = res == null ? null : res.optJSONObject(country);
        if (res != null) out.put("checkedAt", System.currentTimeMillis());
        if (cc != null) { addProv(prov, cc.optJSONArray("flatrate"), "incluida"); }
        out.put("providers", prov);
        out.put("provLink", cc == null ? "" : s(cc, "link"));
        latinize(c, out);
        it.put("details", out);
        if (it.optString("overview").isEmpty()) it.put("overview", s(d, "overview"));
        if (it.optString("backdrop").isEmpty()) it.put("backdrop", s(d, "backdrop_path"));
    }

    /** Your own rating and whether it is in favourites / watchlist (Cinematics shows the same). Not cached. */
    static JSONObject state(Context c, JSONObject it) throws Exception {
        return get(c, "/" + it.optString("type") + "/" + it.optInt("id") + "/account_states?session_id=" + Store.s(c, "session"));
    }

    static void watchlist(Context c, JSONObject it, boolean on) throws Exception {
        Net.post(url(c, "/account/" + Store.s(c, "account") + "/watchlist?session_id=" + Store.s(c, "session")),
                new JSONObject().put("media_type", it.optString("type")).put("media_id", it.optInt("id")).put("watchlist", on).toString());
        if (!Profiles.current(c)) return;
        if (on) Ui.WATCH.add(Store.key(it)); else Ui.WATCH.remove(Store.key(it));
        Set<String> re = new LinkedHashSet<>(Arrays.asList(Store.s(c, "rewatch").split(",")));
        re.remove("");
        if (on && Ui.seen(it) ? re.add(Store.key(it)) : re.remove(Store.key(it))) Store.put(c, "rewatch", String.join(",", re));
        Store.watchSource(c, it, on);
        Store.put(c, "home_built", "");
        Ui.touched();
        Store.put(c, "cache_watch", String.join(",", Ui.WATCH));
        forget(c, "acct_watchlist_");
    }

    static void favorite(Context c, JSONObject it, boolean on) throws Exception {
        Net.post(url(c, "/account/" + Store.s(c, "account") + "/favorite?session_id=" + Store.s(c, "session")),
                new JSONObject().put("media_type", it.optString("type")).put("media_id", it.optInt("id")).put("favorite", on).toString());
        forget(c, "acct_favorite_");
    }

    /** What was kept of a listing that has just changed: it's asked again. */
    static void forget(Context c, String name) {
        java.io.File[] fs = Profiles.cache(c).listFiles();
        if (fs != null) for (java.io.File f : fs) if (f.getName().startsWith("sec_" + name)) f.delete();
    }

    /** One of your account's lists, films and series, the last added first. */
    static List<JSONObject> account(Context c, String what) {
        List<JSONObject> l = pages(c, "acct_" + what + "_m", acct(c, what + "/movies"), "movie", 500);
        l.addAll(pages(c, "acct_" + what + "_t", acct(c, what + "/tv"), "tv", 500));
        return l;
    }

    /** All you have to watch: your TMDB watchlist and, after it, the lists you chose, without repeats. */
    static List<JSONObject> toWatch(Context c) { return toWatch(c,null); }

    static List<JSONObject> toWatch(Context c, Set<String> ordered) {
        List<JSONObject> l = account(c, "watchlist");
        if (ordered != null) for (JSONObject it:l) {
            String key=Store.key(it);
            ordered.add(key);
            JSONObject old=Store.find(c,key);
            if (old!=null && old.has("details")) try { it.put("details",old.optJSONObject("details")); }
            catch (JSONException ignored) { }
        }
        l.removeIf(x -> Ui.seen(x) && !Ui.again(c, x));
        Set<String> had = new HashSet<>();
        for (JSONObject x : l) had.add(Store.key(x));
        for (JSONObject x : Store.list(c)) if (!Ui.seen(x) && had.add(Store.key(x))) l.add(x);
        return l;
    }

    /** Everything you've seen: what you marked without a score, what you rated, and your «vistas» lists («quick»: only the latest). */
    static List<JSONObject> watched(Context c, boolean quick) {
        return watched(c, quick, quick ? ratedRecent(c) : rated(c));
    }

    static List<JSONObject> watched(Context c, boolean quick, List<JSONObject> rated) {
        List<JSONObject> out = new ArrayList<>();
        Set<String> had = new HashSet<>();
        for (JSONObject x : rated) had.add(Store.key(x));
        JSONArray d = Store.diary(c);
        for (int i = d.length() - 1; i >= 0; i--) try {
            JSONObject e = d.getJSONObject(i);
            if (!Ui.SEEN.contains(e.optString("key")) || e.optString("poster").isEmpty() || !had.add(e.optString("key"))) continue;
            out.add(new JSONObject().put("type", e.optString("type")).put("id", e.optInt("id")).put("title", e.optString("title")).put("year", e.optString("year")).put("poster", e.optString("poster")).put("backdrop", e.optString("backdrop")).put("genres", e.optJSONArray("genres")));
        } catch (Exception ignored) { }
        for (JSONObject x : Smart.saved(beforeFile(c))) if (Ui.SEEN.contains(Store.key(x)) && had.add(Store.key(x))) out.add(x);
        out.addAll(rated);
        if (quick) return out;
        java.io.File f = new java.io.File(Profiles.files(c), "watched.json");
        List<JSONObject> lists = f.exists() ? Smart.saved(f) : new ArrayList<>();
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 12 * 3600_000L) try {
            List<JSONObject> now = new ArrayList<>();
            Set<String> ids = new LinkedHashSet<>(Arrays.asList(seenList(c, "movie"), seenList(c, "tv")));
            ids.remove("");
            for (String id : ids) now.addAll(listAll(c, id));
            if (!now.isEmpty() || lists.isEmpty()) { lists = now; Store.write(f, new JSONArray(now).toString()); }
        } catch (Exception ignored) { }
        for (JSONObject x : lists) if (Ui.seen(x) && had.add(Store.key(x))) out.add(x);
        return out;
    }

    private static java.io.File beforeFile(Context c) { return new java.io.File(Profiles.files(c), "before.json"); }

    /** Seen before you had this app: marked as seen, but not in your diary, where they'd all be from today. */
    static synchronized void before(Context c, List<JSONObject> l) {
        Map<String, JSONObject> all = new LinkedHashMap<>();
        for (JSONObject x : l) all.put(Store.key(x), x);
        for (JSONObject x : Smart.saved(beforeFile(c))) all.putIfAbsent(Store.key(x), x);
        Store.write(beforeFile(c), new JSONArray(all.values()).toString());
        Set<String> s = seen(c);
        s.remove("");
        for (JSONObject x : l) { s.add(Store.key(x)); Ui.SEEN.add(Store.key(x)); }
        Store.put(c, "seen", String.join(",", s));
        Store.put(c, "cache_seen", String.join(",", Ui.SEEN));
    }

    /** It turns out you hadn't seen it: out of your «vistas» list and of what's remembered as seen. */
    static void unsee(Context c, JSONObject it) throws Exception {
        synchronized (EDIT) {
            String key = Store.key(it), pref = "undo_seen_" + key;
            JSONObject undo = new JSONObject(Store.s(c, pref, "{}"));
            if (Ui.MINE.containsKey(key)) unrate(c, it);
            String id = undo.has("seenList") ? undo.optString("seenList") : seenList(c, it.optString("type"));
            if (!id.isEmpty()) {
                removeFromList(c, id, it);
                undo.put("seenList", "");
                Store.put(c, pref, undo.toString());
            }
            if (undo.optBoolean("watch") && !Ui.WATCH.contains(key)) watchlist(c, it, true);
            if (!Profiles.current(c)) return;
            Ui.SEEN.remove(key);
            it.remove("mine");
            Set<String> seen = seen(c);
            seen.remove(key);
            Store.put(c, "seen", String.join(",", seen));
            Store.put(c, "cache_seen", String.join(",", Ui.SEEN));
            Set<String> re = new LinkedHashSet<>(Arrays.asList(Store.s(c, "rewatch").split(",")));
            if (re.remove(key)) Store.put(c, "rewatch", String.join(",", re));
            if (undo.optBoolean("local")) Store.pending(c, it, true, undo.optJSONArray("origins"));
            Store.undoDiary(c, key, undo.optString("date"));
            Store.put(c, pref, "");
            Store.put(c, "home_built", "");
        }
        new java.io.File(Profiles.files(c), "watched.json").setLastModified(0);
        Ui.touched();
    }

    /** The old API only takes films (a series' number would add some other film): series go by the new one, or stay on the phone if it's not connected. */
    static void addToList(Context c, String list, JSONObject it) throws Exception {
        if ("w".equals(list)) { watchlist(c, it, true); return; }
        if (!Smart.is(list) && Pick.tv(it) && V4.on(c)) { V4.item(c, list, it, true); return; }
        // it was hidden from this list, where TMDB still has it: just show it again
        if (!Smart.is(list) && Smart.hidden(c, list).contains(Store.key(it))) { Smart.hide(c, list, it, false); return; }
        if (Smart.is(list) || Pick.tv(it)) { Smart.hide(c, list, it, false); Extras.set(c, list, it, true); return; }
        Net.post(url(c, "/list/" + list + "/add_item?session_id=" + Store.s(c, "session")), new JSONObject().put("media_id", it.optInt("id")).toString());
    }

    static void removeFromList(Context c, String list, JSONObject it) throws Exception {
        if ("w".equals(list)) { watchlist(c, it, false); return; }
        if (Smart.is(list) || Extras.has(c, list, it)) { Extras.set(c, list, it, false); if (Smart.is(list)) Smart.hide(c, list, it, true); return; }
        // without the series permission TMDB won't take it out: it leaves the list in this app, and TMDB when you connect it
        if (Pick.tv(it)) { if (V4.on(c)) V4.item(c, list, it, false); else Smart.hide(c, list, it, true); return; }
        Net.post(url(c, "/list/" + list + "/remove_item?session_id=" + Store.s(c, "session")), new JSONObject().put("media_id", it.optInt("id")).toString());
    }

    /** Other films by the same director (or series by the same creator), most popular first. */
    static JSONArray moreBy(Context c, JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        JSONArray out = new JSONArray();
        if (d == null || d.optInt("directorId") == 0) return out;
        try {
            boolean movie = !Pick.tv(it);
            JSONObject r = get(c, "/person/" + d.optInt("directorId") + "/" + (movie ? "movie" : "tv") + "_credits");
            JSONArray crew = r.optJSONArray("crew");
            List<JSONObject> l = new ArrayList<>();
            Set<Integer> ids = new HashSet<>();
            if (crew != null) for (int i = 0; i < crew.length(); i++) {
                JSONObject x = crew.getJSONObject(i);
                boolean ok = movie ? "Director".equals(x.optString("job")) : true;
                if (ok && x.optInt("id") != it.optInt("id") && !s(x, "poster_path").isEmpty() && ids.add(x.optInt("id"))) l.add(x);
            }
            Collections.sort(l, (a, b) -> Double.compare(b.optDouble("popularity"), a.optDouble("popularity")));
            for (int i = 0; i < Math.min(10, l.size()); i++) out.put(item(movie ? "movie" : "tv", l.get(i)));
        } catch (Exception ignored) { }
        return out;
    }

    /** A home-screen row from any TMDB listing path, cached 6 h. type "" = read media_type from each result. */
    static final java.util.concurrent.ExecutorService REFRESH = Ui.pool(1);

    static List<JSONObject> section(Context c, String name, String path, String type) {
        java.io.File f = new java.io.File(Profiles.cache(c), "sec_" + name + ".json");
        List<JSONObject> out = new ArrayList<>();
        try {
            String body;
            long age = f.exists() ? System.currentTimeMillis() - f.lastModified() : Long.MAX_VALUE;
            if (age < 6 * 3600_000L) body = Store.read(f);
            else if (f.exists()) {
                // show what we have right away; refresh it in the background for next time (or keep it if offline)
                body = Store.read(f);
                REFRESH.submit(() -> { try { Store.write(f, Net.get(url(c, path))); } catch (Exception ignored) { } });
            } else { body = Net.get(url(c, path)); Store.write(f, body); }
            JSONArray res = new JSONObject(body).optJSONArray("results");
            if (res != null) for (int i = 0; i < res.length(); i++) {
                JSONObject x = res.getJSONObject(i);
                String t = type.isEmpty() ? s(x, "media_type") : type;
                if (!t.equals("movie") && !t.equals("tv")) continue;
                if (s(x, "poster_path").isEmpty()) continue;
                JSONObject o = item(t, x);
                if (x.has("rating")) o.put("mine", x.optDouble("rating"));
                out.add(o);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** What you rated (movies and series), newest first. */
    /** Only the latest ones: quick, for the home row. */
    static List<JSONObject> ratedRecent(Context c) {
        String q = "?session_id=" + Store.s(c, "session") + "&sort_by=created_at.desc";
        List<JSONObject> out = pages(c, "rated_m", "/account/" + Store.s(c, "account") + "/rated/movies" + q, "movie", 1);
        out.addAll(pages(c, "rated_t", "/account/" + Store.s(c, "account") + "/rated/tv" + q, "tv", 1));
        return out;
    }

    static java.io.File ratedFile(Context c) { return new java.io.File(Profiles.files(c), "rated.json"); }

    /** After rating something: ask TMDB again next time. */
    static void ratedChanged(Context c) {
        ratedFile(c).setLastModified(0);
        new java.io.File(Profiles.cache(c), "sec_rated_m_p1.json").delete();
        new java.io.File(Profiles.cache(c), "sec_rated_t_p1.json").delete();
    }

    /** Every rating in your TMDB account (that's where Cinematics leaves them), asked again if older than 10 minutes. Offline, what was saved stays. */
    static synchronized List<JSONObject> rated(Context c) {
        java.io.File f = ratedFile(c);
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 600_000L) return Smart.saved(f);
        Map<String, JSONObject> out = new LinkedHashMap<>();
        boolean whole = true;
        long asked = System.currentTimeMillis();
        for (String type : new String[]{"movie", "tv"}) {
            String path = "/account/" + Store.s(c, "account") + "/rated/" + (type.equals("movie") ? "movies" : "tv") + "?session_id=" + Store.s(c, "session") + "&sort_by=created_at.desc&page=";
            try {
                JSONObject first = get(c, path + 1);
                addRated(first, type, out);
                List<java.util.concurrent.Future<JSONObject>> fs = new ArrayList<>();
                for (int p = 2; p <= first.optInt("total_pages", 1); p++) {
                    int pg = p;
                    fs.add(PAGES.submit(() -> { try { return get(c, path + pg); } catch (Exception e) { Thread.sleep(1000); return get(c, path + pg); } }));
                }
                for (java.util.concurrent.Future<JSONObject> x : fs) try { addRated(x.get(), type, out); } catch (java.util.concurrent.ExecutionException e) { whole = false; }
            } catch (Exception e) { whole = false; }
        }
        // something didn't arrive: complete it with what was saved, and try again next time
        if (!whole) for (JSONObject x : Smart.saved(f)) out.putIfAbsent(Store.key(x), x);
        List<JSONObject> l = new ArrayList<>(out.values());
        if (!l.isEmpty() || whole) try {
            Store.write(f, new JSONArray(l).toString());
            f.setLastModified(whole ? asked : 0);
        } catch (Exception ignored) { }
        return l;
    }

    static void addRated(JSONObject r, String type, Map<String, JSONObject> out) throws Exception {
        JSONArray a = r.optJSONArray("results");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i), o = item(type, x).put("mine", x.optDouble("rating"));
            out.putIfAbsent(Store.key(o), o);
        }
    }

    /** Critics' and users' reviews: Spanish first, then English. */
    static JSONArray reviews(Context c, JSONObject it) {
        JSONArray out = new JSONArray();
        for (String lang : L.en ? new String[]{"en-US"} : new String[]{"es-ES", "en-US"}) {
            try {
                JSONObject r = new JSONObject(Net.get(route("/" + it.optString("type") + "/" + it.optInt("id") + "/reviews", Store.s(c, "tmdb"), lang)));
                JSONArray a = r.optJSONArray("results");
                if (a != null) for (int i = 0; i < a.length(); i++) out.put(a.getJSONObject(i).put("iso_639_1", lang.substring(0, 2)));
            } catch (Exception ignored) { }
            if (out.length() >= 3) break;
        }
        return out;
    }

    /** Several pages of a listing, for the full grid. */
    static final java.util.concurrent.ExecutorService PAGES = Ui.pool(6);

    /** Page 1 first (it says how many there are), then the rest at the same time. */
    static List<JSONObject> pages(Context c, String name, String path, String type, int n) {
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String sep = path.contains("?") ? "&" : "?";
        List<JSONObject> first = section(c, name + "_p1", path + sep + "page=1", type);
        for (JSONObject x : first) if (seen.add(Store.key(x))) out.add(x);
        if (n <= 1 || first.size() < 15) return out;
        int total = n;
        try { total = Math.min(n, new JSONObject(Store.read(new java.io.File(Profiles.cache(c), "sec_" + name + "_p1.json"))).optInt("total_pages", n)); } catch (Exception ignored) { }
        List<java.util.concurrent.Future<List<JSONObject>>> fs = new ArrayList<>();
        for (int p = 2; p <= total; p++) { int pg = p; fs.add(PAGES.submit(() -> section(c, name + "_p" + pg, path + sep + "page=" + pg, type))); }
        for (java.util.concurrent.Future<List<JSONObject>> f : fs) {
            try { for (JSONObject x : f.get()) if (seen.add(Store.key(x))) out.add(x); } catch (Exception ignored) { }
        }
        return out;
    }

    /** A list says how many titles it has; that gives its pages even if total_pages is missing. */
    static int listPages(JSONObject r) { return Math.max(r.optInt("total_pages", 1), (r.optInt("item_count") + 19) / 20); }

    static void addItems(JSONObject r, List<JSONObject> out, Set<String> seen) throws Exception {
        JSONArray a = r.optJSONArray("items");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            String t = s(x, "media_type");
            if (t.isEmpty()) t = x.has("first_air_date") ? "tv" : "movie";
            JSONObject it = item(t, x);
            if (seen.add(Store.key(it))) out.add(it);
        }
    }

    /** The whole list, however long, several pages at once. A page that fails is asked again and never cuts the rest. Don't call it from PAGES. */
    static List<JSONObject> listAll(Context c, String id) {
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String path = "/list/" + id + "?session_id=" + Store.s(c, "session") + "&page=";
        try {
            JSONObject first = get(c, path + 1);
            addItems(first, out, seen);
            List<java.util.concurrent.Future<JSONObject>> fs = new ArrayList<>();
            for (int p = 2; p <= listPages(first); p++) {
                int pg = p;
                fs.add(PAGES.submit(() -> { try { return get(c, path + pg); } catch (Exception e) { Thread.sleep(1000); return get(c, path + pg); } }));
            }
            for (java.util.concurrent.Future<JSONObject> f : fs) try { addItems(f.get(), out, seen); } catch (java.util.concurrent.ExecutionException ignored) { }
        } catch (Exception ignored) { }
        return Extras.merge(c, id, out);
    }

    static List<JSONObject> listItems(Context c, String id, int page) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = get(c, "/list/" + id + "?session_id=" + Store.s(c, "session") + "&page=" + page).optJSONArray("items");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                String t = s(x, "media_type");
                if (t.isEmpty()) t = x.has("first_air_date") ? "tv" : "movie";
                out.add(item(t, x));
            }
        } catch (Exception ignored) { }
        return page == 1 ? Extras.merge(c, id, out) : out;
    }

    /** The next announced episode of a series (cached 12 h), or null. */
    static JSONObject nextEpisode(Context c, int id) {
        java.io.File f = new java.io.File(Profiles.cache(c), "next_" + id + ".json");
        try {
            String body;
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < 12 * 3600_000L) body = Store.read(f);
            else { body = Net.get(url(c, "/tv/" + id)); Store.write(f, body); }
            JSONObject ep = new JSONObject(body).optJSONObject("next_episode_to_air");
            if (ep == null || ep.optString("air_date").isEmpty()) return null;
            if (ep.optString("air_date").compareTo(java.time.LocalDate.now().toString()) < 0) return null;
            return ep;
        } catch (Exception e) { return null; }
    }

    static java.io.File recFile(Context c) { return new java.io.File(Profiles.files(c), "recommended2.json"); }

    /** «Recomendados para ti»: what resembles what you scored high or watched. Made twice a day; what you've seen or turned down since is left out at once. */
    static List<JSONObject> recommended(Context c) {
        java.io.File f = recFile(c);
        List<JSONObject> l = f.exists() ? Smart.saved(f) : new ArrayList<>();
        if (l.isEmpty()) l = recommend(c);
        else if (System.currentTimeMillis() - f.lastModified() > 12 * 3600_000L) { f.setLastModified(System.currentTimeMillis()); new Thread(() -> recommend(c)).start(); }
        Set<String> no = Taste.no(c);
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject x : l) if (!Ui.seen(x) && !no.contains(Store.key(x))) out.add(x);
        return out;
    }

    /** How much one of your titles counts: a 10 is 1, a 7 is a quarter; seen and not scored, a little. */
    static double pull(double mine) { return mine <= 0 ? 0.2 : Math.max(0, (mine - 6) / 4); }

    /** Genres that have the same number in films and in series. */
    private static final List<Integer> TV = Arrays.asList(16, 35, 80, 99, 18, 10751, 9648, 37);

    private static synchronized List<JSONObject> recommend(Context c) {
        List<JSONObject> rated = new ArrayList<>(rated(c));
        // the ones you scored higher first; among equals, a different handful every day
        Collections.shuffle(rated, new Random(java.time.LocalDate.now().toEpochDay()));
        rated.sort((a, b) -> Double.compare(b.optDouble("mine"), a.optDouble("mine")));
        List<JSONObject> seeds = new ArrayList<>();
        int mv = 0, tv = 0, doc = 0;
        Set<String> scored = new HashSet<>();
        for (JSONObject r : rated) {
            scored.add(Store.key(r));
            if (r.optDouble("mine") < 7) continue;
            if (Pick.has(r, 99)) { if (doc++ < 12) seeds.add(r); }
            else if (Pick.tv(r)) { if (tv++ < 16) seeds.add(r); }
            else if (mv++ < 36) seeds.add(r);
        }
        List<String> seen = new ArrayList<>(Ui.SEEN);
        Collections.shuffle(seen, new Random(java.time.LocalDate.now().toEpochDay()));
        int extra = 0;
        for (String k : seen) if (!scored.contains(k) && k.contains(":") && extra++ < 10) try { seeds.add(new JSONObject().put("type", k.startsWith("tv") ? "tv" : "movie").put("id", Integer.parseInt(k.substring(k.indexOf(':') + 1)))); } catch (Exception ignored) { }
        Map<String, JSONObject> found = new HashMap<>();
        Map<String, Double> pts = new HashMap<>(), best = new HashMap<>();
        List<java.util.concurrent.Future<List<JSONObject>>> fs = new ArrayList<>();
        for (JSONObject r : seeds) fs.add(PAGES.submit(() -> section(c, "rec_" + Store.key(r).replace(':', '_'), "/" + r.optString("type") + "/" + r.optInt("id") + "/recommendations", r.optString("type"))));
        for (int i = 0; i < seeds.size(); i++) try { add(fs.get(i).get(), pull(seeds.get(i).optDouble("mine", 0)), seeds.get(i).optString("title"), found, pts, best); } catch (Exception ignored) { }
        themes(c, seeds, found, pts, best);
        // just arrived: the best of the genres you said, until your own scores say more
        if (scored.size() < 40) for (String g : Store.s(c, "fav_genres").split(",")) if (!g.isEmpty()) try {
            String q = "?with_genres=" + g + "&sort_by=popularity.desc&vote_average.gte=7&vote_count.gte=";
            add(section(c, "fav_m" + g, "/discover/movie" + q + 1500, "movie"), 0.5, "", found, pts, best);
            if (TV.contains(Integer.parseInt(g))) add(section(c, "fav_t" + g, "/discover/tv" + q + 500, "tv"), 0.4, "", found, pts, best);
        } catch (JSONException ignored) { }
        Taste taste = Taste.of(c);
        for (String k : pts.keySet()) pts.put(k, pts.get(k) + taste.fit(found.get(k)) * 0.25 + (found.get(k).optDouble("tmdbVote", 0) - 6.5) * 0.12);
        List<JSONObject> out = new ArrayList<>(found.values());
        out.removeIf(x -> scored.contains(Store.key(x)) || x.optString("poster").isEmpty() || x.optDouble("tmdbVote", 0) < 5.5);
        out.sort((a, b) -> Double.compare(pts.get(Store.key(b)), pts.get(Store.key(a))));
        out = spread(new ArrayList<>(out.subList(0, Math.min(400, out.size()))));
        if (!out.isEmpty()) try { Store.write(recFile(c), new JSONArray(out).toString()); } catch (Exception ignored) { }
        return out;
    }

    /** Same order, but without five in a row from the same title or one documentary after another. */
    static List<JSONObject> spread(List<JSONObject> in) {
        List<JSONObject> left = new java.util.LinkedList<>(in), out = new ArrayList<>();
        while (!left.isEmpty()) {
            JSONObject pick = null;
            for (JSONObject x : left) {
                boolean ok = true;
                for (int i = Math.max(0, out.size() - 4); i < out.size() && ok; i++)
                    ok = !(Pick.has(x, 99) && Pick.has(out.get(i), 99)) && !(x.has("because") && x.optString("because").equals(out.get(i).optString("because")));
                if (ok) { pick = x; break; }
            }
            if (pick == null) pick = left.get(0);
            left.remove(pick);
            out.add(pick);
        }
        return out;
    }

    /** The closer to the top of TMDB's list, the more it counts; what several of your titles lead to adds up. */
    private static void add(List<JSONObject> l, double w, String why, Map<String, JSONObject> found, Map<String, Double> pts, Map<String, Double> best) throws JSONException {
        for (int i = 0; i < l.size(); i++) {
            String k = Store.key(l.get(i));
            double p = w * (1 - i / 30.0);
            found.putIfAbsent(k, l.get(i));
            pts.merge(k, p, Double::sum);
            if (!why.isEmpty() && p > best.getOrDefault(k, 0.0)) { best.put(k, p); found.get(k).put("because", why); }
        }
    }

    /** The subjects you go back to (the Second World War, magic…), from the keywords of your best ones: films and documentaries about them. */
    private static void themes(Context c, List<JSONObject> seeds, Map<String, JSONObject> found, Map<String, Double> pts, Map<String, Double> best) {
        List<JSONObject> top = new ArrayList<>();
        for (JSONObject s : seeds) if (!Pick.tv(s) && s.optDouble("mine", 0) >= 8 && top.size() < 30) top.add(s);
        List<java.util.concurrent.Future<JSONArray>> fs = new ArrayList<>();
        for (JSONObject s : top) fs.add(PAGES.submit(() -> get(c, "/movie/" + s.optInt("id") + "/keywords").optJSONArray("keywords")));
        Map<Integer, Integer> n = new HashMap<>();
        Map<Integer, String> from = new HashMap<>();
        for (int i = 0; i < fs.size(); i++) try {
            JSONArray a = fs.get(i).get();
            for (int j = 0; a != null && j < a.length(); j++) {
                if (!theme(a.getJSONObject(j).optString("name"))) continue;
                n.merge(a.getJSONObject(j).optInt("id"), 1, Integer::sum);
                from.putIfAbsent(a.getJSONObject(j).optInt("id"), top.get(i).optString("title"));
            }
        } catch (Exception ignored) { }
        List<Integer> ks = new ArrayList<>(n.keySet());
        ks.removeIf(k -> n.get(k) < 2);
        ks.sort((a, b) -> n.get(b) - n.get(a));
        for (int k : ks.subList(0, Math.min(5, ks.size()))) try {
            String q = "/discover/movie?sort_by=vote_average.desc&with_keywords=" + k;
            add(section(c, "key_" + k, q + "&vote_count.gte=800", "movie"), 0.5, from.get(k), found, pts, best);
            add(section(c, "keydoc_" + k, q + "&with_genres=99&vote_count.gte=20", "movie"), 0.5, from.get(k), found, pts, best);
        } catch (Exception ignored) { }
    }

    /** Keywords about the story, not about how the film was made. */
    static boolean theme(String k) { return !k.matches("(?i).*(based on|credits|stinger|director|sequel|prequel|remake|reboot|duringcredits|aftercredits|imax|3d|black and white|anthology|live action|adaptation|franchise|one man army).*"); }

    // ---------- names in Latin letters (나홍진 → Na Hong-jin) ----------
    static boolean latin(String n) {
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            if (Character.isLetter(ch) && Character.UnicodeScript.of(ch) != Character.UnicodeScript.LATIN) return false;
        }
        return true;
    }

    static String latinName(Context c, int id, String name) {
        if (id <= 0 || latin(name)) return name;
        String k = "latin_" + id, cached = Store.s(c, k);
        if (!cached.isEmpty()) return cached;
        String best = name;
        try {
            JSONObject p = new JSONObject(Net.get(route("/person/" + id, Store.s(c, "tmdb"), "en-US")));
            if (latin(s(p, "name"))) best = s(p, "name");
            else {
                JSONArray aka = p.optJSONArray("also_known_as");
                if (aka != null) for (int i = 0; i < aka.length(); i++) if (latin(aka.optString(i)) && !aka.optString(i).isEmpty()) { best = aka.optString(i); break; }
            }
        } catch (Exception ignored) { }
        Store.put(c, k, best);
        return best;
    }

    static void latinize(Context c, JSONObject out) throws JSONException {
        String dir = out.optString("director");
        for (String key : new String[]{"crew", "people"}) {
            JSONArray a = out.optJSONArray(key);
            if (a == null) continue;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                String n = x.optString("name");
                if (latin(n)) continue;
                String l = latinName(c, x.optInt("id"), n);
                x.put("name", l);
                dir = dir.replace(n, l);
            }
        }
        out.put("director", dir);
    }

    // ---------- lists ----------
    static String createList(Context c, String name, String desc) throws Exception {
        JSONObject r = new JSONObject(Net.post(url(c, "/list?session_id=" + Store.s(c, "session")),
                new JSONObject().put("name", name).put("description", desc).put("language", "es").toString()));
        lists(c);
        return r.optString("list_id");
    }

    static JSONObject listInfo(Context c, String id) {
        try { return get(c, "/list/" + id + "?session_id=" + Store.s(c, "session")); } catch (Exception e) { return new JSONObject(); }
    }

    // ---------- people search, rating, import ----------
    static List<JSONObject> searchPeople(Context c, String q) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = get(c, "/search/person?query=" + Net.enc(q)).optJSONArray("results");
            if (a != null) for (int i = 0; i < Math.min(10, a.length()); i++) out.add(a.getJSONObject(i));
        } catch (Exception ignored) { }
        return out;
    }

    static void rate(Context c, String type, int id, double score) throws Exception {
        Net.post(url(c, "/" + type + "/" + id + "/rating?session_id=" + Store.s(c, "session")), new JSONObject().put("value", score).toString());
        ratedChanged(c);
    }

    static JSONObject byImdb(Context c, String imdb) {
        try {
            JSONObject r = get(c, "/find/" + imdb + "?external_source=imdb_id");
            JSONArray m = r.optJSONArray("movie_results"), t = r.optJSONArray("tv_results");
            if (m != null && m.length() > 0) return item("movie", m.getJSONObject(0));
            if (t != null && t.length() > 0) return item("tv", t.getJSONObject(0));
        } catch (Exception ignored) { }
        return null;
    }

    /** Same, looking first in the kind the AI said (movie or tv). */
    static JSONObject byTitle(Context c, String title, String year, String type) {
        if (!"tv".equals(type)) return byTitle(c, title, year);
        try {
            JSONArray a = get(c, "/search/tv?query=" + Net.enc(title) + (year.isEmpty() ? "" : "&first_air_date_year=" + year)).optJSONArray("results");
            if (a != null && a.length() > 0) return item("tv", a.getJSONObject(0));
        } catch (Exception ignored) { }
        return byTitle(c, title, year);
    }

    /** Same, but a wrong year (a photo, a guess) doesn't leave you without the title. */
    static JSONObject findTitle(Context c, String title, String year, String type) {
        JSONObject it = byTitle(c, title, year, type);
        return it == null && !year.isEmpty() ? byTitle(c, title, "", type) : it;
    }

    static JSONObject byTitle(Context c, String title, String year) {
        try {
            JSONArray a = get(c, "/search/movie?query=" + Net.enc(title) + (year.isEmpty() ? "" : "&year=" + year)).optJSONArray("results");
            if (a != null && a.length() > 0) return item("movie", a.getJSONObject(0));
            a = get(c, "/search/tv?query=" + Net.enc(title) + (year.isEmpty() ? "" : "&first_air_date_year=" + year)).optJSONArray("results");
            if (a != null && a.length() > 0) return item("tv", a.getJSONObject(0));
        } catch (Exception ignored) { }
        return null;
    }

    /** Streaming platforms (subscription) in your country right now. */
    static List<String> flatrateNow(Context c, JSONObject it) {
        List<String> out = new ArrayList<>();
        try {
            JSONObject r = get(c, "/" + it.optString("type") + "/" + it.optInt("id") + "/watch/providers").optJSONObject("results");
            JSONObject cc = r == null ? null : r.optJSONObject(Store.country(c));
            JSONArray f = cc == null ? null : cc.optJSONArray("flatrate");
            if (f != null) for (int i = 0; i < f.length(); i++) { String n = f.getJSONObject(i).optString("provider_name"); if (!n.toLowerCase().contains("channel")) out.add(n); }
        } catch (Exception ignored) { }
        return out;
    }

    static String acct(Context c, String what) { return "/account/" + Store.s(c, "account") + "/" + what + "?session_id=" + Store.s(c, "session") + "&sort_by=created_at.desc"; }

    static List<JSONObject> people(Context c, String path) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(Net.get(url(c, path))).optJSONArray("results");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                if (!"person".equals(x.optString("media_type", "person"))) continue;
                out.add(new JSONObject().put("type", "person").put("id", x.optInt("id")).put("title", s(x, "name")).put("poster", s(x, "profile_path"))
                        .put("year", People.dept(s(x, "known_for_department"))));
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** What people are watching this week, films and series taking turns. */
    static List<JSONObject> popular(Context c) {
        List<JSONObject> m = section(c, "popular_m", "/trending/movie/week", "movie"), t = section(c, "popular_t", "/trending/tv/week", "tv"), out = new ArrayList<>();
        for (int i = 0; i < 12; i++) { if (i < m.size()) out.add(m.get(i)); if (i < t.size()) out.add(t.get(i)); }
        return out;
    }

    static final java.util.concurrent.ExecutorService SEARCH = Ui.pool(8);

    /** For dated searches replace the second pages with a literal title lookup. */
    static String searchPath(Suggest.Query query, String type, boolean second) {
        boolean constrained = query.dated() && !second;
        return "/search/" + type + "?include_adult=false&page=" + (second && !query.dated() ? 2 : 1)
                + "&query=" + Net.enc(constrained ? query.title : query.full)
                + (constrained ? (type.equals("movie") ? "&primary_release_year=" : "&first_air_date_year=") + query.year : "");
    }

    static List<JSONObject> searchAll(Context c, String q) {
        String k = q.trim().toLowerCase(java.util.Locale.ROOT);
        List<JSONObject> had = Suggest.ASKED.get(k);
        if (had != null) return new ArrayList<>(had);
        List<java.util.concurrent.Future<JSONArray>> fs = new ArrayList<>();
        Suggest.Query query = new Suggest.Query(q);
        String[] kinds = query.dated() ? new String[]{"movie","tv","movie","tv"} : new String[]{"movie","tv","movie","tv","person"};
        for (int i = 0; i < kinds.length; i++) {
            String path = searchPath(query, kinds[i], i == 2 || i == 3);
            fs.add(SEARCH.submit(() -> new JSONObject(Net.get(url(c, path))).optJSONArray("results")));
        }
        List<JSONObject> titles = new ArrayList<>(), people = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        boolean whole = true;
        for (int n = 0; n < kinds.length; n++) try {
            JSONArray a = fs.get(n).get();
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                if (n == 4) { if (!s(x, "profile_path").isEmpty()) people.add(new JSONObject().put("type", "person").put("id", x.optInt("id")).put("title", s(x, "name")).put("poster", s(x, "profile_path")).put("year", "Persona").put("votes", seen(x))); continue; }
                JSONObject o = item(kinds[n], x).put("votes", x.optDouble("vote_count", 0));
                if (o.optInt("id") <= 0 || o.optString("title").isEmpty()) continue;
                if (query.dated() && n >= 2 && !query.literal(new Suggest.Known(o))) continue;
                if (keys.add(Store.key(o))) titles.add(o);
            }
        } catch (Exception e) { whole = false; }
        List<JSONObject> out = Suggest.sort(titles, q);
        Suggest.add(out);
        out.addAll(people);
        if (whole) Suggest.ASKED.put(k, new ArrayList<>(out));
        return out;
    }

    /** How many voted the best known thing someone did. */
    private static double seen(JSONObject person) {
        double m = 0;
        JSONArray a = person.optJSONArray("known_for");
        for (int i = 0; a != null && i < a.length(); i++) m = Math.max(m, a.optJSONObject(i).optDouble("vote_count", 0));
        return m;
    }

    static JSONObject person(Context c, int id) throws Exception {
        JSONObject p = get(c, "/person/" + id + "?append_to_response=combined_credits,translations");
        if (s(p, "biography").isEmpty()) {
            JSONObject t = p.optJSONObject("translations");
            JSONArray a = t == null ? null : t.optJSONArray("translations");
            // any Spanish (Mexico, Argentina…) before English
            for (String lang : new String[]{L.en ? "en" : "es", "en"}) for (int i = 0; a != null && i < a.length() && s(p, "biography").isEmpty(); i++) {
                JSONObject x = a.getJSONObject(i);
                String b = lang.equals(x.optString("iso_639_1")) && x.optJSONObject("data") != null ? s(x.getJSONObject("data"), "biography") : "";
                if (!b.isEmpty()) p.put("biography", b).put("foreign", !L.en && lang.equals("en"));
            }
        }
        p.remove("translations");
        return p;
    }

    private static void addProv(JSONArray out, JSONArray a, String kind) throws JSONException {
        if (a == null) return;
        outer:
        for (int i = 0; i < a.length(); i++) {
            String n = a.getJSONObject(i).optString("provider_name");
            for (int j = 0; j < out.length(); j++) if (out.getJSONObject(j).optString("name").equals(n)) continue outer;
            out.put(new JSONObject().put("name", n).put("kind", kind).put("logo", a.getJSONObject(i).optString("logo_path")));
        }
    }
}
