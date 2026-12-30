package com.lumacontrol.cine;

import android.accounts.AccountManager;
import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import org.json.JSONObject;

/** The Google account owns the library. TMDB remains a read-only catalog for this flow. */
public final class GoogleLibraryActivity extends Base {
    private static final int PICK = 401, GRANT = 402, CSV = 403, OLD = 404, EXPORT = 405, RESTORE = 406;
    private String name = "", id = "", tab = GoogleShelf.WATCH, pending = "";
    private boolean busy, watchImport, pendingHandled, dirty;
    private GoogleShelf library;
    private LinearLayout box, filters;
    private TextView status, action;
    private ListView list;
    private JSONObject selected;
    private int generation;
    private final java.util.concurrent.ExecutorService details=Ui.pool(1);
    private boolean stopped, oldest;

    static void open(Activity a, JSONObject raw, String field) {
        Intent i = new Intent(a, GoogleLibraryActivity.class);
        try {
            if (raw != null) i.putExtra("film",GoogleShelf.movie(raw).toString()).putExtra("field",field);
            a.startActivity(i);
        } catch (Exception e) { Remind.toast(a,"No se pudo abrir la ficha."); }
    }

    @Override boolean dark() { return true; }
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null) {
            name = saved.getString("chosen","");
            pendingHandled = saved.getBoolean("handled");
            oldest = saved.getBoolean("oldest");
            watchImport = saved.getBoolean("watch");
            tab = saved.getString("tab",tab);
        }
        try {
            if (getIntent().hasExtra("film")) {
                selected = GoogleShelf.movie(new JSONObject(getIntent().getStringExtra("film")));
                pending = getIntent().getStringExtra("field");
            }
        } catch (Exception invalid) { finish(); return; }
        id = GoogleStore.owner(this);
        if (id.isEmpty()) landing();
        else {
            name = GoogleStore.account(this);
            content();
            load();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("chosen",name);
        out.putBoolean("watch",watchImport);
        out.putBoolean("oldest",oldest);
        out.putBoolean("handled",pendingHandled);
        out.putString("tab",tab);
    }

    @Override protected void onStop() { stopped=true; super.onStop(); }
    @Override protected void onResume() {
        super.onResume();
        if (!id.isEmpty() && !id.equals(GoogleStore.owner(this))) { finish(); return; }
        if (stopped && !busy && library != null && alive()) load();
        stopped=false;
    }

    @Override protected void onDestroy() { generation++; details.shutdownNow(); super.onDestroy(); }

    private int dp(int n) { return Ui.dp(this,n); }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, int size, int color) {
        TextView t = Ui.text(this,s,size,color);
        t.setLineSpacing(dp(2),1f);
        return t;
    }

    private TextView button(String s, Runnable click) {
        TextView b = text(s,15,Ui.LIVE);
        b.setMinHeight(dp(48));
        b.setPadding(dp(12),dp(8),dp(12),dp(8));
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void frame() {
        box = column();
        box.setPadding(dp(18),dp(5),dp(18),dp(10));
        box.setBackgroundColor(Ui.BG);
        box.addView(Ui.backBar(this,"Mi biblioteca"));
        status = text("",14,Ui.SOFT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(0,dp(10),0,dp(12));
    }

    private void landing() {
        frame();
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(Ui.BG);
        sc.addView(box);
        setContentView(sc);
        box.addView(new MovieLogo(this),-1,dp(108));
        TextView title = text("Tu cine, también en tu próximo teléfono",28,Ui.FG);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);
        TextView intro = text("Guarda tu historial, pendientes, favoritos y listas. Al entrar con la misma cuenta en otro teléfono, aparecerán automáticamente.",17,Ui.FG);
        intro.setPadding(0,dp(14),0,dp(18));
        box.addView(intro);
        if (selected != null) box.addView(text(label(selected),16,Ui.LIVE));
        box.addView(text("Google te pedirá acceso al espacio privado de MOVIE FILMS en Drive. La app no puede leer tus otros archivos con este permiso. No necesitas cuenta ni clave de TMDB.",15,Ui.SOFT));
        box.addView(status);
        action = button("Continuar con Google",this::pick);
        action.setTextColor(0xff1f1f1f);
        action.setBackground(Ui.round(0xffffffff,dp(26)));
        action.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.google_sign_in,0,0,0);
        action.setPadding(dp(5),dp(5),dp(36),dp(5));
        box.addView(action,-1,-2);
        box.addView(button("Seguir explorando",this::finish),-1,-2);
        box.addView(button("Cómo se usan tus datos",this::privacy),-1,-2);
    }

    private void privacy() {
        Ui.dialog(this, "Cómo se usan tus datos").setMessage(
                "Tu dirección de Google identifica la cuenta en este teléfono. Guardamos el historial, las fechas, las notas y las listas en el teléfono y en el espacio privado de MOVIE FILMS en tu Drive. Solo usamos esos datos para mostrar y sincronizar tu biblioteca." + "\n\n"
                + "El catálogo consulta TMDB por título, año, idioma o identificador. Para buscar dónde ver una película puede recibir el país, las plataformas elegidas y el tiempo disponible. Tus listas y el archivo CSV se quedan fuera del catálogo." + "\n\n"
                + "Cerrar sesión oculta la copia local. Para eliminarla, borra los datos de la app en Android. Puedes revocar el acceso en tu cuenta de Google y eliminar los datos de la aplicación en los ajustes de Drive. Si los eliminas, un teléfono nuevo no podrá recuperarlos.")
                .setPositiveButton("Entendido", null).show();
    }

    private void pick() {
        if (busy) return;
        busy = true;
        try {
            startActivityForResult(AccountManager.newChooseAccountIntent(null,null,
                    new String[]{"com.google"},null,null,null,null),PICK);
        } catch (Exception e) { fail("Necesitas Google Play Services y una cuenta de Google en el teléfono."); }
    }

    private void authorize() {
        if (name.isEmpty()) { fail("Elige una cuenta de Google."); return; }
        busy = true;
        status.setText("Conectando con Google…");
        Identity.getAuthorizationClient(this).authorize(GoogleStore.request(name))
                .addOnSuccessListener(result -> {
                    if (!alive()) return;
                    try {
                        if (result.hasResolution()) startIntentSenderForResult(result.getPendingIntent().getIntentSender(),
                                GRANT,null,0,0,0);
                        else authorized(result);
                    } catch (Exception e) { denied(); }
                }).addOnFailureListener(e -> { if (alive()) denied(); });
    }

    private boolean alive() { return !isFinishing() && !isDestroyed() && Profiles.current(this); }
    private void denied() { fail("No se pudo conectar con Google. Comprueba el permiso de Drive y vuelve a intentarlo."); }
    private void fail(String hint) { busy = false; status.setText(hint); }

    @Override protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req,code,data);
        if (!alive()) return;
        if (code != RESULT_OK || data == null) { fail("Cancelado. No se hicieron cambios."); return; }
        if (req == PICK) {
            String chosen = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
            if (chosen == null || !"com.google".equals(data.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE))) { denied(); return; }
            name = chosen;
            authorize();
        } else if (req == GRANT) {
            try { authorized(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)); }
            catch (Exception e) { denied(); }
        } else if (req==EXPORT && data.getData()!=null) export(data.getData());
        else if (req==RESTORE && data.getData()!=null) reviewCopy(data.getData(),false);
        else if ((req == CSV || req == OLD) && data.getData() != null) review(data.getData(),req == CSV);
    }

    private void authorized(AuthorizationResult result) {
        String token = result.getAccessToken();
        if (token == null || token.isEmpty()) { denied(); return; }
        if (!id.isEmpty()) { refresh(token); return; }
        status.setText("Recuperando tu biblioteca…");
        String chosen = name;
        GoogleStore.IO.execute(() -> {
            try {
                if (!alive()) return;
                GoogleStore.Snapshot restored = GoogleStore.login(this,chosen,token);
                runOnUiThread(() -> {
                    if (!alive()) return;
                    id = GoogleStore.owner(this);
                    content();
                    display(restored);
                    pendingAction();
                });
            } catch (Exception err) { runOnUiThread(() -> { if (alive()) denied(); }); }
        });
    }

    private void content() {
        frame();
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView account = text(name,14,Ui.SOFT);
        account.setMaxLines(2);
        header.addView(account,new LinearLayout.LayoutParams(0,-2,1));
        header.addView(button("Opciones",this::menu));
        box.addView(header);
        box.addView(status);
        HorizontalScrollView sc = new HorizontalScrollView(this);
        sc.setHorizontalScrollBarEnabled(false);
        filters = new LinearLayout(this);
        sc.addView(filters);
        box.addView(sc);
        list = new ListView(this);
        list.setDividerHeight(dp(1));
        list.setPadding(0,dp(10),0,0);
        box.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        TextView empty = text("Busca una película y elige qué quieres guardar. También puedes importar tu historial desde Opciones.",16,Ui.SOFT);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(10),0,dp(10),0);
        box.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        list.setEmptyView(empty);
        box.addView(button("Explorar películas", () -> {
            startActivity(new Intent(this, ExploreActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        }));
        setContentView(box);
    }

    private void load() {
        busy = true;
        String bound = id;
        status.setText("Recuperando tu biblioteca…");
        GoogleStore.IO.execute(() -> {
            try {
                GoogleStore.Snapshot snapshot = GoogleStore.load(this,bound);
                runOnUiThread(() -> {
                    if (!alive() || !bound.equals(GoogleStore.owner(this))) return;
                    display(snapshot);
                    if (!pendingHandled && selected != null && GoogleShelf.WATCH.equals(pending) && !library.flag(selected,pending)) {
                        pendingAction();
                    } else {
                        refresh(null);
                        pendingAction();
                    }
                });
            } catch (Exception e) { runOnUiThread(() -> { if (alive()) fail("No pude abrir los datos locales. Conserva tu copia."); }); }
        });
    }

    private void pendingAction() {
        if (pendingHandled || selected == null) return;
        pendingHandled = true;
        if (GoogleShelf.WATCH.equals(pending)) {
            if (library.flag(selected,pending)) { tab=pending; draw(); manage(selected); }
            else { tab=pending; edit(s -> s.change(selected,GoogleShelf.WATCH,true)); }
        } else manage(selected);
    }

    private void display(GoogleStore.Snapshot state) {
        library = state.shelf;
        dirty = state.dirty;
        busy = false;
        status.setText(dirty ? "Guardado en el teléfono · Sincronización pendiente" + lastSync() :
                lastSync().isEmpty() ? "Guardado en el teléfono" : "Sincronizado con Google Drive" + lastSync());
        draw();
    }

    private String lastSync() {
        long when=GoogleStore.lastSync(this,id);
        if (when<=0) return "";
        return "\n" + "Última sincronización" + " · " + java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(new Date(when));
    }

    private void refresh(String token) {
        String bound = id;
        int version = ++generation;
        busy = false;
        status.setText("Sincronizando…");
        GoogleStore.IO.execute(() -> {
            try {
                GoogleStore.Snapshot updated = GoogleStore.sync(this,bound,token);
                runOnUiThread(() -> {
                    if (alive() && version == generation && bound.equals(GoogleStore.owner(this))) display(updated);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (alive() && version == generation) fail((dirty ? "Guardado en el teléfono · Sincronización pendiente" : "Sin conexión a Drive. Reintenta desde Opciones.") + lastSync());
                });
            }
        });
    }

    private void edit(GoogleStore.Mutation change) { edit(change, false); }

    private void edit(GoogleStore.Mutation change, boolean importing) {
        if (busy || library == null) return;
        busy = true;
        String bound = id;
        int version = ++generation;
        status.setText(importing ? "Copiando tu biblioteca…" : "Guardando…");
        GoogleStore.IO.execute(() -> {
            try {
                GoogleStore.Snapshot local = GoogleStore.edit(this,bound,change);
                runOnUiThread(() -> {
                    if (!alive() || version != generation || !bound.equals(GoogleStore.owner(this))) return;
                    display(local);
                    refresh(null);
                });
            } catch (Exception e) {
                runOnUiThread(() -> { if (alive() && version == generation && bound.equals(GoogleStore.owner(this)))
                    fail(importing ? "No se pudo copiar la biblioteca completa. Revisa tu conexión y el acceso a TMDB. Los datos originales siguen en este teléfono." : "No se guardó el cambio. Revisa el espacio disponible."); });
            }
        });
    }

    private static String label(JSONObject film) {
        String year = film.optString("year");
        return film.optString("title") + (year.isEmpty() ? "" : "  ·  " + year);
    }

    private void draw() {
        Map<String,String> names = new LinkedHashMap<>();
        names.put(GoogleShelf.WATCH,"Watchlist");
        names.put(GoogleShelf.VIEW,"Historial");
        names.put(GoogleShelf.FAV,"Favoritos");
        names.put(GoogleShelf.SCORE,"Mis notas");
        names.putAll(library.collections());
        if (!names.containsKey(tab)) tab = GoogleShelf.WATCH;
        filters.removeAllViews();
        List<JSONObject> rows;
        try { rows = library.rows(tab); }
        catch (Exception invalid) { fail("No pude abrir los datos locales. Conserva tu copia."); return; }
        for (Map.Entry<String,String> entry : names.entrySet()) {
            String key = entry.getKey();
            boolean current = tab.equals(key);
            String caption = entry.getValue() + (current ? " · " + rows.size() : "");
            TextView chip = button(caption,() -> { tab=key; draw(); });
            chip.setSelected(current);
            chip.setTextColor(current ? Ui.INK : Ui.FG);
            chip.setBackground(Ui.round(current ? Ui.LIVE : Ui.CARD, dp(21)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,-2);
            lp.rightMargin = dp(6);
            filters.addView(chip,lp);
            if (current && GoogleShelf.WATCH.equals(key)) {
                if (oldest) Collections.reverse(rows);
                filters.addView(button((oldest ? "Más antiguas" : "Más recientes")+"  ▾", () ->
                        Ui.dialog(this,"Orden en la biblioteca").setSingleChoiceItems(new String[]{"Más recientes","Más antiguas"},
                            oldest ? 1 : 0, (d,w) -> { d.dismiss(); oldest=w==1; draw(); }).show()));
            }
            if (current) chip.post(() -> chip.requestRectangleOnScreen(new android.graphics.Rect(0,0,chip.getWidth(),chip.getHeight()),true));
        }
        filters.addView(button("+ Lista",() -> newList(null)));
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return rows.size(); }
            public JSONObject getItem(int position) { return rows.get(position); }
            public long getItemId(int position) { return position; }
            public View getView(int position, View recycled, ViewGroup parent) {
                TextView row = recycled == null ? text("",16,Ui.FG) : (TextView)recycled;
                JSONObject item = getItem(position);
                String when = item.optString("date");
                String detail = when.isEmpty() ? "" : "\n" + ("?".equals(when) ? "Sin fecha" : when);
                double rating = library.rating(item);
                row.setText(label(item) + detail + (rating > 0 ? "   ★ " + rating + "/10" : ""));
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinHeight(dp(60));
                row.setPadding(dp(6),dp(12),dp(6),dp(12));
                return row;
            }
        });
        list.setOnItemClickListener((p,v,i,key) -> { if (!busy) manage(rows.get(i)); });
    }

    private void manage(JSONObject film) {
        if (library == null) return;
        boolean watch = library.flag(film,GoogleShelf.WATCH), fav = library.flag(film,GoogleShelf.FAV);
        String today = LocalDate.now().toString();
        String field = film.optString("field");
        List<String> options = new ArrayList<>(Arrays.asList(
                watch ? "Quitar de pendientes" : "Guardar en pendientes",
                "Ya la vi", fav ? "Quitar de favoritos" : "Añadir a favoritos",
                "Mi nota", "Mis listas", "Buscar en el catálogo"));
        if (field.startsWith(GoogleShelf.VIEW)) options.add("Quitar esta vista del historial");
        Ui.dialog(this,label(film)).setItems(options.toArray(new String[0]), (d, pos) -> {
            if (pos == 0) edit(s -> s.change(film, GoogleShelf.WATCH, !watch));
            if (pos == 1) {
                Ui.dialog(this,"Ya la vi").setItems(new String[]{"Hoy","Elegir fecha","No recuerdo cuándo"}, (a,index) -> {
                    if (index == 1) {
                        LocalDate date = LocalDate.now();
                        android.app.DatePickerDialog calendar = new android.app.DatePickerDialog(this,
                                (p,y,m,day) -> watched(film,LocalDate.of(y,m+1,day).toString()),
                                date.getYear(),date.getMonthValue()-1,date.getDayOfMonth());
                        calendar.getDatePicker().setMaxDate(System.currentTimeMillis());
                        calendar.show();
                    } else watched(film,index == 0 ? today : "");
                }).show();
            }
            if (pos == 2) edit(s -> s.change(film,GoogleShelf.FAV,!fav));
            if (pos == 3) {
                String[] notes = new String[21];
                notes[0] = "Sin nota";
                for (int k=1; k<=20; k++) notes[k] = (k/2.0) + " / 10";
                Ui.dialog(this,"Mi nota").setSingleChoiceItems(notes,(int)(2*library.rating(film)),(a,i) -> {
                    a.dismiss();
                    edit(s -> s.change(film,GoogleShelf.SCORE,i/2.0));
                }).show();
            }
            if (pos == 4) chooseList(film);
            if (pos == 5) {
                String key=film.optString("key");
                if (key.startsWith("movie:") && Long.parseLong(key.substring(6))<=Integer.MAX_VALUE) {
                    try {
                        JSONObject exact=GoogleShelf.movie(film).put("type","movie").put("id",Integer.parseInt(key.substring(6)));
                        GuestDetails.show(this,exact,details,() -> {});
                    } catch (Exception invalid) { Remind.toast(this,"No se pudo abrir la ficha."); }
                } else startActivity(new Intent(this,ExploreActivity.class)
                        .putExtra("find",film.optString("title") + " " + film.optString("year")));
            }
            if (pos == 6) edit(s -> s.change(film,field,false));
        }).show();
    }

    private void watched(JSONObject film, String day) {
        tab = GoogleShelf.VIEW;
        edit(s -> s.view(film,day,0));
    }

    private void chooseList(JSONObject film) {
        Map<String,String> lists = library.collections();
        String[] keys = lists.keySet().toArray(new String[0]);
        if (keys.length == 0) { newList(film); return; }
        boolean[] checks = new boolean[keys.length];
        for (int i=0; i<keys.length; i++) checks[i] = library.flag(film,keys[i]);
        boolean[] original = checks.clone();
        Ui.dialog(this,"Mis listas").setMultiChoiceItems(lists.values().toArray(new String[0]),checks,
                (d,i,value) -> checks[i] = value).setPositiveButton("Guardar",(d,i) -> edit(s -> {
                    for (int k=0; k<keys.length; k++) if (original[k] != checks[k]) s.change(film,keys[k],checks[k]);
                })).setNeutralButton("+ Lista",(d,i) -> newList(film)).setNegativeButton("Cancelar",null).show();
    }

    private void newList(JSONObject film) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setHint("Nombre de la lista");
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        Ui.dialog(this,"Nueva lista").setView(field).setNegativeButton("Cancelar",null)
                .setPositiveButton("Crear",(d,which) -> {
                    String title = field.getText().toString().trim();
                    if (title.isEmpty()) return;
                    String key = GoogleShelf.LIST + UUID.randomUUID();
                    tab = key;
                    edit(s -> {
                        s.change(null,key,title);
                        if (film != null) s.change(film,key,true);
                    });
                }).show();
    }

    private void export(android.net.Uri uri) {
        busy=true;
        String bound=id;
        int version=++generation;
        GoogleStore.IO.execute(() -> {
            try {
                byte[] data=GoogleStore.load(this,bound).shelf.encode().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                if (!alive() || !bound.equals(GoogleStore.owner(this))) return;
                try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if (out==null) throw new IOException();
                    out.write(data);
                }
                runOnUiThread(() -> {
                    if (alive() && version==generation && bound.equals(GoogleStore.owner(this))) {
                        busy=false;
                        Remind.toast(this,"Copia guardada");
                    }
                });
            } catch (Exception e) { runOnUiThread(() -> {
                if (alive() && version==generation) fail("No pude guardar la copia.");
            }); }
        });
    }

    private void reviewCopy(android.net.Uri uri, boolean profile) {
        busy=true;
        String bound=id;
        int version=++generation;
        status.setText("Leyendo…");
        GoogleStore.IO.execute(() -> {
            try {
                GoogleStore.Snapshot state=GoogleStore.load(this,bound);
                GoogleShelf incoming=new GoogleShelf(GoogleStore.device(this));
                if (profile) ShelfMigration.fromProfile(this,incoming);
                else try (InputStream in=getContentResolver().openInputStream(uri)) {
                    incoming.merge(DriveVault.read(in));
                }
                int changes=state.shelf.copy().importMissing(incoming);
                String details=(profile ? "TMDB · "+Store.s(this,"user",Store.s(this,"account")) : "Copia de MOVIE FILMS")
                        +"\nGoogle · "+name+"\n\n"+"Pendientes"+" · "+incoming.rows(GoogleShelf.WATCH).size()
                        +"\n"+"Historial"+" · "+incoming.rows(GoogleShelf.VIEW).size()
                        +"\n"+"Favoritos"+" · "+incoming.rows(GoogleShelf.FAV).size()
                        +"\n"+"Mis notas"+" · "+incoming.rows(GoogleShelf.SCORE).size()
                        +"\n"+"Mis listas"+" · "+incoming.collections().size()
                        +"\n\n"+"Datos nuevos"+" · "+changes+"\n"+"Se conservarán tus cambios y descartes de Google.";
                runOnUiThread(() -> {
                    if (!alive() || version!=generation || !bound.equals(GoogleStore.owner(this))) return;
                    display(state);
                    android.app.AlertDialog.Builder review=Ui.dialog(this,"Revisar importación").setMessage(details)
                            .setNegativeButton("Cancelar",null);
                    if (changes>0) review.setPositiveButton("Importar",(d,w) -> edit(s -> s.importMissing(incoming),true));
                    review.show();
                });
            } catch (Exception e) { runOnUiThread(() -> {
                if (alive() && version==generation) fail("No se pudo leer la copia completa. No se hicieron cambios.");
            }); }
        });
    }

    private void menu() {
        if (busy) return;
        List<String> actions = new ArrayList<>(Arrays.asList("Sincronizar ahora","Importar vistas y notas","Importar pendientes",
                "Recuperar una copia de Luma Cine","Cerrar sesión","Cómo se usan tus datos",
                "Exportar mi biblioteca","Recuperar copia de MOVIE FILMS"));
        if (Tmdb.connected(this)) {
            actions.add("Traer mi biblioteca de este teléfono");
            actions.add(GoogleStore.preferred(this) ? "Usar TMDB al iniciar" : "Usar Google al iniciar");
        }
        Ui.dialog(this,"Mi biblioteca").setItems(actions.toArray(new String[0]), (d,i) -> {
            if (i == 0) { if (library == null) load(); else { generation++; authorize(); } return; }
            if (i == 4) { logout(); return; }
            if (library == null) return;
            if (i == 5) { privacy(); return; }
            if (i == 6) {
                Ui.dialog(this,"Exportar mi biblioteca").setMessage("El archivo incluye tu historial, notas y listas. Elige un lugar privado.")
                        .setPositiveButton("Guardar",(dlg,n) -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                            .putExtra(Intent.EXTRA_TITLE,"MovieFilms-"+LocalDate.now()+".json"),EXPORT))
                        .setNegativeButton("Cancelar",null).show();
                return;
            }
            if (i == 7) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json"),RESTORE);
                return;
            }
            if (i == 8) { reviewCopy(null,true); return; }
            if (i == 9) {
                Ui.dialog(this,actions.get(i)).setMessage("Cada perfil conserva sus datos. Los cambios en TMDB y Google se guardan por separado.")
                        .setPositiveButton("Continuar",(dlg,n) -> {
                            if (!alive() || !id.equals(GoogleStore.owner(this))) return;
                            GoogleStore.prefer(this,!GoogleStore.preferred(this));
                            startActivity(new Intent(this,HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                        }).setNegativeButton("Cancelar",null).show();
                return;
            }
            watchImport = i == 2;
            Ui.dialog(this,actions.get(i)).setMessage(i == 3 ? "Selecciona una copia JSON propia. Se recuperará el diario disponible, sin claves ni sesiones." :
                    "Elige un CSV de Letterboxd o IMDb. El archivo se lee aquí. Solo se enviarán a tu Drive los títulos y datos de la biblioteca.")
                    .setPositiveButton("Elegir archivo",(dlg,n) -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), i == 3 ? OLD : CSV))
                    .setNegativeButton("Cancelar",null).show();
        }).show();
    }

    private void review(android.net.Uri uri, boolean csv) {
        busy = true;
        boolean watch = watchImport;
        String bound = id;
        status.setText("Leyendo…");
        GoogleStore.IO.execute(() -> {
            try {
                GoogleStore.Mutation operation;
                String summary;
                if (csv) {
                    HistoryCsv data;
                    try (Reader reader = new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(uri),"UTF-8"))) {
                        data = HistoryCsv.read(reader,watch);
                    }
                    if (data.entries.isEmpty()) throw new IOException();
                    operation = s -> s.importCsv(data,watch);
                    summary = (watch ? "Pendientes" : "Historial") + " · " + data.entries.size() + "\n"
                            + "Filas omitidas" + " · " + data.skipped + "\n\n" + data.entries.get(0).label();
                } else {
                    JSONObject old = Backup.inspect(this,uri);
                    int count = new org.json.JSONArray(old.optString("diary","[]")).length();
                    if (count == 0) throw new IOException();
                    operation = s -> ShelfMigration.diary(s,old.optString("diary"));
                    summary = "Entradas en el diario" + " · " + count;
                }
                runOnUiThread(() -> {
                    if (!alive() || !bound.equals(GoogleStore.owner(this))) return;
                    busy = false;
                    status.setText("");
                    Ui.dialog(this,"Revisar importación").setMessage(summary + "\n\n" + "Se guardará en Google Drive" + " · " + name)
                            .setNegativeButton("Cancelar",null)
                            .setPositiveButton("Importar",(d,i) -> { tab=csv && watch ? GoogleShelf.WATCH : GoogleShelf.VIEW; edit(operation); }).show();
                });
            } catch (Exception invalid) { runOnUiThread(() -> { if (alive()) fail("No encontré datos válidos en el archivo."); }); }
        });
    }

    private void logout() {
        Ui.dialog(this,"Cerrar sesión").setMessage(dirty ?
                "Quedan cambios en este teléfono. Sincroniza antes de cambiar de dispositivo." :
                "Tus listas e historial seguirán disponibles en tu cuenta de Google.")
                .setPositiveButton("Cerrar sesión",(d,w) -> {
                    busy=true;
                    generation++;
                    GoogleStore.IO.execute(() -> {
                        try {
                            GoogleStore.logout(this,id);
                            runOnUiThread(() -> startActivity(new Intent(this,HomeActivity.class)
                                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK)));
                        } catch (Exception failure) { runOnUiThread(() -> fail("No se pudo cerrar sesión.")); }
                    });
                }).setNegativeButton("Cancelar",null).show();
    }
}
