package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

/**
 * Lists other people made on TMDB. TMDB has no «popular lists», so they're found through the best-known films:
 * the public lists that hold several of them, or the ones people keep as favourite. {id, name, count, hits, fav, saga?}
 */
final class Pop {
    static List<JSONObject> find(Context c, String q) {
        java.io.File f = new java.io.File(c.getCacheDir(), "popb_" + Integer.toHexString(Pick.norm(q).hashCode()) + ".json");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 3 * 86400_000L) { List<JSONObject> l = Smart.saved(f); if (!l.isEmpty()) return l; }
        List<JSONObject> seeds = new ArrayList<>(), sagas = new ArrayList<>();
        if (q.isEmpty()) {
            List<JSONObject> best = Tmdb.section(c, "pop_best", "/movie/top_rated", "movie"), now = Tmdb.section(c, "pop_seen", "/discover/movie?sort_by=vote_count.desc", "movie"),
                    kids = Tmdb.section(c, "pop_kids", "/discover/movie?sort_by=vote_count.desc&with_genres=16", "movie"), fear = Tmdb.section(c, "pop_fear", "/discover/movie?sort_by=vote_count.desc&with_genres=27", "movie");
            for (int i = 0; i < 10; i++) for (List<JSONObject> l : java.util.Arrays.asList(best, now, kids, fear)) if (i < (l == best || l == now ? 10 : 4) && i < l.size()) seeds.add(l.get(i));
        } else {
            try {
                JSONArray a = Tmdb.get(c, "/search/collection?query=" + Net.enc(q)).optJSONArray("results");
                for (int i = 0; a != null && i < Math.min(8, a.length()); i++) if (!Tmdb.s(a.getJSONObject(i), "poster_path").isEmpty())
                    sagas.add(new JSONObject().put("id", a.getJSONObject(i).optString("id")).put("name", saga(a.getJSONObject(i).optString("name"))).put("saga", true));
            } catch (Exception ignored) { }
            for (JSONObject x : Tmdb.searchAll(c, q)) if ("movie".equals(x.optString("type")) && seeds.size() < 8) seeds.add(x);
            try {
                JSONArray k = Tmdb.get(c, "/search/keyword?query=" + Net.enc(english(q))).optJSONArray("results");
                if (k != null && k.length() > 0) {
                    int kid = k.getJSONObject(0).optInt("id");
                    List<JSONObject> l = Tmdb.section(c, "pop_k" + kid, "/discover/movie?sort_by=vote_count.desc&with_keywords=" + kid, "movie");
                    seeds.addAll(l.subList(0, Math.min(14, l.size())));
                }
            } catch (Exception ignored) { }
        }
        Set<String> once = new HashSet<>();
        seeds.removeIf(x -> !once.add(Store.key(x)));
        List<Future<JSONArray>> fs = new ArrayList<>();
        // the lists come by language: page 0 stands for the ones in English
        for (JSONObject x : seeds) for (int p = 0; p <= 2; p++) {
            int pg = p;
            fs.add(Tmdb.PAGES.submit(() -> { try { String u = Tmdb.url(c, "/movie/" + x.optInt("id") + "/lists?page=" + Math.max(1, pg)); return new JSONObject(Net.get(pg == 0 ? u.replaceFirst("language=[^&]*", "language=en-US") : u)).optJSONArray("results"); } catch (Exception e) { return null; } }));
        }
        Map<String, JSONObject> all = new HashMap<>();
        for (Future<JSONArray> x : fs) try {
            JSONArray a = x.get();
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject l = a.getJSONObject(i), had = all.get(l.optString("id"));
                if (had != null) { had.put("hits", had.optInt("hits") + 1); continue; }
                all.put(l.optString("id"), new JSONObject().put("id", l.optString("id")).put("name", l.optString("name").trim()).put("count", l.optInt("item_count")).put("fav", l.optInt("favorite_count")).put("hits", 1).put("about", Tmdb.s(l, "description").isEmpty() ? 0 : 1));
            }
        } catch (Exception ignored) { }
        // your own lists are in «Mis listas»
        try { JSONArray own = Tmdb.lists(c); for (int i = 0; i < own.length(); i++) all.remove(own.optJSONObject(i).optString("id")); } catch (Exception ignored) { }
        List<JSONObject> out = rank(new ArrayList<>(all.values()), q);
        out.addAll(0, sagas);
        if (!out.isEmpty()) Store.write(f, new JSONArray(out).toString());
        return out;
    }

    static String saga(String n) { return n.replaceFirst("(?i)\\s*[-–(\\[]\\s*(la )?(colecci[oó]n|collection|saga)\\s*[)\\]]?\\s*$", "").replaceFirst("(?i)\\s+(collection|colecci[oó]n)$", "").replaceFirst("(?i)^(la )?colecci[oó]n (de )?", "").trim(); }

    /** Real lists with a name that says something, the ones people keep first; one per name. */
    static List<JSONObject> rank(List<JSONObject> l, String q) {
        List<JSONObject> out = new ArrayList<>();
        Set<String> names = new HashSet<>();
        l.sort((a, b) -> score(b) - score(a));
        String[] want = (Pick.norm(q) + " " + english(q)).trim().split("\\s+");
        for (JSONObject x : l) {
            String n = Pick.norm(x.optString("name")).replace('_', ' ').trim();
            if (n.length() < 4 || x.optInt("count") < 5 || x.optInt("count") > 1500 || !Tmdb.latin(x.optString("name"))) continue;
            if (n.matches("(mis |my )?(peliculas|pelis|cine|series|movies?|films?|todas?|all|favoritas?|lista|list|filmes|filme|filmek|filmy)( .{0,3})?")) continue;
            // somebody's own drawer, not a list for others
            if (n.matches(".*\\b(watched|seen|to watch|watchlist|my movies|my collection|movies|films|test|plex|owned|vistas?|vistos?|seriestv|filmoteca|coleccion|collection|personal|pendientes|jellyfin|emby|para ver|a ver|he visto|por ver|favou?rites?|dvds?|blu.?ray|radarr|library|kodi)\\b.*") && !n.matches(".*\\b(best|top|great|greatest|must|mejores|oscars?|imdb|academy|antes de morir)\\b.*")) continue;
            if (!q.isEmpty()) { boolean ok = false; for (String w : want) if (w.length() > 2 && !w.matches("los|las|del|una|the|and|con|por|para|peliculas?|pelis|movies?|films?") && n.contains(w)) ok = true; if (!ok) continue; }
            if (names.add(n.replaceAll("[^a-z0-9]", ""))) out.add(x);
            if (out.size() == 40) break;
        }
        return out;
    }

    /** Most public lists are named in English. */
    static String english(String q) {
        String n = " " + Pick.norm(q).trim() + " ";
        for (String[] w : new String[][]{{"navidad", "christmas"}, {"terror", "horror"}, {"guerra", "war"}, {"zombis?|zombies", "zombie"}, {"espacio", "space"}, {"viajes? en el tiempo", "time travel"}, {"vampiros?", "vampire"}, {"superheroes?", "superhero"},
                {"asesinos? en serie", "serial killer"}, {"amor|romance|romanticas?", "romance"}, {"comedias?", "comedy"}, {"animacion|animadas?", "animation"}, {"infantiles|ninos|familia", "family"}, {"suspenso", "thriller"}, {"mafia|gangsters?", "gangster"},
                {"deportes?", "sports"}, {"musicales|musica", "music"}, {"robos?|atracos?", "heist"}, {"prision|carcel", "prison"}, {"magia", "magic"}, {"dinosaurios?", "dinosaur"}, {"brujas?", "witch"}, {"fantasmas?", "ghost"}, {"extraterrestres|alienigenas?", "alien"},
                {"distopias?|distopicas?", "dystopia"}, {"halloween", "halloween"}, {"documentales", "documentary"}, {"coreanas?|corea", "korean"}, {"japonesas?|japon", "japanese"}, {"francesas?|francia", "french"}, {"ciencia ficcion", "sci-fi"}, {"clasicas?|clasicos?", "classic"}, {"mejores", "best"}})
            n = n.replaceAll(" (" + w[0] + ") ", " " + w[1] + " ");
        return n.trim();
    }

    static int score(JSONObject x) { return Math.min(60, x.optInt("fav") * 6) + x.optInt("hits") * 5 + x.optInt("about") * 4 + (Pick.norm(x.optString("name")).matches(".*\\b(best|top|greatest|must|mejores|oscars?|imdb|academy|1001|1000|afi|criterion|clasicos?|classics?|antes de morir|decada|decade|[0-9]0s|premios?|awards?|animacion|animation|terror|horror)\\b.*") ? 40 : 0); }

    /** Titles of one of them (or of a saga, in order). */
    static List<JSONObject> titles(Context c, String id, boolean saga) {
        if (!saga) return Tmdb.listAll(c, id);
        List<JSONObject> l = new ArrayList<>();
        try {
            JSONArray p = Tmdb.get(c, "/collection/" + id).optJSONArray("parts");
            for (int i = 0; p != null && i < p.length(); i++) if (!Tmdb.s(p.getJSONObject(i), "poster_path").isEmpty()) l.add(Tmdb.item("movie", p.getJSONObject(i)));
            l.sort((a, b) -> (a.optString("date").isEmpty() ? "9" : a.optString("date")).compareTo(b.optString("date").isEmpty() ? "9" : b.optString("date")));
        } catch (Exception ignored) { }
        return l;
    }
}
