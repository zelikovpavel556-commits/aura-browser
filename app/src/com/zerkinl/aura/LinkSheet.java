package com.zerkinl.aura;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Меню долгого нажатия на ссылку или картинку — как в Chrome. */
public class LinkSheet extends Sheet {

    public interface Listener {
        void onNewTab(String url);

        void onOpenHere(String url);

        void onCopy(String url);

        void onShare(String url);

        void onDownload(String url, boolean image);
    }

    private final Listener listener;

    public LinkSheet(Context c, Palette p, Listener l) {
        super(c, p);
        listener = l;
        setVisibility(GONE);
    }

    public void show(String url, boolean image) {
        show(image ? url : null, image ? null : url);
    }

    /**
     * Картинка и ссылка отдельно: у картинки внутри ссылки в меню
     * есть действия и для самой картинки, и для ссылки.
     */
    public void show(final String imageUrl, final String linkUrl) {
        final boolean hasImage = imageUrl != null && !imageUrl.isEmpty();
        final boolean hasLink = linkUrl != null && !linkUrl.isEmpty();
        if (!hasImage && !hasLink) return;

        card.removeAllViews();
        addHandle();

        Context c = getContext();
        LinearLayout body = U.col(c);
        body.setPadding(U.dp(14), U.dp(2), U.dp(14), U.navInset + U.dp(16));

        final String main = hasLink ? linkUrl : imageUrl;
        String host = Store.host(main);
        if (host.isEmpty()) host = hasImage ? "Картинка" : "Ссылка";

        TextView head = U.bold(c, host, 16, p.onSurface);
        head.setPadding(U.dp(10), U.dp(4), U.dp(10), 0);
        body.addView(head);

        TextView sub = U.text(c, main, 11.5f, p.onSurfaceVariant);
        sub.setPadding(U.dp(10), U.dp(4), U.dp(10), 0);
        U.singleLine(sub);
        body.addView(sub);

        View gap = new View(c);
        body.addView(gap, new LinearLayout.LayoutParams(1, U.dp(8)));

        if (hasImage) {
            body.addView(row(Icon.IMAGE, "Открыть изображение", new Runnable() {
                @Override
                public void run() {
                    listener.onOpenHere(imageUrl);
                }
            }));
            body.addView(row(Icon.DOWNLOAD, "Скачать изображение", new Runnable() {
                @Override
                public void run() {
                    listener.onDownload(imageUrl, true);
                }
            }));
            body.addView(row(Icon.COPY, "Скопировать адрес картинки", new Runnable() {
                @Override
                public void run() {
                    listener.onCopy(imageUrl);
                }
            }));
        }

        if (hasLink) {
            body.addView(row(Icon.OPEN, "Открыть ссылку", new Runnable() {
                @Override
                public void run() {
                    listener.onOpenHere(linkUrl);
                }
            }));
            body.addView(row(Icon.PLUS, "Открыть в новой вкладке", new Runnable() {
                @Override
                public void run() {
                    listener.onNewTab(linkUrl);
                }
            }));
            body.addView(row(Icon.COPY, "Скопировать ссылку", new Runnable() {
                @Override
                public void run() {
                    listener.onCopy(linkUrl);
                }
            }));
            body.addView(row(Icon.SHARE, "Поделиться", new Runnable() {
                @Override
                public void run() {
                    listener.onShare(linkUrl);
                }
            }));
        }

        card.addView(body, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        super.show();
    }

    private View row(int icon, String label, final Runnable action) {
        Context c = getContext();
        LinearLayout r = U.row(c);
        r.setPadding(U.dp(12), U.dp(13), U.dp(12), U.dp(13));
        Icon ic = new Icon(c).type(icon).color(p.onSurfaceVariant);
        r.addView(ic, new LinearLayout.LayoutParams(U.dp(22), U.dp(22)));
        TextView tv = U.text(c, label, 15, p.onSurface);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.leftMargin = U.dp(16);
        r.addView(tv, tlp);
        U.bg(r, U.round(0, 22), Palette.alpha(p.onSurface, 0.08f), 22);
        Fx.press(r);
        r.setOnClickListener(new OnClickListener() {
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
        return r;
    }
}
