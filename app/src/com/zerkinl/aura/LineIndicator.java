package com.zerkinl.aura;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Тонкая полоска загрузки внутри адресной строки. */
public class LineIndicator extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float shown = 0;
    private int color;
    private ValueAnimator anim;

    public LineIndicator(Context c) {
        super(c);
        setAlpha(0f);
    }

    public void color(int c) {
        color = c;
        invalidate();
    }

    public void setProgress(float value) {
        value = Math.max(0, Math.min(100, value));
        if (anim != null) anim.cancel();
        // новая загрузка началась, пока старая ещё гасла — гасим её анимацию
        animate().cancel();
        if (value < shown) {
            shown = value;
            invalidate();
            return;
        }
        setAlpha(1f);
        anim = ValueAnimator.ofFloat(shown, value);
        anim.setDuration(340);
        anim.setInterpolator(new DecelerateInterpolator(1.4f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                shown = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
    }

    public void finish() {
        if (shown <= 0) {
            clear();
            return;
        }
        setProgress(100);
        animate().alpha(0f).setStartDelay(300).setDuration(240).start();
    }

    public void start() {
        animate().cancel();
        shown = 6;
        setAlpha(1f);
        invalidate();
    }

    public void clear() {
        shown = 0;
        setAlpha(0f);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (shown <= 0) return;
        float h = getHeight();
        float w = getWidth() * shown / 100f;
        if (w < h) w = h;
        paint.setColor(color);
        r.set(0, 0, w, h);
        c.drawRoundRect(r, h / 2f, h / 2f, paint);
    }
}
