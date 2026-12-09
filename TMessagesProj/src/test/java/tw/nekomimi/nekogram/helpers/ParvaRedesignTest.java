package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ParvaRedesignTest {

    @Test
    public void telegramDefaultLookTurnsEveryRedesignOff() {
        assertFalse(ParvaRedesign.roundRing(false, false));
        assertFalse(ParvaRedesign.mediaTrace(false, false, false, false));
        assertFalse(ParvaRedesign.voiceShape(false, true));
    }

    @Test
    public void voiceShapeIsOnlyForVoiceMessages() {
        assertTrue(ParvaRedesign.voiceShape(true, true));
        assertFalse(ParvaRedesign.voiceShape(true, false));
    }

    @Test
    public void voiceShapeStaysNearTheCircle() {
        for (int i = 0; i < 360; i += 5) {
            final double theta = Math.toRadians(i);
            for (float m = 0f; m <= 1f; m += 0.25f) {
                final float r = ParvaRedesign.voiceShapeRadius(theta, m);
                assertTrue("outline stays inside the touch circle and around the icon: " + r, r > 0.85f && r <= 1.11f);
            }
        }
        // squircle: corners reach further than the sides
        assertTrue(ParvaRedesign.voiceShapeRadius(Math.PI / 4, 0f) > ParvaRedesign.voiceShapeRadius(0, 0f));
    }

    @Test
    public void morphMovesAtAFixedSpeedAndStops() {
        assertEquals(0.5f, ParvaRedesign.stepMorph(0f, 1f, 140), 1e-4f);
        assertEquals(1f, ParvaRedesign.stepMorph(0.9f, 1f, 1000), 0f);
        assertEquals(0f, ParvaRedesign.stepMorph(0.1f, 0f, 1000), 0f);
        assertEquals("no time, no change", 0.3f, ParvaRedesign.stepMorph(0.3f, 1f, -5), 0f);
    }

    @Test
    public void roundRingKeepsTelegramsDrawingInLinkPreviews() {
        assertTrue(ParvaRedesign.roundRing(true, false));
        assertFalse(ParvaRedesign.roundRing(true, true));
    }

    @Test
    public void traceOnlyOnSinglePlainMedia() {
        assertTrue(ParvaRedesign.mediaTrace(true, false, false, false));
        assertFalse("albums keep Telegram's progress", ParvaRedesign.mediaTrace(true, true, false, false));
        assertFalse("paid, spoiler and timed media keep Telegram's progress", ParvaRedesign.mediaTrace(true, false, true, false));
        assertFalse("secret chats keep Telegram's progress", ParvaRedesign.mediaTrace(true, false, false, true));
    }

    @Test
    public void voiceLabelShowsOnlyWhatTheClientKnows() {
        assertEquals(ParvaRedesign.VOICE_LABEL_DOWNLOADING, ParvaRedesign.voiceLabel(true, true, true));
        assertEquals(ParvaRedesign.VOICE_LABEL_PLAYING, ParvaRedesign.voiceLabel(false, true, true));
        assertEquals(ParvaRedesign.VOICE_LABEL_UNPLAYED, ParvaRedesign.voiceLabel(false, false, true));
        assertEquals("played and idle: no label", ParvaRedesign.VOICE_LABEL_NONE, ParvaRedesign.voiceLabel(false, false, false));
    }

    @Test
    public void tailFadesFromTheHead() {
        assertEquals(1f, ParvaRedesign.tailAlpha(0, 10), 0f);
        assertTrue(ParvaRedesign.tailAlpha(5, 10) < ParvaRedesign.tailAlpha(4, 10));
        assertEquals(0f, ParvaRedesign.tailAlpha(10, 10), 0f);
        assertEquals(0f, ParvaRedesign.tailAlpha(0, 0), 0f);
    }

    @Test
    public void traceStaysUntilItFades() {
        assertEquals(1f, ParvaRedesign.traceAlpha(0f), 0f);
        assertEquals(0.25f, ParvaRedesign.traceAlpha(0.75f), 1e-6f);
        assertEquals(0f, ParvaRedesign.traceAlpha(1f), 0f);
    }
}
