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
        requests.submit(() -> {
            try {
                JSONObject copy = new JSONObject(item.toString());
                if (!copy.has("details")) GuestCatalog.enrich(a,copy);
                JSONObject d = copy.optJSONObject("details");
                if (d == null) return;
                String video = d.optString("trailer"), director = d.optString("director");
                int duration = d.optInt("runtime");
                a.runOnUiThread(() -> {
                    if (!dialog.isShowing() || a.isDestroyed()) return;
                    info.setText(year + (duration>0 ? "  ·  "+duration+" min" : "") + (director.isEmpty() ? "" : "\n"+director));
                    if (summary.length()==0) summary.setText(copy.optString("overview"));
                    if (video.matches("[a-zA-Z0-9_-]{11}")) {
                        trailer.setVisibility(View.VISIBLE);
                        trailer.setOnClickListener(v -> open(a,"https://www.youtube.com/watch?v="+video));
                    }
                });
            } catch (Exception ignored) { /* Summary and link remain available offline. */ }
        });
    }
}
