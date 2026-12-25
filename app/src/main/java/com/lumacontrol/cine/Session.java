package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import java.io.File;
import org.json.JSONObject;

/** Leaving: only the account, or everything there is on this phone. */
final class Session {
    /** What belongs to the account and not to the phone. */
    static final String[] MINE = {"session", "account", "user", "avatar", "v4access", "v4req", "req_token", "tmdb_bad", "v4_bad", "lists_json", "synced", "seen_at", "cache_mine", "cache_watch",
            "current", "w_current", "w_current_json", "w_shown_json", "w_pinned_json", "ai_ids"};

    static void out(Activity a) {
        Ui.dialog(a, "¿Cerrar sesión?").setMessage("Tus listas y notas siguen guardadas en TMDB. En este teléfono quedan tu diario, tus claves y tus opciones.")
                .setPositiveButton("Cerrar sesión", (d, w) -> {
                    Remind.toast(a, "Cerrando…");
                    Context c = a.getApplicationContext();
                    new Thread(() -> {
                        revoke(c);
                        for (String k : MINE) Store.put(c, k, "");
                        for (String f : new String[]{"list.json", "rated.json", "rated_at.json", "recommended2.json", "watched.json"}) new File(c.getFilesDir(), f).delete();
                        drop(c.getCacheDir(), "sec_");
                        Ui.MINE.clear();
                        Ui.WATCH.clear();
                        Store.put(c, "home_built", "");
                        CineWidget.refresh(c);
                        a.runOnUiThread(() -> WelcomeActivity.start(a, true));
                    }).start();
                }).setNegativeButton("Cancelar", null).show();
    }

    static void wipe(Activity a) {
        Ui.dialog(a, "¿Borrar todo?").setMessage("Se borran de este teléfono tu diario, tus claves, tus opciones y las voces guardadas, y no se puede deshacer. Si los quieres, guarda antes una copia.\n\nTus listas y notas siguen en tu cuenta de TMDB.")
                .setPositiveButton("Borrar todo", (d, w) -> {
                    Context c = a.getApplicationContext();
                    new Thread(() -> { revoke(c); c.getSystemService(android.app.ActivityManager.class).clearApplicationUserData(); }).start();
                }).setNegativeButton("Cancelar", null).show();
    }

    /** TMDB forgets this phone's permission; without internet it stays, but nobody has it any more. */
    private static void revoke(Context c) {
        try { if (!Store.s(c, "session").isEmpty()) Net.req("DELETE", Tmdb.url(c, "/authentication/session"), new JSONObject().put("session_id", Store.s(c, "session")).toString()); } catch (Exception ignored) { }
        try { if (V4.on(c)) V4.call("DELETE", "/auth/access_token", new JSONObject().put("access_token", Store.s(c, "v4access")), Store.s(c, "tmdb4")); } catch (Exception ignored) { }
    }

    /** Another language: titles, synopses and lists come again from TMDB in that one. */
    static void relang(Context c) {
        for (String f : new String[]{"rated.json", "recommended2.json", "watched.json"}) new File(c.getFilesDir(), f).delete();
        for (String s : new String[]{"sec_", "popb_", "popc_"}) drop(c.getCacheDir(), s);
        java.util.List<JSONObject> l = Store.list(c);
        for (JSONObject o : l) { o.remove("details"); o.remove("why"); }
        Store.saveList(c, l);
        Store.p(c).edit().putString("synced", "0").putString("home_built", "").putString("w_current_json", "").putString("w_shown_json", "").commit();
    }

    static void drop(File dir, String start) { File[] l = dir.listFiles((d, n) -> n.startsWith(start)); if (l != null) for (File f : l) f.delete(); }
}
