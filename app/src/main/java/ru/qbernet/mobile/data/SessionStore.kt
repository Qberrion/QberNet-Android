package ru.qbernet.mobile.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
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
        splitMode = runCatching {
            SplitMode.valueOf(prefs.getString(KEY_SPLIT_MODE, SplitMode.Off.name).orEmpty())
        }.getOrDefault(SplitMode.Off),
        splitApps = prefs.getStringSet(KEY_SPLIT_APPS, emptySet())
            ?.toSet()
            .orEmpty(),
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
            .apply()
    }

    private companion object {
        const val KEY_SERVER_URL = "server_url"
        const val KEY_EMAIL = "email"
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
    }
}
