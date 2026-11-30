package org.telegram.utils.proxy;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.PasswordAuthentication;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The running V2Ray core's local SOCKS5 port must not be usable by other apps: it requires the
 * per-process credentials, and Parvagram's own clients (tgnet, the ping probe, HTTP downloads)
 * present them.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class V2RayLocalSocksAuthTest {

    private final List<ServerSocket> servers = new ArrayList<>();

    @After
    public void close() throws IOException {
        for (ServerSocket server : servers) {
            server.close();
        }
    }

    @Test
    public void inboundRequiresPasswordWhenCredentialsAreGiven() throws Exception {
        final V2RayConfig config = V2RayConfig.parse("vless://11111111-2222-3333-4444-555555555555@example.com:443?security=tls&type=ws&path=%2F#test");
        assertNotNull(config);
        final JSONObject settings = new JSONObject(config.buildConfig(1080, "u1", "p1"))
                .getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings");
        assertEquals("password", settings.getString("auth"));
        final JSONObject account = settings.getJSONArray("accounts").getJSONObject(0);
        assertEquals("u1", account.getString("user"));
        assertEquals("p1", account.getString("pass"));
        assertEquals(false, settings.getBoolean("udp"));

        final JSONObject open = new JSONObject(config.buildConfig(1080))
                .getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings");
        assertEquals("noauth", open.getString("auth"));
    }

    @Test
    public void credentialsAreRandomAndLongEnough() {
        assertEquals(24, V2RayTransport.getLocalUser().length());
        assertEquals(48, V2RayTransport.getLocalPassword().length());
        assertNotEquals(V2RayTransport.randomToken(12), V2RayTransport.randomToken(12));
    }

    @Test
    public void authenticatorAnswersOnlyForLocalSocks() throws Exception {
        final PasswordAuthentication local = V2RayTransport.LocalSocksAuthenticator.credentialsFor(
                "SOCKS5", InetAddress.getByName("127.0.0.1"), "127.0.0.1");
        assertNotNull(local);
        assertEquals(V2RayTransport.getLocalUser(), local.getUserName());
        assertTrue(Arrays.equals(V2RayTransport.getLocalPassword().toCharArray(), local.getPassword()));
        assertNull(V2RayTransport.LocalSocksAuthenticator.credentialsFor(
                "SOCKS5", InetAddress.getByAddress("example.com", new byte[]{93, (byte) 184, (byte) 216, 34}), "example.com"));
        assertNull(V2RayTransport.LocalSocksAuthenticator.credentialsFor(
                "http", InetAddress.getByName("127.0.0.1"), "127.0.0.1"));
    }

    /** A SOCKS5 server that accepts only user/password auth with the given credentials, then answers resPQ. */
    private int authProxy(String user, String password) throws IOException {
        final ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        servers.add(server);
        final Thread thread = new Thread(() -> {
            try (Socket socket = server.accept()) {
                final DataInputStream in = new DataInputStream(socket.getInputStream());
                final OutputStream out = socket.getOutputStream();
                final byte[] greeting = new byte[2];
                in.readFully(greeting);
                final byte[] methods = new byte[greeting[1]];
                in.readFully(methods);
                boolean offersPassword = false;
                for (byte m : methods) offersPassword |= m == 2;
                if (!offersPassword) {
                    out.write(new byte[]{5, (byte) 0xff});
                    return;
                }
                out.write(new byte[]{5, 2});
                in.readUnsignedByte();
                final byte[] u = new byte[in.readUnsignedByte()];
                in.readFully(u);
                final byte[] p = new byte[in.readUnsignedByte()];
                in.readFully(p);
                final boolean ok = user.equals(new String(u, StandardCharsets.UTF_8)) && password.equals(new String(p, StandardCharsets.UTF_8));
                out.write(new byte[]{1, (byte) (ok ? 0 : 1)});
                if (!ok) {
                    return;
                }
                in.readFully(new byte[10]);
                out.write(new byte[]{5, 0, 0, 1, 0, 0, 0, 0, 0, 0});
                final byte[] packet = new byte[48];
                in.readFully(packet);
                final byte[] nonce = Arrays.copyOfRange(packet, 32, 48);
                final ByteBuffer res = ByteBuffer.allocate(4 + 84).order(ByteOrder.LITTLE_ENDIAN);
                res.putInt(84).putLong(0).putLong(1L << 32 | 1).putInt(64).putInt(0x05162463).put(nonce).put(new byte[44]);
                out.write(res.array());
                out.flush();
                Thread.sleep(200);
            } catch (Exception ignored) {
            }
        }, "fake-auth-socks");
        thread.setDaemon(true);
        thread.start();
        return server.getLocalPort();
    }

    @Test
    public void probeAuthenticates() throws IOException {
        assertTrue(V2RayTransport.probeTelegram(authProxy("u1", "p1"), "u1", "p1", "149.154.167.51", 443, 2000) > 0);
    }

    @Test
    public void wrongPasswordFails() throws IOException {
        assertEquals(-1, V2RayTransport.probeTelegram(authProxy("u1", "p1"), "u1", "nope", "149.154.167.51", 443, 2000));
    }

    @Test
    public void clientWithoutCredentialsIsRefused() throws IOException {
        assertEquals(-1, V2RayTransport.probeTelegram(authProxy("u1", "p1"), "149.154.167.51", 443, 2000));
    }
}
