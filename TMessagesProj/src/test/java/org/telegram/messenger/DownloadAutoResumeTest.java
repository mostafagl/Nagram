package org.telegram.messenger;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DownloadAutoResumeTest {

    @Test
    public void otherFailuresStopAsInTelegram() {
        DownloadAutoResume resume = new DownloadAutoResume();
        assertEquals(0, resume.onStopped("a.jpg", 0, 100));
        assertEquals(0, resume.onStopped("a.jpg", 1, 100));
        assertEquals(0, resume.onStopped("a.jpg", -1, 100));
        assertEquals(0, resume.onStopped(null, DownloadAutoResume.REASON_RETRY_LIMIT, 100));
    }

    @Test
    public void withoutProgressItWaitsLongerThenGivesUp() {
        DownloadAutoResume resume = new DownloadAutoResume();
        long[] expected = {2_000, 4_000, 8_000, 15_000, 30_000, 30_000};
        for (long delay : expected) {
            assertEquals(delay, resume.onStopped("song.mp3", DownloadAutoResume.REASON_RETRY_LIMIT, 4096));
        }
        assertEquals("the 7th stop in a row without a new byte is final", 0,
                resume.onStopped("song.mp3", DownloadAutoResume.REASON_RETRY_LIMIT, 4096));
        assertEquals("a later tap starts counting again", 2_000,
                resume.onStopped("song.mp3", DownloadAutoResume.REASON_RETRY_LIMIT, 4096));
    }

    @Test
    public void progressSincePreviousStopStartsTheCountAgain() {
        DownloadAutoResume resume = new DownloadAutoResume();
        for (int i = 0; i < 5; i++) {
            resume.onStopped("video.mp4", DownloadAutoResume.REASON_RETRY_LIMIT, 1024);
        }
        assertEquals(2_000, resume.onStopped("video.mp4", DownloadAutoResume.REASON_RETRY_LIMIT, 2048));
        assertEquals(4_000, resume.onStopped("video.mp4", DownloadAutoResume.REASON_RETRY_LIMIT, 2048));
    }

    @Test
    public void filesAreCountedSeparatelyAndForgotten() {
        DownloadAutoResume resume = new DownloadAutoResume();
        resume.onStopped("a", DownloadAutoResume.REASON_RETRY_LIMIT, 0);
        resume.onStopped("a", DownloadAutoResume.REASON_RETRY_LIMIT, 0);
        assertEquals(2_000, resume.onStopped("b", DownloadAutoResume.REASON_RETRY_LIMIT, 0));
        resume.forget("a");
        assertEquals(2_000, resume.onStopped("a", DownloadAutoResume.REASON_RETRY_LIMIT, 0));
        assertEquals("another failure ends the resumes", 0, resume.onStopped("a", 0, 0));
        assertEquals(2_000, resume.onStopped("a", DownloadAutoResume.REASON_RETRY_LIMIT, 0));
    }
}
