package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** Shared bits of the dark Paradero-style UI built in code. */
final class Ui {
    static final int BG = 0xFF0B0B0C, FG = 0xFFF4F4F5, SOFT = 0xFFD4D4D8, DIM = 0xFFA1A1AA, CARD = 0xFF1C1C1F, LIVE = 0xFF22C55E;

    static int dp(Context c, float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()); }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView bold(Context c, String s, float sp) {
        TextView t = text(c, s, sp, FG);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static TextView mono(Context c, String s) {
        TextView t = text(c, s.toUpperCase(Locale.ROOT), 11, DIM);
        t.setTypeface(Typeface.MONOSPACE);
        t.setLetterSpacing(0.16f);
        return t;
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    /** Small logo-like badge for each rating source (no text label needed under it). */
    static TextView badge(Context c, String kind, String value) {
        TextView t = new TextView(c);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        t.setTextSize(11);
        int fg = 0xFF000000, bg;
        String s;
        switch (kind) {
            case "mine": s = "★"; bg = 0x00000000; fg = LIVE; t.setTextSize(22); break;
            case "tmdb": s = "TMDB"; bg = 0xFF0D253F; fg = 0xFF90CEA1; break;
            case "imdb": s = "IMDb"; bg = 0xFFF5C518; break;
            case "rt": s = "🍅"; bg = 0x00000000; t.setTextSize(20); break;
            case "meta": {
                int v = 0;
                try { v = Integer.parseInt(value); } catch (Exception ignored) { }
                s = "M"; fg = 0xFFFFFFFF; bg = v >= 61 ? 0xFF66CC33 : v >= 40 ? 0xFFFFCC33 : v > 0 ? 0xFFFF0000 : 0xFF3F3F46;
                break;
            }
            default: s = "FA"; bg = 0xFF2E5D9F; fg = 0xFFFFFFFF; break;
        }
        t.setText(s);
        t.setTextColor(fg);
        t.setBackground(round(bg, dp(c, 5)));
        t.setPadding(dp(c, 5), dp(c, 2), dp(c, 5), dp(c, 2));
        return t;
    }

    /** A column: badge on top, value below. */
    static LinearLayout rating(Context c, String kind, String value) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView b = badge(c, kind, value);
        col.addView(b, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(c, 26)));
        TextView v = bold(c, value, 16);
        v.setPadding(0, dp(c, 6), 0, 0);
        if (kind.equals("mine") && !value.equals("—")) v.setTextColor(LIVE);
        col.addView(v);
        return col;
    }

    static void open(Activity a, JSONObject it) {
        a.startActivity(new Intent(a, MainActivity.class).putExtra("item", it.toString()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    /** Horizontal row of posters with title and score; tap opens the detail. */
    static HorizontalScrollView posterRow(Activity a, ExecutorService imgs, Handler h, List<JSONObject> items, int widthDp, Consumer<JSONObject> click) {
        HorizontalScrollView sv = new HorizontalScrollView(a);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        row.setPadding(dp(a, 16), 0, dp(a, 6), 0);
        sv.addView(row);
        int w = dp(a, widthDp);
        for (JSONObject it : items) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            android.widget.FrameLayout fr = new android.widget.FrameLayout(a);
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(round(CARD, dp(a, 8)));
            iv.setClipToOutline(true);
            fr.addView(iv, new android.widget.FrameLayout.LayoutParams(w, w * 3 / 2));
            double score = it.has("mine") ? it.optDouble("mine") : it.optDouble("tmdbVote", 0);
            if (score > 0) {
                TextView sc = text(a, (it.has("mine") ? "★ " : "") + String.format(Locale.ROOT, "%.1f", score).replace('.', ',').replace(",0", ""), 11, it.has("mine") ? LIVE : FG);
                sc.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                sc.setBackground(round(0xCC0B0B0C, dp(a, 6)));
                sc.setPadding(dp(a, 6), dp(a, 2), dp(a, 6), dp(a, 2));
                android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
                lp.setMargins(0, dp(a, 6), dp(a, 6), 0);
                fr.addView(sc, lp);
            }
            col.addView(fr);
            TextView t = text(a, it.optString("title"), 12, FG);
            t.setMaxLines(1);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(0, dp(a, 6), 0, 0);
            col.addView(t, new LinearLayout.LayoutParams(w, -2));
            col.addView(text(a, it.optString("year"), 11, DIM));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
            lp.rightMargin = dp(a, 10);
            row.addView(col, lp);
            col.setOnClickListener(v -> click.accept(it));
            imgs.submit(() -> { Bitmap bm = Img.get(a, it.optString("poster"), "w342", w); h.post(() -> { if (bm != null) iv.setImageBitmap(bm); }); });
        }
        return sv;
    }

    static View space(Context c, int dpH) { View v = new View(c); v.setMinimumHeight(dp(c, dpH)); return v; }
}
