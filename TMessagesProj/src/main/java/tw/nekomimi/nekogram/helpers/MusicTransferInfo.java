package tw.nekomimi.nekogram.helpers;

import java.util.Locale;

/**
 * [Parva] Text of the music bubble's transfer line ("2.8 / 4.4 MB · 64% · 820 KB/s") and idle line
 * ("3:45 · 8.6 MB · 320 kbps"). Display only: computed from the progress Telegram's FileLoader already reports,
 * nothing about the transfer changes. Pure Java (unit tested).
 */
public final class MusicTransferInfo {

    private static final String SEP = " · ";

    private MusicTransferInfo() {
    }

    public static int percent(long done, long total) {
        if (total <= 0) return 0;
        return (int) Math.max(0, Math.min(100, done * 100 / total));
    }

    private static final String[] UNITS = {"B", "KB", "MB", "GB"};

    private static int unit(long bytes) {
        int u = 0;
        double v = bytes;
        while (v >= 1024 && u < UNITS.length - 1) {
            v /= 1024;
            u++;
        }
        return u;
    }

    private static String number(long bytes, int unit) {
        final double v = bytes / Math.pow(1024, unit);
        return unit == 0 ? String.valueOf(bytes) : String.format(Locale.US, "%.1f", v);
    }

    public static String size(long bytes) {
        final int u = unit(Math.max(0, bytes));
        return number(Math.max(0, bytes), u) + " " + UNITS[u];
    }

    /** "820 KB/s", "1.2 MB/s"; empty when unknown. */
    public static String speed(long bytesPerSecond) {
        return bytesPerSecond <= 0 ? "" : size(bytesPerSecond) + "/s";
    }

    /** Average bitrate from file size and duration, rounded to a common value when close to one; 0 when unknown. */
    public static int kbps(long sizeBytes, double durationSec) {
        if (sizeBytes <= 0 || durationSec < 1) return 0;
        final int raw = (int) Math.round(sizeBytes * 8 / 1000.0 / durationSec);
        for (int common : new int[]{64, 96, 128, 160, 192, 256, 320}) {
            if (Math.abs(raw - common) <= common * 0.04) return common;
        }
        return raw;
    }

    /** The full transfer line, then shorter ones for a narrow bubble: pick the first that fits. */
    public static String[] transferLines(long done, long total, long bytesPerSecond) {
        final int u = unit(Math.max(0, total));
        final String pct = percent(done, total) + "%";
        final String amount = number(Math.max(0, Math.min(done, total)), u) + " / " + number(total, u) + " " + UNITS[u];
        final String sp = speed(bytesPerSecond);
        if (sp.isEmpty()) {
            return new String[]{amount + SEP + pct, pct};
        }
        return new String[]{amount + SEP + pct + SEP + sp, pct + SEP + sp, pct};
    }

    /** The idle line, then shorter ones: duration · size · bitrate. */
    public static String[] idleLines(String duration, long sizeBytes, int kbps) {
        if (sizeBytes <= 0) return new String[]{duration};
        final String withSize = duration + SEP + size(sizeBytes);
        if (kbps <= 0) return new String[]{withSize, duration};
        return new String[]{withSize + SEP + kbps + " kbps", withSize, duration};
    }

    /** Transfer speed from successive progress reports, smoothed; restarts when the file or its progress goes back. */
    public static final class SpeedMeter {
        private Object file;
        private long lastBytes = -1;
        private long lastMs;
        private double bytesPerSecond;

        public long update(Object file, long bytes, long nowMs) {
            if (file == null || !file.equals(this.file) || bytes < lastBytes || lastBytes < 0) {
                this.file = file;
                lastBytes = bytes;
                lastMs = nowMs;
                bytesPerSecond = 0;
                return 0;
            }
            final long dt = nowMs - lastMs;
            if (dt >= 250) {
                final double sample = (bytes - lastBytes) * 1000.0 / dt;
                bytesPerSecond = bytesPerSecond <= 0 ? sample : bytesPerSecond * 0.6 + sample * 0.4;
                lastBytes = bytes;
                lastMs = nowMs;
            } else if (dt > 3000) {
                bytesPerSecond = 0;
            }
            return Math.round(bytesPerSecond);
        }

        public long current(long nowMs) {
            return nowMs - lastMs > 4000 ? 0 : Math.round(bytesPerSecond); // stalled: no stale speed
        }
    }
}
