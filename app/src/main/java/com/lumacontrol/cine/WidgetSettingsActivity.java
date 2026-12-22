package com.lumacontrol.cine;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Options for both widgets: what they recommend and what they show. Opens when you add a widget or long-press → reconfigure. */
public class WidgetSettingsActivity extends Activity {
    int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        setContentView(sv);

        String part = getIntent().getStringExtra("part");
        box.addView(Ui.backBar(this, "data".equals(part) ? "Tus datos" : "help".equals(part) ? "Ayuda" : "night".equals(part) ? "Para esta noche" : "Widgets"));
        Ui.jump(this);
        if ("data".equals(part)) { data(box); return; }
        if ("help".equals(part)) { about(Ui.card(this, box, "Acerca de")); return; }
        LinearLayout card;
        if ("night".equals(part)) {
            night(Ui.card(this, box, "Qué te sugiere"));
            return;
        }
        card = Ui.card(this, box, "Widget principal");
        TextView[] v = new TextView[1];
        String[][] from = Pick.chips(this).toArray(new String[0][]);
        from[0] = new String[]{"", "Todas tus listas"};
        v[0] = Ui.option(this, card, "Qué recomienda", name(from, Store.s(this, "w_source")), () -> Ui.choose(this, "¿Qué recomienda el widget?", from, Store.s(this, "w_source"), x -> { Store.put(this, "w_source", x); Store.put(this, "w_current", ""); v[0].setText(name(from, x)); }));
        Ui.toggle(this, card, "Etiqueta de arriba", "w_label", true);
        Ui.toggle(this, card, "Notas de IMDb, Rotten y demás", "w_rates", true);
        Ui.toggle(this, card, "Sinopsis corta", "w_over", false);
        Ui.toggle(this, card, "Botones: IA, tráiler, otra y buscar", "w_buttons", true);
        pin(card, CineWidget.class);
        card = Ui.card(this, box, "Cuadrícula 3×3");
        for (int i = 0; i < 3; i++) column(card, i);
        pin(card, CineGridWidget.class);
    }

    static String name(String[][] opts, String now) { for (String[] o : opts) if (o[0].equals(now)) return o[1]; return opts[0][1]; }

    /** Offered while that widget isn't on the home screen. */
    void pin(LinearLayout card, Class<?> widget) {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        android.content.ComponentName w = new android.content.ComponentName(this, widget);
        if (!m.isRequestPinAppWidgetSupported() || m.getAppWidgetIds(w).length > 0) return;
        Ui.option(this, card, "Poner en la pantalla de inicio", "Aún no lo tienes", () -> m.requestPinAppWidget(w, null, null));
    }

    static final String[][] WEEK = {{"0", "Sin límite de duración"}, {"90", "Películas de hasta 1 h 30"}, {"115", "Películas de hasta 2 h"}, {"140", "Películas de hasta 2 h 20"}},
            WEEKEND = {{"0", "Cualquier duración"}, {"120", "Mejor las largas, de 2 h o más"}}, VOTE = {{"0", "Cualquiera"}, {"6", "6 o más"}, {"7", "7 o más"}, {"8", "8 o más"}};

    void night(LinearLayout card) {
        TextView[] v = new TextView[1];
        v[0] = Ui.option(this, card, "Listas para recomendarte", sources(), () -> sources(v[0]));
        pick(card, "Entre semana", "n_week_max", "115", WEEK);
        Ui.toggle(this, card, "Incluir series entre semana", "n_series_week", true);
        pick(card, "Fin de semana", "n_weekend_min", "120", WEEKEND);
        pick(card, "Nota mínima", "n_min_vote", "0", VOTE);
    }

    void pick(LinearLayout card, String name, String pref, String def, String[][] opts) {
        TextView[] v = new TextView[1];
        v[0] = Ui.option(this, card, name, name(opts, Store.s(this, pref, def)), () -> Ui.choose(this, name, opts, Store.s(this, pref, def), x -> { Store.put(this, pref, x); v[0].setText(name(opts, x)); }));
    }

    void data(LinearLayout box) {
        LinearLayout card = Ui.card(this, box, "Copia de seguridad");
        boolean on = !Store.s(this, "auto_dir").isEmpty(), bad = !Store.s(this, "auto_err").isEmpty();
        TextView auto = Ui.option(this, card, "Copia automática cada semana", !on ? "Apagada. Toca para elegir una carpeta"
                : bad ? "✕ No pude guardar en «" + Backup.folder(Store.s(this, "auto_dir")) + "». Elige otra carpeta"
                : "✓ En «" + Backup.folder(Store.s(this, "auto_dir")) + "»" + (Backup.last(this) == 0 ? "" : " · última: " + LibraryActivity.dayLabel(java.time.Instant.ofEpochMilli(Backup.last(this)).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString())), () -> {
            if (Store.s(this, "auto_dir").isEmpty()) { folder(); return; }
            Ui.dialog(this, "Copia automática").setItems(new String[]{"Cambiar de carpeta", "Apagar"}, (d, w) -> { if (w == 0) folder(); else { Store.put(this, "auto_dir", ""); Store.put(this, "auto_err", ""); recreate(); } }).show();
        });
        if (bad) auto.setTextColor(0xFFFCA5A5);
        Ui.option(this, card, "Guardar una copia ahora", "", () -> startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "luma-cine-" + java.time.LocalDate.now() + ".json"), 21));
        Ui.option(this, card, "Restaurar una copia", "", () -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 22));
        card.addView(Ui.text(this, "Guarda tu diario, emojis y opciones. Las claves no van en la copia.", 12, Ui.DIM));
        Ui.option(this, Ui.card(this, box, "Traer tu historial"), "Importar historial", "Desde Letterboxd o IMDb", () -> startActivity(new Intent(this, ImportActivity.class)));
    }

    void folder() { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), 23); }

    void about(LinearLayout box) {
        box.addView(Ui.text(this, "Luma Cine " + BuildConfig.VERSION_NAME, 14, Ui.FG));
        box.addView(link("Novedades de esta versión", () -> news(this)));
        java.io.File crash = new java.io.File(getFilesDir(), "crash.txt");
        if (crash.exists()) box.addView(link("Enviar el último error", () -> {
            try {
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Error de Luma Cine").putExtra(Intent.EXTRA_TEXT, Store.read(crash)), "Enviar error"));
            } catch (Exception ignored) { }
        }));
    }

    TextView link(String t, Runnable go) {
        TextView v = Ui.text(this, t, 14, Ui.LIVE);
        v.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        v.setOnClickListener(x -> go.run());
        return v;
    }

    static final String NEWS = "• Ajustes más simples: cada opción en un renglón, y las claves con chulito o X\n"
            + "• Copia automática cada semana, en Perfil › Tus datos\n"
            + "• Escucha cada voz antes de elegirla\n"
            + "• Cuenta de TMDB más simple: un chulito si está conectada, una X si hay que arreglar algo\n"
            + "• Tu año en cine: tu resumen con gráficas, tu top y tu forma de ver cine, en Perfil\n"
            + "• Cada página se comparte como imagen de historia\n"
            + "• Toca a la derecha para seguir, a la izquierda para volver, y deja hundido para parar";

    static void news(android.app.Activity a) {
        Ui.dialog(a, "Novedades · " + BuildConfig.VERSION_NAME).setMessage(NEWS).setPositiveButton("Listo", null).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (req == 21) {
                try (java.io.OutputStream o = getContentResolver().openOutputStream(data.getData())) { o.write(Backup.make(this)); }
                android.widget.Toast.makeText(this, "Copia guardada", android.widget.Toast.LENGTH_SHORT).show();
            } else if (req == 23) {
                getContentResolver().takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                if (!data.getData().toString().equals(Store.s(this, "auto_dir"))) Store.put(this, "auto_files", "");
                Store.put(this, "auto_dir", data.getData().toString());
                new Thread(() -> { boolean ok = Backup.auto(this, true); runOnUiThread(() -> { if (isDestroyed()) return; android.widget.Toast.makeText(this, ok ? "Copia guardada. Haré una cada semana" : "No pude guardar en esa carpeta", android.widget.Toast.LENGTH_LONG).show(); recreate(); }); }).start();
            } else if (req == 22) {
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(getContentResolver().openInputStream(data.getData()), "UTF-8"))) {
                    String l; while ((l = r.readLine()) != null) sb.append(l);
                }
                org.json.JSONObject in = new org.json.JSONObject(sb.toString());
                if (!"luma-cine".equals(in.optString("app"))) throw new Exception("no es una copia de Luma Cine");
                android.content.SharedPreferences.Editor ed = Store.p(this).edit();
                java.util.Iterator<String> it = in.keys();
                while (it.hasNext()) { String k = it.next(); if (!Backup.SECRET.contains(k) && !k.equals("app") && !k.equals("version")) ed.putString(k, in.optString(k)); }
                ed.putString("home_built", "").apply();
                android.widget.Toast.makeText(this, "Copia restaurada", android.widget.Toast.LENGTH_SHORT).show();
                recreate();
            }
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "No se pudo: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onPause() { super.onPause(); Store.put(this, "mode", "one"); CineWidget.refresh(this); }

    void column(LinearLayout card, int i) {
        TextView[] v = new TextView[1];
        v[0] = Ui.option(this, card, "Columna " + (i + 1), Pick.themeName(this, CineWidget.col(this, i)), () -> Ui.choose(this, "Columna " + (i + 1), Pick.themes(this).toArray(new String[0][]), CineWidget.col(this, i), x -> { Store.put(this, "w_col" + i, x); v[0].setText(Pick.themeName(this, x)); }));
    }

    /** {id, name} of the Watchlist and your lists. */
    List<String[]> lists() {
        List<String[]> all = new java.util.ArrayList<>();
        all.add(new String[]{"w", "Watchlist"});
        try {
            org.json.JSONArray a = new org.json.JSONArray(Store.s(this, "lists_json", "[]"));
            for (int i = 0; i < a.length(); i++) all.add(new String[]{a.getJSONObject(i).optString("id"), a.getJSONObject(i).optString("name").trim()});
        } catch (org.json.JSONException ignored) { }
        return all;
    }

    String sources() {
        List<String> src = Tmdb.sources(this), names = new java.util.ArrayList<>();
        for (String[] l : lists()) if (src.contains(l[0])) names.add(l[1]);
        return names.isEmpty() ? "Ninguna elegida" : names.size() < 4 ? String.join(", ", names) : names.get(0) + ", " + names.get(1) + " y " + (names.size() - 2) + " más";
    }

    void sources(TextView value) {
        List<String[]> all = lists();
        List<String> src = Tmdb.sources(this);
        String[] names = new String[all.size()];
        boolean[] on = new boolean[names.length];
        for (int i = 0; i < names.length; i++) { names[i] = all.get(i)[1]; on[i] = src.contains(all.get(i)[0]); }
        Ui.dialog(this, "¿De qué listas te sugiero?").setMultiChoiceItems(names, on, (d, w, yes) -> {
            List<String> cur = Tmdb.sources(this);
            cur.remove(all.get(w)[0]);
            if (yes) cur.add(all.get(w)[0]);
            Store.put(this, "sources", String.join(",", cur));
            Store.put(this, "chip", "");
            Store.put(this, "synced", "0");
            value.setText(sources());
        }).setPositiveButton("Listo", null).show();
    }
}
