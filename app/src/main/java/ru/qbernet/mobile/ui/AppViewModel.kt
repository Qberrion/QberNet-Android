package ru.qbernet.mobile.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import ru.qbernet.mobile.BuildConfig
import ru.qbernet.mobile.byedpi.ByeDpiChecks
import ru.qbernet.mobile.byedpi.ByeDpiEngine
import ru.qbernet.mobile.byedpi.ByeDpiPresets
import ru.qbernet.mobile.data.AccountParser
import ru.qbernet.mobile.data.ApiClient
import ru.qbernet.mobile.data.ApiException
import ru.qbernet.mobile.data.AppEntry
import ru.qbernet.mobile.data.AppSettings
import ru.qbernet.mobile.data.AuthExpiredException
import ru.qbernet.mobile.data.ByeDpiCheck
import ru.qbernet.mobile.data.ConnectionSession
import ru.qbernet.mobile.data.DiagnosticsClient
import ru.qbernet.mobile.data.ImportParser
import ru.qbernet.mobile.data.ImportedProfile
import ru.qbernet.mobile.data.LogLevel
import ru.qbernet.mobile.data.LogStore
import ru.qbernet.mobile.data.NetworkStats
import ru.qbernet.mobile.data.PingMethod
import ru.qbernet.mobile.data.PingSummary
import ru.qbernet.mobile.data.SUBSCRIPTION_BEDOLAGA
import ru.qbernet.mobile.data.ServerInfo
import ru.qbernet.mobile.data.SessionStore
import ru.qbernet.mobile.data.SplitMode
import ru.qbernet.mobile.data.SubscriptionCache
import ru.qbernet.mobile.data.SubscriptionParser
import ru.qbernet.mobile.data.SubscriptionSource
import ru.qbernet.mobile.data.SubscriptionSourceInfo
import ru.qbernet.mobile.data.SubscriptionStore
import ru.qbernet.mobile.data.TunnelKind
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.data.WarpClient
import ru.qbernet.mobile.data.WarpProfile
import ru.qbernet.mobile.data.WarpStore
import ru.qbernet.mobile.data.WarpUi
import ru.qbernet.mobile.i18n.Translator
import ru.qbernet.mobile.vpn.PingUtil
import ru.qbernet.mobile.vpn.VpnController
import ru.qbernet.mobile.vpn.VpnEngine
import ru.qbernet.mobile.vpn.VpnState
import ru.qbernet.mobile.vpn.VpnStatus
import ru.qbernet.mobile.xray.SingBoxToXray
import ru.qbernet.mobile.xray.XrayConfigBuilder
import ru.qbernet.mobile.xray.XrayEngine
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.UUID
import java.util.concurrent.TimeUnit

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val session = SessionStore(application)
    private val api = ApiClient(session)
    private val cache = SubscriptionCache(application)
    private val subscriptions = SubscriptionStore(application)
    private val diagnosticsClient = DiagnosticsClient(application)
    private val warpStore = WarpStore(application)
    private val warpClient = WarpClient()

    private val xrayErrorLogPath: String
        get() = File(getApplication<Application>().filesDir, "xray-error.log").absolutePath

    private fun resetXrayErrorLog() {
        runCatching { File(xrayErrorLogPath).delete() }
    }

    private val _state = MutableStateFlow(UiState(version = BuildConfig.VERSION_NAME))
    val state = _state.asStateFlow()

    private var settings: AppSettings = session.loadSettings()
    private var rawConfig: String? = null
    private var warpProfile: WarpProfile? = null
    private var autoConnectAttempted = false
    private var restartJob: Job? = null
    private var networkJob: Job? = null
    private var transactionsBusy = false

    private var activeSessionId: String? = null
    private var activeSessionStartedAt: Long = 0L
    private var activeSessionServer: String = ""
    private var activeSessionProtocol: String = ""
    private var activeSessionBaseRx: Long = 0L
    private var activeSessionBaseTx: Long = 0L

    init {
        Translator.language = settings.language
        viewModelScope.launch {
            VpnState.status.collect { status ->
                handleVpnStatus(status)
            }
        }
        viewModelScope.launch {
            VpnState.error.collect { error ->
                _state.update { it.copy(vpnError = error) }
            }
        }
        restoreSession()
        warpProfile = warpStore.load()
        _state.update { it.copy(warp = warpUi(warpProfile)) }
        if (warpProfile == null && session.hasSession) {
            bootstrapWarp()
        }
        if (settings.autoUpdate) {
            checkForUpdates(silent = true)
        }
    }

    private fun warpUi(profile: WarpProfile?, busy: Boolean = false): WarpUi =
        if (profile == null) {
            WarpUi(busy = busy)
        } else {
            WarpUi(
                registered = true,
                accountType = profile.accountType,
                endpoint = "${profile.endpoint}:${profile.port}",
                address = profile.addressV4,
                busy = busy,
            )
        }

    private fun bootstrapWarp() {
        viewModelScope.launch {
            val profile = withContext(Dispatchers.IO) {
                runCatching { warpClient.register() }.getOrNull()
            } ?: return@launch
            warpStore.save(profile)
            warpProfile = profile
            _state.update { it.copy(warp = warpUi(profile, it.warp.busy)) }
            LogStore.add("WARP зарегистрирован автоматически", LogLevel.Info, "warp")
        }
    }

    fun registerWarp() {
        if (_state.value.warp.busy) return
        _state.update { it.copy(warp = it.warp.copy(busy = true)) }
        viewModelScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) { warpClient.register() }
                warpStore.save(profile)
                warpProfile = profile
                _state.update {
                    it.copy(warp = warpUi(profile), notice = "WARP зарегистрирован")
                }
                LogStore.add("WARP зарегистрирован", LogLevel.Info, "warp")
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        warp = it.warp.copy(busy = false),
                        notice = warpError(error),
                    )
                }
            }
        }
    }

    fun applyWarpLicense(license: String) {
        val profile = warpProfile
        if (_state.value.warp.busy || license.isBlank()) return
        if (profile == null) {
            _state.update { it.copy(notice = "Сначала зарегистрируйте WARP") }
            return
        }
        _state.update { it.copy(warp = it.warp.copy(busy = true)) }
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    warpClient.applyLicense(profile, license)
                }
                warpStore.save(updated)
                warpProfile = updated
                _state.update {
                    it.copy(
                        warp = warpUi(updated),
                        notice = "WARP+: ${updated.accountType}",
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        warp = it.warp.copy(busy = false),
                        notice = error.message ?: "Не удалось активировать WARP+",
                    )
                }
            }
        }
    }

    fun setWarpChain(enabled: Boolean) {
        if (settings.warpChain == enabled) return
        settings = settings.copy(warpChain = enabled)
        session.saveSettings(settings)
        _state.update { it.copy(settings = settings) }
    }

    fun connectWarp() {
        restartJob?.cancel()
        val profile = warpProfile
        if (profile == null) {
            _state.update { it.copy(notice = "Сначала зарегистрируйте WARP") }
            return
        }
        if (!VpnController.hasPermission(getApplication())) {
            _state.update { it.copy(notice = "Разрешите подключение VPN") }
            return
        }
        viewModelScope.launch {
            val resolvedEndpoint = withContext(Dispatchers.IO) {
                runCatching {
                    java.net.InetAddress.getByName(profile.endpoint).hostAddress
                }.getOrNull()
            }
            // sing-box 1.12 fails to start a WireGuard endpoint that combines a
            // domain address with a detour, so dial the anycast IP directly.
            val effective = resolvedEndpoint
                ?.takeIf { it.isNotBlank() }
                ?.let { profile.copy(endpoint = it) }
                ?: profile
            val chain = if (settings.warpChain) {
                selectedOutbound()?.let { SingBoxToXray.convert(it, settings) }
            } else {
                null
            }
            try {
                resetXrayErrorLog()
                val config = XrayConfigBuilder.buildWarp(
                    effective,
                    settings,
                    chain,
                    xrayErrorLogPath,
                )
                startTunnel(config, TunnelKind.Warp, VpnEngine.Xray, "Cloudflare WARP")
                _state.update {
                    it.copy(
                        notice = if (chain != null) {
                            "WARP подключён через VPN-сервер"
                        } else {
                            "WARP подключён"
                        },
                    )
                }
                LogStore.add(
                    if (chain != null) "WARP подключён через VPN-сервер" else "WARP подключён",
                    LogLevel.Info,
                    "warp",
                )
            } catch (error: Exception) {
                _state.update {
                    it.copy(notice = error.message ?: "Не удалось собрать конфигурацию WARP")
                }
            }
        }
    }

    fun disconnectWarp() {
        VpnController.stop(getApplication())
    }

    fun connectByeDpi() {
        restartJob?.cancel()
        if (_state.value.byeDpi.busy) return
        val app = getApplication<Application>()
        if (!VpnController.hasPermission(app)) {
            _state.update { it.copy(notice = "Разрешите подключение VPN") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(byeDpi = it.byeDpi.copy(busy = true)) }
            try {
                val status = VpnState.status.value
                if (status == VpnStatus.Connected || status == VpnStatus.Starting) {
                    VpnController.stop(app)
                    delay(900)
                }
                val port = ByeDpiEngine.reservePort()
                val started = withContext(Dispatchers.IO) {
                    ByeDpiEngine.start(app, port, settings)
                }
                if (started.isFailure) {
                    throw started.exceptionOrNull()
                        ?: IllegalStateException("Не удалось запустить ByeDPI")
                }
                resetXrayErrorLog()
                val config = XrayConfigBuilder.buildByeDpi(
                    settings,
                    port,
                    xrayErrorLogPath,
                )
                VpnController.writeConfig(
                    app,
                    config,
                    VpnEngine.Xray,
                    "Обход DPI (ByeDPI)",
                    byeDpi = true,
                )
                _state.update {
                    it.copy(
                        tunnelKind = TunnelKind.ByeDpi,
                        byeDpi = it.byeDpi.copy(
                            busy = false,
                            checks = ByeDpiChecks.initial(),
                            testedAt = 0L,
                        ),
                        notice = "Обход DPI включён",
                    )
                }
                VpnController.start(app)
            } catch (error: Exception) {
                ByeDpiEngine.stop()
                _state.update {
                    it.copy(
                        byeDpi = it.byeDpi.copy(busy = false),
                        notice = error.message ?: "Не удалось включить обход DPI",
                    )
                }
            }
        }
    }

    fun disconnectByeDpi() {
        VpnController.stop(getApplication())
    }

    fun setByeDpiPreset(id: String) {
        if (settings.byeDpiPreset == id) return
        settings = settings.copy(byeDpiPreset = id)
        session.saveSettings(settings)
        _state.update { it.copy(settings = settings) }
        restartByeDpiIfActive()
    }

    fun setByeDpiBlockQuic(enabled: Boolean) {
        if (settings.byeDpiBlockQuic == enabled) return
        settings = settings.copy(byeDpiBlockQuic = enabled)
        session.saveSettings(settings)
        _state.update { it.copy(settings = settings) }
        restartByeDpiIfActive()
    }

    fun saveByeDpiLists(
        domains: String,
        ips: String,
        exclude: String,
        customArgs: String,
    ) {
        settings = settings.copy(
            byeDpiDomains = domains.trim(),
            byeDpiIps = ips.trim(),
            byeDpiExclude = exclude.trim(),
            byeDpiCustomArgs = customArgs.trim(),
        )
        session.saveSettings(settings)
        _state.update { it.copy(settings = settings) }
        restartByeDpiIfActive()
    }

    private fun restartByeDpiIfActive() {
        if (_state.value.tunnelKind != TunnelKind.ByeDpi) return
        val status = VpnState.status.value
        if (status == VpnStatus.Connected || status == VpnStatus.Starting) {
            connectByeDpi()
        }
    }

    fun runByeDpiDiagnostics() {
        if (!ByeDpiEngine.running) {
            _state.update { it.copy(notice = "Сначала включите обход DPI") }
            return
        }
        val port = ByeDpiEngine.port
        viewModelScope.launch {
            val direct = withContext(Dispatchers.IO) {
                runCatching {
                    java.net.Socket().use { socket ->
                        socket.connect(InetSocketAddress("1.1.1.1", 443), 5_000)
                    }
                }.isSuccess
            }
            val v4 = withContext(Dispatchers.IO) {
                socksProbe(port, "1.1.1.1", 443, ipv6 = false)
            }
            val domain = withContext(Dispatchers.IO) {
                socksProbe(port, "www.google.com", 443, ipv6 = false)
            }
            val v6 = withContext(Dispatchers.IO) {
                socksProbe(port, "2606:4700:4700::1111", 443, ipv6 = true)
            }
            val text = buildString {
                append("Диагностика: TCP ")
                append(if (direct) "OK" else "FAIL")
                append(", IPv4 код ")
                append(v4)
                append(", домен код ")
                append(domain)
                append(", IPv6 код ")
                append(v6)
            }
            LogStore.add(
                text,
                if (direct && v4 == 0 && domain == 0) LogLevel.Info else LogLevel.Warn,
                "byedpi",
            )
            _state.update { it.copy(notice = text) }
        }
    }

    private fun socksProbe(
        proxyPort: Int,
        host: String,
        targetPort: Int,
        ipv6: Boolean,
    ): Int {
        return runCatching {
            java.net.Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", proxyPort), 5_000)
                socket.soTimeout = 5_000
                val out = socket.getOutputStream()
                val input = socket.getInputStream()
                out.write(byteArrayOf(5, 1, 0))
                out.flush()
                val auth = ByteArray(2)
                if (input.read(auth) != 2 || auth[1].toInt() != 0) return@use -2
                val request = when {
                    ipv6 || host.contains(':') -> {
                        val addr = java.net.InetAddress.getByName(host).address
                        byteArrayOf(5, 1, 0, 4) + addr + byteArrayOf(
                            ((targetPort shr 8) and 0xff).toByte(),
                            (targetPort and 0xff).toByte(),
                        )
                    }
                    host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")) -> {
                        val addr = java.net.InetAddress.getByName(host).address
                        byteArrayOf(5, 1, 0, 1) + addr + byteArrayOf(
                            ((targetPort shr 8) and 0xff).toByte(),
                            (targetPort and 0xff).toByte(),
                        )
                    }
                    else -> {
                        val data = host.toByteArray()
                        byteArrayOf(5, 1, 0, 3, data.size.toByte()) + data + byteArrayOf(
                            ((targetPort shr 8) and 0xff).toByte(),
                            (targetPort and 0xff).toByte(),
                        )
                    }
                }
                out.write(request)
                out.flush()
                val reply = ByteArray(10)
                val read = input.read(reply)
                if (read >= 2) reply[1].toInt() else -1
            }
        }.getOrDefault(-1)
    }

    fun testByeDpi() {
        if (_state.value.byeDpi.testing) return
        if (!ByeDpiEngine.running) {
            _state.update { it.copy(notice = "Сначала включите обход DPI") }
            return
        }
        val port = ByeDpiEngine.port
        _state.update {
            it.copy(
                byeDpi = it.byeDpi.copy(
                    testing = true,
                    checks = ByeDpiChecks.initial(),
                    testedAt = 0L,
                ),
            )
        }
        viewModelScope.launch {
            val client = OkHttpClient.Builder()
                .proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port)))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            val checks = ByeDpiChecks.initial().toMutableList()
            ByeDpiChecks.services.forEachIndexed { index, service ->
                val result = withContext(Dispatchers.IO) {
                    checkByeDpiService(client, service.title, service.url)
                }
                checks[index] = result
                _state.update {
                    it.copy(byeDpi = it.byeDpi.copy(checks = checks.toList()))
                }
            }
            _state.update {
                it.copy(
                    byeDpi = it.byeDpi.copy(
                        testing = false,
                        testedAt = System.currentTimeMillis(),
                        checks = checks.toList(),
                    ),
                )
            }
        }
    }

    private fun checkByeDpiService(
        client: OkHttpClient,
        title: String,
        url: String,
    ): ByeDpiCheck {
        val started = System.currentTimeMillis()
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) QberNet")
                .build()
            client.newCall(request).execute().use { response ->
                val ms = (System.currentTimeMillis() - started).toInt()
                ByeDpiCheck(
                    title = title,
                    ok = response.code in 200..399,
                    ms = ms,
                    detail = "HTTP ${response.code}",
                )
            }
        } catch (error: Exception) {
            ByeDpiCheck(
                title = title,
                ok = false,
                detail = error.message ?: "ошибка",
            )
        }
    }

    private fun selectedOutbound(): org.json.JSONObject? {
        val raw = rawConfig ?: return null
        val id = _state.value.selectedServerId ?: return null
        return runCatching { SubscriptionParser.extractOutbound(raw, id) }
            .getOrNull()
            ?.also { it.put("tag", "chain") }
    }

    private fun warpError(error: Exception): String = when (error) {
        is java.io.IOException ->
            "Cloudflare недоступен. Включите VPN-сервер и повторите регистрацию WARP."
        else -> error.message ?: "Не удалось зарегистрировать WARP"
    }

    private fun handleVpnStatus(status: VpnStatus) {
        val previous = _state.value.vpnStatus
        _state.update {
            it.copy(
                vpnStatus = status,
                tunnelKind = if (status == VpnStatus.Stopped || status == VpnStatus.Error) {
                    TunnelKind.Server
                } else {
                    it.tunnelKind
                },
            )
        }
        if (status == VpnStatus.Connected && previous != VpnStatus.Connected) {
            startSession()
            startNetworkTracking()
        } else if (
            (status == VpnStatus.Stopped || status == VpnStatus.Error) &&
            (previous == VpnStatus.Connected || previous == VpnStatus.Starting)
        ) {
            stopNetworkTracking()
            finishSession()
        }
    }

    private fun restoreSession() {
        val cached = cache.load()
        val favorites = session.loadFavorites()
        val recent = session.loadRecentServers()
        val sources = ensureBedolagaSource(cached)
        val activeId = subscriptions.activeId()
            .takeIf { id -> sources.any { it.id == id } }
            ?: SUBSCRIPTION_BEDOLAGA
        val raw = when (activeId) {
            SUBSCRIPTION_BEDOLAGA -> cached?.rawConfig
                ?: subscriptions.raw(SUBSCRIPTION_BEDOLAGA)
            else -> subscriptions.raw(activeId)
        }
        rawConfig = raw
        val servers = raw?.let(::parseServers).orEmpty()
        val selected = settings.selectedServerId
            ?.takeIf { id -> servers.any { it.id == id } }
            ?: servers.firstOrNull()?.id
        if (selected != settings.selectedServerId) {
            settings = settings.copy(selectedServerId = selected)
            session.saveSettings(settings)
        }
        _state.update {
            it.copy(
                booting = false,
                authed = session.hasSession,
                email = session.email,
                userName = session.userName,
                referralCode = session.referralCode,
                subscription = cached?.info,
                servers = decorateServers(servers, favorites, recent),
                selectedServerId = selected,
                settings = settings,
                favorites = favorites,
                recentServers = recent,
                subscriptions = sources,
                activeSubscriptionId = activeId,
                sessions = session.loadSessions(),
                hwid = session.hwid,
                network = NetworkStats(),
            )
        }
        if (session.hasSession) {
            viewModelScope.launch {
                syncAll(silent = cached != null)
            }
        }
    }

    private fun ensureBedolagaSource(
        cached: ru.qbernet.mobile.data.SubscriptionSnapshot?,
    ): List<SubscriptionSourceInfo> {
        val existing = subscriptions.list().toMutableList()
        if (existing.none { it.id == SUBSCRIPTION_BEDOLAGA }) {
            val info = cached?.info
            val source = SubscriptionSourceInfo(
                id = SUBSCRIPTION_BEDOLAGA,
                name = "QberNet",
                source = SubscriptionSource.Bedolaga,
                url = info?.subscriptionUrl,
                format = "sing-box",
                serverCount = cached?.servers?.size ?: 0,
                updatedAt = System.currentTimeMillis(),
            )
            subscriptions.upsert(source)
            cached?.rawConfig?.let { subscriptions.saveRaw(SUBSCRIPTION_BEDOLAGA, it) }
            existing.add(source)
        }
        if (subscriptions.raw(SUBSCRIPTION_BEDOLAGA).isNullOrBlank()) {
            cached?.rawConfig?.let { subscriptions.saveRaw(SUBSCRIPTION_BEDOLAGA, it) }
        }
        return existing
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
                session.userName = tokens.userName
                session.referralCode = tokens.referralCode
                session.saveTokens(tokens.accessToken, tokens.refreshToken)
                settings = settings.copy(serverUrl = normalized)
                session.saveSettings(settings)
                _state.update {
                    it.copy(
                        authed = true,
                        email = email.trim(),
                        userName = tokens.userName,
                        referralCode = tokens.referralCode,
                        balance = ru.qbernet.mobile.data.BalanceInfo(
                            rubles = tokens.balanceRubles,
                            kopeks = tokens.balanceKopeks,
                        ),
                        loginBusy = false,
                        loginError = null,
                        settings = settings,
                        hwid = session.hwid,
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
                val baseRaw = api.fetchSubscription(info.subscriptionUrl)
                val linkRaw = runCatching {
                    api.fetchLinkSubscription(info.subscriptionUrl)
                }.getOrNull()
                val xhttp = linkRaw
                    ?.let(SubscriptionParser::parseXhttpOutbounds)
                    .orEmpty()
                val raw = if (xhttp.isNotEmpty()) {
                    LogStore.add("Добавлено xHTTP-хостов: ${xhttp.size}", LogLevel.Info, "subscription")
                    SubscriptionParser.mergeXhttp(baseRaw, xhttp)
                } else {
                    baseRaw
                }
                val config = JSONObject(raw)
                val servers = SubscriptionParser.parseServers(config)
                if (servers.isEmpty()) {
                    throw ApiException("В подписке нет доступных серверов")
                }
                LogStore.add(
                    "Серверов в подписке: ${servers.size}",
                    LogLevel.Info,
                    "subscription",
                )
                cache.save(raw, info)
                subscriptions.saveRaw(SUBSCRIPTION_BEDOLAGA, raw)
                subscriptions.upsert(
                    SubscriptionSourceInfo(
                        id = SUBSCRIPTION_BEDOLAGA,
                        name = "QberNet",
                        source = SubscriptionSource.Bedolaga,
                        url = info.subscriptionUrl,
                        format = "sing-box",
                        serverCount = servers.size,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                val activeId = _state.value.activeSubscriptionId
                if (activeId == SUBSCRIPTION_BEDOLAGA) {
                    rawConfig = raw
                    val favorites = _state.value.favorites
                    val recent = _state.value.recentServers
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
                            servers = decorateServers(servers, favorites, recent),
                            selectedServerId = selected,
                            settings = settings,
                            subscriptions = subscriptions.list(),
                            lastSyncAt = System.currentTimeMillis(),
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            syncing = false,
                            subscription = info,
                            subscriptions = subscriptions.list(),
                            lastSyncAt = System.currentTimeMillis(),
                        )
                    }
                }
                refreshAccountInternal(page = 1, append = false)
                if (settings.pingOnLaunch) pingServersInternal()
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
        viewModelScope.launch { refreshAccountInternal(page = 1, append = false) }
    }

    private suspend fun refreshAccountInternal(page: Int, append: Boolean) {
        if (!session.hasSession) return
        val balance = runCatching {
            AccountParser.parseBalance(api.get("/cabinet/balance"))
        }.getOrNull()
        val txPayload = runCatching {
            api.get("/cabinet/balance/transactions?page=$page&per_page=20")
        }.getOrNull()
        val transactions = txPayload?.let(AccountParser::parseTransactions).orEmpty()
        val meta = txPayload?.let(AccountParser::parseTransactionPage)
        val methods = runCatching {
            AccountParser.parsePaymentMethods(api.getArray("/cabinet/balance/payment-methods"))
        }.getOrDefault(emptyList())
        _state.update { current ->
            val merged = if (append) {
                (current.transactions + transactions).distinctBy { it.id }
            } else {
                transactions
            }
            current.copy(
                balance = balance ?: current.balance,
                transactions = merged,
                transactionPage = meta?.page ?: page,
                transactionPages = (meta?.pages ?: 1).coerceAtLeast(1),
                transactionTotal = meta?.total ?: merged.size,
                paymentMethods = methods.ifEmpty { current.paymentMethods },
            )
        }
    }

    fun loadMoreTransactions() {
        val current = _state.value
        if (transactionsBusy || current.transactionPage >= current.transactionPages) return
        transactionsBusy = true
        viewModelScope.launch {
            try {
                refreshAccountInternal(page = current.transactionPage + 1, append = true)
            } finally {
                transactionsBusy = false
            }
        }
    }

    private suspend fun pingServersInternal() {
        val snapshot = _state.value.servers
        if (snapshot.isEmpty()) return
        _state.update {
            it.copy(
                serversPinging = true,
                pingingServerIds = snapshot.map { server -> server.id }.toSet(),
            )
        }
        val requestedMethod = settings.pingMethod
        val raw = rawConfig
        val useProxy = requestedMethod == PingMethod.Proxy && !raw.isNullOrBlank()
        val effectiveMethod = if (requestedMethod == PingMethod.Proxy && raw.isNullOrBlank()) {
            PingMethod.Tcp
        } else {
            requestedMethod
        }
        try {
            val pings: Map<String, Int?> = if (useProxy) {
                val app = getApplication<Application>()
                val semaphore = Semaphore(3)
                coroutineScope {
                    snapshot.map { server ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val value = runCatching {
                                    val source = SubscriptionParser.extractOutbound(
                                        raw!!,
                                        server.id,
                                    ) ?: return@runCatching null
                                    val outbound = SingBoxToXray.convert(source, settings)
                                        ?: return@runCatching null
                                    val single = org.json.JSONObject().put(
                                        "outbounds",
                                        org.json.JSONArray().put(outbound),
                                    )
                                    measureThroughXray(app, single.toString())
                                }.getOrNull()
                                _state.update { current ->
                                    current.copy(
                                        servers = current.servers.map { item ->
                                            if (item.id == server.id) {
                                                item.copy(pingMs = value)
                                            } else {
                                                item
                                            }
                                        },
                                        pingingServerIds = current.pingingServerIds - server.id,
                                    )
                                }
                                server.id to value
                            }
                        }
                    }.awaitAll().toMap()
                }
            } else {
                val semaphore = Semaphore(8)
                coroutineScope {
                    snapshot.map { server ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val value = pingServer(server, effectiveMethod)
                                _state.update { current ->
                                    current.copy(
                                        servers = current.servers.map { item ->
                                            if (item.id == server.id) {
                                                item.copy(pingMs = value)
                                            } else {
                                                item
                                            }
                                        },
                                        pingingServerIds = current.pingingServerIds - server.id,
                                    )
                                }
                                server.id to value
                            }
                        }
                    }.awaitAll().toMap()
                }
            }
            _state.update { current ->
                current.copy(
                    serversPinging = false,
                    pingingServerIds = emptySet(),
                    servers = current.servers.map { server ->
                        server.copy(pingMs = pings[server.id])
                    },
                )
            }
            val label = when {
                useProxy -> "Прокси"
                effectiveMethod == PingMethod.Icmp -> "ICMP"
                else -> "TCP"
            }
            LogStore.add(
                "Пинг ($label): ${pings.values.count { it != null }}/${pings.size} серверов ответили",
                LogLevel.Info,
                "ping",
            )
            if (requestedMethod == PingMethod.Proxy && raw.isNullOrBlank()) {
                _state.update {
                    it.copy(notice = "Для пинга через прокси нужна активная подписка")
                }
            }
        } catch (error: Exception) {
            _state.update {
                it.copy(serversPinging = false, pingingServerIds = emptySet())
            }
            LogStore.add(
                "Пинг ($requestedMethod): ${error.message}",
                LogLevel.Error,
                "ping",
            )
        }
    }

    fun pingServers() {
        viewModelScope.launch { pingServersInternal() }
    }

    /**
     * Runs the core measurement on a detached job so that the user-configured
     * timeout actually bounds the wait: the blocking native call cannot be
     * interrupted, but the UI is not held hostage by it.
     */
    private suspend fun measureThroughXray(app: Application, config: String): Int? {
        val url = settings.pingUrl.trim().ifBlank {
            "https://cp.cloudflare.com/generate_204"
        }
        val timeoutMs = settings.pingTimeout.coerceIn(2, 60) * 1000L
        val deferred = CoroutineScope(Dispatchers.IO).async {
            XrayEngine.measure(app, config, url)
        }
        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            deferred.cancel()
        }
    }

    private fun pingServer(server: ServerInfo, method: PingMethod): Int? =
        if (method == PingMethod.Icmp) {
            PingUtil.icmp(server.host)
        } else {
            PingUtil.tcp(server.host, server.port)
        }

    fun measurePingSummary() {
        if (_state.value.pingBusy) return
        val server = currentServer()
        if (server == null) {
            _state.update { it.copy(notice = "Сначала выберите сервер") }
            return
        }
        _state.update { it.copy(pingBusy = true, pingSummary = PingSummary()) }
        viewModelScope.launch {
            try {
                val method = settings.pingMethod
                val raw = rawConfig
                if (method == PingMethod.Proxy && !raw.isNullOrBlank()) {
                    val app = getApplication<Application>()
                    val samples = mutableListOf<Int?>()
                    repeat(5) {
                        val value = withContext(Dispatchers.IO) {
                            runCatching {
                                val source = SubscriptionParser.extractOutbound(
                                    raw,
                                    server.id,
                                ) ?: return@runCatching null
                                val outbound = SingBoxToXray.convert(source, settings)
                                    ?: return@runCatching null
                                val single = org.json.JSONObject().put(
                                    "outbounds",
                                    org.json.JSONArray().put(outbound),
                                )
                                measureThroughXray(app, single.toString())
                            }.getOrNull()
                        }
                        samples.add(value)
                        _state.update {
                            it.copy(pingSummary = PingUtil.summarize(samples.toList()))
                        }
                        delay(150)
                    }
                } else {
                    val effective = if (method == PingMethod.Proxy) {
                        PingMethod.Tcp
                    } else {
                        method
                    }
                    val samples = mutableListOf<Int?>()
                    repeat(5) {
                        val value = withContext(Dispatchers.IO) {
                            pingServer(server, effective)
                        }
                        samples.add(value)
                        _state.update {
                            it.copy(pingSummary = PingUtil.summarize(samples.toList()))
                        }
                        delay(250)
                    }
                    if (method == PingMethod.Proxy) {
                        _state.update {
                            it.copy(notice = "Для пинга через прокси нужна активная подписка")
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pingBusy = false) }
            }
        }
    }

    fun selectServer(id: String) {
        if (_state.value.selectedServerId == id) return
        settings = settings.copy(selectedServerId = id)
        session.saveSettings(settings)
        val recent = (listOf(id) + _state.value.recentServers.filter { it != id }).take(12)
        session.saveRecentServers(recent)
        _state.update {
            it.copy(
                selectedServerId = id,
                settings = settings,
                recentServers = recent,
                servers = decorateServers(it.servers, it.favorites, recent),
            )
        }
        restartVpnIfConnected()
    }

    fun toggleFavorite(id: String) {
        val current = _state.value.favorites
        val next = if (id in current) current - id else current + id
        session.saveFavorites(next)
        _state.update {
            it.copy(
                favorites = next,
                servers = decorateServers(it.servers, next, it.recentServers),
            )
        }
    }

    fun smartConnect() {
        val best = bestServer()
        if (best == null) {
            _state.update { it.copy(notice = "Нет доступных серверов") }
            return
        }
        val wasConnected = _state.value.vpnStatus == VpnStatus.Connected
        selectServer(best.id)
        _state.update { it.copy(notice = "Лучший сервер: ${best.name}") }
        if (!wasConnected) {
            viewModelScope.launch {
                delay(300)
                connectVpn()
            }
        }
    }

    private fun bestServer(): ServerInfo? {
        val current = _state.value
        return current.servers.minByOrNull { server ->
            var score = (server.pingMs ?: 220).toLong()
            if (server.name.contains("BRIDGE", ignoreCase = true)) score += 120
            if (server.id in current.favorites) score -= 35
            if (server.id in current.recentServers) score -= 15
            score
        }
    }

    fun prepareVpn(): Intent? = VpnController.prepare(getApplication())

    fun connectVpn() {
        restartJob?.cancel()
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
            resetXrayErrorLog()
            val xrayConfig = runCatching {
                XrayConfigBuilder.build(raw, selected, settings, xrayErrorLogPath)
            }.getOrNull()
            if (xrayConfig != null) {
                val serverName = current.servers
                    .firstOrNull { it.id == selected }
                    ?.name
                    ?: "VPN"
                startTunnel(xrayConfig, TunnelKind.Server, VpnEngine.Xray, serverName)
            } else {
                _state.update {
                    it.copy(
                        notice = "Этот протокол пока не поддерживается Xray-движком",
                    )
                }
            }
        } catch (error: Exception) {
            _state.update { it.copy(notice = error.message ?: "Не удалось собрать конфигурацию") }
        }
    }

    /**
     * Writes a config and (re)starts the VpnService. If a tunnel of any kind is
     * already running it is stopped first, because the service reads its config
     * only once at startup.
     */
    private fun startTunnel(
        config: String,
        kind: TunnelKind,
        engine: VpnEngine = VpnEngine.Xray,
        serverName: String = "VPN",
    ) {
        val status = VpnState.status.value
        if (status == VpnStatus.Connected || status == VpnStatus.Starting) {
            viewModelScope.launch {
                VpnController.stop(getApplication())
                delay(600)
                try {
                    VpnController.writeConfig(getApplication(), config, engine, serverName)
                    VpnController.start(getApplication())
                    _state.update { it.copy(tunnelKind = kind) }
                } catch (error: Exception) {
                    _state.update {
                        it.copy(notice = error.message ?: "Не удалось запустить туннель")
                    }
                }
            }
        } else {
            VpnController.writeConfig(getApplication(), config, engine, serverName)
            VpnController.start(getApplication())
            _state.update { it.copy(tunnelKind = kind) }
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
        Translator.language = settings.language
        _state.update { it.copy(settings = settings) }

        val connectionChanged =
            previous.mtu != settings.mtu ||
                previous.dns != settings.dns ||
                previous.ipv6 != settings.ipv6 ||
                previous.splitMode != settings.splitMode ||
                previous.splitApps != settings.splitApps ||
                previous.tunStack != settings.tunStack ||
                previous.strictRoute != settings.strictRoute ||
                previous.routingPreset != settings.routingPreset ||
                previous.bypassDomains != settings.bypassDomains ||
                previous.bypassIps != settings.bypassIps ||
                previous.logLevel != settings.logLevel ||
                previous.mux != settings.mux ||
                previous.muxProtocol != settings.muxProtocol ||
                previous.muxMaxStreams != settings.muxMaxStreams ||
                previous.muxPadding != settings.muxPadding ||
                previous.muxXudpConcurrency != settings.muxXudpConcurrency ||
                previous.muxQuic != settings.muxQuic ||
                previous.fragment != settings.fragment ||
                previous.fragmentPackets != settings.fragmentPackets ||
                previous.fragmentSize != settings.fragmentSize ||
                previous.fragmentInterval != settings.fragmentInterval ||
                previous.fragmentMaxSplit != settings.fragmentMaxSplit ||
                previous.fragmentFallbackDelay != settings.fragmentFallbackDelay ||
                previous.noise != settings.noise ||
                previous.noiseType != settings.noiseType ||
                previous.noisePacket != settings.noisePacket ||
                previous.noiseDelay != settings.noiseDelay ||
                previous.dnsStrategy != settings.dnsStrategy ||
                previous.routingActive != settings.routingActive
        if (connectionChanged) {
            restartVpnIfConnected()
        }
    }

    fun resetSettings() {
        val serverUrl = settings.serverUrl
        val selected = settings.selectedServerId
        settings = AppSettings(serverUrl = serverUrl, selectedServerId = selected)
        session.saveSettings(settings)
        Translator.language = settings.language
        _state.update { it.copy(settings = settings) }
        restartVpnIfConnected()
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
                    val launcherIntent = Intent(Intent.ACTION_MAIN)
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
                    LogStore.add(
                        "Не удалось получить список приложений: ${error.message}",
                        LogLevel.Error,
                        "apps",
                    )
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
        val kind = _state.value.tunnelKind
        restartJob = viewModelScope.launch {
            VpnController.stop(getApplication())
            delay(500)
            if (kind == TunnelKind.Warp) {
                connectWarp()
            } else if (kind == TunnelKind.ByeDpi) {
                connectByeDpi()
            } else {
                connectVpn()
            }
        }
    }

    fun topUp(amountKopeks: Int, methodId: String, optionId: String?) {
        if (_state.value.topupBusy) return
        _state.update { it.copy(topupBusy = true) }
        viewModelScope.launch {
            try {
                val method = _state.value.paymentMethods.firstOrNull { it.id == methodId }
                    ?: throw ApiException("Способ оплаты недоступен")
                if (amountKopeks < method.minKopeks) {
                    throw ApiException(
                        "Минимальная сумма — ${method.minKopeks / 100} ₽",
                    )
                }
                val body = JSONObject().put("amount_kopeks", amountKopeks)
                val result = if (methodId == "telegram_stars" || methodId == "stars") {
                    api.post("/cabinet/balance/stars-invoice", body)
                } else {
                    body.put("payment_method", methodId)
                    if (!optionId.isNullOrBlank()) {
                        body.put("payment_option", optionId)
                    }
                    api.post("/cabinet/balance/topup", body)
                }
                val url = ApiClient.deepFindString(result, "payment_url")
                    ?: ApiClient.deepFindString(result, "invoice_url")
                    ?: ApiClient.deepFindString(result, "url")
                    ?: throw ApiException("Сервер не вернул ссылку на оплату")
                openUrl(url)
                refreshAccountInternal(page = 1, append = false)
            } catch (error: Exception) {
                _state.update {
                    it.copy(notice = error.message ?: "Не удалось создать платёж")
                }
            } finally {
                _state.update { it.copy(topupBusy = false) }
            }
        }
    }

    fun logout() {
        VpnController.stop(getApplication())
        session.clearAuth()
        cache.clear()
        session.saveFavorites(emptySet())
        session.saveRecentServers(emptyList())
        session.saveSessions(emptyList())
        rawConfig = null
        autoConnectAttempted = false
        settings = settings.copy(selectedServerId = null)
        _state.value = UiState(
            booting = false,
            authed = false,
            settings = settings,
            version = BuildConfig.VERSION_NAME,
        )
        LogStore.add("Выход из аккаунта", LogLevel.Info, "auth")
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clearLoginError() {
        _state.update { it.copy(loginError = null) }
    }

    fun activateSubscription(id: String) {
        val source = _state.value.subscriptions.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            try {
                val stored = subscriptions.raw(id)
                    ?: source.url?.let { api.fetchSubscription(it) }
                    ?: throw ApiException("Нет сохранённой конфигурации")
                val imported = ImportParser.parse(stored)
                val config = JSONObject(imported.raw)
                val servers = SubscriptionParser.parseServers(config)
                if (servers.isEmpty()) {
                    throw ApiException("В подписке нет доступных серверов")
                }
                subscriptions.saveRaw(id, imported.raw)
                subscriptions.setActiveId(id)
                rawConfig = imported.raw
                val favorites = _state.value.favorites
                val recent = _state.value.recentServers
                val selected = settings.selectedServerId
                    ?.takeIf { serverId -> servers.any { it.id == serverId } }
                    ?: servers.first().id
                settings = settings.copy(selectedServerId = selected)
                session.saveSettings(settings)
                _state.update {
                    it.copy(
                        activeSubscriptionId = id,
                        servers = decorateServers(servers, favorites, recent),
                        selectedServerId = selected,
                        settings = settings,
                        notice = "Активная подписка: ${source.name}",
                    )
                }
                restartVpnIfConnected()
                if (settings.pingOnLaunch) pingServersInternal()
            } catch (error: Exception) {
                _state.update {
                    it.copy(notice = error.message ?: "Не удалось активировать подписку")
                }
            }
        }
    }

    fun importSubscription(url: String, name: String) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            _state.update { it.copy(notice = "Ссылка должна начинаться с http:// или https://") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(syncing = true) }
            try {
                val raw = api.fetchSubscription(trimmed)
                val imported = ImportParser.parse(raw)
                val id = subscriptions.newId("url")
                val count = saveImported(imported, id, name.ifBlank { Uri.parse(trimmed).host ?: "Подписка" }, SubscriptionSource.Url, trimmed)
                _state.update {
                    it.copy(
                        syncing = false,
                        subscriptions = subscriptions.list(),
                        notice = "Импортировано серверов: $count",
                    )
                }
                activateSubscription(id)
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        syncing = false,
                        notice = error.message ?: "Не удалось импортировать подписку",
                    )
                }
            }
        }
    }

    fun importSubscriptionContent(raw: String, name: String) {
        viewModelScope.launch {
            try {
                val imported = ImportParser.parse(raw)
                val id = subscriptions.newId("file")
                val count = saveImported(
                    imported,
                    id,
                    name.ifBlank { "Локальный профиль" },
                    SubscriptionSource.File,
                    null,
                )
                _state.update {
                    it.copy(
                        subscriptions = subscriptions.list(),
                        notice = "Импортировано серверов: $count",
                    )
                }
                activateSubscription(id)
            } catch (error: Exception) {
                _state.update {
                    it.copy(notice = error.message ?: "Не удалось прочитать профиль")
                }
            }
        }
    }

    private fun saveImported(
        imported: ImportedProfile,
        id: String,
        name: String,
        source: SubscriptionSource,
        url: String?,
    ): Int {
        val servers = SubscriptionParser.parseServers(JSONObject(imported.raw))
        if (servers.isEmpty()) {
            throw ApiException("В профиле нет серверов sing-box")
        }
        subscriptions.saveRaw(id, imported.raw)
        subscriptions.upsert(
            SubscriptionSourceInfo(
                id = id,
                name = name,
                source = source,
                url = url,
                format = imported.format,
                serverCount = servers.size,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return imported.serverCount
    }

    fun refreshSubscription(id: String) {
        if (id == SUBSCRIPTION_BEDOLAGA) {
            syncAll(silent = false)
            return
        }
        val source = _state.value.subscriptions.firstOrNull { it.id == id } ?: return
        if (source.source != SubscriptionSource.Url || source.url.isNullOrBlank()) {
            _state.update { it.copy(notice = "Локальный профиль нельзя обновить") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(syncing = true) }
            try {
                val raw = api.fetchSubscription(source.url)
                val imported = ImportParser.parse(raw)
                val count = saveImported(imported, id, source.name, source.source, source.url)
                if (_state.value.activeSubscriptionId == id) {
                    rawConfig = imported.raw
                    val servers = SubscriptionParser.parseServers(JSONObject(imported.raw))
                    _state.update {
                        it.copy(
                            syncing = false,
                            servers = decorateServers(servers, it.favorites, it.recentServers),
                            subscriptions = subscriptions.list(),
                            notice = "Обновлено серверов: $count",
                        )
                    }
                    restartVpnIfConnected()
                    if (settings.pingOnLaunch) pingServersInternal()
                } else {
                    _state.update {
                        it.copy(
                            syncing = false,
                            subscriptions = subscriptions.list(),
                            notice = "Обновлено серверов: $count",
                        )
                    }
                }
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

    fun deleteSubscription(id: String) {
        if (id == SUBSCRIPTION_BEDOLAGA) {
            _state.update { it.copy(notice = "Подписку QberNet удалить нельзя") }
            return
        }
        subscriptions.remove(id)
        _state.update { it.copy(subscriptions = subscriptions.list()) }
        if (_state.value.activeSubscriptionId == id) {
            activateSubscription(SUBSCRIPTION_BEDOLAGA)
        }
    }

    fun checkDiagnostics() {
        if (_state.value.diagnosticsBusy) return
        _state.update { it.copy(diagnosticsBusy = true) }
        viewModelScope.launch {
            try {
                val info = diagnosticsClient.collect()
                _state.update { it.copy(diagnostics = info, diagnosticsBusy = false) }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        diagnosticsBusy = false,
                        notice = error.message ?: "Не удалось выполнить диагностику",
                    )
                }
            }
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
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
                if (!silent || newer) {
                    _state.update {
                        it.copy(
                            notice = if (newer) {
                                "Доступна версия $latest"
                            } else {
                                "Установлена последняя версия"
                            },
                        )
                    }
                }
                if (newer && !silent && !apkUrl.isNullOrBlank()) {
                    openUrl(apkUrl)
                }
            } catch (error: Exception) {
                if (!silent) {
                    _state.update {
                        it.copy(notice = "Не удалось проверить обновления: ${error.message}")
                    }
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

    private fun startSession() {
        if (activeSessionId != null) return
        val server = currentServer()
        activeSessionId = UUID.randomUUID().toString()
        activeSessionStartedAt = System.currentTimeMillis()
        activeSessionServer = server?.name ?: "—"
        activeSessionProtocol = server?.protocol ?: ""
        val entry = ConnectionSession(
            id = activeSessionId!!,
            startedAt = activeSessionStartedAt,
            serverName = activeSessionServer,
            protocol = activeSessionProtocol,
        )
        val sessions = (listOf(entry) + _state.value.sessions)
            .distinctBy { it.id }
            .take(30)
        session.saveSessions(sessions)
        _state.update { it.copy(sessions = sessions) }
    }

    private fun finishSession() {
        val id = activeSessionId ?: return
        val endedAt = System.currentTimeMillis()
        val network = _state.value.network
        val sessions = _state.value.sessions.map { session ->
            if (session.id == id && session.endedAt == null) {
                session.copy(
                    endedAt = endedAt,
                    rxBytes = network.rxBytes,
                    txBytes = network.txBytes,
                )
            } else {
                session
            }
        }
        session.saveSessions(sessions)
        _state.update { it.copy(sessions = sessions) }
        activeSessionId = null
    }

    private fun startNetworkTracking() {
        stopNetworkTracking()
        activeSessionBaseRx = totalRxBytes()
        activeSessionBaseTx = totalTxBytes()
        networkJob = viewModelScope.launch {
            var lastRx = activeSessionBaseRx
            var lastTx = activeSessionBaseTx
            while (isActive) {
                delay(1000)
                val rx = totalRxBytes()
                val tx = totalTxBytes()
                val down = ((rx - lastRx).coerceAtLeast(0) * 8f / 1_000_000f)
                val up = ((tx - lastTx).coerceAtLeast(0) * 8f / 1_000_000f)
                lastRx = rx
                lastTx = tx
                _state.update { current ->
                    val previous = current.network
                    val downHistory = (previous.downHistory + down).takeLast(24)
                    val upHistory = (previous.upHistory + up).takeLast(24)
                    current.copy(
                        network = NetworkStats(
                            rxBytes = (rx - activeSessionBaseRx).coerceAtLeast(0),
                            txBytes = (tx - activeSessionBaseTx).coerceAtLeast(0),
                            downMbps = down,
                            upMbps = up,
                            downHistory = downHistory,
                            upHistory = upHistory,
                            active = true,
                        ),
                    )
                }
            }
        }
    }

    private fun stopNetworkTracking() {
        networkJob?.cancel()
        networkJob = null
        _state.update {
            it.copy(
                network = it.network.copy(
                    downMbps = 0f,
                    upMbps = 0f,
                    active = false,
                ),
            )
        }
    }

    private fun totalRxBytes(): Long {
        val total = TrafficStats.getTotalRxBytes()
        if (total > 0) return total
        return TrafficStats.getMobileRxBytes().coerceAtLeast(0)
    }

    private fun totalTxBytes(): Long {
        val total = TrafficStats.getTotalTxBytes()
        if (total > 0) return total
        return TrafficStats.getMobileTxBytes().coerceAtLeast(0)
    }

    private fun currentServer(): ServerInfo? {
        val current = _state.value
        return current.servers.firstOrNull { it.id == current.selectedServerId }
            ?: current.servers.firstOrNull()
    }

    private fun parseServers(raw: String): List<ServerInfo> = runCatching {
        SubscriptionParser.parseServers(JSONObject(raw))
    }.getOrDefault(emptyList())

    private fun decorateServers(
        servers: List<ServerInfo>,
        favorites: Set<String>,
        recent: List<String>,
    ): List<ServerInfo> = servers.map { server ->
        server.copy(
            favorite = server.id in favorites,
            recent = server.id in recent,
        )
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
