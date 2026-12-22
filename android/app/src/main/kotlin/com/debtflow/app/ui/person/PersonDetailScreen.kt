package com.debtflow.app.ui.person

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.ConfirmDialog
import com.debtflow.app.ui.components.DangerButton
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.MoneyFigure
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.NameDialog
import com.debtflow.app.ui.components.PersonDisc
import com.debtflow.app.ui.components.RemovableChip
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.ShareBar
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.screenPadding
import com.debtflow.app.ui.ledger.ObligationDialog
import com.debtflow.app.ui.theme.CoralInk
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Mint
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Well
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Obligation
import com.debtflow.core.domain.model.ReminderDraft

@Composable
fun PersonDetailScreen(vm: DebtFlowViewModel, sessionId: String, personId: String, onDeleted: () -> Unit) {
    val data by remember(sessionId) { vm.sessionData(sessionId) }.collectAsStateWithLifecycle(null)
    val people by vm.people.collectAsStateWithLifecycle()
    val counts by vm.faceCounts.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val faceBusy by vm.faceBusy.collectAsStateWithLifecycle()
    val ps = data?.summary?.personSummaries?.firstOrNull { it.person.id == personId }
    val person = ps?.person ?: people.firstOrNull { it.id == personId }
    val reminders = data?.reminders.orEmpty().filter { it.personId == personId }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
        vm.enrollFace(personId, uris)
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Obligation?>(null) }
    var voiding by remember { mutableStateOf<Obligation?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var alias by remember { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PersonDisc(person?.displayName, personId, size = 60.dp)
                Column(Modifier.weight(1f)) {
                    Text(person?.displayName ?: "Không tìm thấy người", style = MaterialTheme.typography.headlineSmall, color = Ink)
                    data?.summary?.session?.title?.let { MutedText("Đợt thu: $it") }
                }
                if (person != null) TextButton(onClick = { renaming = true }) { Text("Đổi tên") }
            }
        }
        if (ps != null) {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Còn lại", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.weight(1f))
                        val s = MainUiFormatting.personStatus(ps)
                        if (s.tone != Tone.Danger) StatusChip(s.text, s.tone) // "Còn …" would repeat the figure below
                    }
                    MoneyFigure(ps.remainingVnd)
                    ShareBar(listOf(Mint to ps.allocatedVnd, Well to ps.remainingVnd))
                    LabeledAmount("Đã ghi nhận", ps.allocatedVnd)
                    LabeledAmount("Phải trả", ps.totalOwedVnd)
                    if (ps.surplusVnd > 0) LabeledAmount("Trả dư", ps.surplusVnd)
                }
            }
            item { SectionHeader("Các khoản") }
            item {
                if (ps.obligations.isEmpty()) EmptyState("Chưa có khoản nào", "Thêm khoản ở Sổ thu.")
                else ListCard(ps.obligations, dividerInset = 18.dp) { ob ->
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 2.dp)) {
                        LabeledAmount(ob.obligation.description, ob.obligation.amountVnd, labelColor = Ink)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MutedText("Đã ghi nhận ${MoneyVnd.formatVnd(ob.allocatedVnd)} · Còn ${MoneyVnd.formatVnd(ob.remainingVnd)}", Modifier.weight(1f))
                            TextButton(onClick = { editing = ob.obligation }, enabled = !busy) { Text("Sửa", style = MaterialTheme.typography.titleSmall) }
                            TextButton(onClick = { voiding = ob.obligation }, enabled = !busy) {
                                Text("Xóa", style = MaterialTheme.typography.titleSmall, color = CoralInk)
                            }
                        }
                    }
                }
            }
            item {
                SectionHeader("Nhắc riêng")
            }
            item {
                AppCard {
                    MutedText("Chỉ tạo nháp để bạn tự gửi. Ứng dụng không bao giờ tự gửi tin.")
                    Button(onClick = { vm.generateReminder(sessionId, personId) }, enabled = ps.canRemindIndividually && !busy,
                        modifier = Modifier.cta()) { Text("Tạo nháp nhắc riêng") }
                    if (!ps.canRemindIndividually) ps.blockRemindReason?.let { MutedText(it) }
                }
            }
            items(reminders, key = { it.id }) { ReminderCard(it) }
        }
        if (person != null) item { SectionHeader("Tên người gửi đã nhớ") }
        if (person != null) item {
            AppCard {
                MutedText("Tiền từ các tên này sẽ được gợi ý cho ${person.displayName}. Bạn vẫn phải xác nhận.")
                if (person.aliases.isNotEmpty()) Wrap {
                    person.aliases.forEach { name -> RemovableChip(name) { vm.removeAlias(person, name) } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(alias, { alias = it }, "Tên trên tài khoản", Modifier.weight(1f))
                    TextButton(onClick = { vm.addAlias(person, alias); alias = "" }, enabled = alias.isNotBlank()) { Text("Thêm") }
                }
            }
        }
        item { SectionHeader("Hồ sơ khuôn mặt") }
        item {
            AppCard {
                Text("${counts[personId] ?: 0} mẫu đã lưu", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Chỉ lưu đặc trưng khuôn mặt đã mã hóa trên máy, không lưu ảnh gốc, không gửi lên mạng. " +
                    "Hãy hỏi ý kiến ${person?.displayName ?: "người này"} trước khi đăng ký.")
                FilledTonalButton(
                    onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !faceBusy && person != null, modifier = Modifier.cta()
                ) { Text(if (faceBusy) "Đang xử lý…" else "Đăng ký khuôn mặt (1–3 ảnh)") }
                if ((counts[personId] ?: 0) > 0) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.cta()) { Text("Xóa mẫu khuôn mặt", color = CoralInk) }
                }
            }
        }
        if (person != null && ps == null) item {
            TextButton(onClick = { deleting = true }, modifier = Modifier.cta()) { Text("Xóa người này", color = CoralInk) }
        }
    }
    if (renaming && person != null) NameDialog("Đổi tên", "Tên hiển thị", person.displayName, { renaming = false }) { vm.renamePerson(person, it) }
    if (deleting && person != null) ConfirmDialog("Xóa ${person.displayName}?", "Tên đã nhớ và mẫu khuôn mặt của người này sẽ bị xóa.",
        "Xóa", { deleting = false }) { vm.deletePerson(person, onDeleted) }
    val d = data
    editing?.let { item ->
        ObligationDialog(item, emptyList(), onDismiss = { editing = null }) { _, _, description, amount ->
            editing = null
            d?.let { vm.updateObligation(it, item.id, description, amount) }
        }
    }
    voiding?.let { item ->
        ConfirmDialog("Xóa khoản này?", "${item.description} ${MoneyVnd.formatVnd(item.amountVnd)} sẽ không còn tính vào đợt thu.",
            "Xóa khoản", { voiding = null }) { d?.let { vm.voidObligation(it, item.id) } }
    }
    if (confirmDelete) ConfirmDialog("Xóa mẫu khuôn mặt?",
        "Mọi mẫu khuôn mặt của ${person?.displayName ?: "người này"} sẽ bị xóa. Lịch sử sổ nợ vẫn giữ nguyên.",
        "Xóa", { confirmDelete = false }) { vm.deleteFaceTemplates(personId) }
}

@Composable
private fun ReminderCard(draft: ReminderDraft) {
    val context = LocalContext.current
    if (draft.isInvalidated) {
        Callout(Tone.Danger, "Sổ đã thay đổi, đừng dùng lời nhắc này", body = draft.messageText)
        return
    }
    AppCard {
        StatusChip("Nháp, bạn tự gửi", Tone.Positive)
        Text(draft.messageText, style = MaterialTheme.typography.bodyLarge, color = Ink)
        Wrap {
            FilledTonalButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("DebtFlow", draft.messageText))
            }) { Text("Sao chép") }
            Button(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, draft.messageText)
                context.startActivity(Intent.createChooser(send, "Gửi nhắc nhở"))
            }) { Text("Chia sẻ") }
        }
    }
}
