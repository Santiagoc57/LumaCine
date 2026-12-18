package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;

/** A pretty 1080×1350 card of a film (backdrop, poster, title, notes, your mood) to share on WhatsApp or Instagram. */
final class ShareCard {
    static void share(Activity a, JSONObject it) {
        new Thread(() -> {
            try {
                Bitmap card = draw(a, it);
                File dir = new File(a.getCacheDir(), "share");
                dir.mkdirs();
                File f = new File(dir, "luma_" + it.optInt("id") + ".png");
                try (FileOutputStream o = new FileOutputStream(f)) { card.compress(Bitmap.CompressFormat.PNG, 100, o); }
                Uri u = Uri.parse("content://" + ShareProvider.AUTH + "/" + f.getName());
                Intent s = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u)
                        .putExtra(Intent.EXTRA_TEXT, it.optString("title") + " (" + it.optString("year") + ") · https://www.themoviedb.org/" + it.optString("type") + "/" + it.optInt("id"))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.runOnUiThread(() -> a.startActivity(Intent.createChooser(s, "Compartir")));
            } catch (Exception e) {
                a.runOnUiThread(() -> android.widget.Toast.makeText(a, "No se pudo crear la imagen", android.widget.Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    static Bitmap draw(Activity a, JSONObject it) {
        int W = 1080, H = 1350;
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF0B0B0C);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Bitmap bd = Img.load(a, it.optString("backdrop"), "w1280", 1280);
        if (bd != null) {
            float sc = Math.max((float) W / bd.getWidth(), 760f / bd.getHeight());
            int bw = (int) (bd.getWidth() * sc), bh = (int) (bd.getHeight() * sc);
            c.drawBitmap(bd, null, new Rect((W - bw) / 2, 0, (W + bw) / 2, bh), p);
        }
        Paint g = new Paint();
        g.setShader(new LinearGradient(0, 300, 0, 800, 0x000B0B0C, 0xFF0B0B0C, Shader.TileMode.CLAMP));
        c.drawRect(0, 300, W, 800, g);
        Bitmap po = Img.load(a, it.optString("poster"), "w500", 500);
        if (po != null) {
            RectF r = new RectF(70, 520, 70 + 340, 520 + 510);
            Path clip = new Path();
            clip.addRoundRect(r, 24, 24, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.drawBitmap(po, null, r, p);
            c.restore();
        }
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(0xFFF5F5F4);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextSize(64);
        float x = 450, y = 780;
        for (String line : wrap(it.optString("title"), t, W - x - 60, 3)) { c.drawText(line, x, y, t); y += 74; }
        JSONObject d = it.optJSONObject("details");
        t.setTypeface(Typeface.DEFAULT);
        t.setTextSize(36);
        t.setColor(0xFFA8A29E);
        String meta = it.optString("year") + (d != null && d.optInt("runtime") > 0 ? " · " + d.optInt("runtime") + " min" : "");
        c.drawText(meta, x, y + 10, t);
        y += 80;
        t.setTextSize(40);
        t.setColor(0xFF22C55E);
        if (it.optDouble("tmdbVote", 0) > 0) { c.drawText("TMDB " + String.format(java.util.Locale.US, "%.1f", it.optDouble("tmdbVote")), x, y, t); y += 56; }
        String rl = Pick.rateLine(it);
        if (!rl.isEmpty()) { t.setColor(0xFFF5F5F4); t.setTextSize(34); for (String line : wrap(rl, t, W - x - 60, 2)) { c.drawText(line, x, y, t); y += 46; } }
        String mood = Store.mood(a, it);
        float by = 1110;
        if (!mood.isEmpty()) {
            t.setTextSize(48);
            t.setColor(0xFFFACC15);
            c.drawText(mood, 70, by, t);
            by += 70;
        }
        if (d != null && !d.optString("overview").isEmpty() || !it.optString("overview").isEmpty()) {
            t.setTextSize(32);
            t.setColor(0xFFD6D3D1);
            String ov = it.optString("overview");
            for (String line : wrap(ov, t, W - 140, mood.isEmpty() ? 4 : 2)) { c.drawText(line, 70, by, t); by += 44; }
        }
        t.setTextSize(28);
        t.setColor(0xFF22C55E);
        t.setLetterSpacing(0.3f);
        c.drawText("LUMA CINE", 70, H - 50, t);
        return out;
    }

    static java.util.List<String> wrap(String s, Paint p, float max, int lines) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : s.split(" ")) {
            String test = cur.length() == 0 ? w : cur + " " + w;
            if (p.measureText(test) > max && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(w);
                if (out.size() == lines) break;
            } else cur = new StringBuilder(test);
        }
        if (out.size() < lines && cur.length() > 0) out.add(cur.toString());
        else if (out.size() == lines) { String last = out.get(lines - 1); out.set(lines - 1, last + "…"); }
        return out;
    }
}
