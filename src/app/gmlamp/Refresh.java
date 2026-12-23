package app.gmlamp;

/** Pure Java: what {@link LampWidget} does when a broadcast arrives. */
final class Refresh {

    static final String ACTION = "app.gmlamp.action.REFRESH";
    static final long INTERVAL_MILLIS = 60_000;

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
}
