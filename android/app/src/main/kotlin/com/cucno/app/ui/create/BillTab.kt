package com.cucno.app.ui.create

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.canAskPermission
import com.cucno.app.markPermissionAsked
import com.cucno.app.openAppSettings
import com.cucno.app.safeLaunch
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.Tone
import com.cucno.app.ui.components.AddButton
import com.cucno.app.ui.components.AlertDialog
import com.cucno.app.ui.components.AppCard
import com.cucno.app.ui.components.Buddy
import com.cucno.app.ui.components.Button
import com.cucno.app.ui.components.Callout
import com.cucno.app.ui.components.Field
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.LabeledAmount
import com.cucno.app.ui.components.ListCard
import com.cucno.app.ui.components.Loading
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MoneyField
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.Segmented
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.VndText
import com.cucno.app.ui.components.cta
import com.cucno.app.ui.components.looksFor
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.theme.ChiliInk
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.LeafInk
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.Soft
import com.cucno.app.ui.theme.SunInk
import com.cucno.app.ui.theme.TabularNumbers
import com.cucno.core.domain.model.BillCharge
import com.cucno.core.domain.model.BillItem
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import java.util.UUID

/** Photo of a bill in, list of dishes out; then dishes are given to whoever is picked at the bottom. */
@Composable
fun BillTab(vm: CucNoViewModel) {
    val state by vm.bill.collectAsStateWithLifecycle()
    val reading by vm.billReading.collectAsStateWithLifecycle()
    val error by vm.billError.collectAsStateWithLifecycle()
    val brush by vm.billBrush.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var cameraGranted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var cameraDenied by rememberSaveable { mutableStateOf(false) }
    var cameraAskable by remember { mutableStateOf(canAskPermission(context, Manifest.permission.CAMERA)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        cameraGranted = granted
        cameraAskable = canAskPermission(context, Manifest.permission.CAMERA)
        if (granted) cameraDenied = false
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::readBill) }
    var shot by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) shot?.let(vm::readBill) }
    val choose = { safeLaunch({ vm.notify("Máy này không mở được thư viện ảnh") }) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
    val photograph = { vm.newShot().let { shot = it; safeLaunch({ vm.notify("Máy này không có app chụp ảnh") }) { camera.launch(it) } } }
    // Declaring the camera for the scan screen makes Android refuse the photo intent until this is granted.
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        markPermissionAsked(context, Manifest.permission.CAMERA)
        cameraGranted = ok
        cameraDenied = !ok
        cameraAskable = canAskPermission(context, Manifest.permission.CAMERA)
        if (ok) photograph()
    }
    val takePhoto = {
        when {
            !hasCamera -> vm.notify("Máy này không có máy ảnh")
            cameraGranted -> photograph()
            cameraAskable -> allow.launch(Manifest.permission.CAMERA)
            else -> cameraDenied = true
        }
    }
    var editing by remember { mutableStateOf<BillItem?>(null) }
    var charging by remember { mutableStateOf<BillCharge?>(null) }

    error?.let { Callout(Tone.Pending, it) }
    if (cameraDenied && !cameraGranted && hasCamera) Callout(Tone.Pending, "Chưa có quyền máy ảnh", body = "Bật quyền máy ảnh để chụp hóa đơn.") {
        if (cameraAskable) FilledTonalButton(onClick = { allow.launch(Manifest.permission.CAMERA) }) { Text("Cho phép") }
        else FilledTonalButton(onClick = { if (!openAppSettings(context)) vm.notify("Không mở được cài đặt quyền máy ảnh") }) { Text("Mở cài đặt") }
    }
    if (reading) Column(Modifier.fillMaxWidth().padding(vertical = 40.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Loading()
        MutedText("Đang đọc…")
    }
    val s = state
    if (s == null) {
        if (!reading) AppCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp), verticalAlignment = Alignment.Bottom) { Buddy(2, 78.dp); Buddy(14, 98.dp); Buddy(0, 74.dp) }
                Text("Chụp hóa đơn là đủ", style = MaterialTheme.typography.titleLarge, color = Ink)
                Text("App đọc món và giá, bạn chỉ ai ăn gì.\nĐơn GrabFood, ShopeeFood cũng đọc.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
                if (hasCamera) MainButton(onClick = takePhoto) { Text("Chụp hóa đơn") }
                FilledTonalButton(onClick = choose, modifier = Modifier.cta()) { Text("Chọn ảnh") }
            }
        }
        return
    }

    MutedText(if (brush == null) "Chọn người ở dưới, rồi chạm món họ ăn. Ăn chung cũng được." else "Chạm món ${when (brush) { ME_NAME -> "bạn"; CucNoViewModel.EVERYBODY -> "cả nhóm"; else -> brush }} ăn.", Modifier.padding(horizontal = 4.dp))
    val looks = s.eaters.zip(looksFor(s.eaters)).toMap()
    ListCard(s.bill.items, dividerInset = 4.dp) { item ->
        ItemRow(item, s.owners[item.id].orEmpty().mapNotNull { n -> looks[n]?.let { n to it } }, s.free(item),
            onMore = { vm.giveMore(item.id) }.takeIf { brush?.let { s.had(item.id, it) > 0 } == true && s.free(item) > 0 }, onEdit = { editing = item }) { vm.giveItem(item.id) }
    }
    AddButton("Thêm món") { editing = BillItem(UUID.randomUUID().toString(), "", 1, 0L) }

    if (s.bill.charges.isNotEmpty()) SectionHeader("Phí, giảm giá") {
        if (s.bill.charges.any { it.amountVnd > 0 }) Segmented(listOf("Theo món", "Chia đều"), if (s.chargesEqually) 1 else 0) { i -> vm.updateBill { it.copy(chargesEqually = i == 1) } }
    }
    if (s.bill.charges.isNotEmpty()) ListCard(s.bill.charges, dividerInset = 4.dp) { c ->
        Row(Modifier.fillMaxWidth().clip(FieldShape).clickable(onClickLabel = "Sửa") { charging = c }.heightIn(min = 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            LabeledAmount(c.label, c.amountVnd, color = if (c.amountVnd < 0) LeafInk else Ink, labelColor = Ink)
        }
    }
    AddButton("Thêm phí, giảm giá") { charging = BillCharge(UUID.randomUUID().toString(), "", 0L) }

    val off = s.offBy
    when {
        off == null -> LabeledAmount("Tổng", s.total)
        off == 0L -> Callout(Tone.Positive, "Khớp hóa đơn", body = MoneyVnd.formatVnd(s.total))
        else -> Callout(Tone.Danger, "${MainUiFormatting.offBy(off)} so với hóa đơn",
            body = "Cộng được ${MoneyVnd.formatVnd(s.total)}, hóa đơn ghi ${MoneyVnd.formatVnd(s.bill.statedTotalVnd!!)}. " +
                if (off < 0) "Thiếu món hoặc sai giá?" else "Thừa món hoặc sai giá?")
    }
    Row { TextButton(onClick = { choose() }) { Text("Ảnh khác") }; TextButton(onClick = vm::clearBill) { Text("Bỏ hóa đơn", color = ChiliInk) } }

    editing?.let { item ->
        LineDialog("Món", item.name, item.amountVnd, item.quantity.takeIf { it > 1 }?.let { "Giá của cả $it phần" }, canRemove = s.bill.items.any { it.id == item.id },
            onRemove = { editing = null; vm.updateBill { it.remove(item.id) } }, onDismiss = { editing = null }) { name, amount ->
            editing = null; vm.updateBill { it.edit(item.copy(name = name, amountVnd = amount, reviewReason = null)) }
        }
    }
    charging?.let { c ->
        var off1 by remember(c.id) { mutableStateOf(c.amountVnd < 0) }
        LineDialog("Tên", c.label, kotlin.math.abs(c.amountVnd), null, canRemove = s.bill.charges.any { it.id == c.id },
            extra = { Segmented(listOf("Phí", "Giảm giá"), if (off1) 1 else 0) { off1 = it == 1 } },
            onRemove = { charging = null; vm.updateBill { it.remove(c.id) } }, onDismiss = { charging = null }) { name, amount ->
            charging = null; vm.updateBill { it.edit(c.copy(label = name, amountVnd = if (off1) -amount else amount)) }
        }
    }
}

@Composable
private fun ItemRow(item: BillItem, owners: List<Pair<String, Int>>, free: Int, onMore: (() -> Unit)?, onEdit: () -> Unit, onGive: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(FieldShape).clickable(onClickLabel = "Tính cho người đang chọn", role = Role.Button, onClick = onGive)
            .semantics { stateDescription = if (owners.isEmpty()) "Chưa có ai" else owners.joinToString { it.first } + if (free > 0) ", còn $free phần" else "" }.heightIn(min = 64.dp).padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name.ifBlank { "Chưa có tên" }, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.reviewReason != null) MutedText(item.reviewReason!!, color = SunInk)
            // As tall as a face, so the list stays still when one lands on it.
            Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (item.quantity > 1) MutedText("${item.quantity} phần")
                if (owners.isEmpty()) MutedText(if (item.quantity > 1) "· chưa ai nhận" else "Chưa ai nhận")
                // Six fit on the narrowest phone next to the price.
                owners.take(6).forEach { (_, look) -> Hop(look) }
                if (owners.size > 6) MutedText("+${owners.size - 6}")
                if (owners.isNotEmpty() && free > 0) MutedText("còn $free", color = SunInk)
            }
        }
        if (onMore != null) TextButton(onClick = onMore, modifier = Modifier.semantics { contentDescription = "Thêm một phần ${item.name}" }) { Text("+1") }
        VndText(item.amountVnd)
        IconButton(onClick = onEdit) { SymbolIcon(Symbols.Edit, 34.dp, description = "Sửa ${item.name}") }
    }
}

/** Lands on the row when a dish is given to somebody. */
@Composable
private fun Hop(look: Int) {
    var here by remember { mutableStateOf(false) }
    val size by animateFloatAsState(if (here) 1f else 0.2f, spring(0.45f, Spring.StiffnessMediumLow), label = "hop")
    androidx.compose.runtime.LaunchedEffect(Unit) { here = true }
    Box(Modifier.size(30.dp), contentAlignment = Alignment.BottomCenter) { Buddy(look, 30.dp * size.coerceAtLeast(0f)) }
}

/** What is left to do, in reach of the thumb. */
@Composable
fun BillFooter(vm: CucNoViewModel, nav: AppNavigator) {
    val s = vm.bill.collectAsStateWithLifecycle().value ?: return
    Eaters(vm, s, vm::pickEater)
    val done = s.left.isEmpty()
    Leftovers(s) { vm.updateBill(BillState::shareRest) }
    // The callout with the details can be out of sight; this cannot.
    s.offBy?.takeIf { it != 0L && done }?.let {
        Text("${MainUiFormatting.offBy(it)} so với hóa đơn", style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), color = ChiliInk, modifier = Modifier.padding(horizontal = 4.dp))
    }
    MainButton(onClick = { if (done) vm.transferBillToSplit() else nav.dishes() }, enabled = s.bill.items.isNotEmpty()) {
        Text(if (done) "Sang Chia tiền" else "Chĩa vào ai, nói món đó")
    }
}

/** The people at the table. They get rounder with every dish; the one picked is who the next dish is for. */
@Composable
fun Eaters(vm: CucNoViewModel, s: BillState, onPick: (String) -> Unit) {
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val brush by vm.billBrush.collectAsStateWithLifecycle()
    val payer = vm.split.collectAsStateWithLifecycle().value.payerName.trim().ifEmpty { ME_NAME }
    var adding by remember { mutableStateOf(false) }
    // A discount bigger than the bill has no shares; moving on says so.
    val shares = remember(s) { runCatching(s::shares).getOrDefault(emptyMap()) }
    val most = shares.values.maxOrNull() ?: 0L
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        looksFor(s.eaters).forEachIndexed { i, look ->
            val name = s.eaters[i]
            val share = shares[name] ?: 0L
            val on = brush == name
            val size by animateFloatAsState(if (most == 0L) 40f else 34f + 22f * (share.toFloat() / most), spring(0.5f, Spring.StiffnessLow), label = "fed")
            Eater(name, if (share > 0) MainUiFormatting.shortVnd(share) else " ", on, { onPick(name) }) { Buddy(look, size.dp) }
        }
        if (s.eaters.size > 1) Eater("Cả nhóm", " ", brush == CucNoViewModel.EVERYBODY, { onPick(CucNoViewModel.EVERYBODY) }) {
            Row(horizontalArrangement = Arrangement.spacedBy((-14).dp), verticalAlignment = Alignment.Bottom) { looksFor(s.eaters).take(3).forEach { Buddy(it, 30.dp) } }
        }
        AddButton("Thêm") { adding = true }
        // Saved people wait here; one tap and they are at the table, another takes them off again.
        val away = remember(everyone, s.eaters, payer) { (listOf(payer) + everyone.map { it.displayName }).distinctBy(String::lowercase).filter { n -> s.eaters.none { it.equals(n, true) } }.take(12) }
        looksFor(away).forEachIndexed { i, look -> Eater(away[i], " ", false, { onPick(away[i]) }, Modifier.alpha(0.5f)) { Buddy(look, 40.dp) } }
    }
    if (adding) PersonPickerDialog("Ai nữa?", null, everyone, null, onPick = { it?.let(onPick); adding = false }, onDismiss = { adding = false })
}

/** Portions nobody has taken. Once every dish has somebody, one tap lets them carry the rest too. */
@Composable
fun Leftovers(s: BillState, onShare: () -> Unit) {
    val left = s.left.ifEmpty { return }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Còn ${left.sumOf(s::free)} phần${left.singleOrNull()?.let { " ${it.name}" }.orEmpty()} chưa ai nhận", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), color = SunInk)
        if (left.none { s.owners[it.id].isNullOrEmpty() }) TextButton(onClick = onShare) { Text("Cùng chịu") }
    }
}

@Composable
private fun Eater(name: String, amount: String, on: Boolean, onPick: () -> Unit, modifier: Modifier = Modifier, picture: @Composable () -> Unit) {
    Column(modifier.clip(FieldShape).background(if (on) Soft else androidx.compose.ui.graphics.Color.Transparent).selectable(on, role = Role.RadioButton, onClick = onPick)
        .widthIn(min = 64.dp, max = 92.dp).padding(horizontal = 6.dp, vertical = 6.dp).semantics { contentDescription = "$name $amount" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(56.dp), contentAlignment = Alignment.BottomCenter) { picture() }
        Text(name, style = MaterialTheme.typography.labelMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(amount, style = MaterialTheme.typography.labelSmall.merge(TabularNumbers), color = Muted, maxLines = 1)
    }
}

@Composable
private fun LineDialog(
    label: String, name: String, amountVnd: Long, note: String?, canRemove: Boolean, onRemove: () -> Unit, onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null, onSave: (String, Long) -> Unit
) {
    var typed by remember { mutableStateOf(name) }
    var amountText by remember { mutableStateOf(if (amountVnd == 0L) "" else amountVnd.toString()) }
    val amount = MainUiFormatting.parseVndInput(amountText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (canRemove) "Sửa" else "Thêm") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                extra?.invoke()
                Field(typed, { typed = it }, label, Modifier.fillMaxWidth())
                MoneyField(amountText, "Số tiền") { amountText = it }
                note?.let { MutedText(it) }
                if (canRemove) TextButton(onClick = onRemove) { Text("Xóa", color = ChiliInk) }
            }
        },
        confirmButton = { Button(onClick = { amount?.let { onSave(typed.trim(), it) } }, enabled = amount != null && typed.isNotBlank()) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
