package ru.qbernet.mobile.data

import android.content.Context
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Cloudflare WARP profile: WireGuard credentials returned by the public
 * registration API, persisted locally like the desktop client does.
 */
data class WarpProfile(
    val privateKey: String,
    val publicKey: String,
    val peerPublicKey: String,
    val addressV4: String,
    val addressV6: String,
    val endpoint: String,
    val port: Int,
    val reserved: List<Int> = listOf(0, 0, 0),
    val mtu: Int = 1280,
    val accountId: String = "",
    val token: String = "",
    val accountType: String = "free",
    val license: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("private_key", privateKey)
        .put("public_key", publicKey)
        .put("peer_public_key", peerPublicKey)
        .put("address_v4", addressV4)
        .put("address_v6", addressV6)
        .put("endpoint", endpoint)
        .put("port", port)
        .put("reserved", JSONArray(reserved))
        .put("mtu", mtu)
        .put("account_id", accountId)
        .put("token", token)
        .put("account_type", accountType)
        .put("license", license ?: "")

    companion object {
        fun fromJson(value: JSONObject): WarpProfile? {
            val privateKey = value.optString("private_key")
            val peerPublicKey = value.optString("peer_public_key")
            if (privateKey.isBlank() || peerPublicKey.isBlank()) return null
            val reservedArray = value.optJSONArray("reserved")
            val reserved = buildList {
                if (reservedArray != null) {
                    for (index in 0 until reservedArray.length()) {
                        add(reservedArray.optInt(index, 0))
                    }
                }
            }.takeIf { it.size == 3 } ?: listOf(0, 0, 0)
            return WarpProfile(
                privateKey = privateKey,
                publicKey = value.optString("public_key"),
                peerPublicKey = peerPublicKey,
                addressV4 = value.optString("address_v4", "172.16.0.2/32"),
                addressV6 = value.optString(
                    "address_v6",
                    "2606:4700:110:8a36:df92:102a:9602:fa18/128",
                ),
                endpoint = value.optString("endpoint", "162.159.192.1"),
                port = value.optInt("port", 2408),
                reserved = reserved,
                mtu = value.optInt("mtu", 1280).coerceIn(1200, 1500),
                accountId = value.optString("account_id"),
                token = value.optString("token"),
                accountType = value.optString("account_type", "free"),
                license = value.optString("license").takeIf { it.isNotBlank() },
            )
        }
    }
}

class WarpStore(context: Context) {

    private val prefs = context.getSharedPreferences("qbernet_warp", Context.MODE_PRIVATE)

    fun load(): WarpProfile? {
        val raw = prefs.getString(KEY_PROFILE, null) ?: return null
        return runCatching { WarpProfile.fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun save(profile: WarpProfile) {
        prefs.edit().putString(KEY_PROFILE, profile.toJson().toString()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_PROFILE).apply()
    }

    private companion object {
        const val KEY_PROFILE = "profile"
    }
}

/**
 * Registration and license activation against Cloudflare's public WARP API.
 */
class WarpClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun register(): WarpProfile {
        val privateKey = Curve25519.generatePrivateKey()
        val publicKey = Curve25519.publicKey(privateKey)
        val privateKeyBase64 = Base64.encodeToString(privateKey, Base64.NO_WRAP)
        val publicKeyBase64 = Base64.encodeToString(publicKey, Base64.NO_WRAP)

        val body = JSONObject()
            .put("key", publicKeyBase64)
            .put("install_id", "")
            .put("fcm_token", "")
            .put("tos", "2021-09-14T10:00:00.000+02:00")
            .put("model", "PC")
            .put("locale", "en_US")
            .toString()
        val request = Request.Builder()
            .url("$API/reg")
            .header("CF-Client-Version", CLIENT_VERSION)
            .header("User-Agent", USER_AGENT)
            .post(body.toRequestBody(jsonType))
            .build()
        val value = execute(request)
        return parseRegistration(value, privateKeyBase64, publicKeyBase64)
    }

    fun applyLicense(profile: WarpProfile, license: String): WarpProfile {
        if (profile.accountId.isBlank() || profile.token.isBlank()) {
            throw ApiException("WARP ещё не зарегистрирован")
        }
        val request = Request.Builder()
            .url("$API/reg/${profile.accountId}")
            .header("CF-Client-Version", CLIENT_VERSION)
            .header("User-Agent", USER_AGENT)
            .header("Authorization", "Bearer ${profile.token}")
            .patch(JSONObject().put("license", license.trim()).toString().toRequestBody(jsonType))
            .build()
        val value = execute(request)
        val account = value.optJSONObject("account")
        val type = account?.optString("account_type").orEmpty().ifBlank { "free" }
        return profile.copy(accountType = type, license = license.trim())
    }

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ApiException("Cloudflare WARP: HTTP ${response.code}")
            }
            return runCatching { JSONObject(text) }
                .getOrElse { throw ApiException("Cloudflare WARP вернул некорректный ответ") }
        }
    }

    private fun parseRegistration(
        value: JSONObject,
        privateKey: String,
        publicKey: String,
    ): WarpProfile {
        val config = value.optJSONObject("config")
            ?: throw ApiException("WARP: в ответе нет конфигурации")
        val interfaceValue = config.optJSONObject("interface") ?: JSONObject()
        val peers = config.optJSONArray("peers")
        val peer = peers?.optJSONObject(0)
            ?: throw ApiException("WARP: в ответе нет peer")

        val addresses = interfaceValue.optJSONObject("addresses")
        val addressV4 = withPrefix(addresses?.optString("v4").orEmpty(), 32)
        val addressV6 = withPrefix(
            addresses?.optString("v6").orEmpty().ifBlank {
                "2606:4700:110:8a36:df92:102a:9602:fa18"
            },
            128,
        )

        val endpointValue = peer.optJSONObject("endpoint")
        val rawHost = endpointValue?.optString("host").orEmpty().ifBlank {
            "engage.cloudflareclient.com:2408"
        }
        val endpointPort = endpointValue?.optInt("port", 2408) ?: 2408
        val (endpoint, port) = splitEndpoint(rawHost, endpointPort)

        val peerPublicKey = peer.optString("public_key")
            .ifBlank { throw ApiException("WARP: нет публичного ключа peer") }

        val reserved = decodeReserved(config.optString("client_id"))
        val account = value.optJSONObject("account")

        return WarpProfile(
            privateKey = privateKey,
            publicKey = publicKey,
            peerPublicKey = peerPublicKey,
            addressV4 = addressV4,
            addressV6 = addressV6,
            endpoint = endpoint,
            port = port,
            reserved = reserved,
            mtu = 1280,
            accountId = value.optString("id"),
            token = value.optString("token"),
            accountType = account?.optString("account_type").orEmpty().ifBlank { "free" },
            license = account?.optString("license")?.takeIf { it.isNotBlank() },
        )
    }

    private fun decodeReserved(clientId: String): List<Int> {
        if (clientId.isBlank()) return listOf(0, 0, 0)
        val bytes = runCatching {
            Base64.decode(clientId, Base64.DEFAULT)
        }.getOrNull() ?: return listOf(0, 0, 0)
        if (bytes.size < 3) return listOf(0, 0, 0)
        return listOf(
            bytes[0].toInt() and 0xFF,
            bytes[1].toInt() and 0xFF,
            bytes[2].toInt() and 0xFF,
        )
    }

    private fun withPrefix(address: String, prefix: Int): String = when {
        address.isBlank() -> ""
        address.contains('/') -> address
        else -> "$address/$prefix"
    }

    private fun splitEndpoint(raw: String, fallbackPort: Int): Pair<String, Int> {
        if (raw.startsWith("[")) {
            val close = raw.indexOf(']')
            if (close > 0) {
                val host = raw.substring(1, close)
                val rest = raw.substring(close + 1).removePrefix(":")
                return host to (rest.toIntOrNull() ?: fallbackPort)
            }
        }
        val index = raw.lastIndexOf(':')
        if (index > 0) {
            val port = raw.substring(index + 1).toIntOrNull()
            if (port != null) return raw.substring(0, index) to port
        }
        return raw to fallbackPort
    }

    private companion object {
        const val API = "https://api.cloudflareclient.com/v0a2158"
        const val CLIENT_VERSION = "a-6.11-2223"
        const val USER_AGENT = "okhttp/3.12.1"
    }
}

/**
 * Builds a full sing-box config (TUN + WireGuard endpoint) for WARP.
 * When [chain] is provided, the WireGuard endpoint is dialed through that
 * proxy outbound first, mirroring the desktop "WARP через VPN-сервер" mode.
 */
object WarpConfig {

    fun build(
        profile: WarpProfile,
        settings: AppSettings,
        chain: JSONObject? = null,
        chainTag: String = "chain",
    ): String {
        val config = JSONObject()
        config.put(
            "log",
            JSONObject()
                .put("disabled", false)
                .put("level", settings.logLevel.name.lowercase())
                .put("timestamp", true),
        )

        val dnsServers = JSONArray()
        if (settings.dns.isNotBlank()) {
            dnsServers.put(
                JSONObject()
                    .put("tag", "qbernet-dns")
                    .put("address", settings.dns.trim()),
            )
        } else {
            dnsServers.put(JSONObject().put("type", "local").put("tag", "dns-local"))
        }
        config.put("dns", JSONObject().put("servers", dnsServers))

        config.put("inbounds", JSONArray().put(tunInbound(settings)))

        val outbounds = JSONArray().put(
            JSONObject().put("type", "direct").put("tag", "direct"),
        )
        if (chain != null) {
            outbounds.put(chain)
        }
        config.put("outbounds", outbounds)

        val addresses = JSONArray().put(profile.addressV4)
        if (settings.ipv6 && profile.addressV6.isNotBlank()) {
            addresses.put(profile.addressV6)
        }
        val endpoint = JSONObject()
            .put("type", "wireguard")
            .put("tag", "warp")
            .put("address", addresses)
            .put("private_key", profile.privateKey)
            .put("mtu", profile.mtu.coerceIn(1200, 1500))
            .put(
                "peers",
                JSONArray().put(
                    JSONObject()
                        .put("address", profile.endpoint)
                        .put("port", profile.port)
                        .put("public_key", profile.peerPublicKey)
                        .put(
                            "allowed_ips",
                            JSONArray().put("0.0.0.0/0").put("::/0"),
                        )
                        .put("reserved", JSONArray(profile.reserved))
                        .put("persistent_keepalive_interval", 25),
                ),
            )
        if (chain != null) {
            endpoint.put("detour", chainTag)
        }
        config.put("endpoints", JSONArray().put(endpoint))

        // Use a dedicated cache file: the default `cache.db` can be opened by
        // both the global libbox setup and the running service, and this bbolt
        // build aborts the Go runtime on a double-opened file.
        config.put(
            "experimental",
            JSONObject().put(
                "cache_file",
                JSONObject()
                    .put("enabled", true)
                    .put("path", "warp-cache.db"),
            ),
        )

        config.put(
            "route",
            JSONObject()
                .put(
                    "rules",
                    JSONArray().put(
                        JSONObject().put("ip_is_private", true).put("outbound", "direct"),
                    ),
                )
                .put("final", "warp")
                .put("auto_detect_interface", true)
                .put(
                    "default_domain_resolver",
                    if (settings.dns.isNotBlank()) "qbernet-dns" else "dns-local",
                ),
        )
        return config.toString()
    }

    private fun tunInbound(settings: AppSettings): JSONObject {
        val tun = JSONObject()
            .put("type", "tun")
            .put("tag", "tun-in")
            .put("stack", settings.tunStack.value)
            .put("auto_route", true)
            .put("strict_route", settings.strictRoute)
            .put("inet4_address", "172.19.0.1/30")
            .put("mtu", settings.mtu.coerceIn(1200, 9000))
        if (settings.ipv6) {
            tun.put("inet6_address", "fdfe:dcba:9876::1/126")
        }
        return tun
    }
}
