package app.gmlamp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;

import java.util.EnumSet;
import java.util.Set;

/** The alert notifications: their channels, and posting and cancelling them. */
final class Notices {

    private Notices() {
    }

    /** Creating a channel that already exists is harmless, so this is called freely. */
    static void createChannels(Context context) {
        NotificationManager manager = manager(context);
        for (Alerts.Kind kind : Alerts.Kind.values()) {
            manager.createNotificationChannel(new NotificationChannel(
                    channelId(kind), context.getString(channelName(kind)),
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    /** The kinds Android would show right now. Creates the channels first. */
    static Set<Alerts.Kind> postable(Context context) {
        createChannels(context);
        NotificationManager manager = manager(context);
        Set<Alerts.Kind> postable = EnumSet.noneOf(Alerts.Kind.class);
        // False until POST_NOTIFICATIONS is granted on API 33+, and whenever HC turns them off.
        if (!manager.areNotificationsEnabled()) {
            return postable;
        }
        for (Alerts.Kind kind : Alerts.Kind.values()) {
            NotificationChannel channel = manager.getNotificationChannel(channelId(kind));
            if (channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE) {
                postable.add(kind);
            }
        }
        return postable;
    }

    /**
     * Posts one alert with {@code lamp} as its large icon; a tap opens {@code dashboardUrl}.
     * May throw if the permission was just revoked or the badge cannot be drawn.
     */
    static void post(Context context, Alerts.Kind kind, String text, String dashboardUrl,
            Lamp lamp) {
        createChannels(context);
        Notification notification = new Notification.Builder(context, channelId(kind))
                .setSmallIcon(R.drawable.ic_notify)
                .setLargeIcon(Badge.draw(context, lamp))
                .setContentTitle(context.getString(title(kind)))
                .setContentText(text)
                .setContentIntent(LampWidget.openDashboard(context, dashboardUrl))
                .setAutoCancel(true)
                .build();
        manager(context).notify(notificationId(kind), notification);
    }

    static void cancel(Context context, Alerts.Kind kind) {
        manager(context).cancel(notificationId(kind));
    }

    static void cancelAll(Context context) {
        for (Alerts.Kind kind : Alerts.Kind.values()) {
            cancel(context, kind);
        }
    }

    private static NotificationManager manager(Context context) {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static String channelId(Alerts.Kind kind) {
        switch (kind) {
            case IDLE:
                return "idle";
            case UNREACHABLE:
                return "unreachable";
            default:
                return "action";
        }
    }

    private static int channelName(Alerts.Kind kind) {
        switch (kind) {
            case IDLE:
                return R.string.channel_idle;
            case UNREACHABLE:
                return R.string.channel_unreachable;
            default:
                return R.string.channel_action;
        }
    }

    private static int title(Alerts.Kind kind) {
        switch (kind) {
            case IDLE:
                return R.string.title_idle;
            case UNREACHABLE:
                return R.string.title_unreachable;
            default:
                return R.string.title_action;
        }
    }

    private static int notificationId(Alerts.Kind kind) {
        switch (kind) {
            case IDLE:
                return 1;
            case UNREACHABLE:
                return 2;
            default:
                return 3;
        }
    }
}
