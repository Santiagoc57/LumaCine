package com.lumacontrol.cine;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;

/** The legacy profile keeps its original files. New accounts and signed-out screens get separate stores. */
final class Profiles {
    static final String GUEST = "_guest";
    private static volatile String active;

    private static SharedPreferences index(Context c) { return c.getSharedPreferences("profiles", 0); }
    private static SharedPreferences prefs(Context c, String scope) { return c.getSharedPreferences("cine" + scope, 0); }

    static synchronized void init(Context c) {
        SharedPreferences i = index(c);
        String name = i.getString("active", null);
        if (name == null) {
            SharedPreferences old = prefs(c, "");
            String owner = old.getString("account", "");
            boolean signed = owner.matches("[0-9]+") && !old.getString("session", "").isEmpty();
            name = signed ? "" : GUEST;
            // A previously logged-out installation has no provable owner. Do not hand its diary to a new account.
            i.edit().putString("legacyOwner", signed ? owner : "").putString("active", name).commit();
        }
        active = name;
    }

    static String scope(Context c) {
        if (c instanceof Frozen) return ((Frozen) c).scope;
        if (c instanceof Base && ((Base) c).profile != null) return ((Base) c).profile;
        return active == null ? "" : active;
    }

    static boolean current(Context c) { return active == null || active.equals(scope(c)); }

    private static final class Frozen extends ContextWrapper {
        final String scope;
        Frozen(Context c) { super(c.getApplicationContext()); scope = Profiles.scope(c); }
    }
    static Context capture(Context c) { return new Frozen(c); }

    static SharedPreferences data(Context c) { return prefs(c, scope(c)); }
    static File files(Context c) { return dir(c.getFilesDir(), scope(c)); }
    static File cache(Context c) { return dir(c.getCacheDir(), scope(c)); }
    private static File dir(File root, String name) {
        if (name.isEmpty()) return root;
        File f = new File(root, "profile" + name);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    static String nameFor(String account, String legacy) {
        if (!account.matches("[0-9]+")) throw new IllegalArgumentException();
        return account.equals(legacy) ? "" : "_" + account;
    }

    static synchronized void login(Context c, String account, String user, String session, String token) throws IOException {
        SharedPreferences old = data(c);
        if (!current(c) || token.isEmpty() || !token.equals(old.getString("req_token", ""))) throw new IOException();
        String previous = old.getString("account", "");
        if (!previous.isEmpty() && !account.equals(previous)) throw new IOException("Cierra sesión antes de cambiar de cuenta.");
        String next = nameFor(account, index(c).getString("legacyOwner", ""));
        SharedPreferences selected = prefs(c, next);
        SharedPreferences.Editor e = selected.edit().putString("tmdb", old.getString("tmdb", ""))
                .putString("session", session).putString("account", account).putString("user", user)
                .remove("req_token").remove("home_built").putString("synced", "0");
        if (old.contains("welcome")) e.putString("welcome", old.getString("welcome", ""));
        if (!selected.contains("country") && old.contains("country")) e.putString("country", old.getString("country", ""));
        if (!e.commit()) throw new IOException();
        change(c, next);
        if (c instanceof Base) ((Base) c).profile = next;
        prefs(c, GUEST).edit().clear().commit();
        Ui.loadSaved(c);
    }

    static synchronized void logout(Context c) throws IOException {
        if (!current(c)) return;
        SharedPreferences.Editor edit = data(c).edit();
        for (String k : new String[]{"session", "v4access", "req_token", "v4req", "tmdb", "tmdb4", "rapid", "openai", "gemini", "omdb"})
            edit.remove(k);
        if (!edit.commit() || !prefs(c, GUEST).edit().clear().commit()) throw new IOException();
        change(c, GUEST);
    }

    private static void change(Context c, String next) throws IOException {
        if (!index(c).edit().putString("active", next).commit()) throw new IOException();
        active = next;
        Ui.MINE.clear();
        Ui.WATCH.clear();
        Ui.FAVS.clear();
        Ui.SEEN.clear();
        Ui.lastTap = null;
        Ui.ctx = null;
        Ui.live = null;
        Ui.sel = null;
        Suggest.reset();
        Taste.reset();
        Logos.detach();
    }
}
