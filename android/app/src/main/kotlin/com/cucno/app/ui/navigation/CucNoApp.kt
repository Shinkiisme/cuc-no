package com.cucno.app.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cucno.app.MoneyAlerts
import com.cucno.app.SpentAsk
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.components.LocalBottomInset
import com.cucno.app.ui.components.LocalCalm
import com.cucno.app.ui.components.LocalLooks
import com.cucno.app.ui.components.LocalPeople
import com.cucno.app.ui.components.PaidMomentOverlay
import com.cucno.app.ui.components.Symbol
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.Toast
import com.cucno.app.ui.components.dress
import com.cucno.app.ui.components.isTyping
import com.cucno.app.ui.components.squash
import com.cucno.app.ui.components.watched
import com.cucno.app.ui.create.CreateSessionScreen
import com.cucno.app.ui.incoming.IncomingPaymentsScreen
import com.cucno.app.ui.ledger.LedgerHomeScreen
import com.cucno.app.ui.ledger.SpendScreen
import com.cucno.app.ui.ledger.SpentScan
import com.cucno.app.ui.sendGroupPicture
import com.cucno.app.ui.month.MonthScreen
import com.cucno.app.ui.person.PersonDetailScreen
import com.cucno.app.ui.reconcile.ReconcileScreen
import com.cucno.app.ui.scan.ScanScreen
import com.cucno.app.ui.settings.SettingsScreen
import com.cucno.app.ui.theme.Card
import com.cucno.app.ui.theme.ChiliSolid
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Hairline
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.Table
import com.cucno.app.ui.turn.TurnScreen
import com.cucno.core.domain.model.Spent
import java.time.YearMonth
import kotlinx.coroutines.flow.first

const val CreateRoute = "create"

private class Tab(val route: String, val label: String, val symbol: () -> Symbol)

private val Tabs = listOf(
    Tab("ledger", "Sổ nợ") { Symbols.Ledger },
    Tab("incoming", "Tiền về") { Symbols.Incoming },
    Tab("settings", "Cài đặt") { Symbols.Settings },
    Tab(CreateRoute, "Tạo đơn") { Symbols.Add }
)

/** Navigation callbacks shared by every screen. */
class AppNavigator(private val nav: NavHostController) {
    fun reconcile(sessionId: String, paymentId: String) = nav.navigate("reconcile/${Uri.encode(sessionId)}/${Uri.encode(paymentId)}")
    fun person(sessionId: String, personId: String) = nav.navigate("person/${Uri.encode(sessionId)}/${Uri.encode(personId)}")
    fun spend(sessionId: String) = nav.navigate("spend/${Uri.encode(sessionId)}")
    fun scan() = nav.navigate("scan")
    fun dishes() = nav.navigate("dishes")
    fun turn() = nav.navigate("turn")
    fun month(month: YearMonth) = nav.navigate("month/$month")
    fun tab(route: String, fresh: Boolean = false) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = !fresh }
        launchSingleTop = true
        restoreState = !fresh
    }
    fun back() = nav.popBackStack()
}

@Composable
fun CucNoApp(sharedText: String?, sharedImage: Uri?, alert: Intent?, vm: CucNoViewModel = viewModel(), onSharedTaken: () -> Unit) {
    val nav = rememberNavController()
    val navigator = remember(nav) { AppNavigator(nav) }
    LaunchedEffect(sharedText, sharedImage) {
        if (sharedText == null && sharedImage == null) return@LaunchedEffect
        vm.openShared(sharedText, sharedImage)
        navigator.tab(CreateRoute, fresh = true)
        onSharedTaken()
    }
    val context = LocalContext.current
    var spentFor by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(alert) {
        val intent = alert ?: return@LaunchedEffect
        val at = intent.getLongExtra(SpentAsk.AT, 0)
        when (intent.action) {
            MoneyAlerts.OPEN_INCOMING -> navigator.tab("incoming", fresh = true)
            SpentAsk.OPEN_SESSION -> {
                intent.getStringExtra(SpentAsk.SESSION)?.takeIf(String::isNotEmpty)?.let(vm::selectSession)
                navigator.tab("ledger", fresh = true)
            }
            SpentAsk.OPEN_WHO -> intent.getLongExtra(SpentAsk.AMOUNT, 0).takeIf { it > 0 }?.let {
                // The page offers it from here on, so nothing is lost by taking the notification away.
                vm.settings.spent = Spent(it, at)
                SpentAsk(context).dismiss(at)
                spentFor = it
            }
            SpentAsk.OPEN_PICTURE -> {
                val id = intent.getStringExtra(SpentAsk.SESSION).orEmpty()
                vm.selectSession(id)
                navigator.tab("ledger", fresh = true)
                SpentAsk(context).dismiss(at)
                try {
                    val summary = vm.repository.observeSessionSummary(id).first()
                    if (summary == null || !sendGroupPicture(context, vm.settings, summary)) vm.notify("Không còn gì để gửi")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    vm.notify("Chưa gửi được ảnh. Thử lại.")
                }
            }
        }
        onSharedTaken()
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val topLevel = Tabs.any { it.route == route }
    val people by vm.everyone.collectAsStateWithLifecycle()
    val drafts by vm.pendingDrafts.collectAsStateWithLifecycle()
    val paid by vm.paid.collectAsStateWithLifecycle()
    // Whoever is new gets dressed once and keeps that look until the user changes it.
    val looks = remember(people, vm.settings.looks) { if (people.isEmpty()) vm.settings.looks else dress(people.map { it.id }, vm.settings.looks) }
    LaunchedEffect(looks) { if (looks.isNotEmpty() && looks != vm.settings.looks) vm.settings.saveLooks(looks) }

    CompositionLocalProvider(LocalPeople provides people, LocalLooks provides looks, LocalCalm provides vm.settings.calm) { Scaffold(
        modifier = Modifier.watched().background(Table).then(if (LocalWindowInfo.current.isWindowFocused) Modifier.imePadding() else Modifier),
        containerColor = Table,
        snackbarHost = { SnackbarHost(snackbar) { Toast(it.visuals.message) } },
        // Hidden while typing so the dock does not ride on the keyboard.
        bottomBar = { if (topLevel && !isTyping()) Dock(route, waiting = drafts.size, navigator::tab) }
    ) { padding ->
        CompositionLocalProvider(LocalBottomInset provides padding.calculateBottomPadding()) {
            NavHost(nav, startDestination = "ledger", enterTransition = { fadeIn(tween(260)) }, exitTransition = { fadeOut(tween(200)) }) {
                composable("ledger") { LedgerHomeScreen(vm, navigator) }
                composable(CreateRoute) { CreateSessionScreen(vm, navigator, onSaved = { navigator.tab("ledger") }) }
                composable("incoming") { IncomingPaymentsScreen(vm, navigator) }
                composable("settings") { SettingsScreen(vm, navigator) }
                composable("reconcile/{sessionId}/{paymentId}") { e ->
                    ReconcileScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("paymentId").orEmpty(), navigator)
                }
                composable("spend/{sessionId}") { e -> SpendScreen(vm, e.arguments?.getString("sessionId").orEmpty(), navigator) }
                composable("scan") { ScanScreen(vm, navigator) }
                composable("dishes") { ScanScreen(vm, navigator, dishes = true) }
                composable("turn") { TurnScreen(vm, navigator) }
                composable("month/{month}") { e -> MonthScreen(vm, YearMonth.parse(e.arguments?.getString("month")), navigator) }
                composable("person/{sessionId}/{personId}") { e ->
                    PersonDetailScreen(vm, e.arguments?.getString("sessionId").orEmpty(), e.arguments?.getString("personId").orEmpty(), navigator)
                }
            }
        }
    }
    paid?.let { PaidMomentOverlay(it, vm::paidShown) }
    spentFor?.let { SpentScan(vm, navigator, it) { spentFor = null } } }
}

/** Who stands where: the open one is awake and taller, the others sleep. */
@Composable
private fun Dock(route: String?, waiting: Int, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Card)) {
        HorizontalDivider(color = Hairline)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp).selectableGroup()) {
            Tabs.forEach { tab ->
                val on = route == tab.route
                val touch = remember { MutableInteractionSource() }
                val up = animateFloatAsState(if (on) 1f else 0f, spring(0.38f, 420f), label = "tab up")
                Column(
                    Modifier.weight(1f).clip(FieldShape).selectable(on, touch, LocalIndication.current, role = Role.Tab) { onSelect(tab.route) }.padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BadgedBox(badge = {
                        if (waiting > 0 && tab.route == "incoming") Badge(containerColor = ChiliSolid, contentColor = Color.White,
                            modifier = Modifier.semantics { contentDescription = "$waiting khoản chờ xem" }) { Text("$waiting") }
                    }) {
                        SymbolIcon(tab.symbol(), 38.dp, Modifier.squash(touch).graphicsLayer {
                            val s = 0.88f + up.value * 0.2f
                            scaleX = s; scaleY = s; translationY = -up.value * 2.dp.toPx(); transformOrigin = TransformOrigin(0.5f, 0.92f)
                        }, awake = on)
                    }
                    Text(tab.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold), color = if (on) Ink else Muted, maxLines = 1)
                }
            }
        }
    }
}
