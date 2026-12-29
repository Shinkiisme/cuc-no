package com.cucno.app.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.SessionData
import com.cucno.app.ui.components.AlertDialog
import com.cucno.app.ui.components.ConfirmDialog
import com.cucno.app.ui.components.Crowd
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.ListCard
import com.cucno.app.ui.components.ListRow
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.PersonBuddy
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.VndText
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.onlyMyDebt
import com.cucno.app.ui.shareText
import com.cucno.app.ui.theme.ChiliInk
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.TabularNumbers
import com.cucno.app.ui.transferMessage
import com.cucno.core.domain.model.GroupLedger
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.NETTED
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.Settlement
import com.cucno.core.domain.model.Spend
import com.cucno.core.domain.model.TICKED

/** The sheet of an order somebody else paid for too: who still sends whom how much, and what it was for. */
fun LazyListScope.groupOrder(vm: CucNoViewModel, nav: AppNavigator, d: SessionData, g: GroupLedger, crowd: Crowd, busy: Boolean) {
    val waiting = d.summary.unassignedInScopePayments.firstOrNull()
    val payer = g.onlyMyDebt()
    val mine = g.transfers.firstOrNull { it.fromId == ME }
    val add = { nav.spend(d.summary.session.id) }
    item {
        LaunchedEffect(mine) { if (mine != null) crowd.say("Tôi cũng là một cục.") }
        when {
            waiting != null -> Lead("${waiting.senderName ?: "Ai đó"} gửi ${MoneyVnd.formatVnd(waiting.amountVnd)}", crowd, "Của ai?", { nav.reconcile(waiting.sessionId, waiting.id) }, add)
            payer == null -> Lead("Ai chuyển cho ai", crowd, null, {}, null, if (g.transfers.isEmpty()) null else "${g.transfers.size} lần chuyển là hết nợ.")
            mine != null -> Lead("Tôi nợ ${g.name(payer)}", crowd, "Trả rồi", { vm.settle(Settlement(d.summary.session.id, ME, mine.toId, mine.amountVnd)) }, add, enabled = !busy)
            else -> Lead("Tôi trả ${g.name(payer)} rồi", crowd, null, {}, add)
        }
    }
    val all = payer == null || waiting != null
    // My one debt already has the button above, so only what is done is listed.
    if (all || mine == null) item { Transfers(vm, nav, d, g, busy) { from, _, _ -> all || from == ME } }
    if (all) item {
        val context = LocalContext.current
        val message = transferMessage(d.summary, vm.settings.payTo(ME_NAME))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // With money waiting, asking whose it is comes first.
            if (waiting != null) { if (message != null) FilledTonalButton(onClick = { shareText(context, message) }, modifier = Modifier.fillMaxWidth()) { Text("Gửi cả nhóm") } }
            else {
                if (message != null) MainButton(onClick = { shareText(context, message) }) { Text("Gửi cả nhóm") }
                FilledTonalButton(onClick = add, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Thêm khoản") }
            }
        }
    }
    item { SectionHeader("Đã chi") }
    // Keyed, so money arriving above does not close its dialogs.
    item(key = "spends") { Spends(vm, d, g, busy) }
}

/** The transfers of whoever [shown] says, still to be made or done. A row keeps its place when it is ticked off. */
@Composable
fun Transfers(vm: CucNoViewModel, nav: AppNavigator, d: SessionData, g: GroupLedger, busy: Boolean, shown: (fromId: String, toId: String, done: Boolean) -> Boolean) {
    data class Row(val from: String, val to: String, val amount: Long, val payment: Payment?)
    val rows = (g.transfers.map { Row(it.fromId, it.toId, it.amountVnd, null) } + g.done.map { Row(it.fromId, it.toId, it.amountVnd, it.payment) })
        .filter { shown(it.from, it.to, it.payment != null) }.sortedWith(compareByDescending<Row> { it.amount }.thenBy { it.from }.thenBy { it.to })
    ListCard(rows, dividerInset = 4.dp) { r ->
        val p = r.payment
        TransferRow(g, r.from, r.to, r.amount, done = p != null, note = if (p?.id?.startsWith(NETTED) == true) "Cấn trừ" else null, enabled = !busy,
            action = when { p == null -> if (r.from == ME) "Trả rồi" else "Xong"; p.id.startsWith(TICKED) -> "Hoàn tác"; else -> "Xem" }) {
            when {
                p == null -> vm.settle(Settlement(d.summary.session.id, r.from, r.to, r.amount))
                p.id.startsWith(TICKED) -> vm.undoSettlement(p)
                else -> nav.reconcile(p.sessionId, p.id)
            }
        }
    }
}

@Composable
private fun TransferRow(g: GroupLedger, fromId: String, toId: String, amountVnd: Long, done: Boolean, note: String?, enabled: Boolean, action: String, onAction: () -> Unit) {
    val names = MainUiFormatting.trayNames(listOf(g.name(fromId), g.name(toId)))
    val amount = MoneyVnd.formatVnd(amountVnd)
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f).alpha(if (done) 0.5f else 1f).clearAndSetSemantics { contentDescription = "${names[0]} chuyển ${names[1]} $amount" + if (done) ", xong" else "" },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            End(names[0], fromId)
            Arrow()
            End(names[1], toId)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                val style = MaterialTheme.typography.titleSmall.merge(TabularNumbers)
                Text(amount, style = style, color = Ink, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize))
                if (note != null) MutedText(note)
            }
        }
        if (done) TextButton(onClick = onAction, enabled = enabled) { Text(action, style = MaterialTheme.typography.titleSmall) }
        else FilledTonalButton(onClick = onAction, enabled = enabled) { Text(action) }
    }
}

@Composable
private fun End(name: String, id: String) {
    Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PersonBuddy(name, id, 36.dp)
        Text(name, style = MaterialTheme.typography.labelMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Arrow() {
    val color = Muted
    Canvas(Modifier.size(24.dp, 14.dp)) {
        val y = size.height / 2; val tip = size.width - 2.dp.toPx(); val w = 2.6.dp.toPx(); val barb = 5.dp.toPx()
        drawLine(color, Offset(2.dp.toPx(), y), Offset(tip, y), w, StrokeCap.Round)
        drawLine(color, Offset(tip - barb, y - barb), Offset(tip, y), w, StrokeCap.Round)
        drawLine(color, Offset(tip - barb, y + barb), Offset(tip, y), w, StrokeCap.Round)
    }
}

@Composable
private fun Spends(vm: CucNoViewModel, d: SessionData, g: GroupLedger, busy: Boolean) {
    var open by remember { mutableStateOf<Spend?>(null) }
    var editing by remember { mutableStateOf<Obligation?>(null) }
    var deleting by remember { mutableStateOf<Spend?>(null) }
    ListCard(g.spends, dividerInset = 4.dp) { s ->
        ListRow(s.title, meta = "${g.name(s.payerId)} ứng" + if (s.sharers.size == 1) " cho ${g.name(s.sharers[0])}" else ", chia ${s.sharers.size}",
            onClick = { open = s }, titleEnd = { VndText(s.amountVnd) })
    }
    open?.let { s -> AlertDialog(
        onDismissRequest = { open = null }, title = { Text(s.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ListCard(s.obligations, dividerInset = 4.dp) { ob ->
                    ListRow(g.name(ob.personId), meta = ob.description.takeIf { it != s.title }, onClick = { open = null; editing = ob }, titleEnd = { VndText(ob.amountVnd) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = null }) { Text("Đóng") } },
        dismissButton = { TextButton(onClick = { open = null; deleting = s }, enabled = !busy) { Text("Xóa khoản", color = ChiliInk) } }
    ) }
    editing?.let { ob -> ObligationDialog(ob, onDismiss = { editing = null }) { description, amount -> editing = null; vm.updateObligation(d, ob.id, description, amount) } }
    deleting?.let { s -> ConfirmDialog("Xóa khoản này?", "${s.title} ${MoneyVnd.formatVnd(s.amountVnd)} sẽ bị bỏ khỏi đơn.", "Xóa khoản", { deleting = null }) { vm.voidObligations(d, s.obligations.map { it.id }) } }
}
