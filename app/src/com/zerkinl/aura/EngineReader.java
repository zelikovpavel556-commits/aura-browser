package com.zerkinl.aura;

import java.util.ArrayList;
import java.util.Locale;
import java.util.List;

/** Выделение основного содержимого страницы для движка Ауры. */
public final class EngineReader {

    private static final String[] DROP = {
            "nav", "header", "footer", "aside", "form", "script", "style",
            "noscript", "iframe", "button", "select", "input"
    };

    private static final class Cand {
        EngineDom.Node node;
        int text;
        int link;
        int paras;
        int depth;
    }

    private EngineReader() {
    }

    public static EngineDom.Node pick(EngineDom.Node root) {
        EngineDom.Node body = find(root, "body");
        if (body == null) body = root;
        List<Cand> all = new ArrayList<>();
        int[] st = collect(body, 0, all);
        int total = st[0];
        if (total < 220) return body;

        // Берём самый глубокий контейнер, в котором лежит большая часть
        // текста страницы: так статья не тянет за собой меню и подвалы.
        Cand best = null;
        for (Cand c : all) {
            if (c.text < 220) continue;
            if (c.text < total * 0.5f) continue;
            if (c.link > c.text * 0.45f) continue;
            if (c.paras < 1) continue;
            if (best == null || c.depth > best.depth) best = c;
        }
        if (best == null) return body;

        EngineDom.Node node = best.node;
        EngineDom.Node up = node.parent;
        for (int i = 0; i < 2 && up != null; i++) {
            int len = stats(up)[0];
            if (len > best.text * 1.4f || len > total * 0.9f) break;
            node = up;
            up = up.parent;
        }
        EngineDom.Node cleaned = clean(node);
        // Заголовок статьи обычно лежит рядом с текстом, а не внутри него.
        EngineDom.Node h1 = find(body, "h1");
        if (h1 != null && !contains(node, h1) && textLen(h1) > 1) {
            EngineDom.Node wrap = new EngineDom.Node();
            wrap.tag = "div";
            EngineDom.Node h = clean(h1);
            h.parent = wrap;
            wrap.children.add(h);
            cleaned.parent = wrap;
            wrap.children.add(cleaned);
            return wrap;
        }
        return cleaned;
    }

    private static boolean contains(EngineDom.Node parent, EngineDom.Node child) {
        for (EngineDom.Node n = child; n != null; n = n.parent) {
            if (n == parent) return true;
        }
        return false;
    }

    private static int[] collect(EngineDom.Node n, int depth, List<Cand> out) {
        int text = 0;
        int link = 0;
        int paras = 0;
        for (EngineDom.Node c : n.children) {
            if (c.isText()) {
                text += c.text.trim().length();
                continue;
            }
            int[] r = collect(c, depth + 1, out);
            text += r[0];
            link += c.tag.equals("a") ? r[0] : r[1];
            paras += r[2];
            if (c.tag.equals("p")) paras++;
        }
        if (!n.tag.equals("document") && !n.tag.equals("html")) {
            Cand cd = new Cand();
            cd.node = n;
            cd.text = text;
            cd.link = link;
            cd.paras = paras;
            cd.depth = depth;
            out.add(cd);
        }
        return new int[]{text, link, paras};
    }

    private static int[] stats(EngineDom.Node n) {
        int text = 0;
        int link = 0;
        int paras = 0;
        for (EngineDom.Node c : n.children) {
            if (c.isText()) {
                text += c.text.trim().length();
                continue;
            }
            int[] r = stats(c);
            text += r[0];
            link += c.tag.equals("a") ? r[0] : r[1];
            paras += r[2];
            if (c.tag.equals("p")) paras++;
        }
        return new int[]{text, link, paras};
    }

    private static int textLen(EngineDom.Node n) {
        if (n == null) return 0;
        if (n.isText()) return n.text.trim().length();
        int sum = 0;
        for (EngineDom.Node c : n.children) sum += textLen(c);
        return sum;
    }

    private static EngineDom.Node find(EngineDom.Node n, String tag) {
        if (n == null) return null;
        if (n.tag.equals(tag)) return n;
        for (EngineDom.Node c : n.children) {
            EngineDom.Node r = find(c, tag);
            if (r != null) return r;
        }
        return null;
    }

    private static boolean isDropped(String tag) {
        for (String d : DROP) if (d.equals(tag)) return true;
        return false;
    }

    private static final String[] JUNK = {
            "cookie", "advert", "banner", "promo", "subscribe", "newsletter",
            "sidebar", "breadcrumb", "menu", "toolbar", "modal", "popup",
            "share", "social", "comment", "related", "recommend", "outbrain",
            "taboola", "rating", "survey", "paywall"
    };

    private static boolean isJunk(EngineDom.Node n) {
        String cls = n.attr("class");
        String id = n.attr("id");
        String all = ((cls == null ? "" : cls) + " " + (id == null ? "" : id))
                .toLowerCase(Locale.US);
        if (all.trim().isEmpty()) return false;
        for (String j : JUNK) if (all.contains(j)) return true;
        return false;
    }

    private static EngineDom.Node clean(EngineDom.Node n) {
        EngineDom.Node c = new EngineDom.Node();
        c.tag = n.tag;
        c.text = n.text;
        c.attrs.putAll(n.attrs);
        for (EngineDom.Node child : n.children) {
            if (!child.isText() && (isDropped(child.tag)
                    || (isJunk(child) && textLen(child) < 700))) continue;
            EngineDom.Node copy = clean(child);
            copy.parent = c;
            c.children.add(copy);
        }
        return c;
    }

    /** Пустые теги, которые всё равно что-то рисуют. */
    private static boolean isVoid(String tag) {
        return tag.equals("img") || tag.equals("hr") || tag.equals("br")
                || tag.equals("input") || tag.equals("video")
                || tag.equals("audio") || tag.equals("iframe")
                || tag.equals("source") || tag.equals("picture");
    }

    /** Убрать пустые обёртки после чистки. */
    public static EngineDom.Node tidy(EngineDom.Node n) {
        List<EngineDom.Node> keep = new ArrayList<>();
        for (EngineDom.Node c : n.children) {
            if (!c.isText()) {
                c = tidy(c);
                if (c.children.isEmpty() && c.text.trim().isEmpty()
                        && !isVoid(c.tag)) continue;
            } else if (c.text.isEmpty()) {
                continue;
            } else if (c.text.trim().isEmpty()) {
                // Пробел между строчными элементами: без него слова слипаются.
                c.text = " ";
            }
            keep.add(c);
        }
        n.children.clear();
        n.children.addAll(keep);
        return n;
    }
}
