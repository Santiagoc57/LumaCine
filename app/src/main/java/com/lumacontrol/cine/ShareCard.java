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

    /** A list as one image (cover + posters) plus its titles as text, ready for WhatsApp. */
    static void shareList(Activity a, String name, String id, java.util.List<JSONObject> items) {
        if (items == null || items.isEmpty()) { android.widget.Toast.makeText(a, "La lista aún está cargando", android.widget.Toast.LENGTH_SHORT).show(); return; }
        java.util.List<JSONObject> l = new java.util.ArrayList<>(items);
        android.widget.Toast.makeText(a, "Preparando la imagen…", android.widget.Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                Bitmap card = drawList(a, name, id, l);
                File dir = new File(a.getCacheDir(), "share");
                dir.mkdirs();
                File f = new File(dir, "lista_" + Math.abs(id.hashCode()) + ".png");
                try (FileOutputStream o = new FileOutputStream(f)) { card.compress(Bitmap.CompressFormat.PNG, 100, o); }
                StringBuilder t = new StringBuilder("🎬 " + name + " (" + l.size() + " títulos)\n\n");
                for (int i = 0; i < Math.min(40, l.size()); i++) {
                    JSONObject x = l.get(i);
                    t.append(i + 1).append(". ").append(x.optString("title")).append(x.optString("year").isEmpty() ? "" : " (" + x.optString("year") + ")").append("\n");
                }
                if (l.size() > 40) t.append("… y ").append(l.size() - 40).append(" más\n");
                if (!Smart.is(id)) t.append("\nhttps://www.themoviedb.org/list/").append(id);
                Uri u = Uri.parse("content://" + ShareProvider.AUTH + "/" + f.getName());
                Intent s = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u)
                        .putExtra(Intent.EXTRA_TEXT, t.toString()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.runOnUiThread(() -> a.startActivity(Intent.createChooser(s, "Compartir lista")));
            } catch (Exception e) {
                a.runOnUiThread(() -> android.widget.Toast.makeText(a, "No se pudo crear la imagen", android.widget.Toast.LENGTH_SHORT).show());
            }
        }).start();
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

    static Bitmap draw(Activity a, JSONObject it) {
        int W = 1080, H = 1350;
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF0B0B0C);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // backdrop over the whole card, soft and dark, so the colours of the film tint everything
        Bitmap bd = Img.load(a, it.optString("backdrop"), "w1280", 1280);
        if (bd != null) {
            Bitmap small = Bitmap.createScaledBitmap(bd, 48, 27, true);
            float sc = Math.max((float) W / small.getWidth(), (float) H / small.getHeight());
            int bw = (int) (small.getWidth() * sc), bh = (int) (small.getHeight() * sc);
            p.setAlpha(150);
            c.drawBitmap(small, null, new Rect((W - bw) / 2, (H - bh) / 2, (W + bw) / 2, (H + bh) / 2), p);
            p.setAlpha(255);
            float s2 = Math.max((float) W / bd.getWidth(), 700f / bd.getHeight());
            int w2 = (int) (bd.getWidth() * s2), h2 = (int) (bd.getHeight() * s2);
            c.drawBitmap(bd, null, new Rect((W - w2) / 2, 0, (W + w2) / 2, h2), p);
        }
        Paint g = new Paint();
        g.setShader(new LinearGradient(0, 260, 0, 760, 0x000B0B0C, 0xF20B0B0C, Shader.TileMode.CLAMP));
        c.drawRect(0, 260, W, 760, g);
        g.setShader(null);
        g.setColor(0xF20B0B0C);
        c.drawRect(0, 759, W, H, g);
        // poster with a shadow and a thin light border
        Bitmap po = Img.load(a, it.optString("poster"), "w500", 500);
        RectF r = new RectF(64, 430, 64 + 330, 430 + 495);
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
        // title block
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(0xFFF5F5F4);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setTextSize(68);
        t.setShadowLayer(12, 0, 4, 0x99000000);
        float x = 430, y = 720;
        java.util.List<String> lines = wrap(it.optString("title"), t, W - x - 56, 3);
        y -= (lines.size() - 1) * 76;
        for (String line : lines) { c.drawText(line, x, y, t); y += 76; }
        JSONObject d = it.optJSONObject("details");
        t.setTypeface(Typeface.DEFAULT);
        t.setTextSize(34);
        t.setColor(0xFFD6D3D1);
        String meta = it.optString("year");
        if (d != null && d.optInt("runtime") > 0) meta += " · " + d.optInt("runtime") + " min";
        if (d != null && d.optInt("seasons") > 0) meta += " · " + d.optInt("seasons") + (d.optInt("seasons") == 1 ? " temporada" : " temporadas");
        StringBuilder gb = new StringBuilder();
        org.json.JSONArray ga = it.optJSONArray("genres");
        if (ga != null) for (int i = 0; i < ga.length() && i < 2; i++) { String gn = Pick.G.get(ga.optInt(i)); if (gn != null) gb.append(gb.length() > 0 ? ", " : "").append(gn); }
        String gen = gb.toString();
        if (!gen.isEmpty()) meta += " · " + gen;
        for (String line : wrap(meta, t, W - x - 56, 2)) { c.drawText(line, x, y, t); y += 44; }
        if (d != null && !d.optString("director").isEmpty()) { t.setColor(0xFFA8A29E); t.setTextSize(30); c.drawText(d.optString("director"), x, y, t); y += 40; }
        t.clearShadowLayer();

        // ratings: one pill per source, like in the app
        String[] rs = Pick.rates(it);
        java.util.List<String[]> pills = new java.util.ArrayList<>();
        Double mine = it.has("mine") ? Double.valueOf(it.optDouble("mine")) : Ui.MINE.get(Store.key(it));
        if (mine != null && mine > 0) pills.add(new String[]{"★", Ui.num(mine), "FF16A34A", "FFFFFFFF"});
        if (it.optDouble("tmdbVote", 0) > 0) pills.add(new String[]{"TMDB", Ui.num(it.optDouble("tmdbVote")), "FF0D253F", "FF90CEA1"});
        if (!rs[0].equals("—")) pills.add(new String[]{"IMDb", rs[0], "FFF5C518", "FF000000"});
        if (!rs[1].equals("—")) pills.add(new String[]{"🍅", rs[1], "FFFA320A", "FFFFFFFF"});
        if (!rs[2].equals("—")) pills.add(new String[]{"M", rs[2], "FF66CC33", "FF000000"});
        if (!rs[3].equals("—")) pills.add(new String[]{"FA", rs[3], "FF1E40AF", "FFFFFFFF"});
        float px = 64, py = 1000;
        Paint lab = new Paint(Paint.ANTI_ALIAS_FLAG), val = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        lab.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        lab.setTextSize(30);
        val.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        val.setTextSize(40);
        val.setColor(0xFFF5F5F4);
        for (String[] pl : pills) {
            float lw = lab.measureText(pl[0]) + 28, vw = val.measureText(pl[1]) + 32, pw = lw + vw;
            if (px + pw > W - 64) { px = 64; py += 92; }
            RectF box = new RectF(px, py, px + pw, py + 72);
            bg.setColor(0x26FFFFFF);
            c.drawRoundRect(box, 36, 36, bg);
            bg.setColor((int) Long.parseLong(pl[2], 16));
            c.drawRoundRect(new RectF(px + 6, py + 6, px + lw, py + 66), 30, 30, bg);
            lab.setColor((int) Long.parseLong(pl[3], 16));
            c.drawText(pl[0], px + 6 + (lw - 6 - lab.measureText(pl[0])) / 2, py + 47, lab);
            c.drawText(pl[1], px + lw + 16, py + 50, val);
            px += pw + 18;
        }
        float by = py + 130;
        String mood = Store.mood(a, it);
        if (!mood.isEmpty()) {
            t.setTextSize(44);
            t.setColor(0xFFFACC15);
            c.drawText(mood, 64, by, t);
            by += 64;
        }
        String ov = it.optString("overview");
        if (ov.isEmpty() && d != null) ov = d.optString("overview");
        if (!ov.isEmpty() && by < H - 140) {
            t.setTextSize(31);
            t.setColor(0xFFD6D3D1);
            int max = (int) Math.max(1, (H - 130 - by) / 44);
            for (String line : wrap(ov, t, W - 128, Math.min(4, max))) { c.drawText(line, 64, by, t); by += 44; }
        }
        // footer
        Paint line = new Paint();
        line.setColor(0x22FFFFFF);
        c.drawRect(64, H - 96, W - 64, H - 94, line);
        t.setTextSize(28);
        t.setColor(0xFF22C55E);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLetterSpacing(0.3f);
        c.drawText("LUMA CINE", 64, H - 46, t);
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
