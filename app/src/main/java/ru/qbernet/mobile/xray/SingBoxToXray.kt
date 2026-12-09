package ru.qbernet.mobile.xray

import org.json.JSONArray
import org.json.JSONObject
import ru.qbernet.mobile.data.AppSettings

/**
 * Converts a sing-box outbound (as served by the QberNet cabinet) into an Xray
 * outbound. Hysteria2/TUIC/WireGuard are intentionally not converted: they are
 * handled by the bundled sing-box core.
 */
object SingBoxToXray {

    fun convert(source: JSONObject, settings: AppSettings): JSONObject? {
        val type = source.optString("type").lowercase()
        val outbound = JSONObject().put("tag", "proxy")
        when (type) {
            "vless" -> {
                val vnext = source.optJSONObject("settings")?.optJSONArray("vnext")
                    ?.optJSONObject(0)
                val user = vnext?.optJSONArray("users")?.optJSONObject(0)
                val address = source.optString("server").ifBlank {
                    vnext?.optString("address").orEmpty()
                }
                val port = source.optInt("server_port").takeIf { it > 0 }
                    ?: vnext?.optInt("port") ?: 0
                val id = source.optString("uuid").ifBlank {
                    user?.optString("id").orEmpty()
                }
                if (address.isBlank() || port <= 0 || id.isBlank()) return null
                val flow = source.optString("flow").ifBlank {
                    user?.optString("flow").orEmpty()
                }
                outbound.put("protocol", "vless")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "vnext",
                        JSONArray().put(
                            JSONObject()
                                .put("address", address)
                                .put("port", port)
                                .put(
                                    "users",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("id", id)
                                            .put("encryption", "none")
                                            .put("flow", flow),
                                    ),
                                ),
                        ),
                    ),
                )
            }
            "vmess" -> {
                val vnext = source.optJSONObject("settings")?.optJSONArray("vnext")
                    ?.optJSONObject(0)
                val user = vnext?.optJSONArray("users")?.optJSONObject(0)
                val address = source.optString("server").ifBlank {
                    vnext?.optString("address").orEmpty()
                }
                val port = source.optInt("server_port").takeIf { it > 0 }
                    ?: vnext?.optInt("port") ?: 0
                val id = source.optString("uuid").ifBlank {
                    user?.optString("id").orEmpty()
                }
                if (address.isBlank() || port <= 0 || id.isBlank()) return null
                outbound.put("protocol", "vmess")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "vnext",
                        JSONArray().put(
                            JSONObject()
                                .put("address", address)
                                .put("port", port)
                                .put(
                                    "users",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("id", id)
                                            .put(
                                                "alterId",
                                                source.optInt("alter_id").takeIf { it > 0 }
                                                    ?: user?.optInt("alter_id") ?: 0,
                                            )
                                            .put(
                                                "security",
                                                source.optString("security").ifBlank {
                                                    user?.optString("security")
                                                        .orEmpty()
                                                }.ifBlank { "auto" },
                                            ),
                                    ),
                                ),
                        ),
                    ),
                )
            }
            "trojan" -> {
                val server = source.optJSONObject("settings")?.optJSONArray("servers")
                    ?.optJSONObject(0)
                val address = source.optString("server").ifBlank {
                    server?.optString("address").orEmpty()
                }
                val port = source.optInt("server_port").takeIf { it > 0 }
                    ?: server?.optInt("port") ?: 0
                val password = source.optString("password").ifBlank {
                    server?.optString("password").orEmpty()
                }
                if (address.isBlank() || port <= 0) return null
                outbound.put("protocol", "trojan")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject()
                                .put("address", address)
                                .put("port", port)
                                .put("password", password),
                        ),
                    ),
                )
            }
            "shadowsocks" -> {
                val server = source.optJSONObject("settings")?.optJSONArray("servers")
                    ?.optJSONObject(0)
                val address = source.optString("server").ifBlank {
                    server?.optString("address").orEmpty()
                }
                val port = source.optInt("server_port").takeIf { it > 0 }
                    ?: server?.optInt("port") ?: 0
                val method = source.optString("method").ifBlank {
                    server?.optString("method").orEmpty()
                }
                val password = source.optString("password").ifBlank {
                    server?.optString("password").orEmpty()
                }
                if (address.isBlank() || port <= 0) return null
                outbound.put("protocol", "shadowsocks")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject()
                                .put("address", address)
                                .put("port", port)
                                .put("method", method)
                                .put("password", password),
                        ),
                    ),
                )
            }
            "socks" -> {
                val server = source.optJSONObject("settings")?.optJSONArray("servers")
                    ?.optJSONObject(0)
                val address = source.optString("server").ifBlank {
                    server?.optString("address").orEmpty()
                }
                val port = source.optInt("server_port").takeIf { it > 0 }
                    ?: server?.optInt("port") ?: 0
                if (address.isBlank() || port <= 0) return null
                outbound.put("protocol", "socks")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject()
                                .put("address", address)
                                .put("port", port),
                        ),
                    ),
                )
            }
            "hysteria2" -> {
                val server = source.optString("server")
                val port = source.optInt("server_port")
                val password = source.optString("password")
                if (server.isBlank() || port <= 0) return null
                outbound.put("protocol", "hysteria")
                outbound.put(
                    "settings",
                    JSONObject()
                        .put("version", 2)
                        .put("address", server)
                        .put("port", port),
                )
                val tls = source.optJSONObject("tls")
                val tlsSettings = JSONObject()
                    .put("serverName", tls?.optString("server_name").orEmpty().ifBlank { server })
                    .put("allowInsecure", tls?.optBoolean("insecure") == true)
                val alpn = tls?.optJSONArray("alpn")
                if (alpn != null && alpn.length() > 0) tlsSettings.put("alpn", alpn)
                outbound.put(
                    "streamSettings",
                    JSONObject()
                        .put("method", "hysteria")
                        .put("network", "hysteria")
                        .put("security", "tls")
                        .put("tlsSettings", tlsSettings)
                        .put(
                            "hysteriaSettings",
                            JSONObject().put("version", 2).put("auth", password),
                        ),
                )
                return outbound
            }
            else -> return null
        }
        applyStream(outbound, source, settings)
        return outbound
    }

    private fun applyStream(outbound: JSONObject, source: JSONObject, settings: AppSettings) {
        val transport = source.optJSONObject("transport")
        val network = transport?.optString("type")?.ifBlank { "tcp" } ?: "tcp"
        val tls = source.optJSONObject("tls")
        val stream = JSONObject().put("network", network)
        val tlsEnabled = tls?.optBoolean("enabled") == true
        val reality = tls?.optJSONObject("reality")
        val realityEnabled = reality?.optBoolean("enabled") == true
        if (tlsEnabled || realityEnabled) {
            stream.put("security", if (realityEnabled) "reality" else "tls")
            val serverName = tls?.optString("server_name").orEmpty()
                .ifBlank { reality?.optString("server_name").orEmpty() }
            val fingerprint = tls?.optJSONObject("utls")?.optString("fingerprint").orEmpty()
                .ifBlank { "chrome" }
            if (realityEnabled) {
                stream.put(
                    "realitySettings",
                    JSONObject()
                        .put("serverName", serverName)
                        .put("publicKey", reality?.optString("public_key").orEmpty())
                        .put("shortId", reality?.optString("short_id").orEmpty())
                        .put("fingerprint", fingerprint)
                        .put("spiderX", "/"),
                )
            } else {
                val tlsSettings = JSONObject()
                    .put("serverName", serverName)
                    .put("allowInsecure", tls?.optBoolean("insecure") == true)
                    .put("fingerprint", fingerprint)
                val alpn = tls?.optJSONArray("alpn")
                if (alpn != null && alpn.length() > 0) {
                    tlsSettings.put("alpn", alpn)
                }
                stream.put("tlsSettings", tlsSettings)
            }
        }
        when (network) {
            "ws" -> {
                val ws = transport?.optJSONObject("ws") ?: transport
                val wsSettings = JSONObject()
                    .put("path", ws?.optString("path")?.ifBlank { "/" } ?: "/")
                val headers = ws?.optJSONObject("headers")
                if (headers != null) wsSettings.put("headers", headers)
                stream.put("wsSettings", wsSettings)
            }
            "grpc" -> {
                stream.put(
                    "grpcSettings",
                    JSONObject().put(
                        "serviceName",
                        transport?.optString("service_name").orEmpty(),
                    ),
                )
            }
            "http", "h2" -> {
                val host = transport?.optString("host").orEmpty()
                stream.put(
                    "httpSettings",
                    JSONObject()
                        .put("path", transport?.optString("path")?.ifBlank { "/" } ?: "/")
                        .put("host", JSONArray().put(host)),
                )
            }
            "httpupgrade" -> {
                stream.put(
                    "httpupgradeSettings",
                    JSONObject()
                        .put("path", transport?.optString("path")?.ifBlank { "/" } ?: "/")
                        .put("host", transport?.optString("host").orEmpty()),
                )
            }
            "xhttp", "splithttp" -> {
                stream.put("network", "xhttp")
                val settings = JSONObject()
                    .put("path", transport?.optString("path")?.ifBlank { "/" } ?: "/")
                    .put("host", transport?.optString("host").orEmpty())
                    .put("mode", transport?.optString("mode")?.ifBlank { "auto" } ?: "auto")
                transport?.optJSONObject("extra")?.let { settings.put("extra", it) }
                stream.put("xhttpSettings", settings)
            }
            "quic" -> return
        }
        outbound.put("streamSettings", stream)
    }
}
