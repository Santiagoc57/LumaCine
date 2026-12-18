package com.lumacontrol.cine;

import android.app.Activity;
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
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** «Mis listas» tab: every TMDB list as a cover card (AI cover if you made one, else a film from it). */
public class ListsActivity extends Activity {
    final ExecutorService work = Executors.newFixedThreadPool(3);
    final Handler h = new Handler(Looper.getMainLooper());
    LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, Ui.dp(this, 20), p, Ui.dp(this, 30));
        sv.addView(box);
        setContentView(Ui.withNav(this, sv, "lists"));
    }

    @Override protected void onResume() { super.onResume(); draw(); work.submit(() -> { try { Tmdb.lists(this); h.post(this::draw); } catch (Exception ignored) { } }); }

    @Override protected void onDestroy() { work.shutdownNow(); super.onDestroy(); }

    void draw() {
        box.removeAllViews();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.bold(this, "Mis listas", 26), new LinearLayout.LayoutParams(0, -2, 1));
        TextView mk = Ui.text(this, "＋ Nueva", 14, Ui.LIVE);
        mk.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        mk.setBackground(Ui.outline(this, 18));
        mk.setOnClickListener(v -> startActivity(new android.content.Intent(this, LibraryActivity.class).putExtra("create", true)));
        top.addView(mk);
        box.addView(top);
        try {
            JSONArray a = new JSONArray(Store.s(this, "lists_json", "[]"));
            for (int i = 0; i < a.length(); i++) box.addView(card(a.getJSONObject(i)));
            JSONArray sm = Smart.all(this);
            for (int i = 0; i < sm.length(); i++) box.addView(card(sm.getJSONObject(i)));
            if (a.length() == 0) box.addView(Ui.text(this, "Aún no hay listas. Crea una con «＋ Nueva».", 14, Ui.SOFT));
        } catch (Exception ignored) { }
    }

    View card(JSONObject l) {
        String id = l.optString("id"), name = l.optString("name");
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 16)));
        f.setClipToOutline(true);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(img, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xB30B0B0C, 0x000B0B0C}));
        f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        t.addView(Ui.bold(this, Smart.is(id) ? name : ListActivity.shown(this, id, name), 20));
        t.addView(Ui.text(this, Smart.is(id) ? "✨ Lista inteligente" : l.optInt("count") + " títulos", 12, Smart.is(id) ? Ui.LIVE : Ui.SOFT));
        f.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        f.setOnClickListener(v -> startActivity(ListActivity.of(this, name, Smart.is(id) ? "smart" : "list", id, "")));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 150));
        lp.topMargin = Ui.dp(this, 14);
        f.setLayoutParams(lp);
        android.animation.ObjectAnimator an = Ui.pulse(img);
        work.submit(() -> {
            java.io.File ai = new java.io.File(getFilesDir(), "cover_" + id + ".png");
            Bitmap b = null;
            if (ai.exists()) { android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = 4; b = android.graphics.BitmapFactory.decodeFile(ai.getPath(), o); }
            if (b == null) for (JSONObject x : Smart.is(id) ? Smart.items(this, Smart.get(this, id), false) : Tmdb.listItems(this, id, 1)) if (!x.optString("backdrop").isEmpty()) { b = Img.get(this, x.optString("backdrop"), "w780", 720); break; }
            Bitmap fb = b;
            h.post(() -> Ui.loaded(img, an, fb));
        });
        return f;
    }
}
