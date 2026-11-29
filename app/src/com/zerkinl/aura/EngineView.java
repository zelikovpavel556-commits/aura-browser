package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Spanned;
import android.text.StaticLayout;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

/** Отрисовщик движка Ауры: свой скролл, картинки, ссылки. */
public class EngineView extends View {

    public interface LinkListener {
        void onLink(String url);
    }

    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final OverScroller scroller;
    private final int slop;

    private EngineLayout.Result result;
    private LinkListener listener;
    private String html;
    private String baseUrl;
    private String externalCss = "";
    private boolean extract;
    private boolean cssFetched;
    private boolean relayoutPosted;

    private int scrollY;
    private int maxScroll;
    private float downY;
    private float lastY;
    private boolean moved;
    private VelocityTracker tracker;

    public EngineView(Context c, Palette p) {
        super(c);
        this.p = p;
        this.scroller = new OverScroller(c);
        this.slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setBackgroundColor(p.background);
        setClickable(true);
    }

    public void setListener(LinkListener l) {
        listener = l;
    }

    public boolean isExtract() {
        return extract;
    }

    /** Переключить «только текст статьи» / «вся страница». */
    public void setExtract(boolean v) {
        if (extract == v) return;
        extract = v;
        if (html != null) relayout();
    }

    public void render(String html, String baseUrl) {
        render(html, baseUrl, false);
    }

    public void render(String html, String baseUrl, boolean extract) {
        this.html = html;
        this.baseUrl = baseUrl;
        this.extract = extract;
        this.externalCss = "";
        this.cssFetched = false;
        this.scrollY = 0;
        relayout();
        fetchCss();
    }

    // ------------------------------------------------------------- раскладка

    private void relayout() {
        if (html == null) return;
        EngineDom.Node root = EngineDom.parse(html);
        String css = inlineCss(root);
        if (!externalCss.isEmpty()) css = externalCss + "\n" + css;
        EngineCss sheet = new EngineCss(css, baseUrl, p);
        EngineDom.Node content = extract ? EngineReader.tidy(EngineReader.pick(root)) : root;
        int w = getWidth() > 0 ? getWidth() : U.dp(360);
        result = EngineLayout.layout(content, sheet, w, U.dpf(14),
                new EngineLayout.Sizer() {
                    @Override
                    public float[] size(String url) {
                        return EngineImages.size(url);
                    }
                });
        maxScroll = Math.max(0, result.height + U.dp(20) - getHeight());
        scrollY = U.clamp(scrollY, 0, maxScroll);
        requestImages();
        invalidate();
    }

    private void requestImages() {
        if (result == null) return;
        int started = 0;
        for (final EngineLayout.Item it : result.items) {
            if (it.type != EngineLayout.IMAGE) continue;
            if (EngineImages.get(it.url) != null) continue;
            if (++started > 36) break;
            EngineImages.load(it.url, Math.max(120, it.w), new Runnable() {
                @Override
                public void run() {
                    post(new Runnable() {
                        @Override
                        public void run() {
                            relayoutSoon();
                        }
                    });
                }
            });
        }
    }

    private void relayoutSoon() {
        if (relayoutPosted) return;
        relayoutPosted = true;
        postDelayed(new Runnable() {
            @Override
            public void run() {
                relayoutPosted = false;
                relayout();
            }
        }, 60);
    }

    private String inlineCss(EngineDom.Node root) {
        StringBuilder sb = new StringBuilder();
        collectStyle(root, sb);
        return sb.toString();
    }

    private void collectStyle(EngineDom.Node n, StringBuilder sb) {
        if (n == null) return;
        if (n.tag.equals("noscript")) return;
        if (n.tag.equals("style")) sb.append(n.text).append('\n');
        for (EngineDom.Node c : n.children) collectStyle(c, sb);
    }

    private void fetchCss() {
        if (html == null || cssFetched) return;
        cssFetched = true;
        final EngineDom.Node root = EngineDom.parse(html);
        final java.util.List<String> links = new java.util.ArrayList<>();
        collectLinks(root, links);
        if (links.isEmpty()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                StringBuilder sb = new StringBuilder();
                int n = 0;
                for (String href : links) {
                    if (n >= 4) break;
                    String abs = resolve(href);
                    if (abs == null) continue;
                    byte[] data = AuraDownloads.fetchBytes(abs, AuraDownloads.ua());
                    if (data == null || data.length == 0 || data.length > 700 * 1024) continue;
                    sb.append(new String(data, java.nio.charset.Charset.forName("UTF-8")))
                            .append('\n');
                    n++;
                }
                if (sb.length() == 0) return;
                final String css = sb.toString();
                post(new Runnable() {
                    @Override
                    public void run() {
                        externalCss = css;
                        relayout();
                    }
                });
            }
        }, "aura-engine-css").start();
    }

    private void collectLinks(EngineDom.Node n, java.util.List<String> out) {
        if (n == null) return;
        if (n.tag.equals("link")) {
            String rel = n.attr("rel");
            String href = n.attr("href");
            if (rel != null && rel.toLowerCase(java.util.Locale.US).contains("stylesheet")
                    && href != null && !href.isEmpty()) {
                out.add(href);
            }
        }
        for (EngineDom.Node c : n.children) collectLinks(c, out);
    }

    private String resolve(String href) {
        if (href == null) return null;
        href = href.trim();
        if (href.isEmpty() || href.startsWith("data:")) return null;
        if (href.startsWith("http://") || href.startsWith("https://")) return href;
        if (href.startsWith("//")) return "https:" + href;
        try {
            return new java.net.URL(new java.net.URL(baseUrl), href).toString();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------- отрисовка

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (result == null) return;
        c.save();
        c.translate(0, -scrollY);
        for (EngineLayout.Item it : result.items) {
            switch (it.type) {
                case EngineLayout.BOX:
                    drawBox(c, it);
                    break;
                case EngineLayout.RULE:
                    paint.setColor(it.bg);
                    c.drawRect(it.x, it.y, it.x + it.w, it.y + it.h, paint);
                    break;
                case EngineLayout.IMAGE:
                    drawImage(c, it);
                    break;
                case EngineLayout.TEXT:
                    c.save();
                    c.translate(it.x, it.y);
                    it.text.draw(c);
                    c.restore();
                    break;
                default:
                    break;
            }
        }
        c.restore();
        drawScrollbar(c);
    }

    private void drawBox(Canvas c, EngineLayout.Item it) {
        if (it.bg != 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(it.bg);
            c.drawRoundRect(it.x, it.y, it.x + it.w, it.y + it.h,
                    it.radius, it.radius, paint);
        }
        if (it.border != 0 && it.borderWidth > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(it.border);
            paint.setStrokeWidth(it.borderWidth);
            c.drawRoundRect(it.x, it.y, it.x + it.w, it.y + it.h,
                    it.radius, it.radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawImage(Canvas c, EngineLayout.Item it) {
        Bitmap bm = EngineImages.get(it.url);
        if (bm == null) {
            paint.setColor(Palette.alpha(p.onSurface, 0.07f));
            c.drawRoundRect(it.x, it.y, it.x + it.w, it.y + it.h,
                    U.dpf(10), U.dpf(10), paint);
            return;
        }
        float w = it.w;
        float h = it.h;
        float bw = bm.getWidth();
        float bh = bm.getHeight();
        float scale = Math.max(w / bw, h / bh);
        float sw = w / scale;
        float sh = h / scale;
        int left = (int) ((bw - sw) / 2f);
        int top = (int) ((bh - sh) / 2f);
        srcRect.set(left, top, left + (int) sw, top + (int) sh);
        dstRect.set(it.x, it.y, it.x + w, it.y + h);
        c.save();
        if (it.radius > 0) {
            clip.reset();
            clip.addRoundRect(dstRect, it.radius, it.radius, Path.Direction.CW);
            c.clipPath(clip);
        }
        c.drawBitmap(bm, srcRect, dstRect, paint);
        c.restore();
    }

    private void drawScrollbar(Canvas c) {
        if (maxScroll <= 0) return;
        int h = getHeight();
        float track = h - U.dp(16);
        float thumb = Math.max(U.dp(28), track * h / (float) (result.height + U.dp(20)));
        float t = scrollY / (float) maxScroll;
        float top = U.dp(8) + (track - thumb) * t;
        paint.setColor(Palette.alpha(p.onSurface, 0.22f));
        c.drawRoundRect(getWidth() - U.dp(6), top,
                getWidth() - U.dp(3), top + thumb, U.dpf(2), U.dpf(2), paint);
    }

    // ------------------------------------------------------------- касания

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                downY = e.getY();
                lastY = downY;
                moved = false;
                if (tracker == null) tracker = VelocityTracker.obtain();
                tracker.clear();
                tracker.addMovement(e);
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (tracker != null) tracker.addMovement(e);
                if (Math.abs(e.getY() - downY) > slop) moved = true;
                float dy = lastY - e.getY();
                lastY = e.getY();
                if (moved) {
                    scrollY = U.clamp((int) (scrollY + dy), 0, maxScroll);
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (tracker != null) {
                    tracker.addMovement(e);
                    tracker.computeCurrentVelocity(1000);
                }
                if (!moved) {
                    if (handleTap(e.getX(), e.getY())) return true;
                } else if (tracker != null) {
                    int vy = (int) tracker.getYVelocity();
                    scroller.fling(0, scrollY, 0, -vy, 0, 0, 0, maxScroll);
                    postInvalidateOnAnimation();
                }
                if (tracker != null) {
                    tracker.recycle();
                    tracker = null;
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (tracker != null) {
                    tracker.recycle();
                    tracker = null;
                }
                return true;
            default:
                return true;
        }
    }

    private boolean handleTap(float x, float y) {
        if (result == null || listener == null) return false;
        float ty = y + scrollY;
        for (EngineLayout.Item it : result.items) {
            if (it.type != EngineLayout.TEXT) continue;
            if (ty < it.y || ty > it.y + it.h) continue;
            StaticLayout sl = it.text;
            float lx = x - it.x;
            if (lx < -U.dp(6) || lx > it.w + U.dp(6)) continue;
            int line = sl.getLineForVertical((int) (ty - it.y));
            if (lx < sl.getLineLeft(line) - U.dp(8)
                    || lx > sl.getLineRight(line) + U.dp(8)) continue;
            int off = sl.getOffsetForHorizontal(line, Math.max(0, lx));
            Spanned sp = (Spanned) sl.getText();
            EngineLayout.LinkSpan[] spans =
                    sp.getSpans(off, off, EngineLayout.LinkSpan.class);
            if (spans.length > 0) {
                listener.onLink(spans[0].url);
                return true;
            }
        }
        return false;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollY = U.clamp(scroller.getCurrY(), 0, maxScroll);
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (html != null && w != oldw) relayout();
        else maxScroll = Math.max(0,
                (result == null ? 0 : result.height) + U.dp(20) - h);
    }

    public int contentHeight() {
        return result == null ? 0 : result.height;
    }
}
