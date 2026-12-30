package com.lumacontrol.cine;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/** A signed-in person's data only. Merge independently per film, collection and viewing date.
 * An explicit false/zero is a removal and must survive syncing an older phone. */
final class GoogleShelf {
    static final String WATCH = "watch", FAV = "fav", SCORE = "score", VIEW = "view:", LIST = "list:";
    static final int MAX_BYTES = 16 * 1024 * 1024;
    static final String USER = "personal";
    final String device;
    private final Map<String,JSONObject> edits = new LinkedHashMap<>();
    private long last;
    GoogleShelf(String device) { this.device = device; }

    static String title(String name) {
        String t = name.replaceAll("[\\p{Cntrl}]+", " ").trim();
        return t.length() > 220 ? t.substring(0,220) : t;
    }

    static JSONObject movie(JSONObject raw) throws JSONException {
        String type = raw.optString("type", "movie");
        String id = raw.optInt("id") > 0 ? type + ":" + raw.optInt("id") : raw.optString("key");
        String name = title(raw.optString("title")), year = raw.optString("year");
        if (!id.matches("(?:(movie|tv):[1-9][0-9]{0,9}|tt[0-9]{7,12}|csv:[a-f0-9-]{36})") || name.isEmpty())
            throw new JSONException("Invalid film");
        return new JSONObject().put("key", id).put("title", name)
                .put("year", year.matches("[0-9]{4}") ? year : "");
    }

    static JSONObject imported(HistoryCsv.Entry row) throws JSONException {
        String key = !row.imdb.isEmpty() ? row.imdb :
                "csv:" + UUID.nameUUIDFromBytes((Pick.norm(row.title) + "/" + row.year).getBytes(StandardCharsets.UTF_8));
        return movie(new JSONObject().put("key", key).put("title", row.title).put("year", row.year));
    }

    private static String slot(String key, String field) { return key + "/" + field; }

    private static void validate(String key, String field, Object value) throws JSONException {
        if (USER.equals(key)) {
            if (field.matches("list:[a-z0-9-]{1,64}") && value instanceof String && ((String)value).length() <= 80) return;
        } else if (SCORE.equals(field)) {
            if (value instanceof Number) {
                double n = ((Number)value).doubleValue();
                if (n >= 0 && n <= 10 && Math.rint(n * 2) == n * 2) return;
            }
        } else if (value instanceof Boolean) {
            if (WATCH.equals(field) || FAV.equals(field) || field.matches("list:[a-z0-9-]{1,64}")) return;
            if (field.startsWith(VIEW)) {
                String when = field.substring(VIEW.length());
                if ("?".equals(when)) return;
                try { if (LocalDate.parse(when).toString().equals(when)) return; }
                catch (java.time.DateTimeException ignored) { }
            }
        }
        throw new JSONException("Invalid change");
    }

    private void accept(JSONObject op) throws JSONException {
        JSONObject film = op.has("film") ? movie(op.getJSONObject("film")) : null;
        String key = film == null ? USER : film.getString("key"), field = op.getString("field");
        String writer = op.getString("writer");
        long time = op.getLong("time");
        if (!writer.matches("[A-Za-z0-9-]{1,64}") || time <= 0 || time > 253402300799999L)
            throw new JSONException("Invalid revision");
        Object value = op.get("value");
        validate(key, field, value);
        JSONObject old = edits.get(slot(key, field));
        if (old != null && (old.getLong("time") > time || old.getLong("time") == time
                && old.getString("writer").compareTo(writer) >= 0)) return;
        JSONObject safe = new JSONObject().put("field", field).put("writer", writer).put("time", time).put("value", value);
        if (film != null) safe.put("film", film);
        edits.put(slot(key, field), safe);
        last = Math.max(last, time);
    }

    void change(JSONObject film, String field, Object value) throws JSONException {
        JSONObject op = new JSONObject().put("field", field).put("value", value).put("writer", device)
                .put("time", Math.max(last + 1, System.currentTimeMillis()));
        if (film != null) op.put("film", movie(film));
        accept(op);
    }

    void view(JSONObject film, String date, double rating) throws JSONException {
        change(film, VIEW + (date.isEmpty() ? "?" : date), true);
        if (rating > 0) change(film, SCORE, rating);
        if (flag(film, WATCH)) change(film, WATCH, false);
    }

    void importCsv(HistoryCsv csv, boolean pending) throws JSONException {
        for (HistoryCsv.Entry row : csv.entries) {
            JSONObject film = imported(row);
            if (pending) change(film, WATCH, true);
            else view(film, row.watched, row.score);
        }
    }

    void merge(String data) throws JSONException {
        JSONObject root = new JSONObject(data);
        if (root.getInt("schema") != 1) throw new JSONException("Unknown library version");
        JSONArray rows = root.getJSONArray("changes");
        for (int i = 0; i < rows.length(); i++) accept(rows.getJSONObject(i));
    }

    // Preview against a copy. Re-evaluate on the IO queue at confirmation, so a
    // newer edit (even a removal) cannot be overwritten by an old backup.
    int importMissing(GoogleShelf source) throws JSONException {
        int added=0;
        Set<String> touchedViews=new HashSet<>();
        for (JSONObject op : edits.values()) if (op.optString("field").startsWith(VIEW))
            touchedViews.add(op.getJSONObject("film").getString("key"));
        for (Map.Entry<String,JSONObject> entry : source.edits.entrySet()) {
            if (edits.containsKey(entry.getKey())) continue;
            JSONObject op = entry.getValue(), film = op.optJSONObject("film");
            String field=op.getString("field");
            if (film != null && (VIEW.concat("?").equals(field) || WATCH.equals(field))
                    && touchedViews.contains(film.getString("key"))) continue;
            if (field.startsWith(LIST) && film!=null) {
                JSONObject list=edits.get(slot(USER,field));
                if (list!=null && list.optString("value").isEmpty()) continue;
            }
            accept(op);
            added++;
        }
        return added;
    }

    String encode() throws JSONException {
        String data = new JSONObject().put("schema",1).put("changes",new JSONArray(edits.values())).toString();
        if (data.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new JSONException("Library too large");
        return data;
    }

    GoogleShelf copy() {
        GoogleShelf out = new GoogleShelf(device);
        out.edits.putAll(edits); out.last = last;
        return out;
    }

    boolean flag(JSONObject film, String field) {
        JSONObject item = edits.get(slot(film.optString("key"), field));
        return item != null && item.optBoolean("value");
    }

    double rating(JSONObject film) {
        JSONObject item = edits.get(slot(film.optString("key"), SCORE));
        return item == null ? 0 : item.optDouble("value",0);
    }

    Map<String,String> collections() {
        Map<String,String> names = new LinkedHashMap<>();
        for (JSONObject row : edits.values()) if (!row.has("film") && !row.optString("value").isEmpty())
            names.put(row.optString("field"),row.optString("value"));
        return names;
    }

    /** Keep imports with unresolved IDs in the library, never guess at a remake. */
    boolean catalog(Map<String,JSONObject> watch, Set<String> seen) throws JSONException {
        boolean unresolved = false;
        for (String filter : new String[]{VIEW, SCORE}) for (JSONObject row : rows(filter)) {
            String key = row.getString("key");
            if (key.startsWith("movie:")) seen.add(key);
            else if (!key.startsWith("tv:")) unresolved = true;
        }
        for (JSONObject row : rows(WATCH)) {
            String key = row.getString("key");
            if (!key.startsWith("movie:")) { unresolved = true; continue; }
            long n = Long.parseLong(key.substring(6));
            if (n>Integer.MAX_VALUE) { unresolved = true; continue; }
            watch.put(key, movie(row).put("type","movie").put("id",(int)n));
        }
        return unresolved;
    }

    List<JSONObject> rows(String filter) throws JSONException {
        List<JSONObject> items = new ArrayList<>();
        for (JSONObject op : edits.values()) {
            String field = op.getString("field");
            if (!op.has("film") || !(filter.equals(field) || VIEW.equals(filter) && field.startsWith(VIEW))) continue;
            if (SCORE.equals(field) ? op.optDouble("value",0) <= 0 : !op.optBoolean("value")) continue;
            JSONObject m = movie(op.getJSONObject("film")).put("field",field).put("time",op.getLong("time"));
            if (field.startsWith(VIEW)) m.put("date",field.substring(VIEW.length()));
            items.add(m);
        }
        items.sort((a,b) -> {
            if (VIEW.equals(filter)) {
                String x = a.optString("date"), y = b.optString("date");
                int date = ("?".equals(y) ? "" : y).compareTo("?".equals(x) ? "" : x);
                if (date != 0) return date;
            }
            return Long.compare(b.optLong("time"), a.optLong("time"));
        });
        return items;
    }
}
