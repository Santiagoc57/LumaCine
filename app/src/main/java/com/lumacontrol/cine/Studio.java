package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Searching by who made it: «pixar», «películas de marvel», «studio ghibli». */
final class Studio {
    /** Names people mean as a studio: their films go before titles that merely contain the word. */
    static final Set<String> KNOWN = new HashSet<>(Arrays.asList("pixar", "disney", "walt disney", "marvel", "dc", "dc comics", "lucasfilm", "dreamworks", "ghibli", "warner", "warner bros", "universal",
            "paramount", "columbia", "sony", "fox", "20th century", "20th century fox", "searchlight", "a24", "blumhouse", "illumination", "lionsgate", "mgm", "metro goldwyn mayer", "aardman", "laika",
            "legendary", "focus features", "miramax", "new line", "new line cinema", "touchstone", "tristar", "netflix", "hbo", "bbc", "national geographic", "nat geo", "hanna barbera", "nickelodeon",
            "cartoon network", "toei", "toho", "madhouse", "mappa", "bones", "working title", "studiocanal", "gaumont", "pathe", "amblin", "bad robot", "syncopy", "plan b", "neon", "mubi", "orion", "rko", "hammer", "caracol", "rcn"));
    static final Set<String> TAIL = new HashSet<>(Arrays.asList("studio", "studios", "estudio", "estudios", "pictures", "films", "film", "animation", "entertainment", "productions", "producciones", "cinema", "cine"));

    /** «Películas de Pixar» and «Studio Ghibli» → pixar, ghibli. */
    static String clean(String q) {
        String s = Pick.norm(q).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        s = s.replaceFirst("^(las |los )?(peliculas|pelis|series|documentales) (de |del )?", "").replaceFirst("^(el |los )?(studio|studios|estudio|estudios) (de |del )?", "");
        if (!KNOWN.contains(s)) { String t = s.replaceFirst(" (studio|studios|estudio|estudios|pictures|films|animation|entertainment)$", ""); if (KNOWN.contains(t)) s = t; }
        return s.equals("nat geo") ? "national geographic" : s;
    }

    static boolean known(String q) { return KNOWN.contains(clean(q)); }

    /** Is that company the one meant? For the famous ones any of its branches; for the rest, its very name. */
    static boolean same(String company, String studio) {
        String n = Pick.norm(company).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (KNOWN.contains(studio)) return (" " + n + " ").contains(" " + studio + " ");
        if (n.equals(studio)) return true;
        if (!n.startsWith(studio + " ")) return false;
        for (String w : n.substring(studio.length() + 1).split(" ")) if (!TAIL.contains(w)) return false;
        return true;
    }

    private static java.io.File file(Context c, String s) { return new java.io.File(c.getCacheDir(), "studio_" + s.replace(' ', '_') + ".json"); }

    /** What was already brought for that studio; never asks. */
    static List<JSONObject> saved(Context c, String q) { java.io.File f = file(c, clean(q)); return f.exists() ? Smart.saved(f) : new ArrayList<>(); }

    /** Its films and series, best known first; kept for three days. Empty if no such studio. */
    static List<JSONObject> titles(Context c, String q) {
        String s = clean(q);
        if (s.length() < 2) return new ArrayList<>();
        java.io.File f = file(c, s);
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 3 * 24 * 3600_000L) return Smart.saved(f);
        ExecutorService ex = Executors.newFixedThreadPool(5);
        try {
            Set<Integer> ids = new LinkedHashSet<>();
            for (int pg = 1; pg <= 2; pg++) {
                JSONObject r = Tmdb.get(c, "/search/company?page=" + pg + "&query=" + Net.enc(s));
                JSONArray a = r.optJSONArray("results");
                for (int i = 0; a != null && i < a.length() && ids.size() < 25; i++) if (same(a.getJSONObject(i).optString("name"), s)) ids.add(a.getJSONObject(i).optInt("id"));
                if (pg >= r.optInt("total_pages", 1)) break;
            }
            if (ids.isEmpty()) return new ArrayList<>();
            String with = Net.enc(android.text.TextUtils.join("|", ids));
            List<Future<JSONArray>> jobs = new ArrayList<>();
            for (int i = 1; i <= 12; i++) {
                String type = i <= 8 ? "movie" : "tv";
                int pg = i <= 8 ? i : i - 8;
                jobs.add(ex.submit(() -> Tmdb.get(c, "/discover/" + type + "?include_adult=false&sort_by=vote_count.desc&page=" + pg + "&with_companies=" + with).optJSONArray("results")));
            }
            List<JSONObject> out = new ArrayList<>();
            boolean whole = true;
            for (int i = 0; i < jobs.size(); i++) {
                JSONArray a = null;
                try { a = jobs.get(i).get(); } catch (Exception e) { whole = false; }
                for (int k = 0; a != null && k < a.length(); k++) {
                    JSONObject x = a.getJSONObject(k);
                    if (!x.isNull("poster_path") && !x.optString("poster_path").isEmpty()) out.add(Tmdb.item(i < 8 ? "movie" : "tv", x).put("votes", x.optInt("vote_count")));
                }
            }
            out.sort((x, y) -> y.optInt("votes") - x.optInt("votes"));
            if (whole && !out.isEmpty()) Store.write(f, new JSONArray(out).toString());
            return out;
        } catch (Exception e) { return saved(c, q); }
        finally { ex.shutdown(); }
    }

    /** The studio's titles first, then the rest, none twice. */
    static List<JSONObject> first(List<JSONObject> studio, List<JSONObject> rest) {
        Set<String> had = new HashSet<>();
        List<JSONObject> out = new ArrayList<>();
        for (List<JSONObject> l : Arrays.asList(studio, rest)) for (JSONObject x : l) if (had.add(Store.key(x))) out.add(x);
        return out;
    }
}
