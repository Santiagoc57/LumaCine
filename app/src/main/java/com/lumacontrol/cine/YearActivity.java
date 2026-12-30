package com.lumacontrol.cine;

import android.graphics.Bitmap;
import android.graphics.Typeface;
import org.json.JSONObject;
import java.io.File;
import java.util.*;

/** Your year in films and series. When it has few titles, your tastes come from everything you've scored. */
public class YearActivity extends Wrapped {
    static final int ENOUGH = 10;
    static final int[][] COLORS = {{0xFF15803D, 0xFF052E16}, {0xFFCA8A04, 0xFF9A3412}, {0xFF0F766E, 0xFF1E3A8A}, {0xFFBE123C, 0xFF4C0519}, {0xFF16A34A, 0xFF0F766E}, {0xFF7C3AED, 0xFF1E1B4B}, {0xFFEA580C, 0xFF9F1239}};
    static final String[] DAYS = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};

    @Override String brand() { return "MOVIE FILMS"; }
    @Override Typeface face(boolean bold) { return Typeface.create(bold ? "sans-serif-black" : "sans-serif", Typeface.NORMAL); }
    @Override String authority() { return ShareProvider.AUTH; }

    List<Bitmap> pics(List<JSONObject> l, int n) { List<Bitmap> o = new ArrayList<>(); for (JSONObject e : l) { if (o.size() >= n) break; Bitmap b = Img.load(this, e.optString("poster"), "w342", 342); if (b != null) o.add(b); } return o; }

    static String count(int movies, int series) {
        String m = movies + (movies == 1 ? " película" : " películas"), s = series + (series == 1 ? " serie" : " series");
        return series == 0 ? m : movies == 0 ? s : m + " y " + s;
    }

    static List<JSONObject> liked(DiaryActivity.Stats s) { List<JSONObject> l = new ArrayList<>(); for (JSONObject e : s.best) if (e.optDouble("score") > 0) l.add(e); return l; }

    @Override List<Slide> make() {
        int year = getIntent().getIntExtra("year", year());
        List<JSONObject> rated = DiaryActivity.dated(this, Smart.saved(Tmdb.ratedFile(this)), !new File(Profiles.files(this), "rated_at.json").exists());
        DiaryActivity.Stats y = DiaryActivity.compute(DiaryActivity.entries(Store.diary(this)), rated, year, false), all = DiaryActivity.compute(DiaryActivity.entries(Store.diary(this)), rated, year, true);
        List<Slide> l = new ArrayList<>();
        if (all.all == 0) return l;
        boolean whole = y.all < ENOUGH;
        DiaryActivity.Stats s = whole ? all : y;
        String mine = whole ? "En todo lo que has visto" : "En tu " + year;
        List<JSONObject> wall = y.all < 3 ? all.best : y.best;
        l.add(intro("Tu", String.valueOf(year), "en cine y series", "Toca para seguir. Déjalo hundido para parar.", pics(wall, 14)));
        if (y.all > 0) l.add(big("Este año viste", y.all, y.all == 1 ? "título" : "títulos", count(y.movies, y.series) + ".", pics(y.best, 5)));
        else l.add(big("Ya llevas", all.all, all.all == 1 ? "título" : "títulos", count(all.movies, all.series) + ".", pics(all.best, 5)));
        // hours only when nearly every length is known
        boolean hours = y.minutes >= 60 && y.timed >= y.all * 0.9;
        if (hours) l.add(big("Frente a la pantalla", Math.round(y.minutes / 60f), y.minutes < 90 ? "hora" : "horas", y.minutes >= 2880 ? "Unos " + Math.round(y.minutes / 1440f) + " días sin parar." : "Y ninguna perdida.", new ArrayList<>()));
        int full = 0, k = peak(y.months), wd = 0;
        for (int x : y.months) if (x > 0) full++;
        if (full > 1) l.add(columns("Tu mes más cinéfilo", MONTH[k], "Viste " + y.months[k] + (y.months[k] == 1 ? " título." : " títulos."), y.months, INITIAL));
        for (int x : y.week) wd += x;
        if (wd >= ENOUGH) { int d = peak(y.week); l.add(columns("Tu día de cine", DAYS[d], y.week[d] + " de " + wd + " cayeron ese día.", y.week, L.en ? new String[]{"M", "T", "W", "T", "F", "S", "S"} : new String[]{"L", "M", "M", "J", "V", "S", "D"})); }
        List<JSONObject> best = liked(y);
        boolean always = best.size() < 3;
        if (!best.isEmpty()) {
            JSONObject b = best.get(0);
            l.add(hero("tv".equals(b.optString("type")) ? "Tu serie del año" : "Tu película del año", b.optString("title"), "Le pusiste ★ " + Ui.num(b.optDouble("score")), Img.load(this, b.optString("poster"), "w780", 780)));
        }
        if (always) best = liked(all);
        List<Map.Entry<String, Integer>> gen = most(s.genres, 5), dir = most(s.directors, 5), mood = most(s.moods, 4);
        if (gen.size() > 1) l.add(rank(mine, "Lo tuyo: " + gen.get(0).getKey(), gen, "títulos"));
        if (dir.size() > 1 && dir.get(0).getValue() > 1) l.add(rank(mine, "A quien más viste: " + dir.get(0).getKey(), dir, "títulos"));
        if (mood.size() > 1) l.add(rank("Cómo te dejaron", mood.get(0).getKey(), mood, "veces"));
        if (s.scored >= ENOUGH) l.add(columns("Cómo calificas", "Tu promedio: " + Ui.num(s.scoreSum / s.scored), s.scored + " notas puestas.", s.scores, new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "10"}));
        if (best.size() > 1) {
            List<String> names = new ArrayList<>(), subs = new ArrayList<>();
            List<Bitmap> ps = new ArrayList<>();
            for (JSONObject e : best.subList(0, Math.min(5, best.size()))) { names.add(e.optString("title")); subs.add("★ " + Ui.num(e.optDouble("score"))); ps.add(Img.load(this, e.optString("poster"), "w342", 342)); }
            l.add(top(always ? "Con tus notas de siempre" : "Con tus notas de " + year, "Tu top " + names.size(), names, subs, ps));
        }
        String[] t = type(gen.isEmpty() ? "" : gen.get(0).getKey());
        l.add(type("Tu forma de ver cine", t[0], t[1]));
        List<String[]> f = new ArrayList<>();
        DiaryActivity.Stats n = y.all == 0 ? all : y;
        f.add(new String[]{"" + n.movies, n.movies == 1 ? "película" : "películas"});
        f.add(new String[]{"" + n.series, n.series == 1 ? "serie" : "series"});
        if (hours) f.add(new String[]{"" + Math.round(y.minutes / 60f), "horas"});
        else if (n.scored > 0) f.add(new String[]{"★ " + Ui.num(n.scoreSum / n.scored), "promedio"});
        List<String> names = new ArrayList<>();
        for (JSONObject e : best) if (names.size() < 5) names.add(e.optString("title"));
        l.add(summary("Mi " + year + " en cine", pics(best.size() > 2 ? best : wall, 3), f.toArray(new String[0][]), "Mi top", names, "Mis géneros", keys(gen)));
        dress(l, COLORS);
        return l;
    }

    /** {who you are, why} */
    static String[] type(String genre) {
        switch (genre) {
            case "Acción": return new String[]{"Pura adrenalina", "Si no explota algo en diez minutos, miras el celular."};
            case "Aventura": case "Fantasía": return new String[]{"Viajero de mundos", "Un mapa, un grupo raro y una misión imposible: ahí estás tú."};
            case "Animación": case "Familia": return new String[]{"Corazón animado", "Sabes que las películas para niños son las que más hacen llorar."};
            case "Comedia": return new String[]{"Risa fácil", "La vida ya es bastante seria."};
            case "Crimen": case "Misterio": case "Suspenso": return new String[]{"Detective de sofá", "Sabes quién fue antes que la policía. Casi siempre."};
            case "Documental": case "Historia": return new String[]{"Mente curiosa", "Terminas una y ya estás buscando si todo eso pasó de verdad."};
            case "Terror": return new String[]{"Nervios de acero", "Apagas la luz a propósito."};
            case "Romance": return new String[]{"Alma romántica", "Sabes cómo termina y la ves igual."};
            case "Ciencia ficción": return new String[]{"Habitante del futuro", "Naves, robots y paradojas: mientras más raro, mejor."};
            case "Drama": return new String[]{"Alma profunda", "Buscas historias que se queden contigo varios días."};
            default: return new String[]{"Cinéfilo total", "Le das una oportunidad a todo, y casi siempre aciertas."};
        }
    }
}
