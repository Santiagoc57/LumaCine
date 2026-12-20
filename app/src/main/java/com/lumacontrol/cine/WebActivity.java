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
        out.setOnClickListener(v -> browser(this, Uri.parse(web.getUrl() == null ? url : web.getUrl())));
        bar.addView(out);
        box.addView(bar);
        web = page(this, url, "");
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(box);
    }

    /** The cinema's page; with a film, it goes down to that film once its hours are there. */
    @SuppressLint("SetJavaScriptEnabled")
    static WebView page(Activity a, String url, String film) {
        WebView web = new WebView(a);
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
                browser(a, u);
                return true;
            }

            @Override public void onPageFinished(WebView v, String at) {
                if (!film.matches("/peliculas/\\w+") || !at.startsWith(url)) return;
                v.evaluateJavascript("(function(){var n=0,t=setInterval(function(){var a=document.querySelector('h2 a[href=\"" + film + "\"]'),r=a&&a.closest('article');"
                        + "if(r&&(r.innerText.indexOf('Cargando')<0||n>12)){clearInterval(t);var h=[].find.call(r.querySelectorAll('*'),function(e){return !e.children.length&&/^horarios/i.test(e.textContent.trim())});window.scrollBy(0,(h||r).getBoundingClientRect().top-160);}if(++n>24)clearInterval(t);},400);})()", null);
            }
        });
        // what was answered about cookies is kept even if the app closes right away
        web.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(android.view.View v) { }
            @Override public void onViewDetachedFromWindow(android.view.View v) { android.webkit.CookieManager.getInstance().flush(); }
        });
        web.loadUrl(url);
        return web;
    }

    static void browser(Activity a, Uri u) {
        if (!"https".equals(u.getScheme())) return;
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
    }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
