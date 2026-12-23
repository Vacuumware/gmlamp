package app.gmlamp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

/** The 1x1 home-screen lamp. For now it always shows the grey (unknown) lamp. */
public final class LampWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setImageViewResource(R.id.lamp, R.drawable.lamp_grey);
        views.setViewVisibility(R.id.ring, View.GONE);
        views.setOnClickPendingIntent(R.id.root, openDashboard(context));
        manager.updateAppWidget(widgetIds, views);
    }

    private static PendingIntent openDashboard(Context context) {
        Uri dashboard = Uri.parse(context.getString(R.string.dashboard_url));
        Intent intent = new Intent(Intent.ACTION_VIEW, dashboard);
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }
}
