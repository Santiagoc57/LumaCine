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

    /** Where you are, in two letters. */
    static String country(Context c) { return s(c, "country", "CO").toUpperCase(java.util.Locale.ROOT); }

    static String key(JSONObject o) { return o.optString("type") + ":" + o.optInt("id"); }

    /** The list is read from disk once and kept in memory (every poster asks «is it in my list?»). */
    static List<JSONObject> mem;
    static java.util.Map<String, JSONObject> idx = new java.util.HashMap<>();
    static long memMod = -1;

    static synchronized void ensure(Context c) {
        File f = new File(c.getFilesDir(), "list.json");
        if (mem != null && f.lastModified() == memMod) return;
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(read(f));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (Exception ignored) { }
        remember(out, f.lastModified());
    }

    static void remember(List<JSONObject> l, long mod) {
        mem = new ArrayList<>(l);
        java.util.Map<String, JSONObject> m = new java.util.HashMap<>();
        for (JSONObject o : l) m.put(key(o), o);
        idx = m;
        memMod = mod;
    }

    static synchronized List<JSONObject> list(Context c) {
        ensure(c);
        return new ArrayList<>(mem);
    }

    static synchronized void saveList(Context c, List<JSONObject> l) {
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        File f = new File(c.getFilesDir(), "list.json");
        write(f, a.toString());
        remember(l, f.lastModified());
    }

    static synchronized void saveItem(Context c, JSONObject item) {
        List<JSONObject> l = list(c);
        for (int i = 0; i < l.size(); i++) if (key(l.get(i)).equals(key(item))) l.set(i, item);
        saveList(c, l);
    }

    static synchronized JSONObject find(Context c, String key) {
        ensure(c);
        return idx.get(key);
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
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(b); o.getFD().sync(); } catch (IOException e) { tmp.delete(); return; }
        if (!tmp.renameTo(f)) tmp.delete();
    }

    static String mood(Context c, JSONObject it) {
        try { return new JSONObject(s(c, "moods", "{}")).optString(key(it)); } catch (Exception e) { return ""; }
    }

    static void setMood(Context c, JSONObject it, String m) {
        try { put(c, "moods", new JSONObject(s(c, "moods", "{}")).put(key(it), m).toString()); } catch (Exception ignored) { }
        try {
            org.json.JSONArray d = diary(c);
            for (int i = d.length() - 1; i >= 0; i--) if (d.getJSONObject(i).optString("key").equals(key(it))) { d.getJSONObject(i).put("mood", m); break; }
            put(c, "diary", d.toString());
        } catch (Exception ignored) { }
    }

    // ---------- diary: everything you mark as seen, with date, score, mood, genres, runtime, director ----------
    static org.json.JSONArray diary(Context c) {
        try { return new org.json.JSONArray(s(c, "diary", "[]")); } catch (Exception e) { return new org.json.JSONArray(); }
    }

    static synchronized void logSeen(Context c, JSONObject it, double score) {
        try {
            JSONObject d = it.optJSONObject("details");
            JSONObject e = new JSONObject().put("key", key(it)).put("type", it.optString("type")).put("id", it.optInt("id"))
                    .put("title", it.optString("title")).put("year", it.optString("year")).put("poster", it.optString("poster"))
                    .put("backdrop", it.optString("backdrop")).put("genres", it.optJSONArray("genres") == null ? new org.json.JSONArray() : it.optJSONArray("genres"))
                    .put("date", java.time.LocalDate.now().toString()).put("score", score).put("mood", mood(c, it))
                    .put("runtime", d == null ? 0 : d.optInt("runtime")).put("director", d == null ? "" : d.optString("director"));
            org.json.JSONArray a = diary(c);
            // marked and scored the same day is one entry
            for (int i = a.length() - 1; i >= 0; i--) if (a.getJSONObject(i).optString("key").equals(key(it)) && a.getJSONObject(i).optString("date").equals(e.optString("date"))) {
                if (score <= 0) e.put("score", a.getJSONObject(i).optDouble("score", 0));
                a.remove(i);
            }
            a.put(e);
            put(c, "diary", a.toString());
        } catch (Exception ignored) { }
    }
}
