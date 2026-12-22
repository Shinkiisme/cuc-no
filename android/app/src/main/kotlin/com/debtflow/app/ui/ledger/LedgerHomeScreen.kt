package com.debtflow.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.SessionData
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Button
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.CloseUp
import com.debtflow.app.ui.components.ConfirmDialog
import com.debtflow.app.ui.components.Crowd
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.FilledTonalButton
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.LocalBottomInset
import com.debtflow.app.ui.components.LocalLooks
import com.debtflow.app.ui.components.LooseMoney
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.NameDialog
import com.debtflow.app.ui.components.PersonBuddy
import com.debtflow.app.ui.components.RollingMoney
import com.debtflow.app.ui.components.Seat
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.SenderPicture
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.Stage
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TableTitle
import com.debtflow.app.ui.components.TextButton
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.rememberCrowd
import com.debtflow.app.ui.components.toEdges
import com.debtflow.app.ui.components.toneColors
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.CardShape
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.Mist
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.SunInk
import com.debtflow.app.ui.theme.SunWash
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.CollectionSession
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.PersonBalanceSummary
import com.debtflow.core.domain.model.PersonLedgerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LedgerHomeScreen(vm: DebtFlowViewModel, nav: AppNavigator) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val currentId by vm.currentSessionId.collectAsStateWithLifecycle()
    val data by vm.currentData.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()

    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val current = data
    val session = current?.summary?.session
    if (renaming && session != null) NameDialog("Đổi tên đợt thu", "Tên đợt thu", session.title, { renaming = false }) { vm.renameSession(session.id, it) }
    if (deleting && session != null) ConfirmDialog("Xóa đợt thu này?",
        "“${session.title}” cùng mọi khoản, giao dịch và nhật ký của đợt sẽ mất hẳn. Danh sách người vẫn giữ.",
        "Xóa đợt thu", { deleting = false }) { vm.deleteSession(session) }
    if (adding && current != null) ObligationDialog(null, people, onDismiss = { adding = false }) { person, name, description, amount ->
        adding = false
        vm.addObligation(current, person, name, description, amount)
    }

    val crowd = rememberCrowd(session?.id)
    // Another order starts at its top, and its people walk in.
    key(session?.id) { SheetScreen(header = {
        if (current != null) OrderHeader(current, sessions, crowd, onSelect = vm::selectSession, onRename = { renaming = true }, onDelete = { deleting = true },
            onMoney = { nav.reconcile(it.sessionId, it.id) }) { nav.person(current.summary.session.id, it) }
        else {
            TableTitle("Sổ thu", subtitle = "Ai còn nợ bao nhiêu, nhìn là biết.")
            if (loaded && sessions.isEmpty()) Alone()
        }
    }) {
        val d = data
        if (d == null) {
            item {
                if (loaded && sessions.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Chưa ai nợ ai", style = MaterialTheme.typography.headlineSmall, color = Ink, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
                    Text("Bạn ứng tiền cho cả nhóm? Chụp hóa đơn, nói hoặc dán tin nhắn là có đơn. Mỗi người sẽ thành một món ăn hoặc một con vật. Ai nợ nhiều thì đứng trước và to hơn. Mọi dữ liệu chỉ nằm trên máy này.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
                    Button(onClick = { nav.tab("create") }, modifier = Modifier.cta()) { Text("Tạo đơn đầu tiên") }
                    TextButton(onClick = vm::openExample, modifier = Modifier.cta()) { Text("Xem thử với ví dụ mẫu") }
                } else Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
            return@SheetScreen
        }
        val names = people.associateBy { it.id }
        val rows = d.summary.personSummaries.sortedByDescending { it.remainingVnd }
        val waiting = d.summary.unassignedInScopePayments
        item {
            val most = rows.firstOrNull { it.remainingVnd > 0 }
            val first = waiting.firstOrNull()
            Lead(
                when {
                    first != null -> "${first.senderName ?: "Ai đó"} gửi ${MoneyVnd.formatVnd(first.amountVnd)}"
                    most != null -> "${most.person.displayName} còn nhiều nhất, ${MoneyVnd.formatVnd(most.remainingVnd)}"
                    rows.isEmpty() -> "Chưa có khoản nào"
                    else -> "Không ai còn nợ ai"
                }, crowd,
                when { first != null -> "Tính cho ai?"; most != null -> "Nhắc ${most.person.displayName}"; else -> null },
                onAction = { if (first != null) nav.reconcile(first.sessionId, first.id) else if (most != null) nav.person(d.summary.session.id, most.person.id) },
                onAdd = { adding = true }
            )
        }
        items(waiting.drop(1), key = { "u-" + it.id }) { p ->
            WaitingMoney("${p.senderName ?: "Người gửi chưa rõ"} gửi ${MoneyVnd.formatVnd(p.amountVnd)}",
                if (p.assignedPersonId != null) "Đã chọn ${names[p.assignedPersonId]?.displayName ?: "người"}, chờ chọn khoản" else "Chưa rõ trả hộ ai"
            ) { nav.reconcile(p.sessionId, p.id) }
        }
        if (d.summary.pendingReviewPayments.isNotEmpty()) item {
            Callout(Tone.Pending, "${d.summary.pendingReviewPayments.size} giao dịch chờ kiểm tra",
                body = "Xác nhận thuộc đợt thu này trước khi phân bổ. Xem mục Giao dịch bên dưới.")
        }
        item { SectionHeader("Từng người") }
        item {
            if (rows.isEmpty()) EmptyState("Chưa có khoản nào", "Bấm dấu cộng ở trên để ghi ai nợ gì.")
            else ListCard(rows) { ps -> PersonRow(ps) { nav.person(d.summary.session.id, ps.person.id) } }
        }
        item { SectionHeader("Giao dịch") }
        item {
            if (d.payments.isEmpty()) EmptyState("Chưa có tiền về", "Tiền về từ thông báo ngân hàng hoặc nhập tay sẽ hiện ở đây.")
            else ListCard(d.payments) { p -> PaymentRow(p, d, names) { nav.reconcile(p.sessionId, p.id) } }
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
    d: SessionData, orders: List<CollectionSession>, crowd: Crowd, onSelect: (String) -> Unit, onRename: () -> Unit, onDelete: () -> Unit,
    onMoney: (Payment) -> Unit, onPerson: (String) -> Unit
) {
    val s = d.summary
    val extra = s.pendingScopeUnallocatedVnd > 0 || s.overpaymentSurplusVnd > 0
    Row(verticalAlignment = Alignment.Top) {
        OrderName(s.session, orders, onSelect, Modifier.weight(1f))
        var menu by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Tùy chọn đợt thu", tint = Ink) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Đổi tên đợt thu") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Xóa đợt thu", color = ChiliInk) }, onClick = { menu = false; onDelete() })
            }
        }
    }
    Column(Modifier.padding(horizontal = 4.dp)) {
        val total = MoneyVnd.formatVnd(s.totalObligationsVnd)
        BoxWithConstraints {
            if (s.groupRemainingVnd > 0 || s.totalObligationsVnd == 0L) RollingMoney(s.groupRemainingVnd, MaterialTheme.typography.displayLarge, Ink, maxWidth, prefix = "Còn ") { crowd.say("Con số cũng nằm.") }
            else Text("Đủ rồi", style = MaterialTheme.typography.displayLarge, color = Ink)
        }
        Text(if (s.groupRemainingVnd > 0 && s.allocatedTotalVnd > 0) "${s.session.payerName} ứng $total, đã phân bổ ${MoneyVnd.formatVnd(s.allocatedTotalVnd)}" else "${s.session.payerName} ứng $total",
            style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers), color = Muted)
        if (extra) Wrap(gap = 18.dp) {
            // What each person owes counts only money already given to somebody, so this is why they can add up to more than the figure above.
            if (s.pendingScopeUnallocatedVnd > 0) Figure("Chờ gán", s.pendingScopeUnallocatedVnd)
            if (s.overpaymentSurplusVnd > 0) Figure("Trả dư", s.overpaymentSurplusVnd)
        }
    }
    val looks = LocalLooks.current
    val seats = s.personSummaries.filter { it.totalOwedVnd > 0 || it.surplusVnd > 0 }.sortedByDescending { it.remainingVnd }.mapNotNull { ps ->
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

/** The first thing on the sheet: what to do next, and what the crowd is up to. */
@Composable
private fun Lead(title: String, crowd: Crowd, action: String?, onAction: () -> Unit, onAdd: () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Ink, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
        Text(crowd.line, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).clearAndSetSemantics {})
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (action != null) Button(onClick = onAction, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text(action, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (action != null) Surface(onClick = onAdd, shape = CircleShape, color = Mist, contentColor = Ink, modifier = Modifier.size(56.dp).semantics { contentDescription = "Thêm khoản"; role = Role.Button }) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, contentDescription = null) }
            } else FilledTonalButton(onClick = onAdd, modifier = Modifier.cta()) { Text("Thêm khoản") }
        }
    }
}

/** The order's name; with more than one order it opens the list of them. */
@Composable
private fun OrderName(session: CollectionSession, orders: List<CollectionSession>, onSelect: (String) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.clip(FieldShape).then(if (orders.size > 1) Modifier.clickable(onClickLabel = "Đổi đợt thu", role = Role.DropdownList) { open = true } else Modifier)
                .heightIn(min = 48.dp).padding(start = 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            // The arrow is part of the text, so it follows the last word when a long name wraps.
            val title = buildAnnotatedString { append(session.title); if (orders.size > 1) { append("\u00A0"); appendInlineContent("arrow", " ") } }
            val arrow = InlineTextContent(Placeholder(26.sp, 26.sp, PlaceholderVerticalAlign.TextCenter)) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = Ink, modifier = Modifier.fillMaxSize())
            }
            Text(title, inlineContent = mapOf("arrow" to arrow), style = MaterialTheme.typography.headlineLarge, color = Ink, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading(); contentDescription = session.title })
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            orders.forEach { o ->
                val on = o.id == session.id
                DropdownMenuItem(text = { Text(o.title, color = Ink, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = if (on) ({ Icon(Icons.Outlined.Check, contentDescription = "Đang xem", tint = Ink) }) else null,
                    onClick = { open = false; onSelect(o.id) })
            }
        }
    }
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
            MutedText(if (partly) "Đã ghi nhận ${MoneyVnd.formatVnd(ps.allocatedVnd)}" else items, Modifier.weight(1f))
            if (unsure) StatusChip(status.text, status.tone)
        })
    )
}

@Composable
fun PaymentRow(payment: Payment, data: SessionData, people: Map<String, Person>, onClick: () -> Unit) {
    val own = data.allocationsOf(payment.id)
    val status = MainUiFormatting.paymentStatus(payment, own.isNotEmpty())
    val owners = own.mapNotNull { a ->
        data.summary.personSummaries.firstOrNull { ps -> ps.obligations.any { it.obligation.id == a.obligationId } }?.person?.displayName
    }.distinct()
    val holder = owners.joinToString(", ").ifEmpty { payment.assignedPersonId?.let { people[it]?.displayName }.orEmpty() }
    val source = listOfNotNull(sourceLabel(payment.source), payment.txnCode?.let { "Mã $it" }, payment.note?.ifBlank { null }).joinToString(" · ")
    ListRow(
        payment.senderName ?: "Người gửi chưa rõ", onClick = onClick,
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
    "CREATE_SESSION" -> "Tạo đợt thu"
    "SEED_DEMO" -> "Tạo ví dụ mẫu"
    "ADD_ITEMS" -> "Thêm khoản"
    "RENAME_SESSION" -> "Đổi tên đợt thu"
    "EDIT_ITEM" -> "Sửa khoản"
    "VOID_ITEM" -> "Xóa khoản"
    "ADD_PAYMENT" -> "Thêm giao dịch"
    "ADD_NOTIFICATION" -> "Nhận từ thông báo"
    "VERIFIED_IN_SCOPE" -> "Xác nhận thuộc đợt"
    "OUT_OF_SCOPE" -> "Đánh dấu ngoài đợt"
    "CONFIRM" -> "Xác nhận phân bổ"
    "REASSIGN" -> "Đổi người gán"
    "UNDO" -> "Hoàn tác phân bổ"
    else -> type
}

private fun time(millis: Long): String = SimpleDateFormat("HH:mm dd/MM", Locale.forLanguageTag("vi-VN")).format(Date(millis))
