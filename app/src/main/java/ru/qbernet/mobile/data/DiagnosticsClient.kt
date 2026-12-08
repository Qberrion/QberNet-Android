package ru.qbernet.mobile.data

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class DiagnosticsClient(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun collect(): DiagnosticsInfo = withContext(Dispatchers.IO) {
        val ip = fetchIpInfo()
        val ipv6 = fetchIpv6()
        ip.copy(
            ipv6 = ipv6,
            systemDns = systemDns(),
            checkedAt = System.currentTimeMillis(),
        )
    }

    private fun fetchIpInfo(): DiagnosticsInfo {
        runCatching { return fetchIpWho() }
        runCatching { return fetchIpInfoIo() }
        throw ApiException("Не удалось получить сведения о публичном IP")
    }

    private fun fetchIpWho(): DiagnosticsInfo {
        val json = getJson("https://ipwho.is/")
        if (!json.optBoolean("success", true)) {
            throw ApiException(json.optString("message", "ipwho.is недоступен"))
        }
        val connection = json.optJSONObject("connection")
        return DiagnosticsInfo(
            ip = json.optString("ip").takeIf { it.isNotBlank() },
            country = json.optString("country").takeIf { it.isNotBlank() },
            countryCode = json.optString("country_code").takeIf { it.isNotBlank() },
            city = json.optString("city").takeIf { it.isNotBlank() },
            provider = connection?.optString("isp")
                ?.takeIf { it.isNotBlank() }
                ?: connection?.optString("org")?.takeIf { it.isNotBlank() },
        )
    }

    private fun fetchIpInfoIo(): DiagnosticsInfo {
        val json = getJson("https://ipinfo.io/json")
        return DiagnosticsInfo(
            ip = json.optString("ip").takeIf { it.isNotBlank() },
            country = json.optString("country").takeIf { it.isNotBlank() },
            countryCode = json.optString("country").takeIf { it.isNotBlank() },
            city = json.optString("city").takeIf { it.isNotBlank() },
            provider = json.optString("org").takeIf { it.isNotBlank() },
        )
    }

    private fun fetchIpv6(): String? = runCatching {
        val json = getJson("https://api6.ipify.org?format=json")
        json.optString("ip").takeIf { it.contains(':') }
    }.getOrNull()

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "QberNet-Android")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ApiException("HTTP ${response.code}")
            }
            return JSONObject(body)
        }
    }

    fun systemDns(): List<DnsEntry> {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        val result = mutableListOf<DnsEntry>()
        runCatching {
            manager.allNetworks.forEach { network ->
                val properties = manager.getLinkProperties(network) ?: return@forEach
                val servers = properties.dnsServers.mapNotNull { address ->
                    address.hostAddress?.substringBefore('%')?.takeIf { it.isNotBlank() }
                }
                if (servers.isNotEmpty()) {
                    result.add(
                        DnsEntry(
                            interfaceName = properties.interfaceName?.ifBlank { "?" } ?: "?",
                            servers = servers.distinct(),
                        ),
                    )
                }
            }
        }
        return result.distinctBy { it.interfaceName to it.servers }
    }
}
