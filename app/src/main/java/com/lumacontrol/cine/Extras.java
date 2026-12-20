package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Titles you added by hand that TMDB can't keep: series in its lists (it only takes films) and anything in a smart list. Kept on the phone. */
final class Extras {
    static synchronized JSONObject all(Context c) {
        try { return new JSONObject(Store.s(c, "list_extras", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static List<JSONObject> of(Context c, String list) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = all(c).optJSONArray(list);
        if (a != null) for (int i = 0; i < a.length(); i++) out.add(a.optJSONObject(i));
        return out;
    }

    static synchronized void set(Context c, String list, JSONObject it, boolean in) throws Exception {
        JSONObject m = all(c);
        JSONArray out = new JSONArray(), a = m.optJSONArray(list);
        if (in) out.put(new JSONObject(it.toString()));
        if (a != null) for (int i = 0; i < a.length(); i++) if (!Store.key(a.optJSONObject(i)).equals(Store.key(it))) out.put(a.optJSONObject(i));
        m.put(list, out);
        Store.put(c, "list_extras", m.toString());
    }

    static boolean has(Context c, String list, JSONObject it) {
        for (JSONObject x : of(c, list)) if (Store.key(x).equals(Store.key(it))) return true;
        return false;
    }

    /** Yours first, then the rest, without repeats. */
    static List<JSONObject> merge(Context c, String list, List<JSONObject> l) {
        List<JSONObject> out = of(c, list);
        Set<String> seen = new HashSet<>();
        for (JSONObject x : out) seen.add(Store.key(x));
        if (Smart.is(list)) seen.addAll(Smart.hidden(c, list));
        for (JSONObject x : l) if (seen.add(Store.key(x))) out.add(x);
        return out;
    }
}
