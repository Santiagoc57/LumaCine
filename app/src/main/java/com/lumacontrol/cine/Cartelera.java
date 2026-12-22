package com.lumacontrol.cine;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What's on at your Cine Colombia, from its public page (the one its rules let programs read). The hours aren't there: for those, the page itself is opened. */
final class Cartelera {
    static final String CH = "miercoles", SITE = "https://www.cinecolombia.com/cartelera/";
    /** {city/cinema as in their addresses, name, city} */
    static final String[][] CINES = {
            {"armenia/portal-del-quindio", "Portal del Quindío", "Armenia"},
            {"barranquilla/buenavista", "Buenavista", "Barranquilla"}, {"barranquilla/parque-alegra", "Parque Alegra", "Barranquilla"},
            {"bogota/americas", "Américas", "Bogotá"}, {"bogota/andino", "Andino", "Bogotá"}, {"bogota/avenida-chile", "Avenida Chile", "Bogotá"}, {"bogota/calle-100", "Calle 100", "Bogotá"}, {"bogota/cedritos", "Cedritos", "Bogotá"}, {"bogota/centro-chia", "Centro Chía", "Bogotá"}, {"bogota/centro-mayor", "Centro Mayor", "Bogotá"}, {"bogota/embajador", "Embajador", "Bogotá"}, {"bogota/galerias", "Galerías", "Bogotá"}, {"bogota/gran-estacion", "Gran Estación", "Bogotá"}, {"bogota/lumina", "Lumina", "Bogotá"}, {"bogota/mercurio", "Mercurio", "Bogotá"}, {"bogota/metropolis", "Metrópolis", "Bogotá"}, {"bogota/nuestro-bogota", "Nuestro Bogotá", "Bogotá"}, {"bogota/plaza-central", "Plaza Central", "Bogotá"}, {"bogota/portal-80", "Portal 80", "Bogotá"}, {"bogota/portoalegre", "Portoalegre", "Bogotá"}, {"bogota/santa-fe-bogota", "Santafé Bogotá", "Bogotá"}, {"bogota/titan-plaza", "Titán Plaza", "Bogotá"}, {"bogota/unicentro", "Unicentro", "Bogotá"}, {"bogota/ventura-terreros", "Ventura Terreros", "Bogotá"},
            {"bucaramanga/cabecera", "Cabecera", "Bucaramanga"}, {"bucaramanga/cacique", "Cacique", "Bucaramanga"}, {"bucaramanga/canaveral", "Cañaveral", "Bucaramanga"}, {"bucaramanga/de-la-cuesta", "Delacuesta", "Bucaramanga"},
            {"cali/chipichape", "Chipichape", "Cali"}, {"cali/cosmocentro", "Cosmocentro", "Cali"}, {"cali/palmetto", "Palmetto", "Cali"}, {"cali/rio-cauca", "Río Cauca", "Cali"}, {"cali/unicali", "Unicali", "Cali"},
            {"cartagena/caribe-plaza", "Caribe Plaza", "Cartagena"}, {"cartagena/paseo-la-castellana", "Paseo La Castellana", "Cartagena"}, {"cartagena/plaza-bocagrande", "Plaza Bocagrande", "Cartagena"},
            {"fusagasuga/avenida-fusagasuga", "Avenida Fusagasugá", "Fusagasugá"},
            {"ibague/la-estacion", "La Estación", "Ibagué"},
            {"manizales/fundadores", "Fundadores", "Manizales"},
            {"medellin/vizcaya", "Vizcaya", "Medellín"}, {"medellin/santa-fe-medellin", "Santafé Medellín", "Medellín"}, {"medellin/oviedo", "Oviedo", "Medellín"}, {"medellin/unicentro-medellin", "Unicentro", "Medellín"}, {"medellin/molinos", "Molinos", "Medellín"}, {"medellin/viva-envigado", "Viva Envigado", "Medellín"},
            {"monteria/alamedas-del-sinu", "Alamedas del Sinú", "Montería"},
            {"pereira/victoria", "Victoria", "Pereira"},
            {"popayan/terra-plaza", "Terra Plaza", "Popayán"},
            {"villavicencio/viva-villavicencio", "Viva Villavicencio", "Villavicencio"}};
    static final int[] HOURS = {9, 12};

    /** Yours, or empty if you haven't said. */
    static String slug(Context c) { return whole(Store.s(c, "cine")); }

    /** Before 3.0 there was only Medellín and its name wasn't kept. */
    static String whole(String slug) { return slug.isEmpty() || slug.contains("/") ? slug : "medellin/" + slug; }

    /** They're only in Colombia. */
    static boolean here(Context c) { return "CO".equals(Store.country(c)); }

    static String name(Context c) { return name(slug(c)); }

    static String name(String slug) { for (String[] x : CINES) if (x[0].equals(slug)) return x[1]; return ""; }

    static String city(String slug) { return slug.substring(0, Math.max(0, slug.indexOf('/'))); }

    /** First the city, then the cinema. */
    static void choose(android.app.Activity a, Runnable done) {
        java.util.Set<String> cities = new java.util.LinkedHashSet<>();
        for (String[] x : CINES) cities.add(x[2]);
        String[] all = cities.toArray(new String[0]);
        Ui.dialog(a, "¿En qué ciudad?").setItems(all, (d, w) -> {
            List<String[]> in = new ArrayList<>();
            for (String[] x : CINES) if (x[2].equals(all[w])) in.add(x);
            java.util.function.Consumer<String[]> pick = x -> { Store.put(a, "cine", x[0]); arm(a); done.run(); };
            if (in.size() == 1) { pick.accept(in.get(0)); return; }
            String[] n = new String[in.size()];
            for (int i = 0; i < n.length; i++) n[i] = in.get(i)[1];
            Ui.dialog(a, "¿Cuál cine?").setItems(n, (d2, w2) -> pick.accept(in.get(w2))).show();
        }).show();
    }

    static String url(Context c) { return SITE + slug(c); }

    /** {title, original title, "2026-12-16" or empty, "2h 46m", its path in their site} of each film on the page. */
    static List<String[]> parse(String html) {
        List<String[]> out = new ArrayList<>();
        String[] parts = html.split("data-testid=\"multiplex-film-row\"");
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i];
            int end = p.indexOf("</article>");
            if (end > 0) p = p.substring(0, end);
            String t = find(p, "<h2[^>]*>(.*?)</h2>");
            if (t.isEmpty()) continue;
            out.add(new String[]{t, find(p, "</h2><div[^>]*><p[^>]*>(.*?)</p>"), day(find(p, "Estreno:</dt><dd[^>]*>(.*?)</dd>")), find(p, "Duración:</dt><dd[^>]*>(.*?)</dd>"), find(p, "<h2[^>]*><a href=\"(/peliculas/\\w+)\"")});
        }
        return out;
    }

    private static String find(String s, String re) {
        Matcher m = Pattern.compile(re, Pattern.DOTALL).matcher(s);
        return m.find() ? m.group(1).replaceAll("<[^>]+>", "").replace("&#x27;", "'").replace("&quot;", "\"").replace("&amp;", "&").trim() : "";
    }

    /** «16 de diciembre de 2026» → 2026-12-16. */
    static String day(String s) {
        String[] ms = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"};
        Matcher m = Pattern.compile("(\\d+) de (\\w+) de (\\d{4})").matcher(s);
        if (m.find()) for (int i = 0; i < 12; i++) if (ms[i].equalsIgnoreCase(m.group(2))) return String.format(java.util.Locale.ROOT, "%s-%02d-%02d", m.group(3), i + 1, Integer.parseInt(m.group(1)));
        return "";
    }

    /** The films there, each found in TMDB. Read at most every 3 hours. */
    static List<JSONObject> films(Context c) throws Exception { return films(c, slug(c)); }

    static synchronized List<JSONObject> films(Context c, String slug) throws Exception {
        java.io.File f = new java.io.File(c.getCacheDir(), "cine2_" + slug.replace('/', '_') + ".json");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 3 * 3600_000L) return Smart.saved(f);
        List<String[]> rows = parse(Net.get(SITE + slug, "User-Agent", "LumaCine"));
        List<JSONObject> out = new ArrayList<>();
        for (String[] r : rows) {
            String year = r[2].isEmpty() ? "" : r[2].substring(0, 4);
            JSONObject it = r[1].isEmpty() ? null : Tmdb.findTitle(c, r[1], year, "movie");
            if (it == null) it = Tmdb.findTitle(c, r[0], year, "movie");
            // not in TMDB (an opera, a concert): shown with what the cinema says
            if (it == null) it = new JSONObject().put("type", "movie").put("id", 0).put("title", r[0]).put("year", year);
            out.add(it.put("cineDay", r[2]).put("cineLen", r[3]).put("cinePath", r[4]));
        }
        // an empty page is more likely a change in their site than a cinema with nothing on
        if (out.isEmpty()) throw new Exception("la página de Cine Colombia no trajo películas");
        Store.write(f, new JSONArray(out).toString());
        return out;
    }

    /** This film as that cinema has it; null if it isn't on there. */
    static JSONObject at(Context c, String slug, JSONObject it) {
        try { for (JSONObject x : films(c, slug)) if (x.optInt("id") > 0 && Store.key(x).equals(Store.key(it))) return x; } catch (Exception ignored) { }
        return null;
    }

    /** The one worth the trip: already out, not seen, 7 or more in TMDB, the closest to your taste. Null if nothing is that good. */
    static JSONObject best(Context c) throws Exception {
        JSONObject b = null;
        double top = 0;
        Taste t = Taste.of(c);
        for (JSONObject x : films(c)) {
            if (x.optInt("id") == 0 || x.optString("cineDay").compareTo(LocalDate.now().toString()) > 0 || x.optDouble("tmdbVote", 0) < 7 || Ui.seen(x) || Taste.no(c).contains(Store.key(x))) continue;
            double s = x.optDouble("tmdbVote") + t.fit(x) * 0.5;
            if (s > top) { top = s; b = x; }
        }
        return b;
    }

    // ---------- Wednesdays at 9 and 12 ----------
    static LocalDateTime next(LocalDateTime now) {
        LocalDate w = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
        for (int h : HOURS) if (w.atTime(LocalTime.of(h, 0)).isAfter(now)) return w.atTime(h, 0);
        return now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY)).atTime(HOURS[0], 0);
    }

    static void arm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 62, new Intent(c, RemindReceiver.class).setAction("cine"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!CineWidget.opt(c, "n_" + CH, true) || !here(c) || slug(c).isEmpty()) { am.cancel(pi); return; }
        Remind.at(am, next(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi);
    }

    static void tell(Context c) {
        arm(c);
        if (!CineWidget.opt(c, "n_" + CH, true) || !here(c) || slug(c).isEmpty() || LocalDate.now().getDayOfWeek() != DayOfWeek.WEDNESDAY) return;
        try {
            Ui.loadSaved(c);
            JSONObject b = best(c);
            if (b != null) NotifyJob.post(c, CH, b, line(c, b));
        } catch (Exception ignored) { }
    }

    static String line(Context c, JSONObject b) { return "Hoy en " + name(c) + " · " + Ui.num(b.optDouble("tmdbVote")) + " en TMDB" + (b.optString("cineLen").isEmpty() ? "" : " · " + b.optString("cineLen")); }
}
