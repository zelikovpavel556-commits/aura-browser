package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Инструкция: как собрать свою тему в ZIP. */
public class ThemeHelp extends FrameLayout {

    public interface Listener {
        void onClose();

        void onExport();
    }

    private final Palette p;
    private final Listener listener;
    private boolean open;

    public ThemeHelp(Context c, Palette p, Listener l) {
        super(c);
        this.p = p;
        this.listener = l;
        setVisibility(GONE);
        setBackgroundColor(p.background);
        setClickable(true);
        setElevation(U.elev(70));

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

        TextView title = U.bold(c, "Своя тема", 24, p.onSurface);
        title.setLetterSpacing(-0.01f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(8);
        head.addView(title, tlp);

        LinearLayout.LayoutParams hlp = U.fill();
        hlp.topMargin = U.statusInset + U.dp(10);
        col.addView(head, hlp);

        ScrollView sc = new ScrollView(c);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipToPadding(false);
        sc.setPadding(0, 0, 0, U.navInset + U.dp(28));
        LinearLayout body = U.col(c);
        body.setPadding(U.dp(18), U.dp(6), U.dp(18), 0);
        sc.addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sc, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        build(body);
    }

    private void build(LinearLayout body) {
        Context c = getContext();

        para(body, "Тема — это обычный ZIP-архив. Внутри лежит theme.json с общими "
                + "параметрами и картинки для отдельных элементов. Загружаешь архив "
                + "кнопкой «Загрузить свою», он появляется в списке тем — и применяется "
                + "после перезапуска приложения.");

        label(body, "СТРУКТУРА");
        code(body, "МояТема.zip\n"
                + "├ theme.json\n"
                + "├ background.png\n"
                + "├ background.json\n"
                + "├ navbar.png\n"
                + "├ navbar.json\n"
                + "├ icon_home.png\n"
                + "└ icon_home.json");

        label(body, "THEME.JSON");
        para(body, "Общие параметры. Всё, кроме name, можно не указывать.");
        param(body, "name", "название темы");
        param(body, "author", "автор, показывается под названием");
        param(body, "radius", "скругление, 0…2. 1 — как обычно, 0 — прямые углы");
        param(body, "opacity", "непрозрачность панелей, 0…1");
        param(body, "border", "толщина обводки в dp, 0 — без неё");
        param(body, "style", "aura, glass, flat или neon — характер фона");
        param(body, "dark", "true, если тема тёмная");
        param(body, "font", "шрифт: serif, monospace или файл MyFont.ttf");

        code(body, "{\n"
                + "  \"name\": \"Майнкрафт\",\n"
                + "  \"radius\": 0.4,\n"
                + "  \"opacity\": 0.9,\n"
                + "  \"border\": 1.0,\n"
                + "  \"style\": \"flat\",\n"
                + "  \"dark\": true,\n"
                + "  \"font\": \"monospace\"\n"
                + "}");

        label(body, "КАРТИНКИ");
        para(body, "Имя файла — это элемент, на который картинка встанет. "
                + "Рядом кладёшь файл с тем же именем и расширением .json: "
                + "в нём настройки картинки. Без него тоже работает.");
        slot(body, "background", "фон приложения");
        slot(body, "home", "новая вкладка");
        slot(body, "address", "адресная строка");
        slot(body, "navbar", "нижняя панель");
        slot(body, "menu", "меню и панели снизу");
        slot(body, "tile", "плитки сайтов на новой вкладке");

        code(body, "{\n"
                + "  \"target\": \"navbar\",\n"
                + "  \"alpha\": 1.0,\n"
                + "  \"overlay\": 0.3\n"
                + "}");
        para(body, "target — элемент (можно не писать, тогда берётся имя файла). "
                + "alpha — прозрачность картинки. overlay — насколько притемнить её "
                + "под текстом, 0…1.");

        label(body, "ЗНАЧКИ");
        para(body, "Так же можно заменить любую кнопку: имя файла начинается с icon_ "
                + "и совпадает с названием кнопки. Например, icon_home.png заменит домик, "
                + "icon_search.png — лупу. Картинка рисуется вместо контура, цвет ей не "
                + "навязывается, так что её можно сделать какой угодно.");
        code(body, "icon_home.png\nicon_home.json  {\"target\": \"icon_home\"}\n\n"
                + "icon_back   icon_forward  icon_home    icon_tabs\n"
                + "icon_menu   icon_plus     icon_close   icon_reload\n"
                + "icon_search icon_star     icon_star_on icon_download\n"
                + "icon_history icon_share   icon_tune    icon_desktop\n"
                + "icon_lock   icon_globe    icon_trash   icon_more\n"
                + "icon_check  icon_copy     icon_open    icon_shield\n"
                + "icon_sun    icon_moon     icon_pencil  icon_stop\n"
                + "icon_play   icon_pause    icon_music   icon_image\n"
                + "icon_chevron_down  icon_chevron_up\n"
                + "icon_chevron_left  icon_chevron_right");
        para(body, "Значок лучше делать квадратным, примерно 128×128, с прозрачным фоном. "
                + "Без своего файла кнопка остаётся прежней.");

        label(body, "ЧТО ПОМНИТЬ");
        bullet(body, "Подойдут png, jpg и webp, общий размер — до 40 МБ.");
        bullet(body, "Углы обрезаются по форме элемента, картинка заполняет область по центру.");
        bullet(body, "Слишком большой файл уменьшается автоматически.");
        bullet(body, "Шрифт кладётся рядом и указывается как \"font\": \"MyFont.ttf\".");
        bullet(body, "После выбора темы нажми «Перезапустить» в настройках — "
                + "тогда она применится целиком.");
        bullet(body, "Удалить свою тему можно долгим нажатием на неё в списке.");

        View export = exportButton();
        LinearLayout.LayoutParams elp = U.fill();
        elp.topMargin = U.dp(22);
        body.addView(export, elp);

        TextView hint = U.text(c, "Скачается в Загрузки. Внутри — готовый пример "
                + "с картинками, его можно открыть и менять под себя.", 12, p.onSurfaceVariant);
        hint.setLineSpacing(U.dpf(2), 1f);
        LinearLayout.LayoutParams hlp = U.fill();
        hlp.topMargin = U.dp(10);
        body.addView(hint, hlp);
    }

    private void label(LinearLayout body, String text) {
        TextView t = U.text(getContext(), text, 11.5f, p.primary, true);
        t.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams lp = U.wrap();
        lp.setMargins(U.dp(4), U.dp(24), 0, U.dp(8));
        body.addView(t, lp);
    }

    private void para(LinearLayout body, String text) {
        TextView t = U.text(getContext(), text, 13.5f, p.onSurfaceVariant);
        t.setLineSpacing(U.dpf(3), 1f);
        LinearLayout.LayoutParams lp = U.fill();
        lp.setMargins(U.dp(4), U.dp(6), U.dp(4), 0);
        body.addView(t, lp);
    }

    private void code(LinearLayout body, String text) {
        TextView t = U.text(getContext(), text, 12.5f, p.onSurface);
        t.setTypeface(Typeface.MONOSPACE);
        t.setLineSpacing(U.dpf(3), 1f);
        t.setBackground(U.round(p.cLow, 16));
        t.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));
        LinearLayout.LayoutParams lp = U.fill();
        lp.topMargin = U.dp(10);
        body.addView(t, lp);
    }

    private void param(LinearLayout body, String name, String desc) {
        Context c = getContext();
        LinearLayout row = U.col(c);
        row.setPadding(U.dp(14), U.dp(9), U.dp(14), U.dp(9));

        TextView n = U.text(c, name, 13, p.onSurface, true);
        n.setTypeface(Typeface.MONOSPACE);
        row.addView(n);

        TextView d = U.text(c, desc, 12.5f, p.onSurfaceVariant);
        LinearLayout.LayoutParams dlp = U.fill();
        dlp.topMargin = U.dp(2);
        row.addView(d, dlp);

        LinearLayout.LayoutParams lp = U.fill();
        lp.topMargin = U.dp(4);
        body.addView(row, lp);
    }

    private void slot(LinearLayout body, String file, String where) {
        LinearLayout row = U.row(getContext());
        row.setPadding(U.dp(14), U.dp(7), U.dp(14), U.dp(7));
        TextView n = U.text(getContext(), file, 13, p.onSurface, true);
        n.setTypeface(Typeface.MONOSPACE);
        row.addView(n);
        TextView d = U.text(getContext(), where, 12.5f, p.onSurfaceVariant);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        dlp.leftMargin = U.dp(12);
        d.setGravity(Gravity.END);
        row.addView(d, dlp);
        LinearLayout.LayoutParams lp = U.fill();
        lp.topMargin = U.dp(2);
        body.addView(row, lp);
    }

    private void bullet(LinearLayout body, String text) {
        Context c = getContext();
        LinearLayout row = U.row(c);
        row.setGravity(Gravity.TOP);
        TextView dot = U.text(c, "•", 13, p.primary, true);
        row.addView(dot);
        TextView t = U.text(c, text, 13, p.onSurfaceVariant);
        t.setLineSpacing(U.dpf(3), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(8);
        row.addView(t, tlp);
        LinearLayout.LayoutParams lp = U.fill();
        lp.setMargins(U.dp(4), U.dp(6), 0, 0);
        body.addView(row, lp);
    }

    private View exportButton() {
        Context c = getContext();
        LinearLayout b = U.row(c);
        b.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(14));
        b.setGravity(Gravity.CENTER);
        b.setBackground(U.round(p.primaryContainer, 22));
        Icon ic = new Icon(c).type(Icon.DOWNLOAD).color(p.onPrimaryContainer);
        b.addView(ic, new LinearLayout.LayoutParams(U.dp(20), U.dp(20)));
        TextView t = U.text(c, "Скачать пример темы", 14.5f, p.onPrimaryContainer, true);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.leftMargin = U.dp(10);
        b.addView(t, tlp);
        U.bg(b, U.round(p.primaryContainer, 22), Palette.alpha(p.onPrimaryContainer, 0.12f), 22);
        Fx.press(b);
        b.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onExport();
            }
        });
        return b;
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        open = true;
        setVisibility(VISIBLE);
        setAlpha(1f);
        setTranslationY(0f);
        bringToFront();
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
}
