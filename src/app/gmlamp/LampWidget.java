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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/** The 1x1 home-screen lamp: fetches gm's status and draws the lamp and ring. */
public final class LampWidget extends AppWidgetProvider {

    static final String PREFS_NAME = "gmlamp";
    static final String KEY_DASHBOARD_URL = "dashboard_url";

    // Alert settings, written by SettingsActivity.
    static final String KEY_NOTIFY_IDLE = "notify_idle";
    static final String KEY_IDLE_GRACE_MIN = "idle_grace_min";
    static final String KEY_NOTIFY_UNREACHABLE = "notify_unreachable";
    static final String KEY_UNREACHABLE_GRACE_MIN = "unreachable_grace_min";
    static final String KEY_NOTIFY_ACTION = "notify_action";

    // Alert state, written only by the alert step and clearAlerts.
    private static final String KEY_IDLE_SINCE = "idle_since";
    private static final String KEY_IDLE_NOTIFIED = "idle_notified";
    private static final String KEY_UNREACHABLE_SINCE = "unreachable_since";
    private static final String KEY_UNREACHABLE_NOTIFIED = "unreachable_notified";
    private static final String KEY_ACTION_NOTIFIED = "action_notified";
    private static final String KEY_PASSED_SINCE = "passed_since";
    private static final String KEY_ALERT_URL = "alert_url";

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
                clearAlerts(context);
                break;
            case REFRESH_ALL:
                refresh(context, manager, widgetIds);
                break;
        }
    }

    @Override
    public void onDisabled(Context context) {
        cancelRefresh(context);
        clearAlerts(context);
    }

    // Alerts are only checked when a widget refreshes, so with no widget left they would go
    // stale; clear them instead.
    private static void clearAlerts(Context context) {
        // Supersedes every refresh still fetching, so none of them can post after this.
        Refresh.begin();
        synchronized (Refresh.LOCK) {
            Notices.cancelAll(context);
            saveAlertState(prefs(context), new Alerts.State());
        }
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
                        updateAlerts(appContext, dashboardUrl, body, lamp);
                    }
                }
            } finally {
                pending.finish();
            }
        }).start();
    }

    /** Posts and cancels the alerts for this refresh's result. Called inside the lock, latest refresh only. */
    private static void updateAlerts(Context context, String dashboardUrl, String body, Lamp lamp) {
        SharedPreferences prefs = prefs(context);
        Alerts.Settings settings = alertSettings(prefs);
        Alerts.State stored = alertState(prefs);
        List<String> runs = Runs.needingYou(body);
        Set<Alerts.Kind> postable = Notices.postable(context);
        Alerts.Decision decision = Alerts.decide(settings, stored, dashboardUrl, lamp.kind, runs,
                postable, System.currentTimeMillis());
        Alerts.State state = decision.state;
        for (Alerts.Change change : decision.changes) {
            if (!change.post) {
                Notices.cancel(context, change.kind);
                continue;
            }
            try {
                Notices.post(context, change.kind, change.text, dashboardUrl);
            } catch (RuntimeException e) {
                // For example the permission was revoked since postable(): it was not sent, so
                // the next refresh must try again.
                state = Alerts.postFailed(state, change);
            }
        }
        saveAlertState(prefs, state);
    }

    private static Alerts.Settings alertSettings(SharedPreferences prefs) {
        return new Alerts.Settings(
                prefs.getBoolean(KEY_NOTIFY_IDLE, false),
                storedGrace(prefs, KEY_IDLE_GRACE_MIN, Alerts.IDLE_GRACE_OPTIONS,
                        Alerts.DEFAULT_IDLE_GRACE_MIN),
                prefs.getBoolean(KEY_NOTIFY_UNREACHABLE, false),
                storedGrace(prefs, KEY_UNREACHABLE_GRACE_MIN, Alerts.UNREACHABLE_GRACE_OPTIONS,
                        Alerts.DEFAULT_UNREACHABLE_GRACE_MIN),
                prefs.getBoolean(KEY_NOTIFY_ACTION, false));
    }

    // An older version may have stored a grace that is no longer offered (unreachable 30).
    private static int storedGrace(SharedPreferences prefs, String key, int[] options, int fallback) {
        return Alerts.graceMin(options, prefs.getInt(key, fallback), fallback);
    }

    private static Alerts.State alertState(SharedPreferences prefs) {
        Alerts.State state = new Alerts.State();
        state.idleSince = prefs.getLong(KEY_IDLE_SINCE, 0);
        state.idleNotified = prefs.getBoolean(KEY_IDLE_NOTIFIED, false);
        state.unreachableSince = prefs.getLong(KEY_UNREACHABLE_SINCE, 0);
        state.unreachableNotified = prefs.getBoolean(KEY_UNREACHABLE_NOTIFIED, false);
        // The returned set must not be modified, so it is copied.
        state.actionNotified = new LinkedHashSet<>(
                prefs.getStringSet(KEY_ACTION_NOTIFIED, new LinkedHashSet<>()));
        state.passedSince = Alerts.parsePassedSince(
                prefs.getStringSet(KEY_PASSED_SINCE, new LinkedHashSet<>()));
        state.alertUrl = prefs.getString(KEY_ALERT_URL, "");
        return state;
    }

    private static void saveAlertState(SharedPreferences prefs, Alerts.State state) {
        prefs.edit()
                .putLong(KEY_IDLE_SINCE, state.idleSince)
                .putBoolean(KEY_IDLE_NOTIFIED, state.idleNotified)
                .putLong(KEY_UNREACHABLE_SINCE, state.unreachableSince)
                .putBoolean(KEY_UNREACHABLE_NOTIFIED, state.unreachableNotified)
                .putStringSet(KEY_ACTION_NOTIFIED, state.actionNotified)
                .putStringSet(KEY_PASSED_SINCE, Alerts.formatPassedSince(state.passedSince))
                .putString(KEY_ALERT_URL, state.alertUrl)
                .apply();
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
            case ERROR:
                return R.drawable.lamp_red;
            case RUNNING:
                return R.drawable.lamp_green;
            case IDLE:
                return R.drawable.lamp_blue;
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

    // Shared by the widget tap and every notification. Intents with different URLs give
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
