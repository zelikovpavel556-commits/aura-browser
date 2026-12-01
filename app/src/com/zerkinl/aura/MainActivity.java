package com.zerkinl.aura;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.widget.EditText;
import android.webkit.CookieManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements HomeView.Listener, AddressBar.Listener {

    private Palette p;
    private FrameLayout root;
    private FrameLayout content;
    private LinearLayout topHolder;
    private AddressBar bar;
    private LinearLayout bottomBar;
    private HomeView home;
    private Icon backIcon, fwdIcon, homeIcon, tabsIcon;
    private TextView tabBadge;
    private View toast;
    private Tab lastClosed;
    private int lastClosedIndex;
    private int restoreToken;
    private View undoBar;
    private long pinUnlockedUntil;
    private Bitmap pendingData;

    private final List<Tab> tabs = new ArrayList<>();
    private int cur = -1;
    private int imeInset;
    private boolean incognito;
    private boolean engineDefault;
    private boolean pendingEngine;

    private TabSwitcher switcher;
    private MenuSheet menu;
    private Explorer explorer;
    private SettingsScreen settings;
    private ThemeHelp themeHelp;
    private static boolean reopenSettings;
    private static String pendingToast;

    private static final int THEME_PICK = 501;
    private static final int LOCAL_PICK = 502;

    private final SwipeBar.Listener swipeListener = new SwipeBar.Listener() {
        @Override
        public boolean canSwipe() {
            return bar != null && !bar.isEditing();
        }

        @Override
        public void onSwipe(int direction) {
            switchTab(direction);
        }
    };

    private void installCrashLog() {
        final Thread.UncaughtExceptionHandler old =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                            "aura_crash.txt");
                    cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                    cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                            android.os.Environment.DIRECTORY_DOWNLOADS);
                    android.net.Uri uri = getContentResolver().insert(
                            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os != null) {
                        java.io.PrintWriter out = new java.io.PrintWriter(os);
                        error.printStackTrace(out);
                        out.close();
                    }
                } catch (Throwable ignored) {
                }
                if (old != null) old.uncaughtException(thread, error);
                else java.lang.System.exit(1);
            }
        });
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        installCrashLog();
        U.init(this);
        AuraDownloads.get().init(this);
        AdBlock.init(this);
        incognito = Store.bool(this, "incognito", false);
        engineDefault = Store.bool(this, "engine_default", true);
        p = Palette.get(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        isEdgeToEdge();

        buildUi();
        root.post(new Runnable() {
            @Override
            public void run() {
                GeckoEngineView.warmUp(getApplicationContext(), p);
            }
        });
        applyThemeFlags();
        restoreOrOpen();
        handleIntent(getIntent());

        root.setFocusableInTouchMode(true);
        root.requestFocus();
        if (reopenSettings) {
            reopenSettings = false;
            openSettings();
        }
        if (pendingToast != null) {
            String msg = pendingToast;
            pendingToast = null;
            toast(msg);
        }
        Intent start = getIntent();
        if (start != null) {
            if (start.getBooleanExtra("focus_search", false)) bar.beginEdit();
            if (start.getBooleanExtra("open_downloads", false)) openDownloads();
        }
    }

    // ---------------------------------------------------------------- разметка

    private void buildUi() {
        root = new FrameLayout(this);
        AuraBg bg = new AuraBg(this, p, Skin.current());
        root.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        home = new HomeView(this, p, this);
        content.addView(home, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // верх: адресная строка
        topHolder = new SwipeBar(this, swipeListener);
        topHolder.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        root.addView(topHolder, tlp);

        bar = new AddressBar(this, p);
        bar.setListener(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(54));
        blp.setMargins(U.dp(14), 0, U.dp(14), 0);
        topHolder.addView(bar, blp);

        // низ: панель навигации
        bottomBar = new SwipeBar(this, swipeListener);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackground(U.themed("navbar", p.cHigh, 32, p));
        bottomBar.setElevation(U.elev(8));
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(64), Gravity.BOTTOM);
        nlp.setMargins(U.dp(14), 0, U.dp(14), 0);
        root.addView(bottomBar, nlp);

        backIcon = null;
        bottomBar.addView(navButton(Icon.BACK, new Runnable() {
            @Override
            public void run() {
                goBack();
            }
        }), weightLp());
        bottomBar.addView(navButton(Icon.FORWARD, new Runnable() {
            @Override
            public void run() {
                goForward();
            }
        }), weightLp());
        bottomBar.addView(navButton(Icon.HOME, new Runnable() {
            @Override
            public void run() {
                showHome();
            }
        }), weightLp());
        bottomBar.addView(tabsButton(), weightLp());
        bottomBar.addView(navButton(Icon.MENU, new Runnable() {
            @Override
            public void run() {
                openMenu();
            }
        }), weightLp());

        applyInsets();
    }

    private LinearLayout.LayoutParams weightLp() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
    }

    private View navButton(final int type, final Runnable action) {
        final FrameLayout box = new FrameLayout(this);
        final Icon ic = new Icon(this).type(type).color(p.onSurfaceVariant);
        box.addView(ic, new FrameLayout.LayoutParams(U.dp(24), U.dp(24), Gravity.CENTER));
        U.bg(box, U.round(0, 26), Palette.alpha(p.onSurface, 0.08f), 26);
        Fx.press(box);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        if (type == Icon.BACK) backIcon = ic;
        if (type == Icon.FORWARD) fwdIcon = ic;
        if (type == Icon.HOME) homeIcon = ic;
        return box;
    }

    private View tabsButton() {
        final FrameLayout box = new FrameLayout(this);
        tabsIcon = new Icon(this).type(Icon.TABS).color(p.onSurfaceVariant);
        box.addView(tabsIcon, new FrameLayout.LayoutParams(U.dp(24), U.dp(24), Gravity.CENTER));
        tabBadge = U.text(this, "", 10, p.onPrimary, true);
        tabBadge.setGravity(Gravity.CENTER);
        tabBadge.setBackground(U.round(p.primary, 9));
        tabBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(U.dp(18), U.dp(18),
                Gravity.CENTER);
        badgeLp.leftMargin = U.dp(16);
        badgeLp.topMargin = U.dp(6);
        box.addView(tabBadge, badgeLp);
        U.bg(box, U.round(0, 26), Palette.alpha(p.onSurface, 0.08f), 26);
        Fx.press(box);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openTabs();
            }
        });
        return box;
    }

    // ---------------------------------------------------------------- инсеты

    private void applyInsets() {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                readInsets(insets);
                return insets;
            }
        });
        root.post(new Runnable() {
            @Override
            public void run() {
                WindowInsets wi = root.getRootWindowInsets();
                if (wi != null) readInsets(wi);
            }
        });
    }

    private void readInsets(WindowInsets insets) {
        int ime = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            U.statusInset = i.top;
            U.navInset = i.bottom;
            ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
        } else {
            U.statusInset = insets.getSystemWindowInsetTop();
            U.navInset = insets.getSystemWindowInsetBottom();
        }
        if (ime <= U.navInset) ime = 0;
        boolean changed = ime != imeInset;
        imeInset = ime;
        layoutInsets();
        if (changed) applyKeyboard();
    }

    /** Клавиатура: страница ужимается до неё, нижняя панель уезжает. */
    private void applyKeyboard() {
        boolean kb = imeInset > 0;
        int h = bottomBar.getHeight() > 0 ? bottomBar.getHeight() : U.dp(64);
        bottomBar.animate().cancel();
        bottomBar.animate()
                .translationY(kb ? h + U.navInset + U.dp(26) : 0f)
                .alpha(kb ? 0f : 1f)
                .setDuration(kb ? 200 : 280)
                .start();
    }

    private void layoutInsets() {
        int topH = U.statusInset + U.dp(8 + 54 + 10);
        int botH = imeInset > 0
                ? imeInset + U.dp(4)
                : U.navInset + U.dp(12 + 64 + 6);

        FrameLayout.LayoutParams clp = (FrameLayout.LayoutParams) content.getLayoutParams();
        clp.topMargin = topH;
        clp.bottomMargin = botH;
        content.setLayoutParams(clp);

        FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) topHolder.getLayoutParams();
        tlp.topMargin = U.statusInset + U.dp(8);
        topHolder.setLayoutParams(tlp);

        FrameLayout.LayoutParams nlp = (FrameLayout.LayoutParams) bottomBar.getLayoutParams();
        nlp.bottomMargin = U.navInset + U.dp(12);
        bottomBar.setLayoutParams(nlp);

        if (home != null) {
            home.setPadding(0, U.dp(2), 0, U.dp(20));
        }
        if (engineBox != null) {
            FrameLayout.LayoutParams elp =
                    (FrameLayout.LayoutParams) engineBox.getLayoutParams();
            if (elp != null && (elp.topMargin != topH || elp.bottomMargin != botH)) {
                elp.topMargin = topH;
                elp.bottomMargin = botH;
                engineBox.setLayoutParams(elp);
            }
        }
        if (geckoView != null) geckoView.setKeyboardInset(imeInset);
    }

    private void isEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void applyThemeFlags() {
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        boolean light = !p.dark;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        } else {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (light) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (light) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    // ---------------------------------------------------------------- вкладки

    private Tab createTab() {
        PageView page = new PageView(this, p, pageCallback);
        final Tab t = new Tab(page);
        page.setVisibility(View.GONE);
        content.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.setVisibility(View.GONE);
        return t;
    }

    private final PageView.Callback pageCallback = new PageView.Callback() {
        @Override
        public void onStarted(PageView v, String url) {
            if (geckoVisible()) return;
            if (url == null || url.startsWith("about:")) return;
            Tab t = tabOf(v);
            if (t == null) return;
            t.loading = true;
            t.progress = 0;
            t.url = url;
            if (t == current()) {
                showPage(t);
                bar.setUrl(url);
                bar.setLoading(true);
            }
            updateNav();
        }

        @Override
        public void onFinished(PageView v, String url) {
            if (geckoVisible()) return;
            if (url == null || url.startsWith("about:")) return;
            Tab t = tabOf(v);
            if (t == null) return;
            t.loading = false;
            t.progress = 100;
            String u = v.url();
            if (u != null && !u.isEmpty()) t.url = u;
            if (!incognito && !t.isHome()) {
                Store.addHistory(MainActivity.this, t.url, t.title);
                Store.addVisit(MainActivity.this, t.url);
            }
            if (pendingEngine) {
                pendingEngine = false;
                openEngine();
            }
            if (t == current()) {
                bar.setUrl(t.url);
                bar.setLoading(false);
                bar.setProgress(100);
            }
            updateNav();
            saveSession();
            if (switcher != null && switcher.isOpen()) switcher.refresh();
        }

        @Override
        public void onProgress(PageView v, int progress) {
            if (geckoVisible()) return;
            Tab t = tabOf(v);
            if (t == null) return;
            t.progress = progress;
            if (t == current()) bar.setProgress(progress);
        }

        @Override
        public void onTitle(PageView v, String title) {
            if (geckoVisible()) return;
            Tab t = tabOf(v);
            if (t == null) return;
            if (title != null && !title.trim().isEmpty()) {
                t.title = title;
                saveSession();
            }
        }

        @Override
        public void onIcon(PageView v, Bitmap icon) {
            Tab t = tabOf(v);
            if (t != null) t.icon = icon;
        }

        @Override
        public void onUrlChanged(PageView v, String url) {
            if (geckoVisible()) return;
            if (url == null || url.startsWith("about:")) return;
            Tab t = tabOf(v);
            if (t == null) return;
            t.url = url;
            if (t == current() && !bar.isEditing()) bar.setUrl(url);
        }

        @Override
        public void onNewWindow(String url) {
            Tab origin = current();
            newTab(url);
            Tab opened = current();
            if (opened != null) opened.opener = origin;
        }

        @Override
        public void onDownload(String url, String userAgent, String contentDisposition,
                               String mime, long size) {
            startDownload(url, userAgent, contentDisposition, mime);
        }

        @Override
        public boolean onExternalApp(String url) {
            return openExternal(url);
        }

        @Override
        public boolean onLongPress(String url, boolean image) {
            openLinkSheet(url, image);
            return true;
        }

        @Override
        public void onBlocked() {
            Store.addBlocked(MainActivity.this);
        }

        @Override
        public boolean onProtected(String url) {
            if (!Store.isProtected(MainActivity.this, url)) return false;
            final String target = url;
            askPin(new Runnable() {
                @Override
                public void run() {
                    Tab t = current();
                    if (t == null) return;
                    t.url = target;
                    t.page.load(target);
                    bar.setUrl(target);
                }
            });
            return true;
        }
    };

    private Tab tabOf(PageView v) {
        for (Tab t : tabs) if (t.page == v) return t;
        return null;
    }

    private Tab current() {
        if (cur < 0 || cur >= tabs.size()) return null;
        return tabs.get(cur);
    }

    private void newTab(String url) {
        Tab t = createTab();
        tabs.add(t);
        select(tabs.size() - 1, false);
        if (url != null && !url.isEmpty()) {
            openInCurrent(url);
        } else {
            showHome();
        }
        updateTabs();
        saveSession();
    }

    private void select(int index, boolean animate) {
        if (index < 0 || index >= tabs.size()) return;
        int prev = cur;
        cur = index;
        Tab t = tabs.get(index);
        for (Tab other : tabs) {
            other.page.setVisibility(View.GONE);
            other.page.setTranslationX(0f);
            other.page.setAlpha(1f);
            if (other != t) {
                try {
                    other.page.web.onPause();
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            t.page.web.onResume();
        } catch (Throwable ignored) {
        }
        if (prev != cur && geckoVisible() && !t.isHome() && !t.url.isEmpty()) {
            geckoView.load(t.url);
        }
        home.setTranslationX(0f);
        home.setAlpha(1f);
        if (t.isHome()) {
            home.setVisibility(View.VISIBLE);
            home.refresh();
        } else {
            home.setVisibility(View.GONE);
            t.page.setVisibility(View.VISIBLE);
        }
        if (animate && prev != index) {
            View shown = t.isHome() ? home : t.page;
            float from = (index > prev ? 1f : -1f) * U.dpf(30);
            shown.setTranslationX(from);
            shown.setAlpha(0.35f);
            shown.animate().translationX(0f).alpha(1f).setDuration(250)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                    .start();
        }
        bar.setUrl(t.url);
        bar.setLoading(t.loading);
        if (t.loading) bar.setProgress(t.progress);
        bar.setPlaceholder(incognito
                ? "Инкогнито · поиск или адрес"
                : "Поиск в интернете или адрес");
        updateNav();
        updateTabs();
    }

    /** Смахнули панель вбок: соседняя вкладка. */
    private void switchTab(int direction) {
        int next = cur + direction;
        if (next < 0 || next >= tabs.size()) return;
        select(next, true);
        try {
            root.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        } catch (Throwable ignored) {
        }
    }

    private void updateTabs() {
        if (tabBadge == null) return;
        int n = tabs.size();
        if (n > 1) {
            tabBadge.setVisibility(View.VISIBLE);
            tabBadge.setText(String.valueOf(n));
        } else {
            tabBadge.setVisibility(View.GONE);
        }
    }

    private void closeTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        final Tab t = tabs.remove(index);
        content.removeView(t.page);
        t.page.setVisibility(View.GONE);
        lastClosed = t;
        lastClosedIndex = index;
        final int token = ++restoreToken;
        showUndoBar(token);
        root.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (token == restoreToken && lastClosed == t) {
                    try {
                        t.page.destroy();
                    } catch (Throwable ignored) {
                    }
                    lastClosed = null;
                }
            }
        }, 5000);
        if (tabs.isEmpty()) {
            newTab(null);
            return;
        }
        if (cur >= tabs.size()) cur = tabs.size() - 1;
        select(cur, false);
        updateTabs();
        saveSession();
    }

    private void showUndoBar(final int token) {
        if (undoBar != null) {
            root.removeView(undoBar);
            undoBar = null;
        }
        LinearLayout bar = U.row(this);
        bar.setBackground(U.round(p.inverseSurface, 22));
        bar.setElevation(U.elev(40));
        TextView msg = U.text(this, "Вкладка закрыта", 13.5f, p.inverseOnSurface, true);
        msg.setPadding(U.dp(16), 0, U.dp(8), 0);
        bar.addView(msg);
        TextView undo = U.text(this, "Отменить", 13.5f, p.inversePrimary, true);
        undo.setPadding(U.dp(8), U.dp(12), U.dp(16), U.dp(12));
        undo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restoreClosed(token);
            }
        });
        bar.addView(undo);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = U.navInset + U.dp(88);
        root.addView(bar, lp);
        undoBar = bar;
        bar.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (undoBar == bar) {
                    root.removeView(bar);
                    undoBar = null;
                }
            }
        }, 5000);
    }

    private void restoreClosed(int token) {
        if (token != restoreToken || lastClosed == null) return;
        restoreToken++;
        Tab t = lastClosed;
        lastClosed = null;
        int index = Math.min(lastClosedIndex, tabs.size());
        tabs.add(index, t);
        content.addView(t.page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        select(index, false);
        updateTabs();
        saveSession();
        if (undoBar != null) {
            root.removeView(undoBar);
            undoBar = null;
        }
        toast("Вкладка восстановлена");
    }

    /** Нажатие «назад» в вкладке, открытой из другой: вернуться к ней. */
    private void backToOpener(Tab t) {
        Tab opener = t.opener;
        int index = tabs.indexOf(t);
        if (index < 0) return;
        tabs.remove(index);
        content.removeView(t.page);
        t.page.destroy();
        int openerIndex = tabs.indexOf(opener);
        if (openerIndex >= 0) {
            select(openerIndex, true);
        } else if (!tabs.isEmpty()) {
            select(Math.min(index, tabs.size() - 1), false);
        } else {
            newTab(null);
        }
        updateTabs();
        saveSession();
    }

    private void closeAllTabs() {
        for (Tab t : new ArrayList<>(tabs)) {
            content.removeView(t.page);
            try {
                t.page.destroy();
            } catch (Throwable ignored) {
            }
        }
        tabs.clear();
        newTab(null);
        toast("Все вкладки закрыты");
    }

    private void showPage(Tab t) {
        home.setVisibility(View.GONE);
        t.page.setVisibility(View.VISIBLE);
    }

    private void showHome() {
        final Tab t = current();
        if (t == null) return;
        t.url = "";
        t.title = "Новая вкладка";
        t.icon = null;
        t.thumb = null;
        try {
            t.page.web.loadUrl("about:blank");
        } catch (Throwable ignored) {
        }
        t.page.setVisibility(View.GONE);
        home.setVisibility(View.VISIBLE);
        home.refresh();
        bar.setUrl("");
        bar.setLoading(false);
        bar.collapse();
        updateNav();
        updateTabs();
        if (engineBox != null) engineBox.setVisibility(View.GONE);
    }

    private void openInCurrent(String url) {
        Tab t = current();
        if (t == null) return;
        if (Store.isProtected(this, url)) {
            final String target = url;
            askPin(new Runnable() {
                @Override
                public void run() {
                    Tab cur = current();
                    if (cur == null) return;
                    cur.url = target;
                    cur.page.load(target);
                    bar.setUrl(target);
                }
            });
            return;
        }
        if (engineDefault && (url.startsWith("http://") || url.startsWith("https://"))) {
            engineNavigate(url);
            return;
        }
        t.url = url;
        t.loading = true;
        home.setVisibility(View.GONE);
        t.page.setVisibility(View.VISIBLE);
        bar.setUrl(url);
        bar.setLoading(true);
        t.page.load(url);
        saveSession();
    }

    public void openUrlFromUi(String url) {
        openInCurrent(url);
    }

    private void updateNav() {
        Tab t = current();
        boolean back = geckoVisible() ? geckoView.canBack()
                : t != null && t.page.canGoBack();
        boolean fwd = geckoVisible() ? geckoView.canForward()
                : t != null && t.page.canGoForward();
        if (backIcon != null) {
            backIcon.color(back ? p.onSurface : Palette.alpha(p.onSurface, 0.28f));
        }
        if (fwdIcon != null) {
            fwdIcon.color(fwd ? p.onSurface : Palette.alpha(p.onSurface, 0.28f));
        }
        if (homeIcon != null) {
            homeIcon.type(t != null && t.isHome() ? Icon.HOME : Icon.HOME);
        }
    }

    private boolean geckoVisible() {
        return engineBox != null && engineBox.getVisibility() == View.VISIBLE
                && geckoView != null;
    }

    private void goBack() {
        if (geckoVisible() && geckoView.back()) {
            updateNav();
            return;
        }
        Tab t = current();
        if (t != null && t.page.canGoBack()) {
            t.page.web.goBack();
            updateNav();
        }
    }

    private void goForward() {
        if (geckoVisible() && geckoView.forward()) {
            updateNav();
            return;
        }
        Tab t = current();
        if (t != null && t.page.canGoForward()) {
            t.page.web.goForward();
            updateNav();
        }
    }

    // ---------------------------------------------------------------- адресная

    @Override
    public void onGo(String text) {
        String url = normalize(text);
        openInCurrent(url);
    }

    @Override
    public void onEditing(boolean editing) {
        animateBars(editing);
    }

    private void animateBars(boolean editing) {
        bottomBar.animate().cancel();
        bottomBar.animate()
                .translationY(editing ? U.dpf(110) : 0f)
                .alpha(editing ? 0f : 1f)
                .setDuration(editing ? 220 : 320)
                .start();
    }

    @Override
    public void onStopPressed() {
        if (geckoVisible()) geckoView.stop();
        Tab t = current();
        if (t != null) {
            t.page.web.stopLoading();
            t.page.stopRefresh();
        }
        bar.setLoading(false);
    }

    @Override
    public void onReload() {
        if (geckoVisible()) {
            geckoView.reload();
            return;
        }
        Tab t = current();
        if (t != null && !t.isHome()) t.page.web.reload();
    }

    @Override
    public void onFocusGain() {
    }

    private String normalize(String text) {
        String t = text.trim();
        if (t.isEmpty()) return "";
        if (t.startsWith("http://") || t.startsWith("https://") || t.startsWith("file:")
                || t.startsWith("content:") || t.startsWith("about:")) return t;
        if (t.startsWith("/")) return Uri.fromFile(new File(t)).toString();
        if (t.startsWith("www.")) return "https://" + t;
        boolean looksUrl = !t.contains(" ")
                && (t.contains(".") || t.startsWith("localhost"))
                && !t.endsWith(".");
        if (looksUrl) return "https://" + t;
        return Store.searchUrl(this, t);
    }

    // ---------------------------------------------------------------- домашняя

    @Override
    public void onSearch(String query) {
        openInCurrent(Store.searchUrl(this, query));
    }

    @Override
    public void onOpen(String url) {
        openInCurrent(url);
    }

    // ---------------------------------------------------------------- панели

    private void openTabs() {
        if (switcher == null) {
            switcher = new TabSwitcher(this, p, new TabSwitcher.Listener() {
                @Override
                public void onPick(int index) {
                    switcher.close(new Runnable() {
                        @Override
                        public void run() {
                            select(index, true);
                        }
                    });
                }

                @Override
                public void onClose(int index) {
                    closeTab(index);
                    if (switcher.isOpen()) switcher.refresh();
                }

                @Override
                public void onNew() {
                    switcher.close(new Runnable() {
                        @Override
                        public void run() {
                            newTab(null);
                        }
                    });
                }

                @Override
                public void onCloseAll() {
                    switcher.close(new Runnable() {
                        @Override
                        public void run() {
                            closeAllTabs();
                        }
                    });
                }

                @Override
                public void onDismiss() {
                }
            });
            root.addView(switcher, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        switcher.show(tabs, cur);
    }

    private void openMenu() {
        if (menu == null) {
            menu = new MenuSheet(this, p, new MenuSheet.Listener() {
                @Override
                public void onAction(int action) {
                    handleMenu(action);
                }
            });
            root.addView(menu, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        Tab t = current();
        menu.show(t != null && !t.isHome() && Store.isFavorite(this, t.url),
                t != null && !t.isHome(), t != null && t.desktop);
    }

    private void handleMenu(int action) {
        Tab t = current();
        switch (action) {
            case MenuSheet.NEW_TAB:
                newTab(null);
                break;
            case MenuSheet.BOOKMARKS:
                openExplorer(true);
                break;
            case MenuSheet.HISTORY:
                openExplorer(false);
                break;
            case MenuSheet.DOWNLOADS:
                openDownloads();
                break;
            case MenuSheet.PATCHES:
                openPatches();
                break;
            case MenuSheet.SITE:
                openSiteSheet();
                break;
            case MenuSheet.ENGINE:
                openEngine();
                break;
            case MenuSheet.SAVE_TEXT:
                saveArticle();
                break;
            case MenuSheet.SAVE_MHTML:
                saveHtml();
                break;
            case MenuSheet.TRANSLATE:
                translatePage();
                break;
            case MenuSheet.OPEN_FILE:
                pickLocalFile();
                break;
            case MenuSheet.FIND:
                openFind();
                break;
            case MenuSheet.DESKTOP:
                toggleDesktop();
                break;
            case MenuSheet.SHARE:
                sharePage();
                break;
            case MenuSheet.BOOKMARK_THIS:
                if (t != null && !t.isHome()) {
                    Store.toggleFavorite(this, t.url, t.title);
                    toast(Store.isFavorite(this, t.url) ? "Добавлено в закладки" : "Убрано из закладок");
                }
                break;
            case MenuSheet.SETTINGS:
                openSettings();
                break;
            case MenuSheet.COPY:
                copyUrl();
                break;
        }
    }

    private Explorer explorerInstance;
    private DownloadsScreen downloadsInstance;
    private MediaScreen media;
    private FindBar findBar;
    private LinkSheet linkSheet;
    private PatchSheet patchSheet;
    private SiteSheet siteSheet;
    private FrameLayout engineBox;
    private GeckoEngineView geckoView;
    private final FindBar.Host findHost = new FindBar.Host() {
        @Override
        public void find(String query) {
            if (geckoView != null) geckoView.find(query);
        }

        @Override
        public void findNext(boolean forward) {
            if (geckoView != null) geckoView.findNext(forward);
        }

        @Override
        public void clear() {
            if (geckoView != null) geckoView.clearFind();
        }
    };
    private boolean geckoRecorded;
    private static final int GECKO_FILE_PICK = 9022;
    private org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt pendingFilePrompt;
    private org.mozilla.geckoview.GeckoResult<
            org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> pendingFileResult;
    private String geckoError;

    private void openLinkSheet(final String url, boolean image) {
        if (linkSheet == null) {
            linkSheet = new LinkSheet(this, p, new LinkSheet.Listener() {
                @Override
                public void onNewTab(String u) {
                    newTab(u);
                }

                @Override
                public void onOpenHere(String u) {
                    openInCurrent(u);
                }

                @Override
                public void onCopy(String u) {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("url", u));
                        toast("Ссылка скопирована");
                    }
                }

                @Override
                public void onShare(String u) {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, u);
                    startActivity(Intent.createChooser(i, "Поделиться ссылкой"));
                }

                @Override
                public void onDownload(String u, boolean img) {
                    startDownload(u, AuraDownloads.ua(), null, img ? "image/*" : null);
                }
            });
            root.addView(linkSheet, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        linkSheet.show(url, image);
    }

    private void openPatches() {
        if (patchSheet == null) {
            patchSheet = new PatchSheet(this, p, new PatchSheet.Listener() {
                @Override
                public void onChanged(String key) {
                    if ("engine_default".equals(key)) {
                        engineDefault = Store.bool(MainActivity.this, "engine_default", true);
                        toast(engineDefault ? "Движок Ауры включён" : "Обычный режим");
                    } else if ("incognito".equals(key)) {
                        incognito = Store.bool(MainActivity.this, "incognito", false);
                        toast(incognito ? "Инкогнито включено" : "Инкогнито выключено");
                        saveSession();
                        select(cur, false);
                    } else {
                        toast("Перезагрузите страницу, чтобы применить");
                        Tab t = current();
                        if (t != null && !t.isHome()) t.page.web.reload();
                    }
                }
            });
            root.addView(patchSheet, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        patchSheet.show();
    }

    private String pageName(Tab t) {
        String h = Store.host(t.url);
        if (h.isEmpty()) h = "страница";
        return h.replaceAll("[^a-zA-Z0-9.-]", "_");
    }

    private void saveHtml() {
        final Tab t = current();
        if (t == null || t.isHome()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String html = AuraDownloads.fetchHtml(t.url, AuraDownloads.ua());
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (html == null || html.isEmpty()) {
                            toast("Не удалось сохранить страницу");
                            return;
                        }
                        try {
                            AuraDownloads.get().addSaved(pageName(t) + ".html",
                                    "text/html", html.getBytes("UTF-8"));
                            toast("Страница сохранена в Загрузки");
                        } catch (Throwable ignored) {
                            toast("Не удалось сохранить страницу");
                        }
                    }
                });
            }
        }, "aura-save-html").start();
    }

    private static void collectText(EngineDom.Node n, StringBuilder out) {
        if (n == null) return;
        if (n.isText()) {
            String v = n.text.trim();
            if (!v.isEmpty()) out.append(v).append('\n');
            return;
        }
        for (EngineDom.Node c : n.children) collectText(c, out);
    }

    private void saveArticle() {
        final Tab t = current();
        if (t == null || t.isHome()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String html = AuraDownloads.fetchHtml(t.url, AuraDownloads.ua());
                String text;
                try {
                    EngineDom.Node root = EngineDom.parse(html == null ? "" : html);
                    EngineDom.Node body = EngineReader.tidy(EngineReader.pick(root));
                    StringBuilder sb = new StringBuilder();
                    collectText(body, sb);
                    text = (t.title == null ? "" : t.title) + "\n\n" + sb.toString();
                } catch (Throwable e) {
                    text = "";
                }
                final String textFinal = text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (textFinal == null || textFinal.trim().isEmpty()) {
                            toast("Не удалось выделить статью");
                            return;
                        }
                        try {
                            AuraDownloads.get().addSaved(pageName(t) + ".txt",
                                    "text/plain", textFinal.getBytes("UTF-8"));
                            toast("Статья сохранена в Загрузки");
                        } catch (Throwable ignored) {
                            toast("Не удалось сохранить статью");
                        }
                    }
                });
            }
        }, "aura-save-text").start();
    }

    private void translatePage() {
        Tab t = current();
        if (t == null || t.isHome()) return;
        try {
            String url = "https://translate.google.com/translate?sl=auto&tl=ru&u="
                    + java.net.URLEncoder.encode(t.url, "UTF-8");
            newTab(url);
        } catch (Throwable e) {
            toast("Не удалось перевести страницу");
        }
    }

    private void ensureEngineBox() {
        if (engineBox != null) return;
        engineBox = new FrameLayout(this);
        engineBox.setBackgroundColor(p.background);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);


        try {
            geckoView = new GeckoEngineView(this, p);
        } catch (Throwable t) {
            geckoView = null;
            geckoError = String.valueOf(t);
            try {
                android.util.Log.e("AuraGecko", "Gecko init failed", t);
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                        "aura_gecko_error.txt");
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_DOWNLOADS);
                android.net.Uri uri = getContentResolver().insert(
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                if (os != null) {
                    java.io.PrintWriter out = new java.io.PrintWriter(os);
                    t.printStackTrace(out);
                    out.close();
                }
            } catch (Throwable ignored) {
            }
        }
        if (geckoView != null) {
            geckoView.setListener(new GeckoEngineView.Listener() {
                @Override
                public void onLocation(final String u, final String pageTitle) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Tab t = current();
                            if (t == null) return;
                            if (u != null && !u.isEmpty()) {
                                t.url = u;
                                bar.setUrl(u);
                                saveSession();
                                updateNav();
                            }
                            if (pageTitle != null && !pageTitle.isEmpty()) t.title = pageTitle;
                        }
                    });
                }

                @Override
                public void onProgress(final int progress) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            bar.setProgress(progress);
                            bar.setLoading(progress < 100);
                            updateNav();
                            if (progress >= 100 && !geckoRecorded && !incognito) {
                                geckoRecorded = true;
                                Tab t = current();
                                if (t != null && !t.isHome() && !t.url.isEmpty()) {
                                    Store.addHistory(MainActivity.this, t.url, t.title);
                                    Store.addVisit(MainActivity.this, t.url);
                                }
                            }
                        }
                    });
                }

                @Override
                public void onError(String u, String message) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            toast("Не удалось загрузить страницу");
                            bar.setLoading(false);
                        }
                    });
                }

                @Override
                public void onDownload(final String u, final String disposition,
                                       final String mime) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            startDownload(u, AuraDownloads.ua(), disposition, mime);
                        }
                    });
                }

                @Override
                public void onBeforeUnload(
                        final org.mozilla.geckoview.GeckoSession.PromptDelegate.BeforeUnloadPrompt prompt,
                        final org.mozilla.geckoview.GeckoResult<
                                org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> res) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            AuraDialog.confirm(MainActivity.this, p,
                                    "Несохранённые данные",
                                    "Покинуть страницу? Введённые данные могут быть потеряны.",
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            res.complete(prompt.confirm(
                                                    org.mozilla.geckoview.AllowOrDeny.ALLOW));
                                        }
                                    },
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            res.complete(prompt.confirm(
                                                    org.mozilla.geckoview.AllowOrDeny.DENY));
                                        }
                                    });
                        }
                    });
                }

                @Override
                public void onFilePrompt(
                        final org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt prompt,
                        final org.mozilla.geckoview.GeckoResult<
                                org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse> res) {
                    pendingFilePrompt = prompt;
                    pendingFileResult = res;
                    final Intent fallback = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    fallback.addCategory(Intent.CATEGORY_OPENABLE);
                    fallback.setType("*/*");
                    fallback.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    try {
                        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        pick.addCategory(Intent.CATEGORY_OPENABLE);
                        String[] types = prompt.mimeTypes;
                        String base = "*/*";
                        java.util.ArrayList<String> clean =
                                new java.util.ArrayList<String>();
                        boolean images = false;
                        if (types != null) {
                            for (String one : types) {
                                if (one == null) continue;
                                String t = one.trim().toLowerCase(java.util.Locale.US);
                                if (t.isEmpty()) continue;
                                if (t.startsWith(".")) t = t.substring(1);
                                if (t.equals("apk")) {
                                    clean.add("application/vnd.android.package-archive");
                                    continue;
                                }
                                if (t.equals("png")) {
                                    clean.add("image/png");
                                    images = true;
                                    continue;
                                }
                                if (t.equals("jpg") || t.equals("jpeg")) {
                                    clean.add("image/jpeg");
                                    images = true;
                                    continue;
                                }
                                if (t.equals("gif")) {
                                    clean.add("image/gif");
                                    images = true;
                                    continue;
                                }
                                if (t.equals("webp")) {
                                    clean.add("image/webp");
                                    images = true;
                                    continue;
                                }
                                if (t.startsWith("image/")) {
                                    clean.add(t);
                                    images = true;
                                    continue;
                                }
                                // Настоящий MIME-тип вида type/subtype.
                                if (t.contains("/") && !t.contains("*")) clean.add(t);
                            }
                        }
                        if (images) {
                            base = "image/*";
                        } else if (!clean.isEmpty()) {
                            base = clean.get(0);
                        }
                        pick.setType(base);
                        if (clean.size() > 1 && !images) {
                            pick.putExtra(Intent.EXTRA_MIME_TYPES,
                                    clean.toArray(new String[0]));
                        }
                        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                        startActivityForResult(pick, GECKO_FILE_PICK);
                    } catch (Throwable t) {
                        writePickerError(t);
                        try {
                            startActivityForResult(fallback, GECKO_FILE_PICK);
                        } catch (Throwable ignored) {
                            res.complete(prompt.dismiss());
                            pendingFilePrompt = null;
                            pendingFileResult = null;
                        }
                    }
                }
            });
            col.addView(geckoView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }

        engineBox.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        elp.topMargin = U.statusInset + U.dp(8 + 54 + 6);
        elp.bottomMargin = U.navInset + U.dp(12 + 64 + 6);
        root.addView(engineBox, elp);
    }

    private void closeEngine(boolean loadPage) {
        if (engineBox == null) return;
        engineBox.setVisibility(View.GONE);
        Tab t = current();
        if (t == null || t.url.isEmpty()) return;
        if (loadPage || t.page.getVisibility() != View.VISIBLE) {
            t.page.setVisibility(View.VISIBLE);
            t.page.load(t.url);
        }
    }

    /** Переход через встроенный движок Gecko (не системный WebView). */
    private void engineNavigate(final String url) {
        final Tab t = current();
        if (t == null) return;
        t.url = url;
        t.loading = true;
        home.setVisibility(View.GONE);
        t.page.setVisibility(View.GONE);
        bar.setUrl(url);
        bar.setLoading(true);
        saveSession();
        ensureEngineBox();
        if (geckoView == null) {
            toast("Gecko недоступен: " + geckoError);
            engineBox.setVisibility(View.GONE);
            t.page.setVisibility(View.VISIBLE);
            t.page.load(url);
            return;
        }
        engineBox.setVisibility(View.VISIBLE);
        geckoRecorded = false;
        geckoView.load(url);
    }

    private void openEngine() {
        final Tab t = current();
        if (t == null || t.isHome()) return;
        engineNavigate(t.url);
    }

    public void askPin(final Runnable success) {
        if (System.currentTimeMillis() < pinUnlockedUntil) {
            success.run();
            return;
        }
        AuraDialog.input(this, p, "PIN-код", "Введите PIN для доступа", "PIN",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD,
                new AuraDialog.Input() {
                    @Override
                    public void on(String value) {
                        if (value.equals(Store.pin(MainActivity.this))) {
                            pinUnlockedUntil = System.currentTimeMillis() + 10 * 60 * 1000L;
                            success.run();
                        } else {
                            AuraDialog.error(MainActivity.this, p, "Неверный PIN",
                                    "Попробуйте ввести код ещё раз", new Runnable() {
                                        @Override
                                        public void run() {
                                            askPin(success);
                                        }
                                    });
                        }
                    }
                });
    }

    private void openSiteSheet() {
        final Tab t = current();
        if (t == null) return;
        if (siteSheet == null) {
            siteSheet = new SiteSheet(this, p, Store.host(t.url), t.page.web,
                    new SiteSheet.Listener() {
                        @Override
                        public void onDesktopToggle() {
                            toggleDesktop();
                        }

                        @Override
                        public void onReload() {
                            Tab curTab = current();
                            if (curTab != null && !curTab.isHome()) curTab.page.web.reload();
                        }
                    });
            root.addView(siteSheet, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        siteSheet.show();
    }

    private void openMedia(final android.net.Uri uri, String name, String mime) {
        if (media == null) {
            media = new MediaScreen(this, p, new MediaScreen.Listener() {
                @Override
                public void onClose() {
                }
            });
            root.addView(media, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        media.open(uri, name, mime);
    }

    private void openExplorer(boolean bookmarks) {
        if (explorer == null) {
            explorer = new Explorer(this, p, new Explorer.Listener() {
                @Override
                public void onOpen(String url) {
                    explorer.close(new Runnable() {
                        @Override
                        public void run() {
                            openInCurrent(url);
                        }
                    });
                }

                @Override
                public void onClose() {
                }
            });
            root.addView(explorer, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        explorerInstance = explorer;
        explorer.open(bookmarks);
    }

    private void openDownloads() {
        if (downloadsInstance == null) {
            downloadsInstance = new DownloadsScreen(this, p, new DownloadsScreen.Listener() {
                @Override
                public void onClose() {
                }

                @Override
                public void onOpenTab(String url) {
                    openInCurrent(url);
                }

                @Override
                public void onOpenMedia(android.net.Uri uri, String name, String mime) {
                    openMedia(uri, name, mime);
                }
            });
            root.addView(downloadsInstance, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        downloadsInstance.open();
    }

    private void openSettings() {
        if (settings == null) {
            settings = new SettingsScreen(this, p, new SettingsScreen.Listener() {
                @Override
                public void onChanged() {
                    reopenSettings = true;
                    recreate();
                }
            });
            root.addView(settings, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        settings.open();
    }

    // ---------------------------------------------------------------- темы

    public void openThemeHelp() {
        if (themeHelp == null) {
            themeHelp = new ThemeHelp(this, p, new ThemeHelp.Listener() {
                @Override
                public void onClose() {
                }

                @Override
                public void onExport() {
                    exportThemeExample();
                }
            });
            root.addView(themeHelp, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        themeHelp.open();
    }

    public void pickThemeZip() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/zip", "application/x-zip-compressed",
                    "application/octet-stream"});
            startActivityForResult(i, THEME_PICK);
        } catch (Exception e) {
            toast("Не нашлось приложения для выбора файла");
        }
    }

    private void importTheme(final Uri uri) {
        if (uri == null) return;
        toast("Загружаю тему…");
        final String fallback = guessName(uri);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String id = null;
                String error = null;
                try {
                    java.io.InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new Exception("Файл не открылся");
                    Theme t = Theme.importZip(MainActivity.this, in, fallback);
                    id = t.id;
                } catch (Exception e) {
                    error = e.getMessage();
                }
                final String gotId = id;
                final String gotError = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gotId != null) {
                            Theme.activate(MainActivity.this, gotId);
                            Palette.reset();
                            toast("Тема добавлена");
                            if (settings != null) settings.onThemeImported();
                        } else {
                            toast(gotError == null ? "Не удалось загрузить тему" : gotError);
                        }
                    }
                });
            }
        }).start();
    }

    private void exportThemeExample() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String file = null;
                String error = null;
                try {
                    file = Theme.exportExample(MainActivity.this);
                } catch (Exception e) {
                    error = e.getMessage();
                }
                final String gotFile = file;
                final String gotError = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gotFile != null) toast("Пример в Загрузках: " + gotFile);
                        else toast(gotError == null ? "Не удалось сохранить пример" : gotError);
                    }
                });
            }
        }).start();
    }

    private String guessName(Uri uri) {
        String s = uri.getLastPathSegment();
        if (s == null) return "Своя тема";
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        int dot = s.lastIndexOf('.');
        if (dot > 0) s = s.substring(0, dot);
        return s.isEmpty() ? "Своя тема" : s;
    }

    /**
     * Перезапуск: сбрасываем кэш палитры, закрываем задачу и открываем
     * MainActivity заново. Экран пересобирается с нуля, поэтому тема
     * применяется целиком и сразу.
     */
    public void restartApp() {
        Palette.reset();
        pendingToast = null;
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Throwable e) {
            recreate();
            return;
        }
        finish();
    }

    private void openFind() {
        Tab t = current();
        if (t == null || t.isHome()) return;
        if (findBar == null) {
            findBar = new FindBar(this, p, findHost, new FindBar.Listener() {
                @Override
                public void onDone() {
                }
            });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM);
            lp.setMargins(U.dp(14), 0, U.dp(14), 0);
            root.addView(findBar, lp);
            findBar.setLayoutParams(lp);
        }
        findBar.attach(findHost);
        findBar.show();
    }

    private void toggleDesktop() {
        Tab t = current();
        if (t == null) return;
        t.desktop = !t.desktop;
        toast(t.desktop ? "Десктопная версия" : "Мобильная версия");
        if (geckoVisible()) geckoView.reload();
    }


    private String uabase(String ua) {
        return ua.replace("Mobile", "").replace("Android", "").trim();
    }

    private void sharePage() {
        Tab t = current();
        if (t == null || t.isHome()) return;
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, t.url);
        startActivity(Intent.createChooser(i, "Поделиться ссылкой"));
    }

    private void copyUrl() {
        Tab t = current();
        if (t == null || t.isHome()) return;
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("url", t.url));
            toast("Ссылка скопирована");
        }
    }

    // ---------------------------------------------------------------- загрузки

    /**
     * Имя файла: сначала Content-Disposition, затем расширение из URL,
     * в крайнем случае — расширение по MIME. main protection от «.bin»,
     * который Android подставляет, когда сервер не прислал имя.
     */
    private String downloadName(String url, String disp, String mime) {
        String ext = mimeExt(mime);
        String name = dispositionName(disp);
        if (name == null && url != null && !url.startsWith("data:")) {
            try {
                String path = Uri.parse(url).getPath();
                if (path != null) {
                    String seg = path.substring(path.lastIndexOf('/') + 1);
                    if (seg.length() > 1 && seg.indexOf('.') > 0) name = Uri.decode(seg);
                }
            } catch (Throwable ignored) {
            }
        }
        if (name == null || name.trim().isEmpty()) name = "aura_download";
        name = name.replace('/', '_').replace('\\', '_')
                .replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim();
        String lower = name.toLowerCase(java.util.Locale.US);
        if (lower.endsWith(".bin") && ext != null && !".bin".equals(ext)) {
            name = name.substring(0, name.length() - 4);
        }
        if (name.indexOf('.') < 0 && ext != null) name += ext;
        if (name.isEmpty()) name = "aura_download" + (ext == null ? "" : ext);
        return name;
    }

    private static String dispositionName(String d) {
        if (d == null) return null;
        String low = d.toLowerCase(java.util.Locale.US);
        int star = low.indexOf("filename*=");
        if (star >= 0) {
            String v = d.substring(star + 10).trim();
            int semi = v.indexOf(';');
            if (semi >= 0) v = v.substring(0, semi);
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                v = v.substring(1, v.length() - 1);
            }
            int q = v.indexOf('\'');
            int q2 = v.indexOf('\'', q + 1);
            if (q >= 0 && q2 > q) v = v.substring(q2 + 1);
            try {
                v = Uri.decode(v);
            } catch (Throwable ignored) {
            }
            return v.isEmpty() ? null : v;
        }
        int i = low.indexOf("filename=");
        if (i >= 0) {
            String v = d.substring(i + 9).trim();
            int semi = v.indexOf(';');
            if (semi >= 0) v = v.substring(0, semi);
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                v = v.substring(1, v.length() - 1);
            }
            return v.isEmpty() ? null : v;
        }
        return null;
    }

    private static String mimeExt(String mime) {
        if (mime == null) return null;
        String m = mime.toLowerCase(java.util.Locale.US).trim();
        if (m.contains("jpeg") || m.contains("jpg")) return ".jpg";
        if (m.contains("png")) return ".png";
        if (m.contains("webp")) return ".webp";
        if (m.contains("gif")) return ".gif";
        if (m.contains("bmp")) return ".bmp";
        if (m.contains("heic") || m.contains("heif")) return ".heic";
        if (m.contains("svg")) return ".svg";
        if (m.contains("zip")) return ".zip";
        if (m.contains("rar")) return ".rar";
        if (m.contains("7z")) return ".7z";
        if (m.contains("tar")) return ".tar";
        if (m.contains("gzip")) return ".gz";
        if (m.contains("pdf")) return ".pdf";
        if (m.contains("mp4")) return ".mp4";
        if (m.contains("webm")) return ".webm";
        if (m.contains("mpeg") || m.contains("mp3")) return ".mp3";
        if (m.contains("ogg")) return ".ogg";
        if (m.contains("wav")) return ".wav";
        if (m.contains("m4a")) return ".m4a";
        if (m.contains("html") || m.contains("htm")) return ".html";
        if (m.contains("javascript")) return ".js";
        if (m.contains("css")) return ".css";
        if (m.contains("json")) return ".json";
        if (m.contains("text/")) return ".txt";
        return null;
    }

    private void startDownload(String url, String ua, String contentDisposition, String mime) {
        if (url == null) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 43);
        }
        if (url.startsWith("data:")) {
            saveDataUrl(url, null);
            return;
        }
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(
                Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 42);
            toast("Разрешите доступ к файлам и повторите");
            return;
        }
        AuraDownloads.Entry e = AuraDownloads.get()
                .enqueue(url, ua, contentDisposition, mime);
        startDownloadService();
        toast("Скачиваю: " + U.ellipsize(e.name, 28));
    }

    private void writePickerError(Throwable t) {
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                    "aura_picker_error.txt");
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_DOWNLOADS);
            android.net.Uri uri = getContentResolver().insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            java.io.OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) {
                java.io.PrintWriter out = new java.io.PrintWriter(os);
                t.printStackTrace(out);
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private void startDownloadService() {
        try {
            Intent i = new Intent(this, DownloadService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable ignored) {
        }
    }

    private void saveDataUrl(String url, String name) {
        try {
            int comma = url.indexOf(',');
            String meta = url.substring(0, comma);
            String data = url.substring(comma + 1);
            String dmime = null;
            int semi = meta.indexOf(';');
            if (meta.startsWith("data:") && semi > 5) dmime = meta.substring(5, semi);
            byte[] bytes;
            if (meta.contains(";base64")) {
                bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT);
            } else {
                bytes = Uri.decode(data).getBytes("UTF-8");
            }
            String ext = AuraDownloads.extFor(dmime);
            String fileName = AuraDownloads.fileName(null, null, ext,
                    name == null ? "aura_download" : name);
            AuraDownloads.get().addSaved(fileName, dmime, bytes);
            toast("Сохранено в Загрузки");
        } catch (Exception e) {
            toast("Не удалось сохранить файл");
        }
    }

    // ---------------------------------------------------------------- прочее

    private boolean openExternal(String url) {
        try {
            Intent i;
            if (url.startsWith("intent:")) {
                i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
            } else {
                i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) {
            toast("Нет приложения для этой ссылки");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void toast(String text) {
        if (toast != null) {
            root.removeView(toast);
            toast = null;
        }
        final TextView tv = U.text(this, text, 13.5f, p.inverseOnSurface, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(U.dp(18), U.dp(13), U.dp(18), U.dp(13));
        tv.setBackground(U.round(p.inverseSurface, 22));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = U.navInset + U.dp(88);
        root.addView(tv, lp);
        tv.setElevation(U.elev(46));
        tv.setAlpha(0f);
        tv.setTranslationY(U.dpf(14));
        tv.animate().alpha(1f).translationY(0f).setDuration(240).start();
        toast = tv;
        tv.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (toast != tv) return;
                tv.animate().alpha(0f).translationY(U.dpf(10)).setDuration(220)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                if (toast == tv) {
                                    root.removeView(tv);
                                    toast = null;
                                }
                            }
                        }).start();
            }
        }, 2300);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data == null) return;
        String scheme = data.getScheme();
        if (scheme == null) return;
        if (scheme.equals("http") || scheme.equals("https")) {
            String s = data.toString();
            if (current() != null && current().isHome() && tabs.size() == 1) openInCurrent(s);
            else newTab(s);
            return;
        }
        if (scheme.equals("file") || scheme.equals("content")) {
            openLocal(data);
        }
    }

    // ---------------------------------------------------------------- локальные файлы

    /** Открыть локальный HTML: из проводника или выбранный вручную. */
    private void openLocal(Uri uri) {
        if (uri == null) return;
        pendingEngine = true;
        String path = localPath(uri);
        String url = path != null ? Uri.fromFile(new File(path)).toString() : uri.toString();
        if (current() != null && current().isHome()) openInCurrent(url);
        else newTab(url);
    }

    /**
     * content:// из «Файлов» превращаем в обычный путь, чтобы страница
     * могла подгрузить рядом лежащие картинки, стили и скрипты.
     */
    private String localPath(Uri uri) {
        if (uri == null) return null;
        try {
            String scheme = uri.getScheme();
            if ("file".equals(scheme)) {
                String p = uri.getPath();
                return p != null && new File(p).exists() ? p : null;
            }
            if (!"content".equals(scheme)) return null;
            String authority = uri.getAuthority();
            String id = null;
            if ("com.android.externalstorage.documents".equals(authority)) {
                id = android.provider.DocumentsContract.getDocumentId(uri);
                if (id != null) {
                    int colon = id.indexOf(':');
                    if (colon > 0) {
                        String vol = id.substring(0, colon);
                        String rel = id.substring(colon + 1);
                        File base = "primary".equalsIgnoreCase(vol)
                                ? Environment.getExternalStorageDirectory()
                                : new File("/storage/" + vol);
                        File f = new File(base, rel);
                        if (f.exists()) return f.getAbsolutePath();
                    }
                }
            } else if ("com.android.providers.downloads.documents".equals(authority)) {
                id = android.provider.DocumentsContract.getDocumentId(uri);
                if (id != null && id.startsWith("raw:")) {
                    String p = id.substring(4);
                    if (new File(p).exists()) return p;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void pickLocalFile() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "text/html", "application/xhtml+xml", "text/plain",
                    "application/octet-stream"});
            startActivityForResult(i, LOCAL_PICK);
        } catch (Exception e) {
            toast("Не нашлось приложения для выбора файла");
        }
    }

    private void saveSession() {
        if (incognito) {
            Store.prefs(this).edit().putString("session", "").apply();
            return;
        }
        JSONArray a = new JSONArray();
        for (Tab t : tabs) {
            String u = t.url;
            if ((u == null || u.isEmpty()) && t.page != null) u = t.page.url();
            try {
                a.put(new JSONObject().put("url", u == null ? "" : u)
                        .put("title", t.title == null ? "" : t.title)
                        .put("opener", t.opener == null ? -1 : tabs.indexOf(t.opener))
                        .put("desktop", t.desktop)
                        .put("original_ua", t.originalUa == null ? "" : t.originalUa));
            } catch (JSONException ignored) {
            }
        }
        Store.prefs(this).edit().putString("session", a.toString()).putInt("session_index", cur).apply();
    }

    private void restoreOrOpen() {
        String saved = Store.prefs(this).getString("session", "");
        boolean restored = false;
        if (saved != null && !saved.isEmpty()) {
            try {
                JSONArray a = new JSONArray(saved);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    String u = o.optString("url");
                    Tab t = createTab();
                    if (u != null && !u.isEmpty() && !u.equals("about:blank")) {
                        t.url = u;
                        t.title = o.optString("title", u);
                        t.page.load(u);
                    }
                    tabs.add(t);
                    restored = true;
                }
                for (int i = 0; i < tabs.size(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    int oi = o.optInt("opener", -1);
                    if (oi >= 0 && oi < tabs.size() && oi != i) {
                        tabs.get(i).opener = tabs.get(oi);
                    }
                    Tab t = tabs.get(i);
                    t.originalUa = o.optString("original_ua", "");
                    t.desktop = o.optBoolean("desktop", false);
                    // UA задаётся Gecko при создании сессии; здесь только флаг.
                    if (t.desktop) t.desktop = true;
                }
                int idx = Store.prefs(this).getInt("session_index", 0);
                select(Math.max(0, Math.min(idx, tabs.size() - 1)), false);
            } catch (Exception ignored) {
            }
        }
        if (!restored) newTab(null);
        updateTabs();
    }

    @Override
    public void onBackPressed() {
        if (media != null && media.isOpen()) {
            media.close();
            return;
        }
        if (linkSheet != null && linkSheet.isOpen()) {
            linkSheet.close();
            return;
        }
        if (findBar != null && findBar.isOpen()) {
            findBar.close();
            return;
        }
        if (switcher != null && switcher.isOpen()) {
            switcher.close(null);
            return;
        }
        if (menu != null && menu.isOpen()) {
            menu.close();
            return;
        }
        if (patchSheet != null && patchSheet.isOpen()) {
            patchSheet.close();
            return;
        }
        if (siteSheet != null && siteSheet.isOpen()) {
            siteSheet.close();
            return;
        }
        if (engineBox != null && engineBox.getVisibility() == View.VISIBLE) {
            if (geckoView != null && geckoView.back()) return;
            closeEngine(false);
            return;
        }
        if (explorer != null && explorer.isOpen()) {
            explorer.close(null);
            return;
        }
        if (downloadsInstance != null && downloadsInstance.isOpen()) {
            if (!downloadsInstance.dismissConfirm()) downloadsInstance.close();
            return;
        }
        if (themeHelp != null && themeHelp.isOpen()) {
            themeHelp.close();
            return;
        }
        if (settings != null && settings.isOpen()) {
            settings.close();
            return;
        }
        if (bar.isEditing()) {
            bar.collapse();
            return;
        }
        Tab t = current();
        if (t != null && t.page.canGoBack()) {
            t.page.web.goBack();
            return;
        }
        if (t != null && t.opener != null && tabs.contains(t.opener)) {
            backToOpener(t);
            return;
        }
        if (t != null && !t.isHome()) {
            showHome();
            return;
        }
        if (tabs.size() > 1) {
            closeTab(cur);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == THEME_PICK) {
            if (resultCode == RESULT_OK && data != null) importTheme(data.getData());
            return;
        }
        if (requestCode == 44) {
            if (resultCode == RESULT_OK) bar.startVoice();
            return;
        }
        if (requestCode == 45) {
            if (resultCode == RESULT_OK && data != null) {
                java.util.ArrayList<String> res = data.getStringArrayListExtra(
                        RecognizerIntent.EXTRA_RESULTS);
                if (res != null && !res.isEmpty()) bar.applyVoice(res.get(0));
            } else {
                toast("Распознавание отменено");
            }
            return;
        }
        if (requestCode == LOCAL_PICK) {
            if (resultCode == RESULT_OK && data != null) openLocal(data.getData());
            return;
        }
        if (requestCode == GECKO_FILE_PICK) {
            if (pendingFilePrompt != null && pendingFileResult != null) {
                java.util.ArrayList<android.net.Uri> chosen =
                        new java.util.ArrayList<android.net.Uri>();
                if (data != null) {
                    android.content.ClipData clip = data.getClipData();
                    if (clip != null) {
                        for (int i = 0; i < clip.getItemCount(); i++) {
                            chosen.add(clip.getItemAt(i).getUri());
                        }
                    } else if (data.getData() != null) {
                        chosen.add(data.getData());
                    }
                }
                try {
                    java.util.ArrayList<android.net.Uri> paths =
                            new java.util.ArrayList<android.net.Uri>();
                    for (android.net.Uri u : chosen) {
                        try {
                            getContentResolver().takePersistableUriPermission(u,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (Throwable ignored) {
                        }
                        try {
                            String path = localPath(u);
                            paths.add(path != null
                                    ? android.net.Uri.fromFile(new java.io.File(path)) : u);
                        } catch (Throwable ignored) {
                            paths.add(u);
                        }
                    }
                    if (chosen.isEmpty()) {
                        pendingFileResult.complete(pendingFilePrompt.dismiss());
                    } else {
                        pendingFileResult.complete(pendingFilePrompt.confirm(this,
                                paths.toArray(new android.net.Uri[0])));
                    }
                } catch (Throwable t) {
                    writePickerError(t);
                }
            }
            pendingFilePrompt = null;
            pendingFileResult = null;
            return;
        }
        if (requestCode == PageView.FILE_PICK) {
            for (Tab t : tabs) {
                if (t != null && t.page != null) {
                    t.page.onActivityResult(requestCode, resultCode, data);
                }
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveSession();
        for (Tab t : tabs) {
            try {
                t.page.web.onPause();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bar != null) bar.destroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (Tab t : tabs) {
            try {
                t.page.web.onResume();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        root.post(new Runnable() {
            @Override
            public void run() {
                WindowInsets wi = root.getRootWindowInsets();
                if (wi != null) readInsets(wi);
                layoutInsets();
            }
        });
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            onBackPressed();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    public List<Tab> tabList() {
        return tabs;
    }

    public int currentIndex() {
        return cur;
    }
}
