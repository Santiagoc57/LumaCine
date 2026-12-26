package com.lumacontrol.cine;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** What was just done, for a few seconds at the bottom: poster, what happened, and a way to change or undo it. */
final class Notice {
    /** «acts»: label, Runnable, label, Runnable… */
    static void show(Activity a, JSONObject it, String what, Object... acts) {
        if (a.isFinishing() || a.isDestroyed()) { if (it == null) android.widget.Toast.makeText(a.getApplicationContext(), what, android.widget.Toast.LENGTH_LONG).show(); return; }
        FrameLayout root = a.findViewById(android.R.id.content);
        View old = root.findViewWithTag("notice");
        if (old != null) root.removeView(old);
        LinearLayout card = new LinearLayout(a);
        card.setTag("notice");
        card.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.light ? 0xFFFFFFFF : 0xFF232328, Ui.dp(a, 20));
        bg.setStroke(Ui.dp(a, 1), Ui.EDGE);
        card.setBackground(bg);
        card.setElevation(Ui.dp(a, 16));
        int p = Ui.dp(a, 12);
        card.setPadding(p, p, Ui.dp(a, 6), p);
        card.setClickable(true);
        if (it != null && !it.optString("poster").isEmpty()) {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(Ui.CARD, Ui.dp(a, 8)));
            iv.setClipToOutline(true);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 72));
            il.rightMargin = p;
            card.addView(iv, il);
            new Thread(() -> { Bitmap b = Img.get(a, it.optString("poster"), "w185", Ui.dp(a, 48)); a.runOnUiThread(() -> { if (b != null) iv.setImageBitmap(b); }); }).start();
        }
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        if (it != null) {
            TextView t = Ui.bold(a, it.optString("title"), 15);
            t.setMaxLines(1);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(t);
        }
        TextView w = Ui.text(a, what, it == null ? 15 : 13, it == null ? Ui.FG : Ui.SOFT);
        w.setMaxLines(3);
        col.addView(w);
        Runnable[] close = {null};
        if (acts.length > 0) {
            LinearLayout row = new LinearLayout(a);
            row.setPadding(0, Ui.dp(a, 8), 0, 0);
            for (int i = 0; i + 1 < acts.length; i += 2) {
                Runnable go = (Runnable) acts[i + 1];
                TextView b = Ui.bold(a, (String) acts[i], 13);
                b.setMaxLines(1);
                b.setTextColor(i == 0 ? Ui.LIVE : Ui.FG);
                b.setBackground(Ui.outline(a, 17));
                b.setGravity(Gravity.CENTER);
                b.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), 0);
                b.setOnClickListener(v -> { close[0].run(); go.run(); });
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, Ui.dp(a, 34));
                bl.rightMargin = Ui.dp(a, 8);
                row.addView(b, bl);
            }
            col.addView(row);
        }
        card.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.ic_close);
        x.setColorFilter(Ui.SOFT);
        x.setContentDescription("Cerrar el aviso");
        int xp = Ui.dp(a, 12);
        x.setPadding(xp, xp, xp, xp);
        card.addView(x, new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(p, 0, p, Ui.dp(a, a instanceof MainActivity || a instanceof PersonActivity ? 20 : 96));
        root.addView(card, lp);
        close[0] = () -> { if (card.getParent() != null) card.animate().alpha(0f).translationY(Ui.dp(a, 40)).setDuration(160).withEndAction(() -> { if (card.getParent() != null) root.removeView(card); }).start(); };
        x.setOnClickListener(v -> close[0].run());
        card.setAlpha(0f);
        card.setTranslationY(Ui.dp(a, 60));
        card.animate().alpha(1f).translationY(0).setDuration(200).start();
        card.announceForAccessibility((it == null ? "" : it.optString("title") + ". ") + what);
        card.postDelayed(close[0], acts.length > 0 ? 6000 : 3500);
    }

    /** Into or out of your watchlist or favourites, saying it and letting you undo it. «after» runs once saved. */
    static void mark(Activity a, JSONObject it, boolean fav, boolean on, Runnable after) {
        String k = Store.key(it);
        boolean was = Ui.WATCH.contains(k);
        boolean liked = Ui.FAVS.contains(k);
        if (fav) { if (on) Ui.FAVS.add(k); else Ui.FAVS.remove(k); }
        // the eye shows at once; if it can't be saved, it goes back
        if (!fav) { if (on) Ui.WATCH.add(k); else Ui.WATCH.remove(k); Ui.touched(); }
        new Thread(() -> {
            try {
                if (fav) Tmdb.favorite(a, it, on); else Tmdb.watchlist(a, it, on);
                a.runOnUiThread(() -> {
                    if (a.isDestroyed()) return;
                    after.run();
                    String where = fav ? "Favoritos" : "tu Watchlist";
                    if (on) show(a, it, "Agregada a " + where, "Deshacer", (Runnable) () -> mark(a, it, fav, false, after), "Añadir a una lista", (Runnable) () -> Lists.add(a, it));
                    else show(a, it, "Quitada de " + where, "Deshacer", (Runnable) () -> mark(a, it, fav, true, after));
                });
            } catch (Exception e) { if (fav) { if (liked) Ui.FAVS.add(k); else Ui.FAVS.remove(k); } if (!fav) { if (was) Ui.WATCH.add(k); else Ui.WATCH.remove(k); Ui.touched(); } a.runOnUiThread(() -> { after.run(); show(a, it, "No se pudo guardar: " + e.getMessage()); }); }
        }).start();
    }
}
