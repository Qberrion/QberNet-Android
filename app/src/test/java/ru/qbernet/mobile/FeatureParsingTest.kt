package ru.qbernet.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.qbernet.mobile.data.AccountParser
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.RoutingPreset
import ru.qbernet.mobile.data.SubscriptionParser
import ru.qbernet.mobile.data.TunStack
import ru.qbernet.mobile.vpn.PingUtil

class FeatureParsingTest {

    private val config = """
        {
          "outbounds": [
            {"tag": "A", "type": "vless", "server": "a.example", "server_port": 443},
            {"tag": "direct", "type": "direct"}
          ],
          "route": {"rules": []},
          "inbounds": [{"type": "tun", "tag": "tun-in"}]
        }
    """.trimIndent()

    @Test
    fun buildsExpertRoutingAndTunSettings() {
        val built = JSONObject(
            SubscriptionParser.buildConfig(
                config,
                "A",
                AppSettings(
                    routingPreset = RoutingPreset.RuDirect,
                    bypassDomains = "example.org\nanother.site",
                    bypassIps = "203.0.113.0/24\n10.0.0.0/8",
                    tunStack = TunStack.Gvisor,
                    strictRoute = false,
                    logLevel = LogLevel.Debug,
                ),
            ),
        )
        val rules = built.getJSONObject("route").getJSONArray("rules")
        var hasRuSuffix = false
        var hasBypassDomain = false
        var hasBypassIp = false
        for (index in 0 until rules.length()) {
            val rule = rules.getJSONObject(index)
            if (rule.optString("outbound") != "direct") continue
            if (rule.optJSONArray("domain_suffix") != null) hasRuSuffix = true
            val domains = rule.optJSONArray("domain")
            if (domains != null && domains.toString().contains("example.org")) hasBypassDomain = true
            val ips = rule.optJSONArray("ip_cidr")
            if (ips != null && ips.toString().contains("10.0.0.0/8")) hasBypassIp = true
        }
        assertTrue(hasRuSuffix)
        assertTrue(hasBypassDomain)
        assertTrue(hasBypassIp)
        val tun = built.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("gvisor", tun.optString("stack"))
        assertFalse(tun.optBoolean("strict_route"))
        assertEquals("debug", built.getJSONObject("log").optString("level"))
    }

    @Test
    fun parsesExtendedSubscriptionFields() {
        val payload = JSONObject(
            """
            {
              "subscription": {
                "status": "active",
                "days_left": 10,
                "traffic_used_gb": 2.5,
                "traffic_limit_gb": 100,
                "traffic_used_percent": 2.5,
                "device_limit": 5,
                "subscription_url": "https://sub.example/abc",
                "is_active": true,
                "tariff_name": "Pro",
                "end_date": "2027-01-02T00:00:00Z",
                "time_left_display": "10d 2h",
                "autopay_enabled": true,
                "autopay_days_before": 3,
                "requires_tariff_selection": true,
                "is_trial": true
              }
            }
            """.trimIndent(),
        )
        val info = SubscriptionParser.parseInfo(payload)
        assertEquals("Pro", info.plan)
        assertEquals("2027-01-02T00:00:00Z", info.expiresAt)
        assertEquals("10d 2h", info.timeLeft)
        assertTrue(info.autopayEnabled)
        assertTrue(info.isTrial)
        assertTrue(info.requiresTariffSelection)
    }

    @Test
    fun summarizesPingWithJitterAndLoss() {
        val summary = PingUtil.summarize(listOf(10, 20, 30, null))
        assertEquals(10, summary.min)
        assertEquals(20, summary.average)
        assertEquals(30, summary.max)
        assertEquals(10, summary.jitter)
        assertEquals(25, summary.lossPercent)
        assertEquals(4, summary.samples.size)
    }

    @Test
    fun parsesPaymentOptions() {
        val methods = AccountParser.parsePaymentMethods(
            org.json.JSONArray(
                """
                [{
                  "id":"yookassa","name":"ЮKassa","min_amount_kopeks":5000,
                  "max_amount_kopeks":1000000,"quick_amounts":[10000,50000],
                  "is_available":true,
                  "options":[
                    {"id":"card","name":"Карта","description":"Банковская карта"},
                    {"id":"sbp","name":"СБП","description":"Система быстрых платежей"}
                  ]
                }]
                """.trimIndent(),
            ),
        )
        assertEquals(1, methods.size)
        assertEquals(2, methods[0].options.size)
        assertEquals("card", methods[0].options[0].id)
        assertNotNull(methods[0].options[0].description)
    }

    @Test
    fun parsesTransactionPagination() {
        val page = AccountParser.parseTransactionPage(
            JSONObject("""{"items":[],"total":42,"page":2,"pages":3,"per_page":20}"""),
        )
        assertEquals(2, page.page)
        assertEquals(3, page.pages)
        assertEquals(42, page.total)
    }
}
