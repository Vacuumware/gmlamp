package app.gmlamp;

import java.net.URI;
import java.net.URISyntaxException;

/** Pure Java: checks a Gitomat dashboard URL and derives its status URL. */
final class GmUrl {

    private GmUrl() {}

    /**
     * Returns {@code <dashboardUrl>/status.json}, or {@code null} if the URL is not an
     * http(s) URL with a host and without a query or fragment.
     */
    static String statusUrl(String dashboardUrl) {
        if (dashboardUrl == null) {
            return null;
        }
        String url = dashboardUrl.trim();
        if (!isValid(url)) {
            return null;
        }
        return stripTrailingSlashes(url) + "/status.json";
    }

    private static boolean isValid(String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                && host != null && !host.isEmpty()
                && uri.getRawQuery() == null
                && uri.getRawFragment() == null;
    }

    private static String stripTrailingSlashes(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        return url.substring(0, end);
    }
}
