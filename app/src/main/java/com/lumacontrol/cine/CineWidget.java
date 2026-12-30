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
 * four ratings, platforms and synopsis. CineGridWidget is the one with three columns of posters by theme.
 */
public class CineWidget extends AppWidgetProvider {
    static final String OTHER = "cine.OTHER", EXPLORE = "cine.EXPLORE", BACK = "cine.BACK", CHIP = "cine.CHIP", MIX = "cine.MIX";
    static final int[] COLS = {R.id.g0, R.id.g1, R.id.g2};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (a == null || GoogleStore.catalogHome(c)) return;
        switch (a) {
            case OTHER: Store.put(c, "mode", "one"); widgetNext(c); refresh(c); break;
            case EXPLORE: Store.put(c, "mode", "grid"); Store.put(c, "shuffle", String.valueOf(System.nanoTime())); refresh(c); break;
            case BACK: Store.put(c, "mode", "one"); Store.put(c, "query", ""); refresh(c); break;
            case MIX: Store.put(c, "w_colmix" + i.getStringExtra("chip"), String.valueOf(System.nanoTime())); refresh(c); break;
            case CHIP:
                Store.put(c, "chip", i.getStringExtra("chip") == null ? "" : i.getStringExtra("chip"));
                Store.put(c, "query", "");
                Store.put(c, "mode", "grid");
                Store.put(c, "shuffle", String.valueOf(System.nanoTime()));
                refresh(c);
                break;
        }
    }

    /** The middle of the picture with that width/height ratio. */
    static Bitmap crop(Bitmap b, float ratio) {
        int w = b.getWidth(), h = b.getHeight();
        if ((float) w / h > ratio) { int n = Math.max(1, Math.round(h * ratio)); return Bitmap.createBitmap(b, (w - n) / 2, 0, n, h); }
        int n = Math.max(1, Math.round(w / ratio));
        return Bitmap.createBitmap(b, 0, (h - n) / 2, w, n);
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
        if (pinned != null && !Taste.no(c).contains(Store.key(pinned)) && !Ui.seen(pinned) && Store.s(c, "w_pinned").equals(Store.s(c, "w_current"))) return pinned;
        String src = Store.s(c, "w_source");
        if (src.isEmpty()) return Pick.tonight(c);
        JSONObject cur = Store.find(c, Store.s(c, "w_current"));
        if (cur != null && !Taste.no(c).contains(Store.key(cur)) && !Ui.seen(cur) && Pick.chip(cur, src)) return cur;
        return widgetNext(c);
    }

    static JSONObject widgetNext(Context c) {
        String src = Store.s(c, "w_source");
        if (src.isEmpty()) return Pick.next(c);
        java.util.List<JSONObject> l = new java.util.ArrayList<>();
        String now = Store.s(c, "w_current");
        java.util.Set<String> skip = Taste.no(c);
        JSONObject previous = null;
        for (JSONObject it : Store.list(c)) if (Pick.chip(it, src) && !skip.contains(Store.key(it)) && !Ui.seen(it)) {
            if (Store.key(it).equals(now)) previous = it; else l.add(it);
        }
        if (l.isEmpty()) return previous;
        JSONObject it = l.get(new java.util.Random().nextInt(l.size()));
        Store.put(c, "w_current", Store.key(it));
        Store.put(c, "w_current_json", it.toString());
        return it;
    }

    static boolean opt(Context c, String k, boolean def) { String v = Store.s(c, k); return v.isEmpty() ? def : v.equals("1"); }

    static synchronized void render(Context context) {
        Context c = Profiles.capture(context);
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] gridIds = m.getAppWidgetIds(new ComponentName(c, CineGridWidget.class));
        if (GoogleStore.catalogHome(c)) {
            // Never show another profile's posters or send its quick actions from a Google widget.
            boolean connected = GoogleStore.connected(c);
            int n=GoogleStore.watchCount(c);
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_empty);
            String title = connected ? (n<0 ? "Mi biblioteca" : "Watchlist" + " · " + n) : "Explorar películas";
            v.setTextViewText(R.id.w_title,title);
            Intent target = new Intent(c, connected ? GoogleLibraryActivity.class : ExploreActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            v.setOnClickPendingIntent(R.id.w_root,PendingIntent.getActivity(c,94,target,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            if (Profiles.current(c)) {
                if (gridIds.length>0) m.updateAppWidget(gridIds,v);
                int[] cards=m.getAppWidgetIds(new ComponentName(c,CineWidget.class));
                if (cards.length>0) m.updateAppWidget(cards,v);
            }
            return;
        }
        if (gridIds.length > 0) {
            boolean in = Tmdb.connected(c);
            List<List<JSONObject>> cols = in ? columns(c) : null;
            boolean[] fresh = new boolean[3];
            for (int i = 0; in && i < 3; i++) {
                StringBuilder sig = new StringBuilder();
                for (JSONObject x : cols.get(i)) sig.append(Store.key(x)).append(x.optString("poster"));
                String now = String.valueOf(sig.toString().hashCode());
                fresh[i] = !now.equals(Store.s(c, "w_sig" + i));
                Store.put(c, "w_sig" + i, now);
            }
            for (int id : gridIds) {
                RemoteViews v = in ? grid(c, id, cols, fresh) : new RemoteViews(c.getPackageName(), R.layout.widget_empty);
                if (!in) v.setOnClickPendingIntent(R.id.w_root, open(c, null, false));
                if (Profiles.current(c)) m.updateAppWidget(id, v);
            }
            // only the columns whose titles changed: the others stay where you left them
            for (int i = 0; i < 3; i++) if (fresh[i]) m.notifyAppWidgetViewDataChanged(gridIds, COLS[i]);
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
        RemoteViews small = null, two = null, full = null;
        for (int id : ids) {
            RemoteViews v;
            if (!Tmdb.connected(c) || it == null) {
                v = new RemoteViews(c.getPackageName(), R.layout.widget_empty);
                v.setOnClickPendingIntent(R.id.w_root, open(c, null, false));
            } else {
                int high = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                if (high >= 330) { if (full == null) full = one(c, it, true, true); v = full; }
                else if (high >= 130) { if (two == null) two = one(c, it, false, true); v = two; }
                else { if (small == null) small = one(c, it, false, false); v = small; }
            }
            if (Profiles.current(c)) m.updateAppWidget(id, v);
        }
    }

    /** Long titles in two lines of similar length, the second one in green. */
    static CharSequence twoTone(String t) {
        int best = -1;
        for (int i = t.indexOf(' '); i > 0; i = t.indexOf(' ', i + 1))
            if (best < 0 || Math.abs(t.length() - 1 - 2 * i) < Math.abs(t.length() - 1 - 2 * best)) best = i;
        if (best < 0 || Math.max(best, t.length() - best - 1) > 20) return t;
        android.text.SpannableString s = new android.text.SpannableString(t.substring(0, best) + "\n" + t.substring(best + 1));
        s.setSpan(new android.text.style.ForegroundColorSpan(0xFF4ADE80), best + 1, s.length(), 0);
        return s;
    }

    static void fact(RemoteViews v, int icon, int text, String val) {
        v.setViewVisibility(icon, val.isEmpty() ? View.GONE : View.VISIBLE);
        v.setViewVisibility(text, val.isEmpty() ? View.GONE : View.VISIBLE);
        v.setTextViewText(text, val);
    }

    static RemoteViews one(Context c, JSONObject it, boolean full, boolean two) {
        RemoteViews v = new RemoteViews(c.getPackageName(), full ? R.layout.widget_full : R.layout.widget_one);
        String key = Store.key(it);
        Store.put(c, "w_shown_json", it.toString());
        String src = Store.s(c, "w_source");
        String srcName = "";
        for (String[] ch : Pick.chips(c)) if (ch[0].equals(src)) srcName = ch[1];
        v.setTextViewText(R.id.w_label, src.isEmpty() || srcName.isEmpty() ? Pick.label(it) : ("Esta noche · " + srcName).toUpperCase());
        v.setTextViewText(R.id.w_title, two && !full ? twoTone(it.optString("title")) : it.optString("title"));
        if (full) {
            v.setTextViewText(R.id.w_meta, Pick.meta(it));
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
            rate(v, R.id.w_c_tmdb, R.id.w_n_tmdb, tv > 0 ? Ui.num(tv) : "—");
            rate(v, R.id.w_c_imdb, R.id.w_n_imdb, r[0]);
            rate(v, R.id.w_c_rt, R.id.w_n_rt, r[1]);
            rate(v, R.id.w_c_fa, R.id.w_n_fa, r[3]);
            boolean any = tv > 0 || !r[0].equals("—") || !r[1].equals("—") || !r[3].equals("—");
            v.setViewVisibility(R.id.w_rates, any && opt(c, "w_rates", true) ? View.VISIBLE : View.GONE);
            v.setInt(R.id.w_title, "setMaxLines", two ? 2 : 1);
            List<String> g = Pick.genres(it);
            fact(v, R.id.w_i_year, R.id.w_m_year, it.optString("year"));
            fact(v, R.id.w_i_len, R.id.w_m_len, Pick.length(it));
            fact(v, R.id.w_i_gen, R.id.w_m_gen, android.text.TextUtils.join(", ", g.subList(0, Math.min(2, g.size()))));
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

    /** Logo and score; hidden if there's no score. */
    static void rate(RemoteViews v, int col, int num, String val) {
        v.setViewVisibility(col, val.equals("—") ? View.GONE : View.VISIBLE);
        v.setTextViewText(num, val);
    }

    static final int[] HEADS = {R.id.h0, R.id.h1, R.id.h2}, HEAD_T = {R.id.ht0, R.id.ht1, R.id.ht2}, HEAD_I = {R.id.hi0, R.id.hi1, R.id.hi2};
    static final String[] COL_DEF = {"pelis", "series", "g:99"};

    /** Theme of each column of the grid widget, chosen in its options. */
    static String col(Context c, int i) { String v = Store.s(c, "w_col" + i); return v.isEmpty() ? COL_DEF[i] : v; }

    /** The titles of each column: one theme each, in an order that changes every 4 hours or when you tap its name. With a search, what it found goes across the three. */
    static List<List<JSONObject>> columns(Context c) {
        List<List<JSONObject>> out = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) out.add(new java.util.ArrayList<>());
        if (!Store.s(c, "query").trim().isEmpty()) {
            List<JSONObject> l = Pick.explore(c);
            for (int i = 0; i < l.size(); i++) out.get(i % 3).add(l.get(i));
            return out;
        }
        List<JSONObject> all = Store.list(c);
        java.util.Set<String> used = new java.util.HashSet<>();
        boolean docu = false;
        for (int i = 0; i < 3; i++) docu |= col(c, i).equals("g:99");
        long slot = System.currentTimeMillis() / (4 * 3600_000L);
        for (int i = 0; i < 3; i++) {
            String th = col(c, i);
            List<JSONObject> l = out.get(i);
            for (JSONObject it : all) {
                // documentaries have their own column: not in «Películas» or «Series» too
                if (docu && (th.equals("pelis") || th.equals("series")) && Pick.chip(it, "g:99")) continue;
                if (!it.optString("poster").isEmpty() && Pick.chip(it, th) && used.add(Store.key(it))) l.add(it);
            }
            java.util.Collections.shuffle(l, new java.util.Random(slot * 31 + i + Store.s(c, "w_colmix" + i).hashCode() * 7919L));
        }
        return out;
    }

    /** The glass widget: the heading and the three names stay; under each, its own list scrolls (see GridService). */
    static RemoteViews grid(Context c, int id, List<List<JSONObject>> cols, boolean[] fresh) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_grid);
        String q = Store.s(c, "query").trim();
        int n = 0;
        for (List<JSONObject> l : cols) n += l.size();
        if (q.isEmpty()) n = Store.list(c).size();
        v.setTextViewText(R.id.w_title, q.isEmpty() ? "Explorar" : "«" + q + "»");
        v.setTextViewText(R.id.w_label, n + (n == 1 ? " título" : " títulos") + " en tus listas");
        v.setViewVisibility(R.id.w_back, q.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < 3; i++) {
            String name = Pick.themeName(c, col(c, i));
            v.setViewVisibility(HEADS[i], q.isEmpty() ? View.VISIBLE : View.GONE);
            v.setTextViewText(HEAD_T[i], name.equals("Documentales") ? "Docs" : name.equals("Películas") ? "Pelis" : name);
            v.setContentDescription(HEADS[i], name + ", mostrar otras");
            v.setImageViewResource(HEAD_I[i], Pick.themeIcon(col(c, i)));
            v.setOnClickPendingIntent(HEADS[i], action(c, MIX, String.valueOf(i), 20 + i));
            Intent feed = new Intent(c, GridService.class).putExtra("col", i);
            feed.setData(android.net.Uri.parse("lumacine://grid/" + id + "/" + i));
            v.setRemoteAdapter(COLS[i], feed);
            // the system adds which poster was tapped, so this one has to be fillable; it's explicit: only our screen can get it
            Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setPendingIntentTemplate(COLS[i], PendingIntent.getActivity(c, 30 + i, open, PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
            if (fresh[i]) v.setScrollPosition(COLS[i], 0);
        }
        v.setOnClickPendingIntent(R.id.w_search, PendingIntent.getActivity(c, 8, new Intent(c, ListActivity.class).putExtra("src", "search").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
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
