package ru.qbernet.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.qbernet.mobile.data.AccountParser
import ru.qbernet.mobile.data.ApiClient
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.SubscriptionParser

class SubscriptionParserTest {

    private val config = """
        {
          "outbounds": [
            {
              "tag": "☁ Remnawave",
              "type": "selector",
              "outbounds": ["Germany | gRPC", "Germany | Hysteria2", "Finland | gRPC"]
            },
            {
              "tag": "Germany | gRPC",
              "type": "vless",
              "server": "de.example.com",
              "server_port": 443,
              "transport": {"type": "grpc", "service_name": "grpc"}
            },
            {
              "tag": "Germany | Hysteria2",
              "type": "hysteria2",
              "server": "de.example.com",
              "server_port": 443
            },
            {
              "tag": "Finland | gRPC",
              "type": "vless",
              "server": "fi.example.com",
              "server_port": 8443,
              "transport": {"type": "grpc"}
            },
            {"tag": "direct", "type": "direct"}
          ],
          "inbounds": [
            {"type": "tun", "tag": "tun-in", "inet4_address": "172.19.0.1/30"}
          ],
          "route": {}
        }
    """.trimIndent()

    @Test
    fun parsesSelectorServers() {
        val servers = SubscriptionParser.parseServers(JSONObject(config))
        assertEquals(3, servers.size)
        assertEquals("Germany | gRPC", servers[0].name)
        assertEquals("VLESS", servers[0].protocol)
        assertEquals("GRPC", servers[0].network)
        assertEquals("de.example.com", servers[0].host)
        assertEquals(443, servers[0].port)
    }

    @Test
    fun buildsSelectedConfigWithTunAndRoutes() {
        val built = JSONObject(
            SubscriptionParser.buildConfig(
                config,
                "Finland | gRPC",
                AppSettings(mtu = 1500, ipv6 = false),
            ),
        )
        val outbounds = built.getJSONArray("outbounds")
        val selector = (0 until outbounds.length())
            .map { outbounds.getJSONObject(it) }
            .first { it.optString("type") == "selector" }
        assertEquals("Finland | gRPC", selector.optString("default"))
        assertEquals("☁ Remnawave", built.getJSONObject("route").optString("final"))
        val tun = built.getJSONArray("inbounds").getJSONObject(0)
        assertEquals(1500, tun.optInt("mtu"))
        assertFalse(tun.has("inet6_address"))
        assertTrue(built.getJSONObject("route").optBoolean("auto_detect_interface"))
        assertFalse(built.getJSONObject("log").optBoolean("disabled"))
    }

    @Test
    fun createsSelectorWhenMissing() {
        val raw = """
            {
              "outbounds": [
                {"tag": "A", "type": "vless", "server": "a.example", "server_port": 443},
                {"tag": "direct", "type": "direct"}
              ]
            }
        """.trimIndent()
        val built = JSONObject(
            SubscriptionParser.buildConfig(raw, "A", AppSettings(ipv6 = true)),
        )
        val outbounds = built.getJSONArray("outbounds")
        val selector = (0 until outbounds.length())
            .map { outbounds.getJSONObject(it) }
            .first { it.optString("type") == "selector" }
        assertEquals("qbernet-select", selector.optString("tag"))
        assertEquals("A", selector.optString("default"))
        assertEquals("qbernet-select", built.getJSONObject("route").optString("final"))
        assertNotNull(built.getJSONArray("inbounds").getJSONObject(0))
    }

    @Test
    fun sortsBridgeServersLast() {
        val raw = """
            {
              "outbounds": [
                {"tag":"Pool","type":"selector","outbounds":["Bridge | gRPC (BRIDGE)","Germany | gRPC"]},
                {"tag":"Bridge | gRPC (BRIDGE)","type":"vless","server":"bridge.example","server_port":443},
                {"tag":"Germany | gRPC","type":"vless","server":"de.example","server_port":443}
              ]
            }
        """.trimIndent()
        val servers = SubscriptionParser.parseServers(JSONObject(raw))
        assertEquals(2, servers.size)
        assertEquals("Germany | gRPC", servers[0].name)
    }

    @Test
    fun parsesNestedSubscriptionInfo() {
        val payload = JSONObject(
            """
            {
              "has_subscription": true,
              "subscription": {
                "status": "active",
                "days_left": 12,
                "traffic_used_gb": 1.5,
                "traffic_limit_gb": 100,
                "traffic_used_percent": 1.5,
                "device_limit": 3,
                "subscription_url": "https://sub.example/abc",
                "is_active": true
              }
            }
            """.trimIndent(),
        )
        val info = SubscriptionParser.parseInfo(payload)
        assertEquals("active", info.status)
        assertEquals(12, info.daysLeft)
        assertEquals("https://sub.example/abc", info.subscriptionUrl)
        assertTrue(info.isActive)
    }

    @Test
    fun parsesAccountEndpoints() {
        val balance = AccountParser.parseBalance(
            JSONObject("""{"balance_kopeks": 34900, "balance_rubles": 349.0}"""),
        )
        assertEquals(349.0, balance.rubles, 0.001)
        assertEquals(34900L, balance.kopeks)

        val transactions = AccountParser.parseTransactions(
            JSONObject(
                """
                {"items":[{"id":"1","amount_kopeks":50000,"type":"topup","description":"ЮKassa","created_at":"2026-12-08T10:00:00Z"}]}
                """.trimIndent(),
            ),
        )
        assertEquals(1, transactions.size)
        assertEquals(500.0, transactions[0].amountRubles, 0.001)

        val methods = AccountParser.parsePaymentMethods(
            org.json.JSONArray(
                """[{"id":"yookassa","name":"ЮKassa","min_amount_kopeks":5000,"max_amount_kopeks":1000000,"quick_amounts":[10000,50000]}]""",
            ),
        )
        assertEquals(1, methods.size)
        assertEquals(2, methods[0].quickAmounts.size)
    }

    @Test
    fun normalizesServerUrl() {
        assertEquals(
            "https://cabinet.example/api",
            ApiClient.normalizeBase("cabinet.example/api/"),
        )
        assertEquals(
            "http://127.0.0.1:8080/api",
            ApiClient.normalizeBase("http://127.0.0.1:8080/api/"),
        )
    }
}
