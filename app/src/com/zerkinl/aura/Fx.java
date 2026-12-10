package com.zerkinl.aura;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

/** Движение: нажатия, появление, мягкие переходы. */
public final class Fx {

    private static final int TAG_SPRING = 0x7f0f0001;

    /** Нажатие: пружинка внутрь, при отпускании — с лёгким отскоком. */
    public static void press(final View v) {
        if (v.getTag(TAG_SPRING) != null) return;
        v.setTag(TAG_SPRING, Boolean.TRUE);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                if (!view.isEnabled()) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        scaleTo(view, 0.93f, 900f, 90f);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        scaleTo(view, 1f, 380f, 22f);
                        break;
                }
                return false;
            }
        });
    }

    public static void scaleTo(final View v, float to, float k, float c) {
        Spring s = (Spring) v.getTag(TAG_SPRING + 1);
        if (s != null) s.cancel();
        final float from = v.getScaleX();
        final Spring spring = Spring.run(from, to, k, c, new Spring.Update() {
            @Override
            public void on(float val, boolean done) {
                v.setScaleX(val);
                v.setScaleY(val);
            }
        });
        v.setTag(TAG_SPRING + 1, spring);
    }

    /** Появление с подъёмом и пружиной. */
    public static void appear(final View v, long delayMs) {
        v.setAlpha(0f);
        v.setTranslationY(U.dpf(18));
        v.animate().alpha(1f).translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(420)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }

    /** Появление с масштабом — для карточек и всплывающих панелей. */
    public static void pop(final View v, long delayMs, float fromScale) {
        v.setAlpha(0f);
        v.setScaleX(fromScale);
        v.setScaleY(fromScale);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(delayMs)
                .setDuration(380)
                .setInterpolator(new DecelerateInterpolator(1.8f))
                .start();
    }

    /** Плавно сменить цвет фона-фигуры. */
    public static void bgColor(final View v, final Palette p, final int to) {
        v.setBackground(U.round(to, 20));
    }

    /** Круглая «клякса» для состояний — рисуем вручную, чтобы легче анимировать. */
    public static void reveal(final View v, long delayMs) {
        v.setAlpha(0f);
        v.animate().alpha(1f).setStartDelay(delayMs).setDuration(220).start();
    }

    public static void gone(final View v) {
        v.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
            @Override
            public void run() {
                v.setVisibility(View.GONE);
            }
        }).start();
    }

    /** Мягкое затемнение под панелями. */
    public static View scrim(android.content.Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    public static Shader verticalFade(int top, int bottom, int height) {
        return new LinearGradient(0, 0, 0, height, top, bottom, Shader.TileMode.CLAMP);
    }

    /** Скруглённый скриншот веб-страницы для карточки вкладки. */
    public static Bitmap thumb(View v, int w, int h) {
        if (w <= 0 || h <= 0) return null;
        Bitmap b;
        try {
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            return null; // превью не стоит падения браузера
        }
        Canvas c = new Canvas(b);
        c.drawColor(0xFFFFFFFF);
        float sx = (float) w / Math.max(1, v.getWidth());
        float sy = (float) h / Math.max(1, v.getHeight());
        c.scale(sx, sy);
        try {
            v.draw(c);
        } catch (Throwable ignored) {
        }
        return b;
    }

    public static void blur(View v, float radius) {
        if (Build.VERSION.SDK_INT >= 31) {
            v.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    radius, radius, android.graphics.Shader.TileMode.CLAMP));
        }
    }

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);

    public static Paint paint(int color) {
        P.setColor(color);
        P.setStyle(Paint.Style.FILL);
        return P;
    }
}
