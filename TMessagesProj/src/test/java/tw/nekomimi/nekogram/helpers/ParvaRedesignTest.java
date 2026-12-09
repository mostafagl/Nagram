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

    @Test
    public void pausedVoiceButtonTurnsBackUpright() {
        // a pause leaves no tilt: every angle ends on a multiple of 90 degrees, by the shortest turn
        for (float start = 0f; start < 360f; start += 7.5f) {
            float r = start;
            for (int frame = 0; frame < 120 && !ParvaRedesign.rotationSettled(r); frame++) {
                r = ParvaRedesign.settleRotation(r, 16);
            }
            assertTrue("settled from " + start + " at " + r, ParvaRedesign.rotationSettled(r));
            final float nearest = (Math.round(start / 90f) * 90f) % 360f;
            assertEquals("from " + start, nearest, r, 0f);
        }
        // it eases: one frame moves part of the way, toward the nearer upright angle
        final float one = ParvaRedesign.settleRotation(30f, 16);
        assertTrue(one < 30f && one > 0f);
        final float two = ParvaRedesign.settleRotation(60f, 16);
        assertTrue(two > 60f && two < 90f);
        assertEquals(0f, ParvaRedesign.settleRotation(0f, 16), 0f);
    }

    @Test
    public void videoMessageLayoutKeepsTelegramWhereItHasItsOwn() {
        assertTrue(ParvaRedesign.roundLayout(true, true, false, false, false, false));
        assertFalse("Telegram's default look", ParvaRedesign.roundLayout(false, true, false, false, false, false));
        assertFalse("not a video message", ParvaRedesign.roundLayout(true, false, false, false, false, false));
        assertFalse("link preview", ParvaRedesign.roundLayout(true, true, true, false, false, false));
        assertFalse("open transcription", ParvaRedesign.roundLayout(true, true, false, true, false, false));
        assertFalse("view once", ParvaRedesign.roundLayout(true, true, false, false, true, false));
        assertFalse("compact layout", ParvaRedesign.roundLayout(true, true, false, false, false, true));
    }

    @Test
    public void ringAtRestPrefersTheDownload() {
        assertEquals(ParvaRedesign.ROUND_RING_DOWNLOAD, ParvaRedesign.roundRingAtRest(true, true));
        assertEquals(ParvaRedesign.ROUND_RING_UNWATCHED, ParvaRedesign.roundRingAtRest(false, true));
        assertEquals(ParvaRedesign.ROUND_RING_TRACK, ParvaRedesign.roundRingAtRest(false, false));
    }

    @Test
    public void saveChipOnlyWhereItFits() {
        assertEquals(106f, ParvaRedesign.saveChipLeft(100f, 60f, 200f, 6f), 0f);
        // exactly room for the chip and both gaps
        assertEquals(106f, ParvaRedesign.saveChipLeft(100f, 60f, 172f, 6f), 0f);
        assertTrue(Float.isNaN(ParvaRedesign.saveChipLeft(100f, 60f, 171f, 6f)));
    }
}
