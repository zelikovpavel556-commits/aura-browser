package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;

/** Новая вкладка: приветствие, поиск, плитки и недавние. */
public class HomeView extends ScrollView {

    public interface Listener {
        void onSearch(String query);

        void onOpen(String url);
    }

    private final Palette p;
    private final Listener listener;
    private final boolean fresh;
    private final LinearLayout body;
    private EditText search;
    private LinearLayout tiles;
    private LinearLayout recentRow;
    private View recentSection;

    public HomeView(Context c, Palette p, Listener l) {
        this(c, p, l, false);
    }

    public HomeView(Context c, Palette p, Listener l, boolean fresh) {
        super(c);
        this.p = p;
        this.listener = l;
        this.fresh = fresh;

        setFillViewport(true);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);

        Drawable homeBg = Theme.bg("home", 0, p);
        if (homeBg != null) setBackground(homeBg);

        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        build();
    }

    private void build() {
        Context c = getContext();
        int pad = U.dp(fresh ? 24 : 20);

        // приветствие
        LinearLayout head = U.col(c);
        head.setPadding(pad, U.dp(6), pad, 0);

        TextView hello = U.text(c, greeting(), fresh ? 15 : 13, p.primary, true);
        hello.setLetterSpacing(fresh ? 0.14f : 0.08f);
        hello.setText(hello.getText().toString().toUpperCase());
        head.addView(hello);

        TextView title = U.bold(c, fresh ? "Привет. Куда отправляемся?" : "Куда пойдём?",
                fresh ? 39 : 33, p.onSurface);
        title.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.topMargin = U.dp(6);
        head.addView(title, tlp);
        body.addView(head, U.fill());

        // поиск
        FrameLayout pill = new FrameLayout(c);
        pill.setBackground(U.round(fresh ? Palette.alpha(p.primary, 0.14f) : p.cHigh,
                fresh ? 34 : 29));
        pill.setElevation(U.elev(2));

        Icon ic = new Icon(c).type(Icon.SEARCH).color(p.onSurfaceVariant);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(U.dp(20), U.dp(20),
                Gravity.START | Gravity.CENTER_VERTICAL);
        ilp.leftMargin = U.dp(18);
        pill.addView(ic, ilp);

        search = new EditText(c);
        search.setBackground(null);
        search.setHint("Поиск в интернете");
        search.setHintTextColor(Palette.alpha(p.onSurfaceVariant, 0.85f));
        search.setTextColor(p.onSurface);
        search.setTextSize(fresh ? 17.5f : 15.5f);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(0, 0, 0, 0);
        search.setIncludeFontPadding(false);
        search.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        slp.leftMargin = U.dp(48);
        slp.rightMargin = U.dp(56);
        pill.addView(search, slp);

        FrameLayout go = new FrameLayout(c);
        go.setBackground(U.round(p.primary, fresh ? 26 : 22));
        Icon gicon = new Icon(c).type(Icon.FORWARD).color(p.onPrimary).stroke(2.1f);
        go.addView(gicon, new FrameLayout.LayoutParams(U.dp(18), U.dp(18), Gravity.CENTER));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                U.dp(fresh ? 48 : 40), U.dp(fresh ? 48 : 40),
                Gravity.END | Gravity.CENTER_VERTICAL);
        glp.rightMargin = U.dp(9);
        pill.addView(go, glp);
        Fx.press(go);
        go.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                submitSearch();
            }
        });
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || (e != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                    submitSearch();
                    return true;
                }
                return false;
            }
        });

        LinearLayout.LayoutParams plp = U.fill();
        plp.setMargins(pad, U.dp(fresh ? 30 : 22), pad, 0);
        plp.height = U.dp(fresh ? 70 : 58);
        body.addView(pill, plp);

        // быстрый доступ
        TextView quick = U.text(c, fresh ? "ЧАСТО ИСПОЛЬЗУЕМОЕ" : "Быстрый доступ",
                fresh ? 12 : 13, p.onSurfaceVariant, true);
        LinearLayout.LayoutParams qlp = U.wrap();
        qlp.setMargins(pad, U.dp(28), pad, 0);
        body.addView(quick, qlp);

        tiles = U.col(c);
        LinearLayout.LayoutParams tlp2 = U.fill();
        tlp2.setMargins(pad - U.dp(4), U.dp(12), pad - U.dp(4), 0);
        body.addView(tiles, tlp2);

        // недавние
        LinearLayout recent = U.col(c);
        recentSection = recent;
        TextView rt = U.text(c, "Недавние", 13, p.onSurfaceVariant, true);
        LinearLayout.LayoutParams rlp = U.wrap();
        rlp.setMargins(pad, U.dp(26), pad, 0);
        recent.addView(rt, rlp);

        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setOverScrollMode(OVER_SCROLL_NEVER);
        hs.setPadding(pad, U.dp(12), pad, 0);
        recentRow = U.row(c);
        hs.addView(recentRow, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        recent.addView(hs, U.fill());
        body.addView(recent, U.fill());

        View tail = new View(c);
        LinearLayout.LayoutParams tailLp = new LinearLayout.LayoutParams(1, U.dp(120));
        body.addView(tail, tailLp);

        refresh();
    }

    public View view() {
        return this;
    }

    public void refresh() {
        Context c = getContext();
        tiles.removeAllViews();

        List<Store.Item> top = Store.topSites(c);
        List<Store.Item> defaults = new java.util.ArrayList<>();
        defaults.add(new Store.Item("https://www.google.com", "Google", 0));
        defaults.add(new Store.Item("https://youtube.com", "YouTube", 0));
        defaults.add(new Store.Item("https://ru.wikipedia.org", "Википедия", 0));
        defaults.add(new Store.Item("https://vk.com", "ВКонтакте", 0));
        defaults.add(new Store.Item("https://t.me", "Telegram", 0));
        defaults.add(new Store.Item("https://github.com", "GitHub", 0));
        defaults.add(new Store.Item("https://yandex.ru", "Яндекс", 0));
        defaults.add(new Store.Item("https://www.tiktok.com", "TikTok", 0));

        List<Store.Item> merged = new java.util.ArrayList<>();
        java.util.HashSet<String> used = new java.util.HashSet<>();
        for (Store.Item i : top) {
            String h = Store.host(i.url);
            if (h.isEmpty() || used.contains(h)) continue;
            used.add(h);
            merged.add(i);
        }
        for (Store.Item d : defaults) {
            if (merged.size() >= 8) break;
            String h = Store.host(d.url);
            if (used.contains(h)) continue;
            used.add(h);
            merged.add(d);
        }
        top = merged;

        int count = Math.min(8, top.size());
        for (int row = 0; row < 2; row++) {
            LinearLayout line = U.row(c);
            for (int col = 0; col < 4; col++) {
                int i = row * 4 + col;
                View tile = (i < count && !top.get(i).url.isEmpty()) ? tile(top.get(i), i) : new View(c);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
                line.addView(tile, lp);
            }
            LinearLayout.LayoutParams llp = U.fill();
            if (row > 0) llp.topMargin = U.dp(16);
            tiles.addView(line, llp);
        }

        List<Store.Item> hist = Store.history(c);
        recentRow.removeAllViews();
        boolean any = false;
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (Store.Item it : hist) {
            String host = Store.host(it.url);
            if (host.isEmpty() || seen.contains(host)) continue;
            seen.add(host);
            any = true;
            recentRow.addView(chip(it), chipLp());
            if (seen.size() >= 8) break;
        }
        recentSection.setVisibility(any ? VISIBLE : GONE);
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = U.wrap();
        lp.rightMargin = U.dp(8);
        return lp;
    }

    private View chip(final Store.Item it) {
        Context c = getContext();
        LinearLayout chip = U.row(c);
        chip.setBackground(U.round(p.cHigh, 18));
        chip.setPadding(U.dp(12), U.dp(9), U.dp(14), U.dp(9));
        Icon ic = new Icon(c).type(Icon.GLOBE).color(p.primary);
        ic.setLayoutParams(new LinearLayout.LayoutParams(U.dp(15), U.dp(15)));
        chip.addView(ic);
        TextView tv = U.text(c, shortHost(it.url), 13, p.onSurface, true);
        LinearLayout.LayoutParams lp = U.wrap();
        lp.leftMargin = U.dp(7);
        chip.addView(tv, lp);
        U.bg(chip, U.round(p.cHigh, 18), Palette.alpha(p.onSurface, 0.08f), 18);
        Fx.press(chip);
        chip.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onOpen(it.url);
            }
        });
        return chip;
    }

    private View tile(final Store.Item it, final int index) {
        Context c = getContext();
        LinearLayout box = U.col(c);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout circle = new FrameLayout(c);
        int bg, fg;
        switch (index % 4) {
            case 0:
                bg = p.primaryContainer;
                fg = p.onPrimaryContainer;
                break;
            case 1:
                bg = p.secondaryContainer;
                fg = p.onSecondaryContainer;
                break;
            case 2:
                bg = p.tertiaryContainer;
                fg = p.onTertiaryContainer;
                break;
            default:
                bg = p.cHighest;
                fg = p.onSurface;
                break;
        }
        circle.setBackground(U.round(bg, 28));
        circle.setLayoutParams(new LinearLayout.LayoutParams(U.dp(56), U.dp(56)));

        Drawable tileImg = Theme.bg("tile", 28, p);
        if (tileImg != null) circle.setBackground(tileImg);

        String letter = letterOf(it);
        TextView tv = U.bold(c, letter, 21, fg);
        tv.setGravity(Gravity.CENTER);
        if (tileImg != null) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setShadowLayer(U.dpf(4), 0, U.dpf(1), 0xCC000000);
        }
        circle.addView(tv, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        Fx.press(circle);
        circle.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onOpen(it.url);
            }
        });
        box.addView(circle);

        TextView label = U.text(c, shortLabel(it), 11.5f, p.onSurfaceVariant, true);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams llp = U.wrap();
        llp.topMargin = U.dp(7);
        llp.leftMargin = U.dp(2);
        llp.rightMargin = U.dp(2);
        box.addView(label, llp);
        return box;
    }

    private String letterOf(Store.Item it) {
        String h = Store.host(it.url);
        if (h.isEmpty() && it.title != null) h = it.title;
        if (h.isEmpty()) return "?";
        return h.substring(0, 1).toUpperCase();
    }

    private String shortHost(String url) {
        String h = Store.host(url);
        if (h.isEmpty()) return "Сайт";
        if (h.startsWith("m.")) h = h.substring(2);
        return h;
    }

    private String shortLabel(Store.Item it) {
        if (it.time == 0 && it.title != null && !it.title.isEmpty()) return it.title;
        String h = Store.host(it.url);
        if (h.startsWith("m.")) h = h.substring(2);
        int dot = h.indexOf('.');
        if (dot > 0) h = h.substring(0, dot);
        if (h.length() > 1) h = Character.toUpperCase(h.charAt(0)) + h.substring(1);
        return h;
    }

    private void submitSearch() {
        String q = search.getText().toString().trim();
        if (q.isEmpty()) return;
        InputMethodManager imm = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.setText("");
        search.clearFocus();
        listener.onSearch(q);
    }

    private String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 5 && h < 12) return "Доброе утро";
        if (h >= 12 && h < 18) return "Добрый день";
        if (h >= 18 && h < 23) return "Добрый вечер";
        return "Доброй ночи";
    }

    public void clearFocusAndKeyboard() {
        search.clearFocus();
    }

    private View iconView(int type, int color, int size, int boxSize) {
        FrameLayout f = new FrameLayout(getContext());
        Icon i = new Icon(getContext()).type(type).color(color);
        f.addView(i, new FrameLayout.LayoutParams(U.dp(size), U.dp(size), Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(U.dp(boxSize), U.dp(boxSize)));
        return f;
    }
}
