package com.lumacontrol.cine;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** A translucent activity keeps the profile underneath and restores an unfinished report on rotation. */
public final class AboutActivity extends Base {
    private static final int INK = 0xff151819, MUTED = 0xff525d57, GREEN = 0xff126c40;
    private static final int TINT = 0xffdcfce7, PALE = 0xfff1f4f2, WHITE = Color.WHITE;
    private static final String MAIL = "santiago.grafico@outlook.com";
    private enum Page { ABOUT, REPORT, LICENSES }
    private Page page;
    private boolean directReport;
    private BitSet selected = new BitSet();
    private EditText note;
    private LinearLayout body;
    private ScrollView scroll;

    static String release() { return BuildConfig.VERSION_NAME + " · Beta"; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        directReport = "report".equals(getIntent().getStringExtra("part"));
        Page first = directReport ? Page.REPORT : Page.ABOUT;
        if (state != null) {
            first = Page.valueOf(state.getString("page", first.name()));
            long[] ticks = state.getLongArray("selected");
            if (ticks != null) selected = BitSet.valueOf(ticks);
        }
        show(first);
        if (state != null) {
            if (note != null) note.setText(state.getString("note", ""));
            scroll.post(() -> scroll.scrollTo(0, state.getInt("scroll")));
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("page", page.name());
        state.putLongArray("selected", selected.toLongArray());
        if (note != null) state.putString("note", note.getText().toString());
        state.putInt("scroll", scroll.getScrollY());
    }

    @Override public void onBackPressed() {
        if (page == Page.ABOUT || directReport) finish();
        else show(Page.ABOUT);
    }

    private void show(Page next) {
        if (note != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(note.getWindowToken(), 0);
            note = null;
            selected.clear();
        }
        page = next;
        String title = page == Page.ABOUT ? "Acerca de MOVIE FILMS" : page == Page.REPORT ? "Reportar un problema" : "Licencias";
        setTitle(title);
        FrameLayout backdrop = new FrameLayout(this);
        backdrop.setOnClickListener(v -> onBackPressed());
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scroll = new ScrollView(this);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setVerticalScrollBarEnabled(page != Page.ABOUT);
        int width = getResources().getConfiguration().screenWidthDp;
        int height = getResources().getConfiguration().screenHeightDp;
        int edge = page == Page.ABOUT ? dp(Math.max(84, Math.min(170, height / 4))) : 0;
        int w = width > 520 ? dp(520) : -1;
        backdrop.addView(scroll, new FrameLayout.LayoutParams(w, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        FrameLayout stack = new FrameLayout(this);
        scroll.addView(stack, new ScrollView.LayoutParams(-1, -2));
        LinearLayout sheet = column();
        GradientDrawable panel = Ui.round(page == Page.ABOUT ? 0xff090d0b : WHITE, 0);
        float r = dp(26);
        panel.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(panel);
        sheet.setClickable(true);
        sheet.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet.setFocusableInTouchMode(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.topMargin = edge;
        stack.addView(sheet, lp);
        sheet.addView(handle(), -1, dp(48));
        if (page == Page.ABOUT) {
            sheet.setClipChildren(false);
            ImageView logo = new MovieLogo(this);
            int logoWidth = Math.max(96, Math.min(308, width - 72));
            LinearLayout.LayoutParams brand = new LinearLayout.LayoutParams(dp(logoWidth), dp(48));
            brand.bottomMargin = dp(28);
            sheet.addView(logo, brand);
            stack.addView(new WindowCat(this, edge, logo), -1, edge + dp(78));
        }
        body = column();
        body.setBackgroundColor(WHITE);
        body.setPadding(dp(22), 0, dp(22), dp(12));
        sheet.addView(body, -1, -2);
        if (page == Page.ABOUT) {
            about();
            stack.setOnClickListener(v -> onBackPressed());
            stack.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        } else if (page == Page.REPORT) {
            report();
        } else {
            licenses();
        }
        if (page != Page.ABOUT) add(button("Volver", false, this::onBackPressed), 6);
        if (android.os.Build.VERSION.SDK_INT >= 28) sheet.setAccessibilityPaneTitle(title);
        setContentView(backdrop);
        sheet.requestFocus();
    }

    private View handle() {
        FrameLayout zone = new FrameLayout(this);
        View line = new View(this);
        line.setBackground(Ui.round(0xff89938e, dp(2)));
        zone.addView(line, new FrameLayout.LayoutParams(dp(36), dp(4), Gravity.CENTER));
        zone.setContentDescription(page == Page.ABOUT || directReport ? "Cerrar" : "Volver");
        zone.setFocusable(true);
        zone.setOnClickListener(v -> onBackPressed());
        zone.setOnTouchListener(new View.OnTouchListener() {
            float down;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down = e.getRawY();
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        scroll.setTranslationY(Math.max(0, e.getRawY() - down));
                        break;
                    case MotionEvent.ACTION_UP:
                        float distance = e.getRawY() - down;
                        scroll.setTranslationY(0);
                        if (distance > dp(48) || Math.abs(distance) < dp(8)) v.performClick();
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        scroll.setTranslationY(0);
                        break;
                }
                return true;
            }
        });
        return zone;
    }

    private void about() {
        TextView version = text("MOVIE FILMS " + release(), 15, GREEN, true);
        version.setPadding(dp(14), dp(5), dp(14), dp(5));
        version.setBackground(Ui.round(TINT, dp(24)));
        LinearLayout.LayoutParams capsule = new LinearLayout.LayoutParams(-2, -2);
        capsule.topMargin = dp(20);
        body.addView(version, capsule);
        add(text("Desarrollado por El TOPO Gráfico", 16, INK, false), 12);
        LinearLayout contact = column();
        contact.setBackground(ripple(WHITE));
        contact.setPadding(0, dp(9), 0, dp(9));
        contact.addView(text("¿Colaboramos?", 17, INK, true));
        contact.addView(text(MAIL, 16, GREEN, false));
        contact.setFocusable(true);
        contact.setOnClickListener(v -> email());
        add(contact, 10);
        add(button("Reportar un problema", true, () -> show(Page.REPORT)), 14);
        add(button("Licencias", false, () -> show(Page.LICENSES)), 4);
    }

    private void email() {
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", MAIL, null)));
        } catch (ActivityNotFoundException | SecurityException ex) {
            ClipboardManager clipboard = getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("MOVIE FILMS", MAIL));
            Toast.makeText(this, "Correo copiado", Toast.LENGTH_SHORT).show();
        }
    }

    static String[] reasons() {
        return new String[]{"La app se cierra", "Algo no responde", "Búsqueda", "Ficha o puntuación",
                "Tráiler", "Plataformas", "Listas", "¿Qué veo hoy?", "Widgets", "Otro"};
    }

    static String reportText(BitSet selected, String note) {
        String[] reasons = reasons();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < reasons.length; i++) if (selected.get(i)) labels.add(reasons[i]);
        if (labels.isEmpty()) return "";
        String line = labels.size() == 1 ? "Motivo" : "Motivos";
        String extra = note.trim();
        return "MOVIE FILMS: " + release() + "\n" + line + ": " + String.join(", ", labels)
                + (extra.isEmpty() ? "" : "\n" + "Nota" + ": " + extra);
    }

    private void report() {
        add(text("¿Qué pasó?", 24, INK, true), 0);
        add(text("Elige uno o varios motivos.", 15, MUTED, false), 6);
        Button send = button("Compartir", true, this::share);
        send.setEnabled(!selected.isEmpty());
        Welcome.Flow group = new Welcome.Flow(this, dp(8));
        String[] labels = reasons();
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            CheckBox chip = new CheckBox(this);
            chip.setText(labels[i]);
            chip.setTextSize(15);
            chip.setTextColor(INK);
            chip.setMinHeight(dp(48));
            chip.setPadding(dp(2), dp(6), dp(14), dp(6));
            chip.setButtonTintList(ColorStateList.valueOf(GREEN));
            chip.setChecked(selected.get(i));
            chip.setBackground(ripple(chip.isChecked() ? TINT : PALE));
            chip.setOnCheckedChangeListener((v, on) -> {
                selected.set(index, on);
                v.setBackground(ripple(on ? TINT : PALE));
                send.setEnabled(!selected.isEmpty());
            });
            group.addView(chip);
        }
        add(group, 16);
        note = new EditText(this);
        note.setHint("Nota (opcional)");
        note.setHintTextColor(MUTED);
        note.setTextColor(INK);
        note.setTextSize(16);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        note.setGravity(Gravity.TOP | Gravity.START);
        note.setMinLines(3);
        note.setPadding(dp(16), dp(12), dp(16), dp(12));
        note.setBackground(Ui.round(PALE, dp(16)));
        add(note, 16);
        add(text("Tú eliges dónde compartir la versión, los motivos y tu nota. No incluyas claves ni datos personales.", 14, MUTED, false), 10);
        add(send, 16);
    }

    private void share() {
        String text = reportText(selected, note.getText().toString());
        if (text.isEmpty()) return;
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(send, null));
            onBackPressed();
        } catch (ActivityNotFoundException | SecurityException ex) {
            Toast.makeText(this, "No se pudo abrir el menú para compartir.", Toast.LENGTH_LONG).show();
        }
    }

    private void licenses() {
        add(text("Licencias", 24, INK, true), 0);
        ImageView source = new ImageView(this);
        source.setImageResource(R.drawable.badge_tmdb);
        source.setContentDescription("TMDB");
        source.setBackground(Ui.round(0xff0d253f, dp(8)));
        source.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams badge = new LinearLayout.LayoutParams(dp(161), dp(38));
        badge.topMargin = dp(18);
        body.addView(source, badge);
        paragraph("TMDB · JustWatch", "Este producto usa la API de TMDB pero no está avalado ni certificado por TMDB. Dónde ver cada título: datos de JustWatch.");
        paragraph("OMDb · FilmAffinity", "Las puntuaciones externas dependen de las claves configuradas. FilmAffinity llega a través de RapidAPI.");
        paragraph("Material Icons · Google", "El icono de la claqueta pertenece a Material Icons. Se usa con la licencia Apache 2.0.");
        TextView text = text("", 14, INK, false);
        text.setGravity(Gravity.START);
        text.setTextIsSelectable(true);
        text.setVisibility(View.GONE);
        Button open = button("Leer licencia Apache 2.0", false, null);
        add(open, 8);
        add(text, 6);
        open.setOnClickListener(v -> {
            boolean expand = text.getVisibility() != View.VISIBLE;
            if (expand && text.length() == 0) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        getResources().openRawResource(R.raw.apache_2), StandardCharsets.UTF_8))) {
                    StringBuilder content = new StringBuilder();
                    String s;
                    while ((s = reader.readLine()) != null) content.append(s.trim()).append('\n');
                    text.setText(content.toString().trim());
                } catch (IOException ex) {
                    Toast.makeText(this, "No se pudo leer la licencia.", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            open.setText(expand ? "Ocultar licencia" : "Leer licencia Apache 2.0");
            text.setVisibility(expand ? View.VISIBLE : View.GONE);
        });
    }

    private void paragraph(String heading, String content) {
        TextView h = text(heading, 17, INK, true);
        h.setGravity(Gravity.START);
        add(h, 20);
        TextView t = text(content, 15, MUTED, false);
        t.setGravity(Gravity.START);
        t.setLineSpacing(dp(2), 1);
        add(t, 6);
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        return column;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String label, boolean primary, Runnable action) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(17);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(dp(primary ? 56 : 48));
        b.setTextColor(primary ? WHITE : MUTED);
        b.setBackground(ripple(primary ? GREEN : WHITE));
        if (primary) {
            b.setBackgroundTintList(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{PALE, GREEN}));
            b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{MUTED, WHITE}));
        }
        if (action != null) b.setOnClickListener(v -> action.run());
        return b;
    }

    private RippleDrawable ripple(int fill) {
        return new RippleDrawable(ColorStateList.valueOf(0x30088044), Ui.round(fill, dp(24)), null);
    }

    private void add(View v, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(gap);
        body.addView(v, p);
    }

    private int dp(int value) { return Ui.dp(this, value); }
}
