package com.zerkinl.aura;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Панель «патчей»: включаем блокировку, режим чтения и инкогнито. */
public class PatchSheet extends Sheet {

    public interface Listener {
        void onChanged(String key);
    }

    private final Listener listener;

    public PatchSheet(Context c, Palette p, Listener l) {
        super(c, p);
        listener = l;
        setVisibility(GONE);
    }

    public void show() {
        card.removeAllViews();
        addHandle();
        Context c = getContext();

        LinearLayout body = U.col(c);
        body.setPadding(U.dp(16), U.dp(2), U.dp(16), U.navInset + U.dp(18));

        TextView title = U.bold(c, "Улучшения", 21, p.onSurface);
        body.addView(title);
        TextView sub = U.text(c, "Включай только нужное — некоторые сайты "
                + "не работают с блокировкой рекламы.", 12.5f, p.onSurfaceVariant);
        sub.setLineSpacing(U.dpf(2), 1f);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(6);
        body.addView(sub, slp);

        View gap = new View(c);
        body.addView(gap, new LinearLayout.LayoutParams(1, U.dp(12)));

        body.addView(toggle("adblock", Icon.SHIELD, "Блокировщик рекламы",
                "Рекламные домены не загружаются · заблокировано "
                        + Store.blocked(c),
                Store.bool(c, "adblock", false)));
        body.addView(toggle("reader", Icon.PENCIL, "Режим чтения",
                "Статья без лишнего, крупный текст",
                Store.bool(c, "reader", false)));
        body.addView(toggle("incognito", Icon.LOCK, "Инкогнито",
                "История и вкладки не сохраняются",
                Store.bool(c, "incognito", false)));
        body.addView(toggle("engine_default", Icon.GLOBE, "Движок Gecko по умолчанию",
                "Встроенный движок Firefox вместо WebView",
                Store.bool(c, "engine_default", true)));

        card.addView(body, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        super.show();
    }

    private View toggle(final String key, int icon, String label, String desc,
                        boolean initial) {
        Context c = getContext();
        LinearLayout row = U.row(c);
        row.setPadding(U.dp(12), U.dp(12), U.dp(12), U.dp(12));

        FrameLayout ic = new FrameLayout(c);
        ic.setBackground(U.round(p.secondaryContainer, 18));
        ic.addView(new Icon(c).type(icon).color(p.onSecondaryContainer),
                new FrameLayout.LayoutParams(U.dp(19), U.dp(19), Gravity.CENTER));
        row.addView(ic, new LinearLayout.LayoutParams(U.dp(38), U.dp(38)));

        LinearLayout txt = U.col(c);
        TextView name = U.text(c, label, 14.5f, p.onSurface, true);
        txt.addView(name);
        TextView hint = U.text(c, desc, 11.5f, p.onSurfaceVariant);
        hint.setMaxLines(2);
        LinearLayout.LayoutParams hlp = U.wrap();
        hlp.topMargin = U.dp(2);
        txt.addView(hint, hlp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(12);
        row.addView(txt, tlp);

        final FrameLayout track = new FrameLayout(c);
        final View knob = new View(c);
        knob.setBackground(U.round(0xFFFFFFFF, 10));
        track.addView(knob, new FrameLayout.LayoutParams(U.dp(20), U.dp(20), Gravity.CENTER_VERTICAL));
        row.addView(track, new LinearLayout.LayoutParams(U.dp(46), U.dp(26)));
        paint(track, knob, initial);

        U.bg(row, U.round(0, 20), Palette.alpha(p.onSurface, 0.07f), 20);
        Fx.press(row);
        row.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                final boolean now = !Store.bool(getContext(), key, false);
                if ("incognito".equals(key) && now
                        && !Store.pin(getContext()).isEmpty()
                        && getContext() instanceof MainActivity) {
                    ((MainActivity) getContext()).askPin(new Runnable() {
                        @Override
                        public void run() {
                            Store.setBool(getContext(), key, true);
                            paint(track, knob, true);
                            listener.onChanged(key);
                        }
                    });
                    return;
                }
                Store.setBool(getContext(), key, now);
                paint(track, knob, now);
                listener.onChanged(key);
            }
        });
        return row;
    }

    private void paint(FrameLayout track, View knob, boolean on) {
        track.setBackground(U.round(on ? p.primary : p.cHigh, 13));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) knob.getLayoutParams();
        lp.gravity = Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START);
        knob.setLayoutParams(lp);
    }
}
