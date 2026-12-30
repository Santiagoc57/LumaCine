package com.lumacontrol.cine;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/** Same catalog sheet and same Google actions from Explore and the evening picks. */
final class GuestDetails {
    private static TextView action(Activity a, String label, boolean primary, Runnable run) {
        TextView t = Ui.bold(a,label,18);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(primary ? Ui.INK : Ui.LIVE);
        t.setMinHeight(Ui.dp(a,48));
        t.setFocusable(true);
        if (primary) t.setBackground(Ui.round(Ui.LIVE,Ui.dp(a,24)));
        t.setOnClickListener(v -> run.run());
        return t;
    }

    private static void open(Activity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException missing) { Remind.toast(a,"No encontré un navegador"); }
    }

    static void show(Activity a, JSONObject item, ExecutorService requests, Runnable leaving) {
        show(a,item,requests,leaving,() -> {});
    }

    static void show(Activity a, JSONObject item, ExecutorService requests, Runnable leaving, Runnable regionChanged) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(a,20);
        box.setPadding(p,p, p,0);
        String original = item.optString("orig");
        if (!original.isEmpty() && !original.equalsIgnoreCase(item.optString("title")))
            box.addView(Ui.text(a,original,18,Ui.FG));
        String year = item.optString("year");
        TextView info = Ui.text(a,year,17,Ui.SOFT);
        box.addView(info);
        LinearLayout where=new LinearLayout(a);
        where.setOrientation(LinearLayout.VERTICAL);
        where.setBackground(Ui.round(Ui.CARD,Ui.dp(a,16)));
        where.setPadding(Ui.dp(a,14),0,Ui.dp(a,14),Ui.dp(a,12));
        LinearLayout.LayoutParams whereParams=new LinearLayout.LayoutParams(-1,-2);
        whereParams.topMargin=Ui.dp(a,12);
        box.addView(where,whereParams);
        TextView summary = Ui.text(a,item.optString("overview"),18,Ui.FG);
        summary.setPadding(0,Ui.dp(a,12),0,Ui.dp(a,16));
        box.addView(summary);
        TextView trailer = action(a,"Tráiler",false,() -> {});
        trailer.setVisibility(View.GONE);
        box.addView(trailer,-1,-2);
        TextView save = action(a,"Guardar en pendientes", true,() -> {
            leaving.run();
            GoogleLibraryActivity.open(a,item,GoogleShelf.WATCH);
        });
        box.addView(save,-1,-2);
        box.addView(action(a,"Ya la vi · Favoritos · Listas",false,() -> {
            leaving.run();
            GoogleLibraryActivity.open(a,item,"manage");
        }),-1,-2);
        box.addView(action(a,"Ver ficha en TMDB ↗",false,() -> open(a,"https://www.themoviedb.org/movie/"+item.optInt("id"))),-1,-2);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        AlertDialog dialog = Ui.dialog(a,item.optString("title")).setView(scroll).setNegativeButton("Volver",null).show();
        String owner = GoogleStore.owner(a);
        if (!owner.isEmpty()) {
            // Re-read on focus so returning from an edit updates the bookmark.
            Runnable refresh = () -> GoogleStore.IO.execute(() -> {
                try {
                    GoogleShelf shelf = GoogleStore.load(a,owner).shelf;
                    boolean added = shelf.flag(GoogleShelf.movie(item),GoogleShelf.WATCH);
                    a.runOnUiThread(() -> {
                        if (dialog.isShowing() && !a.isDestroyed() && Profiles.current(a) && owner.equals(GoogleStore.owner(a)))
                            save.setText(added ? "En tu Watchlist  ✓" : "Guardar en pendientes");
                    });
                } catch (Exception ignored) { }
            });
            dialog.getWindow().getDecorView().getViewTreeObserver().addOnWindowFocusChangeListener(focus -> {
                if (focus && dialog.isShowing()) refresh.run();
            });
            refresh.run();
        }
        String originalRegion=GuestOffers.country(a);
        class Load {
            int generation;
            java.util.concurrent.Future<?> job;
            boolean active() {
                return dialog.isShowing() && !a.isDestroyed() && !a.isFinishing() && Profiles.current(a)
                        && owner.equals(GoogleStore.owner(a));
            }
            void run() {
                if (!active()) return;
                int token=++generation;
                if (job!=null) job.cancel(true);
                String country=GuestOffers.country(a);
                where.removeAllViews();
                LinearLayout header=new LinearLayout(a);
                header.setGravity(Gravity.CENTER_VERTICAL);
                header.addView(Ui.bold(a,"Dónde ver",18),new LinearLayout.LayoutParams(0,-2,1));
                TextView region=action(a,SettingsActivity.countryName(country)+"  ▾",false,
                        () -> GuestOffers.chooseCountry(a,this::run));
                region.setMaxWidth(Ui.dp(a,144));
                region.setContentDescription("País de las plataformas"+" · "+SettingsActivity.countryName(country));
                header.addView(region);
                where.addView(header);
                TextView availability=Ui.text(a,"Consultando plataformas…",15,Ui.SOFT);
                availability.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                where.addView(availability);
                job=requests.submit(() -> {
                    JSONObject copy;
                    try { copy = new JSONObject(item.toString()); GuestCatalog.enrich(a,copy,country); }
                    catch (Exception e) { copy=item; }
                    JSONObject result=copy;
                    a.runOnUiThread(() -> {
                        if (!active() || token!=generation || !country.equals(GuestOffers.country(a))) return;
                        JSONObject d=result.optJSONObject("details");
                        if (d!=null) {
                            String video = d.optString("trailer"), director = d.optString("director");
                            int duration = d.optInt("runtime");
                            info.setText(year + (duration>0 ? "  ·  "+duration+" min" : "") + (director.isEmpty() ? "" : "\n"+director));
                            if (summary.length()==0) summary.setText(result.optString("overview"));
                            if (video.matches("[a-zA-Z0-9_-]{11}")) {
                                trailer.setVisibility(View.VISIBLE);
                                trailer.setOnClickListener(v -> open(a,"https://www.youtube.com/watch?v="+video));
                            }
                        }
                        JSONObject offers=GuestOffers.current(result,country);
                        if (offers==null) {
                            availability.setText("No se pudo comprobar la disponibilidad.");
                            where.addView(action(a,"Reintentar",false,this::run));
                            return;
                        }
                        where.removeView(availability);
                        boolean found=false;
                        for (String mode:GuestOffers.MODES) {
                            java.util.Collection<String> names=GuestOffers.providers(offers.optJSONArray(mode)).values();
                            if (names.isEmpty()) continue;
                            found=true;
                            TextView kind=Ui.bold(a,GuestOffers.label(mode),15);
                            kind.setTextColor(mode.equals("flatrate") ? Ui.LIVE : Ui.SOFT);
                            where.addView(kind);
                            TextView values=Ui.text(a,String.join("  ·  ",names),16,Ui.FG);
                            values.setPadding(0,Ui.dp(a,2),0,Ui.dp(a,9));
                            where.addView(values);
                        }
                        if (!found) where.addView(Ui.text(a,"Sin datos en este país",16,Ui.SOFT));
                        TextView credit=Ui.text(a,"Datos de JustWatch vía TMDB",14,Ui.DIM);
                        credit.setPadding(0,Ui.dp(a,4),0,0);
                        where.addView(credit);
                    });
                });
            }
        }
        Load load=new Load();
        dialog.setOnDismissListener(d -> {
            if (load.job!=null) load.job.cancel(true);
            if (!a.isDestroyed() && Profiles.current(a) && owner.equals(GoogleStore.owner(a))
                    && !originalRegion.equals(GuestOffers.country(a))) regionChanged.run();
        });
        load.run();
    }
}
