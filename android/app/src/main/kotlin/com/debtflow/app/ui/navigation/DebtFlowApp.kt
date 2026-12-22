package com.debtflow.app.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.components.LocalBottomInset
import com.debtflow.app.ui.components.LocalBowlMotion
import com.debtflow.app.ui.components.LocalPeople
import com.debtflow.app.ui.components.PaidMomentOverlay
import com.debtflow.app.ui.create.CreateSessionScreen
import com.debtflow.app.ui.incoming.IncomingPaymentsScreen
import com.debtflow.app.ui.ledger.LedgerHomeScreen
import com.debtflow.app.ui.person.PersonDetailScreen
import com.debtflow.app.ui.reconcile.ReconcileScreen
import com.debtflow.app.ui.settings.SettingsScreen
import com.debtflow.app.ui.theme.Cobalt
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LocalTable
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.app.ui.theme.Sun
import com.debtflow.app.ui.theme.tableColor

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

@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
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
    val order by vm.currentSessionId.collectAsStateWithLifecycle()
    val orders by vm.sessions.collectAsStateWithLifecycle()
    val paid by vm.paid.collectAsStateWithLifecycle()
    val table by animateColorAsState(tableColor(orders.sortedBy { it.createdAtMillis }.indexOfFirst { it.id == order }), tween(500), label = "table")

    Scaffold(
        modifier = Modifier.background(Porcelain).imePadding(),
        containerColor = Porcelain,
        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, shape = FieldShape) } },
        // Hidden while typing so the dock does not ride on top of the keyboard.
        bottomBar = { if (topLevel && !WindowInsets.isImeVisible) Dock(route, waiting = drafts.size, table, navigator::tab) }
    ) { padding ->
        CompositionLocalProvider(LocalPeople provides people, LocalBottomInset provides padding.calculateBottomPadding(), LocalTable provides table) {
            SharedTransitionLayout {
                NavHost(nav, startDestination = "ledger", enterTransition = { fadeIn(tween(260)) }, exitTransition = { fadeOut(tween(200)) }) {
                    // A bowl on the tray and the big bowl on the person's page are the same bowl.
                    fun NavGraphBuilder.screen(route: String, content: @Composable (NavBackStackEntry) -> Unit) = composable(route) { e ->
                        val motion: @Composable (String) -> Modifier = { id -> Modifier.sharedElement(rememberSharedContentState("bowl-$id"), this@composable) }
                        CompositionLocalProvider(LocalBowlMotion provides motion) { content(e) }
                    }
                    screen("ledger") { LedgerHomeScreen(vm, navigator) }
                    screen(CreateRoute) { CreateSessionScreen(vm, navigator, onSaved = { navigator.tab("ledger") }) }
                    screen("incoming") { IncomingPaymentsScreen(vm, navigator) }
                    screen("settings") { SettingsScreen(vm, navigator) }
                    screen("reconcile/{sessionId}/{paymentId}") { e ->
                        ReconcileScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("paymentId").orEmpty(), navigator)
                    }
                    screen("person/{sessionId}/{personId}") { e ->
                        PersonDetailScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("personId").orEmpty(), onBack = { navigator.back() })
                    }
                }
            }
        }
    }
    CompositionLocalProvider(LocalPeople provides people, LocalTable provides table) { paid?.let { PaidMomentOverlay(it, vm::paidShown) } }
}

/** Floating tabs plus the one add button; content scrolls away under the fade. */
@Composable
private fun Dock(route: String?, waiting: Int, table: Color, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(Porcelain.copy(alpha = 0f), Porcelain))))
        Row(
            Modifier.fillMaxWidth().background(Porcelain).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BoxWithConstraints(Modifier.weight(1f).height(66.dp).background(Ink, CircleShape).padding(6.dp)) {
                val slot = maxWidth / Tabs.size
                val at = Tabs.indexOfFirst { it.route == route }
                val x by animateDpAsState(slot * at.coerceAtLeast(0), spring(0.7f, 380f), label = "tab")
                val seen by animateFloatAsState(if (at < 0) 0f else 1f, label = "tab seen")
                Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(slot, maxHeight).graphicsLayer { alpha = seen }.background(table, CircleShape))
                Row(Modifier.selectableGroup()) {
                    Tabs.forEach { tab ->
                        val on = route == tab.route
                        val tint by animateColorAsState(if (on) Ink else Porcelain, label = "tab ink")
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(on, role = Role.Tab) { onSelect(tab.route) },
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BadgedBox(badge = {
                                if (waiting > 0 && tab.route == "incoming") Badge(containerColor = Sun, contentColor = Ink,
                                    modifier = Modifier.semantics { contentDescription = "$waiting khoản chờ xem" }) { Text("$waiting") }
                            }) {
                                Icon(if (on) tab.selectedIcon else tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp))
                            }
                            Text(tab.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                        }
                    }
                }
            }
            val creating = route == CreateRoute
            Surface(onClick = { onSelect(CreateRoute) }, shape = CircleShape, color = if (creating) Ink else Cobalt, contentColor = Porcelain,
                modifier = Modifier.size(66.dp).semantics { contentDescription = "Tạo đơn"; role = Role.Tab; selected = creating }) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(28.dp)) }
            }
        }
    }
}
