package com.lumacontrol.cine;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The hour came, or the phone restarted (which forgets alarms): show what's due and set the next. */
public class RemindReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        PendingResult r = goAsync();
        new Thread(() -> { try { Remind.fire(c.getApplicationContext()); } finally { r.finish(); } }).start();
    }
}
