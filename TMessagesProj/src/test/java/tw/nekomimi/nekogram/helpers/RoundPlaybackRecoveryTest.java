package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RoundPlaybackRecoveryTest {

    @Test
    public void restartsFromTheWholeFileAfterAStall() {
        assertTrue(RoundPlaybackRecovery.shouldRestartFromFile(true, false, 3000, 900_000, 900_000));
        assertTrue(RoundPlaybackRecovery.shouldRestartFromFile(true, false, Long.MAX_VALUE, 900_000, 900_000)); // player error
        assertTrue(RoundPlaybackRecovery.shouldRestartFromFile(true, false, 5000, 900_000, 0)); // size unknown, file there
    }

    @Test
    public void leavesShortBufferingPartialFilesAndFilePlaybackAlone() {
        assertFalse(RoundPlaybackRecovery.shouldRestartFromFile(true, false, 2999, 900_000, 900_000));
        assertFalse(RoundPlaybackRecovery.shouldRestartFromFile(true, false, 5000, 400_000, 900_000)); // still downloading
        assertFalse(RoundPlaybackRecovery.shouldRestartFromFile(true, false, 5000, 0, 900_000));
        assertFalse(RoundPlaybackRecovery.shouldRestartFromFile(false, false, 5000, 900_000, 900_000)); // already from file
        assertFalse(RoundPlaybackRecovery.shouldRestartFromFile(true, true, 5000, 900_000, 900_000)); // only once
    }
}
