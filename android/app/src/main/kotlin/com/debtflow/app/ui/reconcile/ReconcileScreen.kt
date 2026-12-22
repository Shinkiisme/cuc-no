package com.debtflow.app.ui.reconcile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.ReconcileInputs
import com.debtflow.app.ui.SessionData
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AlertDialog
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.BackButton
import com.debtflow.app.ui.components.Button
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.FilledTonalButton
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.MainButton
import com.debtflow.app.ui.components.MoneyFigure
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.PersonBuddy
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.SenderPicture
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TextButton
import com.debtflow.app.ui.components.Tick
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.ledger.sourceLabel
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.core.domain.engine.ReconciliationEngine
import com.debtflow.core.domain.model.AllocationAssignment
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentVerificationStatus
import com.debtflow.core.domain.model.ReconciliationCandidate

@Composable
fun ReconcileScreen(vm: DebtFlowViewModel, sessionId: String, paymentId: String, nav: AppNavigator) {
    val data by remember(sessionId) { vm.sessionData(sessionId) }.collectAsStateWithLifecycle(remember(sessionId) { vm.shownData(sessionId) })
    val busy by vm.busy.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val d = data
    val payment = d?.payments?.firstOrNull { it.id == paymentId }
    if (d == null || payment == null) {
        SheetScreen(header = { BackButton { nav.back() } }) { item { EmptyState("Đang mở…", "Lâu quá thì khoản này đã bị xóa.") } }
        return
    }
    val own = d.allocationsOf(payment.id)
    val obligationName = d.summary.personSummaries.flatMap { ps -> ps.obligations.map { it.obligation.id to "${ps.person.displayName} · ${it.obligation.description}" } }.toMap()

    SheetScreen(header = {
        BackButton { nav.back() }
        PaymentHeader(payment, own.isNotEmpty())
    }) {
        when (payment.verificationStatus) {
            PaymentVerificationStatus.PENDING_REVIEW -> item {
                Callout(Tone.Pending, "Tiền này của “${d.summary.session.title}” à?",
                    body = "Chưa trừ nợ ai.") {
                    Wrap {
                        Button(onClick = { vm.verifyInScope(d, payment, surplus = false) }, enabled = !busy) { Text("Đúng") }
                        FilledTonalButton(onClick = { vm.verifyInScope(d, payment, surplus = true) }, enabled = !busy) { Text("Trả dư") }
                        TextButton(onClick = { vm.markOutOfScope(d, payment) }, enabled = !busy) { Text("Không phải", color = ChiliInk) }
                    }
                }
            }
            PaymentVerificationStatus.VERIFIED_IN_SCOPE -> when {
                payment.isOverpaymentSurplus -> item {
                    Callout(Tone.Pending, "Tiền trả dư",
                        body = "Không bù cho nợ của ai.") {
                        FilledTonalButton(onClick = { vm.verifyInScope(d, payment, surplus = false) }, enabled = !busy) { Text("Không phải trả dư") }
                    }
                }
                own.isEmpty() -> confirmSection(this, vm, d, payment, busy, nav)
                else -> {
                    item { SectionHeader("Đã trừ cho") }
                    item {
                        AppCard {
                            own.forEach { LabeledAmount(obligationName[it.obligationId] ?: "Khoản", it.amountVnd) }
                            FilledTonalButton(onClick = { vm.undo(d, payment) }, enabled = !busy) { Text("Hoàn tác") }
                        }
                    }
                    val holders = d.summary.personSummaries.filter { ps -> ps.obligations.any { ob -> own.any { it.obligationId == ob.obligation.id } } }
                    MainUiFormatting.rememberSenderFor(payment, holders.map { it.person }, people)?.let { p ->
                        item {
                            Callout(Tone.Neutral, "Nhớ “${payment.senderName}” là ${p.displayName}?",
                                body = "Trả hộ một lần thì thôi.") {
                                FilledTonalButton(onClick = { vm.addAlias(p, payment.senderName.orEmpty()) }, enabled = !busy) { Text("Nhớ tên này") }
                            }
                        }
                    }
                    reassignSection(this, vm, d, payment, busy, obligationName, nav)
                }
            }
            else -> item {
                Callout(Tone.Neutral, MainUiFormatting.paymentStatus(payment, false).text,
                    body = "Không tính vào nợ của ai.") {
                    if (payment.verificationStatus == PaymentVerificationStatus.OUT_OF_SCOPE)
                        FilledTonalButton(onClick = { vm.verifyInScope(d, payment, surplus = false) }, enabled = !busy) { Text("Đưa lại vào đơn") }
                }
            }
        }
    }
}

@Composable
private fun PaymentHeader(p: Payment, allocated: Boolean) {
    val status = MainUiFormatting.paymentStatus(p, allocated)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.senderName ?: "Chưa rõ ai gửi", style = MaterialTheme.typography.headlineSmall, color = Ink, modifier = Modifier.semantics { heading() })
            MoneyFigure(p.amountVnd, prefix = "+", style = MaterialTheme.typography.displayMedium, color = LeafInk)
            StatusChip(status.text, status.tone, Modifier.padding(top = 2.dp))
        }
        SenderPicture(p.senderName, 116.dp)
    }
    Column(Modifier.padding(start = 4.dp, top = 12.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (!p.note.isNullOrBlank()) Text("“${p.note}”", style = MaterialTheme.typography.bodyMedium, color = Ink)
        MutedText(listOfNotNull(sourceLabel(p.source), p.txnCode?.let { "Mã $it" }, p.accountMask?.let { "TK $it" }).joinToString(" · "))
    }
}

private fun confirmSection(
    scope: androidx.compose.foundation.lazy.LazyListScope, vm: DebtFlowViewModel, d: SessionData,
    payment: Payment, busy: Boolean, nav: AppNavigator
) = with(scope) {
    val people = d.summary.personSummaries.map { it.person }
    val result = ReconciliationEngine().reconcile(payment, people,
        ReconcileInputs.obligations(d.summary), ReconcileInputs.syntheticAllocations(d.summary))
    result.decisionQuestion?.let { q -> item { Callout(Tone.Pending, q) } }
    if (result.isTruncated) item { MutedText("Khoản cũ hơn thì tự chọn ở dưới.") }
    item { SectionHeader("Chắc là của") }
    if (result.candidates.isEmpty() && result.groups.isEmpty()) item { EmptyState("Không đoán được", "Tự chọn ở dưới, hoặc để sau.") }
    items(result.candidates.take(6), key = { it.id }) { c ->
        CandidateCard(c, d, "Trừ nợ ${c.personName}", busy) {
            // Stay when the sender is still unknown so the screen can offer to remember them.
            val known = payment.senderName.isNullOrBlank() || MainUiFormatting.senderKnown(vm.people.value, payment.senderName)
            vm.confirmAllocations(d, payment, c.assignments) { if (known) nav.back() }
        }
    }
    if (result.groups.isNotEmpty()) item { SectionHeader("Hay là trả cho cả") }
    items(result.groups, key = { it.id }) { c -> CandidateCard(c, d, "Trừ nợ ${c.personName}", busy) { vm.confirmAllocations(d, payment, c.assignments) { nav.back() } } }
    item { SectionHeader("Tự chọn") }
    item { ManualPicker(vm, d, payment, busy, nav) }
    item {
        Wrap {
            FilledTonalButton(onClick = { vm.verifyInScope(d, payment, surplus = true) }, enabled = !busy) { Text("Trả dư") }
            TextButton(onClick = { vm.markOutOfScope(d, payment) }, enabled = !busy) { Text("Không phải", color = ChiliInk) }
        }
    }
}

private fun reassignSection(
    scope: androidx.compose.foundation.lazy.LazyListScope, vm: DebtFlowViewModel, d: SessionData, payment: Payment,
    busy: Boolean, obligationName: Map<String, String>, nav: AppNavigator
) = with(scope) {
    val own = d.allocationsOf(payment.id)
    val holders = d.summary.personSummaries.filter { ps -> ps.obligations.any { ob -> own.any { it.obligationId == ob.obligation.id } } }
    val holderIds = holders.map { it.person.id }.toSet()
    val targets = ReconcileInputs.openForReassign(d.summary, own).filter { it.obligation.personId !in holderIds }
        .groupBy { it.obligation.personId }
    item { SectionHeader("Nhầm người?") }
    item {
        AppCard {
            if (targets.isEmpty()) MutedText("Không còn ai nợ.")
            var pending by remember { mutableStateOf<Pair<String, List<AllocationAssignment>>?>(null) }
            Wrap {
                targets.forEach { (personId, rows) ->
                    val name = d.summary.personSummaries.first { it.person.id == personId }.person.displayName
                    val assignments = ReconcileInputs.fillAssignments(rows.sortedBy { it.obligation.createdAtMillis }, payment.amountVnd)
                    FilledTonalButton(onClick = { pending = name to assignments }, enabled = !busy && assignments.isNotEmpty()) {
                        Text("Chuyển sang $name · ${MoneyVnd.formatVnd(assignments.sumOf { it.amountVnd })}", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            pending?.let { (name, assignments) ->
                AlertDialog(
                    onDismissRequest = { pending = null },
                    title = { Text("Chuyển sang $name?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Từ: ${holders.joinToString { it.person.displayName }}")
                            assignments.forEach { LabeledAmount(obligationName[it.obligationId] ?: "Khoản", it.amountVnd) }
                        }
                    },
                    confirmButton = {
                        Button(onClick = { pending = null; vm.reassign(d, payment, assignments) { nav.back() } }, enabled = !busy) { Text("Chuyển") }
                    },
                    dismissButton = { TextButton(onClick = { pending = null }) { Text("Hủy") } }
                )
            }
        }
    }
    // Synthetic allocations count this payment's own amounts as held, so the engine only proposes other open rows.
    val preview = ReconciliationEngine().reconcile(payment.copy(assignedPersonId = null), d.summary.personSummaries.map { it.person },
        ReconcileInputs.obligations(d.summary), ReconcileInputs.syntheticAllocations(d.summary))
    val others = preview.candidates.filter { it.personId !in holderIds }.take(4)
    if (others.isNotEmpty()) item { SectionHeader("Hoặc là của") }
    items(others, key = { "r-" + it.id }) { c ->
        CandidateCard(c, d, "Chuyển sang ${c.personName}", busy) { vm.reassign(d, payment, c.assignments) { nav.back() } }
    }
}

@Composable
private fun CandidateCard(c: ReconciliationCandidate, d: SessionData, actionLabel: String, busy: Boolean, onConfirm: () -> Unit) {
    val several = c.assignments.mapNotNull { a -> d.summary.personSummaries.firstOrNull { ps -> ps.obligations.any { it.obligation.id == a.obligationId } } }.distinct().size > 1
    val desc = d.summary.personSummaries.flatMap { ps -> ps.obligations.map { ob ->
        ob.obligation.id to if (several) "${ps.person.displayName} · ${ob.obligation.description}" else ob.obligation.description
    } }.toMap()
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonBuddy(c.personName, c.personId, 56.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(c.personName, style = MaterialTheme.typography.titleMedium, color = Ink)
                c.assignments.singleOrNull()?.let { MutedText(desc[it.obligationId] ?: "Khoản") }
            }
            VndText(c.totalAllocatedVnd, style = MaterialTheme.typography.titleLarge)
        }
        Wrap {
            if (c.isExactMatch) StatusChip("Vừa đủ", Tone.Positive)
            if (c.isPartial) StatusChip("Trả một phần", Tone.Pending)
            if (c.isCombined) StatusChip("Gộp ${c.assignments.size} khoản", Tone.Neutral)
            if (c.unallocatedRemainderVnd > 0) StatusChip("Dư ${MoneyVnd.formatVnd(c.unallocatedRemainderVnd)}", Tone.Pending)
        }
        if (c.assignments.size > 1) c.assignments.forEach { LabeledAmount(desc[it.obligationId] ?: "Khoản", it.amountVnd) }
        if (c.evidenceReasons.isNotEmpty()) MutedText(c.evidenceReasons.joinToString(" · "))
        if (c.isExactMatch) MainButton(onClick = onConfirm, enabled = !busy) { Text(actionLabel) }
        else FilledTonalButton(onClick = onConfirm, enabled = !busy, modifier = Modifier.cta()) { Text(actionLabel) }
    }
}

@Composable
private fun ManualPicker(vm: DebtFlowViewModel, d: SessionData, payment: Payment, busy: Boolean, nav: AppNavigator) {
    val open = ReconcileInputs.openObligations(d.summary)
    val names = d.summary.personSummaries.associate { it.person.id to it.person.displayName }
    val checked = remember(payment.id, d.revision) { mutableStateMapOf<String, Boolean>() }
    val amounts = remember(payment.id, d.revision) { mutableStateMapOf<String, String>() }
    val chosen = open.filter { checked[it.obligation.id] == true }.map {
        AllocationAssignment(it.obligation.id, MainUiFormatting.parseVndInput(amounts[it.obligation.id].orEmpty()) ?: 0L)
    }
    val total = chosen.sumOf { it.amountVnd }
    val invalid = chosen.isEmpty() || chosen.any { a -> a.amountVnd <= 0 || a.amountVnd > open.first { it.obligation.id == a.obligationId }.remainingVnd } ||
        total > payment.amountVnd
    AppCard {
        if (open.isEmpty()) MutedText("Không còn ai nợ.")
        open.forEach { ob ->
            val id = ob.obligation.id
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(FieldShape).toggleable(checked[id] == true, role = Role.Checkbox) {
                    checked[id] = it
                    if (it && amounts[id].isNullOrEmpty()) amounts[id] = minOf(ob.remainingVnd, payment.amountVnd).toString()
                }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tick(checked[id] == true, Modifier.padding(end = 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${names[ob.obligation.personId] ?: "?"} · ${ob.obligation.description}", style = MaterialTheme.typography.titleSmall, color = Ink)
                        MutedText("Còn ${MoneyVnd.formatVnd(ob.remainingVnd)}")
                    }
                }
                if (checked[id] == true) Field(amounts[id].orEmpty(), { v -> amounts[id] = v.filter(Char::isDigit) }, "Số tiền",
                    Modifier.width(132.dp), keyboard = KeyboardType.Number)
            }
        }
        LabeledAmount("Đã chọn, trong ${MoneyVnd.formatVnd(payment.amountVnd)}", total, color = if (total > payment.amountVnd) ChiliInk else Ink)
        MainButton(onClick = { vm.confirmAllocations(d, payment, chosen) { nav.back() } }, enabled = !busy && !invalid) { Text("Trừ nợ") }
        TextButton(onClick = { vm.notify("Để đó, chưa trừ nợ ai"); nav.back() }, modifier = Modifier.cta()) { Text("Để sau") }
    }
}
