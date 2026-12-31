package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AdminMonitoringScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EarthquakeDetailScreen
import com.example.ui.screens.EarthquakeListScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarCyanContainer
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextSecondary

object Routes {
    const val DASHBOARD = "dashboard"
    const val MAP = "map"
    const val EARTHQUAKES = "earthquakes"
    const val NOTIFICATIONS = "notifications"
    const val SETTINGS = "settings"
    const val ADMIN = "admin"
    const val ABOUT = "about"
    const val DETAIL = "earthquakes/{quakeId}"

    fun detail(quakeId: String) = "earthquakes/$quakeId"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomTab(Routes.DASHBOARD, "Beranda", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    BottomTab(Routes.MAP, "Peta", Icons.Filled.Map, Icons.Outlined.Map, "nav_map"),
    BottomTab(Routes.EARTHQUAKES, "Riwayat", Icons.Filled.History, Icons.Outlined.History, "nav_history"),
    BottomTab(Routes.NOTIFICATIONS, "Alert", Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_notifications"),
    BottomTab(Routes.SETTINGS, "Atur", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun QuakeMainScaffold(
    viewModel: QuakeViewModel,
    deepLinkQuakeId: String?,
    onDeepLinkConsumed: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = bottomTabs.any { it.route == currentRoute }

    val snackbarHostState = remember { SnackbarHostState() }
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    LaunchedEffect(feedback) {
        val msg = feedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    // Handle deep link from Android notification "Lihat Detail" action
    LaunchedEffect(deepLinkQuakeId) {
        if (!deepLinkQuakeId.isNullOrBlank()) {
            navController.navigate(Routes.detail(deepLinkQuakeId)) {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = SlateSurface,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = RadarCyan,
                                selectedTextColor = RadarCyan,
                                indicatorColor = RadarCyanContainer,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) },
                            onOpenMap = { navController.navigate(Routes.MAP) { launchSingleTop = true } },
                            onOpenHistory = { navController.navigate(Routes.EARTHQUAKES) { launchSingleTop = true } },
                            onOpenAdmin = { navController.navigate(Routes.ADMIN) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                            onOpenAbout = { navController.navigate(Routes.ABOUT) }
                        )
                    }
                    composable(Routes.MAP) {
                        MapScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }
                    composable(Routes.EARTHQUAKES) {
                        EarthquakeListScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }
                    composable(Routes.NOTIFICATIONS) {
                        NotificationsScreen(viewModel = viewModel)
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onSignOut = onSignOut
                        )
                    }
                    composable(Routes.ADMIN) {
                        AdminMonitoringScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.ABOUT) {
                        AboutScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("quakeId") { type = NavType.StringType })
                    ) { entry ->
                        val quakeId = entry.arguments?.getString("quakeId").orEmpty()
                        EarthquakeDetailScreen(
                            quakeId = quakeId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
