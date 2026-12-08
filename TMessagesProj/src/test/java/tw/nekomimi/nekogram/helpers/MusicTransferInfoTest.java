package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MusicTransferInfoTest {

    private static final long MB = 1024 * 1024;

    @Test
    public void transferLineUsesTheTotalsUnit() {
        assertArrayEquals(new String[]{"2.8 / 4.4 MB · 63% · 820.0 KB/s", "63% · 820.0 KB/s", "63%"},
                MusicTransferInfo.transferLines((long) (2.8 * MB), (long) (4.4 * MB), 820 * 1024));
        assertArrayEquals(new String[]{"0.0 / 4.4 MB · 0%", "0%"}, MusicTransferInfo.transferLines(0, (long) (4.4 * MB), 0));
        assertEquals(100, MusicTransferInfo.percent(5, 4));
        assertEquals(0, MusicTransferInfo.percent(5, 0));
    }

    @Test
    public void bitrateFromSizeAndDuration() {
        assertEquals(320, MusicTransferInfo.kbps(9_000_000, 225)); // 320.0
        assertEquals(128, MusicTransferInfo.kbps(3_700_000, 230)); // 128.7 → 128
        assertEquals(211, MusicTransferInfo.kbps(6_000_000, 227)); // not near a common rate
        assertEquals(0, MusicTransferInfo.kbps(6_000_000, 0));
        assertArrayEquals(new String[]{"3:45 · 8.6 MB · 320 kbps", "3:45 · 8.6 MB", "3:45"},
                MusicTransferInfo.idleLines("3:45", (long) (8.6 * MB), 320));
        assertArrayEquals(new String[]{"3:45"}, MusicTransferInfo.idleLines("3:45", 0, 320));
    }

    @Test
    public void speedIsSmoothedAndRestarts() {
        MusicTransferInfo.SpeedMeter m = new MusicTransferInfo.SpeedMeter();
        assertEquals(0, m.update("a", 0, 0));
        assertEquals(1000, m.update("a", 1000, 1000));
        assertEquals(1000, m.update("a", 1100, 1100)); // too soon for a new sample
        assertEquals(1240, m.update("a", 2600, 2000)); // 1000*0.6 + 1500*0.4
        assertEquals(0, m.current(7000)); // nothing for 5 s: stalled, no stale speed
        assertEquals(0, m.update("b", 5000, 3000)); // another file
        assertEquals(0, m.update("b", 100, 4000)); // went back (started again)
    }
}
