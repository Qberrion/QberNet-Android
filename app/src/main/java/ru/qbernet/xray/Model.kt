package ru.qbernet.xray

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class XrayProfile(
    val id: String,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val link: String,
    val outbound: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("protocol", protocol)
        .put("host", host)
        .put("port", port)
        .put("link", link)
        .put("outbound", outbound)

    companion object {
        fun fromJson(value: JSONObject): XrayProfile? {
            val id = value.optString("id").takeIf { it.isNotBlank() } ?: return null
            val outbound = value.optString("outbound")
            if (outbound.isBlank()) return null
            return XrayProfile(
                id = id,
                name = value.optString("name", "Profile"),
                protocol = value.optString("protocol", "?"),
                host = value.optString("host"),
                port = value.optInt("port", 0),
                link = value.optString("link"),
                outbound = outbound,
            )
        }
    }
}

data class XraySettings(
    val mtu: Int = 9000,
    val ipv6: Boolean = true,
    val dns: String = "https://1.1.1.1/dns-query",
    val fragment: Boolean = true,
    val fragmentDelay: String = "500ms",
    val mux: Boolean = false,
    val muxConcurrency: Int = 8,
    val routingPreset: String = "global",
    val customRouting: String = "",
    val splitMode: String = "off",
    val splitApps: Set<String> = emptySet(),
)

data class XrayAppInfo(
    val packageName: String,
    val label: String,
    val system: Boolean,
)

class XrayStore(context: Context) {

    private val prefs = runCatching {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "qbernet_xray",
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        context.getSharedPreferences("qbernet_xray_plain", Context.MODE_PRIVATE)
    }

    fun loadProfiles(): List<XrayProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let { item ->
                        XrayProfile.fromJson(item)?.let(::add)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveProfiles(profiles: List<XrayProfile>) {
        val array = JSONArray()
        profiles.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    var selectedId: String?
        get() = prefs.getString(KEY_SELECTED, null)
        set(value) = prefs.edit().putString(KEY_SELECTED, value).apply()

    fun loadSettings(): XraySettings {
        val raw = prefs.getString(KEY_SETTINGS, null)
        val value = runCatching { JSONObject(raw.orEmpty()) }.getOrNull() ?: JSONObject()
        return XraySettings(
            mtu = value.optInt("mtu", 9000).coerceIn(1280, 9000),
            ipv6 = value.optBoolean("ipv6", true),
            dns = value.optString("dns", "https://1.1.1.1/dns-query"),
            fragment = value.optBoolean("fragment", true),
            fragmentDelay = value.optString("fragment_delay", "500ms"),
            mux = value.optBoolean("mux", false),
            muxConcurrency = value.optInt("mux_concurrency", 8).coerceIn(1, 128),
            routingPreset = value.optString("routing_preset", "global"),
            customRouting = value.optString("custom_routing", ""),
            splitMode = value.optString("split_mode", "off"),
            splitApps = runCatching {
                val array = value.optJSONArray("split_apps") ?: JSONArray()
                buildSet {
                    for (index in 0 until array.length()) {
                        array.optString(index).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }.getOrDefault(emptySet()),
        )
    }

    fun saveSettings(settings: XraySettings) {
        val value = JSONObject()
            .put("mtu", settings.mtu)
            .put("ipv6", settings.ipv6)
            .put("dns", settings.dns)
            .put("fragment", settings.fragment)
            .put("fragment_delay", settings.fragmentDelay)
            .put("mux", settings.mux)
            .put("mux_concurrency", settings.muxConcurrency)
            .put("routing_preset", settings.routingPreset)
            .put("custom_routing", settings.customRouting)
            .put("split_mode", settings.splitMode)
            .put(
                "split_apps",
                JSONArray().apply { settings.splitApps.forEach { put(it) } },
            )
        prefs.edit().putString(KEY_SETTINGS, value.toString()).apply()
    }

    fun newId(): String = UUID.randomUUID().toString()

    private companion object {
        const val KEY_PROFILES = "profiles"
        const val KEY_SELECTED = "selected"
        const val KEY_SETTINGS = "settings"
    }
}
