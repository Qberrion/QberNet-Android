package ru.qbernet.mobile.xray

import org.json.JSONArray
import org.json.JSONObject
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.RoutingPreset

object XrayConfigBuilder {

    /**
     * Returns null when the selected outbound cannot be represented in Xray
     * (Hysteria2/TUIC/WireGuard). The caller then falls back to sing-box.
     */
    fun build(
        raw: String,
        selectedId: String,
        settings: AppSettings,
        errorLog: String? = null,
    ): String? {
        val config = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val outbounds = config.optJSONArray("outbounds") ?: return null
        var selected: JSONObject? = null
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            if (item.optString("tag") == selectedId) {
                selected = item
                break
            }
        }
        val source = selected ?: return null
        val outbound = SingBoxToXray.convert(source, settings) ?: return null
        return buildFromOutbound(outbound, settings, errorLog = errorLog)
    }

    fun buildByeDpi(
        settings: AppSettings,
        port: Int,
        errorLog: String? = null,
    ): String {
        val proxy = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "socks")
            .put(
                "settings",
                JSONObject().put(
                    "servers",
                    JSONArray().put(
                        JSONObject()
                            .put("address", "127.0.0.1")
                            .put("port", port),
                    ),
                ),
            )
        val exclude = parseLines(settings.byeDpiExclude)
        return buildFromOutbound(
            proxy = proxy,
            settings = settings,
            udpDirect = true,
            directDomains = exclude.filterNot(::looksLikeIp),
            directIps = exclude.filter(::looksLikeIp),
            forceIpv4 = true,
            routeOnly = true,
            blockQuic = settings.byeDpiBlockQuic,
            errorLog = errorLog,
        )
    }

    fun buildWarp(
        profile: ru.qbernet.mobile.data.WarpProfile,
        settings: AppSettings,
        chain: JSONObject? = null,
        errorLog: String? = null,
    ): String {
        val address = JSONArray().put(profile.addressV4.substringBefore('/'))
        if (settings.ipv6 && profile.addressV6.isNotBlank()) {
            address.put(profile.addressV6.substringBefore('/'))
        }
        val wireguard = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "wireguard")
            .put(
                "settings",
                JSONObject()
                    .put("secretKey", profile.privateKey)
                    .put("address", address)
                    .put("noKernelTun", true)
                    .put("mtu", profile.mtu.coerceIn(1200, 1500))
                    .put("reserved", JSONArray(profile.reserved))
                    .put(
                        "remoteDNS",
                        JSONArray().put("1.1.1.1").put("1.0.0.1"),
                    )
                    .put(
                        "peers",
                        JSONArray().put(
                            JSONObject()
                                .put("endpoint", "${profile.endpoint}:${profile.port}")
                                .put("publicKey", profile.peerPublicKey)
                                .put("keepAlive", 25)
                                .put(
                                    "allowedIPs",
                                    JSONArray().put("0.0.0.0/0").put("::/0"),
                                ),
                        ),
                    ),
            )
        return buildFromOutbound(wireguard, settings, chain, errorLog = errorLog)
    }

    private fun buildFromOutbound(
        proxy: JSONObject,
        settings: AppSettings,
        chain: JSONObject? = null,
        udpDirect: Boolean = false,
        directDomains: List<String> = emptyList(),
        directIps: List<String> = emptyList(),
        forceIpv4: Boolean = false,
        routeOnly: Boolean = false,
        blockQuic: Boolean = false,
        errorLog: String? = null,
    ): String {
        proxy.put("tag", "proxy")
        val isLocalSocks = proxy.optString("protocol") == "socks"
        val isWireGuard = proxy.optString("protocol") == "wireguard"
        val muxCapable = proxy.optString("protocol") in
            setOf("vless", "vmess", "trojan", "shadowsocks")
        if (settings.mux && muxCapable) {
            proxy.put(
                "mux",
                JSONObject()
                    .put("enabled", true)
                    .put("concurrency", settings.muxMaxStreams.coerceIn(1, 256))
                    .put("xudpConcurrency", settings.muxXudpConcurrency.coerceIn(-1, 1024))
                    .put("xudpProxyUDP443", settings.muxQuic),
            )
        }
        if ((settings.fragment || settings.noise) && !isWireGuard && !isLocalSocks) {
            val stream = proxy.optJSONObject("streamSettings") ?: JSONObject().also {
                proxy.put("streamSettings", it)
            }
            val finalmask = JSONObject()
            if (settings.fragment) {
                finalmask.put(
                    "tcp",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "fragment")
                            .put(
                                "settings",
                                JSONObject()
                                    .put(
                                        "packets",
                                        settings.fragmentPackets.trim().ifBlank { "tlshello" },
                                    )
                                    .put(
                                        "lengths",
                                        JSONArray().put(
                                            settings.fragmentSize.trim().ifBlank { "100-200" },
                                        ),
                                    )
                                    .put(
                                        "delays",
                                        JSONArray().put(
                                            settings.fragmentInterval.trim().ifBlank { "10-20" },
                                        ),
                                    )
                                    .put(
                                        "maxSplit",
                                        settings.fragmentMaxSplit.trim().ifBlank { "3-6" },
                                    ),
                            ),
                    ),
                )
            }
            if (settings.noise) {
                val noiseType = settings.noiseType.trim().lowercase()
                val item = JSONObject()
                when (noiseType) {
                    "str", "hex", "base64" -> {
                        item.put("type", noiseType)
                        item.put("packet", settings.noisePacket.trim())
                    }
                    else -> item.put("rand", settings.noisePacket.trim().ifBlank { "50-150" })
                }
                item.put("delay", settings.noiseDelay.trim().ifBlank { "10-50" })
                finalmask.put(
                    "udp",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "noise")
                            .put(
                                "settings",
                                JSONObject()
                                    .put("reset", "0")
                                    .put("noise", JSONArray().put(item)),
                            ),
                    ),
                )
            }
            stream.put("finalmask", finalmask)
        }

        val tunSettings = JSONObject()
            .put("name", "utun10")
            .put("mtu", settings.mtu.coerceIn(1280, 9000))
            .put("gateway", JSONArray().put("172.19.0.1/30"))
            .put("dns", JSONArray().put("1.1.1.1"))
        if (settings.ipv6 && !forceIpv4) {
            tunSettings.put(
                "gateway",
                JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"),
            )
        }
        val tun = JSONObject()
            .put("tag", "tun-in")
            .put("protocol", "tun")
            .put("settings", tunSettings)
            .put(
                "sniffing",
                JSONObject()
                    .put("enabled", true)
                    .put("routeOnly", routeOnly)
                    .put("destOverride", JSONArray().put("http").put("tls").put("quic")),
            )

        val rules = JSONArray()
            .put(
                JSONObject()
                    .put("type", "field")
                    .put("port", "53,853")
                    .put("outboundTag", "dns-out"),
            )
        if (directDomains.isNotEmpty()) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put(
                        "domain",
                        JSONArray(
                            directDomains.map { value ->
                                if (value.startsWith("geosite:") ||
                                    value.startsWith("domain:") ||
                                    value.startsWith("full:") ||
                                    value.startsWith("keyword:") ||
                                    value.startsWith("regexp:")
                                ) {
                                    value
                                } else {
                                    "domain:$value"
                                }
                            },
                        ),
                    )
                    .put("outboundTag", "direct"),
            )
        }
        if (directIps.isNotEmpty()) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put("ip", JSONArray(directIps))
                    .put("outboundTag", "direct"),
            )
        }
        val activeProfile = settings.routingActive
            .takeIf { it.isNotBlank() }
            ?.let { HappRouting.parseStored(it) }
        if (activeProfile != null) {
            val profileRules = HappRouting.toXrayRules(activeProfile)
            for (index in 0 until profileRules.length()) {
                profileRules.optJSONObject(index)?.let(rules::put)
            }
        } else if (settings.routingPreset == RoutingPreset.RuDirect) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put("domain", JSONArray().put("geosite:category-ru"))
                    .put("ip", JSONArray().put("geoip:ru"))
                    .put("outboundTag", "direct"),
            )
        }
        val bypassDomains = parseLines(settings.bypassDomains)
        if (bypassDomains.isNotEmpty()) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put("domain", JSONArray(bypassDomains.map { "domain:$it" }))
                    .put("outboundTag", "direct"),
            )
        }
        val bypassIps = parseLines(settings.bypassIps)
        if (bypassIps.isNotEmpty()) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put("ip", JSONArray(bypassIps))
                    .put("outboundTag", "direct"),
            )
        }
        rules.put(
            JSONObject()
                .put("type", "field")
                .put(
                    "ip",
                    JSONArray()
                        .put("10.0.0.0/8").put("172.16.0.0/12").put("192.168.0.0/16")
                        .put("127.0.0.0/8").put("169.254.0.0/16")
                        .put("::1/128").put("fc00::/7").put("fe80::/10"),
                )
                .put("outboundTag", "direct"),
        )
        if (blockQuic) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put("network", "udp")
                    .put("port", "443")
                    .put("outboundTag", "block"),
            )
        }
        if (udpDirect) {
            rules.put(
                JSONObject()
                    .put("type", "field")
                    .put("network", "udp")
                    .put("outboundTag", "direct"),
            )
        }

        val dns = settings.dns.trim().ifBlank { "1.1.1.1" }
        val queryStrategy = if (forceIpv4) {
            "UseIPv4"
        } else {
            when (settings.dnsStrategy) {
                "ipv4", "prefer_ipv4", "ipv4_only" -> "UseIPv4"
                "ipv6", "prefer_ipv6", "ipv6_only" -> "UseIPv6"
                else -> if (settings.ipv6) "UseIP" else "UseIPv4"
            }
        }
        val routingStrategy = activeProfile?.domainStrategy
            ?.takeIf { it in setOf("AsIs", "IPIfNonMatch", "IPOnDemand") }
            ?: "IPIfNonMatch"
        val finalOutbound = if (activeProfile != null && !activeProfile.globalProxy) {
            "direct"
        } else {
            "proxy"
        }
        val logLevel = when (settings.logLevel) {
            LogLevel.Debug -> "debug"
            LogLevel.Info -> "info"
            LogLevel.Warn -> "warning"
            LogLevel.Error -> "error"
        }
        val outboundArray = JSONArray().put(proxy)
        if (chain != null) {
            chain.put("tag", "chain")
            val stream = proxy.optJSONObject("streamSettings") ?: JSONObject().also {
                proxy.put("streamSettings", it)
            }
            val sockopt = stream.optJSONObject("sockopt") ?: JSONObject().also {
                stream.put("sockopt", it)
            }
            sockopt.put("dialerProxy", "chain")
            outboundArray.put(chain)
        }
        outboundArray
            .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
            .put(JSONObject().put("tag", "dns-out").put("protocol", "dns"))
        val logConfig = JSONObject().put("loglevel", logLevel)
        if (!errorLog.isNullOrBlank()) logConfig.put("error", errorLog)
        val config = JSONObject()
            .put("log", logConfig)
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
                    .put("servers", JSONArray().put(dns).put("1.1.1.1"))
                    .put("queryStrategy", queryStrategy),
            )
            .put("inbounds", JSONArray().put(tun))
            .put("outbounds", outboundArray)
            .put(
                "routing",
                JSONObject()
                    .put("domainStrategy", routingStrategy)
                    .put("domainMatcher", "hybrid")
                    .put("rules", rules)
                    .put("final", finalOutbound),
            )
        return config.toString()
    }

    private fun parseLines(value: String): List<String> =
        value.split('\n', ',', ' ')
            .map(String::trim)
            .filter(String::isNotBlank)

    private fun looksLikeIp(value: String): Boolean =
        Regex("^\\d{1,3}(\\.\\d{1,3}){3}(/\\d{1,3})?$").matches(value) ||
            (value.contains(':') && Regex("^[0-9a-fA-F:]+(/\\d{1,3})?$").matches(value))
}
