package com.lumacontrol.cine;

import android.content.Context;
import android.text.TextUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.Normalizer;
import java.util.*;

/** Chooses what to watch and filters the list (chips, live text search, AI results). Also formats the texts. */
final class Pick {
    static final Map<Integer, String> G = new HashMap<>();
    static {
        Object[] g = {28, "Acción", 12, "Aventura", 16, "Animación", 35, "Comedia", 80, "Crimen", 99, "Documental", 18, "Drama",
                10751, "Familia", 14, "Fantasía", 36, "Historia", 27, "Terror", 10402, "Música", 9648, "Misterio", 10749, "Romance",
                878, "Ciencia ficción", 10770, "Película de TV", 53, "Suspense", 10752, "Bélica", 37, "Western", 10759, "Acción y aventura",
                10762, "Infantil", 10763, "Noticias", 10764, "Reality", 10765, "Ciencia ficción y fantasía", 10766, "Telenovela",
                10767, "Talk show", 10768, "Bélica y política"};
        for (int i = 0; i < g.length; i += 2) G.put((Integer) g[i], (String) g[i + 1]);
    }
    static final String[][] FILTERS = {{"corta", "Cortas"}, {"intensa", "Intensas"}, {"docu", "Documentales"}, {"series", "Series"}, {"pelis", "Películas"}};

    /** Chips: "Todas", then each chosen list ("l:<id>"), then the quick filters. */
    static List<String[]> chips(Context c) {
        List<String[]> out = new ArrayList<>();
        out.add(new String[]{"", "Todas"});
        List<String> src = Tmdb.sources(c);
        if (src.size() > 1) for (String id : src) {
            if (id.equals(Store.s(c, "seen_list"))) continue;
            String n = Tmdb.listName(c, id);
            out.add(new String[]{"l:" + id, n.length() > 16 ? n.substring(0, 15) + "…" : n});
        }
        for (String[] f : FILTERS) out.add(f);
        return out;
    }

    /** Themes for the columns of the grid widget: kinds, genres and your lists. */
    static final String[][] THEMES = {{"pelis", "Películas"}, {"series", "Series"}, {"g:99", "Documentales"}, {"g:28,12,10759", "Acción"}, {"g:35", "Comedia"},
            {"g:18", "Drama"}, {"g:53,9648,80", "Suspenso"}, {"g:27", "Terror"}, {"g:878,14,10765", "Ciencia ficción"}, {"g:36,10752,10768", "Historia"},
            {"g:16", "Animación"}, {"g:10751", "Familia"}, {"g:10749", "Romance"}, {"g:10402", "Música"}, {"corta", "Cortas"}};

    static List<String[]> themes(Context c) {
        List<String[]> out = new ArrayList<>(Arrays.asList(THEMES));
        for (String[] ch : chips(c)) if (ch[0].startsWith("l:")) out.add(ch);
        return out;
    }

    static String themeName(Context c, String id) {
        for (String[] t : themes(c)) if (t[0].equals(id)) return t[1];
        return "Todas";
    }

    static int themeIcon(String id) {
        if (id.startsWith("l:")) return R.drawable.ic_list;
        switch (id) {
            case "series": return R.drawable.ic_tv;
            case "g:99": return R.drawable.ic_compass;
            case "g:10749": return R.drawable.ic_heart;
            case "corta": return R.drawable.ic_clock;
            case "g:36,10752,10768": return R.drawable.ic_library;
            default: return R.drawable.ic_film;
        }
    }

    static boolean tv(JSONObject it) { return "tv".equals(it.optString("type")); }

    static int runtime(JSONObject it) { JSONObject d = it.optJSONObject("details"); return d == null ? 0 : d.optInt("runtime"); }

    static boolean has(JSONObject it, int... ids) {
        JSONArray g = it.optJSONArray("genres");
        if (g != null) for (int i = 0; i < g.length(); i++) for (int id : ids) if (g.optInt(i) == id) return true;
        return false;
    }

    static List<String> genres(JSONObject it) {
        List<String> out = new ArrayList<>();
        JSONArray g = it.optJSONArray("genres");
        if (g != null) for (int i = 0; i < g.length(); i++) { String n = G.get(g.optInt(i)); if (n != null) out.add(n); }
        return out;
    }

    static String norm(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    static boolean chip(JSONObject it, String chip) {
        if (chip.startsWith("l:")) {
            JSONArray ls = it.optJSONArray("lists");
            if (ls != null) for (int i = 0; i < ls.length(); i++) if (chip.substring(2).equals(ls.optString(i))) return true;
            return false;
        }
        if (chip.startsWith("g:")) {
            for (String g : chip.substring(2).split(",")) if (has(it, Integer.parseInt(g))) return true;
            return false;
        }
        switch (chip) {
            case "corta": int rt = runtime(it); return tv(it) || (rt > 0 && rt <= 100);
            case "intensa": return has(it, 53, 10752, 80, 27, 9648, 10759, 10768);
            case "docu": return has(it, 99);
            case "series": return tv(it);
            case "pelis": return !tv(it);
            default: return true;
        }
    }

    static String haystack(JSONObject it) {
        StringBuilder b = new StringBuilder(it.optString("title")).append(' ').append(it.optString("overview")).append(' ')
                .append(it.optString("year")).append(' ').append(TextUtils.join(" ", genres(it)));
        JSONObject d = it.optJSONObject("details");
        if (d != null) b.append(' ').append(d.optString("director")).append(' ').append(d.optString("original")).append(' ').append(join(d.optJSONArray("cast"), " "));
        return norm(b.toString());
    }

    static boolean matches(JSONObject it, String q) {
        if (q.trim().isEmpty()) return true;
        String hay = haystack(it);
        for (String w : norm(q).split("\\s+")) if (!w.isEmpty() && !hay.contains(w)) return false;
        return true;
    }

    /** Up to all titles matching the current chip and search; AI matches first, then the rest shuffled. */
    static List<JSONObject> explore(Context c) {
        String chip = Store.s(c, "chip"), q = Store.s(c, "query");
        List<JSONObject> all = Store.list(c);
        List<JSONObject> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (!q.trim().isEmpty() && q.trim().equals(Store.s(c, "ai_q"))) {
            Map<String, JSONObject> byKey = new HashMap<>();
            for (JSONObject it : all) byKey.put(Store.key(it), it);
            for (String k : Store.s(c, "ai_ids").split(",")) {
                JSONObject it = byKey.get(k);
                if (it != null && chip(it, chip) && seen.add(k)) out.add(it);
            }
        }
        List<JSONObject> rest = new ArrayList<>();
        // a studio's titles count as a match too, once they've been brought (see SearchActivity.live)
        Set<String> made = new HashSet<>();
        if (Studio.known(q)) for (JSONObject x : Studio.saved(c, q)) made.add(Store.key(x));
        for (JSONObject it : all) if (!seen.contains(Store.key(it)) && chip(it, chip) && (matches(it, q) || made.contains(Store.key(it)))) rest.add(it);
        long seed;
        try { seed = Long.parseLong(Store.s(c, "shuffle", "1")); } catch (Exception e) { seed = 1; }
        Collections.shuffle(rest, new Random(seed));
        out.addAll(rest);
        return out;
    }

    static JSONObject tonight(Context c) {
        JSONObject f = Store.find(c, Store.s(c, "current"));
        return f != null && !Taste.no(c).contains(Store.key(f)) && !Ui.seen(f) ? f : next(c);
    }

    /** Weeknights favour shorter films and series; weekends allow long ones. Recent picks are avoided. */
    static JSONObject next(Context c) {
        List<JSONObject> l = Store.list(c);
        Set<String> refused = Taste.no(c);
        l.removeIf(it -> refused.contains(Store.key(it)) || Ui.seen(it));
        if (l.isEmpty()) return null;
        Calendar k = Calendar.getInstance();
        int dow = k.get(Calendar.DAY_OF_WEEK);
        boolean weekend = dow == Calendar.FRIDAY || dow == Calendar.SATURDAY || (dow == Calendar.SUNDAY && k.get(Calendar.HOUR_OF_DAY) < 18);
        List<String> recent = new ArrayList<>(Arrays.asList(Store.s(c, "recent").split(",")));
        Random r = new Random();
        JSONObject best = null;
        double bs = -1e9;
        for (JSONObject it : l) {
            double s = score(c, it, weekend, r, recent);
            if (s > bs) { bs = s; best = it; }
        }
        recent.add(0, Store.key(best));
        while (recent.size() > Math.min(15, l.size() / 2 + 1)) recent.remove(recent.size() - 1);
        Store.put(c, "recent", TextUtils.join(",", recent));
        Store.put(c, "current", Store.key(best));
        return best;
    }

    static int ipref(Context c, String k, int def) { try { return Integer.parseInt(Store.s(c, k)); } catch (Exception e) { return def; } }

    /** Score of a title for tonight, using the criteria chosen in Opciones. */
    static double score(Context c, JSONObject it, boolean weekend, Random r, List<String> recent) {
        int maxWeek = ipref(c, "n_week_max", 115), minWeekend = ipref(c, "n_weekend_min", 120), minVote = ipref(c, "n_min_vote", 0);
        boolean seriesWeek = !"0".equals(Store.s(c, "n_series_week"));
        double s = r.nextDouble() * 2 + it.optDouble("tmdbVote", 6) / 5;
        int rt = runtime(it);
        if (!weekend) {
            if (tv(it)) s += seriesWeek ? 1 : -1;
            else if (rt > 0 && (maxWeek == 0 || rt <= maxWeek)) s += 1;
            else if (rt > 0 && maxWeek > 0) s -= 1.5;
        } else if (minWeekend > 0 && rt >= minWeekend) s += 0.7;
        if (minVote > 0 && it.optDouble("tmdbVote", 0) < minVote) s -= 4;
        if (recent.contains(Store.key(it))) s -= 3;
        // your own taste, what you can watch now, and never what you turned down
        s += Taste.of(c).fit(it);
        if (Plat.has(it, Plat.mine(c))) s += 1.2;
        return s;
    }

    /** Three picks for tonight, stable for the day: the current one plus two more that fit the night. */
    static List<JSONObject> three(Context c) {
        List<JSONObject> out = new ArrayList<>();
        JSONObject first = tonight(c);
        if (first == null) return out;
        out.add(first);
        Calendar k = Calendar.getInstance();
        int dow = k.get(Calendar.DAY_OF_WEEK);
        boolean weekend = dow == Calendar.FRIDAY || dow == Calendar.SATURDAY || (dow == Calendar.SUNDAY && k.get(Calendar.HOUR_OF_DAY) < 18);
        Random r = new Random(java.time.LocalDate.now().toEpochDay());
        List<String> recent = Arrays.asList(Store.s(c, "recent").split(","));
        List<double[]> scored = new ArrayList<>();
        List<JSONObject> l = Store.list(c);
        Set<String> refused = Taste.no(c);
        l.removeIf(it -> refused.contains(Store.key(it)) || Ui.seen(it));
        for (int i = 0; i < l.size(); i++) {
            scored.add(new double[]{score(c, l.get(i), weekend, r, recent), i});
        }
        scored.sort((a, b) -> Double.compare(b[0], a[0]));
        for (double[] x : scored) {
            JSONObject it = l.get((int) x[1]);
            if (out.size() >= 3) break;
            boolean dup = false;
            for (JSONObject o : out) if (Store.key(o).equals(Store.key(it))) dup = true;
            if (!dup) out.add(it);
        }
        return out;
    }

    static String why(Context c) {
        Calendar k = Calendar.getInstance();
        int dow = k.get(Calendar.DAY_OF_WEEK);
        boolean weekend = dow == Calendar.FRIDAY || dow == Calendar.SATURDAY || (dow == Calendar.SUNDAY && k.get(Calendar.HOUR_OF_DAY) < 18);
        return weekend ? "Fin de semana: películas largas, de tus listas, con buena nota y que no te haya mostrado hace poco."
                : "Entre semana: series o películas de menos de 2 horas, de tus listas, con buena nota y que no te haya mostrado hace poco.";
    }

    // ---- texts ----

    static String join(JSONArray a, String sep) {
        if (a == null) return "";
        List<String> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(a.optString(i));
        return TextUtils.join(sep, l);
    }

    /** One entry per person: «Dirección y guion» instead of appearing twice. */
    static JSONArray crew(JSONArray in) {
        if (in == null) return null;
        java.util.Map<String, List<String>> jobs = new java.util.LinkedHashMap<>();
        java.util.Map<String, JSONObject> who = new java.util.HashMap<>();
        for (int i = 0; i < in.length(); i++) {
            JSONObject x = in.optJSONObject(i);
            String k = x.optInt("id") > 0 ? String.valueOf(x.optInt("id")) : x.optString("name");
            who.putIfAbsent(k, x);
            jobs.computeIfAbsent(k, z -> new ArrayList<>()).add(x.optString("job"));
        }
        JSONArray out = new JSONArray();
        for (String k : jobs.keySet()) try { out.put(new JSONObject().put("id", who.get(k).optInt("id")).put("name", who.get(k).optString("name")).put("job", and(jobs.get(k)))); } catch (Exception ignored) { }
        return out;
    }

    /** «Dirección, guion y montaje». */
    static String and(List<String> l) {
        StringBuilder b = new StringBuilder();
        List<String> u = new ArrayList<>(new java.util.LinkedHashSet<>(l));
        for (int i = 0; i < u.size(); i++) b.append(i == 0 ? "" : i < u.size() - 1 ? ", " : " y ").append(i == 0 ? u.get(i) : u.get(i).toLowerCase());
        return b.toString();
    }

    static String length(JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        if (tv(it)) { int s = d == null ? 0 : d.optInt("seasons"); return s > 0 ? s + (s == 1 ? " temporada" : " temporadas") : "Serie"; }
        int rt = runtime(it);
        return rt > 0 ? rt + " min" : "";
    }

    static String label(JSONObject it) {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        List<String> p = new ArrayList<>();
        p.add(h >= 17 || h < 4 ? "Esta noche" : "Hoy");
        if (!length(it).isEmpty()) p.add(length(it));
        List<String> g = genres(it);
        if (!g.isEmpty()) p.add(g.get(0));
        return TextUtils.join(" · ", p).toUpperCase(Locale.ROOT);
    }

    static String meta(JSONObject it) {
        List<String> p = new ArrayList<>();
        if (!it.optString("year").isEmpty()) p.add(it.optString("year"));
        if (!length(it).isEmpty()) p.add(length(it));
        List<String> g = genres(it);
        if (!g.isEmpty()) p.add(TextUtils.join(", ", g.subList(0, Math.min(2, g.size()))));
        return TextUtils.join(" · ", p);
    }

    static String people(JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        if (d == null) return "";
        String dir = d.optString("director"), cast = join(d.optJSONArray("cast"), ", ");
        if (dir.isEmpty()) return cast;
        return cast.isEmpty() ? dir : dir + " · " + cast;
    }

    /** imdb, rt, meta, fa — "—" when unknown. */
    static String[] rates(JSONObject it) {
        JSONObject r = it.optJSONObject("ratings"), fa = it.optJSONObject("fa");
        return new String[]{or(r, "imdb"), or(r, "rt"), or(r, "meta"), Ratings.trusted(fa) ? or(fa, "v") : "—"};
    }

    private static String or(JSONObject o, String k) { String v = o == null ? "" : o.optString(k); return v.isEmpty() || v.equals("N/A") ? "—" : v.replace(',', '.'); }

    static String providers(JSONObject it) {
        JSONObject d = it.optJSONObject("details");
        JSONArray a = d == null ? null : d.optJSONArray("providers");
        if (a == null || a.length() == 0) return "";
        List<String> p = new ArrayList<>();
        for (int i = 0; i < Math.min(4, a.length()); i++) {
            JSONObject x = a.optJSONObject(i);
            p.add(x.optString("name") + ("incluida".equals(x.optString("kind")) ? "" : " (" + x.optString("kind") + ")"));
        }
        return "● " + TextUtils.join(" · ", p);
    }
}
