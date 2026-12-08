package ru.qbernet.mobile.vpn

import kotlinx.coroutines.flow.MutableStateFlow

enum class VpnStatus {
    Stopped,
    Starting,
    Connected,
    Error,
}

object VpnState {
    val status = MutableStateFlow(VpnStatus.Stopped)
    val error = MutableStateFlow<String?>(null)
    val connectedAt = MutableStateFlow<Long?>(null)

    fun starting() {
        error.value = null
        status.value = VpnStatus.Starting
    }

    fun connected() {
        error.value = null
        connectedAt.value = System.currentTimeMillis()
        status.value = VpnStatus.Connected
    }

    fun stopped() {
        connectedAt.value = null
        status.value = VpnStatus.Stopped
    }

    fun failed(message: String) {
        connectedAt.value = null
        error.value = message
        status.value = VpnStatus.Error
    }
}
