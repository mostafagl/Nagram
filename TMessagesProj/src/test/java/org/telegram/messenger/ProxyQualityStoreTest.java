package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.telegram.utils.proxy.ProxySettings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/** Proxy health survives restarts, is kept per network, stays bounded and stores no secrets. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class ProxyQualityStoreTest {

    private static SharedPreferences prefs(String name) {
        final SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences(name, Context.MODE_PRIVATE);
        p.edit().clear().commit();
        return p;
    }

    @Test
    public void healthIsRememberedPerNetwork() {
        final ProxyQualityStore store = new ProxyQualityStore(prefs("q1"));
        final ProxyRotationController.ProxyHealth h = new ProxyRotationController.ProxyHealth();
        h.checked(200, 0);
        h.checked(400, 0);
        h.connected(0);
        store.save("cell:43211", "k1", h, 1);

        final ProxyRotationController.ProxyHealth sameNetwork = new ProxyRotationController.ProxyHealth();
        store.load("cell:43211", "k1", sameNetwork);
        assertEquals(h.latency, sameNetwork.latency);
        assertEquals(h.jitter, sameNetwork.jitter);
        assertEquals(2, sameNetwork.checkSuccesses);
        assertEquals(1, sameNetwork.connectionSuccesses);

        final ProxyRotationController.ProxyHealth otherNetwork = new ProxyRotationController.ProxyHealth();
        store.load("wifi", "k1", otherNetwork);
        assertEquals(0, otherNetwork.latency);
        assertEquals(0, otherNetwork.checkSuccesses);
    }

    @Test
    public void storeStaysBounded() {
        final SharedPreferences p = prefs("q2");
        final ProxyQualityStore store = new ProxyQualityStore(p);
        final ProxyRotationController.ProxyHealth h = new ProxyRotationController.ProxyHealth();
        for (int i = 0; i < ProxyQualityStore.MAX_ENTRIES + 50; i++) {
            store.save("wifi", "k" + i, h, i);
        }
        assertTrue(p.getAll().size() <= ProxyQualityStore.MAX_ENTRIES);
        assertTrue("the newest entry is kept", p.contains("wifi|k" + (ProxyQualityStore.MAX_ENTRIES + 49)));
        assertFalse("the oldest entry goes first", p.contains("wifi|k0"));
    }

    @Test
    public void keysAreHashesAndIgnoreTheRemark() {
        final String a = "vless://11111111-2222-3333-4444-555555555555@example.com:443?security=tls&type=ws&path=%2F#name-a";
        final String b = "vless://11111111-2222-3333-4444-555555555555@example.com:443?security=tls&type=ws&path=%2F#name-b";
        final String c = "vless://11111111-2222-3333-4444-555555555555@other.example.com:443?security=tls&type=ws&path=%2F#name-a";
        final String ka = ProxyQualityStore.proxyKey(ProxySettings.fromV2RayLink(a));
        assertEquals(ka, ProxyQualityStore.proxyKey(ProxySettings.fromV2RayLink(b)));
        assertNotEquals(ka, ProxyQualityStore.proxyKey(ProxySettings.fromV2RayLink(c)));
        assertFalse(ka.contains("example"));
        assertFalse(ka.contains("1111"));
        assertEquals(24, ka.length());
    }

    @Test
    public void jitterRaisesTheScore() {
        final ProxyRotationController.ProxyHealth steady = new ProxyRotationController.ProxyHealth();
        final ProxyRotationController.ProxyHealth unsteady = new ProxyRotationController.ProxyHealth();
        for (int i = 0; i < 4; i++) {
            steady.checked(300, 0);
            unsteady.checked(i % 2 == 0 ? 100 : 500, 0);
        }
        assertTrue(unsteady.jitter > steady.jitter);
        assertEquals(0, steady.jitter);
    }
}
