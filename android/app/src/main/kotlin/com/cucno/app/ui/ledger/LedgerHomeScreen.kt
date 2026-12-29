package com.cucno.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.R
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.SessionData
import com.cucno.app.ui.Tone
import com.cucno.app.ui.components.AppCard
import com.cucno.app.ui.components.Buddy
import com.cucno.app.ui.components.Button
import com.cucno.app.ui.components.Callout
import com.cucno.app.ui.components.CloseUp
import com.cucno.app.ui.components.ConfirmDialog
import com.cucno.app.ui.components.Crowd
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.ListCard
import com.cucno.app.ui.components.ListRow
import com.cucno.app.ui.components.Loading
import com.cucno.app.ui.components.LocalBottomInset
import com.cucno.app.ui.components.LocalLooks
import com.cucno.app.ui.components.LooseMoney
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.NameDialog
import com.cucno.app.ui.components.Offer
import com.cucno.app.ui.components.PersonBuddy
import com.cucno.app.ui.components.RollingMoney
import com.cucno.app.ui.components.Seat
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.SenderPicture
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.Stage
import com.cucno.app.ui.components.StatusChip
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.TableTitle
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.VndText
import com.cucno.app.ui.components.Wrap
import com.cucno.app.ui.components.cta
import com.cucno.app.ui.components.rememberCrowd
import com.cucno.app.ui.components.toEdges
import com.cucno.app.ui.components.toneColors
import com.cucno.app.ui.canRepeat
import com.cucno.app.ui.nextPayer
import com.cucno.app.ui.usualCrowd
import com.cucno.app.ui.groupMessage
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.navigation.CreateRoute
import com.cucno.app.ui.moneyIn
import com.cucno.app.ui.orderStatus
import com.cucno.app.ui.sendGroupPicture
import com.cucno.app.ui.settings.UpdateOffer
import com.cucno.app.ui.standing
import com.cucno.app.ui.theme.CardShape
import com.cucno.app.ui.theme.ChiliInk
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.LeafInk
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.SunInk
import com.cucno.app.ui.theme.SunWash
import com.cucno.app.ui.theme.TabularNumbers
import com.cucno.app.ui.turn.TurnOffer
import com.cucno.core.domain.model.CollectionSession
import com.cucno.core.domain.model.GroupLedger
import com.cucno.core.domain.model.ListenerConnectionState
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.PaymentSource
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.PersonBalanceSummary
import com.cucno.core.domain.model.PersonLedgerState
import com.cucno.core.domain.model.TICKED
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun LedgerHomeScreen(vm: CucNoViewModel, nav: AppNavigator) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val currentId by vm.currentSessionId.collectAsStateWithLifecycle()
    val data by vm.currentData.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val recap by vm.monthToShow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val health by vm.health.snapshot.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshListenerPermission(); vm.checkUpdate() }

    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var repeating by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val current = data
    val session = current?.summary?.session
    if (renaming && session != null) NameDialog("Đổi tên đơn", "Tên đơn", session.title, { renaming = false }) { vm.renameSession(session.id, it) }
    if (deleting && session != null) ConfirmDialog("Xóa đơn này?",
        "Nợ và tiền về trong “${session.title}” sẽ mất hẳn.",
        "Xóa đơn", { deleting = false }) { vm.deleteSession(session) }
    val repeat = { session?.let { vm.repeatOrder(it.id); nav.tab(CreateRoute) } ?: Unit }
    if (repeating) ConfirmDialog("Đang có đơn viết dở", "Làm lại đơn này thì đơn đó mất.", "Làm lại", { repeating = false }, repeat)

    val crowd = rememberCrowd(session?.id)
    // Another order starts at its top, and its people walk in.
    key(session?.id) { SheetScreen(header = {
        if (current != null) OrderHeader(current, sessions, orders.associate { it.session.id to orderStatus(it) }, crowd, onSelect = vm::selectSession,
            onRepeat = if (current.summary.canRepeat()) ({ if (vm.split.value.isBlank) repeat() else repeating = true }) else null,
            onMonth = { nav.month(YearMonth.from(Instant.ofEpochMilli(current.summary.session.createdAtMillis).atZone(ZoneId.systemDefault()))) },
            onRename = { renaming = true }, onDelete = { deleting = true },
            onMoney = { nav.reconcile(it.sessionId, it.id) }) { nav.person(current.summary.session.id, it) }
        else {
            TableTitle(stringResource(R.string.app_name))
            if (loaded && sessions.isEmpty()) Alone()
        }
    }) {
        if (vm.settings.spent != null) item { SpentOffer(vm, nav) }
        val d = data
        if (d == null) {
            item {
                if (loaded && sessions.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Chưa ai nợ ai", style = MaterialTheme.typography.headlineSmall, color = Ink, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
                    Text("Ứng tiền cho nhóm thì ghi vào đây.\nAi nợ nhiều thì to.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
                    MainButton(onClick = { nav.tab("create") }) { Text("Tạo đơn") }
                    TextButton(onClick = vm::openExample, modifier = Modifier.cta()) { Text("Xem thử") }
                } else Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { Loading() }
            }
            return@SheetScreen
        }
        recap?.takeIf { vm.settings.recapSeen != "$it" }?.let { month -> item {
            Offer("Tháng ${month.monthValue}, ai cục nhất?", "Có ảnh gửi nhóm", "Xem", { nav.month(month) }) { Buddy(2, 50.dp) }
        } }
        val names = people.associateBy { it.id }
        val group = d.summary.group
        val rows = d.summary.personSummaries.sortedByDescending { it.remainingVnd }
        val waiting = d.summary.unassignedInScopePayments
        val sendAll = {
            if (!sending) {
                sending = true
                rows.filter { it.state == PersonLedgerState.AMBIGUOUS_PENDING }.takeIf { it.isNotEmpty() }
                    ?.let { vm.notify("Chưa nhắc ${it.joinToString { p -> p.person.displayName }}: có tiền chưa rõ của ai") }
                scope.launch {
                    try {
                        if (!sendGroupPicture(context, vm.settings, d.summary)) vm.notify("Không còn gì để gửi")
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        vm.notify("Chưa gửi được ảnh. Thử lại.")
                    } finally {
                        sending = false
                    }
                }
            }
            Unit
        }
        if (group != null) groupOrder(vm, nav, d, group, crowd, busy)
        else item {
            val most = rows.firstOrNull { it.remainingVnd > 0 }
            val first = waiting.firstOrNull()
            val open = rows.filter { it.remainingVnd > 0 }
            // Nobody stands out, so nobody has to be asked alone.
            val same = open.size > 1 && open.all { it.remainingVnd == open[0].remainingVnd && it.canRemindIndividually }
            Lead(
                when {
                    first != null -> "${first.senderName ?: "Ai đó"} gửi ${MoneyVnd.formatVnd(first.amountVnd)}"
                    same -> "Ai cũng nợ ${MoneyVnd.formatVnd(open[0].remainingVnd)}"
                    most != null -> "${most.person.displayName} nợ nhiều nhất"
                    rows.isEmpty() -> "Chưa có khoản nào"
                    else -> "Không ai còn nợ ai"
                }, crowd,
                when { first != null -> "Của ai?"; same -> "Gửi vào nhóm"; most != null -> "Nhắc ${most.person.displayName}"; else -> null },
                onAction = { if (first != null) nav.reconcile(first.sessionId, first.id) else if (same) sendAll() else if (most != null) nav.person(d.summary.session.id, most.person.id) },
                onAdd = { nav.spend(d.summary.session.id) }
            )
        }
        // Whoever is behind on the bills pays the next one.
        if (vm.updater.found?.let { it.name != vm.updater.putOff } == true) item { UpdateOffer(vm, canWait = true) }
        else if (health.state == ListenerConnectionState.NOT_ENABLED && !vm.settings.listenHintSeen) item { ListenOffer(vm, nav) }
        else nextPayer(orders, usualCrowd(orders).map { it.id } + ME)?.let { id -> item { TurnOffer(id, vm, nav) } }
        items(waiting.drop(1), key = { "u-" + it.id }) { p ->
            WaitingMoney("${p.senderName ?: "Ai đó"} gửi ${MoneyVnd.formatVnd(p.amountVnd)}",
                if (p.assignedPersonId != null) "Của ${names[p.assignedPersonId]?.displayName ?: "ai đó"}, chưa chọn khoản" else "Chưa rõ của ai"
            ) { nav.reconcile(p.sessionId, p.id) }
        }
        if (d.summary.pendingReviewPayments.isNotEmpty()) item {
            Callout(Tone.Pending, "${d.summary.pendingReviewPayments.size} khoản tiền chờ bạn xem ở dưới")
        }
        if (group == null && rows.isNotEmpty()) {
            item {
                val payTo = vm.settings.payTo(d.summary.session.payerName)
                val message = groupMessage(d.summary, payTo)
                SectionHeader("Từng người") {
                    if (message != null) TextButton(onClick = sendAll) { Text("Gửi cả nhóm") }
                }
            }
            item { ListCard(rows) { ps -> PersonRow(ps) { nav.person(d.summary.session.id, ps.person.id) } } }
        }
        if (d.moneyIn.isNotEmpty()) {
            item { SectionHeader("Tiền về") }
            item { ListCard(d.moneyIn) { p -> PaymentRow(p, d, names) { nav.reconcile(p.sessionId, p.id) } } }
        }
        item { SectionHeader("Nhật ký") }
        item {
            AppCard {
                d.events.take(10).forEach { e ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(eventLabel(e.eventType), style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                        MutedText(time(e.createdAtMillis))
                    }
                }
            }
        }
    } }
}

/** Nobody owes anything yet, so somebody stands around. */
@Composable
private fun Alone() {
    val crowd = remember { Crowd(closeUp = true) }
    Text(crowd.line, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(start = 4.dp).clearAndSetSemantics {})
    CloseUp(crowd, Seat("nobody", "Bạn này", 9, 0, "", paid = false), Modifier.height(240.dp).toEdges())
}

@Composable
private fun OrderHeader(
    d: SessionData, orders: List<CollectionSession>, status: Map<String, String>, crowd: Crowd, onSelect: (String) -> Unit, onRepeat: (() -> Unit)?, onMonth: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit,
    onMoney: (Payment) -> Unit, onPerson: (String) -> Unit
) {
    val s = d.summary
    val extra = s.pendingScopeUnallocatedVnd > 0 || s.overpaymentSurplusVnd > 0
    Row(verticalAlignment = Alignment.Top) {
        OrderName(s.session, orders, status, onSelect, Modifier.weight(1f))
        var menu by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menu = true }) { SymbolIcon(Symbols.More, 40.dp, description = "Tùy chọn đơn") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (onRepeat != null) DropdownMenuItem(text = { Text("Làm lại đơn này") }, onClick = { menu = false; onRepeat() })
                DropdownMenuItem(text = { Text("Tổng kết tháng") }, onClick = { menu = false; onMonth() })
                DropdownMenuItem(text = { Text("Đổi tên đơn") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Xóa đơn", color = ChiliInk) }, onClick = { menu = false; onDelete() })
            }
        }
    }
    val g = s.group
    Column(Modifier.padding(horizontal = 4.dp)) {
        val total = MoneyVnd.formatVnd(s.totalObligationsVnd)
        val (words, left) = g?.standing() ?: ("Còn " to s.groupRemainingVnd)
        BoxWithConstraints {
            if (left > 0 || s.totalObligationsVnd == 0L) RollingMoney(left, MaterialTheme.typography.displayLarge, Ink, maxWidth, prefix = words) { crowd.say("Con số cũng nằm.") }
            else Text(when { g == null -> "Đủ rồi"; g.transfers.isEmpty() -> "Hết nợ"; else -> "Tôi xong" }, style = MaterialTheme.typography.displayLarge, color = Ink)
        }
        Text(if (g != null) (g.payers.singleOrNull()?.let { "${g.name(it)} ứng" } ?: "Cả nhóm chi") + " $total"
            else if (s.groupRemainingVnd > 0 && s.allocatedTotalVnd > 0) "${s.session.payerName} ứng $total, đã thu ${MoneyVnd.formatVnd(s.allocatedTotalVnd)}" else "${s.session.payerName} ứng $total",
            style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers), color = Muted)
        if (extra) Wrap(gap = 18.dp) {
            // What each person owes counts only money already given to somebody, so this is why they can add up to more than the figure above.
            if (s.pendingScopeUnallocatedVnd > 0) Figure("Chưa rõ của ai", s.pendingScopeUnallocatedVnd)
            if (s.overpaymentSurplusVnd > 0) Figure("Trả dư", s.overpaymentSurplusVnd)
        }
    }
    val looks = LocalLooks.current
    val seats = g?.let { groupSeats(it, looks) } ?: s.personSummaries.filter { it.totalOwedVnd > 0 || it.surplusVnd > 0 }.sortedByDescending { it.remainingVnd }.mapNotNull { ps ->
        val status = MainUiFormatting.personStatus(ps).text
        // Somebody just added has no look for one frame; then they drop in.
        val look = looks[ps.person.id] ?: return@mapNotNull null
        Seat(ps.person.id, ps.person.displayName, look, ps.remainingVnd, when {
            ps.remainingVnd > 0 -> MainUiFormatting.shortVnd(ps.remainingVnd)
            ps.state == PersonLedgerState.OVERPAID_SURPLUS -> "dư ${MainUiFormatting.shortVnd(ps.surplusVnd)}"
            else -> "xong"
        }, description = "${ps.person.displayName}, $status" + if (ps.remainingVnd > 0 && !status.startsWith("Còn")) ", còn ${MoneyVnd.formatVnd(ps.remainingVnd)}" else "")
    }
    val waiting = s.unassignedInScopePayments.firstOrNull()
    // What is left of the screen after the figures above and the first lines of the sheet below.
    val density = LocalDensity.current
    val screen = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val taken = with(density) { WindowInsets.statusBars.getTop(this).toDp() + (if (extra) 162 else 139).sp.toDp() } + LocalBottomInset.current + 180.dp
    if (seats.isNotEmpty()) Stage(crowd, seats, Modifier.height((screen - taken).coerceIn(if (seats.size > 6) 305.dp else 270.dp, 480.dp)).toEdges(),
        waiting?.let { LooseMoney(it.id, MainUiFormatting.shortVnd(it.amountVnd)) }, onMoney = { waiting?.let(onMoney) }) { onPerson(it.id) }
    else Spacer(Modifier.height(18.dp))
}

/** Everybody who had to send something in an order several people paid for; whoever has sent it all stands at the back. */
private fun groupSeats(g: GroupLedger, looks: Map<String, Int>): List<Seat> {
    val left = g.transfers.groupBy { it.fromId }.mapValues { (_, t) -> t.sumOf { it.amountVnd } }
    return (left.keys + g.done.map { it.fromId }.filter { (g.balances[it] ?: 0) <= 0 }).sortedByDescending { left[it] ?: 0 }.mapNotNull { id ->
        val owes = left[id] ?: 0
        Seat(id, g.name(id), looks[id] ?: return@mapNotNull null, owes, if (owes > 0) MainUiFormatting.shortVnd(owes) else "xong",
            description = "${g.name(id)}, " + if (owes > 0) "còn ${MoneyVnd.formatVnd(owes)}" else "xong")
    }
}

/** The first thing on the sheet: what to do next, and what the crowd is up to. */
@Composable
internal fun Lead(title: String, crowd: Crowd, action: String?, onAction: () -> Unit, onAdd: (() -> Unit)?, fact: String? = null, enabled: Boolean = true) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Ink, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
        if (fact != null) Text(fact, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        else Text(crowd.line, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).clearAndSetSemantics {})
        if (onAdd != null) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (action != null) MainButton(onClick = onAction, enabled = enabled, modifier = Modifier.weight(1f)) { Text(action, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            if (action != null) IconButton(onClick = onAdd, modifier = Modifier.size(56.dp)) { SymbolIcon(Symbols.Add, 60.dp, description = "Thêm khoản") } else FilledTonalButton(onClick = onAdd, modifier = Modifier.cta()) { Text("Thêm khoản") }
        }
    }
}

/** The order's name; with more than one order it opens the list of them. */
@Composable
private fun OrderName(session: CollectionSession, orders: List<CollectionSession>, status: Map<String, String>, onSelect: (String) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.clip(FieldShape).then(if (orders.size > 1) Modifier.clickable(onClickLabel = "Chọn đơn khác", role = Role.DropdownList) { open = true } else Modifier)
                .heightIn(min = 48.dp).padding(start = 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            // The arrow is part of the text, so it follows the last word when a long name wraps.
            val title = buildAnnotatedString { append(session.title); if (orders.size > 1) { append("\u00A0"); appendInlineContent("arrow", " ") } }
            val arrow = InlineTextContent(Placeholder(26.sp, 26.sp, PlaceholderVerticalAlign.TextCenter)) {
                SymbolIcon(Symbols.Down, 30.dp)
            }
            Text(title, inlineContent = mapOf("arrow" to arrow), style = MaterialTheme.typography.headlineLarge, color = Ink, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading(); contentDescription = session.title })
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            orders.forEach { o -> OrderItem(o.title, status[o.id], on = o.id == session.id) { open = false; onSelect(o.id) } }
        }
    }
}

/** One order in a menu, with where it stands. */
@Composable
fun OrderItem(title: String, status: String?, on: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(title, color = Ink, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (status != null) MutedText(status)
            }
        },
        trailingIcon = if (on) ({ SymbolIcon(Symbols.Check, 34.dp, description = "Đang xem") }) else null, onClick = onClick)
}

@Composable
private fun Figure(label: String, amountVnd: Long) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Muted)
        VndText(amountVnd)
    }
}

/** Money that came in and waits for the user to say whose it is. */
@Composable
private fun WaitingMoney(title: String, body: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CardShape).background(SunWash).padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), color = Ink)
            Text(body, style = MaterialTheme.typography.bodySmall, color = SunInk)
        }
        Button(onClick = onOpen) { Text("Chọn người") }
    }
}

@Composable
private fun PersonRow(ps: PersonBalanceSummary, onClick: () -> Unit) {
    val status = MainUiFormatting.personStatus(ps)
    val unsure = ps.state == PersonLedgerState.AMBIGUOUS_PENDING
    val partly = ps.allocatedVnd > 0 && ps.remainingVnd > 0
    val items = ps.obligations.joinToString(" · ") { "${it.obligation.description} ${MoneyVnd.formatVnd(it.obligation.amountVnd)}" }
    ListRow(
        ps.person.displayName, onClick = onClick,
        meta = items.takeIf { !unsure || partly },
        leading = { PersonBuddy(ps.person.displayName, ps.person.id) },
        titleEnd = {
            Text(if (ps.remainingVnd > 0) "Còn ${MoneyVnd.formatVnd(ps.remainingVnd)}" else status.text, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers),
                color = if (ps.remainingVnd > 0) ChiliInk else toneColors(status.tone).second, maxLines = 1)
        },
        below = if (!unsure && !partly) null else ({
            MutedText(if (partly) "Đã trả ${MoneyVnd.formatVnd(ps.allocatedVnd)}" else items, Modifier.weight(1f))
            if (unsure) StatusChip(status.text, status.tone)
        })
    )
}

@Composable
fun PaymentRow(payment: Payment, data: SessionData, people: Map<String, Person>, onClick: () -> Unit) {
    val own = data.allocationsOf(payment.id)
    val group = data.summary.group
    val senders = group?.done.orEmpty().filter { it.payment.id == payment.id }.map { group!!.name(it.fromId) }
    val status = MainUiFormatting.paymentStatus(payment, own.isNotEmpty() || senders.isNotEmpty())
    val owners = if (group != null) senders else own.mapNotNull { a ->
        data.summary.personSummaries.firstOrNull { ps -> ps.obligations.any { it.obligation.id == a.obligationId } }?.person?.displayName
    }.distinct()
    val holder = owners.joinToString(", ").ifEmpty { payment.assignedPersonId?.let { people[it]?.displayName }.orEmpty() }.takeIf { it != payment.senderName }.orEmpty()
    val source = listOfNotNull(sourceLabel(payment.source).takeUnless { payment.id.startsWith(TICKED) }, payment.txnCode?.let { "Mã $it" }, payment.note?.ifBlank { null }).joinToString(" · ")
    ListRow(
        payment.senderName ?: "Chưa rõ ai gửi", onClick = onClick,
        meta = source.takeIf { holder.isNotEmpty() },
        leading = { SenderPicture(payment.senderName) },
        titleEnd = { VndText(payment.amountVnd, prefix = "+", color = LeafInk) },
        below = {
            MutedText(if (holder.isNotEmpty()) "Cho $holder" else source, Modifier.weight(1f))
            StatusChip(status.text, status.tone)
        }
    )
}

fun sourceLabel(source: PaymentSource) = when (source) {
    PaymentSource.NOTIFICATION -> "Thông báo"
    PaymentSource.MANUAL -> "Nhập tay"
    PaymentSource.PASTE -> "Dán chữ"
}

private fun eventLabel(type: String) = when (type) {
    "CREATE_SESSION" -> "Tạo đơn"
    "SEED_DEMO" -> "Tạo đơn mẫu"
    "ADD_ITEMS" -> "Thêm khoản"
    "RENAME_SESSION" -> "Đổi tên đơn"
    "EDIT_ITEM" -> "Sửa khoản"
    "VOID_ITEM" -> "Xóa khoản"
    "ADD_PAYMENT" -> "Nhập tiền về"
    "ADD_NOTIFICATION" -> "Tiền về từ thông báo"
    "VERIFIED_IN_SCOPE" -> "Nhận tiền vào đơn"
    "OUT_OF_SCOPE" -> "Bỏ tiền khỏi đơn"
    "CONFIRM" -> "Trừ nợ"
    "REASSIGN" -> "Chuyển sang người khác"
    "UNDO" -> "Hoàn tác"
    "SETTLE" -> "Chuyển tiền xong"
    "NET" -> "Cấn trừ"
    else -> type
}

private fun time(millis: Long): String = SimpleDateFormat("HH:mm dd/MM", Locale.forLanguageTag("vi-VN")).format(Date(millis))
