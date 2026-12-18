package com.lumacontrol.cine;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.util.List;

/**
 * Home-screen widget. Normal size: poster + title + ratings. Stretched tall (≥330 dp): the full card with backdrop,
 * four ratings, platforms and synopsis. "Explorar" turns it into a 3×3 grid of the list with chips and search.
 */
public class CineWidget extends AppWidgetProvider {
    static final String OTHER = "cine.OTHER", EXPLORE = "cine.EXPLORE", BACK = "cine.BACK", CHIP = "cine.CHIP";
    static final int[] CELLS = {R.id.g0, R.id.g1, R.id.g2, R.id.g3, R.id.g4, R.id.g5, R.id.g6, R.id.g7, R.id.g8};
    static final int[] CHIP_IDS = {R.id.c_all, R.id.c_corta, R.id.c_intensa, R.id.c_docu, R.id.c_series};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (a == null) return;
        switch (a) {
            case OTHER: Store.put(c, "mode", "one"); widgetNext(c); refresh(c); break;
            case EXPLORE: Store.put(c, "mode", "grid"); Store.put(c, "shuffle", String.valueOf(System.nanoTime())); refresh(c); break;
            case BACK: Store.put(c, "mode", "one"); Store.put(c, "query", ""); refresh(c); break;
            case CHIP:
                Store.put(c, "chip", i.getStringExtra("chip") == null ? "" : i.getStringExtra("chip"));
                Store.put(c, "query", "");
                Store.put(c, "mode", "grid");
                Store.put(c, "shuffle", String.valueOf(System.nanoTime()));
                refresh(c);
                break;
        }
    }

    /** Widgets can't clip, so the poster itself gets round corners. */
    static Bitmap rounded(Bitmap b) {
        Bitmap out = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        p.setShader(new android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
        float r = b.getWidth() * 0.07f;
        cv.drawRoundRect(new android.graphics.RectF(0, 0, b.getWidth(), b.getHeight()), r, r, p);
        return out;
    }

    static void refresh(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> { try { render(app); } catch (Exception ignored) { } }).start();
    }

    /** What the main widget shows: from the source chosen in its options (all lists, one list or a filter). */
    static JSONObject widgetPick(Context c) {
        JSONObject pinned = null;
        try { if (!Store.s(c, "w_pinned_json").isEmpty()) pinned = new JSONObject(Store.s(c, "w_pinned_json")); } catch (Exception ignored) { }
        if (pinned != null && Store.s(c, "w_pinned").equals(Store.s(c, "w_current"))) return pinned;
        String src = Store.s(c, "w_source");
        if (src.isEmpty()) return Pick.tonight(c);
        JSONObject cur = Store.find(c, Store.s(c, "w_current"));
        if (cur != null && Pick.chip(cur, src)) return cur;
        return widgetNext(c);
    }

    static JSONObject widgetNext(Context c) {
        String src = Store.s(c, "w_source");
        if (src.isEmpty()) return Pick.next(c);
        java.util.List<JSONObject> l = new java.util.ArrayList<>();
        String now = Store.s(c, "w_current");
        for (JSONObject it : Store.list(c)) if (Pick.chip(it, src) && !Store.key(it).equals(now)) l.add(it);
        if (l.isEmpty()) return Store.find(c, now);
        JSONObject it = l.get(new java.util.Random().nextInt(l.size()));
        Store.put(c, "w_current", Store.key(it));
        Store.put(c, "w_current_json", it.toString());
        return it;
    }

    static boolean opt(Context c, String k, boolean def) { String v = Store.s(c, k); return v.isEmpty() ? def : v.equals("1"); }

    static synchronized void render(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] gridIds = m.getAppWidgetIds(new ComponentName(c, CineGridWidget.class));
        if (gridIds.length > 0) {
            RemoteViews g = Tmdb.connected(c) ? grid(c) : new RemoteViews(c.getPackageName(), R.layout.widget_empty);
            if (Tmdb.connected(c)) g.setViewVisibility(R.id.w_back, View.GONE);
            for (int id : gridIds) m.updateAppWidget(id, g);
        }
        int[] ids = m.getAppWidgetIds(new ComponentName(c, CineWidget.class));
        if (ids.length == 0) return;
        // new pick every 4 hours unless one is pinned
        long now = System.currentTimeMillis(), at = 0;
        try { at = Long.parseLong(Store.s(c, "w_rot", "0")); } catch (Exception ignored) { }
        if (now - at > 4 * 3600_000L) {
            Store.put(c, "w_rot", String.valueOf(now));
            if (at > 0) { Store.put(c, "w_pinned", ""); Store.put(c, "w_pinned_json", ""); if (Store.s(c, "w_source").isEmpty()) Pick.next(c); else widgetNext(c); }
        }
        JSONObject it = widgetPick(c);
        if (it != null) {
            try { Tmdb.details(c, it); } catch (Exception ignored) { }
            Ratings.fill(c, it, false);
            Store.saveItem(c, it);
        }
        RemoteViews small = null, full = null;
        for (int id : ids) {
            RemoteViews v;
            if (!Tmdb.connected(c) || it == null) {
                v = new RemoteViews(c.getPackageName(), R.layout.widget_empty);
                v.setOnClickPendingIntent(R.id.w_root, open(c, null, false));
            } else {
                boolean tall = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) >= 330;
                if (tall) { if (full == null) full = one(c, it, true); v = full; }
                else { if (small == null) small = one(c, it, false); v = small; }
            }
            m.updateAppWidget(id, v);
        }
    }

    static RemoteViews one(Context c, JSONObject it, boolean full) {
        RemoteViews v = new RemoteViews(c.getPackageName(), full ? R.layout.widget_full : R.layout.widget_one);
        String key = Store.key(it);
        Store.put(c, "w_shown_json", it.toString());
        String src = Store.s(c, "w_source");
        String srcName = "";
        for (String[] ch : Pick.chips(c)) if (ch[0].equals(src)) srcName = ch[1];
        v.setTextViewText(R.id.w_label, src.isEmpty() || srcName.isEmpty() ? Pick.label(it) : ("Esta noche · " + srcName).toUpperCase());
        v.setTextViewText(R.id.w_title, it.optString("title"));
        v.setTextViewText(R.id.w_meta, Pick.meta(it));
        if (full) {
            String bd = it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop");
            Bitmap b = Img.get(c, bd, "w780", 720);
            if (b != null) v.setImageViewBitmap(R.id.w_backdrop, b);
            v.setTextViewText(R.id.w_people, Pick.people(it));
            String[] r = Pick.rates(it);
            v.setTextViewText(R.id.r_imdb, r[0]);
            v.setTextViewText(R.id.r_rt, r[1]);
            v.setTextViewText(R.id.r_meta, r[2]);
            v.setTextViewText(R.id.r_fa, r[3]);
            v.setTextViewText(R.id.w_prov, Pick.providers(it));
            v.setTextViewText(R.id.w_over, it.optString("overview"));
            v.setOnClickPendingIntent(R.id.w_narrate, open(c, key, true));
            v.setOnClickPendingIntent(R.id.w_seen, openSeen(c, key));
            JSONObject d = it.optJSONObject("details");
            String tr = d == null ? "" : d.optString("trailer");
            v.setViewVisibility(R.id.w_trailer, tr.isEmpty() ? View.GONE : View.VISIBLE);
            if (!tr.isEmpty()) v.setOnClickPendingIntent(R.id.w_trailer, PendingIntent.getActivity(c, 6,
                    new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=" + tr)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            v.setOnClickPendingIntent(R.id.w_backdrop, open(c, key, false));
            v.setOnClickPendingIntent(R.id.w_explore, action(c, EXPLORE, null, 1));
        } else {
            String bd = it.optString("backdrop").isEmpty() ? it.optString("poster") : it.optString("backdrop");
            Bitmap b = Img.get(c, bd, "w780", 720);
            if (b != null) v.setImageViewBitmap(R.id.w_backdrop, b);
            String[] r = Pick.rates(it);
            double tv = it.optDouble("tmdbVote", 0);
            rate(v, R.id.w_c_tmdb, R.id.w_n_tmdb, tv > 0 ? String.format(java.util.Locale.ROOT, "%.1f", tv).replace('.', ',') : "—");
            rate(v, R.id.w_c_imdb, R.id.w_n_imdb, r[0]);
            rate(v, R.id.w_c_rt, R.id.w_n_rt, r[1]);
            rate(v, R.id.w_c_fa, R.id.w_n_fa, r[3]);
            v.setViewVisibility(R.id.w_rates, opt(c, "w_rates", true) ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.w_over, it.optString("overview"));
            v.setViewVisibility(R.id.w_over, opt(c, "w_over", false) ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.w_buttons, opt(c, "w_buttons", true) ? View.VISIBLE : View.GONE);
            v.setOnClickPendingIntent(R.id.w_edit, PendingIntent.getActivity(c, 7, new Intent(c, WidgetSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            v.setOnClickPendingIntent(R.id.w_backdrop, open(c, key, false));
            v.setOnClickPendingIntent(R.id.w_narrate, open(c, key, true));
            JSONObject d = it.optJSONObject("details");
            String tr = d == null ? "" : d.optString("trailer");
            v.setViewVisibility(R.id.w_trailer, tr.isEmpty() ? View.GONE : View.VISIBLE);
            if (!tr.isEmpty()) v.setOnClickPendingIntent(R.id.w_trailer, PendingIntent.getActivity(c, 6,
                    new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=" + tr)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        v.setOnClickPendingIntent(R.id.w_title, open(c, key, false));
        v.setOnClickPendingIntent(R.id.w_other, action(c, OTHER, null, 2));
        v.setOnClickPendingIntent(R.id.w_search, search(c));
        return v;
    }

    /** Logo above, score below; hidden if there's no score. */
    static void rate(RemoteViews v, int col, int num, String val) {
        v.setViewVisibility(col, val.equals("—") ? View.GONE : View.VISIBLE);
        v.setTextViewText(num, val);
    }

    static RemoteViews grid(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_grid);
        List<JSONObject> l = new java.util.ArrayList<>(Pick.explore(c));
        String q = Store.s(c, "query").trim(), chip = Store.s(c, "chip");
        // different nine every 4 hours
        if (q.isEmpty() && l.size() > 9) java.util.Collections.rotate(l, -(int) ((System.currentTimeMillis() / (4 * 3600_000L) * 9) % l.size()));
        v.setTextViewText(R.id.w_label, (Math.min(9, l.size()) + " de " + l.size() + (q.isEmpty() ? " en tu lista" : " · " + q)).toUpperCase());
        for (int i = 0; i < CELLS.length; i++) {
            if (i < l.size()) {
                JSONObject it = l.get(i);
                Bitmap b = Img.get(c, it.optString("poster"), "w185", 185);
                if (b != null) v.setImageViewBitmap(CELLS[i], rounded(b));
                else v.setImageViewResource(CELLS[i], R.drawable.ic_film);
                v.setViewVisibility(CELLS[i], View.VISIBLE);
                v.setOnClickPendingIntent(CELLS[i], open(c, Store.key(it), false));
            } else {
                v.setViewVisibility(CELLS[i], View.INVISIBLE);
            }
        }
        List<String[]> chips = Pick.chips(c);
        for (int i = 0; i < CHIP_IDS.length; i++) {
            if (i >= chips.size()) { v.setViewVisibility(CHIP_IDS[i], View.GONE); continue; }
            String[] ch = chips.get(i);
            boolean on = ch[0].equals(chip) && q.isEmpty();
            v.setViewVisibility(CHIP_IDS[i], View.VISIBLE);
            v.setTextViewText(CHIP_IDS[i], ch[1]);
            v.setInt(CHIP_IDS[i], "setBackgroundResource", on ? R.drawable.pill_on : R.drawable.pill);
            v.setTextColor(CHIP_IDS[i], on ? 0xFF0B0B0C : 0xFFF4F4F5);
            v.setOnClickPendingIntent(CHIP_IDS[i], action(c, CHIP, ch[0], 10 + i));
        }
        v.setOnClickPendingIntent(R.id.w_search, search(c));
        v.setOnClickPendingIntent(R.id.w_back, action(c, BACK, null, 3));
        return v;
    }

    static PendingIntent action(Context c, String a, String chip, int code) {
        Intent i = new Intent(c, CineWidget.class).setAction(a);
        if (chip != null) i.putExtra("chip", chip);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent search(Context c) {
        Intent i = new Intent(c, SearchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, 4, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent openSeen(Context c, String key) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("key", key).putExtra("seen", true);
        return PendingIntent.getActivity(c, 5, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent open(Context c, String key, boolean narrate) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (key != null) i.putExtra("key", key);
        i.putExtra("narrate", narrate);
        int code = 100 + ((key == null ? "" : key) + narrate).hashCode() % 100000;
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
