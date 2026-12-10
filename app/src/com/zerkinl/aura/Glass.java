package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

/**
 * Связка стеклянного слоя с нашим интерфейсом: флаг в настройках, снимок
 * страницы под панелью и разумные запасные варианты.
 *
 * <p>Стекло рисует GPU (GLES 2): оно берёт картинку того, что за панелью, и
 * преломляет её вдоль кромки. Само оно окно не видит, поэтому пиксели мы
 * отдаём руками: страница живёт в SurfaceView, и единственный способ её
 * прочитать — PixelCopy. Когда страницы под панелью нет (главная, пустая
 * вкладка, спрятанный движок), показываем ровную заливку поверхности.
 */
final class Glass {

    static final String PREF = "glass";

    private static final Handler UI = new Handler(Looper.getMainLooper());
    /**
     * Когда для панели запрошен снимок. Пока он летит, второй кадр не нужен;
     * если ответ так и не пришёл (поверхность умерла), через 150 мс снимаем снова.
     */
    private static final java.util.WeakHashMap<GlassView, Long> BUSY =
            new java.util.WeakHashMap<GlassView, Long>();

    private Glass() {
    }

    static boolean on(Context c) {
        try {
            return GlassView.supported(c) && Store.bool(c, PREF, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Вызывается один раз при сборке интерфейса. */
    static void sync(Context c) {
        GlassView.enabled = on(c);
    }

    static void toggle(Context c, boolean value) {
        try {
            Store.setBool(c, PREF, value);
        } catch (Throwable ignored) {
        }
        GlassView.enabled = value;
    }

    // --- крутилки -----------------------------------------------------------------

    /** Строка адреса: пилюля, мороз помягче, кромка потоньше. */
    static GlassView barView(Context c) {
        GlassView g = new GlassView(c);
        g.setRadius(U.dpf(27f));
        g.setBlur(U.dpf(10f));
        g.setLip(U.dpf(9f));
        g.setBevel(U.dpf(18f));
        g.setRefract(U.dpf(8f));
        g.setLens(0.030f);
        g.setClarity(0.34f);
        g.setChroma(0.012f);
        g.setShadow(0.40f);
        return g;
    }

    /** Панель кнопок: скругление больше, та же плита, чуть плотнее. */
    static GlassView panelView(Context c) {
        GlassView g = new GlassView(c);
        g.setRadius(U.dpf(32f));
        g.setBlur(U.dpf(11f));
        g.setLip(U.dpf(9f));
        g.setBevel(U.dpf(18f));
        g.setRefract(U.dpf(11f));
        g.setLens(0.025f);
        g.setClarity(0.32f);
        g.setChroma(0.012f);
        g.setShadow(0.40f);
        return g;
    }

    /** Карточка меню. */
    static GlassView sheetView(Context c) {
        GlassView g = new GlassView(c);
        g.setRadius(U.dpf(28f));
        g.setBlur(U.dpf(11f));
        g.setLip(U.dpf(9f));
        g.setBevel(U.dpf(18f));
        g.setRefract(U.dpf(10f));
        g.setLens(0.020f);
        g.setClarity(0.28f);
        g.setChroma(0.010f);
        g.setShadow(0.50f);
        return g;
    }

    // --- панели -------------------------------------------------------------------

    /** Стекло вместо собственной заливки адресной строки. */
    static GlassView attachBar(AddressBar bar) {
        if (!on(bar.getContext())) return null;
        try {
            Palette p = Palette.get(bar.getContext());
            GlassView g = barView(bar.getContext());
            // Подкраска лёгкая: страница должна просвечивать, иначе это не
            // стекло, а серая плита.
            g.setTint(Palette.alpha(p.cHigh, 0.22f));
            bar.addView(g, 0, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            // сразу заливка, чтобы строка не была пустой до первого снимка
            g.setBackdrop(p.cHigh);
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Стекло под панелью кнопок: панель кладём поверх него. */
    static GlassView attachPanel(FrameLayout box) {
        if (!on(box.getContext())) return null;
        try {
            Palette p = Palette.get(box.getContext());
            GlassView g = panelView(box.getContext());
            g.setTint(Palette.alpha(p.cHigh, 0.20f));
            box.addView(g, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            g.setBackdrop(p.cHigh);
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Стекло под карточкой нижнего меню. */
    static GlassView attachSheet(FrameLayout box, View card) {
        if (!on(box.getContext())) return null;
        try {
            GlassView g = sheetView(box.getContext());
            // Панель с текстом: тонируем цветом поверхности, иначе в светлой
            // теме тёмный текст ложится на затемнённую страницу и не читается.
            g.setTint(Palette.alpha(Palette.get(box.getContext()).cLowest, 0.50f));
            box.addView(g, 0, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            card.setBackground(null);
            g.setBackdrop(Palette.get(box.getContext()).cLowest);
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    // --- фон ----------------------------------------------------------------------

    /**
     * Обновить снимок под панелью.
     *
     * @param fallback цвет, если снять нечего; 0 — цвет поверхности темы
     */
    static void refresh(final View panel, final GlassView glass, final int fallback) {
        if (glass == null || panel == null || !GlassView.enabled) return;
        if (panel.getWidth() <= 0 || panel.getHeight() <= 0) {
            // ещё не разложено: одна отложенная попытка, без бесконечных повторов
            if (!panel.isAttachedToWindow() || panel.getVisibility() != View.VISIBLE) return;
            panel.postDelayed(new Runnable() {
                @Override
                public void run() {
                    refresh(panel, glass, fallback);
                }
            }, 120);
            return;
        }
        // Снимок асинхронный: пока предыдущий не вернулся, этот кадр пропускаем
        // — иначе он затёр бы буфер, из которого читается предыдущий.
        long started = android.os.SystemClock.uptimeMillis();
        Long busy = BUSY.get(glass);
        if (busy != null && started - busy < 150) return;

        View page = findSurface(panel.getRootView(), panel);
        if (page == null) {
            tint(glass, panel, fallback);
            return;
        }
        try {
            capture((SurfaceView) page, panel, glass, fallback);
        } catch (Throwable t) {
            tint(glass, panel, fallback);
        }
    }

    /**
     * Снимок страницы ровно там, где стоит панель, плюс запас по краям.
     *
     * <p>Запас обязателен: преломление тянет пиксели снаружи панели, и без
     * соседней страницы кромка растягивает край обрезки — та самая мазня
     * вместо стекла.
     *
     * <p>Координаты пересчитываются в пиксели буфера поверхности: SurfaceView
     * не обязан быть один-к-одному с экраном, и тогда снятый кусок оказывался
     * из другого места — стекло показывало растянутую копию интерфейса.
     */
    private static void capture(final SurfaceView page, final View panel,
                                final GlassView glass, final int fallback) {
        final int[] at = new int[2];
        final int[] bt = new int[2];
        page.getLocationInWindow(at);
        panel.getLocationInWindow(bt);

        final int vw = page.getWidth();
        final int vh = page.getHeight();
        if (vw < 16 || vh < 16) {
            tint(glass, panel, fallback);
            return;
        }

        // размер буфера поверхности против размера вида
        Rect frame = null;
        try {
            frame = page.getHolder().getSurfaceFrame();
        } catch (Throwable ignored) {
        }
        final int bw = frame != null && frame.width() > 0 ? frame.width() : vw;
        final int bh = frame != null && frame.height() > 0 ? frame.height() : vh;
        final float rx = bw / (float) vw;
        final float ry = bh / (float) vh;

        final int pw = panel.getWidth();
        final int ph = panel.getHeight();
        if (pw <= 0 || ph <= 0) {
            tint(glass, panel, fallback);
            return;
        }

        int w = Math.round(pw * rx);
        int h = Math.round(ph * ry);
        int sx = Math.round((bt[0] - at[0]) * rx);
        int sy = Math.round((bt[1] - at[1]) * ry);

        boolean over = sx < bw && sx + w > 0 && sy < bh && sy + h > 0;
        if (!over) {
            // Панель вне страницы: показываем ближайшую её полосу.
            if (sy + h <= 0) sy = 0;              // панель выше страницы
            else if (sy >= bh) sy = bh - h;       // ниже
            if (sx + w <= 0 || sx >= bw) sx = 0;  // сбоку
        }
        if (w > bw) w = bw;
        if (h > bh) h = bh;
        if (sx + w > bw) sx = bw - w;
        if (sy + h > bh) sy = bh - h;
        if (sx < 0) sx = 0;
        if (sy < 0) sy = 0;

        // запас вокруг панели: линза на кромке увеличивает соседние пиксели,
        // а не растягивает край обрезки
        final int pad = Math.round(U.dp(12) * rx);
        final int l = Math.max(0, sx - pad);
        final int t = Math.max(0, sy - pad);
        final int r = Math.min(bw, sx + w + pad);
        final int b = Math.min(bh, sy + h + pad);
        final int width = r - l;
        final int height = b - t;
        if (width < 8 || height < 8) {
            tint(glass, panel, fallback);
            return;
        }

        // Половина разрешения: PixelCopy сам масштабирует снятый кусок под
        // битмап, а под морозом разницы не видно. Читать с поверхности при
        // этом вчетверо меньше — с этого и берётся частота кадров.
        final int sc = width >= 320 && height >= 120 ? 2 : 1;
        final int dw = Math.max(1, width / sc);
        final int dh = Math.max(1, height / sc);

        final Rect from = new Rect(
                Math.round((sx - l) / (float) sc), Math.round((sy - t) / (float) sc),
                Math.round((sx - l + w) / (float) sc), Math.round((sy - t + h) / (float) sc));
        from.intersect(0, 0, dw, dh);
        if (from.isEmpty()) {
            tint(glass, panel, fallback);
            return;
        }
        // запас в пикселях вида: движок сам пересчитает его в пиксели картинки
        final float margin = Math.max(0, Math.min(Math.min(sx - l, sy - t),
                Math.min(r - (sx + w), b - (sy + h)))) / (rx > 0 ? rx : 1f);

        Bitmap shot;
        try {
            shot = shotFor(glass, dw, dh);
        } catch (Throwable t2) {
            tint(glass, panel, fallback);
            return;
        }
        BUSY.put(glass, android.os.SystemClock.uptimeMillis());
        try {
            PixelCopy.request(page, new Rect(l, t, r, b), shot,
                    new PixelCopy.OnPixelCopyFinishedListener() {
                        @Override
                        public void onPixelCopyFinished(int result) {
                            BUSY.remove(glass);
                            if (result != PixelCopy.SUCCESS) {
                                tint(glass, panel, fallback);
                                return;
                            }
                            // панель успела измениться, пока снимок летел:
                            // такой кадр только растянул бы картинку
                            if (panel.getWidth() != pw || panel.getHeight() != ph
                                    || glass.getWidth() != pw || glass.getHeight() != ph) {
                                UI.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        refresh(panel, glass, fallback);
                                    }
                                }, 80);
                                return;
                            }
                            try {
                                glass.setBackdrop(shot, from, margin);
                            } catch (Throwable t3) {
                                tint(glass, panel, fallback);
                            }
                        }
                    }, UI);
        } catch (Throwable te) {
            BUSY.remove(glass);
            tint(glass, panel, fallback);
        }
    }

    /** Один снимок на панель, переиспользуется: не плодим по мегабайту на скролл. */
    private static final java.util.WeakHashMap<GlassView, Bitmap> SHOTS =
            new java.util.WeakHashMap<GlassView, Bitmap>();

    private static Bitmap shotFor(GlassView glass, int w, int h) {
        Bitmap old = SHOTS.get(glass);
        if (old != null && !old.isRecycled()
                && old.getWidth() == w && old.getHeight() == h) {
            return old;
        }
        Bitmap made = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        SHOTS.put(glass, made);
        return made;
    }

    /** Ничего не сняли: ровная заливка поверхности. */
    private static void tint(GlassView glass, View panel, int fallback) {
        try {
            glass.setBackdrop(fallback != 0 ? fallback
                    : Palette.get(panel.getContext()).cHigh);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Страница под панелью — только та, что действительно видна: спрятанный
     * движок (свёрнутая вкладка, главная) оставляет SurfaceView с последним
     * кадром, и стекло показывало старую страницу вместо пустоты.
     */
    private static View findSurface(View v, View panel) {
        if (v == null) return null;
        if (v instanceof SurfaceView) {
            if (!shownUpToRoot(v)) return null;
            Rect r = new Rect();
            if (!v.getGlobalVisibleRect(r)) return null;
            int[] pt = new int[2];
            panel.getLocationInWindow(pt);
            int cx = pt[0] + panel.getWidth() / 2;
            int cy = pt[1] + panel.getHeight() / 2;
            return r.contains(cx, cy) ? v : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findSurface(g.getChildAt(i), panel);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean shownUpToRoot(View v) {
        if (!v.isAttachedToWindow()) return false;
        ViewParent p = v.getParent();
        while (p instanceof View) {
            View x = (View) p;
            if (x.getVisibility() != View.VISIBLE || x.getAlpha() == 0f) return false;
            p = x.getParent();
        }
        return true;
    }
}
