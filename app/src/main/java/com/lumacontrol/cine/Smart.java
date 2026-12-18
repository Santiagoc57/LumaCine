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

    static void delete(Context c, String id) {
        JSONArray a = all(c), out = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (!id.equals(a.optJSONObject(i).optString("id"))) out.put(a.optJSONObject(i));
        Store.put(c, "smart_lists", out.toString());
        new java.io.File(c.getFilesDir(), "smart_" + id + ".json").delete();
    }

    /** Works out if the text is a person; network, call off the main thread. */
    static JSONObject create(Context c, String query, boolean movies, boolean tv) throws Exception {
        JSONObject s = new JSONObject().put("id", "s" + System.currentTimeMillis()).put("query", query).put("movies", movies).put("tv", tv);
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

    static java.io.File file(Context c, String id) { return new java.io.File(c.getFilesDir(), "smart_" + id + ".json"); }

    /** Cached on the phone; refresh=true asks again (people: every week by itself, to catch new titles). */
    static List<JSONObject> items(Context c, JSONObject s, boolean refresh) {
        List<JSONObject> out = new ArrayList<>();
        if (s == null) return out;
        java.io.File f = file(c, s.optString("id"));
        boolean old = "person".equals(s.optString("kind")) && System.currentTimeMillis() - f.lastModified() > 7 * 86400_000L;
        if (!refresh && f.exists() && !old) {
            try { JSONArray a = new JSONArray(Store.read(f)); for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i)); return out; } catch (Exception ignored) { }
        }
        try {
            out = "person".equals(s.optString("kind")) ? person(c, s) : theme(c, s);
            if (!out.isEmpty()) Store.write(f, new JSONArray(out).toString());
        } catch (Exception e) {
            if (f.exists()) return items(c, s, false);
        }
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
        String t = Narrator.chat(c, "Eres un experto en cine. Arma una lista de " + what + " sobre el tema que te den: las más reconocidas y valoradas primero, hasta 40. "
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
