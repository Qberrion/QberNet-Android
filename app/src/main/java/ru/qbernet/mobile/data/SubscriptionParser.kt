package ru.qbernet.mobile.data

import org.json.JSONArray
import org.json.JSONObject

object SubscriptionParser {

    fun parseInfo(payload: JSONObject): SubscriptionInfo {
        val data = ApiClient.deepFindObject(payload, "subscription_url")
            ?: ApiClient.deepFindObject(payload, "subscription")
            ?: payload
        val url = ApiClient.deepFindString(data, "subscription_url").orEmpty()
        if (url.isBlank()) {
            throw ApiException("В подписке нет ссылки на конфигурацию")
        }
        return SubscriptionInfo(
            status = data.optString("status", "unknown"),
            daysLeft = data.optInt("days_left", 0),
            trafficUsedGb = data.optDouble("traffic_used_gb", 0.0),
            trafficLimitGb = data.optDouble("traffic_limit_gb", 0.0),
            trafficPercent = data.optDouble("traffic_used_percent", 0.0),
            deviceLimit = data.optInt("device_limit", 0),
            subscriptionUrl = url,
            isActive = data.optBoolean("is_active", true),
        )
    }

    fun parseServers(config: JSONObject): List<ServerInfo> {
        val outbounds = config.optJSONArray("outbounds") ?: JSONArray()
        val byTag = LinkedHashMap<String, JSONObject>()
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            val tag = item.optString("tag")
            if (tag.isNotBlank()) byTag[tag] = item
        }

        val selectors = outbounds
            .let { array ->
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        if (item.optString("type") == "selector") add(item)
                    }
                }
            }
            .sortedByDescending { it.optJSONArray("outbounds")?.length() ?: 0 }

        val tags = mutableListOf<String>()
        val selector = selectors.firstOrNull()
        val selectorTags = selector?.optJSONArray("outbounds")
        if (selectorTags != null) {
            for (index in 0 until selectorTags.length()) {
                val tag = selectorTags.optString(index).orEmpty()
                if (tag.isNotBlank() && !tags.contains(tag)) tags.add(tag)
            }
        }

        if (tags.isEmpty()) {
            for ((tag, item) in byTag) {
                val type = item.optString("type")
                if (type !in setOf("direct", "block", "dns", "selector", "urltest")) {
                    tags.add(tag)
                }
            }
        }

        val result = mutableListOf<ServerInfo>()
        for (tag in tags) {
            val item = byTag[tag] ?: continue
            val type = item.optString("type")
            if (type.isBlank() || type in setOf("direct", "block", "dns", "selector", "urltest")) {
                continue
            }
            val host = item.optString("server")
            val port = item.optInt("server_port", 0)
            if (host.isBlank() || port <= 0) continue
            val network = item.optJSONObject("transport")
                ?.optString("type")
                ?.takeIf { it.isNotBlank() }
                ?: "tcp"
            result.add(
                ServerInfo(
                    id = tag,
                    name = tag.trim().ifBlank { host },
                    protocol = type.uppercase(),
                    host = host,
                    port = port,
                    network = network.uppercase(),
                ),
            )
        }
        return result.sortedBy {
            if (it.name.contains("BRIDGE", ignoreCase = true)) 1 else 0
        }
    }

    fun buildConfig(raw: String, selectedId: String, settings: AppSettings): String {
        val config = JSONObject(raw)
        val outbounds = config.optJSONArray("outbounds") ?: JSONArray().also {
            config.put("outbounds", it)
        }

        var selectorTag = ""
        var selector: JSONObject? = null
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            if (item.optString("type") == "selector") {
                if (selector == null ||
                    (item.optJSONArray("outbounds")?.length() ?: 0) >
                    (selector.optJSONArray("outbounds")?.length() ?: 0)
                ) {
                    selector = item
                }
            }
        }

        if (selector != null) {
            selectorTag = selector.optString("tag")
            val list = selector.optJSONArray("outbounds") ?: JSONArray().also {
                selector.put("outbounds", it)
            }
            val values = (0 until list.length()).map { list.optString(it) }.toMutableList()
            if (!values.contains(selectedId)) values.add(selectedId)
            val normalized = JSONArray()
            values.forEach { normalized.put(it) }
            selector.put("outbounds", normalized)
            selector.put("default", selectedId)
        } else {
            selectorTag = "qbernet-select"
            val created = JSONObject()
                .put("tag", selectorTag)
                .put("type", "selector")
                .put("default", selectedId)
                .put("outbounds", JSONArray().put(selectedId))
            outbounds.put(created)
            selector = created
        }

        val route = config.optJSONObject("route") ?: JSONObject().also {
            config.put("route", it)
        }
        route.put("final", selectorTag)
        route.put("auto_detect_interface", true)
        route.put("override_android_vpn", true)

        val inbounds = config.optJSONArray("inbounds") ?: JSONArray().also {
            config.put("inbounds", it)
        }
        var tun: JSONObject? = null
        for (index in 0 until inbounds.length()) {
            val item = inbounds.optJSONObject(index) ?: continue
            if (item.optString("type") == "tun") {
                tun = item
                break
            }
        }
        if (tun == null) {
            tun = JSONObject()
                .put("type", "tun")
                .put("tag", "tun-in")
                .put("stack", "mixed")
                .put("auto_route", true)
                .put("strict_route", true)
                .put("inet4_address", "172.19.0.1/30")
                .put("inet6_address", "fdfe:dcba:9876::1/126")
                .put("mtu", settings.mtu)
            inbounds.put(tun)
        }
        tun.put("auto_route", true)
        tun.put("strict_route", true)
        if (!tun.has("inet4_address")) tun.put("inet4_address", "172.19.0.1/30")
        if (settings.mtu in 1200..9000) tun.put("mtu", settings.mtu)
        if (settings.ipv6) {
            if (!tun.has("inet6_address")) tun.put("inet6_address", "fdfe:dcba:9876::1/126")
        } else {
            tun.remove("inet6_address")
            tun.remove("inet6_route_address")
            tun.remove("inet6_route_exclude_address")
            tun.remove("inet6_route_range")
        }

        val log = config.optJSONObject("log") ?: JSONObject().also {
            config.put("log", it)
        }
        log.put("disabled", false)
        log.put("level", "info")
        log.put("timestamp", true)

        if (settings.dns.isNotBlank()) {
            val dns = config.optJSONObject("dns") ?: JSONObject().also {
                config.put("dns", it)
            }
            dns.put(
                "servers",
                JSONArray().put(
                    JSONObject()
                        .put("tag", "qbernet-dns")
                        .put("address", settings.dns.trim()),
                ),
            )
            dns.remove("rules")
            dns.remove("fakeip")
            config.optJSONObject("experimental")
                ?.optJSONObject("cache_file")
                ?.put("store_fakeip", false)
        }

        return config.toString()
    }

    fun protocolLabel(protocol: String): String = when (protocol.lowercase()) {
        "vless" -> "VLESS"
        "vmess" -> "VMess"
        "trojan" -> "Trojan"
        "hysteria2", "hysteria" -> "Hysteria2"
        "tuic" -> "TUIC"
        "ss", "shadowsocks" -> "Shadowsocks"
        "wireguard" -> "WireGuard"
        else -> protocol.uppercase()
    }

    fun networkLabel(network: String): String = when (network.lowercase()) {
        "grpc" -> "gRPC"
        "ws", "websocket" -> "WebSocket"
        "http" -> "HTTP"
        "quic" -> "QUIC"
        else -> "TCP"
    }
}
