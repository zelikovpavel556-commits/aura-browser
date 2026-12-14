package com.zerkinl.aura;

import android.content.Context;
import android.widget.FrameLayout;
import android.view.View;

import com.zerkinl.glass.GlassBackdrop;
import com.zerkinl.glass.GlassView;

/**
 * Связка стеклянного слоя с интерфейсом Ауры: флаг в настройках, готовые
 * пропорции панелей и снимок страницы под ними.
 *
 * <p>Само стекло — движок Liquid Glass ({@code com.zerkinl.glass}): GPU-шейдер
 * берёт картинку того, что за панелью, морозит её и преломляет вдоль кромки.
 * Страница живёт в SurfaceView, поэтому снимок делает {@link GlassBackdrop}:
 * {@code PixelCopy} вполовину разрешения и только когда панель или страница
 * действительно изменились.
 *
 * <p>Движок сам следит за местом панели: если её сдвинули через
 * {@code translationY} (перетаскивание шторки), снимок пересчитывается на ходу,
 * и стекло не отстаёт от пальца.
 */
final class Glass {

    static final String PREF = "glass";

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
        g.setHalo(0.80f);
        g.setChroma(0.012f);
        g.setShadow(0.40f);
        g.setLiquid(0.030f);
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
        g.setHalo(0.80f);
        g.setChroma(0.012f);
        g.setShadow(0.40f);
        g.setLiquid(0.028f);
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
        g.setHalo(0.75f);
        g.setChroma(0.010f);
        g.setShadow(0.50f);
        g.setLiquid(0.026f);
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
            refresh(bar, g, p.cHigh);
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
            refresh(box, g, p.cHigh);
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
            refresh(box, g, Palette.get(box.getContext()).cLowest);
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    // --- снимок -------------------------------------------------------------------

    /**
     * Обновить снимок под панелью.
     *
     * <p>Движок помнит снимок сам: повторные вызовы дешёвые, а лишние кадры он
     * отсеивает, пока предыдущий ещё летит. Поэтому звать можно каждый кадр
     * прокрутки или перетаскивания.
     *
     * @param fallback цвет, если снять нечего; 0 — цвет поверхности темы
     */
    static void refresh(View panel, GlassView glass, int fallback) {
        if (glass == null || panel == null || !GlassView.enabled) return;
        try {
            GlassBackdrop bd = backdrop(panel, glass);
            if (bd == null) return;
            bd.fallback(fallback != 0 ? fallback
                    : Palette.get(panel.getContext()).cHigh);
            bd.refresh();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Снимок живёт вместе со стеклом: он и так держит панель, а отдельная карта
     * «стекло → снимок» не давала бы освободить ни то, ни другое.
     */
    private static GlassBackdrop backdrop(View panel, GlassView glass) {
        Object tag = glass.getTag();
        if (tag instanceof GlassBackdrop) return (GlassBackdrop) tag;
        GlassBackdrop bd = new GlassBackdrop(panel, glass)
                .pad(U.dp(12))
                .downscale(2)
                .fallback(Palette.get(panel.getContext()).cHigh);
        glass.setTag(bd);
        return bd;
    }
}
