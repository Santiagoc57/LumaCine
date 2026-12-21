package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A pretty 1080×1350 card of a film (backdrop, poster, title, notes, your mood) to share on WhatsApp or Instagram. */
final class ShareCard {
    /** Feed 4:5, square, and story (with room above and below for Instagram's own buttons). */
    static final String[] FORMATS = {"Predeterminado", "Cuadrado", "Historia"};
    static final int[] HEIGHTS = {1350, 1080, 1920};

    interface Maker { Bitmap at(int height); }

    static void share(Activity a, JSONObject it) {
        sheet(a, "Compartir", "luma_" + it.optInt("id"), it.optString("title") + " (" + it.optString("year") + ") · https://www.themoviedb.org/" + it.optString("type") + "/" + it.optInt("id"), true, hh -> draw(a, it, hh));
    }

    static final String[][] APPS = {{"com.instagram.android", "Instagram"}, {"com.whatsapp", "WhatsApp"}, {"com.facebook.katana", "Facebook"}, {"com.twitter.android", "X"}, {"org.telegram.messenger", "Telegram"}};

    /** The image as it will go, its shapes, and the apps you have. */
    static void sheet(Activity a, String title, String file, String text, boolean formats, Maker maker) {
        android.app.Dialog d = new android.app.Dialog(a, android.R.style.Theme_DeviceDefault_Dialog);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.PANEL, 0);
        float r = Ui.dp(a, 26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 18), Ui.dp(a, 20), Ui.dp(a, 24));
        TextView t = Ui.bold(a, title, 20);
        box.addView(t);
        android.widget.FrameLayout stage = new android.widget.FrameLayout(a);
        ImageView pv = new ImageView(a);
        pv.setAdjustViewBounds(true);
        pv.setBackground(Ui.round(Ui.CARD, Ui.dp(a, 14)));
        pv.setClipToOutline(true);
        stage.addView(pv, new android.widget.FrameLayout.LayoutParams(-2, -1, Gravity.CENTER));
        android.widget.ProgressBar wait = new android.widget.ProgressBar(a);
        wait.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.LIVE));
        stage.addView(wait, new android.widget.FrameLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32), Gravity.CENTER));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Math.min(Ui.dp(a, 400), a.getResources().getDisplayMetrics().heightPixels * 45 / 100));
        sl.topMargin = Ui.dp(a, 14);
        box.addView(stage, sl);
        int[] now = {0};
        File[] ready = {null, null, null};
        Bitmap[] made = {null, null, null};
        LinearLayout apps = new LinearLayout(a), shapes = new LinearLayout(a);
        Runnable[] draw = {null};
        draw[0] = () -> {
            int k = now[0];
            for (int i = 0; i < shapes.getChildCount(); i++) {
                TextView b = (TextView) shapes.getChildAt(i);
                b.setTextColor(i == k ? 0xFFFFFFFF : Ui.SOFT);
                b.setBackground(i == k ? Ui.round(0xFF166534, Ui.dp(a, 19)) : null);
            }
            pv.setImageBitmap(made[k]);
            wait.setVisibility(made[k] == null ? View.VISIBLE : View.GONE);
            apps.setAlpha(ready[k] == null ? 0.4f : 1f);
            if (made[k] != null) return;
            new Thread(() -> {
                try {
                    Bitmap b = maker.at(HEIGHTS[k]);
                    File dir = new File(a.getCacheDir(), "share");
                    dir.mkdirs();
                    File f = new File(dir, file + "_" + k + ".png");
                    try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
                    a.runOnUiThread(() -> { made[k] = b; ready[k] = f; if (d.isShowing() && now[0] == k) draw[0].run(); });
                } catch (Exception | OutOfMemoryError e) { a.runOnUiThread(() -> { d.dismiss(); Remind.toast(a, "No se pudo crear la imagen"); }); }
            }).start();
        };
        if (formats) {
            shapes.setBackground(Ui.outline(a, 23));
            shapes.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
            for (int i = 0; i < FORMATS.length; i++) {
                int k = i;
                TextView b = Ui.bold(a, FORMATS[i], 14);
                b.setGravity(Gravity.CENTER);
                b.setMaxLines(1);
                b.setOnClickListener(v -> { now[0] = k; draw[0].run(); });
                shapes.addView(b, new LinearLayout.LayoutParams(0, -1, FORMATS[i].length() + 4));
            }
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, Ui.dp(a, 46));
            fl.topMargin = Ui.dp(a, 16);
            box.addView(shapes, fl);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(apps);
        hs.setPadding(0, Ui.dp(a, 18), 0, 0);
        box.addView(hs);
        for (String[] x : APPS) try {
            app(a, apps, a.getPackageManager().getApplicationIcon(x[0]), x[1], () -> { if (ready[now[0]] != null) { send(a, ready[now[0]], text, x[0], now[0] == 2); d.dismiss(); } });
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        app(a, apps, null, "Más", () -> { if (ready[now[0]] != null) { send(a, ready[now[0]], text, "", false); d.dismiss(); } });
        d.setContentView(box);
        android.view.Window win = d.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        win.setGravity(Gravity.BOTTOM);
        win.setWindowAnimations(android.R.style.Animation_InputMethod);
        d.show();
        win.getDecorView().setPadding(0, 0, 0, 0);
        win.setLayout(-1, -2);
        draw[0].run();
    }

    private static void app(Activity a, LinearLayout row, android.graphics.drawable.Drawable icon, String name, Runnable go) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView i = new ImageView(a);
        if (icon != null) i.setImageDrawable(icon);
        else { i.setImageResource(R.drawable.ic_share); i.setBackground(Ui.round(Ui.CARD, Ui.dp(a, 26))); int p = Ui.dp(a, 15); i.setPadding(p, p, p, p); }
        c.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 52), Ui.dp(a, 52)));
        TextView t = Ui.text(a, name, 12, Ui.SOFT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(a, 6), 0, 0);
        c.addView(t);
        c.setContentDescription("Compartir en " + name);
        c.setOnClickListener(v -> go.run());
        row.addView(c, new LinearLayout.LayoutParams(Ui.dp(a, 78), -2));
    }

    /** Straight to that app; a story opens Instagram's story editor when the phone has it. */
    private static void send(Activity a, File f, String text, String pkg, boolean story) {
        Uri u = Uri.parse("content://" + ShareProvider.AUTH + "/" + f.getName());
        Intent s = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        s.setClipData(android.content.ClipData.newRawUri("", u));
        if (pkg.isEmpty()) { a.startActivity(Intent.createChooser(s, "Compartir")); return; }
        s.setPackage(pkg);
        if (pkg.contains("instagram")) for (android.content.pm.ResolveInfo r : a.getPackageManager().queryIntentActivities(s, 0))
            if (r.activityInfo.name.toLowerCase().contains("story") == story && (story || r.activityInfo.name.toLowerCase().contains("feed") || r.activityInfo.name.endsWith("ShareHandlerActivity"))) { s.setClassName(pkg, r.activityInfo.name); break; }
        try { a.startActivity(s); }
        catch (Exception e) { s.setComponent(null).setPackage(null); a.startActivity(Intent.createChooser(s, "Compartir")); }
    }

    /** A list as one image (cover + posters) plus its titles as text, ready for WhatsApp. */
    static void shareList(Activity a, String name, String id, java.util.List<JSONObject> items) {
        if (items == null || items.isEmpty()) { android.widget.Toast.makeText(a, "La lista aún está cargando", android.widget.Toast.LENGTH_SHORT).show(); return; }
        java.util.List<JSONObject> l = new java.util.ArrayList<>(items);
        StringBuilder t = new StringBuilder("🎬 " + name + " (" + l.size() + " títulos)\n\n");
        for (int i = 0; i < Math.min(40, l.size()); i++) {
            JSONObject x = l.get(i);
            t.append(i + 1).append(". ").append(x.optString("title")).append(x.optString("year").isEmpty() ? "" : " (" + x.optString("year") + ")").append("\n");
        }
        if (l.size() > 40) t.append("… y ").append(l.size() - 40).append(" más\n");
        if (!Smart.is(id)) t.append("\nhttps://www.themoviedb.org/list/").append(id);
        sheet(a, "Compartir lista", "lista_" + Math.abs(id.hashCode()), t.toString(), false, hh -> drawList(a, name, id, l));
    }

    static Bitmap drawList(Activity a, String name, String id, java.util.List<JSONObject> l) {
        int W = 1080, H = 1350;
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF0B0B0C);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        File ai = new File(a.getFilesDir(), "cover_" + id + ".png");
        Bitmap cov = ai.exists() ? BitmapFactory.decodeFile(ai.getPath()) : null;
        if (cov == null) for (JSONObject x : l) if (!x.optString("backdrop").isEmpty()) { cov = Img.load(a, x.optString("backdrop"), "w1280", 1280); if (cov != null) break; }
        int ch = 520;
        if (cov != null) {
            float sc = Math.max((float) W / cov.getWidth(), (float) ch / cov.getHeight());
            int bw = (int) (cov.getWidth() * sc), bh = (int) (cov.getHeight() * sc);
            c.save();
            c.clipRect(0, 0, W, ch);
            c.drawBitmap(cov, null, new Rect((W - bw) / 2, (ch - bh) / 2, (W + bw) / 2, (ch + bh) / 2), p);
            c.restore();
        }
        Paint g = new Paint();
        g.setShader(new LinearGradient(0, 200, 0, ch, 0x000B0B0C, 0xFF0B0B0C, Shader.TileMode.CLAMP));
        c.drawRect(0, 200, W, ch + 1, g);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setColor(0xFFF5F5F4);
        t.setTextSize(76);
        t.setShadowLayer(12, 0, 4, 0x99000000);
        java.util.List<String> lines = wrap(name, t, W - 128, 2);
        float y = ch - 40 - (lines.size() - 1) * 84;
        for (String line : lines) { c.drawText(line, 64, y, t); y += 84; }
        t.clearShadowLayer();
        t.setTypeface(Typeface.DEFAULT);
        t.setTextSize(32);
        t.setColor(0xFF22C55E);
        c.drawText(l.size() + " títulos", 64, ch + 20, t);
        // 4×2 posters
        int cols = 4, gap = 20, pw = (W - 128 - gap * (cols - 1)) / cols, ph = pw * 3 / 2;
        float top = ch + 60;
        for (int i = 0; i < Math.min(8, l.size()); i++) {
            Bitmap po = Img.load(a, l.get(i).optString("poster"), "w342", 342);
            float x = 64 + (i % cols) * (pw + gap), yy = top + (i / cols) * (ph + gap);
            RectF r = new RectF(x, yy, x + pw, yy + ph);
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(0xFF1C1C1F);
            c.drawRoundRect(r, 18, 18, bg);
            if (po != null) {
                Path clip = new Path();
                clip.addRoundRect(r, 18, 18, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                c.drawBitmap(po, null, r, p);
                c.restore();
            }
        }
        Paint line = new Paint();
        line.setColor(0x22FFFFFF);
        c.drawRect(64, H - 96, W - 64, H - 94, line);
        t.setTextSize(28);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLetterSpacing(0.3f);
        c.drawText("LUMA CINE", 64, H - 46, t);
        if (l.size() > 8) {
            t.setLetterSpacing(0f);
            t.setTypeface(Typeface.DEFAULT);
            t.setColor(0xFFA8A29E);
            String more = "+" + (l.size() - 8) + " más";
            c.drawText(more, W - 64 - t.measureText(more), H - 46, t);
        }
        return out;
    }

    static Bitmap draw(Activity a, JSONObject it, int H) {
        int W = 1080, low = H == 1920 ? 300 : 0, pw = H == 1920 ? 400 : H == 1080 ? 250 : 330, ph = pw * 3 / 2;
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF0B0B0C);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        JSONObject d = it.optJSONObject("details");
        // what goes below the poster is measured first: everything is placed from the bottom up
        List<String[]> pills = pills(it);
        Paint lab = new Paint(Paint.ANTI_ALIAS_FLAG), val = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
        lab.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        lab.setTextSize(30);
        val.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        val.setTextSize(40);
        val.setColor(0xFFF5F5F4);
        int pillRows = pills.isEmpty() ? 0 : 1;
        float px = 64;
        for (String[] pl : pills) { float w = lab.measureText(pl[0]) + 28 + val.measureText(pl[1]) + 32; if (px + w > W - 64) { px = 64; pillRows++; } px += w + 18; }
        String mood = Store.mood(a, it), ov = it.optString("overview");
        if (ov.isEmpty() && d != null) ov = d.optString("overview");
        t.setTextSize(31);
        List<String> about = ov.isEmpty() ? new java.util.ArrayList<>() : wrap(ov, t, W - 128, 5);
        int foot = H - low - 96, under = (pillRows > 0 ? 44 + pillRows * 92 : 30) + (mood.isEmpty() ? 0 : 70) + (about.isEmpty() ? 0 : 36 + about.size() * 44) + 24;
        int top = Math.max(60, foot - under - ph);
        // backdrop over the whole card, soft and dark, so the colours of the film tint everything
        Bitmap bd = Img.load(a, it.optString("backdrop"), "w1280", 1280);
        int hero = top + ph * 2 / 3;
        if (bd != null) {
            Bitmap small = Bitmap.createScaledBitmap(bd, 48, 27, true);
            float sc = Math.max((float) W / small.getWidth(), (float) H / small.getHeight());
            int bw = (int) (small.getWidth() * sc), bh = (int) (small.getHeight() * sc);
            p.setAlpha(150);
            c.drawBitmap(small, null, new Rect((W - bw) / 2, (H - bh) / 2, (W + bw) / 2, (H + bh) / 2), p);
            p.setAlpha(255);
            float s2 = Math.max((float) W / bd.getWidth(), (float) hero / bd.getHeight());
            int w2 = (int) (bd.getWidth() * s2), h2 = (int) (bd.getHeight() * s2);
            c.drawBitmap(bd, null, new Rect((W - w2) / 2, 0, (W + w2) / 2, h2), p);
        }
        Paint g = new Paint();
        g.setShader(new LinearGradient(0, Math.max(0, hero - 520), 0, hero, 0x000B0B0C, 0xF20B0B0C, Shader.TileMode.CLAMP));
        c.drawRect(0, Math.max(0, hero - 520), W, hero, g);
        g.setShader(null);
        g.setColor(0xF20B0B0C);
        c.drawRect(0, hero - 1, W, H, g);
        // poster with a shadow and a thin light border
        Bitmap po = Img.load(a, it.optString("poster"), "w500", 500);
        RectF r = new RectF(64, top, 64 + pw, top + ph);
        Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        sh.setColor(0xFF000000);
        sh.setShadowLayer(40, 0, 18, 0xCC000000);
        c.drawRoundRect(r, 26, 26, sh);
        if (po != null) {
            Path clip = new Path();
            clip.addRoundRect(r, 26, 26, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.drawBitmap(po, null, r, p);
            c.restore();
        }
        Paint bo = new Paint(Paint.ANTI_ALIAS_FLAG);
        bo.setStyle(Paint.Style.STROKE);
        bo.setStrokeWidth(2);
        bo.setColor(0x40FFFFFF);
        c.drawRoundRect(r, 26, 26, bo);
        // title block, ending level with the poster
        float x = 64 + pw + 36;
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setTextSize(H == 1080 ? 58 : 68);
        int step = H == 1080 ? 66 : 76;
        List<String> lines = wrap(it.optString("title"), t, W - x - 56, 3);
        Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
        m.setTextSize(34);
        m.setColor(0xFFD6D3D1);
        String meta = it.optString("year");
        if (d != null && d.optInt("runtime") > 0) meta += " · " + d.optInt("runtime") + " min";
        if (d != null && d.optInt("seasons") > 0) meta += " · " + d.optInt("seasons") + (d.optInt("seasons") == 1 ? " temporada" : " temporadas");
        StringBuilder gb = new StringBuilder();
        org.json.JSONArray ga = it.optJSONArray("genres");
        if (ga != null) for (int i = 0; i < ga.length() && i < 2; i++) { String gn = Pick.G.get(ga.optInt(i)); if (gn != null) gb.append(gb.length() > 0 ? ", " : "").append(gn); }
        if (gb.length() > 0) meta += " · " + gb;
        List<String> ml = wrap(meta, m, W - x - 56, 2);
        String by = d == null ? "" : d.optString("director");
        float y = top + ph - 12 - (by.isEmpty() ? 0 : 42) - ml.size() * 44 - (lines.size() - 1) * step;
        t.setColor(0xFFF5F5F4);
        t.setShadowLayer(12, 0, 4, 0x99000000);
        for (String line : lines) { c.drawText(line, x, y, t); y += step; }
        t.clearShadowLayer();
        y += 48 - step + 6;
        for (String line : ml) { c.drawText(line, x, y, m); y += 44; }
        if (!by.isEmpty()) { m.setColor(0xFFA8A29E); m.setTextSize(30); c.drawText(wrap(by, m, W - x - 56, 1).get(0), x, y, m); }

        // ratings: one pill per source, like in the app
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        px = 64;
        float py = top + ph + 44;
        for (String[] pl : pills) {
            float lw = lab.measureText(pl[0]) + 28, vw = val.measureText(pl[1]) + 32, w = lw + vw;
            if (px + w > W - 64) { px = 64; py += 92; }
            bg.setColor(0x26FFFFFF);
            c.drawRoundRect(new RectF(px, py, px + w, py + 72), 36, 36, bg);
            bg.setColor((int) Long.parseLong(pl[2], 16));
            c.drawRoundRect(new RectF(px + 6, py + 6, px + lw, py + 66), 30, 30, bg);
            lab.setColor((int) Long.parseLong(pl[3], 16));
            c.drawText(pl[0], px + 6 + (lw - 6 - lab.measureText(pl[0])) / 2, py + 47, lab);
            c.drawText(pl[1], px + lw + 16, py + 50, val);
            px += w + 18;
        }
        float at = top + ph + (pillRows > 0 ? 44 + pillRows * 92 : 30);
        t.setTypeface(Typeface.DEFAULT);
        if (!mood.isEmpty()) { t.setTextSize(44); t.setColor(0xFFFACC15); c.drawText(mood, 64, at + 44, t); at += 70; }
        t.setTextSize(31);
        t.setColor(0xFFD6D3D1);
        at += 36;
        for (String line : about) { c.drawText(line, 64, at, t); at += 44; }
        // footer
        Paint line = new Paint();
        line.setColor(0x22FFFFFF);
        c.drawRect(64, foot, W - 64, foot + 2, line);
        t.setTextSize(28);
        t.setColor(0xFF22C55E);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLetterSpacing(0.3f);
        c.drawText("LUMA CINE", 64, foot + 50, t);
        return out;
    }

    private static List<String[]> pills(JSONObject it) {
        String[] rs = Pick.rates(it);
        List<String[]> l = new java.util.ArrayList<>();
        Double mine = it.has("mine") ? Double.valueOf(it.optDouble("mine")) : Ui.MINE.get(Store.key(it));
        if (mine != null && mine > 0) l.add(new String[]{"★", Ui.num(mine), "FF16A34A", "FFFFFFFF"});
        if (it.optDouble("tmdbVote", 0) > 0) l.add(new String[]{"TMDB", Ui.num(it.optDouble("tmdbVote")), "FF0D253F", "FF90CEA1"});
        if (!rs[0].equals("—")) l.add(new String[]{"IMDb", rs[0], "FFF5C518", "FF000000"});
        if (!rs[1].equals("—")) l.add(new String[]{"🍅", rs[1], "FFFA320A", "FFFFFFFF"});
        if (!rs[2].equals("—")) l.add(new String[]{"M", rs[2], "FF66CC33", "FF000000"});
        if (!rs[3].equals("—")) l.add(new String[]{"FA", rs[3], "FF1E40AF", "FFFFFFFF"});
        return l;
    }

    /** In lines of that width; «…» only when something was left out. */
    static List<String> wrap(String s, Paint p, float max, int lines) {
        List<String> out = new java.util.ArrayList<>();
        String cur = "";
        for (String w : s.trim().split("\\s+")) {
            String next = cur.isEmpty() ? w : cur + " " + w;
            if (cur.isEmpty() || p.measureText(next) <= max) { cur = next; continue; }
            if (out.size() == lines - 1) {
                while (p.measureText(cur + "…") > max && cur.contains(" ")) cur = cur.substring(0, cur.lastIndexOf(' '));
                out.add(cur.replaceAll("[,;:.]$", "") + "…");
                return out;
            }
            out.add(cur);
            cur = w;
        }
        if (!cur.isEmpty()) out.add(cur);
        return out;
    }
}
