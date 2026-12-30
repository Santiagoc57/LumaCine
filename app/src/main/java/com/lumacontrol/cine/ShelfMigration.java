package com.lumacontrol.cine;

import android.content.Context;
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

    static void fromProfile(Context c, GoogleShelf shelf) throws Exception {
        active(c);
        diary(shelf,Store.diary(c).toString());
        Set<String> dated = new HashSet<>();
        for (JSONObject item : shelf.rows(GoogleShelf.VIEW)) dated.add(item.getString("key"));
        for (JSONObject row : Tmdb.watched(c,false)) {
            JSONObject film = GoogleShelf.movie(row);
            if (dated.add(film.getString("key"))) shelf.change(film,GoogleShelf.VIEW + "?",true);
            if (row.optDouble("mine",0)>0) shelf.change(film,GoogleShelf.SCORE,row.getDouble("mine"));
        }
        active(c);
        for (JSONObject row : Tmdb.account(c,"watchlist")) shelf.change(row,GoogleShelf.WATCH,true);
        for (JSONObject row : Tmdb.account(c,"favorite")) shelf.change(row,GoogleShelf.FAV,true);
        Tmdb.lists(c);
        for (JSONObject list : Lists.all(c)) {
            active(c);
            String key = list.getString("id"), field = GoogleShelf.LIST + key;
            String name = list.optString("name").trim();
            if (name.isEmpty()) name = "Lista";
            shelf.change(null,field,name.substring(0,Math.min(80,name.length())));
            List<JSONObject> members = Smart.is(key) ? Extras.merge(c,key,Smart.saved(Smart.file(c,key))) : Tmdb.listAll(c,key);
            if (members.size() < list.optInt("count")) throw new java.io.IOException();
            for (JSONObject row : members) shelf.change(row,field,true);
        }
        active(c);
    }
}
