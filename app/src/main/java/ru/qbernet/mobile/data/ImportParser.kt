package ru.qbernet.mobile.data

import org.json.JSONArray
import org.json.JSONObject
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.net.URLDecoder
import java.util.Base64

data class ImportedProfile(
    val raw: String,
    val format: String,
    val serverCount: Int,
)

/**
 * Converts external subscription payloads into the sing-box JSON format used by
 * the Android core.
 *
 * Supported inputs:
 *  - sing-box JSON (passed through);
 *  - Xray JSON (single config, array of configs, or bare outbound objects);
 *  - Clash / mihomo YAML (`proxies:`);
 *  - URI lists (`vless://`, `vmess://`, `trojan://`, `ss://`, `hysteria2://`,
 *    `tuic://`), optionally base64-wrapped.
 */
object ImportParser {

    fun parse(body: String): ImportedProfile {
        val text = body.trim().trimStart('\uFEFF').trim()
        if (text.isBlank()) throw ApiException("Профиль пустой")
        parseAny(text)?.let { return it }

        if (!text.contains("://")) {
            val decoded = decodeText(text)
            if (decoded != null && decoded != text) {
                parseAny(decoded.trim())?.let { return it }
            }
        }
        throw ApiException("Не удалось распознать формат профиля")
    }

    private fun parseAny(text: String): ImportedProfile? {
        if (text.startsWith("{") || text.startsWith("[")) {
            val value = runCatching {
                if (text.startsWith("{")) JSONObject(text) else JSONArray(text)
            }.getOrNull() ?: return null
            return parseJson(value)
        }
        if (looksLikeClash(text)) {
            return parseClash(text)
        }
        if (text.contains("://")) {
            return parseUriList(text)
        }
        return null
    }

    private fun parseJson(value: Any): ImportedProfile? {
        if (value is JSONObject) {
            val outbounds = value.optJSONArray("outbounds")
            if (outbounds != null) {
                val hasSingBox = (0 until outbounds.length()).any { index ->
                    outbounds.optJSONObject(index)?.has("type") == true
                }
                if (hasSingBox) {
                    val servers = runCatching {
                        SubscriptionParser.parseServers(value)
                    }.getOrDefault(emptyList())
                    if (servers.isNotEmpty()) {
                        return ImportedProfile(value.toString(), "sing-box", servers.size)
                    }
                }
                val hasXray = (0 until outbounds.length()).any { index ->
                    outbounds.optJSONObject(index)?.has("protocol") == true
                }
                if (hasXray) {
                    return finalize(xrayConfigPairs(value), "xray")
                }
            }
            for (key in listOf("data", "subscription", "config", "result")) {
                val nested = value.opt(key)
                if (nested is JSONObject || nested is JSONArray) {
                    parseJson(nested)?.let { return it }
                }
            }
            return null
        }

        if (value is JSONArray) {
            val pairs = mutableListOf<Pair<String, JSONObject>>()
            for (index in 0 until value.length()) {
                val item = value.optJSONObject(index) ?: continue
                if (item.optJSONArray("outbounds") != null) {
                    pairs.addAll(xrayConfigPairs(item))
                } else if (item.has("protocol")) {
                    convertXrayOutbound(item)?.let { pairs.add(xrayName(item) to it) }
                }
            }
            val singBoxItems = (0 until value.length()).mapNotNull { value.optJSONObject(it) }
                .filter { it.optJSONArray("outbounds") != null && it.has("outbounds") }
                .filter { item ->
                    val outbounds = item.optJSONArray("outbounds")
                    (0 until (outbounds?.length() ?: 0)).any { index ->
                        outbounds?.optJSONObject(index)?.has("type") == true
                    }
                }
            if (singBoxItems.isNotEmpty()) {
                val merged = JSONArray()
                singBoxItems.forEach { item ->
                    val outbounds = item.optJSONArray("outbounds") ?: return@forEach
                    for (index in 0 until outbounds.length()) {
                        merged.put(outbounds.optJSONObject(index) ?: continue)
                    }
                }
                val config = JSONObject().put("outbounds", merged)
                val servers = runCatching { SubscriptionParser.parseServers(config) }
                    .getOrDefault(emptyList())
                if (servers.isNotEmpty()) {
                    return ImportedProfile(config.toString(), "sing-box", servers.size)
                }
            }
            if (pairs.isNotEmpty()) return finalize(pairs, "xray")
        }
        return null
    }

    // ------------------------------------------------------------------ Xray

    private fun xrayConfigPairs(config: JSONObject): List<Pair<String, JSONObject>> {
        val outbounds = config.optJSONArray("outbounds") ?: return emptyList()
        val remarks = config.optString("remarks").takeIf { it.isNotBlank() }
        val result = mutableListOf<Pair<String, JSONObject>>()
        for (index in 0 until outbounds.length()) {
            val item = outbounds.optJSONObject(index) ?: continue
            val protocol = item.optString("protocol").lowercase()
            if (protocol in setOf("freedom", "blackhole", "dns", "direct", "block")) continue
            val outbound = convertXrayOutbound(item) ?: continue
            val name = remarks ?: xrayName(item)
            result.add(name to outbound)
        }
        return result
    }

    private fun xrayName(item: JSONObject): String {
        val tag = item.optString("tag")
        return tag.takeUnless { it.isBlank() || it in setOf("proxy", "out", "main") }
            ?: item.optString("protocol").uppercase()
    }

    private fun convertXrayOutbound(item: JSONObject): JSONObject? {
        val protocol = item.optString("protocol").lowercase()
        val settings = item.optJSONObject("settings")
        val outbound = JSONObject()
        when (protocol) {
            "vless" -> {
                val vnext = settings?.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                outbound.put("type", "vless")
                outbound.put("server", vnext.optString("address"))
                outbound.put("server_port", vnext.optInt("port"))
                outbound.put("uuid", user.optString("id"))
                user.optString("flow").takeIf { it.isNotBlank() }?.let {
                    outbound.put("flow", it)
                }
            }
            "vmess" -> {
                val vnext = settings?.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                outbound.put("type", "vmess")
                outbound.put("server", vnext.optString("address"))
                outbound.put("server_port", vnext.optInt("port"))
                outbound.put("uuid", user.optString("id"))
                outbound.put("alter_id", user.optInt("alterId", 0))
                outbound.put("security", user.optString("security").ifBlank { "auto" })
            }
            "trojan" -> {
                val server = settings?.optJSONArray("servers")?.optJSONObject(0) ?: return null
                outbound.put("type", "trojan")
                outbound.put("server", server.optString("address"))
                outbound.put("server_port", server.optInt("port"))
                outbound.put("password", server.optString("password"))
            }
            "shadowsocks" -> {
                val server = settings?.optJSONArray("servers")?.optJSONObject(0) ?: return null
                outbound.put("type", "shadowsocks")
                outbound.put("server", server.optString("address"))
                outbound.put("server_port", server.optInt("port"))
                outbound.put("method", server.optString("method"))
                outbound.put("password", server.optString("password"))
            }
            "socks" -> {
                val server = settings?.optJSONArray("servers")?.optJSONObject(0) ?: return null
                outbound.put("type", "socks")
                outbound.put("server", server.optString("address"))
                outbound.put("server_port", server.optInt("port"))
                outbound.put("version", "5")
                server.optJSONArray("users")?.optJSONObject(0)?.let { user ->
                    outbound.put("username", user.optString("user"))
                    outbound.put("password", user.optString("pass"))
                }
            }
            "http" -> {
                val server = settings?.optJSONArray("servers")?.optJSONObject(0) ?: return null
                outbound.put("type", "http")
                outbound.put("server", server.optString("address"))
                outbound.put("server_port", server.optInt("port"))
                server.optJSONArray("users")?.optJSONObject(0)?.let { user ->
                    outbound.put("username", user.optString("user"))
                    outbound.put("password", user.optString("pass"))
                }
            }
            else -> return null
        }
        if (outbound.optString("server").isBlank() || outbound.optInt("server_port") <= 0) {
            return null
        }
        applyXrayStream(outbound, item.optJSONObject("streamSettings"))
        return outbound
    }

    private fun applyXrayStream(outbound: JSONObject, stream: JSONObject?) {
        if (stream == null) return
        val network = stream.optString("network").ifBlank { "tcp" }
        val security = stream.optString("security").lowercase()
        val tlsSettings = stream.optJSONObject("tlsSettings")
        val reality = stream.optJSONObject("realitySettings")
        if (security == "tls" || security == "reality" ||
            tlsSettings?.optBoolean("enabled") == true
        ) {
            val serverName = reality?.optString("serverName").orEmpty()
                .ifBlank { tlsSettings?.optString("serverName").orEmpty() }
            putTls(
                outbound = outbound,
                serverName = serverName.takeIf { it.isNotBlank() },
                insecure = tlsSettings?.optBoolean("allowInsecure") == true,
                fingerprint = reality?.optString("fingerprint").orEmpty()
                    .ifBlank { tlsSettings?.optString("fingerprint").orEmpty() }
                    .takeIf { it.isNotBlank() },
                alpn = stringList(tlsSettings?.optJSONArray("alpn")),
                realityPublicKey = reality?.optString("publicKey")?.takeIf { it.isNotBlank() },
                realityShortId = reality?.optString("shortId")?.takeIf { it.isNotBlank() },
            )
        }
        when (network.lowercase()) {
            "ws", "websocket" -> {
                val ws = stream.optJSONObject("wsSettings")
                putTransport(
                    outbound,
                    network = "ws",
                    path = ws?.optString("path")?.takeIf { it.isNotBlank() },
                    host = ws?.optJSONObject("headers")?.optString("Host")?.takeIf { it.isNotBlank() },
                )
            }
            "grpc" -> {
                val grpc = stream.optJSONObject("grpcSettings")
                putTransport(
                    outbound,
                    network = "grpc",
                    serviceName = grpc?.optString("serviceName")?.takeIf { it.isNotBlank() },
                )
            }
            "h2", "http" -> {
                val http = stream.optJSONObject("httpSettings")
                putTransport(
                    outbound,
                    network = "http",
                    path = http?.optString("path")?.takeIf { it.isNotBlank() },
                    host = stringList(http?.optJSONArray("host"))?.firstOrNull(),
                )
            }
            "httpupgrade" -> {
                val upgrade = stream.optJSONObject("httpupgradeSettings")
                putTransport(
                    outbound,
                    network = "httpupgrade",
                    path = upgrade?.optString("path")?.takeIf { it.isNotBlank() },
                    host = upgrade?.optString("host")?.takeIf { it.isNotBlank() },
                )
            }
            "tcp" -> {
                val header = stream.optJSONObject("tcpSettings")?.optJSONObject("header")
                if (header?.optString("type") == "http") {
                    val request = header.optJSONObject("request")
                    putTransport(
                        outbound,
                        network = "http",
                        path = stringList(request?.optJSONArray("path"))?.firstOrNull() ?: "/",
                        host = stringList(
                            request?.optJSONObject("headers")?.optJSONArray("Host"),
                        )?.firstOrNull(),
                    )
                }
            }
        }
    }

    // ----------------------------------------------------------------- Clash

    private fun looksLikeClash(text: String): Boolean = text.lineSequence().any { line ->
        val trimmed = line.trimStart()
        trimmed.startsWith("proxies:") ||
            trimmed.startsWith("proxy-groups:") ||
            trimmed.startsWith("mixed-port:") ||
            trimmed.startsWith("port:")
    }

    private fun parseClash(text: String): ImportedProfile? {
        val root = runCatching {
            Yaml(SafeConstructor(LoaderOptions())).load<Any?>(text)
        }.getOrNull() as? Map<*, *> ?: return null
        val proxies = root["proxies"] as? List<*> ?: return null
        val pairs = mutableListOf<Pair<String, JSONObject>>()
        proxies.forEach { item ->
            val map = item as? Map<*, *> ?: return@forEach
            convertClashProxy(map)?.let { pairs.add(it) }
        }
        if (pairs.isEmpty()) return null
        return finalize(pairs, "clash")
    }

    private fun convertClashProxy(map: Map<*, *>): Pair<String, JSONObject>? {
        val type = map.str("type")?.lowercase() ?: return null
        val server = map.str("server") ?: return null
        val port = map.str("port")?.toIntOrNull() ?: return null
        if (server.isBlank() || port <= 0) return null
        val name = map.str("name") ?: "$server:$port"
        val outbound = JSONObject()
            .put("server", server)
            .put("server_port", port)

        val network = map.str("network")?.lowercase()
        val wsOpts = map.map("ws-opts")
        val wsHeaders = wsOpts?.map("headers")
        val grpcOpts = map.map("grpc-opts")
        val reality = map.map("reality-opts")
        val tlsEnabled = map.bool("tls") || type in setOf("trojan", "hysteria2", "tuic")
        val serverName = map.str("servername")
            ?: map.str("sni")
            ?: wsHeaders?.str("Host")
            ?: map.str("host")
        val fingerprint = map.str("client-fingerprint")
        val insecure = map.bool("skip-cert-verify")
        val alpn = map.list("alpn")?.mapNotNull { scalar(it) }
        val realityKey = reality?.str("public-key")
        val realityShort = reality?.str("short-id")

        when (type) {
            "vless" -> {
                outbound.put("type", "vless")
                outbound.put("uuid", map.str("uuid") ?: return null)
                map.str("flow")?.takeIf { it.isNotBlank() }?.let {
                    outbound.put("flow", it)
                }
            }
            "vmess" -> {
                outbound.put("type", "vmess")
                outbound.put("uuid", map.str("uuid") ?: return null)
                outbound.put("alter_id", map.str("alterId")?.toIntOrNull()
                    ?: map.str("alter-id")?.toIntOrNull() ?: 0)
                outbound.put("security", map.str("cipher").orEmpty().ifBlank { "auto" })
            }
            "trojan" -> {
                outbound.put("type", "trojan")
                outbound.put("password", map.str("password") ?: return null)
            }
            "ss", "shadowsocks" -> {
                outbound.put("type", "shadowsocks")
                outbound.put("method", map.str("cipher") ?: return null)
                outbound.put("password", map.str("password") ?: return null)
            }
            "hysteria2" -> {
                outbound.put("type", "hysteria2")
                outbound.put("password", map.str("password") ?: return null)
                val obfs = map.str("obfs")
                if (!obfs.isNullOrBlank()) {
                    outbound.put(
                        "obfs",
                        JSONObject()
                            .put("type", obfs)
                            .put("password", map.str("obfs-password").orEmpty()),
                    )
                }
            }
            "tuic" -> {
                outbound.put("type", "tuic")
                outbound.put("uuid", map.str("uuid") ?: return null)
                outbound.put("password", map.str("password") ?: return null)
            }
            else -> return null
        }

        if (tlsEnabled) {
            putTls(
                outbound = outbound,
                serverName = serverName,
                insecure = insecure,
                fingerprint = fingerprint,
                alpn = alpn,
                realityPublicKey = realityKey,
                realityShortId = realityShort,
            )
        }
        if (type !in setOf("hysteria2", "tuic")) {
            putTransport(
                outbound = outbound,
                network = network,
                path = wsOpts?.str("path"),
                host = wsHeaders?.str("Host") ?: map.str("host"),
                serviceName = grpcOpts?.str("grpc-service-name"),
            )
        }
        return name to outbound
    }

    // ------------------------------------------------------------------- URI

    private fun parseUriList(text: String): ImportedProfile? {
        val pairs = mutableListOf<Pair<String, JSONObject>>()
        text.lineSequence()
            .map(String::trim)
            .filter { it.isNotBlank() && it.contains("://") }
            .forEach { line ->
                convertUri(line)?.let { pairs.add(it) }
            }
        if (pairs.isEmpty()) return null
        return finalize(pairs, "uri")
    }

    private fun convertUri(line: String): Pair<String, JSONObject>? {
        val schemeEnd = line.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = line.substring(0, schemeEnd).lowercase()
        if (scheme == "vmess") return convertVmessUri(line)
        val rest = line.substring(schemeEnd + 3)
        val hash = rest.indexOf('#')
        val rawName = if (hash >= 0) rest.substring(hash + 1) else ""
        val withoutName = if (hash >= 0) rest.substring(0, hash) else rest
        val queryIndex = withoutName.indexOf('?')
        val authority = if (queryIndex >= 0) withoutName.substring(0, queryIndex) else withoutName
        val query = if (queryIndex >= 0) withoutName.substring(queryIndex + 1) else ""
        if (authority.isBlank()) return null

        val at = authority.lastIndexOf('@')
        val userInfo = if (at >= 0) decodeComponent(authority.substring(0, at)) else ""
        val hostPort = if (at >= 0) authority.substring(at + 1) else authority
        val (host, port) = splitHostPort(hostPort) ?: return null
        val params = parseQuery(query)
        val name = decodeComponent(rawName).ifBlank { "$scheme $host" }
        val outbound = JSONObject().put("server", host).put("server_port", port)

        when (scheme) {
            "vless" -> {
                if (userInfo.isBlank()) return null
                outbound.put("type", "vless").put("uuid", userInfo)
                params["flow"]?.takeIf { it.isNotBlank() }?.let {
                    outbound.put("flow", it)
                }
                val security = params["security"].orEmpty().lowercase()
                val sni = params["sni"] ?: params["host"]
                if (security == "tls" || security == "reality") {
                    putTls(
                        outbound = outbound,
                        serverName = sni,
                        insecure = params["allowinsecure"].isTruthy(),
                        fingerprint = params["fp"]?.takeIf { it.isNotBlank() },
                        alpn = params["alpn"]?.split(',')?.filter { it.isNotBlank() },
                        realityPublicKey = params["pbk"]?.takeIf { it.isNotBlank() },
                        realityShortId = params["sid"]?.takeIf { it.isNotBlank() },
                    )
                }
                applyUriTransport(outbound, params, sni)
            }
            "trojan" -> {
                outbound.put("type", "trojan").put("password", userInfo)
                putTls(
                    outbound = outbound,
                    serverName = params["sni"] ?: params["host"],
                    insecure = params["allowinsecure"].isTruthy(),
                    fingerprint = params["fp"]?.takeIf { it.isNotBlank() },
                    alpn = params["alpn"]?.split(',')?.filter { it.isNotBlank() },
                )
                applyUriTransport(outbound, params, params["sni"] ?: params["host"])
            }
            "ss" -> {
                var method = ""
                var password = ""
                if (at >= 0) {
                    val decoded = decodeText(userInfo) ?: userInfo
                    val colon = decoded.indexOf(':')
                    if (colon < 0) return null
                    method = decoded.substring(0, colon)
                    password = decoded.substring(colon + 1)
                } else {
                    val decoded = decodeText(hostPort) ?: return null
                    val decodedAt = decoded.lastIndexOf('@')
                    val credentials = if (decodedAt >= 0) {
                        decoded.substring(0, decodedAt)
                    } else {
                        decoded
                    }
                    val colon = credentials.indexOf(':')
                    if (colon < 0) return null
                    method = credentials.substring(0, colon)
                    password = credentials.substring(colon + 1)
                }
                outbound.put("type", "shadowsocks")
                outbound.put("method", method)
                outbound.put("password", password)
            }
            "hysteria2", "hy2" -> {
                outbound.put("type", "hysteria2").put("password", userInfo)
                putTls(
                    outbound = outbound,
                    serverName = params["sni"] ?: params["peer"],
                    insecure = params["insecure"].isTruthy(),
                    alpn = params["alpn"]?.split(',')?.filter { it.isNotBlank() },
                )
                if (params["obfs"] == "salamander") {
                    outbound.put(
                        "obfs",
                        JSONObject()
                            .put("type", "salamander")
                            .put("password", params["obfs-password"].orEmpty()),
                    )
                }
            }
            "tuic" -> {
                val colon = userInfo.indexOf(':')
                if (colon < 0) return null
                outbound.put("type", "tuic")
                outbound.put("uuid", userInfo.substring(0, colon))
                outbound.put("password", userInfo.substring(colon + 1))
                putTls(
                    outbound = outbound,
                    serverName = params["sni"],
                    insecure = params["allow_insecure"].isTruthy() ||
                        params["insecure"].isTruthy(),
                    alpn = params["alpn"]?.split(',')?.filter { it.isNotBlank() },
                )
            }
            else -> return null
        }
        return name to outbound
    }

    private fun convertVmessUri(line: String): Pair<String, JSONObject>? {
        val payload = line.substringAfter("vmess://").substringBefore('#')
        val decoded = decodeText(payload) ?: return null
        val value = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
        val host = value.optString("add")
        val port = value.optInt("port", 0)
        val uuid = value.optString("id")
        if (host.isBlank() || port <= 0 || uuid.isBlank()) return null
        val name = value.optString("ps").ifBlank { "$host:$port" }
        val outbound = JSONObject()
            .put("type", "vmess")
            .put("server", host)
            .put("server_port", port)
            .put("uuid", uuid)
            .put("alter_id", value.optInt("aid", 0))
            .put("security", value.optString("scy").ifBlank { "auto" })
        val network = value.optString("net").ifBlank { "tcp" }
        val tls = value.optString("tls")
        if (tls == "tls" || tls == "reality") {
            putTls(
                outbound = outbound,
                serverName = value.optString("sni").ifBlank {
                    value.optString("host")
                }.takeIf { it.isNotBlank() },
                insecure = value.optBoolean("allowInsecure", false),
                fingerprint = value.optString("fp").takeIf { it.isNotBlank() },
                alpn = value.optString("alpn")
                    .split(',')
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .takeIf { it.isNotEmpty() },
            )
        }
        putTransport(
            outbound = outbound,
            network = network,
            path = value.optString("path").takeIf { it.isNotBlank() },
            host = value.optString("host").takeIf { it.isNotBlank() },
            serviceName = value.optString("path")
                .takeIf { network == "grpc" && it.isNotBlank() },
        )
        return name to outbound
    }

    private fun applyUriTransport(
        outbound: JSONObject,
        params: Map<String, String>,
        host: String?,
    ) {
        val type = params["type"].orEmpty().lowercase().ifBlank { "tcp" }
        putTransport(
            outbound = outbound,
            network = type,
            path = params["path"],
            host = params["host"] ?: host,
            serviceName = params["servicename"] ?: params["serviceName"],
            mode = params["mode"],
        )
    }

    // -------------------------------------------------------------- shared

    private fun putTls(
        outbound: JSONObject,
        serverName: String?,
        insecure: Boolean,
        fingerprint: String? = null,
        alpn: List<String>? = null,
        realityPublicKey: String? = null,
        realityShortId: String? = null,
    ) {
        val tls = JSONObject().put("enabled", true)
        if (!serverName.isNullOrBlank()) tls.put("server_name", serverName)
        if (insecure) tls.put("insecure", true)
        if (!alpn.isNullOrEmpty()) tls.put("alpn", JSONArray(alpn))
        if (!fingerprint.isNullOrBlank()) {
            tls.put(
                "utls",
                JSONObject().put("enabled", true).put("fingerprint", fingerprint),
            )
        }
        if (!realityPublicKey.isNullOrBlank()) {
            val reality = JSONObject()
                .put("enabled", true)
                .put("public_key", realityPublicKey)
            if (!realityShortId.isNullOrBlank()) reality.put("short_id", realityShortId)
            tls.put("reality", reality)
        }
        outbound.put("tls", tls)
    }

    private fun putTransport(
        outbound: JSONObject,
        network: String?,
        path: String? = null,
        host: String? = null,
        serviceName: String? = null,
        mode: String? = null,
    ) {
        val transport = JSONObject()
        when (network?.lowercase()) {
            "ws", "websocket" -> {
                transport.put("type", "ws")
                transport.put("path", path?.takeIf { it.isNotBlank() } ?: "/")
                if (!host.isNullOrBlank()) {
                    transport.put("headers", JSONObject().put("Host", host))
                }
            }
            "grpc" -> {
                transport.put("type", "grpc")
                transport.put("service_name", serviceName?.takeIf { it.isNotBlank() } ?: "")
            }
            "xhttp", "splithttp" -> {
                transport.put("type", "xhttp")
                transport.put("path", path?.takeIf { it.isNotBlank() } ?: "/")
                if (!host.isNullOrBlank()) transport.put("host", host)
                transport.put("mode", mode?.takeIf { it.isNotBlank() } ?: "auto")
            }
            "h2", "http", "h2mux" -> {
                transport.put("type", "http")
                if (!path.isNullOrBlank()) transport.put("path", path)
                if (!host.isNullOrBlank()) {
                    transport.put("host", JSONArray().put(host))
                }
            }
            "httpupgrade" -> {
                transport.put("type", "httpupgrade")
                if (!path.isNullOrBlank()) transport.put("path", path)
                if (!host.isNullOrBlank()) transport.put("host", host)
            }
            else -> return
        }
        outbound.put("transport", transport)
    }

    private fun finalize(pairs: List<Pair<String, JSONObject>>, format: String): ImportedProfile {
        val used = mutableSetOf<String>()
        val outbounds = JSONArray()
        pairs.forEach { (rawName, outbound) ->
            val base = rawName.trim().ifBlank {
                outbound.optString("server").ifBlank { "server" }
            }
            var tag = base
            var counter = 2
            while (!used.add(tag)) {
                tag = "$base #$counter"
                counter++
            }
            outbound.put("tag", tag)
            outbounds.put(outbound)
        }
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))
        val config = JSONObject()
            .put("outbounds", outbounds)
            .put(
                "route",
                JSONObject()
                    .put("rules", JSONArray())
                    .put("final", "direct")
                    .put("auto_detect_interface", true),
            )
        val servers = runCatching { SubscriptionParser.parseServers(config) }
            .getOrDefault(emptyList())
        if (servers.isEmpty()) {
            throw ApiException("В профиле не найдено поддерживаемых серверов")
        }
        return ImportedProfile(config.toString(), format, servers.size)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        query.split('&').forEach { part ->
            if (part.isBlank()) return@forEach
            val index = part.indexOf('=')
            val key = if (index >= 0) part.substring(0, index) else part
            val value = if (index >= 0) part.substring(index + 1) else ""
            result[decodeComponent(key).lowercase()] = decodeComponent(value)
        }
        return result
    }

    private fun splitHostPort(raw: String): Pair<String, Int>? {
        if (raw.startsWith("[")) {
            val close = raw.indexOf(']')
            if (close < 0) return null
            val host = raw.substring(1, close)
            val rest = raw.substring(close + 1).removePrefix(":")
            val port = rest.toIntOrNull() ?: return null
            return host to port
        }
        val index = raw.lastIndexOf(':')
        if (index <= 0) return null
        val port = raw.substring(index + 1).toIntOrNull() ?: return null
        return raw.substring(0, index) to port
    }

    private fun decodeText(raw: String): String? {
        val clean = raw.filterNot(Char::isWhitespace)
        if (clean.isBlank()) return null
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        val attempts = listOf(
            runCatching { Base64.getMimeDecoder().decode(clean) }.getOrNull(),
            runCatching { Base64.getUrlDecoder().decode(padded) }.getOrNull(),
            runCatching { Base64.getDecoder().decode(padded) }.getOrNull(),
        )
        for (bytes in attempts) {
            if (bytes == null) continue
            val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: continue
            if (text.isNotBlank()) return text
        }
        return null
    }

    private fun decodeComponent(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    private fun String?.isTruthy(): Boolean =
        this != null && this.lowercase() in setOf("1", "true", "yes", "on")

    private fun stringList(array: JSONArray?): List<String>? {
        if (array == null) return null
        val result = mutableListOf<String>()
        for (index in 0 until array.length()) {
            array.optString(index).takeIf { it.isNotBlank() }?.let { result.add(it) }
        }
        return result.takeIf { it.isNotEmpty() }
    }

    private fun scalar(value: Any?): String? = when (value) {
        null -> null
        is String -> value.takeIf { it.isNotBlank() }
        is Boolean -> value.toString()
        is Number -> {
            val double = value.toDouble()
            if (double % 1.0 == 0.0) double.toLong().toString() else double.toString()
        }
        else -> null
    }

    private fun Map<*, *>.str(key: String): String? = scalar(this[key])

    private fun Map<*, *>.bool(key: String): Boolean = when (val value = this[key]) {
        is Boolean -> value
        is String -> value.lowercase() in setOf("true", "yes", "on", "1")
        is Number -> value.toInt() != 0
        else -> false
    }

    private fun Map<*, *>.map(key: String): Map<*, *>? = this[key] as? Map<*, *>

    private fun Map<*, *>.list(key: String): List<*>? = this[key] as? List<*>
}
