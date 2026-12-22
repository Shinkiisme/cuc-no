package com.debtflow.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.SessionData
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.ChoiceChip
import com.debtflow.app.ui.components.ConfirmDialog
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.MoneyFigure
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.NameDialog
import com.debtflow.app.ui.components.PersonDisc
import com.debtflow.app.ui.components.ScreenTitle
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.ShareBar
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TiltBeam
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.memberHue
import com.debtflow.app.ui.components.screenPadding
import com.debtflow.app.ui.components.softShadow
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.CoralGlow
import com.debtflow.app.ui.theme.CoralInk
import com.debtflow.app.ui.theme.HeroSecondary
import com.debtflow.app.ui.theme.HeroShape
import com.debtflow.app.ui.theme.HeroText
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.MintGlow
import com.debtflow.app.ui.theme.MintInk
import com.debtflow.app.ui.theme.Well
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Sổ thu", "Tiền chỉ được trừ khi bạn xác nhận.") }
        if (sessions.size > 1) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sessions, key = { it.id }) { s -> ChoiceChip(s.title, s.id == currentId) { vm.selectSession(s.id) } }
            }
        }
        val d = data
        if (d == null) {
            item {
                if (loaded && sessions.isEmpty()) AppCard {
                    Text("Chưa có đợt thu nào", style = MaterialTheme.typography.titleMedium, color = Ink)
                    MutedText("Bạn ứng tiền cho cả nhóm? Tạo đơn để biết ai còn thiếu bao nhiêu. Mọi dữ liệu chỉ nằm trên máy này.")
                    Button(onClick = { nav.tab("create") }, modifier = Modifier.cta()) { Text("Tạo đơn đầu tiên") }
                    TextButton(onClick = vm::openExample, modifier = Modifier.cta()) { Text("Xem thử với ví dụ mẫu") }
                } else Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }
        item { HeroCard(d, onRename = { renaming = true }, onDelete = { deleting = true }) }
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
                FilledTonalButton(onClick = { adding = true }) { Text("+ Thêm khoản", style = MaterialTheme.typography.titleSmall) }
            }
        }
        val rows = d.summary.personSummaries
        item {
            if (rows.isEmpty()) EmptyState("Chưa có khoản nào", "Bấm “+ Thêm khoản” để ghi ai nợ gì.")
            else ListCard(rows, header = {
                ShareBar(rows.map { (memberHue(it.person.id, null) ?: Well) to it.totalOwedVnd },
                    Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp))
            }) { ps -> PersonRow(ps) { nav.person(d.summary.session.id, ps.person.id) } }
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

@Composable
private fun HeroCard(d: SessionData, onRename: () -> Unit, onDelete: () -> Unit) {
    val s = d.summary
    var menu by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth().softShadow(HeroShape), shape = HeroShape, color = Ink) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.session.title, color = HeroText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Tùy chọn đợt thu", tint = HeroSecondary) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Đổi tên đợt thu") }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text("Xóa đợt thu", color = CoralInk) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            Text("Cả nhóm còn phải thu", color = HeroSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            MoneyFigure(s.groupRemainingVnd, style = MaterialTheme.typography.displayMedium, color = HeroText)
            TiltBeam(s.allocatedTotalVnd, s.totalObligationsVnd, Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    MutedText("Đã phân bổ", color = HeroSecondary)
                    VndText(s.allocatedTotalVnd, color = MintGlow, style = MaterialTheme.typography.titleMedium)
                }
                Column(horizontalAlignment = Alignment.End) {
                    MutedText("Tổng phải thu", color = HeroSecondary)
                    VndText(s.totalObligationsVnd, color = CoralGlow, style = MaterialTheme.typography.titleMedium)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 14.dp), color = HeroSecondary.copy(alpha = 0.25f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LabeledAmount("Đã nhận, chờ gán", s.pendingScopeUnallocatedVnd, color = HeroText, labelColor = HeroSecondary)
                if (s.overpaymentSurplusVnd > 0) LabeledAmount("Trả dư", s.overpaymentSurplusVnd, color = HeroText, labelColor = HeroSecondary)
                Row {
                    Text("Người ứng", color = HeroSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(s.session.payerName, color = HeroText, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun PersonRow(ps: PersonBalanceSummary, onClick: () -> Unit) {
    val status = MainUiFormatting.personStatus(ps)
    ListRow(
        ps.person.displayName, onClick = onClick,
        meta = ps.obligations.joinToString(" · ") { "${it.obligation.description} ${MoneyVnd.formatVnd(it.obligation.amountVnd)}" },
        leading = { PersonDisc(ps.person.displayName, ps.person.id) },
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
        leading = { PersonDisc(payment.senderName) },
        titleEnd = { VndText(payment.amountVnd, prefix = "+", color = MintInk) },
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
