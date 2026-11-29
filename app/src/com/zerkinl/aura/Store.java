package com.zerkinl.aura;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Всё, что нужно помнить между запусками. */
public final class Store {

    public static final String[] ENGINE_NAMES = {"Google", "Яндекс", "DuckDuck", "Bing"};
    private static final String[] ENGINE_URLS = {
            "https://www.google.com/search?q=",
            "https://yandex.ru/search/?text=",
            "https://duckduckgo.com/?q=",
            "https://www.bing.com/search?q="
    };

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("aura", Context.MODE_PRIVATE);
    }

    public static boolean bool(Context c, String key, boolean def) {
        return prefs(c).getBoolean(key, def);
    }

    public static void setBool(Context c, String key, boolean v) {
        prefs(c).edit().putBoolean(key, v).apply();
    }

    public static int visits(Context c) {
        return prefs(c).getInt("stat_visits", 0);
    }

    public static int sites(Context c) {
        try {
            return new org.json.JSONArray(prefs(c).getString("stat_sites", "[]")).length();
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void addVisit(Context c, String url) {
        String h = host(url);
        if (h.isEmpty()) return;
        prefs(c).edit().putInt("stat_visits", visits(c) + 1).apply();
        try {
            org.json.JSONArray a = new org.json.JSONArray(prefs(c).getString("stat_sites", "[]"));
            for (int i = 0; i < a.length(); i++) {
                if (h.equals(a.optString(i))) return;
            }
            a.put(h);
            prefs(c).edit().putString("stat_sites", a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int blocked(Context c) {
        return prefs(c).getInt("blocked_count", 0);
    }

    public static void addBlocked(Context c) {
        prefs(c).edit().putInt("blocked_count", blocked(c) + 1).apply();
    }

    public static int engine(Context c) {
        return clamp(prefs(c).getInt("engine", 0), 0, engines(c).size() - 1);
    }

    public static String searchUrl(Context c, String query) {
        java.util.List<String[]> e = engines(c);
        String tpl = e.get(engine(c))[1];
        String q;
        try {
            q = java.net.URLEncoder.encode(query, "UTF-8");
        } catch (Exception ex) {
            q = query.replace(" ", "+");
        }
        if (tpl.contains("{q}")) return tpl.replace("{q}", q);
        return tpl + q;
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
    /** Свои поисковики: имя + шаблон. {q} заменяется на запрос. */
    public static java.util.List<String[]> engines(Context c) {
        java.util.List<String[]> out = new ArrayList<>();
        String[] defName = ENGINE_NAMES;
        String[] defUrl = ENGINE_URLS;
        for (int i = 0; i < defName.length; i++) {
            out.add(new String[]{defName[i], defUrl[i]});
        }
        JSONArray a = array(c, "engines");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            out.add(new String[]{o.optString("name", "Поиск"), o.optString("url", "")});
        }
        return out;
    }

    public static void addEngine(Context c, String name, String url) {
        if (name == null || name.trim().isEmpty() || url == null || url.trim().isEmpty()) return;
        JSONArray a = array(c, "engines");
        try {
            a.put(new JSONObject().put("name", name.trim()).put("url", url.trim()));
        } catch (JSONException ignored) {
        }
        save(c, "engines", a);
    }

    public static void removeEngine(Context c, int customIndex) {
        JSONArray a = array(c, "engines");
        if (customIndex < 0 || customIndex >= a.length()) return;
        a.remove(customIndex);
        save(c, "engines", a);
    }

    public static String engineName(Context c) {
        java.util.List<String[]> e = engines(c);
        int i = engine(c);
        return e.get(i)[0];
    }

    public static String pin(Context c) {
        return prefs(c).getString("pin", "");
    }

    public static void setPin(Context c, String pin) {
        prefs(c).edit().putString("pin", pin == null ? "" : pin).apply();
    }

    public static boolean isProtected(Context c, String url) {
        String h = host(url);
        if (h.isEmpty()) return false;
        JSONArray a = array(c, "protected_sites");
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i);
            if (!s.isEmpty() && (h.equals(s) || h.endsWith("." + s))) return true;
        }
        return false;
    }

    public static void addProtected(Context c, String site) {
        String h = host(site);
        if (h.isEmpty()) return;
        JSONArray a = array(c, "protected_sites");
        for (int i = 0; i < a.length(); i++) {
            if (h.equals(a.optString(i))) return;
        }
        a.put(h);
        save(c, "protected_sites", a);
    }

    public static void removeProtected(Context c, String site) {
        JSONArray a = array(c, "protected_sites");
        JSONArray out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            if (!site.equals(a.optString(i))) out.put(a.optString(i));
        }
        save(c, "protected_sites", out);
    }

    public static java.util.List<String> protectedSites(Context c) {
        java.util.List<String> out = new ArrayList<>();
        JSONArray a = array(c, "protected_sites");
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    public static String siteSetting(Context c, String host, String key) {
        if (host == null) return "";
        JSONObject root = siteRoot(c);
        JSONObject o = root.optJSONObject(host);
        return o == null ? "" : o.optString(key, "");
    }

    public static void setSiteSetting(Context c, String host, String key, String value) {
        if (host == null || host.isEmpty()) return;
        JSONObject root = siteRoot(c);
        JSONObject o = root.optJSONObject(host);
        if (o == null) {
            o = new JSONObject();
            try {
                root.put(host, o);
            } catch (JSONException ignored) {
                return;
            }
        }
        try {
            if (value == null || value.isEmpty()) o.remove(key);
            else o.put(key, value);
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString("site_settings", root.toString()).apply();
    }

    private static JSONObject siteRoot(Context c) {
        try {
            return new JSONObject(prefs(c).getString("site_settings", "{}"));
        } catch (Throwable t) {
            return new JSONObject();
        }
    }


    public static final class Item {
        public String url;
        public String title;
        public long time;
        public String folder = "";

        public Item(String url, String title, long time) {
            this.url = url;
            this.title = title;
            this.time = time;
        }
    }

    private static JSONArray array(Context c, String key) {
        try {
            return new JSONArray(prefs(c).getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static void save(Context c, String key, JSONArray a) {
        prefs(c).edit().putString(key, a.toString()).apply();
    }

    public static List<Item> list(Context c, String key) {
        JSONArray a = array(c, key);
        List<Item> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Item item = new Item(o.optString("url"), o.optString("title"), o.optLong("time"));
            item.folder = o.optString("folder", "");
            out.add(item);
        }
        return out;
    }

    public static List<Item> history(Context c) {
        return list(c, "history");
    }

    public static List<Item> favorites(Context c) {
        return list(c, "favorites");
    }

    public static void addHistory(Context c, String url, String title) {
        if (url == null || url.isEmpty() || url.startsWith("about:")) return;
        JSONArray a = array(c, "history");
        JSONArray out = new JSONArray();
        try {
            out.put(new JSONObject().put("url", url).put("title", title == null ? url : title)
                    .put("time", System.currentTimeMillis()));
        } catch (JSONException ignored) {
        }
        for (int i = 0; i < a.length() && i < 300; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (url.equals(o.optString("url"))) continue;
            out.put(o);
        }
        save(c, "history", out);
    }

    public static void clearHistory(Context c) {
        save(c, "history", new JSONArray());
    }

    public static void removeHistory(Context c, String url) {
        JSONArray a = array(c, "history");
        JSONArray out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (url.equals(o.optString("url"))) continue;
            out.put(o);
        }
        save(c, "history", out);
    }

    public static boolean isFavorite(Context c, String url) {
        for (Item i : favorites(c)) {
            if (i.url.equals(url)) return true;
        }
        return false;
    }

    public static void toggleFavorite(Context c, String url, String title) {
        JSONArray a = array(c, "favorites");
        JSONArray out = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (url.equals(o.optString("url"))) {
                removed = true;
                continue;
            }
            out.put(o);
        }
        if (!removed) {
            try {
                out.put(new JSONObject().put("url", url).put("title", title == null ? url : title)
                        .put("time", System.currentTimeMillis()));
            } catch (JSONException ignored) {
            }
        }
        save(c, "favorites", out);
    }

    public static void setFavoriteFolder(Context c, String url, String folder) {
        JSONArray a = array(c, "favorites");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (url.equals(o.optString("url"))) {
                try {
                    o.put("folder", folder == null ? "" : folder);
                } catch (JSONException ignored) {
                }
            }
        }
        save(c, "favorites", a);
    }

    public static void removeFavorite(Context c, String url) {
        JSONArray a = array(c, "favorites");
        JSONArray out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (url.equals(o.optString("url"))) continue;
            out.put(o);
        }
        save(c, "favorites", out);
    }

    /** Самые посещаемые хосты — для плиток на домашней. */
    public static List<Item> topSites(Context c) {
        List<Item> hist = history(c);
        Collections.sort(hist, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                return a.time < b.time ? 1 : (a.time > b.time ? -1 : 0);
            }
        });
        List<Item> out = new ArrayList<>();
        List<String> hosts = new ArrayList<>();
        for (Item i : hist) {
            String host = host(i.url);
            if (host.isEmpty() || hosts.contains(host)) continue;
            hosts.add(host);
            out.add(i);
            if (out.size() >= 8) break;
        }
        return out;
    }

    public static String host(String url) {
        try {
            String u = url;
            int p = u.indexOf("://");
            if (p >= 0) u = u.substring(p + 3);
            int s = u.indexOf('/');
            if (s >= 0) u = u.substring(0, s);
            if (u.startsWith("www.")) u = u.substring(4);
            return u;
        } catch (Exception e) {
            return "";
        }
    }
}
