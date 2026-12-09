package ru.qbernet.mobile.data

import ru.qbernet.mobile.vpn.VpnStatus

const val DEFAULT_SERVER_URL = "https://cabinet.qbernet.ru/api"

data class TokenResponse(
    val accessToken: String,
    val refreshToken: String?,
    val userName: String = "",
    val referralCode: String = "",
    val balanceRubles: Double = 0.0,
    val balanceKopeks: Long = 0L,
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
    val plan: String = "QberNet",
    val expiresAt: String = "",
    val timeLeft: String = "",
    val isExpired: Boolean = false,
    val isLimited: Boolean = false,
    val isTrial: Boolean = false,
    val autopayEnabled: Boolean = false,
    val autopayDaysBefore: Int = 3,
    val requiresTariffSelection: Boolean = false,
)

data class ServerInfo(
    val id: String,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val network: String,
    val pingMs: Int? = null,
    val favorite: Boolean = false,
    val recent: Boolean = false,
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
    val kind: String = "",
)

data class PaymentOptionInfo(
    val id: String,
    val name: String,
    val description: String,
)

data class PaymentMethodInfo(
    val id: String,
    val name: String,
    val minKopeks: Int,
    val maxKopeks: Int,
    val quickAmounts: List<Int>,
    val description: String = "",
    val options: List<PaymentOptionInfo> = emptyList(),
)

data class TransactionPage(
    val page: Int,
    val pages: Int,
    val total: Int,
)

enum class SplitMode {
    Off,
    Exclude,
    Include,
}

enum class PingMethod {
    Icmp,
    Tcp,
    Proxy,
}

enum class TunStack(val value: String) {
    Mixed("mixed"),
    System("system"),
    Gvisor("gvisor"),
}

enum class CoreKind {
    Auto,
    Xray,
    SingBox,
}

enum class RoutingPreset {
    Global,
    RuDirect,
}

enum class SettingsLevel {
    Novice,
    Expert,
}

enum class LogLevel {
    Debug,
    Info,
    Warn,
    Error,
}

enum class SubscriptionSource {
    Bedolaga,
    Url,
    File,
}

enum class TunnelKind {
    Server,
    Warp,
    ByeDpi,
}

enum class AppLanguage {
    Ru,
    En,
}

data class WarpUi(
    val registered: Boolean = false,
    val accountType: String = "",
    val endpoint: String = "",
    val address: String = "",
    val busy: Boolean = false,
)

data class ByeDpiCheck(
    val title: String,
    val ok: Boolean? = null,
    val ms: Int? = null,
    val detail: String = "",
)

data class ByeDpiUi(
    val busy: Boolean = false,
    val testing: Boolean = false,
    val checks: List<ByeDpiCheck> = emptyList(),
    val testedAt: Long = 0L,
)

data class AppEntry(
    val packageName: String,
    val label: String,
    val system: Boolean,
)

data class SubscriptionSourceInfo(
    val id: String,
    val name: String,
    val source: SubscriptionSource,
    val url: String?,
    val format: String,
    val serverCount: Int,
    val updatedAt: Long,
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
    val pingMethod: PingMethod = PingMethod.Icmp,
    val pingOnLaunch: Boolean = true,
    val pingUrl: String = "https://cp.cloudflare.com/generate_204",
    val pingTimeout: Int = 10,
    val autostart: Boolean = false,
    val autoUpdate: Boolean = false,
    val tunStack: TunStack = TunStack.Mixed,
    val strictRoute: Boolean = true,
    val dnsLeakProtection: Boolean = true,
    val bypassDomains: String = "",
    val bypassIps: String = "",
    val routingPreset: RoutingPreset = RoutingPreset.Global,
    val settingsLevel: SettingsLevel = SettingsLevel.Novice,
    val notifications: Boolean = true,
    val logLevel: LogLevel = LogLevel.Info,
    val mux: Boolean = false,
    val muxProtocol: String = "smux",
    val muxMaxStreams: Int = 8,
    val muxPadding: Boolean = false,
    val muxXudpConcurrency: Int = 8,
    val muxQuic: String = "reject",
    val fragment: Boolean = false,
    val fragmentPackets: String = "tlshello",
    val fragmentSize: String = "100-200",
    val fragmentInterval: String = "10-20",
    val fragmentMaxSplit: String = "3-6",
    val fragmentFallbackDelay: String = "500ms",
    val noise: Boolean = false,
    val noiseType: String = "rand",
    val noisePacket: String = "50-150",
    val noiseDelay: String = "10-50",
    val dnsStrategy: String = "auto",
    val routingProfiles: String = "",
    val routingActive: String = "",
    val byeDpiPreset: String = "auto",
    val byeDpiDomains: String = "",
    val byeDpiIps: String = "",
    val byeDpiExclude: String = "",
    val byeDpiCustomArgs: String = "",
    val byeDpiBlockQuic: Boolean = true,
    val warpChain: Boolean = false,
    val language: AppLanguage = AppLanguage.Ru,
    val core: CoreKind = CoreKind.Auto,
)

data class NetworkStats(
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val downMbps: Float = 0f,
    val upMbps: Float = 0f,
    val downHistory: List<Float> = emptyList(),
    val upHistory: List<Float> = emptyList(),
    val active: Boolean = false,
)

data class ConnectionSession(
    val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val serverName: String,
    val protocol: String,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
)

data class DnsEntry(
    val interfaceName: String,
    val servers: List<String>,
)

data class DiagnosticsInfo(
    val ip: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val city: String? = null,
    val provider: String? = null,
    val ipv6: String? = null,
    val systemDns: List<DnsEntry> = emptyList(),
    val checkedAt: Long = 0L,
)

data class PingSummary(
    val samples: List<Int?> = emptyList(),
    val min: Int? = null,
    val average: Int? = null,
    val max: Int? = null,
    val jitter: Int? = null,
    val lossPercent: Int = 0,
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
    val userName: String = "",
    val referralCode: String = "",
    val loginBusy: Boolean = false,
    val loginError: String? = null,
    val syncing: Boolean = false,
    val subscription: SubscriptionInfo? = null,
    val servers: List<ServerInfo> = emptyList(),
    val selectedServerId: String? = null,
    val balance: BalanceInfo? = null,
    val transactions: List<TransactionInfo> = emptyList(),
    val transactionPage: Int = 1,
    val transactionPages: Int = 1,
    val transactionTotal: Int = 0,
    val paymentMethods: List<PaymentMethodInfo> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val vpnStatus: VpnStatus = VpnStatus.Stopped,
    val vpnError: String? = null,
    val lastSyncAt: Long? = null,
    val installedApps: List<AppEntry> = emptyList(),
    val appsLoading: Boolean = false,
    val appsLoaded: Boolean = false,
    val serversPinging: Boolean = false,
    val pingingServerIds: Set<String> = emptySet(),
    val hwid: String = "",
    val network: NetworkStats = NetworkStats(),
    val sessions: List<ConnectionSession> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val recentServers: List<String> = emptyList(),
    val subscriptions: List<SubscriptionSourceInfo> = emptyList(),
    val activeSubscriptionId: String = SUBSCRIPTION_BEDOLAGA,
    val diagnostics: DiagnosticsInfo? = null,
    val diagnosticsBusy: Boolean = false,
    val pingSummary: PingSummary = PingSummary(),
    val pingBusy: Boolean = false,
    val topupBusy: Boolean = false,
    val notice: String? = null,
    val warp: WarpUi = WarpUi(),
    val byeDpi: ByeDpiUi = ByeDpiUi(),
    val tunnelKind: TunnelKind = TunnelKind.Server,
    val version: String = "0.7.2",
)

const val SUBSCRIPTION_BEDOLAGA = "bedolaga"
