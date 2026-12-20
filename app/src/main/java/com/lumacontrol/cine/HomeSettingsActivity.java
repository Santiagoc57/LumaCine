package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Reorder and hide home sections, and pick the poster design. */
public class HomeSettingsActivity extends Activity {
    LinearLayout rows;
    List<String> order;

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
        box.addView(Ui.backBar(this, "Personalizar el inicio"));

        TextView d = Ui.mono(this, "Diseño de las filas");
        d.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 6));
        box.addView(d);
        RadioGroup g = new RadioGroup(this);
        String cur = Store.s(this, "home_design", "normal");
        String[][] opts = {{"small", "Pósters pequeños (caben más)"}, {"normal", "Pósters normales"}, {"big", "Pósters grandes"}, {"wide", "Tarjetas anchas con la imagen de la película"}};
        for (String[] o : opts) {
            RadioButton r = new RadioButton(this);
            r.setText(o[1]);
            r.setTextColor(Ui.FG);
            r.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            r.setId(android.view.View.generateViewId());
            g.addView(r);
            r.setChecked(o[0].equals(cur));
            r.setOnCheckedChangeListener((x, on) -> { if (on) Store.put(this, "home_design", o[0]); });
        }
        box.addView(g);

        TextView nb = Ui.mono(this, "Barra de abajo · toca un ícono para moverlo a la izquierda");
        nb.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 6));
        box.addView(nb);
        LinearLayout navRow = new LinearLayout(this);
        box.addView(navRow);
        drawNav(navRow);
        TextView s = Ui.mono(this, "Secciones · flechas para ordenar");
        s.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 6));
        box.addView(s);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        box.addView(rows);
        order = HomeActivity.order(this);
        draw();
        TextView hint = Ui.text(this, "«Tus listas elegidas»: abre una lista en «Mis listas» y, en el lápiz, toca «Mostrar en el inicio».", 12, Ui.DIM);
        hint.setPadding(0, Ui.dp(this, 16), 0, 0);
        box.addView(hint);
    }

    @Override protected void onPause() { super.onPause(); Store.put(this, "home_built", ""); }

    void drawNav(LinearLayout r) {
        r.removeAllViews();
        for (int i : Ui.navOrder(this)) {
            String id = Ui.NAV[i][1];
            TextView t = Ui.text(this, Ui.NAV[i][0], 14, Ui.FG);
            t.setBackground(Ui.outline(this, 18));
            t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            t.setOnClickListener(v -> { Ui.moveNav(this, id); drawNav(r); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.dp(this, 8);
            r.addView(t, lp);
        }
    }

    String name(String id) { for (String[] x : HomeActivity.SECTIONS) if (x[0].equals(id)) return x[1]; return id; }

    void draw() {
        rows.removeAllViews();
        for (int i = 0; i < order.size(); i++) {
            String id = order.get(i);
            final int k = i;
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox c = new CheckBox(this);
            c.setText(name(id));
            c.setTextColor(Ui.FG);
            c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            c.setChecked(!HomeActivity.hidden(this, id));
            c.setOnCheckedChangeListener((x, on) -> {
                java.util.LinkedHashSet<String> h = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_hidden").split(",")));
                h.remove("");
                if (on) h.remove(id); else h.add(id);
                Store.put(this, "home_hidden", android.text.TextUtils.join(",", h));
            });
            r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(arrow("▲", () -> move(k, -1)));
            r.addView(arrow("▼", () -> move(k, 1)));
            rows.addView(r);
        }
    }

    TextView arrow(String t, Runnable go) {
        TextView a = Ui.text(this, t, 16, Ui.SOFT);
        a.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        a.setOnClickListener(v -> go.run());
        return a;
    }

    void move(int i, int d) {
        int j = i + d;
        if (j < 0 || j >= order.size()) return;
        java.util.Collections.swap(order, i, j);
        Store.put(this, "home_order", android.text.TextUtils.join(",", order));
        draw();
    }
}
