package ru.qbernet.mobile.data

import ru.qbernet.mobile.vpn.VpnStatus

const val DEFAULT_SERVER_URL = "https://cabinet.qbernet.ru/api"

data class TokenResponse(
    val accessToken: String,
    val refreshToken: String?,
)

data class SubscriptionInfo(
    val status: String,
    val daysLeft: Int,
    val trafficUsedGb: Double,
    val trafficLimitGb: Double,
    val trafficPercent: Double,
    val deviceLimit: Int,
    val subscriptionUrl: String,
    val isActive: Boolean,
)

data class ServerInfo(
    val id: String,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val network: String,
    val pingMs: Int? = null,
)

data class BalanceInfo(
    val rubles: Double,
    val kopeks: Long,
)

data class TransactionInfo(
    val id: String,
    val amountRubles: Double,
    val type: String,
    val description: String,
    val createdAt: String,
)

data class PaymentMethodInfo(
    val id: String,
    val name: String,
    val minKopeks: Int,
    val maxKopeks: Int,
    val quickAmounts: List<Int>,
)

enum class SplitMode {
    Off,
    Exclude,
    Include,
}

data class AppEntry(
    val packageName: String,
    val label: String,
    val system: Boolean,
)

data class AppSettings(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val dns: String = "",
    val mtu: Int = 9000,
    val ipv6: Boolean = true,
    val allowLan: Boolean = false,
    val autoConnect: Boolean = false,
    val selectedServerId: String? = null,
    val splitMode: SplitMode = SplitMode.Off,
    val splitApps: Set<String> = emptySet(),
)

data class SubscriptionSnapshot(
    val info: SubscriptionInfo,
    val servers: List<ServerInfo>,
    val rawConfig: String,
)

data class UiState(
    val booting: Boolean = true,
    val authed: Boolean = false,
    val email: String = "",
    val loginBusy: Boolean = false,
    val loginError: String? = null,
    val syncing: Boolean = false,
    val subscription: SubscriptionInfo? = null,
    val servers: List<ServerInfo> = emptyList(),
    val selectedServerId: String? = null,
    val balance: BalanceInfo? = null,
    val transactions: List<TransactionInfo> = emptyList(),
    val paymentMethods: List<PaymentMethodInfo> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val vpnStatus: VpnStatus = VpnStatus.Stopped,
    val vpnError: String? = null,
    val lastSyncAt: Long? = null,
    val installedApps: List<AppEntry> = emptyList(),
    val appsLoading: Boolean = false,
    val appsLoaded: Boolean = false,
    val notice: String? = null,
    val version: String = "0.3.1",
)
