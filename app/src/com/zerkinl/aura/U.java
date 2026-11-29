package com.zerkinl.aura;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Мелочи, из которых собирается интерфейс. */
public final class U {

    public static float density = 2.75f;
    public static float fontScale = 1f;
    public static int statusInset;
    public static int navInset;
    public static boolean navGesture;

    public static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        fontScale = c.getResources().getConfiguration().fontScale;
        if (fontScale < 0.7f || fontScale > 2f) fontScale = 1f;
    }

    public static int dp(float v) {
        return Math.round(v * density);
    }

    public static float dpf(float v) {
        return v * density;
    }

    /** Форма с учётом скина: скругление, прозрачность и обводка. */
    public static GradientDrawable round(int color, float radiusDp) {
        return Skin.current().round(color, radiusDp);
    }

    public static GradientDrawable roundCorners(int color, float tl, float tr, float br, float bl) {
        return Skin.current().roundCorners(color, tl, tr, br, bl);
    }

    /** Форма без скина — для масок и служебных мелочей. */
    public static GradientDrawable rawRound(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dpf(radiusDp));
        return d;
    }

    public static GradientDrawable strokeRound(int color, float radiusDp, float strokeDp, int strokeColor) {
        GradientDrawable d = round(color, radiusDp);
        d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    public static RippleDrawable ripple(int color, float radiusDp) {
        GradientDrawable mask = rawRound(0xFFFFFFFF, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(color), null, mask);
    }

    /** Тень с учётом скина: плоские скины не отбрасывают теней. */
    public static float elev(float dp) {
        return dpf(Skin.current().elevation(dp));
    }

    // ---------------------------------------------------------------- темы

    /** Фон элемента: картинка темы, если она есть, иначе обычная форма. */
    public static Drawable themed(String slot, int color, float radiusDp, Palette p) {
        Drawable img = Theme.bg(slot, Skin.current().corner(radiusDp), p);
        return img != null ? img : round(color, radiusDp);
    }

    public static Drawable themedCorners(String slot, int color,
                                         float tl, float tr, float br, float bl, Palette p) {
        Drawable img = Theme.bg(slot, Skin.current().corner(tl), p);
        return img != null ? img : roundCorners(color, tl, tr, br, bl);
    }

    /** Форма с обводкой поверх картинки темы. */
    public static Drawable themedStroke(String slot, int color, float radiusDp,
                                        float strokeDp, int strokeColor, Palette p) {
        Drawable img = Theme.bg(slot, Skin.current().corner(radiusDp), p);
        if (img == null) return strokeRound(color, radiusDp, strokeDp, strokeColor);
        GradientDrawable border = new GradientDrawable();
        border.setColor(0);
        border.setCornerRadius(dpf(Skin.current().corner(radiusDp)));
        border.setStroke(dp(strokeDp), strokeColor);
        return new android.graphics.drawable.LayerDrawable(
                new Drawable[]{img, border});
    }

    /** Фон + волна нажатия под ним. */
    public static void bg(View v, Drawable background, int rippleColor, float radiusDp) {
        v.setBackground(background);
        if (rippleColor != 0) v.setForeground(
                ripple(rippleColor, Skin.current().corner(radiusDp)));
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color) {
        return text(c, s, sizeSp, color, false);
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setTypeface(Skin.current().typeface(medium));
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView bold(Context c, CharSequence s, float sizeSp, int color) {
        TextView t = text(c, s, sizeSp, color, true);
        t.setTypeface(Skin.current().bold());
        return t;
    }

    public static void singleLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    public static void margins(View v, float l, float t, float r, float b) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMargins(dp(l), dp(t), dp(r), dp(b));
        }
    }

    public static View space(Context c, float sizeDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    public static FrameLayout frame(Context c) {
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return f;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static FrameLayout.LayoutParams fframe() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static int[] screen(Context c) {
        return new int[]{
                c.getResources().getDisplayMetrics().widthPixels,
                c.getResources().getDisplayMetrics().heightPixels
        };
    }

    public static void setVisible(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static String ellipsize(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(1, max - 1)) + "…";
    }

    public static void setTextSize(TextView t, float sp) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    }
}
