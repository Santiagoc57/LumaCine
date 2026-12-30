package com.lumacontrol.cine;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/** These apps aren't in a store: once a day this looks at the project's public releases on GitHub and offers the new version. Nothing about you or the phone is sent. */
final class Update {
    private static final String OWNER = "Santiagoc57", REPO = "LumaCine", TAG = "cine", NAME = "MOVIE FILMS";
    static final String RELEASES = "https://github.com/" + OWNER + "/" + REPO + "/releases";
    private static final long DAY = 86400_000L;
    private Update() { }

    static boolean preview() { return !"com.lumacontrol.cine".equals(BuildConfig.APPLICATION_ID); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("luma_update", Context.MODE_PRIVATE); }

    /** On opening the app: quiet, at most once a day, and silent for three days after «Después». */
    static void auto(Activity a) {
        if (preview()) return;
        long now = System.currentTimeMillis(), last = prefs(a).getLong("checked", 0);
        if (now >= last && now - last < DAY) return;
        new Thread(() -> {
            try {
                String[] n = latest();
                prefs(a).edit().putLong("checked", now).apply();
                if (n == null || !newer(n[0], BuildConfig.VERSION_NAME) || n[0].equals(prefs(a).getString("later", "")) && now < prefs(a).getLong("until", 0)) return;
                a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed()) { if (a.hasWindowFocus()) show(a, n); else prefs(a).edit().remove("checked").apply(); } });
            } catch (Exception ignored) { } // no network: next time
        }).start();
    }

    /** «Buscar versión nueva»: always answers. */
    static void now(Activity a) {
        if (preview()) {
            Toast.makeText(a, "Las versiones de prueba se actualizan por separado.", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(a, "Buscando…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String[] n = null; boolean ok = true;
            try { n = latest(); } catch (Exception e) { ok = false; }
            String[] r = n; boolean fine = ok;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (r != null && newer(r[0], BuildConfig.VERSION_NAME)) show(a, r);
                else Toast.makeText(a, !fine ? "No pude mirar. Revisa tu conexión" : r == null ? "No encontré una versión publicada de MOVIE FILMS." : "Ya tienes la última versión", Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private static void show(Activity a, String[] n) {
        new AlertDialog.Builder(a, Ui.alert()).setTitle(NAME + " " + n[0])
                .setMessage((n[2].isEmpty() ? "" : n[2] + "\n\n") + "Se baja con tu navegador. Al terminar, ábrela y toca «Actualizar». Tus datos se quedan.")
                .setPositiveButton("Descargar", (d, w) -> { try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(n[1]))); } catch (Exception e) { Toast.makeText(a, "No encontré un navegador", Toast.LENGTH_LONG).show(); } })
                .setNegativeButton("Después", (d, w) -> prefs(a).edit().putString("later", n[0]).putLong("until", System.currentTimeMillis() + 3 * DAY).apply())
                .show();
    }

    private static String[] latest() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.github.com/repos/" + OWNER + "/" + REPO + "/releases?per_page=100").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Luma"); c.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            if (c.getResponseCode() != 200) throw new java.io.IOException("HTTP " + c.getResponseCode());
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int r;
            try (InputStream in = c.getInputStream()) {
                while ((r = in.read(b)) > 0) {
                    if (o.size() + r > (4 << 20)) throw new java.io.IOException("Release metadata too large");
                    o.write(b, 0, r);
                }
            }
            return pick(o.toString("UTF-8"));
        } finally { c.disconnect(); }
    }

    /** Accept only the exact path and asset name produced by our release workflow. */
    static String[] pick(String json) throws Exception {
        JSONArray releases = new JSONArray(json);
        String[] best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject x = releases.optJSONObject(i);
            if (x == null || x.optBoolean("draft", true) || x.optBoolean("prerelease", true)) continue;
            String tag = x.optString("tag_name");
            if (!tag.startsWith(TAG + "-v")) continue;
            String v = tag.substring(TAG.length() + 2);
            if (!v.matches("[0-9]{1,9}([.][0-9]{1,9}){1,2}") || best != null && !newer(v, best[0])) continue;
            String file = "LumaCine-" + v + ".apk";
            String expected = RELEASES + "/download/" + tag + "/" + file;
            JSONArray assets = x.optJSONArray("assets");
            for (int k = 0; assets != null && k < assets.length(); k++) {
                JSONObject a = assets.optJSONObject(k);
                if (a == null || !"uploaded".equals(a.optString("state")) || !file.equals(a.optString("name"))
                        || !expected.equals(a.optString("browser_download_url"))) continue;
                best = new String[]{v, expected, x.isNull("body") ? "" : x.optString("body").trim()};
                break;
            }
        }
        return best;
    }

    /** 1.10 is newer than 1.9. */
    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) { int p = num(x, i), q = num(y, i); if (p != q) return p > q; }
        return false;
    }
    private static int num(String[] s, int i) { try { return i < s.length ? Integer.parseInt(s[i].replaceAll("\\D", "")) : 0; } catch (Exception e) { return 0; } }
}
