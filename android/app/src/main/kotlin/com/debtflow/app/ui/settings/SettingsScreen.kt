package com.debtflow.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.BuildConfig
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.ConfirmDialog
import com.debtflow.app.ui.components.EmptyState
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.ListRow
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.PersonDisc
import com.debtflow.app.ui.components.ScreenTitle
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.screenPadding
import com.debtflow.app.ui.incoming.listenerStatus
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.Ink
import com.debtflow.core.domain.model.ListenerConnectionState
import com.debtflow.feature.notification.ListenerHealthMonitor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(vm: DebtFlowViewModel, nav: AppNavigator) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshListenerPermission() }
    val context = LocalContext.current
    val health by vm.health.snapshot.collectAsStateWithLifecycle()
    val enabled by vm.allowlist.enabledPackages.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val counts by vm.faceCounts.collectAsStateWithLifecycle()
    val sessionId by vm.currentSessionId.collectAsStateWithLifecycle()
    var restoring by remember { mutableStateOf<Uri?>(null) }
    var showLicenses by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::saveBackup) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoring = uri }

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
                // Android 13+ greys out this permission for apps installed from an APK file until the user allows it.
                if (Build.VERSION.SDK_INT >= 33 && health.state == ListenerConnectionState.NOT_ENABLED) {
                    MutedText("Nếu máy báo “Cài đặt bị hạn chế”: mở Thông tin ứng dụng, bấm dấu ⋮ ở góc trên, " +
                        "chọn “Cho phép cài đặt bị hạn chế”, rồi quay lại bật quyền.")
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }, modifier = Modifier.cta()) { Text("Mở Thông tin ứng dụng") }
                }
            }
        }
        item { SectionHeader("Ngân hàng được đọc") }
        item {
            ListCard(vm.allowlist.banks, dividerInset = 18.dp) { bank ->
                val on = bank.packageName in enabled
                ListRow(bank.displayName, Modifier.toggleable(on, role = Role.Switch) { vm.allowlist.setEnabled(bank.packageName, it) },
                    trailing = { Switch(checked = on, onCheckedChange = null) })
            }
        }
        item { SectionHeader("Người đã lưu") }
        if (people.isEmpty()) item { EmptyState("Chưa có người nào", "Người trong đợt thu sẽ hiện ở đây.") }
        else item {
            ListCard(people) { p ->
                val n = counts[p.id] ?: 0
                ListRow(p.displayName, onClick = { nav.person(sessionId ?: "none", p.id) }, leading = { PersonDisc(p.displayName, p.id) },
                    trailing = { StatusChip(if (n > 0) "$n mẫu mặt" else "Chưa có mẫu mặt", if (n > 0) Tone.Positive else Tone.Neutral) })
            }
        }
        item { SectionHeader("Sao lưu sổ") }
        item {
            AppCard {
                MutedText("Sổ chỉ nằm trên máy này: gỡ app hoặc mất máy là mất sổ. Hãy lưu một bản sao ra file. " +
                    "File chứa tên và số tiền, không có mẫu khuôn mặt.")
                Button(onClick = { save.launch("DebtFlow-" + SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date()) + ".json") },
                    modifier = Modifier.cta()) { Text("Lưu bản sao") }
                FilledTonalButton(onClick = { open.launch(arrayOf("*/*")) }, modifier = Modifier.cta()) { Text("Khôi phục từ bản sao") }
            }
        }
        item { SectionHeader("Giới thiệu") }
        item {
            AppCard {
                Text("DebtFlow ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Miễn phí, chạy hoàn toàn trên máy. App không xin quyền truy cập mạng nên không thể tự gửi dữ liệu của bạn đi đâu.")
                Wrap {
                    FilledTonalButton(onClick = { vm.openExample(); nav.tab("ledger") }) { Text("Mở ví dụ mẫu") }
                    TextButton(onClick = { showLicenses = true }) { Text("Giấy phép nguồn mở") }
                }
            }
        }
    }
    restoring?.let { uri ->
        ConfirmDialog("Thay toàn bộ sổ hiện tại?", "Mọi đợt thu và giao dịch đang có trên máy sẽ được thay bằng dữ liệu trong file.",
            "Thay bằng bản sao", { restoring = null }) { vm.restoreBackup(uri) }
    }
    if (showLicenses) {
        val text = remember { context.assets.open("licenses.txt").bufferedReader().use { it.readText() } }
        AlertDialog(onDismissRequest = { showLicenses = false }, title = { Text("Giấy phép nguồn mở") },
            text = { Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Đóng") } })
    }
}
