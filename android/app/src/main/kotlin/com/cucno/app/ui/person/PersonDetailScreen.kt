package com.cucno.app.ui.person

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.safeLaunch
import com.cucno.app.ui.BothWays
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.PayRequest
import com.cucno.app.ui.StatusLabel
import com.cucno.app.ui.Tone
import com.cucno.app.ui.qr
import com.cucno.app.ui.share
import com.cucno.app.ui.shareText
import com.cucno.app.ui.bothWays
import com.cucno.app.ui.components.AlertDialog
import com.cucno.app.ui.components.AppCard
import com.cucno.app.ui.components.BackButton
import com.cucno.app.ui.components.Button
import com.cucno.app.ui.components.Callout
import com.cucno.app.ui.components.CloseUp
import com.cucno.app.ui.components.ConfirmDialog
import com.cucno.app.ui.components.Crowd
import com.cucno.app.ui.components.Field
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.LabeledAmount
import com.cucno.app.ui.components.ListCard
import com.cucno.app.ui.components.ListRow
import com.cucno.app.ui.components.LocalLooks
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MoneyField
import com.cucno.app.ui.components.MoneyFigure
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.NameDialog
import com.cucno.app.ui.components.PayToDialog
import com.cucno.app.ui.components.RemovableChip
import com.cucno.app.ui.components.Seat
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.StatusChip
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.VndText
import com.cucno.app.ui.components.Wrap
import com.cucno.app.ui.components.anotherLook
import com.cucno.app.ui.components.cta
import com.cucno.app.ui.components.toEdges
import com.cucno.app.ui.ledger.ObligationDialog
import com.cucno.app.ui.ledger.Transfers
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.theme.ChiliInk
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.LeafInk
import com.cucno.app.ui.theme.Muted
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.NETTED
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.PaymentVerificationStatus
import com.cucno.core.domain.model.ReminderDraft
import com.cucno.core.domain.model.toId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonDetailScreen(vm: CucNoViewModel, sessionId: String, personId: String, nav: AppNavigator) {
    val data by remember(sessionId) { vm.sessionData(sessionId) }.collectAsStateWithLifecycle(remember(sessionId) { vm.shownData(sessionId) })
    val people by vm.everyone.collectAsStateWithLifecycle()
    val counts by vm.faceCounts.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val faceBusy by vm.faceBusy.collectAsStateWithLifecycle()
    val ps = data?.summary?.personSummaries?.firstOrNull { it.person.id == personId }
    val group = data?.summary?.group
    // In an order several people paid for, one can owe others than me.
    val owes = if (group != null) group.transfers.filter { it.fromId == personId }.sumOf { it.amountVnd } else ps?.remainingVnd ?: 0
    val onlyMe = ps != null && ps.remainingVnd == owes
    val clear = owes == 0L && (if (group != null) group.done.any { it.fromId == personId } else ps != null)
    val person = ps?.person ?: people.firstOrNull { it.id == personId }
    val reminder = data?.reminders.orEmpty().filter { it.personId == personId }.maxByOrNull { it.createdAtMillis }
    val orders by vm.orders.collectAsStateWithLifecycle()
    val guesses by vm.guesses.collectAsStateWithLifecycle()
    val drafts by vm.pendingDrafts.collectAsStateWithLifecycle()
    val justPaid = drafts.firstOrNull { d -> guesses[d.id]?.let { it.sessionId == sessionId && it.candidate.personId == personId } == true }
    val payer = data?.summary?.session?.payerName.orEmpty()
    val payee = if (group != null) ME_NAME else payer.ifEmpty { ME_NAME }
    val payTo = vm.settings.payTo(payee)
    var paying by remember { mutableStateOf(false) }
    var addingAccount by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
        vm.enrollFace(personId, uris)
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Obligation?>(null) }
    var voiding by remember { mutableStateOf<Obligation?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var alias by remember { mutableStateOf("") }

    val crowd = remember { Crowd(closeUp = true) }
    val looks = LocalLooks.current

    SheetScreen(header = {
        val look = looks[personId]
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            BackButton { nav.back() }
            if (look != null) FilledTonalButton(onClick = { vm.settings.saveLooks(looks + (personId to anotherLook(look, looks.values))) }) {
                SymbolIcon(Symbols.Shuffle, 36.dp, Modifier.padding(end = 6.dp))
                Text("Đổi dạng")
            }
        }
        // The remark has its own line above the head, so it never moves the body.
        Text(crowd.line, style = MaterialTheme.typography.titleSmall, color = Muted, textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 44.dp).clearAndSetSemantics {})
        if (look != null && person != null) CloseUp(crowd, Seat(personId, person.displayName, look, owes, MoneyVnd.formatVnd(owes), paid = clear),
            Modifier.height(224.dp).toEdges())
    }) {
        item {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(person?.displayName ?: "Không thấy người này", style = MaterialTheme.typography.headlineMedium, color = Ink, modifier = Modifier.weight(1f).semantics { heading() })
                    if (person != null && personId != ME) TextButton(onClick = { renaming = true }) { Text("Đổi tên") }
                }
                if (owes > 0) {
                    Text("Còn nợ", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                        MoneyFigure(owes, style = MaterialTheme.typography.displayMedium)
                        if (onlyMe) FilledTonalButton(onClick = { paying = true }, enabled = !busy) { Text("Trả rồi") }
                    }
                }
                val s = ps?.let(MainUiFormatting::personStatus) ?: StatusLabel("Xong", Tone.Positive).takeIf { clear }
                if (s != null && s.tone != Tone.Danger) StatusChip(s.text, s.tone, Modifier.padding(top = 4.dp)) // "Còn …" would repeat the figure above
            }
        }
        if (person != null && personId != ME) bothWays(orders, personId)?.let { both -> item { BothWaysCard(person.displayName, both, busy) { vm.setOff(person, both) } } }
        val netted = data?.payments.orEmpty().filter { it.id.startsWith(NETTED) && it.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE && personId in listOf(it.assignedPersonId, it.receiverId) }
        items(netted.distinctBy { it.id.substringBeforeLast(':') }, key = { it.id }) { p ->
            val groupTotal = netted.filter { it.id.substringBeforeLast(':') == p.id.substringBeforeLast(':') && (personId == ME || it.toId == p.toId) }.sumOf { it.amountVnd }
            Callout(Tone.Positive, "Đã cấn trừ ${MoneyVnd.formatVnd(groupTotal)}") {
                FilledTonalButton(onClick = { vm.undoSettlement(p) }, enabled = !busy) { Text("Hoàn tác") }
            }
        }
        val d = data
        if (d != null && group != null) {
            // When they owe nobody but me, the button above does it.
            val shown = { from: String, to: String, done: Boolean -> personId in listOf(from, to) && (done || !onlyMe) }
            if (group.transfers.any { shown(it.fromId, it.toId, false) } || group.done.any { shown(it.fromId, it.toId, true) }) item { Transfers(vm, nav, d, group, busy, shown) }
        }
        if (ps != null) {
            justPaid?.let { money -> item {
                Callout(Tone.Pending, "${money.senderName ?: ps.person.displayName} vừa gửi ${MoneyVnd.formatVnd(money.amountVnd)}", body = "Xem trước rồi hãy nhắc.") {
                    FilledTonalButton(onClick = { nav.tab("incoming") }) { Text("Xem tiền về") }
                }
            } }
            if (ps.remainingVnd > 0) {
                item { SectionHeader("Nhắc nợ") }
                item {
                    AppCard {
                        MutedText("App chỉ soạn, bạn tự gửi.")
                        MainButton(onClick = { vm.generateReminder(sessionId, personId) }, enabled = ps.canRemindIndividually && !busy) { Text("Soạn lời nhắc") }
                        if (!ps.canRemindIndividually) ps.blockRemindReason?.let { MutedText(it) }
                        else if (payTo == null) TextButton(onClick = { addingAccount = true }, modifier = Modifier.cta()) { Text("Kèm mã QR chuyển khoản") }
                    }
                }
                reminder?.let { draft -> item(key = draft.id) {
                    ReminderCard(draft, payTo?.let { PayRequest(sessionId, data?.summary?.session?.title.orEmpty(), personId, ps.person.displayName, ps.remainingVnd, it) }) { vm.notify(it) }
                } }
            }
            if (group == null) item {
                AppCard {
                    LabeledAmount("Tổng nợ", ps.totalOwedVnd)
                    LabeledAmount("Đã trả", ps.allocatedVnd, color = LeafInk)
                    if (ps.surplusVnd > 0) LabeledAmount("Trả dư", ps.surplusVnd)
                    data?.summary?.session?.title?.let { MutedText("Trong “$it”") }
                }
            }
            if (ps.obligations.isNotEmpty()) item { SectionHeader("Các khoản") }
            if (ps.obligations.isNotEmpty()) item {
                ListCard(ps.obligations, dividerInset = 4.dp) { ob ->
                    Column(Modifier.padding(start = 4.dp, top = 12.dp)) {
                        LabeledAmount(ob.obligation.description, ob.obligation.amountVnd, Modifier.padding(end = 4.dp), labelColor = Ink)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MutedText(when (ob.remainingVnd) { 0L -> "Xong"; ob.obligation.amountVnd -> "Chưa trả"; else -> "Còn ${MoneyVnd.formatVnd(ob.remainingVnd)}" }, Modifier.weight(1f))
                            TextButton(onClick = { editing = ob.obligation }, enabled = !busy) { Text("Sửa", style = MaterialTheme.typography.titleSmall) }
                            TextButton(onClick = { voiding = ob.obligation }, enabled = !busy) {
                                Text("Xóa", style = MaterialTheme.typography.titleSmall, color = ChiliInk)
                            }
                        }
                    }
                }
            }
        }
        val elsewhere = orders.filter { it.session.id != sessionId }.flatMap { o ->
            val left = o.group?.transfers?.filter { it.fromId == personId }?.sumOf { it.amountVnd } ?: o.personSummaries.firstOrNull { it.person.id == personId }?.remainingVnd ?: 0
            val mine = o.group?.transfers.orEmpty().filter { it.fromId == ME && it.toId == personId }.sumOf { it.amountVnd }
            listOf(Triple(o.session, "Còn ", left), Triple(o.session, "Tôi nợ ", mine)).filter { it.third > 0 }
        }
        if (elsewhere.isNotEmpty()) item { SectionHeader("Đơn khác") }
        if (elsewhere.isNotEmpty()) item {
            ListCard(elsewhere, dividerInset = 4.dp) { (session, words, owed) ->
                ListRow(session.title, onClick = { nav.person(session.id, personId) }, titleEnd = { VndText(owed, prefix = words, color = if (words == "Còn ") ChiliInk else Ink) })
            }
        }
        if (person != null) item { SectionHeader("Tên khác") }
        // Keyed, so rows arriving above do not close the keyboard.
        if (person != null) item(key = "alias") {
            AppCard {
                MutedText(if (personId == ME) "Thấy tên này trong tin nhắn, app biết là tôi." else "Thấy tên này trong tin nhắn hay ngân hàng, app đoán là ${person.displayName}.")
                if (person.aliases.isNotEmpty()) Wrap {
                    person.aliases.forEach { name -> RemovableChip(name) { vm.removeAlias(person, name) } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(alias, { alias = it }, "Tên khác", Modifier.weight(1f))
                    TextButton(onClick = { vm.addAlias(person, alias); alias = "" }, enabled = alias.isNotBlank()) { Text("Thêm") }
                }
            }
        }
        item { SectionHeader("Nhớ mặt") }
        item {
            AppCard {
                if ((counts[personId] ?: 0) > 0) Text("Đã có ${counts[personId]} mẫu", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Để app đoán trong ảnh nhóm. Không giữ ảnh, chỉ lưu trên máy này." + if (personId == ME) "" else " Hỏi ${person?.displayName ?: "người này"} trước đã.")
                FilledTonalButton(
                    onClick = { safeLaunch({ vm.notify("Máy này không mở được thư viện ảnh") }) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                    enabled = !faceBusy && person != null, modifier = Modifier.cta()
                ) { Text(if (faceBusy) "Đang xem ảnh…" else "Chọn 1 đến 3 ảnh") }
                if ((counts[personId] ?: 0) > 0) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.cta()) { Text("Xóa mẫu mặt", color = ChiliInk) }
                }
            }
        }
        if (person != null && personId != ME && ps == null && group?.people?.any { it.id == personId } != true) item {
            TextButton(onClick = { deleting = true }, modifier = Modifier.cta()) { Text("Xóa người này", color = ChiliInk) }
        }
    }
    if (paying && ps != null) PaidDialog(ps.person.displayName, ps.remainingVnd, { paying = false }) { amount -> data?.let { vm.markPaid(it, ps, amount) } }
    if (addingAccount) PayToDialog(payee, null, { addingAccount = false }) { vm.settings.savePayTo(payee, it) }
    if (renaming && person != null) NameDialog("Đổi tên", "Tên", person.displayName, { renaming = false }) { vm.renamePerson(person, it) }
    if (deleting && person != null) ConfirmDialog("Xóa ${person.displayName}?", "Tên ngân hàng và mẫu mặt đã nhớ cũng mất.",
        "Xóa", { deleting = false }) { vm.deletePerson(person) { nav.back() } }
    val d = data
    editing?.let { item ->
        ObligationDialog(item, onDismiss = { editing = null }) { description, amount ->
            editing = null
            d?.let { vm.updateObligation(it, item.id, description, amount) }
        }
    }
    voiding?.let { item ->
        ConfirmDialog("Xóa khoản này?", "${item.description} ${MoneyVnd.formatVnd(item.amountVnd)} sẽ bị bỏ khỏi đơn.",
            "Xóa khoản", { voiding = null }) { d?.let { vm.voidObligations(it, listOf(item.id)) } }
    }
    if (confirmDelete) ConfirmDialog("Xóa mẫu mặt?",
        "App sẽ quên mặt ${person?.displayName ?: "người này"}. Nợ vẫn còn nguyên.",
        "Xóa", { confirmDelete = false }) { vm.deleteFaceTemplates(personId) }
}

/** Two debts in opposite directions, and one button that sets them off. */
@Composable
private fun BothWaysCard(name: String, both: BothWays, busy: Boolean, onSetOff: () -> Unit) {
    val left = both.theyOweVnd - both.iOweVnd
    AppCard {
        LabeledAmount("$name nợ tôi", both.theyOweVnd, labelColor = Ink)
        Column {
            LabeledAmount("Tôi nợ $name", both.iOweVnd, labelColor = Ink)
            MutedText(both.iOweIn.joinToString(", "))
        }
        FilledTonalButton(onClick = onSetOff, enabled = !busy, modifier = Modifier.cta()) {
            Text("Cấn trừ, " + when { left > 0 -> "$name còn ${MoneyVnd.formatVnd(left)}"; left < 0 -> "tôi còn ${MoneyVnd.formatVnd(-left)}"; else -> "hết nợ nhau" })
        }
    }
}

/** Filled in with everything they owe, since that is what most people pay. */
@Composable
internal fun PaidDialog(name: String, owedVnd: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by remember { mutableStateOf(owedVnd.toString()) }
    val amount = MainUiFormatting.parseVndInput(text)
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("$name trả bao nhiêu?") },
        text = { MoneyField(text, "Số tiền") { text = it } },
        confirmButton = { Button(onClick = { onDismiss(); amount?.let(onSave) }, enabled = amount != null) { Text("Trừ nợ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun ReminderCard(draft: ReminderDraft, pay: PayRequest?, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    if (draft.isInvalidated) {
        Callout(Tone.Danger, "Số nợ đã đổi, đừng gửi câu này", body = draft.messageText)
        return
    }
    val qr by produceState<Bitmap?>(null, pay) { value = pay?.let { withContext(Dispatchers.Default) { it.qr() } } }
    AppCard {
        Text(draft.messageText, style = MaterialTheme.typography.bodyLarge, color = Ink)
        qr?.let {
            Image(it.asImageBitmap(), "Mã QR chuyển khoản ${MoneyVnd.formatVnd(pay?.amountVnd ?: 0)}", filterQuality = FilterQuality.None,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(FieldShape).background(Color.White).padding(10.dp).size(208.dp))
        }
        Wrap {
            FilledTonalButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Lời nhắc", draft.messageText))
            }) { Text("Sao chép") }
            val code = qr
            if (pay == null || code == null) Button(onClick = { shareText(context, draft.messageText) }) { Text("Gửi qua…") }
            else {
                FilledTonalButton(onClick = { shareText(context, draft.messageText) }) { Text("Gửi chữ") }
                Button(enabled = !sending, onClick = {
                    sending = true
                    scope.launch {
                        try {
                            if (!pay.share(context, code, draft.messageText)) onError("Không mở được ứng dụng gửi")
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            onError("Chưa gửi được ảnh. Thử lại.")
                        } finally {
                            sending = false
                        }
                    }
                }) { Text("Gửi mã QR") }
            }
        }
    }
}
