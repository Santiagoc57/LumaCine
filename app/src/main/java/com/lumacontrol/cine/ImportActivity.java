package com.lumacontrol.cine;

import org.json.JSONObject;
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
public class ImportActivity extends Base {
    TextView log;
    String mode = "rate";
    boolean busy;
    volatile boolean closed;
    Thread task;

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("mode", mode);
    }

    @Override protected void onDestroy() {
        closed = true;
        if (task != null) task.interrupt();
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tmdb.connected(this) || !Profiles.current(this)) { finish(); return; }
        if (b != null) mode = b.getString("mode", "rate");
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        setContentView(sv);
        box.addView(Ui.backBar(this, "Importar historial"));
        TextView what = Ui.text(this, "Elige un CSV de Letterboxd o IMDb. Podrás revisarlo antes de guardar. Las notas y pendientes se sincronizan con TMDB. El diario se guarda en este teléfono.", 14, Ui.SOFT);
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
            if (busy) return;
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
        if (req != 1 || busy || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        log.setText("Leyendo…");
        busy = true;
        boolean watch = mode.equals("watch");
        task = new Thread(() -> review(u, watch));
        task.start();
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

    private boolean active() { return !closed && !Thread.currentThread().isInterrupted() && Profiles.current(this) && Tmdb.connected(this); }

    void report(String message, boolean done) {
        runOnUiThread(() -> {
            if (!active()) return;
            log.setText(message);
            if (done) busy = false;
        });
    }

    void review(Uri file, boolean watch) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(file), "UTF-8"))) {
            HistoryCsv parsed = HistoryCsv.read(r, watch);
            if (parsed.entries.isEmpty()) { report("No encontré filas válidas en el CSV.", true); return; }
            StringBuilder preview = new StringBuilder(watch ? "Se añadirán a Watchlist." :
                    "Se marcarán como vistas. Las notas pueden reemplazar las de TMDB y se quitarán pendientes ya vistos. Solo se añadirá al diario lo que tenga fecha de visionado.");
            preview.append("\n\n").append("Filas para revisar").append(" · ").append(parsed.entries.size())
                    .append("\n").append("Filas omitidas").append(" · ").append(parsed.skipped).append("\n");
            for (int i = 0; i < Math.min(parsed.entries.size(), 5); i++) {
                HistoryCsv.Entry item = parsed.entries.get(i);
                preview.append("\n").append(item.label());
                if (item.score > 0) preview.append("  ★ ").append((int)item.score).append("/10");
            }
            if (parsed.entries.size() > 5) preview.append("\n…");
            preview.append("\n\n").append("Las coincidencias dudosas se omitirán. Puedes cancelar sin cambiar tu biblioteca.");
            runOnUiThread(() -> {
                if (!active()) return;
                log.setText("");
                busy = false;
                Ui.dialog(this, "Revisar importación").setMessage(preview.toString())
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Importar historial", (d, v) -> {
                            if (busy || !active()) return;
                            busy = true;
                            task = new Thread(() -> apply(parsed, watch));
                            task.start();
                        }).show();
            });
        } catch (Exception e) { report("No pude leer el CSV. Usa el archivo descomprimido en UTF-8.", true); }
    }

    private JSONObject resolve(HistoryCsv.Entry row) throws Exception {
        // A failed IMDb lookup must not fall through to an unrelated title match.
        if (!row.imdb.isEmpty()) return Tmdb.byImdb(this, row.imdb);
        JSONObject response = Tmdb.get(this, "/search/movie?include_adult=false&query=" + Net.enc(row.title)
                + "&primary_release_year=" + row.year);
        if (response.optInt("total_pages") > 1) return null;
        return HistoryCsv.match(row, response.getJSONArray("results"));
    }

    void apply(HistoryCsv file, boolean watch) {
        int ok = 0, omitted = file.skipped, n = 0, partial = 0;
        java.util.Set<String> imported = new java.util.HashSet<>();
        StringBuilder missed = new StringBuilder();
        for (HistoryCsv.Entry entry : file.entries) {
            if (!active()) return;
            if (n++ % 5 == 0) report("Importando…" + " " + n + " / " + file.entries.size(), false);
            try {
                JSONObject it = resolve(entry);
                if (!active()) return;
                if (it == null || it.optInt("id") <= 0) {
                    omitted++;
                    if (missed.length() < 600) missed.append("\n").append(entry.label());
                    continue;
                }
                String key = Store.key(it) + "/" + entry.watched;
                if (!imported.add(key)) { omitted++; continue; }
                if (watch) Tmdb.watchlist(this, it, true);
                else if (!Tmdb.importSeen(this, it, entry.score, entry.watched).isEmpty()) { partial++; continue; }
                ok++;
            } catch (Exception e) { partial++; }
        }
        if (!active()) return;
        Store.put(this, "home_built", "");
        report("Importadas" + " · " + ok + "\n" + "Filas omitidas" + " · " + omitted
                + (partial == 0 ? "" : "\n" + "Sincronización incompleta en" + " " + partial) + missed, true);
    }
}
