package app.gmlamp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Decides when to post or cancel the opt-in alerts (idle, unreachable, action needed). */
final class Alerts {
    enum Kind { IDLE, UNREACHABLE, ACTION }

    static final String IDLE_TEXT = "No run is working.";
    static final String UNREACHABLE_TEXT = "Can't read status. Is Tailscale on?";

    /** The idle grace delays offered on the settings screen, in minutes. */
    static final int[] IDLE_GRACE_OPTIONS = {0, 5, 15, 30};
    static final int DEFAULT_IDLE_GRACE_MIN = 5;
    /** The unreachable grace delays offered on the settings screen, in minutes. */
    static final int[] UNREACHABLE_GRACE_OPTIONS = {1, 2, 5, 15};
    static final int DEFAULT_UNREACHABLE_GRACE_MIN = 2;
    /** How long a run must stay {@code passed} before it needs HC: bots usually merge it sooner. */
    static final int PASSED_GRACE_MIN = 5;

    private static final long MINUTE_MS = 60_000L;

    private Alerts() {
    }

    /** The position of {@code minutes} in {@code options}, or of {@code fallback} if it is not one of them. */
    static int graceIndex(int[] options, int minutes, int fallback) {
        int fallbackIndex = 0;
        for (int i = 0; i < options.length; i++) {
            if (options[i] == minutes) {
                return i;
            }
            if (options[i] == fallback) {
                fallbackIndex = i;
            }
        }
        return fallbackIndex;
    }

    /** {@code stored} if it is one of {@code options}, else {@code fallback}. */
    static int graceMin(int[] options, int stored, int fallback) {
        for (int option : options) {
            if (option == stored) {
                return stored;
            }
        }
        return fallback;
    }

    /** The alert switches HC sets on the settings screen. */
    static final class Settings {
        final boolean notifyIdle;
        final int idleGraceMin;
        final boolean notifyUnreachable;
        final int unreachableGraceMin;
        final boolean notifyAction;

        Settings(boolean notifyIdle, int idleGraceMin, boolean notifyUnreachable,
                int unreachableGraceMin, boolean notifyAction) {
            this.notifyIdle = notifyIdle;
            this.idleGraceMin = idleGraceMin;
            this.notifyUnreachable = notifyUnreachable;
            this.unreachableGraceMin = unreachableGraceMin;
            this.notifyAction = notifyAction;
        }
    }

    /** What the alerts remember between refreshes. {@link #decide} never changes the one it is given. */
    static final class State {
        long idleSince;
        boolean idleNotified;
        long unreachableSince;
        boolean unreachableNotified;
        Set<String> actionNotified = new LinkedHashSet<>();
        /** When this phone first saw each {@code passed} run key, by its own clock. */
        Map<String, Long> passedSince = new LinkedHashMap<>();
        String alertUrl = "";

        State copy() {
            State copy = new State();
            copy.idleSince = idleSince;
            copy.idleNotified = idleNotified;
            copy.unreachableSince = unreachableSince;
            copy.unreachableNotified = unreachableNotified;
            copy.actionNotified = new LinkedHashSet<>(actionNotified);
            copy.passedSince = new LinkedHashMap<>(passedSince);
            copy.alertUrl = alertUrl;
            return copy;
        }
    }

    /** One thing to do to a notification: post it with {@code text}, or cancel it. */
    static final class Change {
        final Kind kind;
        final boolean post;
        final String text;
        /** For an action post: {@code actionNotified} as it was before this post was recorded. */
        final Set<String> unsentAction;

        private Change(Kind kind, boolean post, String text, Set<String> unsentAction) {
            this.kind = kind;
            this.post = post;
            this.text = text;
            this.unsentAction = unsentAction;
        }

        static Change cancel(Kind kind) {
            return new Change(kind, false, null, null);
        }

        static Change post(Kind kind, String text) {
            return new Change(kind, true, text, null);
        }

        static Change postAction(String text, Set<String> unsentAction) {
            return new Change(Kind.ACTION, true, text,
                    Collections.unmodifiableSet(new LinkedHashSet<>(unsentAction)));
        }
    }

    static final class Decision {
        final State state;
        final List<Change> changes;

        Decision(State state, List<Change> changes) {
            this.state = state;
            this.changes = changes;
        }
    }

    /**
     * Works out the new alert state and the notifications to post or cancel.
     *
     * @param url the dashboard URL this refresh fetched from
     * @param runs the keys from {@link Runs#needingYou}, or {@code null} if unreadable
     * @param postable the kinds Android would show right now
     */
    static Decision decide(Settings settings, State stored, String url, Lamp.Kind lamp,
            List<String> runs, Set<Kind> postable, long now) {
        State state = stored.copy();
        List<Change> changes = new ArrayList<>();

        if (!url.equals(state.alertUrl)) {
            cancelShowing(state, changes);
            state = new State();
            state.alertUrl = url;
        }

        decideIdle(settings, state, lamp, postable, now, changes);
        decideUnreachable(settings, state, lamp, postable, now, changes);
        decideAction(settings, state, runs, postable, now, changes);
        return new Decision(state, changes);
    }

    /** Returns {@code state} with the sent marker for {@code failedPost}'s kind put back as if it never posted. */
    static State postFailed(State state, Change failedPost) {
        State rolledBack = state.copy();
        switch (failedPost.kind) {
            case IDLE:
                rolledBack.idleNotified = false;
                break;
            case UNREACHABLE:
                rolledBack.unreachableNotified = false;
                break;
            case ACTION:
                rolledBack.actionNotified = new LinkedHashSet<>(failedPost.unsentAction);
                break;
        }
        return rolledBack;
    }

    // SharedPreferences has no map type, so each entry is stored as "<millis> <key>".
    // The millis never contain a space, so the first space splits them from the key.

    /** {@code passedSince} as a set of strings for SharedPreferences. */
    static Set<String> formatPassedSince(Map<String, Long> passedSince) {
        Set<String> entries = new LinkedHashSet<>();
        for (Map.Entry<String, Long> entry : passedSince.entrySet()) {
            entries.add(entry.getValue() + " " + entry.getKey());
        }
        return entries;
    }

    /** The reverse of {@link #formatPassedSince}. Entries it cannot read are skipped. */
    static Map<String, Long> parsePassedSince(Set<String> entries) {
        Map<String, Long> passedSince = new LinkedHashMap<>();
        for (String entry : entries) {
            int space = entry.indexOf(' ');
            if (space <= 0) {
                continue;
            }
            try {
                passedSince.put(entry.substring(space + 1), Long.parseLong(entry.substring(0, space)));
            } catch (NumberFormatException e) {
                // Skipped: the run simply starts a fresh grace.
            }
        }
        return passedSince;
    }

    private static void cancelShowing(State state, List<Change> changes) {
        if (state.idleNotified) {
            changes.add(Change.cancel(Kind.IDLE));
        }
        if (state.unreachableNotified) {
            changes.add(Change.cancel(Kind.UNREACHABLE));
        }
        if (!state.actionNotified.isEmpty()) {
            changes.add(Change.cancel(Kind.ACTION));
        }
    }

    // idle and unreachable share one rule. The tiny Stretch value lets them share the code
    // while State keeps plain named fields for LampWidget to load and save.

    private static void decideIdle(Settings settings, State state, Lamp.Kind lamp,
            Set<Kind> postable, long now, List<Change> changes) {
        Condition condition = idleCondition(lamp);
        Stretch stretch = new Stretch(state.idleSince, state.idleNotified);
        applyStretch(Kind.IDLE, IDLE_TEXT, settings.notifyIdle, settings.idleGraceMin, condition,
                stretch, postable, now, changes);
        state.idleSince = stretch.since;
        state.idleNotified = stretch.notified;
    }

    // Idle means the lamp is blue. Red is not blue, so an error ends an idle stretch.
    private static Condition idleCondition(Lamp.Kind lamp) {
        switch (lamp) {
            case IDLE:
                return Condition.ON;
            case RUNNING:
            case ERROR:
                return Condition.OFF;
            default:
                return Condition.NO_NEWS;
        }
    }

    private static void decideUnreachable(Settings settings, State state, Lamp.Kind lamp,
            Set<Kind> postable, long now, List<Change> changes) {
        Condition condition = lamp == Lamp.Kind.UNKNOWN ? Condition.ON : Condition.OFF;
        Stretch stretch = new Stretch(state.unreachableSince, state.unreachableNotified);
        applyStretch(Kind.UNREACHABLE, UNREACHABLE_TEXT, settings.notifyUnreachable,
                settings.unreachableGraceMin, condition, stretch, postable, now, changes);
        state.unreachableSince = stretch.since;
        state.unreachableNotified = stretch.notified;
    }

    private enum Condition { ON, OFF, NO_NEWS }

    private static final class Stretch {
        long since;
        boolean notified;

        Stretch(long since, boolean notified) {
            this.since = since;
            this.notified = notified;
        }
    }

    private static void applyStretch(Kind kind, String text, boolean enabled, int graceMin,
            Condition condition, Stretch stretch, Set<Kind> postable, long now, List<Change> changes) {
        if (!enabled || condition == Condition.OFF) {
            if (stretch.notified) {
                changes.add(Change.cancel(kind));
            }
            stretch.since = 0;
            stretch.notified = false;
            return;
        }
        if (condition == Condition.NO_NEWS) {
            return;
        }
        if (stretch.since == 0 || stretch.since > now) {
            stretch.since = now;
        }
        boolean due = !stretch.notified && now - stretch.since >= graceMin * MINUTE_MS;
        if (due && postable.contains(kind)) {
            changes.add(Change.post(kind, text));
            stretch.notified = true;
        }
    }

    private static void decideAction(Settings settings, State state, List<String> runs,
            Set<Kind> postable, long now, List<Change> changes) {
        if (settings.notifyAction && runs == null) {
            return;
        }
        if (!settings.notifyAction) {
            if (!state.actionNotified.isEmpty()) {
                changes.add(Change.cancel(Kind.ACTION));
            }
            state.actionNotified = new LinkedHashSet<>();
            state.passedSince = new LinkedHashMap<>();
            return;
        }
        state.passedSince = trackPassed(state.passedSince, runs, now);
        List<String> due = dueRuns(runs, state.passedSince, now);
        if (due.isEmpty()) {
            if (!state.actionNotified.isEmpty()) {
                changes.add(Change.cancel(Kind.ACTION));
            }
            state.actionNotified = new LinkedHashSet<>();
            return;
        }
        boolean hasNewKey = !state.actionNotified.containsAll(due);
        if (hasNewKey) {
            if (!postable.contains(Kind.ACTION)) {
                // Leave actionNotified alone so these keys still count as new once it can post.
                return;
            }
            changes.add(Change.postAction(actionText(due), state.actionNotified));
        }
        state.actionNotified = new LinkedHashSet<>(due);
    }

    /** The first-seen times of the {@code passed} runs in {@code runs}; runs no longer passed are dropped. */
    private static Map<String, Long> trackPassed(Map<String, Long> since, List<String> runs, long now) {
        Map<String, Long> tracked = new LinkedHashMap<>();
        for (String run : runs) {
            if (!Runs.isPassed(run)) {
                continue;
            }
            Long seen = since.get(run);
            // A clock that went backwards restarts the timer, as for idle and unreachable.
            tracked.put(run, seen == null || seen > now ? now : seen);
        }
        return tracked;
    }

    /** The runs to alert about now: every non-passed run, and passed runs past their grace. */
    private static List<String> dueRuns(List<String> runs, Map<String, Long> passedSince, long now) {
        List<String> due = new ArrayList<>();
        for (String run : runs) {
            Long since = passedSince.get(run);
            if (since == null || now - since >= PASSED_GRACE_MIN * MINUTE_MS) {
                due.add(run);
            }
        }
        return due;
    }

    private static String actionText(List<String> runs) {
        return runs.size() == 1 ? runs.get(0) : runs.size() + " runs need you";
    }
}
