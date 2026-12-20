package com.lumacontrol.cine;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;

/** The cinema's own page inside the app. To buy, or for any other site, your browser. */
public class WebActivity extends Activity {
    WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String url = getIntent().getStringExtra("url");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Ui.BG);
        LinearLayout bar = Ui.backBar(this, "Horarios");
        int p = Ui.dp(this, 16);
        bar.setPadding(p, p, p, Ui.dp(this, 10));
        android.widget.TextView out = Ui.text(this, "Abrir en el navegador", 13, Ui.LIVE);
        out.setOnClickListener(v -> browser(Uri.parse(web.getUrl() == null ? url : web.getUrl())));
        bar.addView(out);
        box.addView(bar);
        web = new WebView(this);
        web.setBackgroundColor(Ui.BG);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                Uri u = r.getUrl();
                String h = String.valueOf(u.getHost()), path = String.valueOf(u.getPath());
                if ("https".equals(u.getScheme()) && (h.equals("cinecolombia.com") || h.endsWith(".cinecolombia.com")) && !path.startsWith("/boletos")) return false;
                browser(u);
                return true;
            }
        });
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(box);
        web.loadUrl(url);
    }

    void browser(Uri u) {
        if (!"https".equals(u.getScheme())) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
    }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
