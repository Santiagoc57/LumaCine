package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Country and provider IDs are local choices. Offers are only held on the current movie. */
final class GuestOffers {
    private GuestOffers() {}
    static final String[] MODES = {"flatrate","free","ads","rent","buy"};
    static final int MAX_SERVICES = 16;
    private static final long FRESH_MS = 15 * 60_000L;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("catalog.offers." + Profiles.scope(c) + "." + GoogleStore.owner(c), Context.MODE_PRIVATE);
    }

    static String country(Context c) {
        String region = prefs(c).getString("country",Store.country(c));
        for (String[] entry:SettingsActivity.COUNTRIES) if (entry[0].equals(region)) return region;
        return "CO";
    }

    static void chooseCountry(Activity a, Runnable changed) {
        String old = country(a), owner = GoogleStore.owner(a);
        Ui.choose(a,"País de las plataformas",SettingsActivity.COUNTRIES,old,next -> {
            if (old.equals(next) || a.isDestroyed() || !Profiles.current(a) || !owner.equals(GoogleStore.owner(a))) return;
            prefs(a).edit().putString("country",next).apply();
            changed.run();
        });
    }

    static Set<String> selected(Context c, String country) {
        Set<String> result = new LinkedHashSet<>();
        for (String id:prefs(c).getString("services_" + country,"").split(","))
            if (id.matches("[1-9][0-9]{0,5}") && result.size()<MAX_SERVICES) result.add(id);
        return result;
    }

    static void save(Context c, String country, Set<String> ids) {
        prefs(c).edit().putString("services_"+country,String.join(",",ids)).apply();
    }

    static Map<String,String> providers(JSONArray a) {
        Map<String,String> out = new LinkedHashMap<>();
        for (int i=0; a!=null && i<a.length(); i++) {
            JSONObject row=a.optJSONObject(i);
            if (row==null || !(row.opt("id") instanceof Number) || !(row.opt("name") instanceof String)) continue;
            String key=row.optString("id"), name=row.optString("name").trim();
            if (!key.matches("[1-9][0-9]{0,5}") || name.isEmpty() || name.length()>100 || name.matches("(?s).*\\p{Cntrl}.*")) continue;
            out.putIfAbsent(key,name);
        }
        return out;
    }

    static Map<String,String> services(String country) throws Exception {
        JSONObject data=GuestCatalog.request(GuestCatalog.action("services").put("region",country));
        if (!country.equals(data.optString("region"))) throw new java.io.IOException();
        return providers(data.getJSONArray("services"));
    }

    static JSONObject discoverBody(String region, Set<String> ids, int max, int page) throws org.json.JSONException {
        JSONArray values = new JSONArray();
        for (String id:ids) {
            if (!id.matches("[1-9][0-9]{0,5}")) throw new IllegalArgumentException();
            values.put(Integer.parseInt(id));
        }
        if (ids.isEmpty() || ids.size()>MAX_SERVICES) throw new IllegalArgumentException();
        return GuestCatalog.action("discover").put("region",region).put("providers",values)
                .put("maxMinutes",max).put("page",page);
    }

    static JSONObject current(JSONObject it, String country) {
        JSONObject d=it.optJSONObject("details");
        if (d==null || d.optInt("id")!=it.optInt("id") || it.optInt("id")<=0 || Pick.tv(it)) return null;
        JSONObject offers=d.optJSONObject("offers");
        long age=System.currentTimeMillis()-d.optLong("offersAt");
        if (offers==null || !country.equals(offers.optString("region")) || age<0 || age>=FRESH_MS) return null;
        for (String key:MODES) if (offers.optJSONArray(key)==null) return null;
        return offers;
    }

    static List<String> included(JSONObject it, String country, Set<String> ids) {
        JSONObject offers=current(it,country);
        List<String> names=new ArrayList<>();
        if (offers!=null) for (Map.Entry<String,String> entry:providers(offers.optJSONArray("flatrate")).entrySet())
            if (ids.isEmpty() || ids.contains(entry.getKey())) names.add(entry.getValue());
        return names;
    }

    static String label(String key) {
        switch (key) {
            case "flatrate": return "Suscripción";
            case "free": return "Gratis";
            case "ads": return "Con anuncios";
            case "rent": return "Alquiler";
            case "buy": return "Compra";
            default: throw new IllegalArgumentException();
        }
    }

    static String summary(JSONObject it, String country, Set<String> ids) {
        List<String> names=included(it,country,ids);
        if (!names.isEmpty()) return names.get(0);
        JSONObject offers=current(it,country);
        if (offers==null || !ids.isEmpty()) return "Suscripción sin confirmar";
        for (String key:MODES) {
            Map<String,String> services=providers(offers.optJSONArray(key));
            if (!services.isEmpty()) return label(key)+" · "+services.values().iterator().next();
        }
        return "Sin datos en este país";
    }
}
