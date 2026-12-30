package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Smart lists: a theme («Segunda Guerra Mundial») filled by the AI, or a person («Leonardo DiCaprio») filled from TMDB. Kept on the phone. */
final class Smart {
    static JSONArray all(Context c) {
        try { return new JSONArray(Store.s(c, "smart_lists", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static JSONObject get(Context c, String id) {
        JSONArray a = all(c);
        for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) return a.optJSONObject(i);
        return null;
    }

    static boolean is(String id) { return id != null && id.startsWith("s"); }

    /** What you took out of a smart list doesn't come back when it's refreshed. */
    static Set<String> hidden(Context c, String id) { return new HashSet<>(java.util.Arrays.asList(Store.s(c, "hide_" + id).split(","))); }

    static void hide(Context c, String id, JSONObject it, boolean on) {
        Set<String> h = hidden(c, id);
        h.remove("");
        if (on ? h.add(Store.key(it)) : h.remove(Store.key(it))) Store.put(c, "hide_" + id, android.text.TextUtils.join(",", h));
    }

    static int count(Context c, String id) { return Extras.merge(c, id, saved(file(c, id))).size(); }

    static void delete(Context c, String id) {
        JSONArray a = all(c), out = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (!id.equals(a.optJSONObject(i).optString("id"))) out.put(a.optJSONObject(i));
        Store.put(c, "smart_lists", out.toString());
        new java.io.File(Profiles.files(c), "smart_" + id + ".json").delete();
    }

    /** Works out if the text is a person; network, call off the main thread. */
    static JSONObject create(Context c, String query, boolean movies, boolean tv, String from) throws Exception {
        JSONObject s = new JSONObject().put("id", "s" + System.currentTimeMillis()).put("query", query).put("movies", movies).put("tv", tv).put("from", from);
        String qn = Pick.norm(query);
        for (JSONObject p : Tmdb.searchPeople(c, query)) {
            String n = Pick.norm(p.optString("title", p.optString("name")));
            if (n.equals(qn) || (qn.contains(" ") && n.contains(qn))) { s.put("kind", "person").put("person", p.optInt("id")).put("name", "Todo de " + p.optString("title", p.optString("name"))); break; }
            break;
        }
        if (!s.has("kind")) s.put("kind", "theme").put("name", query.substring(0, 1).toUpperCase() + query.substring(1));
        JSONArray a = all(c);
        a.put(s);
        Store.put(c, "smart_lists", a.toString());
        return s;
    }

    static final String[] FROM = {"both", "mine", "new"}, FROM_NAME = {"Ambos", "Lo que ya tengo", "Títulos nuevos"};

    static String from(JSONObject s) { return s.optString("from", "both"); }

    static String fromName(JSONObject s) { for (int i = 0; i < FROM.length; i++) if (FROM[i].equals(from(s))) return FROM_NAME[i]; return FROM_NAME[0]; }

    static void setFrom(Context c, String id, String from) {
        JSONArray a = all(c);
        for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) try { a.optJSONObject(i).put("from", from); } catch (Exception ignored) { }
        Store.put(c, "smart_lists", a.toString());
    }

    /** Everything you already have: your lists, watchlist, favourites and what you rated. */
    static java.util.Map<String, JSONObject> owned(Context c) {
        java.util.Map<String, JSONObject> m = new java.util.LinkedHashMap<>();
        for (JSONObject x : Store.list(c)) m.put(Store.key(x), x);
        for (String k : new String[]{"watchlist", "favorite"}) {
            for (JSONObject x : Tmdb.pages(c, "acct_" + k + "_m", Tmdb.acct(c, k + "/movies"), "movie", 500)) m.putIfAbsent(Store.key(x), x);
            for (JSONObject x : Tmdb.pages(c, "acct_" + k + "_t", Tmdb.acct(c, k + "/tv"), "tv", 500)) m.putIfAbsent(Store.key(x), x);
        }
        for (JSONObject x : Tmdb.rated(c)) m.putIfAbsent(Store.key(x), x);
        // the other TMDB lists, whole
        try {
            JSONArray ls = new JSONArray(Store.s(c, "lists_json", "[]"));
            for (int i = 0; i < ls.length(); i++) {
                String id = ls.getJSONObject(i).optString("id");
                if (!id.isEmpty() && !id.equals("w")) for (JSONObject x : Tmdb.listAll(c, id)) m.putIfAbsent(Store.key(x), x);
            }
        } catch (Exception ignored) { }
        return m;
    }

    static List<JSONObject> saved(java.io.File f) {
        List<JSONObject> out = new ArrayList<>();
        try { JSONArray a = new JSONArray(Store.read(f)); for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i)); } catch (Exception ignored) { }
        return out;
    }

    static java.io.File file(Context c, String id) { return new java.io.File(Profiles.files(c), "smart_" + id + ".json"); }

    /** Cached on the phone; people refresh every week by themselves. If asking fails (no connection), what was saved stays. */
    static List<JSONObject> items(Context c, JSONObject s, boolean refresh) {
        if (s == null) return new ArrayList<>();
        java.io.File f = file(c, s.optString("id"));
        boolean old = "person".equals(s.optString("kind")) && System.currentTimeMillis() - f.lastModified() > 7 * 86400_000L;
        if (!refresh && f.exists() && !old) return Extras.merge(c, s.optString("id"), saved(f));
        try { return ask(c, s); } catch (Exception e) { return Extras.merge(c, s.optString("id"), saved(f)); }
    }

    /** Builds the list now and saves it; throws if it couldn't. */
    static List<JSONObject> ask(Context c, JSONObject s) throws Exception {
        String from = from(s);
        boolean person = "person".equals(s.optString("kind"));
        java.util.Map<String, JSONObject> own = person && from.equals("both") ? new java.util.HashMap<>() : owned(c);
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (person) {
            for (JSONObject x : person(c, s)) {
                boolean has = own.containsKey(Store.key(x));
                if (from.equals("mine") && !has || from.equals("new") && has) continue;
                out.add(x);
            }
        } else {
            if (!from.equals("new")) for (JSONObject x : fromMine(c, s, own)) if (seen.add(Store.key(x))) out.add(x);
            if (!from.equals("mine")) for (JSONObject x : theme(c, s)) {
                if (from.equals("new") && own.containsKey(Store.key(x))) continue;
                if (seen.add(Store.key(x))) out.add(x);
            }
        }
        Store.write(file(c, s.optString("id")), new JSONArray(out).toString());
        return Extras.merge(c, s.optString("id"), out);
    }

    /** The AI picks, among what you already have, what fits the theme. */
    static List<JSONObject> fromMine(Context c, JSONObject s, java.util.Map<String, JSONObject> own) throws Exception {
        boolean mv = s.optBoolean("movies", true), tv = s.optBoolean("tv", true);
        StringBuilder b = new StringBuilder("Tema: ").append(s.optString("query")).append("\n\nTítulos:\n");
        int n = 0;
        for (JSONObject x : own.values()) {
            if (Pick.tv(x) ? !tv : !mv) continue;
            b.append(Store.key(x)).append(" | ").append(x.optString("title")).append(" (").append(x.optString("year")).append(") | ")
                    .append(android.text.TextUtils.join(", ", Pick.genres(x))).append('\n');
            if (++n >= 3000) break;
        }
        List<JSONObject> out = new ArrayList<>();
        if (n == 0) return out;
        JSONArray ids = new JSONObject(Narrator.chat(c, "Te dan un tema y los títulos que una persona ya tiene en sus listas. Escoge TODOS los que de verdad tratan ese tema, usando lo que sabes de cada uno; "
                + "no metas los que apenas se relacionan. Los más importantes primero. Responde solo JSON {\"ids\":[...]} con los ids tal como aparecen (tipo:número).", b.toString(), true)).optJSONArray("ids");
        if (ids != null) for (int i = 0; i < ids.length(); i++) { JSONObject x = own.get(ids.optString(i)); if (x != null) out.add(x); }
        return out;
    }

    static List<JSONObject> person(Context c, JSONObject s) throws Exception {
        JSONObject cr = Tmdb.get(c, "/person/" + s.optInt("person") + "/combined_credits");
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<JSONObject> raw = new ArrayList<>();
        for (String k : new String[]{"cast", "crew"}) {
            JSONArray a = cr.optJSONArray(k);
            if (a != null) for (int i = 0; i < a.length(); i++) raw.add(a.getJSONObject(i));
        }
        raw.sort((x, y) -> Double.compare(y.optDouble("popularity"), x.optDouble("popularity")));
        for (JSONObject x : raw) {
            String t = x.optString("media_type");
            if (t.equals("movie") && !s.optBoolean("movies", true)) continue;
            if (t.equals("tv") && !s.optBoolean("tv", true)) continue;
            if (x.optString("poster_path").isEmpty() || x.optString("poster_path").equals("null")) continue;
            // no talk shows, news or award galas
            String g = String.valueOf(x.optJSONArray("genre_ids"));
            if (g.contains("10767") || g.contains("10763") || g.contains("10764")) continue;
            if (x.has("job") && !x.optString("job").matches("Director|Screenplay|Writer|Creator")) continue;
            if (seen.add(t + ":" + x.optInt("id"))) out.add(Tmdb.item(t, x));
        }
        return out;
    }

    static List<JSONObject> theme(Context c, JSONObject s) throws Exception {
        boolean mv = s.optBoolean("movies", true), tv = s.optBoolean("tv", true);
        String what = mv && tv ? "películas y series" : tv ? "series" : "películas";
        String t = Narrator.chat(c, "Eres un experto en cine. Arma una lista de " + what + " sobre el tema que te den: las más reconocidas y valoradas primero, hasta " + (from(s).equals("new") ? 70 : 40) + ". "
                + "Responde solo JSON: {\"items\":[{\"title\":\"título original o en inglés\",\"year\":\"AAAA\",\"type\":\"movie|tv\"}]}", s.optString("query"), true);
        JSONArray a = new JSONObject(t).optJSONArray("items");
        List<java.util.concurrent.Future<JSONObject>> fs = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            String type = "tv".equals(x.optString("type")) ? "tv" : "movie";
            if (type.equals("movie") && !mv || type.equals("tv") && !tv) continue;
            fs.add(Tmdb.PAGES.submit(() -> Tmdb.byTitle(c, x.optString("title"), x.optString("year"), type)));
        }
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (java.util.concurrent.Future<JSONObject> f : fs) {
            try { JSONObject x = f.get(); if (x != null && seen.add(Store.key(x))) out.add(x); } catch (Exception ignored) { }
        }
        return out;
    }
}
