package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;

/** The soundtrack of a title with its 30-second samples, from Apple's public music catalogue. Kept a month. */
final class Music {
    /** {name, artist, art, url, tracks:[{name, clip}]}; no «tracks» if there's no album that is surely this one. */
    static JSONObject of(Context c, JSONObject it) throws Exception {
        File f = new File(c.getCacheDir(), "music_" + it.optString("type") + it.optInt("id") + ".json");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 30 * 86400_000L) return new JSONObject(Store.read(f));
        JSONObject d = it.optJSONObject("details"), out = new JSONObject();
        String original = d == null ? "" : d.optString("original"), by = "";
        JSONArray crew = d == null ? null : d.optJSONArray("crew");
        for (int i = 0; crew != null && i < crew.length(); i++) if ("Música".equals(crew.optJSONObject(i).optString("job"))) by += " " + crew.optJSONObject(i).optString("name");
        JSONObject best = null;
        int top = 0;
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        if (Tmdb.latin(original)) names.add(original);
        names.add(english(c, it));
        names.add(it.optString("title"));
        names.remove("");
        for (String n : names) {
            JSONArray a = new JSONObject(Net.get("https://itunes.apple.com/search?media=music&entity=album&limit=25&country=US&term=" + Net.enc(n + " soundtrack"))).optJSONArray("results");
            for (int i = 0; a != null && i < a.length(); i++) {
                int s = score(a.getJSONObject(i), n, by, it.optString("year"), Pick.tv(it));
                if (s > top) { top = s; best = a.getJSONObject(i); }
            }
            if (top >= 20) break;
        }
        if (best != null) {
            JSONArray t = new JSONObject(Net.get("https://itunes.apple.com/lookup?entity=song&country=US&id=" + best.optLong("collectionId"))).optJSONArray("results"), tr = new JSONArray();
            for (int i = 0; t != null && i < t.length(); i++) if ("track".equals(t.getJSONObject(i).optString("wrapperType"))) tr.put(new JSONObject().put("name", t.getJSONObject(i).optString("trackName")).put("by", t.getJSONObject(i).optString("artistName")).put("clip", t.getJSONObject(i).optString("previewUrl")));
            out.put("name", best.optString("collectionName")).put("artist", best.optString("artistName")).put("url", best.optString("collectionViewUrl"));
            if (tr.length() > 0) out.put("tracks", tr);
        }
        Store.write(f, out.toString());
        return out;
    }

    /** Albums are named in English more often than in Japanese or Korean. */
    private static String english(Context c, JSONObject it) {
        try { return Tmdb.s(new JSONObject(Net.get(Tmdb.url(c, "/" + it.optString("type") + "/" + it.optInt("id")).replaceFirst("language=[^&]*", "language=en-US"))), Pick.tv(it) ? "name" : "title"); } catch (Exception e) { return ""; }
    }

    /** 0 = not this one. Its name must start the album's, and the composer or the year must agree. */
    static int score(JSONObject al, String title, String by, String year, boolean tv) {
        String n = " " + Pick.norm(al.optString("collectionName")).replaceAll("[^a-z0-9]+", " ").trim() + " ", t = Pick.norm(title).replaceAll("[^a-z0-9]+", " ").trim();
        if (t.isEmpty() || !n.startsWith(" " + t + " ") && !n.startsWith(" the " + t + " ")) return 0;
        String rest = n.substring(n.indexOf(t) + t.length()).trim();
        boolean score = Pick.norm(al.optString("primaryGenreName")).contains("soundtrack") || rest.matches(".*(soundtrack|motion picture|original score|music from).*");
        if (!score || al.optInt("trackCount") < 4 || rest.matches(".*(tribute|karaoke|inspired|piano version|cover|lullab|8 bit|lofi).*")) return 0;
        // «Dune Part Two» isn't the album of «Dune»
        if (rest.matches("^(part|vol|volume|chapter|ii|iii|iv|2|3|4|5)\\b.*") && !tv) return 0;
        String artist = Pick.norm(al.optString("artistName"));
        boolean who = false;
        for (String w : Pick.norm(by).trim().split("\\s+")) if (w.length() > 3 && artist.contains(w)) who = true;
        int gap = 99;
        try { gap = Math.abs(Integer.parseInt(al.optString("releaseDate").substring(0, 4)) - Integer.parseInt(year)); } catch (Exception ignored) { }
        if (!who && gap > (tv ? 8 : 1)) return 0;
        return (who ? 20 : 0) + (gap <= 1 ? 6 : gap <= 3 ? 2 : 0) + (rest.contains("motion picture") || rest.contains("original") ? 3 : 0) + 1;
    }
}
