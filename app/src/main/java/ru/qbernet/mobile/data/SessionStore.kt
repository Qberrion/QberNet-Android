package ru.qbernet.mobile.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class SessionStore(private val context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "qbernet_session",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        context.getSharedPreferences("qbernet_session_plain", Context.MODE_PRIVATE)
    }

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        set(value) = prefs.edit().putString(KEY_SERVER_URL, value.trim().trimEnd('/')).apply()

    var email: String
        get() = prefs.getString(KEY_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMAIL, value).apply()

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USER_NAME, value).apply()

    var referralCode: String
        get() = prefs.getString(KEY_REFERRAL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_REFERRAL, value).apply()

    val accessToken: String?
        get() = prefs.getString(KEY_ACCESS, null)

    val refreshToken: String?
        get() = prefs.getString(KEY_REFRESH, null)

    val hasSession: Boolean
        get() = !accessToken.isNullOrBlank()

    fun saveTokens(accessToken: String, refreshToken: String?) {
        prefs.edit()
            .putString(KEY_ACCESS, accessToken)
            .putString(KEY_REFRESH, refreshToken)
            .apply()
    }

    fun clearAuth() {
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_EMAIL)
            .remove(KEY_USER_NAME)
            .remove(KEY_REFERRAL)
            .remove(KEY_SELECTED_SERVER)
            .apply()
    }

    val hwid: String
        get() {
            val stored = prefs.getString(KEY_HWID, null)
            if (!stored.isNullOrBlank()) return stored
            val androidId = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ANDROID_ID,
                )
            }.getOrNull()
            val source = if (androidId.isNullOrBlank()) {
                UUID.randomUUID().toString()
            } else {
                "qbernet:$androidId"
            }
            val generated = UUID.nameUUIDFromBytes(source.toByteArray()).toString()
            prefs.edit().putString(KEY_HWID, generated).apply()
            return generated
        }

    var selectedServerId: String?
        get() = prefs.getString(KEY_SELECTED_SERVER, null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_SELECTED_SERVER)
                else putString(KEY_SELECTED_SERVER, value)
            }.apply()
        }

    fun loadSettings(): AppSettings = AppSettings(
        serverUrl = serverUrl,
        dns = prefs.getString(KEY_DNS, "") ?: "",
        mtu = prefs.getInt(KEY_MTU, 9000),
        ipv6 = prefs.getBoolean(KEY_IPV6, true),
        allowLan = prefs.getBoolean(KEY_ALLOW_LAN, false),
        autoConnect = prefs.getBoolean(KEY_AUTO_CONNECT, false),
        selectedServerId = selectedServerId,
        splitMode = enumValue(prefs.getString(KEY_SPLIT_MODE, null), SplitMode.Off),
        splitApps = prefs.getStringSet(KEY_SPLIT_APPS, emptySet())?.toSet().orEmpty(),
        pingMethod = enumValue(prefs.getString(KEY_PING_METHOD, null), PingMethod.Icmp),
        pingOnLaunch = prefs.getBoolean(KEY_PING_ON_LAUNCH, true),
        tunStack = enumValue(prefs.getString(KEY_TUN_STACK, null), TunStack.Mixed),
        strictRoute = prefs.getBoolean(KEY_STRICT_ROUTE, true),
        dnsLeakProtection = prefs.getBoolean(KEY_DNS_LEAK, true),
        bypassDomains = prefs.getString(KEY_BYPASS_DOMAINS, "") ?: "",
        bypassIps = prefs.getString(KEY_BYPASS_IPS, "") ?: "",
        routingPreset = enumValue(prefs.getString(KEY_ROUTING_PRESET, null), RoutingPreset.Global),
        settingsLevel = enumValue(
            prefs.getString(KEY_SETTINGS_LEVEL, null),
            SettingsLevel.Novice,
        ),
        notifications = prefs.getBoolean(KEY_NOTIFICATIONS, true),
        logLevel = enumValue(prefs.getString(KEY_LOG_LEVEL, null), LogLevel.Info),
        mux = prefs.getBoolean(KEY_MUX, false),
        muxProtocol = prefs.getString(KEY_MUX_PROTOCOL, "smux") ?: "smux",
        muxMaxStreams = prefs.getInt(KEY_MUX_STREAMS, 8).coerceIn(1, 256),
        muxPadding = prefs.getBoolean(KEY_MUX_PADDING, false),
        fragment = prefs.getBoolean(KEY_FRAGMENT, false),
        fragmentFallbackDelay = prefs.getString(KEY_FRAGMENT_DELAY, "500ms") ?: "500ms",
        warpChain = prefs.getBoolean(KEY_WARP_CHAIN, false),
        language = enumValue(prefs.getString(KEY_LANGUAGE, null), AppLanguage.Ru),
    )

    fun saveSettings(settings: AppSettings) {
        serverUrl = settings.serverUrl
        selectedServerId = settings.selectedServerId
        prefs.edit()
            .putString(KEY_DNS, settings.dns)
            .putInt(KEY_MTU, settings.mtu.coerceIn(1200, 9000))
            .putBoolean(KEY_IPV6, settings.ipv6)
            .putBoolean(KEY_ALLOW_LAN, settings.allowLan)
            .putBoolean(KEY_AUTO_CONNECT, settings.autoConnect)
            .putString(KEY_SPLIT_MODE, settings.splitMode.name)
            .putStringSet(KEY_SPLIT_APPS, settings.splitApps.toSet())
            .putString(KEY_PING_METHOD, settings.pingMethod.name)
            .putBoolean(KEY_PING_ON_LAUNCH, settings.pingOnLaunch)
            .putString(KEY_TUN_STACK, settings.tunStack.name)
            .putBoolean(KEY_STRICT_ROUTE, settings.strictRoute)
            .putBoolean(KEY_DNS_LEAK, settings.dnsLeakProtection)
            .putString(KEY_BYPASS_DOMAINS, settings.bypassDomains)
            .putString(KEY_BYPASS_IPS, settings.bypassIps)
            .putString(KEY_ROUTING_PRESET, settings.routingPreset.name)
            .putString(KEY_SETTINGS_LEVEL, settings.settingsLevel.name)
            .putBoolean(KEY_NOTIFICATIONS, settings.notifications)
            .putString(KEY_LOG_LEVEL, settings.logLevel.name)
            .putBoolean(KEY_MUX, settings.mux)
            .putString(KEY_MUX_PROTOCOL, settings.muxProtocol)
            .putInt(KEY_MUX_STREAMS, settings.muxMaxStreams.coerceIn(1, 256))
            .putBoolean(KEY_MUX_PADDING, settings.muxPadding)
            .putBoolean(KEY_FRAGMENT, settings.fragment)
            .putString(KEY_FRAGMENT_DELAY, settings.fragmentFallbackDelay)
            .putBoolean(KEY_WARP_CHAIN, settings.warpChain)
            .putString(KEY_LANGUAGE, settings.language.name)
            .apply()
    }

    fun loadFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet().orEmpty()

    fun saveFavorites(values: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, values.toSet()).apply()
    }

    fun loadRecentServers(): List<String> =
        prefs.getString(KEY_RECENT_SERVERS, "")
            .orEmpty()
            .split('\n')
            .map(String::trim)
            .filter(String::isNotBlank)

    fun saveRecentServers(values: List<String>) {
        prefs.edit()
            .putString(KEY_RECENT_SERVERS, values.distinct().take(12).joinToString("\n"))
            .apply()
    }

    fun loadSessions(): List<ConnectionSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(
                        ConnectionSession(
                            id = item.optString("id"),
                            startedAt = item.optLong("started_at"),
                            endedAt = item.optLong("ended_at").takeIf { it > 0 },
                            serverName = item.optString("server"),
                            protocol = item.optString("protocol"),
                            rxBytes = item.optLong("rx_bytes"),
                            txBytes = item.optLong("tx_bytes"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSessions(values: List<ConnectionSession>) {
        val array = JSONArray()
        values.take(30).forEach { session ->
            array.put(
                JSONObject()
                    .put("id", session.id)
                    .put("started_at", session.startedAt)
                    .put("ended_at", session.endedAt ?: 0L)
                    .put("server", session.serverName)
                    .put("protocol", session.protocol)
                    .put("rx_bytes", session.rxBytes)
                    .put("tx_bytes", session.txBytes),
            )
        }
        prefs.edit().putString(KEY_SESSIONS, array.toString()).apply()
    }

    private inline fun <reified T : Enum<T>> enumValue(raw: String?, fallback: T): T =
        runCatching { enumValueOf<T>(raw.orEmpty()) }.getOrDefault(fallback)

    private companion object {
        const val KEY_SERVER_URL = "server_url"
        const val KEY_EMAIL = "email"
        const val KEY_USER_NAME = "user_name"
        const val KEY_REFERRAL = "referral_code"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_HWID = "hwid"
        const val KEY_SELECTED_SERVER = "selected_server"
        const val KEY_DNS = "dns"
        const val KEY_MTU = "mtu"
        const val KEY_IPV6 = "ipv6"
        const val KEY_ALLOW_LAN = "allow_lan"
        const val KEY_AUTO_CONNECT = "auto_connect"
        const val KEY_SPLIT_MODE = "split_mode"
        const val KEY_SPLIT_APPS = "split_apps"
        const val KEY_PING_METHOD = "ping_method"
        const val KEY_PING_ON_LAUNCH = "ping_on_launch"
        const val KEY_TUN_STACK = "tun_stack"
        const val KEY_STRICT_ROUTE = "strict_route"
        const val KEY_DNS_LEAK = "dns_leak"
        const val KEY_BYPASS_DOMAINS = "bypass_domains"
        const val KEY_BYPASS_IPS = "bypass_ips"
        const val KEY_ROUTING_PRESET = "routing_preset"
        const val KEY_SETTINGS_LEVEL = "settings_level"
        const val KEY_NOTIFICATIONS = "notifications"
        const val KEY_LOG_LEVEL = "log_level"
        const val KEY_FAVORITES = "favorites"
        const val KEY_RECENT_SERVERS = "recent_servers"
        const val KEY_SESSIONS = "sessions"
        const val KEY_MUX = "mux"
        const val KEY_MUX_PROTOCOL = "mux_protocol"
        const val KEY_MUX_STREAMS = "mux_streams"
        const val KEY_MUX_PADDING = "mux_padding"
        const val KEY_FRAGMENT = "fragment"
        const val KEY_FRAGMENT_DELAY = "fragment_delay"
        const val KEY_WARP_CHAIN = "warp_chain"
        const val KEY_LANGUAGE = "language"
    }
}
