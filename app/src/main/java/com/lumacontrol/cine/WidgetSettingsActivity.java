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
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        setContentView(sv);

        String part = getIntent().getStringExtra("part");
        box.addView(Ui.backBar(this, "data".equals(part) ? "Copia de seguridad" : "help".equals(part) ? "Ayuda" : "night".equals(part) ? "Para esta noche" : "Widgets"));
        Ui.jump(this);
        if ("data".equals(part)) { backup(Ui.card(this, box, "Tus datos")); return; }
        if ("help".equals(part)) { about(Ui.card(this, box, "Acerca de")); return; }
        LinearLayout card;
        if ("night".equals(part)) {
            card = Ui.card(this, box, "Entre semana");
            card.addView(choice("n_week_max", "115", new String[][]{{"0", "Sin límite de duración"}, {"90", "Películas de hasta 1 h 30"}, {"115", "Películas de hasta 2 h"}, {"140", "Películas de hasta 2 h 20"}}));
            card.addView(check("Incluir series entre semana", "n_series_week", true));
            card = Ui.card(this, box, "Fin de semana");
            card.addView(choice("n_weekend_min", "120", new String[][]{{"0", "Cualquier duración"}, {"120", "Preferir películas largas (2 h o más)"}}));
            card = Ui.card(this, box, "Nota mínima en TMDB");
            card.addView(choice("n_min_vote", "0", new String[][]{{"0", "Cualquiera"}, {"6", "6 o más"}, {"7", "7 o más"}, {"8", "8 o más"}}));
            return;
        }
        List<String[]> chips = Pick.chips(this);

        card = Ui.card(this, box, "Widget principal · qué recomienda");
        card.addView(radios(chips, "w_source", "Todas tus listas"));
        card = Ui.card(this, box, "Widget principal · qué muestra");
        card.addView(check("Etiqueta de arriba", "w_label", true));
        card.addView(check("Notas (TMDB, IMDb, Rotten, FA)", "w_rates", true));
        card.addView(check("Sinopsis corta", "w_over", false));
        card.addView(check("Botones (IA, tráiler, otra, buscar)", "w_buttons", true));

        card = Ui.card(this, box, "Cuadrícula 3×3 · sus columnas");
        for (int i = 0; i < 3; i++) card.addView(column(i));
        card.addView(Ui.text(this, "En el widget, desliza cada columna, o toca su nombre para ver otras.", 12, Ui.DIM));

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

    void backup(LinearLayout box) {
        box.addView(link("Guardar una copia (listas elegidas, diario, emojis, opciones)", () -> startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "luma-cine-" + java.time.LocalDate.now() + ".json"), 21)));
        box.addView(link("Restaurar una copia", () -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 22)));
        box.addView(Ui.text(this, "Las claves (TMDB, OpenAI, OMDb, RapidAPI) y tu sesión no se guardan en la copia: se vuelven a poner en Ajustes.", 12, Ui.DIM));
    }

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

    static final java.util.Set<String> SECRET = new java.util.HashSet<>(java.util.Arrays.asList("tmdb", "openai", "omdb", "rapid", "tmdb4", "v4access", "v4req", "session", "account", "req_token"));

    TextView link(String t, Runnable go) {
        TextView v = Ui.text(this, t, 14, Ui.LIVE);
        v.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        v.setOnClickListener(x -> go.run());
        return v;
    }

    static final String NEWS = "• Visto, Watchlist, Mis listas y Favoritos, a un toque en tu perfil\n"
            + "• Al marcar una como vista sale sola de la Watchlist; y cada cambio se avisa, con «Deshacer»\n"
            + "• Ficha: datos en dos columnas, curiosidades y banda sonora con fragmentos de 30 segundos\n"
            + "• Compartir: elige el formato (feed, cuadrado o historia) y mándala directo a Instagram o WhatsApp\n"
            + "• Buscar: pósters o lista, orden, filtros y listas populares de otras personas\n"
            + "• Personalizar el inicio con ejemplos, y «+ Añadir» en los avisos\n"
            + "• Widget de vidrio: tres columnas (pelis, series y docs) y cada una se desliza por su cuenta\n"
            + "• Busca por estudio: Pixar, Disney, Marvel, Ghibli, A24…\n"
            + "• «Imágenes»: escenas y pósters; toca para ver en grande y mantén presionada para usarla de fondo\n"
            + "• «Cartelera» dentro de la ficha: si la película está en cines de Medellín, ahí mismo ves sus horarios\n"
            + "• Perfil más ordenado y con buscador: escribe lo que necesitas y te lleva justo a esa opción\n"
            + "• Cartelera de Cine Colombia Vizcaya, y los miércoles te aviso a las 9 y a las 12 si hay una muy buena\n"
            + "• «Recomendados para ti»: se arma con lo que viste y calificaste, con «Ver todo»\n"
            + "• «Top estrenos»: en el mundo, en Colombia y próximamente; taquilla y lo más visto del mes van en su filtro\n"
            + "• «Estrenos en plataformas»: cada póster con su logo; ordena o filtra por plataforma\n"
            + "• Listas y secciones del inicio: se ordenan arrastrando\n"
            + "• El «+» de las listas ahora flota, y borrar una lista pide dos confirmaciones\n"
            + "• Sigue a un actor o director y te aviso cuando saque película o serie";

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
