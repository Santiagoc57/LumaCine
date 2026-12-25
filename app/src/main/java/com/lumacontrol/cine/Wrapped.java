package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;

/** Your year as a story, like Spotify's: moving pages you tap through, each one an image to share. The same file in Luma Cine and Luma Juegos. */
abstract class Wrapped extends Base {
    static final int W = 1080, H = 1920;
    static final float SECONDS = 7;
    static final int WHITE = 0xFFFFFFFF, SOFT = 0xCCFFFFFF;

    /** The pages, with their pictures loaded. Not on the main thread. */
    abstract List<Slide> make();
    abstract String brand();
    abstract Typeface face(boolean bold);
    abstract String authority();

    List<Slide> slides = new ArrayList<>();
    int at;
    Stage stage;
    TextView share;
    Typeface strong, plain;
    boolean still;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        strong = face(true);
        plain = face(false);
        // with animations off in Android, the pages are shown finished and don't move on by themselves
        still = android.provider.Settings.Global.getFloat(getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams wl = getWindow().getAttributes();
            wl.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(wl);
        }
        FrameLayout root = new FrameLayout(this);
        stage = new Stage();
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        ImageView x = new ImageView(this);
        x.setImageResource(R.drawable.ic_close);
        x.setColorFilter(WHITE);
        x.setContentDescription("Cerrar");
        int p = Ui.dp(this, 12);
        x.setPadding(p, p, p, p);
        x.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.TOP | Gravity.RIGHT);
        xl.setMargins(0, Ui.dp(this, 44), Ui.dp(this, 6), 0);
        root.addView(x, xl);
        share = new TextView(this);
        share.setText("Compartir");
        share.setTypeface(strong);
        share.setTextSize(16);
        share.setTextColor(0xFF0B0B0C);
        share.setGravity(Gravity.CENTER);
        share.setPadding(Ui.dp(this, 28), 0, Ui.dp(this, 28), 0);
        share.setBackground(Ui.round(WHITE, Ui.dp(this, 24)));
        share.setVisibility(View.GONE);
        share.setOnClickListener(v -> share());
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-2, Ui.dp(this, 48), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sl.bottomMargin = Ui.dp(this, 26);
        root.addView(share, sl);
        setContentView(root);
        new Thread(() -> {
            List<Slide> l;
            try { l = make(); } catch (Throwable e) { l = new ArrayList<>(); }
            List<Slide> out = l;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (out.isEmpty()) { Toast.makeText(this, "Todavía no hay suficiente para tu resumen", Toast.LENGTH_LONG).show(); finish(); return; }
                slides = out;
                share.setVisibility(View.VISIBLE);
                go(0);
            });
        }, "wrapped").start();
    }

    @SuppressWarnings("deprecation")
    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        stage.held = !has;
        if (has) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    void go(int i) {
        at = Math.max(0, Math.min(slides.size() - 1, i));
        stage.s = 0;
        stage.setContentDescription(slides.get(at).say + ". Página " + (at + 1) + " de " + slides.size());
        stage.announceForAccessibility(slides.get(at).say);
        stage.invalidate();
    }

    void share() {
        Slide s = slides.get(at);
        int n = at;
        new Thread(() -> {
            try {
                Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                s.paint(new Canvas(b), W, H, 60, true);
                File dir = new File(getCacheDir(), "share"), f = new File(dir, "resumen_" + n + ".png");
                dir.mkdirs();
                try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
                Uri u = Uri.parse("content://" + authority() + "/" + f.getName());
                Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(android.content.ClipData.newRawUri("", u));
                runOnUiThread(() -> { if (!isDestroyed()) startActivity(Intent.createChooser(i, "Compartir")); });
            } catch (Exception | OutOfMemoryError e) { runOnUiThread(() -> Toast.makeText(this, "No se pudo crear la imagen", Toast.LENGTH_SHORT).show()); }
        }).start();
    }

    final class Stage extends View {
        float s;
        boolean held;
        long last, down;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Stage() { super(Wrapped.this); }

        @Override protected void onDraw(Canvas c) {
            long now = android.os.SystemClock.uptimeMillis();
            if (!held && last > 0) s += Math.min(100, now - last) / 1000f;
            last = now;
            int w = getWidth(), h = getHeight();
            if (slides.isEmpty()) {
                c.drawColor(0xFF08060D);
                p.setTypeface(strong);
                p.setTextSize(Ui.dp(getContext(), 20));
                p.setTextAlign(Paint.Align.CENTER);
                p.setColor(WHITE);
                p.setAlpha((int) (155 + 100 * Math.sin(now / 250.0)));
                c.drawText("Preparando tu año…", w / 2f, h / 2f, p);
                postInvalidateOnAnimation();
                return;
            }
            if (s >= SECONDS && at < slides.size() - 1 && !still) { go(at + 1); }
            slides.get(at).paint(c, w, h, still ? 60 : s, false);
            // where you are, on top
            float gap = Ui.dp(getContext(), 4), x = Ui.dp(getContext(), 14), y = Ui.dp(getContext(), 34), t = Ui.dp(getContext(), 3), one = (w - 2 * x - gap * (slides.size() - 1)) / slides.size();
            for (int i = 0; i < slides.size(); i++) {
                p.setColor(0x55FFFFFF);
                c.drawRoundRect(x, y, x + one, y + t, t, t, p);
                float f = i < at ? 1 : i > at ? 0 : still ? 1 : Math.min(1, s / SECONDS);
                p.setColor(WHITE);
                if (f > 0) c.drawRoundRect(x, y, x + one * f, y + t, t, t, p);
                x += one + gap;
            }
            if (!still) postInvalidateOnAnimation();
        }

        /** Left goes back, right goes on, keeping it pressed stops it. */
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (slides.isEmpty()) return true;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { held = true; down = e.getEventTime(); }
            else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                held = false;
                if (e.getEventTime() - down < 300) { if (e.getX() < getWidth() / 3f) go(at - 1); else if (at < slides.size() - 1) go(at + 1); }
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) held = false;
            return true;
        }
    }

    // ---------- pages ----------
    static float ease(float s, float from, float dur) { float t = Math.max(0, Math.min(1, (s - from) / dur)); return 1 - (1 - t) * (1 - t) * (1 - t); }

    static int fade(int color, float a) { return (color & 0xFFFFFF) | Math.round((color >>> 24) * Math.max(0, Math.min(1, a))) << 24; }

    abstract class Slide {
        final String say;
        int from = 0xFF4338CA, to = 0xFFBE185D, shape;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        Slide(String say) { this.say = say; }

        /** On a page of 1080×1920; «s» is the seconds it has been there. */
        abstract void draw(Canvas c, float s);

        synchronized void paint(Canvas c, int w, int h, float s, boolean mark) {
            p.setShader(new LinearGradient(0, 0, w * 0.6f, h, from, to, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            c.save();
            float k = Math.min(w / (float) W, h / (float) H);
            c.translate((w - W * k) / 2, (h - H * k) / 2);
            c.scale(k, k);
            back(c, s);
            draw(c, s);
            if (mark) text(c, brand().toUpperCase(Locale.ROOT), 0, 1800, W, 34, SOFT, true, 1, 1, 1);
            c.restore();
        }

        /** Big soft shapes that never stop. */
        void back(Canvas c, float s) {
            p.setColor(0x17FFFFFF);
            switch (shape % 4) {
                case 0:
                    c.drawCircle((float) (900 + 90 * Math.sin(s * 0.5)), (float) (260 + 70 * Math.cos(s * 0.4)), 430, p);
                    c.drawCircle((float) (120 + 80 * Math.cos(s * 0.45)), (float) (1640 + 90 * Math.sin(s * 0.35)), 520, p);
                    break;
                case 1:
                    p.setStrokeWidth(120);
                    p.setStyle(Paint.Style.STROKE);
                    for (int i = -4; i < 9; i++) { float x = i * 300 + (s * 40) % 300; c.drawLine(x, 2300, x + 900, -400, p); }
                    break;
                case 2:
                    p.setStrokeWidth(46);
                    p.setStyle(Paint.Style.STROKE);
                    for (int i = 0; i < 8; i++) c.drawCircle(1000, 1500, 120 + i * 170 + (s * 45) % 170, p);
                    break;
                default:
                    for (int y = 0; y < 13; y++) for (int x = 0; x < 6; x++) if ((x + y) % 2 == 0) {
                        float r = (float) (34 + 26 * Math.sin(s * 1.4 + x * 0.8 + y * 0.5));
                        c.drawRect(x * 200 + 40 - r, y * 200 - 240 - r, x * 200 + 40 + r, y * 200 - 240 + r, p);
                    }
            }
            p.setStyle(Paint.Style.FILL);
        }

        /** Shrinks until it fits in its lines; gives back where it ends. */
        float text(Canvas c, String s, float x, float y, float w, float size, int color, boolean bold, int align, int lines, float a) {
            t.setTypeface(bold ? strong : plain);
            t.setColor(fade(color, a));
            StaticLayout l;
            for (; ; size *= 0.92f) {
                t.setTextSize(size);
                float word = 0;
                for (String q : s.split("\\s+")) word = Math.max(word, t.measureText(q));
                l = StaticLayout.Builder.obtain(s, 0, s.length(), t, (int) w).setAlignment(align == 1 ? Layout.Alignment.ALIGN_CENTER : align == 2 ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build();
                if (size < 24 || l.getLineCount() <= lines && word <= w) break;
            }
            c.save();
            c.translate(x, y);
            if (l.getLineCount() > lines) c.clipRect(0, 0, w, l.getLineBottom(lines - 1));
            l.draw(c);
            c.restore();
            return y + l.getLineBottom(Math.min(lines, l.getLineCount()) - 1);
        }

        void img(Canvas c, Bitmap b, float x, float y, float w, float h, float r, float a) {
            p.setColor(fade(0x40000000, a));
            c.drawRoundRect(x, y, x + w, y + h, r, r, p);
            if (b == null) return;
            BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float k = Math.max(w / b.getWidth(), h / b.getHeight());
            m.setScale(k, k);
            m.postTranslate(x + (w - b.getWidth() * k) / 2, y + (h - b.getHeight() * k) / 2);
            sh.setLocalMatrix(m);
            p.setColor(WHITE);
            p.setShader(sh);
            p.setAlpha((int) (255 * a));
            c.drawRoundRect(x, y, x + w, y + h, r, r, p);
            p.setShader(null);
            p.setAlpha(255);
        }

        /** The small line and the big one every page opens with. */
        float head(Canvas c, float s, String kick, String title) {
            float a = ease(s, 0, 0.6f), y = 250;
            if (!kick.isEmpty()) y = text(c, kick, 80, y + 40 * (1 - a), 920, 44, SOFT, true, 0, 2, a) + 14;
            a = ease(s, 0.15f, 0.7f);
            return text(c, title, 80, y + 60 * (1 - a), 920, 92, WHITE, true, 0, 3, a);
        }
    }

    Slide intro(String kick, String year, String title, String sub, List<Bitmap> pics) {
        return new Slide(kick + " " + year + " " + title) {
            @Override void draw(Canvas c, float s) {
                // a wall of covers going by, tilted
                if (!pics.isEmpty()) {
                    c.save();
                    c.rotate(-12, 540, 600);
                    for (int col = 0; col < 5; col++) for (int row = -1; row < 6; row++) {
                        float y = row * 380 - 300 + (col % 2 == 0 ? 1 : -1) * (s % 60) * 14 % 380;
                        img(c, pics.get(Math.floorMod(col * 3 + row * 5, pics.size())), col * 260 - 100, y, 240, 360, 22, 0.9f * ease(s, col * 0.1f, 0.8f));
                    }
                    c.restore();
                }
                p.setShader(new LinearGradient(0, 500, 0, 1250, from & 0xFFFFFF, to, Shader.TileMode.CLAMP));
                c.drawRect(-2000, 500, 3000, 1250, p);
                p.setShader(null);
                p.setColor(to);
                c.drawRect(-2000, 1249, 3000, 4000, p);
                float a = ease(s, 0.3f, 0.8f);
                text(c, kick, 80, 1050, 920, 60, SOFT, true, 0, 1, a);
                c.save();
                c.scale(0.7f + 0.3f * a, 0.7f + 0.3f * a, 80, 1250);
                text(c, year, 70, 1090, 960, 350, WHITE, true, 0, 1, a);
                c.restore();
                float y = text(c, title, 80, 1450, 920, 84, WHITE, true, 0, 2, ease(s, 0.6f, 0.7f));
                text(c, sub, 80, y + 16, 920, 42, SOFT, false, 0, 2, ease(s, 0.9f, 0.7f));
            }
        };
    }

    Slide big(String kick, int n, String unit, String sub, List<Bitmap> pics) {
        return new Slide(kick + " " + n + " " + unit + ". " + sub) {
            @Override void draw(Canvas c, float s) {
                float a = ease(s, 0, 0.6f);
                text(c, kick, 80, 270 + 40 * (1 - a), 920, 62, WHITE, true, 0, 2, a);
                text(c, String.valueOf(Math.round(n * ease(s, 0.3f, 1.6f))), 70, 420, 940, 430, WHITE, true, 0, 1, ease(s, 0.3f, 0.4f));
                float y = text(c, unit, 80, 900, 920, 80, WHITE, true, 0, 2, ease(s, 0.9f, 0.6f));
                text(c, sub, 80, y + 20, 920, 44, SOFT, false, 0, 3, ease(s, 1.2f, 0.6f));
                int k = Math.min(5, pics.size());
                for (int i = 0; i < k; i++) {
                    float u = ease(s, 1.2f + i * 0.13f, 0.8f), w = 290, x = k == 1 ? 395 : 80 + (920 - w) * i / (k - 1);
                    c.save();
                    c.rotate((i - (k - 1) / 2f) * 3, x + w / 2, 2200);
                    img(c, pics.get(i), x, 1270 + 700 * (1 - u) + (float) Math.sin(s * 1.6 + i) * 8, w, 420, 24, u);
                    c.restore();
                }
            }
        };
    }

    Slide columns(String kick, String title, String sub, int[] v, String[] labels) {
        return new Slide(kick + ". " + title + ". " + sub) {
            @Override void draw(Canvas c, float s) {
                float y = head(c, s, kick, title);
                text(c, sub, 80, y + 24, 920, 44, SOFT, false, 0, 3, ease(s, 0.5f, 0.6f));
                int max = 1;
                for (int x : v) max = Math.max(max, x);
                float cell = 920f / v.length, w = Math.min(cell * 0.66f, 120), base = 1580;
                for (int i = 0; i < v.length; i++) {
                    float g = ease(s, 0.6f + i * 0.07f, 0.8f), h = v[i] == 0 ? 10 : Math.max(24, 620f * v[i] / max * g), x = 80 + cell * (i + 0.5f);
                    p.setColor(v[i] == max ? WHITE : 0x66FFFFFF);
                    c.drawRoundRect(x - w / 2, base - h, x + w / 2, base, 14, 14, p);
                    if (v[i] > 0) text(c, String.valueOf(v[i]), x - cell / 2, base - h - 54, cell, 38, WHITE, true, 1, 1, g);
                    text(c, labels[i], x - cell / 2 - 10, base + 20, cell + 20, 36, v[i] == max ? WHITE : SOFT, v[i] == max, 1, 1, 1);
                }
            }
        };
    }

    Slide rank(String kick, String title, List<Map.Entry<String, Integer>> l, String unit) {
        StringBuilder b = new StringBuilder(kick + ". " + title);
        for (Map.Entry<String, Integer> e : l) b.append(". ").append(e.getKey()).append(": ").append(e.getValue());
        return new Slide(b.toString()) {
            @Override void draw(Canvas c, float s) {
                float y = Math.max(620, head(c, s, kick, title) + 80), step = Math.min(210, (1660 - y) / l.size());
                int max = l.get(0).getValue();
                for (int i = 0; i < l.size(); i++) {
                    float g = ease(s, 0.5f + i * 0.15f, 0.9f);
                    Map.Entry<String, Integer> e = l.get(i);
                    text(c, e.getKey(), 80, y, 700, i == 0 ? 62 : 48, WHITE, true, 0, 1, g);
                    text(c, Math.round(e.getValue() * g) + (i == 0 ? " " + unit : ""), 700, y + (i == 0 ? 12 : 4), 300, i == 0 ? 48 : 44, WHITE, true, 2, 1, g);
                    float top = y + step * 0.48f, h = i == 0 ? 40 : 28;
                    p.setColor(0x33FFFFFF);
                    c.drawRoundRect(80, top, 1000, top + h, h / 2, h / 2, p);
                    p.setColor(i == 0 ? WHITE : 0xB3FFFFFF);
                    c.drawRoundRect(80, top, 80 + Math.max(h, 920f * e.getValue() / max * g), top + h, h / 2, h / 2, p);
                    y += step;
                }
            }
        };
    }

    Slide hero(String kick, String name, String sub, Bitmap pic) {
        return new Slide(kick + ": " + name + ". " + sub) {
            @Override void draw(Canvas c, float s) {
                float a = ease(s, 0, 0.6f);
                text(c, kick, 80, 250 + 40 * (1 - a), 920, 70, WHITE, true, 1, 2, a);
                float u = ease(s, 0.3f, 0.9f), w = 600, h = 860, x = 240, y = 460 + 300 * (1 - u);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(5);
                for (int i = 4; i > 0; i--) { float d = i * (34 + 8 * (float) Math.sin(s * 1.5)) * ease(s, 0.8f, 1f); p.setColor(fade(0x80FFFFFF, u * (1 - i / 5f))); c.drawRoundRect(x - d, y - d, x + w + d, y + h + d, 34 + d, 34 + d, p); }
                p.setStyle(Paint.Style.FILL);
                img(c, pic, x, y, w, h, 34, u);
                float end = text(c, name, 80, 1420, 920, 78, WHITE, true, 1, 2, ease(s, 0.8f, 0.6f));
                text(c, sub, 80, end + 16, 920, 44, SOFT, false, 1, 2, ease(s, 1.1f, 0.6f));
            }
        };
    }

    Slide top(String kick, String title, List<String> names, List<String> subs, List<Bitmap> pics) {
        return new Slide(kick + ". " + title + ": " + String.join(", ", names)) {
            @Override void draw(Canvas c, float s) {
                float y = Math.max(500, head(c, s, kick, title) + 60), step = Math.min(names.size() < 4 ? 360 : 236, (1680 - y) / names.size());
                for (int i = 0; i < names.size(); i++) {
                    float g = ease(s, 0.4f + i * 0.16f, 0.7f), x = 80 + 300 * (1 - g), h = step - 26, w = h * 0.7f;
                    text(c, String.valueOf(i + 1), x, y + h / 2 - 56, 90, 96, WHITE, true, 0, 1, g);
                    img(c, pics.get(i), x + 110, y, w, h, 16, g);
                    float tx = x + 110 + w + 34, end = text(c, names.get(i), tx, y + h / 2 - 62, 1000 - tx + 300 * (1 - g), 50, WHITE, true, 0, 2, g);
                    text(c, subs.get(i), tx, end + 6, 400, 40, SOFT, true, 0, 1, g);
                    y += step;
                }
            }
        };
    }

    Slide type(String kick, String name, String sub) {
        return new Slide(kick + " " + name + ". " + sub) {
            @Override void draw(Canvas c, float s) {
                float a = ease(s, 0, 0.6f), u = ease(s, 0.4f, 1f);
                text(c, kick, 80, 270 + 40 * (1 - a), 920, 62, WHITE, true, 1, 2, a);
                // a slow spinning star
                c.save();
                c.rotate(s % 60 * 9, 540, 900);
                c.scale(u, u, 540, 900);
                Path q = new Path();
                for (int i = 0; i < 48; i++) { double an = i * Math.PI / 24; float r = i % 2 == 0 ? 470 : 400; if (i == 0) q.moveTo((float) (540 + r * Math.cos(an)), (float) (900 + r * Math.sin(an))); else q.lineTo((float) (540 + r * Math.cos(an)), (float) (900 + r * Math.sin(an))); }
                q.close();
                p.setColor(WHITE);
                c.drawPath(q, p);
                c.restore();
                t.setTypeface(strong);
                text(c, name, 210, name.indexOf(' ') < 0 ? 840 : 790, 660, 118, fade(to | 0xFF000000, u), true, 1, 2, 1);
                text(c, sub, 100, 1450, 880, 50, WHITE, false, 1, 4, ease(s, 1, 0.7f));
            }
        };
    }

    /** The one everybody shares: all of it in one page. */
    Slide summary(String title, List<Bitmap> pics, String[][] facts, String aName, List<String> a, String bName, List<String> b) {
        StringBuilder say = new StringBuilder(title);
        for (String[] f : facts) say.append(". ").append(f[0]).append(' ').append(f[1]);
        return new Slide(say.toString()) {
            @Override void draw(Canvas c, float s) {
                float g = ease(s, 0, 0.7f), y = 250;
                int k = Math.min(3, pics.size());
                for (int i = 0; i < k; i++) { float u = ease(s, i * 0.12f, 0.7f); img(c, pics.get(i), 80 + i * 313, y + 120 * (1 - u), 293, 410, 24, u); }
                if (k > 0) y += 460;
                y = text(c, title, 80, y, 920, 84, WHITE, true, 0, 2, g) + 40;
                float cell = 920f / facts.length;
                for (int i = 0; i < facts.length; i++) {
                    text(c, facts[i][0], 80 + cell * i, y, cell - 20, 92, WHITE, true, 0, 1, ease(s, 0.3f + i * 0.1f, 0.6f));
                    text(c, facts[i][1], 80 + cell * i, y + 112, cell - 20, 36, SOFT, false, 0, 1, ease(s, 0.3f + i * 0.1f, 0.6f));
                }
                y += 200;
                p.setColor(0x40FFFFFF);
                c.drawRect(80, y, 80 + 920 * g, y + 3, p);
                list(c, s, aName, a, 80, y + 40, b.isEmpty() ? 920 : 440);
                list(c, s, bName, b, a.isEmpty() ? 80 : 560, y + 40, a.isEmpty() ? 920 : 440);
            }

            void list(Canvas c, float s, String name, List<String> l, float x, float y, float w) {
                if (l.isEmpty()) return;
                text(c, name, x, y, w, 36, SOFT, false, 0, 1, ease(s, 0.6f, 0.6f));
                y += 62;
                for (int i = 0; i < l.size(); i++) { text(c, (i + 1) + "  " + l.get(i), x, y, w, 42, WHITE, true, 0, 1, ease(s, 0.7f + i * 0.08f, 0.5f)); y += 70; }
            }
        };
    }

    /** Colours and shape by turns. */
    static void dress(List<Slide> l, int[][] colors) { for (int i = 0; i < l.size(); i++) { Slide s = l.get(i); s.from = colors[i % colors.length][0]; s.to = colors[i % colors.length][1]; s.shape = i; } }

    static List<Map.Entry<String, Integer>> most(Map<String, Integer> m, int n) {
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> b.getValue() - a.getValue());
        return l.subList(0, Math.min(n, l.size()));
    }

    static List<String> keys(List<Map.Entry<String, Integer>> l) { List<String> o = new ArrayList<>(); for (Map.Entry<String, Integer> e : l) o.add(e.getKey()); return o; }

    static int peak(int[] v) { int k = 0; for (int i = 1; i < v.length; i++) if (v[i] > v[k]) k = i; return k; }

    static final String[] MONTH = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"}, INITIAL = L.en ? new String[]{"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"} : new String[]{"E", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};

    /** In January people still want last year's. */
    static int year() { java.time.LocalDate d = java.time.LocalDate.now(); return d.getMonthValue() == 1 ? d.getYear() - 1 : d.getYear(); }
}
