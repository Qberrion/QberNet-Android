package ru.qbernet.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.Curve25519
import ru.qbernet.mobile.data.ImportParser
import ru.qbernet.mobile.data.SubscriptionParser
import ru.qbernet.mobile.data.WarpConfig
import ru.qbernet.mobile.data.WarpProfile

class ImportAndWarpTest {

    // ------------------------------------------------------------ Curve25519

    @Test
    fun x25519MatchesRfc7748Vector() {
        val privateKey = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val publicKey = Curve25519.publicKey(privateKey)
        assertEquals(
            "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a",
            toHex(publicKey),
        )
    }

    // --------------------------------------------------------- mux/fragment

    @Test
    fun appliesMuxAndFragmentToProxyOutbounds() {
        val raw = """
            {
              "outbounds": [
                {"tag": "A", "type": "vless", "server": "a.example", "server_port": 443,
                 "tls": {"enabled": true}},
                {"tag": "B", "type": "hysteria2", "server": "b.example", "server_port": 443},
                {"tag": "direct", "type": "direct"}
              ]
            }
        """.trimIndent()
        val built = JSONObject(
            SubscriptionParser.buildConfig(
                raw,
                "A",
                AppSettings(
                    mux = true,
                    muxProtocol = "yamux",
                    muxMaxStreams = 4,
                    muxPadding = true,
                    fragment = true,
                    fragmentFallbackDelay = "700ms",
                ),
            ),
        )
        val outbounds = built.getJSONArray("outbounds")
        val first = (0 until outbounds.length())
            .map { outbounds.getJSONObject(it) }
            .first { it.optString("tag") == "A" }
        val multiplex = first.getJSONObject("multiplex")
        assertEquals(true, multiplex.getBoolean("enabled"))
        assertEquals("yamux", multiplex.getString("protocol"))
        assertEquals(4, multiplex.getInt("max_streams"))
        assertEquals(true, multiplex.getBoolean("padding"))
        val tls = first.getJSONObject("tls")
        assertEquals(true, tls.getBoolean("fragment"))
        assertEquals("700ms", tls.getString("fragment_fallback_delay"))

        val hysteria = (0 until outbounds.length())
            .map { outbounds.getJSONObject(it) }
            .first { it.optString("tag") == "B" }
        assertFalse(hysteria.has("multiplex"))
    }

    // ---------------------------------------------------------------- Xray

    @Test
    fun convertsXrayJsonProfile() {
        val body = """
            {
              "remarks": "NL",
              "outbounds": [
                {
                  "protocol": "vless",
                  "tag": "proxy",
                  "settings": {"vnext": [{"address": "nl.example.com", "port": 443,
                    "users": [{"id": "11111111-2222-3333-4444-555555555555"}]}]},
                  "streamSettings": {
                    "network": "ws",
                    "security": "tls",
                    "tlsSettings": {"serverName": "cdn.example.com"},
                    "wsSettings": {"path": "/ws"}
                  }
                },
                {"protocol": "freedom", "tag": "direct"}
              ]
            }
        """.trimIndent()
        val imported = ImportParser.parse(body)
        assertEquals("xray", imported.format)
        assertEquals(1, imported.serverCount)
        val outbound = JSONObject(imported.raw)
            .getJSONArray("outbounds")
            .getJSONObject(0)
        assertEquals("NL", outbound.getString("tag"))
        assertEquals("vless", outbound.getString("type"))
        assertEquals("nl.example.com", outbound.getString("server"))
        assertEquals("ws", outbound.getJSONObject("transport").getString("type"))
        assertEquals("/ws", outbound.getJSONObject("transport").getString("path"))
        assertEquals(
            "cdn.example.com",
            outbound.getJSONObject("tls").getString("server_name"),
        )
    }

    // --------------------------------------------------------------- Clash

    @Test
    fun convertsClashYamlProfile() {
        val yaml = """
            proxies:
              - name: "Clash WS"
                type: vless
                server: clash.example.com
                port: 443
                uuid: 11111111-2222-3333-4444-555555555555
                tls: true
                servername: cdn.example.com
                network: ws
                ws-opts:
                  path: /ws
                  headers:
                    Host: cdn.example.com
        """.trimIndent()
        val imported = ImportParser.parse(yaml)
        assertEquals("clash", imported.format)
        assertEquals(1, imported.serverCount)
        val outbound = JSONObject(imported.raw)
            .getJSONArray("outbounds")
            .getJSONObject(0)
        assertEquals("Clash WS", outbound.getString("tag"))
        assertEquals("vless", outbound.getString("type"))
        assertEquals(443, outbound.getInt("server_port"))
        assertEquals("ws", outbound.getJSONObject("transport").getString("type"))
        assertEquals("/ws", outbound.getJSONObject("transport").getString("path"))
        assertEquals(true, outbound.getJSONObject("tls").getBoolean("enabled"))
    }

    // ----------------------------------------------------------------- URI

    @Test
    fun convertsVlessRealityGrpcUri() {
        val link =
            "vless://11111111-2222-3333-4444-555555555555@nl.example.com:443" +
                "?security=reality&sni=cloudflare.com&fp=chrome&pbk=abc&sid=12" +
                "&type=grpc&serviceName=grpcsvc#Amsterdam"
        val imported = ImportParser.parse(link)
        assertEquals("uri", imported.format)
        assertEquals(1, imported.serverCount)
        val outbound = JSONObject(imported.raw)
            .getJSONArray("outbounds")
            .getJSONObject(0)
        assertEquals("Amsterdam", outbound.getString("tag"))
        assertEquals("nl.example.com", outbound.getString("server"))
        val tls = outbound.getJSONObject("tls")
        assertEquals("cloudflare.com", tls.getString("server_name"))
        assertEquals("abc", tls.getJSONObject("reality").getString("public_key"))
        assertEquals("12", tls.getJSONObject("reality").getString("short_id"))
        assertEquals("grpc", outbound.getJSONObject("transport").getString("type"))
        assertEquals(
            "grpcsvc",
            outbound.getJSONObject("transport").getString("service_name"),
        )
    }

    @Test
    fun rejectsUnknownProfile() {
        val error = runCatching { ImportParser.parse("hello world") }.exceptionOrNull()
        assertTrue(error != null)
    }

    // ---------------------------------------------------------------- WARP

    @Test
    fun buildsWarpConfigWithChain() {
        val profile = WarpProfile(
            privateKey = "private",
            publicKey = "public",
            peerPublicKey = "peer",
            addressV4 = "172.16.0.2/32",
            addressV6 = "2606:4700:110:8a36::1/128",
            endpoint = "162.159.192.1",
            port = 2408,
            reserved = listOf(1, 2, 3),
        )
        val chain = JSONObject()
            .put("type", "vless")
            .put("tag", "chain")
            .put("server", "nl.example.com")
            .put("server_port", 443)
            .put("uuid", "11111111-2222-3333-4444-555555555555")
        val built = JSONObject(
            WarpConfig.build(profile, AppSettings(ipv6 = true), chain),
        )
        val endpoint = built.getJSONArray("endpoints").getJSONObject(0)
        assertEquals("wireguard", endpoint.getString("type"))
        assertEquals("chain", endpoint.getString("detour"))
        assertEquals(1, built.getJSONArray("inbounds").length())
        assertEquals("warp", built.getJSONObject("route").getString("final"))
        val peer = endpoint.getJSONArray("peers").getJSONObject(0)
        assertEquals("162.159.192.1", peer.getString("address"))
        assertEquals(2408, peer.getInt("port"))
        assertEquals(3, peer.getJSONArray("reserved").length())
        assertTrue(
            (0 until built.getJSONArray("outbounds").length()).any { index ->
                built.getJSONArray("outbounds").getJSONObject(index).optString("tag") == "chain"
            },
        )
    }

    @Test
    fun warpProfileSurvivesJsonRoundTrip() {
        val profile = WarpProfile(
            privateKey = "a",
            publicKey = "b",
            peerPublicKey = "c",
            addressV4 = "172.16.0.2/32",
            addressV6 = "2606::1/128",
            endpoint = "engage.cloudflareclient.com",
            port = 2408,
            reserved = listOf(7, 8, 9),
            accountType = "plus",
        )
        val restored = WarpProfile.fromJson(profile.toJson())
        assertEquals(profile, restored)
    }

    private fun hex(value: String): ByteArray =
        ByteArray(value.length / 2) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }

    private fun toHex(value: ByteArray): String =
        value.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
}
