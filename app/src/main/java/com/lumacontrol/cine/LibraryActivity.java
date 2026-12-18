package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Your library: account lists, your TMDB lists, and upcoming episodes of your series. Settings live here (top right). */
public class LibraryActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Executors.newFixedThreadPool(2), imgs = Executors.newFixedThreadPool(3);
    LinearLayout box, upcoming;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 20));
        sv.addView(box);
        setContentView(Ui.withNav(this, sv, "lib"));
        build();
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    void build() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 8), 0);
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        who.addView(Ui.bold(this, "Perfil", 26));
        who.addView(Ui.text(this, Store.s(this, "user"), 13, Ui.DIM));
        top.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_settings);
        int p = Ui.dp(this, 10);
        gear.setPadding(p, p, p, p);
        gear.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 22)));
        gear.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        top.addView(gear, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        box.addView(top);

        LinearLayout menu = card();
        row(menu, R.drawable.ic_eye_red, "Pendientes por ver", ListActivity.of(this, "Pendientes por ver", "mine", "", ""));
        row(menu, R.drawable.ic_eye, "Watchlist", ListActivity.of(this, "Watchlist", "acct", "watchlist", ""));
        row(menu, R.drawable.ic_star_w, "Calificadas", ListActivity.of(this, "Calificadas", "rated", "", ""));
        row(menu, R.drawable.ic_heart, "Favoritos", ListActivity.of(this, "Favoritos", "acct", "favorite", ""));
        row(menu, R.drawable.ic_check, "Diario", new Intent(this, DiaryActivity.class));
        row(menu, R.drawable.ic_star_w, "Estadísticas y resumen del año", new Intent(this, DiaryActivity.class).putExtra("stats", true));
        row(menu, R.drawable.ic_calendar, "Calendario de estrenos y capítulos", new Intent(this, CalendarActivity.class));
        row(menu, R.drawable.ic_sparkle, "¿Qué quieres ver? (IA)", new Intent(this, AskActivity.class));
        row(menu, R.drawable.ic_home, "Personalizar el inicio", new Intent(this, HomeSettingsActivity.class));
        row(menu, R.drawable.ic_list, "Importar historial (Letterboxd, IMDb)", new Intent(this, ImportActivity.class));
        row(menu, R.drawable.ic_tv, "Opciones (esta noche y widgets)", new Intent(this, WidgetSettingsActivity.class));
        row(menu, R.drawable.ic_person, "Personas populares", ListActivity.of(this, "Personas populares", "people", "/person/popular", ""));

        TextView up = Ui.mono(this, "Próximos capítulos");
        up.setPadding(Ui.dp(this, 20), Ui.dp(this, 26), 0, Ui.dp(this, 10));
        box.addView(up);
        upcoming = new LinearLayout(this);
        upcoming.setOrientation(LinearLayout.VERTICAL);
        box.addView(upcoming);
        TextView wait = Ui.text(this, "Buscando estrenos de tus series…", 13, Ui.DIM);
        wait.setPadding(Ui.dp(this, 20), 0, 0, 0);
        upcoming.addView(wait);
        work.submit(this::loadUpcoming);

        TextView lh = Ui.mono(this, "Mis listas");
        lh.setPadding(Ui.dp(this, 20), Ui.dp(this, 26), 0, Ui.dp(this, 10));
        box.addView(lh);
        LinearLayout lists = card();
        TextView mk = Ui.text(this, "＋  Crear una lista", 15, Ui.LIVE);
        mk.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), 0, Ui.dp(this, 14));
        mk.setOnClickListener(v -> createList());
        lists.addView(mk);
        try {
            JSONArray a = new JSONArray(Store.s(this, "lists_json", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject l = a.getJSONObject(i);
                row(lists, R.drawable.ic_list, l.optString("name") + "   " + l.optInt("count"), ListActivity.of(this, l.optString("name"), "list", l.optString("id"), ""));
            }
        } catch (Exception ignored) { }
    }

    @Override protected void onPostCreate(android.os.Bundle b) {
        super.onPostCreate(b);
        if (getIntent().getBooleanExtra("create", false)) { getIntent().removeExtra("create"); createList(); }
    }

    void createList() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        android.widget.EditText n = new android.widget.EditText(this), d = new android.widget.EditText(this);
        n.setHint("Nombre (ej: Navidad, Harry Potter)");
        d.setHint("Descripción (opcional)");
        for (android.widget.EditText e : new android.widget.EditText[]{n, d}) { e.setTextColor(Ui.FG); e.setHintTextColor(Ui.DIM); f.addView(e); }
        boolean ai = !Store.s(this, "openai").isEmpty();
        android.widget.CheckBox smart = box(f, "✨ Inteligente: que la IA la llene", false);
        LinearLayout kinds = new LinearLayout(this);
        android.widget.CheckBox mv = box(kinds, "Películas", true), tv = box(kinds, "Series", false);
        kinds.setVisibility(View.GONE);
        kinds.setPadding(Ui.dp(this, 28), 0, 0, 0);
        f.addView(kinds);
        TextView ask = Ui.text(this, "¿Con qué la armo?", 13, Ui.SOFT);
        ask.setPadding(Ui.dp(this, 28), Ui.dp(this, 8), 0, 0);
        ask.setVisibility(View.GONE);
        f.addView(ask);
        android.widget.RadioGroup src = new android.widget.RadioGroup(this);
        src.setPadding(Ui.dp(this, 28), 0, 0, Ui.dp(this, 6));
        src.setVisibility(View.GONE);
        String[] srcText = {"Ambos", "Con lo que ya tengo en mis listas", "Con títulos nuevos para mí"};
        for (int i = 0; i < srcText.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(i + 1);
            rb.setText(srcText[i]);
            rb.setTextColor(Ui.FG);
            rb.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
            src.addView(rb);
        }
        src.check(1);
        f.addView(src);
        TextView tip = Ui.text(this, "Escribe un tema (Segunda Guerra Mundial, viajes en el tiempo) o una persona (Leonardo DiCaprio): la IA busca todo lo que encaje.", 12, Ui.SOFT);
        tip.setVisibility(View.GONE);
        f.addView(tip);
        android.widget.CheckBox cov = box(f, "✨ Crear portada con IA", ai);
        if (!ai) { smart.setEnabled(false); cov.setEnabled(false); smart.setText("✨ Inteligente (pon tu clave de OpenAI en Opciones)"); }
        smart.setOnCheckedChangeListener((x, on) -> {
            kinds.setVisibility(on ? View.VISIBLE : View.GONE);
            tip.setVisibility(on ? View.VISIBLE : View.GONE);
            ask.setVisibility(on ? View.VISIBLE : View.GONE);
            src.setVisibility(on ? View.VISIBLE : View.GONE);
            d.setVisibility(on ? View.GONE : View.VISIBLE);
            n.setHint(on ? "Tema o persona" : "Nombre (ej: Navidad, Harry Potter)");
        });
        ScrollView scr = new ScrollView(this);
        scr.addView(f);
        Ui.dialog(this, "Nueva lista")
                .setView(scr)
                .setPositiveButton("Crear", (x, w) -> {
                    String name = n.getText().toString().trim();
                    if (name.isEmpty()) return;
                    String from = Smart.FROM[Math.max(0, src.getCheckedRadioButtonId() - 1)];
                    android.widget.Toast.makeText(this, smart.isChecked() ? "Armando la lista…" : "Creando…", android.widget.Toast.LENGTH_SHORT).show();
                    new Thread(() -> {
                        try {
                            Intent open;
                            if (smart.isChecked()) {
                                JSONObject s = Smart.create(this, name, mv.isChecked() || !tv.isChecked(), tv.isChecked(), from);
                                try { Smart.ask(this, s); } catch (Exception e) { Smart.delete(this, s.optString("id")); throw e; }
                                open = ListActivity.of(this, s.optString("name"), "smart", s.optString("id"), "");
                            } else {
                                String id = Tmdb.createList(this, name, d.getText().toString().trim());
                                open = ListActivity.of(this, name, "list", id, "");
                            }
                            Intent o = open.putExtra("make_cover", cov.isChecked());
                            runOnUiThread(() -> { startActivity(o); recreate(); });
                        } catch (Exception e) { runOnUiThread(() -> android.widget.Toast.makeText(this, "No se pudo crear: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show()); }
                    }).start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    android.widget.CheckBox box(LinearLayout f, String t, boolean on) {
        android.widget.CheckBox c = new android.widget.CheckBox(this);
        c.setText(t); c.setTextColor(Ui.FG); c.setChecked(on);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        f.addView(c);
        return c;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.round(0xFF141416, Ui.dp(this, 16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), 0);
        box.addView(c, lp);
        return c;
    }

    void row(LinearLayout parent, int icon, String label, Intent go) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        if (icon != R.drawable.ic_eye_red) i.setColorFilter(Ui.LIVE);
        r.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        TextView t = Ui.text(this, label, 15, Ui.FG);
        t.setPadding(Ui.dp(this, 16), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron);
        r.addView(ch, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        r.setOnClickListener(v -> startActivity(go));
        parent.addView(r);
    }

    /** Series in your lists and watchlist with an episode coming up, by date. */
    void loadUpcoming() {
        List<JSONObject> series = new ArrayList<>();
        for (JSONObject it : Store.list(this)) if (Pick.tv(it)) series.add(it);
        try { for (JSONObject x : Tmdb.pages(this, "acct_watchlist_t", Tmdb.acct(this, "watchlist/tv"), "tv", 3)) series.add(x); } catch (Exception ignored) { }
        List<JSONObject[]> eps = new ArrayList<>();
        java.util.Set<Integer> done = new java.util.HashSet<>();
        for (JSONObject s : series) {
            if (!done.add(s.optInt("id"))) continue;
            JSONObject ep = Tmdb.nextEpisode(this, s.optInt("id"));
            if (ep != null) eps.add(new JSONObject[]{s, ep});
        }
        eps.sort((a, b) -> a[1].optString("air_date").compareTo(b[1].optString("air_date")));
        h.post(() -> renderUpcoming(eps));
    }

    void renderUpcoming(List<JSONObject[]> eps) {
        upcoming.removeAllViews();
        if (eps.isEmpty()) {
            TextView t = Ui.text(this, "Ninguna de tus series tiene capítulos anunciados.", 13, Ui.DIM);
            t.setPadding(Ui.dp(this, 20), 0, 0, 0);
            upcoming.addView(t);
            return;
        }
        String last = "";
        for (JSONObject[] e : eps) {
            JSONObject s = e[0], ep = e[1];
            String date = ep.optString("air_date");
            if (!date.equals(last)) {
                last = date;
                TextView d = Ui.bold(this, dayLabel(date), 15);
                d.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), 0, Ui.dp(this, 8));
                upcoming.addView(d);
            }
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 4));
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 8)));
            img.setClipToOutline(true);
            r.addView(img, new LinearLayout.LayoutParams(Ui.dp(this, 112), Ui.dp(this, 63)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(this, 14), 0, 0, 0);
            col.addView(Ui.bold(this, s.optString("title"), 14));
            TextView sub = Ui.text(this, "T" + ep.optInt("season_number") + " · E" + ep.optInt("episode_number") + (ep.optString("name").isEmpty() ? "" : " · " + ep.optString("name")), 12, Ui.DIM);
            sub.setMaxLines(1);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(sub);
            r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
            r.setOnClickListener(v -> Ui.open(this, s));
            upcoming.addView(r);
            String bp = !ep.optString("still_path").isEmpty() && !"null".equals(ep.optString("still_path")) ? ep.optString("still_path") : s.optString("backdrop").isEmpty() ? s.optString("poster") : s.optString("backdrop");
            imgs.submit(() -> { android.graphics.Bitmap bm = Img.get(this, bp, "w300", Ui.dp(this, 112)); h.post(() -> { if (bm != null) img.setImageBitmap(bm); }); });
        }
    }

    static String dayLabel(String iso) {
        try {
            LocalDate d = LocalDate.parse(iso), t = LocalDate.now();
            if (d.equals(t)) return "Hoy";
            if (d.equals(t.plusDays(1))) return "Mañana";
            Locale es = new Locale("es", "CO");
            String s = d.getDayOfWeek().getDisplayName(TextStyle.FULL, es) + " " + d.getDayOfMonth() + " de " + d.getMonth().getDisplayName(TextStyle.FULL, es);
            if (d.getYear() != t.getYear()) s += " de " + d.getYear();
            return s.substring(0, 1).toUpperCase(es) + s.substring(1);
        } catch (Exception e) { return iso; }
    }
}
