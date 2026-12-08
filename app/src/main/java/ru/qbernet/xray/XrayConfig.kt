package ru.qbernet.xray

import org.json.JSONArray
import org.json.JSONObject

object XrayConfig {

    fun build(
        profile: XrayProfile,
        settings: XraySettings,
        routing: RoutingProfile,
    ): String {
        val outbound = JSONObject(profile.outbound)
        outbound.put("tag", "proxy")
        if (settings.mux) {
            outbound.put(
                "mux",
                JSONObject()
                    .put("enabled", true)
                    .put("concurrency", settings.muxConcurrency.coerceIn(1, 128)),
            )
        }
        if (settings.fragment) {
            val stream = outbound.optJSONObject("streamSettings") ?: JSONObject().also {
                outbound.put("streamSettings", it)
            }
            stream.put(
                "finalmask",
                JSONObject().put(
                    "tcp",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "fragment")
                            .put(
                                "settings",
                                JSONObject()
                                    .put("packets", "tlshello")
                                    .put("lengths", JSONArray().put("100-200"))
                                    .put("delays", JSONArray().put("10-20"))
                                    .put("maxSplit", "3-6"),
                            ),
                    ),
                ),
            )
        }

        val tunSettings = JSONObject()
            .put("name", "utun10")
            .put("mtu", settings.mtu.coerceIn(1280, 9000))
            .put("gateway", JSONArray().put("172.19.0.1/30"))
            .put("dns", JSONArray().put("1.1.1.1"))
        if (settings.ipv6) {
            tunSettings.put("gateway", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
        }

        val tun = JSONObject()
            .put("tag", "tun-in")
            .put("protocol", "tun")
            .put("settings", tunSettings)
            .put(
                "sniffing",
                JSONObject()
                    .put("enabled", true)
                    .put("destOverride", JSONArray().put("http").put("tls").put("quic")),
            )

        val rules = JSONArray()
            .put(
                JSONObject()
                    .put("type", "field")
                    .put("port", "53,853")
                    .put("outboundTag", "dns-out"),
            )
        HappRouting.toXrayRules(routing).let { custom ->
            for (index in 0 until custom.length()) rules.put(custom.optJSONObject(index) ?: continue)
        }

        val dnsServers = JSONArray()
        settings.dns.trim().takeIf { it.isNotBlank() }?.let { dnsServers.put(it) }
        dnsServers.put("1.1.1.1")

        val config = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("stats", JSONObject())
            .put(
                "policy",
                JSONObject().put(
                    "system",
                    JSONObject()
                        .put("statsInboundUplink", true)
                        .put("statsInboundDownlink", true)
                        .put("statsOutboundUplink", true)
                        .put("statsOutboundDownlink", true),
                ),
            )
            .put(
                "dns",
                JSONObject()
                    .put("servers", dnsServers)
                    .put("queryStrategy", if (settings.ipv6) "UseIP" else "UseIPv4"),
            )
            .put("inbounds", JSONArray().put(tun))
            .put(
                "outbounds",
                JSONArray()
                    .put(outbound)
                    .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
                    .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
                    .put(JSONObject().put("tag", "dns-out").put("protocol", "dns")),
            )
            .put(
                "routing",
                JSONObject()
                    .put("domainStrategy", routing.domainStrategy.ifBlank { "IPIfNonMatch" })
                    .put("domainMatcher", "hybrid")
                    .put("rules", rules)
                    .put("balancers", JSONArray())
                    .put("final", if (routing.globalProxy) "proxy" else "direct"),
            )
        return config.toString()
    }
}
