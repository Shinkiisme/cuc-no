package com.debtflow.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.Amber
import com.debtflow.app.ui.theme.DeepTeal
import com.debtflow.app.ui.theme.Emerald
import com.debtflow.app.ui.theme.HeroSecondary
import com.debtflow.app.ui.theme.HeroText
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Mint
import com.debtflow.app.ui.theme.MoneyLarge
import com.debtflow.app.ui.theme.Muted
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.Person
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LedgerHomeScreen(vm: DebtFlowViewModel, nav: AppNavigator) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val currentId by vm.currentSessionId.collectAsStateWithLifecycle()
    val data by vm.currentData.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()

    var adding by remember { mutableStateOf(false) }
    val current = data
    if (adding && current != null) ObligationDialog(null, people, onDismiss = { adding = false }) { person, name, description, amount ->
        adding = false
        vm.addObligation(current, person, name, description, amount)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Sổ thu", style = MaterialTheme.typography.headlineSmall, color = Ink)
            MutedText("Tiền chỉ được trừ khi bạn xác nhận.")
        }
        if (sessions.size > 1) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sessions, key = { it.id }) { s ->
                    FilterChip(
                        selected = s.id == currentId,
                        onClick = { vm.selectSession(s.id) },
                        label = { Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Emerald)
                    )
                }
            }
        }
        val d = data
        if (d == null) {
            item {
                if (sessions.isEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
                } else EmptyState("Đang tải sổ thu", "Chờ một chút…")
            }
            return@LazyColumn
        }
        item { HeroCard(d) }
        val names = people.associateBy { it.id }
        items(d.summary.unassignedInScopePayments, key = { "u-" + it.id }) { p ->
            Callout(
                tone = Tone.Pending,
                title = "${p.senderName ?: "Người gửi chưa rõ"} · +${MoneyVnd.formatVnd(p.amountVnd)}",
                body = if (p.assignedPersonId != null) "Đã chọn ${names[p.assignedPersonId]?.displayName ?: "người"}, chờ chọn khoản"
                else "Chưa rõ trả hộ ai",
                actions = {
                    Button(
                        onClick = { nav.reconcile(p.sessionId, p.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = Amber)
                    ) { Text("Đối soát ngay") }
                }
            )
        }
        if (d.summary.pendingReviewPayments.isNotEmpty()) item {
            Callout(Tone.Pending, "${d.summary.pendingReviewPayments.size} giao dịch chờ kiểm tra",
                body = "Xác nhận thuộc đợt thu này trước khi phân bổ. Xem mục Giao dịch bên dưới.")
        }
        item {
            SectionHeader("Từng người")
            OutlinedButton(onClick = { adding = true }) { Text("+ Thêm khoản") }
        }
        if (d.summary.personSummaries.isEmpty()) item { EmptyState("Chưa có khoản nào", "Tạo đơn ở tab Tạo đơn.") }
        items(d.summary.personSummaries, key = { "p-" + it.person.id }) { ps ->
            val status = MainUiFormatting.personStatus(ps)
            AppCard(onClick = { nav.person(d.summary.session.id, ps.person.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ps.person.displayName, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                    StatusChip(status.text, status.tone)
                }
                MutedText(ps.obligations.joinToString(" · ") { "${it.obligation.description} ${MoneyVnd.formatVnd(it.obligation.amountVnd)}" })
                Row {
                    Column(Modifier.weight(1f)) {
                        MutedText("Đã ghi nhận")
                        VndText(ps.allocatedVnd, style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(Modifier.weight(1f)) {
                        MutedText("Còn lại")
                        VndText(ps.remainingVnd, style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(Modifier.weight(1f)) {
                        MutedText("Phải trả")
                        VndText(ps.totalOwedVnd, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item { SectionHeader("Giao dịch") }
        if (d.payments.isEmpty()) item { EmptyState("Chưa có tiền về", "Tiền về từ thông báo ngân hàng hoặc nhập tay sẽ hiện ở đây.") }
        items(d.payments, key = { "pay-" + it.id }) { p ->
            PaymentRow(p, d, names) { nav.reconcile(p.sessionId, p.id) }
        }
        item { SectionHeader("Nhật ký") }
        items(d.events.take(10), key = { "e-" + it.id }) { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(eventLabel(e.eventType), style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                MutedText(time(e.createdAtMillis))
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun HeroCard(d: SessionData) {
    val s = d.summary
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = DeepTeal),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.session.title, color = HeroText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Bản ${s.session.revision}", color = HeroSecondary, style = MaterialTheme.typography.labelMedium)
            }
            Text("Cả nhóm còn phải thu", color = HeroSecondary, style = MaterialTheme.typography.bodyMedium)
            VndText(s.groupRemainingVnd, style = MoneyLarge, color = HeroText, fontWeight = null)
            HorizontalDivider(color = HeroSecondary.copy(alpha = 0.25f))
            HeroLine("Tổng phải thu", s.totalObligationsVnd)
            HeroLine("Đã phân bổ", s.allocatedTotalVnd)
            HeroLine("Đã nhận, chờ gán", s.pendingScopeUnallocatedVnd)
            if (s.overpaymentSurplusVnd > 0) HeroLine("Trả dư", s.overpaymentSurplusVnd)
            Text("Người ứng: ${s.session.payerName}", color = HeroSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HeroLine(label: String, amount: Long) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = HeroSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        VndText(amount, color = HeroText, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun PaymentRow(payment: Payment, data: SessionData, people: Map<String, Person>, onClick: () -> Unit) {
    val own = data.allocationsOf(payment.id)
    val status = MainUiFormatting.paymentStatus(payment, own.isNotEmpty())
    val owners = own.mapNotNull { a ->
        data.summary.personSummaries.firstOrNull { ps -> ps.obligations.any { it.obligation.id == a.obligationId } }?.person?.displayName
    }.distinct()
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(payment.senderName ?: "Người gửi chưa rõ", style = MaterialTheme.typography.titleSmall, color = Ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                MutedText(listOfNotNull(sourceLabel(payment.source), payment.txnCode?.let { "Mã $it" }, payment.note).joinToString(" · "))
            }
            VndText(payment.amountVnd, prefix = "+", color = Emerald)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusChip(status.text, status.tone)
            Spacer(Modifier.weight(1f))
            val holder = owners.joinToString(", ").ifEmpty { payment.assignedPersonId?.let { people[it]?.displayName }.orEmpty() }
            if (holder.isNotEmpty()) Text("Cho $holder", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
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
