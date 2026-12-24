package com.lumacontrol.cine;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** An actor's or director's page: photo, bio, and their best-known films and series. */
public class PersonActivity extends Base {
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService imgs = Executors.newFixedThreadPool(3);
    LinearLayout box;
    String name = "";
    int id;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
        ImageView back = Ui.back(this);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).leftMargin = Ui.dp(this, 16);
        box.addView(back);
        TextView wait = Ui.text(this, "Cargando…", 14, Ui.DIM);
        wait.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), 0, 0);
        box.addView(wait);
        int id = getIntent().getIntExtra("id", 0);
        imgs.submit(() -> {
            try {
                JSONObject p = Tmdb.person(this, id);
                People.last = p;
                h.post(() -> { box.removeView(wait); render(p); });
            } catch (Exception e) { h.post(() -> wait.setText("No se pudo cargar: " + e.getMessage())); }
        });
    }

    @Override protected void onDestroy() { imgs.shutdownNow(); super.onDestroy(); }

    void render(JSONObject p) {
        int pad = Ui.dp(this, 16);
        LinearLayout head = new LinearLayout(this);
        head.setPadding(pad, pad, pad, 0);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackgroundResource(R.drawable.circle_bg);
        photo.setClipToOutline(true);
        head.addView(photo, new LinearLayout.LayoutParams(Ui.dp(this, 110), Ui.dp(this, 110)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, 0, 0, 0);
        col.addView(Ui.bold(this, p.optString("name"), 24));
        String dept = p.optString("known_for_department").replace("Acting", "Actuación").replace("Directing", "Dirección").replace("Writing", "Guion").replace("Production", "Producción");
        String born = p.optString("birthday");
        String sub = dept + (born.length() < 10 ? "" : " · " + born.substring(0, 4)) + (p.optString("deathday").length() < 10 ? "" : "–" + p.optString("deathday").substring(0, 4));
        col.addView(Ui.text(this, sub, 13, Ui.DIM));
        if (!p.isNull("place_of_birth") && !p.optString("place_of_birth").isEmpty()) col.addView(Ui.text(this, p.optString("place_of_birth"), 12, Ui.DIM));
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(head);
        int id = p.optInt("id");
        TextView f = Ui.bold(this, "", 14);
        f.setGravity(Gravity.CENTER);
        f.setCompoundDrawablePadding(Ui.dp(this, 8));
        f.setPadding(Ui.dp(this, 18), Ui.dp(this, 11), Ui.dp(this, 20), Ui.dp(this, 11));
        Runnable draw = () -> {
            boolean on = People.has(this, id);
            f.setText(on ? "Siguiendo" : "Avisarme de sus estrenos");
            f.setTextColor(on ? 0xFFFFFFFF : Ui.INK);
            f.setBackground(Ui.round(on ? (Ui.light ? 0xFF52525B : Ui.PICKED) : Ui.LIVE, Ui.dp(this, 22)));
            android.graphics.drawable.Drawable d = getDrawable(on ? R.drawable.ic_check : R.drawable.ic_bell).mutate();
            d.setTint(on ? 0xFFFFFFFF : Ui.INK);
            d.setBounds(0, 0, Ui.dp(this, 18), Ui.dp(this, 18));
            f.setCompoundDrawablesRelative(d, null, null, null);
        };
        draw.run();
        f.setOnClickListener(v -> {
            boolean on = !People.has(this, id);
            String pic = p.optString("profile_path");
            People.follow(this, id, p.optString("name"), pic.equals("null") ? "" : pic, on);
            draw.run();
            Remind.toast(this, on ? "Te aviso cuando " + p.optString("name") + " saque película o serie" : "Ya no te aviso de " + p.optString("name"));
            if (!on) return;
            Remind.permission(this);
            android.content.Context app = getApplicationContext();
            new Thread(() -> { for (JSONObject x : People.all(app)) if (x.optInt("id") == id) try { People.one(app, x); } catch (Exception ignored) { } }).start();
        });
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.setMargins(pad, pad, pad, 0);
        box.addView(f, fl);
        String path = p.optString("profile_path");
        if (!path.isEmpty() && !path.equals("null")) imgs.submit(() -> { Bitmap bm = Img.get(this, path, "w185", Ui.dp(this, 110)); h.post(() -> { if (bm != null) photo.setImageBitmap(bm); }); });

        String bio = p.optString("biography");
        if (!bio.isEmpty()) {
            TextView t = Ui.text(this, bio, 14, Ui.SOFT);
            t.setLineSpacing(0, 1.2f);
            t.setMaxLines(6);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(pad, pad, pad, 0);
            t.setOnClickListener(v -> t.setMaxLines(t.getMaxLines() == 6 ? 200 : 6));
            box.addView(t);
        }

        JSONObject cc = p.optJSONObject("combined_credits");
        boolean director = "Directing".equals(p.optString("known_for_department"));
        List<JSONObject> acted = credits(cc == null ? null : cc.optJSONArray("cast"), null);
        List<JSONObject> directed = credits(cc == null ? null : cc.optJSONArray("crew"), "Director");
        List<JSONObject> all = People.credits(cc);
        name = p.optString("name");
        this.id = p.optInt("id");
        int a = People.did(all, "a"), d = People.did(all, "d");
        if (director) { section("Dirigió", directed, d, 2); section("Actuó en", acted, a, 1); }
        else { section("Conocido por", acted, a, 1); section("Dirigió", directed, d, 2); }
        if (all.isEmpty()) return;
        TextView t = Ui.bold(this, "Todo en lo que ha participado (" + all.size() + ")", 14);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.outline(this, 22));
        t.setOnClickListener(v -> startActivity(ListActivity.person(this, this.id, name, 0)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46));
        lp.setMargins(pad, Ui.dp(this, 26), pad, 0);
        box.addView(t, lp);
    }

    List<JSONObject> credits(JSONArray a, String job) {
        List<JSONObject> raw = new ArrayList<>(), out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (job != null && !job.equals(x.optString("job"))) continue;
            if (x.optString("poster_path").isEmpty() || x.optString("poster_path").equals("null")) continue;
            // talk shows and award galas swamp actors' series credits
            if ("tv".equals(x.optString("media_type")) && x.optInt("episode_count") > 0 && x.optInt("episode_count") < 3) continue;
            if (seen.add(x.optString("media_type") + x.optInt("id"))) raw.add(x);
        }
        Collections.sort(raw, (p, q) -> Double.compare(q.optDouble("vote_count", 0), p.optDouble("vote_count", 0)));
        for (JSONObject x : raw.subList(0, Math.min(20, raw.size()))) {
            try { out.add(Tmdb.item(x.optString("media_type"), x)); } catch (Exception ignored) { }
        }
        return out;
    }

    /** «total» counts everything of that kind; the row only has the best known. */
    void section(String title, List<JSONObject> items, int total, int role) {
        if (items.isEmpty()) return;
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 6), 0);
        head.addView(Ui.mono(this, title), new LinearLayout.LayoutParams(0, -2, 1));
        TextView all = Ui.text(this, "Ver todo (" + total + ") ›", 13, Ui.LIVE);
        all.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        all.setOnClickListener(v -> startActivity(ListActivity.person(this, id, name, role)));
        if (total > 0) head.addView(all);
        else head.setPadding(Ui.dp(this, 16), Ui.dp(this, 26), 0, Ui.dp(this, 10));
        box.addView(head);
        box.addView(Ui.posterRow(this, imgs, h, items, 104, it -> Ui.open(this, it)));
    }
}
