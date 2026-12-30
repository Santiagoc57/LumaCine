package com.lumacontrol.cine;

import java.io.IOException;
import java.io.Reader;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Reading a file is a dry run. No session, network or storage access. */
final class HistoryCsv {
    static final class Entry {
        String title, year, imdb, watched;
        double score;
        String label() { return title + (year.isEmpty() ? "" : " (" + year + ")"); }
    }

    final List<Entry> entries = new ArrayList<>();
    int skipped;

    static String field(List<String> header, List<String> row, String col) {
        int n = header.indexOf(col);
        return n < 0 || n >= row.size() ? "" : row.get(n).trim();
    }

    static HistoryCsv read(Reader source, boolean watchlist) throws IOException {
        HistoryCsv out = new HistoryCsv();
        List<String> header = null;
        int total = 0;
        StringBuilder record = new StringBuilder();
        boolean quoted = false;
        for (int n; ; ) {
            n = source.read();
            if (++total > 8 * 1024 * 1024 || record.length() > 65536 || out.entries.size() + out.skipped > 20000)
                throw new IOException();
            if (n == -1 && quoted) throw new IOException();
            if (n == 0 || n == 0xfffd) throw new IOException();
            if (n == 0xfeff && total == 1) continue;
            if (n == '"') quoted = !quoted;
            if (n != -1 && (quoted || n != '\n' && n != '\r')) { record.append((char)n); continue; }
            if (record.length() != 0) {
                List<String> row = ImportActivity.split(record.toString());
                record.setLength(0);
                if (header == null) {
                    header = row;
                    for (int i = 0; i < header.size(); i++) header.set(i, header.get(i).trim());
                    boolean imdb = header.contains("Const") && header.contains("Title");
                    boolean letterboxd = header.contains("Name") && header.contains("Year");
                    if (!imdb && !letterboxd || header.size() != new java.util.HashSet<>(header).size()) throw new IOException();
                } else {
                    Entry e = parse(header, row, watchlist);
                    if (e == null) out.skipped++; else out.entries.add(e);
                }
            }
            if (n == -1) break;
        }
        if (header == null) throw new IOException();
        return out;
    }

    private static Entry parse(List<String> h, List<String> row, boolean watchlist) {
        if (h.size() != row.size()) return null;
        Entry e = new Entry();
        boolean imdb = h.contains("Const");
        e.title = field(h, row, imdb ? "Title" : "Name");
        e.imdb = field(h, row, "Const");
        e.year = field(h, row, "Year");
        if (e.title.isEmpty() || e.title.length() > 200 || e.title.contains("\n") || e.title.contains("\r")) return null;
        if (imdb && !e.imdb.matches("tt[0-9]{7,12}")) return null;
        if ((!imdb || !e.year.isEmpty()) && !e.year.matches("(18|19|20)[0-9]{2}")) return null;
        // Letterboxd Date and IMDb Date Rated are not the date the movie was watched.
        e.watched = watchlist ? "" : field(h, row, "Watched Date");
        if (!e.watched.isEmpty()) try {
            LocalDate d = LocalDate.parse(e.watched);
            if (d.getYear() < 1800 || d.isAfter(LocalDate.now())) return null;
        } catch (java.time.DateTimeException badDate) { return null; }
        String rating = watchlist ? "" : field(h, row, imdb ? "Your Rating" : "Rating");
        if (!rating.isEmpty()) {
            if (!rating.matches("[0-9]{1,2}([.]0|[.]5)?")) return null;
            e.score = Double.parseDouble(rating) * (imdb ? 1 : 2);
            if (e.score < 1 || e.score > 10 || e.score != Math.rint(e.score)) return null;
        }
        return e;
    }

    /** Letterboxd rows lack a TMDB id. Never resolve an ambiguous result by popularity. */
    static JSONObject match(Entry e, JSONArray hits) throws org.json.JSONException {
        JSONObject found = null;
        String wanted = Pick.norm(e.title).trim();
        for (int i = 0; i < hits.length(); i++) {
            JSONObject raw = hits.optJSONObject(i);
            if (raw == null || raw.optInt("id") <= 0 || raw.optBoolean("adult")) continue;
            JSONObject it = Tmdb.item("movie", raw);
            if (!e.year.equals(it.optString("year"))) continue;
            if (!wanted.equals(Pick.norm(it.optString("title")).trim())
                    && !wanted.equals(Pick.norm(it.optString("orig")).trim())) continue;
            if (found != null && found.optInt("id") != it.optInt("id")) return null;
            found = it;
        }
        return found;
    }
}
