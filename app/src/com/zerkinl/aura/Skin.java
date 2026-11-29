package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

/**
 * Скин: форма и «материал» интерфейса.
 *
 * Палитра отвечает за цвета, скин — за всё остальное: насколько круглые углы,
 * плотная ли заливка поверхностей, есть ли обводка, как выглядит фон и каким
 * шрифтом набран текст. U.round() и U.roundCorners() спрашивают скин, поэтому
 * любая новая деталь интерфейса автоматически получает выбранное оформление.
 *
 * Скин бывает встроенным (пять вариантов ниже) или собранным из ZIP-темы.
 */
public final class Skin {

    public static final String[] IDS = {"aura", "glass", "outline", "neon", "paper"};

    public static final String[] NAMES = {"Аура", "Стекло", "Контур", "Неон", "Бумага"};

    public static final String[] NOTES = {
            "Мягкие пилюли, плотные поверхности — как задумано",
            "Полупрозрачные панели и тонкая грань: сквозь них видно фон",
            "Почти прозрачные поверхности, всё держится на контуре",
            "Тёмный фон и подсвеченные рамки — лучше в тёмной теме",
            "Строгие углы, плоские панели и тонкие линии"
    };

    /** Множитель скруглений. */
    private static final float[] RADIUS = {1f, 1.05f, 0.9f, 1.15f, 0.42f};
    /** Непрозрачность заливки поверхностей. */
    private static final float[] FILL = {1f, 0.74f, 0.18f, 0.55f, 1f};
    /** Толщина обводки в dp. */
    private static final float[] BORDER = {0f, 0.9f, 1.2f, 1.4f, 0.7f};
    /** Вид фона: 0 аура, 1 стекло, 2 плоско, 3 неон. */
    private static final int[] BG = {0, 1, 2, 3, 2};
    /** Множитель теней. */
    private static final float[] ELEV = {1f, 1.25f, 0f, 1.4f, 0.25f};
    /** Скин требует тёмной палитры. */
    private static final boolean[] DARK = {false, false, false, true, false};

    public int index;
    public String id, name, note;
    public float radius, fill, border, elev;
    public int bgStyle;
    public boolean forceDark;
    public int borderColor;
    /** Своя тема, если скин собран из ZIP. */
    public Theme theme;

    /** Цвета, которые считаются «поверхностями» и потому могут стать прозрачными. */
    private int[] surfaces;

    private static Skin current = of(0, null);

    private Skin() {
    }

    public static int chosen(Context c) {
        int i = Store.prefs(c).getInt("skin", 0);
        return i < 0 || i >= IDS.length ? 0 : i;
    }

    public static void choose(Context c, int index) {
        Store.prefs(c).edit().putInt("skin", index).apply();
    }

    /** Нужно палитре до её сборки: тема может потребовать тёмную тему. */
    public static boolean forceDark(Context c) {
        Theme t = Theme.load(c, Theme.activeId(c));
        if (t != null) return t.dark;
        return DARK[chosen(c)];
    }

    public static Skin current() {
        return current;
    }

    public static void apply(Context c, Palette p) {
        Theme.setActive(c);
        Theme t = Theme.active();
        current = t != null ? fromTheme(t, p) : of(chosen(c), p);
    }

    /** Скин по номеру; палитра нужна только для цвета обводки. */
    public static Skin of(int i, Palette p) {
        if (i < 0 || i >= IDS.length) i = 0;
        Skin s = new Skin();
        s.index = i;
        s.id = IDS[i];
        s.name = NAMES[i];
        s.note = NOTES[i];
        s.radius = RADIUS[i];
        s.fill = FILL[i];
        s.border = BORDER[i];
        s.bgStyle = BG[i];
        s.elev = ELEV[i];
        s.forceDark = DARK[i];
        s.borderColor = borderFor(i, p);
        s.surfaces(p);
        return s;
    }

    /** Скин из ZIP-темы. */
    public static Skin fromTheme(Theme t, Palette p) {
        Skin s = new Skin();
        s.index = -1;
        s.theme = t;
        s.id = "custom:" + t.id;
        s.name = t.name;
        s.note = t.author.isEmpty() ? "Своя тема" : t.author;
        s.radius = t.radius;
        s.fill = t.opacity;
        s.border = t.border;
        s.bgStyle = t.bgStyle;
        s.forceDark = t.dark;
        s.elev = t.border > 0 ? 0.7f : 1f;
        s.borderColor = t.border > 0 && p != null
                ? Palette.alpha(p.outline, 0.7f) : 0;
        s.surfaces(p);
        return s;
    }

    private void surfaces(Palette p) {
        if (p == null) return;
        surfaces = new int[]{p.background, p.surface, p.cLowest, p.cLow, p.c,
                p.cHigh, p.cHighest, p.surfaceVariant, p.inverseSurface};
    }

    private static int borderFor(int i, Palette p) {
        if (p == null) return 0;
        switch (i) {
            case 1:
                return Palette.alpha(p.outline, 0.55f);
            case 2:
                return Palette.alpha(p.outline, 0.8f);
            case 3:
                return Palette.alpha(p.primary, 0.7f);
            case 4:
                return Palette.alpha(p.outlineVariant, 0.9f);
            default:
                return 0;
        }
    }

    // ---------------------------------------------------------------- шрифт

    public Typeface typeface(boolean medium) {
        Typeface base = theme != null ? theme.typeface() : null;
        if (base == null) {
            return Typeface.create(medium ? "sans-serif-medium" : "sans-serif",
                    Typeface.NORMAL);
        }
        return Typeface.create(base, medium ? Typeface.BOLD : Typeface.NORMAL);
    }

    public Typeface bold() {
        Typeface base = theme != null ? theme.typeface() : null;
        if (base == null) return Typeface.create("sans-serif", Typeface.BOLD);
        return Typeface.create(base, Typeface.BOLD);
    }

    // ---------------------------------------------------------------- рисование

    public GradientDrawable round(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        int c = tint(color);
        d.setColor(c);
        d.setCornerRadius(U.dpf(corner(radiusDp)));
        stroke(d, c);
        return d;
    }

    public GradientDrawable roundCorners(int color, float tl, float tr, float br, float bl) {
        GradientDrawable d = new GradientDrawable();
        int c = tint(color);
        d.setColor(c);
        d.setCornerRadii(new float[]{
                U.dpf(corner(tl)), U.dpf(corner(tl)),
                U.dpf(corner(tr)), U.dpf(corner(tr)),
                U.dpf(corner(br)), U.dpf(corner(br)),
                U.dpf(corner(bl)), U.dpf(corner(bl))
        });
        stroke(d, c);
        return d;
    }

    private void stroke(GradientDrawable d, int color) {
        if (border > 0 && borderColor != 0 && (color >>> 24) != 0) {
            d.setStroke(U.dp(border), borderColor);
        }
    }

    public float corner(float radiusDp) {
        return radiusDp * radius;
    }

    public float elevation(float dp) {
        return dp * elev;
    }

    /** Поверхности становятся прозрачнее, акценты — никогда. */
    private int tint(int color) {
        if (fill >= 0.999f) return color;
        if (color == 0) return 0;
        if ((color >>> 24) != 255) return color;
        if (!isSurface(color)) return color;
        return Palette.alpha(color, fill);
    }

    private boolean isSurface(int color) {
        if (surfaces == null) return false;
        int rgb = color & 0x00FFFFFF;
        for (int s : surfaces) {
            if ((s & 0x00FFFFFF) == rgb) return true;
        }
        return false;
    }
}
