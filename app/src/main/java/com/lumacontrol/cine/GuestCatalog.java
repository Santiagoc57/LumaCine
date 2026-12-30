package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Public film metadata only. Nothing here is read from a profile, its search history or its lists. */
final class GuestCatalog {
    private GuestCatalog() {}

    static final String[] ART = {"gEU2QniE6E77NI6lCU6MxlNBvIx", "gGEsBPAijhVUFoiNpgZXqRVWJt2", "d5iIlFn5s0ImszYzBPb8JPIfbXD", "39wmItIWsg5sZMyRUHLkWBcuVCM", "1pdfLvkbY9ohJlCjQH2CZjjYVvJ",
                "7IiTTgloJzvGI1TAYymCfbfl3vT", "ztkUQFLlC19CCMYHW9o1zWhJRNq", "uDO8zWDhfWwoFdKS4fzkUJt0Rf0", "3bhkrj58Vtu7enYsRolD1fZdja1", "49WJfeN0moxb9IPfGn8AIqMGskD",
                "f89U3ADr1oiB1s9GkdPOEpXUk5H", "arw2vcBveWOVZr6pxd9XTd1TdQa", "6oom5QYQ2yQTMJIbnvbkBL9cHo6", "udDclJoHjfjb8Ekgsd4FDteOkCU", "oYuLEt3zVCKq57qu2F8dT7NIa6f",
                "1XS1oqL89opfnbLl8WnZY1O1uJx", "ty8TGRuvJLPUmAR1H1nRIsgwvim", "qJ2tW6WMUDux911r6m7haRef0WH", "hlLXt2tOPT6RRnjiUmoxyG1LTFi", "pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK"};

    // An editorial starting shelf, with short original recommendations in both languages.
    // Art is shared with the welcome wall. The name, year and description also work offline.
    private static final String[][] PICKS = {
        {"157336","Interstellar","Interestelar","2014","169","Christopher Nolan","0",
            "Una misión espacial donde cada hora lejos de casa tiene un precio.","A space mission where every hour away from home comes at a price."},
        {"129","Spirited Away","El viaje de Chihiro","2001","125","Hayao Miyazaki","3",
            "Una niña debe aprender las reglas de una casa de baños para espíritus.","A girl has to learn the rules of a bathhouse for spirits."},
        {"496243","Parasite","Parásitos","2019","132","Bong Joon Ho","1",
            "Dos familias y una casa convierten una comedia de engaños en un thriller.","Two families and one house turn a comedy of deception into a thriller."},
        {"438631","Dune","Duna","2021","155","Denis Villeneuve","15",
            "Intriga política y enormes paisajes desérticos en el planeta Arrakis.","Political intrigue and vast desert landscapes on the planet Arrakis."},
        {"313369","La La Land","La La Land","2016","128","Damien Chazelle","7",
            "Una actriz y un pianista intentan hacer sitio al amor entre dos carreras.","An actor and a pianist try to make room for love between two careers."},
        {"603","The Matrix","Matrix","1999","136","Lana & Lilly Wachowski","10",
            "Un programador empieza a sospechar que su realidad tiene código fuente.","A programmer begins to suspect his reality has source code."},
        {"13","Forrest Gump","Forrest Gump","1994","142","Robert Zemeckis","11",
            "Varias décadas de historia pasan ante los ojos de un narrador inesperado.","Decades of history unfold through the eyes of an unlikely storyteller."},
        {"27205","Inception","El origen","2010","148","Christopher Nolan","14",
            "Un atraco dentro de un sueño pone a prueba el sentido del tiempo.","A heist inside a dream puts your sense of time to the test."},
        {"238","The Godfather","El padrino","1972","175","Francis Ford Coppola","8",
            "Una saga familiar sobre la distancia entre heredar el poder y quererlo.","A family saga about the gap between inheriting power and wanting it."},
        {"597","Titanic","Titanic","1997","194","James Cameron","16",
            "Un romance entre dos mundos a bordo de un barco que parecía invencible.","A romance across class lines aboard a ship that seemed invincible."},
        {"155","The Dark Knight","El caballero de la noche","2008","152","Christopher Nolan","17",
            "Un adversario imprevisible obliga a Gotham a elegir entre seguridad y principios.","An unpredictable adversary makes Gotham choose between safety and principle."},
        {"120","The Lord of the Rings: The Fellowship of the Ring","El señor de los anillos: La comunidad del anillo","2001","178","Peter Jackson","12",
            "El primer tramo de un viaje en el que nadie puede cargar solo con el anillo.","The first leg of a journey where no one can carry the ring alone."},
        {"550","Fight Club","El club de la pelea","1999","139","David Fincher","19",
            "Una sátira oscura sobre el consumo y la necesidad de pertenecer.","A dark satire about consumption and the need to belong."},
        {"680","Pulp Fiction","Tiempos violentos","1994","154","Quentin Tarantino","18",
            "Los desencuentros de varios personajes se cruzan en un relato fuera de orden.","A series of near misses ties together a story told out of order."},
        {"475557","Joker","Guasón","2019","122","Todd Phillips","13",
            "Un drama psicológico sobre un comediante aislado en una ciudad hostil.","A psychological drama about an isolated comedian in a hostile city."},
        {"841","Dune","Duna","1984","137","David Lynch","-1",
            "La versión de 1984 de Arrakis destaca por sus decorados y su tono surrealista.","The 1984 take on Arrakis stands out for its set design and surreal tone."}
    };

    static List<JSONObject> local(String typed) {
        List<JSONObject> results = new ArrayList<>();
        Suggest.Query q = new Suggest.Query(typed);
        for (String[] row : PICKS) {
            try {
                int art = Integer.parseInt(row[6]);
                JSONObject it = new JSONObject().put("type", "movie").put("id", Integer.parseInt(row[0]))
                        .put("title", row[L.en ? 1 : 2]).put("orig", row[L.en ? 2 : 1])
                        .put("year", row[3]).put("duration", Integer.parseInt(row[4])).put("director", row[5])
                        .put("overview", row[L.en ? 8 : 7]).put("poster", art < 0 ? "" : "/" + ART[art] + ".jpg");
                if (q.full.isEmpty() || q.rank(new Suggest.Known(it), false) >= 0 || row[3].equals(q.full)
                        || Suggest.tier(Suggest.plain(row[5]), q.terms) > 0 && (!q.dated() || row[3].equals(q.year))) results.add(it);
            } catch (org.json.JSONException e) { throw new IllegalStateException(e); }
        }
        return q.full.isEmpty() ? results : Suggest.sort(results, typed);
    }

    static final class Page {
        final List<JSONObject> items;
        final int total;
        Page(List<JSONObject> items, int total) { this.items = items; this.total = total; }
    }

    static boolean available(Context c) { return !BuildConfig.GUEST_ORIGIN.isEmpty() || Tmdb.available(c); }

    static JSONObject action(String action) throws org.json.JSONException {
        return new JSONObject().put("action", action).put("language", L.en ? "en-US" : "es-ES");
    }

    // A 429 from the shared catalog also stops the rest of the current detail batches.
    private static volatile long retryAfter;
    static boolean limited() { return android.os.SystemClock.elapsedRealtime()<retryAfter; }

    static JSONObject request(JSONObject data) throws Exception {
        if (BuildConfig.GUEST_ORIGIN.isEmpty() || limited()) throw new java.io.IOException();
        try { return new JSONObject(Net.post(BuildConfig.GUEST_ORIGIN + "/movies", data.toString())); }
        catch (java.io.IOException e) {
            if ("HTTP 429".equals(e.getMessage())) retryAfter=android.os.SystemClock.elapsedRealtime()+30_000;
            throw e;
        }
    }

    static JSONObject searchBody(Suggest.Query q, int page) throws org.json.JSONException {
        JSONObject body = action(q.full.isEmpty() ? "trending" : "search").put("page", page);
        if (!q.full.isEmpty()) body.put("title", q.title);
        if (q.dated()) body.put("year", Integer.parseInt(q.year));
        return body;
    }

    static List<JSONObject> online(Context context, String typed) throws Exception {
        return page(context, typed, 1).items;
    }

    static Page page(Context context, String typed, int number) throws Exception {
        Suggest.Query q = new Suggest.Query(typed);
        JSONObject response;
        if (!BuildConfig.GUEST_ORIGIN.isEmpty()) {
            response = request(searchBody(q, number));
            // Numbers can be part of the title itself, e.g. Blade Runner 2049.
            if (number == 1 && q.dated() && response.getJSONArray("results").length() == 0) {
                JSONObject literal = action("search").put("page", 1).put("title", q.full);
                List<JSONObject> exact = parse(request(literal), typed).items;
                exact.removeIf(movie -> !q.literal(new Suggest.Known(movie)));
                return new Page(exact, 1);
            }
        } else {
            String path = q.full.isEmpty() ? "/trending/movie/week?page=" + number
                    : Tmdb.searchPath(q, "movie", false).replaceFirst("page=1&", "page=" + number + "&");
            response = Tmdb.get(context, path);
        }
        return parse(response, typed);
    }

    static Page parse(JSONObject response, String typed) throws Exception {
        JSONArray hits = response.getJSONArray("results");
        List<JSONObject> results = new ArrayList<>();
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (int i = 0; i < hits.length(); i++) {
            JSONObject raw = hits.optJSONObject(i);
            if (raw == null || raw.optBoolean("adult") || raw.optInt("id") <= 0) continue;
            JSONObject film = Tmdb.item("movie", raw);
            if (!film.optString("title").isEmpty() && ids.add(film.optInt("id"))) results.add(film);
        }
        return new Page(typed.trim().isEmpty() ? results : Suggest.sort(results, typed),
                Math.max(1, Math.min(500, response.optInt("total_pages", 1))));
    }

    private static JSONObject details(Context c, JSONObject item, String region) throws Exception {
        if (!BuildConfig.GUEST_ORIGIN.isEmpty()) {
            int id = item.getInt("id");
            JSONObject detail = request(action("film").put("id",id).put("region",region));
            if (id != detail.optInt("id")) throw new java.io.IOException();
            if (detail.optJSONObject("offers")!=null) detail.put("offersAt",System.currentTimeMillis());
            return detail;
        }
        JSONObject copy = new JSONObject(item.toString());
        Tmdb.details(c, copy);
        return copy.getJSONObject("details");
    }

    static void enrich(Context c, JSONObject item, String region) throws Exception {
        if (GuestOffers.current(item,region)!=null) return;
        if (item.optInt("duration")>0) {
            item.put("details", new JSONObject().put("runtime",item.getInt("duration")).put("director",item.optString("director")));
            return;
        }
        if (!available(c)) return;
        JSONObject detail = details(c,item,region);
        if (detail.has("id")) {
            JSONObject card = Tmdb.item("movie",detail);
            for (String k : new String[]{"overview","backdrop","poster","date","year","title","orig","tmdbVote"})
                if (card.has(k) && !card.optString(k).isEmpty()) item.put(k,card.get(k));
        }
        item.put("details",detail);
    }

    /** Pass only the identity and display fields to the private sign-in activity. */
    static JSONObject pending(JSONObject it) throws org.json.JSONException {
        if (it == null || !"movie".equals(it.optString("type")) || it.optInt("id") <= 0 || it.optString("title").trim().isEmpty())
            throw new org.json.JSONException("Invalid movie");
        JSONObject out = new JSONObject().put("type","movie").put("id",it.getInt("id"));
        for (String field : new String[]{"title","year","poster","orig","backdrop"}) out.put(field, it.optString(field));
        return out;
    }
}
