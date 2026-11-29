package com.zerkinl.aura;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Настройки, привязанные к одному сайту. */
public class SiteSheet extends Sheet {

    public interface Listener {
        void onDesktopToggle();

        void onReload();
    }

    private final Listener listener;
    private final String host;
    private final android.webkit.WebView web;
    private TextView zoomLabel;

    public SiteSheet(Context c, Palette p, String host, android.webkit.WebView web, Listener l) {
        super(c, p);
        this.host = host;
        this.web = web;
        this.listener = l;
        setVisibility(GONE);
    }

    public void show() {
        card.removeAllViews();
        addHandle();
        Context c = getContext();
        LinearLayout body = U.col(c);
        body.setPadding(U.dp(16), U.dp(2), U.dp(16), U.navInset + U.dp(18));

        TextView title = U.bold(c, host.isEmpty() ? "Сайт" : host, 19, p.onSurface);
        body.addView(title);
        TextView sub = U.text(c, "Настройки действуют только на этом сайте", 12.5f, p.onSurfaceVariant);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(4);
        body.addView(sub, slp);

        View gap = new View(c);
        body.addView(gap, new LinearLayout.LayoutParams(1, U.dp(12)));

        // масштаб
        LinearLayout zoomRow = U.row(c);
        TextView zl = U.text(c, "Масштаб", 14.5f, p.onSurface, true);
        zoomRow.addView(zl, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        zoomLabel = U.text(c, "%", 13, p.onSurfaceVariant, true);
        zoomRow.addView(zoomLabel);
        zoomRow.addView(smallButton("-", new Runnable() {
            @Override
            public void run() {
                changeZoom(-10);
            }
        }));
        zoomRow.addView(smallButton("+", new Runnable() {
            @Override
            public void run() {
                changeZoom(10);
            }
        }));
        U.bg(zoomRow, U.round(0, 20), Palette.alpha(p.onSurface, 0.07f), 20);
        body.addView(zoomRow, U.fill());

        body.addView(actionRow(Icon.DESKTOP, "Версия для компьютера", new Runnable() {
            @Override
            public void run() {
                close();
                listener.onDesktopToggle();
            }
        }));
        body.addView(switchRow(Icon.SHIELD, "Реклама разрешена",
                !"off".equals(Store.siteSetting(c, host, "adblock")), new Runnable() {
                    @Override
                    public void run() {
                        boolean now = !"off".equals(Store.siteSetting(getContext(), host, "adblock"));
                        Store.setSiteSetting(getContext(), host, "adblock", now ? "off" : "on");
                        listener.onReload();
                    }
                }));
        body.addView(switchRow(Icon.GLOBE, "JavaScript",
                !"off".equals(Store.siteSetting(c, host, "js")), new Runnable() {
                    @Override
                    public void run() {
                        boolean now = !"off".equals(Store.siteSetting(getContext(), host, "js"));
                        Store.setSiteSetting(getContext(), host, "js", now ? "off" : "on");
                        listener.onReload();
                    }
                }));

        updateZoom();
        card.addView(body, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        super.show();
    }

    private void updateZoom() {
        int z = 100;
        try {
            String s = Store.siteSetting(getContext(), host, "zoom");
            if (!s.isEmpty()) z = Integer.parseInt(s);
        } catch (Throwable ignored) {
        }
        zoomLabel.setText(z + "%");
    }

    private void changeZoom(int delta) {
        int z = 100;
        try {
            String s = Store.siteSetting(getContext(), host, "zoom");
            if (!s.isEmpty()) z = Integer.parseInt(s);
        } catch (Throwable ignored) {
        }
        z = U.clamp(z + delta, 50, 250);
        Store.setSiteSetting(getContext(), host, "zoom", String.valueOf(z));
        if (web != null) web.getSettings().setTextZoom(z);
        updateZoom();
    }

    private View smallButton(String label, final Runnable action) {
        TextView v = U.text(getContext(), label, 17, p.onSurface, true);
        v.setGravity(Gravity.CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(U.dp(34), U.dp(34)));
        U.bg(v, U.round(p.cHigh, 17), Palette.alpha(p.onSurface, 0.08f), 17);
        Fx.press(v);
        v.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View view) {
                action.run();
            }
        });
        return v;
    }

    private View actionRow(int icon, String label, final Runnable action) {
        Context c = getContext();
        LinearLayout r = U.row(c);
        r.setPadding(U.dp(12), U.dp(13), U.dp(12), U.dp(13));
        r.addView(new Icon(c).type(icon).color(p.onSurfaceVariant),
                new LinearLayout.LayoutParams(U.dp(21), U.dp(21)));
        TextView t = U.text(c, label, 14.5f, p.onSurface);
        LinearLayout.LayoutParams lp = U.wrap();
        lp.leftMargin = U.dp(12);
        r.addView(t, lp);
        U.bg(r, U.round(0, 20), Palette.alpha(p.onSurface, 0.07f), 20);
        Fx.press(r);
        r.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
                action.run();
            }
        });
        return r;
    }

    /** Строка с переключателем: сохраняет теперь != раньше. */
    private View switchRow(int icon, String label, boolean initial, final Runnable action) {
        Context c = getContext();
        LinearLayout r = U.row(c);
        r.setPadding(U.dp(12), U.dp(12), U.dp(12), U.dp(12));
        r.addView(new Icon(c).type(icon).color(p.onSurfaceVariant),
                new LinearLayout.LayoutParams(U.dp(21), U.dp(21)));
        TextView t = U.text(c, label, 14.5f, p.onSurface);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = U.dp(12);
        r.addView(t, lp);
        FrameLayout dot = new FrameLayout(c);
        dot.setLayoutParams(new LinearLayout.LayoutParams(U.dp(18), U.dp(18)));
        dot.setBackground(U.round(initial ? p.primary : p.cHigh, 9));
        r.addView(dot);
        U.bg(r, U.round(0, 20), Palette.alpha(p.onSurface, 0.07f), 20);
        Fx.press(r);
        r.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
                show();
            }
        });
        return r;
    }
}
