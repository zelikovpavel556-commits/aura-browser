package com.zerkinl.aura;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Меню браузера: быстрые действия плитками и список опций. */
public class MenuSheet extends Sheet {

    public static final int NEW_TAB = 1;
    public static final int BOOKMARKS = 2;
    public static final int HISTORY = 3;
    public static final int DOWNLOADS = 4;
    public static final int FIND = 5;
    public static final int DESKTOP = 6;
    public static final int SHARE = 7;
    public static final int BOOKMARK_THIS = 8;
    public static final int SETTINGS = 9;
    public static final int COPY = 10;
    public static final int OPEN_FILE = 11;
    public static final int PATCHES = 12;
    public static final int SITE = 13;
    public static final int ENGINE = 16;
    public static final int SAVE_TEXT = 14;
    public static final int SAVE_MHTML = 15;
    public static final int TRANSLATE = 17;

    public interface Listener {
        void onAction(int action);
    }

    private final Listener listener;
    private LinearLayout body;

    public MenuSheet(Context c, Palette p, Listener l) {
        super(c, p);
        listener = l;
        setVisibility(GONE);
    }

    public void show(boolean isFavorite, boolean hasPage, boolean desktop) {
        card.removeAllViews();
        addHandle();

        body = new LinearLayout(getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(U.dp(14), U.dp(6), U.dp(14), U.navInset + U.dp(16));

        // быстрые действия
        body.addView(sectionLabel("Быстро"));
        LinearLayout quick = U.row(getContext());
        quick.addView(quickTile(Icon.PLUS, "Новая\nвкладка", p.primaryContainer,
                p.onPrimaryContainer, NEW_TAB), cell());
        quick.addView(quickTile(Icon.STAR, "Закладки", p.secondaryContainer,
                p.onSecondaryContainer, BOOKMARKS), cell());
        quick.addView(quickTile(Icon.HISTORY, "История", p.tertiaryContainer,
                p.onTertiaryContainer, HISTORY), cell());
        quick.addView(quickTile(Icon.DOWNLOAD, "Загрузки", p.cHighest,
                p.onSurface, DOWNLOADS), cell());
        body.addView(quick);

        body.addView(sectionLabel("Страница"));
        addItem(body, row(Icon.SEARCH, "Найти на странице", null, FIND), hasPage);
        addItem(body, row(Icon.DESKTOP, desktop ? "Мобильная версия" : "Версия для компьютера",
                null, DESKTOP), hasPage);
        addItem(body, row(isFavorite ? Icon.STAR_ON : Icon.STAR,
                isFavorite ? "Убрать из закладок" : "В закладки", null, BOOKMARK_THIS), hasPage);
        addItem(body, row(Icon.SHARE, "Поделиться", null, SHARE), hasPage);
        addItem(body, row(Icon.COPY, "Скопировать ссылку", null, COPY), hasPage);
        addItem(body, row(Icon.GLOBE, "Перевести страницу", null, TRANSLATE), hasPage);

        body.addView(sectionLabel("Сохранить"));
        addItem(body, row(Icon.PENCIL, "Сохранить статью", null, SAVE_TEXT), hasPage);
        addItem(body, row(Icon.DOWNLOAD, "Сохранить страницу (HTML)", null, SAVE_MHTML), hasPage);

        body.addView(sectionLabel("Браузер"));
        body.addView(row(Icon.OPEN, "Открыть HTML-файл", null, OPEN_FILE));
        addItem(body, row(Icon.TUNE, "Настройки сайта", null, SITE), hasPage);
        body.addView(row(Icon.SHIELD, "Улучшения", null, PATCHES));
        body.addView(row(Icon.TUNE, "Настройки", null, SETTINGS));

        final ScrollView sc = new ScrollView(getContext());
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(body);
        card.addView(sc, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams clp = (LinearLayout.LayoutParams) sc.getLayoutParams();
        clp.bottomMargin = 0;

        // WRAP_CONTENT у ScrollView означает «во всю высоту содержимого»:
        // меню выше экрана уезжало за верх и не прокручивалось. Меряем и
        // ограничиваем высоту экраном.
        final LinearLayout measured = body;
        sc.post(new Runnable() {
            @Override
            public void run() {
                int max = getResources().getDisplayMetrics().heightPixels
                        - U.statusInset - U.dp(92);
                if (max < U.dp(200)) return;
                int want = measured.getHeight();
                if (want <= max) return;
                LinearLayout.LayoutParams lp =
                        (LinearLayout.LayoutParams) sc.getLayoutParams();
                lp.height = max;
                sc.setLayoutParams(lp);
            }
        });

        super.show();
    }

    private void addItem(LinearLayout body, View v, boolean enabled) {
        body.addView(enabled ? v : dim(v));
    }

    private View dim(View v) {
        v.setAlpha(0.45f);
        v.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View view) {
                if (getContext() instanceof MainActivity) {
                    ((MainActivity) getContext()).toast("Откройте сайт, чтобы использовать это");
                }
            }
        });
        return v;
    }

    private TextView sectionLabel(String text) {
        TextView v = U.text(getContext(), text.toUpperCase(java.util.Locale.US),
                11.5f, p.onSurfaceVariant, true);
        v.setLetterSpacing(0.08f);
        v.setPadding(U.dp(12), U.dp(10), U.dp(12), U.dp(2));
        return v;
    }

    private LinearLayout.LayoutParams cell() {
        return new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
    }

    private View quickTile(int icon, String label, int bg, int fg, final int action) {
        Context c = getContext();
        LinearLayout box = U.col(c);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, U.dp(10), 0, U.dp(10));

        FrameLayout circle = new FrameLayout(c);
        circle.setBackground(U.round(bg, 24));
        circle.setLayoutParams(new LinearLayout.LayoutParams(U.dp(48), U.dp(48)));
        Icon ic = new Icon(c).type(icon).color(fg);
        circle.addView(ic, new FrameLayout.LayoutParams(U.dp(23), U.dp(23), Gravity.CENTER));
        box.addView(circle);

        TextView tv = U.text(c, label, 12, p.onSurface, true);
        tv.setGravity(Gravity.CENTER);
        tv.setLineSpacing(U.dpf(1), 1f);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.topMargin = U.dp(8);
        box.addView(tv, tlp);

        U.bg(box, U.round(0, 20), Palette.alpha(p.onSurface, 0.07f), 20);
        Fx.press(box);
        box.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                fire(action);
            }
        });
        return box;
    }

    private View row(int icon, String label, String trailing, final int action) {
        Context c = getContext();
        LinearLayout r = U.row(c);
        r.setPadding(U.dp(12), U.dp(13), U.dp(12), U.dp(13));
        Icon ic = new Icon(c).type(icon).color(p.onSurfaceVariant);
        r.addView(ic, new LinearLayout.LayoutParams(U.dp(22), U.dp(22)));
        TextView tv = U.text(c, label, 15, p.onSurface);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.leftMargin = U.dp(16);
        r.addView(tv, tlp);
        if (trailing != null) {
            TextView tr = U.text(c, trailing, 12, p.onSurfaceVariant, true);
            LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                    0, LayoutParams.WRAP_CONTENT, 1f);
            tr.setGravity(Gravity.END);
            r.addView(tr, trlp);
        }
        U.bg(r, U.round(0, 22), Palette.alpha(p.onSurface, 0.08f), 22);
        Fx.press(r);
        r.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                fire(action);
            }
        });
        return r;
    }

    private void fire(final int action) {
        close();
        postDelayed(new Runnable() {
            @Override
            public void run() {
                listener.onAction(action);
            }
        }, 120);
    }
}
