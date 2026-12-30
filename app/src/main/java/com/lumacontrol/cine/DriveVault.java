package com.lumacontrol.cine;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Only appDataFolder. One writer per installation; other devices' snapshots are never replaced. */
final class DriveVault {
    static final String SCOPE = "https://www.googleapis.com/auth/drive.appdata";
    private static final String FILES = "/drive/v3/files", UPLOAD = "/upload/drive/v3/files";
    private static final String PREFIX = "lumacine-library-v1-";
    private final Transport transport;
    interface Transport { String call(String path, String type, byte[] data, boolean patch) throws Exception; }

    DriveVault(Transport transport) { this.transport = transport; }

    static DriveVault authorized(String token) throws IOException {
        if (token == null || token.isEmpty()) throw new IOException();
        return new DriveVault((path, type, data, patch) -> {
            HttpURLConnection c = (HttpURLConnection)new URL("https://www.googleapis.com" + path).openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setConnectTimeout(12000);
                c.setReadTimeout(24000);
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Accept", "application/json");
                if (data != null) {
                    c.setRequestMethod("POST");
                    if (patch) c.setRequestProperty("X-HTTP-Method-Override", "PATCH");
                    c.setRequestProperty("Content-Type", type);
                    c.setFixedLengthStreamingMode(data.length);
                    c.setDoOutput(true);
                    try (OutputStream out = c.getOutputStream()) { out.write(data); }
                }
                int code = c.getResponseCode();
                if (code < 200 || code > 299) throw new IOException("Drive " + code);
                try (InputStream in = c.getInputStream()) { return read(in); }
            } finally { c.disconnect(); }
        });
    }

    static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        for (int n; (n = in.read(buffer)) != -1; ) {
            if (n + out.size() > GoogleShelf.MAX_BYTES) throw new IOException("Too large");
            out.write(buffer,0,n);
        }
        return out.toString("UTF-8");
    }

    private String get(String path) throws Exception { return transport.call(path,null,null,false); }

    String owner() throws Exception {
        JSONObject account = new JSONObject(get("/drive/v3/about?fields=user(permissionId)"));
        String id = account.getJSONObject("user").getString("permissionId");
        if (!id.matches("[a-zA-Z0-9_-]{1,100}") || id.equals("null")) throw new IOException();
        return id;
    }

    GoogleShelf sync(String expected, GoogleShelf source, boolean dirty) throws Exception {
        if (!expected.equals(owner())) throw new IOException("Different account");
        GoogleShelf all = source.copy();
        String mine = PREFIX + source.device + ".json", existing = null;
        String path = FILES + "?spaces=appDataFolder&fields=nextPageToken,incompleteSearch,files(id,name)"
                + "&pageSize=100&q=" + Net.enc("trashed = false and name contains '" + PREFIX + "'");
        Set<String> tokens = new HashSet<>();
        String cursor = "";
        do {
            if (!tokens.add(cursor)) throw new IOException();
            JSONObject page = new JSONObject(get(path + (cursor.isEmpty() ? "" : "&pageToken=" + Net.enc(cursor))));
            if (page.optBoolean("incompleteSearch")) throw new IOException();
            JSONArray entries = page.getJSONArray("files");
            for (int i=0; i<entries.length(); i++) {
                JSONObject f = entries.getJSONObject(i);
                String id = f.getString("id"), name = f.getString("name");
                if (!name.startsWith(PREFIX) || !name.endsWith(".json")) continue;
                if (!id.matches("[A-Za-z0-9_-]{1,255}")) throw new IOException();
                all.merge(get(FILES + "/" + id + "?alt=media"));
                if (mine.equals(name)) existing = id;
            }
            cursor = page.optString("nextPageToken");
        } while (!cursor.isEmpty());
        if (dirty) upload(mine, existing, all.encode());
        return all;
    }

    private void upload(String name, String existing, String json) throws Exception {
        String response;
        if (existing == null) {
            String boundary = "luma" + UUID.randomUUID();
            JSONObject meta = new JSONObject().put("name", name).put("parents", new JSONArray().put("appDataFolder"))
                    .put("mimeType","application/json");
            String body = "--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                    + meta + "\r\n--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                    + json + "\r\n--" + boundary + "--\r\n";
            response = transport.call(UPLOAD + "?uploadType=multipart&fields=id",
                    "multipart/related; boundary=" + boundary,body.getBytes(StandardCharsets.UTF_8),false);
        } else {
            response = transport.call(UPLOAD + "/" + existing + "?uploadType=media&fields=id",
                    "application/json; charset=UTF-8",json.getBytes(StandardCharsets.UTF_8),true);
        }
        String id = new JSONObject(response).getString("id");
        if (id.isEmpty() || existing != null && !existing.equals(id)) throw new IOException();
    }
}
