package tw.nekomimi.nekogram.helpers;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Length limit of a video message (round video). Telegram's apps stop recording at one minute;
 * with "long video messages" on, Parvagram records up to {@link #LONG_MS}. The cap keeps the
 * encoder's buffers, the file and the upload bounded.
 */
public final class RoundVideoLimit {

    public static final long DEFAULT_MS = 60_000;
    public static final long LONG_MS = 10 * 60_000;

    private RoundVideoLimit() {
    }

    public static long maxMs(boolean longVideoMessages) {
        return longVideoMessages ? LONG_MS : DEFAULT_MS;
    }

    public static long maxMs() {
        return maxMs(NekoConfig.longVideoMessages);
    }

    /** When the recording UI stops by itself: half a second before the limit, as Telegram does. */
    public static long autoStopMs() {
        return maxMs() - 500;
    }
}
