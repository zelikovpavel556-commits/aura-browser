package com.zerkinl.aura;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Встроенный движок Gecko (Firefox) вместо системного WebView.
 * У каждой вкладки своя сессия — переключение не перезагружает страницу.
 */
public final class GeckoEngineView extends FrameLayout {

    public interface Listener {
        void onLocation(String url, String title);

        void onProgress(int progress);

        /** Страница начала загружаться (клик по ссылке, переход). */
        void onLoadStart();

        /** Страница прокрутилась: стеклу нужен новый снимок, но не каждый кадр. */
        void onScrolled();

        void onError(String url, String message);

        void onDownload(String url, String contentDisposition, String mime);

        /** Готовое тело ответа: Gecko уже скачал файл, его надо просто сохранить. */
        void onDownloadStream(java.io.InputStream body, long length, String contentDisposition,
                              String mime, String url);

        void onBeforeUnload(
                org.mozilla.geckoview.GeckoSession.PromptDelegate.BeforeUnloadPrompt prompt,
                org.mozilla.geckoview.GeckoResult<
                        org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> result);

        void onFilePrompt(
                org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt prompt,
                org.mozilla.geckoview.GeckoResult<
                        org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> result);

        /** Долгое нажатие: адрес картинки и/или ссылки, что-то одно может быть null. */
        void onLongPress(String image, String link);
    }

    private static final class TabSession {
        final GeckoSession session;
        final java.util.ArrayList<String> nav = new java.util.ArrayList<>();
        int navIndex = -1;
        String url = "";
        String title = "";
        String findQuery = "";
        String pendingNav;
        boolean canBack;
        boolean canForward;
        int scrollY;
        int id;

        TabSession(GeckoSession s) {
            session = s;
        }
    }

    private static GeckoRuntime runtime;

    private final Map<Integer, TabSession> tabs = new HashMap<>();
    private final GeckoView view;
    private boolean incognito;
    private final Palette palette;
    private final FrameLayout pullBadge;
    private final Icon pullIcon;
    private Listener listener;
    private int currentTab = -1;
    private float pullX, pullY;
    private boolean pulling;
    private boolean pullArmed;

    /** Поднять движок заранее, чтобы первая страница открывалась быстрее. */
    public static void warmUp(Context c, Palette p) {
        try {
            int scheme = p.dark
                    ? GeckoRuntimeSettings.COLOR_SCHEME_DARK
                    : GeckoRuntimeSettings.COLOR_SCHEME_LIGHT;
            if (runtime == null) {
                GeckoRuntimeSettings settings = new GeckoRuntimeSettings.Builder()
                        .javaScriptEnabled(true)
                        .remoteDebuggingEnabled(false)
                        .fissionEnabled(false)
                        .isolatedProcessEnabled(false)
                        .automaticFontSizeAdjustment(true)
                        .forceUserScalableEnabled(true)
                        .preferredColorScheme(scheme)
                        .build();
                runtime = GeckoRuntime.create(c.getApplicationContext(), settings);
                return;
            }
            // Движок живёт всё время работы приложения: после смены темы
            // страницы иначе остаются в старой схеме (светлый сайт темнеет).
            try {
                if (runtime.getSettings().getPreferredColorScheme() != scheme) {
                    runtime.getSettings().setPreferredColorScheme(scheme);
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    public GeckoEngineView(Context c, Palette p, boolean incognito) {
        super(c);
        this.incognito = incognito;
        this.palette = p;
        warmUp(c, p);
        if (runtime == null) {
            throw new IllegalStateException("GeckoView недоступен");
        }
        view = new PageSurface(c);
        addView(view, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Индикатор «потянуть вниз»: стеклянный кружок со стрелкой обновления.
        pullBadge = new FrameLayout(c);
        U.bg(pullBadge, U.round(p.cHigh, 23), Palette.alpha(p.onSurface, 0.16f), 23);
        pullBadge.setElevation(U.elev(10));
        pullIcon = new Icon(c).type(Icon.RELOAD).color(p.onSurface);
        pullBadge.addView(pullIcon, new LayoutParams(U.dp(20), U.dp(20),
                android.view.Gravity.CENTER));
        LayoutParams blp = new LayoutParams(U.dp(46), U.dp(46),
                android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
        blp.topMargin = U.dp(10);
        addView(pullBadge, blp);
        pullBadge.setAlpha(0f);
        pullBadge.setScaleX(0.55f);
        pullBadge.setScaleY(0.55f);
    }

    private TabSession ensure(int id) {
        TabSession t = tabs.get(id);
        if (t != null) return t;
        GeckoSessionSettings opts = new GeckoSessionSettings.Builder()
                .useTrackingProtection(true)
                .usePrivateMode(incognito)
                .build();
        GeckoSession s = new GeckoSession(opts);
        t = new TabSession(s);
        t.id = id;
        bind(t);
        tabs.put(id, t);
        try {
            if (!s.isOpen()) s.open(runtime);
        } catch (Throwable ignored) {
        }
        return t;
    }

    private void bind(final TabSession t) {
        GeckoSession s = t.session;

        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, LoadRequest req) {
                if (req.uri != null && req.hasUserGesture) t.pendingNav = req.uri;
                return GeckoResult.allow();
            }

            @Override
            public GeckoResult<AllowOrDeny> onSubframeLoadRequest(GeckoSession s,
                                                                  LoadRequest req) {
                return blocked(req.uri) ? GeckoResult.deny() : GeckoResult.allow();
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession s, final String uri) {
                // Второе окно Gecko — это отдельная вкладка со своим интерфейсом,
                // и создавать её здесь нечем. Но и возвращать null нельзя: ссылки
                // с target="_blank" (а их на сайтах большинство) просто молчали.
                // Поэтому грузим ту же ссылку в текущей вкладке.
                if (uri != null && !uri.isEmpty()) {
                    post(new Runnable() {
                        @Override
                        public void run() {
                            load(t.id, uri);
                        }
                    });
                }
                return null;
            }

            @Override
            public void onLocationChange(GeckoSession s, String uri,
                                         List<GeckoSession.PermissionDelegate.ContentPermission> perms,
                                         Boolean sameDocument) {
                if (uri == null) return;
                t.url = uri;
                t.pendingNav = null;
                if (t.navIndex >= 0 && t.navIndex < t.nav.size()
                        && !uri.equals(t.nav.get(t.navIndex))) {
                    while (t.nav.size() > t.navIndex + 1) t.nav.remove(t.nav.size() - 1);
                    t.nav.add(uri);
                    t.navIndex = t.nav.size() - 1;
                }
                if (isCurrent(t) && listener != null) listener.onLocation(uri, t.title);
            }

            @Override
            public void onCanGoBack(GeckoSession s, boolean can) {
                t.canBack = can;
                if (isCurrent(t)) notifyNav();
            }

            @Override
            public void onCanGoForward(GeckoSession s, boolean can) {
                t.canForward = can;
                if (isCurrent(t)) notifyNav();
            }

            @Override
            public GeckoResult<String> onLoadError(GeckoSession s, String uri,
                                                   org.mozilla.geckoview.WebRequestError error) {
                if (isCurrent(t) && listener != null) {
                    listener.onError(uri, error == null ? "Ошибка загрузки"
                            : String.valueOf(error.getMessage()));
                }
                return null;
            }
        });

        s.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onPageStart(GeckoSession s, String url) {
                if (isCurrent(t) && listener != null) listener.onLoadStart();
            }

            @Override
            public void onProgressChange(GeckoSession s, int progress) {
                if (isCurrent(t) && listener != null) listener.onProgress(progress);
            }
        });

        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onExternalResponse(GeckoSession s,
                                           final org.mozilla.geckoview.WebResponse response) {
                if (response == null) return;
                final String u = response.uri;
                final String cd = response.headers.get("Content-Disposition");
                final String mime = response.headers.get("Content-Type");
                long len = -1;
                try {
                    String cl = response.headers.get("Content-Length");
                    if (cl != null) len = Long.parseLong(cl.trim());
                } catch (Throwable ignored) {
                    // без длины будет 0 — просто не показываем проценты
                }
                final long length = len;
                final java.io.InputStream body = response.body;
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener == null) {
                            closeQuietly(body);
                            return;
                        }
                        if (body != null) {
                            listener.onDownloadStream(body, length, cd, mime, u);
                        } else {
                            listener.onDownload(u, cd, mime);
                        }
                    }
                });
            }

            @Override
            public void onTitleChange(GeckoSession s, String title) {
                t.title = title == null ? "" : title;
                if (isCurrent(t) && listener != null) listener.onLocation(t.url, t.title);
            }

            @Override
            public void onContextMenu(GeckoSession s, int screenX, int screenY,
                                      ContextElement element) {
                if (element == null || listener == null) return;
                final String img = (element.type & ContextElement.TYPE_IMAGE) != 0
                        ? resolve(element.srcUri, element.baseUri) : null;
                final String link = resolve(element.linkUri, element.baseUri);
                if (img == null && link == null) return;
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) listener.onLongPress(img, link);
                    }
                });
            }
        });

        s.setScrollDelegate(new GeckoSession.ScrollDelegate() {
            @Override
            public void onScrollChanged(GeckoSession s, int scrollX, int scrollY) {
                t.scrollY = scrollY;
                if (isCurrent(t) && listener != null) listener.onScrolled();
            }
        });

        s.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onBeforeUnloadPrompt(
                    final GeckoSession s, final BeforeUnloadPrompt prompt) {
                final GeckoResult<PromptResponse> res = new GeckoResult<>();
                if (listener == null) {
                    res.complete(prompt.confirm(AllowOrDeny.DENY));
                    return res;
                }
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) listener.onBeforeUnload(prompt, res);
                    }
                });
                return res;
            }

            @Override
            public GeckoResult<PromptResponse> onFilePrompt(final GeckoSession s,
                                                             final FilePrompt prompt) {
                final GeckoResult<PromptResponse> res = new GeckoResult<>();
                if (listener == null) {
                    res.complete(prompt.dismiss());
                    return res;
                }
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) listener.onFilePrompt(prompt, res);
                    }
                });
                return res;
            }
        });
    }

    private boolean isCurrent(TabSession t) {
        return currentTab >= 0 && tabs.get(currentTab) == t;
    }

    private void notifyNav() {
        // Colors обновляются из MainActivity через onLocation/onProgress.
    }

    /** Относительный адрес картинки/ссылки — в абсолютный. */
    private static String resolve(String url, String base) {
        if (url == null || url.isEmpty()) return null;
        try {
            if (base == null || base.isEmpty()) return url;
            return new java.net.URI(base).resolve(url).toString();
        } catch (Throwable t) {
            return url;
        }
    }

    private boolean blocked(String uri) {
        if (uri == null) return false;
        try {
            return Store.bool(getContext(), "adblock", false)
                    && AdBlock.isBlocked(getContext(), uri);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** Переключиться на вкладку без перезагрузки её страницы. */
    public void setTab(int id) {
        TabSession t = tabs.get(id);
        if (t == null) return;
        currentTab = id;
        try {
            view.setSession(t.session);
        } catch (Throwable ignored) {
        }
        if (listener != null) listener.onLocation(t.url, t.title);
    }

    public boolean hasTab(int id) {
        return tabs.containsKey(id);
    }

    /** Вкладку закрыли: сдвигаем сессии, иначе индексы разъезжаются. */
    public void closeTab(int index) {
        if (index < 0) return;
        TabSession removed = tabs.remove(index);
        Map<Integer, TabSession> copy = new HashMap<>(tabs);
        tabs.clear();
        for (Map.Entry<Integer, TabSession> e : copy.entrySet()) {
            int k = e.getKey();
            tabs.put(k > index ? k - 1 : k, e.getValue());
        }
        if (removed != null) {
            try {
                removed.session.close();
            } catch (Throwable ignored) {
            }
        }
        if (currentTab == index) currentTab = -1;
        else if (currentTab > index) currentTab--;
    }

    /** Вкладку восстановили из «Отменить»: освобождаем место. */
    public void insertTab(int index) {
        if (index < 0) index = 0;
        Map<Integer, TabSession> copy = new HashMap<>(tabs);
        tabs.clear();
        for (Map.Entry<Integer, TabSession> e : copy.entrySet()) {
            int k = e.getKey();
            tabs.put(k >= index ? k + 1 : k, e.getValue());
        }
        if (currentTab >= index) currentTab++;
    }

    /**
     * Инкогнито для Gecko живёт в настройках сессии, и на лету её не сменить:
     * закрываем сессии — при следующем показе вкладки они создадутся заново
     * уже с нужным режимом.
     */
    public void setPrivate(boolean on) {
        if (incognito == on) return;
        incognito = on;
        closeAllTabs();
    }

    public void closeAllTabs() {
        for (TabSession t : tabs.values()) {
            try {
                t.session.close();
            } catch (Throwable ignored) {
            }
        }
        tabs.clear();
        currentTab = -1;
    }

    /** Загрузить адрес в сессию вкладки. */
    public void load(int id, String target) {
        if (target == null || target.isEmpty()) return;
        if (!target.contains("://")) target = "https://" + target;
        TabSession t = ensure(id);
        currentTab = id;
        try {
            view.setSession(t.session);
        } catch (Throwable ignored) {
        }
        while (t.nav.size() > t.navIndex + 1) t.nav.remove(t.nav.size() - 1);
        if (t.navIndex < 0 || !target.equals(
                t.navIndex < t.nav.size() ? t.nav.get(t.navIndex) : "")) {
            t.nav.add(target);
            t.navIndex = t.nav.size() - 1;
        }
        t.url = target;
        t.pendingNav = target;
        t.title = "";
        try {
            t.session.loadUri(target);
        } catch (Throwable e) {
            if (listener != null) listener.onError(target, String.valueOf(e.getMessage()));
        }
    }

    /** Обеспечить совместимость со старыми вызовами. */
    public void load(String target) {
        load(Math.max(0, currentTab), target);
    }

    public void reload() {
        TabSession t = tabs.get(currentTab);
        if (t == null) return;
        try {
            t.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE);
        } catch (Throwable ignored) {
        }
    }

    public void stop() {
        TabSession t = tabs.get(currentTab);
        if (t != null) {
            try {
                t.session.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    public boolean back() {
        TabSession t = tabs.get(currentTab);
        // Решает настоящая история Gecko, а не наш счётчик: счётчик
        // отставал, и «назад» приходилось жать дважды.
        if (t == null || !t.canBack) return false;
        try {
            t.session.goBack();
            if (t.navIndex > 0) t.navIndex--;
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean forward() {
        TabSession t = tabs.get(currentTab);
        if (t == null || !t.canForward) return false;
        try {
            t.session.goForward();
            if (t.navIndex >= 0 && t.navIndex < t.nav.size() - 1) t.navIndex++;
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean canBack() {
        TabSession t = tabs.get(currentTab);
        return t != null && t.canBack;
    }

    public boolean canForward() {
        TabSession t = tabs.get(currentTab);
        return t != null && t.canForward;
    }

    public String pendingNav() {
        TabSession t = tabs.get(currentTab);
        return t == null ? null : t.pendingNav;
    }

    public void clearPendingNav() {
        TabSession t = tabs.get(currentTab);
        if (t != null) t.pendingNav = null;
    }

    /** Куда ведёт «назад» после того, как back() уже сдвинул историю. */
    public String backTarget() {
        TabSession t = tabs.get(currentTab);
        if (t == null || t.navIndex < 0 || t.navIndex >= t.nav.size()) return null;
        return t.nav.get(t.navIndex);
    }

    /** Куда ведёт «вперёд» после forward(). */
    public String forwardTarget() {
        TabSession t = tabs.get(currentTab);
        if (t == null || t.navIndex < 0 || t.navIndex >= t.nav.size()) return null;
        return t.nav.get(t.navIndex);
    }

    public String currentUrl() {
        TabSession t = tabs.get(currentTab);
        return t == null ? "" : t.url;
    }

    public String currentTitle() {
        TabSession t = tabs.get(currentTab);
        return t == null ? "" : t.title;
    }

    public void find(String query) {
        TabSession t = tabs.get(currentTab);
        if (t == null) return;
        t.findQuery = query == null ? "" : query;
        try {
            t.session.getFinder().find(t.findQuery, 0);
        } catch (Throwable ignored) {
        }
    }

    public void findNext(boolean forward) {
        TabSession t = tabs.get(currentTab);
        if (t == null || t.findQuery.isEmpty()) return;
        try {
            t.session.getFinder().find(t.findQuery,
                    forward ? 0 : GeckoSession.FINDER_FIND_BACKWARDS);
        } catch (Throwable ignored) {
        }
    }

    public void clearFind() {
        TabSession t = tabs.get(currentTab);
        if (t == null) return;
        t.findQuery = "";
        try {
            t.session.getFinder().clear();
        } catch (Throwable ignored) {
        }
    }

    /** Страница прокручена в самый верх? */
    private boolean pageAtTop() {
        TabSession t = tabs.get(currentTab);
        return t == null || t.scrollY <= 2;
    }

    /**
     * GeckoView, который сам разбирает жест «потянуть вниз для обновления».
     * Раньше мы перехватывали касания снаружи и запрещали Gecko просить
     * «не перехватывать» — из-за этого прокрутка страницы подтормаживала.
     */
    private final class PageSurface extends GeckoView {
        PageSurface(Context c) {
            super(c);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (pulling) {
                switch (a) {
                    case MotionEvent.ACTION_MOVE:
                        showPull(Math.max(0f, e.getY() - pullY));
                        return true;
                    case MotionEvent.ACTION_UP:
                        float dy = Math.max(0f, e.getY() - pullY);
                        pulling = false;
                        pullArmed = false;
                        finishPull(dy > U.dpf(86));
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        pulling = false;
                        pullArmed = false;
                        finishPull(false);
                        return true;
                    default:
                        return true;
                }
            }
            if (a == MotionEvent.ACTION_DOWN) {
                pullX = e.getX();
                pullY = e.getY();
                pullArmed = e.getY() < U.dpf(110) && e.getPointerCount() == 1
                        && pageAtTop();
            } else if (a == MotionEvent.ACTION_POINTER_DOWN) {
                pullArmed = false;
            } else if (a == MotionEvent.ACTION_MOVE && pullArmed) {
                float dy = e.getY() - pullY;
                float dx = Math.abs(e.getX() - pullX);
                if (dy > U.dpf(38) && dy > dx * 1.25f && pageAtTop()) {
                    // Забираем жест у страницы: гасим начатую ею прокрутку.
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.onTouchEvent(cancel);
                    cancel.recycle();
                    pulling = true;
                    showPull(dy);
                    return true;
                }
            }
            return super.onTouchEvent(e);
        }
    }

    private static void closeQuietly(java.io.InputStream in) {
        try {
            if (in != null) in.close();
        } catch (Throwable ignored) {
        }
    }

    private void showPull(float dy) {
        float progress = Math.min(1f, dy / U.dpf(110));
        pullBadge.setAlpha(Math.min(1f, progress * 1.6f));
        pullBadge.setScaleX(0.55f + 0.45f * progress);
        pullBadge.setScaleY(0.55f + 0.45f * progress);
        pullBadge.setTranslationY(Math.min(U.dpf(26), dy * 0.22f));
        pullBadge.setRotation(dy * 1.1f);
        pullIcon.color(progress >= 1f ? palette.primary : palette.onSurface);
    }

    private void finishPull(boolean refresh) {
        pullBadge.animate().alpha(0f).translationY(0f)
                .rotationBy(refresh ? 300f : -40f)
                .setDuration(refresh ? 340 : 180).start();
        pullBadge.setScaleX(0.55f);
        pullBadge.setScaleY(0.55f);
        if (refresh) reload();
    }
}
