package app.gmlamp;

import java.util.Map;

/** What the widget shows: the lamp colour and whether the attention ring is on. */
final class Lamp {
    enum Kind { ERROR, RUNNING, IDLE, UNKNOWN }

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

    /**
     * Reads a {@code gm --json status} body. Only {@code ok} and {@code data.overall} matter:
     * gm decides what counts as an error, running, or needing attention. Never throws; any
     * failure is unknown.
     */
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
        Map<String, Object> overall = asObject(asObject(top.get("data")).get("overall"));
        boolean running = asBoolean(overall.get("running"));
        boolean attention = asBoolean(overall.get("needs_attention"));
        // An older gm does not send error, so missing means false. Present but not a boolean is
        // unknown: gmlamp does not guess.
        boolean error = overall.containsKey("error") && asBoolean(overall.get("error"));
        Kind kind = error ? Kind.ERROR : running ? Kind.RUNNING : Kind.IDLE;
        return new Lamp(kind, attention);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object value) throws Malformed {
        if (!(value instanceof Map)) {
            throw new Malformed();
        }
        return (Map<String, Object>) value;
    }

    private static boolean asBoolean(Object value) throws Malformed {
        if (!(value instanceof Boolean)) {
            throw new Malformed();
        }
        return (Boolean) value;
    }

    private static final class Malformed extends Exception {
        Malformed() {
            super(null, null, false, false);
        }
    }
}
