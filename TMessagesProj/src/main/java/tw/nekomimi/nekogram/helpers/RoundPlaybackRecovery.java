package tw.nekomimi.nekogram.helpers;

/**
 * [Parva] When a voice / round video message that started playing from the network stream (its file wasn't all
 * there yet) stops making progress — stuck buffering, or the player failed — while its whole file is now on the
 * device, playback is restarted from that file at the same position, once per message, instead of staying frozen
 * until the user stops and plays it again. Pure Java: unit tested.
 */
public final class RoundPlaybackRecovery {

    /** Buffering this long while playing counts as stuck. */
    public static final long STALL_MS = 3000;

    private RoundPlaybackRecovery() {
    }

    /**
     * @param fromStream    playback was prepared from the stream ({@code tg://}), not from the file
     * @param alreadyTried  this message's playback was already restarted from its file once
     * @param stalledMs     how long it has been buffering while playing (or {@link Long#MAX_VALUE} on a player error)
     * @param fileLength    the length of the file on the device (0: none)
     * @param expectedSize  the document's size (0: unknown)
     */
    public static boolean shouldRestartFromFile(boolean fromStream, boolean alreadyTried, long stalledMs, long fileLength, long expectedSize) {
        if (!fromStream || alreadyTried || stalledMs < STALL_MS || fileLength <= 0) {
            return false;
        }
        return expectedSize <= 0 || fileLength >= expectedSize;
    }
}
