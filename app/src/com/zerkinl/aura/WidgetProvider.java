package com.zerkinl.aura;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Виджет «Аура»: тап → браузер. */
public class WidgetProvider extends AppWidgetProvider {

    private static final int REQUEST_CODE = 7319;

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        Palette p = Palette.build(context);
        for (int id : widgetIds) {
            RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.aura_widget);
            rv.setInt(R.id.aura_widget_root, "setBackgroundColor", p.primary);
            rv.setTextColor(R.id.aura_widget_label, p.onPrimary);
            rv.setTextColor(R.id.aura_widget_caption, Palette.alpha(p.onPrimary, 0.85f));

            Intent intent = new Intent(context, MainActivity.class);
            intent.setAction(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pending = PendingIntent.getActivity(context, REQUEST_CODE, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            rv.setOnClickPendingIntent(R.id.aura_widget_root, pending);

            Intent search = new Intent(context, MainActivity.class);
            search.setAction("com.zerkinl.aura.WIDGET_SEARCH");
            search.putExtra("focus_search", true);
            search.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(R.id.aura_widget_search,
                    PendingIntent.getActivity(context, REQUEST_CODE + 1, search,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

            Intent downloads = new Intent(context, MainActivity.class);
            downloads.setAction("com.zerkinl.aura.WIDGET_DOWNLOADS");
            downloads.putExtra("open_downloads", true);
            downloads.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(R.id.aura_widget_downloads,
                    PendingIntent.getActivity(context, REQUEST_CODE + 2, downloads,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

            int soft = Palette.alpha(p.onPrimary, 0.16f);
            rv.setInt(R.id.aura_widget_search, "setBackgroundColor", soft);
            rv.setInt(R.id.aura_widget_downloads, "setBackgroundColor", soft);
            rv.setTextColor(R.id.aura_widget_search, p.onPrimary);
            rv.setTextColor(R.id.aura_widget_downloads, p.onPrimary);
            manager.updateAppWidget(id, rv);
        }
    }
}
