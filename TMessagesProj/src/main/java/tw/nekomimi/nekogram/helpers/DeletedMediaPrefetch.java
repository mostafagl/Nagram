package tw.nekomimi.nekogram.helpers;

/**
 * [Parva] Which media of a chat whose deleted messages are kept is downloaded ahead of time.
 *
 * Once a message is deleted, Telegram no longer serves its file (refreshing the file reference asks the server
 * for the message, and it is gone), so a kept deleted message can only play media that was on the device before
 * the deletion. Voice and round video messages are small and come down with the stock auto-download; music is
 * not, so in chats whose deleted media is kept it is fetched as the message is shown, up to a size cap, on a
 * network where auto-download is on. Pure Java: unit tested.
 */
public final class DeletedMediaPrefetch {

    public static final String KIND_VOICE = "voice";
    public static final String KIND_ROUND = "round";
    public static final String KIND_MUSIC = "audio";

    /** Music up to this size; voice / round messages up to {@link #MAX_SMALL}. */
    public static final long MAX_MUSIC = 20L * 1024 * 1024;
    public static final long MAX_SMALL = 32L * 1024 * 1024;

    private DeletedMediaPrefetch() {
    }

    /**
     * @param keepingDeleted deleted messages are kept in chats
     * @param saveMedia      media of deleted messages is kept, for this kind of chat
     * @param networkAllowed auto-download is on for the current network
     * @param kind           the media's kind ({@code voice}, {@code round}, {@code audio}, others)
     * @param size           its size in bytes (0: unknown)
     */
    public static boolean shouldPrefetch(boolean keepingDeleted, boolean saveMedia, boolean networkAllowed, String kind, long size) {
        if (!keepingDeleted || !saveMedia || !networkAllowed || kind == null || size <= 0) {
            return false;
        }
        switch (kind) {
            case KIND_MUSIC:
                return size <= MAX_MUSIC;
            case KIND_VOICE:
            case KIND_ROUND:
                return size <= MAX_SMALL;
            default:
                return false;
        }
    }
}
