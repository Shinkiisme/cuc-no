package com.debtflow.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.create.CreateSessionScreen
import com.debtflow.app.ui.incoming.IncomingPaymentsScreen
import com.debtflow.app.ui.ledger.LedgerHomeScreen
import com.debtflow.app.ui.person.PersonDetailScreen
import com.debtflow.app.ui.reconcile.ReconcileScreen
import com.debtflow.app.ui.settings.SettingsScreen
import com.debtflow.app.ui.theme.Canvas
import com.debtflow.app.ui.theme.CardSurface
import com.debtflow.app.ui.theme.Emerald
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Mint
import com.debtflow.app.ui.theme.Muted

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val Tabs = listOf(
    Tab("ledger", "Sổ thu", Icons.AutoMirrored.Outlined.MenuBook),
    Tab("create", "Tạo đơn", Icons.Outlined.AddCircleOutline),
    Tab("incoming", "Tiền về", Icons.Outlined.NotificationsActive),
    Tab("settings", "Cài đặt", Icons.Outlined.Settings)
)

/** Navigation callbacks shared by every screen. */
class AppNavigator(private val nav: NavHostController) {
    fun reconcile(sessionId: String, paymentId: String) = nav.navigate("reconcile/$sessionId/$paymentId")
    fun person(sessionId: String, personId: String) = nav.navigate("person/$sessionId/$personId")
    fun tab(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    fun back() = nav.popBackStack()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtFlowApp(vm: DebtFlowViewModel = viewModel()) {
    val nav = rememberNavController()
    val navigator = remember(nav) { AppNavigator(nav) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val topLevel = Tabs.any { it.route == route }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (!topLevel && route != null) {
                TopAppBar(
                    title = { Text(if (route.startsWith("reconcile")) "Đối soát tiền về" else "Chi tiết người", color = Ink) },
                    navigationIcon = {
                        IconButton(onClick = { navigator.back() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại", tint = Ink)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas)
                )
            }
        },
        bottomBar = {
            if (topLevel) {
                NavigationBar(containerColor = CardSurface) {
                    Tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { navigator.tab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Emerald, selectedTextColor = Emerald, indicatorColor = Mint,
                                unselectedIconColor = Muted, unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(nav, startDestination = "ledger", modifier = Modifier.padding(padding)) {
            composable("ledger") { LedgerHomeScreen(vm, navigator) }
            composable("create") { CreateSessionScreen(vm, onSaved = { navigator.tab("ledger") }) }
            composable("incoming") { IncomingPaymentsScreen(vm, navigator) }
            composable("settings") { SettingsScreen(vm, navigator) }
            composable("reconcile/{sessionId}/{paymentId}") { e ->
                ReconcileScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("paymentId").orEmpty(), navigator)
            }
            composable("person/{sessionId}/{personId}") { e ->
                PersonDetailScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("personId").orEmpty())
            }
        }
    }
}
