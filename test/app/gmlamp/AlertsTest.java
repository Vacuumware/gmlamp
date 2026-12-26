package app.gmlamp;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Plain-Java tests for {@link Runs} and {@link Alerts}. Run with {@code ./test.sh}. */
public final class AlertsTest {
    private static int checks = 0;
    private static int failures = 0;

    private static final String URL_A = "https://a.example/";
    private static final String URL_B = "https://b.example/";
    private static final long MIN = 60_000L;
    private static final long T0 = 1_000_000_000L;

    private static final Set<Alerts.Kind> ALL = EnumSet.allOf(Alerts.Kind.class);
    private static final Set<Alerts.Kind> NONE = EnumSet.noneOf(Alerts.Kind.class);

    public static void main(String[] args) {
        runsPicked();
        runsUnreadable();
        idleRules();
        unreachableRules();
        actionRules();
        passedGrace();
        passedPersistence();
        notPostable();
        urlChanged();
        postFailed();
        graceOptions();

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) {
            System.exit(1);
        }
    }

    // ---- Runs -------------------------------------------------------------

    private static void runsPicked() {
        String body = status(
                project(run("p", "r1", "passed"), run("p", "r2", "working"), run("p", "r3", "unvalidated")),
                project(run("q", "r4", "queued"), run("q", "r5", "failed"), run("q", "r6", "merged"),
                        run("q", "r7", "error")));
        check("four states picked, others not, JSON order", Arrays.asList(
                "p/r1 \u00b7 passed", "p/r3 \u00b7 unvalidated", "q/r5 \u00b7 failed", "q/r7 \u00b7 error")
                .equals(Runs.needingYou(body)));
        check("full run_id kept", Collections.singletonList("gitomat/ticket-074-run-001 \u00b7 failed")
                .equals(Runs.needingYou(status(project(run("gitomat", "ticket-074-run-001", "failed"))))));
        check("empty runs", Collections.emptyList().equals(Runs.needingYou(status(project()))));
        check("no projects", Collections.emptyList().equals(Runs.needingYou(status())));
        check("state matched exactly", Collections.emptyList().equals(
                Runs.needingYou(status(project(run("p", "r", "Failed"), run("p", "r", "failed "))))));
        check("extra fields ignored", Collections.singletonList("p/r \u00b7 error").equals(Runs.needingYou(
                status("{\"project\":\"p\",\"x\":1,\"runs\":[{\"project\":\"p\",\"run_id\":\"r\","
                        + "\"state\":\"error\",\"title\":\"t\"}]}"))));
    }

    private static void runsUnreadable() {
        String overall = "\"overall\":{\"running\":false,\"needs_attention\":true}";
        unreadable("unknown status", "{\"ok\":false,\"data\":{" + overall + ",\"projects\":[]}}");
        unreadable("null body", null);
        unreadable("projects missing", "{\"ok\":true,\"data\":{" + overall + "}}");
        unreadable("projects not array", "{\"ok\":true,\"data\":{" + overall + ",\"projects\":{}}}");
        unreadable("project not object", status("[]"));
        unreadable("runs missing", status("{\"project\":\"p\"}"));
        unreadable("runs not array", status("{\"runs\":\"x\"}"));
        unreadable("run not object", status(project("\"failed\"")));
        unreadable("project missing", status(project("{\"run_id\":\"r\",\"state\":\"failed\"}")));
        unreadable("run_id missing", status(project("{\"project\":\"p\",\"state\":\"failed\"}")));
        unreadable("state missing", status(project("{\"project\":\"p\",\"run_id\":\"r\"}")));
        unreadable("run_id a number",
                status(project("{\"project\":\"p\",\"run_id\":1,\"state\":\"failed\"}")));
        unreadable("state null", status(project("{\"project\":\"p\",\"run_id\":\"r\",\"state\":null}")));
        unreadable("bad run in a later project",
                status(project(run("p", "r", "failed")), project("{}")));
    }

    // ---- Alerts: idle and unreachable -------------------------------------

    private static void idleRules() {
        Alerts.Settings idle5 = settings(true, 5, false, 15, false);
        Alerts.State s = stateAt(URL_A);

        Alerts.Decision d = decide(idle5, s, Lamp.Kind.IDLE, null, T0);
        check("idle: no post at start", d.changes.isEmpty());
        check("idle: since set", d.state.idleSince == T0);
        check("decide leaves input alone", s.idleSince == 0);

        d = decide(idle5, d.state, Lamp.Kind.IDLE, null, T0 + 5 * MIN - 1);
        check("idle: no post before grace", d.changes.isEmpty() && !d.state.idleNotified);

        d = decide(idle5, d.state, Lamp.Kind.IDLE, null, T0 + 5 * MIN);
        check("idle: posts at exactly grace", onlyPost(d, Alerts.Kind.IDLE, Alerts.IDLE_TEXT));
        check("idle: notified", d.state.idleNotified && d.state.idleSince == T0);

        d = decide(idle5, d.state, Lamp.Kind.IDLE, null, T0 + 60 * MIN);
        check("idle: no second post", d.changes.isEmpty() && d.state.idleNotified);

        Alerts.Decision blip = decide(idle5, d.state, Lamp.Kind.UNKNOWN, null, T0 + 61 * MIN);
        check("idle: unknown blip changes nothing", blip.changes.isEmpty()
                && blip.state.idleNotified && blip.state.idleSince == T0);

        d = decide(idle5, blip.state, Lamp.Kind.RUNNING, null, T0 + 62 * MIN);
        check("idle: running cancels", onlyCancel(d, Alerts.Kind.IDLE));
        check("idle: running resets", d.state.idleSince == 0 && !d.state.idleNotified);

        d = decide(idle5, d.state, Lamp.Kind.RUNNING, null, T0 + 63 * MIN);
        check("idle: no second cancel", d.changes.isEmpty());

        Alerts.Decision showing = decide(idle5, stateAt(URL_A), Lamp.Kind.IDLE, null, T0);
        showing = decide(idle5, showing.state, Lamp.Kind.IDLE, null, T0 + 5 * MIN);
        Alerts.Decision error = decide(idle5, showing.state, Lamp.Kind.ERROR, null, T0 + 6 * MIN);
        check("idle: error cancels", onlyCancel(error, Alerts.Kind.IDLE));
        check("idle: error resets", error.state.idleSince == 0 && !error.state.idleNotified);
        error = decide(idle5, error.state, Lamp.Kind.ERROR, null, T0 + 60 * MIN);
        check("idle: error never posts, even after grace", error.changes.isEmpty()
                && error.state.idleSince == 0 && !error.state.idleNotified);

        d = decide(idle5, d.state, Lamp.Kind.IDLE, null, T0 + 70 * MIN);
        check("idle: later stretch restarts", d.changes.isEmpty() && d.state.idleSince == T0 + 70 * MIN);
        d = decide(idle5, d.state, Lamp.Kind.IDLE, null, T0 + 75 * MIN);
        check("idle: later stretch posts again", onlyPost(d, Alerts.Kind.IDLE, Alerts.IDLE_TEXT));

        d = decide(settings(false, 5, false, 15, false), d.state, Lamp.Kind.IDLE, null, T0 + 76 * MIN);
        check("idle: switch off cancels", onlyCancel(d, Alerts.Kind.IDLE));
        check("idle: switch off resets", d.state.idleSince == 0 && !d.state.idleNotified);

        d = decide(settings(true, 0, false, 15, false), stateAt(URL_A), Lamp.Kind.IDLE, null, T0);
        check("idle: grace 0 posts on first tick", onlyPost(d, Alerts.Kind.IDLE, Alerts.IDLE_TEXT));

        Alerts.State future = stateAt(URL_A);
        future.idleSince = T0 + 30 * MIN;
        d = decide(idle5, future, Lamp.Kind.IDLE, null, T0);
        check("idle: clock back restarts since", d.changes.isEmpty() && d.state.idleSince == T0);

        Alerts.State switchedOff = stateAt(URL_A);
        switchedOff.idleSince = T0;
        d = decide(settings(false, 5, false, 15, false), switchedOff, Lamp.Kind.UNKNOWN, null, T0 + MIN);
        check("idle: off resets since even on no news", d.changes.isEmpty() && d.state.idleSince == 0);
    }

    private static void unreachableRules() {
        Alerts.Settings unr15 = settings(false, 5, true, 15, false);
        Alerts.Decision d = decide(unr15, stateAt(URL_A), Lamp.Kind.UNKNOWN, null, T0);
        check("unreachable: no post at start", d.changes.isEmpty() && d.state.unreachableSince == T0);

        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 15 * MIN - 1);
        check("unreachable: no post before grace", d.changes.isEmpty());

        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 15 * MIN);
        check("unreachable: posts at grace",
                onlyPost(d, Alerts.Kind.UNREACHABLE, Alerts.UNREACHABLE_TEXT) && d.state.unreachableNotified);

        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 40 * MIN);
        check("unreachable: no second post", d.changes.isEmpty());

        Alerts.Decision idle = decide(unr15, d.state, Lamp.Kind.IDLE, null, T0 + 41 * MIN);
        check("unreachable: idle cancels", onlyCancel(idle, Alerts.Kind.UNREACHABLE)
                && idle.state.unreachableSince == 0 && !idle.state.unreachableNotified);

        Alerts.Decision running = decide(unr15, d.state, Lamp.Kind.RUNNING, null, T0 + 41 * MIN);
        check("unreachable: running cancels", onlyCancel(running, Alerts.Kind.UNREACHABLE));

        Alerts.Decision error = decide(unr15, d.state, Lamp.Kind.ERROR, null, T0 + 41 * MIN);
        check("unreachable: error cancels and resets", onlyCancel(error, Alerts.Kind.UNREACHABLE)
                && error.state.unreachableSince == 0 && !error.state.unreachableNotified);

        Alerts.Decision off = decide(settings(false, 5, false, 15, false), d.state, Lamp.Kind.UNKNOWN,
                null, T0 + 41 * MIN);
        check("unreachable: switch off cancels and resets", onlyCancel(off, Alerts.Kind.UNREACHABLE)
                && off.state.unreachableSince == 0 && !off.state.unreachableNotified);

        Alerts.State future = stateAt(URL_A);
        future.unreachableSince = T0 + MIN;
        d = decide(unr15, future, Lamp.Kind.UNKNOWN, null, T0);
        check("unreachable: clock back restarts since", d.state.unreachableSince == T0);

        d = decide(unr15, stateAt(URL_A), Lamp.Kind.UNKNOWN, null, T0);
        d = decide(unr15, d.state, Lamp.Kind.IDLE, null, T0 + 5 * MIN);
        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 6 * MIN);
        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 20 * MIN);
        check("unreachable: short stretch posts nothing", d.changes.isEmpty());

        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 21 * MIN);
        check("unreachable: later stretch posts at its grace",
                onlyPost(d, Alerts.Kind.UNREACHABLE, Alerts.UNREACHABLE_TEXT) && d.state.unreachableNotified);

        d = decide(unr15, d.state, Lamp.Kind.IDLE, null, T0 + 22 * MIN);
        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 23 * MIN);
        check("unreachable: new stretch after cancel starts fresh",
                d.changes.isEmpty() && d.state.unreachableSince == T0 + 23 * MIN && !d.state.unreachableNotified);
        d = decide(unr15, d.state, Lamp.Kind.UNKNOWN, null, T0 + 38 * MIN);
        check("unreachable: posts again after a previous stretch ended",
                onlyPost(d, Alerts.Kind.UNREACHABLE, Alerts.UNREACHABLE_TEXT));

        Alerts.Settings unr2 = settings(false, 5, true, Alerts.DEFAULT_UNREACHABLE_GRACE_MIN, false);
        d = decide(unr2, stateAt(URL_A), Lamp.Kind.UNKNOWN, null, T0);
        d = decide(unr2, d.state, Lamp.Kind.UNKNOWN, null, T0 + 2 * MIN - 1);
        check("unreachable default: no post at 1:59.999", d.changes.isEmpty() && !d.state.unreachableNotified);
        d = decide(unr2, d.state, Lamp.Kind.UNKNOWN, null, T0 + 2 * MIN);
        check("unreachable default: posts at exactly 2 min",
                onlyPost(d, Alerts.Kind.UNREACHABLE, Alerts.UNREACHABLE_TEXT));

        Alerts.Settings unr1 = settings(false, 5, true, 1, false);
        d = decide(unr1, stateAt(URL_A), Lamp.Kind.UNKNOWN, null, T0);
        d = decide(unr1, d.state, Lamp.Kind.UNKNOWN, null, T0 + MIN);
        check("unreachable grace 1: posts at 1 min",
                onlyPost(d, Alerts.Kind.UNREACHABLE, Alerts.UNREACHABLE_TEXT));
    }

    // ---- Alerts: action needed --------------------------------------------

    private static void actionRules() {
        Alerts.Settings on = settings(false, 5, false, 15, true);
        List<String> one = Arrays.asList("p/r1 \u00b7 failed");
        List<String> two = Arrays.asList("p/r1 \u00b7 failed", "p/r2 \u00b7 unvalidated");

        Alerts.Decision d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, one, T0);
        check("action: first list posts single key", onlyPost(d, Alerts.Kind.ACTION, "p/r1 \u00b7 failed"));
        check("action: notified set", set(one).equals(d.state.actionNotified));

        d = decide(on, d.state, Lamp.Kind.IDLE, one, T0 + MIN);
        check("action: same list does not post", d.changes.isEmpty());

        d = decide(on, d.state, Lamp.Kind.IDLE, two, T0 + 2 * MIN);
        check("action: new key posts count text", onlyPost(d, Alerts.Kind.ACTION, "2 runs need you"));
        check("action: notified is current keys", set(two).equals(d.state.actionNotified));

        Alerts.Decision unreadable = decide(on, d.state, Lamp.Kind.UNKNOWN, null, T0 + 3 * MIN);
        check("action: null list changes nothing", unreadable.changes.isEmpty()
                && set(two).equals(unreadable.state.actionNotified));

        Alerts.Decision shrunk = decide(on, d.state, Lamp.Kind.IDLE, one, T0 + 3 * MIN);
        check("action: shrinking list does not post", shrunk.changes.isEmpty());

        Alerts.Decision empty = decide(on, d.state, Lamp.Kind.IDLE, Collections.emptyList(), T0 + 3 * MIN);
        check("action: empty list cancels", onlyCancel(empty, Alerts.Kind.ACTION)
                && empty.state.actionNotified.isEmpty());

        Alerts.Decision emptyAgain = decide(on, empty.state, Lamp.Kind.IDLE, Collections.emptyList(),
                T0 + 4 * MIN);
        check("action: empty list with nothing showing", emptyAgain.changes.isEmpty());

        Alerts.Decision off = decide(settings(false, 5, false, 15, false), d.state, Lamp.Kind.IDLE, two,
                T0 + 3 * MIN);
        check("action: switch off cancels and clears", onlyCancel(off, Alerts.Kind.ACTION)
                && off.state.actionNotified.isEmpty());

        Alerts.Decision offNull = decide(settings(false, 5, false, 15, false), d.state, Lamp.Kind.UNKNOWN,
                null, T0 + 3 * MIN);
        check("action: switch off cancels even with null list", onlyCancel(offNull, Alerts.Kind.ACTION));

        List<String> changedState = Arrays.asList("p/r1 \u00b7 error");
        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, one, T0);
        d = decide(on, d.state, Lamp.Kind.IDLE, changedState, T0 + MIN);
        check("action: state change posts again", onlyPost(d, Alerts.Kind.ACTION, "p/r1 \u00b7 error"));
    }

    // ---- Alerts: passed grace ---------------------------------------------

    private static void passedGrace() {
        Alerts.Settings on = settings(false, 5, false, 15, true);
        String p1 = "p/r1 \u00b7 passed";
        String p2 = "p/r2 \u00b7 passed";
        List<String> justP1 = Arrays.asList(p1);
        List<String> none = Collections.emptyList();

        check("passed grace is 5 min", Alerts.PASSED_GRACE_MIN == 5);

        Alerts.Decision d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        check("passed: first sight does not post", d.changes.isEmpty() && d.state.actionNotified.isEmpty());
        check("passed: first sight tracked at now", Long.valueOf(T0).equals(d.state.passedSince.get(p1)));

        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + 5 * MIN - 1);
        check("passed: just before 5 min does not post", d.changes.isEmpty());
        check("passed: timer kept", Long.valueOf(T0).equals(d.state.passedSince.get(p1)));

        Alerts.Decision unreadable = decide(on, d.state, Lamp.Kind.UNKNOWN, null, T0 + 4 * MIN);
        check("passed: unreadable keeps timestamps", unreadable.changes.isEmpty()
                && Long.valueOf(T0).equals(unreadable.state.passedSince.get(p1)));

        d = decide(on, unreadable.state, Lamp.Kind.IDLE, justP1, T0 + 5 * MIN);
        check("passed: posts at exactly 5 min", onlyPost(d, Alerts.Kind.ACTION, p1));
        check("passed: notified", set(justP1).equals(d.state.actionNotified));

        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + 6 * MIN);
        check("passed: no repeat", d.changes.isEmpty());

        Alerts.Decision merged = decide(on, d.state, Lamp.Kind.IDLE, none, T0 + 7 * MIN);
        check("passed: merged cancels and clears", onlyCancel(merged, Alerts.Kind.ACTION)
                && merged.state.passedSince.isEmpty() && merged.state.actionNotified.isEmpty());

        // Independent timers.
        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, p2), T0 + 3 * MIN);
        check("passed: second run timed from its own first sight", d.changes.isEmpty()
                && Long.valueOf(T0).equals(d.state.passedSince.get(p1))
                && Long.valueOf(T0 + 3 * MIN).equals(d.state.passedSince.get(p2)));
        d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, p2), T0 + 5 * MIN);
        check("passed: only the first is due", onlyPost(d, Alerts.Kind.ACTION, p1)
                && set(justP1).equals(d.state.actionNotified));
        d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, p2), T0 + 7 * MIN);
        check("passed: second not yet due", d.changes.isEmpty());
        d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, p2), T0 + 8 * MIN);
        check("passed: second posts when due", onlyPost(d, Alerts.Kind.ACTION, "2 runs need you"));

        // Disappears before 5 minutes, then reappears.
        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        d = decide(on, d.state, Lamp.Kind.IDLE, none, T0 + 2 * MIN);
        check("passed: gone early clears, no post", d.changes.isEmpty() && d.state.passedSince.isEmpty());
        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + 6 * MIN);
        check("passed: reappears with a fresh timer", d.changes.isEmpty()
                && Long.valueOf(T0 + 6 * MIN).equals(d.state.passedSince.get(p1)));
        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + 10 * MIN);
        check("passed: fresh timer not due at 4 min", d.changes.isEmpty());
        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + 11 * MIN);
        check("passed: fresh timer due at 5 min", onlyPost(d, Alerts.Kind.ACTION, p1));

        // Leaves passed for another state.
        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList("p/r1 \u00b7 failed"), T0 + MIN);
        check("passed: leaving passed clears timer, failed posts now",
                onlyPost(d, Alerts.Kind.ACTION, "p/r1 \u00b7 failed") && d.state.passedSince.isEmpty());

        // Clock went backwards.
        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 - 10 * MIN);
        check("passed: clock backwards restarts timer", d.changes.isEmpty()
                && Long.valueOf(T0 - 10 * MIN).equals(d.state.passedSince.get(p1)));

        // Immediate states, alone and alongside a pending passed run.
        for (String state : Arrays.asList("failed", "error", "unvalidated")) {
            String k = "q/r9 \u00b7 " + state;
            d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, Arrays.asList(k), T0);
            check("immediate " + state + ": posts on first sight", onlyPost(d, Alerts.Kind.ACTION, k));

            d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
            d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, k), T0 + MIN);
            check("immediate " + state + " beside pending passed: posts only it",
                    onlyPost(d, Alerts.Kind.ACTION, k) && set(Arrays.asList(k)).equals(d.state.actionNotified));
            d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, k), T0 + 5 * MIN);
            check("immediate " + state + ": passed later due posts once",
                    onlyPost(d, Alerts.Kind.ACTION, "2 runs need you"));
            d = decide(on, d.state, Lamp.Kind.IDLE, Arrays.asList(p1, k), T0 + 6 * MIN);
            check("immediate " + state + ": no repeat", d.changes.isEmpty());
        }

        // Only a pending passed run left: nothing is due, so the showing alert is cancelled.
        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, Arrays.asList("q/r9 \u00b7 failed", p1), T0);
        check("pending passed not in text", onlyPost(d, Alerts.Kind.ACTION, "q/r9 \u00b7 failed"));
        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + MIN);
        check("no due runs left cancels", onlyCancel(d, Alerts.Kind.ACTION)
                && d.state.actionNotified.isEmpty() && d.state.passedSince.containsKey(p1));

        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        d = decide(settings(false, 5, false, 15, false), d.state, Lamp.Kind.IDLE, justP1, T0 + MIN);
        check("passed: switch off clears timestamps", d.changes.isEmpty() && d.state.passedSince.isEmpty());

        d = Alerts.decide(on, stateAt(URL_A), URL_A, Lamp.Kind.IDLE, justP1, NONE, T0);
        d = Alerts.decide(on, d.state, URL_A, Lamp.Kind.IDLE, justP1, NONE, T0 + 5 * MIN);
        check("passed not postable: timer kept, nothing posted", d.changes.isEmpty()
                && Long.valueOf(T0).equals(d.state.passedSince.get(p1)) && d.state.actionNotified.isEmpty());
        d = Alerts.decide(on, d.state, URL_A, Lamp.Kind.IDLE, justP1, ALL, T0 + 6 * MIN);
        check("passed not postable: posts once postable", onlyPost(d, Alerts.Kind.ACTION, p1));

        d = decide(on, stateAt(URL_A), Lamp.Kind.IDLE, justP1, T0);
        d = decide(on, d.state, Lamp.Kind.IDLE, justP1, T0 + 5 * MIN);
        Alerts.State back = Alerts.postFailed(d.state, d.changes.get(0));
        check("passed postFailed: timer kept", Long.valueOf(T0).equals(back.passedSince.get(p1))
                && back.actionNotified.isEmpty());
        d = decide(on, back, Lamp.Kind.IDLE, justP1, T0 + 6 * MIN);
        check("passed postFailed: retried", onlyPost(d, Alerts.Kind.ACTION, p1));

        Alerts.State original = stateAt(URL_A);
        original.passedSince.put(p1, T0);
        Alerts.State copy = original.copy();
        copy.passedSince.put(p2, T0);
        check("copy has its own passedSince", original.passedSince.size() == 1
                && Long.valueOf(T0).equals(copy.passedSince.get(p1)));

        check("isPassed", Runs.isPassed(p1) && !Runs.isPassed("p/passed \u00b7 failed"));
    }

    private static void passedPersistence() {
        Map<String, Long> since = new LinkedHashMap<>();
        since.put("p/r1 \u00b7 passed", T0);
        since.put("my proj/r 2 \u00b7 passed", T0 + MIN);
        check("passedSince round trip", since.equals(Alerts.parsePassedSince(Alerts.formatPassedSince(since))));
        check("passedSince missing after upgrade", Alerts.parsePassedSince(Collections.emptySet()).isEmpty());
        check("passedSince bad entries skipped", Alerts.parsePassedSince(set(Arrays.asList(
                "x p/r \u00b7 passed", "nospace", " p/r \u00b7 passed"))).isEmpty());
    }

    // ---- Alerts: not postable ---------------------------------------------

    private static void notPostable() {
        Alerts.Settings idle0 = settings(true, 0, false, 15, false);
        Set<Alerts.Kind> noIdle = EnumSet.of(Alerts.Kind.UNREACHABLE, Alerts.Kind.ACTION);

        Alerts.Decision d = Alerts.decide(idle0, stateAt(URL_A), URL_A, Lamp.Kind.IDLE, null, noIdle, T0);
        check("not postable: idle not posted", d.changes.isEmpty());
        check("not postable: idle not notified, since set", !d.state.idleNotified && d.state.idleSince == T0);

        d = Alerts.decide(idle0, d.state, URL_A, Lamp.Kind.IDLE, null, ALL, T0 + MIN);
        check("not postable: posts once postable", onlyPost(d, Alerts.Kind.IDLE, Alerts.IDLE_TEXT));

        Alerts.Settings action = settings(false, 5, false, 15, true);
        List<String> runs = Arrays.asList("p/r \u00b7 failed");
        d = Alerts.decide(action, stateAt(URL_A), URL_A, Lamp.Kind.IDLE, runs, NONE, T0);
        check("not postable: action not posted", d.changes.isEmpty() && d.state.actionNotified.isEmpty());

        d = Alerts.decide(action, d.state, URL_A, Lamp.Kind.IDLE, runs, ALL, T0 + MIN);
        check("not postable: action posts once postable", onlyPost(d, Alerts.Kind.ACTION, "p/r \u00b7 failed"));

        Alerts.Decision ended = Alerts.decide(action, d.state, URL_A, Lamp.Kind.IDLE,
                Collections.emptyList(), NONE, T0 + 2 * MIN);
        check("not postable: action still cancels", onlyCancel(ended, Alerts.Kind.ACTION)
                && ended.state.actionNotified.isEmpty());

        Alerts.Settings idle5 = settings(true, 5, false, 15, false);
        d = decide(idle5, stateAt(URL_A), Lamp.Kind.IDLE, null, T0);
        d = decide(idle5, d.state, Lamp.Kind.IDLE, null, T0 + 5 * MIN);
        ended = Alerts.decide(idle5, d.state, URL_A, Lamp.Kind.RUNNING, null, NONE, T0 + 6 * MIN);
        check("not postable: idle still cancels and resets", onlyCancel(ended, Alerts.Kind.IDLE)
                && ended.state.idleSince == 0 && !ended.state.idleNotified);
    }

    // ---- Alerts: URL changed ----------------------------------------------

    private static void urlChanged() {
        Alerts.Settings all = settings(true, 5, true, 15, true);
        Alerts.State fromA = stateAt(URL_A);
        fromA.idleSince = T0 - 30 * MIN;
        fromA.idleNotified = true;
        fromA.unreachableSince = T0 - 40 * MIN;
        fromA.unreachableNotified = true;
        fromA.actionNotified = set(Arrays.asList("p/r \u00b7 failed"));
        fromA.passedSince.put("p/q \u00b7 passed", T0 - 2 * MIN);

        Alerts.Decision d = Alerts.decide(all, fromA, URL_B, Lamp.Kind.IDLE, null, ALL, T0);
        check("url changed: cancels all three", d.changes.size() == 3
                && isCancel(d.changes.get(0), Alerts.Kind.IDLE)
                && isCancel(d.changes.get(1), Alerts.Kind.UNREACHABLE)
                && isCancel(d.changes.get(2), Alerts.Kind.ACTION));
        check("url changed: idle restarts now", d.state.idleSince == T0 && !d.state.idleNotified);
        check("url changed: rest reset", d.state.unreachableSince == 0 && !d.state.unreachableNotified
                && d.state.actionNotified.isEmpty() && d.state.passedSince.isEmpty());
        check("url changed: url stored", URL_B.equals(d.state.alertUrl));

        d = Alerts.decide(all, d.state, URL_B, Lamp.Kind.IDLE, null, ALL, T0 + 5 * MIN);
        check("url changed: new server posts idle after grace",
                onlyPost(d, Alerts.Kind.IDLE, Alerts.IDLE_TEXT));

        Alerts.State fresh = new Alerts.State();
        d = Alerts.decide(all, fresh, URL_A, Lamp.Kind.RUNNING, Collections.emptyList(), ALL, T0);
        check("new install: cancels nothing", d.changes.isEmpty());
        check("new install: stores url", URL_A.equals(d.state.alertUrl));
    }

    // ---- Alerts.postFailed ------------------------------------------------

    private static void postFailed() {
        Alerts.Decision d = decide(settings(true, 0, false, 15, false), stateAt(URL_A), Lamp.Kind.IDLE,
                null, T0);
        Alerts.State back = Alerts.postFailed(d.state, d.changes.get(0));
        check("postFailed idle: not notified", !back.idleNotified);
        check("postFailed idle: since and url kept", back.idleSince == T0 && URL_A.equals(back.alertUrl));
        check("postFailed leaves input alone", d.state.idleNotified);

        d = decide(settings(false, 5, true, 0, false), stateAt(URL_A), Lamp.Kind.UNKNOWN, null, T0);
        back = Alerts.postFailed(d.state, d.changes.get(0));
        check("postFailed unreachable", !back.unreachableNotified && back.unreachableSince == T0
                && URL_A.equals(back.alertUrl));

        Alerts.Settings action = settings(false, 5, false, 15, true);
        String k = "p/r1 \u00b7 failed";
        String k2 = "p/r2 \u00b7 error";
        Alerts.State stored = stateAt(URL_A);
        stored.actionNotified = set(Arrays.asList(k));
        d = decide(action, stored, Lamp.Kind.IDLE, Arrays.asList(k, k2), T0);
        back = Alerts.postFailed(d.state, d.changes.get(0));
        check("postFailed action same url: back to stored set", set(Arrays.asList(k)).equals(back.actionNotified));

        Alerts.State fromA = stateAt(URL_A);
        fromA.actionNotified = set(Arrays.asList(k));
        d = Alerts.decide(action, fromA, URL_B, Lamp.Kind.IDLE, Arrays.asList(k), ALL, T0);
        check("url changed + post: cancel then post k", d.changes.size() == 2
                && isCancel(d.changes.get(0), Alerts.Kind.ACTION)
                && isPost(d.changes.get(1), Alerts.Kind.ACTION, k));
        back = Alerts.postFailed(d.state, d.changes.get(1));
        check("url changed + failed post: action empty", back.actionNotified.isEmpty());
        check("url changed + failed post: url is B", URL_B.equals(back.alertUrl));

        d = Alerts.decide(action, back, URL_B, Lamp.Kind.IDLE, Arrays.asList(k), ALL, T0 + MIN);
        check("url changed + failed post: next decide posts k again", onlyPost(d, Alerts.Kind.ACTION, k));
    }

    // ---- Grace options ----------------------------------------------------

    private static void graceOptions() {
        check("idle options", Arrays.equals(new int[] {0, 5, 15, 30}, Alerts.IDLE_GRACE_OPTIONS));
        check("unreachable options", Arrays.equals(new int[] {1, 2, 5, 15}, Alerts.UNREACHABLE_GRACE_OPTIONS));
        check("idle default", Alerts.DEFAULT_IDLE_GRACE_MIN == 5);
        check("unreachable default", Alerts.DEFAULT_UNREACHABLE_GRACE_MIN == 2);
        check("idle default is an option", Alerts.IDLE_GRACE_OPTIONS[Alerts.graceIndex(Alerts.IDLE_GRACE_OPTIONS,
                Alerts.DEFAULT_IDLE_GRACE_MIN, -1)] == 5);
        check("unreachable default is an option", Alerts.UNREACHABLE_GRACE_OPTIONS[Alerts.graceIndex(
                Alerts.UNREACHABLE_GRACE_OPTIONS, Alerts.DEFAULT_UNREACHABLE_GRACE_MIN, -1)] == 2);
        check("graceIndex finds first", Alerts.graceIndex(Alerts.IDLE_GRACE_OPTIONS, 0, 5) == 0);
        check("graceIndex finds last", Alerts.graceIndex(Alerts.IDLE_GRACE_OPTIONS, 30, 5) == 3);
        check("graceIndex unknown value gives fallback",
                Alerts.graceIndex(Alerts.UNREACHABLE_GRACE_OPTIONS, 0, 15) == 3);
        check("graceIndex fallback before value",
                Alerts.graceIndex(Alerts.IDLE_GRACE_OPTIONS, 7, 0) == 0);
        check("graceIndex stored 30 selects unreachable default",
                Alerts.graceIndex(Alerts.UNREACHABLE_GRACE_OPTIONS, 30, Alerts.DEFAULT_UNREACHABLE_GRACE_MIN) == 1);

        int[] unr = Alerts.UNREACHABLE_GRACE_OPTIONS;
        int[] idle = Alerts.IDLE_GRACE_OPTIONS;
        check("graceMin unreachable 30 gives 2", Alerts.graceMin(unr, 30, 2) == 2);
        check("graceMin unreachable 5 kept", Alerts.graceMin(unr, 5, 2) == 5);
        check("graceMin unreachable 15 kept", Alerts.graceMin(unr, 15, 2) == 15);
        check("graceMin unreachable 1 kept", Alerts.graceMin(unr, 1, 2) == 1);
        check("graceMin unreachable 2 kept", Alerts.graceMin(unr, 2, 2) == 2);
        check("graceMin idle 0 kept", Alerts.graceMin(idle, 0, 5) == 0);
        check("graceMin idle 30 kept", Alerts.graceMin(idle, 30, 5) == 30);
        check("graceMin idle 7 gives 5", Alerts.graceMin(idle, 7, 5) == 5);
    }

    // ---- Helpers ----------------------------------------------------------

    private static Alerts.Settings settings(boolean idle, int idleGrace, boolean unreachable,
            int unreachableGrace, boolean action) {
        return new Alerts.Settings(idle, idleGrace, unreachable, unreachableGrace, action);
    }

    private static Alerts.State stateAt(String url) {
        Alerts.State state = new Alerts.State();
        state.alertUrl = url;
        return state;
    }

    private static Alerts.Decision decide(Alerts.Settings settings, Alerts.State state, Lamp.Kind lamp,
            List<String> runs, long now) {
        return Alerts.decide(settings, state, URL_A, lamp, runs, ALL, now);
    }

    private static boolean onlyPost(Alerts.Decision d, Alerts.Kind kind, String text) {
        return d.changes.size() == 1 && isPost(d.changes.get(0), kind, text);
    }

    private static boolean onlyCancel(Alerts.Decision d, Alerts.Kind kind) {
        return d.changes.size() == 1 && isCancel(d.changes.get(0), kind);
    }

    private static boolean isPost(Alerts.Change change, Alerts.Kind kind, String text) {
        return change.post && change.kind == kind && text.equals(change.text);
    }

    private static boolean isCancel(Alerts.Change change, Alerts.Kind kind) {
        return !change.post && change.kind == kind;
    }

    private static Set<String> set(List<String> keys) {
        return new LinkedHashSet<>(keys);
    }

    private static void unreadable(String name, String body) {
        check("needingYou null: " + name, Runs.needingYou(body) == null);
    }

    private static String status(String... projects) {
        return "{\"ok\":true,\"data\":{\"overall\":{\"running\":false,\"needs_attention\":false},"
                + "\"projects\":[" + String.join(",", projects) + "]}}";
    }

    private static String project(String... runs) {
        return "{\"project\":\"x\",\"runs\":[" + String.join(",", runs) + "]}";
    }

    private static String run(String project, String runId, String state) {
        return "{\"project\":\"" + project + "\",\"run_id\":\"" + runId + "\",\"state\":\"" + state + "\"}";
    }

    private static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }
}
