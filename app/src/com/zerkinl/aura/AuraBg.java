package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Фон: глубокий цвет плюс пара мягких световых пятен — «аура». Скин меняет его характер. */
public class AuraBg extends View {

    private Palette p;
    private Skin skin;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public AuraBg(Context c, Palette p, Skin skin) {
        super(c);
        this.p = p;
        this.skin = skin;
    }

    public void palette(Palette pal) {
        p = pal;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        int style = skin == null ? 0 : skin.bgStyle;

        // Своя картинка фона из темы — она главнее любых узоров.
        Theme t = Theme.active();
        Theme.Slot bg = t == null ? null : t.slot("background");
        if (bg != null && bg.bitmap() != null) {
            Theme.drawCover(c, bg.bitmap(), 0, 0, w, h, (int) (bg.alpha * 255));
            c.drawColor(Palette.alpha(p.background, bg.overlay));
            return;
        }

        if (style == 2) {
            // Плоско: почти ровный фон, только лёгкая дымка сверху.
            c.drawColor(p.background);
            glow(c, w * 0.5f, -h * 0.08f, w * 0.9f, p.primary, p.dark ? 0.10f : 0.06f);
            return;
        }

        if (style == 3) {
            // Неон: темнее основы, ярче пятна.
            c.drawColor(Palette.mix(p.background, 0xFF000000, 0.35f));
            glow(c, w * 0.86f, -h * 0.06f, w * 1.15f, p.primary, 0.34f);
            glow(c, w * 0.08f, h * 1.02f, w * 0.95f, p.tertiary, 0.26f);
            glow(c, w * 0.5f, h * 0.5f, w * 0.75f, p.secondary, 0.08f);
            return;
        }

        c.drawColor(p.background);

        float boost = style == 1 ? 1.7f : 1f;
        glow(c, w * 0.92f, -h * 0.02f, w * 0.95f, p.primary,
                (p.dark ? 0.22f : 0.16f) * boost);
        glow(c, w * 0.05f, h * 0.98f, w * 0.85f, p.tertiary,
                (p.dark ? 0.16f : 0.11f) * boost);
        if (style == 1) {
            glow(c, w * 0.5f, h * 0.5f, w * 0.7f, p.secondary, 0.10f);
        }
    }

    private void glow(Canvas c, float x, float y, float r, int color, float alpha) {
        paint.setShader(new RadialGradient(x, y, Math.max(1f, r),
                new int[]{Palette.alpha(color, alpha), Palette.alpha(color, 0f)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
    }
}
