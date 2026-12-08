package ru.qbernet.xray

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class XrayStackTest {

    @Test
    fun parsesVlessRealityAndTlsLinks() {
        val link = "vless://11111111-2222-3333-4444-555555555555@nl.example.com:443" +
            "?type=grpc&security=tls&sni=cdn.example.com&fp=firefox" +
            "&serviceName=grpc&alpn=h2%2Chttp%2F1.1#Amsterdam"
        val profile = XrayLinks.parseLink(link) { "id-1" }
        assertNotNull(profile)
        assertEquals("Amsterdam", profile!!.name)
        assertEquals("VLESS", profile.protocol)
        assertEquals("nl.example.com", profile.host)
        val outbound = JSONObject(profile.outbound)
        val stream = outbound.getJSONObject("streamSettings")
        assertEquals("grpc", stream.getString("network"))
        assertEquals("tls", stream.getString("security"))
        assertEquals(
            "cdn.example.com",
            stream.getJSONObject("tlsSettings").getString("serverName"),
        )
        assertEquals(
            "grpc",
            stream.getJSONObject("grpcSettings").getString("serviceName"),
        )
    }

    @Test
    fun parsesBase64Subscription() {
        val link = "trojan://secret@example.com:443?sni=example.com#Trojan"
        val encoded = Base64.getEncoder().encodeToString(link.toByteArray())
        val profiles = XrayLinks.parsePayload(encoded) { "id-2" }
        assertEquals(1, profiles.size)
        assertEquals("Trojan", profiles[0].name)
    }

    @Test
    fun parsesHappRoutingAndBuildsXrayRules() {
        val json = """
            {
              "Name": "Test Happ",
              "GlobalProxy": "true",
              "RouteOrder": "block-proxy-direct",
              "DomainStrategy": "IPIfNonMatch",
              "BlockSites": ["geosite:category-ads-all"],
              "ProxySites": ["geosite:youtube"],
              "DirectSites": ["geosite:category-ru"],
              "DirectIp": ["geoip:ru", "geoip:private"]
            }
        """.trimIndent()
        val routing = HappRouting.parse(json)
        assertNotNull(routing)
        assertEquals("Test Happ", routing!!.name)
        assertTrue(routing.globalProxy)
        assertEquals(3, routing.rules.size)
        assertEquals("block", routing.rules[0].outbound)
        assertEquals("proxy", routing.rules[1].outbound)
        assertEquals("direct", routing.rules[2].outbound)

        val rules = HappRouting.toXrayRules(routing)
        assertEquals(3, rules.length())
        assertEquals("block", rules.getJSONObject(0).getString("outboundTag"))
    }

    @Test
    fun parsesHappDeepLink() {
        val json = """{"Name":"Link","GlobalProxy":"false","ProxySites":["domain:example.com"]}"""
        val encoded = Base64.getEncoder().encodeToString(json.toByteArray())
        val routing = HappRouting.parse("happ://routing/onadd/$encoded")
        assertNotNull(routing)
        assertEquals("Link", routing!!.name)
        assertFalse(routing.globalProxy)
        assertEquals("proxy", routing.rules.first().outbound)
    }

    @Test
    fun buildsTunConfigWithStatsAndRouting() {
        val profile = XrayProfile(
            id = "p",
            name = "NL",
            protocol = "VLESS",
            host = "nl.example.com",
            port = 443,
            link = "",
            outbound = """
                {
                  "tag":"proxy",
                  "protocol":"vless",
                  "settings":{"vnext":[{"address":"nl.example.com","port":443,
                    "users":[{"id":"11111111-2222-3333-4444-555555555555","encryption":"none"}]}]},
                  "streamSettings":{"network":"tcp","security":"tls",
                    "tlsSettings":{"serverName":"nl.example.com"}}
                }
            """.trimIndent(),
        )
        val routing = HappRouting.preset("global")
        val config = JSONObject(
            XrayConfig.build(profile, XraySettings(fragment = true, mux = true), routing),
        )
        val inbound = config.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", inbound.getString("protocol"))
        assertEquals("utun10", inbound.getJSONObject("settings").getString("name"))
        assertTrue(config.has("stats"))
        assertTrue(config.getJSONObject("policy").getJSONObject("system")
            .getBoolean("statsOutboundUplink"))
        val outbound = config.getJSONArray("outbounds").getJSONObject(0)
        assertTrue(outbound.has("mux"))
        assertTrue(
            outbound.getJSONObject("streamSettings")
                .getJSONObject("finalmask")
                .has("tcp"),
        )
        assertEquals("proxy", config.getJSONObject("routing").getString("final"))
    }
}
