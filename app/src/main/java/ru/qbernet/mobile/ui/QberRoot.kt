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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ru.qbernet.mobile.ui.components.LogoBadge
import ru.qbernet.mobile.ui.screens.AccountScreen
import ru.qbernet.mobile.ui.screens.AppPickerScreen
import ru.qbernet.mobile.ui.screens.HomeScreen
import ru.qbernet.mobile.ui.screens.LoginScreen
import ru.qbernet.mobile.ui.screens.LogsScreen
import ru.qbernet.mobile.ui.screens.ServersScreen
import ru.qbernet.mobile.ui.screens.SettingsScreen
import ru.qbernet.mobile.ui.theme.QberBackground
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurface
import ru.qbernet.mobile.ui.theme.QberText

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val tabs = listOf(
    Tab("home", "Главная", Icons.Rounded.Home),
    Tab("servers", "Серверы", Icons.Rounded.Dns),
    Tab("account", "Аккаунт", Icons.Rounded.AccountBalanceWallet),
    Tab("settings", "Настройки", Icons.Rounded.Settings),
    Tab("logs", "Логи", Icons.Rounded.Terminal),
)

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
        LoginScreen(state = state, onLogin = viewModel::login)
        return
    }
    MainScaffold(viewModel = viewModel, state = state)
}

@Composable
private fun MainScaffold(viewModel: AppViewModel, state: ru.qbernet.mobile.data.UiState) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "home"

    LaunchedEffect(state.notice) {
        val notice = state.notice
        if (!notice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(notice)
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
                        selected = route == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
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
                    onOpenServers = { navController.navigate("servers") },
                    onOpenAccount = { navController.navigate("account") },
                    onOpenLogs = { navController.navigate("logs") },
                )
            }
            composable("servers") {
                ServersScreen(
                    servers = state.servers,
                    selectedServerId = state.selectedServerId,
                    onSelect = viewModel::selectServer,
                    onRefreshPing = viewModel::pingServers,
                )
            }
            composable("account") {
                AccountScreen(
                    balance = state.balance,
                    subscription = state.subscription,
                    transactions = state.transactions,
                    paymentMethods = state.paymentMethods,
                    onRefresh = viewModel::refresh,
                    onTopUp = viewModel::topUp,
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
            composable("logs") {
                LogsScreen()
            }
        }
    }
}
