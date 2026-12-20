package com.lumacontrol.cine;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Feeds each column of the widget: every column is a list of posters that scrolls by itself. */
public class GridService extends RemoteViewsService {
    @Override public RemoteViewsFactory onGetViewFactory(Intent i) { return new Col(getApplicationContext(), i.getIntExtra("col", 0)); }

    static final class Col implements RemoteViewsFactory {
        final Context c;
        final int col;
        List<JSONObject> l = new ArrayList<>();

        Col(Context c, int col) { this.c = c; this.col = col; }

        @Override public void onCreate() { }
        @Override public void onDestroy() { }
        @Override public void onDataSetChanged() { try { l = CineWidget.columns(c).get(col); } catch (Exception ignored) { } }
        @Override public int getCount() { return l.size(); }
        @Override public int getViewTypeCount() { return 1; }
        @Override public boolean hasStableIds() { return true; }
        @Override public long getItemId(int i) { return i < l.size() ? Store.key(l.get(i)).hashCode() : i; }

        @Override public RemoteViews getLoadingView() {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_poster);
            v.setImageViewBitmap(R.id.w_poster, empty());
            return v;
        }

        @Override public RemoteViews getViewAt(int i) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_poster);
            if (i >= l.size()) return getLoadingView();
            JSONObject it = l.get(i);
            Bitmap b = null;
            try { b = Img.get(c, it.optString("poster"), "w342", 280); } catch (Exception ignored) { }
            v.setImageViewBitmap(R.id.w_poster, b == null ? empty() : CineWidget.rounded(CineWidget.crop(b, 2 / 3f)));
            v.setContentDescription(R.id.w_poster, it.optString("title"));
            v.setOnClickFillInIntent(R.id.w_poster, new Intent().putExtra("key", Store.key(it)));
            return v;
        }

        /** The place a poster will take while it arrives. */
        static Bitmap empty() {
            Bitmap b = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888);
            b.eraseColor(0x33FFFFFF);
            return CineWidget.rounded(b);
        }
    }
}
