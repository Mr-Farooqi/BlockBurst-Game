package com.farooqi.blockburst;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String LIVE_URL = "https://mr-farooqi.github.io/BlockBurst-Game/";
    private static final String OFFLINE_URL = "file:///android_asset/index.html";

    private WebView webView;
    private long lastBackPressTime = 0;
    private boolean isLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Immersive dark status and navigation bar
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        );
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#070B16"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#070B16"));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        // Custom identifier so JS can detect native APK mode instantly
        settings.setUserAgentString(settings.getUserAgentString() + " BlockBurstAPK/2");

        // Native JS Interface for status, version checking & external links
        webView.addJavascriptInterface(new WebAppInterface(this), "AndroidApp");

        // Download listener for direct APK update downloads
        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, "Could not open download link", Toast.LENGTH_SHORT).show();
            }
        });

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                isLoaded = true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request != null && request.getUrl() != null ? request.getUrl().toString() : null;
                if (url != null && (url.endsWith(".apk") || (!url.startsWith(LIVE_URL) && !urlIsLocal(url)))) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                        return true;
                    } catch (Exception ignored) {}
                }
                return false;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                // If live URL fails or is unreachable, seamlessly fall back to local offline assets
                if (request != null && request.isForMainFrame() && !urlIsLocal(view.getUrl())) {
                    view.loadUrl(OFFLINE_URL);
                }
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (!urlIsLocal(failingUrl)) {
                    view.loadUrl(OFFLINE_URL);
                }
            }

            private boolean urlIsLocal(String url) {
                return url != null && url.startsWith("file:///android_asset/");
            }
        });

        // Online-first with automatic offline fallback:
        // When online, loads live GitHub Pages version so any future logo/game updates appear automatically!
        // When offline, immediately loads local bundled assets without waiting.
        if (isOnline()) {
            webView.loadUrl(LIVE_URL);
        } else {
            webView.loadUrl(OFFLINE_URL);
        }

        setContentView(webView);
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                NetworkInfo net = cm.getActiveNetworkInfo();
                return net != null && net.isConnected();
            }
        } catch (Exception ignored) {}
        return false;
    }

    @Override
    public void onBackPressed() {
        // Pause in-game if playing
        webView.evaluateJavascript(
            "(() => { if (window.__BLOCK_BLAST__) { " +
            "  const st = window.__BLOCK_BLAST__.getState(); " +
            "  if (st.phase === 'playing') { " +
            "    window.dispatchEvent(new KeyboardEvent('keydown', {key: 'Escape', code: 'Escape', bubbles: true})); " +
            "    return 'paused'; " +
            "  } " +
            "} return 'none'; })()",
            result -> {
                if (result != null && result.contains("paused")) {
                    return;
                }
                // Double back press to exit
                long currentTime = System.currentTimeMillis();
                if (currentTime - lastBackPressTime < 2000) {
                    super.onBackPressed();
                } else {
                    lastBackPressTime = currentTime;
                    Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show();
                }
            }
        );
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) {
            webView.onPause();
            webView.pauseTimers();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
            webView.resumeTimers();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    public static class WebAppInterface {
        private final Context mContext;

        public WebAppInterface(Context c) {
            mContext = c;
        }

        @JavascriptInterface
        public boolean isNativeApp() {
            return true;
        }

        @JavascriptInterface
        public int getVersionCode() {
            return 2;
        }

        @JavascriptInterface
        public String getVersionName() {
            return "1.1.0";
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            if (url == null || url.isEmpty()) return;
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                mContext.startActivity(intent);
            } catch (Exception ignored) {}
        }
    }
}
