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
    static SharedPreferences p(Context c) { return Profiles.data(c); }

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
    private static File memFile;

    static synchronized void ensure(Context c) {
        File f = new File(Profiles.files(c), "list.json");
        if (mem != null && f.equals(memFile) && f.lastModified() == memMod) return;
        memFile = f;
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
        File f = new File(Profiles.files(c), "list.json");
        write(f, a.toString());
        memFile = f;
        remember(l, f.lastModified());
    }

    static synchronized void pending(Context c, JSONObject it, boolean include, JSONArray origins) {
        List<JSONObject> rows = list(c);
        boolean removed = rows.removeIf(x -> key(it).equals(key(x)));
        if (include) try {
            JSONObject copy = new JSONObject(it.toString());
            copy.put("lists", origins == null ? new JSONArray() : origins);
            rows.add(0, copy);
        } catch (Exception e) { return; }
        if (include || removed) saveList(c, rows);
    }

    /** Removing Watchlist must leave any other selected sources intact. */
    static synchronized void watchSource(Context c, JSONObject it, boolean on) {
        if (on && (!Tmdb.sources(c).contains("w") || Ui.seen(it))) return;
        JSONObject old = find(c, key(it));
        JSONArray sources = old == null ? null : old.optJSONArray("lists");
        JSONArray keep = new JSONArray();
        for (int i = 0; sources != null && i < sources.length(); i++)
            if (!"w".equals(sources.optString(i))) keep.put(sources.optString(i));
        if (on) keep.put("w");
        if (old != null || on) pending(c, old == null ? it : old, keep.length() > 0, keep);
    }

    static synchronized void saveItem(Context c, JSONObject item) {
        List<JSONObject> l = list(c);
        for (int i = 0; i < l.size(); i++) if (key(l.get(i)).equals(key(item))) {
            JSONArray sources = l.get(i).optJSONArray("lists");
            if (sources != null) try { item.put("lists", sources); } catch (Exception ignored) { }
            l.set(i, item);
            saveList(c, l);
            return;
        }
    }

    /** Only refresh metadata. A queued lookup must not restore a removed row or overwrite membership. */
    static synchronized void mergeDetails(Context c, List<JSONObject> refreshed) {
        if (refreshed.isEmpty()) return;
        List<JSONObject> rows = list(c);
        boolean changed = false;
        for (JSONObject it : refreshed) {
            JSONObject row = idx.get(key(it)), d = it.optJSONObject("details");
            if (row == null || d == null || !country(c).equals(d.optString("cc"))) continue;
            JSONObject prior = row.optJSONObject("details");
            if (prior != null && prior.optLong("checkedAt") >= d.optLong("checkedAt")) continue;
            try { row.put("details", d); changed = true; } catch (Exception ignored) { }
        }
        if (changed) saveList(c, rows);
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

    static synchronized void updateDiaryScore(Context c, String key, double value) {
        JSONArray rows = diary(c);
        for (int i = rows.length() - 1; i >= 0; i--) {
            JSONObject row = rows.optJSONObject(i);
            if (row != null && key.equals(row.optString("key"))) {
                try { row.put("score", value); put(c, "diary", rows.toString()); } catch (Exception ignored) { }
                break;
            }
        }
    }

    static synchronized void undoDiary(Context c, String key, String date) {
        if (date.isEmpty()) return; // No local transaction: leave historical entries alone.
        JSONArray rows = diary(c);
        for (int i = rows.length() - 1; i >= 0; i--) {
            JSONObject row = rows.optJSONObject(i);
            if (row != null && key.equals(row.optString("key")) && date.equals(row.optString("date"))) {
                rows.remove(i);
                put(c, "diary", rows.toString());
                return;
            }
        }
    }

    static synchronized void logSeen(Context c, JSONObject it, double score) {
        logSeen(c, it, score, java.time.LocalDate.now().toString());
    }

    static synchronized void logSeen(Context c, JSONObject it, double score, String date) {
        if (date.isEmpty()) return;
        try {
            JSONObject d = it.optJSONObject("details");
            JSONObject e = new JSONObject().put("key", key(it)).put("type", it.optString("type")).put("id", it.optInt("id"))
                    .put("title", it.optString("title")).put("year", it.optString("year")).put("poster", it.optString("poster"))
                    .put("backdrop", it.optString("backdrop")).put("genres", it.optJSONArray("genres") == null ? new org.json.JSONArray() : it.optJSONArray("genres"))
                    .put("date", date).put("score", score).put("mood", mood(c, it))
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
