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

        box.addView(Ui.bold(this, "Widgets", 26));
        List<String[]> chips = Pick.chips(this);

        box.addView(section("Widget principal · qué recomienda"));
        box.addView(radios(chips, "w_source", "Todas tus listas"));
        box.addView(section("Widget principal · qué muestra"));
        box.addView(check("Etiqueta de arriba", "w_label", true));
        box.addView(check("Notas (IMDb, Rotten, FA)", "w_rates", true));
        box.addView(check("Sinopsis corta", "w_over", false));
        box.addView(check("Botones (IA, tráiler, otra, buscar)", "w_buttons", true));

        box.addView(section("Widget 3×3 · qué muestra"));
        box.addView(radios(chips, "chip", "Todas tus listas"));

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

    @Override protected void onPause() { super.onPause(); Store.put(this, "mode", "one"); CineWidget.refresh(this); }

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
