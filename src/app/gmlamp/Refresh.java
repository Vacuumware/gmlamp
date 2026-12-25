package app.gmlamp;

/** Pure Java: what {@link LampWidget} does when a broadcast arrives, and how it fetches. */
final class Refresh {

    static final String ACTION = "app.gmlamp.action.REFRESH";
    static final long INTERVAL_MILLIS = 60_000;

    /** Bounds the whole fetch, both attempts and the pause included, from the refresh's start. */
    static final long FETCH_DEADLINE_MILLIS = 20_000;
    /** Connect and read timeout of one attempt. */
    static final int ATTEMPT_TIMEOUT_MILLIS = 8_000;
    static final long RETRY_PAUSE_MILLIS = 1_000;
    /** A retry is only worth making if at least this much time is left after the pause. */
    private static final long MIN_RETRY_MILLIS = 2_000;

    /** Held while a refresh checks {@link #isLatest} and draws; never while it fetches. */
    static final Object LOCK = new Object();

    private static int latestId = 0;

    enum Step {
        /** Not our alarm: let AppWidgetProvider handle it. */
        DELEGATE,
        /** Our alarm, but no widgets are left: stop the alarm. */
        CANCEL_ALARM,
        /** Our alarm: fetch and draw every widget. */
        REFRESH_ALL
    }

    private Refresh() {}

    static Step onBroadcast(String action, int widgetCount) {
        if (!ACTION.equals(action)) {
            return Step.DELEGATE;
        }
        return widgetCount == 0 ? Step.CANCEL_ALARM : Step.REFRESH_ALL;
    }

    /** Whether an attempt that gave an unknown lamp gets its one retry. */
    static boolean shouldRetry(boolean unknown, long remainingMillis) {
        return unknown && remainingMillis - RETRY_PAUSE_MILLIS >= MIN_RETRY_MILLIS;
    }

    /** Starts a refresh and returns its id. Every refresh begun earlier is now superseded. */
    static synchronized int begin() {
        return ++latestId;
    }

    /** True only if no refresh has begun since the one with this id. */
    static synchronized boolean isLatest(int id) {
        return id == latestId;
    }
}
