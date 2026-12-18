package com.lumacontrol.cine;

import android.content.Context;
import android.text.TextUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** OpenAI: the "what it is and why watch it" text, its voice, and the smart search over the list. */
final class Narrator {
    static final String API = "https://api.openai.com/v1/";

    static String key(Context c) throws Exception {
        String k = Store.s(c, "openai");
        if (k.isEmpty()) throw new Exception("Falta la clave de OpenAI en Ajustes");
        return k;
    }

    static String chat(Context c, String system, String user, boolean json) throws Exception {
        JSONObject body = new JSONObject().put("model", model(c))
                .put("messages", new JSONArray()
                        .put(new JSONObject().put("role", "system").put("content", system))
                        .put(new JSONObject().put("role", "user").put("content", user)));
        if (model(c).startsWith("gpt-5") || model(c).startsWith("gpt-6")) body.put("reasoning_effort", "low");
        if (json) body.put("response_format", new JSONObject().put("type", "json_object"));
        JSONObject r = new JSONObject(Net.post(API + "chat/completions", body.toString(), "Authorization", "Bearer " + key(c)));
        return r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim();
    }

    static String model(Context c) {
        String m = Store.s(c, "model");
        return m.isEmpty() || SettingsActivity.OLD.contains(m) ? "gpt-6-luna" : m;
    }

    static String facts(JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        String[] r = Pick.rates(it);
        return "Título: " + it.optString("title") + " (" + it.optString("year") + ")\n"
                + "Tipo: " + (Pick.tv(it) ? "serie" : "película") + " · " + Pick.length(it) + "\n"
                + "Géneros: " + TextUtils.join(", ", Pick.genres(it)) + "\n"
                + (d == null ? "" : "Dirección/creación: " + d.optString("director") + "\nReparto: " + Pick.join(d.optJSONArray("cast"), ", ") + "\n")
                + "Notas: IMDb " + r[0] + ", Rotten Tomatoes " + r[1] + ", Metascore " + r[2] + ", FilmAffinity " + r[3] + "\n"
                + "Sinopsis: " + it.optString("overview");
    }

    static String text(Context c, JSONObject it) throws Exception {
        if (!it.optString("why").isEmpty()) return it.optString("why");
        String t = chat(c, "Eres una amiga cinéfila colombiana que recomienda qué ver. Escribe en español de Colombia, natural y cálido, para ser leído en voz alta. "
                + "En 4 o 5 frases: de qué va (sin spoilers) y por qué vale la pena verla. Menciona algo concreto (director, reparto, tono o una nota). "
                + "Sin listas, sin emojis, sin títulos.", facts(it), false);
        it.put("why", t);
        Store.saveItem(c, it);
        return t;
    }

    static String voice(Context c) {
        String v = Store.s(c, "voice");
        return v.isEmpty() || SettingsActivity.OLD.contains(v) ? "coral" : v;
    }

    static File audio(Context c, JSONObject it) throws Exception {
        File f = new File(c.getCacheDir(), "voz2_" + voice(c) + "_" + Store.key(it).replace(':', '_') + ".mp3");
        if (f.exists() && f.length() > 0) return f;
        String t = text(c, it);
        JSONObject body = new JSONObject().put("model", Store.s(c, "tts", "gpt-4o-mini-tts")).put("voice", voice(c))
                .put("input", t).put("response_format", "mp3")
                .put("instructions", "Voz de mujer colombiana, acento colombiano neutro (bogotano), cálida y cercana, ritmo pausado, como recomendándole una película a un amigo.");
        Store.write(f, Net.req("POST", API + "audio/speech", body.toString(), "Authorization", "Bearer " + key(c)));
        return f;
    }

    /** Asks the model which titles of the list fit a free-text search ("segunda guerra mundial"). Returns keys like movie:123. */
    static List<String> search(Context c, String q) throws Exception {
        StringBuilder b = new StringBuilder("Búsqueda: ").append(q).append("\n\nLista:\n");
        for (JSONObject it : Store.list(c)) {
            String o = it.optString("overview");
            b.append(Store.key(it)).append(" | ").append(it.optString("title")).append(" (").append(it.optString("year")).append(") | ")
                    .append(TextUtils.join(", ", Pick.genres(it))).append(" | ").append(o.length() > 160 ? o.substring(0, 160) : o).append('\n');
        }
        String r = chat(c, "Filtras la lista de películas y series del usuario. Devuelve solo JSON {\"ids\":[...]} con los ids (formato tipo:número, "
                + "tal como aparecen) de los títulos que encajan con la búsqueda, ordenados por relevancia, máximo 30. Usa lo que sabes de cada título, no solo la sinopsis.",
                b.toString(), true);
        JSONArray a = new JSONObject(r).optJSONArray("ids");
        List<String> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }
}
