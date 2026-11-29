package com.zerkinl.aura;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Одна страница: WebView плюс экран ошибки. */
@SuppressLint("SetJavaScriptEnabled")
public class PageView extends FrameLayout {

    public interface Callback {
        void onStarted(PageView v, String url);

        void onFinished(PageView v, String url);

        void onProgress(PageView v, int progress);

        void onTitle(PageView v, String title);

        void onIcon(PageView v, Bitmap icon);

        void onUrlChanged(PageView v, String url);

        void onNewWindow(String url);

        void onDownload(String url, String userAgent, String contentDisposition, String mime, long size);

        boolean onExternalApp(String url);

        boolean onLongPress(String url, boolean image);

        void onBlocked();

        boolean onProtected(String url);
    }

    public final WebView web;
    private final Palette p;
    private final Callback cb;
    private View error;
    private TextView errorTitle;
    private boolean errorShown;

    // потянуть вниз, чтобы обновить
    private FrameLayout pullBox;
    private Icon pullIcon;
    private android.animation.ObjectAnimator spin;
    private final int touchSlop;
    private String auraUa = "Aura/1.4";
    private float pullStartX, pullStartY;
    private boolean pulling, canPullTouch, refreshing;
    private Runnable refreshTimeout;

    /** Запрос файлового пикера из страницы. */
    public static final int FILE_PICK = 9021;
    private android.webkit.ValueCallback<android.net.Uri[]> fileCallback;

    /** Результат выбора файла возвращаем в страницу. */
    public void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode != FILE_PICK || fileCallback == null) return;
        android.net.Uri[] result = null;
        if (resultCode == android.app.Activity.RESULT_OK) {
            try {
                result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            } catch (Throwable ignored) {
            }
        }
        try {
            fileCallback.onReceiveValue(result);
        } catch (Throwable ignored) {
        }
        fileCallback = null;
    }

    public PageView(Context c, final Palette p, Callback cb) {
        super(c);
        this.p = p;
        this.cb = cb;
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();

        web = new WebView(c);
        web.setBackgroundColor(p.background);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);

        WebSettings s = web.getSettings();
        String abi = android.os.Build.SUPPORTED_ABIS.length > 0
                ? android.os.Build.SUPPORTED_ABIS[0] : "unknown";
        String release = android.os.Build.VERSION.RELEASE;
        String model = android.os.Build.MODEL;
        auraUa = "Mozilla/5.0 (Linux; Android " + release + "; " + model
                + "; " + abi + ") AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Chrome/124.0.0.0 Mobile Safari/537.36 Aura/1.4";
        s.setUserAgentString(auraUa);
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        try {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) {
        }
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            s.setAlgorithmicDarkeningAllowed(p.dark);
        } else if (Build.VERSION.SDK_INT >= 29) {
            s.setForceDark(p.dark ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        }
        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        } catch (Throwable ignored) {
        }

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handleUrl(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest req) {
                return handleUrl(req.getUrl().toString());
            }

            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap favicon) {
                hideError();
                cb.onStarted(PageView.this, url);
            }

            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView v, android.webkit.WebResourceRequest req) {
                if (Store.bool(getContext(), "adblock", false)
                        && AdBlock.isBlocked(getContext(), req.getUrl().toString())) {
                    cb.onBlocked();
                    return blockedResponse();
                }
                return super.shouldInterceptRequest(v, req);
            }

            @SuppressWarnings("deprecation")
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView v, String url) {
                if (Store.bool(getContext(), "adblock", false) && AdBlock.isBlocked(getContext(), url)) {
                    cb.onBlocked();
                    return blockedResponse();
                }
                return super.shouldInterceptRequest(v, url);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                stopRefresh();
                cb.onFinished(PageView.this, url);
                spoofBrowser();
                if (Store.bool(getContext(), "reader", false)) applyReader();
            }

            @Override
            public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                cb.onUrlChanged(PageView.this, url);
            }

            @Override
            public void onReceivedError(WebView v, android.webkit.WebResourceRequest req,
                                        android.webkit.WebResourceError err) {
                if (req.isForMainFrame()) {
                    stopRefresh();
                    showError(err.getErrorCode() == -2 ? "Нет соединения" : "Страница не открылась");
                }
            }

            @SuppressWarnings("deprecation")
            @Override
            public void onReceivedError(WebView v, int code, String desc, String failingUrl) {
                if (Build.VERSION.SDK_INT < 23) showError("Страница не открылась");
            }

            private boolean handleUrl(String url) {
                if (url == null) return false;
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return cb.onProtected(url);
                }
                if (url.startsWith("file:") || url.startsWith("about:")
                        || url.startsWith("content:")
                        || url.startsWith("data:") || url.startsWith("javascript:")) {
                    return false;
                }
                return cb.onExternalApp(url);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int progress) {
                cb.onProgress(PageView.this, progress);
            }

            @Override
            public void onReceivedTitle(WebView v, String title) {
                cb.onTitle(PageView.this, title);
            }

            @Override
            public void onReceivedIcon(WebView v, Bitmap icon) {
                cb.onIcon(PageView.this, icon);
            }

            @Override
            public boolean onCreateWindow(WebView v, boolean isDialog, boolean isUserGesture,
                                          android.os.Message resultMsg) {
                try {
                    final WebView tmp = new WebView(getContext());
                    tmp.setWebViewClient(new WebViewClient() {
                        @Override
                        public boolean shouldOverrideUrlLoading(WebView view, String url) {
                            cb.onNewWindow(url);
                            tmp.destroy();
                            return true;
                        }
                    });
                    WebView.WebViewTransport tr = (WebView.WebViewTransport) resultMsg.obj;
                    tr.setWebView(tmp);
                    resultMsg.sendToTarget();
                    return true;
                } catch (Throwable t) {
                    return false;
                }
            }

            @Override
            public boolean onShowFileChooser(WebView v, android.webkit.ValueCallback<android.net.Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    try {
                        fileCallback.onReceiveValue(null);
                    } catch (Throwable ignored) {
                    }
                    fileCallback = null;
                }
                android.content.Intent intent;
                try {
                    intent = params.createIntent();
                } catch (Throwable t) {
                    intent = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
                    intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                }
                intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    android.app.Activity act = (android.app.Activity) getContext();
                    fileCallback = callback;
                    act.startActivityForResult(intent, FILE_PICK);
                    return true;
                } catch (Throwable t) {
                    fileCallback = null;
                    try {
                        callback.onReceiveValue(null);
                    } catch (Throwable ignored) {
                    }
                    return false;
                }
            }
        });

        web.setDownloadListener(new android.webkit.DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mime, long size) {
                cb.onDownload(url, userAgent, contentDisposition, mime, size);
            }
        });

        web.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                try {
                    WebView.HitTestResult hit = web.getHitTestResult();
                    if (hit == null) return false;
                    String extra = hit.getExtra();
                    if (extra == null || extra.isEmpty()) return false;
                    int type = hit.getType();
                    if (type == WebView.HitTestResult.IMAGE_TYPE
                            || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                        return cb.onLongPress(extra, true);
                    }
                    if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
                        return cb.onLongPress(extra, false);
                    }
                } catch (Throwable ignored) {
                }
                return false;
            }
        });

        addView(web, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        buildPull();
    }

    /** Кружок со стрелкой, который выезжает сверху при потягивании страницы. */
    private void buildPull() {
        Context c = getContext();
        pullBox = new FrameLayout(c);
        pullBox.setBackground(U.round(p.cHigh, 20));
        pullBox.setElevation(U.elev(12));
        pullIcon = new Icon(c).type(Icon.RELOAD).color(p.onSurface);
        pullBox.addView(pullIcon, new FrameLayout.LayoutParams(
                U.dp(20), U.dp(20), Gravity.CENTER));
        pullBox.setAlpha(0f);
        pullBox.setClickable(false);
        pullBox.setFocusable(false);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                U.dp(40), U.dp(40), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = U.dp(10);
        pullBox.setTranslationY(-U.dpf(46));
        addView(pullBox, lp);
    }

    /** Страница прокручена в самый верх? */
    private boolean atTop() {
        try {
            return web.getScrollY() <= 0 && !web.canScrollVertically(-1);
        } catch (Throwable t) {
            return web.getScrollY() <= 0;
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pullStartX = e.getX();
                pullStartY = e.getY();
                pulling = false;
                canPullTouch = !refreshing && atTop();
                break;
            case MotionEvent.ACTION_MOVE:
                if (canPullTouch && !pulling) {
                    float dx = e.getX() - pullStartX;
                    float dy = e.getY() - pullStartY;
                    if (dy > touchSlop * 2 && dy > Math.abs(dx) * 1.6f && atTop()) {
                        pulling = true;
                        return true;
                    }
                }
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!pulling) return super.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float dy = Math.max(0, e.getY() - pullStartY);
                float damped = dy * 0.55f;
                float max = U.dpf(120);
                if (damped > max) damped = max + (damped - max) * 0.25f;
                web.setTranslationY(damped);
                float f = Math.min(1f, damped / U.dpf(72));
                pullBox.setAlpha(f);
                float sc = 0.72f + 0.28f * f;
                pullBox.setScaleX(sc);
                pullBox.setScaleY(sc);
                pullBox.setTranslationY(-U.dpf(46) + damped * 0.6f);
                pullIcon.setRotation(damped / U.dpf(1.6f));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean go = e.getActionMasked() == MotionEvent.ACTION_UP
                        && web.getTranslationY() > U.dpf(62);
                pulling = false;
                if (go) startRefresh();
                else endPull();
                return true;
            }
            default:
                return true;
        }
    }

    private void startRefresh() {
        refreshing = true;
        pullBox.setAlpha(1f);
        pullBox.setScaleX(1f);
        pullBox.setScaleY(1f);
        pullBox.animate().translationY(U.dpf(10)).setDuration(180).start();
        web.animate().translationY(0f).setDuration(200).start();
        if (spin != null) spin.cancel();
        spin = android.animation.ObjectAnimator.ofFloat(pullIcon, "rotation", 0f, 360f);
        spin.setDuration(850);
        spin.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        spin.setInterpolator(new android.view.animation.LinearInterpolator());
        spin.start();
        if (refreshTimeout != null) removeCallbacks(refreshTimeout);
        refreshTimeout = new Runnable() {
            @Override
            public void run() {
                if (refreshing) stopRefresh();
            }
        };
        postDelayed(refreshTimeout, 15000);
        web.reload();
    }

    /** Закончить обновление: прячем кружок. */
    public void stopRefresh() {
        if (!refreshing) return;
        refreshing = false;
        if (refreshTimeout != null) {
            removeCallbacks(refreshTimeout);
            refreshTimeout = null;
        }
        if (spin != null) {
            spin.cancel();
            spin = null;
        }
        if (pullBox == null) return;
        pullBox.animate().alpha(0f).translationY(-U.dpf(46)).setDuration(200).start();
        web.animate().translationY(0f).setDuration(160).start();
    }

    private void endPull() {
        web.animate().translationY(0f).setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        pullBox.animate().alpha(0f).translationY(-U.dpf(46)).setDuration(180).start();
        pullIcon.setRotation(0f);
    }

    /** Пустой ответ с ошибкой — тесты видят запрос как неудавшийся. */
    private static android.webkit.WebResourceResponse blockedResponse() {
        android.webkit.WebResourceResponse r = new android.webkit.WebResourceResponse(
                "text/plain", "UTF-8",
                new java.io.ByteArrayInputStream(new byte[0]));
        if (Build.VERSION.SDK_INT >= 21) {
            r.setStatusCodeAndReasonPhrase(404, "Blocked by Aura");
        }
        return r;
    }

    /** Признаки обычного браузера, чтобы сайты не видели «голый» WebView. */
    private void spoofBrowser() {
        try {
            String js = "(function(){try{"
                    + "if(!window.chrome)window.chrome={};"
                    + "if(!window.chrome.runtime)window.chrome.runtime={};"
                    + "if(!window.chrome.loadTimes)window.chrome.loadTimes=function(){"
                    + "return{requestTime:0,startLoadTime:0,commitLoadTime:0,"
                    + "finishDocumentLoadTime:0,finishLoadTime:0};};"
                    + "var d={name:'Aura',version:'1.4',android:'"
                    + esc(android.os.Build.VERSION.RELEASE) + "',model:'"
                    + esc(android.os.Build.MODEL) + "',arch:'"
                    + esc(android.os.Build.SUPPORTED_ABIS.length > 0
                            ? android.os.Build.SUPPORTED_ABIS[0] : "unknown")
                    + "'};"
                    + "window.aura=d;navigator.aura=d;"
                    + "try{Object.defineProperty(navigator,'userAgent',"
                    + "{get:function(){return '" + esc(auraUa) + "';}});}catch(e){}"
                    + "}catch(e){}})()";
            web.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\")
                .replace("'", "\\'").replace("\n", " ");
    }

    /** Режим чтения: вытаскиваем статью и убираем весь остальной мусор. */
    private void applyReader() {
        try {
            String fg = String.format(java.util.Locale.US, "#%06X", 0xFFFFFF & p.onSurface);
            String bg = String.format(java.util.Locale.US, "#%06X", 0xFFFFFF & p.background);
            String js = "(function(){try{"
                    + "var a=document.querySelector('article')||document.querySelector('main')"
                    + "||document.querySelector('[role=main]');"
                    + "var t=a?a.innerText:document.body.innerText;"
                    + "if(!t||t.length<180)return;"
                    + "var d=document.createElement('div');"
                    + "d.style.cssText='max-width:720px;margin:0 auto;padding:24px 20px;background:"
                    + bg + ";color:" + fg + ";font-family:serif;';"
                    + "var h=document.createElement('h1');h.textContent=document.title||'';"
                    + "h.style.cssText='font-size:24px;line-height:1.3;margin:0 0 18px;';"
                    + "var c=document.createElement('div');c.textContent=t;"
                    + "c.style.cssText='white-space:pre-wrap;font-size:18px;line-height:1.75;';"
                    + "d.appendChild(h);d.appendChild(c);"
                    + "document.body.style.cssText='margin:0;background:" + bg + ";';"
                    + "document.body.innerHTML='';document.body.appendChild(d);"
                    + "}catch(e){}})();";
            web.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
    }

    public boolean canGoBack() {
        return web.canGoBack();
    }

    public boolean canGoForward() {
        return web.canGoForward();
    }

    public void load(String url) {
        if (url == null) return;
        try {
            String host = android.net.Uri.parse(url).getHost();
            String zoom = Store.siteSetting(getContext(), host, "zoom");
            if (!zoom.isEmpty()) web.getSettings().setTextZoom(Integer.parseInt(zoom));
            String js = Store.siteSetting(getContext(), host, "js");
            web.getSettings().setJavaScriptEnabled(!"off".equals(js));
        } catch (Throwable ignored) {
        }
        if (url.startsWith("about:blank")) {
            web.loadUrl("about:blank");
        } else {
            web.loadUrl(url);
        }
    }

    public String url() {
        String u = web.getUrl();
        return u == null ? "" : u;
    }

    public String title() {
        String t = web.getTitle();
        return t == null ? "" : t;
    }

    private void showError(String text) {
        errorShown = true;
        if (error == null) buildError();
        errorTitle.setText(text);
        error.setAlpha(0f);
        error.setVisibility(VISIBLE);
        error.animate().alpha(1f).setDuration(220).start();
        U.setVisible(web, false);
    }

    private void hideError() {
        if (!errorShown) return;
        errorShown = false;
        U.setVisible(web, true);
        if (error != null) {
            error.animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
                @Override
                public void run() {
                    error.setVisibility(GONE);
                }
            }).start();
        }
    }

    private void buildError() {
        Context c = getContext();
        LinearLayout col = U.col(c);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(p.background);
        col.setPadding(U.dp(32), U.dp(32), U.dp(32), U.dp(32));

        FrameLayout circle = new FrameLayout(c);
        circle.setBackground(U.round(p.errorContainer, 38));
        Icon ic = new Icon(c).type(Icon.GLOBE).color(p.onErrorContainer).stroke(1.7f);
        circle.addView(ic, new FrameLayout.LayoutParams(U.dp(34), U.dp(34), Gravity.CENTER));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(76), U.dp(76));
        col.addView(circle, clp);

        errorTitle = U.bold(c, "Нет соединения", 21, p.onSurface);
        errorTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.topMargin = U.dp(20);
        col.addView(errorTitle, tlp);

        TextView sub = U.text(c, "Проверьте подключение к сети\nи попробуйте ещё раз", 14, p.onSurfaceVariant);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(U.dpf(3), 1f);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(8);
        col.addView(sub, slp);

        TextView retry = U.text(c, "Повторить", 14, p.onPrimary, true);
        retry.setGravity(Gravity.CENTER);
        retry.setLayoutParams(new LinearLayout.LayoutParams(U.dp(150), U.dp(46)));
        U.bg(retry, U.round(p.primary, 23), Palette.alpha(p.onPrimary, 0.15f), 23);
        Fx.press(retry);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideError();
                web.reload();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(U.dp(150), U.dp(46));
        rlp.topMargin = U.dp(24);
        col.addView(retry, rlp);

        error = col;
        addView(error, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void destroy() {
        if (refreshTimeout != null) {
            removeCallbacks(refreshTimeout);
            refreshTimeout = null;
        }
        if (spin != null) {
            spin.cancel();
            spin = null;
        }
        if (fileCallback != null) {
            try {
                fileCallback.onReceiveValue(null);
            } catch (Throwable ignored) {
            }
            fileCallback = null;
        }
        try {
            removeView(web);
            web.loadUrl("about:blank");
            web.stopLoading();
            web.destroy();
        } catch (Throwable ignored) {
        }
    }
}
