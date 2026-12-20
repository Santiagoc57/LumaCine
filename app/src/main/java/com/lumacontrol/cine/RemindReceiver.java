package com.lumacontrol.cine;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;
import java.time.LocalDate;

/** The hour came, or the phone restarted (which forgets alarms): show what's due and set the next. Also the buttons of a notice. */
public class RemindReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent i) {
        PendingResult r = goAsync();
        Context c = ctx.getApplicationContext();
        String what = String.valueOf(i.getAction());
        new Thread(() -> {
            try {
                if (what.equals("seen") || what.equals("later")) button(c, what, new JSONObject(i.getStringExtra("item")));
                else if (what.equals("cine")) Cartelera.tell(c);
                else { Cartelera.arm(c); Remind.fire(c); }
            } catch (Exception ignored) { } finally { r.finish(); }
        }).start();
    }

    static void button(Context c, String what, JSONObject it) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(Remind.MINE, "Recordatorios", NotificationManager.IMPORTANCE_DEFAULT));
        if (what.equals("later")) {
            Remind.put(c, "me" + Store.key(it) + "@later", Remind.MINE, it, "Me pediste recordártela hoy", LocalDate.now().plusDays(1).atTime(Remind.time(c)), true);
            nm.cancel(it.optInt("id"));
            return;
        }
        NotifyJob.done(c, it, "Guardando…");
        JSONObject mine = Store.find(c, Store.key(it));
        String p = Tmdb.markSeen(c, mine == null ? it : mine, 0);
        NotifyJob.done(c, it, p.isEmpty() ? "Guardada en vistas. Toca para calificarla" : "Guardada, pero falló: " + p);
        CineWidget.refresh(c);
    }
}
