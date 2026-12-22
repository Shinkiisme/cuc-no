package com.debtflow.app.ui.incoming

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.BuildConfig
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.DraftGuess
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AlertDialog
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Button
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.FilledTonalButton
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.MoneyField
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.SenderPicture
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.Symbols
import com.debtflow.app.ui.components.TableTitle
import com.debtflow.app.ui.components.TextButton
import com.debtflow.app.ui.components.Tick
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.ledger.OrderItem
import com.debtflow.app.ui.ledger.PaymentRow
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.core.domain.model.DedupStatus
import com.debtflow.core.domain.model.ListenerConnectionState
import com.debtflow.core.domain.model.ListenerHealthSnapshot
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.NotificationDraft
import com.debtflow.core.domain.model.ParsedBankCredit
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.SessionLedgerSummary
import com.debtflow.feature.notification.NotificationSimulator
import java.text.DateFormat
import java.util.Date

fun listenerStatus(snapshot: ListenerHealthSnapshot): Pair<String, Tone> = when (snapshot.state) {
    ListenerConnectionState.CONNECTED -> "Đang nhận" to Tone.Positive
    ListenerConnectionState.DISCONNECTED -> "Đang mất kết nối" to Tone.Danger
    ListenerConnectionState.CONNECTING -> "Đang kết nối" to Tone.Pending
    ListenerConnectionState.NOT_ENABLED -> "Chưa bật" to Tone.Danger
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomingPaymentsScreen(vm: DebtFlowViewModel, nav: AppNavigator) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshListenerPermission() }
    val health by vm.health.snapshot.collectAsStateWithLifecycle()
    val drafts by vm.pendingDrafts.collectAsStateWithLifecycle()
    val data by vm.currentData.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val guesses by vm.guesses.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    val simResults by vm.simResults.collectAsStateWithLifecycle()
    var showManual by remember { mutableStateOf(false) }
    var showSim by remember { mutableStateOf(false) }
    val d = data

    SheetScreen(header = { TableTitle("Tiền về", symbol = Symbols.Incoming, subtitle = d?.let { "Vào “${it.summary.session.title}”" } ?: "Chưa có đơn nào.") }) {
        item {
            val (label, tone) = listenerStatus(health)
            // Working is the normal state, so it takes one quiet row; anything else asks for attention.
            if (health.state == ListenerConnectionState.CONNECTED) ListCard(listOf(label)) {
                ListRow("Thông báo ngân hàng", meta = "${health.enabledPackages.size} app đang bật", onClick = { nav.tab("settings") }, trailing = { StatusChip(it, tone) })
            } else Callout(tone, "Thông báo ngân hàng: ${label.lowercase()}") {
                FilledTonalButton(onClick = { nav.tab("settings") }) { Text("Mở Cài đặt") }
            }
        }
        item {
            Wrap {
                Button(onClick = { showManual = true }, enabled = d != null) { Text("Nhập tay") }
                if (BuildConfig.DEBUG) FilledTonalButton(onClick = { showSim = true }) { Text("Mô phỏng thông báo") }
            }
        }
        item { SectionHeader("Chờ bạn xem") }
        if (drafts.isEmpty()) item { EmptyState("Chưa có tiền mới") }
        items(drafts, key = { it.id }) { draft ->
            DraftCard(draft, canAct = d != null, guess = guesses[draft.id],
                orders = orders.filter { it.groupRemainingVnd > 0 }.ifEmpty { listOfNotNull(d?.summary) },
                mergeTarget = d?.let { MainUiFormatting.mergeTarget(draft, it.payments) },
                onGuess = { g -> vm.acceptGuess(draft, g) { p ->
                    // A sender seen for the first time: the next page offers to remember the name.
                    if (!p.senderName.isNullOrBlank() && !MainUiFormatting.senderKnown(vm.people.value, p.senderName)) nav.reconcile(p.sessionId, p.id)
                } },
                onAccept = { order -> vm.acceptDraft(draft, order) { p -> nav.reconcile(p.sessionId, p.id) } },
                onMerge = { id -> vm.mergeDraft(draft, id) },
                onDismiss = { vm.dismissDraft(draft) })
        }
        if (d != null && d.payments.isNotEmpty()) {
            item { SectionHeader("Trong đơn này") }
            val names = people.associateBy { it.id }
            item { ListCard(d.payments) { p -> PaymentRow(p, d, names) { nav.reconcile(p.sessionId, p.id) } } }
        }
    }

    if (showManual && d != null) ManualPaymentDialog(vm::parsePasted, onDismiss = { showManual = false }) { amount, sender, note, code, verify, pasted ->
        showManual = false
        vm.createManualPayment(d.summary.session.id, amount, sender, note, code, verify, pasted) { p -> nav.reconcile(p.sessionId, p.id) }
    }

    if (showSim) {
        ModalBottomSheet(onDismissRequest = { showSim = false }) {
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Mô phỏng thông báo", style = MaterialTheme.typography.headlineSmall, color = Ink)
                        MutedText("Dữ liệu giả từ “Ngân hàng thử”. Chạm để bật ngân hàng demo và gửi thử.")
                        FilledTonalButton(onClick = { vm.simulateAll() }) { Text("Chạy cả 10") }
                    }
                }
                item {
                    ListCard(NotificationSimulator.scenario(), dividerInset = 4.dp) { n ->
                        ListRow(n.label, meta = n.bigText.replace('\n', ' '), onClick = { vm.simulate(n) },
                            below = simResults[n.key]?.let { r -> { StatusChip(r, if (r.startsWith("Đã bỏ qua")) Tone.Neutral else Tone.Positive) } })
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: NotificationDraft, canAct: Boolean, guess: DraftGuess?, orders: List<SessionLedgerSummary>, mergeTarget: Payment?,
    onGuess: (DraftGuess) -> Unit, onAccept: (sessionId: String) -> Unit, onMerge: (String) -> Unit, onDismiss: () -> Unit
) {
    // A payment entered after the notification arrived can still make a "new" draft a repeat.
    val status = if (draft.dedupStatus == DedupStatus.UNIQUE && mergeTarget != null) DedupStatus.SUSPECT_DUPLICATE else draft.dedupStatus
    val (label, tone) = when (status) {
        DedupStatus.UNIQUE -> "Mới" to Tone.Positive
        DedupStatus.SUSPECT_DUPLICATE -> "Có thể trùng" to Tone.Pending
        DedupStatus.CONFLICT -> "Cần xem lại" to Tone.Danger
        DedupStatus.LINKED_TO_PAYMENT -> "Đã ghi" to Tone.Neutral
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SenderPicture(draft.senderName)
            Column(Modifier.weight(1f)) {
                Text(draft.senderName ?: "Chưa rõ ai gửi", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText(listOfNotNull(draft.txnCode?.let { "Mã $it" }, draft.note).joinToString(" · "))
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                VndText(draft.amountVnd, prefix = "+", color = LeafInk)
                StatusChip(label, tone)
            }
        }
        if (status == DedupStatus.SUSPECT_DUPLICATE) MutedText(
            if (mergeTarget == null) "Giống một khoản đã có. Trùng thì bỏ qua."
            else "Giống: " + listOfNotNull(mergeTarget.senderName ?: "Chưa rõ ai gửi", MoneyVnd.formatVnd(mergeTarget.amountVnd),
                mergeTarget.txnCode?.let { "Mã $it" },
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(mergeTarget.occurredAtMillis ?: mergeTarget.receivedAtMillis))).joinToString(" · "))
        val g = guess?.takeIf { status == DedupStatus.UNIQUE }
        if (g != null) Text("Chắc là ${g.candidate.personName} trả “${g.sessionTitle}”" + when {
            g.candidate.isPartial -> ", mới một phần"
            g.candidate.unallocatedRemainderVnd > 0 -> ", dư ${MoneyVnd.formatVnd(g.candidate.unallocatedRemainderVnd)}"
            else -> ""
        }, style = MaterialTheme.typography.bodyMedium, color = Ink)
        Wrap {
            when (status) {
                DedupStatus.SUSPECT_DUPLICATE -> {
                    Button(onClick = { mergeTarget?.let { onMerge(it.id) } }, enabled = canAct && mergeTarget != null) { Text("Gộp lại") }
                    OrderChoice("Không trùng", orders, canAct, main = false, onAccept)
                }
                DedupStatus.CONFLICT -> MutedText("Trùng mã nhưng khác nội dung. Xem lại trong app ngân hàng.")
                else -> {
                    if (g != null) Button(onClick = { onGuess(g) }) { Text("Trừ nợ ${g.candidate.personName}") }
                    OrderChoice(if (g != null) "Không phải" else "Nhận vào đơn", orders, canAct, main = g == null, onAccept)
                }
            }
            TextButton(onClick = onDismiss) { Text("Bỏ qua") }
        }
    }
}

/** Takes the money into an order; asks which one only when several are still open. */
@Composable
private fun OrderChoice(label: String, orders: List<SessionLedgerSummary>, enabled: Boolean, main: Boolean, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val go = { if (orders.size > 1) open = true else orders.firstOrNull()?.let { onPick(it.session.id) } ?: Unit }
    Box {
        if (main) Button(onClick = go, enabled = enabled) { Text(label) } else FilledTonalButton(onClick = go, enabled = enabled) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            orders.forEach { o -> OrderItem(o.session.title, o.groupRemainingVnd) { open = false; onPick(o.session.id) } }
        }
    }
}

@Composable
private fun ManualPaymentDialog(
    parse: (String) -> ParsedBankCredit?, onDismiss: () -> Unit,
    onSave: (Long, String, String, String, Boolean, ParsedBankCredit?) -> Unit
) {
    var line by remember { mutableStateOf("") }
    var pasted by remember { mutableStateOf<ParsedBankCredit?>(null) }
    var amount by remember { mutableStateOf("") }
    var sender by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var verify by remember { mutableStateOf(true) }
    val value = MainUiFormatting.parseVndInput(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nhập tiền về") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(line, { text ->
                    line = text
                    pasted = parse(text)
                    pasted?.let {
                        amount = it.amountVnd.toString()
                        sender = it.senderName.orEmpty()
                        note = it.note.orEmpty()
                        code = it.txnCode.orEmpty()
                    }
                }, "Dán tin ngân hàng (nếu có)", singleLine = false, maxLines = 3, support = when {
                    line.isBlank() -> null
                    pasted != null -> "Đã điền ở dưới, bạn xem lại."
                    else -> "Không thấy tiền vào. Bạn nhập tay."
                })
                MoneyField(amount, "Số tiền") { amount = it }
                Field(sender, { sender = it }, "Người gửi")
                Field(note, { note = it }, "Nội dung")
                Field(code, { code = it }, "Mã giao dịch (nếu có)")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().toggleable(verify, role = Role.Checkbox) { verify = it }) {
                    Tick(verify, Modifier.padding(end = 12.dp, top = 10.dp, bottom = 10.dp))
                    Text("Tính vào đơn này", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { Button(onClick = { value?.let { onSave(it, sender, note, code, verify, pasted) } }, enabled = value != null) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
