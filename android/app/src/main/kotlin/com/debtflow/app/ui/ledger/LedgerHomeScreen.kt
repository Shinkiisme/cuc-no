package com.debtflow.app.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.SessionData
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.ConfirmDialog
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.LazySusan
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.LocalBowlMotion
import com.debtflow.app.ui.components.MoneyFigure
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.NameDialog
import com.debtflow.app.ui.components.PersonBowl
import com.debtflow.app.ui.components.RollingMoney
import com.debtflow.app.ui.components.Seat
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TableTitle
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.bleed
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.memberDish
import com.debtflow.app.ui.components.rememberLevel
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.LocalTable
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.PersonBalanceSummary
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

     SheetScreen(header = {
        if (sessions.size > 1) LazyRow(Modifier.padding(bottom = 10.dp).bleed(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sessions, key = { it.id }) { s -> OrderTab(s.title, s.id == currentId) { vm.selectSession(s.id) } }
        }
        if (current != null) TrayHeader(current, onRename = { renaming = true }, onDelete = { deleting = true }) { nav.person(current.summary.session.id, it) }
        else {
            TableTitle("Sổ thu", subtitle = "Tiền chỉ được trừ khi bạn xác nhận.")
            LazySusan(EmptySeats, Modifier.padding(top = 16.dp)) { Text("Mâm\ncòn trống", style = MaterialTheme.typography.headlineSmall, color = Porcelain, textAlign = TextAlign.Center) }
        }
    }) {
        val d = data
        if (d == null) {
            item {
                if (loaded && sessions.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader("Chưa có đợt thu nào")
                    Text("Bạn ứng tiền cho cả nhóm? Tạo đơn để biết ai còn thiếu bao nhiêu. Mọi dữ liệu chỉ nằm trên máy này.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(horizontal = 4.dp))
                    Button(onClick = { nav.tab("create") }, modifier = Modifier.cta()) { Text("Tạo đơn đầu tiên") }
                    TextButton(onClick = vm::openExample, modifier = Modifier.cta()) { Text("Xem thử với ví dụ mẫu") }
                } else Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
            return@SheetScreen
        }
        item { Totals(d) }
        val names = people.associateBy { it.id }
        items(d.summary.unassignedInScopePayments, key = { "u-" + it.id }) { p ->
            Callout(
                tone = Tone.Pending,
                title = "${p.senderName ?: "Người gửi chưa rõ"} · +${MoneyVnd.formatVnd(p.amountVnd)}",
                body = if (p.assignedPersonId != null) "Đã chọn ${names[p.assignedPersonId]?.displayName ?: "người"}, chờ chọn khoản"
                else "Chưa rõ trả hộ ai",
                actions = { Button(onClick = { nav.reconcile(p.sessionId, p.id) }) { Text("Đối soát ngay") } }
            )
        }
        if (d.summary.pendingReviewPayments.isNotEmpty()) item {
            Callout(Tone.Pending, "${d.summary.pendingReviewPayments.size} giao dịch chờ kiểm tra",
                body = "Xác nhận thuộc đợt thu này trước khi phân bổ. Xem mục Giao dịch bên dưới.")
        }
        item {
            SectionHeader("Từng người") {
                FilledTonalButton(onClick = { adding = true }) { Text("+ Thêm khoản", style = MaterialTheme.typography.labelMedium) }
            }
        }
        val rows = d.summary.personSummaries
        item {
            if (rows.isEmpty()) EmptyState("Chưa có khoản nào", "Bấm “+ Thêm khoản” để ghi ai nợ gì.")
            else ListCard(rows) { ps -> PersonRow(ps) { nav.person(d.summary.session.id, ps.person.id) } }
        }
        item { SectionHeader("Giao dịch") }
        item {
            if (d.payments.isEmpty()) EmptyState("Chưa có tiền về", "Tiền về từ thông báo ngân hàng hoặc nhập tay sẽ hiện ở đây.")
            else ListCard(d.payments) { p -> PaymentRow(p, d, names) { nav.reconcile(p.sessionId, p.id) } }
        }
        item { SectionHeader("Nhật ký") }
        item {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                d.events.take(10).forEach { e ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(eventLabel(e.eventType), style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                        MutedText(time(e.createdAtMillis))
                    }
                }
            }
        }
    }
}

private val EmptySeats = List(5) { Seat("empty-$it", " ", null, 0f, "") }

/** Share of a person's own bill that is still open; it is the food left in the bowl. */
val PersonBalanceSummary.shareOwed: Float get() = if (totalOwedVnd <= 0) 0f else remainingVnd.toFloat() / totalOwedVnd

@Composable
private fun OrderTab(title: String, selected: Boolean, onClick: () -> Unit) {
    Text(title, style = MaterialTheme.typography.labelMedium, color = if (selected) Porcelain else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 220.dp).clip(CircleShape).background(if (selected) Ink else Porcelain.copy(alpha = 0.55f))
            .selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp).wrapContentHeight())
}

@Composable
private fun ColumnScope.TrayHeader(d: SessionData, onRename: () -> Unit, onDelete: () -> Unit, onPerson: (String) -> Unit) {
    val s = d.summary
    var menu by remember { mutableStateOf(false) }
    // The biggest open bowls come first, so the tray opens on the person who owes most.
    val seats = s.personSummaries.filter { it.totalOwedVnd > 0 || it.surplusVnd > 0 }.sortedByDescending { it.remainingVnd }
    TableTitle(s.session.title, trailing = {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Tùy chọn đợt thu", tint = Ink) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Đổi tên đợt thu") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Xóa đợt thu", color = ChiliInk) }, onClick = { menu = false; onDelete() })
            }
        }
    })
    key(s.session.id) {
        var front by remember { mutableIntStateOf(0) }
        val motion = LocalBowlMotion.current
        LazySusan(
            seats.map { Seat(it.person.id, it.person.displayName, memberDish(it.person.id, null), it.shareOwed, "${it.person.displayName}, ${MainUiFormatting.personStatus(it).text}") },
            Modifier.padding(top = 14.dp), onFront = { front = it }, onOpen = { onPerson(it.id) }, bowlModifier = { motion(it.id) }
        ) { width ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Cả nhóm còn phải thu", color = Porcelain, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                RollingMoney(s.groupRemainingVnd, MaterialTheme.typography.displayMedium, Porcelain, width)
            }
        }
        seats.getOrNull(front)?.let { ps ->
            Surface(onClick = { onPerson(ps.person.id) }, shape = CircleShape, color = Ink, contentColor = Porcelain,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp)) {
                AnimatedContent(ps, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { it.person.id }, label = "front") {
                    Row(Modifier.heightIn(min = 52.dp).padding(start = 22.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it.person.displayName + if (it.remainingVnd > 0) " còn ${MoneyVnd.formatVnd(it.remainingVnd)}" else ": ${MainUiFormatting.personStatus(it).text.replaceFirstChar(Char::lowercase)}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = LocalTable.current)
                    }
                }
            }
        }
    }
}

@Composable
private fun Totals(d: SessionData) {
    val s = d.summary
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                MutedText("Đã phân bổ")
                MoneyFigure(s.allocatedTotalVnd, color = LeafInk, style = MaterialTheme.typography.headlineSmall)
            }
            Column(Modifier.weight(1f)) {
                MutedText("Tổng phải thu")
                MoneyFigure(s.totalObligationsVnd, style = MaterialTheme.typography.headlineSmall)
            }
        }
        LabeledAmount("Đã nhận, chờ gán", s.pendingScopeUnallocatedVnd)
        if (s.overpaymentSurplusVnd > 0) LabeledAmount("Trả dư", s.overpaymentSurplusVnd)
        Row {
            Text("Người ứng", color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(s.session.payerName, color = Ink, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun PersonRow(ps: PersonBalanceSummary, onClick: () -> Unit) {
    val status = MainUiFormatting.personStatus(ps)
    ListRow(
        ps.person.displayName, onClick = onClick,
        meta = ps.obligations.joinToString(" · ") { "${it.obligation.description} ${MoneyVnd.formatVnd(it.obligation.amountVnd)}" },
        leading = { PersonBowl(ps.person.displayName, ps.person.id, level = rememberLevel(ps.shareOwed)) },
        titleEnd = { StatusChip(status.text, status.tone) },
        below = {
            MutedText("Đã ghi nhận ${MoneyVnd.formatVnd(ps.allocatedVnd)} / ${MoneyVnd.formatVnd(ps.totalOwedVnd)}", Modifier.weight(1f))
            // "Còn …" is already the chip for people who simply owe; other open balances are spelled out here.
            if (status.tone == Tone.Pending && ps.remainingVnd > 0) MutedText("Còn ${MoneyVnd.formatVnd(ps.remainingVnd)}")
        }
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
    ListRow(
        payment.senderName ?: "Người gửi chưa rõ", onClick = onClick,
        meta = listOfNotNull(sourceLabel(payment.source), payment.txnCode?.let { "Mã $it" }, payment.note?.ifBlank { null }).joinToString(" · "),
        leading = { PersonBowl(payment.senderName) },
        titleEnd = { VndText(payment.amountVnd, prefix = "+", color = LeafInk) },
        below = {
            MutedText(if (holder.isNotEmpty()) "Cho $holder" else "", Modifier.weight(1f))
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
