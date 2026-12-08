package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MusicBubbleStateTest {

    @Test
    public void statesFollowWhatTheLoadersReport() {
        assertEquals(MusicBubbleState.UPLOADING, MusicBubbleState.state(true, false, true, 0, 100, false));
        assertEquals(MusicBubbleState.DOWNLOADING, MusicBubbleState.state(false, true, false, 40, 100, false));
        assertEquals("streaming while playing is a download", MusicBubbleState.DOWNLOADING,
                MusicBubbleState.state(false, true, false, 40, 100, true));
        assertEquals(MusicBubbleState.STOPPED, MusicBubbleState.state(false, false, false, 45, 100, false));
        assertEquals("a stopped download stays visible while it plays the part it has", MusicBubbleState.STOPPED,
                MusicBubbleState.state(false, false, false, 45, 100, true));
        assertEquals(MusicBubbleState.PLAYING, MusicBubbleState.state(false, false, true, 0, 100, true));
        assertEquals(MusicBubbleState.SAVED, MusicBubbleState.state(false, false, true, 0, 100, false));
        assertEquals(MusicBubbleState.IDLE, MusicBubbleState.state(false, false, false, 0, 100, false));
        assertEquals("unknown size is never 'stopped'", MusicBubbleState.IDLE, MusicBubbleState.state(false, false, false, 45, 0, false));
        assertEquals("a finished download is saved, not stopped", MusicBubbleState.SAVED,
                MusicBubbleState.state(false, false, true, 100, 100, false));
    }

    @Test
    public void tonesMatchTheDesignLegend() {
        assertEquals(MusicBubbleState.TONE_ACCENT, MusicBubbleState.tone(MusicBubbleState.DOWNLOADING));
        assertEquals(MusicBubbleState.TONE_ACCENT, MusicBubbleState.tone(MusicBubbleState.UPLOADING));
        assertEquals(MusicBubbleState.TONE_ACCENT, MusicBubbleState.tone(MusicBubbleState.PLAYING));
        assertEquals(MusicBubbleState.TONE_WARN, MusicBubbleState.tone(MusicBubbleState.STOPPED));
        assertEquals(MusicBubbleState.TONE_OK, MusicBubbleState.tone(MusicBubbleState.SAVED));
        assertEquals(MusicBubbleState.TONE_NEUTRAL, MusicBubbleState.tone(MusicBubbleState.IDLE));
    }

    @Test
    public void formatFromMimeThenExtension() {
        assertEquals("MP3", MusicBubbleState.format("audio/mpeg", "x.bin"));
        assertEquals("FLAC", MusicBubbleState.format("audio/x-flac", null));
        assertEquals("M4A", MusicBubbleState.format("audio/mp4", null));
        assertEquals("OPUS", MusicBubbleState.format("application/octet-stream", "song.opus"));
        assertNull(MusicBubbleState.format(null, "no extension"));
        assertNull(MusicBubbleState.format(null, "weird.ext-with-dash"));
        assertNull(MusicBubbleState.format(null, null));
    }

    @Test
    public void fraction() {
        assertEquals(-1f, MusicBubbleState.fraction(10, 0), 0f);
        assertEquals(0.5f, MusicBubbleState.fraction(50, 100), 0f);
        assertEquals(1f, MusicBubbleState.fraction(150, 100), 0f);
    }
}
