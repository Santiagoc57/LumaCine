package com.lumacontrol.cine;

import android.content.Context;
import android.text.TextUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** The AI (OpenAI, or Google's for free): the "what it is and why watch it" text, its voice, and the smart search over the list. */
final class Narrator {
    static final String API = "https://api.openai.com/v1/";

    static String key(Context c) throws Exception {
        String k = Store.s(c, "openai");
        if (k.isEmpty()) throw new Exception("Falta la clave de OpenAI en Ajustes");
        return k;
    }

    /** The free one, best first: when one is busy or gone, the next. */
    static final String GAPI = "https://generativelanguage.googleapis.com/v1beta/openai/";
    static final String[] FREE = {"gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash"};

    /** Voices and covers are only in OpenAI. */
    static boolean pro(Context c) { return !Store.s(c, "openai").isEmpty(); }

    static boolean on(Context c) { return pro(c) || !Store.s(c, "gemini").isEmpty(); }

    /** Throws if that service doesn't take the key. */
    static void ping(String which, String key) throws Exception { Net.get((which.equals("gemini") ? GAPI : API) + "models", "Authorization", "Bearer " + key); }

    /** Google says 400 for a wrong key; the others, 401. */
    static boolean badKey(String error) { return error != null && (error.startsWith("HTTP 401") || error.startsWith("HTTP 403") || error.startsWith("HTTP 400") && error.toLowerCase().contains("api key")); }

    /** The JSON inside an answer, without the ```json or the words some models put around it. */
    static String only(String s) { int a = s.indexOf('{'), b = s.lastIndexOf('}'); return a < 0 || b < a ? s : s.substring(a, b + 1); }

    static String chat(Context c, String system, String user, boolean json) throws Exception {
        return say(c, new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", system))
                .put(new JSONObject().put("role", "user").put("content", user)), json);
    }

    /** To whichever AI is connected. */
    private static String say(Context c, JSONArray messages, boolean json) throws Exception {
        if (!on(c)) throw new Exception("Falta conectar una IA en Perfil → Claves, voz y país");
        JSONObject body = new JSONObject().put("messages", messages).put("reasoning_effort", "low");
        if (json) body.put("response_format", new JSONObject().put("type", "json_object"));
        if (pro(c)) return answer(API, body.put("model", model(c)), key(c), json);
        String last = "";
        for (String m : FREE) for (int i = 0; i < 2; i++) try {
            return answer(GAPI, body.put("model", m), Store.s(c, "gemini"), json);
        } catch (java.io.IOException e) {
            last = String.valueOf(e.getMessage());
            if (badKey(last)) throw new Exception("Google no acepta la clave. Revísala en Perfil → Claves, voz y país");
            // some model may not know one of the extras: once more without them
            if (i == 0 && last.startsWith("HTTP 400")) { body.remove("response_format"); body.remove("reasoning_effort"); continue; }
            if (!last.matches("(?s)HTTP (400|404|429|5).*")) throw e;
            break;
        }
        throw new Exception(last.startsWith("HTTP 429") ? "La IA gratis llegó a su límite por ahora. Prueba más tarde" : "La IA de Google no respondió. Prueba en un rato");
    }

    private static String answer(String api, JSONObject body, String key, boolean json) throws Exception {
        JSONObject r = new JSONObject(Net.post(api + "chat/completions", body.toString(), "Authorization", "Bearer " + key));
        String t = Tmdb.s(r.getJSONArray("choices").getJSONObject(0).optJSONObject("message"), "content").trim();
        if (t.isEmpty()) throw new Exception("la IA no quiso responder eso");
        return json ? only(t) : t;
    }

    static String model(Context c) { return "gpt-6-luna"; }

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

    static final String TALK = "Eres una narradora de cine que invita a ver esta película o serie. Español latino neutro, sin modismos de ningún país, en tono serio, sobrio y cercano, para leer en voz alta. "
            + "En 4 o 5 frases: presenta solo la premisa inicial y por qué vale la pena (el director, una actuación, el tono, cómo se siente verla), y cierra con una invitación breve y natural a verla. "
            + "PROHIBIDO cualquier spoiler: nada de giros, revelaciones, muertes, quién es el culpable, ni nada que pase después del primer acto. Si dudas, no lo digas. "
            + "Sin listas, sin emojis, sin títulos.";

    static String text(Context c, JSONObject it) throws Exception {
        if (!it.optString("why").isEmpty() && it.optInt("whyV") == (L.en ? 5 : 4)) return it.optString("why");
        String t = chat(c, TALK, facts(it), false);
        it.put("why", t).put("whyV", L.en ? 5 : 4);
        Store.saveItem(c, it);
        return t;
    }

    static String voice(Context c) {
        String v = Store.s(c, "voice");
        return v.isEmpty() || SettingsActivity.OLD.contains(v) ? "coral" : v;
    }

    static final String VOICE_MODEL = "gpt-audio-1.5", LANG = "es-419-serio";

    static String voiceModel(Context c) { return VOICE_MODEL; }

    /** A phrase in that voice, to choose it by ear; recorded once and kept. */
    static File sample(Context c, String voice) throws Exception {
        File dir = new File(Profiles.files(c), "voz"), f = new File(dir, "muestra_" + voice.replaceAll("[^a-z]", "") + ".mp3");
        dir.mkdirs();
        if (f.length() > 0) return f;
        JSONObject body = new JSONObject().put("model", "gpt-4o-mini-tts").put("voice", voice).put("input", "Hay películas que se ven, y otras que se quedan contigo. ¿Cuál vemos esta noche?")
                .put("response_format", "mp3").put("instructions", "Español latino neutro sin acento regional, tono serio, sobrio y elegante, dicción clara.");
        Store.write(f, Net.req("POST", API + "audio/speech", body.toString(), "Authorization", "Bearer " + key(c)));
        return f;
    }

    /** The recommendation is the same for everybody, so its audio is made once per title, language and voice, and kept. */
    static File audioFile(Context c, JSONObject it, String model) {
        File dir = new File(Profiles.files(c), "voz");
        dir.mkdirs();
        return new File(dir, (model + "_" + LANG + "_" + voice(c) + "_" + Store.key(it)).replaceAll("[^A-Za-z0-9._-]", "_") + ".mp3");
    }

    /** gpt-audio has no speed setting, so those files are played faster; the speech endpoint already bakes it in. */
    static float speed(File f) { return f.getName().startsWith("gpt-audio") ? 1.2f : 1f; }

    static File audio(Context c, JSONObject it) throws Exception {
        String m = voiceModel(c);
        File f = audioFile(c, it, m);
        if (f.length() > 0) return f;
        if (m.startsWith("gpt-audio")) {
            try {
                Store.write(f, talk(c, it, m));
                if (f.length() > 0) return f;
            } catch (Exception e) {
                // no access to the model, or it's down: the previous voice (its file has another name, so this one is tried again next time)
                Store.put(c, "voice_err", String.valueOf(e.getMessage()));
            }
            m = "gpt-4o-mini-tts";
            f = audioFile(c, it, m);
            if (f.length() > 0) return f;
        }
        JSONObject body = new JSONObject().put("model", m).put("voice", voice(c))
                .put("input", text(c, it)).put("response_format", "mp3")
                .put("speed", 1.2).put("instructions", "Voz femenina, español latino neutro sin acento regional, tono serio, sobrio y elegante, dicción clara, sin dramatizar ni exagerar, ritmo ágil.");
        Store.write(f, Net.req("POST", API + "audio/speech", body.toString(), "Authorization", "Bearer " + key(c)));
        if (f.length() == 0) throw new Exception("No se pudo guardar el audio");
        return f;
    }

    /** One call: the model thinks up the recommendation and says it. */
    static byte[] talk(Context c, JSONObject it, String model) throws Exception {
        JSONObject body = new JSONObject().put("model", model)
                .put("modalities", new JSONArray().put("text").put("audio"))
                .put("audio", new JSONObject().put("voice", voice(c)).put("format", "mp3"))
                .put("messages", new JSONArray()
                        .put(new JSONObject().put("role", "system").put("content", TALK
                                + " Habla con voz femenina, español latino neutro sin acento regional, seria, sobria y elegante, con dicción clara, sin dramatizar ni exagerar. "
                                + "Empieza directo con la recomendación, sin saludar, y no termines con preguntas ni ofreciendo más ayuda."))
                        .put(new JSONObject().put("role", "user").put("content", facts(it))));
        JSONObject r = new JSONObject(Net.post(API + "chat/completions", body.toString(), "Authorization", "Bearer " + key(c)));
        JSONObject au = r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getJSONObject("audio");
        byte[] mp3 = android.util.Base64.decode(au.getString("data"), android.util.Base64.DEFAULT);
        if (mp3.length < 2000) throw new Exception("audio vacío");
        return mp3;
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

    /** A biography that only exists in English, in Spanish; done once and kept. The same text if there's no AI. */
    static String bio(Context c, int id, String text) {
        File f = new File(Profiles.files(c), "bio_" + id + ".txt");
        if (f.exists()) try { String t = Store.read(f); if (!t.isEmpty()) return t; } catch (Exception ignored) { }
        if (L.en || !on(c)) return text;
        try {
            String t = chat(c, "Traduce esta biografía al español latino neutro y natural. No agregues ni quites datos; los títulos de películas y premios, con su nombre en español si lo tienen. Responde solo con la traducción.", text.substring(0, Math.min(4000, text.length())), false);
            Store.write(f, t);
            return t;
        } catch (Exception e) { return text; }
    }

    /** Puts a Spanish version ("es") on English reviews, in one call. Returns true if it changed anything. */
    static boolean translate(Context c, JSONArray reviews) {
        if (L.en || !on(c) || reviews.length() == 0) return false;
        JSONArray in = new JSONArray();
        for (int i = 0; i < Math.min(8, reviews.length()); i++) {
            JSONObject r = reviews.optJSONObject(i);
            String t = r.optString("content");
            if (r.has("es") || r.optString("iso_639_1", "en").equals("es")) continue;
            in.put(t.substring(0, Math.min(900, t.length())));
        }
        if (in.length() == 0) return false;
        try {
            String out = chat(c, "Traduce cada reseña al español latino neutro, natural, conservando el tono. Si es muy larga, resúmela en máximo 5 frases. "
                    + "Responde solo JSON: {\"t\":[...]} con el mismo número de elementos y en el mismo orden.", in.toString(), true);
            JSONArray t = new JSONObject(out).optJSONArray("t");
            if (t == null) return false;
            int k = 0;
            for (int i = 0; i < Math.min(8, reviews.length()) && k < t.length(); i++) {
                JSONObject r = reviews.optJSONObject(i);
                if (r.has("es") || r.optString("iso_639_1", "en").equals("es")) continue;
                r.put("es", t.optString(k++));
            }
            return true;
        } catch (Exception e) { return false; }
    }

    /** Image models this key can use, best first: the one that worked last, then any «gpt-image*» the account lists, then dall-e-3. */
    static java.util.List<String> imageModels(Context c) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (!Store.s(c, "image_model").isEmpty()) out.add(Store.s(c, "image_model"));
        try {
            JSONArray a = new JSONObject(Net.get(API + "models", "Authorization", "Bearer " + key(c))).getJSONArray("data");
            java.util.List<String> img = new java.util.ArrayList<>();
            for (int i = 0; i < a.length(); i++) { String id = a.getJSONObject(i).optString("id"); if (id.startsWith("gpt-image") && !out.contains(id)) img.add(id); }
            img.sort(java.util.Comparator.reverseOrder());
            out.addAll(img);
        } catch (Exception ignored) { }
        if (!out.contains("dall-e-3")) out.add("dall-e-3");
        return out;
    }

    /** A cinematic cover for a list, from its name (e.g. «WWII» → Second World War), cached in files/cover_<id>.png. */
    static android.graphics.Bitmap cover(Context c, String name, String id, String own) throws Exception {
        if (!pro(c)) throw new Exception("las portadas con IA necesitan la clave de OpenAI");
        String theme = !own.isEmpty() ? own : chat(c, "Convierte el nombre de una lista de películas en una descripción visual corta (en inglés) para generar su portada. "
                + "Interpreta abreviaturas (WWII = Segunda Guerra Mundial, MCU = Marvel, etc.). Responde solo la descripción, una frase.", name, false);
        String prompt = "Cinematic wide movie-collection cover art, dramatic lighting, rich film colors, no text, no letters, no logos, no real actors' faces: " + theme;
        Exception last = null;
        byte[] png = null;
        for (String m : imageModels(c)) {
            try {
                JSONObject body = new JSONObject().put("model", m).put("prompt", prompt);
                if (m.startsWith("dall-e")) body.put("size", "1792x1024").put("response_format", "b64_json");
                else body.put("size", "1536x1024");
                JSONObject d = new JSONObject(Net.post(API + "images/generations", body.toString(), "Authorization", "Bearer " + key(c))).getJSONArray("data").getJSONObject(0);
                png = d.has("b64_json") ? android.util.Base64.decode(d.getString("b64_json"), android.util.Base64.DEFAULT) : Net.req("GET", d.getString("url"), null);
                Store.put(c, "image_model", m);
                break;
            } catch (Exception e) { last = e; }
        }
        if (png == null) throw new Exception(last != null && String.valueOf(last.getMessage()).contains("verif") ? "tu cuenta de OpenAI debe verificarse para generar imágenes" : "tu cuenta de OpenAI no tiene un modelo de imágenes disponible");
        File f = new File(Profiles.files(c), "cover_" + id + ".png");
        Store.write(f, png);
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = 2;
        return android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
    }

    /** Reads a photo or screenshot (poster, TV, cinema listing, a friend's chat…) and returns the films/series it shows. */
    static JSONArray identify(Context c, android.graphics.Bitmap img) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        img.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, bo);
        String b64 = android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
        JSONArray content = new JSONArray()
                .put(new JSONObject().put("type", "text").put("text", "¿Qué películas o series aparecen en esta imagen? Puede ser un póster, una pantalla, una cartelera, una lista o un chat: usa también el texto que la acompañe (nombre, año, reparto, plataforma). "
                        + "Incluye solo las que reconozcas con seguridad; si la imagen es de un solo título, devuelve uno solo. "
                        + "Responde solo JSON: {\"items\":[{\"title\":\"título original o en inglés\",\"year\":\"AAAA o vacío\",\"type\":\"movie|tv\"}]}. Si no hay ninguna, items vacío."))
                .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + b64)));
        String t = say(c, new JSONArray().put(new JSONObject().put("role", "user").put("content", content)), true);
        JSONArray a = new JSONObject(t).optJSONArray("items");
        return a == null ? new JSONArray() : a;
    }
}
