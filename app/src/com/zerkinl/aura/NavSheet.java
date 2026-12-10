package com.zerkinl.aura;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * Панель кнопок браузера, когда адресная строка внизу:
 * сама полоса прячется в меню «⋮», здесь она целиком.
 */
public class NavSheet extends Sheet {

    public interface Listener {
        void onBack();

        void onForward();

        void onHome();

        void onTabs();

        void onMenu();
    }

    private final Listener listener;

    public NavSheet(Context c, Palette p, Listener l) {
        super(c, p);
        listener = l;
        setVisibility(GONE);
    }

    public void show(boolean back, boolean forward) {
        card.removeAllViews();
        addHandle();

        Context c = getContext();
        LinearLayout bar = U.row(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(U.dp(14), U.dp(4), U.dp(14), U.navInset + U.dp(16));

        bar.addView(button(Icon.BACK, back, new Runnable() {
            @Override
            public void run() {
                listener.onBack();
            }
        }), weight(0));
        bar.addView(button(Icon.FORWARD, forward, new Runnable() {
            @Override
            public void run() {
                listener.onForward();
            }
        }), weight(8));
        bar.addView(button(Icon.HOME, true, new Runnable() {
            @Override
            public void run() {
                listener.onHome();
            }
        }), weight(8));
        bar.addView(button(Icon.TABS, true, new Runnable() {
            @Override
            public void run() {
                listener.onTabs();
            }
        }), weight(8));
        bar.addView(button(Icon.MENU, true, new Runnable() {
            @Override
            public void run() {
                listener.onMenu();
            }
        }), weight(8));

        card.addView(bar, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        super.show();
    }

    private LinearLayout.LayoutParams weight(int left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(56), 1f);
        lp.leftMargin = U.dp(left);
        return lp;
    }

    private View button(int type, boolean enabled, final Runnable action) {
        Context c = getContext();
        FrameLayout box = new FrameLayout(c);
        Icon ic = new Icon(c).type(type).color(enabled
                ? p.onSurfaceVariant : Palette.alpha(p.onSurface, 0.28f));
        box.addView(ic, new FrameLayout.LayoutParams(U.dp(24), U.dp(24), Gravity.CENTER));
        U.bg(box, U.round(0, 26), Palette.alpha(p.onSurface, 0.08f), 26);
        if (enabled) {
            Fx.press(box);
            box.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    close();
                    postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            action.run();
                        }
                    }, 120);
                }
            });
        }
        return box;
    }
}
