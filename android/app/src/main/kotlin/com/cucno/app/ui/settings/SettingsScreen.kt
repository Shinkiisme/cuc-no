package com.cucno.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.BuildConfig
import com.cucno.app.R
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.Tone
import com.cucno.app.ui.components.AlertDialog
import com.cucno.app.ui.components.AppCard
import com.cucno.app.ui.components.Button
import com.cucno.app.ui.components.ConfirmDialog
import com.cucno.app.ui.components.EggSwitch
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.ListCard
import com.cucno.app.ui.components.ListRow
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.PayToDialog
import com.cucno.app.ui.components.PersonBuddy
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.Segmented
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.StatusChip
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.TableTitle
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.cta
import com.cucno.app.ui.incoming.listenerStatus
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.theme.Ink
import com.cucno.core.domain.model.ListenerConnectionState
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.PayTo
import com.cucno.feature.notification.ListenerHealthMonitor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(vm: CucNoViewModel, nav: AppNavigator) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshListenerPermission() }
    val context = LocalContext.current
    val health by vm.health.snapshot.collectAsStateWithLifecycle()
    val enabled by vm.allowlist.enabledPackages.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val counts by vm.faceCounts.collectAsStateWithLifecycle()
    val sessionId by vm.currentSessionId.collectAsStateWithLifecycle()
    var restoring by remember { mutableStateOf<Uri?>(null) }
    var account by remember { mutableStateOf<Pair<String, PayTo?>?>(null) }
    val askAlerts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { given ->
        vm.settings.alerts = given
        if (!given) vm.notify("Máy đang chặn thông báo của app")
    }
    // Reading bank notifications without being able to say anything would be half the job.
    val listening = health.state != ListenerConnectionState.NOT_ENABLED
    LaunchedEffect(listening) {
        if (!listening || vm.settings.alertsChosen) return@LaunchedEffect
        vm.settings.alerts = true
        if (Build.VERSION.SDK_INT >= 33 && !NotificationManagerCompat.from(context).areNotificationsEnabled()) askAlerts.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    var showLicenses by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::saveBackup) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoring = uri }

    SheetScreen(header = { TableTitle("Cài đặt", symbol = Symbols.Settings) }) {
        item {
            val modes = listOf(null to "Theo máy", false to "Sáng", true to "Tối")
            SectionHeader("Giao diện") {
                Segmented(modes.map { it.second }, modes.indexOfFirst { it.first == vm.settings.dark }) { vm.settings.dark = modes[it].first }
            }
        }
        item {
            ListRow("Bớt vô tri", Modifier.toggleable(vm.settings.calm, role = Role.Switch) { vm.settings.calm = it }, meta = "Mọi người đứng yên.",
                trailing = { EggSwitch(vm.settings.calm) })
        }
        item { SectionHeader("Bản mới") }
        item {
            ListRow("Tự cập nhật", Modifier.toggleable(vm.updater.auto, role = Role.Switch) { vm.updater.auto = it; vm.checkUpdate() },
                meta = "Có Wi-Fi thì tự tải, bạn chỉ bấm Cài.", trailing = { EggSwitch(vm.updater.auto) })
        }
        item {
            if (vm.updater.found != null) UpdateOffer(vm, canWait = false)
            else FilledTonalButton(onClick = { vm.checkUpdate(byHand = true) }, modifier = Modifier.cta()) { Text("Tìm bản mới") }
        }
        item { SectionHeader("Nhận tiền") }
        item {
            val accounts = vm.settings.payTos.toList()
            if (accounts.isNotEmpty()) ListCard(accounts, dividerInset = 4.dp) { (name, to) ->
                ListRow(name, meta = "${to.bank.name} · ${to.account}", onClick = { account = name to to })
            }
            if (vm.settings.payTo(ME_NAME) == null) AppCard {
                MutedText("Có số tài khoản thì lời nhắc kèm mã QR.\nQuét là xong, khỏi gõ.")
                FilledTonalButton(onClick = { account = ME_NAME to null }, modifier = Modifier.cta()) { Text("Thêm tài khoản") }
            }
        }
        item { SectionHeader("Thông báo ngân hàng") }
        item {
            AppCard {
                val (label, tone) = listenerStatus(health)
                StatusChip(label, tone)
                MutedText("Chỉ đọc ngân hàng bạn bật ở dưới.\nKhông gửi đi đâu, không tự trừ nợ.")
                MainButton(onClick = { context.startActivity(ListenerHealthMonitor.buildNotificationListenerSettingsIntent()) }) { Text("Mở phần cấp quyền") }
                if (health.state == ListenerConnectionState.CONNECTING || health.state == ListenerConnectionState.DISCONNECTED) {
                    MutedText("Nếu chờ lâu chưa nhận, thử kết nối lại hoặc tắt rồi bật lại Cục Nợ trong phần cấp quyền.")
                    TextButton(onClick = { vm.refreshListenerPermission(forceRebind = true) }, modifier = Modifier.cta()) { Text("Kết nối lại") }
                }
                // Android 13+ greys out this permission for apps installed from an APK file until the user allows it.
                if (Build.VERSION.SDK_INT >= 33 && health.state == ListenerConnectionState.NOT_ENABLED) {
                    MutedText("Bị chặn? Mở Thông tin ứng dụng, bấm ⋮, chọn “Cho phép cài đặt bị hạn chế”.")
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }, modifier = Modifier.cta()) { Text("Mở Thông tin ứng dụng") }
                }
            }
        }
        item {
            val on = vm.settings.alerts && NotificationManagerCompat.from(context).areNotificationsEnabled()
            ListRow("Báo khi tiền vào, tiền ra", Modifier.toggleable(on, role = Role.Switch) { want ->
                vm.settings.alerts = want
                if (want && !on) {
                    if (Build.VERSION.SDK_INT >= 33) askAlerts.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.notify("Máy đang chặn thông báo của app")
                }
            }, trailing = { EggSwitch(on) })
        }
        item { SectionHeader("Ngân hàng") }
        item {
            ListCard(vm.allowlist.banks, dividerInset = 4.dp) { bank ->
                val on = bank.packageName in enabled
                ListRow(bank.displayName, Modifier.toggleable(on, role = Role.Switch) { vm.allowlist.setEnabled(bank.packageName, it) },
                    trailing = { EggSwitch(on) })
            }
        }
        if (people.isNotEmpty()) item { SectionHeader("Mọi người") }
        if (people.isNotEmpty()) item {
            ListCard(people) { p ->
                val n = counts[p.id] ?: 0
                ListRow(p.displayName, onClick = { nav.person(sessionId ?: "none", p.id) }, leading = { PersonBuddy(p.displayName, p.id) },
                    trailing = { if (n > 0) StatusChip("Đã nhớ mặt", Tone.Positive) })
            }
        }
        item { SectionHeader("Sao lưu sổ") }
        item {
            AppCard {
                MutedText("Gỡ app hay mất máy là mất sổ.\nLưu một file phòng hờ.")
                Button(onClick = { save.launch("CucNo-" + SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date()) + ".json") },
                    modifier = Modifier.cta()) { Text("Lưu bản sao") }
                FilledTonalButton(onClick = { open.launch(arrayOf("*/*")) }, modifier = Modifier.cta()) { Text("Khôi phục") }
            }
        }
        item { SectionHeader("Giới thiệu") }
        item {
            AppCard {
                Text("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Miễn phí. Chỉ dùng mạng để tải bản mới.\nẢnh và giọng nói dùng xong là bỏ.")
                TextButton(onClick = { showLicenses = true }) { Text("Giấy phép nguồn mở") }
            }
        }
    }
    account?.let { (name, to) -> PayToDialog(name, to, { account = null }) { new -> vm.settings.savePayTo(name, new) } }
    restoring?.let { uri ->
        ConfirmDialog("Thay cả sổ đang có?", "Mọi đơn trên máy sẽ bị thay bằng file này.",
            "Thay sổ", { restoring = null }) { vm.restoreBackup(uri) }
    }
    if (showLicenses) {
        val text = remember { context.assets.open("licenses.txt").bufferedReader().use { it.readText() } }
        AlertDialog(onDismissRequest = { showLicenses = false }, title = { Text("Giấy phép nguồn mở") },
            text = { Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Đóng") } })
    }
}
