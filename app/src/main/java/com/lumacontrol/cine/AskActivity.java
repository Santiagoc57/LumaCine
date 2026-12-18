package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** «¿Qué quieres ver?»: pick genres and a mood or describe a plot; the AI recommends, your lists first. */
public class AskActivity extends Activity {
    static final String[] GENRES = {"Acción", "Comedia", "Drama", "Terror", "Suspenso", "Ciencia ficción", "Romance", "Animación", "Documental", "Crimen", "Fantasía", "Bélica", "Musical", "Familiar"};
    static final String[] MOODS = {"Para reír", "Para llorar", "Que me vuele la cabeza", "Tranquila", "Con adrenalina", "Para ver en pareja", "Corta", "Basada en hechos reales", "Coreana", "Clásico"};
    final Set<String> picked = new LinkedHashSet<>();
    final ExecutorService work = Executors.newSingleThreadExecutor(), imgs = Executors.newFixedThreadPool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    GridLayout grid;
    TextView status;
    EditText q;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
        box.addView(Ui.bold(this, "¿Qué quieres ver?", 26));
        box.addView(label("Género"));
        box.addView(chips(GENRES));
        box.addView(label("Ánimo"));
        box.addView(chips(MOODS));
        box.addView(label("O cuéntale la trama que quieres"));
        q = new EditText(this);
        q.setHint("Ej: un robo muy bien planeado con giros al final");
        q.setTextColor(Ui.FG);
        q.setHintTextColor(Ui.DIM);
        q.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 14)));
        q.setPadding(p, p, p, p);
        box.addView(q);
        TextView go = Ui.text(this, "✨  Recomiéndame", 15, Ui.BG);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.round(Ui.LIVE, Ui.dp(this, 22)));
        go.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        go.setOnClickListener(v -> ask());
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2);
        gl.topMargin = Ui.dp(this, 16);
        box.addView(go, gl);
        status = Ui.mono(this, "");
        status.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 8));
        box.addView(status);
        grid = new GridLayout(this);
        grid.setColumnCount(3);
        box.addView(grid);
    }

    @Override protected void onDestroy() { work.shutdownNow(); imgs.shutdownNow(); super.onDestroy(); }

    TextView label(String t) {
        TextView v = Ui.mono(this, t);
        v.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
        return v;
    }

    HorizontalScrollView chips(String[] opts) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        hs.addView(r);
        for (String o : opts) {
            TextView c = Ui.text(this, o, 13, Ui.FG);
            c.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            c.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 18)));
            c.setOnClickListener(v -> {
                boolean on = !picked.remove(o);
                if (on) picked.add(o);
                c.setBackground(Ui.round(on ? 0xFF14532D : Ui.CARD, Ui.dp(this, 18)));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.dp(this, 8);
            r.addView(c, lp);
        }
        return hs;
    }

    void ask() {
        String want = (String.join(", ", picked) + " " + q.getText().toString()).trim();
        if (want.isEmpty()) { status.setText("Elige algo o escribe la trama"); return; }
        status.setText("Pensando…");
        grid.removeAllViews();
        work.submit(() -> {
            List<JSONObject> out = new ArrayList<>();
            try {
                StringBuilder mine = new StringBuilder();
                List<JSONObject> l = Store.list(this);
                for (int i = 0; i < Math.min(250, l.size()); i++) mine.append(l.get(i).optString("title")).append(" (").append(l.get(i).optString("year")).append("); ");
                StringBuilder liked = new StringBuilder();
                for (JSONObject r : Tmdb.rated(this)) if (r.optDouble("mine", 0) >= 8 && liked.length() < 1500) liked.append(r.optString("title")).append("; ");
                String sys = "Eres un experto en cine. Recomienda 12 títulos (películas o series) que encajen con lo que pide el usuario. "
                        + "Primero los que estén en su lista de pendientes, si encajan; luego otros nuevos que probablemente le gusten según lo que calificó alto. "
                        + "No repitas títulos. Responde solo JSON: {\"items\":[{\"title\":\"título original o en inglés\",\"year\":\"AAAA\",\"type\":\"movie|tv\"}]}";
                String user = "Quiero: " + want + "\nMis pendientes: " + mine + "\nLas que califiqué alto: " + liked;
                JSONArray a = new JSONObject(Narrator.chat(this, sys, user, true)).optJSONArray("items");
                Set<String> seen = new LinkedHashSet<>();
                for (int i = 0; a != null && i < a.length(); i++) {
                    JSONObject x = a.getJSONObject(i);
                    JSONObject it = null;
                    for (JSONObject m : l) if (m.optString("title").equalsIgnoreCase(x.optString("title")) || (m.optString("original").equalsIgnoreCase(x.optString("title")) && !x.optString("title").isEmpty())) { it = m; break; }
                    if (it == null) it = Tmdb.byTitle(this, x.optString("title"), x.optString("year"));
                    if (it != null && seen.add(Store.key(it))) out.add(it);
                    List<JSONObject> snap = new ArrayList<>(out);
                    h.post(() -> show(snap));
                }
                h.post(() -> status.setText(out.isEmpty() ? "No encontré nada, prueba con otras palabras" : out.size() + " recomendaciones · las de tus listas primero"));
            } catch (Exception e) {
                h.post(() -> status.setText("No se pudo: " + e.getMessage()));
            }
        });
    }

    void show(List<JSONObject> l) {
        grid.removeAllViews();
        int w = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 32) - Ui.dp(this, 20)) / 3;
        for (int i = 0; i < l.size(); i++) {
            LinearLayout t = Ui.tile(this, imgs, h, l.get(i), w, it -> Ui.go(this, it));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.setMargins(i % 3 == 0 ? 0 : Ui.dp(this, 10), 0, 0, Ui.dp(this, 14));
            grid.addView(t, lp);
        }
    }
}
