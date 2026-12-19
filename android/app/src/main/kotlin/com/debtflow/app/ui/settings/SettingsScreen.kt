package com.debtflow.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.incoming.listenerStatus
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.Ink
import com.debtflow.feature.notification.ListenerHealthMonitor

@Composable
fun SettingsScreen(vm: DebtFlowViewModel, nav: AppNavigator) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshListenerPermission() }
    val context = LocalContext.current
    val health by vm.health.snapshot.collectAsStateWithLifecycle()
    val enabled by vm.allowlist.enabledPackages.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val counts by vm.faceCounts.collectAsStateWithLifecycle()
    val sessionId by vm.currentSessionId.collectAsStateWithLifecycle()
    val llmEnabled by vm.llmEnabled.collectAsStateWithLifecycle()
    val llmUrl by vm.llmUrl.collectAsStateWithLifecycle()
    val llmToken by vm.llmToken.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Cài đặt", style = MaterialTheme.typography.headlineSmall, color = Ink) }
        item {
            SectionHeader("Đọc thông báo ngân hàng")
            AppCard {
                val (label, tone) = listenerStatus(health)
                StatusChip(label, tone)
                MutedText("DebtFlow chỉ đọc thông báo của ngân hàng bạn bật bên dưới, để gợi ý tiền về. " +
                    "Nội dung, số dư và OTP không rời khỏi máy và không bao giờ tự trừ nợ.")
                Button(onClick = { context.startActivity(ListenerHealthMonitor.buildNotificationListenerSettingsIntent()) },
                    modifier = Modifier.fillMaxWidth()) { Text("Mở cài đặt quyền thông báo") }
            }
        }
        item { SectionHeader("Ngân hàng được đọc") }
        items(vm.allowlist.banks, key = { it.packageName }) { bank ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(bank.displayName, style = MaterialTheme.typography.titleSmall, color = Ink)
                        MutedText(bank.packageName)
                    }
                    Switch(checked = bank.packageName in enabled, onCheckedChange = { vm.allowlist.setEnabled(bank.packageName, it) })
                }
            }
        }
        item { SectionHeader("Hồ sơ khuôn mặt") }
        items(people, key = { "f-" + it.id }) { p ->
            val n = counts[p.id] ?: 0
            AppCard(onClick = sessionId?.let { s -> { nav.person(s, p.id) } }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
                    StatusChip(if (n > 0) "$n mẫu" else "Chưa có", if (n > 0) Tone.Positive else Tone.Neutral)
                }
            }
        }
        item {
            SectionHeader("Trợ lý AI cho quan hệ (tùy chọn)")
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nhờ AI gợi ý câu như “Huy giống Lan”", style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                    Switch(checked = llmEnabled, onCheckedChange = vm::setLlmEnabled)
                }
                MutedText("Mặc định tắt. Chỉ gửi câu đã ẩn danh (P1, A1…), không bao giờ gửi thông báo ngân hàng hay ảnh. " +
                    "Gợi ý luôn cần bạn xác nhận.")
                OutlinedTextField(llmUrl, vm::setLlmUrl, label = { Text("Địa chỉ proxy") }, singleLine = true,
                    enabled = llmEnabled, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(llmToken, vm::setLlmToken, label = { Text("Token (không bắt buộc)") }, singleLine = true,
                    enabled = llmEnabled, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            SectionHeader("Dữ liệu mẫu")
            OutlinedButton(onClick = { vm.restoreDemo(); nav.tab("ledger") }, modifier = Modifier.fillMaxWidth()) {
                Text("Khôi phục ví dụ Phúc (215.000đ)")
            }
            MutedText("Nếu ví dụ đã có, ứng dụng mở lại và giữ nguyên các thay đổi của bạn.")
        }
    }
}
