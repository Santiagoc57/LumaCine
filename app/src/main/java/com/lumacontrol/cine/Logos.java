package com.lumacontrol.cine;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Which platform each title is on, with its logo. Asked once per title and kept three days. */
final class Logos {
    private static final ExecutorService POOL = Ui.pool(5);
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Map<String, JSONObject> MAP = new ConcurrentHashMap<>();
    private static boolean read;
    static synchronized void detach() { read = false; MAP.clear(); }

    private static java.io.File file(Context c) { return new java.io.File(Profiles.files(c), "logos.json"); }

    private static synchronized void open(Context c) {
        if (read) return;
        read = true;
        try {
            JSONObject m = new JSONObject(Store.read(file(c)));
            for (java.util.Iterator<String> k = m.keys(); k.hasNext(); ) { String x = k.next(); if (fresh(m.getJSONObject(x))) MAP.put(x, m.getJSONObject(x)); }
        } catch (Exception ignored) { }
    }

    /** Another country: other platforms. */
    static synchronized void reset(Context c) { MAP.clear(); file(c).delete(); }

    private static synchronized void save(Context c) { try { Store.write(file(c), new JSONObject(MAP).toString()); } catch (Exception ignored) { } }

    private static boolean fresh(JSONObject x) { return System.currentTimeMillis() - x.optLong("t") < 3 * 86400_000L; }

    /** These posters show their platform. */
    static List<JSONObject> mark(List<JSONObject> l) { for (JSONObject x : l) try { x.put("onplat", true); } catch (Exception ignored) { } return l; }

    /** Finds out the ones not known yet; «done» runs on the screen's thread, also at once if nothing was missing. */
    static void fill(Context ctx, List<JSONObject> l, Runnable done) {
        Context c = Profiles.capture(ctx);
        POOL.submit(() -> {
            if (!Profiles.current(c)) return;
            open(c);
            List<JSONObject> miss = new ArrayList<>();
            for (JSONObject it : l) { JSONObject x = MAP.get(Store.key(it)); if (x == null || !fresh(x)) miss.add(it); }
            if (miss.isEmpty()) { H.post(done); return; }
            AtomicInteger left = new AtomicInteger(miss.size());
            String region = Store.country(c);
            for (JSONObject it : miss) POOL.submit(() -> {
                try {
                    JSONObject r = Tmdb.get(c, "/" + it.optString("type") + "/" + it.optInt("id") + "/watch/providers").optJSONObject("results"), cc = r == null ? null : r.optJSONObject(region);
                    JSONArray f = cc == null ? null : cc.optJSONArray("flatrate"), out = new JSONArray();
                    for (int i = 0; f != null && i < f.length(); i++) {
                        JSONObject x = f.getJSONObject(i);
                        if (x.optString("provider_name").toLowerCase().contains("channel")) continue;
                        out.put(new JSONObject().put("n", Plat.clean(x.optString("provider_name"))).put("l", x.optString("logo_path")).put("i", x.optInt("provider_id")));
                    }
                    if (!Profiles.current(c) || !region.equals(Store.country(c))) return;
                    MAP.put(Store.key(it), new JSONObject().put("t", System.currentTimeMillis()).put("p", out));
                } catch (Exception ignored) { }
                int n = left.decrementAndGet();
                if (!Profiles.current(c)) return;
                if (n == 0) { save(c); H.post(done); } else if (n % 15 == 0) H.post(done);
            });
        });
    }

    static List<JSONObject> all(JSONObject it) {
        List<JSONObject> out = new ArrayList<>();
        JSONObject x = MAP.get(Store.key(it));
        JSONArray a = x == null ? null : x.optJSONArray("p");
        for (int i = 0; a != null && i < a.length(); i++) out.add(a.optJSONObject(i));
        return out;
    }

    /** The one to show: the platform you're filtering by, else one you have, else the main one. */
    static JSONObject of(Context c, JSONObject it) {
        List<JSONObject> l = all(it);
        String want = it.optString("plat");
        for (JSONObject x : l) if (x.optString("n").equals(want)) return x;
        Set<String> mine = Plat.mine(c);
        for (JSONObject x : l) if (mine.contains(x.optString("n"))) return x;
        return l.isEmpty() ? null : l.get(0);
    }

    static String name(Context c, JSONObject it) { JSONObject x = of(c, it); return x == null ? "" : x.optString("n"); }

    static void into(Context c, ImageView iv, String path, int w) {
        Bitmap hit = Img.MEM.get("w92" + path + "@" + w);
        if (hit != null) { iv.setImageBitmap(hit); return; }
        POOL.submit(() -> { Bitmap b = Img.get(c, path, "w92", w); if (b != null) H.post(() -> iv.setImageBitmap(b)); });
    }
}
