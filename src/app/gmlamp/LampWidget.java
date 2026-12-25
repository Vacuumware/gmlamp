package app.gmlamp;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

/** The 1x1 home-screen lamp: fetches gm's status and draws the lamp and ring. */
public final class LampWidget extends AppWidgetProvider {

    static final String PREFS_NAME = "gmlamp";
    static final String KEY_DASHBOARD_URL = "dashboard_url";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        // Covers add, updatePeriodMillis, and the home screen restoring widgets after a reboot,
        // which clears all alarms.
        scheduleRefresh(context);
        refresh(context, manager, widgetIds);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] widgetIds = manager.getAppWidgetIds(new ComponentName(context, LampWidget.class));
        switch (Refresh.onBroadcast(intent.getAction(), widgetIds.length)) {
            case DELEGATE:
                super.onReceive(context, intent);
                break;
            case CANCEL_ALARM:
                cancelRefresh(context);
                break;
            case REFRESH_ALL:
                refresh(context, manager, widgetIds);
                break;
        }
    }

    @Override
    public void onDisabled(Context context) {
        cancelRefresh(context);
    }

    // Inexact and non-waking: Android may batch or delay it, and holds it while the phone sleeps.
    // Setting it again with the same PendingIntent replaces the old alarm rather than adding one.
    private static void scheduleRefresh(Context context) {
        alarms(context).setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + Refresh.INTERVAL_MILLIS,
                Refresh.INTERVAL_MILLIS,
                refreshIntent(context));
    }

    private static void cancelRefresh(Context context) {
        alarms(context).cancel(refreshIntent(context));
    }

    private static AlarmManager alarms(Context context) {
        return (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    private static PendingIntent refreshIntent(Context context) {
        Intent intent = new Intent(context, LampWidget.class).setAction(Refresh.ACTION);
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private void refresh(Context context, AppWidgetManager manager, int[] widgetIds) {
        BroadcastReceiver.PendingResult pending = goAsync();
        Context appContext = context.getApplicationContext();
        // Begun before the URL is read, so a refresh started by a settings save uses the new URL
        // and supersedes every refresh still fetching the old one.
        int id = Refresh.begin();
        long deadline = SystemClock.elapsedRealtime() + Refresh.FETCH_DEADLINE_MILLIS;
        new Thread(() -> {
            try {
                String dashboardUrl = dashboardUrl(appContext);
                String body = fetchBody(GmUrl.statusUrl(dashboardUrl), deadline);
                Lamp lamp = Lamp.fromJson(body);
                synchronized (Refresh.LOCK) {
                    if (Refresh.isLatest(id)) {
                        manager.updateAppWidget(widgetIds, draw(appContext, lamp, dashboardUrl));
                    }
                }
            } finally {
                pending.finish();
            }
        }).start();
    }

    /** The status body, or null if neither attempt got one before the deadline. */
    private static String fetchBody(String statusUrl, long deadline) {
        String body = attempt(statusUrl, deadline);
        boolean unknown = Lamp.fromJson(body).kind == Lamp.Kind.UNKNOWN;
        if (!Refresh.shouldRetry(unknown, deadline - SystemClock.elapsedRealtime())) {
            return body;
        }
        try {
            Thread.sleep(Refresh.RETRY_PAUSE_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return body;
        }
        return attempt(statusUrl, deadline);
    }

    // The connect and read timeouts bound neither DNS nor the whole download, so the request runs
    // on a worker that is abandoned at the deadline. Its connection is closed to free a stuck
    // read; a worker stuck in DNS cannot be stopped and ends by itself, its result unread.
    private static String attempt(String statusUrl, long deadline) {
        AtomicReference<HttpURLConnection> connection = new AtomicReference<>();
        String[] body = new String[1];
        Thread worker = new Thread(() -> body[0] = get(statusUrl, connection));
        worker.setDaemon(true);
        worker.start();
        try {
            long remaining = deadline - SystemClock.elapsedRealtime();
            // join(0) would wait forever.
            if (remaining > 0) {
                worker.join(remaining);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (worker.isAlive()) {
            HttpURLConnection stuck = connection.get();
            if (stuck != null) {
                stuck.disconnect();
            }
            return null;
        }
        // join() returning with the worker dead makes its write to body[0] visible here.
        return body[0];
    }

    /** One GET: the UTF-8 body on 200, otherwise null. */
    private static String get(String statusUrl, AtomicReference<HttpURLConnection> published) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(statusUrl).openConnection();
            published.set(connection);
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(Refresh.ATTEMPT_TIMEOUT_MILLIS);
            connection.setReadTimeout(Refresh.ATTEMPT_TIMEOUT_MILLIS);
            // A redirect is a non-200 answer from gm and must show unknown, not the target's body.
            connection.setInstanceFollowRedirects(false);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            try (InputStream in = connection.getInputStream()) {
                return readUtf8(in);
            }
        } catch (Exception e) {
            return null;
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

    private static RemoteViews draw(Context context, Lamp lamp, String dashboardUrl) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setImageViewResource(R.id.lamp, lampDrawable(lamp.kind));
        views.setViewVisibility(R.id.ring, lamp.attention ? View.VISIBLE : View.GONE);
        views.setOnClickPendingIntent(R.id.root, openDashboard(context, dashboardUrl));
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

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** The stored Gitomat URL, or the default if none is stored or it is not valid. */
    static String dashboardUrl(Context context) {
        String fallback = context.getString(R.string.dashboard_url);
        String stored = prefs(context).getString(KEY_DASHBOARD_URL, fallback);
        return GmUrl.statusUrl(stored) == null ? fallback : stored;
    }

    // Shared by the widget tap and (later) every notification. Intents with different URLs give
    // different PendingIntents, so FLAG_UPDATE_CURRENT never rewrites one already handed out.
    // Intent filters match schemes case-sensitively, so "HTTPS://h/" must become "https://h/"
    // before a browser will resolve it.
    static PendingIntent openDashboard(Context context, String dashboardUrl) {
        Uri uri = Uri.parse(dashboardUrl).normalizeScheme();
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
