package com.zerkinl.aura;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import com.zerkinl.glass.GlassView;


/** Настройки: тема, цвет, поиск, данные. */
public class SettingsScreen extends FrameLayout {

    public interface Listener {
        void onChanged();
    }

    private final Palette p;
    private final Listener listener;
    private final LinearLayout body;
    private boolean open;
    /** Тема выбрана, но применится только после перезапуска. */
    private boolean restartNeeded;

    public SettingsScreen(Context c, Palette p, Listener l) {
        super(c);
        this.p = p;
        this.listener = l;
        setVisibility(GONE);
        setBackgroundColor(p.background);
        setClickable(true);
        setElevation(U.dpf(40));

        LinearLayout col = U.col(c);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout head = U.row(c);
        head.setPadding(U.dp(12), 0, U.dp(16), 0);

        FrameLayout back = new FrameLayout(c);
        back.addView(new Icon(c).type(Icon.BACK).color(p.onSurface),
                new FrameLayout.LayoutParams(U.dp(21), U.dp(21), Gravity.CENTER));
        head.addView(back, new LinearLayout.LayoutParams(U.dp(44), U.dp(44)));
        U.bg(back, U.round(0, 22), Palette.alpha(p.onSurface, 0.08f), 22);
        Fx.press(back);
        back.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
            }
        });

        TextView t = U.bold(c, "Настройки", 24, p.onSurface);
        t.setLetterSpacing(-0.01f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(8);
        head.addView(t, tlp);

        LinearLayout.LayoutParams hlp = U.fill();
        hlp.topMargin = U.statusInset + U.dp(10);
        col.addView(head, hlp);

        ScrollView sc = new ScrollView(c);
        sc.setVerticalScrollBarEnabled(false);
        sc.setPadding(0, 0, 0, U.dp(40));
        body = U.col(c);
        body.setPadding(U.dp(16), U.dp(4), U.dp(16), 0);
        sc.addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sc, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    }

    public boolean isOpen() {
        return open;
    }

    /** После импорта темы: обновить список и попросить перезапуск. */
    public void onThemeImported() {
        restartNeeded = true;
        if (open) rebuild();
    }

    public void open() {
        rebuild();
        open = true;
        setVisibility(VISIBLE);
        setAlpha(0f);
        setTranslationY(U.dpf(26));
        animate().alpha(1f).translationY(0f).setDuration(300)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }

    public void close() {
        if (!open) return;
        open = false;
        animate().alpha(0f).translationY(U.dpf(20)).setDuration(220)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        setVisibility(GONE);
                    }
                }).start();
    }

    private void rebuild() {
        body.removeAllViews();
        SharedPreferences prefs = Store.prefs(getContext());

        section("Скины");
        final int skin = Skin.chosen(getContext());
        final String custom = Theme.activeId(getContext());
        LinearLayout skinCard = U.col(getContext());
        skinCard.setBackground(U.round(p.cLow, 24));
        skinCard.setPadding(U.dp(12), U.dp(14), U.dp(12), U.dp(14));

        HorizontalScrollView skinScroll = new HorizontalScrollView(getContext());
        skinScroll.setHorizontalScrollBarEnabled(false);
        skinScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        skinScroll.setClipToPadding(false);
        LinearLayout skinRow = U.row(getContext());
        int count = 0;
        for (int i = 0; i < Skin.IDS.length; i++) {
            skinRow.addView(skinTile(Skin.of(i, p), custom.isEmpty() && i == skin, i, null),
                    skinCellLp(count++));
        }
        List<Theme> themes = Theme.list(getContext());
        for (Theme t : themes) {
            skinRow.addView(skinTile(Skin.fromTheme(t, p), custom.equals(t.id), -1, t.id),
                    skinCellLp(count++));
        }
        skinScroll.addView(skinRow);
        LinearLayout.LayoutParams sslp = U.fill();
        sslp.topMargin = U.dp(12);
        skinCard.addView(skinScroll, sslp);

        String hintText;
        if (!custom.isEmpty()) {
            Theme t = Theme.load(getContext(), custom);
            hintText = t == null ? "Своя тема" : t.name
                    + (t.author.isEmpty() ? "" : " · " + t.author);
        } else {
            hintText = Skin.NAMES[skin] + " · " + Skin.NOTES[skin];
        }
        TextView skinHint = U.text(getContext(), hintText, 12, p.onSurfaceVariant);
        skinHint.setLineSpacing(U.dpf(2), 1f);
        LinearLayout.LayoutParams shlp = U.fill();
        shlp.topMargin = U.dp(12);
        skinCard.addView(skinHint, shlp);

        skinCard.addView(themeButton(Icon.DOWNLOAD, "Загрузить свою", p.primaryContainer,
                p.onPrimaryContainer, new Runnable() {
                    @Override
                    public void run() {
                        ((MainActivity) getContext()).pickThemeZip();
                    }
                }), topLp(14));
        skinCard.addView(themeButton(Icon.PENCIL, "Как сделать свою тему", p.cHigh,
                p.onSurface, new Runnable() {
                    @Override
                    public void run() {
                        ((MainActivity) getContext()).openThemeHelp();
                    }
                }), topLp(8));

        body.addView(skinCard, cardLp());
        body.addView(space(8));

        if (restartNeeded) {
            body.addView(restartCard(), cardLp());
            body.addView(space(8));
        }

        section("Оформление");
        LinearLayout card = U.col(getContext());
        card.setBackground(U.round(p.cLow, 24));
        card.setPadding(U.dp(14), U.dp(14), U.dp(14), U.dp(14));

        TextView themeLabel = U.text(getContext(), "Тема", 13.5f, p.onSurfaceVariant, true);
        card.addView(themeLabel);

        LinearLayout seg = U.row(getContext());
        seg.setBackground(U.round(p.cHigh, 22));
        seg.setPadding(U.dp(4), U.dp(4), U.dp(4), U.dp(4));
        final int mode = prefs.getInt("theme", 0);
        String[] names = {"Система", "Светлая", "Тёмная"};
        for (int i = 0; i < 3; i++) {
            final int m = i;
            TextView cell = U.text(getContext(), names[i], 12.5f,
                    mode == i ? p.onPrimary : p.onSurfaceVariant, mode == i);
            cell.setGravity(Gravity.CENTER);
            if (mode == i) cell.setBackground(U.round(p.primary, 18));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, U.dp(38), 1f);
            cell.setLayoutParams(clp);
            U.bg(cell, mode == i ? U.round(p.primary, 18) : U.round(0, 18),
                    Palette.alpha(p.onSurface, 0.08f), 18);
            Fx.press(cell);
            cell.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Store.prefs(getContext()).edit().putInt("theme", m).apply();
                    Palette.reset();
                    listener.onChanged();
                }
            });
            seg.addView(cell);
        }
        LinearLayout.LayoutParams segLp = U.fill();
        segLp.topMargin = U.dp(10);
        card.addView(seg, segLp);

        TextView colorLabel = U.text(getContext(), "Цвет приложения", 13.5f, p.onSurfaceVariant, true);
        LinearLayout.LayoutParams clp0 = U.wrap();
        clp0.topMargin = U.dp(18);
        card.addView(colorLabel, clp0);

        LinearLayout swatches = U.row(getContext());
        int seed = prefs.getInt("seed", -1);
        swatches.addView(swatch(-1, seed == -1), swatchLp(true));
        for (int i = 0; i < Palette.SEEDS.length; i++) {
            swatches.addView(swatch(i, seed == i), swatchLp(false));
        }
        LinearLayout.LayoutParams swLp = U.fill();
        swLp.topMargin = U.dp(12);
        card.addView(swatches, swLp);

        TextView colorHint = U.text(getContext(),
                seed == -1 ? "Цвет берётся с обоев" : Palette.SEED_NAMES[seed],
                12, p.onSurfaceVariant);
        LinearLayout.LayoutParams chLp = U.wrap();
        chLp.topMargin = U.dp(10);
        card.addView(colorHint, chLp);

        final boolean barBottom = Store.bool(getContext(), "bar_bottom", false);
        LinearLayout.LayoutParams bbLp = U.fill();
        bbLp.topMargin = U.dp(14);
        card.addView(settingRow("Адресная строка внизу",
                barBottom ? "Включено · кнопки панели в меню «⋮»"
                        : "Выключено · панель кнопок внизу экрана",
                new Runnable() {
                    @Override
                    public void run() {
                        boolean now = Store.bool(getContext(), "bar_bottom", false);
                        Store.setBool(getContext(), "bar_bottom", !now);
                        listener.onChanged();
                    }
                }), bbLp);

        if (GlassView.supported(getContext())) {
            final boolean glassOn = Glass.on(getContext());
            LinearLayout.LayoutParams glp = U.fill();
            glp.topMargin = U.dp(10);
            card.addView(settingRow("Жидкое стекло",
                    glassOn ? "Включено · панели из стекла поверх страницы"
                            : "Выключено · обычные панели",
                    new Runnable() {
                        @Override
                        public void run() {
                            Glass.toggle(getContext(), !Glass.on(getContext()));
                            listener.onChanged();
                        }
                    }), glp);
        }

        body.addView(card, cardLp());
        body.addView(space(8));

        section("Поиск");
        LinearLayout searchCard = U.col(getContext());
        searchCard.setBackground(U.round(p.cLow, 24));
        searchCard.setPadding(U.dp(14), U.dp(14), U.dp(14), U.dp(14));
        TextView engLabel = U.text(getContext(), "Поисковая система", 13.5f, p.onSurfaceVariant, true);
        searchCard.addView(engLabel);

        final java.util.List<String[]> engines = Store.engines(getContext());
        final int engine = Store.engine(getContext());
        HorizontalScrollView engScroll = new HorizontalScrollView(getContext());
        engScroll.setHorizontalScrollBarEnabled(false);
        engScroll.setOverScrollMode(HorizontalScrollView.OVER_SCROLL_NEVER);
        LinearLayout engRow = U.row(getContext());
        for (int i = 0; i < engines.size(); i++) {
            final int e = i;
            final String[] item = engines.get(i);
            TextView chip = U.text(getContext(), item[0], 12.5f,
                    engine == e ? p.onSecondaryContainer : p.onSurfaceVariant, engine == e);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(U.dp(12), 0, U.dp(12), 0);
            LinearLayout.LayoutParams clp = U.wrap();
            clp.height = U.dp(40);
            if (i > 0) clp.leftMargin = U.dp(8);
            chip.setLayoutParams(clp);
            U.bg(chip, engine == e ? U.round(p.secondaryContainer, 18) : U.round(0, 18),
                    Palette.alpha(p.onSecondaryContainer, 0.1f), 18);
            Fx.press(chip);
            chip.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Store.prefs(getContext()).edit().putInt("engine", e).apply();
                    rebuild();
                }
            });
            if (e >= 4) {
                chip.setOnLongClickListener(new OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        Store.removeEngine(getContext(), e - 4);
                        if (getContext() instanceof MainActivity) {
                            ((MainActivity) getContext()).toast("Поисковик удалён");
                        }
                        rebuild();
                        return true;
                    }
                });
            }
            engRow.addView(chip);
        }
        engScroll.addView(engRow);
        LinearLayout.LayoutParams erlp = U.fill();
        erlp.topMargin = U.dp(12);
        searchCard.addView(engScroll, erlp);

        TextView addEngine = U.text(getContext(), "+ Добавить поисковик", 13, p.primary, true);
        addEngine.setPadding(U.dp(4), U.dp(10), U.dp(4), U.dp(4));
        addEngine.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                AuraDialog.two(getContext(), p, "Новый поисковик",
                        new AuraDialog.TwoInputs() {
                            @Override
                            public void on(String name, String url) {
                                Store.addEngine(getContext(), name, url);
                                rebuild();
                            }
                        });
            }
        });
        searchCard.addView(addEngine, U.wrap());
        body.addView(searchCard, cardLp());
        body.addView(space(8));

        section("Данные");
        LinearLayout dataCard = U.col(getContext());
        dataCard.setBackground(U.round(p.cLow, 24));
        dataCard.setPadding(U.dp(6), U.dp(6), U.dp(6), U.dp(6));
        dataCard.addView(actionRow(Icon.TRASH, "Очистить историю", new Runnable() {
            @Override
            public void run() {
                Store.clearHistory(getContext());
                ((MainActivity) getContext()).toast("История очищена");
            }
        }));
        body.addView(dataCard, cardLp());
        body.addView(space(8));

        section("Защита");
        LinearLayout secCard = U.col(getContext());
        secCard.setBackground(U.round(p.cLow, 24));
        secCard.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));

        View pinRow = settingRow("PIN-код",
                Store.pin(getContext()).isEmpty() ? "Не установлен" : "Установлен · изменить",
                new Runnable() {
                    @Override
                    public void run() {
                        AuraDialog.input(getContext(), p, "PIN-код",
                                "Пустое значение — без PIN", "PIN",
                                InputType.TYPE_CLASS_NUMBER
                                        | InputType.TYPE_NUMBER_VARIATION_PASSWORD,
                                new AuraDialog.Input() {
                                    @Override
                                    public void on(String value) {
                                        Store.setPin(getContext(), value);
                                        if (getContext() instanceof MainActivity) {
                                            ((MainActivity) getContext()).toast("PIN сохранён");
                                        }
                                        rebuild();
                                    }
                                });
                    }
                });
        secCard.addView(pinRow);

        View sitesRow = settingRow("Защищённые сайты", "Спросить PIN при открытии",
                new Runnable() {
                    @Override
                    public void run() {
                        AuraDialog.input(getContext(), p, "Добавить сайт", null,
                                "example.com", InputType.TYPE_CLASS_TEXT
                                        | InputType.TYPE_TEXT_VARIATION_URI,
                                new AuraDialog.Input() {
                                    @Override
                                    public void on(String value) {
                                        Store.addProtected(getContext(), value);
                                        rebuild();
                                    }
                                });
                    }
                });
        secCard.addView(sitesRow);

        java.util.List<String> protectedSites = Store.protectedSites(getContext());
        if (!protectedSites.isEmpty()) {
            HorizontalScrollView sc = new HorizontalScrollView(getContext());
            sc.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = U.row(getContext());
            for (final String site : protectedSites) {
                TextView chip = U.text(getContext(), site + " ×", 12, p.onSurfaceVariant, true);
                chip.setPadding(U.dp(10), U.dp(7), U.dp(10), U.dp(7));
                U.bg(chip, U.round(p.cHigh, 16), Palette.alpha(p.onSurface, 0.08f), 16);
                chip.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Store.removeProtected(getContext(), site);
                        rebuild();
                    }
                });
                LinearLayout.LayoutParams clp = U.wrap();
                clp.rightMargin = U.dp(6);
                clp.topMargin = U.dp(8);
                chips.addView(chip, clp);
            }
            sc.addView(chips);
            secCard.addView(sc, U.fill());
        }
        body.addView(secCard, cardLp());
        body.addView(space(8));

        section("О приложении");
        LinearLayout about = U.col(getContext());
        about.setBackground(U.round(p.cLow, 24));
        about.setPadding(U.dp(18), U.dp(18), U.dp(18), U.dp(18));
        LinearLayout brand = U.row(getContext());
        FrameLayout logo = new FrameLayout(getContext());
        logo.setBackground(U.round(p.primaryContainer, 20));
        logo.addView(new Icon(getContext()).type(Icon.GLOBE).color(p.onPrimaryContainer),
                new FrameLayout.LayoutParams(U.dp(24), U.dp(24), Gravity.CENTER));
        brand.addView(logo, new LinearLayout.LayoutParams(U.dp(46), U.dp(46)));
        LinearLayout bt = U.col(getContext());
        TextView n = U.text(getContext(), "Аура", 16, p.onSurface, true);
        bt.addView(n);
        String ver;
        try {
            ver = getContext().getPackageManager()
                    .getPackageInfo(getContext().getPackageName(), 0).versionName;
        } catch (Exception e) {
            ver = "1.9";
        }
        TextView v = U.text(getContext(), "Версия " + ver + " · Material You",
                12, p.onSurfaceVariant);
        bt.addView(v);
        TextView stat = U.text(getContext(),
                "Посещено " + Store.visits(getContext()) + " страниц · "
                        + Store.sites(getContext()) + " сайтов · рекламы заблокировано "
                        + Store.blocked(getContext()),
                11, p.onSurfaceVariant);
        LinearLayout.LayoutParams spl = U.wrap();
        spl.topMargin = U.dp(3);
        bt.addView(stat, spl);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        btlp.leftMargin = U.dp(12);
        brand.addView(bt, btlp);
        about.addView(brand);
        TextView desc = U.text(getContext(),
                "Браузер с системными вкладками, загрузками, локальными HTML-файлами, "
                        + "динамическими цветами и скинами на выбор.",
                12.5f, p.onSurfaceVariant);
        desc.setLineSpacing(U.dpf(3), 1f);
        LinearLayout.LayoutParams dlp = U.wrap();
        dlp.topMargin = U.dp(12);
        about.addView(desc, dlp);
        body.addView(about, cardLp());
    }

    private View settingRow(String label, String hint, final Runnable action) {
        Context c = getContext();
        LinearLayout row = U.row(c);
        row.setPadding(U.dp(6), U.dp(10), U.dp(6), U.dp(10));
        LinearLayout txt = U.col(c);
        txt.addView(U.text(c, label, 14.5f, p.onSurface, true));
        txt.addView(U.text(c, hint, 11.5f, p.onSurfaceVariant));
        row.addView(txt, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        U.bg(row, U.round(0, 18), Palette.alpha(p.onSurface, 0.07f), 18);
        Fx.press(row);
        row.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return row;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = U.fill();
        return lp;
    }

    private LinearLayout.LayoutParams skinCellLp(int index) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                U.dp(84), LayoutParams.WRAP_CONTENT);
        if (index > 0) lp.leftMargin = U.dp(8);
        return lp;
    }

    private LinearLayout.LayoutParams topLp(int top) {
        LinearLayout.LayoutParams lp = U.fill();
        lp.topMargin = U.dp(top);
        return lp;
    }

    /** Карточка скина: маленький макет верха и низа в его формах. */
    private View skinTile(final Skin s, boolean selected, final int builtin,
                          final String customId) {
        Context c = getContext();
        LinearLayout box = U.col(c);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(U.dp(7), U.dp(7), U.dp(7), U.dp(8));

        LinearLayout mock = U.col(c);
        mock.setPadding(U.dp(6), U.dp(6), U.dp(6), U.dp(6));
        Drawable mockBg = s.theme != null ? s.theme.image("home", s.corner(13), p) : null;
        mock.setBackground(mockBg != null ? mockBg : s.round(p.cLow, 13));

        View top = new View(c);
        Drawable topBg = s.theme != null ? s.theme.image("address", s.corner(6), p) : null;
        top.setBackground(topBg != null ? topBg : s.round(p.cHigh, 6));
        mock.addView(top, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, U.dp(11)));

        View gap = new View(c);
        mock.addView(gap, new LinearLayout.LayoutParams(1, U.dp(7)));

        FrameLayout nav = new FrameLayout(c);
        Drawable navBg = s.theme != null ? s.theme.image("navbar", s.corner(6), p) : null;
        nav.setBackground(navBg != null ? navBg : s.round(p.cHigh, 6));
        LinearLayout dots = U.row(c);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < 3; i++) {
            View dot = new View(c);
            dot.setBackground(U.rawRound(Palette.alpha(p.onSurfaceVariant, 0.55f), 2));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(U.dp(3), U.dp(3));
            if (i > 0) dlp.leftMargin = U.dp(5);
            dots.addView(dot, dlp);
        }
        nav.addView(dots, new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        mock.addView(nav, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, U.dp(10)));

        box.addView(mock, U.fill());

        TextView name = U.text(c, s.name, 11.5f, selected ? p.primary : p.onSurface, true);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = U.fill();
        nlp.topMargin = U.dp(7);
        box.addView(name, nlp);

        box.setBackground(selected
                ? U.strokeRound(Palette.alpha(p.primary, 0.12f), 18, 1.8f, p.primary)
                : U.rawRound(0, 18));
        box.setForeground(U.ripple(Palette.alpha(p.onSurface, 0.08f), 18));
        Fx.press(box);
        box.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (customId == null) {
                    if (Theme.activeId(getContext()).isEmpty()
                            && Skin.chosen(getContext()) == builtin) return;
                    Skin.choose(getContext(), builtin);
                    Theme.activate(getContext(), "");
                } else {
                    if (customId.equals(Theme.activeId(getContext()))) return;
                    Theme.activate(getContext(), customId);
                }
                Palette.reset();
                restartNeeded = true;
                rebuild();
            }
        });
        if (customId != null) {
            box.setOnLongClickListener(new OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    boolean wasActive = customId.equals(Theme.activeId(getContext()));
                    Theme.remove(getContext(), customId);
                    Palette.reset();
                    restartNeeded = wasActive;
                    ((MainActivity) getContext()).toast("Тема удалена");
                    rebuild();
                    return true;
                }
            });
        }
        return box;
    }

    /** Карточка «нужен перезапуск» с кнопкой. */
    private View restartCard() {
        Context c = getContext();
        LinearLayout card = U.col(c);
        card.setBackground(U.round(p.primaryContainer, 24));
        card.setPadding(U.dp(16), U.dp(16), U.dp(16), U.dp(14));

        TextView title = U.text(c, "Нужен перезапуск", 15.5f, p.onPrimaryContainer, true);
        card.addView(title);

        TextView sub = U.text(c, "Тема выбрана, но применится целиком только после "
                + "перезапуска приложения.", 12.5f, p.onPrimaryContainer);
        sub.setLineSpacing(U.dpf(3), 1f);
        LinearLayout.LayoutParams slp = U.fill();
        slp.topMargin = U.dp(6);
        card.addView(sub, slp);

        LinearLayout b = U.row(c);
        b.setGravity(Gravity.CENTER);
        b.setPadding(U.dp(16), U.dp(12), U.dp(16), U.dp(12));
        Icon ic = new Icon(c).type(Icon.RELOAD).color(p.onPrimary);
        b.addView(ic, new LinearLayout.LayoutParams(U.dp(18), U.dp(18)));
        TextView t = U.text(c, "Перезапустить", 14.5f, p.onPrimary, true);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.leftMargin = U.dp(10);
        b.addView(t, tlp);
        U.bg(b, U.round(p.primary, 20), Palette.alpha(p.onPrimary, 0.14f), 20);
        Fx.press(b);
        b.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                ((MainActivity) getContext()).restartApp();
            }
        });
        LinearLayout.LayoutParams blp = U.fill();
        blp.topMargin = U.dp(14);
        card.addView(b, blp);
        return card;
    }

    private View themeButton(int icon, String label, int bg, int fg, final Runnable action) {
        Context c = getContext();
        LinearLayout b = U.row(c);
        b.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));
        b.setGravity(Gravity.CENTER);
        Icon ic = new Icon(c).type(icon).color(fg);
        b.addView(ic, new LinearLayout.LayoutParams(U.dp(19), U.dp(19)));
        TextView t = U.text(c, label, 14, fg, true);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.leftMargin = U.dp(10);
        b.addView(t, tlp);
        U.bg(b, U.round(bg, 20), Palette.alpha(fg, 0.12f), 20);
        Fx.press(b);
        b.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return b;
    }

    private void section(String text) {
        TextView t = U.text(getContext(), text.toUpperCase(), 11.5f, p.primary, true);
        t.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams lp = U.wrap();
        lp.setMargins(U.dp(6), U.dp(18), 0, U.dp(8));
        body.addView(t, lp);
    }

    private View space(int h) {
        View v = new View(getContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(1, U.dp(h));
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams swatchLp(boolean first) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(U.dp(36), U.dp(36));
        if (!first) lp.leftMargin = U.dp(6);
        return lp;
    }

    private View swatch(final int index, boolean selected) {
        FrameLayout holder = new FrameLayout(getContext());
        View dot = new View(getContext());
        int color;
        if (index < 0) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Palette.of(getContext(), p.seed, false).primary,
                            Palette.of(getContext(), p.seed, false).tertiary});
            g.setCornerRadius(U.dpf(Skin.current().corner(21)));
            color = 0;
            dot.setBackground(g);
        } else {
            color = Palette.SEEDS[index];
            Palette pal = Palette.of(getContext(), color, false);
            dot.setBackground(U.round(pal.primary, 21));
        }
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(U.dp(29), U.dp(29), Gravity.CENTER);
        holder.addView(dot, dlp);

        if (selected) {
            holder.setBackground(U.strokeRound(0, 21, 2.2f, p.onSurface));
        }
        Fx.press(holder);
        holder.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.prefs(getContext()).edit().putInt("seed", index).apply();
                Palette.reset();
                listener.onChanged();
            }
        });
        return holder;
    }

    private View actionRow(int icon, String label, final Runnable action) {
        LinearLayout r = U.row(getContext());
        r.setPadding(U.dp(12), U.dp(14), U.dp(12), U.dp(14));
        Icon ic = new Icon(getContext()).type(icon).color(p.error);
        r.addView(ic, new LinearLayout.LayoutParams(U.dp(21), U.dp(21)));
        TextView tv = U.text(getContext(), label, 14.5f, p.error, true);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.leftMargin = U.dp(14);
        r.addView(tv, tlp);
        U.bg(r, U.round(0, 20), Palette.alpha(p.error, 0.1f), 20);
        Fx.press(r);
        r.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return r;
    }
}
