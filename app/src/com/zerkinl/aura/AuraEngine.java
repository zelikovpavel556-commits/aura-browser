package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.QuoteSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.URLSpan;
import android.text.style.UnderlineSpan;

import java.net.URL;
import java.util.Locale;

/**
 * Собственный лёгкий движок разметки Ауры.
 * Парсит HTML, строит стилизованный поток и отдаёт его на отрисовку.
 * Не использует системный WebView.
 */
public final class AuraEngine {

    private AuraEngine() {
    }

    private static final class State {
        boolean bold;
        boolean italic;
        boolean strike;
        boolean underline;
        boolean quote;
        String link;
        int size = 16;
        int color;
    }

    public static Spanned render(Context c, String html, String baseUrl, Palette p) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        State[] stack = new State[64];
        int depth = 0;
        stack[0] = new State();
        stack[0].color = p.onSurface;

        String s = html == null ? "" : html;
        int i = 0;
        int n = s.length();
        boolean skip = false;
        while (i < n) {
            int lt = s.indexOf('<', i);
            if (lt < 0) {
                appendText(out, s.substring(i), stack[depth], p);
                break;
            }
            if (lt > i) appendText(out, s.substring(i, lt), stack[depth], p);
            int gt = s.indexOf('>', lt + 1);
            if (gt < 0) break;
            String tag = s.substring(lt + 1, gt).trim();
            i = gt + 1;
            if (tag.startsWith("!") || tag.startsWith("?")) continue;

            boolean closing = tag.startsWith("/");
            String name = (closing ? tag.substring(1) : tag).trim().split("[\\s/>]")[0]
                    .toLowerCase(Locale.US);
            if (name.equals("script") || name.equals("style") || name.equals("head")) {
                skip = !closing;
                continue;
            }
            if (skip) continue;
            if (closing) {
                if (depth > 0) depth--;
                continue;
            }
            if (name.equals("br") || name.equals("hr")) {
                out.append('\n');
                continue;
            }
            if (name.equals("img")) {
                String alt = attr(tag, "alt");
                if (alt != null && !alt.isEmpty()) {
                    out.append("▧ ").append(alt).append('\n');
                }
                continue;
            }
            if (isBlock(name)) out.append('\n');

            State st = new State();
            State parent = stack[depth];
            st.bold = parent.bold;
            st.italic = parent.italic;
            st.strike = parent.strike;
            st.underline = parent.underline;
            st.quote = parent.quote;
            st.link = parent.link;
            st.size = parent.size;
            st.color = parent.color;

            String href = attr(tag, "href");
            if (href != null && !href.isEmpty()) {
                st.link = resolve(baseUrl, href);
                st.color = p.primary;
                st.underline = true;
            }
            if (name.equals("b") || name.equals("strong") || name.matches("h[1-6]")) {
                st.bold = true;
            }
            if (name.equals("i") || name.equals("em")) st.italic = true;
            if (name.equals("s") || name.equals("del")) st.strike = true;
            if (name.equals("blockquote")) st.quote = true;
            if (name.equals("h1")) st.size = 28;
            else if (name.equals("h2")) st.size = 24;
            else if (name.equals("h3")) st.size = 20;
            else if (name.matches("h[4-6]")) st.size = 17;
            else if (name.equals("small")) st.size = 13;
            else if (name.equals("p") || name.equals("li") || name.equals("div")) st.size = 16;

            if (depth < stack.length - 1) stack[++depth] = st;
        }
        return out;
    }

    private static boolean isBlock(String name) {
        return name.equals("p") || name.equals("div") || name.equals("li")
                || name.equals("ul") || name.equals("ol") || name.matches("h[1-6]")
                || name.equals("blockquote") || name.equals("section")
                || name.equals("article") || name.equals("tr") || name.equals("table");
    }

    private static void appendText(SpannableStringBuilder out, String raw, State st, Palette p) {
        if (raw == null || raw.isEmpty()) return;
        String text = android.text.Html.fromHtml(raw).toString();
        if (text.trim().isEmpty()) return;
        int start = out.length();
        out.append(text);
        int end = out.length();
        if (st.size != 16) out.setSpan(new AbsoluteSizeSpan(st.size, true), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (st.bold) out.setSpan(new StyleSpan(Typeface.BOLD), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (st.italic) out.setSpan(new StyleSpan(Typeface.ITALIC), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (st.strike) out.setSpan(new StrikethroughSpan(), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (st.underline) out.setSpan(new UnderlineSpan(), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new ForegroundColorSpan(st.color), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (st.link != null) {
            out.setSpan(new URLSpan(st.link), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (st.quote) {
            out.setSpan(new QuoteSpan(p.primary), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new BackgroundColorSpan(Palette.alpha(p.primary, 0.06f)),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private static String attr(String tag, String key) {
        String low = tag.toLowerCase(Locale.US);
        int p = low.indexOf(key + "=");
        if (p < 0) return null;
        int q = p + key.length() + 1;
        if (q >= tag.length()) return null;
        char ch = tag.charAt(q);
        if (ch == '"' || ch == '\'') {
            int e = tag.indexOf(ch, q + 1);
            return e > q ? tag.substring(q + 1, e) : null;
        }
        int e = q;
        while (e < tag.length() && !Character.isWhitespace(tag.charAt(e)) && tag.charAt(e) != '/') e++;
        return tag.substring(q, e);
    }

    private static String resolve(String base, String href) {
        if (href.startsWith("http://") || href.startsWith("https://")
                || href.startsWith("file:") || href.startsWith("data:")) return href;
        try {
            return new URL(new URL(base), href).toString();
        } catch (Throwable t) {
            return href;
        }
    }
}
