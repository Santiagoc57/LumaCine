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
    /** What goes over a photo or inside its dark chips: the same in light and dark. */
    static final int WHITE = 0xFFF4F4F5, HAZE = 0xFFD4D4D8, GREEN = 0xFF22C55E, YELLOW = 0xFFFACC15, PICKED = 0xFF166534;
    /** The palette in use. LINE: hairlines · HOLE: where a picture will be · BOX: neutral fill · TINT: soft green fill · BAND: behind one section in two · LIFT: a card over that band · EDGE: thin borders · WELL: inside of outlined boxes · INK: on top of LIVE. */
    static int BG, FG, SOFT, DIM, GREY, GHOST, CARD, PANEL, LIVE, INK, LINE, HOLE, BOX, TINT, EDGE, WELL, GOLD, BAD, GOOD, BAND, LIFT;
    static boolean light;
    /** Goes up every time the palette changes: the screens drawn before know they're old. */
    static int painted = -1;
    static final String[][] THEMES = {{"dark", "Oscuro"}, {"light", "Claro"}, {"auto", "Como el teléfono"}};

    static { paint(false); }

    static boolean wantsLight(Context c) {
        String t = Store.s(c, "theme", "dark");
        return t.equals("light") || t.equals("auto") && (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    static void paint(boolean l) {
        if (painted >= 0 && l == light) return;
        light = l;
        painted++;
        BG = l ? 0xFFF5F5F7 : 0xFF050506;
        FG = l ? 0xFF18181B : 0xFFF4F4F5;
        SOFT = l ? 0xFF3F3F46 : 0xFFD4D4D8;
        DIM = l ? 0xFF63636B : 0xFFA1A1AA;
        GREY = l ? 0xFF6B6B74 : 0xFF71717A;
        GHOST = l ? 0xFFA1A1AA : 0xFF52525B;
        CARD = l ? 0xFFFFFFFF : 0xFF141417;
        PANEL = l ? 0xFFFFFFFF : 0xFF1E1E22;
        LIVE = l ? 0xFF15803D : 0xFF22C55E;
        INK = l ? 0xFFFFFFFF : 0xFF052E16;
        LINE = l ? 0xFFE4E4E7 : 0xFF27272A;
        HOLE = l ? 0xFFD6D6DC : 0xFF1E1E21;
        BAND = l ? 0xFFE8E8EC : 0xFF101012;
        LIFT = l ? 0xFFFFFFFF : 0xFF1A1A1D;
        BOX = l ? 0xFFE8E8EC : 0xFF2A2A2F;
        TINT = l ? 0xFFDCFCE7 : 0xFF14532D;
        EDGE = l ? 0x1F000000 : 0x24FFFFFF;
        WELL = l ? 0xFFFFFFFF : 0xFF111114;
        GOLD = l ? 0xFFA16207 : 0xFFFACC15;
        BAD = l ? 0xFFB91C1C : 0xFFFCA5A5;
        GOOD = l ? 0xFF15803D : 0xFF4ADE80;
    }

    /** Tells the phone too (its flash while the app opens is of the same colour). */
    static void tell(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        String t = Store.s(c, "theme", "dark");
        if (t.equals(Store.s(c, "theme_told"))) return;
        Store.put(c, "theme_told", t);
        c.getSystemService(android.app.UiModeManager.class).setApplicationNightMode(t.equals("light") ? android.app.UiModeManager.MODE_NIGHT_NO : t.equals("auto") ? android.app.UiModeManager.MODE_NIGHT_AUTO : android.app.UiModeManager.MODE_NIGHT_YES);
    }

    static int alert() { return R.style.Alert; }

    static int plain() { return R.style.Plain; }

    /** Threads of a screen. What arrives after it closed (or was drawn again in the other theme) is dropped instead of bringing the app down. */
    static ExecutorService pool(int n) { return new java.util.concurrent.ThreadPoolExecutor(n, n, 0, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(), new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy()); }

    /** Text over a photo. */
    static TextView over(TextView t) { t.setTextColor(WHITE); return t; }

    static int dp(Context c, float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()); }

    /** Every letter of the app goes through here: 15 % smaller than what's written, never under 12 (what was already small stays). */
    static float sp(float s) { return s <= 12 ? s : Math.max(12, s * .85f); }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp(sp));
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
        t.setTextSize(10);
        t.setMaxLines(1);
        int fg = 0xFF000000, bg;
        String s;
        switch (kind) {
            case "mine": s = "★"; bg = 0x00000000; fg = LIVE; t.setTextSize(18); t.setPadding(0, 0, 0, 0); break;
            case "tmdb": s = "TMDB"; bg = 0xFF0D253F; fg = 0xFF90CEA1; break;
            case "imdb": s = "IMDb"; bg = 0xFFF5C518; break;
            case "rt": {
                // drawn, not an emoji: the emoji is taller than its line and came out cut
                android.graphics.drawable.Drawable d = c.getDrawable(R.drawable.ic_rt);
                d.setBounds(0, 0, dp(c, 24), dp(c, 24));
                t.setCompoundDrawables(d, null, null, null);
                t.setPadding(0, 0, 0, 0);
                return t;
            }
            case "meta": case "fa": {
                // logo-style icon instead of letters: Metacritic dial coloured by score, FilmAffinity film reel in its blue
                int v = 0;
                try { v = Integer.parseInt(value.replace(",", "").replace(".", "")); } catch (Exception ignored) { }
                boolean meta = kind.equals("meta");
                int col = meta ? (v >= 61 ? 0xFF66CC33 : v >= 40 ? 0xFFFFCC33 : v > 0 ? 0xFFFF5252 : 0xFF71717A) : 0xFF3B82F6;
                android.graphics.drawable.Drawable d = c.getDrawable(meta ? R.drawable.ic_meta : R.drawable.ic_fa).mutate();
                d.setTint(col);
                d.setBounds(0, 0, dp(c, 24), dp(c, 24));
                t.setCompoundDrawables(d, null, null, null);
                t.setText("");
                t.setPadding(0, 0, 0, 0);
                return t;
            }
            default: s = "FA"; bg = 0xFF2E5D9F; fg = 0xFFFFFFFF; break;
        }
        t.setText(s);
        t.setTextColor(fg);
        t.setBackground(round(bg, dp(c, 5)));
        t.setPadding(dp(c, 4), dp(c, 2), dp(c, 4), dp(c, 2));
        return t;
    }

    /** A column: badge on top, value below. */
    static LinearLayout rating(Context c, String kind, String value) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView b = badge(c, kind, value);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(c, 26));
        bl.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(b, bl);
        TextView v = bold(c, value, 15);
        v.setGravity(Gravity.CENTER);
        v.setMaxLines(1);
        v.setPadding(0, dp(c, 6), 0, 0);
        if (kind.equals("mine") && !value.equals("—")) v.setTextColor(LIVE);
        col.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return col;
    }

    /** The poster just tapped: the detail grows out of it. */
    static View lastTap;

    /** Grey box that breathes while its image loads. */
    static android.animation.ObjectAnimator pulse(View v) {
        android.animation.ObjectAnimator an = android.animation.ObjectAnimator.ofFloat(v, "alpha", 1f, 0.45f);
        an.setDuration(700);
        an.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        an.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        an.start();
        return an;
    }

    static void loaded(ImageView iv, android.animation.ObjectAnimator an, Bitmap bm) {
        an.cancel();
        iv.setAlpha(1f);
        if (bm != null) { iv.setImageBitmap(bm); iv.setAlpha(0f); iv.animate().alpha(1f).setDuration(180).start(); }
    }

    /** Pull down at the top of a scroll view to refresh. */
    static void pullToRefresh(Activity a, android.widget.ScrollView sv, Runnable go) {
        final float[] start = {-1};
        sv.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: start[0] = sv.getScrollY() == 0 ? e.getRawY() : -1; break;
                case android.view.MotionEvent.ACTION_MOVE: if (sv.getScrollY() > 0) start[0] = -1; break;
                case android.view.MotionEvent.ACTION_UP:
                    if (start[0] >= 0 && e.getRawY() - start[0] > dp(a, 140)) {
                        android.widget.Toast.makeText(a, App.online(a) ? "Actualizando…" : "Sin conexión: mostrando lo guardado", android.widget.Toast.LENGTH_SHORT).show();
                        go.run();
                    }
                    start[0] = -1;
                    break;
            }
            return false;
        });
    }

    /** The row or grid the last opened title came from: swiping in the detail moves through it. */
    static List<JSONObject> ctx;

    static void open(Activity a, JSONObject it) {
        Intent i = new Intent(a, MainActivity.class).putExtra("item", it.toString()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        View from = lastTap;
        lastTap = null;
        Hero.next = a instanceof MainActivity ? null : Hero.of(from, Store.key(it));
        a.startActivity(i);
        if (Hero.next != null) a.overridePendingTransition(0, 0);
    }

    /** Same slightly lighter panel behind every dialog. */
    static void panel(Context c, android.app.Dialog d) {
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(round(PANEL, dp(c, 24)), dp(c, 16)));
    }

    /** Round glass button, the size of the back arrow in the detail. Over a photo, see glass(). */
    static ImageView glassBtn(Context c, int res, String desc, View.OnClickListener l) {
        ImageView b = new ImageView(c);
        b.setImageResource(res);
        b.setColorFilter(light ? FG : WHITE);
        if (light) b.setBackground(outline(c, 18)); else b.setBackgroundResource(R.drawable.glass);
        int p = dp(c, 8);
        b.setPadding(p, p, p, p);
        b.setContentDescription(desc);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36));
        lp.leftMargin = dp(c, 8);
        b.setLayoutParams(lp);
        return b;
    }

    /** Horizontal row of posters with title and score; tap opens the detail. */
    static HorizontalScrollView posterRow(Activity a, ExecutorService imgs, Handler h, List<JSONObject> items, int widthDp, Consumer<JSONObject> click) {
        HorizontalScrollView sv = new HorizontalScrollView(a);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        row.setPadding(dp(a, 16), 0, dp(a, 6), 0);
        sv.addView(row);
        int w = dp(a, widthDp);
        Consumer<JSONObject> withCtx = it -> { ctx = items; click.accept(it); };
        for (JSONObject it : items) {
            LinearLayout col = tile(a, imgs, h, it, w, withCtx);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
            lp.rightMargin = dp(a, 10);
            row.addView(col, lp);
        }
        return sv;
    }

    /** Your ratings by "type:id", filled in the background from TMDB. */
    static final java.util.Map<String, Double> MINE = new java.util.concurrent.ConcurrentHashMap<>();

    /** Titles in your TMDB watchlist: they get the red eye everywhere, like the ones in your lists. */
    static final java.util.Set<String> WATCH = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /** Your TMDB favourites. */
    static final java.util.Set<String> FAVS = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /** What you've already seen (marked here, rated, or in your «vistas» lists): a small check on the poster. */
    static final java.util.Set<String> SEEN = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /** The eye: in your watchlist, or in your lists and not seen yet. */
    static boolean pending(Context c, JSONObject it) { return seen(it) ? again(c, it) : WATCH.contains(Store.key(it)) || Store.find(c, Store.key(it)) != null; }

    /** Seen, but you put it in the watchlist afterwards, on purpose, to see it again. */
    static boolean again(Context c, JSONObject it) { return WATCH.contains(Store.key(it)) && ("," + Store.s(c, "rewatch") + ",").contains("," + Store.key(it) + ","); }

    static boolean seen(JSONObject it) { String k = Store.key(it); return SEEN.contains(k) || MINE.containsKey(k) || it.optDouble("mine", 0) > 0; }

    /** Last known ratings and watchlist, so the marks show at once when the app opens. */
    static void loadSaved(Context c) {
        try {
            JSONObject m = new JSONObject(Store.s(c, "cache_mine", "{}"));
            for (java.util.Iterator<String> k = m.keys(); k.hasNext(); ) { String x = k.next(); MINE.put(x, m.optDouble(x)); }
            for (String x : Store.s(c, "cache_watch").split(",")) if (!x.isEmpty()) WATCH.add(x);
            for (String x : Store.s(c, "cache_favs").split(",")) if (!x.isEmpty()) FAVS.add(x);
            for (String p : new String[]{"cache_seen", "seen"}) for (String x : Store.s(c, p).split(",")) if (!x.isEmpty()) SEEN.add(x);
        } catch (Exception ignored) { }
    }

    /** Marks again (score, your score, eye) every poster on screen, after ratings/watchlist arrive. */
    /** The screen in front redraws its marks here as soon as something is added, removed or marked as seen, from anywhere. */
    static volatile Runnable live;
    static volatile int changes;

    static void touched() {
        changes++;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> { Runnable r = live; if (r != null) r.run(); });
    }

    static void redecorate(View v) {
        if (v instanceof android.widget.FrameLayout && v.getTag() instanceof JSONObject) {
            android.widget.FrameLayout fr = (android.widget.FrameLayout) v;
            for (int i = fr.getChildCount() - 1; i >= 0; i--) if ("deco".equals(fr.getChildAt(i).getTag())) fr.removeViewAt(i);
            decorate(v.getContext(), fr, (JSONObject) v.getTag());
            return;
        }
        if (v instanceof LinearLayout && v.getTag() instanceof JSONObject && ((LinearLayout) v).getChildCount() > 0 && ((LinearLayout) v).getChildAt(0) instanceof android.widget.FrameLayout) {
            android.widget.FrameLayout fr = (android.widget.FrameLayout) ((LinearLayout) v).getChildAt(0);
            for (int i = fr.getChildCount() - 1; i >= 0; i--) if ("deco".equals(fr.getChildAt(i).getTag())) fr.removeViewAt(i);
            decorate(v.getContext(), fr, (JSONObject) v.getTag());
            return;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) redecorate(g.getChildAt(i));
        }
    }

    static void loadMine(Context context) {
        Context c = Profiles.capture(context);
        if (!Profiles.current(c)) return;
        try { for (JSONObject x : Tmdb.rated(c)) {
            if (!Profiles.current(c)) return;
            MINE.put(Store.key(x), x.optDouble("mine"));
        } } catch (Exception ignored) { }
        try {
            java.util.Set<String> now = new java.util.HashSet<>();
            for (JSONObject x : Tmdb.account(c, "watchlist")) now.add(Store.key(x));
            // what was taken out in Cinematics leaves here too (nothing came: no connection, keep what we knew)
            if (!Profiles.current(c)) return;
            if (!now.isEmpty()) { WATCH.retainAll(now); WATCH.addAll(now); }
        } catch (Exception ignored) { }
        try {
            java.util.Set<String> now = new java.util.HashSet<>();
            for (JSONObject x : Tmdb.account(c, "favorite")) now.add(Store.key(x));
            if (!Profiles.current(c)) return;
            if (!now.isEmpty()) { FAVS.retainAll(now); FAVS.addAll(now); }
            Store.put(c, "cache_favs", android.text.TextUtils.join(",", FAVS));
        } catch (Exception ignored) { }
        // the «vistas» lists are long: read again twice a day at most
        try {
            if (System.currentTimeMillis() - Long.parseLong(Store.s(c, "seen_at", "0")) > 12 * 3600_000L) {
                Store.put(c, "seen_at", String.valueOf(System.currentTimeMillis()));
                for (String type : new String[]{"movie", "tv"}) {
                    String id = Tmdb.seenList(c, type);
                    if (!id.isEmpty()) for (JSONObject x : Tmdb.listAll(c, id)) { if (!Profiles.current(c)) return; SEEN.add(Store.key(x)); }
                }
                Store.put(c, "cache_seen", android.text.TextUtils.join(",", SEEN));
            }
        } catch (Exception ignored) { }
        try {
            Store.put(c, "cache_mine", new JSONObject(new java.util.HashMap<>(MINE)).toString());
            Store.put(c, "cache_watch", android.text.TextUtils.join(",", WATCH));
        } catch (Exception ignored) { }
    }

    static String num(double v) { return String.format(Locale.ROOT, "%.1f", v).replace(".0", ""); }

    /** Poster corners: TMDB score in green on the left, your score in yellow on the right, an eye if it's in your lists. */
    static void decorate(Context a, android.widget.FrameLayout fr, JSONObject it) {
        if ("person".equals(it.optString("type"))) return;
        double tv = it.optDouble("tmdbVote", 0);
        Double mine = it.has("mine") ? Double.valueOf(it.optDouble("mine")) : MINE.get(Store.key(it));
        if (Ratings.hasVote(it)) { View c1 = chip(a, num(tv), GREEN); c1.setContentDescription("TMDB " + num(tv) + "/10"); c1.setTag("deco"); fr.addView(c1, corner(a, Gravity.TOP | Gravity.LEFT)); }
        if (mine != null && mine > 0) { View c2 = chip(a, "★ " + num(mine), YELLOW); c2.setTag("deco"); fr.addView(c2, corner(a, Gravity.TOP | Gravity.RIGHT)); }
        if (pending(a, it)) {
            ImageView eye = new ImageView(a);
            eye.setTag("deco");
            eye.setImageResource(R.drawable.ic_eye_red);
            eye.setBackground(round(0xCC050506, dp(a, 12)));
            int p = dp(a, 4);
            eye.setPadding(p, p, p, p);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(a, 24), dp(a, 24), Gravity.BOTTOM | Gravity.RIGHT);
            lp.setMargins(0, 0, dp(a, 6), dp(a, 6));
            fr.addView(eye, lp);
        }
        if (seen(it)) {
            ImageView ok = new ImageView(a);
            ok.setTag("deco");
            ok.setImageResource(R.drawable.ic_check);
            ok.setColorFilter(INK);
            ok.setContentDescription("Ya vista");
            ok.setBackground(round(LIVE, dp(a, 11)));
            int p = dp(a, 4);
            ok.setPadding(p, p, p, p);
            // where the eye was; only if you want to see it again do both show
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(a, 22), dp(a, 22), Gravity.BOTTOM | (pending(a, it) ? Gravity.LEFT : Gravity.RIGHT));
            lp.setMargins(dp(a, 6), 0, dp(a, 6), dp(a, 6));
            fr.addView(ok, lp);
        }
        JSONObject on = it.optBoolean("onplat") ? Logos.of(a, it) : null;
        if (on == null || on.optString("l").isEmpty()) return;
        // the platform's logo, in the first corner with room
        boolean eye = pending(a, it) || seen(it), me = mine != null && mine > 0;
        int at = !eye ? Gravity.BOTTOM | Gravity.RIGHT : !me ? Gravity.TOP | Gravity.RIGHT : !seen(it) || !pending(a, it) ? Gravity.BOTTOM | Gravity.LEFT : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        ImageView lg = new ImageView(a);
        lg.setTag("deco");
        lg.setContentDescription("En " + on.optString("n"));
        lg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        lg.setBackground(round(CARD, dp(a, 6)));
        lg.setClipToOutline(true);
        android.widget.FrameLayout.LayoutParams ll = new android.widget.FrameLayout.LayoutParams(dp(a, 24), dp(a, 24), at);
        ll.setMargins(dp(a, 6), dp(a, 6), dp(a, 6), dp(a, 6));
        fr.addView(lg, ll);
        Logos.into(a, lg, on.optString("l"), dp(a, 24));
    }

    static TextView chip(Context a, String s, int color) {
        TextView sc = text(a, s, 11, color);
        sc.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        sc.setBackground(round(0xCC050506, dp(a, 6)));
        sc.setPadding(dp(a, 6), dp(a, 2), dp(a, 6), dp(a, 2));
        return sc;
    }

    static android.widget.FrameLayout.LayoutParams corner(Context a, int g) {
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-2, -2, g);
        lp.setMargins(dp(a, 6), dp(a, 6), dp(a, 6), 0);
        return lp;
    }

    /** One poster tile (used by rows and grids); people show as a round photo. */
    static LinearLayout tile(Activity a, ExecutorService imgs, Handler h, JSONObject it, int w, Consumer<JSONObject> click) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setTag(it);
        boolean person = "person".equals(it.optString("type"));
        android.widget.FrameLayout fr = new android.widget.FrameLayout(a);
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(person ? null : round(HOLE, dp(a, 8)));
        if (person) iv.setBackgroundResource(R.drawable.circle_bg);
        iv.setClipToOutline(true);
        int pw = person ? w * 7 / 10 : w;
        android.widget.FrameLayout.LayoutParams ilp = new android.widget.FrameLayout.LayoutParams(pw, person ? pw : w * 3 / 2);
        if (person) { ilp.gravity = Gravity.CENTER_HORIZONTAL; fr.setPadding(0, dp(a, 8), 0, 0); }
        fr.addView(iv, ilp);
        decorate(a, fr, it);
        col.addView(fr);
        TextView t = text(a, it.optString("title"), w < dp(a, 90) ? 13 : 15, FG);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, dp(a, 8), 0, 0);
        if (person) t.setGravity(Gravity.CENTER);
        col.addView(t, new LinearLayout.LayoutParams(w, -2));
        TextView y = text(a, it.optString("year"), 13, DIM);
        y.setPadding(0, dp(a, 3), 0, 0);
        if (person) y.setGravity(Gravity.CENTER);
        col.addView(y, new LinearLayout.LayoutParams(w, -2));
        col.setOnClickListener(v -> { if (sel != null && sel.active()) sel.toggle(col, it); else { lastTap = fr; click.accept(it); } });
        Fx.tilt(col);
        if (!person) col.setOnLongClickListener(v -> { if (sel == null) return false; sel.toggle(col, it); return true; });
        String path = it.optString("poster");
        if (!path.isEmpty()) {
            android.animation.ObjectAnimator an = pulse(iv);
            imgs.submit(() -> { Bitmap bm = Img.get(a, path, person ? "w185" : w > 400 ? "w500" : "w342", w); h.post(() -> loaded(iv, an, bm)); });
        }
        return col;
    }

    static void go(Activity a, JSONObject it) {
        if ("person".equals(it.optString("type"))) a.startActivity(new Intent(a, PersonActivity.class).putExtra("id", it.optInt("id")));
        else open(a, it);
    }

    /** The multi-select bar of the current screen (long-press a poster). */
    static Selection sel;

    /** Bottom navigation, Android-style (replaces the side menu). */
    /** The same button when it goes over a photo: glass and white, always. */
    static ImageView glass(ImageView b) { b.setColorFilter(WHITE); b.setBackgroundResource(R.drawable.glass); return b; }

    static final String[][] NAV = {{"Inicio", "home"}, {"Mis listas", "lists"}, {"Perfil", "lib"}};

    static android.widget.FrameLayout withNav(Activity a, View content, String current) {
        android.widget.FrameLayout root = new android.widget.FrameLayout(a);
        root.setBackgroundColor(BG);
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(), content.getPaddingBottom() + dp(a, 80));
        if (content instanceof android.view.ViewGroup) ((android.view.ViewGroup) content).setClipToPadding(false);
        root.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -1));
        // soft fade so posters don't end abruptly behind the bar
        View fade = new View(a);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG & 0xFFFFFF, BG & 0xFFFFFF | 0xE6000000}));
        root.addView(fade, new android.widget.FrameLayout.LayoutParams(-1, dp(a, 80), Gravity.BOTTOM));
        LinearLayout bar = new LinearLayout(a);
        bar.setBackground(round(PANEL, dp(a, 28)));
        bar.setPadding(dp(a, 6), dp(a, 5), dp(a, 6), dp(a, 5));
        bar.setElevation(dp(a, 8));
        // with the keyboard up there's little room: the bar steps aside
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int see = b - t < a.getResources().getDisplayMetrics().heightPixels * 0.75f ? View.GONE : View.VISIBLE;
            if (bar.getVisibility() != see) root.post(() -> { bar.setVisibility(see); fade.setVisibility(see); });
        });
        java.util.List<View> labels = new java.util.ArrayList<>();
        int[] icons = {R.drawable.ic_home, R.drawable.ic_list, R.drawable.ic_person};
        for (int i : navOrder(a)) {
            final String id = NAV[i][1];
            boolean on = id.equals(current);
            LinearLayout b = new LinearLayout(a);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(a, 7), 0, dp(a, 7));
            if (on) b.setBackground(round(TINT, dp(a, 23)));
            ImageView ic = new ImageView(a);
            ic.setImageResource(icons[i]);
            ic.setColorFilter(on ? LIVE : SOFT);
            b.addView(ic, new LinearLayout.LayoutParams(dp(a, 22), dp(a, 22)));
            TextView lab = text(a, NAV[i][0], 11, on ? LIVE : SOFT);
            lab.setGravity(Gravity.CENTER);
            lab.setMaxLines(1);
            lab.setPadding(0, dp(a, 2), 0, 0);
            b.addView(lab, new LinearLayout.LayoutParams(-1, -2));
            labels.add(lab);
            b.setContentDescription(NAV[i][0]);
            b.setOnClickListener(v -> { if (on && content instanceof android.widget.ScrollView) ((android.widget.ScrollView) content).smoothScrollTo(0, 0); else nav(a, id); });
            b.setOnLongClickListener(v -> { moveNav(a, id); a.recreate(); return true; });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1);
            blp.setMargins(dp(a, 4), 0, dp(a, 4), 0);
            bar.addView(b, blp);
        }
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(a, 16), 0, dp(a, 16), dp(a, 14));
        root.addView(bar, lp);
        // out of the way while you type
        if (android.os.Build.VERSION.SDK_INT >= 30) content.setOnApplyWindowInsetsListener((v, in) -> {
            int vis = in.isVisible(android.view.WindowInsets.Type.ime()) ? View.GONE : View.VISIBLE;
            bar.setVisibility(vis);
            fade.setVisibility(vis);
            return v.onApplyWindowInsets(in);
        });
        // going down hides the names; going up (or being at the top) brings them back
        if (content instanceof android.widget.ScrollView) {
            int[] last = {0};
            boolean[] shown = {true};
            content.getViewTreeObserver().addOnScrollChangedListener(() -> {
                int y = content.getScrollY(), d = y - last[0];
                boolean want = y < dp(a, 24) || (Math.abs(d) < dp(a, 14) ? shown[0] : d < 0);
                if (Math.abs(d) >= dp(a, 14) || y < dp(a, 24)) last[0] = y;
                if (want == shown[0]) return;
                shown[0] = want;
                android.transition.TransitionManager.beginDelayedTransition(root, navMove(bar));
                for (View l : labels) l.setVisibility(want ? View.VISIBLE : View.GONE);
            });
        }
        return root;
    }

    private static android.transition.Transition navMove(View bar) {
        android.transition.AutoTransition t = new android.transition.AutoTransition();
        t.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
        t.setDuration(160);
        t.addTarget(bar);
        for (int i = 0; i < ((android.view.ViewGroup) bar).getChildCount(); i++) t.addTarget(((android.view.ViewGroup) bar).getChildAt(i));
        return t;
    }

    /** Bottom bar order (long-press an icon to move it one place left; also in «Personalizar el inicio»). */
    static int[] navOrder(Context c) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (String id : Store.s(c, "nav_order").split(",")) for (int i = 0; i < NAV.length; i++) if (NAV[i][1].equals(id) && !out.contains(i)) out.add(i);
        for (int i = 0; i < NAV.length; i++) if (!out.contains(i)) out.add(i);
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    static void moveNav(Context c, String id) {
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (int i : navOrder(c)) ids.add(NAV[i][1]);
        int k = ids.indexOf(id);
        java.util.Collections.swap(ids, k, k == 0 ? ids.size() - 1 : k - 1);
        Store.put(c, "nav_order", android.text.TextUtils.join(",", ids));
    }

    static void nav(Activity a, String id) {
        Intent i;
        switch (id) {
            case "movie": i = ListActivity.of(a, "Películas", "section", "/discover/movie?sort_by=popularity.desc&vote_count.gte=50", "movie").putExtra("nav", "movie"); break;
            case "tv": i = ListActivity.of(a, "Series", "section", "/discover/tv?sort_by=popularity.desc&vote_count.gte=50", "tv").putExtra("nav", "tv"); break;
            case "lib": i = new Intent(a, LibraryActivity.class); break;
            case "lists": i = new Intent(a, ListsActivity.class); break;
            default: i = new Intent(a, HomeActivity.class); break;
        }
        a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        a.overridePendingTransition(R.anim.tab_in, R.anim.tab_hold);
    }

    /** A very faint line between two blocks. */
    static View rule(Context c, int side) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 0.7f)));
        lp.setMargins(side, 0, side, 0);
        v.setLayoutParams(lp);
        return v;
    }

    /** Where a block begins: the line (child 0) and, below, its name and «Ver todo» (child 1). The same everywhere. */
    static LinearLayout section(Context c, String name, String all, Runnable go, int side) {
        LinearLayout box = new Bands.Head(c);
        // the change of grey separates; this only keeps the distance
        View line = rule(c, side);
        line.setBackground(null);
        ((LinearLayout.LayoutParams) line.getLayoutParams()).topMargin = dp(c, 20);
        box.addView(line);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(side, dp(c, 18), side, dp(c, 14));
        TextView t = text(c, name, 18, LIVE);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (all != null) {
            TextView a = bold(c, all, 16);
            a.setTextColor(LIVE);
            a.setPadding(dp(c, 12), 0, 0, 0);
            a.setOnClickListener(v -> go.run());
            row.addView(a);
        }
        box.addView(row);
        return box;
    }

    static View space(Context c, int dpH) { View v = new View(c); v.setMinimumHeight(dp(c, dpH)); return v; }

    /** Dialog with a green title and a small ✕ next to it to close. */
    static android.app.AlertDialog.Builder dialog(Activity a, String title) {
        final android.app.AlertDialog[] shown = new android.app.AlertDialog[1];
        LinearLayout head = new LinearLayout(a);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.setPadding(dp(a, 24), dp(a, 18), dp(a, 12), dp(a, 4));
        TextView t = bold(a, title, 20);
        t.setTextColor(LIVE);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.ic_close);
        x.setColorFilter(SOFT);
        int p = dp(a, 8);
        x.setPadding(p, p, p, p);
        x.setContentDescription("Cerrar");
        x.setOnClickListener(v -> { if (shown[0] != null) shown[0].dismiss(); });
        head.addView(x, new LinearLayout.LayoutParams(dp(a, 36), dp(a, 36)));
        return new android.app.AlertDialog.Builder(a, alert()) {
            @Override public android.app.AlertDialog show() { shown[0] = super.show(); panel(a, shown[0]); TextView m = shown[0].findViewById(android.R.id.message); if (m != null) m.setTextSize(sp(16)); return shown[0]; }
        }.setCustomTitle(head);
    }

    /** Outlined container like the reference: dark fill and a thin light border. */
    static android.graphics.drawable.GradientDrawable outline(Context c, int radiusDp) {
        android.graphics.drawable.GradientDrawable g = round(WELL, dp(c, radiusDp));
        g.setStroke(dp(c, 1), EDGE);
        return g;
    }

    /** Back arrow + title bar for secondary screens. */
    /** The same round «back» everywhere. */
    static ImageView back(Activity a) {
        ImageView b = glassBtn(a, R.drawable.ic_back, "Volver", v -> a.finish());
        ((LinearLayout.LayoutParams) b.getLayoutParams()).leftMargin = 0;
        return b;
    }

    /** The round white «+», floating over the bottom bar. */
    static ImageView plus(Activity a, android.widget.FrameLayout root, String desc, Runnable go) {
        ImageView f = new ImageView(a);
        f.setImageResource(R.drawable.ic_plus);
        f.setBackgroundResource(R.drawable.fab_main);
        int p = dp(a, 16);
        f.setPadding(p, p, p, p);
        f.setElevation(dp(a, 6));
        f.setContentDescription(desc);
        f.setOnClickListener(v -> go.run());
        new Fx.Plus(f, (android.widget.ScrollView) root.getChildAt(0));
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(a, 56), dp(a, 56), Gravity.BOTTOM | Gravity.RIGHT);
        lp.setMargins(0, 0, dp(a, 20), dp(a, 100));
        root.addView(f, lp);
        return f;
    }

    static LinearLayout backBar(Activity a, String title) {
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.addView(back(a));
        TextView t = bold(a, title, 22);
        t.setPadding(dp(a, 14), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return bar;
    }

    /** A titled group inside a settings screen; returns the rounded box to fill. */
    static LinearLayout card(Activity a, LinearLayout to, String title) {
        TextView t = mono(a, title);
        t.setPadding(dp(a, 4), dp(a, 24), 0, dp(a, 10));
        to.addView(t);
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, dp(a, 16)));
        c.setPadding(dp(a, 16), dp(a, 14), dp(a, 16), dp(a, 14));
        to.addView(c, new LinearLayout.LayoutParams(-1, -2));
        return c;
    }

    /** One setting on one line: its name, what it's set to in green, and a tap to change it. Returns the view with the value. */
    static TextView option(Activity a, LinearLayout to, String name, String value, Runnable go) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(a, 56));
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(0, dp(a, 8), dp(a, 10), dp(a, 8));
        t.addView(text(a, name, 15, FG));
        TextView v = text(a, value, 13, LIVE);
        v.setMaxLines(2);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
        t.addView(v);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView ch = new ImageView(a);
        ch.setImageResource(R.drawable.ic_chevron);
        row.addView(ch, new LinearLayout.LayoutParams(dp(a, 20), dp(a, 20)));
        row.setOnClickListener(x -> go.run());
        to.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    /** On or off, on one line. */
    static void toggle(Activity a, LinearLayout to, String name, String pref, boolean def) {
        android.widget.Switch s = new android.widget.Switch(a);
        s.setText(name);
        s.setTextSize(sp(15));
        s.setTextColor(FG);
        s.setMinHeight(dp(a, 52));
        s.setChecked(CineWidget.opt(a, pref, def));
        s.setOnCheckedChangeListener((x, on) -> Store.put(a, pref, on ? "1" : "0"));
        to.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Pick one of {value, name}: saved and closed with the tap. */
    static void choose(Activity a, String title, String[][] opts, String now, java.util.function.Consumer<String> then) {
        String[] names = new String[opts.length];
        int at = -1;
        for (int i = 0; i < opts.length; i++) { names[i] = opts[i][1]; if (opts[i][0].equals(now)) at = i; }
        dialog(a, title).setSingleChoiceItems(names, at, (d, w) -> { then.accept(opts[w][0]); d.dismiss(); }).show();
    }

    /** Opened from the search in Perfil: goes down to the option asked for and blinks it. */
    static void jump(Activity a) {
        String at = a.getIntent().getStringExtra("at");
        if (at == null) return;
        View root = a.findViewById(android.R.id.content);
        root.postDelayed(() -> {
            if (a.isDestroyed()) return;
            View v = byText(root, Pick.norm(at));
            if (v == null) return;
            android.view.ViewParent p = v.getParent();
            while (p != null && !(p instanceof android.widget.ScrollView)) p = p.getParent();
            if (p == null) return;
            android.widget.ScrollView sv = (android.widget.ScrollView) p;
            android.graphics.Rect r = new android.graphics.Rect();
            v.getDrawingRect(r);
            sv.offsetDescendantRectToMyCoords(v, r);
            sv.smoothScrollTo(0, Math.max(0, r.top - dp(a, 90)));
            android.animation.ObjectAnimator o = android.animation.ObjectAnimator.ofFloat(v, "alpha", 1f, 0.15f, 1f);
            o.setDuration(500);
            o.setRepeatCount(2);
            o.setStartDelay(250);
            o.start();
        }, 350);
    }

    private static View byText(View v, String at) {
        if (v instanceof TextView && Pick.norm(((TextView) v).getText().toString()).startsWith(at)) return v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
            View x = byText(((android.view.ViewGroup) v).getChildAt(i), at);
            if (x != null) return x;
        }
        return null;
    }
}
