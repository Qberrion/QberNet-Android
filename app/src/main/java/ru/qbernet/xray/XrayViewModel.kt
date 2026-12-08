package ru.qbernet.xray

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class XrayUiState(
    val profiles: List<XrayProfile> = emptyList(),
    val selectedId: String? = null,
    val settings: XraySettings = XraySettings(),
    val status: XrayStatus = XrayStatus.Stopped,
    val error: String? = null,
    val notice: String? = null,
    val routingSummary: String = "",
    val trafficUp: Long = 0L,
    val trafficDown: Long = 0L,
    val apps: List<XrayAppInfo> = emptyList(),
    val appsLoading: Boolean = false,
    val appsLoaded: Boolean = false,
    val version: String = "",
)

class XrayViewModel(application: Application) : AndroidViewModel(application) {

    private val store = XrayStore(application)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(XrayUiState())
    val state = _state.asStateFlow()

    private var trafficJob: Job? = null

    init {
        val profiles = store.loadProfiles()
        val settings = store.loadSettings()
        val selected = store.selectedId?.takeIf { id -> profiles.any { it.id == id } }
            ?: profiles.firstOrNull()?.id
        val routing = HappRouting.preset(settings.routingPreset, settings.customRouting)
        _state.value = XrayUiState(
            profiles = profiles,
            selectedId = selected,
            settings = settings,
            routingSummary = HappRouting.summary(routing),
            version = XrayEngine.version(),
        )
        viewModelScope.launch {
            XrayState.status.collect { status ->
                _state.update { it.copy(status = status) }
                if (status == XrayStatus.Connected) startTraffic() else stopTraffic()
            }
        }
        viewModelScope.launch {
            XrayState.error.collect { error ->
                _state.update { it.copy(error = error) }
            }
        }
    }

    fun importText(text: String) {
        val value = text.trim()
        if (value.isBlank()) return
        if (value.startsWith("happ://") || value.startsWith("incy://") ||
            value.contains("\"GlobalProxy\"") || value.contains("\"RouteOrder\"")
        ) {
            val routing = HappRouting.parse(value)
            if (routing == null) {
                _state.update { it.copy(notice = "Не удалось разобрать routing-профиль") }
                return
            }
            val settings = _state.value.settings.copy(
                routingPreset = "custom",
                customRouting = value,
            )
            store.saveSettings(settings)
            _state.update {
                it.copy(
                    settings = settings,
                    routingSummary = HappRouting.summary(routing),
                    notice = "Routing: ${routing.name}",
                )
            }
            return
        }

        val profiles = XrayLinks.parsePayload(value) { store.newId() }
        if (profiles.isEmpty()) {
            _state.update { it.copy(notice = "Ссылка или конфиг не распознаны") }
            return
        }
        val merged = (_state.value.profiles + profiles)
            .distinctBy { "${it.protocol}|${it.host}|${it.port}|${it.name}" }
        store.saveProfiles(merged)
        val selected = _state.value.selectedId ?: merged.firstOrNull()?.id
        store.selectedId = selected
        _state.update {
            it.copy(
                profiles = merged,
                selectedId = selected,
                notice = "Добавлено профилей: ${profiles.size}",
            )
        }
    }

    fun importUrl(url: String) {
        val target = url.trim()
        if (!target.startsWith("http://") && !target.startsWith("https://")) {
            _state.update { it.copy(notice = "URL должен начинаться с http:// или https://") }
            return
        }
        viewModelScope.launch {
            try {
                val body = withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url(target)
                        .header("User-Agent", "QberNet-Xray/0.6")
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        response.body?.string().orEmpty()
                    }
                }
                importText(body)
                if (_state.value.notice == null) {
                    _state.update { it.copy(notice = "Подписка загружена") }
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(notice = error.message ?: "Не удалось загрузить подписку")
                }
            }
        }
    }

    fun select(id: String) {
        store.selectedId = id
        _state.update { it.copy(selectedId = id) }
    }

    fun remove(id: String) {
        val next = _state.value.profiles.filterNot { it.id == id }
        store.saveProfiles(next)
        var selected = _state.value.selectedId
        if (selected == id) {
            selected = next.firstOrNull()?.id
            store.selectedId = selected
        }
        _state.update { it.copy(profiles = next, selectedId = selected) }
    }

    fun saveSettings(settings: XraySettings) {
        store.saveSettings(settings)
        val routing = HappRouting.preset(settings.routingPreset, settings.customRouting)
        _state.update {
            it.copy(
                settings = settings,
                routingSummary = HappRouting.summary(routing),
            )
        }
    }

    fun setRoutingPreset(id: String) {
        val settings = _state.value.settings.copy(routingPreset = id)
        saveSettings(settings)
    }

    fun setCustomRouting(text: String) {
        val routing = HappRouting.parse(text)
        if (routing == null) {
            _state.update { it.copy(notice = "Routing-профиль не распознан") }
            return
        }
        val settings = _state.value.settings.copy(
            routingPreset = "custom",
            customRouting = text.trim(),
        )
        saveSettings(settings)
        _state.update { it.copy(notice = "Routing: ${routing.name}") }
    }

    fun setSplitMode(mode: String) {
        saveSettings(_state.value.settings.copy(splitMode = mode))
    }

    fun setSplitApps(packages: Set<String>) {
        saveSettings(_state.value.settings.copy(splitApps = packages))
        _state.update { it.copy(notice = "Split tunneling сохранится при следующем подключении") }
    }

    fun loadApps(force: Boolean = false) {
        if (_state.value.appsLoading) return
        if (!force && _state.value.appsLoaded) return
        _state.update { it.copy(appsLoading = true) }
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                val manager = context.packageManager
                runCatching {
                    val launcherIntent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                        .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                    val launchable = manager.queryIntentActivities(launcherIntent, 0)
                        .mapNotNull { it.activityInfo?.packageName }
                        .toSet()
                    manager.getInstalledApplications(0)
                        .asSequence()
                        .filter { it.packageName != context.packageName }
                        .map { info ->
                            XrayAppInfo(
                                packageName = info.packageName,
                                label = manager.getApplicationLabel(info).toString()
                                    .ifBlank { info.packageName },
                                system = info.packageName !in launchable,
                            )
                        }
                        .sortedWith(compareBy({ it.system }, { it.label.lowercase() }))
                        .toList()
                }.getOrDefault(emptyList())
            }
            _state.update {
                it.copy(apps = apps, appsLoading = false, appsLoaded = true)
            }
        }
    }

    fun prepareVpn(): android.content.Intent? = VpnController.prepare(getApplication())

    fun connect() {
        if (_state.value.selectedId == null) {
            _state.update { it.copy(notice = "Сначала добавьте профиль") }
            return
        }
        if (!VpnController.hasPermission(getApplication())) {
            _state.update { it.copy(notice = "Разрешите подключение VPN") }
            return
        }
        VpnController.start(getApplication())
    }

    fun disconnect() {
        VpnController.stop(getApplication())
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun startTraffic() {
        trafficJob?.cancel()
        trafficJob = viewModelScope.launch {
            var up = 0L
            var down = 0L
            while (isActive) {
                val (deltaUp, deltaDown) = XrayEngine.stats()
                up += deltaUp
                down += deltaDown
                _state.update { it.copy(trafficUp = up, trafficDown = down) }
                delay(1500)
            }
        }
    }

    private fun stopTraffic() {
        trafficJob?.cancel()
        trafficJob = null
        _state.update { it.copy(trafficUp = 0L, trafficDown = 0L) }
    }
}
