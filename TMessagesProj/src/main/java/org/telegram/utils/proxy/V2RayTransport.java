package org.telegram.utils.proxy;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.tgnet.RequestTimeDelegate;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import libv2ray.CoreCallbackHandler;
import libv2ray.CoreController;
import libv2ray.Libv2ray;

/**
 * Runs an Xray-core instance for a V2Ray share link and exposes it as a SOCKS5 proxy on
 * 127.0.0.1, so that tgnet can connect through it like through a regular SOCKS5 proxy.
 */
public final class V2RayTransport {

    private static final String DELAY_TEST_URL = "https://www.gstatic.com/generate_204";

    // Delay tests start a separate, inbound-less core each, so they never touch the running
    // connection. A few run in parallel so that testing a long list doesn't take minutes.
    private static final ExecutorService testExecutor = Executors.newFixedThreadPool(4, r -> {
        final Thread thread = new Thread(r, "v2ray-delay-test");
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static final Object lock = new Object();
    private static boolean initialized;
    private static CoreController controller;
    private static String runningLink;
    private static int runningPort;

    /**
     * Credentials of the local SOCKS5 port of the running core, new for every process. Without
     * them any app on the phone could use (or, by scanning localhost, detect) the proxy.
     */
    static final String LOCAL_USER = randomToken(12);
    static final String LOCAL_PASSWORD = randomToken(24);

    public static String getLocalUser() {
        return LOCAL_USER;
    }

    public static String getLocalPassword() {
        return LOCAL_PASSWORD;
    }

    static String randomToken(int bytes) {
        final byte[] raw = new byte[bytes];
        new java.security.SecureRandom().nextBytes(raw);
        final StringBuilder sb = new StringBuilder(bytes * 2);
        for (byte b : raw) {
            sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        }
        return sb.toString();
    }

    private V2RayTransport() {
    }

    /** @return local SOCKS5 port, or 0 if the core could not be started. */
    public static int start(String link) {
        final V2RayConfig config = V2RayConfig.parse(link);
        if (config == null) {
            return 0;
        }
        synchronized (lock) {
            if (controller != null && controller.getIsRunning() && link.equals(runningLink)) {
                return runningPort;
            }
            if (!CrashGuard.allowStart()) {
                return 0;
            }
            CoreController candidate = null;
            try {
                ensureInitialized();
                final int port = findFreePort();
                CrashGuard.starting();
                candidate = Libv2ray.newCoreController(new Callback());
                candidate.startLoop(config.buildConfig(port, LOCAL_USER, LOCAL_PASSWORD), 0);
                if (!candidate.getIsRunning()) {
                    throw new IllegalStateException("Candidate core is not running");
                }
                // Keep the old core alive until the replacement has actually started.
                final CoreController previous = controller;
                controller = candidate;
                runningLink = link;
                runningPort = port;
                if (previous != null) {
                    try { previous.stopLoop(); } catch (Throwable ignored) { }
                }
                return port;
            } catch (Throwable e) {
                if (candidate != null) {
                    try { candidate.stopLoop(); } catch (Throwable ignored) { }
                }
                FileLog.e("V2Ray candidate failed to start; previous transport retained");
                return 0;
            }
        }
    }

    /** Whether a core is currently running for the active V2Ray proxy. */
    public static boolean isRunning() {
        synchronized (lock) {
            return controller != null && controller.getIsRunning();
        }
    }

    public static void stop() {
        synchronized (lock) {
            stopInternal();
        }
    }

    /**
     * Blocking delay test through {@code config}, in ms, or -1 when the server doesn't answer.
     * Uses a separate core without inbounds, so it can run next to the active connection.
     */
    public static long measureDelaySync(V2RayConfig config) {
        try {
            ensureInitialized();
            final long time = Libv2ray.measureOutboundDelay(config.buildConfig(findFreePort()), DELAY_TEST_URL);
            return time > 0 ? time : -1;
        } catch (Throwable e) {
            return -1;
        }
    }

    // Telegram DC 2 (Amsterdam) and DC 4: plain MTProto over TCP 443, the same addresses tgnet starts with.
    private static final String[] TELEGRAM_PROBE_DCS = {"149.154.167.51", "149.154.167.91"};
    private static final int TELEGRAM_PROBE_PORT = 443;
    static final int TELEGRAM_PROBE_TIMEOUT_MS = 10_000;

    /**
     * Blocking Telegram round trip through the server in {@code config}, in ms, or -1. A
     * successful HTTP request to a website does not prove that the server reaches Telegram, so
     * pings shown for V2Ray configs come from this check. Uses a separate core, never the active one.
     */
    public static long measureTelegramDelaySync(V2RayConfig config) {
        final TemporaryCore core = startTemporary(config);
        if (core == null) {
            return -1;
        }
        try {
            for (String dc : TELEGRAM_PROBE_DCS) {
                final long time = probeTelegram(core.port, LOCAL_USER, LOCAL_PASSWORD, dc, TELEGRAM_PROBE_PORT, TELEGRAM_PROBE_TIMEOUT_MS);
                if (time > 0) {
                    return time;
                }
            }
            return -1;
        } finally {
            core.close();
        }
    }

    /**
     * Asks a Telegram DC for a key exchange nonce (unencrypted {@code req_pq_multi}, intermediate
     * transport) through the SOCKS5 proxy on 127.0.0.1:{@code socksPort}, the way tgnet reaches a
     * DC through the core. Needs no auth key, so it works on a fresh install with no connection,
     * when tgnet's own proxy check cannot run. Returns the round trip in ms, or -1.
     */
    static long probeTelegram(int socksPort, String dcIpv4, int dcPort, int timeoutMs) {
        return probeTelegram(socksPort, null, null, dcIpv4, dcPort, timeoutMs);
    }

    /** As above, authenticating with {@code user}/{@code password} (RFC 1929) when they are set. */
    static long probeTelegram(int socksPort, String user, String password, String dcIpv4, int dcPort, int timeoutMs) {
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), socksPort), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            socket.setTcpNoDelay(true);
            final java.io.DataInputStream in = new java.io.DataInputStream(socket.getInputStream());
            final java.io.OutputStream out = socket.getOutputStream();

            final boolean auth = user != null && password != null;
            out.write(new byte[]{5, 1, (byte) (auth ? 2 : 0)});
            final byte[] method = new byte[2];
            in.readFully(method);
            if (method[0] != 5 || method[1] != (auth ? 2 : 0)) {
                return -1;
            }
            if (auth) {
                final byte[] u = user.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                final byte[] p = password.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                final java.io.ByteArrayOutputStream login = new java.io.ByteArrayOutputStream();
                login.write(1);
                login.write(u.length);
                login.write(u);
                login.write(p.length);
                login.write(p);
                out.write(login.toByteArray());
                final byte[] status = new byte[2];
                in.readFully(status);
                if (status[1] != 0) {
                    return -1;
                }
            }
            final byte[] ip = InetAddress.getByName(dcIpv4).getAddress();
            if (ip.length != 4) {
                return -1;
            }
            out.write(new byte[]{5, 1, 0, 1, ip[0], ip[1], ip[2], ip[3], (byte) (dcPort >> 8), (byte) dcPort});
            final byte[] reply = new byte[4];
            in.readFully(reply);
            if (reply[0] != 5 || reply[1] != 0) {
                return -1;
            }
            final int boundLength = reply[3] == 1 ? 4 : reply[3] == 4 ? 16 : reply[3] == 3 ? (in.readUnsignedByte()) : -1;
            if (boundLength < 0) {
                return -1;
            }
            in.readFully(new byte[boundLength + 2]);

            final byte[] nonce = new byte[16];
            new java.security.SecureRandom().nextBytes(nonce);
            final java.nio.ByteBuffer packet = java.nio.ByteBuffer.allocate(4 + 4 + 40).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            packet.putInt(0xeeeeeeee); // intermediate transport tag
            packet.putInt(40);
            packet.putLong(0); // auth_key_id: unencrypted
            packet.putLong((System.currentTimeMillis() / 1000L) << 32); // message_id, divisible by 4
            packet.putInt(20);
            packet.putInt(0xbe7e8ef1); // req_pq_multi
            packet.put(nonce);
            final long start = android.os.SystemClock.elapsedRealtime();
            out.write(packet.array());
            out.flush();

            final byte[] lengthBytes = new byte[4];
            in.readFully(lengthBytes);
            final int length = java.nio.ByteBuffer.wrap(lengthBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
            if (length < 40 || length > 1024) {
                return -1;
            }
            final byte[] body = new byte[length];
            in.readFully(body);
            final long elapsed = android.os.SystemClock.elapsedRealtime() - start;
            final java.nio.ByteBuffer response = java.nio.ByteBuffer.wrap(body).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            if (response.getLong(0) != 0 || response.getInt(20) != 0x05162463) { // resPQ
                return -1;
            }
            for (int i = 0; i < 16; i++) {
                if (body[24 + i] != nonce[i]) {
                    return -1;
                }
            }
            return Math.max(1, elapsed);
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * Whether tgnet must use IPv4 DC addresses while Telegram goes through the local V2Ray core.
     * The DC address is dialled by the remote server, not by this phone, so the phone's IPv6 (an IPv6-only or
     * 464XLAT mobile network) says nothing about it; many V2Ray servers have no IPv6 egress, and
     * IPv6 DC addresses sent through them never connect. A strategy chosen by the user still wins.
     */
    public static boolean forcesIpv4(int customIpStrategy, boolean throughV2Ray) {
        return customIpStrategy == 0 && throughV2Ray;
    }

    /** No accessible physical route, denied VPN bypass, or unsupported direct protocol. */
    public static final long DIRECT_UNAVAILABLE = -2;

    /** Blocking functional HTTP test on a physical network, never a VPN-routed fallback. */
    public static long measureDirectDelaySync(V2RayConfig config) {
        DirectProxyNetwork network = DirectProxyNetwork.acquire();
        if (network == null) return DIRECT_UNAVAILABLE;
        try {
            ensureInitialized();
            long elapsed = Libv2ray.measureOutboundDelayOnNetwork(config.buildConfig(findFreePort()), DELAY_TEST_URL, network);
            return network.denied.get() || network.boundSockets.get() == 0 ? DIRECT_UNAVAILABLE
                    : (elapsed > 0 ? elapsed : (network.multipleAddresses.get() ? DIRECT_UNAVAILABLE : -1));
        } catch (LinkageError unavailableNativeBinding) {
            return DIRECT_UNAVAILABLE;
        } catch (Throwable e) {
            // Exceptions can contain server configuration. Return a status, never the text.
            return network.denied.get() || network.multipleAddresses.get() || network.boundSockets.get() == 0
                    ? DIRECT_UNAVAILABLE : -1;
        }
    }

    /**
     * Manual and subscription tests: without a VPN the test is a real Telegram request through the
     * server. Under a VPN tgnet cannot be bound to the physical network, so the isolated
     * physical-network HTTP test is kept there; it shows the server answers, not that Telegram does.
     */
    public static long measureManualDelaySync(V2RayConfig config) {
        return isVpnActiveOrUnknown() ? measureDirectDelaySync(config) : measureTelegramDelaySync(config);
    }

    /** Conservative guard for legacy tgnet probes, which cannot bind an Android Network. */
    public static boolean isVpnActiveOrUnknown() {
        try {
            android.net.ConnectivityManager manager = (android.net.ConnectivityManager)
                    ApplicationLoader.applicationContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            if (manager == null) return true;
            for (android.net.Network network : manager.getAllNetworks()) {
                android.net.NetworkCapabilities caps = manager.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
            return false;
        } catch (RuntimeException denied) {
            return true;
        }
    }

    /** Manual tests use an isolated physical-network core; unsupported protocols fail closed. */
    public static void checkDirectProxy(ProxySettings settings, RequestTimeDelegate delegate) {
        if (settings.getType() != ProxySettings.Type.V2RAY) {
            delegate.run(DIRECT_UNAVAILABLE);
            return;
        }
        final V2RayConfig config = V2RayConfig.parse(settings.getSecret());
        if (config == null) { delegate.run(-1); return; }
        testExecutor.execute(() -> delegate.run(measureManualDelaySync(config)));
    }

    /**
     * A short-lived extra core with its own SOCKS5 port, for downloads that must not depend on
     * (or disturb) the connection Telegram is using. Close it when done.
     */
    public static final class TemporaryCore implements AutoCloseable {
        private final CoreController core;
        public final int port;

        private TemporaryCore(CoreController core, int port) {
            this.core = core;
            this.port = port;
        }

        @Override
        public void close() {
            try {
                core.stopLoop();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /**
     * Starts a {@link TemporaryCore} for {@code config}, or returns null. Blocking. Its port takes
     * the same credentials as the running core's ({@link #getLocalUser()}); HTTP downloads reach it
     * through the {@link java.net.Authenticator} installed on first use.
     */
    public static TemporaryCore startTemporary(V2RayConfig config) {
        try {
            ensureInitialized();
            final int port = findFreePort();
            final CoreController core = Libv2ray.newCoreController(new Callback());
            core.startLoop(config.buildConfig(port, LOCAL_USER, LOCAL_PASSWORD), 0);
            return core.getIsRunning() ? new TemporaryCore(core, port) : null;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Local SOCKS5 port of the running core, or 0. */
    public static int getRunningPort() {
        synchronized (lock) {
            return controller != null && controller.getIsRunning() ? runningPort : 0;
        }
    }

    /** Measures a Telegram round trip through the server in {@code link} (see {@link #measureTelegramDelaySync}). */
    public static void checkDelay(String link, RequestTimeDelegate delegate) {
        final V2RayConfig config = V2RayConfig.parse(link);
        if (config == null) {
            delegate.run(-1);
            return;
        }
        testExecutor.execute(() -> delegate.run(measureTelegramDelaySync(config)));
    }

    private static void stopInternal() {
        if (controller != null) {
            try {
                controller.stopLoop();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            controller = null;
        }
        runningLink = null;
        runningPort = 0;
    }

    private static void ensureInitialized() {
        synchronized (lock) {
            if (!initialized) {
                Libv2ray.initCoreEnv(ApplicationLoader.applicationContext.getFilesDir().getAbsolutePath(), "");
                initialized = true;
            }
        }
    }

    private static boolean authenticatorInstalled;

    /**
     * A {@link java.net.Proxy} for HTTP downloads through a local core's port. Java's SOCKS client
     * takes the port's credentials from the default {@link java.net.Authenticator}, which answers
     * only for SOCKS5 on this phone's loopback address (Parvagram sets no other authenticator).
     */
    public static java.net.Proxy localSocks(int port) {
        synchronized (lock) {
            if (!authenticatorInstalled) {
                java.net.Authenticator.setDefault(new LocalSocksAuthenticator());
                authenticatorInstalled = true;
            }
        }
        return new java.net.Proxy(java.net.Proxy.Type.SOCKS, new java.net.InetSocketAddress("127.0.0.1", port));
    }

    static final class LocalSocksAuthenticator extends java.net.Authenticator {
        @Override
        protected java.net.PasswordAuthentication getPasswordAuthentication() {
            return credentialsFor(getRequestingProtocol(), getRequestingSite(), getRequestingHost());
        }

        static java.net.PasswordAuthentication credentialsFor(String protocol, InetAddress site, String host) {
            if (protocol == null || !protocol.toUpperCase(java.util.Locale.US).startsWith("SOCKS")) {
                return null;
            }
            final boolean loopback = site != null ? site.isLoopbackAddress() : "127.0.0.1".equals(host) || "localhost".equals(host);
            return loopback ? new java.net.PasswordAuthentication(LOCAL_USER, LOCAL_PASSWORD.toCharArray()) : null;
        }
    }

    private static int findFreePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    /**
     * If the native core takes the process down while starting, the next launch would start it
     * again (the proxy is still on) and crash again. A marker written before each start and
     * cleared once the core has run for a while detects that; after two such crashes in a row
     * the proxy is switched off so the app stays usable.
     */
    static final class CrashGuard {
        private static final String PREF_PENDING = "parva_v2ray_start_pending";
        private static final String PREF_CRASHES = "parva_v2ray_start_crashes";
        private static final long SURVIVE_MS = 15_000;
        private static boolean checked;

        static boolean allowStart() {
            final android.content.SharedPreferences prefs = org.telegram.messenger.MessagesController.getGlobalMainSettings();
            if (!checked) {
                checked = true;
                if (prefs.getBoolean(PREF_PENDING, false)) {
                    // The previous process died while (or right after) starting the core.
                    final int crashes = prefs.getInt(PREF_CRASHES, 0) + 1;
                    prefs.edit().putBoolean(PREF_PENDING, false).putInt(PREF_CRASHES, crashes).commit();
                    FileLog.e("v2ray core start did not survive the previous launch (" + crashes + ")");
                    if (crashes >= 2) {
                        prefs.edit().putInt(PREF_CRASHES, 0).putBoolean("proxy_enabled", false).commit();
                        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                            org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.proxySettingsChanged);
                            org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.showBulletin,
                                    org.telegram.ui.Components.Bulletin.TYPE_ERROR, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.V2RayCoreCrashed));
                        }, 3000);
                        return false;
                    }
                }
            }
            return true;
        }

        static void starting() {
            final android.content.SharedPreferences prefs = org.telegram.messenger.MessagesController.getGlobalMainSettings();
            prefs.edit().putBoolean(PREF_PENDING, true).commit();
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> prefs.edit().putBoolean(PREF_PENDING, false).putInt(PREF_CRASHES, 0).apply(), SURVIVE_MS);
        }
    }

    private static final class Callback implements CoreCallbackHandler {
        @Override
        public long onEmitStatus(long code, String message) {
            // Native status text may contain server details; never log proxy credentials.
            FileLog.d("v2ray status code: " + code);
            return 0;
        }

        @Override
        public long shutdown() {
            return 0;
        }

        @Override
        public long startup() {
            return 0;
        }
    }
}
