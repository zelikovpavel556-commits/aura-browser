package com.zerkinl.aura;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Картинка темы в роли фона элемента: заполняет область по центру,
 * обрезается по скруглению и может притемняться, чтобы текст читался.
 */
public final class ThemeImage extends Drawable {

    private final Bitmap bmp;
    private final float radiusPx;
    private final int overlay;
    private final int imageAlpha;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint veil = new Paint();
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private final RectF dst = new RectF();

    public ThemeImage(Bitmap bmp, float radiusPx, int overlay, int imageAlpha) {
        this.bmp = bmp;
        this.radiusPx = Math.max(0, radiusPx);
        this.overlay = overlay;
        this.imageAlpha = Math.max(0, Math.min(255, imageAlpha));
        veil.setColor(overlay);
    }

    @Override
    public void draw(Canvas c) {
        if (bmp == null || bmp.isRecycled()) return;
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;

        rect.set(b);
        clip.reset();
        if (radiusPx > 0) clip.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);
        else clip.addRect(rect, Path.Direction.CW);

        int save = c.save();
        c.clipPath(clip);

        float scale = Math.max(b.width() / (float) bmp.getWidth(),
                b.height() / (float) bmp.getHeight());
        float w = bmp.getWidth() * scale, h = bmp.getHeight() * scale;
        float x = b.left + (b.width() - w) / 2f;
        float y = b.top + (b.height() - h) / 2f;
        dst.set(x, y, x + w, y + h);

        paint.setAlpha(imageAlpha);
        c.drawBitmap(bmp, null, dst, paint);
        if ((overlay >>> 24) != 0) c.drawRect(rect, veil);
        c.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        paint.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
