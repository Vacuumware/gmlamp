package app.gmlamp;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the widget shows: the lamp colour and whether the attention ring is on. */
final class Lamp {
    enum Kind { RUNNING, IDLE, UNKNOWN }

    private static final Set<String> BUSY_STATES = setOf(
            "queued", "changing", "checking", "landing", "waiting_gate", "running");
    private static final Set<String> DONE_STATES = setOf(
            "merged", "cancelled", "superseded");
    private static final Set<String> SETTLES_WHEN_MERGED_STATES = setOf(
            "accepted", "unchecked");

    private static final Lamp UNKNOWN = new Lamp(Kind.UNKNOWN, false);

    final Kind kind;
    final boolean attention;

    private Lamp(Kind kind, boolean attention) {
        this.kind = kind;
        this.attention = attention;
    }

    static Lamp unknown() {
        return UNKNOWN;
    }

    /** Reads a {@code gm --json status} body. Never throws; any failure is unknown. */
    static Lamp fromJson(String body) {
        try {
            return read(Json.parse(body));
        } catch (Malformed | RuntimeException | StackOverflowError e) {
            // StackOverflowError: deeply nested input can overflow the recursive parser.
            return UNKNOWN;
        }
    }

    private static Lamp read(Object root) throws Malformed {
        Map<String, Object> top = asObject(root);
        if (!Boolean.TRUE.equals(top.get("ok"))) {
            throw new Malformed();
        }
        Map<String, Object> data = asObject(top.get("data"));
        boolean busy = false;
        boolean attention = false;
        for (Object projectValue : listOrNull(data, "projects")) {
            Map<String, Object> project = asObject(projectValue);
            for (Object runValue : listOrNull(project, "runs")) {
                Map<String, Object> run = asObject(runValue);
                String state = asString(run.get("state"));
                boolean runBusy = BUSY_STATES.contains(state);
                busy |= runBusy;
                attention |= needsAttention(run, state, runBusy);
            }
        }
        return new Lamp(busy ? Kind.RUNNING : Kind.IDLE, attention);
    }

    private static boolean needsAttention(Map<String, Object> run, String state, boolean busy)
            throws Malformed {
        if (state.equals("waiting_gate")) {
            return true;
        }
        return !busy && !isSettled(run, state);
    }

    private static boolean isSettled(Map<String, Object> run, String state) throws Malformed {
        if (DONE_STATES.contains(state)) {
            return true;
        }
        if (SETTLES_WHEN_MERGED_STATES.contains(state)) {
            String head = asString(run.get("head_sha"));
            String base = asString(run.get("base_sha"));
            Object stale = run.get("stale");
            if (!(stale instanceof Boolean)) {
                throw new Malformed();
            }
            return head.equals(base) && !((Boolean) stale);
        }
        return false;
    }

    /** A present {@code null} is an empty list; a missing field is malformed. */
    private static List<?> listOrNull(Map<String, Object> object, String key) throws Malformed {
        if (!object.containsKey(key)) {
            throw new Malformed();
        }
        Object value = object.get(key);
        if (value == null) {
            return Collections.emptyList();
        }
        if (!(value instanceof List)) {
            throw new Malformed();
        }
        return (List<?>) value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object value) throws Malformed {
        if (!(value instanceof Map)) {
            throw new Malformed();
        }
        return (Map<String, Object>) value;
    }

    private static String asString(Object value) throws Malformed {
        if (!(value instanceof String)) {
            throw new Malformed();
        }
        return (String) value;
    }

    private static Set<String> setOf(String... values) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));
    }

    private static final class Malformed extends Exception {
        Malformed() {
            super(null, null, false, false);
        }
    }
}
