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
public class WidgetSettingsActivity extends Base {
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
        box.addView(Ui.backBar(this, "data".equals(part) ? "Tus datos" : "help".equals(part) ? "Novedades y acerca de" : "how".equals(part) ? "Cómo se usa" : "privacy".equals(part) ? "Privacidad y créditos" : "night".equals(part) ? "Para esta noche" : "Widgets"));
        Ui.jump(this);
        if ("data".equals(part)) { data(box); return; }
        if ("help".equals(part)) { about(box); return; }
        if ("how".equals(part)) { how(box); return; }
        if ("privacy".equals(part)) { privacy(box); return; }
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
        if (bad) auto.setTextColor(Ui.BAD);
        TextView cloud = Ui.option(this, card, "Copia semanal en Google Drive", Cloud.state(this), this::cloud);
        if (Cloud.bad(this)) cloud.setTextColor(Ui.BAD);
        Ui.option(this, card, "Guardar una copia ahora", "", () -> startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "luma-cine-" + java.time.LocalDate.now() + ".json"), 21));
        Ui.option(this, card, "Restaurar una copia", "", () -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 22));
        card.addView(Ui.text(this, "Guarda tu diario, emojis y opciones. Las claves no van en la copia.", 12, Ui.DIM));
        Ui.option(this, Ui.card(this, box, "Traer tu historial"), "Importar historial", "Desde Letterboxd o IMDb", () -> startActivity(new Intent(this, ImportActivity.class)));
        Ui.option(this, Ui.card(this, box, "Empezar de cero"), "Borrar todo de este teléfono", "Diario, claves y opciones", () -> Session.wipe(this)).setTextColor(Ui.BAD);
    }

    void cloud() {
        if (!Cloud.on(this)) { Ui.dialog(this, "Copia en Google Drive").setMessage("Se abre el selector de archivos: toca ☰ arriba, elige Drive y luego «Guardar».\n\nCada semana reemplazo ese mismo archivo.").setPositiveButton("Elegir", (d, w) -> Cloud.pick(this, 24)).setNegativeButton("Cancelar", null).show(); return; }
        Ui.dialog(this, "Copia en Google Drive").setItems(new String[]{"Guardar ahora", "Elegir otro archivo", "Apagar"}, (d, w) -> {
            if (w == 0) new Thread(() -> cloud(Cloud.save(this, true) ? null : "No pude guardar en Drive")).start();
            else if (w == 1) Cloud.pick(this, 24);
            else { Cloud.off(this); recreate(); }
        }).show();
    }
    private void cloud(String bad) { runOnUiThread(() -> { if (isDestroyed()) return; android.widget.Toast.makeText(this, bad == null ? "Copia guardada en Drive" : bad, android.widget.Toast.LENGTH_LONG).show(); recreate(); }); }

    void folder() { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), 23); }

    void about(LinearLayout to) {
        LinearLayout box = Ui.card(this, to, "Luma Cine " + BuildConfig.VERSION_NAME);
        Ui.option(this, box, "Novedades de esta versión", "", () -> news(this));
        Ui.option(this, box, "Buscar versión nueva", "Tienes la " + BuildConfig.VERSION_NAME, () -> Update.now(this));
        Ui.option(this, box, "Qué tan rápida va", Pace.brief(this), () -> Ui.dialog(this, "Qué tan rápida va").setMessage(Pace.all(this)).setPositiveButton("Listo", null).show());
        Ui.option(this, box, "Contar un problema", new java.io.File(getFilesDir(), "crash.txt").exists() ? "Va con el último error que hubo" : "", this::trouble);
        Ui.option(this, box, "Privacidad y créditos", "", () -> startActivity(new Intent(this, WidgetSettingsActivity.class).putExtra("part", "privacy")));
    }

    /** You see the message and choose who gets it. */
    void trouble() {
        String e = "";
        try { e = Store.read(new java.io.File(getFilesDir(), "crash.txt")); } catch (Exception ignored) { }
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Luma Cine: un problema")
                .putExtra(Intent.EXTRA_TEXT, "Qué estaba haciendo y qué pasó:\n\n\n—\nLuma Cine " + BuildConfig.VERSION_NAME + " · Android " + android.os.Build.VERSION.RELEASE + " · " + android.os.Build.MODEL + (e.isEmpty() ? "" : "\n\n" + e.substring(0, Math.min(6000, e.length())))), "Contar un problema"));
    }

    /** A little picture and what to do, one per line. */
    void tips(LinearLayout to, String title, String[][] l) {
        LinearLayout c = Ui.card(this, to, title);
        for (String[] x : l) {
            LinearLayout r = new LinearLayout(this);
            r.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            r.addView(Ui.text(this, x[0], 20, Ui.FG));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(Ui.dp(this, 14), 0, 0, 0);
            t.addView(Ui.bold(this, x[1], 15));
            t.addView(Ui.text(this, x[2], 14, Ui.SOFT));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(r);
        }
    }

    void how(LinearLayout to) {
        tips(to, "Lo básico", new String[][]{
                {"🔎", "Busca", "Por título, persona, tema o con una foto de un póster."},
                {"👆", "Deja hundido un póster", "Lo guardas, lo calificas, lo marcas como visto o pides que te avise. Toca otros y lo haces con varios a la vez."},
                {"⭐", "Califica", "Con una nota sé qué recomendarte. Queda también en tu cuenta de TMDB."},
                {"✨", "¿Qué veo hoy?", "Di cuánto tiempo tienes y qué quieres sentir, y te doy tres."}});
        tips(to, "Para sacarle más", new String[][]{
                {"📺", "Elige tus plataformas", "Lo que ya pagas sale primero. Están en Perfil › Mis plataformas."},
                {"🧩", "Pon el widget", "Una recomendación nueva cada día en tu pantalla de inicio."},
                {"📥", "Trae tu historial", "Desde Letterboxd o IMDb, en Perfil › Tus datos."}});
        LinearLayout c = Ui.card(this, to, "La bienvenida");
        Ui.option(this, c, "Ver la bienvenida otra vez", "Cambia tus gustos o mira tu entrada", () -> WelcomeActivity.start(this, false));
    }

    void privacy(LinearLayout to) {
        tips(to, "Qué pasa con tus datos", new String[][]{
                {"📱", "Se quedan en tu teléfono", "Tu diario, tus emojis, tus claves y tus opciones. No hay un servidor de Luma Cine, ni anuncios, ni medición de uso."},
                {"☁️", "En tu cuenta de TMDB", "Tus listas, favoritos y notas."},
                {"✨", "A la IA, solo si la conectas", "Lo que le pides, títulos de tus listas y las fotos que busques. En el plan gratis, Google puede usarlo para mejorar sus productos."}});
        tips(to, "A quién le pregunta la app", new String[][]{
                {"🎬", "TMDB", "Pósters, fichas y listas. Las plataformas vienen de JustWatch."},
                {"⭐", "OMDb y FilmAffinity", "Las notas, si pones esas claves. FilmAffinity llega por RapidAPI."},
                {"▶️", "YouTube e iTunes", "Tráilers y música."},
                {"🍿", "Cine Colombia", "Su cartelera pública, si eliges un cine."}});
        LinearLayout c = Ui.card(this, to, "Créditos");
        android.widget.ImageView i = new android.widget.ImageView(this);
        i.setImageResource(R.drawable.badge_tmdb);
        i.setContentDescription("TMDB");
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, Ui.dp(this, 28));
        il.setMargins(0, Ui.dp(this, 8), 0, Ui.dp(this, 10));
        i.setAdjustViewBounds(true);
        c.addView(i, il);
        c.addView(Ui.text(this, "Este producto usa la API de TMDB pero no está avalado ni certificado por TMDB. Dónde ver cada título: datos de JustWatch.", 14, Ui.SOFT));
    }

    static final String NEWS = "• El buscador sugiere desde las primeras letras y entiende errores de dedo\n"
            + "• El inicio ya no salta: cada fila tiene su lugar mientras carga\n"
            + "• La barra de arriba queda fija con el título y las pestañas, y el + rebota\n"
            + "• Actores y directores con el mismo diseño: una fila por oficio, avisos en el + y biografía en español\n"
            + "• La campana solo sale si pediste aviso\n"
            + "• Franjas grises entre secciones y actores, y «Con detalles» renovada, con corazón y ojo";

    static void news(android.app.Activity a) {
        Ui.dialog(a, "Novedades · " + BuildConfig.VERSION_NAME).setMessage(NEWS).setPositiveButton("Listo", null).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == 24) { new Thread(() -> cloud(Cloud.chosen(this, data.getData()))).start(); return; }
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
