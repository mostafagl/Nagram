package xyz.nextalone.nagram.network;

import java.util.Locale;

/**
 * Translation requests carry the text of messages (in the URL query or the body, also to LLM providers
 * at any address) and their responses carry its translation; others carry keys in headers. The network
 * log keeps the address without query, the status and timing; a response body only for a plain GET that
 * isn't a translation. So message contents and keys are never stored in it.
 */
public final class NetworkLogRedaction {

    public static final String REDACTED = "[not logged: message text]";

    private NetworkLogRedaction() {
    }

    public static boolean carriesMessageText(String url) {
        if (url == null) {
            return false;
        }
        final String u = url.toLowerCase(Locale.ROOT);
        return u.contains("translat") || u.contains("deepl") || u.contains("transmart") || u.contains("lingocloud");
    }

    public static boolean mayKeepResponse(String method, String url, String requestBody) {
        return "GET".equalsIgnoreCase(method) && (requestBody == null || requestBody.isEmpty())
                && url != null && url.indexOf('?') < 0 && !carriesMessageText(url);
    }

    /**
     * An error for the log: the exception class, and its message only when it quotes no URL query
     * (ktor's timeout messages quote the whole URL, with the text to translate).
     */
    public static String redactError(String exceptionClass, String message) {
        if (message == null || message.isEmpty()) {
            return exceptionClass;
        }
        if (message.indexOf('?') >= 0 || message.indexOf('=') >= 0 || message.toLowerCase(Locale.ROOT).contains("translat")) {
            return exceptionClass;
        }
        return exceptionClass + ": " + message;
    }

    /** The URL without its query and fragment. */
    public static String stripQuery(String url) {
        if (url == null) {
            return null;
        }
        int end = url.length();
        final int q = url.indexOf('?');
        if (q >= 0) end = q;
        final int h = url.indexOf('#');
        if (h >= 0 && h < end) end = h;
        return url.substring(0, end);
    }
}
