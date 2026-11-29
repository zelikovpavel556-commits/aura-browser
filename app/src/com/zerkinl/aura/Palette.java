package com.zerkinl.aura;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

/**
 * Палитра Material You: строит тональные палитры из одного seed-цвета
 * и раскладывает их по ролям Material 3 (light/dark).
 */
public final class Palette {

    public boolean dark;

    public int background, onBackground;
    public int surface, surfaceDim, surfaceBright;
    public int cLowest, cLow, c, cHigh, cHighest;
    public int surfaceVariant, onSurface, onSurfaceVariant, outline, outlineVariant;
    public int primary, onPrimary, primaryContainer, onPrimaryContainer;
    public int secondary, onSecondary, secondaryContainer, onSecondaryContainer;
    public int tertiary, onTertiary, tertiaryContainer, onTertiaryContainer;
    public int error, onError, errorContainer, onErrorContainer;
    public int inverseSurface, inverseOnSurface, inversePrimary, scrim;

    public int seed;

    private static Palette cached;

    public static final int[] SEEDS = {
            0xFF6750A4, // лаванда
            0xFF0061A4, // океан
            0xFF006A60, // мята
            0xFF8B5000, // янтарь
            0xFF984061, // роза
            0xFF4A4A55, // графит
    };

    public static final String[] SEED_NAMES = {
            "Лаванда", "Океан", "Мята", "Янтарь", "Роза", "Графит"
    };

    public static Palette get(Context ctx) {
        if (cached == null) cached = build(ctx);
        return cached;
    }

    public static void reset() {
        cached = null;
    }

    public static Palette build(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences("aura", Context.MODE_PRIVATE);
        int mode = p.getInt("theme", 0); // 0 система, 1 светлая, 2 тёмная
        boolean dark;
        if (mode == 1) dark = false;
        else if (mode == 2) dark = true;
        else {
            int night = ctx.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            dark = night == Configuration.UI_MODE_NIGHT_YES;
            // Неону нужен тёмный фон — но явный выбор темы уважаем.
            if (Skin.forceDark(ctx)) dark = true;
        }

        int seedIdx = p.getInt("seed", -1);
        int seed;
        if (seedIdx >= 0 && seedIdx < SEEDS.length) {
            seed = SEEDS[seedIdx];
        } else {
            seed = dynamicSeed(ctx);
        }
        Palette pal = of(ctx, seed, dark);
        Skin.apply(ctx, pal);
        return pal;
    }

    /** Цвет обоев, если система умеет их отдавать, иначе — лаванда. */
    private static int dynamicSeed(Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                int c = ctx.getResources().getColor(android.R.color.system_accent1_500, ctx.getTheme());
                if (c != 0) return c;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                WallpaperManager wm = WallpaperManager.getInstance(ctx);
                android.app.WallpaperColors wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (wc != null && wc.getPrimaryColor() != null) {
                    return wc.getPrimaryColor().toArgb();
                }
            }
        } catch (Throwable ignored) {
        }
        return 0xFF6750A4;
    }

    public static Palette of(Context ctx, int seed, boolean dark) {
        Palette p = new Palette();
        p.dark = dark;
        p.seed = seed;

        double[] lab = labOf(seed);
        double hue = lab[2];
        double chroma = lab[1];

        Tonal accent1 = new Tonal(hue, Math.max(28, Math.min(chroma, 90)));
        Tonal accent2 = new Tonal(hue, Math.max(16, Math.min(chroma * 0.55, 46)));
        Tonal accent3 = new Tonal((hue + 60) % 360, Math.max(20, Math.min(chroma * 0.8, 62)));
        Tonal neutral = new Tonal(hue, Math.min(chroma * 0.12, 5));
        Tonal nvar = new Tonal(hue, Math.min(chroma * 0.22, 10));
        Tonal red = new Tonal(25, 68);

        if (!dark) {
            p.background = neutral.t(99);
            p.onBackground = neutral.t(10);
            p.surface = neutral.t(98);
            p.surfaceDim = neutral.t(87);
            p.surfaceBright = neutral.t(98);
            p.cLowest = neutral.t(100);
            p.cLow = neutral.t(96);
            p.c = neutral.t(94);
            p.cHigh = neutral.t(92);
            p.cHighest = neutral.t(90);
            p.surfaceVariant = nvar.t(90);
            p.onSurface = neutral.t(10);
            p.onSurfaceVariant = nvar.t(32);
            p.outline = nvar.t(50);
            p.outlineVariant = nvar.t(81);
            p.primary = accent1.t(40);
            p.onPrimary = accent1.t(100);
            p.primaryContainer = accent1.t(90);
            p.onPrimaryContainer = accent1.t(12);
            p.secondary = accent2.t(40);
            p.onSecondary = accent2.t(100);
            p.secondaryContainer = accent2.t(90);
            p.onSecondaryContainer = accent2.t(14);
            p.tertiary = accent3.t(40);
            p.onTertiary = accent3.t(100);
            p.tertiaryContainer = accent3.t(90);
            p.onTertiaryContainer = accent3.t(12);
            p.error = red.t(40);
            p.onError = red.t(100);
            p.errorContainer = red.t(90);
            p.onErrorContainer = red.t(12);
            p.inverseSurface = neutral.t(20);
            p.inverseOnSurface = neutral.t(95);
            p.inversePrimary = accent1.t(80);
            p.scrim = 0xFF000000;
        } else {
            p.background = neutral.t(6);
            p.onBackground = neutral.t(90);
            p.surface = neutral.t(6);
            p.surfaceDim = neutral.t(6);
            p.surfaceBright = neutral.t(24);
            p.cLowest = neutral.t(4);
            p.cLow = neutral.t(10);
            p.c = neutral.t(13);
            p.cHigh = neutral.t(17);
            p.cHighest = neutral.t(22);
            p.surfaceVariant = nvar.t(30);
            p.onSurface = neutral.t(90);
            p.onSurfaceVariant = nvar.t(80);
            p.outline = nvar.t(60);
            p.outlineVariant = nvar.t(30);
            p.primary = accent1.t(80);
            p.onPrimary = accent1.t(20);
            p.primaryContainer = accent1.t(30);
            p.onPrimaryContainer = accent1.t(92);
            p.secondary = accent2.t(80);
            p.onSecondary = accent2.t(20);
            p.secondaryContainer = accent2.t(30);
            p.onSecondaryContainer = accent2.t(90);
            p.tertiary = accent3.t(80);
            p.onTertiary = accent3.t(20);
            p.tertiaryContainer = accent3.t(30);
            p.onTertiaryContainer = accent3.t(90);
            p.error = red.t(80);
            p.onError = red.t(20);
            p.errorContainer = red.t(30);
            p.onErrorContainer = red.t(90);
            p.inverseSurface = neutral.t(90);
            p.inverseOnSurface = neutral.t(20);
            p.inversePrimary = accent1.t(40);
            p.scrim = 0xFF000000;
        }
        return p;
    }

    /** Тональная палитра одного оттенка. */
    public static final class Tonal {
        final double hue;
        final double chroma;
        private final int[] cache = new int[101];

        Tonal(double hue, double chroma) {
            this.hue = hue;
            this.chroma = chroma;
        }

        public int t(int tone) {
            if (tone < 0) tone = 0;
            if (tone > 100) tone = 100;
            if (cache[tone] == 0) cache[tone] = fromLch(tone, chroma, hue);
            return cache[tone];
        }
    }

    // ---- цветовая математика (sRGB <-> CIELAB, D65) ----

    public static double[] labOf(int color) {
        double r = lin(((color >> 16) & 255) / 255.0);
        double g = lin(((color >> 8) & 255) / 255.0);
        double b = lin((color & 255) / 255.0);
        double x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047;
        double y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / 1.00000;
        double z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883;
        double fx = labF(x), fy = labF(y), fz = labF(z);
        double L = 116 * fy - 16;
        double a = 500 * (fx - fy);
        double bb = 200 * (fy - fz);
        double C = Math.sqrt(a * a + bb * bb);
        double h = Math.toDegrees(Math.atan2(bb, a));
        if (h < 0) h += 360;
        return new double[]{L, C, h};
    }

    private static double lin(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double labF(double t) {
        return t > 0.008856 ? Math.cbrt(t) : (7.787 * t + 16.0 / 116.0);
    }

    /** Цвет по светлоте тона (0..100), насыщенности и оттенку; подрезаем хрому под sRGB. */
    public static int fromLch(double tone, double chroma, double hue) {
        int v = attempt(tone, chroma, hue);
        if (v != 0) return v;
        double lo = 0, hi = chroma;
        for (int i = 0; i < 18; i++) {
            double mid = (lo + hi) / 2;
            if (attempt(tone, mid, hue) != 0) lo = mid;
            else hi = mid;
        }
        int out = attempt(tone, lo, hue);
        return out == 0 ? argb(255, 0, 0, 0) : out;
    }

    private static int attempt(double tone, double chroma, double hue) {
        double a = chroma * Math.cos(Math.toRadians(hue));
        double bb = chroma * Math.sin(Math.toRadians(hue));
        double fy = (tone + 16) / 116.0;
        double fx = fy + a / 500.0;
        double fz = fy - bb / 200.0;
        double x = 0.95047 * labFinv(fx);
        double y = 1.00000 * labFinv(fy);
        double z = 1.08883 * labFinv(fz);
        double r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z;
        double g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z;
        double b = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z;
        if (!ok(r) || !ok(g) || !ok(b)) return 0;
        return argb(255, (int) Math.round(gam(r) * 255), (int) Math.round(gam(g) * 255), (int) Math.round(gam(b) * 255));
    }

    private static boolean ok(double x) {
        return x >= -0.0005 && x <= 1.0005;
    }

    private static double labFinv(double t) {
        double t3 = t * t * t;
        return t3 > 0.008856 ? t3 : (t - 16.0 / 116.0) / 7.787;
    }

    private static double gam(double c) {
        if (c <= 0) return 0;
        if (c >= 1) return 1;
        return c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055;
    }

    public static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int alpha(int color, float a) {
        int al = (int) Math.max(0, Math.min(255, a * 255));
        return (color & 0x00FFFFFF) | (al << 24);
    }

    /** Смешать два цвета (t: 0 — a, 1 — b). */
    public static int mix(int a, int b, float t) {
        float k = Math.max(0, Math.min(1, t));
        int aa = (int) (((a >>> 24) & 255) * (1 - k) + ((b >>> 24) & 255) * k);
        int ar = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int ag = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int ab = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return argb(aa, ar, ag, ab);
    }

    /** Насколько цвет тёмный (0..1). */
    public static float luminance(int color) {
        double r = lin(((color >> 16) & 255) / 255.0);
        double g = lin(((color >> 8) & 255) / 255.0);
        double b = lin((color & 255) / 255.0);
        return (float) (0.2126 * r + 0.7152 * g + 0.0722 * b);
    }
}
