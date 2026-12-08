package tw.nekomimi.nekogram.helpers;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Approximate last seen for people who hide theirs ("last seen recently"), like AyuGram's local
 * last seen. Telegram itself notices when such a user is active (they send a message in any chat
 * you share, type, or read your messages) and shows them online for a moment; this keeps the
 * latest of those moments on this device and shows it after "last seen recently".
 */
public final class LocalLastSeen {
    private static final ConcurrentHashMap<String, Integer> cache = new ConcurrentHashMap<>();

    private LocalLastSeen() {
    }

    private static SharedPreferences prefs() {
        SharedPreferences preferences = ApplicationLoader.applicationContext.getSharedPreferences("parva_last_seen", Context.MODE_PRIVATE);
        if (!preferences.getBoolean("activity_history_removed", false)) {
            SharedPreferences.Editor editor = preferences.edit();
            for (String key : preferences.getAll().keySet()) if (key.startsWith("history_")) editor.remove(key);
            editor.putBoolean("activity_history_removed", true).apply();
        }
        return preferences;
    }

    public static boolean isEnabled() {
        return prefs().getBoolean("enabled", true);
    }

    public static void setEnabled(boolean enabled) {
        prefs().edit().putBoolean("enabled", enabled).apply();
    }

    private static String key(int account, long userId) {
        return account + ":" + userId;
    }

    public static synchronized void record(int account, long userId, int date) {
        if (!isEnabled()) return;
        if (userId <= 0 || date <= 0 || userId == UserConfig.getInstance(account).getClientUserId()) {
            return;
        }
        final String k = key(account, userId);
        final Integer old = get(k);
        if (old == null || old < date) {
            cache.put(k, date);
            prefs().edit().putInt(k, date).apply();
        }
    }

    /** [Parva] The account's online / offline history files ({@link ActivityHistory}). */
    private static java.io.File historyDir(int account) {
        return new java.io.File(new java.io.File(ApplicationLoader.getFilesDirFixed(), "parva_activity"), String.valueOf(account));
    }

    /** [Parva] The newest history entry of each account:user, to skip repeats without reading the file. */
    private static final ConcurrentHashMap<String, ActivityHistory.Entry> lastEntries = new ConcurrentHashMap<>();

    /**
     * [Parva] A status Telegram gave for {@code userId}: pushed ({@code updateUserStatus}), in a user object of a
     * server response, or in {@code contacts.getStatuses}. Online and offline go to the contact's activity history;
     * hidden statuses (recently, last week, last month) and anything from the local cache are never passed here.
     */
    public static void recordServerStatus(int account, long userId, org.telegram.tgnet.TLRPC.UserStatus status) {
        if (status instanceof org.telegram.tgnet.TLRPC.TL_userStatusOnline) {
            recordStatus(account, userId, true, status.expires);
        } else if (status instanceof org.telegram.tgnet.TLRPC.TL_userStatusOffline) {
            recordStatus(account, userId, false, status.expires); // its was_online, kept in expires
        }
    }

    /**
     * [Parva] Online (until {@code serverTime}) or offline (last online at {@code serverTime}) goes to the contact's
     * activity history. With local last seen off nothing is recorded.
     */
    public static void recordStatus(int account, long userId, boolean online, int serverTime) {
        if (userId <= 0 || !isEnabled() || userId == UserConfig.getInstance(account).getClientUserId()) {
            return;
        }
        final ActivityHistory.Entry entry = new ActivityHistory.Entry(online ? ActivityHistory.ONLINE : ActivityHistory.OFFLINE, System.currentTimeMillis(), Math.max(0, serverTime));
        final String k = key(account, userId);
        final int now = org.telegram.tgnet.ConnectionsManager.getInstance(account).getCurrentTime();
        if (!ActivityHistory.isNews(lastEntries.get(k), entry, now)) {
            return; // the same status again (user objects come with most responses): no disk work
        }
        final java.io.File file = historyFile(account, userId);
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            ActivityHistory.Entry last = lastEntries.get(k);
            if (last == null) {
                last = ActivityHistory.last(file);
                if (last != null) lastEntries.put(k, last);
            }
            if (ActivityHistory.isNews(last, entry, now) && ActivityHistory.append(file, entry)) {
                lastEntries.put(k, entry);
            }
        });
    }

    private static java.io.File historyFile(int account, long userId) {
        return new java.io.File(historyDir(account), userId + ".log");
    }

    /** [Parva] {@code userId}'s online / offline history on this account, newest first (read from disk: off the UI thread when long). */
    public static java.util.List<ActivityHistory.Entry> getHistory(int account, long userId) {
        return ActivityHistory.read(historyFile(account, userId));
    }

    /** [Parva] Deletes one contact's online / offline history (after any write already queued), then runs {@code done} on the UI thread. */
    public static void clearHistory(int account, long userId, Runnable done) {
        final String k = key(account, userId);
        final java.io.File file = historyFile(account, userId);
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            ActivityHistory.delete(file);
            lastEntries.remove(k);
            if (done != null) org.telegram.messenger.AndroidUtilities.runOnUIThread(done);
        });
    }

    /** [Parva] Deletes the online / offline history of every contact on this account (as {@link #clearHistory}). */
    public static void clearAllHistory(int account, Runnable done) {
        final String prefix = account + ":";
        final java.io.File dir = historyDir(account);
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            ActivityHistory.deleteAll(dir);
            lastEntries.keySet().removeIf(k -> k.startsWith(prefix));
            if (done != null) org.telegram.messenger.AndroidUtilities.runOnUIThread(done);
        });
    }

    public static synchronized void clearAccount(int account) {
        try {
            ActivityHistory.deleteAll(historyDir(account));
        } catch (Throwable ignore) {
        }
        String prefix = account + ":";
        lastEntries.keySet().removeIf(k -> k.startsWith(prefix));
        SharedPreferences.Editor editor = prefs().edit().remove("history_" + account);
        for (String k : prefs().getAll().keySet()) if (k.startsWith(prefix)) editor.remove(k);
        cache.keySet().removeIf(k -> k.startsWith(prefix));
        editor.apply();
    }

    private static Integer get(String k) {
        Integer value = cache.get(k);
        if (value == null) {
            final int stored = prefs().getInt(k, 0);
            if (stored == 0) {
                return null;
            }
            value = stored;
            cache.put(k, value);
        }
        return value;
    }

    /** The last moment {@code userId} was seen active by this device (unix time), or 0. */
    public static int getTime(int account, long userId) {
        final Integer value = get(key(account, userId));
        return value == null ? 0 : value;
    }

    /** "≈ last seen today at 14:32" in place of {@code hidden} ("last seen recently", etc.), when known. */
    public static String decorate(int account, long userId, String hidden) {
        if (!isEnabled()) {
            return hidden;
        }
        final int time = getTime(account, userId);
        if (time == 0) {
            return hidden;
        }
        return LocaleController.formatString(R.string.LocalLastSeenFormat, LocaleController.formatDateOnline(time, null));
    }
}
