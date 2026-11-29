package com.zerkinl.aura;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;

/**
 * Иконки Material Symbols, нарисованные путями в сетке 24x24.
 * Один класс вместо сотни XML — и любой цвет в любой момент.
 */
public class Icon extends View {

    public static final int NONE = 0;
    public static final int BACK = 1;
    public static final int FORWARD = 2;
    public static final int HOME = 3;
    public static final int TABS = 4;
    public static final int MENU = 5;
    public static final int PLUS = 6;
    public static final int CLOSE = 7;
    public static final int RELOAD = 8;
    public static final int SEARCH = 9;
    public static final int STAR = 10;
    public static final int STAR_ON = 11;
    public static final int DOWNLOAD = 12;
    public static final int HISTORY = 13;
    public static final int SHARE = 14;
    public static final int TUNE = 15;
    public static final int DESKTOP = 16;
    public static final int LOCK = 17;
    public static final int GLOBE = 18;
    public static final int TRASH = 19;
    public static final int MORE = 20;
    public static final int CHEVRON_DOWN = 21;
    public static final int CHEVRON_UP = 22;
    public static final int CHEVRON_LEFT = 23;
    public static final int CHEVRON_RIGHT = 24;
    public static final int CHECK = 25;
    public static final int COPY = 26;
    public static final int OPEN = 27;
    public static final int SHIELD = 28;
    public static final int SUN = 29;
    public static final int MOON = 30;
    public static final int PENCIL = 31;
    public static final int STOP = 32;
    public static final int PLAY = 33;
    public static final int PAUSE = 34;
    public static final int MUSIC = 35;
    public static final int IMAGE = 36;
    public static final int MIC = 37;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();
    private final RectF dstRect = new RectF();
    private int type = NONE;
    private int color = 0xFF000000;
    private float strokeDp = 1.9f;

    public Icon(Context c) {
        super(c);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setTypeface(Typeface.DEFAULT);
    }

    public Icon type(int t) {
        type = t;
        invalidate();
        return this;
    }

    public int type() {
        return type;
    }

    public Icon color(int c) {
        color = c;
        invalidate();
        return this;
    }

    public Icon stroke(float dp) {
        strokeDp = dp;
        invalidate();
        return this;
    }

    public static Icon of(Context c, int type, float sizeDp, int color) {
        Icon i = new Icon(c);
        i.type(type).color(color);
        i.setLayoutParams(new android.widget.FrameLayout.LayoutParams(U.dp(sizeDp), U.dp(sizeDp)));
        return i;
    }

    /** Имя значка для темы: icon_<name>. */
    public static String name(int type) {
        switch (type) {
            case BACK: return "back";
            case FORWARD: return "forward";
            case HOME: return "home";
            case TABS: return "tabs";
            case MENU: return "menu";
            case PLUS: return "plus";
            case CLOSE: return "close";
            case RELOAD: return "reload";
            case SEARCH: return "search";
            case STAR: return "star";
            case STAR_ON: return "star_on";
            case DOWNLOAD: return "download";
            case HISTORY: return "history";
            case SHARE: return "share";
            case TUNE: return "tune";
            case DESKTOP: return "desktop";
            case LOCK: return "lock";
            case GLOBE: return "globe";
            case TRASH: return "trash";
            case MORE: return "more";
            case CHEVRON_DOWN: return "chevron_down";
            case CHEVRON_UP: return "chevron_up";
            case CHEVRON_LEFT: return "chevron_left";
            case CHEVRON_RIGHT: return "chevron_right";
            case CHECK: return "check";
            case COPY: return "copy";
            case OPEN: return "open";
            case SHIELD: return "shield";
            case SUN: return "sun";
            case MOON: return "moon";
            case PENCIL: return "pencil";
            case STOP: return "stop";
            case PLAY: return "play";
            case PAUSE: return "pause";
            case MUSIC: return "music";
            case IMAGE: return "image";
            default: return null;
        }
    }

    public static boolean hasName(String name) {
        if (name == null) return false;
        for (int t = 1; t <= IMAGE; t++) {
            if (name.equals(name(t))) return true;
        }
        return false;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        Bitmap custom = Theme.icon(type);
        if (custom != null && !custom.isRecycled()) {
            float s = Math.min(w / (float) custom.getWidth(), h / (float) custom.getHeight());
            float bw = custom.getWidth() * s, bh = custom.getHeight() * s;
            dstRect.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f);
            c.drawBitmap(custom, null, dstRect, bmpPaint);
            return;
        }

        float size = Math.min(w, h);
        float scale = size / 24f;
        c.save();
        c.translate((w - size) / 2f, (h - size) / 2f);
        c.scale(scale, scale);

        p.setColor(color);
        p.setStrokeWidth(strokeDp);
        p.setStyle(Paint.Style.STROKE);
        path.reset();

        switch (type) {
            case BACK:
                path.moveTo(20, 12); path.lineTo(4.5f, 12);
                path.moveTo(11, 5.5f); path.lineTo(4.5f, 12); path.lineTo(11, 18.5f);
                break;
            case FORWARD:
                path.moveTo(4, 12); path.lineTo(19.5f, 12);
                path.moveTo(13, 5.5f); path.lineTo(19.5f, 12); path.lineTo(13, 18.5f);
                break;
            case HOME:
                path.moveTo(3.6f, 10.4f); path.lineTo(12, 3.6f); path.lineTo(20.4f, 10.4f);
                path.lineTo(20.4f, 19.2f);
                path.quadTo(20.4f, 20.4f, 19.2f, 20.4f);
                path.lineTo(15f, 20.4f); path.lineTo(15f, 14.6f);
                path.lineTo(9f, 14.6f); path.lineTo(9f, 20.4f);
                path.lineTo(4.8f, 20.4f);
                path.quadTo(3.6f, 20.4f, 3.6f, 19.2f);
                path.close();
                break;
            case TABS:
                oval.set(3.2f, 5.2f, 20.8f, 20.4f);
                path.addRoundRect(oval, 4f, 4f, Path.Direction.CW);
                path.moveTo(3.4f, 9.6f); path.lineTo(20.6f, 9.6f);
                path.moveTo(8.4f, 5.2f); path.lineTo(8.4f, 9.6f);
                break;
            case MENU:
                path.moveTo(4, 7.4f); path.lineTo(20, 7.4f);
                path.moveTo(4, 12f); path.lineTo(20, 12f);
                path.moveTo(4, 16.6f); path.lineTo(20, 16.6f);
                break;
            case PLUS:
                path.moveTo(12, 5); path.lineTo(12, 19);
                path.moveTo(5, 12); path.lineTo(19, 12);
                break;
            case CLOSE:
                path.moveTo(6.4f, 6.4f); path.lineTo(17.6f, 17.6f);
                path.moveTo(17.6f, 6.4f); path.lineTo(6.4f, 17.6f);
                break;
            case STOP:
                oval.set(6f, 6f, 18f, 18f);
                path.addRoundRect(oval, 2f, 2f, Path.Direction.CW);
                break;
            case RELOAD:
                oval.set(4.4f, 4.4f, 19.6f, 19.6f);
                path.addArc(oval, -58, 296);
                path.moveTo(14.2f, 3.2f); path.lineTo(18.8f, 5.6f); path.lineTo(16.9f, 10.1f);
                break;
            case SEARCH:
                oval.set(4.2f, 4.2f, 15.4f, 15.4f);
                path.addOval(oval, Path.Direction.CW);
                path.moveTo(14.6f, 14.6f); path.lineTo(20, 20);
                break;
            case STAR:
            case STAR_ON:
                path.moveTo(12f, 3.8f);
                path.lineTo(14.5f, 9f);
                path.lineTo(20.2f, 9.7f);
                path.lineTo(16f, 13.7f);
                path.lineTo(17.1f, 19.4f);
                path.lineTo(12f, 16.6f);
                path.lineTo(6.9f, 19.4f);
                path.lineTo(8f, 13.7f);
                path.lineTo(3.8f, 9.7f);
                path.lineTo(9.5f, 9f);
                path.close();
                if (type == STAR_ON) p.setStyle(Paint.Style.FILL_AND_STROKE);
                break;
            case DOWNLOAD:
                path.moveTo(12, 3.6f); path.lineTo(12, 15f);
                path.moveTo(7.2f, 10.4f); path.lineTo(12, 15.2f); path.lineTo(16.8f, 10.4f);
                path.moveTo(4.6f, 19.6f); path.lineTo(19.4f, 19.6f);
                break;
            case HISTORY:
                oval.set(3.8f, 3.8f, 20.2f, 20.2f);
                path.addOval(oval, Path.Direction.CW);
                path.moveTo(12f, 7.4f); path.lineTo(12f, 12.6f); path.lineTo(15.8f, 14.8f);
                break;
            case SHARE:
                buildShare(path);
                break;
            case TUNE:
                path.moveTo(3.6f, 7.2f); path.lineTo(20.4f, 7.2f);
                path.moveTo(3.6f, 16.8f); path.lineTo(20.4f, 16.8f);
                break;
            case DESKTOP:
                oval.set(2.6f, 4.4f, 21.4f, 15.6f);
                path.addRoundRect(oval, 2.4f, 2.4f, Path.Direction.CW);
                path.moveTo(12f, 15.6f); path.lineTo(12f, 19.4f);
                path.moveTo(8.4f, 20.6f); path.lineTo(15.6f, 20.6f);
                break;
            case LOCK:
                oval.set(5f, 9.6f, 19f, 20.4f);
                path.addRoundRect(oval, 3f, 3f, Path.Direction.CW);
                path.moveTo(8.2f, 10.2f); path.lineTo(8.2f, 8f);
                path.addArc(new RectF(8.2f, 4.2f, 15.8f, 11.8f), 180, -180);
                path.lineTo(15.8f, 10.2f);
                break;
            case GLOBE:
                oval.set(4f, 4f, 20f, 20f);
                path.addOval(oval, Path.Direction.CW);
                path.addOval(new RectF(8.6f, 4f, 15.4f, 20f), Path.Direction.CW);
                path.moveTo(4.4f, 12f); path.lineTo(19.6f, 12f);
                break;
            case TRASH:
                path.moveTo(4.4f, 7f); path.lineTo(19.6f, 7f);
                path.moveTo(9.4f, 7f); path.lineTo(9.4f, 4.6f);
                path.lineTo(14.6f, 4.6f); path.lineTo(14.6f, 7f);
                path.moveTo(6.8f, 7.2f); path.lineTo(7.9f, 19f);
                path.quadTo(8f, 20.4f, 9.4f, 20.4f); path.lineTo(14.6f, 20.4f);
                path.quadTo(16f, 20.4f, 16.1f, 19f); path.lineTo(17.2f, 7.2f);
                break;
            case MORE:
                drawDots(c, 12, 5.4f); drawDots(c, 12, 12); drawDots(c, 12, 18.6f);
                break;
            case CHEVRON_DOWN:
                path.moveTo(6.4f, 9.6f); path.lineTo(12, 15.2f); path.lineTo(17.6f, 9.6f);
                break;
            case CHEVRON_UP:
                path.moveTo(6.4f, 14.4f); path.lineTo(12, 8.8f); path.lineTo(17.6f, 14.4f);
                break;
            case CHEVRON_LEFT:
                path.moveTo(14.4f, 6.4f); path.lineTo(8.8f, 12); path.lineTo(14.4f, 17.6f);
                break;
            case CHEVRON_RIGHT:
                path.moveTo(9.6f, 6.4f); path.lineTo(15.2f, 12); path.lineTo(9.6f, 17.6f);
                break;
            case CHECK:
                path.moveTo(5f, 12.4f); path.lineTo(10f, 17.4f); path.lineTo(19f, 6.6f);
                break;
            case COPY:
                oval.set(9f, 9f, 20.4f, 20.4f);
                path.addRoundRect(oval, 2.6f, 2.6f, Path.Direction.CW);
                path.moveTo(15f, 9f); path.lineTo(15f, 6.2f);
                path.quadTo(15f, 3.6f, 12.4f, 3.6f); path.lineTo(6.2f, 3.6f);
                path.quadTo(3.6f, 3.6f, 3.6f, 6.2f); path.lineTo(3.6f, 12.4f);
                path.quadTo(3.6f, 15f, 6.2f, 15f); path.lineTo(9f, 15f);
                break;
            case OPEN:
                path.moveTo(13.4f, 4.4f); path.lineTo(19.6f, 4.4f); path.lineTo(19.6f, 10.6f);
                path.moveTo(19.4f, 4.6f); path.lineTo(11.8f, 12.2f);
                path.moveTo(16.4f, 13.6f); path.lineTo(16.4f, 18.2f);
                path.quadTo(16.4f, 20.4f, 14.2f, 20.4f); path.lineTo(5.8f, 20.4f);
                path.quadTo(3.6f, 20.4f, 3.6f, 18.2f); path.lineTo(3.6f, 9.8f);
                path.quadTo(3.6f, 7.6f, 5.8f, 7.6f); path.lineTo(10.4f, 7.6f);
                break;
            case SHIELD:
                path.moveTo(12f, 3.2f); path.lineTo(19.2f, 5.8f); path.lineTo(19.2f, 11.6f);
                path.quadTo(19.2f, 16.8f, 12f, 20.6f);
                path.quadTo(4.8f, 16.8f, 4.8f, 11.6f);
                path.lineTo(4.8f, 5.8f); path.close();
                break;
            case SUN:
                oval.set(8.2f, 8.2f, 15.8f, 15.8f);
                path.addOval(oval, Path.Direction.CW);
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45);
                    float x1 = (float) (12 + Math.cos(a) * 8.4), y1 = (float) (12 + Math.sin(a) * 8.4);
                    float x2 = (float) (12 + Math.cos(a) * 10.6), y2 = (float) (12 + Math.sin(a) * 10.6);
                    path.moveTo(x1, y1); path.lineTo(x2, y2);
                }
                break;
            case MOON:
                path.addArc(new RectF(4f, 3.4f, 20f, 19.4f), 40, 280);
                path.addArc(new RectF(9.2f, 0.4f, 25.2f, 16.4f), 150, -180);
                break;
            case PENCIL:
                path.moveTo(4f, 20.2f); path.lineTo(4.9f, 15.9f); path.lineTo(16.3f, 4.5f);
                path.quadTo(17.5f, 3.3f, 18.7f, 4.5f); path.lineTo(19.5f, 5.3f);
                path.quadTo(20.7f, 6.5f, 19.5f, 7.7f); path.lineTo(8.1f, 19.1f); path.close();
                break;
            case PLAY:
                p.setStyle(Paint.Style.FILL);
                path.moveTo(8.6f, 5.2f); path.lineTo(19f, 12); path.lineTo(8.6f, 18.8f);
                path.close();
                break;
            case PAUSE:
                p.setStyle(Paint.Style.FILL);
                oval.set(7f, 5f, 10.4f, 19f);
                path.addRoundRect(oval, 1.7f, 1.7f, Path.Direction.CW);
                oval.set(13.6f, 5f, 17f, 19f);
                path.addRoundRect(oval, 1.7f, 1.7f, Path.Direction.CW);
                break;
            case MUSIC:
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(7.6f, 17.4f, 3.2f, p);
                c.drawCircle(16.6f, 15.4f, 3.2f, p);
                p.setStyle(Paint.Style.STROKE);
                path.moveTo(10.8f, 17.4f); path.lineTo(10.8f, 5.6f); path.lineTo(19.8f, 3.6f);
                path.lineTo(19.8f, 15.4f);
                break;
            case IMAGE:
                oval.set(3.6f, 4.6f, 20.4f, 19.4f);
                path.addRoundRect(oval, 2.8f, 2.8f, Path.Direction.CW);
                path.moveTo(4.8f, 16.6f); path.lineTo(9.6f, 11.2f); path.lineTo(13.8f, 16.6f);
                path.moveTo(12.2f, 14.2f); path.lineTo(15.6f, 10.6f); path.lineTo(19.6f, 16.6f);
                break;
            case MIC:
                oval.set(9f, 3f, 15f, 13f);
                path.addRoundRect(oval, 3f, 3f, Path.Direction.CW);
                path.moveTo(5.8f, 10.5f);
                path.quadTo(5.8f, 18f, 12f, 18f);
                path.quadTo(18.2f, 18f, 18.2f, 10.5f);
                path.moveTo(12f, 18f); path.lineTo(12f, 21f);
                path.moveTo(8.5f, 21f); path.lineTo(15.5f, 21f);
                break;
            default:
                break;
        }

        if (path.isEmpty() && type != MORE) {
            c.restore();
            return;
        }
        if (type != MORE) c.drawPath(path, p);

        if (type == TUNE) {
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(8.4f, 7.2f, 2.5f, p);
            c.drawCircle(15.6f, 16.8f, 2.5f, p);
        }
        c.restore();
    }

    private void drawDots(Canvas c, float x, float y) {
        Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
        pp.setColor(color);
        pp.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y, 1.9f, pp);
    }

    private static void buildShare(Path path) {
        path.addCircle(18f, 5.4f, 2.7f, Path.Direction.CW);
        path.addCircle(6f, 12f, 2.7f, Path.Direction.CW);
        path.addCircle(18f, 18.6f, 2.7f, Path.Direction.CW);
        path.moveTo(8.4f, 10.7f); path.lineTo(15.6f, 6.7f);
        path.moveTo(8.4f, 13.3f); path.lineTo(15.6f, 17.3f);
    }
}
