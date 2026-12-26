package app.gmlamp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds the runs in a {@code gm --json status} body that need HC, for the action-needed alert. */
final class Runs {
    private static final Set<String> NEEDING_YOU =
            Collections.unmodifiableSet(new HashSet<>(Arrays.asList("passed", "unvalidated", "failed", "error")));

    // Written as an escape because build.sh and test.sh run javac without -encoding.
    private static final String DOT = " \u00b7 ";

    private Runs() {
    }

    /** Whether {@code key}, from {@link #needingYou}, is a {@code passed} run. */
    static boolean isPassed(String key) {
        return key.endsWith(DOT + "passed");
    }

    /**
     * Returns one key {@code <project>/<run_id> · <state>} per run that needs HC, in JSON order,
     * or {@code null} if the runs cannot be read. Never throws.
     */
    static List<String> needingYou(String body) {
        if (Lamp.fromJson(body).kind == Lamp.Kind.UNKNOWN) {
            return null;
        }
        try {
            return keys(Json.parse(body));
        } catch (Malformed | RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    private static List<String> keys(Object root) throws Malformed {
        Map<String, Object> data = asObject(asObject(root).get("data"));
        List<String> keys = new ArrayList<>();
        for (Object project : asArray(data.get("projects"))) {
            for (Object run : asArray(asObject(project).get("runs"))) {
                Map<String, Object> fields = asObject(run);
                String projectName = asString(fields.get("project"));
                String runId = asString(fields.get("run_id"));
                String state = asString(fields.get("state"));
                if (NEEDING_YOU.contains(state)) {
                    keys.add(projectName + "/" + runId + DOT + state);
                }
            }
        }
        return keys;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object value) throws Malformed {
        if (!(value instanceof Map)) {
            throw new Malformed();
        }
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asArray(Object value) throws Malformed {
        if (!(value instanceof List)) {
            throw new Malformed();
        }
        return (List<Object>) value;
    }

    private static String asString(Object value) throws Malformed {
        if (!(value instanceof String)) {
            throw new Malformed();
        }
        return (String) value;
    }

    private static final class Malformed extends Exception {
        Malformed() {
            super(null, null, false, false);
        }
    }
}
