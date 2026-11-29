package com.zerkinl.aura;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;

/** Держит процесс с загрузками живым даже после закрытия браузера. */
public class DownloadService extends Service {

    private static final int ID = 1001;
    private static final String CHANNEL = "aura_download";
    private final Handler handler = new Handler();
    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            if (!AuraDownloads.get().hasActive()) {
                stopSelf();
                return;
            }
            updateNotification();
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        AuraDownloads.get().init(this);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(
                    Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try {
                    nm.createNotificationChannel(new NotificationChannel(
                            CHANNEL, "Загрузки Ауры", NotificationManager.IMPORTANCE_LOW));
                } catch (Throwable ignored) {
                }
            }
        }
        startForeground(ID, buildNotification());
        handler.postDelayed(check, 3000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        AuraDownloads.get().init(this);
        handler.removeCallbacks(check);
        handler.postDelayed(check, 1500);
        return START_STICKY;
    }

    private void updateNotification() {
        try {
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE))
                    .notify(ID, buildNotification());
        } catch (Throwable ignored) {
        }
    }

    private Notification buildNotification() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(R.mipmap.ic_launcher);
        b.setContentTitle("Аура загружает файлы");
        java.util.List<AuraDownloads.Entry> list = AuraDownloads.get().list();
        int running = 0;
        long done = 0;
        long total = 0;
        String name = null;
        for (AuraDownloads.Entry e : list) {
            if (e.status != AuraDownloads.RUNNING) continue;
            running++;
            done += e.done;
            total += e.total;
            if (name == null) name = e.name;
        }
        String text;
        if (running == 0) {
            text = "Завершение…";
        } else if (running == 1) {
            text = name == null ? "Загрузка" : name;
            if (total > 0) text += " · " + Math.round(100f * done / total) + "%";
        } else {
            text = running + " файла одновременно";
        }
        b.setContentText(text);
        b.setOngoing(true);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        b.setContentIntent(PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), flags));
        return b.build();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(check);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
