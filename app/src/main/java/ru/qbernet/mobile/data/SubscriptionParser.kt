package ru.qbernet.mobile.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

data class ProxyPingConfig(
    val json: String,
    val selectorTag: String,
)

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
            status = data.clean("status").ifBlank { "unknown" },
            daysLeft = data.optInt("days_left", 0),
            trafficUsedGb = data.optDouble("traffic_used_gb", 0.0),
            trafficLimitGb = data.optDouble("traffic_limit_gb", 0.0),
            trafficPercent = data.optDouble("traffic_used_percent", 0.0),
            deviceLimit = data.optInt("device_limit", 0),
            subscriptionUrl = url,
            isActive = data.optBoolean("is_active", true),
            plan = data.clean("tariff_name").ifBlank { "QberNet" },
            expiresAt = data.clean("end_date"),
            timeLeft = data.clean("time_left_display"),
            isExpired = data.optBoolean("is_expired", false),
            isLimited = data.optBoolean("is_limited", false),
            isTrial = data.optBoolean("is_trial", false),
            autopayEnabled = data.optBoolean("autopay_enabled", false),
            autopayDaysBefore = data.optInt("autopay_days_before", 3),
            requiresTariffSelection = data.optBoolean("requires_tariff_selection", false),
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

    /**
     * xHTTP exists only in the link-based subscription. Extracts those VLESS
     * nodes so they can be merged into the sing-box JSON received for SFA.
     */
    fun parseXhttpOutbounds(body: String): List<JSONObject> {
        val text = decodeLinkBody(body)
        val result = mutableListOf<JSONObject>()
        text.lineSequence()
            .map(String::trim)
            .filter { it.startsWith("vless://", ignoreCase = true) }
            .forEach { line ->
                parseXhttpLink(line)?.let(result::add)
            }
        return result
    }

    fun mergeXhttp(raw: String, extra: List<JSONObject>): String {
        if (extra.isEmpty()) return raw
        val config = runCatching { JSONObject(raw) }.getOrNull() ?: return raw
        val outbounds = config.optJSONArray("outbounds") ?: JSONArray().also {
            config.put("outbounds", it)
        }
        val selectors = buildList {
            for (index in 0 until outbounds.length()) {
                val item = outbounds.optJSONObject(index) ?: continue
                if (item.optString("type") == "selector") add(item)
            }
        }.sortedByDescending { it.optJSONArray("outbounds")?.length() ?: 0 }
        val selector = selectors.firstOrNull()
        val selectorTags = selector?.let { item ->
            item.optJSONArray("outbounds") ?: JSONArray().also { item.put("outbounds", it) }
        }
        val used = mutableSetOf<String>()
        for (index in 0 until outbounds.length()) {
            outbounds.optJSONObject(index)?.optString("tag")
                ?.takeIf(String::isNotBlank)?.let(used::add)
        }
        extra.forEach { source ->
            val base = source.optString("tag").ifBlank { "xHTTP" }
            var tag = base
            var suffix = 2
            while (!used.add(tag)) {
                tag = "$base ($suffix)"
                suffix++
            }
            outbounds.put(JSONObject(source.toString()).put("tag", tag))
            selectorTags?.put(tag)
        }
        return config.toString()
    }

    private fun parseXhttpLink(line: String): JSONObject? {
        val withoutScheme = line.substringAfter("://")
        val fragment = withoutScheme.substringAfter('#', "")
        val main = withoutScheme.substringBefore('#')
        val query = main.substringAfter('?', "")
        val authority = main.substringBefore('?')
        val userInfo = authority.substringBefore('@')
        val hostPort = authority.substringAfter('@', authority)
        if (userInfo.isBlank() || hostPort.isBlank()) return null
        val host = if (hostPort.startsWith("[")) {
            hostPort.substringAfter('[').substringBefore(']')
        } else {
            hostPort.substringBeforeLast(':', "")
        }
        val port = hostPort.substringAfterLast(':', "").toIntOrNull() ?: 443
        if (host.isBlank()) return null
        val params = parseLinkQuery(query)
        val type = params["type"]?.lowercase().orEmpty()
        if (type != "xhttp" && type != "splithttp") return null
        val name = runCatching { URLDecoder.decode(fragment, "UTF-8") }
            .getOrDefault(fragment)
            .ifBlank { "xHTTP · $host" }
        val security = params["security"]?.lowercase().orEmpty()
        val transport = JSONObject()
            .put("type", "xhttp")
            .put("path", params["path"]?.let(::decodeParam)?.ifBlank { "/" } ?: "/")
            .put("host", params["host"]?.let(::decodeParam).orEmpty())
            .put("mode", params["mode"]?.let(::decodeParam)?.ifBlank { "auto" } ?: "auto")
        params["extra"]?.let(::decodeParam)?.takeIf { it.isNotBlank() }?.let { extra ->
            runCatching { JSONObject(extra) }.getOrNull()?.let { transport.put("extra", it) }
        }
        val outbound = JSONObject()
            .put("type", "vless")
            .put("tag", name)
            .put("server", host)
            .put("server_port", port)
            .put("uuid", userInfo)
        params["flow"]?.let(::decodeParam)?.takeIf { it.isNotBlank() }?.let {
            outbound.put("flow", it)
        }
        if (security == "tls" || security == "reality") {
            val alpn = params["alpn"]?.let(::decodeParam).orEmpty()
                .split(',')
                .map(String::trim)
                .filter(String::isNotBlank)
            val tls = JSONObject()
                .put("enabled", true)
                .put("server_name", params["sni"]?.let(::decodeParam) ?: host)
                .put(
                    "insecure",
                    params["allowinsecure"] == "1" || params["insecure"] == "1",
                )
            if (alpn.isNotEmpty()) tls.put("alpn", JSONArray(alpn))
            val fingerprint = params["fp"]?.let(::decodeParam).orEmpty()
            if (fingerprint.isNotBlank()) {
                tls.put(
                    "utls",
                    JSONObject().put("enabled", true).put("fingerprint", fingerprint),
                )
            }
            if (security == "reality") {
                tls.put(
                    "reality",
                    JSONObject()
                        .put("enabled", true)
                        .put("public_key", params["pbk"]?.let(::decodeParam).orEmpty())
                        .put("short_id", params["sid"]?.let(::decodeParam).orEmpty()),
                )
            }
            outbound.put("tls", tls)
        }
        outbound.put("transport", transport)
        return outbound
    }

    private fun parseLinkQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        query.split('&').forEach { part ->
            if (part.isBlank()) return@forEach
            val key = part.substringBefore('=', "").lowercase()
            if (key.isNotBlank()) result[key] = part.substringAfter('=', "")
        }
        return result
    }

    private fun decodeParam(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun decodeLinkBody(body: String): String {
        val text = body.trim()
        if (text.startsWith("{") || text.startsWith("[")) return text
        val clean = text.filterNot(Char::isWhitespace)
        val attempts = listOf(
            runCatching { Base64.decode(clean, Base64.DEFAULT) }.getOrNull(),
            runCatching { Base64.decode(clean, Base64.URL_SAFE or Base64.NO_WRAP) }.getOrNull(),
        )
        for (bytes in attempts) {
            if (bytes == null) continue
            val decoded = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
            if (!decoded.isNullOrBlank() && decoded.contains("://")) return decoded
        }
        return text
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

        val rules = route.optJSONArray("rules") ?: JSONArray().also {
            route.put("rules", it)
        }
        if (settings.routingPreset == RoutingPreset.RuDirect) {
            rules.put(
                JSONObject()
                    .put(
                        "domain_suffix",
                        JSONArray().put(".ru").put(".su").put(".рф"),
                    )
                    .put("outbound", "direct"),
            )
        }
        val bypassDomains = parseLines(settings.bypassDomains)
        if (bypassDomains.isNotEmpty()) {
            rules.put(
                JSONObject()
                    .put("domain", JSONArray(bypassDomains))
                    .put("outbound", "direct"),
            )
        }
        val bypassIps = parseLines(settings.bypassIps)
        if (bypassIps.isNotEmpty()) {
            rules.put(
                JSONObject()
                    .put("ip_cidr", JSONArray(bypassIps))
                    .put("outbound", "direct"),
            )
        }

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
                .put("stack", settings.tunStack.value)
                .put("auto_route", true)
                .put("strict_route", settings.strictRoute)
                .put("inet4_address", "172.19.0.1/30")
                .put("inet6_address", "fdfe:dcba:9876::1/126")
                .put("mtu", settings.mtu)
            inbounds.put(tun)
        }
        tun.put("stack", settings.tunStack.value)
        tun.put("auto_route", true)
        tun.put("strict_route", settings.strictRoute)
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
        log.put("level", settings.logLevelName())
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

        applyExpertOptions(outbounds, settings)
        return config.toString()
    }

    /**
     * Applies the expert multiplexing and TLS fragmentation options to every
     * proxy outbound. QUIC-based transports (Hysteria2, TUIC) and WireGuard
     * cannot be multiplexed, so they are skipped just like in the desktop app.
     */
    private fun applyExpertOptions(outbounds: JSONArray, settings: AppSettings) {
        if (!settings.mux && !settings.fragment) return
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            val type = item.optString("type")
            if (type in setOf("direct", "block", "dns", "selector", "urltest")) continue
            if (settings.mux && type !in setOf("hysteria2", "tuic", "wireguard")) {
                item.put(
                    "multiplex",
                    JSONObject()
                        .put("enabled", true)
                        .put("protocol", settings.muxProtocol.ifBlank { "smux" })
                        .put("max_streams", settings.muxMaxStreams.coerceIn(1, 256))
                        .put("padding", settings.muxPadding),
                )
            }
            if (settings.fragment) {
                val tls = item.optJSONObject("tls") ?: continue
                tls.put("fragment", true)
                tls.put(
                    "fragment_fallback_delay",
                    settings.fragmentFallbackDelay.ifBlank { "500ms" },
                )
            }
        }
    }

    /**
     * Builds a single temporary sing-box core for the "ping via proxy" mode.
     *
     * It keeps all subscription outbounds, adds a local mixed inbound and a
     * Clash API. The API is used only to switch the server selector; the actual
     * latency is measured with a SOCKS5 probe through the mixed inbound.
     */
    fun buildProxyPingSelectConfig(
        raw: String,
        apiPort: Int,
        mixedPort: Int,
        dnsAddress: String = "local",
    ): ProxyPingConfig? {
        val config = JSONObject(raw)
        val servers = parseServers(config)
        if (servers.isEmpty()) return null
        val outbounds = config.optJSONArray("outbounds") ?: return null

        var selector: JSONObject? = null
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            if (item.optString("type") != "selector") continue
            if (selector == null ||
                (item.optJSONArray("outbounds")?.length() ?: 0) >
                (selector.optJSONArray("outbounds")?.length() ?: 0)
            ) {
                selector = item
            }
        }
        if (selector == null) {
            selector = JSONObject()
                .put("tag", "qbernet-ping-select")
                .put("type", "selector")
                .put("outbounds", JSONArray())
            outbounds.put(selector)
        }
        val selectorTag = selector.optString("tag").ifBlank { "qbernet-ping-select" }
        selector.put("tag", selectorTag)
        val list = selector.optJSONArray("outbounds") ?: JSONArray().also {
            selector.put("outbounds", it)
        }
        val values = (0 until list.length())
            .map { list.optString(it) }
            .filter(String::isNotBlank)
            .toMutableList()
        servers.forEach { server ->
            if (!values.contains(server.id)) values.add(server.id)
        }
        val normalized = JSONArray()
        values.forEach { normalized.put(it) }
        selector.put("outbounds", normalized)
        selector.put("default", servers.first().id)

        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            item.remove("domain_resolver")
            if (item.optString("type") != "selector") {
                item.remove("detour")
            }
        }

        val route = config.optJSONObject("route") ?: JSONObject().also {
            config.put("route", it)
        }
        route.put("final", selectorTag)
        route.put("auto_detect_interface", true)
        route.put("rules", JSONArray())
        route.remove("rule_set")

        config.put(
            "inbounds",
            JSONArray().put(
                JSONObject()
                    .put("type", "mixed")
                    .put("tag", "ping-in")
                    .put("listen", "127.0.0.1")
                    .put("listen_port", mixedPort),
            ),
        )
        config.put(
            "dns",
            JSONObject().put(
                "servers",
                JSONArray().put(
                    JSONObject()
                        .put("tag", "ping-dns")
                        .put("address", dnsAddress),
                ),
            ),
        )
        config.put(
            "log",
            JSONObject()
                .put("disabled", true)
                .put("level", "error")
                .put("timestamp", false),
        )
        config.put(
            "experimental",
            JSONObject().put(
                "clash_api",
                JSONObject()
                    .put("external_controller", "127.0.0.1:$apiPort")
                    .put("external_ui", "")
                    .put("secret", "")
                    .put("default_mode", "global"),
            ),
        )
        return ProxyPingConfig(config.toString(), selectorTag)
    }

    /** Returns a copy of a single server outbound, ready to be used as a chain hop. */
    fun extractOutbound(raw: String, id: String): JSONObject? {
        val config = JSONObject(raw)
        val outbounds = config.optJSONArray("outbounds") ?: return null
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            if (item.optString("tag") != id) continue
            val copy = JSONObject(item.toString())
            copy.remove("detour")
            copy.remove("domain_resolver")
            return copy
        }
        return null
    }

    private fun parseLines(value: String): List<String> =
        value.split('\n', ',', ' ')
            .map(String::trim)
            .filter(String::isNotBlank)

    private fun JSONObject.clean(key: String): String =
        optString(key)
            .takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }
            .orEmpty()

    private fun AppSettings.logLevelName(): String = when (logLevel) {
        LogLevel.Debug -> "debug"
        LogLevel.Info -> "info"
        LogLevel.Warn -> "warn"
        LogLevel.Error -> "error"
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
        "httpupgrade" -> "HTTPUpgrade"
        "xhttp", "splithttp" -> "xHTTP"
        "quic" -> "QUIC"
        "tcp" -> "TCP"
        else -> network.uppercase()
    }
}
