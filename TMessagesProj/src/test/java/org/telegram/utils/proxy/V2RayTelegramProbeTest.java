package org.telegram.utils.proxy;

import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.telegram.tgnet.ConnectionsManager;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The V2Ray ping must prove the server reaches Telegram: a SOCKS5 CONNECT to a DC address and an
 * unencrypted req_pq_multi answered by resPQ with our nonce.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class V2RayTelegramProbeTest {

    private enum Mode { RES_PQ, WRONG_NONCE, SOCKS_REFUSED, SILENT, TRANSPORT_ERROR }

    private final List<ServerSocket> servers = new ArrayList<>();
    private final AtomicReference<byte[]> connectRequest = new AtomicReference<>();

    @After
    public void close() throws IOException {
        for (ServerSocket server : servers) {
            server.close();
        }
    }

    /** A SOCKS5 proxy that is itself the "Telegram DC". */
    private int fakeProxy(Mode mode) throws IOException {
        final ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        servers.add(server);
        final Thread thread = new Thread(() -> {
            try (Socket socket = server.accept()) {
                final DataInputStream in = new DataInputStream(socket.getInputStream());
                final OutputStream out = socket.getOutputStream();
                final byte[] greeting = new byte[3];
                in.readFully(greeting);
                out.write(new byte[]{5, 0});
                final byte[] request = new byte[10];
                in.readFully(request);
                connectRequest.set(request);
                if (mode == Mode.SOCKS_REFUSED) {
                    out.write(new byte[]{5, 5, 0, 1, 0, 0, 0, 0, 0, 0});
                    return;
                }
                // Xray answers with a domain-type bound address; the probe must skip it correctly.
                out.write(new byte[]{5, 0, 0, 3, 3, 'a', 'b', 'c', 0, 0});
                final byte[] packet = new byte[48];
                in.readFully(packet);
                if (mode == Mode.SILENT) {
                    Thread.sleep(2000);
                    return;
                }
                final ByteBuffer req = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN);
                if (req.getInt(0) != 0xeeeeeeee || req.getInt(4) != 40 || req.getLong(8) != 0 || req.getInt(28) != 0xbe7e8ef1) {
                    return;
                }
                if (mode == Mode.TRANSPORT_ERROR) {
                    out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(4).putInt(-404).array());
                    return;
                }
                final byte[] nonce = Arrays.copyOfRange(packet, 32, 48);
                if (mode == Mode.WRONG_NONCE) {
                    nonce[0] ^= 1;
                }
                final ByteBuffer res = ByteBuffer.allocate(4 + 84).order(ByteOrder.LITTLE_ENDIAN);
                res.putInt(84).putLong(0).putLong(1L << 32 | 1).putInt(64).putInt(0x05162463).put(nonce).put(new byte[44]);
                out.write(res.array());
                out.flush();
                Thread.sleep(200);
            } catch (Exception ignored) {
            }
        }, "fake-socks-dc");
        thread.setDaemon(true);
        thread.start();
        return server.getLocalPort();
    }

    @Test
    public void resPqWithOurNonceIsAPing() throws IOException {
        final long time = V2RayTransport.probeTelegram(fakeProxy(Mode.RES_PQ), "149.154.167.51", 443, 2000);
        assertTrue(time > 0);
        // IPv4 CONNECT to the DC, never a domain or IPv6 literal.
        assertTrue(Arrays.equals(new byte[]{5, 1, 0, 1, (byte) 149, (byte) 154, (byte) 167, 51, 1, (byte) 187}, connectRequest.get()));
    }

    @Test
    public void wrongNonceIsNotTelegram() throws IOException {
        assertEquals(-1, V2RayTransport.probeTelegram(fakeProxy(Mode.WRONG_NONCE), "149.154.167.51", 443, 2000));
    }

    @Test
    public void serverThatCannotReachTheDcFails() throws IOException {
        assertEquals(-1, V2RayTransport.probeTelegram(fakeProxy(Mode.SOCKS_REFUSED), "149.154.167.51", 443, 2000));
    }

    @Test
    public void transportErrorFails() throws IOException {
        assertEquals(-1, V2RayTransport.probeTelegram(fakeProxy(Mode.TRANSPORT_ERROR), "149.154.167.51", 443, 2000));
    }

    @Test
    public void silenceTimesOut() throws IOException {
        final long started = System.nanoTime();
        assertEquals(-1, V2RayTransport.probeTelegram(fakeProxy(Mode.SILENT), "149.154.167.51", 443, 300));
        assertTrue((System.nanoTime() - started) / 1_000_000 < 1900);
    }

    @Test
    public void nothingListeningFails() throws IOException {
        final int port;
        try (ServerSocket free = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = free.getLocalPort();
        }
        assertEquals(-1, V2RayTransport.probeTelegram(port, "149.154.167.51", 443, 500));
    }

    @Test
    public void ipv4ForcedOnlyThroughV2RayAndOnlyWithoutAUserChoice() {
        assertTrue(V2RayTransport.forcesIpv4(0, true));
        assertFalse(V2RayTransport.forcesIpv4(0, false));
        assertFalse(V2RayTransport.forcesIpv4(2, true)); // user picked a strategy in settings
        assertEquals(0, ConnectionsManager.USE_IPV4_ONLY);
    }

    /** Against the real DC through a plain SOCKS5 relay; runs where CI sets PARVA_NETWORK_TESTS=1. */
    @Test
    public void realTelegramDcAnswers() throws IOException {
        Assume.assumeTrue("1".equals(System.getenv("PARVA_NETWORK_TESTS")));
        final ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        servers.add(server);
        final Thread relay = new Thread(() -> {
            try (Socket client = server.accept()) {
                final DataInputStream in = new DataInputStream(client.getInputStream());
                final OutputStream out = client.getOutputStream();
                in.readFully(new byte[3]);
                out.write(new byte[]{5, 0});
                final byte[] request = new byte[10];
                in.readFully(request);
                final String host = (request[4] & 0xff) + "." + (request[5] & 0xff) + "." + (request[6] & 0xff) + "." + (request[7] & 0xff);
                try (Socket upstream = new Socket(host, ((request[8] & 0xff) << 8) | (request[9] & 0xff))) {
                    out.write(new byte[]{5, 0, 0, 1, 0, 0, 0, 0, 0, 0});
                    final Thread up = new Thread(() -> pipe(in, upstreamOut(upstream)));
                    up.setDaemon(true);
                    up.start();
                    pipe(upstream.getInputStream(), out);
                }
            } catch (Exception ignored) {
            }
        }, "socks-relay");
        relay.setDaemon(true);
        relay.start();
        assertTrue(V2RayTransport.probeTelegram(server.getLocalPort(), "149.154.167.51", 443, 10_000) > 0);
    }

    private static OutputStream upstreamOut(Socket socket) {
        try {
            return socket.getOutputStream();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void pipe(InputStream in, OutputStream out) {
        final byte[] buffer = new byte[4096];
        try {
            int n;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                out.flush();
            }
        } catch (IOException ignored) {
        }
    }
}
