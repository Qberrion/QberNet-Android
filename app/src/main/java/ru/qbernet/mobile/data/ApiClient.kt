package ru.qbernet.mobile.data

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ApiException(message: String, val status: Int? = null) : Exception(message)

class AuthExpiredException : Exception("Сессия истекла")

class ApiClient(private val session: SessionStore) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val subscriptionClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    suspend fun login(serverUrl: String, email: String, password: String): TokenResponse =
        withContext(Dispatchers.IO) {
            val base = normalizeBase(serverUrl)
            val body = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .toString()
            val request = Request.Builder()
                .url("$base/cabinet/auth/email/login")
                .post(body.toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ApiException(apiError(payload, response.code), response.code)
                }
                val json = JSONObject(payload)
                val access = deepFindString(json, "access_token")
                    ?: throw ApiException("Сервер не вернул access_token")
                val refresh = deepFindString(json, "refresh_token")
                val user = json.optJSONObject("user")
                val userName = user
                    ?.optString("first_name")
                    .orEmpty()
                    .ifBlank { user?.optString("username").orEmpty() }
                    .ifBlank { email.substringBefore('@') }
                LogStore.add("Вход выполнен: $email", LogLevel.Info, "api")
                TokenResponse(
                    accessToken = access,
                    refreshToken = refresh,
                    userName = userName,
                    referralCode = user?.optString("referral_code").orEmpty(),
                    balanceRubles = user?.optDouble("balance_rubles", 0.0) ?: 0.0,
                    balanceKopeks = user?.optLong("balance_kopeks", 0L) ?: 0L,
                )
            }
        }

    suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        val payload = executeWithAuth("GET", path, null)
        JSONObject(payload)
    }

    suspend fun getArray(path: String): JSONArray = withContext(Dispatchers.IO) {
        val payload = executeWithAuth("GET", path, null)
        JSONArray(payload)
    }

    suspend fun post(path: String, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val payload = executeWithAuth("POST", path, body.toString())
            JSONObject(payload)
        }

    suspend fun fetchSubscription(url: String, model: String = Build.MODEL): String =
        fetchSubscription(url, "SFA/1.10.0", model, log = true)

    /**
     * The cabinet renders xHTTP nodes only for link-based clients. Sing-box JSON
     * (SFA user agent) has no xHTTP transport, so those hosts are missing there.
     */
    suspend fun fetchLinkSubscription(url: String, model: String = Build.MODEL): String =
        fetchSubscription(url, "Happ/1.0", model, log = false)

    private suspend fun fetchSubscription(
        url: String,
        userAgent: String,
        model: String,
        log: Boolean,
    ): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", userAgent)
                .header("x-hwid", session.hwid)
                .header("x-device-os", "android")
                .header("x-ver-os", Build.VERSION.RELEASE)
                .header("x-device-model", model.ifBlank { "QberNet" })
                .build()
            subscriptionClient.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ApiException(
                        "Не удалось получить подписку: HTTP ${response.code}",
                        response.code,
                    )
                }
                if (payload.isBlank()) {
                    throw ApiException("Пустой ответ подписки")
                }
                if (log) LogStore.add("Подписка получена (${payload.length} байт)")
                payload
            }
        }

    private fun executeWithAuth(method: String, path: String, body: String?): String {
        var lastStatus: Int? = null
        repeat(2) { attempt ->
            val token = session.accessToken ?: throw AuthExpiredException()
            val request = Request.Builder()
                .url("${session.serverUrl.trimEnd('/')}${path}")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .apply {
                    when (method) {
                        "GET" -> get()
                        "POST" -> post((body ?: "{}").toRequestBody(jsonMediaType))
                    }
                }
                .build()
            client.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return payload
                }
                lastStatus = response.code
                if (response.code == 401 && attempt == 0) {
                    refreshTokens()
                } else {
                    throw ApiException(apiError(payload, response.code), response.code)
                }
            }
        }
        throw ApiException("HTTP ${lastStatus ?: 0}", lastStatus)
    }

    private fun refreshTokens() {
        val refresh = session.refreshToken ?: throw AuthExpiredException()
        val body = JSONObject().put("refresh_token", refresh).toString()
        val request = Request.Builder()
            .url("${session.serverUrl.trimEnd('/')}/cabinet/auth/refresh")
            .post(body.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                session.clearAuth()
                throw AuthExpiredException()
            }
            val json = JSONObject(payload)
            val access = deepFindString(json, "access_token")
                ?: run {
                    session.clearAuth()
                    throw AuthExpiredException()
                }
            session.saveTokens(access, deepFindString(json, "refresh_token") ?: refresh)
            LogStore.add("Токен обновлён")
        }
    }

    private fun apiError(payload: String, status: Int): String {
        val detail = runCatching {
            val json = JSONObject(payload)
            when (val value = json.opt("detail")) {
                is String -> value
                is JSONArray -> {
                    val first = value.optJSONObject(0)
                    first?.optString("msg")?.takeIf { it.isNotBlank() }
                        ?: value.toString()
                }
                null -> null
                else -> value.toString()
            }
        }.getOrNull()
        return detail?.takeIf { it.isNotBlank() } ?: "Ошибка сервера (HTTP $status)"
    }

    companion object {
        fun normalizeBase(value: String): String {
            var url = value.trim()
            if (url.isEmpty()) url = DEFAULT_SERVER_URL
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://$url"
            }
            return url.trimEnd('/')
        }

        fun deepFindString(node: Any?, key: String): String? {
            when (node) {
                is JSONObject -> {
                    val direct = node.opt(key)
                    if (direct is String && direct.isNotBlank()) return direct
                    val names = node.keys()
                    while (names.hasNext()) {
                        val found = deepFindString(node.opt(names.next()), key)
                        if (found != null) return found
                    }
                }
                is JSONArray -> {
                    for (index in 0 until node.length()) {
                        val found = deepFindString(node.opt(index), key)
                        if (found != null) return found
                    }
                }
            }
            return null
        }

        fun deepFindObject(node: Any?, key: String): JSONObject? {
            when (node) {
                is JSONObject -> {
                    val direct = node.optJSONObject(key)
                    if (direct != null) return direct
                    val names = node.keys()
                    while (names.hasNext()) {
                        val found = deepFindObject(node.opt(names.next()), key)
                        if (found != null) return found
                    }
                }
                is JSONArray -> {
                    for (index in 0 until node.length()) {
                        val found = deepFindObject(node.opt(index), key)
                        if (found != null) return found
                    }
                }
            }
            return null
        }

        fun deepFindDouble(node: Any?, key: String): Double? {
            when (node) {
                is JSONObject -> {
                    if (node.has(key)) return node.optDouble(key, Double.NaN).takeUnless { it.isNaN() }
                    val names = node.keys()
                    while (names.hasNext()) {
                        val found = deepFindDouble(node.opt(names.next()), key)
                        if (found != null) return found
                    }
                }
                is JSONArray -> {
                    for (index in 0 until node.length()) {
                        val found = deepFindDouble(node.opt(index), key)
                        if (found != null) return found
                    }
                }
            }
            return null
        }

        fun deepFindInt(node: Any?, key: String): Int? =
            deepFindDouble(node, key)?.toInt()
    }
}
