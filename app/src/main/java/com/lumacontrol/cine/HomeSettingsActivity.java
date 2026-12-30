package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Reorder and hide home sections, and pick the poster design. */
public class HomeSettingsActivity extends Base {
    DragRows rows;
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
        Ui.jump(this);

        title(box, "Diseño de las filas", "Toca el que más te guste");
        looks = new LinearLayout(this);
        looks.setOrientation(LinearLayout.VERTICAL);
        box.addView(looks);
        drawLooks();

        title(box, "Barra de abajo", "Toca un ícono para moverlo a la izquierda");
        LinearLayout navRow = new LinearLayout(this);
        navRow.setBackground(Ui.round(Ui.PANEL, Ui.dp(this, 28)));
        navRow.setPadding(Ui.dp(this, 6), Ui.dp(this, 5), Ui.dp(this, 6), Ui.dp(this, 5));
        box.addView(navRow);
        drawNav(navRow);

        Ui.toggle(this, box, "Movimiento en Top estrenos", "premieres_motion", true);
        title(box, "Secciones", "Arrastra ≡ para ordenar y apaga las que no uses");
        rows = new DragRows(this, () -> { order = rows.ids(); Store.put(this, "home_order", android.text.TextUtils.join(",", order)); });
        rows.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 18)));
        rows.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        box.addView(rows);
        order = HomeActivity.order(this);
        draw();
        TextView pick = Ui.bold(this, "Elegir qué listas salen en el inicio ›", 14);
        pick.setTextColor(Ui.LIVE);
        pick.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 10));
        pick.setOnClickListener(v -> pickLists());
        box.addView(pick);
        TextView reset = Ui.text(this, "Volver al orden original", 14, Ui.SOFT);
        reset.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 16));
        reset.setOnClickListener(v -> Ui.dialog(this, "¿Volver al orden original?").setMessage("Todas las secciones quedan visibles y como venían. Tus listas no cambian.").setPositiveButton("Sí, volver", (x, w) -> {
            StringBuilder all = new StringBuilder();
            for (String[] q : HomeActivity.SECTIONS) all.append(all.length() > 0 ? "," : "").append(q[0]);
            Store.put(this, "home_order", all.toString());
            Store.put(this, "home_hidden", "");
            order = HomeActivity.order(this);
            draw();
        }).setNegativeButton("Cancelar", null).show());
        box.addView(reset);
    }

    LinearLayout looks;
    final java.util.concurrent.ExecutorService imgs = Ui.pool(3);

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    void title(LinearLayout box, String t, String sub) {
        TextView a = Ui.bold(this, t, 18);
        a.setPadding(0, Ui.dp(this, 28), 0, 0);
        box.addView(a);
        TextView b = Ui.text(this, sub, 13, Ui.DIM);
        b.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 12));
        box.addView(b);
    }

    static final String[][] LOOKS = {{"small", "Pequeños"}, {"normal", "Normales"}, {"big", "Grandes"}, {"wide", "Panorámicos"}};

    /** Each design with your own films, as the row would look. */
    void drawLooks() {
        looks.removeAllViews();
        String cur = Store.s(this, "home_design", "normal");
        List<org.json.JSONObject> ex = new java.util.ArrayList<>();
        for (org.json.JSONObject x : Store.list(this)) if (!x.optString("poster").isEmpty() && !x.optString("backdrop").isEmpty() && ex.size() < 5) ex.add(x);
        LinearLayout line = null;
        for (int i = 0; i < LOOKS.length; i++) {
            if (i % 2 == 0) { line = new LinearLayout(this); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2); if (i > 0) ll.topMargin = Ui.dp(this, 12); looks.addView(line, ll); }
            String id = LOOKS[i][0];
            boolean on = id.equals(cur), wide = id.equals("wide");
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            android.graphics.drawable.GradientDrawable bg = Ui.round(on ? Ui.TINT : Ui.CARD, Ui.dp(this, 18));
            bg.setStroke(Ui.dp(this, on ? 2 : 1), on ? Ui.LIVE : Ui.EDGE);
            c.setBackground(bg);
            c.setClipToOutline(true);
            c.setPadding(Ui.dp(this, 12), Ui.dp(this, 14), 0, Ui.dp(this, 12));
            // a piece of the home: the row's name and its first posters, cut at the edge
            android.widget.FrameLayout mock = new android.widget.FrameLayout(this);
            int w = Ui.dp(this, id.equals("small") ? 34 : id.equals("normal") ? 46 : id.equals("big") ? 62 : 118), hh = wide ? Ui.dp(this, 68) : w * 3 / 2, x = 0;
            for (int k = 0; k < 5 && x < Ui.dp(this, 170); k++) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(Ui.round(Ui.HOLE, Ui.dp(this, 6)));
                iv.setClipToOutline(true);
                android.widget.FrameLayout.LayoutParams il = new android.widget.FrameLayout.LayoutParams(w, hh, Gravity.CENTER_VERTICAL);
                il.leftMargin = x;
                mock.addView(iv, il);
                x += w + Ui.dp(this, 6);
                if (k < ex.size()) {
                    String p = ex.get(k).optString(wide ? "backdrop" : "poster");
                    imgs.submit(() -> { android.graphics.Bitmap b = Img.get(this, p, wide ? "w300" : "w185", w); runOnUiThread(() -> { if (b != null) iv.setImageBitmap(b); }); });
                }
            }
            c.addView(mock, new LinearLayout.LayoutParams(-1, Ui.dp(this, 96)));
            LinearLayout foot = new LinearLayout(this);
            foot.setGravity(Gravity.CENTER_VERTICAL);
            foot.setPadding(0, Ui.dp(this, 10), Ui.dp(this, 12), 0);
            foot.addView(Ui.bold(this, LOOKS[i][1], 14), new LinearLayout.LayoutParams(0, -2, 1));
            ImageView ck = new ImageView(this);
            android.graphics.drawable.GradientDrawable cb = Ui.round(on ? Ui.LIVE : 0x00000000, Ui.dp(this, 11));
            if (!on) cb.setStroke(Ui.dp(this, 2), Ui.GHOST);
            ck.setBackground(cb);
            if (on) { ck.setImageResource(R.drawable.ic_check); ck.setColorFilter(Ui.INK); int q = Ui.dp(this, 3); ck.setPadding(q, q, q, q); }
            foot.addView(ck, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
            c.addView(foot);
            c.setContentDescription("Pósters " + LOOKS[i][1].toLowerCase() + (on ? ", elegido" : ""));
            c.setOnClickListener(v -> { Store.put(this, "home_design", id); drawLooks(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i % 2 == 0) lp.rightMargin = Ui.dp(this, 12);
            line.addView(c, lp);
        }
    }

    /** «Tus listas elegidas»: tick the ones you want. */
    void pickLists() {
        new Thread(() -> {
            List<String> ids = new java.util.ArrayList<>(), names = new java.util.ArrayList<>();
            org.json.JSONArray sm = Smart.all(this);
            for (int i = 0; i < sm.length(); i++) { ids.add(sm.optJSONObject(i).optString("id")); names.add(sm.optJSONObject(i).optString("name")); }
            String err = null;
            try {
                org.json.JSONArray a = Tmdb.lists(this);
                for (int i = 0; i < a.length(); i++) { String id = a.optJSONObject(i).optString("id"); ids.add(id); names.add(ListActivity.shown(this, id, a.optJSONObject(i).optString("name"))); }
            } catch (Exception e) { err = e.getMessage(); }
            String fe = err;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (ids.isEmpty()) { Remind.toast(this, fe == null ? "Aún no tienes listas" : "No se pudieron traer tus listas: " + fe); return; }
                java.util.LinkedHashSet<String> home = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_lists").split(",")));
                home.remove("");
                boolean[] on = new boolean[ids.size()];
                for (int i = 0; i < on.length; i++) on[i] = home.contains(ids.get(i));
                Ui.dialog(this, "Listas en el inicio").setMultiChoiceItems(names.toArray(new String[0]), on, (d, w, c) -> { if (c) home.add(ids.get(w)); else home.remove(ids.get(w)); })
                        .setPositiveButton("Guardar", (d, w) -> Store.put(this, "home_lists", android.text.TextUtils.join(",", home))).setNegativeButton("Cancelar", null).show();
            });
        }).start();
    }

    @Override protected void onPause() { super.onPause(); Store.put(this, "home_built", ""); }

    /** The bar as it looks below, in its order. */
    void drawNav(LinearLayout r) {
        r.removeAllViews();
        int[] icons = {R.drawable.ic_home, R.drawable.ic_list, R.drawable.ic_person};
        int k = 0;
        for (int i : Ui.navOrder(this)) {
            String id = Ui.NAV[i][1];
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            boolean first = k++ == 0;
            if (first) b.setBackground(Ui.round(Ui.TINT, Ui.dp(this, 23)));
            ImageView ic = new ImageView(this);
            ic.setImageResource(icons[i]);
            ic.setColorFilter(first ? Ui.LIVE : Ui.SOFT);
            b.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
            TextView t = Ui.text(this, Ui.NAV[i][0], 11, first ? Ui.LIVE : Ui.SOFT);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 2), 0, 0);
            b.addView(t);
            b.setContentDescription("Mover " + Ui.NAV[i][0]);
            b.setOnClickListener(v -> { Ui.moveNav(this, id); drawNav(r); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            r.addView(b, lp);
        }
    }

    String name(String id) { for (String[] x : HomeActivity.SECTIONS) if (x[0].equals(id)) return x[1]; return id; }

    static int icon(String id) {
        switch (id) {
            case "top": return R.drawable.ic_film;
            case "ask": return R.drawable.ic_sparkle;
            case "tonight": return R.drawable.ic_clock;
            case "lists": return R.drawable.ic_list;
            case "pending": return R.drawable.ic_eye;
            case "foryou": return R.drawable.ic_heart;
            case "newplat": return R.drawable.ic_tv;
            case "rated": return R.drawable.ic_check;
            default: return R.drawable.ic_star_w;
        }
    }

    void draw() {
        rows.removeAllViews();
        for (String id : order) {
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL);
            ImageView ic = new ImageView(this);
            ic.setImageResource(icon(id));
            c.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
            TextView t = Ui.text(this, name(id), 15, Ui.FG);
            t.setMaxLines(2);
            t.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
            c.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            android.widget.Switch sw = new android.widget.Switch(this);
            sw.setContentDescription("Mostrar " + name(id));
            c.addView(sw);
            Runnable look = () -> { boolean on = sw.isChecked(); ic.setColorFilter(on ? Ui.LIVE : Ui.GHOST); t.setTextColor(on ? Ui.FG : Ui.DIM); };
            sw.setChecked(!HomeActivity.hidden(this, id));
            look.run();
            sw.setOnCheckedChangeListener((x, on) -> {
                java.util.LinkedHashSet<String> h = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Store.s(this, "home_hidden").split(",")));
                h.remove("");
                if (on) h.remove(id); else h.add(id);
                Store.put(this, "home_hidden", android.text.TextUtils.join(",", h));
                look.run();
            });
            c.setOnClickListener(v -> sw.toggle());
            rows.add(id, name(id), c);
        }
    }
}
