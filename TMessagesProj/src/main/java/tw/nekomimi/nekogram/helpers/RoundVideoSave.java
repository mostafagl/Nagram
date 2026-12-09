package tw.nekomimi.nekogram.helpers;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Saving video messages (round videos), which Telegram itself does not offer. The same rules as for
 * other media apply: only when the chat allows saving and the file is already on the device.
 */
public final class RoundVideoSave {

    private RoundVideoSave() {
    }

    /** Whether the message menu offers "save to gallery" and "save to downloads". */
    public static boolean canOffer(boolean isRoundVideo, boolean noforwardsOrPaidMedia, boolean fileOnDevice) {
        return isRoundVideo && !noforwardsOrPaidMedia && fileOnDevice;
    }

    /**
     * Round videos carry no file name, and the downloads saver needs one. Named after when the message
     * was sent, in the device's time zone, so saved files sort by date.
     */
    public static String fileName(long sentSeconds, TimeZone zone) {
        final SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US);
        format.setTimeZone(zone);
        return "video_message_" + format.format(new Date(sentSeconds * 1000L)) + ".mp4";
    }
}
