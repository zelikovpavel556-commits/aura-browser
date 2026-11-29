package com.zerkinl.aura;

import android.graphics.Bitmap;

/** Состояние одной вкладки. */
public class Tab {

    public final PageView page;
    public String title = "Новая вкладка";
    public String url = "";
    public Bitmap icon;
    public Bitmap thumb;
    public Tab opener;
    public boolean desktop;
    public String originalUa;
    public boolean loading;
    public int progress;
    public long created = System.currentTimeMillis();

    public Tab(PageView page) {
        this.page = page;
    }

    public boolean isHome() {
        return url == null || url.isEmpty() || url.equals("about:home") || url.equals("about:blank");
    }

    public String displayTitle() {
        if (isHome()) return "Новая вкладка";
        if (title != null && !title.trim().isEmpty()) return title.trim();
        return Store.host(url);
    }
}
