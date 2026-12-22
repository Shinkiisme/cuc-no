package com.debtflow.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.PersonDisc
import com.debtflow.app.ui.components.ScreenTitle
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.screenPadding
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Cài đặt") }
        item { SectionHeader("Đọc thông báo ngân hàng") }
        item {
            AppCard {
                val (label, tone) = listenerStatus(health)
                StatusChip(label, tone)
                MutedText("DebtFlow chỉ đọc thông báo của ngân hàng bạn bật bên dưới, để gợi ý tiền về. " +
                    "Nội dung, số dư và OTP không rời khỏi máy và không bao giờ tự trừ nợ.")
                Button(onClick = { context.startActivity(ListenerHealthMonitor.buildNotificationListenerSettingsIntent()) },
                    modifier = Modifier.cta()) { Text("Mở cài đặt quyền thông báo") }
            }
        }
        item { SectionHeader("Ngân hàng được đọc") }
        item {
            ListCard(vm.allowlist.banks, dividerInset = 18.dp) { bank ->
                val on = bank.packageName in enabled
                ListRow(bank.displayName, Modifier.toggleable(on, role = Role.Switch) { vm.allowlist.setEnabled(bank.packageName, it) },
                    meta = bank.packageName, trailing = { Switch(checked = on, onCheckedChange = null) })
            }
        }
        item { SectionHeader("Hồ sơ khuôn mặt") }
        if (people.isEmpty()) item { EmptyState("Chưa có người nào", "Người trong đợt thu sẽ hiện ở đây.") }
        else item {
            ListCard(people) { p ->
                val n = counts[p.id] ?: 0
                ListRow(p.displayName, onClick = sessionId?.let { s -> { nav.person(s, p.id) } }, leading = { PersonDisc(p.displayName, p.id) },
                    trailing = { StatusChip(if (n > 0) "$n mẫu" else "Chưa có", if (n > 0) Tone.Positive else Tone.Neutral) })
            }
        }
        item { SectionHeader("Trợ lý AI cho quan hệ (tùy chọn)") }
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nhờ AI gợi ý câu như “Huy giống Lan”", style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                    Switch(checked = llmEnabled, onCheckedChange = vm::setLlmEnabled)
                }
                MutedText("Mặc định tắt. Chỉ gửi câu đã ẩn danh (P1, A1…), không bao giờ gửi thông báo ngân hàng hay ảnh. " +
                    "Gợi ý luôn cần bạn xác nhận.")
                Field(llmUrl, vm::setLlmUrl, "Địa chỉ proxy", Modifier.fillMaxWidth(), enabled = llmEnabled, keyboard = KeyboardType.Uri)
                Field(llmToken, vm::setLlmToken, "Token (không bắt buộc)", Modifier.fillMaxWidth(), enabled = llmEnabled,
                    keyboard = KeyboardType.Password, visual = PasswordVisualTransformation())
            }
        }
        item {
            SectionHeader("Dữ liệu mẫu")
        }
        item {
            FilledTonalButton(onClick = { vm.restoreDemo(); nav.tab("ledger") }, modifier = Modifier.cta()) {
                Text("Khôi phục ví dụ Phúc (215.000đ)")
            }
            MutedText("Nếu ví dụ đã có, ứng dụng mở lại và giữ nguyên các thay đổi của bạn.", Modifier.padding(start = 4.dp, top = 8.dp))
        }
    }
}
