package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** Import a history CSV (Letterboxd ratings/watched/watchlist, IMDb ratings/watchlist) into the TMDB account signed in. */
public class ImportActivity extends Activity {
    TextView log;
    String mode = "rate";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        setContentView(sv);
        box.addView(Ui.backBar(this, "Importar historial"));
        TextView what = Ui.text(this, "Escoge el archivo .csv de Letterboxd o IMDb. Todo se guarda en tu cuenta de TMDB.", 14, Ui.SOFT);
        what.setPadding(0, Ui.dp(this, 14), 0, 0);
        box.addView(what);
        box.addView(button("Importar calificaciones (y vistas)", "rate"));
        box.addView(button("Importar a la watchlist", "watch"));
        TextView how = Ui.text(this, "Letterboxd: Ajustes → Datos → Exportar. Sale un .zip: descomprímelo y usa ratings.csv, watched.csv o watchlist.csv.\n\nIMDb: abre tus calificaciones o tu Watchlist → ⋯ → Exportar.", 14, Ui.SOFT), ask = Ui.bold(this, "¿Cómo saco el archivo?", 14);
        ask.setTextColor(Ui.LIVE);
        ask.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 8));
        how.setVisibility(android.view.View.GONE);
        ask.setOnClickListener(v -> how.setVisibility(how.getVisibility() == android.view.View.GONE ? android.view.View.VISIBLE : android.view.View.GONE));
        box.addView(ask);
        box.addView(how);
        log = Ui.mono(this, "");
        log.setPadding(0, Ui.dp(this, 18), 0, 0);
        box.addView(log);
    }

    TextView button(String t, String m) {
        TextView v = Ui.text(this, t, 15, Ui.BG);
        v.setGravity(Gravity.CENTER);
        v.setBackground(Ui.round(Ui.FG, Ui.dp(this, 22)));
        v.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        v.setOnClickListener(x -> {
            mode = m;
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 16);
        v.setLayoutParams(lp);
        return v;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        log.setText("Leyendo…");
        new Thread(() -> run(u)).start();
    }

    static List<String> split(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') { if (q && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; } else q = !q; }
            else if (ch == ',' && !q) { out.add(cur.toString()); cur.setLength(0); }
            else cur.append(ch);
        }
        out.add(cur.toString());
        return out;
    }

    void say(String s) { runOnUiThread(() -> log.setText(s)); }

    void run(Uri u) {
        int ok = 0, miss = 0, n = 0;
        StringBuilder missed = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(u), "UTF-8"))) {
            List<String> head = split(r.readLine().replace("\uFEFF", ""));
            int iConst = head.indexOf("Const"), iTitle = head.indexOf("Title"), iName = head.indexOf("Name"), iYear = head.indexOf("Year"),
                    iMy = head.indexOf("Your Rating"), iRating = head.indexOf("Rating");
            if (iTitle < 0) iTitle = iName;
            String line;
            while ((line = r.readLine()) != null) {
                List<String> f = split(line);
                n++;
                String imdb = iConst >= 0 && iConst < f.size() ? f.get(iConst) : "";
                String title = iTitle >= 0 && iTitle < f.size() ? f.get(iTitle) : "";
                String year = iYear >= 0 && iYear < f.size() ? f.get(iYear) : "";
                double score = 0;
                try {
                    if (iMy >= 0 && iMy < f.size() && !f.get(iMy).isEmpty()) score = Double.parseDouble(f.get(iMy));
                    else if (iRating >= 0 && iRating < f.size() && !f.get(iRating).isEmpty()) score = Double.parseDouble(f.get(iRating)) * 2;
                } catch (NumberFormatException ignored) { }
                org.json.JSONObject it = imdb.startsWith("tt") ? Tmdb.byImdb(this, imdb) : null;
                if (it == null && !title.isEmpty()) it = Tmdb.byTitle(this, title, year);
                if (it == null) { miss++; if (missed.length() < 600) missed.append(title).append(", "); continue; }
                try {
                    String type = it.optString("type");
                    if (mode.equals("watch")) Tmdb.watchlist(this, it, true);
                    else if (score > 0) Tmdb.rate(this, type, it.optInt("id"), Math.max(0.5, Math.min(10, Math.round(score * 2) / 2.0)));
                    else Tmdb.markSeen(this, it, 0);
                    ok++;
                } catch (Exception e) { miss++; }
                if (n % 5 == 0) say("Importando… " + ok + " listas · " + miss + " sin encontrar · fila " + n);
            }
            say("Listo: " + ok + " importadas, " + miss + " sin encontrar." + (missed.length() > 0 ? "\nNo encontré: " + missed : ""));
            Store.put(this, "home_built", "");
        } catch (Exception e) {
            say("No pude leer el archivo: " + e.getMessage());
        }
    }
}
