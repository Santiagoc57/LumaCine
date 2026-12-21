package com.lumacontrol.cine;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** A small box to look for one film (or one series) and choose it. */
final class Finder {
    static void one(Activity a, String title, boolean tv, String path, Consumer<JSONObject> go) {
        Handler h = new Handler(Looper.getMainLooper());
        ExecutorService work = Executors.newFixedThreadPool(2), imgs = Executors.newFixedThreadPool(4);
        LinearLayout f = new LinearLayout(a);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        EditText q = new EditText(a);
        q.setHint(tv ? "Busca una serie" : "Busca una película");
        q.setTextColor(Ui.FG);
        q.setHintTextColor(Ui.DIM);
        q.setSingleLine(true);
        q.setBackground(Ui.outline(a, 22));
        q.setPadding(Ui.dp(a, 18), 0, Ui.dp(a, 18), 0);
        f.addView(q, new LinearLayout.LayoutParams(-1, Ui.dp(a, 46)));
        TextView info = Ui.text(a, "", 13, Ui.SOFT);
        info.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 8));
        f.addView(info);
        ScrollView sv = new ScrollView(a);
        GridLayout g = new GridLayout(a);
        g.setColumnCount(3);
        sv.addView(g);
        f.addView(sv, new LinearLayout.LayoutParams(-1, Ui.dp(a, 330)));
        android.app.AlertDialog d = Ui.dialog(a, title).setView(f).show();
        int[] turn = {0};
        d.setOnDismissListener(x -> { turn[0]++; work.shutdownNow(); imgs.shutdownNow(); });
        Consumer<String> look = t -> {
            int my = ++turn[0];
            info.setText(t.isEmpty() ? tv ? "Series al aire" : "Próximos estrenos" : "Buscando…");
            work.submit(() -> {
                List<JSONObject> l = t.isEmpty() ? Tmdb.section(a, "find_" + Integer.toHexString(path.hashCode()), path, tv ? "tv" : "movie") : Tmdb.searchAll(a, t);
                l.removeIf(x -> !(tv ? "tv" : "movie").equals(x.optString("type")));
                h.post(() -> {
                    if (my != turn[0] || a.isDestroyed()) return;
                    if (!t.isEmpty()) info.setText(l.isEmpty() ? "No encontré nada con ese nombre" : "Toca la que quieras");
                    g.removeAllViews();
                    int w = (f.getWidth() - Ui.dp(a, 40 + 16)) / 3;
                    for (int i = 0; i < Math.min(30, l.size()); i++) {
                        LinearLayout col = Ui.tile(a, imgs, h, l.get(i), w, x -> { d.dismiss(); go.accept(x); });
                        col.setOnLongClickListener(null);
                        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                        lp.width = w;
                        lp.setMargins(i % 3 == 0 ? 0 : Ui.dp(a, 8), 0, 0, Ui.dp(a, 12));
                        g.addView(col, lp);
                    }
                });
            });
        };
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int c, int n) { }
            public void onTextChanged(CharSequence s, int x, int c, int n) { }
            public void afterTextChanged(Editable e) {
                String t = e.toString().trim();
                int my = ++turn[0];
                h.postDelayed(() -> { if (my == turn[0] && !work.isShutdown()) look.accept(t.length() < 2 ? "" : t); }, 350);
            }
        });
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        f.post(() -> look.accept(""));
    }
}
