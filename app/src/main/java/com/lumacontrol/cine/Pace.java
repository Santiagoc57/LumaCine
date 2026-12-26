package com.lumacontrol.cine;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;

/** How long things take on this phone, the last sixty of each. They stay here: only to know what to make faster. */
final class Pace {
    static final int KEEP = 60;
    static final String[][] ALL = {{"open", "Abrir la app"}, {"home", "Llenar el inicio"}, {"hint", "Sugerir al escribir"}, {"find", "Buscar en todo TMDB"}};

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("pace", Context.MODE_PRIVATE); }

    static synchronized void put(Context c, String what, long ms) {
        if (ms < 0 || ms > 60_000) return;
        String s = p(c).getString(what, "");
        p(c).edit().putString(what, last(s.isEmpty() ? String.valueOf(ms) : s + "," + ms, KEEP)).apply();
    }

    static String last(String s, int n) { String[] a = s.split(","); return a.length <= n ? s : String.join(",", Arrays.copyOfRange(a, a.length - n, a.length)); }

    /** {the usual one, a slow one (95 of every 100 take less), how many}; null if there's none. */
    static long[] of(String s) {
        if (s.isEmpty()) return null;
        long[] a = Arrays.stream(s.split(",")).mapToLong(Long::parseLong).sorted().toArray();
        return new long[]{a[(a.length - 1) / 2], a[(int) Math.ceil(a.length * .95) - 1], a.length};
    }

    static String say(long ms) { return ms < 1000 ? ms + " ms" : String.format(java.util.Locale.US, "%.1f s", ms / 1000.0); }

    static String brief(Context c) { long[] x = of(p(c).getString("open", "")); return x == null ? "Todavía no hay medidas" : "Suele abrir en " + say(x[0]); }

    static String all(Context c) {
        StringBuilder b = new StringBuilder();
        for (String[] k : ALL) {
            long[] x = of(p(c).getString(k[0], ""));
            b.append(k[1]).append("\n").append(x == null ? "Sin medir todavía" : "Normal " + say(x[0]) + " · lenta " + say(x[1]) + " · " + x[2] + (x[2] == 1 ? " vez" : " veces")).append("\n\n");
        }
        return b + "Se quedan en este teléfono.";
    }
}
