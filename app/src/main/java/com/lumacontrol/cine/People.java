package com.lumacontrol.cine;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Actors and directors you follow: a notice the day a film or series of theirs comes out. Kept in pref «people». */
final class People {
    static final String CH = "actores";

    static synchronized List<JSONObject> all(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(Store.s(c, "people", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i)); } catch (Exception ignored) { }
        return l;
    }

    static boolean has(Context c, int id) { for (JSONObject p : all(c)) if (p.optInt("id") == id) return true; return false; }

    static synchronized void follow(Context c, int id, String name, String photo, boolean on) {
        List<JSONObject> l = all(c);
        l.removeIf(p -> p.optInt("id") == id);
        if (on) try { l.add(new JSONObject().put("type", "person").put("id", id).put("title", name).put("poster", photo).put("since", LocalDate.now().toString())); } catch (Exception ignored) { }
        Store.put(c, "people", new JSONArray(l).toString());
    }

    /** Keeps what was found without undoing a follow or unfollow made meanwhile. */
    private static synchronized void note(Context c, int id, String next, Set<String> told) {
        List<JSONObject> l = all(c);
        for (JSONObject p : l) if (p.optInt("id") == id) try { p.put("next", next).put("told", String.join(",", told)); } catch (Exception ignored) { }
        Store.put(c, "people", new JSONArray(l).toString());
    }

    /** Out now or tomorrow, after you followed them, and at most two weeks late (TMDB sometimes hears about it afterwards). */
    static boolean fresh(LocalDate day, LocalDate since, LocalDate today) {
        return !day.isBefore(since) && !day.isBefore(today.minusDays(14)) && !day.isAfter(today.plusDays(1));
    }

    /** Real work, not a talk show, the news, a gala or old footage of them. */
    static boolean counts(String character, List<Integer> genres) {
        return !character.matches("(?i).*(\\bself\\b|himself|herself|themselves|archive|[ée]l mismo|ella misma|s[íi] mism[oa]).*")
                && !genres.contains(10767) && !genres.contains(10763) && !genres.contains(10764);
    }

    /** The last person opened, so their full list shows at once. */
    static volatile JSONObject last;

    static JSONObject creditsOf(Context c, int id) throws Exception {
        JSONObject p = last;
        return p != null && p.optInt("id") == id && p.optJSONObject("combined_credits") != null ? p.optJSONObject("combined_credits") : Tmdb.get(c, "/person/" + id + "/combined_credits");
    }

    static String job(String j) {
        switch (j) {
            case "Director": return "Dirección";
            case "Creator": return "Creación";
            case "Producer": case "Executive Producer": case "Co-Producer": case "Associate Producer": return "Producción";
            case "Writer": case "Screenplay": case "Story": case "Teleplay": case "Author": return "Guion";
            case "Original Music Composer": case "Music": case "Songs": case "Theme Song Performance": return "Música";
            case "Editor": return "Montaje";
            case "Director of Photography": return "Fotografía";
            default: return "Otro trabajo";
        }
    }

    /** What they are known for, as TMDB calls it. */
    static String dept(String d) {
        switch (d) {
            case "Acting": return "Actuación";
            case "Directing": return "Dirección";
            case "Writing": return "Guion";
            case "Production": return "Producción";
            case "Editing": return "Montaje";
            case "Camera": return "Fotografía";
            case "Sound": return "Música y sonido";
            case "Art": return "Arte";
            case "Costume & Make-Up": return "Vestuario y maquillaje";
            case "Visual Effects": return "Efectos visuales";
            case "Lighting": return "Iluminación";
            case "Creator": return "Creación";
            case "Crew": return "Equipo técnico";
            default: return d;
        }
    }

    /** «Novato, California, USA» → «Novato, California, Estados Unidos». */
    static String place(String p) {
        if (L.en || p.isEmpty()) return p;
        String[] a = p.split(",");
        for (int i = 0; i < a.length; i++) a[i] = spot(a[i].trim(), i == a.length - 1);
        return String.join(", ", a);
    }

    /** The well-known names; the last one is the country. */
    private static String spot(String in, boolean country) {
        if (country && in.matches("(?i)(the )?(usa|us|u[.]s[.](a[.])?|united states( of america)?)")) return "Estados Unidos";
        if (country && in.matches("(?i)uk|u[.]k[.]")) return "Reino Unido";
        switch (in) {
            case "England": return "Inglaterra";
            case "Scotland": return "Escocia";
            case "Wales": return "Gales";
            case "London": return "Londres";
            case "New York City": case "New York": return "Nueva York";
            case "Rome": return "Roma";
            case "Milan": return "Milán";
            case "Tokyo": return "Tokio";
            case "Moscow": return "Moscú";
            default: return country ? MainActivity.countries(new JSONArray().put(in)) : in;
        }
    }

    /** The kinds of work of a person's page: a letter that doesn't depend on the language, and its name. */
    static final String[][] WORK = {{"a", "Actuó en"}, {"d", "Dirigió"}, {"c", "Creó"}, {"w", "Escribió"}, {"p", "Produjo"}, {"e", "Montaje"}, {"f", "Fotografía"}, {"m", "Música"}, {"s", "Aparece en persona"}, {"x", "Otros trabajos"}};

    static String work(String job) {
        switch (job) {
            case "Director": return "d";
            case "Creator": return "c";
            case "Producer": case "Executive Producer": case "Co-Producer": case "Associate Producer": case "Co-Executive Producer": return "p";
            case "Writer": case "Screenplay": case "Story": case "Teleplay": case "Author": case "Novel": return "w";
            case "Original Music Composer": case "Music": case "Songs": case "Theme Song Performance": return "m";
            case "Editor": return "e";
            case "Director of Photography": return "f";
            default: return "x";
        }
    }

    /** The kinds they have, with what they're known for first and then the ones with most titles. */
    static List<String[]> kinds(List<JSONObject> all, String dept) {
        String[] d = {"Acting", "a", "Directing", "d", "Writing", "w", "Production", "p", "Editing", "e", "Camera", "f", "Sound", "m", "Creator", "c"};
        String main = "";
        for (int i = 0; i < d.length; i += 2) if (d[i].equals(dept)) main = d[i + 1];
        List<String[]> l = new ArrayList<>();
        java.util.Map<String, Integer> n = new java.util.HashMap<>();
        for (String[] w : WORK) { int k = 0; for (JSONObject x : all) if (x.optString("jobs").contains(w[0])) k++; if (k > 0) { n.put(w[0], w[0].equals(main) ? 100000 : w[0].equals("x") ? 0 : w[0].equals("s") ? 1 : k + 1); l.add(w); } }
        l.sort((a, b) -> n.get(b[0]) - n.get(a[0]));
        return l;
    }

    /**
     * Everything they took part in, once each, best known first. «did» says how: a acted, d directed, o anything else
     * (produced, wrote, appears as themselves); «role» says it in words. Talk shows, the news and old footage are left out.
     */
    static List<JSONObject> credits(JSONObject cc) {
        java.util.Map<String, JSONObject> out = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.TreeMap<String, String>> roles = new java.util.HashMap<>();
        for (String part : new String[]{"cast", "crew"}) {
            JSONArray a = cc == null ? null : cc.optJSONArray(part);
            for (int i = 0; a != null && i < a.length(); i++) try {
                JSONObject x = a.getJSONObject(i);
                boolean tv = "tv".equals(x.optString("media_type")), cast = part.equals("cast");
                String who = Tmdb.s(x, "character"), job = Tmdb.s(x, "job");
                boolean self = cast && !counts(who, new ArrayList<>());
                JSONArray ga = x.optJSONArray("genre_ids");
                List<Integer> g = new ArrayList<>();
                for (int j = 0; ga != null && j < ga.length(); j++) g.add(ga.optInt(j));
                if (!counts("", g) || tv && self || who.matches("(?i).*archive.*") || job.matches("(?i)(in memory of|(special )?thanks|dedicatee)")) continue;
                JSONObject it = Tmdb.item(tv ? "tv" : "movie", x).put("votes", x.optDouble("vote_count", 0));
                String k = Store.key(it), did = cast ? self ? "o" : "a" : job.equals("Director") ? "d" : "o";
                out.putIfAbsent(k, it);
                it = out.get(k);
                if (!it.optString("did").contains(did)) it.put("did", it.optString("did") + did);
                String as = cast ? self ? "s" : "a" : work(job);
                if (!it.optString("jobs").contains(as)) it.put("jobs", it.optString("jobs") + as);
                String name = who.replaceAll("(?i)\\s*\\((uncredited|voice|sin acreditar|voz)\\)", "").trim();
                String say = !cast ? job(job) : self ? "Aparece en persona" : name.isEmpty() ? "Actuación" : "Como " + name;
                // directing first, then the character, then the rest
                roles.computeIfAbsent(k, z -> new java.util.TreeMap<>()).putIfAbsent(did.equals("d") ? "0" : did.equals("a") ? "1" : "2" + say, say);
            } catch (Exception ignored) { }
        }
        List<JSONObject> l = new ArrayList<>(out.values());
        for (JSONObject it : l) try { it.put("role", String.join(" · ", roles.get(Store.key(it)).values())); } catch (Exception ignored) { }
        l.sort((p, q) -> Double.compare(q.optDouble("votes"), p.optDouble("votes")));
        return l;
    }

    static int did(List<JSONObject> l, String how) { int n = 0; for (JSONObject x : l) if (x.optString("did").contains(how)) n++; return n; }

    static void check(Context c) { for (JSONObject p : all(c)) try { one(c, p); } catch (Exception ignored) { } }

    static void one(Context c, JSONObject p) throws Exception {
        LocalDate today = LocalDate.now(), since = LocalDate.parse(p.optString("since")), best = null;
        Set<String> told = new HashSet<>(java.util.Arrays.asList(p.optString("told").split(","))), seen = new HashSet<>();
        told.remove("");
        String next = "";
        JSONObject cr = Tmdb.get(c, "/person/" + p.optInt("id") + "/combined_credits");
        for (String part : new String[]{"cast", "crew"}) {
            JSONArray a = cr.optJSONArray(part);
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                if (part.equals("crew") && !x.optString("job").matches("Director|Creator")) continue;
                boolean tv = "tv".equals(x.optString("media_type"));
                JSONArray ga = x.optJSONArray("genre_ids");
                List<Integer> g = new ArrayList<>();
                for (int j = 0; ga != null && j < ga.length(); j++) g.add(ga.optInt(j));
                if (!counts(x.optString("character"), g)) continue;
                LocalDate d;
                try { d = LocalDate.parse(x.optString(tv ? "first_air_date" : "release_date")); } catch (Exception e) { continue; }
                // a film may open here months after its first showing elsewhere
                if (d.isBefore(today.minusDays(150))) continue;
                JSONObject it = Tmdb.item(tv ? "tv" : "movie", x);
                if (!seen.add(Store.key(it)) || told.contains(Store.key(it))) continue;
                if (!tv && !d.isAfter(today.plusDays(1))) d = here(c, it.optInt("id"), d);
                if (d.isAfter(today) && (best == null || d.isBefore(best))) { best = d; next = it.optString("title") + "|" + d; }
                if (!fresh(d, since, today) || !CineWidget.opt(c, "n_" + CH, true)) continue;
                boolean late = d.isBefore(today);
                Remind.queue(c, "pp" + Store.key(it), CH, it, (late ? "Ya salió" : "Hoy sale") + (tv ? " su serie nueva" : " su película nueva") + ": " + p.optString("title"), late ? today : d);
                told.add(Store.key(it));
            }
        }
        note(c, p.optInt("id"), next, told);
    }

    /** The day it opens in your country, or the first one anywhere. */
    private static LocalDate here(Context c, int id, LocalDate first) {
        try {
            JSONArray r = Tmdb.get(c, "/movie/" + id + "/release_dates").getJSONArray("results");
            for (int i = 0; i < r.length(); i++) if (Store.country(c).equals(r.getJSONObject(i).optString("iso_3166_1")))
                return LocalDate.parse(r.getJSONObject(i).getJSONArray("release_dates").getJSONObject(0).getString("release_date").substring(0, 10));
        } catch (Exception ignored) { }
        return first;
    }

    /** «Próxima: Dune: Parte tres · Viernes 18 de diciembre». */
    static String line(JSONObject p) {
        String n = p.optString("next");
        int k = n.lastIndexOf('|');
        return k < 0 ? "Te aviso cuando saque algo" : "Próximo: " + n.substring(0, k) + " · " + LibraryActivity.dayLabel(n.substring(k + 1));
    }
}
