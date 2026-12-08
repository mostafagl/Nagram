package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

public class ActivityHistoryTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void onlineRenewalsInOneSessionAreOneEntryAndOfflineEndsIt() throws Exception {
        final File f = new File(tmp.getRoot(), "0/42.log");
        assertTrue(ActivityHistory.append(f, new ActivityHistory.Entry(ActivityHistory.ONLINE, 1_000_000L, 1300)));
        assertFalse(ActivityHistory.append(f, new ActivityHistory.Entry(ActivityHistory.ONLINE, 1_060_000L, 1360)));
        assertTrue(ActivityHistory.append(f, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 1_100_000L, 1090)));
        assertFalse(ActivityHistory.append(f, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 1_200_000L, 1090)));
        // a long gap: a new session even without an offline in between (one was missed)
        assertTrue(ActivityHistory.append(f, new ActivityHistory.Entry(ActivityHistory.ONLINE, 1_100_000L + ActivityHistory.SAME_SESSION_MS, 0)));
        final List<ActivityHistory.Entry> read = ActivityHistory.read(f);
        assertEquals(3, read.size());
        assertEquals(ActivityHistory.ONLINE, read.get(0).type); // newest first
        assertEquals(1_090_000L, read.get(1).timeMs()); // offline: Telegram's was_online
    }

    @Test
    public void boundedToTheNewest() {
        final File f = new File(tmp.getRoot(), "1/7.log");
        final int n = ActivityHistory.MAX_PER_USER + 25;
        for (int i = 0; i < n; i++) {
            ActivityHistory.append(f, new ActivityHistory.Entry(i % 2 == 0 ? ActivityHistory.ONLINE : ActivityHistory.OFFLINE, 1000L + i, i % 2 == 0 ? 0 : i));
        }
        final List<ActivityHistory.Entry> read = ActivityHistory.read(f);
        assertEquals(ActivityHistory.MAX_PER_USER, read.size());
        assertEquals(1000L + n - 1, read.get(0).observedMs);
        assertEquals(1000L + 25, read.get(read.size() - 1).observedMs);
    }

    @Test
    public void malformedLinesAndMissingFilesReadAsNothing() throws Exception {
        assertTrue(ActivityHistory.read(new File(tmp.getRoot(), "none.log")).isEmpty());
        final File f = tmp.newFile("bad.log");
        try (FileWriter w = new FileWriter(f)) {
            w.write("garbage\n3,100,0\n1,-5,0\n1,200,0\n2,300,abc\n");
        }
        final List<ActivityHistory.Entry> read = ActivityHistory.read(f);
        assertEquals(1, read.size());
        assertEquals(200L, read.get(0).observedMs);
        assertNull(ActivityHistory.decode("1,2"));
    }

    @Test
    public void accountsAreSeparateAndDeletedTogether() {
        final File a0 = new File(tmp.getRoot(), "0"), a1 = new File(tmp.getRoot(), "1");
        ActivityHistory.append(new File(a0, "5.log"), new ActivityHistory.Entry(ActivityHistory.ONLINE, 10, 0));
        ActivityHistory.append(new File(a1, "5.log"), new ActivityHistory.Entry(ActivityHistory.OFFLINE, 20, 3));
        ActivityHistory.deleteAll(a0);
        assertTrue(ActivityHistory.read(new File(a0, "5.log")).isEmpty());
        assertEquals(1, ActivityHistory.read(new File(a1, "5.log")).size());
    }

    @Test
    public void timelineTabsSortNewestFirst() {
        final List<ActivityTimeline.Item> items = new ArrayList<>();
        items.add(ActivityTimeline.Item.change(10, ContactChanges.TYPE_NAME, null));
        items.add(ActivityTimeline.Item.change(30, ContactChanges.TYPE_PHONE, null));
        items.add(ActivityTimeline.Item.activity(20, ActivityHistory.ONLINE, null));
        items.add(ActivityTimeline.Item.change(40, ContactChanges.TYPE_PHOTO, null));
        items.add(ActivityTimeline.Item.change(50, ContactChanges.TYPE_BLOCKED, null));
        assertEquals(5, ActivityTimeline.forTab(items, ActivityTimeline.TAB_ALL).size());
        assertEquals(50, ActivityTimeline.forTab(items, ActivityTimeline.TAB_ALL).get(0).timeMs);
        final List<ActivityTimeline.Item> profile = ActivityTimeline.forTab(items, ActivityTimeline.TAB_PROFILE);
        assertEquals(2, profile.size());
        assertEquals(40, profile.get(0).timeMs);
        assertEquals(1, ActivityTimeline.forTab(items, ActivityTimeline.TAB_ONLINE).size());
        assertEquals(2, ActivityTimeline.forTab(items, ActivityTimeline.TAB_OTHER).size());
    }

    @Test
    public void onlineSeenAgainBeforeItsExpiryIsTheSameSession() {
        // a user object with the same online status arrives with most responses: one entry while it lasts
        final ActivityHistory.Entry first = new ActivityHistory.Entry(ActivityHistory.ONLINE, 1_000_000L, 2_000); // until 2_000_000 ms
        assertTrue(ActivityHistory.isRepeat(first, new ActivityHistory.Entry(ActivityHistory.ONLINE, 1_900_000L, 2_200)));
        assertTrue(ActivityHistory.isRepeat(first, new ActivityHistory.Entry(ActivityHistory.ONLINE, 2_000_000L + ActivityHistory.SAME_SESSION_MS - 1, 0)));
        assertFalse(ActivityHistory.isRepeat(first, new ActivityHistory.Entry(ActivityHistory.ONLINE, 2_000_000L + ActivityHistory.SAME_SESSION_MS, 0)));
        assertFalse(ActivityHistory.isRepeat(first, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 1_100_000L, 1_050)));
        assertFalse(ActivityHistory.isRepeat(null, first));
    }

    @Test
    public void lastAndDeleteOneUser() {
        final File dir = new File(tmp.getRoot(), "2");
        final File a = new File(dir, "5.log"), b = new File(dir, "6.log");
        ActivityHistory.append(a, new ActivityHistory.Entry(ActivityHistory.ONLINE, 10, 0));
        ActivityHistory.append(a, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 20, 3));
        ActivityHistory.append(b, new ActivityHistory.Entry(ActivityHistory.ONLINE, 30, 0));
        assertEquals(ActivityHistory.OFFLINE, ActivityHistory.last(a).type);
        ActivityHistory.delete(a);
        assertNull(ActivityHistory.last(a));
        assertTrue(ActivityHistory.read(a).isEmpty());
        assertEquals("other contacts keep theirs", 1, ActivityHistory.read(b).size());
    }

    @Test
    public void lateStatusesAreNotNews() {
        final int now = 10_000;
        // an online that already expired (a late response) is not "online now"
        assertFalse(ActivityHistory.isNews(null, new ActivityHistory.Entry(ActivityHistory.ONLINE, 1L, now - 1), now));
        assertTrue(ActivityHistory.isNews(null, new ActivityHistory.Entry(ActivityHistory.ONLINE, 1L, now + 300), now));
        // an offline older than the newest recorded offline
        final ActivityHistory.Entry offline = new ActivityHistory.Entry(ActivityHistory.OFFLINE, 5L, 9_000);
        assertFalse(ActivityHistory.isNews(offline, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 6L, 8_000), now));
        assertTrue(ActivityHistory.isNews(offline, new ActivityHistory.Entry(ActivityHistory.ONLINE, 6L, now + 300), now));
        // an offline from before a recorded online began; the one ending that online is news
        final ActivityHistory.Entry online = new ActivityHistory.Entry(ActivityHistory.ONLINE, 7L, now + 300);
        assertFalse(ActivityHistory.isNews(online, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 8L, 9_000), now));
        assertTrue(ActivityHistory.isNews(online, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 8L, now + 100), now));
        // the first status of a contact, offline at any time, is what Telegram says: news
        assertTrue(ActivityHistory.isNews(null, new ActivityHistory.Entry(ActivityHistory.OFFLINE, 9L, 1_000), now));
    }
}
