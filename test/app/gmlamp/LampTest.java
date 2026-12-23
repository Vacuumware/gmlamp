package app.gmlamp;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Plain-Java tests for {@link Lamp} and {@link Json}. Run with {@code ./test.sh}. */
public final class LampTest {
    private static int checks = 0;
    private static int failures = 0;

    public static void main(String[] args) {
        busyStates();
        settledStates();
        attentionStates();
        acrossProjects();
        emptyStatus();
        unknownStatus();
        jsonParsing();

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) {
            System.exit(1);
        }
    }

    // ---- Lamp -------------------------------------------------------------

    private static void busyStates() {
        for (String state : Arrays.asList("queued", "changing", "checking", "landing", "running")) {
            expect(state, oneRun(state), Lamp.Kind.RUNNING, false);
        }
        expect("waiting_gate", oneRun("waiting_gate"), Lamp.Kind.RUNNING, true);
    }

    private static void settledStates() {
        for (String state : Arrays.asList("merged", "cancelled", "superseded")) {
            expect(state, oneRun(state), Lamp.Kind.IDLE, false);
        }
        for (String state : Arrays.asList("accepted", "unchecked")) {
            expect(state + " merged", runStatus(run(state, "abc", "abc", false)),
                    Lamp.Kind.IDLE, false);
        }
    }

    private static void attentionStates() {
        for (String state : Arrays.asList("accepted", "unchecked")) {
            expect(state + " with changes", runStatus(run(state, "abc", "def", false)),
                    Lamp.Kind.IDLE, true);
            expect(state + " stale", runStatus(run(state, "abc", "abc", true)),
                    Lamp.Kind.IDLE, true);
        }
        for (String state : Arrays.asList("rejected", "errored", "failed", "mystery")) {
            expect(state, oneRun(state), Lamp.Kind.IDLE, true);
        }
    }

    private static void acrossProjects() {
        String body = status("[" + project("[" + simpleRun("checking") + "]") + ","
                + project("[" + simpleRun("rejected") + "]") + "]");
        expect("busy and rejected in two projects", body, Lamp.Kind.RUNNING, true);
    }

    private static void emptyStatus() {
        expect("empty projects", status("[]"), Lamp.Kind.IDLE, false);
        expect("projects null", status("null"), Lamp.Kind.IDLE, false);
        expect("runs null", status("[" + project("null") + "]"), Lamp.Kind.IDLE, false);
        expect("runs empty", status("[" + project("[]") + "]"), Lamp.Kind.IDLE, false);
    }

    private static void unknownStatus() {
        unknown("empty body", "");
        unknown("null body", null);
        unknown("invalid JSON", "{\"ok\":true,");
        unknown("top level array", "[]");
        unknown("ok false", "{\"ok\":false,\"data\":{\"projects\":[]}}");
        unknown("ok missing", "{\"data\":{\"projects\":[]}}");
        unknown("ok is a string", "{\"ok\":\"true\",\"data\":{\"projects\":[]}}");
        unknown("data missing", "{\"ok\":true}");
        unknown("data null", "{\"ok\":true,\"data\":null}");
        unknown("data not object", "{\"ok\":true,\"data\":[]}");
        unknown("projects missing", "{\"ok\":true,\"data\":{}}");
        unknown("projects not array", status("{}"));
        unknown("project not object", status("[1]"));
        unknown("project without runs", "{\"ok\":true,\"data\":{\"projects\":[{}]}}");
        unknown("runs not array", status("[" + project("\"x\"") + "]"));
        unknown("run not object", runStatus("\"queued\""));
        unknown("run without state", runStatus("{\"stale\":false}"));
        unknown("state not string", runStatus("{\"state\":1}"));
        unknown("state null", runStatus("{\"state\":null}"));
        unknown("accepted without stale",
                runStatus("{\"state\":\"accepted\",\"head_sha\":\"a\",\"base_sha\":\"a\"}"));
        unknown("unchecked stale not boolean",
                runStatus("{\"state\":\"unchecked\",\"head_sha\":\"a\",\"base_sha\":\"a\",\"stale\":\"no\"}"));
        unknown("accepted without head_sha",
                runStatus("{\"state\":\"accepted\",\"base_sha\":\"a\",\"stale\":false}"));
        unknown("accepted base_sha not string",
                runStatus("{\"state\":\"accepted\",\"head_sha\":\"a\",\"base_sha\":null,\"stale\":false}"));
        unknown("bad run after a busy one",
                runStatus(simpleRun("queued") + ",{}"));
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

    // ---- helpers ----------------------------------------------------------

    private static String status(String projects) {
        return "{\"ok\":true,\"data\":{\"projects\":" + projects + "}}";
    }

    private static String project(String runs) {
        return "{\"project\":\"p\",\"branch\":\"main\",\"runs\":" + runs + "}";
    }

    private static String runStatus(String runs) {
        return status("[" + project("[" + runs + "]") + "]");
    }

    private static String oneRun(String state) {
        return runStatus(simpleRun(state));
    }

    private static String simpleRun(String state) {
        return run(state, "abc", "def", false);
    }

    private static String run(String state, String baseSha, String headSha, boolean stale) {
        return "{\"state\":\"" + state + "\",\"stale\":" + stale
                + ",\"base_sha\":\"" + baseSha + "\",\"head_sha\":\"" + headSha + "\"}";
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
