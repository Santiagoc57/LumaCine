package com.lumacontrol.cine;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import org.json.JSONObject;

/** Public gallery. No account flags, ratings from other profiles, notification prompts or personal jobs. */
public final class ExploreActivity extends Base {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService requests = Ui.pool(2), images = Ui.pool(3);
    private final List<JSONObject> movies = new ArrayList<>();
    private final Posters posters = new Posters();
    private GridView grid;
    private EditText query;
    private TextView status, web;
    private Future<?> active;
    private int revision;
    private Runnable delayed;
    private boolean fromWeb;
    private int restoreScroll;

    @Override boolean dark() { return true; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store.put(this, "explored", "1");
        Store.put(this, "welcome", "");
        LinearLayout page = column();
        page.setBackgroundColor(Ui.BG);
        page.setPadding(dp(16), 0, dp(16), dp(4));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(MovieLogo.header(this), new LinearLayout.LayoutParams(0, dp(60), 1));
        TextView account = button("Mi biblioteca", false, () -> GoogleLibraryActivity.open(this,null,""));
        account.setPadding(dp(10), 0, 0, 0);
        bar.addView(account, -2, -2);
        TextView menu = button("•••", false, this::options);
        menu.setContentDescription("Idioma, sincronización y créditos");
        bar.addView(menu, dp(52), dp(48));
        page.addView(bar, -1, -2);
        LinearLayout line = new LinearLayout(this);
        line.setBackground(Ui.round(Ui.CARD, dp(24)));
        query = new EditText(this);
        query.setSingleLine();
        query.setTextSize(16);
        query.setTextColor(Ui.FG);
        query.setHintTextColor(Ui.DIM);
        query.setHint("Título o título y año");
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setBackground(null);
        query.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        query.setCompoundDrawablePadding(dp(10));
        query.setPadding(dp(16), 0, 0, 0);
        line.addView(query, new LinearLayout.LayoutParams(0, dp(50), 1));
        TextView clear = button("×", false, () -> query.setText(""));
        clear.setContentDescription("Borrar búsqueda");
        line.addView(clear, dp(48), dp(50));
        page.addView(line);
        status = label("", 15, Ui.SOFT);
        status.setPadding(0, dp(16), 0, dp(12));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(status);
        grid = new GridView(this);
        grid.setNumColumns(Math.max(2, getResources().getConfiguration().screenWidthDp / 170));
        grid.setHorizontalSpacing(dp(12));
        grid.setVerticalSpacing(dp(16));
        grid.setAdapter(posters);
        grid.setOnItemClickListener((parent, item, position, id) -> {
            if (position < movies.size()) details(movies.get(position));
        });
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        web = button("Buscar en TMDB ↗", false, () -> {
            String q = query.getText().toString().trim();
            if (loading) return;
            if (currentPage < totalPages) { fetch(q, revision, currentPage + 1); return; }
            open(q.isEmpty() ? "https://www.themoviedb.org/movie" : "https://www.themoviedb.org/search?query=" + Net.enc(q));
        });
        page.addView(web, -1, -2);
        setContentView(page);
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        if (state != null) {
            restoreScroll = state.getInt("first");
            query.setText(state.getString("query", ""));
        }
        if (state == null && getIntent().hasExtra("find")) query.setText(getIntent().getStringExtra("find"));
        query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { restoreScroll = 0; search(); }
        });
        query.setOnEditorActionListener((v, action, e) -> {
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(), 0);
            return true;
        });
        search();
    }

    private void options() {
        Ui.dialog(this, "MOVIE FILMS").setItems(new String[]{"Sincronizar con TMDB", "Idioma · Language", "Acerca de MOVIE FILMS"}, (d, k) -> {
            if (k == 0) connect(null);
            if (k == 1) Ui.choose(this, "Escoge el idioma", L.NAMES, L.get(this), lang -> {
                if (!lang.equals(L.get(this))) L.set(this, lang);
            });
            if (k == 2) startActivity(new Intent(this, AboutActivity.class));
        }).show();
    }

    private int currentPage, totalPages;
    private boolean loading;
    private final java.util.Set<Integer> shown = new java.util.HashSet<>();

    private void search() {
        int token = ++revision;
        if (delayed != null) ui.removeCallbacks(delayed);
        if (active != null) active.cancel(true);
        String q = query.getText().toString().trim();
        boolean online = q.length() <= 160 && GuestCatalog.available(this) && (App.online(this) || BuildConfig.GUEST_ORIGIN.startsWith("http://127."));
        currentPage = totalPages = 0;
        loading = online;
        render(GuestCatalog.local(q), false, online ? "Buscando…" : "");
        if (q.length() > 160) { status.setText("Acorta el título para buscar."); return; }
        if (!online) return;
        delayed = () -> fetch(q, token, 1);
        ui.postDelayed(delayed, q.isEmpty() ? 0 : 360);
    }

    private void fetch(String q, int token, int number) {
        loading = true;
        web.setEnabled(false);
        web.setText("Buscando…");
        active = requests.submit(() -> {
            try {
                GuestCatalog.Page found = GuestCatalog.page(this, q, number);
                ui.post(() -> {
                    if (token != revision || isDestroyed()) return;
                    loading = false;
                    currentPage = number;
                    totalPages = found.total;
                    render(found.items, true, "");
                });
            } catch (Exception error) {
                ui.post(() -> {
                    if (token != revision || isDestroyed()) return;
                    loading = false;
                    if (number == 1) render(GuestCatalog.local(q), false, "Sin acceso al catálogo en línea");
                    else {
                        status.setText("No se pudo cargar la siguiente página.");
                        web.setText("Reintentar");
                        web.setEnabled(true);
                    }
                });
            }
        });
    }

    private void render(List<JSONObject> results, boolean live, String message) {
        fromWeb = live;
        if (currentPage <= 1) { movies.clear(); shown.clear(); }
        int previous = movies.size();
        for (JSONObject item : results) if (shown.add(item.optInt("id"))) movies.add(item);
        boolean empty = query.getText().toString().trim().isEmpty();
        String line = live ? (empty ? "Tendencias de la semana" : "Resultados de TMDB")
                : "Selección de MOVIE FILMS" + " · " + movies.size();
        if (live && !movies.isEmpty()) line += " · " + movies.size();
        if (movies.isEmpty()) line = live ? "Sin resultados. Prueba con otro título o año." : "No está en esta selección. Prueba en TMDB.";
        status.setText(message.isEmpty() ? line : message + (movies.isEmpty() ? "" : " · " + line));
        web.setEnabled(!loading);
        web.setText(loading ? "Buscando…" : currentPage < totalPages ? "Cargar más películas"
                : empty ? "Explorar más en TMDB ↗" : "Buscar en TMDB ↗");
        posters.notifyDataSetChanged();
        if (currentPage <= 1) scrollAfterLayout(restoreScroll);
        else if (movies.size() > previous) scrollAfterLayout(previous);
        if (!loading) restoreScroll = 0;
    }

    // GridView restores the old scroll during its first layout after a data change.
    private void scrollAfterLayout(int index) {
        int token = revision;
        int page = currentPage;
        grid.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                grid.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                grid.post(() -> {
                    if (isDestroyed() || token != revision || page != currentPage || index >= movies.size()) return;
                    // GridView in touch mode may ignore a selection or stop a smooth scroll a few
                    // rows early. Advance by measured rows, independent of screen size and font scale.
                    int columns = Math.max(1, grid.getNumColumns());
                    if (index == 0) { grid.setSelection(0); return; }
                    int row = index / columns;
                    for (int n = 0; n < 32 && grid.getChildCount() > 0; n++) {
                        View first = grid.getChildAt(0);
                        int delta = (row - grid.getFirstVisiblePosition() / columns)
                                * (first.getHeight() + grid.getVerticalSpacing()) + first.getTop();
                        if (delta == 0) break;
                        int before = grid.getFirstVisiblePosition(), top = first.getTop();
                        grid.scrollListBy(delta);
                        if (grid.getChildCount() == 0 || before == grid.getFirstVisiblePosition() && top == grid.getChildAt(0).getTop()) break;
                    }
                });
            }
        });
    }

    private void details(JSONObject item) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(16), dp(20), 0);
        String year = item.optString("year");
        String original = item.optString("orig");
        if (!original.isEmpty() && !original.equalsIgnoreCase(item.optString("title"))) {
            TextView other = label(original, 16, Ui.FG);
            other.setPadding(0, 0, 0, dp(6));
            box.addView(other);
        }
        TextView info = label(year, 15, Ui.SOFT);
        box.addView(info);
        TextView summary = label(item.optString("overview"), 16, Ui.FG);
        summary.setPadding(0, dp(12), 0, dp(16));
        box.addView(summary);
        TextView trailer = button("Tráiler", false, () -> {});
        trailer.setVisibility(View.GONE);
        box.addView(trailer, -1, -2);
        box.addView(button("Guardar en pendientes", true, () -> GoogleLibraryActivity.open(this,item,GoogleShelf.WATCH)), -1, -2);
        box.addView(button("Ya la vi · Favoritos · Listas", false, () -> GoogleLibraryActivity.open(this,item,"manage")), -1, -2);
        box.addView(button("Ver ficha en TMDB ↗", false, () -> open(movieUrl(item))), -1, -2);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = Ui.dialog(this, item.optString("title")).setView(scroll).setNegativeButton("Volver", null).show();
        if (!fromWeb) {
            info.setText(year + "  ·  " + item.optInt("duration") + " min\n" + item.optString("director"));
            return;
        }
        requests.submit(() -> {
            try {
                JSONObject extra = GuestCatalog.details(this, item);
                String video = extra.optString("trailer");
                int duration = extra.optInt("runtime");
                String director = extra.optString("director");
                ui.post(() -> {
                    if (!dialog.isShowing() || isDestroyed()) return;
                    info.setText(year + (duration > 0 ? "  ·  " + duration + " min" : "") + (director.isEmpty() ? "" : "\n" + director));
                    if (video.matches("[a-zA-Z0-9_-]{11}")) {
                        trailer.setVisibility(View.VISIBLE);
                        trailer.setOnClickListener(v -> open("https://www.youtube.com/watch?v=" + video));
                    }
                });
            } catch (Exception ignored) { /* Keep the search result and direct link available. */ }
        });
    }

    private String movieUrl(JSONObject item) { return "https://www.themoviedb.org/movie/" + item.optInt("id"); }

    private void connect(JSONObject item) {
        Intent i = new Intent(this, WelcomeActivity.class).putExtra("fromExplore", true);
        try {
            if (item != null) i.putExtra("pending", GuestCatalog.pending(item).toString());
            startActivity(i);
        } catch (org.json.JSONException invalid) { Remind.toast(this, "No se pudo abrir la ficha."); }
    }

    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException missing) { Remind.toast(this, "No encontré un navegador"); }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("query", query.getText().toString());
        state.putInt("first", grid.getFirstVisiblePosition());
    }

    @Override protected void onDestroy() {
        revision++;
        requests.shutdownNow();
        images.shutdownNow();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private TextView label(String text, int size, int color) {
        TextView v = new TextView(this);
        v.setTextSize(size);
        v.setText(text);
        v.setTextColor(color);
        return v;
    }

    private TextView button(String text, boolean primary, Runnable click) {
        TextView v = label(text, 16, primary ? Ui.INK : Ui.LIVE);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setMinHeight(dp(48));
        v.setFocusable(true);
        if (primary) v.setBackground(Ui.round(Ui.LIVE, dp(24)));
        v.setOnClickListener(b -> click.run());
        return v;
    }

    private int dp(int val) { return Ui.dp(this, val); }

    private final class Posters extends BaseAdapter {
        public int getCount() { return movies.size(); }
        public JSONObject getItem(int i) { return movies.get(i); }
        public long getItemId(int i) { return getItem(i).optLong("id"); }
        public View getView(int index, View recycled, ViewGroup parent) {
            Card card = recycled instanceof Card ? (Card) recycled : new Card();
            card.bind(getItem(index));
            return card;
        }
    }

    private final class Card extends LinearLayout {
        final ImageView art = new ImageView(ExploreActivity.this);
        final TextView name = label("", 15, Ui.FG), year = label("", 14, Ui.DIM);
        final TextView initials = label("", 42, Ui.SOFT);
        final FrameLayout hero = new FrameLayout(ExploreActivity.this);

        Card() {
            super(ExploreActivity.this);
            setOrientation(VERTICAL);
            initials.setGravity(Gravity.CENTER);
            initials.setTypeface(Typeface.DEFAULT_BOLD);
            hero.addView(initials, -1, -1);
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            hero.addView(art, -1, -1);
            hero.setClipToOutline(true);
            addView(hero, -1, dp(224));
            name.setPadding(0, dp(8), 0, 0);
            name.setLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            addView(name, -1, -2);
            addView(year);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            hero.getLayoutParams().height = Math.max(1, width * 3 / 2);
            super.onMeasure(widthSpec, heightSpec);
        }

        void bind(JSONObject it) {
            String title = it.optString("title"), path = it.optString("poster");
            name.setText(title);
            year.setText(it.optString("year"));
            setContentDescription(title + " · " + year.getText());
            int[] colors = {0xff293645, 0xff322638, 0xff13372e, 0xff44302d};
            hero.setBackground(Ui.round(colors[it.optInt("id") % colors.length], dp(14)));
            initials.setText(title.isEmpty() ? "★" : title.substring(0, title.offsetByCodePoints(0, 1)));
            if (path.equals(art.getTag())) return;
            art.setTag(path);
            art.setImageDrawable(null);
            if (!path.matches("/[a-zA-Z0-9_-]+[.](jpg|png|webp)")) return;
            images.submit(() -> {
                if (isDestroyed()) return;
                Bitmap b = Img.get(ExploreActivity.this, path, "w342", 342);
                ui.post(() -> { if (!isDestroyed() && path.equals(art.getTag())) art.setImageBitmap(b); });
            });
        }
    }
}
