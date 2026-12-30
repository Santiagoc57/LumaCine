package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** «Perfil»: your account on top, a search over every option, the four things used most, and the rest grouped. */
public class LibraryActivity extends Base {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService work = Ui.pool(2);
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
        av.setBackground(Ui.round(Ui.TINT, Ui.dp(this, 32)));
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

        find = new EditText(this);
        find.setSingleLine(true);
        find.setTextSize(Ui.sp(15));
        find.setTextColor(Ui.FG);
        find.setHintTextColor(Ui.DIM);
        find.setHint("Buscar en tu perfil y ajustes");
        find.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 24)));
        find.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 14), 0);
        android.graphics.drawable.Drawable lens = getDrawable(R.drawable.ic_search).mutate();
        lens.setTint(Ui.DIM);
        lens.setBounds(0, 0, Ui.dp(this, 20), Ui.dp(this, 20));
        find.setCompoundDrawables(lens, null, null, null);
        android.graphics.drawable.Drawable x = getDrawable(R.drawable.ic_close).mutate();
        x.setTint(Ui.SOFT);
        x.setBounds(0, 0, Ui.dp(this, 20), Ui.dp(this, 20));
        find.setCompoundDrawablePadding(Ui.dp(this, 12));
        find.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        find.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int i, int n, int m) { }
            public void onTextChanged(CharSequence c, int i, int n, int m) { }
            public void afterTextChanged(android.text.Editable e) { find.setCompoundDrawables(lens, null, e.length() > 0 ? x : null, null); fill(); }
        });
        find.setOnTouchListener((v, e) -> {
            if (find.length() == 0 || e.getX() < find.getWidth() - Ui.dp(this, 48)) return false;
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) find.setText("");
            return true;
        });
        box.setFocusableInTouchMode(true);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        fl.setMargins(Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 16), 0);
        box.addView(find, fl);
        menus = new LinearLayout(this);
        menus.setOrientation(LinearLayout.VERTICAL);
        box.addView(menus);
    }

    /** Back here the second lines may have changed (platforms, hour, account). */
    @Override protected void onResume() { super.onResume(); fill(); }

    @Override public void onBackPressed() { if (find.length() > 0) { find.setText(""); find.clearFocus(); } else super.onBackPressed(); }

    LinearLayout menus;
    EditText find;

    /** One place of the app: where it lives, what it's called, how people may call it, and where it opens. */
    static final class Opt {
        final int icon; final String group, label, sub, words; final Runnable go; final boolean row;
        Opt(int icon, String group, String label, String sub, String words, boolean row, Runnable go) { this.icon = icon; this.group = group; this.label = label; this.sub = sub; this.words = words; this.row = row; this.go = go; }
    }

    static final String[] GROUPS = {"Mi actividad", "Personalizar", "Cuenta y datos", "Ayuda"};

    /** Everything there is, the options inside each screen too (those only show up when searching). */
    List<Opt> options() {
        List<Opt> l = new ArrayList<>();
        Class<?> W = WidgetSettingsActivity.class, S = SettingsActivity.class, N = NoticesActivity.class, H = HomeSettingsActivity.class;
        String q = "Accesos", a = GROUPS[0], p = GROUPS[1], c = GROUPS[2], y = GROUPS[3];
        l.add(new Opt(R.drawable.ic_check, q, "Visto", "", "vistas calificadas notas puntuacion mis calificaciones mis peliculas ya la vi", true, () -> startActivity(ListActivity.of(this, "Visto", "rated", "", ""))));
        l.add(new Opt(R.drawable.ic_eye, q, "Watchlist", "", "pendientes por ver lista despues faltan seguimiento", true, () -> startActivity(ListActivity.of(this, "Watchlist", "mine", "", ""))));
        l.add(new Opt(R.drawable.ic_list, q, "Mis listas", "", "playlist crear ordenar eliminar borrar renombrar", true, to(ListsActivity.class, null, null)));
        l.add(new Opt(R.drawable.ic_heart, q, "Favoritos", "", "favoritas corazon me encantan", true, () -> startActivity(ListActivity.of(this, "Favoritos", "acct", "favorite", ""))));
        l.add(new Opt(R.drawable.ic_sparkle, q, "¿Qué veo hoy?", "Cuéntalo con tus palabras o elige tiempo y ánimo", "recomendar sugerencia esta noche ruleta que quieres ver ia trama animo", true, to(TodayActivity.class, null, null)));

        if (Cartelera.here(this)) l.add(new Opt(R.drawable.ic_film, a, "Cartelera", Cartelera.slug(this).isEmpty() ? "Elige tu Cine Colombia" : "Cine Colombia " + Cartelera.name(this), "cine colombia horarios funciones boletas", true, to(CarteleraActivity.class, null, null)));
        l.add(new Opt(R.drawable.ic_calendar, a, "Calendario", "Estrenos y capítulos que vienen", "estrenos capitulos episodios fechas proximos", true, to(CalendarActivity.class, null, null)));
        l.add(new Opt(R.drawable.ic_cloud, a, "Mi biblioteca", "Google Drive", "google sincronizar recuperar", true, () -> GoogleLibraryActivity.open(this,null,"")));
        l.add(new Opt(R.drawable.ic_check, a, "Diario", "", "historial vistas cuando vi", true, to(DiaryActivity.class, null, null)));
        l.add(new Opt(R.drawable.ic_play, a, "Tu " + Wrapped.year() + " en cine", "Míralo y compártelo", "resumen año wrapped compartir", true, to(YearActivity.class, null, null)));
        l.add(new Opt(R.drawable.ic_library, a, "Estadísticas", "", "graficas horas promedio total generos", true, () -> startActivity(new Intent(this, DiaryActivity.class).putExtra("stats", true))));

        java.util.Set<String> plat = Plat.mine(this);
        l.add(new Opt(R.drawable.ic_home, p, "Personalizar el inicio", "Secciones, tamaño y barra de abajo", "filas orden ocultar", true, to(H, null, null)));
        l.add(new Opt(R.drawable.ic_image, p, "Apariencia", WidgetSettingsActivity.name(Ui.THEMES, Store.s(this, "theme", "dark")), "modo claro oscuro tema blanco negro dia noche color fondo", true,
                () -> Ui.choose(this, "Apariencia", Ui.THEMES, Store.s(this, "theme", "dark"), x -> { Store.put(this, "theme", x); Ui.tell(this); recreate(); })));
        l.add(new Opt(R.drawable.ic_compass, p, "Idioma · Language", L.name(this), "ingles english español spanish language idioma", true,
                () -> Ui.choose(this, "Escoge el idioma", L.NAMES, L.get(this), x -> { if (!x.equals(L.get(this))) { Session.relang(this); L.set(this, x); } })));
        l.add(new Opt(R.drawable.ic_home, p, "Tamaño de los pósters", "", "diseño grandes pequeños tarjetas", false, to(H, null, "Diseño de las filas")));
        l.add(new Opt(R.drawable.ic_home, p, "Barra de abajo", "", "menu iconos navegacion", false, to(H, null, "Barra de abajo")));
        l.add(new Opt(R.drawable.ic_home, p, "Ordenar u ocultar secciones del inicio", "", "mover quitar filas", false, to(H, null, "Secciones")));
        l.add(new Opt(R.drawable.ic_tv, p, "Mis plataformas", plat.isEmpty() ? "Elige las que tienes" : String.join(", ", plat), "netflix max hbo disney prime streaming apple paramount", true,
                () -> Plat.choose(this, () -> { fill(); Remind.toast(this, Plat.mine(this).isEmpty() ? "Sin plataformas elegidas" : "Guardado: primero verás lo que está en " + String.join(", ", Plat.mine(this))); })));
        l.add(new Opt(R.drawable.ic_clock, p, "Para esta noche", "De qué listas, duración y nota mínima", "sugerencia semana fin de semana", true, to(W, "night", null)));
        l.add(new Opt(R.drawable.ic_clock, p, "Duración máxima entre semana", "", "corta larga minutos", false, to(W, "night", "Entre semana")));
        l.add(new Opt(R.drawable.ic_clock, p, "Nota mínima", "", "calificacion puntaje", false, to(W, "night", "Nota mínima")));
        l.add(new Opt(R.drawable.ic_clock, p, "Listas para recomendarme", "", "fuentes elegir marcar", false, to(W, "night", "Listas para recomendarte")));
        String kept = "";
        try { kept = Tmdb.seenList(this, "movie"); } catch (Exception ignored) { }
        l.add(new Opt(R.drawable.ic_check, p, "Al marcar «Ya la vi»", kept.isEmpty() ? "Solo se marca, sin guardarla en una lista" : "Se guarda en «" + Tmdb.listName(this, kept) + "»", "lista de vistas peliculas guardar", true, this::keep));
        l.add(new Opt(R.drawable.ic_widget, p, "Widgets", "Qué recomiendan y qué muestran", "pantalla inicio telefono cuadricula 3x3", true, to(W, "widgets", null)));
        l.add(new Opt(R.drawable.ic_widget, p, "Columnas del widget 3×3", "", "cuadricula tres temas", false, to(W, "widgets", "Cuadrícula")));
        l.add(new Opt(R.drawable.ic_bell, p, "Avisos y recordatorios", "Te llegan a las " + Remind.hour(Remind.time(this)), "notificaciones alertas", true, to(N, null, null)));
        l.add(new Opt(R.drawable.ic_bell, p, "Hora de los avisos", "", "notificaciones cambiar", false, to(N, null, "Hora de los avisos")));
        l.add(new Opt(R.drawable.ic_bell, p, "Aviso de estrenos", "", "notificaciones peliculas", false, to(N, null, "Estrenos")));
        l.add(new Opt(R.drawable.ic_bell, p, "Aviso de nuevos episodios", "", "notificaciones series capitulos", false, to(N, null, "Nuevos episodios")));
        l.add(new Opt(R.drawable.ic_bell, p, "Actores y directores que sigo", "", "notificaciones seguir personas", false, to(N, null, "Actores y directores")));
        if (Cartelera.here(this)) l.add(new Opt(R.drawable.ic_bell, p, "Miércoles de cine", "", "notificaciones cine colombia", false, to(N, null, "Miércoles de cine")));

        boolean on = Tmdb.connected(this), bad = !Store.s(this, "tmdb_bad").isEmpty() || !Store.s(this, "v4_bad").isEmpty();
        l.add(new Opt(R.drawable.ic_person, c, "Cuenta de TMDB", !on ? "✕ Sin conectar" : bad ? "✕ Hay que volver a conectar" : V4.on(this) ? "✓ Todo conectado" : "✓ Conectada · faltan las series", "conectar sesion usuario", true, to(S, "account", null)));
        l.add(new Opt(R.drawable.ic_person, c, "Sincronizar", "", "actualizar traer lista", false, to(S, "account", "Sincronizar")));
        l.add(new Opt(R.drawable.ic_person, c, "Series en tus listas", "", "conectar token v4", false, to(S, "account", "Series en tus listas")));
        l.add(new Opt(R.drawable.ic_key, c, "Claves, voz y país", (Store.s(this, "omdb_bad") + Store.s(this, "openai_bad") + Store.s(this, "gemini_bad") + Store.s(this, "rapid_bad")).isEmpty() ? "Notas, inteligencia artificial y narración" : "✕ Hay una clave por revisar", "api ajustes", true, to(S, "keys", null)));
        l.add(new Opt(R.drawable.ic_key, c, "Voz de la narración", "", "audio coral marin leer sinopsis modelo", false, to(S, "keys", "Voz")));
        l.add(new Opt(R.drawable.ic_key, c, "IA gratis de Google", "", "api clave inteligencia artificial gemini", false, to(S, "keys", "IA gratis")));
        l.add(new Opt(R.drawable.ic_key, c, "Clave de OpenAI", "", "api ia inteligencia artificial gpt pro", false, to(S, "keys", "IA pro")));
        if (on) l.add(new Opt(R.drawable.ic_person, c, "Cerrar sesión", "", "salir desconectar cambiar cuenta", false, to(S, "account", "Cerrar sesión")));
        l.add(new Opt(R.drawable.ic_trash, c, "Borrar todo de este teléfono", "", "eliminar datos cero reiniciar", false, to(W, "data", "Borrar todo")));
        l.add(new Opt(R.drawable.ic_key, c, "Claves de las notas", "", "api omdb imdb rotten metascore filmaffinity rapidapi", false, to(S, "keys", "Notas de IMDb")));
        l.add(new Opt(R.drawable.ic_key, c, "País", "", "region colombia plataformas", false, to(S, "keys", "País")));
        l.add(new Opt(R.drawable.ic_cloud, c, "Tus datos", !Store.s(this, "auto_err").isEmpty() ? "✕ La copia automática falló" : Store.s(this, "auto_dir").isEmpty() ? "Copia de seguridad e importar" : "✓ Copia automática cada semana", "copia de seguridad backup exportar guardar restaurar", true, to(W, "data", null)));
        l.add(new Opt(R.drawable.ic_refresh, c, "Importar historial", "Desde Letterboxd o IMDb", "traer csv", false, to(ImportActivity.class, null, null)));

        l.add(new Opt(R.drawable.ic_share, y, "Invitar a alguien", "Mándale la app y entra con su cuenta", "compartir apk amigo familia", true, () -> Invite.ask(this)));
        l.add(new Opt(R.drawable.ic_sparkle, y, "Cómo se usa", "Trucos y la bienvenida", "tutorial guia onboarding inicio generos favoritos", true, to(W, "how", null)));
        l.add(new Opt(R.drawable.ic_key, y, "Privacidad y créditos", "Qué se queda en tu teléfono", "datos tmdb justwatch", true, to(W, "privacy", null)));
        l.add(new Opt(R.drawable.ic_help, y, "Novedades y rendimiento", "Buscar versión nueva", "ayuda actualizar cambios velocidad", true, to(W, "help", null)));
        l.add(new Opt(R.drawable.ic_film, y, "Acerca de MOVIE FILMS", "Versión " + AboutActivity.release(), "contacto correo colaboracion soporte error problema reportar licencias creditos", true, to(AboutActivity.class, null, null)));
        return l;
    }

    /** Where a film goes when you mark it as seen. */
    void keep() {
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        ids.add("-");
        names.add("Ninguna: solo marcarla");
        String cur = "";
        try {
            cur = Tmdb.seenList(this, "movie");
            org.json.JSONArray a = new org.json.JSONArray(Store.s(this, "lists_json", "[]"));
            for (int i = 0; i < a.length(); i++) { ids.add(a.getJSONObject(i).optString("id")); names.add(a.getJSONObject(i).optString("name")); }
        } catch (Exception ignored) { }
        Ui.dialog(this, "¿En qué lista guardo las películas vistas?").setSingleChoiceItems(names.toArray(new String[0]), Math.max(0, ids.indexOf(cur)), (d, w) -> {
            Store.put(this, "seen_list", ids.get(w));
            Store.put(this, "synced", "0");
            d.dismiss();
            fill();
        }).show();
    }

    Runnable to(Class<?> screen, String part, String at) { return () -> startActivity(new Intent(this, screen).putExtra("part", part).putExtra("at", at)); }

    /** Every word typed must start some word of the option; its name counts more than its synonyms. 0 = not it. */
    static int score(String query, String label, String words) {
        String q = Pick.norm(query).trim(), l = " " + Pick.norm(label).replaceAll("[¿?,()]", " "), w = " " + Pick.norm(words).replaceAll("[¿?,()]", " ");
        if (q.isEmpty()) return 0;
        int s = 1;
        for (String x : q.split("\\s+")) {
            if (l.contains(" " + x)) s += 10;
            else if (w.contains(" " + x)) s += 1;
            else return 0;
        }
        return s + (l.startsWith(" " + q) ? 5 : 0);
    }

    void fill() {
        menus.removeAllViews();
        String q = find.getText().toString().trim();
        List<Opt> all = options();
        if (!q.isEmpty()) { results(q, all); return; }
        LinearLayout line = null;
        for (int i = 0; i < 4; i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(Ui.dp(this, 11), Ui.dp(this, i == 0 ? 16 : 10), Ui.dp(this, 11), 0);
                menus.addView(line, lp);
            }
            tile(line, all.get(i));
        }
        LinearLayout today = new LinearLayout(this);
        today.setOrientation(LinearLayout.VERTICAL);
        today.setBackground(Ui.round(Ui.TINT, Ui.dp(this, 16)));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.setMargins(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), 0);
        menus.addView(today, tl);
        row(today, all.get(4), all.get(4).sub);
        for (String g : GROUPS) {
            LinearLayout c = group(g);
            for (Opt o : all) if (o.row && o.group.equals(g)) row(c, o, o.sub);
        }
    }

    void results(String q, List<Opt> all) {
        List<Opt> hit = new ArrayList<>();
        for (Opt o : all) if (score(q, o.label, o.words + " " + o.sub + " " + o.group) > 0) hit.add(o);
        hit.sort((x, z) -> score(q, z.label, z.words + " " + z.sub + " " + z.group) - score(q, x.label, x.words + " " + x.sub + " " + x.group));
        LinearLayout c = group(hit.isEmpty() ? "No hay una opción con ese nombre" : hit.size() == 1 ? "1 resultado" : hit.size() + " resultados");
        for (Opt o : hit) row(c, o, "Perfil › " + o.group);
        row(c, new Opt(R.drawable.ic_search, "", "Buscar «" + q + "» en películas y series", "", "", true, () -> startActivity(new Intent(this, ListActivity.class).putExtra("src", "search").putExtra("q", q))), "");
    }

    void tile(LinearLayout parent, Opt o) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14));
        t.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        ImageView i = new ImageView(this);
        i.setImageResource(o.icon);
        if (o.icon != R.drawable.ic_eye_red) i.setColorFilter(Ui.LIVE);
        t.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView n = Ui.bold(this, o.label, 15);
        n.setSingleLine(true);
        n.setPadding(0, Ui.dp(this, 10), 0, 0);
        t.addView(n);
        t.setOnClickListener(v -> o.go.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
        parent.addView(t, lp);
    }

    LinearLayout group(String name) {
        TextView t = Ui.mono(this, name);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), 0, 0);
        menus.addView(t);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        c.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), 0);
        menus.addView(c, lp);
        return c;
    }

    void row(LinearLayout parent, Opt o, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 52));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
        ImageView i = new ImageView(this);
        i.setImageResource(o.icon);
        if (o.icon != R.drawable.ic_eye_red) i.setColorFilter(Ui.LIVE);
        r.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 8), 0);
        txt.addView(Ui.text(this, o.label, 15, Ui.FG));
        if (!sub.isEmpty()) {
            TextView s = Ui.text(this, sub, 12, Ui.DIM);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(s);
        }
        r.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron);
        r.addView(ch, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        r.setOnClickListener(v -> o.go.run());
        parent.addView(r);
    }

    static String dayLabel(String iso) {
        try {
            LocalDate d = LocalDate.parse(iso), t = LocalDate.now();
            if (d.equals(t)) return "Hoy";
            if (d.equals(t.plusDays(1))) return "Mañana";
            String s = L.day(d, true, d.getYear() != t.getYear());
            return s.substring(0, 1).toUpperCase(L.loc()) + s.substring(1);
        } catch (Exception e) { return iso; }
    }
}
