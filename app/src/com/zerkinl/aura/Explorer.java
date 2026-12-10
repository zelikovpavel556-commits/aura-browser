package com.zerkinl.aura;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Закладки и история — два режима одного экрана. */
public class Explorer extends FrameLayout {

    public interface Listener {
        void onOpen(String url);

        void onClose();
    }

    private final Palette p;
    private final Listener listener;
    private final LinearLayout list;
    private final TextView subtitle;
    private final TextView action;
    private final LinearLayout emptyBox;
    private final TextView titleView;
    private final LinearLayout folderRow;
    private final LinearLayout periodRow;
    private final Runnable searchRun = new Runnable() {
        @Override
        public void run() {
            rebuild();
        }
    };
    private EditText query;
    private String period = "Все";
    private String folder = "";
    private boolean open;
    private boolean bookmarks;

    public Explorer(Context c, Palette p, Listener l) {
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
                close(null);
            }
        });

        LinearLayout titles = U.col(c);
        titleView = U.bold(c, "Закладки", 24, p.onSurface);
        titleView.setLetterSpacing(-0.01f);
        titles.addView(titleView);
        subtitle = U.text(c, "", 12.5f, p.onSurfaceVariant);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(2);
        titles.addView(subtitle, slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(8);
        head.addView(titles, tlp);

        action = U.text(c, "Очистить", 13, p.primary, true);
        action.setPadding(U.dp(14), U.dp(9), U.dp(14), U.dp(9));
        head.addView(action);
        U.bg(action, U.round(0, 18), Palette.alpha(p.primary, 0.12f), 18);
        Fx.press(action);
        action.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.clearHistory(getContext());
                rebuild();
            }
        });

        LinearLayout.LayoutParams hlp = U.fill();
        hlp.topMargin = U.statusInset + U.dp(10);
        hlp.bottomMargin = U.dp(8);
        col.addView(head, hlp);

        LinearLayout tools = U.row(c);
        tools.setPadding(U.dp(14), 0, U.dp(14), U.dp(6));
        query = new EditText(c);
        query.setBackground(U.round(p.cHigh, 20));
        query.setHint("Поиск по записям");
        query.setHintTextColor(Palette.alpha(p.onSurfaceVariant, 0.85f));
        query.setTextColor(p.onSurface);
        query.setTextSize(14);
        query.setSingleLine(true);
        query.setPadding(U.dp(14), U.dp(10), U.dp(14), U.dp(10));
        query.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int cc) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int cc) {
                // Пересборка на каждую букву парсила всю историю заново.
                removeCallbacks(searchRun);
                postDelayed(searchRun, 180);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        tools.addView(query, new LinearLayout.LayoutParams(0, U.dp(44), 1f));
        col.addView(tools, U.fill());

        periodRow = U.row(c);
        periodRow.setPadding(U.dp(14), U.dp(2), U.dp(14), U.dp(8));
        col.addView(periodRow, U.fill());

        folderRow = U.row(c);
        folderRow.setPadding(U.dp(14), 0, U.dp(14), U.dp(8));
        col.addView(folderRow, U.fill());

        ScrollView scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, 0, U.dp(40));
        list = U.col(c);
        list.setPadding(U.dp(14), 0, U.dp(14), 0);
        scroll.addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // Пустое состояние живёт там же, где список, и не наезжает на шапку.
        FrameLayout body = new FrameLayout(c);
        body.addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        emptyBox = U.col(c);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setVisibility(GONE);
        emptyBox.setPadding(U.dp(30), 0, U.dp(30), U.dp(40));
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        body.addView(emptyBox, elp);
        col.addView(body, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    }

    public boolean isOpen() {
        return open;
    }

    public void open(boolean bookmarks) {
        this.bookmarks = bookmarks;
        titleView.setText(bookmarks ? "Закладки" : "История");
        action.setVisibility(bookmarks ? GONE : VISIBLE);
        open = true;
        animate().cancel(); // незаконченное закрытие иначе спрячет экран
        rebuild();
        setVisibility(VISIBLE);
        setAlpha(0f);
        setTranslationY(U.dpf(26));
        animate().alpha(1f).translationY(0f).setDuration(320)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }

    private void rebuild() {
        list.removeAllViews();
        emptyBox.removeAllViews();
        List<Store.Item> all = bookmarks ? Store.favorites(getContext()) : Store.history(getContext());
        folderRow.removeAllViews();
        // Подсветка периода строится заново: раньше чипы создавались один раз
        // и «Все» оставалось выделенным при любом фильтре.
        periodRow.removeAllViews();
        for (final String label : new String[]{"Все", "Сегодня", "7 дней", "30 дней"}) {
            periodRow.addView(chip(label, label.equals(period), new Runnable() {
                @Override
                public void run() {
                    period = label;
                    rebuild();
                }
            }), chipLp());
        }
        if (bookmarks) {
            String[] folders = {"", "Работа", "Личное", "Избранное"};
            for (final String f : folders) {
                String label = f.isEmpty() ? "Все" : f;
                folderRow.addView(chip(label, folder.equals(f), new Runnable() {
                    @Override
                    public void run() {
                        folder = f;
                        rebuild();
                    }
                }), chipLp());
            }
        }

        String q = query.getText().toString().toLowerCase(Locale.US).trim();
        long limit = 0;
        if (!bookmarks && !"Все".equals(period)) {
            long day = 24 * 60 * 60 * 1000L;
            long now = System.currentTimeMillis();
            limit = "Сегодня".equals(period) ? now - day
                    : ("7 дней".equals(period) ? now - 7 * day : now - 30 * day);
        }
        List<Store.Item> items = new ArrayList<>();
        for (Store.Item i : all) {
            if (!q.isEmpty()) {
                String text = ((i.title == null ? "" : i.title) + " " + i.url).toLowerCase(Locale.US);
                if (!text.contains(q)) continue;
            }
            if (limit > 0 && i.time < limit) continue;
            if (bookmarks && !folder.isEmpty() && !folder.equals(i.folder)) continue;
            items.add(i);
        }

        subtitle.setText(items.size() + (bookmarks ? " сохранено" : " записей"));
        boolean empty = items.isEmpty();
        emptyBox.setVisibility(empty ? VISIBLE : GONE);

        if (empty) {
            FrameLayout circle = new FrameLayout(getContext());
            circle.setBackground(U.round(p.cHigh, 42));
            circle.addView(new Icon(getContext())
                            .type(bookmarks ? Icon.STAR : Icon.HISTORY)
                            .color(p.onSurfaceVariant),
                    new FrameLayout.LayoutParams(U.dp(34), U.dp(34), Gravity.CENTER));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(84), U.dp(84));
            clp.gravity = Gravity.CENTER_HORIZONTAL;
            emptyBox.addView(circle, clp);

            TextView t = U.bold(getContext(), bookmarks ? "Пока пусто" : "История пуста",
                    19, p.onSurface);
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = U.wrap();
            tlp.topMargin = U.dp(18);
            tlp.gravity = Gravity.CENTER_HORIZONTAL;
            emptyBox.addView(t, tlp);

            TextView s = U.text(getContext(), bookmarks
                    ? "Нажмите ☆ в меню, чтобы сохранить страницу"
                    : "Посещённые страницы появятся здесь", 13.5f, p.onSurfaceVariant);
            s.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams slp = U.wrap();
            slp.topMargin = U.dp(8);
            slp.gravity = Gravity.CENTER_HORIZONTAL;
            emptyBox.addView(s, slp);
            return;
        }

        String lastDay = null;
        for (int i = 0; i < items.size(); i++) {
            Store.Item it = items.get(i);
            if (!bookmarks) {
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(it.time);
                String day = cal.get(Calendar.YEAR) + "-" + cal.get(Calendar.DAY_OF_YEAR);
                if (!day.equals(lastDay)) {
                    TextView h = U.bold(getContext(), dayLabel(it.time), 12.5f, p.onSurfaceVariant);
                    h.setPadding(U.dp(4), U.dp(10), U.dp(4), U.dp(2));
                    list.addView(h, U.fill());
                    lastDay = day;
                }
            }
            list.addView(row(it), U.fill());
        }
    }

    private String dayLabel(long t) {
        Calendar now = Calendar.getInstance();
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == d.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == d.get(Calendar.DAY_OF_YEAR)) return "Сегодня";
        Calendar y = (Calendar) now.clone();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (y.get(Calendar.YEAR) == d.get(Calendar.YEAR)
                && y.get(Calendar.DAY_OF_YEAR) == d.get(Calendar.DAY_OF_YEAR)) return "Вчера";
        return d.get(Calendar.DAY_OF_MONTH) + "." + (d.get(Calendar.MONTH) + 1);
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = U.wrap();
        lp.rightMargin = U.dp(6);
        return lp;
    }

    private TextView chip(String label, boolean selected, final Runnable action) {
        TextView v = U.text(getContext(), label, 12.5f,
                selected ? p.onPrimaryContainer : p.onSurfaceVariant, selected);
        v.setGravity(Gravity.CENTER);
        v.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
        U.bg(v, U.round(selected ? p.primaryContainer : 0, 16),
                Palette.alpha(p.onSurface, 0.08f), 16);
        Fx.press(v);
        v.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View view) {
                action.run();
            }
        });
        return v;
    }

    private View row(final Store.Item it) {
        Context c = getContext();
        LinearLayout r = U.row(c);
        r.setPadding(U.dp(10), U.dp(9), U.dp(6), U.dp(9));

        FrameLayout av = new FrameLayout(c);
        String letter = letter(it);
        int bg = bookmarks ? p.secondaryContainer : p.cHigh;
        int fg = bookmarks ? p.onSecondaryContainer : p.onSurfaceVariant;
        av.setBackground(U.round(bg, 21));
        TextView lt = U.bold(c, letter, 16, fg);
        lt.setGravity(Gravity.CENTER);
        av.addView(lt, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        r.addView(av, new LinearLayout.LayoutParams(U.dp(42), U.dp(42)));

        LinearLayout txt = U.col(c);
        TextView name = U.text(c, it.title == null || it.title.isEmpty()
                ? Store.host(it.url) : it.title, 14.5f, p.onSurface, true);
        U.singleLine(name);
        txt.addView(name);
        TextView host = U.text(c, Store.host(it.url), 12, p.onSurfaceVariant);
        U.singleLine(host);
        LinearLayout.LayoutParams hlp = U.wrap();
        hlp.topMargin = U.dp(2);
        txt.addView(host, hlp);
        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = U.dp(12);
        txtLp.rightMargin = U.dp(4);
        r.addView(txt, txtLp);

        FrameLayout del = new FrameLayout(c);
        del.addView(new Icon(c).type(Icon.CLOSE).color(Palette.alpha(p.onSurfaceVariant, 0.85f)),
                new FrameLayout.LayoutParams(U.dp(15), U.dp(15), Gravity.CENTER));
        r.addView(del, new LinearLayout.LayoutParams(U.dp(38), U.dp(38)));
        U.bg(del, U.round(0, 19), Palette.alpha(p.onSurface, 0.08f), 19);
        Fx.press(del);
        del.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (bookmarks) Store.removeFavorite(getContext(), it.url);
                else Store.removeHistory(getContext(), it.url);
                rebuild();
            }
        });

        if (bookmarks) {
            final FrameLayout fold = new FrameLayout(c);
            fold.addView(new Icon(c).type(Icon.MORE).color(p.onSurfaceVariant),
                    new FrameLayout.LayoutParams(U.dp(15), U.dp(15), Gravity.CENTER));
            r.addView(fold, new LinearLayout.LayoutParams(U.dp(34), U.dp(34)));
            U.bg(fold, U.round(0, 17), Palette.alpha(p.onSurface, 0.08f), 17);
            Fx.press(fold);
            fold.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    String[] folders = {"", "Работа", "Личное", "Избранное"};
                    int curIndex = 0;
                    for (int k = 0; k < folders.length; k++) {
                        if (folders[k].equals(it.folder)) curIndex = k;
                    }
                    String next = folders[(curIndex + 1) % folders.length];
                    Store.setFavoriteFolder(getContext(), it.url, next);
                    if (getContext() instanceof MainActivity) {
                        ((MainActivity) getContext()).toast("Папка: "
                                + (next.isEmpty() ? "Все" : next));
                    }
                    rebuild();
                }
            });
        }

        U.bg(r, U.round(0, 22), Palette.alpha(p.onSurface, 0.07f), 22);
        Fx.press(r);
        r.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onOpen(it.url);
            }
        });
        return r;
    }

    private String letter(Store.Item it) {
        String h = Store.host(it.url);
        if (!h.isEmpty()) return h.substring(0, 1).toUpperCase();
        String t = it.title == null ? "" : it.title;
        return t.isEmpty() ? "•" : t.substring(0, 1).toUpperCase();
    }

    public void close(final Runnable after) {
        if (!open) {
            if (after != null) after.run();
            return;
        }
        open = false;
        animate().alpha(0f).translationY(U.dpf(20)).setDuration(220)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!open) setVisibility(GONE);
                        if (after != null) after.run();
                    }
                }).start();
        listener.onClose();
    }
}
