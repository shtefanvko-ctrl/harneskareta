package org.microcore.genesis.lab;

import android.app.Activity;
import android.net.http.SslError;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class PlatformActivity extends Activity {
    private static boolean isolated;
    private WebView page;
    private TextView notice;
    private String host;
    private boolean mainError;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String domain = getIntent().getStringExtra("domain");
        host = PlatformPolicy.host("https://" + domain + "/");
        if (host == null || !host.equals(domain)) { finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACK);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        pad(bar, 16, 10);
        surface(bar, PAPER, 0, BORDER, false);
        Button back = new Button(this);
        back.setText("‹  Назад");
        back.setAllCaps(false);
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        TextView domainLabel = label(this, host, 20, INK, true);
        domainLabel.setAccessibilityHeading(true);
        bar.addView(domainLabel);
        bar.addView(label(this, "Публичный просмотр · без входа", 13, MUTED, false));
        notice = label(this, "Открываю публичную страницу…", 14, MUTED, false);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        bar.addView(notice);
        root.addView(bar);
        setContentView(root);
        root.requestApplyInsets();

        try {
            if (!isolated) {
                WebView.setDataDirectorySuffix("platform_preview");
                isolated = true;
            }
            page = new WebView(this);
        } catch (RuntimeException e) {
            unavailable("Системный компонент просмотра недоступен.");
            return;
        }

        CookieManager.getInstance().setAcceptCookie(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page, false);
        WebSettings settings = page.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setDomStorageEnabled(false);
        settings.setGeolocationEnabled(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSafeBrowsingEnabled(true);
        settings.setSaveFormData(false);
        page.setDownloadListener((u, ua, cd, mt, size) -> unavailable("Загрузки в этом режиме отключены."));
        page.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest request) { request.deny(); }
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }
        });
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String target = request.getUrl().toString();
                if (PlatformPolicy.allowed(host, target)) return false;
                if (request.isForMainFrame()) blocked(target);
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (PlatformPolicy.allowed(host, request.getUrl().toString())) return null;
                return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
            }

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                if (!PlatformPolicy.allowed(host, url)) {
                    view.stopLoading();
                    blocked(url);
                } else {
                    mainError = false;
                    notice.setText("Открываю публичную страницу…");
                    notice.setVisibility(View.VISIBLE);
                }
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (!mainError && PlatformPolicy.allowed(host, url)) notice.setVisibility(View.GONE);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) unavailable("Не удалось открыть страницу. Проверь интернет и адрес площадки.");
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
                if (request.isForMainFrame()) unavailable("Площадка не отдала страницу (HTTP " + error.getStatusCode() + ").");
            }

            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                unavailable("Сертификат площадки не подтверждён. Страница заблокирована.");
            }
        });
        root.addView(page, new LinearLayout.LayoutParams(-1, 0, 1f));
        page.loadUrl(PlatformPolicy.entry(host, getIntent().getStringExtra("section")));
    }

    private void blocked(String target) {
        String other = PlatformPolicy.host(target);
        unavailable(other == null ? "Этот переход заблокирован."
            : "Переход на " + other + " заблокирован. Открой другую площадку из списка.");
    }

    private void unavailable(String message) {
        mainError = true;
        notice.setText(message);
        notice.setVisibility(View.VISIBLE);
    }

    @Override public void onBackPressed() {
        if (page != null && page.canGoBack()) page.goBack();
        else finish();
    }

    @Override protected void onDestroy() {
        if (page != null) {
            page.stopLoading();
            if (page.getParent() instanceof LinearLayout) {
                ((LinearLayout) page.getParent()).removeView(page);
            }
            page.destroy();
            page = null;
        }
        super.onDestroy();
    }
}
