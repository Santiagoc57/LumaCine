package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The platforms you pay for, chosen once: what's in them goes first everywhere. */
final class Plat {
    /** «Amazon Prime Video with Ads» and «Amazon Prime Video» are the same one for you. */
    static String clean(String n) { return n.replaceFirst("(?i) (standard |basic )?with ads$", "").replaceFirst("(?i) (amazon|apple tv) channel$", "").trim(); }

    static Set<String> mine(Context c) {
        Set<String> s = new LinkedHashSet<>(Arrays.asList(Store.s(c, "my_plat").split("\\|")));
        s.remove("");
        return s;
    }

    /** For TMDB's filters; empty if you haven't chosen any. */
    static String filter(Context c) { String ids = Store.s(c, "my_plat_ids"); return ids.isEmpty() ? "" : "&with_watch_providers=" + ids.replace("|", "%7C"); }

    /** Platforms where it's included (not rent or buy). */
    static List<String> where(JSONObject it) {
        List<String> l = new ArrayList<>();
        JSONObject d = it.optJSONObject("details");
        JSONArray a = d == null ? null : d.optJSONArray("providers");
        if (a != null) for (int i = 0; i < a.length(); i++) { String n = clean(a.optJSONObject(i).optString("name")); if (!l.contains(n)) l.add(n); }
        return l;
    }

    static List<String> where(JSONObject it, String country) {
        return Tmdb.freshOffers(it, country) ? where(it) : new ArrayList<>();
    }

    static boolean has(JSONObject it, Set<String> mine) { return !mine.isEmpty() && !java.util.Collections.disjoint(where(it), mine); }

    /** What you can watch now first, keeping the order otherwise. */
    static List<JSONObject> first(Context c, List<JSONObject> l) {
        Set<String> m = mine(c);
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject x : l) if (has(x, m)) out.add(x);
        for (JSONObject x : l) if (!has(x, m)) out.add(x);
        return out;
    }

    /** What there is in your country, the most used first, with TMDB's numbers. */
    static Map<String, Set<Integer>> load(Context c) throws Exception {
        String region = Store.country(c);
        Map<String, Set<Integer>> ids = new LinkedHashMap<>();
        List<Object[]> all = new ArrayList<>();
        for (String t : new String[]{"movie", "tv"}) {
            JSONArray r = Tmdb.get(c, "/watch/providers/" + t + "?watch_region=" + region).getJSONArray("results");
            for (int i = 0; i < r.length(); i++) {
                JSONObject x = r.getJSONObject(i), pr = x.optJSONObject("display_priorities");
                String n = x.optString("provider_name");
                // shops to rent or buy aren't a subscription
                if (n.matches("(?i).*(channel|google play|apple tv store|amazon video|rakuten|microsoft).*")) continue;
                all.add(new Object[]{pr == null ? x.optInt("display_priority", 999) : pr.optInt(region, 999), clean(n), x.optInt("provider_id")});
            }
        }
        all.sort((x, y) -> (Integer) x[0] - (Integer) y[0]);
        for (Object[] x : all) ids.computeIfAbsent((String) x[1], k -> new LinkedHashSet<>()).add((Integer) x[2]);
        return ids;
    }

    static void save(Context c, Set<String> chosen, Map<String, Set<Integer>> ids) {
        List<String> num = new ArrayList<>();
        for (String n : chosen) if (ids.containsKey(n)) for (int id : ids.get(n)) num.add(String.valueOf(id));
        Store.put(c, "my_plat", String.join("|", chosen));
        Store.put(c, "my_plat_ids", String.join("|", num));
        Store.put(c, "home_built", "");
    }

    static void choose(Activity a, Runnable done) {
        new Thread(() -> {
            Map<String, Set<Integer>> ids;
            try { ids = load(a); } catch (Exception e) { a.runOnUiThread(() -> Remind.toast(a, "No se pudo leer las plataformas. Revisa tu internet")); return; }
            a.runOnUiThread(() -> {
                if (a.isDestroyed()) return;
                Set<String> now = mine(a);
                List<String> names = new ArrayList<>(now);
                for (String n : ids.keySet()) if (!names.contains(n) && names.size() < 40) names.add(n);
                boolean[] on = new boolean[names.size()];
                for (int i = 0; i < on.length; i++) on[i] = now.contains(names.get(i));
                Ui.dialog(a, "¿Cuáles tienes?").setMultiChoiceItems(names.toArray(new String[0]), on, (d, w, c) -> on[w] = c)
                        .setPositiveButton("Guardar", (d, w) -> {
                            Set<String> sel = new LinkedHashSet<>();
                            for (int i = 0; i < on.length; i++) if (on[i]) sel.add(names.get(i));
                            save(a, sel, ids);
                            done.run();
                        }).setNegativeButton("Cancelar", null).show();
            });
        }).start();
    }
}
