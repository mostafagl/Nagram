package org.telegram.messenger;

import java.util.HashMap;

/**
 * [Parva] "Resume stopped downloads" (off by default; Telegram's own behaviour when off).
 *
 * tgnet ends a download request with RETRY_LIMIT after it was resent 6 times (10 for a forced one): on a link that
 * keeps dropping (VPN, V2Ray) a download then stops and the user has to tap it again, which starts it again from
 * what is already on disk. With this option FileLoader does that tap itself: after a short wait it loads the same
 * file again, with the same parameters. Nothing else about the transfer changes.
 *
 * Bounded: at most {@link #MAX_WITHOUT_PROGRESS} resumes in a row without a single new byte, with growing waits;
 * any progress since the previous stop starts the count again. Any other failure, a finished download, or the
 * user cancelling ends it.
 */
public final class DownloadAutoResume {

    /** FileLoadOperation's failure reason for RETRY_LIMIT. */
    public static final int REASON_RETRY_LIMIT = 2;
    static final int MAX_WITHOUT_PROGRESS = 6;
    static final long[] DELAYS_MS = {2_000, 4_000, 8_000, 15_000, 30_000, 30_000};
    private static final int MAX_TRACKED = 256;

    private static final class Attempts {
        int withoutProgress;
        long bytes = -1;
    }

    private final HashMap<String, Attempts> attempts = new HashMap<>();

    /**
     * A download of {@code fileName} stopped with {@code reason}, having {@code downloadedBytes} on disk.
     *
     * @return how long to wait before loading it again, or 0 to let it fail as in Telegram
     */
    public synchronized long onStopped(String fileName, int reason, long downloadedBytes) {
        if (fileName == null || reason != REASON_RETRY_LIMIT) {
            if (fileName != null) {
                attempts.remove(fileName);
            }
            return 0;
        }
        Attempts a = attempts.get(fileName);
        if (a == null) {
            if (attempts.size() >= MAX_TRACKED) {
                attempts.clear();
            }
            a = new Attempts();
            attempts.put(fileName, a);
        }
        if (downloadedBytes > a.bytes) {
            a.withoutProgress = 0;
            a.bytes = downloadedBytes;
        }
        if (a.withoutProgress >= MAX_WITHOUT_PROGRESS) {
            attempts.remove(fileName);
            return 0;
        }
        final long delay = DELAYS_MS[Math.min(a.withoutProgress, DELAYS_MS.length - 1)];
        a.withoutProgress++;
        return delay;
    }

    /** Finished, cancelled, or failed for good: nothing more to resume. */
    public synchronized void forget(String fileName) {
        if (fileName != null) {
            attempts.remove(fileName);
        }
    }
}
