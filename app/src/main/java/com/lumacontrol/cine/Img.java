package com.lumacontrol.cine;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;

/** TMDB images, cached on disk and scaled down (widgets have a memory limit). */
final class Img {
    /** In-memory cache so scrolling back or reopening a screen doesn't decode again. */
    static final android.util.LruCache<String, Bitmap> MEM = new android.util.LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 6)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** Keeps the image cache under ~150 MB (oldest out) and drops lists cached more than a month ago. */
    static void trim(Context c) {
        File[] fs = c.getCacheDir().listFiles();
        if (fs == null) return;
        long total = 0, now = System.currentTimeMillis();
        java.util.List<File> img = new java.util.ArrayList<>();
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith("img_")) { img.add(f); total += f.length(); }
            else if (n.startsWith("sec_") && now - f.lastModified() > 30L * 86400_000L) f.delete();
            else if (n.endsWith(".tmp")) f.delete();
        }
        if (total < 150L << 20) return;
        img.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File f : img) { if (total < 100L << 20) break; total -= f.length(); f.delete(); }
    }

    static Bitmap get(Context c, String path, String size, int maxW) {
        if (path == null || path.isEmpty()) return null;
        String mk = size + path + "@" + maxW;
        Bitmap hit = MEM.get(mk);
        if (hit != null) return hit;
        Bitmap b = load(c, path, size, maxW);
        if (b != null && !(c instanceof android.app.Application && false)) MEM.put(mk, b);
        return b;
    }

    static final java.util.concurrent.ConcurrentHashMap<String, Object> LOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    static Bitmap load(Context c, String path, String size, int maxW) {
        if (path == null || path.isEmpty() || "null".equals(path)) return null;
        File f = new File(c.getCacheDir(), "img_" + size + path.replace('/', '_'));
        try {
            if (!f.exists()) {
                // two screens asking for the same poster download it once
                Object lock = LOCKS.computeIfAbsent(f.getName(), k -> new Object());
                synchronized (lock) { if (!f.exists()) Store.write(f, Net.req("GET", Tmdb.IMG + size + path, null)); }
                LOCKS.remove(f.getName());
            }
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), op);
            int s = 1;
            while (op.outWidth / (s * 2) >= maxW) s *= 2;
            op = new BitmapFactory.Options();
            op.inSampleSize = s;
            op.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), op);
            if (b == null) { f.delete(); return null; }  // broken file: download again next time
            f.setLastModified(System.currentTimeMillis());  // recently used: kept when trimming
            if (b.getWidth() > maxW) b = Bitmap.createScaledBitmap(b, maxW, b.getHeight() * maxW / b.getWidth(), true);
            return b;
        } catch (Exception e) {
            return null;
        }
    }
}
