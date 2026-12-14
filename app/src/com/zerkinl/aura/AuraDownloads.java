package com.zerkinl.aura;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;

/** Свой менеджер загрузок: сегменты, пауза, уведомления и честная история. */
public final class AuraDownloads {

    public static final int PENDING = 0;
    public static final int RUNNING = 1;
    public static final int PAUSED = 2;
    public static final int SUCCESSFUL = 3;
    public static final int FAILED = 4;
    public static final int CANCELLED = 5;

    private static final String KEY = "aura_downloads_v2";
    private static final String CHANNEL = "aura_download";
    private static AuraDownloads instance;

    public static final class Entry {
        public long id;
        public String url;
        public String ua;
        public String name;
        public String mime;
        public String path;
        public String tempPath;
        public Uri uri;
        public volatile long total;
        public volatile long done;
        public long time;
        public volatile int status;
        public String error;
        public transient volatile boolean cancelled;
        public transient volatile boolean paused;
        public transient volatile boolean resuming;
        public transient volatile boolean ranges;
        public transient long[] chunkStart;
        public transient long[] chunkEnd;
        public transient long[] chunkDone;
        public transient boolean[] blockDone;
        public transient long[] blockBytes;
        public transient volatile boolean fullFallback;
        public transient java.util.concurrent.atomic.AtomicLong nextBlock;
        public transient java.io.RandomAccessFile raf;
        public transient int blocks;
        public transient long blockSize;
        public transient Thread[] workers;
        public transient Thread thread;
        /** Тело ответа, который уже скачал Gecko: сохраняем напрямую. */
        public transient java.io.InputStream stream;
    }

    private final List<Entry> entries = new ArrayList<>();
    private Context app;
    private long nextId = 1;
    private long lastNotify;

    public static synchronized AuraDownloads get() {
        if (instance == null) instance = new AuraDownloads();
        return instance;
    }

    public synchronized void init(Context c) {
        if (app != null) return;
        app = c.getApplicationContext();
        load();
    }

    public synchronized List<Entry> list() {
        List<Entry> out = new ArrayList<>(entries);
        java.util.Collections.sort(out, new java.util.Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return a.id < b.id ? 1 : (a.id == b.id ? 0 : -1);
            }
        });
        return out;
    }

    private synchronized Entry find(long id) {
        for (Entry e : entries) if (e.id == id) return e;
        return null;
    }

    public synchronized boolean hasActive() {
        for (Entry e : entries) {
            if (e.status == RUNNING) return true;
        }
        return false;
    }

    /** Загрузка HTML для движка Ауры — минуя системный WebView. */
    public static String fetchHtml(String url, String ua) {
        try {
            Entry tmp = new Entry();
            tmp.url = url;
            tmp.ua = ua;
            Response resp = client().newCall(buildRequest(tmp, null)).execute();
            try {
                if (resp.code() < 200 || resp.code() >= 300) return null;
                return resp.body().string();
            } finally {
                resp.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    /** USER_AGENT собственного сетевого стека (без WebView). */
    public static String ua() {
        String abi = android.os.Build.SUPPORTED_ABIS.length > 0
                ? android.os.Build.SUPPORTED_ABIS[0] : "unknown";
        return "Mozilla/5.0 (Android " + android.os.Build.VERSION.RELEASE
                + "; Mobile; rv:161.0) Gecko/161.0 Firefox/161.0 Aura/1.5";
    }

    /** Сырые байты по ссылке — для картинок движка. */
    public static byte[] fetchBytes(String url, String ua) {
        try {
            Entry tmp = new Entry();
            tmp.url = url;
            tmp.ua = ua;
            Response resp = client().newCall(buildRequest(tmp, null)).execute();
            try {
                if (resp.code() < 200 || resp.code() >= 300) return null;
                long len = resp.body().contentLength();
                if (len > 12L * 1024 * 1024) return null;
                return resp.body().bytes();
            } finally {
                resp.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public Entry enqueue(String url, String ua, String contentDisposition, String mime) {
        final Entry e = new Entry();
        synchronized (this) {
            e.id = nextId++;
            e.url = url;
            e.ua = ua;
            e.name = fileName(contentDisposition, url, extFor(mime), "aura_download");
            e.mime = mime == null ? "application/octet-stream" : mime;
            e.time = System.currentTimeMillis();
            e.status = PENDING;
            entries.add(0, e);
            save();
        }
        run(e);
        return e;
    }

    /**
     * Ответ, который браузерный движок уже получил (например, PDF после формы
     * или с куками). Просто сохраняем его тело — заново по ссылке не ходим,
     * иначе вместо файла скачивается страница.
     */
    public Entry addStream(final InputStream body, String contentDisposition,
                           String mime, String sourceUrl, long length) {
        final Entry e = new Entry();
        synchronized (this) {
            e.id = nextId++;
            e.url = sourceUrl == null ? "" : sourceUrl;
            // длина из заголовков движка: без неё вес и проценты не показывались
            // до первой паузы, потому что поток уже открыт и заголовков у нас нет
            e.total = Math.max(0, length);
            e.name = fileName(contentDisposition, sourceUrl, extFor(mime), "aura_download");
            e.mime = mime == null ? "application/octet-stream" : mime;
            e.time = System.currentTimeMillis();
            e.status = PENDING;
            e.stream = body;
            entries.add(0, e);
            save();
        }
        run(e);
        return e;
    }

    /** Тело ответа → временный файл → обычное сохранение. */
    private void copyStream(Entry e) {
        InputStream in = e.stream;
        try {
            synchronized (this) {
                e.status = RUNNING;
                save();
            }
            createTarget(e);
            // размер уже известен из заголовков движка — показываем его сразу,
            // а не после первой сотни килобайт
            notifyProgress(e, false);
            OutputStream out = openOutput(e);
            try {
                byte[] buf = new byte[262144];
                int r;
                long done = 0;
                long last = 0;
                while ((r = in.read(buf)) != -1) {
                    if (e.cancelled || e.paused) break;
                    out.write(buf, 0, r);
                    done += r;
                    e.done = done;
                    long now = System.currentTimeMillis();
                    if (now - last > 300) {
                        last = now;
                        notifyProgress(e, false);
                    }
                }
            } finally {
                out.close();
            }
            if (e.cancelled) {
                deleteFile(e);
                return;
            }
            if (e.paused) {
                e.status = PAUSED;
                synchronized (this) {
                    save();
                }
                deleteFile(e);
                e.uri = null;
                e.path = null;
                notifyProgress(e, false);
                return;
            }
            finish(e);
        } catch (Throwable t) {
            if (!e.cancelled && !e.paused) {
                e.status = FAILED;
                e.error = t.getMessage() == null ? "Ошибка загрузки" : t.getMessage();
                synchronized (this) {
                    save();
                }
                notifyDone(e);
            }
        } finally {
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
            e.stream = null;
        }
    }

    /** Уже сохранённый файл (data: URL) — добавляем как готовую запись. */
    public Entry addSaved(String name, String mime, byte[] data) {
        Entry e = new Entry();
        synchronized (this) {
            e.id = nextId++;
            e.url = "";
            e.name = name;
            e.mime = mime == null ? "application/octet-stream" : mime;
            e.time = System.currentTimeMillis();
            e.status = PENDING;
            entries.add(0, e);
        }
        try {
            createTarget(e);
            // размер уже известен из заголовков движка — показываем его сразу,
            // а не после первой сотни килобайт
            notifyProgress(e, false);
            OutputStream out = openOutput(e);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            e.done = data.length;
            finish(e);
        } catch (Throwable t) {
            e.status = FAILED;
            e.error = String.valueOf(t.getMessage());
            synchronized (this) {
                save();
            }
            notifyDone(e);
        }
        return e;
    }

    private void run(final Entry e) {
        e.thread = new Thread(new Runnable() {
            @Override
            public void run() {
                process(e);
            }
        }, "aura-download-" + e.id);
        e.thread.setDaemon(true);
        e.thread.start();
    }

    /** Пауза: потоки аккуратно остановятся, недокачанные куски останутся. */
    public synchronized void pauseAll() {
        for (Entry e : entries) {
            if (e.status == RUNNING) pause(e.id);
        }
    }

    public void resumeAll() {
        // Список собираем под монитором, а resume() зовём уже без него:
        // resume ждёт потоки, а им нужен тот же монитор.
        final ArrayList<Long> ids = new ArrayList<>();
        synchronized (this) {
            for (Entry e : entries) {
                if (e.status == PAUSED) ids.add(e.id);
            }
        }
        for (long id : ids) resume(id);
    }

    /** Пауза: потоки аккуратно остановятся, недокачанные куски останутся. */
    public synchronized void pause(long id) {
        Entry e = find(id);
        if (e == null || e.status != RUNNING) return;
        e.paused = true;
        e.status = PAUSED;
        save();
        notifyProgress(e, false);
    }

    public void resume(long id) {
        final Entry e;
        final Thread[] old;
        synchronized (this) {
            e = find(id);
            if (e == null || e.status != PAUSED) return;
            old = e.workers;
        }
        // Ждём, пока потоки от паузы реально остановятся, иначе начнём
        // писать в те же куски одновременно. Ждём БЕЗ монитора: потоки
        // внутри notifyThrottled берут этот же монитор, и join под ним
        // замораживал интерфейс на 1,5 секунды на каждый поток.
        if (old != null) {
            for (Thread t : old) {
                try {
                    if (t != null) t.join(1500);
                } catch (InterruptedException ignored) {
                }
            }
        }
        synchronized (this) {
            if (e.status != PAUSED) return; // пока ждали, могли отменить
            if (e.blockDone != null && e.blockSize > 0) {
                long sum = 0;
                for (int i = 0; i < e.blockDone.length; i++) {
                    if (e.blockDone[i]) {
                        long start = i * e.blockSize;
                        long end = Math.min(start + e.blockSize - 1, e.total - 1);
                        sum += end - start + 1;
                    }
                }
                e.done = sum;
                e.nextBlock = new java.util.concurrent.atomic.AtomicLong(0);
            }
            e.paused = false;
            e.cancelled = false;
            e.resuming = true;
            e.status = RUNNING;
            save();
            run(e);
            notifyProgress(e, true);
        }
    }

    public synchronized void cancel(long id) {
        Entry e = find(id);
        if (e == null) return;
        e.cancelled = true;
        e.paused = false;
        e.status = CANCELLED;
        if (e.thread != null) e.thread.interrupt();
        save();
        deleteFile(e);
        deleteTemps(e);
        deleteTemp(e);
        notifyDone(e);
    }

    /** Удалить запись и, если нужно, сам файл. */
    public synchronized void remove(long id, boolean deleteFile) {
        Entry e = find(id);
        if (e == null) return;
        e.cancelled = true;
        if (e.thread != null) e.thread.interrupt();
        entries.remove(e);
        save();
        deleteTemps(e);
        deleteTemp(e);
        if (deleteFile) deleteFile(e);
        NotificationManager nm = manager();
        if (nm != null) nm.cancel((int) e.id);
    }

    /** Очистить историю, оставив файлы. */
    public synchronized void clearHistory() {
        for (Entry e : entries) {
            e.cancelled = true;
            if (e.thread != null) e.thread.interrupt();
            NotificationManager nm = manager();
            if (nm != null) nm.cancel((int) e.id);
        }
        entries.clear();
        save();
    }

    // ---------------------------------------------------------------- скачивание

    private void process(Entry e) {
        if (e.stream != null) {
            copyStream(e);
            return;
        }
        Response probe = null;
        final boolean resuming = e.resuming;
        byte[] head = new byte[24];
        int hn = 0;
        try {
            synchronized (this) {
                e.status = RUNNING;
                e.paused = false;
                save();
            }
            probe = openResponse(e, "bytes=0-0");
            int code = probe.code();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);

            String cr = probe.header("Content-Range");
            boolean ranges = code == 206 && cr != null && cr.indexOf('/') > 0;
            long total = ranges
                    ? parseLong(cr.substring(cr.lastIndexOf('/') + 1))
                    : parseLong(probe.header("Content-Length"));
            String ctype = cleanMime(probe.header("Content-Type"));
            String cd = probe.header("Content-Disposition");

            hn = readHead(probe.body().byteStream(), head);
            probe.close();
            probe = null;
            String detected = detect(head, hn, ctype, cd, e.url);

            // Расширение из имени файла важнее «магического» типа: APK — это
            // тоже ZIP, но называть его .zip неправильно.
            String explicit = dispositionName(cd);
            if (explicit == null || explicit.isEmpty()) explicit = urlName(e.url);
            String explicitExt = null;
            if (explicit != null) {
                int dot = explicit.lastIndexOf('.');
                if (dot > 0) explicitExt = explicit.substring(dot).toLowerCase(Locale.US);
            }
            String ext = explicitExt != null && !explicitExt.equals(".bin")
                    ? explicitExt : extFor(detected);
            String resultMime = detected;
            if (".apk".equals(explicitExt)) {
                resultMime = "application/vnd.android.package-archive";
            } else if (ext != null && !ext.equals(extFor(detected))) {
                String byExt = mimeForExt(ext);
                if (byExt != null) resultMime = byExt;
            }

            e.name = fileName(cd, e.url, ext, e.name);
            e.mime = resultMime;
            e.total = total > 0 ? total : 0;
            e.ranges = ranges;

            if (!resuming || (e.uri == null && e.path == null)) createTarget(e);
            e.resuming = false;
            notifyProgress(e, true);

            if (ranges && e.total > 512 * 1024) {
                segmented(e, head, hn, resuming);
            } else {
                single(e, head, hn);
            }
            if (e.status == FAILED && e.done <= 0 && fallbackSingle(e, head, hn)) return;
        } catch (Throwable t) {
            if (!e.cancelled && !e.paused) {
                e.error = t.getMessage() == null ? "Ошибка загрузки" : t.getMessage();
                if (e.done <= 0 && fallbackSingle(e, head, hn)) return;
                e.status = FAILED;
                synchronized (this) {
                    save();
                }
                notifyDone(e);
                deleteTemp(e);
                deleteTemps(e);
            }
        } finally {
            if (probe != null) probe.close();
        }
    }

    /** Если параллельный путь не сработал — честная загрузка в один поток. */
    private boolean fallbackSingle(Entry e, byte[] head, int hn) {
        try {
            if (e.path == null) createTarget(e);
            e.error = null;
            e.fullFallback = false;
            single(e, head, hn);
            if (e.status == SUCCESSFUL) return true;
        } catch (Throwable t) {
        }
        return fallbackPlain(e);
    }

    /** Последний откат: обычный HttpURLConnection, без OkHttp и без range. */
    private boolean fallbackPlain(Entry e) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(e.url).openConnection();
            con.setRequestMethod("GET");
            con.setConnectTimeout(20000);
            con.setReadTimeout(20000);
            con.setInstanceFollowRedirects(true);
            if (e.ua != null) con.setRequestProperty("User-Agent", e.ua);
            int code = con.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            if (e.path == null) createTarget(e);
            InputStream in = con.getInputStream();
            OutputStream out = openOutput(e);
            byte[] buf = new byte[65536];
            int r;
            long done = 0;
            while ((r = in.read(buf)) != -1) {
                if (e.cancelled || e.paused) break;
                out.write(buf, 0, r);
                done += r;
                e.done = done;
                notifyThrottled(e);
            }
            out.close();
            in.close();
            con.disconnect();
            con = null;
            if (e.cancelled || e.paused) return false;
            finish(e);
            return e.status == SUCCESSFUL;
        } catch (Throwable t) {
            e.error = t.getMessage() == null ? "Ошибка загрузки" : t.getMessage();
            return false;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private void single(Entry e, byte[] head, int hn) throws IOException {
        Response resp = openResponse(e, null);
        InputStream in = null;
        OutputStream out = null;
        try {
            int code = resp.code();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            in = resp.body().byteStream();
            out = openOutput(e);
            byte[] buf = new byte[131072];
            e.done = 0;
            int r;
            while ((r = in.read(buf)) != -1) {
                if (e.cancelled || e.paused) break;
                out.write(buf, 0, r);
                e.done += r;
                notifyThrottled(e);
            }
            out.flush();
            out.close();
            out = null;
            if (e.cancelled) {
                deleteFile(e);
                return;
            }
            if (e.paused) {
                e.status = PAUSED;
                synchronized (this) {
                    save();
                }
                deleteFile(e);
                // цели больше нет: при «Продолжить» создадим её заново,
                // иначе финальная запись шла бы в удалённую строку MediaStore
                e.uri = null;
                e.path = null;
                notifyProgress(e, false);
                return;
            }
            finish(e);
        } finally {
            if (out != null) try { out.close(); } catch (Throwable ignored) {}
            if (in != null) try { in.close(); } catch (Throwable ignored) {}
            resp.close();
        }
    }

    private void segmented(final Entry e, byte[] head, int hn, boolean resuming) throws Exception {
        long MB = 1024L * 1024L;
        int threads = e.total > 50 * MB ? 16
                : (e.total > 12 * MB ? 12
                : (e.total > 4 * MB ? 8
                : (e.total > MB ? 6 : 4)));
        long block = e.total > 50 * MB ? 512 * 1024 : MB;
        int blocks = (int) Math.min(Integer.MAX_VALUE, (e.total + block - 1) / block);
        boolean reuse = resuming && e.blockDone != null
                && e.blockDone.length == blocks && e.blockSize == block;
        if (reuse) {
            e.blocks = blocks;
        } else {
            e.blockSize = block;
            e.blocks = blocks;
            e.blockDone = new boolean[blocks];
            e.blockBytes = new long[blocks];
            e.nextBlock = new java.util.concurrent.atomic.AtomicLong(0);
            e.done = 0;
        }
        if (e.blockBytes == null || e.blockBytes.length != blocks) {
            e.blockBytes = new long[blocks];
        }
        e.fullFallback = false;

        e.raf = new java.io.RandomAccessFile(e.tempPath, "rw");
        e.raf.setLength(e.total);
        Thread[] ws = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            ws[i] = new Thread(new Runnable() {
                @Override
                public void run() {
                    worker(e);
                }
            }, "aura-part-" + e.id + "-" + i);
            ws[i].setDaemon(true);
            ws[i].start();
        }
        e.workers = ws;
        for (Thread t : ws) {
            t.join();
        }
        try {
            e.raf.close();
        } catch (Throwable ignored) {
        }
        e.raf = null;

        if (e.cancelled) {
            deleteFile(e);
            return;
        }
        if (e.paused) {
            e.status = PAUSED;
            synchronized (this) {
                save();
            }
            notifyProgress(e, false);
            return;
        }
        if (e.fullFallback) {
            // Сервер проигнорировал Range — докачиваем одним потоком с нуля.
            single(e, head, hn);
            return;
        }

        // Недокачанные блоки пробуем ещё раз — обычно это рваное соединение.
        for (int attempt = 0; attempt < 3; attempt++) {
            boolean bad = false;
            for (boolean done : e.blockDone) {
                if (!done) {
                    bad = true;
                    break;
                }
            }
            if (!bad) break;
            java.io.RandomAccessFile retry = null;
            try {
                retry = new java.io.RandomAccessFile(e.tempPath, "rw");
                byte[] buf = new byte[131072];
                for (int i = 0; i < e.blocks; i++) {
                    if (e.cancelled || e.paused || e.fullFallback) break;
                    if (!e.blockDone[i]) fetchBlock(e, i, retry, buf);
                }
            } catch (Throwable ignored) {
            } finally {
                if (retry != null) try { retry.close(); } catch (Throwable ignored) {}
            }
            if (e.fullFallback) {
                single(e, head, hn);
                return;
            }
            if (e.cancelled || e.paused) return;
        }

        long completed = 0;
        for (int i = 0; i < e.blocks; i++) {
            long len = Math.min(e.blockSize, e.total - i * e.blockSize);
            completed += Math.min(Math.max(0, e.blockBytes[i]), len);
        }
        if (completed < e.total - 1024) {
            if (completed <= 0 && fallbackSingle(e, head, hn)) return;
            e.status = FAILED;
            e.error = "Часть файла не докачалась";
            synchronized (this) {
                save();
            }
            notifyDone(e);
            deleteTemp(e);
            return;
        }
        try {
            java.io.RandomAccessFile trim = new java.io.RandomAccessFile(e.tempPath, "rw");
            try {
                trim.setLength(e.total);
            } finally {
                trim.close();
            }
        } catch (Throwable ignored) {
        }
        finish(e);
    }

    /** Каждый поток берёт следующий свободный блок — все работают до самого конца. */
    private void worker(Entry e) {
        java.io.RandomAccessFile raf = e.raf;
        byte[] buf = new byte[131072];
        try {
            while (!e.cancelled && !e.paused && !e.fullFallback) {
                long idx = e.nextBlock.getAndIncrement();
                if (idx >= e.blocks) break;
                int i = (int) idx;
                if (e.blockDone[i]) continue;
                fetchBlock(e, i, raf, buf);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Один блок; возвращает true, если он докачан целиком. */
    private boolean fetchBlock(Entry e, int i, java.io.RandomAccessFile raf, byte[] buf) {
        long start = i * e.blockSize;
        long end = Math.min(start + e.blockSize - 1, e.total - 1);
        long expected = end - start + 1;
        Response resp = null;
        InputStream in = null;
        try {
            resp = openResponse(e, "bytes=" + start + "-" + end);
            int code = resp.code();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            if (code == 200) {
                e.fullFallback = true;
                return false;
            }
            in = resp.body().byteStream();
            long written = 0;
            int r;
            while ((r = in.read(buf)) != -1) {
                if (e.cancelled || e.paused) break;
                int take = r;
                if (written + take > expected) take = (int) (expected - written);
                if (take <= 0) break;
                synchronized (raf) {
                    raf.seek(start + written);
                    raf.write(buf, 0, take);
                }
                written += take;
                synchronized (e) {
                    e.done += take;
                }
                notifyThrottled(e);
                if (take < r) break;
            }
            if (e.cancelled || e.paused) return false;
            // повтор блока мог записать меньше прошлой попытки — берём лучшее,
            // иначе итоговая проверка ложно ругалась «часть не докачалась»
            e.blockBytes[i] = Math.max(e.blockBytes[i], written);
            boolean ok = written >= expected;
            e.blockDone[i] = ok;
            return ok;
        } catch (Throwable t) {
            if (!e.cancelled && !e.paused) {
                e.error = t.getMessage() == null ? "Ошибка" : t.getMessage();
            }
            e.blockDone[i] = false;
            return false;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable ignored) {}
            if (resp != null) resp.close();
        }
    }

    private void finish(Entry e) {
        try {
            InputStream in = new FileInputStream(e.tempPath);
            OutputStream out = finalOutput(e);
            try {
                byte[] buf = new byte[262144];
                int r;
                while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
            } finally {
                in.close();
                out.close();
            }
            e.total = new File(e.tempPath).length();
            e.done = e.total;
            e.time = System.currentTimeMillis();
            e.status = SUCCESSFUL;
            e.error = null;
            deleteTemp(e);
        } catch (Throwable t) {
            e.status = FAILED;
            e.error = t.getMessage() == null ? "Ошибка сохранения" : t.getMessage();
        }
        synchronized (this) {
            save();
        }
        scan(e);
        notifyDone(e);
    }

    private void scan(Entry e) {
        if (e.path == null || app == null) return;
        try {
            MediaScannerConnection.scanFile(app, new String[]{e.path},
                    new String[]{e.mime == null ? "*/*" : e.mime}, null);
        } catch (Throwable ignored) {
        }
    }

    private static OkHttpClient client;

    private static synchronized OkHttpClient client() {
        if (client == null) {
            client = new OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .writeTimeout(20, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .protocols(Arrays.asList(Protocol.HTTP_2, Protocol.HTTP_1_1))
                    .connectionPool(new ConnectionPool(16, 5, TimeUnit.MINUTES))
                    .build();
        }
        return client;
    }

    private static Response openResponse(Entry e, String range) throws IOException {
        return client().newCall(buildRequest(e, range)).execute();
    }

    private static Request buildRequest(Entry e, String range) {
        Request.Builder b = new Request.Builder().url(e.url);
        if (e.ua != null) b.header("User-Agent", e.ua);
        try {
            String cookie = CookieManager.getInstance().getCookie(e.url);
            if (cookie != null && !cookie.isEmpty()) b.header("Cookie", cookie);
        } catch (Throwable ignored) {
        }
        b.header("Accept-Encoding", "identity");
        if (range != null) b.header("Range", range);
        return b.build();
    }

    private static int readHead(InputStream in, byte[] buf) throws IOException {
        int total = 0;
        while (total < buf.length) {
            int r = in.read(buf, total, buf.length - total);
            if (r < 0) break;
            total += r;
        }
        return total;
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable t) {
            return -1;
        }
    }

    private void createTarget(Entry e) throws IOException {
        File tmpDir = new File(app.getCacheDir(), "dl");
        if (!tmpDir.exists()) tmpDir.mkdirs();
        e.tempPath = new File(tmpDir, e.id + ".full").getAbsolutePath();

        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, e.name);
            v.put(MediaStore.Downloads.MIME_TYPE,
                    e.mime == null ? "application/octet-stream" : e.mime);
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = app.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("Не удалось создать файл");
            e.uri = uri;
            e.path = null;
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, uniqueName(dir, e.name));
            e.path = f.getAbsolutePath();
            e.name = f.getName();
            e.uri = Uri.fromFile(f);
        }
    }

    private static String uniqueName(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return name;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            String candidate = base + " (" + i + ")" + ext;
            if (!new File(dir, candidate).exists()) return candidate;
        }
        return name;
    }

    /** Временный файл в приватном кэше — туда пишут все потоки. */
    private OutputStream openOutput(Entry e) throws IOException {
        if (e.tempPath == null) throw new IOException("Нет пути для записи");
        return new FileOutputStream(e.tempPath);
    }

    /** Финальная запись в MediaStore (или прямо в файл на старых Android). */
    private OutputStream finalOutput(Entry e) throws IOException {
        if (e.uri != null && "content".equals(e.uri.getScheme())) {
            OutputStream out = app.getContentResolver().openOutputStream(e.uri);
            if (out == null) throw new IOException("Не удалось открыть файл");
            return out;
        }
        if (e.path != null) return new FileOutputStream(e.path);
        throw new IOException("Нет пути для записи");
    }

    private void deleteTemp(Entry e) {
        try {
            if (e.tempPath != null) new File(e.tempPath).delete();
        } catch (Throwable ignored) {
        }
    }

    private void deleteTemps(Entry e) {
        try {
            File tmp = new File(app.getCacheDir(), "dl");
            File[] files = tmp.listFiles();
            if (files == null) return;
            String prefix = e.id + ".";
            for (File f : files) {
                if (f.getName().startsWith(prefix)) f.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private void deleteFile(Entry e) {
        try {
            if (e.path != null) new File(e.path).delete();
            else if (e.uri != null && "content".equals(e.uri.getScheme())) {
                app.getContentResolver().delete(e.uri, null, null);
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- уведомления

    private NotificationManager manager() {
        return app == null ? null
                : (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private void channel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = manager();
        if (nm == null) return;
        try {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "Загрузки Ауры", NotificationManager.IMPORTANCE_LOW));
        } catch (Throwable ignored) {
        }
    }

    private void notifyThrottled(Entry e) {
        long now = System.currentTimeMillis();
        if (now - lastNotify < 700) return;
        synchronized (this) {
            lastNotify = now;
        }
        notifyProgress(e, true);
    }

    private void notifyProgress(Entry e, boolean ongoing) {
        if (app == null) return;
        try {
            channel();
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(app, CHANNEL)
                    : new Notification.Builder(app);
            b.setSmallIcon(R.mipmap.ic_launcher);
            b.setContentTitle(e.name);
            String text;
            if (e.status == PAUSED) text = "Пауза · " + size(e.done);
            else if (e.status == RUNNING) text = e.total > 0
                    ? Math.min(100, Math.round(100f * e.done / e.total)) + "% · "
                    + size(e.done) + " из " + size(e.total)
                    : size(e.done);
            else text = "Загрузка";
            b.setContentText(text);
            if (e.total > 0) {
                b.setProgress(100, Math.min(100, Math.round(100f * e.done / e.total)), false);
            } else {
                b.setProgress(0, 0, true);
            }
            b.setOngoing(ongoing && e.status == RUNNING);
            b.setAutoCancel(!ongoing);
            PendingIntent pi = PendingIntent.getActivity(app, 1,
                    new Intent(app, MainActivity.class), pendingFlags());
            b.setContentIntent(pi);

            boolean running = e.status == RUNNING;
            Intent pauseIntent = new Intent(app, DownloadActionReceiver.class);
            pauseIntent.setAction(running ? DownloadActionReceiver.PAUSE
                    : DownloadActionReceiver.RESUME);
            pauseIntent.putExtra("id", e.id);
            PendingIntent pausePi = PendingIntent.getBroadcast(app,
                    (int) (e.id * 3 + 10), pauseIntent, pendingFlags());
            b.addAction(new Notification.Action.Builder(
                    running ? android.R.drawable.ic_media_pause
                            : android.R.drawable.ic_media_play,
                    running ? "Пауза" : "Продолжить", pausePi).build());

            Intent cancelIntent = new Intent(app, DownloadActionReceiver.class);
            cancelIntent.setAction(DownloadActionReceiver.CANCEL);
            cancelIntent.putExtra("id", e.id);
            PendingIntent cancelPi = PendingIntent.getBroadcast(app,
                    (int) (e.id * 3 + 11), cancelIntent, pendingFlags());
            b.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, "Отмена", cancelPi).build());

            manager().notify((int) e.id, b.build());
        } catch (Throwable ignored) {
        }
    }

    private void notifyDone(Entry e) {
        if (app == null) return;
        try {
            channel();
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(app, CHANNEL)
                    : new Notification.Builder(app);
            b.setSmallIcon(R.mipmap.ic_launcher);
            if (e.status == SUCCESSFUL) {
                b.setContentTitle("Загрузка завершена");
                b.setContentText(e.name);
            } else if (e.status == FAILED) {
                b.setContentTitle("Ошибка загрузки");
                b.setContentText(e.name);
            } else {
                b.setContentTitle("Загрузка отменена");
                b.setContentText(e.name);
            }
            b.setAutoCancel(true);
            PendingIntent pi = PendingIntent.getActivity(app, 1,
                    new Intent(app, MainActivity.class), pendingFlags());
            b.setContentIntent(pi);
            manager().notify((int) e.id, b.build());
        } catch (Throwable ignored) {
        }
    }

    private static int pendingFlags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    private static String size(long bytes) {
        if (bytes <= 0) return "0 Б";
        String[] u = {"Б", "КБ", "МБ", "ГБ"};
        int i = 0;
        double v = bytes;
        while (v >= 1024 && i < 3) {
            v /= 1024;
            i++;
        }
        return (v >= 10 || i == 0 ? Math.round(v) : Math.round(v * 10) / 10.0) + " " + u[i];
    }

    // ---------------------------------------------------------------- имена и типы

    private static String cleanMime(String m) {
        if (m == null) return null;
        String s = m.trim();
        int semi = s.indexOf(';');
        if (semi > 0) s = s.substring(0, semi);
        s = s.trim();
        String low = s.toLowerCase(Locale.US);
        if (low.isEmpty() || low.contains("octet-stream") || low.contains("binary")) return null;
        return s;
    }

    public static String fileName(String disp, String url, String ext, String fallback) {
        String raw = dispositionName(disp);
        if (raw == null || raw.isEmpty()) raw = urlName(url);
        if (raw == null || raw.isEmpty()) raw = fallback;
        if (raw == null || raw.isEmpty()) raw = "aura_download";
        String gotExt = ext;
        int dot = raw.lastIndexOf('.');
        if (gotExt == null || gotExt.isEmpty()) {
            gotExt = dot > 0 ? raw.substring(dot) : "";
        } else if (dot > 0) {
            raw = raw.substring(0, dot);
        }
        raw = raw.replace('/', '_').replace('\\', '_')
                .replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim();
        if (raw.isEmpty()) raw = "aura_download";
        return raw + gotExt;
    }

    private static String urlName(String url) {
        if (url == null || url.startsWith("data:")) return null;
        try {
            String path = new URL(url).getPath();
            if (path == null) return null;
            String seg = path.substring(path.lastIndexOf('/') + 1);
            return seg.isEmpty() ? null : Uri.decode(seg);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String dispositionName(String d) {
        if (d == null) return null;
        String low = d.toLowerCase(Locale.US);
        int star = low.indexOf("filename*=");
        if (star >= 0) {
            String v = d.substring(star + 10).trim();
            int semi = v.indexOf(';');
            if (semi >= 0) v = v.substring(0, semi);
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                v = v.substring(1, v.length() - 1);
            }
            int q = v.indexOf('\'');
            int q2 = v.indexOf('\'', q + 1);
            if (q >= 0 && q2 > q) v = v.substring(q2 + 1);
            try {
                v = Uri.decode(v);
            } catch (Throwable ignored) {
            }
            return v.isEmpty() ? null : v;
        }
        int i = low.indexOf("filename=");
        if (i >= 0) {
            String v = d.substring(i + 9).trim();
            int semi = v.indexOf(';');
            if (semi >= 0) v = v.substring(0, semi);
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                v = v.substring(1, v.length() - 1);
            }
            return v.isEmpty() ? null : v;
        }
        return null;
    }

    private static String detect(byte[] b, int n, String ctype, String disp, String url) {
        String magic = null;
        if (n >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) {
            magic = "image/jpeg";
        } else if (n >= 4 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            magic = "image/png";
        } else if (n >= 4 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') {
            magic = "image/gif";
        } else if (n >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            magic = "image/webp";
        } else if (n >= 4 && b[0] == 0x50 && b[1] == 0x4b
                && (b[2] == 0x03 || b[2] == 0x05)) {
            magic = "application/zip";
        } else if (n >= 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') {
            magic = "application/pdf";
        } else if (n >= 8 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            magic = "video/mp4";
        } else if (n >= 2 && b[0] == 'B' && b[1] == 'M') {
            magic = "image/bmp";
        }
        if (magic != null) return magic;
        if (ctype != null) return ctype;
        String dispName = dispositionName(disp);
        String raw = dispName != null ? dispName : urlName(url);
        if (raw != null) {
            int dot = raw.lastIndexOf('.');
            if (dot > 0) {
                String m = mimeForExt(raw.substring(dot).toLowerCase(Locale.US));
                if (m != null) return m;
            }
        }
        return "application/octet-stream";
    }

    public static String extFor(String mime) {
        if (mime == null) return null;
        String m = mime.toLowerCase(Locale.US);
        if (m.contains("jpeg") || m.contains("jpg")) return ".jpg";
        if (m.contains("png")) return ".png";
        if (m.contains("webp")) return ".webp";
        if (m.contains("gif")) return ".gif";
        if (m.contains("bmp")) return ".bmp";
        if (m.contains("heic") || m.contains("heif")) return ".heic";
        if (m.contains("svg")) return ".svg";
        if (m.contains("zip")) return ".zip";
        if (m.contains("rar")) return ".rar";
        if (m.contains("7z")) return ".7z";
        if (m.contains("tar")) return ".tar";
        if (m.contains("gzip")) return ".gz";
        if (m.contains("pdf")) return ".pdf";
        if (m.contains("mp4")) return ".mp4";
        if (m.contains("webm")) return ".webm";
        if (m.contains("mpeg") || m.contains("mp3")) return ".mp3";
        if (m.contains("ogg")) return ".ogg";
        if (m.contains("wav")) return ".wav";
        if (m.contains("m4a")) return ".m4a";
        if (m.contains("html") || m.contains("htm")) return ".html";
        if (m.contains("javascript")) return ".js";
        if (m.contains("css")) return ".css";
        if (m.contains("json")) return ".json";
        if (m.contains("text/")) return ".txt";
        return null;
    }

    private static String mimeForExt(String ext) {
        if (ext.equals(".apk")) return "application/vnd.android.package-archive";
        if (ext.equals(".jpg") || ext.equals(".jpeg")) return "image/jpeg";
        if (ext.equals(".png")) return "image/png";
        if (ext.equals(".webp")) return "image/webp";
        if (ext.equals(".gif")) return "image/gif";
        if (ext.equals(".zip")) return "application/zip";
        if (ext.equals(".pdf")) return "application/pdf";
        if (ext.equals(".mp4")) return "video/mp4";
        if (ext.equals(".mp3")) return "audio/mpeg";
        if (ext.equals(".txt")) return "text/plain";
        if (ext.equals(".html") || ext.equals(".htm")) return "text/html";
        return null;
    }

    // ---------------------------------------------------------------- хранение

    private synchronized void save() {
        if (app == null) return;
        try {
            JSONArray a = new JSONArray();
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("url", e.url == null ? "" : e.url);
                o.put("ua", e.ua == null ? "" : e.ua);
                o.put("name", e.name == null ? "" : e.name);
                o.put("mime", e.mime == null ? "" : e.mime);
                o.put("path", e.path == null ? "" : e.path);
                o.put("uri", e.uri == null ? "" : e.uri.toString());
                o.put("total", e.total);
                o.put("done", e.done);
                o.put("time", e.time);
                o.put("status", e.status);
                o.put("error", e.error == null ? "" : e.error);
                a.put(o);
            }
            Store.prefs(app).edit().putString(KEY, a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private void load() {
        String raw = Store.prefs(app).getString(KEY, "");
        if (raw == null || raw.isEmpty()) return;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.id = o.optLong("id");
                e.url = o.optString("url");
                e.ua = o.optString("ua");
                e.name = o.optString("name");
                e.mime = o.optString("mime");
                e.path = o.optString("path");
                String u = o.optString("uri");
                e.uri = u.isEmpty() ? null : Uri.parse(u);
                e.total = o.optLong("total");
                e.done = o.optLong("done");
                e.time = o.optLong("time");
                e.status = o.optInt("status", FAILED);
                e.error = o.optString("error");
                if (e.status == RUNNING || e.status == PENDING) e.status = FAILED;
                entries.add(e);
                if (e.id >= nextId) nextId = e.id + 1;
            }
        } catch (Throwable ignored) {
        }
    }
}
