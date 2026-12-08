package ru.qbernet.xray

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Base64
import java.util.UUID

object XrayLinks {

    fun parsePayload(body: String, newId: () -> String): List<XrayProfile> {
        val text = body.trim().trimStart('\uFEFF')
        if (text.isBlank()) return emptyList()

        if (text.startsWith("{")) {
            parseJson(text, newId)?.let { return listOf(it) }
        }
        if (text.startsWith("[")) {
            val array = runCatching { JSONArray(text) }.getOrNull()
            if (array != null) {
                val result = mutableListOf<XrayProfile>()
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    parseJson(item.toString(), newId)?.let { result.add(it) }
                }
                if (result.isNotEmpty()) return result
            }
        }

        val decoded = decodeBase64Text(text)
        if (decoded != null && decoded != text && decoded.contains("://")) {
            return parsePayload(decoded, newId)
        }

        val result = mutableListOf<XrayProfile>()
        text.lineSequence()
            .map(String::trim)
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .forEach { line ->
                val single = if (line.contains("://")) line else decodeBase64Text(line)
                if (single != null) {
                    parseLink(single, newId)?.let { result.add(it) }
                }
            }
        return result
    }

    fun parseLink(link: String, newId: () -> String): XrayProfile? {
        val scheme = link.substringBefore("://", "").lowercase()
        if (scheme.isBlank()) return null
        return when (scheme) {
            "vless" -> parseVless(link, newId)
            "vmess" -> parseVmess(link, newId)
            "trojan" -> parseTrojan(link, newId)
            "ss" -> parseShadowsocks(link, newId)
            "socks", "socks5" -> parseSocks(link, newId)
            else -> null
        }
    }

    private fun parseJson(text: String, newId: () -> String): XrayProfile? {
        val value = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val outbounds = value.optJSONArray("outbounds")
        if (outbounds != null) {
            for (index in 0 until outbounds.length()) {
                val item = outbounds.optJSONObject(index) ?: continue
                val protocol = item.optString("protocol").lowercase()
                if (protocol in setOf("freedom", "blackhole", "dns")) continue
                if (protocol.isBlank()) continue
                return profileFromOutbound(item, text, newId())
            }
            return null
        }
        val protocol = value.optString("protocol").lowercase()
        if (protocol in setOf("freedom", "blackhole", "dns", "")) return null
        return profileFromOutbound(value, text, newId())
    }

    private fun profileFromOutbound(
        outbound: JSONObject,
        original: String,
        id: String,
    ): XrayProfile {
        val copy = JSONObject(outbound.toString())
        if (copy.optString("tag").isBlank()) copy.put("tag", "proxy")
        val protocol = copy.optString("protocol")
        val hostPort = outboundHostPort(copy)
        val name = copy.optString("tag").ifBlank { hostPort.first }
        return XrayProfile(
            id = id,
            name = name,
            protocol = protocol.uppercase(),
            host = hostPort.first,
            port = hostPort.second,
            link = original,
            outbound = copy.toString(),
        )
    }

    private fun outboundHostPort(outbound: JSONObject): Pair<String, Int> {
        val settings = outbound.optJSONObject("settings") ?: return "" to 0
        val vnext = settings.optJSONArray("vnext")?.optJSONObject(0)
        if (vnext != null) {
            return vnext.optString("address") to vnext.optInt("port", 0)
        }
        val servers = settings.optJSONArray("servers")?.optJSONObject(0)
        if (servers != null) {
            return servers.optString("address") to servers.optInt("port", 0)
        }
        return outbound.optString("address") to outbound.optInt("port", 0)
    }

    private fun parseVless(link: String, newId: () -> String): XrayProfile? {
        val parts = splitLink(link) ?: return null
        val uuid = parts.userInfo
        if (uuid.isBlank()) return null
        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "vless")
            .put(
                "settings",
                JSONObject().put(
                    "vnext",
                    JSONArray().put(
                        JSONObject()
                            .put("address", parts.host)
                            .put("port", parts.port)
                            .put(
                                "users",
                                JSONArray().put(
                                    JSONObject()
                                        .put("id", uuid)
                                        .put("encryption", "none")
                                        .put("flow", parts.query["flow"].orEmpty()),
                                ),
                            ),
                    ),
                ),
            )
        applyStream(outbound, parts)
        return makeProfile(parts, "VLESS", outbound, newId)
    }

    private fun parseVmess(link: String, newId: () -> String): XrayProfile? {
        val payload = link.substringAfter("vmess://").substringBefore('#')
        val decoded = decodeBase64Text(payload) ?: return null
        val value = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
        val host = value.optString("add")
        val port = value.optInt("port", 0)
        val uuid = value.optString("id")
        if (host.isBlank() || port <= 0 || uuid.isBlank()) return null
        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "vmess")
            .put(
                "settings",
                JSONObject().put(
                    "vnext",
                    JSONArray().put(
                        JSONObject()
                            .put("address", host)
                            .put("port", port)
                            .put(
                                "users",
                                JSONArray().put(
                                    JSONObject()
                                        .put("id", uuid)
                                        .put("alterId", value.optInt("aid", 0))
                                        .put("security", value.optString("scy").ifBlank { "auto" }),
                                ),
                            ),
                    ),
                ),
            )
        val network = value.optString("net").ifBlank { "tcp" }
        val tls = value.optString("tls")
        val stream = JSONObject()
            .put("network", network)
            .put("security", if (tls == "tls") "tls" else "none")
        if (tls == "tls") {
            stream.put(
                "tlsSettings",
                JSONObject()
                    .put("serverName", value.optString("sni").ifBlank { value.optString("host") })
                    .put("allowInsecure", false)
                    .put("fingerprint", value.optString("fp").ifBlank { "chrome" }),
            )
        }
        applyTransport(
            stream,
            network,
            value.optString("path"),
            value.optString("host"),
            value.optString("path"),
        )
        outbound.put("streamSettings", stream)
        val parts = LinkParts(
            userInfo = "",
            host = host,
            port = port,
            name = value.optString("ps").ifBlank { "$host:$port" },
            query = emptyMap(),
        )
        return makeProfile(parts, "VMess", outbound, newId)
    }

    private fun parseTrojan(link: String, newId: () -> String): XrayProfile? {
        val parts = splitLink(link) ?: return null
        if (parts.userInfo.isBlank()) return null
        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "trojan")
            .put(
                "settings",
                JSONObject().put(
                    "servers",
                    JSONArray().put(
                        JSONObject()
                            .put("address", parts.host)
                            .put("port", parts.port)
                            .put("password", parts.userInfo),
                    ),
                ),
            )
        applyStream(outbound, parts)
        return makeProfile(parts, "Trojan", outbound, newId)
    }

    private fun parseShadowsocks(link: String, newId: () -> String): XrayProfile? {
        val raw = link.substringAfter("ss://").substringBefore('#')
        val withoutQuery = raw.substringBefore('?')
        val at = withoutQuery.lastIndexOf('@')
        var method = ""
        var password = ""
        var host = ""
        var port = 0
        if (at >= 0) {
            val credentials = decodeBase64Text(withoutQuery.substring(0, at))
                ?: withoutQuery.substring(0, at)
            val colon = credentials.indexOf(':')
            if (colon < 0) return null
            method = credentials.substring(0, colon)
            password = credentials.substring(colon + 1)
            val hostPort = withoutQuery.substring(at + 1)
            val split = splitHostPort(hostPort) ?: return null
            host = split.first
            port = split.second
        } else {
            val decoded = decodeBase64Text(withoutQuery) ?: return null
            val decodedAt = decoded.lastIndexOf('@')
            val credentials = if (decodedAt >= 0) decoded.substring(0, decodedAt) else decoded
            val colon = credentials.indexOf(':')
            if (colon < 0) return null
            method = credentials.substring(0, colon)
            password = credentials.substring(colon + 1)
            val hostPort = if (decodedAt >= 0) decoded.substring(decodedAt + 1) else ""
            val split = splitHostPort(hostPort) ?: return null
            host = split.first
            port = split.second
        }
        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "shadowsocks")
            .put(
                "settings",
                JSONObject().put(
                    "servers",
                    JSONArray().put(
                        JSONObject()
                            .put("address", host)
                            .put("port", port)
                            .put("method", method)
                            .put("password", password),
                    ),
                ),
            )
        return makeProfile(
            LinkParts("", host, port, decodeComponent(link.substringAfter('#', "")).ifBlank {
                "$host:$port"
            }, emptyMap()),
            "Shadowsocks",
            outbound,
            newId,
        )
    }

    private fun parseSocks(link: String, newId: () -> String): XrayProfile? {
        val parts = splitLink(link) ?: return null
        val user = parts.userInfo.substringBefore(':')
        val pass = parts.userInfo.substringAfter(':', "")
        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "socks")
            .put(
                "settings",
                JSONObject().put(
                    "servers",
                    JSONArray().put(
                        JSONObject()
                            .put("address", parts.host)
                            .put("port", parts.port)
                            .put(
                                "users",
                                JSONArray().put(
                                    JSONObject().put("user", user).put("pass", pass),
                                ),
                            ),
                    ),
                ),
            )
        return makeProfile(parts, "SOCKS", outbound, newId)
    }

    private fun makeProfile(
        parts: LinkParts,
        protocol: String,
        outbound: JSONObject,
        newId: () -> String,
    ): XrayProfile {
        val name = parts.name.ifBlank {
            parts.query["remarks"].orEmpty().ifBlank { "${parts.host}:${parts.port}" }
        }
        return XrayProfile(
            id = newId(),
            name = name,
            protocol = protocol,
            host = parts.host,
            port = parts.port,
            link = "",
            outbound = outbound.toString(),
        )
    }

    private fun applyStream(outbound: JSONObject, parts: LinkParts) {
        val network = parts.query["type"].orEmpty().lowercase().ifBlank { "tcp" }
        val security = parts.query["security"].orEmpty().lowercase()
        val stream = JSONObject().put("network", network)
        if (security == "tls" || security == "reality") {
            stream.put("security", security)
            if (security == "reality") {
                stream.put(
                    "realitySettings",
                    JSONObject()
                        .put(
                            "serverName",
                            parts.query["sni"] ?: parts.query["host"] ?: parts.host,
                        )
                        .put("publicKey", parts.query["pbk"].orEmpty())
                        .put("shortId", parts.query["sid"].orEmpty())
                        .put("fingerprint", parts.query["fp"].orEmpty().ifBlank { "chrome" })
                        .put("spiderX", parts.query["spx"].orEmpty().ifBlank { "/" }),
                )
            } else {
                val tls = JSONObject()
                    .put(
                        "serverName",
                        parts.query["sni"] ?: parts.query["host"] ?: parts.host,
                    )
                    .put("allowInsecure", parts.query["allowinsecure"].isTruthy())
                    .put("fingerprint", parts.query["fp"].orEmpty().ifBlank { "chrome" })
                parts.query["alpn"]?.takeIf { it.isNotBlank() }?.let { alpn ->
                    tls.put("alpn", JSONArray(alpn.split(',').map(String::trim)))
                }
                stream.put("tlsSettings", tls)
            }
        }
        applyTransport(
            stream,
            network,
            parts.query["path"],
            parts.query["host"],
            parts.query["servicename"] ?: parts.query["serviceName"],
        )
        outbound.put("streamSettings", stream)
    }

    private fun applyTransport(
        stream: JSONObject,
        network: String,
        path: String?,
        host: String?,
        serviceName: String?,
    ) {
        when (network.lowercase()) {
            "ws", "websocket" -> {
                val ws = JSONObject().put("path", path?.ifBlank { "/" } ?: "/")
                if (!host.isNullOrBlank()) {
                    ws.put("headers", JSONObject().put("Host", host))
                }
                stream.put("wsSettings", ws)
            }
            "grpc" -> {
                stream.put(
                    "grpcSettings",
                    JSONObject().put("serviceName", serviceName.orEmpty().ifBlank { "grpc" }),
                )
            }
            "h2", "http" -> {
                stream.put(
                    "httpSettings",
                    JSONObject()
                        .put("path", path?.ifBlank { "/" } ?: "/")
                        .put("host", JSONArray(listOf(host.orEmpty().ifBlank { "" }))),
                )
            }
            "httpupgrade" -> {
                stream.put(
                    "httpupgradeSettings",
                    JSONObject()
                        .put("path", path?.ifBlank { "/" } ?: "/")
                        .put("host", host.orEmpty()),
                )
            }
            "xhttp" -> {
                stream.put(
                    "xhttpSettings",
                    JSONObject()
                        .put("path", path?.ifBlank { "/" } ?: "/")
                        .put("host", host.orEmpty()),
                )
            }
        }
    }

    private data class LinkParts(
        val userInfo: String,
        val host: String,
        val port: Int,
        val name: String,
        val query: Map<String, String>,
    )

    private fun splitLink(link: String): LinkParts? {
        val schemeEnd = link.indexOf("://")
        if (schemeEnd <= 0) return null
        val rest = link.substring(schemeEnd + 3)
        val hash = rest.indexOf('#')
        val name = if (hash >= 0) decodeComponent(rest.substring(hash + 1)) else ""
        val main = if (hash >= 0) rest.substring(0, hash) else rest
        val queryIndex = main.indexOf('?')
        val authority = if (queryIndex >= 0) main.substring(0, queryIndex) else main
        val query = if (queryIndex >= 0) parseQuery(main.substring(queryIndex + 1)) else emptyMap()
        val at = authority.lastIndexOf('@')
        val userInfo = if (at >= 0) decodeComponent(authority.substring(0, at)) else ""
        val hostPort = if (at >= 0) authority.substring(at + 1) else authority
        val split = splitHostPort(hostPort) ?: return null
        return LinkParts(userInfo, split.first, split.second, name, query)
    }

    private fun splitHostPort(raw: String): Pair<String, Int>? {
        if (raw.startsWith("[")) {
            val close = raw.indexOf(']')
            if (close < 0) return null
            val host = raw.substring(1, close)
            val port = raw.substring(close + 1).removePrefix(":").toIntOrNull() ?: return null
            return host to port
        }
        val index = raw.lastIndexOf(':')
        if (index <= 0) return null
        val port = raw.substring(index + 1).toIntOrNull() ?: return null
        return raw.substring(0, index) to port
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        query.split('&').forEach { part ->
            val index = part.indexOf('=')
            val key = if (index >= 0) part.substring(0, index) else part
            val value = if (index >= 0) part.substring(index + 1) else ""
            result[decodeComponent(key).lowercase()] = decodeComponent(value)
        }
        return result
    }

    private fun decodeBase64Text(raw: String): String? {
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
}
