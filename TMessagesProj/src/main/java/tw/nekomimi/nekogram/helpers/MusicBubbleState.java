package tw.nekomimi.nekogram.helpers;

import java.util.Locale;

/**
 * [Parva] What the redesigned music bubble and player show for a track, and in which colour. Pure Java (unit
 * tested); the inputs are what Telegram's cell and loaders already know, nothing here starts or stops a transfer.
 *
 * <p>Colours follow the approved design: accent (blue) for a transfer in progress or the played part, warn
 * (orange) for a download that stopped part way, ok (green) for a file that is fully saved, neutral otherwise.
 */
public final class MusicBubbleState {

    public static final int IDLE = 0;
    public static final int PLAYING = 1;
    public static final int DOWNLOADING = 2;
    public static final int UPLOADING = 3;
    /** Part of the file was downloaded in this session and nothing is loading it now. */
    public static final int STOPPED = 4;
    public static final int SAVED = 5;

    public static final int TONE_NEUTRAL = 0;
    public static final int TONE_ACCENT = 1;
    public static final int TONE_WARN = 2;
    public static final int TONE_OK = 3;

    private MusicBubbleState() {
    }

    /**
     * @param uploading the message is being sent with this file
     * @param loading   FileLoader is downloading the file now
     * @param saved     the whole file is on the device
     * @param loaded    bytes downloaded so far in this session (0 when unknown)
     * @param total     file size (0 when unknown)
     * @param playing   this track is the one playing, paused or not
     */
    public static int state(boolean uploading, boolean loading, boolean saved, long loaded, long total, boolean playing) {
        if (uploading) return UPLOADING;
        if (loading && !saved) return DOWNLOADING;
        if (!saved && loaded > 0 && total > 0 && loaded < total) return STOPPED;
        if (playing) return PLAYING;
        return saved ? SAVED : IDLE;
    }

    public static int tone(int state) {
        switch (state) {
            case DOWNLOADING:
            case UPLOADING:
            case PLAYING:
                return TONE_ACCENT;
            case STOPPED:
                return TONE_WARN;
            case SAVED:
                return TONE_OK;
            default:
                return TONE_NEUTRAL;
        }
    }

    /** Short format label ("MP3", "FLAC") from the mime type, else the file extension; null when unknown. */
    public static String format(String mime, String fileName) {
        if (mime != null) {
            switch (mime.toLowerCase(Locale.US)) {
                case "audio/mpeg":
                case "audio/mp3":
                case "audio/mpeg3":
                    return "MP3";
                case "audio/flac":
                case "audio/x-flac":
                    return "FLAC";
                case "audio/ogg":
                case "audio/opus":
                    return "OGG";
                case "audio/wav":
                case "audio/x-wav":
                case "audio/wave":
                    return "WAV";
                case "audio/aac":
                    return "AAC";
                case "audio/m4a":
                case "audio/x-m4a":
                case "audio/mp4":
                    return "M4A";
            }
        }
        if (fileName != null) {
            final int dot = fileName.lastIndexOf('.');
            if (dot >= 0 && dot < fileName.length() - 1) {
                final String ext = fileName.substring(dot + 1).toUpperCase(Locale.US);
                if (ext.length() <= 4 && ext.matches("[A-Z0-9]+")) return ext;
            }
        }
        return null;
    }

    /**
     * Sleep timer "at the end of this track": whether the track that just started means the armed one ended.
     * A different message (next, previous or a new pick) does; the same message again (repeat one) does not.
     */
    public static boolean endOfTrackReached(long armedDialog, int armedId, long dialog, int id) {
        return armedId != 0 && (dialog != armedDialog || id != armedId);
    }

    /** Fraction 0..1 of a transfer, -1 when there is none to show. */
    public static float fraction(long done, long total) {
        if (total <= 0 || done < 0) return -1;
        return Math.min(1f, done / (float) total);
    }
}
