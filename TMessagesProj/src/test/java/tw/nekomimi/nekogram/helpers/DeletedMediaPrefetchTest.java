package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DeletedMediaPrefetchTest {

    @Test
    public void musicVoiceAndRoundWithinCapsOnly() {
        assertTrue(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "audio", 5L << 20));
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "audio", DeletedMediaPrefetch.MAX_MUSIC + 1));
        assertTrue(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "round", 3L << 20));
        assertTrue(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "voice", 1L << 20));
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "video", 1L << 20));
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "document", 1L << 20));
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(true, true, true, "audio", 0));
    }

    @Test
    public void offWhenKeepingOrNetworkIsOff() {
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(false, true, true, "audio", 1L << 20));
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(true, false, true, "audio", 1L << 20));
        assertFalse(DeletedMediaPrefetch.shouldPrefetch(true, true, false, "audio", 1L << 20));
    }
}
