package com.lumacontrol.cine;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.JSONObject;
import java.io.OutputStream;
import java.util.*;

/** Your diary, emojis, chosen lists and options in one file, never the keys; by hand, or every week in a folder of yours. */
final class Backup {
    static final long WEEK = 7 * 86400_000L;
    static final int KEEP = 4;
    /** What stays on this phone: keys, sessions and the folder's own data. */
    static final Set<String> SECRET = new HashSet<>(Arrays.asList("theme_told", "tmdb", "openai", "gemini", "omdb", "rapid", "tmdb4", "v4access", "v4req", "session", "account", "req_token",
            "home_none", "auto_dir", "auto_last", "auto_files", "auto_err", "tmdb_bad", "v4_bad", "omdb_bad", "openai_bad", "gemini_bad", "rapid_bad", "welcome"));

    static byte[] make(Context c) throws Exception {
        JSONObject out = new JSONObject().put("app", "luma-cine").put("version", BuildConfig.VERSION_NAME);
        for (Map.Entry<String, ?> e : Store.p(c).getAll().entrySet()) if (!SECRET.contains(e.getKey()) && e.getValue() instanceof String) out.put(e.getKey(), e.getValue());
        return out.toString().getBytes("UTF-8");
    }

    // for the copy in Drive (see Cloud)
    static final long DAY = 86400_000L;
    static final String TYPE = "application/json", FILE = "Luma-Cine-", EXT = ".json";
    static boolean free() { return true; }
    /** Saved, read again and compared: a copy that can't be opened is not a copy. */
    static void write(Context c, Uri u) throws Exception {
        byte[] b = make(c);
        try (OutputStream o = c.getContentResolver().openOutputStream(u, "wt")) { o.write(b); }
        java.io.ByteArrayOutputStream r = new java.io.ByteArrayOutputStream();
        try (java.io.InputStream in = c.getContentResolver().openInputStream(u)) { byte[] k = new byte[65536]; for (int n; (n = in.read(k)) > 0; ) r.write(k, 0, n); }
        if (!Arrays.equals(b, r.toByteArray())) throw new java.io.IOException();
    }

    static boolean due(long last, long now) { return now - last >= WEEK || last > now; }

    static long last(Context c) { try { return Long.parseLong(Store.s(c, "auto_last", "0")); } catch (NumberFormatException e) { return 0; } }

    /** Saves one if a week has passed, and removes the oldest of its own beyond the last four. */
    static synchronized boolean auto(Context c, boolean now) {
        String dir = Store.s(c, "auto_dir");
        if (dir.isEmpty() || !now && !due(last(c), System.currentTimeMillis())) return false;
        try {
            Uri tree = Uri.parse(dir), folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            byte[] data = make(c);
            Uri f = DocumentsContract.createDocument(c.getContentResolver(), folder, "application/json", "luma-cine-" + java.time.LocalDate.now() + ".json");
            try (OutputStream o = c.getContentResolver().openOutputStream(f)) { o.write(data); }
            List<String> mine = new ArrayList<>(Arrays.asList(Store.s(c, "auto_files").split("\n")));
            mine.remove("");
            mine.add(f.toString());
            while (mine.size() > KEEP) try { DocumentsContract.deleteDocument(c.getContentResolver(), Uri.parse(mine.remove(0))); } catch (Exception ignored) { }
            Store.put(c, "auto_files", String.join("\n", mine));
            Store.put(c, "auto_last", String.valueOf(System.currentTimeMillis()));
            Store.put(c, "auto_err", "");
            return true;
        } catch (Exception e) {
            Store.put(c, "auto_err", "1");
            return false;
        }
    }

    /** «Carpeta» of content://…/tree/primary%3ADocuments%2FLuma → Luma */
    static String folder(String tree) {
        String s = Uri.decode(tree);
        s = s.substring(Math.max(s.lastIndexOf('/'), s.lastIndexOf(':')) + 1);
        return s.isEmpty() ? "tu carpeta" : s;
    }
}
