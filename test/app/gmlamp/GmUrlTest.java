package app.gmlamp;

/** Plain-Java tests for {@link GmUrl}. Run with {@code ./test.sh}. */
public final class GmUrlTest {
    private static int checks = 0;
    private static int failures = 0;

    public static void main(String[] args) {
        validUrls();
        invalidUrls();

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void validUrls() {
        expect("https://gm.example.ts.net/", "https://gm.example.ts.net/status.json");
        expect("http://100.64.0.1:8080", "http://100.64.0.1:8080/status.json");
        expect("https://h/gm/", "https://h/gm/status.json");
        expect("https://h", "https://h/status.json");
        expect("HTTPS://h/", "HTTPS://h/status.json");
        expect("Http://h", "Http://h/status.json");
        expect("  https://h/ \n", "https://h/status.json");
        expect("\thttp://h:8080/gm\t", "http://h:8080/gm/status.json");
        expect("https://h///", "https://h/status.json");
        expect("https://h/gm//", "https://h/gm/status.json");
    }

    private static void invalidUrls() {
        String[] bad = {
            "ftp://h/",
            "ftp://x",
            "h/",
            "https://",
            "https:///gm",
            "https://h/?x=1",
            "https://h/?",
            "https://h/#top",
            "https:h",
            "https://h h/",
            "mailto:hc@example.com",
            "",
            "   ",
            null,
        };
        for (String url : bad) {
            expect(url, null);
        }
    }

    private static void expect(String input, String expected) {
        String got = GmUrl.statusUrl(input);
        boolean ok = expected == null ? got == null : expected.equals(got);
        check("statusUrl(" + input + ") = " + expected + " (got " + got + ")", ok);
    }

    private static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }
}
