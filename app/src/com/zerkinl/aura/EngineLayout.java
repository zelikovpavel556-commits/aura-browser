package com.zerkinl.aura;

import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Раскладка движка Ауры: блоки, строки, отступы, картинки. */
public final class EngineLayout {

    public static final int TEXT = 0;
    public static final int IMAGE = 1;
    public static final int RULE = 2;
    public static final int BOX = 3;

    public static final class LinkSpan extends ClickableSpan {
        public final String url;

        LinkSpan(String url) {
            this.url = url;
        }

        @Override
        public void onClick(View widget) {
        }

        @Override
        public void updateDrawState(TextPaint ds) {
            ds.setUnderlineText(false);
        }
    }

    public static final class Item {
        public int type;
        public StaticLayout text;
        public String url;
        public int x, y, w, h;
        public int bg, border;
        public float radius;
        public float borderWidth;
    }

    public static final class Result {
        public final List<Item> items = new ArrayList<>();
        public int height;
        public int background;
    }

    /** Размеры картинки в пикселях, если уже известны. */
    public interface Sizer {
        float[] size(String url);
    }

    private static final class State {
        final Result res = new Result();
        final EngineCss css;
        final Palette p;
        final Sizer sizer;
        final int linkColor;
        float y;
        float left;
        float width;
        SpannableStringBuilder sb;
        EngineCss.Style blockStyle;
        boolean pendingSpace;

        State(EngineCss css, Palette p, Sizer sizer, float left, float width) {
            this.css = css;
            this.p = p;
            this.sizer = sizer;
            this.left = left;
            this.width = width;
            this.linkColor = p.primary;
            this.blockStyle = css.baseStyle();
            this.y = U.dpf(4);
        }
    }

    private EngineLayout() {
    }

    public static Result layout(EngineDom.Node root, EngineCss css, float width,
                                float pad, Sizer sizer) {
        State st = new State(css, css.palette(), sizer, pad, width - pad * 2);
        if (st.width < 20) st.width = 20;
        EngineCss.Style base = css.baseStyle();
        walkBlock(root, base, st, pad, width - pad * 2);
        flush(st);
        st.res.height = (int) (st.y + pad);
        return st.res;
    }

    // ------------------------------------------------------------- блоки

    private static void walk(EngineDom.Node n, EngineCss.Style parent, State st,
                             float left, float width) {
        if (n.isText()) {
            appendText(n.text, parent, st);
            return;
        }
        EngineCss.Style s = st.css.resolve(n, parent);
        if (s.hidden) return;

        String tag = n.tag;
        if (tag.equals("br")) {
            newline(st);
            return;
        }
        if (tag.equals("hr")) {
            rule(s, st, left, width);
            return;
        }
        if (tag.equals("img")) {
            image(n, s, st, left, width);
            return;
        }
        if (s.block) {
            walkBlock(n, s, st, left, width);
            return;
        }
        if (tag.equals("li")) {
            s.listIndex = liIndex(n);
        }
        for (EngineDom.Node c : n.children) walk(c, s, st, left, width);
    }

    private static void walkBlock(EngineDom.Node n, EngineCss.Style s, State st,
                                  float left, float width) {
        if (s.hidden) return;
        flush(st);
        st.y += U.dpf(s.marginTop);

        float boxTop = st.y;
        float boxLeft = left + U.dpf(s.marginLeft);
        float boxWidth = width - U.dpf(s.marginLeft + s.marginRight);
        if (boxWidth < 20) boxWidth = 20;

        float contentLeft = boxLeft + U.dpf(s.paddingLeft);
        float contentWidth = boxWidth - U.dpf(s.paddingLeft + s.paddingRight);
        if (contentWidth < 20) contentWidth = 20;

        st.y += U.dpf(s.paddingTop);
        int startIdx = st.res.items.size();

        float savedLeft = st.left;
        float savedWidth = st.width;
        EngineCss.Style savedStyle = st.blockStyle;
        boolean savedSpace = st.pendingSpace;

        st.left = contentLeft;
        st.width = contentWidth;
        st.blockStyle = s;
        st.pendingSpace = false;

        if (n.tag.equals("li") && s.listType != 0) {
            String marker = s.listType == 2 ? (s.listIndex + ".") : "•";
            appendText(marker + "\u00A0", s, st);
        }
        for (EngineDom.Node c : n.children) walk(c, s, st, contentLeft, contentWidth);
        flush(st);

        st.left = savedLeft;
        st.width = savedWidth;
        st.blockStyle = savedStyle;
        st.pendingSpace = savedSpace;

        st.y += U.dpf(s.paddingBottom);
        float boxBottom = st.y;
        st.y += U.dpf(s.marginBottom);

        if (s.background != 0 || s.borderWidth > 0) {
            Item box = new Item();
            box.type = BOX;
            box.x = (int) boxLeft;
            box.y = (int) boxTop;
            box.w = (int) boxWidth;
            box.h = (int) Math.max(2, boxBottom - boxTop);
            box.bg = s.background;
            box.border = s.borderColor;
            box.borderWidth = U.dpf(s.borderWidth);
            box.radius = U.dpf(s.radius);
            st.res.items.add(Math.min(startIdx, st.res.items.size()), box);
        }
    }

    private static void rule(EngineCss.Style s, State st, float left, float width) {
        flush(st);
        st.y += U.dpf(s.marginTop);
        Item it = new Item();
        it.type = RULE;
        it.x = (int) (left + U.dpf(s.marginLeft));
        it.y = (int) st.y;
        it.w = (int) (width - U.dpf(s.marginLeft + s.marginRight));
        it.h = Math.max(1, U.dp(1));
        it.bg = s.borderColor != 0 ? s.borderColor
                : Palette.alpha(st.p.onSurface, 0.18f);
        st.res.items.add(it);
        st.y += it.h + U.dpf(s.marginBottom);
    }

    private static void image(EngineDom.Node n, EngineCss.Style s, State st,
                              float left, float width) {
        flush(st);
        String src = n.attr("src");
        if (src == null || src.trim().isEmpty()) src = n.attr("data-src");
        if (src == null || src.trim().isEmpty()) src = n.attr("data-original");
        if (src == null || src.trim().isEmpty()) src = firstOf(n.attr("srcset"));
        if (src == null || src.trim().isEmpty()) return;
        if (src.startsWith("data:") && src.length() > 200) return;

        String url = st.css.url(src.trim());
        if (!(url.startsWith("http://") || url.startsWith("https://")
                || url.startsWith("file:"))) return;
        // SVG и анимированные GIF-рамки наш декодер не осилит — пропускаем.
        String low = url.toLowerCase(java.util.Locale.US);
        if (low.contains(".svg") || low.contains("image/svg")) return;

        float attrW = num(n.attr("width"));
        float attrH = num(n.attr("height"));
        if (attrW > 0 && attrW < 64 && attrH > 0 && attrH < 64) return;

        st.y += U.dpf(s.marginTop);
        float avail = width - U.dpf(s.marginLeft + s.marginRight);
        float w = avail;
        float ratio = 0.62f;
        float[] known = st.sizer.size(url);
        if (known != null && known[0] > 0) {
            ratio = known[1] / known[0];
            w = Math.min(w, U.dpf(known[0]));
        }
        if (s.width > 0) w = Math.min(w, U.dpf(s.width));
        if (attrW > 0) w = Math.min(w, U.dpf(attrW));
        float h = w * ratio;
        if (attrH > 0 && attrW > 0) h = w * (attrH / attrW);
        if (known == null && attrW <= 0) {
            // Пока не знаем пропорций — держим место поскромнее,
            // после загрузки раскладка пересчитается по настоящему размеру.
            h = Math.min(h, U.dpf(200));
        }
        if (h > avail * 2.4f) h = avail * 2.4f;

        Item it = new Item();
        it.type = IMAGE;
        it.url = url;
        it.x = (int) (left + U.dpf(s.marginLeft));
        it.y = (int) st.y;
        it.w = (int) w;
        it.h = (int) Math.max(1, h);
        it.radius = U.dpf(s.radius);
        st.res.items.add(it);
        st.y += h + U.dpf(s.marginBottom);
    }

    private static float num(String v) {
        if (v == null) return 0;
        try {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                if (Character.isDigit(c) || c == '.') b.append(c);
                else if (b.length() > 0) break;
            }
            if (b.length() == 0) return 0;
            return Float.parseFloat(b.toString());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String firstOf(String srcset) {
        if (srcset == null) return null;
        String[] parts = srcset.split(",");
        if (parts.length == 0) return null;
        String first = parts[0].trim();
        int sp = first.indexOf(' ');
        return sp > 0 ? first.substring(0, sp) : first;
    }

    private static int liIndex(EngineDom.Node n) {
        if (n.parent == null) return 1;
        int idx = 1;
        for (EngineDom.Node c : n.parent.children) {
            if (c == n) break;
            if (c.tag.equals("li")) idx++;
        }
        return idx;
    }

    // ------------------------------------------------------------- текст

    private static void newline(State st) {
        if (st.sb == null) st.sb = new SpannableStringBuilder();
        if (st.sb.length() == 0) return;
        st.sb.append('\n');
        st.pendingSpace = false;
    }

    private static void appendText(String raw, EngineCss.Style s, State st) {
        if (raw == null || raw.isEmpty()) return;
        if (st.sb == null) st.sb = new SpannableStringBuilder();
        if (s.pre) {
            int start = st.sb.length();
            st.sb.append(raw);
            spans(st, start, st.sb.length(), s);
            return;
        }
        String t = raw.replace('\u00A0', ' ');
        int i = 0;
        while (i < t.length()) {
            char c = t.charAt(i);
            if (Character.isWhitespace(c)) {
                st.pendingSpace = true;
                i++;
                continue;
            }
            int j = i;
            while (j < t.length() && !Character.isWhitespace(t.charAt(j))) j++;
            String word = t.substring(i, j);
            if (s.transform == 1) word = word.toUpperCase();
            else if (s.transform == 2) word = word.toLowerCase();
            int start = st.sb.length();
            if (st.pendingSpace && start > 0) {
                st.sb.append(' ');
                start++;
            }
            st.pendingSpace = false;
            st.sb.append(word);
            spans(st, start, st.sb.length(), s);
            i = j;
        }
    }

    private static void spans(State st, int start, int end, EngineCss.Style s) {
        if (end <= start) return;
        SpannableStringBuilder sb = st.sb;
        int flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
        if (s.bold || s.italic) {
            int style = s.bold && s.italic ? Typeface.BOLD_ITALIC
                    : s.bold ? Typeface.BOLD : Typeface.ITALIC;
            sb.setSpan(new StyleSpan(style), start, end, flags);
        }
        if (s.underline) sb.setSpan(new UnderlineSpan(), start, end, flags);
        if (s.strike) sb.setSpan(new StrikethroughSpan(), start, end, flags);
        if (s.family == 2) sb.setSpan(new TypefaceSpan("monospace"), start, end, flags);
        if (s.link != null) {
            sb.setSpan(new LinkSpan(s.link), start, end, flags);
            sb.setSpan(new ForegroundColorSpan(st.linkColor), start, end, flags);
            sb.setSpan(new UnderlineSpan(), start, end, flags);
        } else if (s.color != st.blockStyle.color) {
            sb.setSpan(new ForegroundColorSpan(s.color), start, end, flags);
        }
        if (s.background != 0 && s.inlineBg) {
            sb.setSpan(new android.text.style.BackgroundColorSpan(s.background),
                    start, end, flags);
        }
        if (Math.abs(s.fontSize - st.blockStyle.fontSize) > 0.01f) {
            sb.setSpan(new RelativeSizeSpan(s.fontSize / st.blockStyle.fontSize),
                    start, end, flags);
        }
    }

    private static void flush(State st) {
        if (st.sb == null || st.sb.length() == 0) {
            st.sb = null;
            return;
        }
        int end = st.sb.length();
        while (end > 0 && Character.isWhitespace(st.sb.charAt(end - 1))) end--;
        if (end == 0) {
            st.sb = null;
            return;
        }
        SpannableStringBuilder text = new SpannableStringBuilder(st.sb, 0, end);
        EngineCss.Style bs = st.blockStyle;

        TextPaint tp = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        tp.setTextSize(U.dpf(bs.fontSize) * U.fontScale);
        tp.setColor(bs.color);
        tp.setTypeface(typeface(bs));
        tp.linkColor = st.linkColor;

        int w = (int) Math.max(20, st.width);
        StaticLayout sl = StaticLayout.Builder.obtain(text, 0, text.length(), tp, w)
                .setAlignment(alignment(bs.align))
                .setLineSpacing(0, Math.max(1f, bs.lineHeight))
                .setIncludePad(false)
                .build();

        Item it = new Item();
        it.type = TEXT;
        it.text = sl;
        it.x = (int) st.left;
        it.y = (int) st.y;
        it.w = w;
        it.h = sl.getHeight();
        st.res.items.add(it);
        st.y += sl.getHeight();
        st.sb = null;
    }

    private static Layout.Alignment alignment(int align) {
        if (align == 1) return Layout.Alignment.ALIGN_CENTER;
        if (align == 2) return Layout.Alignment.ALIGN_OPPOSITE;
        return Layout.Alignment.ALIGN_NORMAL;
    }

    private static Typeface typeface(EngineCss.Style s) {
        Typeface base = s.family == 2 ? Typeface.MONOSPACE
                : s.family == 1 ? Typeface.SERIF : Typeface.DEFAULT;
        int style = s.bold && s.italic ? Typeface.BOLD_ITALIC
                : s.bold ? Typeface.BOLD : s.italic ? Typeface.ITALIC : Typeface.NORMAL;
        return Typeface.create(base, style);
    }
}
