package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bringing someone in: the app itself, and a code with your TMDB key so they skip that step. The code never carries your session: your account stays yours. */
final class Invite {
    static final String TAG = "LUMACINE:";

    static String code(String key) { return TAG + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }

    /** The key inside a pasted message (the whole chat message will do), or empty. */
    static String read(String text) {
        Matcher m = Pattern.compile(TAG + "([A-Za-z0-9_-]+)").matcher(text == null ? "" : text);
        try {
            String k = m.find() ? new String(java.util.Base64.getUrlDecoder().decode(m.group(1)), java.nio.charset.StandardCharsets.UTF_8) : "";
            return k.matches("[0-9a-f]{32}") ? k : "";
        } catch (IllegalArgumentException e) { return ""; }
    }

    static void ask(Activity a) {
        Ui.dialog(a, "Invitar a alguien").setItems(new String[]{"1. Enviar la app", "2. Enviar la invitación"}, (d, w) -> { if (w == 0) app(a); else code(a); }).show();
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
                a.runOnUiThread(() -> { if (!a.isDestroyed()) a.startActivity(Intent.createChooser(i, "Enviar Luma Cine").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); });
            } catch (Exception e) { a.runOnUiThread(() -> Remind.toast(a, "No se pudo preparar la app")); }
        }).start();
    }

    private static void code(Activity a) {
        String key = Store.s(a, "tmdb");
        if (key.isEmpty()) { Remind.toast(a, "Primero conecta tu cuenta de TMDB"); return; }
        Ui.dialog(a, "Enviar la invitación").setMessage("Lleva tu clave de TMDB, para que esa persona no tenga que sacar la suya. Entra con su propia cuenta: no ve la tuya, tus listas ni tus notas.\n\nMándala solo a alguien de confianza.")
                .setPositiveButton("Enviar", (d, w) -> a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                        "Te invito a Luma Cine 🎬\n\n1. Instala la app que te mandé.\n2. Copia este mensaje completo.\n3. En la app toca «Pegar invitación».\n\n" + code(key)), "Enviar invitación")))
                .setNegativeButton("Cancelar", null).show();
    }
}
