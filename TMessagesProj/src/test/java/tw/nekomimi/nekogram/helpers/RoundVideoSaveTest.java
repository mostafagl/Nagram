package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.TimeZone;

public class RoundVideoSaveTest {

    @Test
    public void offeredOnlyForDownloadedRoundVideosThatMayBeSaved() {
        assertTrue(RoundVideoSave.canOffer(true, false, true));
        assertFalse("protected chats and paid media stay unsaveable", RoundVideoSave.canOffer(true, true, true));
        assertFalse("nothing to save before the download", RoundVideoSave.canOffer(true, false, false));
        assertFalse("other media keep Telegram's own options", RoundVideoSave.canOffer(false, false, true));
    }

    @Test
    public void fileNameFollowsTheSendTimeAndIsAnMp4() {
        assertEquals("video_message_2026-12-09_13-52-07.mp4",
                RoundVideoSave.fileName(1796824327L, TimeZone.getTimeZone("UTC")));
        assertEquals("video_message_2026-12-09_17-22-07.mp4",
                RoundVideoSave.fileName(1796824327L, TimeZone.getTimeZone("Asia/Tehran")));
    }
}
