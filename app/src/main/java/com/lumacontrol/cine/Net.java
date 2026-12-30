package com.lumacontrol.cine;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Tiny HTTP helper (no libraries, like the other Luma apps). */
final class Net {
    // Internal route, never handed to an external app or written to a request URL.
    static final String CATALOG = "luma-catalog:";
    static final String UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36";

    /** GETs are tried again once (after a short pause) if the network hiccups or the server is busy. */
    static byte[] req(String method, String url, String body, String... headers) throws IOException {
        try { return once(method, url, body, headers); }
        catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            boolean retry = !"GET".equals(method) ? false : !m.startsWith("HTTP ") || m.startsWith("HTTP 5") || m.startsWith("HTTP 429");
            if (!retry || url.contains("rapidapi")) throw e;
            try { Thread.sleep(m.startsWith("HTTP 429") ? 1500 : 600); } catch (InterruptedException ie) { throw e; }
            return once(method, url, body, headers);
        }
    }

    static byte[] once(String method, String url, String body, String... headers) throws IOException {
        boolean relay = url.startsWith(CATALOG);
        if (relay) {
            if (BuildConfig.CATALOG_ORIGIN.isEmpty()) throw new IOException("HTTP 503: catalog unavailable");
            try {
                body = new org.json.JSONObject().put("method", method).put("path", url.substring(CATALOG.length()))
                        .put("body", body == null ? org.json.JSONObject.NULL : new org.json.JSONObject(body)).toString();
            } catch (org.json.JSONException e) { throw new IOException("Invalid catalog request"); }
            method = "POST";
            url = BuildConfig.CATALOG_ORIGIN + "/catalog";
        }
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        boolean publicMovies = !BuildConfig.GUEST_ORIGIN.isEmpty() && url.equals(BuildConfig.GUEST_ORIGIN + "/movies");
        if (relay || publicMovies) {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
        }
        boolean slow = url.contains("openai.com") || url.contains("generativelanguage");
        c.setConnectTimeout(10000);
        c.setReadTimeout(slow ? 120000 : 20000);
        c.setRequestMethod(method);
        c.setRequestProperty("User-Agent", UA);
        for (int i = 0; i + 1 < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        int code;
        try { code = c.getResponseCode(); } catch (IOException e) { c.disconnect(); throw e; }
        if ((relay || publicMovies) && code >= 300) {
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            in.close();
        }
        if (code >= 400) {
            String msg = new String(bo.toByteArray(), StandardCharsets.UTF_8);
            throw new IOException("HTTP " + code + (msg.length() > 200 ? ": " + msg.substring(0, 200) : ": " + msg));
        }
        return bo.toByteArray();
    }

    static String get(String url, String... h) throws IOException { return new String(req("GET", url, null, h), StandardCharsets.UTF_8); }

    static String post(String url, String body, String... h) throws IOException { return new String(req("POST", url, body, h), StandardCharsets.UTF_8); }

    static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }
}
