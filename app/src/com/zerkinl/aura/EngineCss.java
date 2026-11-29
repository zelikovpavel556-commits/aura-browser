package com.zerkinl.aura;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Таблица стилей движка Ауры: селекторы, каскад, наследование. */
public final class EngineCss {

    public static final class Style {
        public int color;
        public int background;
        public int borderColor;
        public float borderWidth;
        public float fontSize = 16;
        public boolean bold;
        public boolean italic;
        public boolean underline;
        public boolean strike;
        public int align; // 0 слева, 1 центр, 2 справа
        public float marginTop;
        public float marginBottom;
        public float marginLeft;
        public float marginRight;
        public float paddingTop;
        public float paddingBottom;
        public float paddingLeft;
        public float paddingRight;
        public boolean block;
        public boolean hidden;
        public String link;
        public float radius;
        public float lineHeight = 1.4f;
        public int family; // 0 sans, 1 serif, 2 mono
        public boolean pre;
        public int listType; // 0 нет, 1 маркер, 2 номер
        public int listIndex;
        public float width;
        public int transform; // 0 нет, 1 upper, 2 lower, 3 capitalize
        public boolean colorExplicit;
        public boolean inlineBg;

        public void inherit(Style p) {
            color = p.color;
            fontSize = p.fontSize;
            bold = p.bold;
            italic = p.italic;
            underline = p.underline;
            strike = p.strike;
            align = p.align;
            lineHeight = p.lineHeight;
            family = p.family;
            link = p.link;
            transform = p.transform;
            pre = p.pre;
            listType = p.listType;
        }

        public Style copy() {
            Style s = new Style();
            s.color = color;
            s.background = background;
            s.borderColor = borderColor;
            s.borderWidth = borderWidth;
            s.fontSize = fontSize;
            s.bold = bold;
            s.italic = italic;
            s.underline = underline;
            s.strike = strike;
            s.align = align;
            s.marginTop = marginTop;
            s.marginBottom = marginBottom;
            s.marginLeft = marginLeft;
            s.marginRight = marginRight;
            s.paddingTop = paddingTop;
            s.paddingBottom = paddingBottom;
            s.paddingLeft = paddingLeft;
            s.paddingRight = paddingRight;
            s.block = block;
            s.hidden = hidden;
            s.link = link;
            s.radius = radius;
            s.lineHeight = lineHeight;
            s.family = family;
            s.pre = pre;
            s.listType = listType;
            s.listIndex = listIndex;
            s.width = width;
            s.transform = transform;
            s.colorExplicit = colorExplicit;
            s.inlineBg = inlineBg;
            return s;
        }
    }

    private static final class Simple {
        String tag;
        String id;
        final List<String> cls = new ArrayList<>();

        int spec() {
            int s = 0;
            if (id != null) s += 100;
            s += cls.size() * 10;
            if (tag != null && !tag.equals("*")) s += 1;
            return s;
        }

        boolean matches(EngineDom.Node n) {
            if (id != null && !id.equals(n.attr("id"))) return false;
            if (tag != null && !tag.equals("*") && !tag.equals(n.tag)) return false;
            if (!cls.isEmpty()) {
                String c = n.attr("class");
                if (c == null) return false;
                String padded = " " + c.toLowerCase(Locale.US) + " ";
                for (String one : cls) {
                    if (!padded.contains(" " + one + " ")) return false;
                }
            }
            return true;
        }
    }

    private static final class Rule {
        final List<Simple> chain = new ArrayList<>();
        final Map<String, String> decl = new HashMap<>();
        int spec;
        int order;

        boolean matches(EngineDom.Node n) {
            if (chain.isEmpty()) return false;
            if (!chain.get(chain.size() - 1).matches(n)) return false;
            int k = chain.size() - 2;
            EngineDom.Node cur = n.parent;
            while (k >= 0) {
                boolean found = false;
                while (cur != null) {
                    if (chain.get(k).matches(cur)) {
                        found = true;
                        cur = cur.parent;
                        break;
                    }
                    cur = cur.parent;
                }
                if (!found) return false;
                k--;
            }
            return true;
        }
    }

    private final List<Rule> rules = new ArrayList<>();
    private final Palette p;
    private final String baseUrl;

    public EngineCss(String css, String baseUrl, Palette p) {
        this.baseUrl = baseUrl;
        this.p = p;
        parseSheet(css == null ? "" : css, 0);
        Collections.sort(rules, new Comparator<Rule>() {
            @Override
            public int compare(Rule a, Rule b) {
                if (a.spec != b.spec) return a.spec < b.spec ? -1 : 1;
                return a.order < b.order ? -1 : (a.order == b.order ? 0 : 1);
            }
        });
    }

    // ------------------------------------------------------------- разбор CSS

    private void parseSheet(String css, int depth) {
        if (depth > 4) return;
        int i = 0;
        while (i < css.length()) {
            int open = css.indexOf('{', i);
            int semi = css.indexOf(';', i);
            if (open < 0) break;
            if (semi >= 0 && semi < open) {
                i = semi + 1;
                continue;
            }
            String sel = css.substring(i, open).trim();
            int close = matchBrace(css, open);
            if (close < 0) break;
            String body = css.substring(open + 1, close);
            i = close + 1;
            if (sel.startsWith("@")) {
                String low = sel.toLowerCase(Locale.US);
                if (low.startsWith("@media") || low.startsWith("@supports")
                        || low.startsWith("@layer")) {
                    parseSheet(body, depth + 1);
                }
                continue;
            }
            if (sel.isEmpty()) continue;
            for (String one : sel.split(",")) {
                Rule r = parseSelector(one.trim());
                if (r == null) continue;
                parseDeclarations(r.decl, body);
                r.spec = 0;
                for (Simple s : r.chain) r.spec += s.spec();
                r.order = rules.size();
                rules.add(r);
            }
        }
    }

    private static int matchBrace(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    private Rule parseSelector(String sel) {
        if (sel.isEmpty()) return null;
        if (sel.indexOf(':') >= 0 || sel.indexOf('[') >= 0) return null;
        sel = sel.replace('>', ' ').replace('+', ' ').replace('~', ' ');
        String[] parts = sel.trim().split("\\s+");
        Rule r = new Rule();
        for (String part : parts) {
            Simple s = parseSimple(part);
            if (s == null) return null;
            r.chain.add(s);
        }
        return r.chain.isEmpty() ? null : r;
    }

    private Simple parseSimple(String part) {
        if (part.isEmpty()) return null;
        Simple s = new Simple();
        StringBuilder tag = new StringBuilder();
        int i = 0;
        while (i < part.length()) {
            char c = part.charAt(i);
            if (c == '.') {
                int e = i + 1;
                while (e < part.length() && part.charAt(e) != '.' && part.charAt(e) != '#') e++;
                if (e > i + 1) s.cls.add(part.substring(i + 1, e).toLowerCase(Locale.US));
                i = e;
            } else if (c == '#') {
                int e = i + 1;
                while (e < part.length() && part.charAt(e) != '.' && part.charAt(e) != '#') e++;
                s.id = part.substring(i + 1, e);
                i = e;
            } else if (c == '*') {
                i++;
            } else {
                tag.append(c);
                i++;
            }
        }
        if (tag.length() > 0) s.tag = tag.toString().toLowerCase(Locale.US);
        if (s.tag == null && s.id == null && s.cls.isEmpty()) s.tag = "*";
        return s;
    }

    private static void parseDeclarations(Map<String, String> out, String body) {
        for (String part : body.split(";")) {
            int c = part.indexOf(':');
            if (c <= 0) continue;
            String key = part.substring(0, c).trim().toLowerCase(Locale.US);
            String val = part.substring(c + 1).trim();
            if (key.isEmpty() || val.isEmpty()) continue;
            val = val.replace("!important", "").trim();
            if (!key.isEmpty()) out.put(key, val);
        }
    }

    // ------------------------------------------------------------- каскад

    public Palette palette() {
        return p;
    }

    public Style baseStyle() {
        Style s = new Style();
        s.color = p.onSurface;
        s.fontSize = 16;
        s.lineHeight = 1.45f;
        return s;
    }

    public Style resolve(EngineDom.Node n, Style parent) {
        Style s = new Style();
        s.inherit(parent == null ? baseStyle() : parent);
        if (parent != null) s.color = parent.color;
        defaults(n, s);
        for (Rule r : rules) {
            if (r.matches(n)) apply(s, r.decl, false);
        }
        String inline = n.attr("style");
        if (inline != null && !inline.isEmpty()) {
            Map<String, String> m = new HashMap<>();
            parseDeclarations(m, inline);
            apply(s, m, true);
        }
        String href = n.attr("href");
        if (href != null && !href.isEmpty() && !href.startsWith("#")
                && !href.startsWith("javascript")) {
            s.link = url(href);
            if (!s.colorExplicit) {
                s.color = p.primary;
                s.colorExplicit = true;
            }
            s.underline = true;
        }
        if (s.hidden) return s;
        if (p.dark) {
            if (Palette.luminance(s.color) < 0.32f) s.color = p.onSurface;
            if (s.background != 0 && Palette.luminance(s.background) > 0.72f) {
                s.background = 0;
            }
        } else {
            if (Palette.luminance(s.color) > 0.82f) s.color = p.onSurface;
            if (s.background != 0 && Palette.luminance(s.background) < 0.16f) {
                s.background = Palette.alpha(p.onSurface, 0.06f);
            }
        }
        return s;
    }

    private void defaults(EngineDom.Node n, Style s) {
        String t = n.tag;
        if (t.equals("head") || t.equals("title") || t.equals("meta")
                || t.equals("link") || t.equals("style") || t.equals("script")
                || t.equals("base") || t.equals("template") || t.equals("noscript")) {
            s.hidden = true;
            return;
        }
        if (t.equals("body") || t.equals("html") || t.equals("document")) {
            s.block = true;
            s.marginTop = s.marginBottom = s.marginLeft = s.marginRight = 0;
        } else if (t.equals("h1")) {
            s.block = true;
            s.fontSize = s.fontSize * 1.9f;
            s.bold = true;
            s.marginTop = 18;
            s.marginBottom = 10;
            s.lineHeight = 1.25f;
        } else if (t.equals("h2")) {
            s.block = true;
            s.fontSize = s.fontSize * 1.55f;
            s.bold = true;
            s.marginTop = 16;
            s.marginBottom = 8;
            s.lineHeight = 1.28f;
        } else if (t.equals("h3")) {
            s.block = true;
            s.fontSize = s.fontSize * 1.3f;
            s.bold = true;
            s.marginTop = 14;
            s.marginBottom = 6;
        } else if (t.matches("h[4-6]")) {
            s.block = true;
            s.fontSize = s.fontSize * 1.1f;
            s.bold = true;
            s.marginTop = 12;
            s.marginBottom = 6;
        } else if (t.equals("p")) {
            s.block = true;
            s.marginTop = 4;
            s.marginBottom = 10;
        } else if (t.equals("div") || t.equals("section") || t.equals("article")
                || t.equals("header") || t.equals("footer") || t.equals("main")
                || t.equals("nav") || t.equals("aside") || t.equals("figure")
                || t.equals("figcaption") || t.equals("address") || t.equals("form")
                || t.equals("fieldset") || t.equals("details") || t.equals("summary")) {
            s.block = true;
        } else if (t.equals("ul") || t.equals("ol")) {
            s.block = true;
            s.marginTop = 6;
            s.marginBottom = 10;
            s.paddingLeft = 22;
            s.listType = t.equals("ol") ? 2 : 1;
        } else if (t.equals("li")) {
            s.block = true;
            s.marginTop = 3;
            s.marginBottom = 3;
        } else if (t.equals("blockquote")) {
            s.block = true;
            s.marginTop = 8;
            s.marginBottom = 8;
            s.marginLeft = 10;
            s.paddingLeft = 12;
            s.borderColor = p.outlineVariant;
            s.borderWidth = 3;
            s.color = p.onSurfaceVariant;
        } else if (t.equals("pre")) {
            s.block = true;
            s.family = 2;
            s.pre = true;
            s.fontSize = s.fontSize * 0.85f;
            s.background = Palette.alpha(p.onSurface, p.dark ? 0.10f : 0.06f);
            s.paddingTop = s.paddingBottom = 10;
            s.paddingLeft = s.paddingRight = 12;
            s.radius = 10;
            s.marginTop = 8;
            s.marginBottom = 10;
        } else if (t.equals("code") || t.equals("kbd") || t.equals("samp")
                || t.equals("tt")) {
            s.family = 2;
            s.fontSize = s.fontSize * 0.9f;
        } else if (t.equals("b") || t.equals("strong")) {
            s.bold = true;
        } else if (t.equals("i") || t.equals("em") || t.equals("cite")) {
            s.italic = true;
        } else if (t.equals("u") || t.equals("ins")) {
            s.underline = true;
        } else if (t.equals("s") || t.equals("del") || t.equals("strike")) {
            s.strike = true;
        } else if (t.equals("small")) {
            s.fontSize = s.fontSize * 0.85f;
        } else if (t.equals("big")) {
            s.fontSize = s.fontSize * 1.2f;
        } else if (t.equals("sub") || t.equals("sup")) {
            s.fontSize = s.fontSize * 0.75f;
        } else if (t.equals("mark")) {
            s.background = 0x66FFEB3B;
            s.inlineBg = true;
        } else if (t.equals("center")) {
            s.block = true;
            s.align = 1;
        } else if (t.equals("hr")) {
            s.block = true;
            s.marginTop = 12;
            s.marginBottom = 12;
        } else if (t.equals("table")) {
            s.block = true;
            s.marginTop = 8;
            s.marginBottom = 10;
        } else if (t.equals("tr")) {
            s.block = true;
            s.borderColor = Palette.alpha(p.onSurface, 0.15f);
            s.borderWidth = 1;
        } else if (t.equals("td") || t.equals("th")) {
            s.block = true;
            s.paddingLeft = 6;
            s.paddingRight = 6;
            s.paddingTop = 4;
            s.paddingBottom = 4;
            if (t.equals("th")) s.bold = true;
        } else if (t.equals("dt")) {
            s.block = true;
            s.bold = true;
            s.marginTop = 6;
        } else if (t.equals("dd")) {
            s.block = true;
            s.marginLeft = 18;
            s.marginBottom = 6;
        }
    }

    private void apply(Style s, Map<String, String> m, boolean inline) {
        for (Map.Entry<String, String> e : m.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            try {
                if (k.equals("color")) {
                    s.color = color(v, s.color);
                    s.colorExplicit = true;
                } else if (k.equals("background") || k.equals("background-color")) {
                    s.background = color(v, s.background);
                    s.inlineBg = inline;
                } else if (k.equals("font-size")) {
                    s.fontSize = fontSize(v, s.fontSize);
                } else if (k.equals("font-weight")) {
                    String lv = v.toLowerCase(Locale.US);
                    s.bold = lv.equals("bold") || lv.equals("bolder")
                            || (!lv.equals("normal") && !lv.equals("lighter")
                            && parseNum(lv, 400) >= 600);
                } else if (k.equals("font-style")) {
                    s.italic = v.toLowerCase(Locale.US).startsWith("italic")
                            || v.toLowerCase(Locale.US).startsWith("oblique");
                } else if (k.equals("text-decoration") || k.equals("text-decoration-line")) {
                    String lv = v.toLowerCase(Locale.US);
                    s.underline = lv.contains("underline");
                    s.strike = lv.contains("line-through");
                } else if (k.equals("text-align")) {
                    String lv = v.toLowerCase(Locale.US);
                    s.align = lv.equals("center") ? 1 : (lv.equals("right") || lv.equals("end")) ? 2 : 0;
                } else if (k.equals("margin")) {
                    float[] a = box(v, s.fontSize);
                    s.marginTop = a[0];
                    s.marginRight = a[1];
                    s.marginBottom = a[2];
                    s.marginLeft = a[3];
                } else if (k.equals("margin-top")) {
                    s.marginTop = len(v, s.fontSize);
                } else if (k.equals("margin-bottom")) {
                    s.marginBottom = len(v, s.fontSize);
                } else if (k.equals("margin-left")) {
                    s.marginLeft = len(v, s.fontSize);
                } else if (k.equals("margin-right")) {
                    s.marginRight = len(v, s.fontSize);
                } else if (k.equals("padding")) {
                    float[] a = box(v, s.fontSize);
                    s.paddingTop = a[0];
                    s.paddingRight = a[1];
                    s.paddingBottom = a[2];
                    s.paddingLeft = a[3];
                } else if (k.equals("padding-top")) {
                    s.paddingTop = len(v, s.fontSize);
                } else if (k.equals("padding-bottom")) {
                    s.paddingBottom = len(v, s.fontSize);
                } else if (k.equals("padding-left")) {
                    s.paddingLeft = len(v, s.fontSize);
                } else if (k.equals("padding-right")) {
                    s.paddingRight = len(v, s.fontSize);
                } else if (k.equals("border-radius")) {
                    s.radius = len(v, s.fontSize);
                } else if (k.equals("border") || k.equals("border-top")
                        || k.equals("border-bottom") || k.equals("border-left")
                        || k.equals("border-right") || k.equals("border-color")
                        || k.equals("border-width")) {
                    float w = 1;
                    int c = s.borderColor == 0 ? p.outlineVariant : s.borderColor;
                    for (String tok : v.split("\\s+")) {
                        String tl = tok.toLowerCase(Locale.US);
                        if (tl.equals("none") || tl.equals("hidden") || tl.equals("0")) {
                            w = 0;
                        } else if (tl.equals("solid") || tl.equals("dashed")
                                || tl.equals("dotted") || tl.equals("double")) {
                            // стиль не важен
                        } else {
                            float l = len(tok, s.fontSize);
                            if (l > 0 && !tok.startsWith("#")) w = Math.min(l, 4);
                            int cc = color(tok, 0);
                            if (cc != 0) c = cc;
                        }
                    }
                    s.borderWidth = w;
                    s.borderColor = c;
                } else if (k.equals("display")) {
                    String lv = v.toLowerCase(Locale.US);
                    if (lv.equals("none")) s.hidden = true;
                    else if (lv.equals("block") || lv.equals("flex")
                            || lv.equals("grid") || lv.equals("inline-block")
                            || lv.equals("table") || lv.equals("list-item")) {
                        s.block = true;
                    } else if (lv.equals("inline")) {
                        s.block = false;
                    }
                } else if (k.equals("visibility")) {
                    if (v.toLowerCase(Locale.US).equals("hidden")) s.hidden = true;
                } else if (k.equals("line-height")) {
                    String lv = v.trim();
                    if (lv.endsWith("px")) {
                        s.lineHeight = Math.max(1f, len(lv, s.fontSize) / Math.max(1, s.fontSize));
                    } else if (lv.endsWith("%")) {
                        s.lineHeight = Math.max(1f, parseNum(lv, 140) / 100f);
                    } else {
                        float n = parseNum(lv, 0);
                        if (n > 0.5f) s.lineHeight = n > 5 ? n / s.fontSize : n;
                    }
                } else if (k.equals("font-family")) {
                    String lv = v.toLowerCase(Locale.US);
                    if (lv.contains("mono") || lv.contains("courier")
                            || lv.contains("consolas") || lv.contains("menlo")) {
                        s.family = 2;
                    } else if (lv.contains("serif") && !lv.contains("sans-serif")) {
                        s.family = 1;
                    } else {
                        s.family = 0;
                    }
                } else if (k.equals("white-space")) {
                    String lv = v.toLowerCase(Locale.US);
                    s.pre = lv.startsWith("pre");
                } else if (k.equals("text-transform")) {
                    String lv = v.toLowerCase(Locale.US);
                    s.transform = lv.equals("uppercase") ? 1
                            : lv.equals("lowercase") ? 2
                            : lv.equals("capitalize") ? 3 : 0;
                } else if (k.equals("list-style") || k.equals("list-style-type")) {
                    String lv = v.toLowerCase(Locale.US);
                    if (lv.contains("none")) s.listType = 0;
                    else if (lv.contains("decimal") || lv.contains("number")) s.listType = 2;
                    else s.listType = 1;
                } else if (k.equals("width") || k.equals("max-width")) {
                    if (v.endsWith("px")) s.width = len(v, s.fontSize);
                } else if (k.equals("opacity")) {
                    float o = parseNum(v, 1);
                    if (o < 0.5f) s.color = Palette.alpha(s.color, Math.max(0.3f, o));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static float parseNum(String v, float fallback) {
        try {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                if (Character.isDigit(c) || c == '.' || c == '-' || c == '+') b.append(c);
                else break;
            }
            if (b.length() == 0) return fallback;
            return Float.parseFloat(b.toString());
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static float len(String v, float base) {
        if (v == null) return 0;
        String s = v.trim().toLowerCase(Locale.US);
        if (s.equals("auto") || s.equals("normal") || s.equals("inherit")
                || s.startsWith("calc") || s.startsWith("var")) return 0;
        if (s.endsWith("px") || s.endsWith("pt")) {
            float n = parseNum(s, 0);
            return s.endsWith("pt") ? n * 1.333f : n;
        }
        if (s.endsWith("em")) return parseNum(s, 0) * base;
        if (s.endsWith("rem")) return parseNum(s, 0) * 16;
        if (s.endsWith("%")) return parseNum(s, 0) * base / 100f;
        if (s.endsWith("vh") || s.endsWith("vw")) return parseNum(s, 0) * 6;
        return parseNum(s, 0);
    }

    private static float fontSize(String v, float base) {
        String s = v.trim().toLowerCase(Locale.US);
        if (s.equals("small") || s.equals("smaller")) return base * 0.85f;
        if (s.equals("large") || s.equals("larger")) return base * 1.2f;
        if (s.equals("x-large")) return base * 1.5f;
        if (s.equals("xx-large")) return base * 1.9f;
        if (s.equals("medium")) return 16;
        float n = len(s, base);
        if (n <= 0) return base;
        return Math.max(8, Math.min(64, n));
    }

    private static float[] box(String v, float base) {
        String[] parts = v.trim().split("\\s+");
        float[] out = new float[4];
        if (parts.length == 1) {
            float a = len(parts[0], base);
            out[0] = out[1] = out[2] = out[3] = a;
        } else if (parts.length == 2) {
            out[0] = out[2] = len(parts[0], base);
            out[1] = out[3] = len(parts[1], base);
        } else if (parts.length == 3) {
            out[0] = len(parts[0], base);
            out[1] = out[3] = len(parts[1], base);
            out[2] = len(parts[2], base);
        } else {
            out[0] = len(parts[0], base);
            out[1] = len(parts[1], base);
            out[2] = len(parts[2], base);
            out[3] = len(parts[3], base);
        }
        return out;
    }

    // ------------------------------------------------------------- цвета

    public static int color(String v, int fallback) {
        if (v == null) return fallback;
        String s = v.trim().toLowerCase(Locale.US);
        if (s.isEmpty() || s.equals("inherit") || s.equals("currentcolor")
                || s.equals("unset") || s.equals("initial") || s.equals("none")) {
            return fallback;
        }
        if (s.equals("transparent")) return 0;
        if (s.startsWith("url(") || s.startsWith("linear-gradient")
                || s.startsWith("radial-gradient") || s.startsWith("var(")) {
            return fallback;
        }
        if (s.startsWith("#")) {
            try {
                if (s.length() == 7) return 0xFF000000 | Integer.parseInt(s.substring(1), 16);
                if (s.length() == 4) {
                    String h = "" + s.charAt(1) + s.charAt(1) + s.charAt(2)
                            + s.charAt(2) + s.charAt(3) + s.charAt(3);
                    return 0xFF000000 | Integer.parseInt(h, 16);
                }
                if (s.length() == 9) {
                    int a = Integer.parseInt(s.substring(7, 9), 16);
                    return (a << 24) | Integer.parseInt(s.substring(1, 7), 16);
                }
            } catch (Throwable ignored) {
            }
            return fallback;
        }
        if (s.startsWith("rgb")) {
            int a = s.indexOf('('), b = s.indexOf(')');
            if (a > 0 && b > a) {
                String[] parts = s.substring(a + 1, b).split("[,/ ]+");
                try {
                    int r = (int) parseNum(parts[0], 0);
                    int g = (int) parseNum(parts[1], 0);
                    int bl = (int) parseNum(parts[2], 0);
                    int al = 255;
                    if (parts.length > 3) {
                        float f = parseNum(parts[3], 1);
                        al = (int) (f <= 1 ? f * 255 : f);
                    }
                    return (al << 24) | (r << 16) | (g << 8) | bl;
                } catch (Throwable ignored) {
                }
            }
            return fallback;
        }
        Integer named = NAMED.get(s);
        return named == null ? fallback : named;
    }

    /** Абсолютный адрес относительно базового URL страницы. */
    public String url(String href) {
        if (href.startsWith("http://") || href.startsWith("https://")
                || href.startsWith("file:") || href.startsWith("data:")
                || href.startsWith("mailto:") || href.startsWith("tel:")) return href;
        try {
            return new java.net.URL(new java.net.URL(baseUrl), href).toString();
        } catch (Throwable t) {
            return href;
        }
    }

    private static final Map<String, Integer> NAMED = new HashMap<>();

    static {
        NAMED.put("black", 0xFF000000);
        NAMED.put("white", 0xFFFFFFFF);
        NAMED.put("red", 0xFFF44336);
        NAMED.put("green", 0xFF4CAF50);
        NAMED.put("blue", 0xFF2196F3);
        NAMED.put("gray", 0xFF808080);
        NAMED.put("grey", 0xFF808080);
        NAMED.put("silver", 0xFFC0C0C0);
        NAMED.put("yellow", 0xFFFFEB3B);
        NAMED.put("orange", 0xFFFF9800);
        NAMED.put("purple", 0xFF9C27B0);
        NAMED.put("pink", 0xFFE91E63);
        NAMED.put("brown", 0xFF795548);
        NAMED.put("navy", 0xFF001F3F);
        NAMED.put("teal", 0xFF009688);
        NAMED.put("olive", 0xFF808000);
        NAMED.put("lime", 0xFFCDDC39);
        NAMED.put("cyan", 0xFF00BCD4);
        NAMED.put("magenta", 0xFFE91E63);
        NAMED.put("maroon", 0xFF800000);
        NAMED.put("darkgray", 0xFF444444);
        NAMED.put("darkgrey", 0xFF444444);
        NAMED.put("lightgray", 0xFFDDDDDD);
        NAMED.put("lightgrey", 0xFFDDDDDD);
    }
}
