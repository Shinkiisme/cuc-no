package com.debtflow.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
import com.debtflow.app.ui.components.AddButton
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Button
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.ConfirmDialog
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.LazySusan
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.LocalBowlMotion
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.NameDialog
import com.debtflow.app.ui.components.PersonBowl
import com.debtflow.app.ui.components.RollingMoney
import com.debtflow.app.ui.components.Seat
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.SenderPicture
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TableTitle
import com.debtflow.app.ui.components.TextButton
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.memberDish
import com.debtflow.app.ui.components.rememberLevel
import com.debtflow.app.ui.components.toneColors
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.CardShape
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.GlazeInk
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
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

    // Another order starts at its top, with its tray laid anew.
    key(session?.id) { SheetScreen(header = {
        if (current != null) TrayHeader(current, sessions, onSelect = vm::selectSession, onRename = { renaming = true }, onDelete = { deleting = true }) { nav.person(current.summary.session.id, it) }
        else {
            TableTitle("Sổ thu", subtitle = "Ai còn nợ bao nhiêu, nhìn mâm là biết.")
            LazySusan(EmptySeats, Modifier.padding(top = 16.dp))
        }
    }) {
        val d = data
        if (d == null) {
            item {
                if (loaded && sessions.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader("Mâm còn trống")
                    Text("Bạn ứng tiền cho cả nhóm? Tạo đơn, mỗi người sẽ có một bát trên mâm. Ai trả xong thì bát sạch. Mọi dữ liệu chỉ nằm trên máy này.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
                    Button(onClick = { nav.tab("create") }, modifier = Modifier.cta()) { Text("Tạo đơn đầu tiên") }
                    TextButton(onClick = vm::openExample, modifier = Modifier.cta()) { Text("Xem thử với ví dụ mẫu") }
                } else Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
            return@SheetScreen
        }
        val names = people.associateBy { it.id }
        items(d.summary.unassignedInScopePayments, key = { "u-" + it.id }) { p ->
            WaitingMoney("${p.senderName ?: "Người gửi chưa rõ"} gửi ${MoneyVnd.formatVnd(p.amountVnd)}",
                if (p.assignedPersonId != null) "Đã chọn ${names[p.assignedPersonId]?.displayName ?: "người"}, chờ chọn khoản" else "Chưa rõ trả hộ ai"
            ) { nav.reconcile(p.sessionId, p.id) }
        }
        if (d.summary.pendingReviewPayments.isNotEmpty()) item {
            Callout(Tone.Pending, "${d.summary.pendingReviewPayments.size} giao dịch chờ kiểm tra",
                body = "Xác nhận thuộc đợt thu này trước khi phân bổ. Xem mục Giao dịch bên dưới.")
        }
        item {
            SectionHeader("Từng người") {
                AddButton("Thêm khoản") { adding = true }
            }
        }
        val rows = d.summary.personSummaries.sortedByDescending { it.remainingVnd }
        item {
            if (rows.isEmpty()) EmptyState("Chưa có khoản nào", "Bấm “Thêm khoản” để ghi ai nợ gì.")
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

private val EmptySeats = List(5) { Seat("empty-$it", "", null, 0f) }

/** Share of a person's own bill that is still open; it is the food left in the bowl. */
val PersonBalanceSummary.shareOwed: Float get() = if (totalOwedVnd <= 0) 0f else remainingVnd.toFloat() / totalOwedVnd

@Composable
private fun TrayHeader(
    d: SessionData, orders: List<CollectionSession>, onSelect: (String) -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onPerson: (String) -> Unit
) {
    val s = d.summary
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
        Text("Còn phải thu cho ${s.session.payerName}, trên tổng ${MoneyVnd.formatVnd(s.totalObligationsVnd)}", style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers), color = Muted)
        BoxWithConstraints { RollingMoney(s.groupRemainingVnd, MaterialTheme.typography.displayLarge, if (s.groupRemainingVnd > 0) GlazeInk else LeafInk, maxWidth) }
        Wrap(gap = 18.dp) {
            Figure("Đã phân bổ", s.allocatedTotalVnd)
            // Bowls count only what has been given to somebody, so this is why they can add up to more than the total above.
            if (s.pendingScopeUnallocatedVnd > 0) Figure("Chờ gán", s.pendingScopeUnallocatedVnd)
            if (s.overpaymentSurplusVnd > 0) Figure("Trả dư", s.overpaymentSurplusVnd)
        }
    }
    // The biggest open bowls come first, so the tray opens on the person who owes most.
    val seats = s.personSummaries.filter { it.totalOwedVnd > 0 || it.surplusVnd > 0 }.sortedByDescending { it.remainingVnd }
    key(s.session.id) {
        val motion = LocalBowlMotion.current
        LazySusan(
            seats.map {
                val status = MainUiFormatting.personStatus(it).text
                Seat(it.person.id, it.person.displayName, memberDish(it.person.id, null), it.shareOwed, it.remainingVnd, status,
                    "${it.person.displayName}, $status" + if (it.remainingVnd > 0 && !status.startsWith("Còn")) ", còn ${MoneyVnd.formatVnd(it.remainingVnd)}" else "")
            },
            Modifier.padding(top = 14.dp, bottom = 10.dp), onOpen = { onPerson(it.id) }, bowlModifier = { motion(it.id) }
        )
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
                DropdownMenuItem(text = { Text(o.title, color = if (on) GlazeInk else Ink, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = if (on) ({ Icon(Icons.Outlined.Check, contentDescription = "Đang xem", tint = GlazeInk) }) else null,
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
        Button(onClick = onOpen) { Text("Đối soát") }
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
        leading = { PersonBowl(ps.person.displayName, ps.person.id, level = rememberLevel(ps.shareOwed)) },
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
