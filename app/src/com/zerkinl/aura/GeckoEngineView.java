package com.zerkinl.aura;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;

import java.util.List;

/**
 * Встроенный движок Gecko (Firefox) вместо системного WebView.
 * Нативная часть поставляется готовыми библиотеками в APK.
 */
public final class GeckoEngineView extends FrameLayout {

    public interface Listener {
        void onLocation(String url, String title);

        void onProgress(int progress);

        void onError(String url, String message);

        void onDownload(String url, String contentDisposition, String mime);

        void onBeforeUnload(
                org.mozilla.geckoview.GeckoSession.PromptDelegate.BeforeUnloadPrompt prompt,
                org.mozilla.geckoview.GeckoResult<
                        org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> result);

        void onFilePrompt(
                org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt prompt,
                org.mozilla.geckoview.GeckoResult<
                        org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> result);
    }

    private static GeckoRuntime runtime;

    private final GeckoSession session;
    private final GeckoView view;
    private Listener listener;
    private String url = "";
    private String title = "";
    private boolean canGoBack;
    private boolean canGoForward;
    private final java.util.ArrayList<String> nav = new java.util.ArrayList<>();
    private int navIndex = -1;
    private String findQuery = "";

    /** Поднять движок заранее, чтобы первая страница открывалась быстрее. */
    public static void warmUp(Context c, Palette p) {
        try {
            if (runtime == null) {
                GeckoRuntimeSettings settings = new GeckoRuntimeSettings.Builder()
                        .javaScriptEnabled(true)
                        .remoteDebuggingEnabled(false)
                        .fissionEnabled(false)
                        .isolatedProcessEnabled(false)
                        .automaticFontSizeAdjustment(true)
                        .forceUserScalableEnabled(true)
                        .preferredColorScheme(p.dark
                                ? GeckoRuntimeSettings.COLOR_SCHEME_DARK
                                : GeckoRuntimeSettings.COLOR_SCHEME_LIGHT)
                        .build();
                runtime = GeckoRuntime.create(c.getApplicationContext(), settings);
            }
        } catch (Throwable ignored) {
        }
    }

    public GeckoEngineView(Context c, Palette p) {
        super(c);
        warmUp(c, p);
        if (runtime == null) {
            throw new IllegalStateException("GeckoView недоступен");
        }

        // Никаких подмен UA: Gecko сам сообщает браузеру свой настоящий агент.
        GeckoSessionSettings opts = new GeckoSessionSettings.Builder()
                .useTrackingProtection(true)
                .build();
        session = new GeckoSession(opts);
        view = new GeckoView(c);
        addView(view, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        view.setSession(session);

        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,
                                                          LoadRequest req) {
                return blocked(req.uri) ? GeckoResult.deny() : GeckoResult.allow();
            }

            @Override
            public GeckoResult<AllowOrDeny> onSubframeLoadRequest(GeckoSession s,
                                                                  LoadRequest req) {
                return blocked(req.uri) ? GeckoResult.deny() : GeckoResult.allow();
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String uri) {
                // Нельзя отдавать Gecko уже открытую сессию — это падение.
                // Новые окна (target="_blank", поп-under реклама) игнорируем.
                return null;
            }

            @Override
            public void onLocationChange(GeckoSession s, String uri,
                                         List<GeckoSession.PermissionDelegate.ContentPermission> perms,
                                         Boolean sameDocument) {
                if (uri == null) return;
                url = uri;
                if (navIndex >= 0 && navIndex < nav.size()
                        && !uri.equals(nav.get(navIndex))) {
                    while (nav.size() > navIndex + 1) nav.remove(nav.size() - 1);
                    nav.add(uri);
                    navIndex = nav.size() - 1;
                }
                if (listener != null) listener.onLocation(uri, title);
            }

            @Override
            public void onCanGoBack(GeckoSession s, boolean can) {
                canGoBack = can;
            }

            @Override
            public void onCanGoForward(GeckoSession s, boolean can) {
                canGoForward = can;
            }

            @Override
            public GeckoResult<String> onLoadError(GeckoSession s, String uri,
                                                   org.mozilla.geckoview.WebRequestError error) {
                if (listener != null) {
                    listener.onError(uri, error == null ? "Ошибка загрузки"
                            : String.valueOf(error.getMessage()));
                }
                return null;
            }
        });

        session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onProgressChange(GeckoSession s, int progress) {
                if (listener != null) listener.onProgress(progress);
            }
        });

        session.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onBeforeUnloadPrompt(
                    final GeckoSession s,
                    final BeforeUnloadPrompt prompt) {
                final GeckoResult<PromptResponse> res = new GeckoResult<>();
                if (listener == null) {
                    res.complete(prompt.confirm(AllowOrDeny.ALLOW));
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

        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onExternalResponse(GeckoSession s,
                                           final org.mozilla.geckoview.WebResponse response) {
                if (listener == null || response == null) return;
                final String url = response.uri;
                String cd = response.headers.get("Content-Disposition");
                String mime = response.headers.get("Content-Type");
                final String disposition = cd;
                final String type = mime;
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) {
                            listener.onDownload(url, disposition, type);
                        }
                    }
                });
            }

            @Override
            public void onTitleChange(GeckoSession s, String t) {
                title = t == null ? "" : t;
                if (listener != null) listener.onLocation(url, title);
            }
        });
        // Сессию открываем только после регистрации всех делегатов.
        try {
            if (!session.isOpen()) session.open(runtime);
        } catch (Throwable ignored) {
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

    public void load(String target) {
        navigate(target, true);
    }

    private void navigate(String target, boolean push) {
        if (target == null || target.isEmpty()) return;
        if (!target.contains("://")) target = "https://" + target;
        if (push) {
            while (nav.size() > navIndex + 1) nav.remove(nav.size() - 1);
            if (navIndex < 0 || !target.equals(
                    navIndex < nav.size() ? nav.get(navIndex) : "")) {
                nav.add(target);
                navIndex = nav.size() - 1;
            }
        }
        url = target;
        title = "";
        try {
            session.loadUri(target);
        } catch (Throwable t) {
            if (listener != null) listener.onError(target, String.valueOf(t.getMessage()));
        }
    }

    public void reload() {
        try {
            session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE);
        } catch (Throwable ignored) {
        }
    }

    public void stop() {
        try {
            session.stop();
        } catch (Throwable ignored) {
        }
    }

    public boolean back() {
        if (navIndex <= 0) return false;
        navIndex--;
        canGoBack = navIndex > 0;
        canGoForward = true;
        try {
            session.goBack();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean forward() {
        if (navIndex < 0 || navIndex >= nav.size() - 1) return false;
        navIndex++;
        canGoBack = true;
        canGoForward = navIndex < nav.size() - 1;
        try {
            session.goForward();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public String currentUrl() {
        return url;
    }

    public String currentTitle() {
        return title;
    }

    /** Высота клавиатуры: Gecko должен сдвигать поле ввода вместе с вью. */
    public void setKeyboardInset(int px) {
        try {
            view.setVerticalClipping(px);
        } catch (Throwable ignored) {
        }
    }

    public boolean canBack() {
        return navIndex > 0;
    }

    public boolean canForward() {
        return navIndex >= 0 && navIndex < nav.size() - 1;
    }

    public void find(String query) {
        findQuery = query == null ? "" : query;
        try {
            session.getFinder().find(findQuery, 0);
        } catch (Throwable ignored) {
        }
    }

    public void findNext(boolean forward) {
        if (findQuery.isEmpty()) return;
        try {
            session.getFinder().find(findQuery,
                    forward ? 0 : GeckoSession.FINDER_FIND_BACKWARDS);
        } catch (Throwable ignored) {
        }
    }

    public void clearFind() {
        findQuery = "";
        try {
            session.getFinder().clear();
        } catch (Throwable ignored) {
        }
    }
}
