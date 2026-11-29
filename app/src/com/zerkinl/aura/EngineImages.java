package com.zerkinl.aura;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Картинки для движка Ауры: свой загрузчик и кэш. */
final class EngineImages {

    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>(28 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return Math.max(1, value.getByteCount() / 1024);
                }
            };
    private static final Map<String, float[]> SIZES = new HashMap<>();
    private static final Set<String> LOADING = new HashSet<>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);

    private EngineImages() {
    }

    static synchronized Bitmap get(String url) {
        return CACHE.get(url);
    }

    static synchronized float[] size(String url) {
        return SIZES.get(url);
    }

    /** Загрузить картинку; done вызовется в фоновом потоке. */
    static void load(final String url, final int targetW, final Runnable done) {
        synchronized (EngineImages.class) {
            if (CACHE.get(url) != null || LOADING.contains(url)) return;
            LOADING.add(url);
        }
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                byte[] data = AuraDownloads.fetchBytes(url, AuraDownloads.ua());
                Bitmap bm = decode(data, targetW);
                synchronized (EngineImages.class) {
                    LOADING.remove(url);
                    if (bm != null) {
                        CACHE.put(url, bm);
                        SIZES.put(url, new float[]{bm.getWidth(), bm.getHeight()});
                    }
                }
                if (done != null) done.run();
            }
        });
    }

    private static Bitmap decode(byte[] data, int targetW) {
        if (data == null || data.length == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            int w = Math.max(1, o.outWidth);
            int limit = Math.max(320, targetW * 2);
            while (w / sample > limit) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Throwable t) {
            return null;
        }
    }
}
