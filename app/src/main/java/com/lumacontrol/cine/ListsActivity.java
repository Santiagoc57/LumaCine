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

    @Override protected void onResume() { super.onResume(); refresh(); }

    String drawn = "";

    /** Draws what's saved at once and again only if TMDB has something different. */
    void refresh() {
        draw();
        if (!work.isShutdown()) work.submit(() -> { try { Tmdb.lists(this); h.post(() -> { if (!Lists.all(this).toString().equals(drawn)) draw(); }); } catch (Exception ignored) { } });
    }

    @Override protected void onDestroy() { work.shutdownNow(); super.onDestroy(); }

    void draw() {
        box.removeAllViews();
        drawn = Lists.all(this).toString();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.bold(this, "Mis listas", 26), new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.glassBtn(this, R.drawable.ic_settings, "Organizar mis listas", v -> Lists.gear(this, this::refresh)));
        box.addView(top);
        for (JSONObject l : Lists.all(this)) box.addView(card(l));
        FrameLayout plus = new FrameLayout(this);
        plus.setBackground(Ui.outline(this, 16));
        plus.setContentDescription("Crear una lista");
        ImageView p = new ImageView(this);
        p.setImageResource(R.drawable.ic_plus);
        p.setColorFilter(Ui.LIVE);
        plus.addView(p, new FrameLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32), Gravity.CENTER));
        plus.setOnClickListener(v -> Lists.create(this, () -> { }));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 96));
        lp.topMargin = Ui.dp(this, 14);
        box.addView(plus, lp);
    }

    /** Long-press on a list. */
    void hold(JSONObject l) {
        String id = l.optString("id");
        Ui.dialog(this, l.optString("name")).setItems(new String[]{"Mover hacia arriba", "Eliminar lista"}, (d, w) -> {
            if (w == 0) { Lists.move(this, id, -1); draw(); }
            else Lists.delete(this, id, l.optString("name"), this::refresh);
        }).show();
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
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xB3050506, 0x00050506}));
        f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        TextView n = Ui.bold(this, name, 20);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n);
        t.addView(Ui.text(this, Lists.titles(l.optInt("count")), 12, Ui.SOFT));
        f.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        f.setOnClickListener(v -> startActivity(ListActivity.of(this, name, Smart.is(id) ? "smart" : "list", id, "")));
        f.setOnLongClickListener(v -> { hold(l); return true; });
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
