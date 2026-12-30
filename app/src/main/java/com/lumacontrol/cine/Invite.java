package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import java.io.File;
/** Neither the installation package nor the welcome message needs a credential. */
final class Invite {
    static String message() {
        String intro = Update.preview() ? "Te invito a probar MOVIE FILMS. Este APK de prueba se instala por separado."
                : "Te invito a MOVIE FILMS.";
        return intro + "\n" + "Descarga oficial" + " · " + Update.RELEASES + "/latest"
                + "\n" + "Explora sin cuenta. Para guardar o sincronizar, inicia sesión en TMDB.";
    }

    static void ask(Activity a) {
        Ui.dialog(a, "Invitar a alguien").setItems(new String[]{Update.preview() ? "1. Enviar el APK de prueba" : "1. Enviar la app", "2. Enviar la invitación"}, (d, w) -> {
            if (w == 0) app(a);
            else a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, message()), "Enviar invitación"));
        }).show();
    }

    private static void app(Activity a) {
        Remind.toast(a, "Preparando la app…");
        new Thread(() -> {
            try {
                File dir = new File(a.getCacheDir(), "share"), f = new File(dir, "LumaCine-" + BuildConfig.VERSION_NAME + ".apk");
                dir.mkdirs();
                java.nio.file.Files.copy(new File(a.getApplicationInfo().sourceDir).toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Uri u = Uri.parse("content://" + ShareProvider.AUTH + "/" + f.getName());
                Intent i = new Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(android.content.ClipData.newRawUri("", u));
                a.runOnUiThread(() -> { if (!a.isDestroyed()) a.startActivity(Intent.createChooser(i, "Enviar MOVIE FILMS").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); });
            } catch (Exception e) { a.runOnUiThread(() -> Remind.toast(a, "No se pudo preparar la app")); }
        }).start();
    }

}
