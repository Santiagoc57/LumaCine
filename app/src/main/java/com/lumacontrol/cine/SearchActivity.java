package com.lumacontrol.cine;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The bar that opens over the home screen from the widget's magnifier: the 3×3 grid filters while you type. */
public class SearchActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    EditText input;
    TextView count;
    final Runnable push = () -> CineWidget.refresh(this);

    int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundResource(R.drawable.search_bg);
        bar.setPadding(dp(14), 0, dp(6), 0);
        ImageView lupa = new ImageView(this);
        lupa.setImageResource(R.drawable.ic_search);
        bar.addView(lupa, new LinearLayout.LayoutParams(dp(20), dp(20)));
        input = new EditText(this);
        input.setBackground(null);
        input.setTextColor(0xFFF4F4F5);
        input.setHintTextColor(0xFFA1A1AA);
        input.setHint("Busca en tu lista: segunda guerra mundial…");
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setTextSize(16);
        bar.addView(input, new LinearLayout.LayoutParams(0, dp(52), 1));
        ImageView mic = new ImageView(this);
        mic.setImageResource(R.drawable.ic_mic);
        mic.setPadding(dp(10), dp(10), dp(10), dp(10));
        mic.setOnClickListener(v -> {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO");
            try { startActivityForResult(i, 7); } catch (Exception e) { count.setText("El dictado no está disponible"); }
        });
        bar.addView(mic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(bar);
        count = new TextView(this);
        count.setTextColor(0xFFA1A1AA);
        count.setTypeface(android.graphics.Typeface.MONOSPACE);
        count.setTextSize(11);
        count.setLetterSpacing(0.12f);
        count.setPadding(dp(14), dp(8), dp(14), 0);
        count.setText("ESCRIBE Y MIRA EL WIDGET · ENTER = BÚSQUEDA CON IA");
        root.addView(count);
        setContentView(root);
        getWindow().setGravity(Gravity.TOP);
        getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);

        input.setText(Store.s(this, "query"));
        input.setSelection(input.getText().length());
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(Editable s) { live(s.toString()); }
        });
        input.setOnEditorActionListener((v, id, e) -> { ai(input.getText().toString()); return true; });
        input.requestFocus();
    }

    void live(String q) {
        Store.put(this, "query", q);
        Store.put(this, "chip", "");
        Store.put(this, "mode", "grid");
        int n = Pick.explore(this).size();
        count.setText((n + (n == 1 ? " TÍTULO" : " TÍTULOS") + " · ENTER = BÚSQUEDA CON IA"));
        h.removeCallbacks(push);
        h.postDelayed(push, 250);
        if (Studio.known(q) && Studio.saved(this, q).isEmpty()) new Thread(() -> {
            if (!Studio.titles(this, q).isEmpty()) h.post(() -> { if (!isDestroyed() && input.getText().toString().equals(q)) live(q); });
        }).start();
    }

    void ai(String q) {
        if (q.trim().isEmpty()) { finish(); return; }
        count.setText("BUSCANDO CON IA…");
        new Thread(() -> {
            try {
                List<String> ids = Narrator.search(this, q);
                Store.put(this, "ai_q", q.trim());
                Store.put(this, "ai_ids", TextUtils.join(",", ids));
                Store.put(this, "query", q.trim());
                Store.put(this, "mode", "grid");
                CineWidget.render(getApplicationContext());
                h.post(this::finish);
            } catch (Exception e) {
                h.post(() -> count.setText(("No se pudo: " + e.getMessage()).toUpperCase()));
            }
        }).start();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 7 && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) { input.setText(r.get(0)); input.setSelection(input.getText().length()); }
        }
    }
}
