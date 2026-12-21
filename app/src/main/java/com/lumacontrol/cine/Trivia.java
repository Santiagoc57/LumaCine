package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** «Curiosidades»: how it was made, taken only from its Wikipedia article (without the plot) and told in Spanish by the AI. Kept once made. */
final class Trivia {
    static File file(Context c, JSONObject it) { return new File(c.getFilesDir(), "trivia_" + it.optString("type") + it.optInt("id") + ".json"); }

    static boolean can(Context c, JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        return file(c, it).exists() || !Store.s(c, "openai").isEmpty() && d != null && !d.optString("imdb").isEmpty();
    }

    /** {c:[…], url} or null if not made yet. */
    static JSONObject saved(Context c, JSONObject it) { try { File f = file(c, it); return f.exists() ? new JSONObject(Store.read(f)) : null; } catch (Exception e) { return null; } }

    static JSONObject make(Context c, JSONObject it) throws Exception {
        JSONObject had = saved(c, it);
        if (had != null) return had;
        String[] page = article(it.optJSONObject("details").optString("imdb"));
        JSONObject out = new JSONObject().put("c", new JSONArray());
        if (page != null) {
            String text = strip(page[1]);
            if (text.length() > 600) {
                String r = Narrator.chat(c, "Del artículo que te paso sobre una película o serie, saca las 4 curiosidades más llamativas de cómo se hizo: rodaje, reparto, efectos, música, premios, anécdotas. "
                        + "Usa ÚNICAMENTE datos que estén en el texto; no agregues nada de tu memoria. PROHIBIDO contar la trama, el final o cualquier spoiler. Español latino neutro, una frase cada una, máximo 24 palabras. "
                        + "Responde solo JSON {\"c\":[\"…\"]}. Si el texto no trae curiosidades, c vacío.", it.optString("title") + "\n\n" + text, true);
                JSONArray a = new JSONObject(r).optJSONArray("c");
                if (a != null) out.put("c", a);
            }
            out.put("url", page[0]);
        }
        Store.write(file(c, it), out.toString());
        return out;
    }

    /** Wikipedia asks programs to say they are one, instead of passing for a browser. */
    private static String wiki(String u) throws Exception { return Net.get(u, "User-Agent", "MovieInfoClient/2.0 (Android)"); }

    /** {address, text} of its article, found by its IMDb number so it can't be another film. */
    private static String[] article(String imdb) throws Exception {
        if (!imdb.matches("tt\\d+")) return null;
        JSONArray s = new JSONObject(wiki("https://www.wikidata.org/w/api.php?action=query&list=search&format=json&srsearch=haswbstatement:P345=" + imdb)).getJSONObject("query").getJSONArray("search");
        if (s.length() == 0) return null;
        String q = s.getJSONObject(0).optString("title");
        JSONObject links = new JSONObject(wiki("https://www.wikidata.org/w/api.php?action=wbgetentities&props=sitelinks&format=json&sitefilter=enwiki%7Ceswiki&ids=" + q)).getJSONObject("entities").getJSONObject(q).optJSONObject("sitelinks");
        for (String w : new String[]{"en", "es"}) {
            JSONObject l = links == null ? null : links.optJSONObject(w + "wiki");
            if (l == null) continue;
            JSONObject pages = new JSONObject(wiki("https://" + w + ".wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&format=json&redirects=1&titles=" + Net.enc(l.optString("title")))).getJSONObject("query").getJSONObject("pages");
            String t = pages.getJSONObject(pages.keys().next()).optString("extract");
            if (t.length() > 1500) return new String[]{"https://" + w + ".wikipedia.org/wiki/" + Net.enc(l.optString("title").replace(' ', '_')), t};
        }
        return null;
    }

    /** Only the parts about how it was made: never the plot, nor the lists at the end. */
    static String strip(String t) {
        StringBuilder made = new StringBuilder(), rest = new StringBuilder();
        for (String s : ("\n== Intro ==\n" + t).split("\n(?=== [^=])")) {
            String h = s.trim().split("\n")[0].replace("=", "").trim().toLowerCase(java.util.Locale.ROOT);
            if (h.matches(".*(plot|synopsis|premise|episodes|characters|argumento|sinopsis|trama|personajes|episodios|temporadas|ending|analysis|themes|references|notes|see also|external|bibliograph|further|sources|referencias|notas|enlaces|véase).*")) continue;
            if (h.matches(".*(production|development|filming|casting|music|legacy|accolades|awards|producci|rodaje|desarrollo|música|premios|legado|effects|soundtrack|cast|reparto).*")) made.append(s).append('\n'); else rest.append(s).append('\n');
        }
        String a = made.toString().trim(), b = rest.toString().trim();
        String all = (a.length() > 9000 ? a.substring(0, 9000) : a) + "\n" + (b.length() > 2500 ? b.substring(0, 2500) : b);
        return all.trim();
    }
}
