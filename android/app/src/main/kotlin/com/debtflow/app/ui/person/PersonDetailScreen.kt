package com.debtflow.app.ui.person

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.reconcile.FlowRow2
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Terracotta
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.ReminderDraft

@Composable
fun PersonDetailScreen(vm: DebtFlowViewModel, sessionId: String, personId: String) {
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(person?.displayName ?: "Không tìm thấy người", style = MaterialTheme.typography.headlineSmall, color = Ink,
                    modifier = Modifier.weight(1f))
                ps?.let { val s = MainUiFormatting.personStatus(it); StatusChip(s.text, s.tone) }
            }
            data?.summary?.session?.title?.let { MutedText("Đợt thu: $it") }
        }
        if (ps != null) {
            item {
                AppCard {
                    LabeledAmount("Phải trả", ps.totalOwedVnd)
                    LabeledAmount("Đã ghi nhận", ps.allocatedVnd)
                    LabeledAmount("Còn lại", ps.remainingVnd)
                    if (ps.surplusVnd > 0) LabeledAmount("Trả dư", ps.surplusVnd)
                }
            }
            item { SectionHeader("Các khoản") }
            items(ps.obligations, key = { it.obligation.id }) { ob ->
                AppCard {
                    LabeledAmount(ob.obligation.description, ob.obligation.amountVnd)
                    MutedText("Đã ghi nhận ${MoneyVnd.formatVnd(ob.allocatedVnd)} · Còn ${MoneyVnd.formatVnd(ob.remainingVnd)}")
                }
            }
            item {
                SectionHeader("Nhắc riêng")
                AppCard {
                    MutedText("Chỉ tạo nháp để bạn tự gửi. Ứng dụng không bao giờ tự gửi tin.")
                    Button(onClick = { vm.generateReminder(sessionId, personId) }, enabled = ps.canRemindIndividually && !busy,
                        modifier = Modifier.fillMaxWidth()) { Text("Tạo nháp nhắc riêng") }
                    if (!ps.canRemindIndividually) ps.blockRemindReason?.let { MutedText(it) }
                }
            }
            items(reminders, key = { it.id }) { ReminderCard(it) }
        }
        item {
            SectionHeader("Hồ sơ khuôn mặt")
            AppCard {
                Text("${counts[personId] ?: 0} mẫu đã lưu", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Chỉ lưu đặc trưng khuôn mặt đã mã hóa trên máy, không lưu ảnh gốc, không gửi lên mạng. " +
                    "Hãy hỏi ý kiến ${person?.displayName ?: "người này"} trước khi đăng ký.")
                Button(
                    onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !faceBusy && person != null, modifier = Modifier.fillMaxWidth()
                ) { Text(if (faceBusy) "Đang xử lý…" else "Đăng ký khuôn mặt (1–3 ảnh)") }
                if ((counts[personId] ?: 0) > 0) {
                    OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Xóa mẫu khuôn mặt", color = Terracotta)
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Xóa mẫu khuôn mặt?") },
            text = { Text("Mọi mẫu khuôn mặt của ${person?.displayName ?: "người này"} sẽ bị xóa. Lịch sử sổ nợ vẫn giữ nguyên.") },
            confirmButton = { Button(onClick = { confirmDelete = false; vm.deleteFaceTemplates(personId) }) { Text("Xóa") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun ReminderCard(draft: ReminderDraft) {
    val context = LocalContext.current
    if (draft.isInvalidated) {
        Callout(Tone.Danger, "Đã lỗi thời — không sử dụng", body = draft.messageText)
        return
    }
    AppCard {
        StatusChip("Nháp · bản ${draft.sessionRevision}", Tone.Positive)
        Text(draft.messageText, style = MaterialTheme.typography.bodyLarge, color = Ink)
        FlowRow2 {
            OutlinedButton(onClick = {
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
