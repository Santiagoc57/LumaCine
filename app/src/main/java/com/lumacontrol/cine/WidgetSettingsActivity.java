package com.lumacontrol.cine;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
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
        int p = Ui.dp(this, 20);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        setContentView(sv);

        box.addView(Ui.backBar(this, "Opciones"));
        box.addView(section("Copia de seguridad"));
        box.addView(link("Guardar una copia (listas elegidas, diario, emojis, opciones)", () -> startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "luma-cine-" + java.time.LocalDate.now() + ".json"), 21)));
        box.addView(link("Restaurar una copia", () -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 22)));
        box.addView(Ui.text(this, "Las claves (TMDB, OpenAI, OMDb, RapidAPI) y tu sesión no se guardan en la copia: se vuelven a poner en Ajustes.", 12, Ui.DIM));

        box.addView(section("Acerca de"));
        box.addView(Ui.text(this, "Luma Cine " + BuildConfig.VERSION_NAME, 14, Ui.FG));
        box.addView(link("Novedades de esta versión", () -> news(this)));
        java.io.File crash = new java.io.File(getFilesDir(), "crash.txt");
        if (crash.exists()) box.addView(link("Enviar el último error", () -> {
            try {
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Error de Luma Cine").putExtra(Intent.EXTRA_TEXT, Store.read(crash)), "Enviar error"));
            } catch (Exception ignored) { }
        }));

        box.addView(section("Avisos"));
        CheckBox notif = check("Avisarme de capítulos nuevos y estrenos en Colombia", "n_notify", true);
        notif.setOnCheckedChangeListener((x, on) -> { Store.put(this, "n_notify", on ? "1" : "0"); NotifyJob.schedule(this); });
        box.addView(notif);
        TextView test = Ui.text(this, "Revisar ahora", 13, Ui.LIVE);
        test.setPadding(0, Ui.dp(this, 6), 0, 0);
        test.setOnClickListener(v -> new Thread(() -> NotifyJob.check(getApplicationContext())).start());
        box.addView(test);
        box.addView(section("Para esta noche · entre semana"));
        box.addView(choice("n_week_max", "115", new String[][]{{"0", "Sin límite de duración"}, {"90", "Películas de hasta 1 h 30"}, {"115", "Películas de hasta 2 h"}, {"140", "Películas de hasta 2 h 20"}}));
        box.addView(check("Incluir series entre semana", "n_series_week", true));
        box.addView(section("Para esta noche · fin de semana"));
        box.addView(choice("n_weekend_min", "120", new String[][]{{"0", "Cualquier duración"}, {"120", "Preferir películas largas (2 h o más)"}}));
        box.addView(section("Para esta noche · nota mínima en TMDB"));
        box.addView(choice("n_min_vote", "0", new String[][]{{"0", "Cualquiera"}, {"6", "6 o más"}, {"7", "7 o más"}, {"8", "8 o más"}}));
        List<String[]> chips = Pick.chips(this);

        box.addView(section("Widget principal · qué recomienda"));
        box.addView(radios(chips, "w_source", "Todas tus listas"));
        box.addView(section("Widget principal · qué muestra"));
        box.addView(check("Etiqueta de arriba", "w_label", true));
        box.addView(check("Notas (TMDB, IMDb, Rotten, FA)", "w_rates", true));
        box.addView(check("Sinopsis corta", "w_over", false));
        box.addView(check("Botones (IA, tráiler, otra, buscar)", "w_buttons", true));

        box.addView(section("Widget de varias · sus tres columnas"));
        for (int i = 0; i < 3; i++) box.addView(column(i));
        box.addView(Ui.text(this, "En el widget, toca el nombre de una columna para ver otras tres.", 12, Ui.DIM));

        TextView hint = Ui.text(this, "Para agregar el 3×3: mantén presionado el inicio del teléfono → Widgets → Luma Cine → «Cuadrícula 3×3». Para volver aquí: mantén presionado el widget → Ajustes del widget.", 12, Ui.DIM);
        hint.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 16));
        box.addView(hint);

        TextView done = Ui.text(this, "Listo", 15, Ui.BG);
        done.setGravity(Gravity.CENTER);
        done.setBackground(Ui.round(Ui.FG, Ui.dp(this, 22)));
        done.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        done.setOnClickListener(v -> finish());
        box.addView(done);
    }

    static final java.util.Set<String> SECRET = new java.util.HashSet<>(java.util.Arrays.asList("tmdb", "openai", "omdb", "rapid", "tmdb4", "v4access", "v4req", "session", "account", "req_token"));

    TextView link(String t, Runnable go) {
        TextView v = Ui.text(this, t, 14, Ui.LIVE);
        v.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        v.setOnClickListener(x -> go.run());
        return v;
    }

    static final String NEWS = "• Más rápida: versión optimizada, tu lista en memoria y cuadrículas que cargan a medida que bajas\n"
            + "• Listas inteligentes por tema o persona, portada con IA, renombrar y compartir listas\n"
            + "• Búsqueda que reconoce personas; swipe en la ficha sigue la fila de donde vienes\n"
            + "• FilmAffinity guardado para siempre y completado de a poco\n"
            + "• Diario de lo que ves y estadísticas del año, con resumen para compartir\n"
            + "• Calendario de estrenos y capítulos de tus listas\n"
            + "• El inicio abre al instante con lo guardado; desliza hacia abajo para actualizar\n"
            + "• Funciona sin conexión con lo último que cargó\n"
            + "• Copia de seguridad y envío del último error\n"
            + "• Las notas de IMDb y Rotten que faltan se vuelven a buscar cada semana";

    static void news(android.app.Activity a) {
        Ui.dialog(a, "Novedades · " + BuildConfig.VERSION_NAME).setMessage(NEWS).setPositiveButton("Listo", null).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (req == 21) {
                org.json.JSONObject out = new org.json.JSONObject().put("app", "luma-cine").put("version", BuildConfig.VERSION_NAME);
                for (java.util.Map.Entry<String, ?> e : Store.p(this).getAll().entrySet())
                    if (!SECRET.contains(e.getKey()) && e.getValue() instanceof String) out.put(e.getKey(), e.getValue());
                try (java.io.OutputStream o = getContentResolver().openOutputStream(data.getData())) { o.write(out.toString().getBytes("UTF-8")); }
                android.widget.Toast.makeText(this, "Copia guardada", android.widget.Toast.LENGTH_SHORT).show();
            } else if (req == 22) {
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(getContentResolver().openInputStream(data.getData()), "UTF-8"))) {
                    String l; while ((l = r.readLine()) != null) sb.append(l);
                }
                org.json.JSONObject in = new org.json.JSONObject(sb.toString());
                if (!"luma-cine".equals(in.optString("app"))) throw new Exception("no es una copia de Luma Cine");
                android.content.SharedPreferences.Editor ed = Store.p(this).edit();
                java.util.Iterator<String> it = in.keys();
                while (it.hasNext()) { String k = it.next(); if (!SECRET.contains(k) && !k.equals("app") && !k.equals("version")) ed.putString(k, in.optString(k)); }
                ed.putString("home_built", "").apply();
                android.widget.Toast.makeText(this, "Copia restaurada", android.widget.Toast.LENGTH_SHORT).show();
                recreate();
            }
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "No se pudo: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onPause() { super.onPause(); Store.put(this, "mode", "one"); CineWidget.refresh(this); }

    /** «Columna 1: Películas ▾»: tap to choose its theme. */
    TextView column(int i) {
        TextView v = Ui.text(this, "", 15, Ui.FG);
        v.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        Runnable label = () -> v.setText("Columna " + (i + 1) + ":  " + Pick.themeName(this, CineWidget.col(this, i)) + "  ▾");
        label.run();
        v.setOnClickListener(x -> {
            List<String[]> t = Pick.themes(this);
            String[] names = new String[t.size()];
            for (int k = 0; k < names.length; k++) names[k] = t.get(k)[1];
            Ui.dialog(this, "Columna " + (i + 1)).setItems(names, (d, w) -> { Store.put(this, "w_col" + i, t.get(w)[0]); label.run(); }).show();
        });
        return v;
    }

    TextView section(String t) {
        TextView v = Ui.mono(this, t);
        v.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 8));
        return v;
    }

    RadioGroup radios(List<String[]> chips, String pref, String allLabel) {
        RadioGroup g = new RadioGroup(this);
        String cur = Store.s(this, pref);
        for (String[] ch : chips) {
            RadioButton r = new RadioButton(this);
            r.setText(ch[0].isEmpty() ? allLabel : ch[1]);
            r.setTextColor(Ui.FG);
            r.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            r.setId(android.view.View.generateViewId());
            g.addView(r);
            if (ch[0].equals(cur)) r.setChecked(true);
            r.setOnCheckedChangeListener((x, on) -> { if (on) { Store.put(this, pref, ch[0]); if (pref.equals("w_source")) Store.put(this, "w_current", ""); } });
        }
        return g;
    }

    RadioGroup choice(String pref, String def, String[][] opts) {
        RadioGroup g = new RadioGroup(this);
        String cur = Store.s(this, pref).isEmpty() ? def : Store.s(this, pref);
        for (String[] o : opts) {
            RadioButton r = new RadioButton(this);
            r.setText(o[1]);
            r.setTextColor(Ui.FG);
            r.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            r.setId(android.view.View.generateViewId());
            g.addView(r);
            if (o[0].equals(cur)) r.setChecked(true);
            r.setOnCheckedChangeListener((x, on) -> { if (on) Store.put(this, pref, o[0]); });
        }
        return g;
    }

    CheckBox check(String label, String pref, boolean def) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setTextColor(Ui.FG);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        c.setChecked(CineWidget.opt(this, pref, def));
        c.setOnCheckedChangeListener((x, on) -> Store.put(this, pref, on ? "1" : "0"));
        return c;
    }
}
