package ru.qbernet.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.SubscriptionParser
import ru.qbernet.mobile.xray.XrayConfigBuilder

class XhttpConfigTest {

    @Test
    fun mergesXhttpHostAndBuildsXrayStream() {
        val raw = JSONObject()
            .put(
                "outbounds",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("type", "selector")
                            .put("tag", "select")
                            .put("outbounds", JSONArray().put("grpc")),
                    )
                    .put(
                        JSONObject()
                            .put("type", "vless")
                            .put("tag", "grpc")
                            .put("server", "1.2.3.4")
                            .put("server_port", 443)
                            .put("uuid", "00000000-0000-0000-0000-000000000001"),
                    ),
            )
            .toString()
        val xhttp = JSONObject()
            .put("type", "vless")
            .put("tag", "xHTTP host")
            .put("server", "5.6.7.8")
            .put("server_port", 443)
            .put("uuid", "00000000-0000-0000-0000-000000000002")
            .put(
                "tls",
                JSONObject()
                    .put("enabled", true)
                    .put("server_name", "bridge.example.com")
                    .put("alpn", JSONArray().put("h2").put("http/1.1"))
                    .put(
                        "utls",
                        JSONObject().put("enabled", true).put("fingerprint", "chrome"),
                    ),
            )
            .put(
                "transport",
                JSONObject()
                    .put("type", "xhttp")
                    .put("path", "/x/test")
                    .put("host", "bridge.example.com")
                    .put("mode", "auto"),
            )
        val merged = SubscriptionParser.mergeXhttp(raw, listOf(xhttp))
        val servers = SubscriptionParser.parseServers(JSONObject(merged))
        assertTrue(servers.any { it.name == "xHTTP host" && it.network == "XHTTP" })

        val config = XrayConfigBuilder.build(merged, "xHTTP host", AppSettings())
        assertTrue(config != null)
        val stream = JSONObject(config!!)
            .getJSONArray("outbounds")
            .getJSONObject(0)
            .getJSONObject("streamSettings")
        assertEquals("xhttp", stream.getString("network"))
        assertEquals("tls", stream.getString("security"))
        val settings = stream.getJSONObject("xhttpSettings")
        assertEquals("bridge.example.com", settings.getString("host"))
        assertEquals("/x/test", settings.getString("path"))
        assertEquals("auto", settings.getString("mode"))
        assertEquals(
            "bridge.example.com",
            stream.getJSONObject("tlsSettings").getString("serverName"),
        )
    }
}
