package ru.qbernet.mobile.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import ru.qbernet.mobile.BuildConfig
import ru.qbernet.mobile.data.AccountParser
import ru.qbernet.mobile.data.ApiClient
import ru.qbernet.mobile.data.ApiException
import ru.qbernet.mobile.data.AppEntry
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.AuthExpiredException
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.SessionStore
import ru.qbernet.mobile.data.SplitMode
import ru.qbernet.mobile.data.SubscriptionCache
import ru.qbernet.mobile.data.SubscriptionParser
import ru.qbernet.mobile.data.SubscriptionSnapshot
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.vpn.PingUtil
import ru.qbernet.mobile.vpn.VpnController
import ru.qbernet.mobile.vpn.VpnState
import ru.qbernet.mobile.vpn.VpnStatus

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val session = SessionStore(application)
    private val api = ApiClient(session)
    private val cache = SubscriptionCache(application)

    private val _state = MutableStateFlow(UiState(version = BuildConfig.VERSION_NAME))
    val state = _state.asStateFlow()

    private var settings: AppSettings = session.loadSettings()
    private var rawConfig: String? = null
    private var autoConnectAttempted = false
    private var restartJob: Job? = null

    init {
        viewModelScope.launch {
            VpnState.status.collect { status ->
                _state.update { it.copy(vpnStatus = status) }
            }
        }
        viewModelScope.launch {
            VpnState.error.collect { error ->
                _state.update { it.copy(vpnError = error) }
            }
        }
        restoreSession()
    }

    private fun restoreSession() {
        val cached = cache.load()
        rawConfig = cached?.rawConfig
        val selected = settings.selectedServerId
            ?.takeIf { id -> cached?.servers?.any { it.id == id } == true }
            ?: cached?.servers?.firstOrNull()?.id
        if (selected != settings.selectedServerId) {
            settings = settings.copy(selectedServerId = selected)
            session.saveSettings(settings)
        }
        _state.update {
            it.copy(
                booting = false,
                authed = session.hasSession,
                email = session.email,
                subscription = cached?.info,
                servers = cached?.servers.orEmpty(),
                selectedServerId = selected,
                settings = settings,
            )
        }
        if (session.hasSession) {
            viewModelScope.launch {
                syncAll(silent = cached != null)
            }
        }
    }

    fun login(serverUrl: String, email: String, password: String) {
        if (_state.value.loginBusy) return
        val normalized = ApiClient.normalizeBase(serverUrl)
        if (email.isBlank() || password.isBlank()) {
            _state.update { it.copy(loginError = "Введите email и пароль") }
            return
        }
        _state.update { it.copy(loginBusy = true, loginError = null) }
        viewModelScope.launch {
            try {
                val tokens = api.login(normalized, email, password)
                session.serverUrl = normalized
                session.email = email.trim()
                session.saveTokens(tokens.accessToken, tokens.refreshToken)
                settings = settings.copy(serverUrl = normalized)
                session.saveSettings(settings)
                _state.update {
                    it.copy(
                        authed = true,
                        email = email.trim(),
                        loginBusy = false,
                        loginError = null,
                        settings = settings,
                    )
                }
                syncAll(silent = false)
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        loginBusy = false,
                        loginError = error.message ?: "Не удалось войти",
                    )
                }
            }
        }
    }

    fun syncAll(silent: Boolean = false) {
        if (!session.hasSession) return
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(syncing = true, notice = null) }
            try {
                val payload = api.get("/cabinet/subscription")
                val info = SubscriptionParser.parseInfo(payload)
                val raw = api.fetchSubscription(info.subscriptionUrl)
                val config = JSONObject(raw)
                val servers = SubscriptionParser.parseServers(config)
                if (servers.isEmpty()) {
                    throw ApiException("В подписке нет доступных серверов")
                }
                cache.save(raw, info)
                rawConfig = raw
                val selected = settings.selectedServerId
                    ?.takeIf { id -> servers.any { it.id == id } }
                    ?: servers.first().id
                if (selected != settings.selectedServerId) {
                    settings = settings.copy(selectedServerId = selected)
                    session.saveSettings(settings)
                }
                _state.update {
                    it.copy(
                        syncing = false,
                        subscription = info,
                        servers = servers,
                        selectedServerId = selected,
                        settings = settings,
                        lastSyncAt = System.currentTimeMillis(),
                    )
                }
                refreshAccountInternal()
                pingServersInternal()
                maybeAutoConnect()
            } catch (error: AuthExpiredException) {
                logout()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        syncing = false,
                        notice = error.message ?: "Не удалось обновить подписку",
                    )
                }
            }
        }
    }

    fun refresh() {
        syncAll(silent = false)
        viewModelScope.launch { refreshAccountInternal() }
    }

    private suspend fun refreshAccountInternal() {
        if (!session.hasSession) return
        val balance = runCatching { AccountParser.parseBalance(api.get("/cabinet/balance")) }.getOrNull()
        val transactions = runCatching {
            AccountParser.parseTransactions(
                api.get("/cabinet/balance/transactions?page=1&per_page=20"),
            )
        }.getOrDefault(emptyList())
        val methods = runCatching {
            AccountParser.parsePaymentMethods(api.getArray("/cabinet/balance/payment-methods"))
        }.getOrDefault(emptyList())
        _state.update {
            it.copy(
                balance = balance ?: it.balance,
                transactions = transactions,
                paymentMethods = methods,
            )
        }
    }

    private suspend fun pingServersInternal() {
        val snapshot = _state.value.servers
        if (snapshot.isEmpty()) return
        val semaphore = Semaphore(8)
        val pings = coroutineScope {
            snapshot.map { server ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        server.id to PingUtil.icmp(server.host)
                    }
                }
            }.awaitAll().toMap()
        }
        _state.update { current ->
            current.copy(
                servers = current.servers.map { server ->
                    server.copy(pingMs = pings[server.id])
                },
            )
        }
        LogStore.add(
            "ICMP-пинг: ${pings.values.count { it != null }}/${pings.size} серверов ответили",
        )
    }

    fun pingServers() {
        viewModelScope.launch { pingServersInternal() }
    }

    fun selectServer(id: String) {
        if (_state.value.selectedServerId == id) return
        settings = settings.copy(selectedServerId = id)
        session.saveSettings(settings)
        _state.update { it.copy(selectedServerId = id, settings = settings) }
        restartVpnIfConnected()
    }

    fun prepareVpn(): Intent? = VpnController.prepare(getApplication())

    fun connectVpn() {
        val current = _state.value
        val raw = rawConfig
        val selected = current.selectedServerId
        if (raw.isNullOrBlank() || selected == null) {
            _state.update { it.copy(notice = "Сначала обновите подписку") }
            return
        }
        if (!VpnController.hasPermission(getApplication())) {
            _state.update { it.copy(notice = "Разрешите подключение VPN") }
            return
        }
        try {
            val config = SubscriptionParser.buildConfig(raw, selected, settings)
            VpnController.writeConfig(getApplication(), config)
            VpnController.start(getApplication())
        } catch (error: Exception) {
            _state.update { it.copy(notice = error.message ?: "Не удалось собрать конфигурацию") }
        }
    }

    fun disconnectVpn() {
        VpnController.stop(getApplication())
    }

    fun updateSettings(next: AppSettings) {
        val previous = settings
        settings = next.copy(
            serverUrl = ApiClient.normalizeBase(next.serverUrl),
            mtu = next.mtu.coerceIn(1200, 9000),
        )
        session.saveSettings(settings)
        _state.update { it.copy(settings = settings) }

        val connectionChanged =
            previous.mtu != settings.mtu ||
                previous.dns != settings.dns ||
                previous.ipv6 != settings.ipv6 ||
                previous.splitMode != settings.splitMode ||
                previous.splitApps != settings.splitApps
        if (connectionChanged) {
            restartVpnIfConnected()
        }
    }

    fun setSplitMode(mode: SplitMode) {
        if (settings.splitMode == mode) return
        settings = settings.copy(splitMode = mode)
        persistSplitSettings()
    }

    fun setSplitApps(packages: Set<String>) {
        val cleaned = packages
            .asSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .toSet()
        if (settings.splitApps == cleaned) return
        settings = settings.copy(splitApps = cleaned)
        persistSplitSettings()
    }

    private fun persistSplitSettings() {
        session.saveSettings(settings)
        _state.update { it.copy(settings = settings) }
        restartVpnIfConnected()
    }

    fun loadInstalledApps(force: Boolean = false) {
        if (_state.value.appsLoading) return
        if (!force && _state.value.appsLoaded) return
        _state.update { it.copy(appsLoading = true) }
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                val packageManager = context.packageManager
                runCatching {
                    val launcherIntent = android.content.Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                    val launchable = packageManager
                        .queryIntentActivities(launcherIntent, 0)
                        .mapNotNull { it.activityInfo?.packageName }
                        .toSet()
                    packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                        .asSequence()
                        .filter { it.packageName != context.packageName }
                        .map { info ->
                            AppEntry(
                                packageName = info.packageName,
                                label = packageManager.getApplicationLabel(info)
                                    .toString()
                                    .ifBlank { info.packageName },
                                system = info.packageName !in launchable,
                            )
                        }
                        .sortedWith(compareBy({ it.system }, { it.label.lowercase() }))
                        .toList()
                }.getOrElse { error ->
                    LogStore.add("Не удалось получить список приложений: ${error.message}")
                    emptyList()
                }
            }
            _state.update {
                it.copy(
                    installedApps = apps,
                    appsLoading = false,
                    appsLoaded = true,
                )
            }
        }
    }

    private fun restartVpnIfConnected() {
        val status = VpnState.status.value
        if (status != VpnStatus.Connected && status != VpnStatus.Starting) return
        restartJob?.cancel()
        restartJob = viewModelScope.launch {
            VpnController.stop(getApplication())
            delay(500)
            connectVpn()
        }
    }

    fun topUp(amountKopeks: Int) {
        viewModelScope.launch {
            try {
                val method = _state.value.paymentMethods.firstOrNull { it.id == "yookassa" }
                    ?: _state.value.paymentMethods.firstOrNull()
                    ?: throw ApiException("Нет доступных способов оплаты")
                val body = JSONObject()
                    .put("amount_kopeks", amountKopeks)
                    .put("payment_method", method.id)
                val result = api.post("/cabinet/balance/topup", body)
                val url = ApiClient.deepFindString(result, "payment_url")
                    ?: ApiClient.deepFindString(result, "invoice_url")
                    ?: throw ApiException("Сервер не вернул ссылку на оплату")
                openUrl(url)
                refreshAccountInternal()
            } catch (error: Exception) {
                _state.update { it.copy(notice = error.message ?: "Не удалось создать платёж") }
            }
        }
    }

    fun logout() {
        VpnController.stop(getApplication())
        session.clearAuth()
        cache.clear()
        rawConfig = null
        settings = settings.copy(selectedServerId = null)
        autoConnectAttempted = false
        _state.value = UiState(
            booting = false,
            authed = false,
            settings = settings,
            version = BuildConfig.VERSION_NAME,
        )
        LogStore.add("Выход из аккаунта")
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clearLoginError() {
        _state.update { it.copy(loginError = null) }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    val client = OkHttpClient()
                    val request = Request.Builder()
                        .url("https://api.github.com/repos/Qberrion/QberNet-Android/releases/latest")
                        .header("Accept", "application/vnd.github+json")
                        .build()
                    client.newCall(request).execute().use { response ->
                        response.body?.string().orEmpty()
                    }
                }
                val json = JSONObject(payload)
                val latest = json.optString("tag_name").trimStart('v')
                if (latest.isBlank()) throw ApiException("GitHub не вернул версию")
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (index in 0 until assets.length()) {
                        val asset = assets.optJSONObject(index) ?: continue
                        if (asset.optString("name").endsWith(".apk")) {
                            apkUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }
                val newer = compareVersions(latest, BuildConfig.VERSION_NAME) > 0
                _state.update {
                    it.copy(
                        notice = if (newer) {
                            "Доступна версия $latest"
                        } else {
                            "Установлена последняя версия"
                        },
                    )
                }
                if (newer && !apkUrl.isNullOrBlank()) {
                    openUrl(apkUrl)
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(notice = "Не удалось проверить обновления: ${error.message}")
                }
            }
        }
    }

    private fun compareVersions(left: String, right: String): Int {
        val a = left.split('.').mapNotNull { it.toIntOrNull() }
        val b = right.split('.').mapNotNull { it.toIntOrNull() }
        for (index in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(index) { 0 }
            val y = b.getOrElse(index) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun maybeAutoConnect() {
        if (autoConnectAttempted) return
        if (!settings.autoConnect) return
        autoConnectAttempted = true
        if (VpnState.status.value == VpnStatus.Connected) return
        if (rawConfig.isNullOrBlank() || _state.value.selectedServerId == null) return
        if (VpnController.hasPermission(getApplication())) {
            viewModelScope.launch {
                delay(500)
                connectVpn()
            }
        }
    }

    private fun openUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(intent)
        }.onFailure {
            _state.update { state -> state.copy(notice = "Не удалось открыть ссылку") }
        }
    }
}
