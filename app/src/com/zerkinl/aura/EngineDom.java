package com.zerkinl.aura;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** DOM-дерево и парсер HTML для движка Ауры. */
public final class EngineDom {

    public static final class Node {
        public String tag = "";
        public String text = "";
        public final Map<String, String> attrs = new HashMap<>();
        public Node parent;
        public final List<Node> children = new ArrayList<>();
        public boolean pre;

        public boolean isText() {
            return tag.isEmpty();
        }

        public String attr(String key) {
            return attrs.get(key);
        }
    }

    private static final String[] VOID = {
            "br", "hr", "img", "input", "meta", "link", "area", "base",
            "col", "embed", "source", "track", "wbr", "param"
    };

    private static final String[] BLOCK = {
            "address", "article", "aside", "blockquote", "body", "center",
            "dd", "details", "dialog", "dir", "div", "dl", "dt", "fieldset",
            "figcaption", "figure", "footer", "form", "h1", "h2", "h3", "h4",
            "h5", "h6", "header", "hgroup", "hr", "html", "li", "main", "menu",
            "nav", "ol", "p", "pre", "section", "summary", "table", "tbody",
            "thead", "tfoot", "tr", "td", "th", "ul", "caption"
    };

    private EngineDom() {
    }

    public static Node parse(String html) {
        Node root = new Node();
        root.tag = "document";
        List<Node> stack = new ArrayList<>();
        stack.add(root);
        String s = html == null ? "" : html;
        int i = 0;
        int n = s.length();
        while (i < n) {
            int lt = s.indexOf('<', i);
            if (lt < 0) {
                addText(stack, s.substring(i));
                break;
            }
            if (lt > i) addText(stack, s.substring(i, lt));
            if (lt + 1 >= n) break;
            if (s.startsWith("<!--", lt)) {
                int e = s.indexOf("-->", lt + 4);
                i = e < 0 ? n : e + 3;
                continue;
            }
            if (s.startsWith("<!", lt) || s.startsWith("<?", lt)) {
                int e = s.indexOf('>', lt + 2);
                i = e < 0 ? n : e + 1;
                continue;
            }
            int gt = findEnd(s, lt + 1);
            if (gt < 0) gt = n - 1;
            String inside = s.substring(lt + 1, gt).trim();
            i = gt + 1;

            boolean closing = inside.startsWith("/");
            String raw = closing ? inside.substring(1).trim() : inside;
            String name = raw.split("[\\s/>]", 2)[0].toLowerCase(Locale.US);
            if (name.isEmpty()) continue;

            if (name.equals("script")) {
                int e = indexOfIgnoreCase(s, "</script", i);
                i = e < 0 ? n : endOf(s, e);
                continue;
            }
            if (closing) {
                for (int k = stack.size() - 1; k > 0; k--) {
                    if (stack.get(k).tag.equals(name)) {
                        while (stack.size() > k) stack.remove(stack.size() - 1);
                        break;
                    }
                }
                continue;
            }

            if (name.equals("style")) {
                Node node = new Node();
                node.tag = name;
                node.parent = stack.get(stack.size() - 1);
                node.parent.children.add(node);
                int e = indexOfIgnoreCase(s, "</style", i);
                node.text = e < 0 ? s.substring(i) : s.substring(i, e);
                i = e < 0 ? n : endOf(s, e);
                continue;
            }

            // Неявное закрытие тегов, как это делает браузер.
            if (isBlockName(name)) closeIfOpen(stack, "p");
            if (name.equals("li")) closeIfOpen(stack, "li");
            if (name.equals("td") || name.equals("th")) {
                closeIfOpen(stack, "td");
                closeIfOpen(stack, "th");
            }
            if (name.equals("tr")) {
                closeIfOpen(stack, "td");
                closeIfOpen(stack, "th");
                closeIfOpen(stack, "tr");
            }
            if (name.equals("option")) closeIfOpen(stack, "option");

            Node node = new Node();
            node.tag = name;
            parseAttrs(node, raw.substring(name.length()));
            Node parent = stack.get(stack.size() - 1);
            node.parent = parent;
            parent.children.add(node);
            if (!isVoid(name)) stack.add(node);
        }
        return root;
    }

    private static void closeIfOpen(List<Node> stack, String tag) {
        for (int k = stack.size() - 1; k > 0; k--) {
            if (stack.get(k).tag.equals(tag)) {
                while (stack.size() > k) stack.remove(stack.size() - 1);
                return;
            }
        }
    }

    private static boolean isBlockName(String name) {
        for (String b : BLOCK) if (b.equals(name)) return true;
        return false;
    }

    private static int indexOfIgnoreCase(String s, String what, int from) {
        int n = s.length();
        int m = what.length();
        for (int i = from; i + m <= n; i++) {
            if (s.regionMatches(true, i, what, 0, m)) return i;
        }
        return -1;
    }

    private static int findEnd(String s, int from) {
        char quote = 0;
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i;
            }
        }
        return -1;
    }

    private static int endOf(String s, int from) {
        int e = s.indexOf('>', from);
        return e < 0 ? s.length() : e + 1;
    }

    private static void parseAttrs(Node node, String raw) {
        int i = 0;
        while (i < raw.length()) {
            while (i < raw.length() && (Character.isWhitespace(raw.charAt(i))
                    || raw.charAt(i) == '/')) i++;
            int eq = i;
            while (eq < raw.length() && raw.charAt(eq) != '='
                    && !Character.isWhitespace(raw.charAt(eq))) eq++;
            if (eq >= raw.length()) break;
            String key = raw.substring(i, eq).toLowerCase(Locale.US);
            i = eq + 1;
            while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
            if (i >= raw.length()) break;
            char q = raw.charAt(i);
            String value;
            if (q == '"' || q == '\'') {
                int e = raw.indexOf(q, i + 1);
                if (e < 0) break;
                value = raw.substring(i + 1, e);
                i = e + 1;
            } else {
                int e = i;
                while (e < raw.length()
                        && !Character.isWhitespace(raw.charAt(e))) e++;
                value = raw.substring(i, e);
                i = e;
            }
            if (!key.isEmpty()) node.attrs.put(key, decode(value));
        }
    }

    private static void addText(List<Node> stack, String raw) {
        if (raw == null || raw.isEmpty()) return;
        String text = decode(raw);
        if (text.isEmpty()) return;
        Node n = new Node();
        n.text = text;
        n.parent = stack.get(stack.size() - 1);
        for (int k = stack.size() - 1; k >= 0; k--) {
            if (stack.get(k).tag.equals("pre")) {
                n.pre = true;
                break;
            }
        }
        n.parent.children.add(n);
    }

    /** Раскодировать сущности, не теряя пробелы и переводы строк. */
    public static String decode(String raw) {
        if (raw.indexOf('&') < 0) return raw;
        StringBuilder out = new StringBuilder(raw.length());
        int i = 0;
        while (i < raw.length()) {
            char c = raw.charAt(i);
            if (c != '&') {
                out.append(c);
                i++;
                continue;
            }
            int semi = raw.indexOf(';', i + 1);
            if (semi < 0 || semi - i > 12) {
                out.append(c);
                i++;
                continue;
            }
            String ent = raw.substring(i + 1, semi);
            String rep = entity(ent);
            if (rep == null) {
                out.append(c);
                i++;
            } else {
                out.append(rep);
                i = semi + 1;
            }
        }
        return out.toString();
    }

    private static String entity(String ent) {
        if (ent.isEmpty()) return null;
        if (ent.charAt(0) == '#') {
            try {
                int code;
                if (ent.length() > 1 && (ent.charAt(1) == 'x' || ent.charAt(1) == 'X')) {
                    code = Integer.parseInt(ent.substring(2), 16);
                } else {
                    code = Integer.parseInt(ent.substring(1));
                }
                if (code <= 0) return null;
                return new String(Character.toChars(code));
            } catch (Throwable t) {
                return null;
            }
        }
        String e = ent.toLowerCase(Locale.US);
        if (e.equals("amp")) return "&";
        if (e.equals("lt")) return "<";
        if (e.equals("gt")) return ">";
        if (e.equals("quot")) return "\"";
        if (e.equals("apos")) return "'";
        if (e.equals("nbsp")) return "\u00A0";
        if (e.equals("ensp")) return " ";
        if (e.equals("emsp")) return " ";
        if (e.equals("thinsp")) return " ";
        if (e.equals("shy")) return "";
        if (e.equals("mdash")) return "—";
        if (e.equals("ndash")) return "–";
        if (e.equals("hellip")) return "…";
        if (e.equals("laquo")) return "«";
        if (e.equals("raquo")) return "»";
        if (e.equals("lsquo")) return "‘";
        if (e.equals("rsquo")) return "’";
        if (e.equals("ldquo")) return "“";
        if (e.equals("rdquo")) return "”";
        if (e.equals("copy")) return "©";
        if (e.equals("reg")) return "®";
        if (e.equals("trade")) return "™";
        if (e.equals("deg")) return "°";
        if (e.equals("plusmn")) return "±";
        if (e.equals("times")) return "×";
        if (e.equals("divide")) return "÷";
        if (e.equals("bull")) return "•";
        if (e.equals("middot")) return "·";
        if (e.equals("euro")) return "€";
        if (e.equals("pound")) return "£";
        if (e.equals("yen")) return "¥";
        if (e.equals("rarr")) return "→";
        if (e.equals("larr")) return "←";
        if (e.equals("uarr")) return "↑";
        if (e.equals("darr")) return "↓";
        return null;
    }

    private static boolean isVoid(String name) {
        for (String v : VOID) if (v.equals(name)) return true;
        return false;
    }
}
