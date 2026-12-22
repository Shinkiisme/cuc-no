package com.debtflow.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.components.LocalBottomInset
import com.debtflow.app.ui.components.LocalPeople
import com.debtflow.app.ui.components.softShadow
import com.debtflow.app.ui.create.CreateSessionScreen
import com.debtflow.app.ui.incoming.IncomingPaymentsScreen
import com.debtflow.app.ui.ledger.LedgerHomeScreen
import com.debtflow.app.ui.person.PersonDetailScreen
import com.debtflow.app.ui.reconcile.ReconcileScreen
import com.debtflow.app.ui.settings.SettingsScreen
import com.debtflow.app.ui.theme.Canvas
import com.debtflow.app.ui.theme.CardSurface
import com.debtflow.app.ui.theme.CoralInk
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Iris
import com.debtflow.app.ui.theme.Muted

private data class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val Tabs = listOf(
    Tab("ledger", "Sổ thu", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
    Tab("incoming", "Tiền về", Icons.Outlined.NotificationsActive, Icons.Filled.NotificationsActive),
    Tab("settings", "Cài đặt", Icons.Outlined.Settings, Icons.Filled.Settings)
)
private const val CreateRoute = "create"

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DebtFlowApp(vm: DebtFlowViewModel = viewModel()) {
    val nav = rememberNavController()
    val navigator = remember(nav) { AppNavigator(nav) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val topLevel = route == CreateRoute || Tabs.any { it.route == route }
    val people by vm.people.collectAsStateWithLifecycle()
    val drafts by vm.pendingDrafts.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.background(Canvas).imePadding(),
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, shape = FieldShape) } },
        topBar = {
            if (!topLevel && route != null) {
                CenterAlignedTopAppBar(
                    title = { Text(if (route.startsWith("reconcile")) "Đối soát tiền về" else "Chi tiết người", style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        Surface(onClick = { navigator.back() }, shape = CircleShape, color = CardSurface,
                            modifier = Modifier.padding(start = 20.dp).size(48.dp).softShadow(CircleShape)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại", tint = Ink)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas, titleContentColor = Ink)
                )
            }
        },
        // Hidden while typing so the dock does not ride on top of the keyboard.
        bottomBar = { if (topLevel && !WindowInsets.isImeVisible) Dock(route, waiting = drafts.size, navigator::tab) }
    ) { padding ->
        CompositionLocalProvider(LocalPeople provides people, LocalBottomInset provides padding.calculateBottomPadding()) {
            NavHost(nav, startDestination = "ledger", modifier = Modifier.padding(top = padding.calculateTopPadding())) {
                composable("ledger") { LedgerHomeScreen(vm, navigator) }
                composable("create") { CreateSessionScreen(vm, navigator, onSaved = { navigator.tab("ledger") }) }
                composable("incoming") { IncomingPaymentsScreen(vm, navigator) }
                composable("settings") { SettingsScreen(vm, navigator) }
                composable("reconcile/{sessionId}/{paymentId}") { e ->
                    ReconcileScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("paymentId").orEmpty(), navigator)
                }
                composable("person/{sessionId}/{personId}") { e ->
                    PersonDetailScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("personId").orEmpty(), onDeleted = { navigator.back() })
                }
            }
        }
    }
}

/** Floating tabs plus the one add button; content scrolls away under the fade. */
@Composable
private fun Dock(route: String?, waiting: Int, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(Canvas.copy(alpha = 0f), Canvas))))
        Row(
            Modifier.fillMaxWidth().background(Canvas).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(Modifier.weight(1f).height(64.dp).softShadow(CircleShape), shape = CircleShape, color = CardSurface) {
                Row(Modifier.selectableGroup()) {
                    Tabs.forEach { tab ->
                        val on = route == tab.route
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(on, role = Role.Tab) { onSelect(tab.route) },
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BadgedBox(badge = {
                                if (waiting > 0 && tab.route == "incoming") Badge(containerColor = CoralInk, contentColor = CardSurface,
                                    modifier = Modifier.semantics { contentDescription = "$waiting khoản chờ xem" }) { Text("$waiting") }
                            }) {
                                Icon(if (on) tab.selectedIcon else tab.icon, contentDescription = null, tint = if (on) Ink else Muted, modifier = Modifier.size(24.dp))
                            }
                            Text(tab.label, style = MaterialTheme.typography.labelSmall, color = if (on) Ink else Muted, maxLines = 1)
                        }
                    }
                }
            }
            val creating = route == CreateRoute
            Surface(onClick = { onSelect(CreateRoute) }, shape = CircleShape, color = if (creating) Ink else Iris, contentColor = CardSurface,
                modifier = Modifier.size(64.dp).softShadow(CircleShape).semantics { contentDescription = "Tạo đơn"; role = Role.Tab; selected = creating }) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(28.dp)) }
            }
        }
    }
}
