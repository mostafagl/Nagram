package org.telegram.utils.proxy;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Hysteria 2 share links become Xray-core's "hysteria" outbound (version 2) over QUIC with TLS h3. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class V2RayHysteria2Test {

    @Test
    public void linkBecomesXrayHysteriaOutbound() throws Exception {
        final V2RayConfig config = V2RayConfig.parse("hysteria2://secret-pass@hy.example.com:8443/?sni=cdn.example.com#My%20HY2");
        assertNotNull(config);
        assertEquals("hysteria2", config.protocol);
        assertEquals("Hysteria2", config.getProtocolName());
        assertEquals("QUIC", config.getNetworkName());
        assertEquals("hy.example.com", config.address);
        assertEquals(8443, config.port);
        assertEquals("My HY2", config.remark);

        final JSONObject outbound = new JSONObject(config.buildConfig(1080, "u", "p")).getJSONArray("outbounds").getJSONObject(0);
        assertEquals("hysteria", outbound.getString("protocol"));
        final JSONObject settings = outbound.getJSONObject("settings");
        assertEquals(2, settings.getInt("version"));
        assertEquals("hy.example.com", settings.getString("address"));
        assertEquals(8443, settings.getInt("port"));
        final JSONObject stream = outbound.getJSONObject("streamSettings");
        assertEquals("hysteria", stream.getString("network"));
        assertEquals(2, stream.getJSONObject("hysteriaSettings").getInt("version"));
        assertEquals("secret-pass", stream.getJSONObject("hysteriaSettings").getString("auth"));
        assertEquals("tls", stream.getString("security"));
        final JSONObject tls = stream.getJSONObject("tlsSettings");
        assertEquals("cdn.example.com", tls.getString("serverName"));
        assertEquals("h3", tls.getJSONArray("alpn").getString(0));
        assertFalse("Xray-core removed allowInsecure", tls.has("allowInsecure"));
    }

    @Test
    public void shortSchemeAndPinnedCertificate() throws Exception {
        final String pin = "ab:cd:ef:01:23:45:67:89:ab:cd:ef:01:23:45:67:89:ab:cd:ef:01:23:45:67:89:ab:cd:ef:01:23:45:67:89";
        final V2RayConfig config = V2RayConfig.parse("hy2://pw@1.2.3.4:443/?insecure=1&pinSHA256=" + pin + "#x");
        assertNotNull(config);
        final JSONObject tls = new JSONObject(config.buildConfig(1080)).getJSONArray("outbounds").getJSONObject(0)
                .getJSONObject("streamSettings").getJSONObject("tlsSettings");
        assertEquals(pin, tls.getString("pinnedPeerCertSha256"));
        assertEquals("1.2.3.4", tls.getString("serverName"));
    }

    @Test
    public void unsupportedVariantsAreRefused() {
        // Xray-core can't do these; a config that would never connect must not be imported.
        assertNull(V2RayConfig.parse("hysteria2://pw@hy.example.com:443/?insecure=1#no-pin"));
        assertNull(V2RayConfig.parse("hysteria2://pw@hy.example.com:443/?obfs=salamander&obfs-password=x#obfs"));
        assertNull(V2RayConfig.parse("hysteria2://pw@hy.example.com:20000-30000/#hopping"));
    }

    @Test
    public void foundInTextAndSubscriptions() {
        assertTrue(V2RayConfig.isV2RayLink("hysteria2://pw@hy.example.com:443#a"));
        assertTrue(V2RayConfig.isV2RayLink("HY2://pw@hy.example.com:443#a"));
        assertEquals(1, V2RayConfig.findLinks("try this: hysteria2://pw@hy.example.com:443/?sni=a.example.com#a ok").size());
    }
}
