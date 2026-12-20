package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Iterator;

/** TMDB's newer API, only for what the old one can't do: series in lists and renaming a list. Needs its own permission, approved by you on TMDB. */
final class V4 {
    static final String API = "https://api.themoviedb.org/4";

    static boolean on(Context c) { return !Store.s(c, "v4access").isEmpty(); }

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
        return n;
    }
}
