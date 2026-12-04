package tw.nekomimi.nekogram.helpers;

/**
 * [Parva] Which media of a chat whose deleted messages are kept is downloaded ahead of time.
 *
 * Once a message is deleted, Telegram no longer serves its file (refreshing the file reference asks the server
 * for the message, and it is gone), so a kept deleted message can only play media that was on the device before
 * the deletion. So in private chats (not bots) whose deleted messages and media are kept, music, voice and round
 * video messages are allowed through the stock auto-download (as a message arrives, MessagesStorage's receipt-time
 * download of recent messages, or as it is shown), up to a size cap — smaller off Wi-Fi — and only on a network
 * where auto-download is on. Groups and channels are left to the user's own auto-download settings. Pure Java: unit
 * tested.
 */
public final class DeletedMediaPrefetch {

    public static final String KIND_VOICE = "voice";
    public static final String KIND_ROUND = "round";
    public static final String KIND_MUSIC = "audio";

    /** Music up to this size on Wi-Fi ({@link #MAX_MUSIC_MOBILE} otherwise); voice / round messages up to
     *  {@link #MAX_SMALL}. */
    public static final long MAX_MUSIC = 20L * 1024 * 1024;
    public static final long MAX_MUSIC_MOBILE = 8L * 1024 * 1024;
    public static final long MAX_SMALL = 32L * 1024 * 1024;

    private DeletedMediaPrefetch() {
    }

    /**
     * @param keepingDeleted deleted messages are kept in chats
     * @param saveMedia      media of deleted messages is kept, and the chat is a private one (not a bot)
     * @param wifi           on Wi-Fi (music has a smaller cap otherwise)
     * @param kind           the media's kind ({@code voice}, {@code round}, {@code audio}, others)
     * @param size           its size in bytes (0: unknown)
     */
    public static boolean shouldPrefetch(boolean keepingDeleted, boolean saveMedia, boolean wifi, String kind, long size) {
        if (!keepingDeleted || !saveMedia || kind == null || size <= 0) {
            return false;
        }
        switch (kind) {
            case KIND_MUSIC:
                return size <= (wifi ? MAX_MUSIC : MAX_MUSIC_MOBILE);
            case KIND_VOICE:
            case KIND_ROUND:
                return size <= MAX_SMALL;
            default:
                return false;
        }
    }
}
