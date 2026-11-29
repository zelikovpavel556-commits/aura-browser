package com.zerkinl.aura;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Тема из ZIP: параметры в theme.json, картинки для отдельных элементов
 * и рядом с каждой картинкой — JSON с её настройками.
 *
 * Всё просто: имя файла картинки = элемент интерфейса (background, home,
 * address, navbar, menu, tile), а одноимённый .json уточняет параметры.
 */
public final class Theme {

    public static final String[] SLOTS = {"background", "home", "address", "navbar", "menu", "tile"};

    public static final String[] SLOT_NAMES = {
            "Фон приложения", "Новая вкладка", "Адресная строка",
            "Нижняя панель", "Меню", "Плитки сайтов"
    };

    public String id = "";
    public String name = "Своя тема";
    public String author = "";
    public float radius = 1f;
    public float opacity = 1f;
    public float border = 0f;
    public int bgStyle = 0;
    public boolean dark = false;
    public String font = "";

    private File dir;
    private Typeface base;
    private boolean fontTried;
    private final HashMap<String, Slot> slots = new HashMap<>();

    private static final HashMap<String, Theme> CACHE = new HashMap<>();
    private static final Paint COVER = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static Theme active;

    private Theme() {
    }

    /** Одна картинка темы и её настройки. */
    public static final class Slot {
        public String target;
        public File file;
        public float alpha = 1f;
        public float overlay = 0.25f;
        private Bitmap bmp;

        public Bitmap bitmap() {
            if (bmp == null && file != null) bmp = decode(file);
            return bmp;
        }
    }

    // ---------------------------------------------------------------- хранение

    public static File root(Context c) {
        File d = new File(c.getFilesDir(), "themes");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String activeId(Context c) {
        return Store.prefs(c).getString("theme_custom", "");
    }

    public static Theme active() {
        return active;
    }

    public static void setActive(Context c) {
        active = load(c, activeId(c));
    }

    public static void activate(Context c, String id) {
        String clean = id == null ? "" : id;
        Store.prefs(c).edit().putString("theme_custom", clean).apply();
        active = load(c, clean);
    }

    public static List<Theme> list(Context c) {
        List<Theme> out = new ArrayList<>();
        File[] dirs = root(c).listFiles();
        if (dirs == null) return out;
        for (File d : dirs) {
            if (!d.isDirectory()) continue;
            Theme t = load(c, d.getName());
            if (t != null) out.add(t);
        }
        Collections.sort(out, new Comparator<Theme>() {
            @Override
            public int compare(Theme a, Theme b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    public static Theme load(Context c, String id) {
        if (id == null || id.isEmpty()) return null;
        Theme cached = CACHE.get(id);
        if (cached != null) return cached;
        File d = new File(root(c), id);
        if (!new File(d, "theme.json").exists()) return null;
        try {
            Theme t = parse(d, id);
            CACHE.put(id, t);
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    public static void forget(String id) {
        CACHE.remove(id);
    }

    public static void remove(Context c, String id) {
        CACHE.remove(id);
        if (id != null && id.equals(activeId(c))) activate(c, "");
        if (id == null) return;
        delete(new File(root(c), id));
    }

    private static Theme parse(File dir, String id) throws Exception {
        Theme t = new Theme();
        t.id = id;
        t.dir = dir;
        JSONObject o = new JSONObject(read(new File(dir, "theme.json")));
        String n = o.optString("name", "").trim();
        t.name = n.isEmpty() ? id : n;
        t.author = o.optString("author", "").trim();
        t.radius = clamp((float) o.optDouble("radius", 1), 0f, 2f);
        t.opacity = clamp((float) o.optDouble("opacity", 1), 0.05f, 1f);
        t.border = clamp((float) o.optDouble("border", 0), 0f, 4f);
        t.bgStyle = style(o.optString("style", "aura"));
        t.dark = o.optBoolean("dark", false);
        t.font = o.optString("font", "").trim();
        t.scan();
        return t;
    }

    private void scan() {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.isFile()) continue;
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            if (dot <= 0) continue;
            String ext = n.substring(dot + 1).toLowerCase(Locale.US);
            if (!(ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg")
                    || ext.equals("webp"))) continue;

            String baseName = n.substring(0, dot);
            Slot s = new Slot();
            s.file = f;
            s.target = baseName.toLowerCase(Locale.US);

            File side = new File(dir, baseName + ".json");
            if (side.exists()) {
                try {
                    JSONObject o = new JSONObject(read(side));
                    String tg = o.optString("target", "").trim().toLowerCase(Locale.US);
                    if (!tg.isEmpty()) s.target = tg;
                    s.alpha = clamp((float) o.optDouble("alpha", 1), 0f, 1f);
                    s.overlay = clamp((float) o.optDouble("overlay", 0.25), 0f, 1f);
                } catch (Exception ignored) {
                }
            }
            if (!isSlot(s.target)) continue;
            if (!slots.containsKey(s.target)) slots.put(s.target, s);
        }
    }

    public static boolean isSlot(String target) {
        for (String s : SLOTS) if (s.equals(target)) return true;
        if (target != null && target.startsWith("icon_")) {
            return Icon.hasName(target.substring(5));
        }
        return false;
    }

    /** Значок для кнопки: тема может заменить любую иконку. */
    public static Bitmap icon(int type) {
        Theme t = active;
        if (t == null) return null;
        String name = Icon.name(type);
        if (name == null) return null;
        Slot s = t.slots.get("icon_" + name);
        return s == null ? null : s.bitmap();
    }

    public Slot slot(String target) {
        return slots.get(target);
    }

    public boolean has(String target) {
        Slot s = slots.get(target);
        return s != null && s.bitmap() != null;
    }

    /** Картинка элемента; null — значит, тема этот элемент не трогает. */
    public Drawable image(String target, float radiusDp, Palette p) {
        Slot s = slots.get(target);
        if (s == null) return null;
        Bitmap b = s.bitmap();
        if (b == null) return null;
        int overlay = p == null ? 0 : Palette.alpha(p.background, s.overlay);
        return new ThemeImage(b, U.dpf(radiusDp), overlay, (int) (s.alpha * 255));
    }

    public static Drawable bg(String target, float radiusDp, Palette p) {
        Theme t = active;
        return t == null ? null : t.image(target, radiusDp, p);
    }

    public Typeface typeface() {
        if (!fontTried) {
            fontTried = true;
            base = loadFont();
        }
        return base;
    }

    private Typeface loadFont() {
        if (font == null || font.isEmpty()) return null;
        try {
            String low = font.toLowerCase(Locale.US);
            if (low.endsWith(".ttf") || low.endsWith(".otf")) {
                File f = new File(dir, font);
                if (f.exists()) return Typeface.createFromFile(f);
                return null;
            }
            return Typeface.create(font, Typeface.NORMAL);
        } catch (Throwable e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- импорт

    public static Theme importZip(Context c, InputStream in, String fallback) throws Exception {
        String id = "t" + System.currentTimeMillis();
        File dir = new File(root(c), id);
        if (!dir.mkdirs()) throw new Exception("Не удалось создать папку темы");
        try {
            unzip(in, dir);
            flatten(dir);
            if (!new File(dir, "theme.json").exists()) {
                throw new Exception("В архиве нет theme.json");
            }
            Theme t;
            try {
                t = parse(dir, id);
            } catch (Exception e) {
                throw new Exception("theme.json не читается");
            }
            if (t.name.equals(id) && fallback != null && !fallback.trim().isEmpty()) {
                t.name = fallback.trim();
            }
            CACHE.put(id, t);
            return t;
        } catch (Exception e) {
            delete(dir);
            throw e;
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static void unzip(InputStream in, File dir) throws Exception {
        ZipInputStream z = new ZipInputStream(in);
        byte[] buf = new byte[8192];
        long total = 0;
        int count = 0;
        String base = dir.getCanonicalPath();
        ZipEntry e;
        while ((e = z.getNextEntry()) != null) {
            String name = e.getName().replace('\\', '/');
            if (name.isEmpty()) continue;
            if (name.contains("..") || name.startsWith("/")) continue;
            if (name.contains("__MACOSX") || name.contains("/.")) continue;

            File out = new File(dir, name);
            if (!out.getCanonicalPath().startsWith(base)) continue;

            if (e.isDirectory()) {
                out.mkdirs();
                continue;
            }
            if (++count > 80) throw new Exception("В архиве слишком много файлов");
            File parent = out.getParentFile();
            if (parent != null) parent.mkdirs();

            FileOutputStream fo = new FileOutputStream(out);
            int r;
            while ((r = z.read(buf)) > 0) {
                total += r;
                if (total > 40L * 1024 * 1024) {
                    fo.close();
                    throw new Exception("Архив больше 40 МБ");
                }
                fo.write(buf, 0, r);
            }
            fo.close();
        }
    }

    /** В архиве может быть одна папка сверху — поднимаем её содержимое. */
    private static void flatten(File dir) {
        if (new File(dir, "theme.json").exists()) return;
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (!k.isDirectory()) continue;
            if (!new File(k, "theme.json").exists()) continue;
            File[] inner = k.listFiles();
            if (inner == null) return;
            for (File f : inner) f.renameTo(new File(dir, f.getName()));
            k.delete();
            return;
        }
    }

    // ---------------------------------------------------------------- пример

    public static String exportExample(Context c) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(bo);
        put(z, "theme.json", (
                "{\n" +
                        "  \"name\": \"Пример\",\n" +
                        "  \"author\": \"Аура\",\n" +
                        "  \"radius\": 0.85,\n" +
                        "  \"opacity\": 0.86,\n" +
                        "  \"border\": 0.8,\n" +
                        "  \"style\": \"glass\",\n" +
                        "  \"dark\": true,\n" +
                        "  \"font\": \"sans-serif\"\n" +
                        "}\n").getBytes("UTF-8"));
        put(z, "background.png", png(exampleBackground()));
        put(z, "background.json", (
                "{\n  \"target\": \"background\",\n  \"alpha\": 1.0,\n  \"overlay\": 0.35\n}\n")
                .getBytes("UTF-8"));
        put(z, "navbar.png", png(exampleBar()));
        put(z, "navbar.json", (
                "{\n  \"target\": \"navbar\",\n  \"alpha\": 1.0,\n  \"overlay\": 0.2\n}\n")
                .getBytes("UTF-8"));
        put(z, "icon_home.png", png(exampleIcon()));
        put(z, "icon_home.json", (
                "{\n  \"target\": \"icon_home\",\n  \"alpha\": 1.0\n}\n")
                .getBytes("UTF-8"));
        put(z, "README.txt", readme().getBytes("UTF-8"));
        z.close();

        String file = "AuraThemeExample.zip";
        save(c, file, "application/zip", bo.toByteArray());
        return file;
    }

    private static void put(ZipOutputStream z, String name, byte[] data) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(data);
        z.closeEntry();
    }

    private static byte[] png(Bitmap b) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        b.recycle();
        return o.toByteArray();
    }

    private static Bitmap exampleBackground() {
        int w = 720, h = 1280;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, 0xFF1B2A4A, 0xFF0B1220,
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setColor(0x33FFFFFF);
        c.drawCircle(w * 0.78f, h * 0.16f, w * 0.36f, p);
        p.setColor(0x2200D0FF);
        c.drawCircle(w * 0.2f, h * 0.86f, w * 0.46f, p);
        return b;
    }

    private static Bitmap exampleBar() {
        int w = 720, h = 160;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, 0xFF2A3F63, 0xFF16233A,
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setColor(0x1AFFFFFF);
        c.drawRect(0, 0, w, 3, p);
        return b;
    }

    private static Bitmap exampleIcon() {
        int s = 128;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF7CE7FF);
        android.graphics.Path roof = new android.graphics.Path();
        roof.moveTo(64, 18);
        roof.lineTo(116, 62);
        roof.lineTo(96, 62);
        roof.lineTo(96, 110);
        roof.lineTo(32, 110);
        roof.lineTo(32, 62);
        roof.lineTo(12, 62);
        roof.close();
        c.drawPath(roof, p);
        p.setColor(0xFF101828);
        c.drawRect(54, 78, 74, 110, p);
        return b;
    }

    private static String readme() {
        return "Тема для Ауры\n"
                + "==============\n\n"
                + "Внутри ZIP:\n"
                + "  theme.json       — параметры темы\n"
                + "  <элемент>.png    — картинка элемента\n"
                + "  <элемент>.json   — настройки этой картинки\n\n"
                + "Элементы: background, home, address, navbar, menu, tile.\n"
                + "Значки: icon_home, icon_back, icon_search, icon_menu и другие —\n"
                + "любая кнопка браузера.\n\n"
                + "Подробнее — в браузере: Настройки → Скины → Как сделать свою тему.\n";
    }

    // ---------------------------------------------------------------- запись в Загрузки

    private static void save(Context c, String name, String mime, byte[] data) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = c.getContentResolver();
            // Один и тот же файл: старую копию убираем, чтобы не плодить «(1)».
            try {
                String dir = Environment.DIRECTORY_DOWNLOADS + "/";
                Cursor cur = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.MediaColumns._ID},
                        MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                                + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                        new String[]{name, dir}, null);
                if (cur != null) {
                    while (cur.moveToNext()) {
                        cr.delete(android.content.ContentUris.withAppendedId(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(0)),
                                null, null);
                    }
                    cur.close();
                }
            } catch (Throwable ignored) {
            }

            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new Exception("Не удалось сохранить файл");
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new Exception("Не удалось сохранить файл");
            os.write(data);
            os.close();
        } else {
            File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!d.exists()) d.mkdirs();
            File f = new File(d, name);
            if (f.exists()) f.delete();
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(data);
            fo.close();
        }
    }

    // ---------------------------------------------------------------- мелочи

    public static void drawCover(Canvas c, Bitmap b, float left, float top, float w, float h, int alpha) {
        if (b == null || w <= 0 || h <= 0) return;
        float scale = Math.max(w / b.getWidth(), h / b.getHeight());
        float bw = b.getWidth() * scale, bh = b.getHeight() * scale;
        float x = left + (w - bw) / 2f, y = top + (h - bh) / 2f;
        COVER.setAlpha(alpha);
        c.drawBitmap(b, null, new RectF(x, y, x + bw, y + bh), COVER);
    }

    private static int style(String s) {
        String v = s == null ? "" : s.toLowerCase(Locale.US);
        if (v.equals("glass")) return 1;
        if (v.equals("flat") || v.equals("paper")) return 2;
        if (v.equals("neon")) return 3;
        return 0;
    }

    private static Bitmap decode(File f) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int max = Math.max(o.outWidth, o.outHeight);
            int sample = 1;
            while (max / sample > 1200) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
        } catch (Throwable e) {
            return null;
        }
    }

    private static String read(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int r;
        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        in.close();
        return new String(out.toByteArray(), "UTF-8");
    }

    private static void delete(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) delete(k);
        }
        f.delete();
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
