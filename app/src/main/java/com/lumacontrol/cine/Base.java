package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;

/** Every screen: light or dark as chosen in Personalizar, and drawn again when that changes. */
abstract class Base extends Activity {
    private int drawn;

    /** The welcome is always dark: its text goes over a wall of posters. */
    boolean dark() { return false; }

    @Override protected void attachBaseContext(Context c) {
        super.attachBaseContext(c);
        boolean light = !dark() && Ui.wantsLight(c);
        Ui.paint(light);
        drawn = Ui.painted;
        Configuration o = new Configuration();
        o.fontScale = 0;  // 0 = leave the size of the letter chosen in the phone
        o.uiMode = light ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES;
        L.put(o);
        applyOverrideConfiguration(o);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // dark buttons on the light navigation bar
        if (Ui.light && android.os.Build.VERSION.SDK_INT >= 26) {
            View d = getWindow().getDecorView();
            d.setSystemUiVisibility(d.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (drawn != Ui.painted) recreate();
    }
}
