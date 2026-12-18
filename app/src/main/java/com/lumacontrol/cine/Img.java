package com.lumacontrol.cine;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;

/** TMDB images, cached on disk and scaled down (widgets have a memory limit). */
final class Img {
    static Bitmap get(Context c, String path, String size, int maxW) {
        if (path == null || path.isEmpty()) return null;
        File f = new File(c.getCacheDir(), "img_" + size + path.replace('/', '_'));
        try {
            if (!f.exists()) Store.write(f, Net.req("GET", Tmdb.IMG + size + path, null));
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), op);
            int s = 1;
            while (op.outWidth / (s * 2) >= maxW) s *= 2;
            op = new BitmapFactory.Options();
            op.inSampleSize = s;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), op);
            if (b != null && b.getWidth() > maxW) b = Bitmap.createScaledBitmap(b, maxW, b.getHeight() * maxW / b.getWidth(), true);
            return b;
        } catch (Exception e) {
            return null;
        }
    }
}
