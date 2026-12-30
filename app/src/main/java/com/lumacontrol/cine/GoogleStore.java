package com.lumacontrol.cine;

import android.accounts.Account;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Work is serialized so a delayed response never overwrites a later local edit. */
final class GoogleStore {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final int JOB = 682;
    private static SharedPreferences state(Context c) {
        return c.getSharedPreferences("movieFilms.Google" + Profiles.scope(c), Context.MODE_PRIVATE);
    }
    static long lastSync(Context c, String id) { return state(c).getLong("sync_"+id,0); }
    static boolean preferred(Context c) {
        return connected(c) && owner(c).equals(state(c).getString("primary",""));
    }
    static boolean catalogHome(Context c) { return !Tmdb.connected(c) || preferred(c); }
    static int watchCount(Context c) { return state(c).getInt("watch_"+owner(c),-1); }
    private static void updateWidget(Context c, String id, GoogleShelf shelf) {
        if (!id.equals(owner(c))) return;
        try {
            int n=shelf.rows(GoogleShelf.WATCH).size();
            if (watchCount(c)==n) return;
            state(c).edit().putInt("watch_"+id,n).apply();
            if (catalogHome(c)) CineWidget.refresh(c);
        } catch (Exception ignored) { }
    }
    static void prefer(Context c, boolean enabled) {
        if (!Profiles.current(c) || !connected(c)) return;
        state(c).edit().putString("primary",enabled ? owner(c) : "").apply();
        CineWidget.refresh(c);
    }
    static String owner(Context c) { return state(c).getString("owner",""); }
    static String account(Context c) { return state(c).getString("account",""); }
    static boolean connected(Context c) { return !owner(c).isEmpty() && !account(c).isEmpty(); }
    static String device(Context c) throws IOException {
        SharedPreferences p = state(c);
        if (!p.contains("device") && !p.edit().putString("device", UUID.randomUUID().toString()).commit()) throw new IOException();
        return p.getString("device","");
    }

    static AuthorizationRequest request(String name) {
        return AuthorizationRequest.builder().setAccount(new Account(name, "com.google"))
                .setRequestedScopes(Collections.singletonList(new Scope(DriveVault.SCOPE))).build();
    }


    private static void check(Context c, String id) throws IOException {
        if (id.isEmpty() || !Profiles.current(c) || !owner(c).equals(id)) throw new IOException("Account changed");
    }

    static final class Snapshot {
        final GoogleShelf shelf;
        final boolean dirty;
        Snapshot(GoogleShelf shelf, boolean dirty) { this.shelf=shelf; this.dirty=dirty; }
    }

    private static AtomicFile file(Context c, String id) throws IOException {
        if (!id.matches("[a-zA-Z0-9_-]{1,100}")) throw new IOException();
        return new AtomicFile(new File(Profiles.files(c), "drive-" + id + ".json"));
    }

    private static Snapshot read(Context c, String id) throws Exception {
        AtomicFile target = file(c,id);
        GoogleShelf shelf = new GoogleShelf(device(c));
        try (InputStream in = target.openRead()) {
            String json = DriveVault.read(in);
            shelf.merge(json);
            return new Snapshot(shelf,new JSONObject(json).getBoolean("pending"));
        } catch (FileNotFoundException missing) {
            if (target.getBaseFile().exists()) throw missing;
            return new Snapshot(shelf,false);
        }
    }

    static Snapshot load(Context c, String id) throws Exception {
        check(c,id);
        return read(c,id);
    }

    private static void write(Context c, String id, GoogleShelf shelf, boolean pending) throws Exception {
        String json = new JSONObject(shelf.encode()).put("pending",pending).toString();
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > GoogleShelf.MAX_BYTES) throw new IOException();
        AtomicFile f = file(c,id);
        FileOutputStream out = f.startWrite();
        try { out.write(bytes); f.finishWrite(out); }
        catch (Exception e) { f.failWrite(out); throw e; }
    }

    static Snapshot login(Context c, String name, String token) throws Exception {
        if (!Profiles.current(c) || connected(c)) throw new IOException();
        DriveVault drive = DriveVault.authorized(token);
        String id = drive.owner();
        Snapshot local = read(c,id);
        GoogleShelf restored = drive.sync(id,local.shelf,local.dirty);
        if (!Profiles.current(c) || connected(c)) throw new IOException();
        write(c,id,restored,false);
        if (!state(c).edit().putString("owner",id).putString("account",name).putLong("sync_"+id,System.currentTimeMillis()).commit()) throw new IOException();
        updateWidget(c,id,restored);
        return new Snapshot(restored,false);
    }

    interface Mutation { void apply(GoogleShelf library) throws Exception; }

    static Snapshot edit(Context c, String id, Mutation mutation) throws Exception {
        GoogleShelf lib = load(c,id).shelf;
        mutation.apply(lib);
        check(c,id);
        write(c,id,lib,true);
        schedule(c);
        updateWidget(c,id,lib);
        return new Snapshot(lib,true);
    }

    static Snapshot sync(Context c, String id, String token) throws Exception {
        Snapshot local = load(c,id);
        if (token == null) {
            AuthorizationResult auth = Tasks.await(Identity.getAuthorizationClient(c).authorize(request(account(c))),
                    30, TimeUnit.SECONDS);
            if (auth.hasResolution()) throw new IOException("Permission required");
            token = auth.getAccessToken();
        }
        check(c,id);
        GoogleShelf merged = DriveVault.authorized(token).sync(id,local.shelf,local.dirty);
        check(c,id);
        write(c,id,merged,false);
        state(c).edit().putLong("sync_"+id,System.currentTimeMillis()).apply();
        updateWidget(c,id,merged);
        return new Snapshot(merged,false);
    }

    static void logout(Context c, String id) throws Exception {
        check(c,id);
        if (!state(c).edit().remove("owner").remove("account").remove("primary").remove("watch_"+id).commit()) throw new IOException();
        c.getSystemService(JobScheduler.class).cancel(JOB);
        CineWidget.refresh(c);
    }

    static void schedule(Context c) {
        if (!connected(c) || !Profiles.current(c)) return;
        try {
            JobScheduler jobs = c.getSystemService(JobScheduler.class);
            if (jobs.getPendingJob(JOB) == null)
                jobs.schedule(new JobInfo.Builder(JOB, new ComponentName(c, GoogleSyncJob.class))
                        .setMinimumLatency(12000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true).setBackoffCriteria(60000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
        } catch (RuntimeException ignored) { /* A pending edit retries on the next app start. */ }
    }
}
