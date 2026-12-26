package app.gmlamp;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Plain-Java tests for {@link Lamp}, {@link Json}, and {@link Refresh}. Run with {@code ./test.sh}. */
public final class LampTest {
    private static int checks = 0;
    private static int failures = 0;

    public static void main(String[] args) {
        knownStatus();
        errorStatus();
        ignoresRuns();
        unknownStatus();
        jsonParsing();
        refreshDecisions();
        fetchRetry();
        supersededRefreshes();

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) {
            System.exit(1);
        }
    }

    // ---- Lamp -------------------------------------------------------------

    private static void knownStatus() {
        expect("running", overall("true", "false"), Lamp.Kind.RUNNING, false);
        expect("running with attention", overall("true", "true"), Lamp.Kind.RUNNING, true);
        expect("idle", overall("false", "false"), Lamp.Kind.IDLE, false);
        expect("idle with attention", overall("false", "true"), Lamp.Kind.IDLE, true);
    }

    private static void errorStatus() {
        expect("error missing, running (older gm)", overall("true", "false"), Lamp.Kind.RUNNING, false);
        expect("error missing, idle (older gm)", overall("false", "false"), Lamp.Kind.IDLE, false);

        expect("error false, running", overall("true", "false", "false"), Lamp.Kind.RUNNING, false);
        expect("error false, running with attention", overall("true", "true", "false"),
                Lamp.Kind.RUNNING, true);
        expect("error false, idle", overall("false", "false", "false"), Lamp.Kind.IDLE, false);
        expect("error false, idle with attention", overall("false", "true", "false"),
                Lamp.Kind.IDLE, true);

        expect("error while running", overall("true", "false", "true"), Lamp.Kind.ERROR, false);
        expect("error while idle", overall("false", "false", "true"), Lamp.Kind.ERROR, false);
        expect("error with attention", overall("false", "true", "true"), Lamp.Kind.ERROR, true);
        expect("error with attention while running", overall("true", "true", "true"),
                Lamp.Kind.ERROR, true);

        unknown("error null", overall("true", "true", "null"));
        unknown("error a string", overall("false", "true", "\"true\""));
        unknown("error a number", overall("false", "false", "1"));
        unknown("error true, running missing",
                data("{\"overall\":{\"needs_attention\":true,\"error\":true}}"));
        unknown("error true, needs_attention missing",
                data("{\"overall\":{\"running\":true,\"error\":true}}"));
        unknown("error true, running null", overall("null", "true", "true"));
        unknown("error true, ok false", "{\"ok\":false,\"data\":{\"overall\":"
                + "{\"running\":true,\"needs_attention\":true,\"error\":true}}}");
    }

    private static void ignoresRuns() {
        // Runs that the old rules would have read as busy, attention, or malformed.
        String body = data("{\"overall\":{\"running\":false,\"needs_attention\":false},"
                + "\"projects\":[{\"runs\":[{\"state\":\"checking\"},{\"state\":\"rejected\"},{}]}]}");
        expect("runs ignored", body, Lamp.Kind.IDLE, false);
        expect("projects missing", overall("true", "false"), Lamp.Kind.RUNNING, false);
        expect("extra overall fields ignored",
                data("{\"overall\":{\"running\":true,\"needs_attention\":true,\"x\":1}}"),
                Lamp.Kind.RUNNING, true);
    }

    private static void unknownStatus() {
        String validData = "{\"overall\":{\"running\":true,\"needs_attention\":true}}";
        unknown("empty body", "");
        unknown("null body", null);
        unknown("invalid JSON", "{\"ok\":true,");
        unknown("top level array", "[]");
        unknown("ok false", "{\"ok\":false,\"data\":" + validData + "}");
        unknown("ok missing", "{\"data\":" + validData + "}");
        unknown("ok is a string", "{\"ok\":\"true\",\"data\":" + validData + "}");
        unknown("data missing", "{\"ok\":true}");
        unknown("data null", data("null"));
        unknown("data not object", data("[]"));
        unknown("overall missing", data("{\"projects\":[]}"));
        unknown("overall null", data("{\"overall\":null}"));
        unknown("overall not object", data("{\"overall\":true}"));
        unknown("running missing", data("{\"overall\":{\"needs_attention\":false}}"));
        unknown("needs_attention missing", data("{\"overall\":{\"running\":false}}"));
        unknown("running null", overall("null", "false"));
        unknown("running a string", overall("\"true\"", "false"));
        unknown("running a number", overall("1", "false"));
        unknown("needs_attention null", overall("true", "null"));
        unknown("needs_attention a string", overall("false", "\"no\""));
        unknown("deeply nested", repeat("[", 100000));

        Lamp lamp = Lamp.unknown();
        check("unknown() kind", lamp.kind == Lamp.Kind.UNKNOWN);
        check("unknown() no ring", !lamp.attention);
    }

    // ---- Json -------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private static void jsonParsing() {
        check("escapes", "a\"b\\c/d\b\f\n\r\t".equals(
                Json.parse("\"a\\\"b\\\\c\\/d\\b\\f\\n\\r\\t\"")));
        check("unicode escape", "\u00e9\u20acG".equals(Json.parse("\"\\u00e9\\u20AC\\u0047\"")));
        check("surrogate pair", "\uD83D\uDE00".equals(Json.parse("\"\\ud83d\\ude00\"")));

        Map<String, Object> nested = (Map<String, Object>) Json.parse(
                " {\"a\": [1, [2, {\"b\": null}], true, false], \"c\": {}} ");
        List<Object> a = (List<Object>) nested.get("a");
        check("nested array size", a.size() == 4);
        check("nested number", Double.valueOf(1).equals(a.get(0)));
        Map<String, Object> inner = (Map<String, Object>) ((List<Object>) a.get(1)).get(1);
        check("null value kept", inner.containsKey("b") && inner.get("b") == null);
        check("booleans", Boolean.TRUE.equals(a.get(2)) && Boolean.FALSE.equals(a.get(3)));
        check("empty object", ((Map<String, Object>) nested.get("c")).isEmpty());

        check("zero", Double.valueOf(0).equals(Json.parse("0")));
        check("negative", Double.valueOf(-12).equals(Json.parse("-12")));
        check("fraction", Double.valueOf(3.25).equals(Json.parse("3.25")));
        check("exponent", Double.valueOf(-1.5e3).equals(Json.parse("-1.5E+3")));
        check("null", Json.parse("null") == null);

        for (String bad : Arrays.asList(
                "", " ", "{} x", "[1] ]", "truex", "nul", "01", "1.", ".5", "-", "1e",
                "+1", "[1,]", "{\"a\":1,}", "{a:1}", "{\"a\" 1}", "'a'", "\"abc",
                "\"\\x\"", "\"\\u12G4\"", "\"tab\there\"", "[1 2]")) {
            rejects(bad);
        }
    }

    // ---- Refresh ----------------------------------------------------------

    private static void refreshDecisions() {
        check("refresh alarm with widgets refreshes all",
                Refresh.onBroadcast(Refresh.ACTION, 1) == Refresh.Step.REFRESH_ALL);
        check("refresh alarm with several widgets refreshes all",
                Refresh.onBroadcast(Refresh.ACTION, 3) == Refresh.Step.REFRESH_ALL);
        check("refresh alarm with no widgets cancels the alarm",
                Refresh.onBroadcast(Refresh.ACTION, 0) == Refresh.Step.CANCEL_ALARM);

        String[] otherActions = {
            "android.appwidget.action.APPWIDGET_UPDATE",
            "android.appwidget.action.APPWIDGET_DISABLED",
            "app.gmlamp.action.OTHER",
            null,
        };
        for (String action : otherActions) {
            check("delegates " + action + " with widgets",
                    Refresh.onBroadcast(action, 1) == Refresh.Step.DELEGATE);
            check("delegates " + action + " with no widgets",
                    Refresh.onBroadcast(action, 0) == Refresh.Step.DELEGATE);
        }

        check("action name", "app.gmlamp.action.REFRESH".equals(Refresh.ACTION));
        check("interval about a minute", Refresh.INTERVAL_MILLIS == 60_000);
    }

    private static void fetchRetry() {
        check("fetch deadline 20s", Refresh.FETCH_DEADLINE_MILLIS == 20_000);
        check("attempt timeout 8s", Refresh.ATTEMPT_TIMEOUT_MILLIS == 8_000);
        check("retry pause 1s", Refresh.RETRY_PAUSE_MILLIS == 1_000);

        check("no retry when the lamp is known", !Refresh.shouldRetry(false, 20_000));
        check("no retry when known, even at the edge", !Refresh.shouldRetry(false, 3_000));
        check("retry when unknown with plenty of time", Refresh.shouldRetry(true, 19_000));
        check("retry when unknown at exactly 3000 ms", Refresh.shouldRetry(true, 3_000));
        check("no retry at 2999 ms", !Refresh.shouldRetry(true, 2_999));
        check("no retry at 0 ms", !Refresh.shouldRetry(true, 0));
        check("no retry past the deadline", !Refresh.shouldRetry(true, -500));
    }

    private static void supersededRefreshes() {
        int a = Refresh.begin();
        check("a lone refresh is the latest", Refresh.isLatest(a));
        int b = Refresh.begin();
        check("an older refresh is superseded by a newer one", !Refresh.isLatest(a));
        check("the newer refresh is the latest", Refresh.isLatest(b));
        check("ids increase", b > a);
    }

    // ---- helpers ----------------------------------------------------------

    private static String data(String data) {
        return "{\"ok\":true,\"data\":" + data + "}";
    }

    private static String overall(String running, String needsAttention) {
        return data("{\"overall\":{\"running\":" + running
                + ",\"needs_attention\":" + needsAttention + "}}");
    }

    private static String overall(String running, String needsAttention, String error) {
        return data("{\"overall\":{\"running\":" + running
                + ",\"needs_attention\":" + needsAttention + ",\"error\":" + error + "}}");
    }

    private static void expect(String name, String body, Lamp.Kind kind, boolean attention) {
        Lamp lamp = Lamp.fromJson(body);
        check(name + ": kind " + kind + " (got " + lamp.kind + ")", lamp.kind == kind);
        check(name + ": attention " + attention, lamp.attention == attention);
    }

    private static void unknown(String name, String body) {
        expect(name, body, Lamp.Kind.UNKNOWN, false);
    }

    private static void rejects(String json) {
        boolean threw = false;
        try {
            Json.parse(json);
        } catch (IllegalArgumentException e) {
            threw = true;
        }
        check("rejects " + json, threw);
    }

    private static String repeat(String s, int times) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < times; i++) {
            out.append(s);
        }
        return out.toString();
    }

    private static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }
}
