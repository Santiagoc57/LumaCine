package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Iterator;

/** TMDB's newer API, only for what the old one can't do: series in lists and renaming a list. Needs its own permission, approved by you on TMDB. */
final class V4 {
    static final String API = "https://api.themoviedb.org/4";

    static boolean on(Context c) { return !Store.s(c, "v4access").isEmpty(); }

    /** Throws if TMDB doesn't accept the permission any more. */
    static void check(Context c) throws Exception { Net.req("GET", API + "/account/" + who(Store.s(c, "v4access")) + "/lists?page=1", null, "Authorization", "Bearer " + Store.s(c, "v4access")); }

    static JSONObject call(String method, String path, JSONObject body, String token) throws Exception {
        try {
            return new JSONObject(new String(Net.req(method, API + path, body.toString(), "Authorization", "Bearer " + token), "UTF-8"));
        } catch (java.io.IOException e) {
            if (String.valueOf(e.getMessage()).startsWith("HTTP 401")) throw new Exception("TMDB rechazó el permiso; conéctalo otra vez en Ajustes");
            throw e;
        }
    }

    /** Step 1: a token to approve in the browser. Returns the address to open. */
    static String begin(Context c) throws Exception {
        String t = call("POST", "/auth/request_token", new JSONObject().put("redirect_to", "lumacine://auth4"), Store.s(c, "tmdb4")).getString("request_token");
        Store.put(c, "v4req", t);
        return "https://www.themoviedb.org/auth/access?request_token=" + t;
    }

    /** Step 2, after you approve it: the permission itself. */
    static void finish(Context c) throws Exception {
        JSONObject r = call("POST", "/auth/access_token", new JSONObject().put("request_token", Store.s(c, "v4req")), Store.s(c, "tmdb4"));
        Store.put(c, "v4access", r.getString("access_token"));
        Store.put(c, "v4req", "");
    }

    static void item(Context c, String list, JSONObject it, boolean in) throws Exception {
        JSONObject r = call(in ? "POST" : "DELETE", "/list/" + list + "/items",
                new JSONObject().put("items", new JSONArray().put(new JSONObject().put("media_type", it.optString("type")).put("media_id", it.optInt("id")))), Store.s(c, "v4access"));
        JSONArray a = r.optJSONArray("results");
        if (a != null && a.length() > 0 && !a.getJSONObject(0).optBoolean("success", true))
            throw new Exception(in ? "TMDB no la aceptó (¿ya estaba?)" : "TMDB no la quitó");
    }

    static void rename(Context c, String list, String name) throws Exception {
        call("PUT", "/list/" + list, new JSONObject().put("name", name), Store.s(c, "v4access"));
    }

    static void delete(Context c, String list) throws Exception { call("DELETE", "/list/" + list, new JSONObject(), Store.s(c, "v4access")); }

    /** Sends the series kept only on the phone; each one leaves the phone's copy when TMDB has it. Returns how many went. */
    static int push(Context c) {
        int n = 0;
        JSONObject all = Extras.all(c);
        for (Iterator<String> k = all.keys(); k.hasNext(); ) {
            String list = k.next();
            if (Smart.is(list)) continue;
            for (JSONObject it : Extras.of(c, list)) try {
                item(c, list, it, true);
                Extras.set(c, list, it, false);
                n++;
            } catch (Exception ignored) { }
        }
        // and what you took out here while TMDB didn't allow it
        for (String k : Store.p(c).getAll().keySet()) if (k.startsWith("hide_") && !Smart.is(k.substring(5))) for (String x : Store.s(c, k).split(",")) try {
            if (!x.startsWith("tv:")) continue;
            JSONObject it = new JSONObject().put("type", "tv").put("id", Integer.parseInt(x.substring(3)));
            item(c, k.substring(5), it, false);
            Smart.hide(c, k.substring(5), it, false);
            n++;
        } catch (Exception ignored) { }
        return n;
    }

    /** When you scored each title ("movie:550" → "2024-03-01"). Only this API tells. The first time reads everything; then, just what's new. */
    static synchronized JSONObject ratedDates(Context c) {
        java.io.File f = new java.io.File(Profiles.files(c), "rated_at.json");
        JSONObject m;
        try { m = new JSONObject(Store.read(f)); } catch (Exception e) { m = new JSONObject(); }
        String who = who(Store.s(c, "v4access"));
        if (!on(c) || who.isEmpty()) return m;
        for (String type : new String[]{"movie", "tv"}) try {
            boolean whole = m.optBoolean("whole_" + type);
            for (int p = 1, pages = 1; p <= pages; p++) {
                JSONObject r = new JSONObject(new String(Net.req("GET", API + "/account/" + who + "/" + type + "/rated?sort_by=created_at.desc&page=" + p, null, "Authorization", "Bearer " + Store.s(c, "v4access")), "UTF-8"));
                pages = r.optInt("total_pages", 1);
                JSONArray a = r.getJSONArray("results");
                boolean news = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject x = a.getJSONObject(i), ar = x.optJSONObject("account_rating");
                    if (ar == null || ar.optString("created_at").length() < 10) continue;
                    String k = type + ":" + x.optInt("id"), d = ar.optString("created_at").substring(0, 10);
                    if (!d.equals(m.optString(k))) { m.put(k, d); news = true; }
                }
                if (whole && !news) break;
            }
            m.put("whole_" + type, true);
        } catch (Exception ignored) { }
        Store.write(f, m.toString());
        return m;
    }

    /** Your id in the newer API is written inside the permission itself. */
    static String who(String token) {
        try { return new JSONObject(new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]), "UTF-8")).optString("sub"); } catch (Exception e) { return ""; }
    }
}
