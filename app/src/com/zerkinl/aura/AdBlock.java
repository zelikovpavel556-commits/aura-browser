package com.zerkinl.aura;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.Locale;

/** Фильтр рекламы: домены из assets + подозрительные пути. */
public final class AdBlock {

    private static final HashSet<String> DOMAINS = new HashSet<>();
    private static final String[] PATH_BAD = {
            "/ads/", "/ad/", "advert", "banner", "adsbygoogle",
            "ad_banner", "popunder", "/click?"
    };

    private AdBlock() {
    }

    public static void init(Context c) {
        if (DOMAINS.isEmpty()) {
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(
                        c.getAssets().open("ad_domains.txt"), "UTF-8"));
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim().toLowerCase(Locale.US);
                    if (!line.isEmpty()) DOMAINS.add(line);
                }
                r.close();
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean isBlocked(String url) {
        return isBlocked(null, url);
    }

    public static boolean isBlocked(Context c, String url) {
        if (url == null || DOMAINS.isEmpty()) return false;
        if (c != null) {
            String host = "";
            try {
                host = Uri.parse(url).getHost();
            } catch (Throwable ignored) {
            }
            if (host != null && "off".equals(Store.siteSetting(c, host, "adblock"))) return false;
        }
        String low = url.toLowerCase(Locale.US);
        String host = "";
        try {
            host = Uri.parse(url).getHost();
        } catch (Throwable ignored) {
        }
        if (host == null) host = "";
        host = host.toLowerCase(Locale.US);
        for (String d : DOMAINS) {
            if (d.indexOf('/') >= 0) continue;
            if (host.equals(d) || host.endsWith("." + d)) return true;
        }
        String path = low;
        int q = path.indexOf('?');
        if (q > 0) path = path.substring(0, q);
        for (String s : PATH_BAD) {
            if (path.contains(s)) return true;
        }
        return false;
    }
}
