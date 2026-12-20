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

/** «Perfil»: your account on top, then everything grouped — your cinema, preferences, notices, data, help. */
public class LibraryActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Executors.newFixedThreadPool(2);
    LinearLayout box;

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

    @Override protected void onDestroy() { work.shutdownNow(); super.onDestroy(); }

    void build() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), 0);
        String user = Store.s(this, "user");
        FrameLayout av = new FrameLayout(this);
        av.setBackground(Ui.round(0xFF14532D, Ui.dp(this, 32)));
        av.setClipToOutline(true);
        TextView ini = Ui.bold(this, user.isEmpty() ? "?" : user.substring(0, 1).toUpperCase(), 26);
        ini.setTextColor(Ui.LIVE);
        ini.setGravity(Gravity.CENTER);
        av.addView(ini, new FrameLayout.LayoutParams(-1, -1));
        ImageView face = new ImageView(this);
        face.setScaleType(ImageView.ScaleType.CENTER_CROP);
        av.addView(face, new FrameLayout.LayoutParams(-1, -1));
        top.addView(av, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)));
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        who.setPadding(Ui.dp(this, 16), 0, 0, 0);
        who.addView(Ui.bold(this, user.isEmpty() ? "Sin conectar" : user, 22));
        who.addView(Ui.text(this, "Cuenta de TMDB", 13, Ui.DIM));
        top.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(top);
        work.submit(() -> {
            try {
                String p = Store.s(this, "avatar");
                if (p.isEmpty()) {
                    JSONObject t = Tmdb.get(this, "/account?session_id=" + Store.s(this, "session")).getJSONObject("avatar").optJSONObject("tmdb");
                    p = t == null || t.isNull("avatar_path") ? "-" : t.optString("avatar_path");
                    Store.put(this, "avatar", p);
                }
                if (p.length() < 2) return;
                android.graphics.Bitmap bm = Img.get(this, p, "w185", Ui.dp(this, 64));
                h.post(() -> { if (bm != null) face.setImageBitmap(bm); });
            } catch (Exception ignored) { }
        });

        LinearLayout menu = group("Tu cine");
        row(menu, R.drawable.ic_sparkle, "¿Qué veo hoy?", new Intent(this, TodayActivity.class));
        row(menu, R.drawable.ic_eye_red, "Pendientes por ver", ListActivity.of(this, "Pendientes por ver", "mine", "", ""));
        row(menu, R.drawable.ic_eye, "Watchlist", ListActivity.of(this, "Watchlist", "acct", "watchlist", ""));
        row(menu, R.drawable.ic_star_w, "Calificadas", ListActivity.of(this, "Calificadas", "rated", "", ""));
        row(menu, R.drawable.ic_check, "Diario", new Intent(this, DiaryActivity.class));
        row(menu, R.drawable.ic_library, "Estadísticas y resumen del año", new Intent(this, DiaryActivity.class).putExtra("stats", true));
        row(menu, R.drawable.ic_calendar, "Calendario de estrenos y capítulos", new Intent(this, CalendarActivity.class));
        LinearLayout pref = group("Preferencias");
        row(pref, R.drawable.ic_home, "Personalizar el inicio", new Intent(this, HomeSettingsActivity.class));
        row(pref, R.drawable.ic_tv, "Mis plataformas", () -> Plat.choose(this, () -> Remind.toast(this, Plat.mine(this).isEmpty() ? "Sin plataformas elegidas" : "Guardado: primero verás lo que está en " + String.join(", ", Plat.mine(this)))));
        row(pref, R.drawable.ic_widget, "Para esta noche y widgets", new Intent(this, WidgetSettingsActivity.class));
        LinearLayout not = group("Notificaciones");
        row(not, R.drawable.ic_bell, "Avisos y recordatorios", new Intent(this, NoticesActivity.class));
        LinearLayout acc = group("Cuenta y datos");
        row(acc, R.drawable.ic_key, "Cuenta, listas y claves", new Intent(this, SettingsActivity.class));
        row(acc, R.drawable.ic_cloud, "Copia de seguridad", new Intent(this, WidgetSettingsActivity.class).putExtra("part", "data"));
        row(acc, R.drawable.ic_list, "Importar historial (Letterboxd, IMDb)", new Intent(this, ImportActivity.class));
        LinearLayout hel = group("Ayuda");
        row(hel, R.drawable.ic_help, "Novedades y acerca de", new Intent(this, WidgetSettingsActivity.class).putExtra("part", "help"));
    }

    LinearLayout group(String name) {
        TextView t = Ui.mono(this, name);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), 0, 0);
        box.addView(t);
        LinearLayout c = card();
        ((LinearLayout.LayoutParams) c.getLayoutParams()).topMargin = Ui.dp(this, 10);
        return c;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), 0);
        box.addView(c, lp);
        return c;
    }

    void row(LinearLayout parent, int icon, String label, Intent go) { row(parent, icon, label, () -> startActivity(go)); }

    void row(LinearLayout parent, int icon, String label, Runnable go) {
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
        r.setOnClickListener(v -> go.run());
        parent.addView(r);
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
