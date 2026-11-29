package com.zerkinl.aura;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Поиск по странице: плавающая панель над нижней панелью. */
public class FindBar extends FrameLayout {

    public interface Listener {
        void onDone();
    }

    /** Поиск по странице через текущий движок. */
    public interface Host {
        void find(String query);

        void findNext(boolean forward);

        void clear();
    }

    private final Palette p;
    private final EditText input;
    private final TextView count;
    private Host web;
    private boolean open;

    public FindBar(Context c, Palette p, Host initial, Listener l) {
        super(c);
        this.p = p;
        this.web = initial;
        setVisibility(GONE);
        setElevation(U.dpf(24));

        LinearLayout row = U.row(c);
        row.setBackground(U.round(p.cHighest, 26));
        row.setElevation(U.dpf(10));
        row.setPadding(U.dp(8), U.dp(7), U.dp(7), U.dp(7));
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        Icon search = new Icon(c).type(Icon.SEARCH).color(p.onSurfaceVariant);
        row.addView(search, new LinearLayout.LayoutParams(U.dp(19), U.dp(19)));
        ((LinearLayout.LayoutParams) search.getLayoutParams()).leftMargin = U.dp(8);

        input = new EditText(c);
        input.setBackground(null);
        input.setHint("Найти на странице");
        input.setHintTextColor(Palette.alpha(p.onSurfaceVariant, 0.8f));
        input.setTextColor(p.onSurface);
        input.setTextSize(14.5f);
        input.setSingleLine(true);
        input.setPadding(U.dp(10), 0, U.dp(4), 0);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setIncludeFontPadding(false);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, U.dp(40), 1f);
        row.addView(input, ilp);

        count = U.text(c, "", 12, p.onSurfaceVariant, true);
        count.setGravity(Gravity.CENTER);
        row.addView(count, new LinearLayout.LayoutParams(U.dp(46), U.dp(40)));

        row.addView(iconButton(Icon.CHEVRON_UP, new Runnable() {
            @Override
            public void run() {
                if (web != null) web.findNext(false);
            }
        }), new LinearLayout.LayoutParams(U.dp(38), U.dp(38)));
        row.addView(iconButton(Icon.CHEVRON_DOWN, new Runnable() {
            @Override
            public void run() {
                if (web != null) web.findNext(true);
            }
        }), new LinearLayout.LayoutParams(U.dp(38), U.dp(38)));
        row.addView(iconButton(Icon.CLOSE, new Runnable() {
            @Override
            public void run() {
                close();
            }
        }), new LinearLayout.LayoutParams(U.dp(38), U.dp(38)));

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (web == null) return;
                String q = s.toString();
                if (q.isEmpty()) {
                    web.clear();
                    count.setText("");
                    return;
                }
                web.find(q);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

    }

    public void attach(Host h) {
        if (web != null) web.clear();
        web = h;
    }


    private View iconButton(int type, final Runnable action) {
        FrameLayout b = new FrameLayout(getContext());
        b.addView(new Icon(getContext()).type(type).color(p.onSurface),
                new FrameLayout.LayoutParams(U.dp(18), U.dp(18), Gravity.CENTER));
        U.bg(b, U.round(0, 19), Palette.alpha(p.onSurface, 0.1f), 19);
        Fx.press(b);
        b.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return b;
    }

    public boolean isOpen() {
        return open;
    }

    public void show() {
        open = true;
        setVisibility(VISIBLE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        if (lp != null) {
            lp.bottomMargin = U.navInset + U.dp(86);
            setLayoutParams(lp);
        }
        setAlpha(0f);
        setTranslationY(U.dpf(24));
        animate().alpha(1f).translationY(0f).setDuration(300)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        input.requestFocus();
        input.postDelayed(new Runnable() {
            @Override
            public void run() {
                InputMethodManager imm = (InputMethodManager) getContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 150);
    }

    public void close() {
        if (!open) return;
        open = false;
        InputMethodManager imm = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.setText("");
        input.clearFocus();
        if (web != null) web.clear();
        animate().alpha(0f).translationY(U.dpf(20)).setDuration(220)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        setVisibility(GONE);
                    }
                }).start();
    }
}
