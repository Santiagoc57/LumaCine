package com.lumacontrol.cine;

import java.util.Collections;
import java.util.Set;
import org.json.JSONObject;

/** One snapshot per request, shared by local picks, AI candidates, and replacements. */
final class Tonight {
    final String from, country;
    final boolean guest;
    final int max;
    final Set<String> genres, platforms, skipped;
    Tonight(String from, int max, String country, Set<String> genres, Set<String> platforms, Set<String> skipped) {
        this(from,max,country,genres,platforms,skipped,false);
    }

    Tonight(String from, int max, String country, Set<String> genres, Set<String> platforms, Set<String> skipped, boolean guest) {
        this.guest=guest;
        this.from = from;
        this.max = max;
        this.country = country;
        this.genres = new java.util.LinkedHashSet<>(genres);
        this.platforms = new java.util.LinkedHashSet<>(platforms);
        this.skipped = new java.util.LinkedHashSet<>(skipped);
    }

    boolean genre(JSONObject it) {
        if (genres.isEmpty()) return true;
        for (int i = 0; i < ListActivity.GID.length; i++)
            if (genres.contains(ListActivity.GNAME[i]) && Pick.has(it, ListActivity.GID[i])) return true;
        return Pick.tv(it) && (
                (genres.contains("Ciencia ficción") || genres.contains("Fantasía")) && Pick.has(it, 10765)
                || (genres.contains("Acción") || genres.contains("Aventura")) && Pick.has(it, 10759)
                || genres.contains("Bélica") && Pick.has(it, 10768));
    }

    boolean candidate(JSONObject it, boolean mine) {
        return candidate(it, mine, Ui.seen(it));
    }

    boolean candidate(JSONObject it, boolean mine, boolean seen) {
        return it.optInt("id") > 0 && !seen && !skipped.contains(Store.key(it))
                && (from.equals("both") || from.equals("mine") == mine) && genre(it);
    }

    boolean needsVerification(JSONObject it) {
        return max>0 && Pick.runtime(it)<=0 || !platforms.isEmpty() && (guest
                ? GuestOffers.current(it,country)==null : !Tmdb.freshOffers(it,country));
    }

    boolean fits(JSONObject it) {
        if (!TodayActivity.fits(Pick.runtime(it), max)) return false;
        if (platforms.isEmpty()) return true;
        if (guest) return !GuestOffers.included(it,country,platforms).isEmpty();
        JSONObject d = it.optJSONObject("details");
        return d != null && country.equals(d.optString("cc")) && !Collections.disjoint(Plat.where(it), platforms);
    }

    static boolean sameTitle(JSONObject it, JSONObject proposal) {
        String type = Tmdb.s(proposal, "type"), year = Tmdb.s(proposal, "year");
        String name = Suggest.plain(Tmdb.s(proposal, "title"));
        return !name.isEmpty() && (type.equals("movie") || type.equals("tv")) && year.matches("[0-9]{4}")
                && type.equals(it.optString("type")) && year.equals(it.optString("year"))
                && (name.equals(Suggest.plain(it.optString("title"))) || name.equals(Suggest.plain(Suggest.original(it))));
    }
}
