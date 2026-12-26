package com.lumacontrol.cine;

import android.graphics.Bitmap;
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
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/** Someone's page, made like a film's: a fixed bar, the «+» below, and a row for each kind of work they've done. */
public class PersonActivity extends Base {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService imgs = Ui.pool(3);
    LinearLayout box, menu, bar;
    ScrollView sv;
    View shade;
    ImageView bell;
    TextView top, big;
    Fx.Plus plus;
    boolean open;
    JSONObject who;
    int id;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        sv = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 60), 0, Ui.dp(this, 24));
        Bands.on(box, 0);
        sv.addView(box);
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        bar.setBackgroundColor(Ui.BG);
        bar.addView(Ui.back(this));
        top = Ui.bold(this, "", 19);
        top.setSingleLine(true);
        top.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 12), 0);
        top.setAlpha(0);
        bar.addView(top, new LinearLayout.LayoutParams(0, -2, 1));
        bell = Ui.glassBtn(this, R.drawable.ic_bell, "Con aviso de sus estrenos", v -> toggle());
        bell.setVisibility(View.GONE);
        bar.addView(bell);
        bar.setOnClickListener(v -> sv.smoothScrollTo(0, 0));
        root.addView(bar, new FrameLayout.LayoutParams(-1, Ui.dp(this, 60)));
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (big == null) return;
            android.graphics.Rect r = new android.graphics.Rect();
            sv.offsetDescendantRectToMyCoords(big, r);
            float t = Fx.part(y, r.top + big.getHeight() / 2f - Ui.dp(this, 60), r.top + big.getHeight() - Ui.dp(this, 52));
            top.setAlpha(t);
            top.setTranslationY(Ui.dp(this, 10) * (1 - t));
        });
        TextView wait = Ui.text(this, "Cargando…", 14, Ui.DIM);
        wait.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), 0, 0);
        box.addView(wait);
        id = getIntent().getIntExtra("id", 0);
        imgs.submit(() -> {
            try {
                JSONObject p = Tmdb.person(this, id);
                People.last = p;
                h.post(() -> { if (isDestroyed()) return; box.removeView(wait); who = p; render(p); more(root); });
            } catch (Exception e) { h.post(() -> wait.setText("No se pudo cargar: " + e.getMessage())); }
        });
    }

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    @Override public void onBackPressed() { if (open) toggle(); else super.onBackPressed(); }

    /** The «+» and what it offers. */
    private void more(FrameLayout root) {
        shade = new View(this);
        shade.setBackgroundColor(0xB3000000);
        shade.setVisibility(View.GONE);
        shade.setOnClickListener(v -> toggle());
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setGravity(Gravity.RIGHT);
        menu.setVisibility(View.GONE);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(this, "", 14, Ui.FG);
        t.setBackgroundResource(R.drawable.label_bg);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        r.addView(t);
        ImageView i = new ImageView(this);
        i.setImageResource(R.drawable.ic_bell);
        i.setBackgroundResource(R.drawable.mini_fab);
        int p = Ui.dp(this, 11);
        i.setPadding(p, p, p, p);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        il.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        r.addView(i, il);
        r.setOnClickListener(v -> { toggle(); follow(!People.has(this, id)); });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.bottomMargin = Ui.dp(this, 12);
        menu.addView(r, rl);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        ml.setMargins(0, 0, Ui.dp(this, 20), Ui.dp(this, 88));
        root.addView(menu, ml);
        ImageView f = new ImageView(this);
        f.setImageResource(R.drawable.ic_plus);
        f.setBackgroundResource(R.drawable.fab_main);
        int fp = Ui.dp(this, 16);
        f.setPadding(fp, fp, fp, fp);
        f.setElevation(Ui.dp(this, 6));
        f.setContentDescription("Más opciones");
        f.setOnClickListener(v -> toggle());
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56), Gravity.BOTTOM | Gravity.RIGHT);
        fl.setMargins(0, 0, Ui.dp(this, 20), Ui.dp(this, 20));
        root.addView(f, fl);
        plus = new Fx.Plus(f, sv);
        draw();
    }

    private void toggle() {
        if (menu == null) return;
        open = !open;
        plus.open(open);
        Fx.fan(menu, open);
        Fx.fade(shade, open);
    }

    /** The bell in the corner is there only while you follow them. */
    private void draw() {
        boolean on = People.has(this, id);
        bell.setVisibility(on ? View.VISIBLE : View.GONE);
        LinearLayout r = (LinearLayout) menu.getChildAt(0);
        ((TextView) r.getChildAt(0)).setText(on ? "Quitar el aviso de sus estrenos" : "Avisarme de sus estrenos");
        ImageView i = (ImageView) r.getChildAt(1);
        i.setBackgroundTintList(on ? android.content.res.ColorStateList.valueOf(Ui.LIVE) : null);
        if (on) i.setColorFilter(Ui.INK); else i.clearColorFilter();
    }

    private void follow(boolean on) {
        String pic = who.optString("profile_path"), name = who.optString("name");
        People.follow(this, id, name, pic.equals("null") ? "" : pic, on);
        draw();
        Remind.toast(this, on ? "Te aviso cuando " + name + " saque película o serie" : "Ya no te aviso de " + name);
        if (!on) return;
        Remind.permission(this);
        android.content.Context app = getApplicationContext();
        new Thread(() -> { for (JSONObject x : People.all(app)) if (x.optInt("id") == id) try { People.one(app, x); } catch (Exception ignored) { } }).start();
    }

    void render(JSONObject p) {
        int pad = Ui.dp(this, 16);
        LinearLayout head = new LinearLayout(this);
        head.setPadding(pad, Ui.dp(this, 8), pad, 0);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackgroundResource(R.drawable.circle_bg);
        photo.setClipToOutline(true);
        head.addView(photo, new LinearLayout.LayoutParams(Ui.dp(this, 100), Ui.dp(this, 100)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, 0, 0, 0);
        big = Ui.bold(this, p.optString("name"), 24);
        top.setText(p.optString("name"));
        col.addView(big);
        String born = Tmdb.s(p, "birthday"), died = Tmdb.s(p, "deathday"), from = People.place(Tmdb.s(p, "place_of_birth"));
        TextView sub = Ui.text(this, People.dept(p.optString("known_for_department")) + (born.length() < 10 ? "" : " · " + born.substring(0, 4)) + (died.length() < 10 ? "" : "–" + died.substring(0, 4)), 14, Ui.DIM);
        sub.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        col.addView(sub);
        if (!from.isEmpty()) col.addView(Ui.text(this, from, 13, Ui.DIM));
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(head);
        String path = Tmdb.s(p, "profile_path");
        if (!path.isEmpty()) imgs.submit(() -> { Bitmap bm = Img.get(this, path, "w185", Ui.dp(this, 100)); h.post(() -> { if (bm != null) photo.setImageBitmap(bm); }); });

        String bio = Tmdb.s(p, "biography").trim();
        if (!bio.isEmpty()) {
            TextView t = Ui.text(this, bio, 14, Ui.SOFT);
            t.setLineSpacing(0, 1.2f);
            t.setMaxLines(6);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(pad, pad, pad, 0);
            t.setOnClickListener(v -> t.setMaxLines(t.getMaxLines() == 6 ? 200 : 6));
            box.addView(t);
            // TMDB only has it in English: the AI puts it in Spanish, once
            if (p.optBoolean("foreign")) imgs.submit(() -> { String es = Narrator.bio(this, id, bio); h.post(() -> { if (!isDestroyed()) t.setText(es.trim()); }); });
        }
        List<JSONObject> all = People.credits(p.optJSONObject("combined_credits"));
        for (String[] k : People.kinds(all, p.optString("known_for_department"))) section(k, all);
    }

    /** One kind of work: the best known, and «Ver todo» with the rest. */
    private void section(String[] kind, List<JSONObject> all) {
        List<JSONObject> l = new ArrayList<>();
        int total = 0;
        for (JSONObject x : all) if (x.optString("jobs").contains(kind[0])) { total++; if (l.size() < 20 && !x.optString("poster").isEmpty()) l.add(x); }
        String name = who.optString("name"), title = kind[1];
        box.addView(Ui.section(this, title, total > 3 || l.isEmpty() ? "Ver todo (" + total + ")" : null, () -> startActivity(ListActivity.person(this, id, name + " · " + title, 0).putExtra("work", kind[0])), Ui.dp(this, 16)));
        if (!l.isEmpty()) box.addView(Ui.posterRow(this, imgs, h, l, 104, it -> Ui.open(this, it)));
    }
}
