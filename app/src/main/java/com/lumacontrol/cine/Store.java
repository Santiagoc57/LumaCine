package com.lumacontrol.cine;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Settings (keys, widget state) in prefs; the watchlist as JSON in a file. Everything stays on the phone. */
final class Store {
    static SharedPreferences p(Context c) { return c.getSharedPreferences("cine", Context.MODE_PRIVATE); }

    static String s(Context c, String k) { return p(c).getString(k, ""); }

    static String s(Context c, String k, String def) { String v = s(c, k); return v.isEmpty() ? def : v; }

    static void put(Context c, String k, String v) { p(c).edit().putString(k, v).apply(); }

    static String key(JSONObject o) { return o.optString("type") + ":" + o.optInt("id"); }

    static synchronized List<JSONObject> list(Context c) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(read(new File(c.getFilesDir(), "list.json")));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (Exception ignored) { }
        return out;
    }

    static synchronized void saveList(Context c, List<JSONObject> l) {
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        write(new File(c.getFilesDir(), "list.json"), a.toString());
    }

    static synchronized void saveItem(Context c, JSONObject item) {
        List<JSONObject> l = list(c);
        for (int i = 0; i < l.size(); i++) if (key(l.get(i)).equals(key(item))) l.set(i, item);
        saveList(c, l);
    }

    static JSONObject find(Context c, String key) {
        for (JSONObject o : list(c)) if (key(o).equals(key)) return o;
        return null;
    }

    static String read(File f) throws IOException {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int n = 0;
            while (n < b.length) { int r = in.read(b, n, b.length - n); if (r < 0) break; n += r; }
        }
        return new String(b, StandardCharsets.UTF_8);
    }

    static void write(File f, String s) { write(f, s.getBytes(StandardCharsets.UTF_8)); }

    static void write(File f, byte[] b) {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(b); } catch (IOException e) { return; }
        tmp.renameTo(f);
    }

    static String mood(Context c, JSONObject it) {
        try { return new JSONObject(s(c, "moods", "{}")).optString(key(it)); } catch (Exception e) { return ""; }
    }

    static void setMood(Context c, JSONObject it, String m) {
        try { put(c, "moods", new JSONObject(s(c, "moods", "{}")).put(key(it), m).toString()); } catch (Exception ignored) { }
    }
}
