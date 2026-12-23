package app.gmlamp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** The 1x1 home-screen lamp: fetches gm's status and draws the lamp and ring. */
public final class LampWidget extends AppWidgetProvider {

    private static final int TIMEOUT_MILLIS = 4000;

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        BroadcastReceiver.PendingResult pending = goAsync();
        Context appContext = context.getApplicationContext();
        new Thread(() -> {
            try {
                Lamp lamp = fetchLamp(appContext.getString(R.string.status_url));
                manager.updateAppWidget(widgetIds, draw(appContext, lamp));
            } finally {
                pending.finish();
            }
        }).start();
    }

    private static Lamp fetchLamp(String statusUrl) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(statusUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            // A redirect is a non-200 answer from gm and must show unknown, not the target's body.
            connection.setInstanceFollowRedirects(false);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return Lamp.unknown();
            }
            try (InputStream in = connection.getInputStream()) {
                return Lamp.fromJson(readUtf8(in));
            }
        } catch (Exception e) {
            return Lamp.unknown();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // InputStream.readAllBytes needs API 33; minSdk is 26.
    private static String readUtf8(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static RemoteViews draw(Context context, Lamp lamp) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setImageViewResource(R.id.lamp, lampDrawable(lamp.kind));
        views.setViewVisibility(R.id.ring, lamp.attention ? View.VISIBLE : View.GONE);
        views.setOnClickPendingIntent(R.id.root, openDashboard(context));
        return views;
    }

    private static int lampDrawable(Lamp.Kind kind) {
        switch (kind) {
            case RUNNING:
                return R.drawable.lamp_green;
            case IDLE:
                return R.drawable.lamp_red;
            default:
                return R.drawable.lamp_grey;
        }
    }

    private static PendingIntent openDashboard(Context context) {
        Uri dashboard = Uri.parse(context.getString(R.string.dashboard_url));
        Intent intent = new Intent(Intent.ACTION_VIEW, dashboard);
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }
}
