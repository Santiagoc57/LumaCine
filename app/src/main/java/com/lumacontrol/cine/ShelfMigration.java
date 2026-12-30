package com.lumacontrol.cine;

import android.content.Context;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Explicit one-time migration. Do not copy credentials, other profiles, search history or API responses. */
final class ShelfMigration {
    static void diary(GoogleShelf shelf, String data) throws Exception {
        JSONArray rows = new JSONArray(data);
        for (int i=0; i<rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            JSONObject film = GoogleShelf.movie(row);
            String date = row.optString("date");
            shelf.change(film,GoogleShelf.VIEW + (date.isEmpty() ? "?" : date),true);
            if (row.optDouble("score",0)>0) shelf.change(film,GoogleShelf.SCORE,row.getDouble("score"));
        }
    }

    private static void active(Context c) throws java.io.IOException {
        if (!Profiles.current(c) || !Tmdb.connected(c)) throw new java.io.IOException();
    }

    interface Page { JSONObject load(int number) throws Exception; }

    // The on-screen catalog drops entries without posters and can return a partial page offline.
    // For transfers we need every ID, in the original order, or the entire edit must fail.
    static List<JSONObject> snapshot(String type, Page source) throws Exception {
        List<JSONObject> rows = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        int pages = 1, total = -1;
        for (int n=1; n<=pages; n++) {
            JSONObject page = source.load(n);
            int count = Math.max(1, page.getInt("total_pages"));
            int expected = page.getInt("total_results");
            if (n == 1) { pages = count; total = expected; }
            if (page.getInt("page") != n || count != pages || pages > 500 || total != expected)
                throw new IOException("Inconsistent account pages");
            JSONArray results = page.getJSONArray("results");
            for (int i=0; i<results.length(); i++) {
                JSONObject row = results.getJSONObject(i);
                if (!ids.add(row.getInt("id"))) throw new IOException("Duplicate account entry");
                JSONObject film = Tmdb.item(type,row);
                if (row.has("rating")) film.put("mine",row.getDouble("rating"));
                rows.add(film);
            }
        }
        if (rows.size() != total) throw new IOException("Incomplete account");
        return rows;
    }

    private static List<JSONObject> account(Context c,String what) throws Exception {
        List<JSONObject> all = new ArrayList<>();
        for (String type : new String[]{"movie","tv"}) {
            String path = Tmdb.acct(c,what + ("movie".equals(type) ? "/movies" : "/tv"));
            all.addAll(snapshot(type,n -> {
                active(c);
                return Tmdb.get(c,path + "&page=" + n);
            }));
        }
        // TMDB returns newest first. GoogleShelf records later additions as the newest.
        Collections.reverse(all);
        return all;
    }

    static void fromProfile(Context c, GoogleShelf shelf) throws Exception {
        active(c);
        diary(shelf,Store.diary(c).toString());
        Set<String> dated = new HashSet<>();
        for (JSONObject item : shelf.rows(GoogleShelf.VIEW)) dated.add(item.getString("key"));
        for (JSONObject row : Tmdb.watched(c,false,account(c,"rated"))) {
            JSONObject film = GoogleShelf.movie(row);
            if (dated.add(film.getString("key"))) shelf.change(film,GoogleShelf.VIEW + "?",true);
            if (row.optDouble("mine",0)>0) shelf.change(film,GoogleShelf.SCORE,row.getDouble("mine"));
        }
        active(c);
        for (JSONObject row : account(c,"watchlist")) shelf.change(row,GoogleShelf.WATCH,true);
        for (JSONObject row : account(c,"favorite")) shelf.change(row,GoogleShelf.FAV,true);
        Tmdb.lists(c);
        Set<String> seenLists = new HashSet<>(Arrays.asList(Tmdb.seenList(c,"movie"),Tmdb.seenList(c,"tv")));
        for (JSONObject list : Lists.all(c)) {
            active(c);
            String key = list.getString("id"), field = GoogleShelf.LIST + key;
            String name = list.optString("name").trim();
            if (name.isEmpty()) name = "Lista";
            shelf.change(null,field,name.substring(0,Math.min(80,name.length())));
            List<JSONObject> members = Smart.is(key) ? Extras.merge(c,key,Smart.saved(Smart.file(c,key))) : Tmdb.listAll(c,key);
            if (members.size() < list.optInt("count")) throw new java.io.IOException();
            for (JSONObject row : members) {
                shelf.change(row,field,true);
                if (seenLists.contains(key) && dated.add(Store.key(row)))
                    shelf.change(row,GoogleShelf.VIEW + "?",true);
            }
        }
        active(c);
    }
}
