package ru.qbernet.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ru.qbernet.mobile.ui.components.LogoBadge
import ru.qbernet.mobile.ui.components.LocalAppLanguage
import ru.qbernet.mobile.ui.screens.AccountScreen
import ru.qbernet.mobile.ui.screens.AppPickerScreen
import ru.qbernet.mobile.ui.screens.ByeDpiScreen
import ru.qbernet.mobile.ui.screens.CommandPaletteScreen
import ru.qbernet.mobile.ui.screens.DiagnosticsScreen
import ru.qbernet.mobile.ui.screens.HomeScreen
import ru.qbernet.mobile.ui.screens.LoginScreen
import ru.qbernet.mobile.ui.screens.LogsScreen
import ru.qbernet.mobile.ui.screens.MoreScreen
import ru.qbernet.mobile.ui.screens.ServersScreen
import ru.qbernet.mobile.ui.screens.SettingsScreen
import ru.qbernet.mobile.ui.screens.SubscriptionsScreen
import ru.qbernet.mobile.ui.theme.QberBackground
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.vpn.VpnStatus
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurface
import ru.qbernet.mobile.ui.theme.QberText
import ru.qbernet.mobile.i18n.Translator

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val tabs = listOf(
    Tab("home", "Главная", Icons.Rounded.Home),
    Tab("servers", "Серверы", Icons.Rounded.Dns),
    Tab("subscriptions", "Подписки", Icons.Rounded.Layers),
    Tab("account", "Аккаунт", Icons.Rounded.AccountBalanceWallet),
    Tab("more", "Ещё", Icons.Rounded.MoreHoriz),
)

private val tabRoutes = tabs.map { it.route }.toSet()

@Composable
fun QberRoot(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.booting) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(QberBackground),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LogoBadge(size = 72)
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = QberSecondary,
                    strokeWidth = 2.dp,
                )
            }
        }
        return
    }
    if (!state.authed) {
        CompositionLocalProvider(LocalAppLanguage provides state.settings.language) {
            LoginScreen(state = state, onLogin = viewModel::login)
        }
        return
    }
    CompositionLocalProvider(LocalAppLanguage provides state.settings.language) {
        MainScaffold(viewModel = viewModel, state = state)
    }
}

@Composable
private fun MainScaffold(viewModel: AppViewModel, state: ru.qbernet.mobile.data.UiState) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "home"
    val activeTab = if (route in tabRoutes) route else "more"

    LaunchedEffect(state.notice) {
        val notice = state.notice
        if (!notice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(Translator.translate(notice))
            viewModel.clearNotice()
        }
    }

    Scaffold(
        containerColor = QberBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = QberSurface) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab.route,
                        onClick = { navigateTab(navController, tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = QberSecondary,
                            selectedTextColor = QberSecondary,
                            indicatorColor = QberPrimary.copy(alpha = 0.18f),
                            unselectedIconColor = QberDim,
                            unselectedTextColor = QberDim,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
        ) {
            composable("home") {
                HomeScreen(
                    state = state,
                    onConnect = viewModel::connectVpn,
                    onDisconnect = viewModel::disconnectVpn,
                    onRefresh = viewModel::refresh,
                    onPrepareVpn = viewModel::prepareVpn,
                    onSmartConnect = viewModel::smartConnect,
                    onOpenServers = { navigateTab(navController, "servers") },
                    onOpenSubscriptions = { navigateTab(navController, "subscriptions") },
                    onOpenAccount = { navigateTab(navController, "account") },
                    onOpenDiagnostics = { navController.navigate("diagnostics") },
                    onOpenLogs = { navController.navigate("logs") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenSearch = { navController.navigate("search") },
                )
            }
            composable("servers") {
                ServersScreen(
                    state = state,
                    onSelect = viewModel::selectServer,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onPingAll = viewModel::pingServers,
                    onSmartConnect = viewModel::smartConnect,
                    onConnect = viewModel::connectVpn,
                    onPrepareVpn = viewModel::prepareVpn,
                )
            }
            composable("subscriptions") {
                SubscriptionsScreen(
                    state = state,
                    onActivate = viewModel::activateSubscription,
                    onDelete = viewModel::deleteSubscription,
                    onRefreshSource = viewModel::refreshSubscription,
                    onImportUrl = viewModel::importSubscription,
                    onImportContent = viewModel::importSubscriptionContent,
                    onSync = viewModel::refresh,
                    onOpenAccount = { navigateTab(navController, "account") },
                    onWarpRegister = viewModel::registerWarp,
                    onWarpConnect = viewModel::connectWarp,
                    onWarpDisconnect = viewModel::disconnectWarp,
                    onWarpLicense = viewModel::applyWarpLicense,
                    onWarpChainChange = viewModel::setWarpChain,
                )
            }
            composable("account") {
                AccountScreen(
                    state = state,
                    onRefresh = viewModel::refresh,
                    onTopUp = { amount, method, option ->
                        viewModel.topUp(amount, method, option)
                    },
                    onLoadMoreTransactions = viewModel::loadMoreTransactions,
                    onLogout = viewModel::logout,
                )
            }
            composable("more") {
                MoreScreen(
                    state = state,
                    onOpenAccount = { navigateTab(navController, "account") },
                    onOpenSubscriptions = { navigateTab(navController, "subscriptions") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenDiagnostics = { navController.navigate("diagnostics") },
                    onOpenLogs = { navController.navigate("logs") },
                    onOpenByeDpi = { navController.navigate("byedpi") },
                    onOpenSearch = { navController.navigate("search") },
                    onCheckUpdates = viewModel::checkForUpdates,
                    onLogout = viewModel::logout,
                )
            }
            composable("settings") {
                SettingsScreen(
                    state = state,
                    onSave = viewModel::updateSettings,
                    onLogout = viewModel::logout,
                    onCheckUpdates = viewModel::checkForUpdates,
                    onSplitModeChange = viewModel::setSplitMode,
                    onOpenSplitApps = { navController.navigate("split-apps") },
                    onReset = viewModel::resetSettings,
                    onOpenSearch = { navController.navigate("search") },
                )
            }
            composable("diagnostics") {
                DiagnosticsScreen(
                    state = state,
                    onCheck = viewModel::checkDiagnostics,
                    onMeasurePing = viewModel::measurePingSummary,
                )
            }
            composable("logs") {
                LogsScreen()
            }
            composable("byedpi") {
                ByeDpiScreen(
                    state = state,
                    onToggle = {
                        if (state.tunnelKind == ru.qbernet.mobile.data.TunnelKind.ByeDpi &&
                            state.vpnStatus == VpnStatus.Connected
                        ) {
                            viewModel.disconnectByeDpi()
                        } else {
                            viewModel.connectByeDpi()
                        }
                    },
                    onPresetChange = viewModel::setByeDpiPreset,
                    onBlockQuicChange = viewModel::setByeDpiBlockQuic,
                    onSaveLists = viewModel::saveByeDpiLists,
                    onTest = viewModel::testByeDpi,
                    onDiagnostics = viewModel::runByeDpiDiagnostics,
                )
            }
            composable("search") {
                CommandPaletteScreen(
                    state = state,
                    onClose = { navController.popBackStack() },
                    onNavigate = { target ->
                        if (target in tabRoutes) {
                            navigateTab(navController, target)
                        } else {
                            navController.navigate(target) {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    },
                    onConnect = viewModel::connectVpn,
                    onDisconnect = viewModel::disconnectVpn,
                    onSmartConnect = viewModel::smartConnect,
                    onPrepareVpn = viewModel::prepareVpn,
                    onRefresh = viewModel::refresh,
                    onPingAll = viewModel::pingServers,
                    onCheckUpdates = viewModel::checkForUpdates,
                    onLogout = viewModel::logout,
                    onSelectServer = viewModel::selectServer,
                )
            }
            composable("split-apps") {
                AppPickerScreen(
                    mode = state.settings.splitMode,
                    selected = state.settings.splitApps,
                    apps = state.installedApps,
                    loading = state.appsLoading,
                    onLoad = viewModel::loadInstalledApps,
                    onApply = { packages ->
                        viewModel.setSplitApps(packages)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun navigateTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo("home") { inclusive = false }
        launchSingleTop = true
    }
}
