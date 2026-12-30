package com.lumacontrol.cine;

import android.app.Application;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Keeps the last crash (time, screen, stack) in files/crash.txt for local debugging only. Reports never attach it. */
public class App extends Application {
    @Override protected void attachBaseContext(android.content.Context c) { super.attachBaseContext(c); L.init(this); }

    /** The app has just started and no screen was shown yet. */
    static boolean fresh = true;
    static long began;

    @Override public void onCreate() {
        super.onCreate();
        began = android.os.SystemClock.elapsedRealtime();
        Profiles.init(this);
        GoogleStore.schedule(this);
        Ui.loadSaved(this);
        Ui.tell(this);
        // the first versions only had this cinema: whoever was already using them keeps it
        if (Store.s(this, "cine_set").isEmpty()) { Store.put(this, "cine_set", "1"); if (Tmdb.connected(this) && Store.s(this, "cine").isEmpty()) Store.put(this, "cine", "medellin/vizcaya"); }
        // the row «Lo mejor» has another name: it keeps the order and filters you gave it
        for (String k : new String[]{"rowsort_", "rowtypes_", "rowgen_"}) { String v = Store.s(this, k + "Lo mejor"); if (!v.isEmpty()) { Store.put(this, k + "Mejor calificadas", v); Store.put(this, k + "Lo mejor", ""); } }
        // read your list and tidy the cache before the first screen needs them
        new Thread(() -> { try { Store.ensure(this); Img.trim(this); oldVoices(); Backup.auto(this, false); Cloud.start(this); } catch (Throwable ignored) { } }, "warmup").start();
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String head = "MOVIE FILMS " + BuildConfig.VERSION_NAME + " · " + new java.util.Date() + " · Android " + android.os.Build.VERSION.RELEASE + " · " + android.os.Build.MODEL + "\n\n";
                Store.write(new java.io.File(getFilesDir(), "crash.txt"), head + sw);
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    /** Recordings made with the previous voice aren't used any more. */
    private void oldVoices() {
        java.io.File[] fs = new java.io.File(getFilesDir(), "voz").listFiles();
        if (fs != null) for (java.io.File f : fs) if (f.getName().contains("_es-CO_")) f.delete();
    }

    static boolean online(android.content.Context c) {
        android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
