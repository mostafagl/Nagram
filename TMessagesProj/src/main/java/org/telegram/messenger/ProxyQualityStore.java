package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.telephony.TelephonyManager;
import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.utils.proxy.ProxySettings;
import org.telegram.utils.proxy.V2RayConfig;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Map;

/**
 * Remembers how each proxy worked, separately for each network (Wi-Fi, or the mobile operator),
 * so the smart proxy rotation starts from what worked here before, also after a restart or a
 * subscription refresh (which recreates the proxy objects). A config that works on one operator
 * is often blocked on another. Keys are hashes: no address or secret is written here.
 */
public final class ProxyQualityStore {

    static final int MAX_ENTRIES = 400;
    private static final String PREFS = "parva_proxy_quality";

    private final SharedPreferences preferences;

    ProxyQualityStore(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    private static ProxyQualityStore instance;

    static synchronized ProxyQualityStore get() {
        if (instance == null) {
            instance = new ProxyQualityStore(ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE));
        }
        return instance;
    }

    /** "wifi", "cell:&lt;MCC+MNC&gt;" or "other". Needs no permission beyond network state. */
    public static String currentNetworkKey(Context context) {
        try {
            final ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            final Network network = cm == null ? null : cm.getActiveNetwork();
            final NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return "wifi";
            }
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                final TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
                final String operator = tm == null ? null : tm.getNetworkOperator();
                return "cell:" + (TextUtils.isEmpty(operator) ? "?" : operator);
            }
        } catch (Throwable ignore) {
        }
        return "other";
    }

    /** Identifies a proxy by what it connects to, not by its name or the Java object. */
    static String proxyKey(ProxySettings settings) {
        String identity;
        if (settings.getType() == ProxySettings.Type.V2RAY) {
            final V2RayConfig config = V2RayConfig.parse(settings.getSecret());
            identity = config != null ? config.getDedupKey() : settings.getSecret();
        } else {
            identity = settings.getType() + "|" + settings.getAddress() + "|" + settings.getPort() + "|" + settings.getUser() + "|" + settings.getSecret();
        }
        return hash(identity);
    }

    static String hash(String value) {
        try {
            final byte[] digest = MessageDigest.getInstance("SHA-256").digest(String.valueOf(value).getBytes("UTF-8"));
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(String.valueOf(value).hashCode());
        }
    }

    /** Fills {@code health} from what was saved for this network and proxy. */
    void load(String networkKey, String proxyKey, ProxyRotationController.ProxyHealth health) {
        final String raw = preferences.getString(networkKey + "|" + proxyKey, null);
        if (raw == null) {
            return;
        }
        try {
            final JSONObject o = new JSONObject(raw);
            health.latency = o.optLong("l");
            health.jitter = o.optLong("j");
            health.checkSuccesses = o.optInt("c");
            health.connectionSuccesses = o.optInt("s");
            health.consecutiveFailures = o.optInt("f");
        } catch (Exception ignore) {
        }
    }

    void save(String networkKey, String proxyKey, ProxyRotationController.ProxyHealth health, long wallClock) {
        try {
            final JSONObject o = new JSONObject()
                    .put("l", health.latency).put("j", health.jitter)
                    .put("c", health.checkSuccesses).put("s", health.connectionSuccesses)
                    .put("f", health.consecutiveFailures).put("t", wallClock);
            final SharedPreferences.Editor editor = preferences.edit().putString(networkKey + "|" + proxyKey, o.toString());
            trim(editor, networkKey + "|" + proxyKey);
            editor.apply();
        } catch (Exception ignore) {
        }
    }

    /** Keeps the store bounded: the least recently updated entries go first. */
    private void trim(SharedPreferences.Editor editor, String keeping) {
        final Map<String, ?> all = preferences.getAll();
        if (all.size() < MAX_ENTRIES) {
            return;
        }
        final ArrayList<Map.Entry<String, Long>> ages = new ArrayList<>();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            if (entry.getKey().equals(keeping)) continue;
            long t = 0;
            try {
                t = new JSONObject(String.valueOf(entry.getValue())).optLong("t");
            } catch (Exception ignore) {
            }
            ages.add(new java.util.AbstractMap.SimpleEntry<>(entry.getKey(), t));
        }
        ages.sort((a, b) -> Long.compare(a.getValue(), b.getValue()));
        for (int i = 0; i <= all.size() - MAX_ENTRIES && i < ages.size(); i++) {
            editor.remove(ages.get(i).getKey());
        }
    }
}
