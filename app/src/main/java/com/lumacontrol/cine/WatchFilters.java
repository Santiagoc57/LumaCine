package com.lumacontrol.cine;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;
import org.json.JSONObject;

/** View-only controls, confined to the full Watchlist. */
final class WatchFilters {
    static final int OLDEST = 6;
    private final int[] order = {-1,OLDEST,4,1,2,3,5,0};
    private final String[] names = {"Más recientes","Más antiguas","Más cortas","Mejor valoradas · TMDB",
            "Estreno reciente","Estreno antiguo","A–Z","Aleatorio"};
    final Set<String> ordered = new HashSet<>();
    private final Set<String> checked = new HashSet<>();
    private final ListActivity host;
    private final TextView platforms, more;
    private boolean filter, loading;

    WatchFilters(ListActivity a, LinearLayout box) {
        host = a;
        LinearLayout row = new LinearLayout(a);
        row.setPadding(0,0,0,Ui.dp(a,12));
        platforms = Ui.bold(a,"En mis plataformas",16);
        platforms.setGravity(Gravity.CENTER);
        platforms.setMinHeight(Ui.dp(a,48));
        platforms.setPadding(Ui.dp(a,10),0,Ui.dp(a,10),0);
        platforms.setOnClickListener(v -> {
            if (!filter && Plat.mine(a).isEmpty()) {
                Plat.choose(a,() -> { filter = !Plat.mine(a).isEmpty(); a.render(); });
            } else { filter = !filter; a.render(); }
        });
        row.addView(platforms,new LinearLayout.LayoutParams(0,-2,1));
        more = Ui.text(a,"",15,Ui.LIVE);
        more.setGravity(Gravity.CENTER);
        more.setMinHeight(Ui.dp(a,48));
        more.setOnClickListener(v -> verify());
        more.setVisibility(View.GONE);
        row.addView(more,new LinearLayout.LayoutParams(0,-2,1));
        row.setVisibility(View.GONE);
        box.addView(row);
    }

    String label() {
        for (int i=0;i<order.length;i++) if (order[i]==host.sort) return names[i];
        return names[0];
    }

    void choose() {
        String[] full = names.clone();
        full[0] += " · " + "guardadas";
        full[1] += " · " + "guardadas";
        Ui.dialog(host,"Ordenar por").setSingleChoiceItems(full,Arrays.asList(names).indexOf(label()),(d,w) -> {
            d.dismiss();
            host.sort=order[w];
            host.render();
        }).show();
    }

    private boolean needs(JSONObject it, String region) {
        return filter && !Tmdb.freshOffers(it,region) || host.sort==4 && Pick.runtime(it)<=0;
    }

    List<JSONObject> apply(List<JSONObject> items) {
        ((View)platforms.getParent()).setVisibility(View.VISIBLE);
        Set<String> mine = Plat.mine(host);
        String region = Store.country(host);
        if (mine.isEmpty()) filter=false;
        platforms.setText((filter ? "✓  " : "") + "En mis plataformas" + (filter ? " · "+region : ""));
        platforms.setSelected(filter);
        platforms.setBackground(Ui.round(filter ? Ui.TINT : Ui.CARD,Ui.dp(host,18)));
        platforms.setTextColor(filter ? Ui.LIVE : Ui.FG);
        int missing=0;
        for (JSONObject it:items) if (needs(it,region)) missing++;
        more.setVisibility(missing==0 ? View.GONE : View.VISIBLE);
        more.setEnabled(!loading);
        more.setText(loading ? "Comprobando…" : "Por comprobar" + " · " + missing + "\n" + "Comprobar más");
        if (filter) items.removeIf(it -> Collections.disjoint(Plat.where(it,region),mine));
        return host.sort==OLDEST ? TonightDeck.oldestFirst(items,ordered) : items;
    }

    /** Check only on demand. Advance past unavailable titles before retrying them. */
    private void verify() {
        if (loading) return;
        List<JSONObject> batch=new ArrayList<>();
        String country = Store.country(host);
        for (int pass=0;pass<2 && batch.isEmpty();pass++) {
            for (JSONObject it:host.items) if (host.passes(it) && needs(it,country) && checked.add(Store.key(it))) {
                batch.add(it);
                if (batch.size()==8) break;
            }
            if (batch.isEmpty()) checked.clear();
        }
        if (batch.isEmpty()) return;
        loading=true;
        more.setEnabled(false);
        more.setText("Comprobando…");
        host.work.submit(() -> {
            List<java.util.concurrent.Future<JSONObject>> jobs = new ArrayList<>();
            for (JSONObject original:batch) jobs.add(host.finds.submit(() -> {
                if (host.isDestroyed() || !Profiles.current(host)) return null;
                JSONObject copy=new JSONObject(original.toString());
                Tmdb.details(host,copy);
                return copy;
            }));
            List<JSONObject> refreshed = new ArrayList<>();
            for (java.util.concurrent.Future<JSONObject> job:jobs) {
                try { JSONObject row=job.get(); if (row!=null) refreshed.add(row); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                catch (java.util.concurrent.ExecutionException ignored) { }
            }
            if (host.isDestroyed() || !Profiles.current(host)) return;
            Store.mergeDetails(host,refreshed);
            host.runOnUiThread(() -> {
                if (host.isDestroyed() || !Profiles.current(host)) return;
                loading=false;
                for (JSONObject item:refreshed) for (int i=0;i<host.items.size();i++)
                    if (Store.key(item).equals(Store.key(host.items.get(i)))) { host.items.set(i,item); break; }
                if (refreshed.isEmpty()) Remind.toast(host,"No se pudo completar la búsqueda. Vuelve a intentarlo.");
                host.render();
            });
        });
    }
}
