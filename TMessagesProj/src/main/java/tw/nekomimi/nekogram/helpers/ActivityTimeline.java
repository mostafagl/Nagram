package tw.nekomimi.nekogram.helpers;

import java.util.ArrayList;
import java.util.List;

/**
 * [Parva] The tabs of a contact's activity list and which recorded items go in each: profile changes (photo, name,
 * username, bio), online / offline as received, and the rest (phone, blocked). Only what was recorded is shown;
 * pure Java (unit tested).
 */
public final class ActivityTimeline {

    public static final int TAB_ALL = 0;
    public static final int TAB_PROFILE = 1;
    public static final int TAB_ONLINE = 2;
    public static final int TAB_OTHER = 3;
    public static final int TAB_COUNT = 4;

    /** An item of the list: a ContactChanges event (its type) or an online / offline entry. */
    public static final class Item {
        public final long timeMs;
        public final int changeType;   // ContactChanges.TYPE_*, 0 for activity
        public final int activityType; // ActivityHistory.ONLINE / OFFLINE, 0 for a change
        public final Object source;

        private Item(long timeMs, int changeType, int activityType, Object source) {
            this.timeMs = timeMs;
            this.changeType = changeType;
            this.activityType = activityType;
            this.source = source;
        }

        public static Item change(long timeMs, int changeType, Object source) {
            return new Item(timeMs, changeType, 0, source);
        }

        public static Item activity(long timeMs, int activityType, Object source) {
            return new Item(timeMs, 0, activityType, source);
        }
    }

    private static final int PROFILE_TYPES = ContactChanges.TYPE_PHOTO | ContactChanges.TYPE_PHOTO_REMOVED
            | ContactChanges.TYPE_NAME | ContactChanges.TYPE_USERNAME | ContactChanges.TYPE_BIO;

    private ActivityTimeline() {
    }

    public static int tabOf(Item item) {
        if (item.activityType != 0) return TAB_ONLINE;
        return (item.changeType & PROFILE_TYPES) != 0 ? TAB_PROFILE : TAB_OTHER;
    }

    /** The items of {@code tab}, newest first. */
    public static List<Item> forTab(List<Item> items, int tab) {
        final ArrayList<Item> out = new ArrayList<>();
        for (Item i : items) {
            if (tab == TAB_ALL || tabOf(i) == tab) out.add(i);
        }
        out.sort((a, b) -> Long.compare(b.timeMs, a.timeMs));
        return out;
    }
}
