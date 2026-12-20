package com.nuvora.boost

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.feature.analyzer.AnalyzerScreen
import com.nuvora.boost.feature.analyzer.AnalyzerViewModel
import com.nuvora.boost.feature.apps.AppsScreen
import com.nuvora.boost.feature.apps.AppsViewModel
import com.nuvora.boost.feature.battery.BatteryScreen
import com.nuvora.boost.feature.battery.BatteryViewModel
import com.nuvora.boost.feature.dashboard.DashboardScreen
import com.nuvora.boost.feature.dashboard.DashboardViewModel
import com.nuvora.boost.feature.gaming.GamingScreen
import com.nuvora.boost.feature.gaming.GamingViewModel
import com.nuvora.boost.feature.history.HistoryScreen
import com.nuvora.boost.feature.history.HistoryViewModel
import com.nuvora.boost.feature.ram.RamScreen
import com.nuvora.boost.feature.ram.RamViewModel
import com.nuvora.boost.feature.settings.SettingsScreen
import com.nuvora.boost.feature.settings.SettingsViewModel
import com.nuvora.boost.feature.storage.StorageScreen
import com.nuvora.boost.feature.storage.StorageViewModel
import com.nuvora.boost.ui.SplashScreen

object NuvoraRoutes {
    const val SPLASH = "splash"
    const val DASHBOARD = "dashboard"
    const val RAM = "ram"
    const val STORAGE = "storage"
    const val BATTERY = "battery"
    const val APPS = "apps"
    const val GAMING = "gaming"
    const val ANALYZER = "analyzer"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        val container = (application as NuvoraApp).container

        setContent {
            NuvoraTheme {
                NuvoraAppShell(
                    container = container,
                    onOpenBatterySaverSettings = {
                        launchSafeIntent(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                    },
                    onOpenUsageAccessSettings = {
                        launchSafeIntent(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    onOpenAppDetailsSettings = { pkg ->
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", pkg, null)
                        }
                        launchSafeIntent(intent)
                    },
                    onRequestAppUninstall = { pkg ->
                        @Suppress("DEPRECATION")
                        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE).apply {
                            data = Uri.fromParts("package", pkg, null)
                            putExtra(Intent.EXTRA_RETURN_RESULT, false)
                        }
                        runCatching { startActivity(intent) }.onFailure {
                            val deleteIntent = Intent(Intent.ACTION_DELETE).apply {
                                data = Uri.fromParts("package", pkg, null)
                            }
                            launchSafeIntent(deleteIntent)
                        }
                    },
                    onOpenDoNotDisturbSettings = {
                        launchSafeIntent(Intent(Settings.ACTION_SOUND_SETTINGS))
                    },
                    onLaunchInstalledPackage = { pkg ->
                        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                        if (launchIntent != null) {
                            runCatching { startActivity(launchIntent) }
                        }
                    }
                )
            }
        }
    }

    private fun launchSafeIntent(intent: Intent) {
        runCatching {
            startActivity(intent)
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }
}

@Composable
private fun NuvoraAppShell(
    container: AppContainer,
    onOpenBatterySaverSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenAppDetailsSettings: (String) -> Unit,
    onRequestAppUninstall: (String) -> Unit,
    onOpenDoNotDisturbSettings: () -> Unit,
    onLaunchInstalledPackage: (String) -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomTabs = listOf(
        BottomNavTab(NuvoraRoutes.DASHBOARD, "Home", NuvoraIcons.Dashboard),
        BottomNavTab(NuvoraRoutes.RAM, "RAM", NuvoraIcons.Ram),
        BottomNavTab(NuvoraRoutes.STORAGE, "Storage", NuvoraIcons.Storage),
        BottomNavTab(NuvoraRoutes.BATTERY, "Battery", NuvoraIcons.Battery),
        BottomNavTab(NuvoraRoutes.APPS, "Apps", NuvoraIcons.Apps)
    )

    val showBottomBar = currentRoute != null && currentRoute != NuvoraRoutes.SPLASH

    Scaffold(
        containerColor = NuvoraColors.DeepNavyBg,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = NuvoraColors.SurfaceNavy,
                    tonalElevation = 0.dp
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NuvoraColors.CyanAccent,
                                selectedTextColor = NuvoraColors.CyanAccent,
                                indicatorColor = NuvoraColors.CyanMuted,
                                unselectedIconColor = NuvoraColors.TextMuted,
                                unselectedTextColor = NuvoraColors.TextMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = NuvoraRoutes.SPLASH,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(NuvoraRoutes.SPLASH) {
                SplashScreen(
                    onFinished = {
                        navController.navigate(NuvoraRoutes.DASHBOARD) {
                            popUpTo(NuvoraRoutes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(NuvoraRoutes.DASHBOARD) {
                val dashboardVm: DashboardViewModel = viewModel(
                    factory = DashboardViewModel.Factory(
                        monitorRepository = container.monitorRepository,
                        settingsRepository = container.settingsRepository,
                        historyRepository = container.historyRepository
                    )
                )
                DashboardScreen(
                    viewModel = dashboardVm,
                    onNavigateToRam = { navController.navigate(NuvoraRoutes.RAM) },
                    onNavigateToStorage = { navController.navigate(NuvoraRoutes.STORAGE) },
                    onNavigateToBattery = { navController.navigate(NuvoraRoutes.BATTERY) },
                    onNavigateToApps = { navController.navigate(NuvoraRoutes.APPS) },
                    onNavigateToGaming = { navController.navigate(NuvoraRoutes.GAMING) },
                    onNavigateToAnalyzer = { navController.navigate(NuvoraRoutes.ANALYZER) },
                    onNavigateToHistory = { navController.navigate(NuvoraRoutes.HISTORY) },
                    onNavigateToSettings = { navController.navigate(NuvoraRoutes.SETTINGS) },
                    onOpenSystemBatterySaver = onOpenBatterySaverSettings
                )
            }

            composable(NuvoraRoutes.RAM) {
                val ramVm: RamViewModel = viewModel(
                    factory = RamViewModel.Factory(
                        monitorRepository = container.monitorRepository,
                        settingsRepository = container.settingsRepository
                    )
                )
                RamScreen(
                    viewModel = ramVm,
                    onBack = { navController.popBackStack() },
                    onNavigateToApps = { navController.navigate(NuvoraRoutes.APPS) }
                )
            }

            composable(NuvoraRoutes.STORAGE) {
                val storageVm: StorageViewModel = viewModel(
                    factory = StorageViewModel.Factory(
                        monitorRepository = container.monitorRepository,
                        storageCleanerRepository = container.storageCleanerRepository,
                        settingsRepository = container.settingsRepository,
                        historyRepository = container.historyRepository
                    )
                )
                StorageScreen(
                    viewModel = storageVm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NuvoraRoutes.BATTERY) {
                val batteryVm: BatteryViewModel = viewModel(
                    factory = BatteryViewModel.Factory(
                        monitorRepository = container.monitorRepository,
                        settingsRepository = container.settingsRepository
                    )
                )
                BatteryScreen(
                    viewModel = batteryVm,
                    onBack = { navController.popBackStack() },
                    onOpenBatterySaverSettings = onOpenBatterySaverSettings
                )
            }

            composable(NuvoraRoutes.APPS) {
                val appsVm: AppsViewModel = viewModel(
                    factory = AppsViewModel.Factory(
                        appManagerRepository = container.appManagerRepository,
                        settingsRepository = container.settingsRepository
                    )
                )
                AppsScreen(
                    viewModel = appsVm,
                    onBack = { navController.popBackStack() },
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                    onOpenAppSettings = onOpenAppDetailsSettings,
                    onRequestUninstall = onRequestAppUninstall,
                    onNavigateToStorage = { navController.navigate(NuvoraRoutes.STORAGE) }
                )
            }

            composable(NuvoraRoutes.GAMING) {
                val gamingVm: GamingViewModel = viewModel(
                    factory = GamingViewModel.Factory(
                        monitorRepository = container.monitorRepository,
                        appManagerRepository = container.appManagerRepository,
                        settingsRepository = container.settingsRepository,
                        historyRepository = container.historyRepository
                    )
                )
                GamingScreen(
                    viewModel = gamingVm,
                    onBack = { navController.popBackStack() },
                    onOpenDoNotDisturbSettings = onOpenDoNotDisturbSettings,
                    onLaunchPackage = onLaunchInstalledPackage
                )
            }

            composable(NuvoraRoutes.ANALYZER) {
                val analyzerVm: AnalyzerViewModel = viewModel(
                    factory = AnalyzerViewModel.Factory(
                        monitorRepository = container.monitorRepository,
                        settingsRepository = container.settingsRepository,
                        historyRepository = container.historyRepository
                    )
                )
                AnalyzerScreen(
                    viewModel = analyzerVm,
                    onBack = { navController.popBackStack() },
                    onNavigateToRam = { navController.navigate(NuvoraRoutes.RAM) },
                    onNavigateToStorage = { navController.navigate(NuvoraRoutes.STORAGE) },
                    onNavigateToBattery = { navController.navigate(NuvoraRoutes.BATTERY) },
                    onNavigateToApps = { navController.navigate(NuvoraRoutes.APPS) },
                    onNavigateToGaming = { navController.navigate(NuvoraRoutes.GAMING) },
                    onOpenBatterySaverSettings = onOpenBatterySaverSettings
                )
            }

            composable(NuvoraRoutes.HISTORY) {
                val historyVm: HistoryViewModel = viewModel(
                    factory = HistoryViewModel.Factory(
                        historyRepository = container.historyRepository
                    )
                )
                HistoryScreen(
                    viewModel = historyVm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(NuvoraRoutes.SETTINGS) {
                val settingsVm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        settingsRepository = container.settingsRepository,
                        historyRepository = container.historyRepository,
                        monitorRepository = container.monitorRepository
                    )
                )
                SettingsScreen(
                    viewModel = settingsVm,
                    onBack = { navController.popBackStack() },
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings
                )
            }
        }
    }
}
