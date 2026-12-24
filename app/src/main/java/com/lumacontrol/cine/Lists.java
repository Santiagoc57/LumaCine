package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** What you can do with your lists: create, order, merge, delete, and move or copy titles between them. */
final class Lists {
    /** Every list (TMDB and smart) in your order: {id, name, count}. */
    static List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.s(c, "lists_json", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject l = a.getJSONObject(i);
                String id = l.optString("id");
                out.add(new JSONObject().put("id", id).put("name", ListActivity.shown(c, id, l.optString("name"))).put("count", Math.max(0, l.optInt("count") + Extras.of(c, id).size() - hiddenCount(c, id))));
            }
            a = Smart.all(c);
            for (int i = 0; i < a.length(); i++) out.add(new JSONObject().put("id", a.getJSONObject(i).optString("id")).put("name", a.getJSONObject(i).optString("name")).put("count", Smart.count(c, a.getJSONObject(i).optString("id"))));
        } catch (Exception ignored) { }
        List<String> order = Arrays.asList(Store.s(c, "list_order").split(","));
        out.sort((x, y) -> rank(order, x) - rank(order, y));
        return out;
    }

    private static int rank(List<String> order, JSONObject l) { int i = order.indexOf(l.optString("id")); return i < 0 ? 9999 : i; }

    private static int hiddenCount(Context c, String id) { int n = 0; for (String x : Smart.hidden(c, id)) if (!x.isEmpty()) n++; return n; }

    /** Why the last one failed, to say it. */
    static volatile String why = "";
    /** How many of the last ones weren't there yet. */
    static volatile int fresh;

    static String titles(int n) { return n + (n == 1 ? " título" : " títulos"); }

    static void saveOrder(Context c, List<JSONObject> l) {
        List<String> ids = new ArrayList<>();
        for (JSONObject x : l) ids.add(x.optString("id"));
        Store.put(c, "list_order", android.text.TextUtils.join(",", ids));
    }

    static void move(Context c, String id, int d) {
        List<JSONObject> l = all(c);
        for (int i = 0; i < l.size(); i++) if (l.get(i).optString("id").equals(id)) {
            if (i + d >= 0 && i + d < l.size()) java.util.Collections.swap(l, i, i + d);
            break;
        }
        saveOrder(c, l);
    }

    static void toast(Activity a, String t) { a.runOnUiThread(() -> Remind.toast(a, t)); }

    static void add(Activity a, JSONObject it) { pick(a, "Añadir a…", new HashSet<>(), l -> run(a, java.util.Collections.singletonList(it), "", l, false, () -> { })); }

    /** Pick a list by name. */
    static void pick(Activity a, String title, Set<String> except, Consumer<JSONObject> go) {
        List<JSONObject> l = all(a);
        l.removeIf(x -> except.contains(x.optString("id")));
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = l.get(i).optString("name") + "  ·  " + l.get(i).optInt("count");
        Ui.dialog(a, title).setItems(names, (d, w) -> go.accept(l.get(w))).show();
    }

    static List<JSONObject> items(Context c, String id) { return Smart.is(id) ? Smart.items(c, Smart.get(c, id), false) : Tmdb.listAll(c, id); }

    /** Puts titles in a list (the ones already there are left alone) and, if moving, takes out of the old one only those that did arrive. Returns how many failed. */
    static int transfer(Context c, List<JSONObject> what, String from, String to, boolean move) {
        Set<String> there = new HashSet<>();
        for (JSONObject x : items(c, to)) there.add(Store.key(x));
        int bad = 0;
        fresh = 0;
        for (JSONObject it : what) {
            try {
                if (there.add(Store.key(it))) { Tmdb.addToList(c, to, it); fresh++; }
                if (move) Tmdb.removeFromList(c, from, it);
            } catch (Exception e) { bad++; why = String.valueOf(e.getMessage()); }
        }
        Store.put(c, "home_built", "");
        return bad;
    }

    static void delete(Activity a, String id, String name, Runnable done) {
        Ui.dialog(a, "¿Eliminar «" + name + "»?")
                .setMessage(Smart.is(id) ? "Se borra de esta app. Las películas y series siguen en tus otras listas." : "Se borra también de tu cuenta de TMDB, y no se puede deshacer. Tus calificaciones no cambian.")
                .setPositiveButton("Seguir", (d, w) -> sure(a, id, name, done))
                .setNegativeButton("Cancelar", null).show();
    }

    /** Second step: the button only works after ticking the box. */
    private static void sure(Activity a, String id, String name, Runnable done) {
        int n = 0;
        for (JSONObject l : all(a)) if (l.optString("id").equals(id)) n = l.optInt("count");
        LinearLayout f = new LinearLayout(a);
        f.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        android.widget.CheckBox ok = new android.widget.CheckBox(a);
        ok.setText("Sí, quiero borrar «" + name + "» con sus " + titles(n));
        ok.setTextColor(Ui.FG);
        ok.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.light ? 0xFFDC2626 : 0xFFEF4444));
        f.addView(ok);
        android.app.AlertDialog d = Ui.dialog(a, "Última confirmación").setView(f)
                .setPositiveButton("Eliminar", (x, w) -> new Thread(() -> {
                    try { remove(a, id); a.runOnUiThread(done); toast(a, "Lista eliminada"); }
                    catch (Exception e) { toast(a, "No se pudo eliminar: " + e.getMessage()); }
                }).start()).setNegativeButton("Cancelar", null).show();
        android.widget.Button go = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
        go.setEnabled(false);
        go.setTextColor(Ui.GHOST);
        ok.setOnCheckedChangeListener((x, on) -> { go.setEnabled(on); go.setTextColor(on ? (Ui.light ? 0xFFDC2626 : 0xFFEF4444) : Ui.GHOST); });
    }

    private static void remove(Context c, String id) throws Exception {
        if (Smart.is(id)) Smart.delete(c, id); else Tmdb.deleteList(c, id);
        new java.io.File(c.getFilesDir(), "cover_" + id + ".png").delete();
        Set<String> home = new LinkedHashSet<>(Arrays.asList(Store.s(c, "home_lists").split(",")));
        if (home.remove(id)) Store.put(c, "home_lists", android.text.TextUtils.join(",", home));
        List<String> src = Tmdb.sources(c);
        if (src.remove(id)) { Store.put(c, "sources", android.text.TextUtils.join(",", src)); Store.put(c, "synced", "0"); }
        for (String p : new String[]{"seen_list", "seen_list_tv"}) if (id.equals(Store.s(c, p))) Store.put(c, p, "");
        Store.put(c, "home_built", "");
    }

    /** The gear of «Mis listas». */
    static void gear(Activity a, Runnable done) {
        Ui.dialog(a, "Organizar").setItems(new String[]{"Ordenar o eliminar listas", "Unir listas", "Mover o copiar títulos"}, (d, w) -> {
            if (w == 0) order(a, done);
            else if (w == 1) merge(a, done);
            else pick(a, "¿De qué lista?", new HashSet<>(), l -> choose(a, l, done));
        }).show();
    }

    /** Drag them by the ≡ (or keeping one pressed); the bin asks twice. */
    static void order(Activity a, Runnable done) {
        ScrollView sv = new ScrollView(a);
        DragRows[] rows = {null};
        rows[0] = new DragRows(a, () -> { Store.put(a, "list_order", android.text.TextUtils.join(",", rows[0].ids())); done.run(); });
        rows[0].setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 8), 0);
        sv.addView(rows[0]);
        for (JSONObject l : all(a)) {
            String id = l.optString("id"), name = l.optString("name");
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.ImageView bin = new android.widget.ImageView(a);
            bin.setImageResource(R.drawable.ic_trash);
            bin.setColorFilter(Ui.DIM);
            bin.setContentDescription("Eliminar " + name);
            int p = Ui.dp(a, 12);
            bin.setPadding(p, p, p, p);
            bin.setOnClickListener(v -> delete(a, id, name, () -> { View x = rows[0].findViewWithTag(id); if (x != null) rows[0].removeView(x); done.run(); }));
            r.addView(bin, new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44)));
            TextView n = Ui.text(a, name, 16, Ui.FG);
            n.setMaxLines(1);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setPadding(Ui.dp(a, 6), 0, 0, 0);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            rows[0].add(id, name, r);
        }
        Ui.dialog(a, "Ordenar mis listas").setView(sv).setPositiveButton("Listo", null).show();
    }

    static void merge(Activity a, Runnable done) {
        List<JSONObject> l = all(a);
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = l.get(i).optString("name") + "  ·  " + l.get(i).optInt("count");
        boolean[] on = new boolean[names.length];
        Ui.dialog(a, "¿Cuáles quieres unir?").setMultiChoiceItems(names, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Seguir", (d, w) -> {
                    List<JSONObject> sel = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) sel.add(l.get(i));
                    if (sel.size() < 2) { toast(a, "Elige al menos dos listas"); return; }
                    String[] sn = new String[sel.size()];
                    for (int i = 0; i < sn.length; i++) sn[i] = sel.get(i).optString("name");
                    Ui.dialog(a, "¿En cuál quedan todos?").setItems(sn, (d2, t) -> {
                        JSONObject to = sel.get(t);
                        List<JSONObject> rest = new ArrayList<>(sel);
                        rest.remove(t);
                        StringBuilder r = new StringBuilder();
                        for (JSONObject x : rest) r.append(r.length() > 0 ? ", " : "").append("«").append(x.optString("name")).append("»");
                        Ui.dialog(a, "Unir en «" + to.optString("name") + "»")
                                .setMessage("Si un título está repetido queda una sola vez.\n\n¿Qué hago con " + r + "?")
                                .setPositiveButton("Conservar", (d3, x) -> join(a, rest, to, false, done))
                                .setNegativeButton("Eliminar", (d3, x) -> join(a, rest, to, true, done))
                                .setNeutralButton("Cancelar", null).show();
                    }).show();
                }).setNegativeButton("Cancelar", null).show();
    }

    private static void join(Activity a, List<JSONObject> from, JSONObject to, boolean delete, Runnable done) {
        toast(a, "Uniendo… puede tardar si son muchos títulos");
        new Thread(() -> {
            int bad = 0, kept = 0;
            for (JSONObject f : from) {
                List<JSONObject> l = items(a, f.optString("id"));
                int b = transfer(a, l, f.optString("id"), to.optString("id"), false);
                bad += b;
                // a list is only deleted if every title arrived (and it wasn't read half-way)
                if (delete) try {
                    if (b == 0 && l.size() >= f.optInt("count")) remove(a, f.optString("id")); else kept++;
                } catch (Exception e) { kept++; }
            }
            try { Tmdb.lists(a); } catch (Exception ignored) { }
            toast(a, (bad == 0 ? "Listas unidas en «" + to.optString("name") + "»" : "Unidas, pero " + Lists.titles(bad) + " no se pudieron pasar") + (kept > 0 ? ". No borré " + kept + " por seguridad" : ""));
            a.runOnUiThread(done);
        }).start();
    }

    /** Posters of a list to tick one by one or all, then move or copy. */
    static void choose(Activity a, JSONObject list, Runnable done) {
        ExecutorService imgs = Executors.newFixedThreadPool(4);
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        String id = list.optString("id");
        Set<String> on = new LinkedHashSet<>();
        List<JSONObject> its = new ArrayList<>();
        LinearLayout f = new LinearLayout(a);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 20), 0);
        LinearLayout head = new LinearLayout(a);
        TextView n = Ui.text(a, "Cargando…", 13, Ui.SOFT), every = Ui.text(a, "Todos", 14, Ui.LIVE);
        every.setPadding(Ui.dp(a, 12), Ui.dp(a, 6), 0, Ui.dp(a, 10));
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(every);
        f.addView(head);
        ScrollView sv = new ScrollView(a);
        GridLayout g = new GridLayout(a);
        g.setColumnCount(3);
        sv.addView(g);
        f.addView(sv, new LinearLayout.LayoutParams(-1, Ui.dp(a, 380)));
        Runnable label = () -> { n.setText(on.isEmpty() ? "Toca los que quieras" : on.size() + (on.size() == 1 ? " elegido" : " elegidos")); every.setText(on.size() == its.size() && !its.isEmpty() ? "Ninguno" : "Todos"); };
        Consumer<Boolean> go = move -> {
            List<JSONObject> sel = new ArrayList<>();
            for (JSONObject x : its) if (on.contains(Store.key(x))) sel.add(x);
            if (sel.isEmpty()) { toast(a, "No elegiste ningún título"); return; }
            pick(a, move ? "Mover a…" : "Copiar a…", new HashSet<>(Arrays.asList(id)), to -> run(a, sel, id, to, move, done));
        };
        android.app.AlertDialog d = Ui.dialog(a, list.optString("name")).setView(f)
                .setPositiveButton("Mover a…", (x, w) -> go.accept(true)).setNegativeButton("Copiar a…", (x, w) -> go.accept(false)).show();
        d.setOnDismissListener(x -> imgs.shutdownNow());
        new Thread(() -> {
            List<JSONObject> l = items(a, id);
            h.post(() -> {
                if (!d.isShowing()) return;
                its.addAll(l);
                label.run();
                int w = (f.getWidth() - Ui.dp(a, 40 + 16)) / 3;
                int[] shown = {0};
                Runnable more = () -> {
                    for (int end = Math.min(shown[0] + 36, l.size()); shown[0] < end; shown[0]++) {
                        JSONObject it = l.get(shown[0]);
                        LinearLayout[] col = {null};
                        col[0] = Ui.tile(a, imgs, h, it, w, x -> {
                            boolean add = on.add(Store.key(it));
                            if (!add) on.remove(Store.key(it));
                            tick(a, col[0], add);
                            label.run();
                        });
                        col[0].setOnLongClickListener(null);
                        col[0].setLongClickable(false);
                        tick(a, col[0], on.contains(Store.key(it)));
                        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                        lp.width = w;
                        lp.setMargins(shown[0] % 3 == 0 ? 0 : Ui.dp(a, 8), 0, 0, Ui.dp(a, 12));
                        g.addView(col[0], lp);
                    }
                };
                more.run();
                sv.setOnScrollChangeListener((v, x, y, ox, oy) -> { if (shown[0] < l.size() && y + v.getHeight() > g.getBottom() - Ui.dp(a, 500)) more.run(); });
                every.setOnClickListener(v -> {
                    boolean all = on.size() < its.size();
                    on.clear();
                    if (all) for (JSONObject x : its) on.add(Store.key(x));
                    for (int i = 0; i < g.getChildCount(); i++) tick(a, (LinearLayout) g.getChildAt(i), all);
                    label.run();
                });
            });
        }).start();
    }

    static void run(Activity a, List<JSONObject> sel, String from, JSONObject to, boolean move, Runnable done) {
        if (sel.size() > 5) toast(a, (move ? "Moviendo " : "Copiando ") + titles(sel.size()) + "…");
        new Thread(() -> {
            int bad = transfer(a, sel, from, to.optString("id"), move);
            boolean tv = false;
            for (JSONObject x : sel) if (Pick.tv(x)) tv = true;
            JSONObject one = sel.size() == 1 && bad == 0 ? sel.get(0) : null;
            String id = to.optString("id"), name = "«" + to.optString("name") + "»";
            if (one != null) {
                boolean had = fresh == 0;
                String local = Pick.tv(one) && !V4.on(a) && !Smart.is(id) ? " (solo en esta app hasta que conectes «Series en tus listas»)" : "";
                Runnable back = () -> new Thread(() -> {
                    try { if (move) Tmdb.addToList(a, from, one); if (!had) Tmdb.removeFromList(a, id, one); Store.put(a, "home_built", ""); a.runOnUiThread(() -> { done.run(); Notice.show(a, one, "Quitada de " + name); }); }
                    catch (Exception e) { toast(a, "No se pudo: " + e.getMessage()); }
                }).start();
                Runnable other = () -> pick(a, "Cambiar a…", new HashSet<>(Arrays.asList(id)), l -> run(a, sel, id, l, true, done));
                a.runOnUiThread(() -> {
                    done.run();
                    if (move) Notice.show(a, one, "Movida a " + name + local, "Deshacer", back);
                    else if (had) Notice.show(a, one, "Ya estaba en " + name);
                    else Notice.show(a, one, "Agregada a " + name + local, "Cambiar lista", other, "Deshacer", back);
                });
                return;
            }
            toast(a, bad == 0 ? (move ? "Movidos a «" : "Copiados a «") + to.optString("name") + "»" + (tv && !V4.on(a) && !Smart.is(to.optString("id")) ? ". Las series cambian solo en esta app hasta que conectes «Series en tus listas»" : "")
                    : "No se pudieron pasar " + bad + " de " + sel.size() + ": " + why);
            a.runOnUiThread(done);
        }).start();
    }

    /** Green check over a poster that's chosen. */
    static void tick(Context c, LinearLayout col, boolean on) { Selection.mark(col, on); }

    static void create(Activity a, Runnable done) {
        LinearLayout f = new LinearLayout(a);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), 0);
        android.widget.EditText n = new android.widget.EditText(a), d = new android.widget.EditText(a);
        n.setHint("Nombre (ej: Navidad, Harry Potter)");
        d.setHint("Descripción (opcional)");
        for (android.widget.EditText e : new android.widget.EditText[]{n, d}) { e.setTextColor(Ui.FG); e.setHintTextColor(Ui.DIM); f.addView(e); }
        boolean ai = Narrator.on(a), art = Narrator.pro(a);
        android.widget.CheckBox smart = box(a, f, "✨ Inteligente: que la IA la llene", false);
        LinearLayout kinds = new LinearLayout(a);
        android.widget.CheckBox mv = box(a, kinds, "Películas", true), tv = box(a, kinds, "Series", false);
        kinds.setVisibility(View.GONE);
        kinds.setPadding(Ui.dp(a, 28), 0, 0, 0);
        f.addView(kinds);
        TextView ask = Ui.text(a, "¿Con qué la armo?", 13, Ui.SOFT);
        ask.setPadding(Ui.dp(a, 28), Ui.dp(a, 8), 0, 0);
        ask.setVisibility(View.GONE);
        f.addView(ask);
        android.widget.RadioGroup src = new android.widget.RadioGroup(a);
        src.setPadding(Ui.dp(a, 28), 0, 0, Ui.dp(a, 6));
        src.setVisibility(View.GONE);
        String[] srcText = {"Ambos", "Con lo que ya tengo en mis listas", "Con títulos nuevos para mí"};
        for (int i = 0; i < srcText.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(a);
            rb.setId(i + 1);
            rb.setText(srcText[i]);
            rb.setTextColor(Ui.FG);
            rb.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            src.addView(rb);
        }
        src.check(1);
        f.addView(src);
        TextView tip = Ui.text(a, "Escribe un tema (Segunda Guerra Mundial, viajes en el tiempo) o una persona (Leonardo DiCaprio): la IA busca todo lo que encaje.", 12, Ui.SOFT);
        tip.setVisibility(View.GONE);
        f.addView(tip);
        android.widget.CheckBox cov = box(a, f, "✨ Crear portada con IA", art);
        if (!ai) { smart.setEnabled(false); smart.setText("✨ Inteligente (conecta una IA en Perfil → Claves, voz y país)"); }
        if (!art) cov.setVisibility(View.GONE);
        smart.setOnCheckedChangeListener((x, on) -> {
            kinds.setVisibility(on ? View.VISIBLE : View.GONE);
            tip.setVisibility(on ? View.VISIBLE : View.GONE);
            ask.setVisibility(on ? View.VISIBLE : View.GONE);
            src.setVisibility(on ? View.VISIBLE : View.GONE);
            d.setVisibility(on ? View.GONE : View.VISIBLE);
            n.setHint(on ? "Tema o persona" : "Nombre (ej: Navidad, Harry Potter)");
        });
        ScrollView scr = new ScrollView(a);
        scr.addView(f);
        Ui.dialog(a, "Nueva lista")
                .setView(scr)
                .setPositiveButton("Crear", (x, w) -> {
                    String name = n.getText().toString().trim();
                    if (name.isEmpty()) return;
                    String from = Smart.FROM[Math.max(0, src.getCheckedRadioButtonId() - 1)];
                    android.widget.Toast.makeText(a, smart.isChecked() ? "Armando la lista…" : "Creando…", android.widget.Toast.LENGTH_SHORT).show();
                    new Thread(() -> {
                        try {
                            Intent open;
                            if (smart.isChecked()) {
                                JSONObject s = Smart.create(a, name, mv.isChecked() || !tv.isChecked(), tv.isChecked(), from);
                                try { Smart.ask(a, s); } catch (Exception e) { Smart.delete(a, s.optString("id")); throw e; }
                                open = ListActivity.of(a, s.optString("name"), "smart", s.optString("id"), "");
                            } else {
                                String id = Tmdb.createList(a, name, d.getText().toString().trim());
                                open = ListActivity.of(a, name, "list", id, "");
                            }
                            Intent o = open.putExtra("make_cover", cov.isChecked());
                            a.runOnUiThread(() -> { done.run(); a.startActivity(o); });
                        } catch (Exception e) { a.runOnUiThread(() -> android.widget.Toast.makeText(a, "No se pudo crear: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show()); }
                    }).start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private static android.widget.CheckBox box(Activity a, LinearLayout f, String t, boolean on) {
        android.widget.CheckBox c = new android.widget.CheckBox(a);
        c.setText(t); c.setTextColor(Ui.FG); c.setChecked(on);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        f.addView(c);
        return c;
    }
}
