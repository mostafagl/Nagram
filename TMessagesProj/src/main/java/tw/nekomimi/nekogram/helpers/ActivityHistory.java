package tw.nekomimi.nekogram.helpers;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * [Parva] A contact's online / offline history as this device received it from Telegram ({@code updateUserStatus}),
 * one small file per account and user. Only statuses Telegram actually sent are kept: a hidden last seen
 * ("recently", "last week") is never written, and nothing is inferred from other events. Bounded to
 * {@link #MAX_PER_USER} entries a user; pure Java (unit tested), called on a background queue.
 */
public final class ActivityHistory {

    /** Telegram said the user is online; {@code serverTime}: until when (its {@code expires}). */
    public static final int ONLINE = 1;
    /** Telegram said the user went offline; {@code serverTime}: the last time online it gave ({@code was_online}). */
    public static final int OFFLINE = 2;

    public static final int MAX_PER_USER = 300;
    /** An "online" while the last entry is already "online" and this recent is the same session (renewed). */
    static final long SAME_SESSION_MS = 10 * 60 * 1000L;

    public static final class Entry {
        public final int type;
        public final long observedMs; // when this device received it
        public final int serverTime;  // Telegram's own time (unix seconds) carried by the status, 0: none

        public Entry(int type, long observedMs, int serverTime) {
            this.type = type;
            this.observedMs = observedMs;
            this.serverTime = serverTime;
        }

        /** The moment the entry is about: for "offline", Telegram's last-online time when it gave one. */
        public long timeMs() {
            return type == OFFLINE && serverTime > 0 ? serverTime * 1000L : observedMs;
        }
    }

    private ActivityHistory() {
    }

    static String encode(Entry e) {
        return e.type + "," + e.observedMs + "," + e.serverTime;
    }

    static Entry decode(String line) {
        if (line == null) return null;
        final String[] parts = line.trim().split(",");
        if (parts.length != 3) return null;
        try {
            final int type = Integer.parseInt(parts[0]);
            if (type != ONLINE && type != OFFLINE) return null;
            final long observed = Long.parseLong(parts[1]);
            final int server = Integer.parseInt(parts[2]);
            if (observed <= 0 || server < 0) return null;
            return new Entry(type, observed, server);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Oldest first. A missing or unreadable file reads as empty; malformed lines are skipped. */
    static List<Entry> readAll(File file) {
        final ArrayList<Entry> out = new ArrayList<>();
        if (file == null || !file.isFile()) return out;
        try (BufferedReader r = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = r.readLine()) != null) {
                final Entry e = decode(line);
                if (e != null) out.add(e);
            }
        } catch (IOException ignore) {
        }
        return out;
    }

    /**
     * True when {@code e} repeats {@code last}: the same offline, or an online renewing the same session (seen again
     * soon after it was recorded, or before the online it recorded had long expired).
     */
    static boolean isRepeat(Entry last, Entry e) {
        if (last == null || last.type != e.type) return false;
        if (e.type == OFFLINE) return last.serverTime == e.serverTime || e.serverTime == 0;
        final long sessionEnd = Math.max(last.observedMs, last.serverTime * 1000L);
        return e.observedMs - sessionEnd < SAME_SESSION_MS;
    }

    /** An offline whose last-online time is this much before a recorded online's expiry happened before that online. */
    static final int STALE_OFFLINE_SEC = 10 * 60;

    /**
     * Whether {@code e} adds something after {@code last}, at server time {@code nowServerSec}: an online that has
     * already expired is not "online now", an offline older than the newest recorded state is not news, and a
     * repeat is skipped. A status object can reach the client after it was current (in a late response), so this
     * keeps the history to what is newer than what it already holds.
     */
    public static boolean isNews(Entry last, Entry e, int nowServerSec) {
        if (e.type == ONLINE) {
            if (e.serverTime > 0 && nowServerSec > 0 && e.serverTime <= nowServerSec) return false;
        } else if (last != null && e.serverTime > 0) {
            if (last.type == OFFLINE && last.serverTime > 0 && e.serverTime < last.serverTime) return false;
            if (last.type == ONLINE && last.serverTime > 0 && e.serverTime < last.serverTime - STALE_OFFLINE_SEC) return false;
        }
        return !isRepeat(last, e);
    }

    /** The newest entry, or null. */
    static Entry last(File file) {
        final List<Entry> all = readAll(file);
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    /** Deletes one user's history (in step with {@link #append}). */
    public static synchronized void delete(File file) {
        if (file != null) {
            file.delete();
            new File(file.getPath() + ".tmp").delete();
        }
    }

    /** Adds {@code e} unless it repeats the last entry; keeps the newest {@link #MAX_PER_USER}. False: not added. */
    public static synchronized boolean append(File file, Entry e) {
        if (file == null || e == null) return false;
        final List<Entry> all = readAll(file);
        if (!all.isEmpty() && isRepeat(all.get(all.size() - 1), e)) return false;
        final File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return false;
        try {
            if (all.size() >= MAX_PER_USER) {
                all.add(e);
                final List<Entry> keep = all.subList(all.size() - MAX_PER_USER, all.size());
                final File tmp = new File(file.getPath() + ".tmp");
                try (Writer w = new FileWriter(tmp, false)) {
                    for (Entry k : keep) w.write(encode(k) + "\n");
                }
                if (!tmp.renameTo(file)) {
                    tmp.delete();
                    return false;
                }
            } else {
                try (Writer w = new FileWriter(file, true)) {
                    w.write(encode(e) + "\n");
                }
            }
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    /** Newest first. */
    public static synchronized List<Entry> read(File file) {
        final List<Entry> all = readAll(file);
        Collections.reverse(all);
        return all;
    }

    /** Deletes a directory of history files (an account's), as the account is removed or history cleared. */
    public static synchronized void deleteAll(File dir) {
        final File[] files = dir != null ? dir.listFiles() : null;
        if (files != null) for (File f : files) f.delete();
        if (dir != null) dir.delete();
    }
}
