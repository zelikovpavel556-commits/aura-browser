package com.zerkinl.aura;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Кнопки паузы/продолжения/отмены прямо в уведомлении о загрузке. */
public class DownloadActionReceiver extends BroadcastReceiver {

    public static final String PAUSE = "com.zerkinl.aura.DOWNLOAD_PAUSE";
    public static final String RESUME = "com.zerkinl.aura.DOWNLOAD_RESUME";
    public static final String CANCEL = "com.zerkinl.aura.DOWNLOAD_CANCEL";

    @Override
    public void onReceive(Context c, Intent intent) {
        if (intent == null) return;
        long id = intent.getLongExtra("id", -1);
        if (id < 0) return;
        AuraDownloads.get().init(c);
        String action = intent.getAction();
        if (PAUSE.equals(action)) {
            AuraDownloads.get().pause(id);
        } else if (RESUME.equals(action)) {
            AuraDownloads.get().resume(id);
            try {
                Intent i = new Intent(c, DownloadService.class);
                if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
                else c.startService(i);
            } catch (Throwable ignored) {
            }
        } else if (CANCEL.equals(action)) {
            AuraDownloads.get().cancel(id);
        }
    }
}
