package com.debtflow.app.ui.create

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AddButton
import com.debtflow.app.ui.components.AlertDialog
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Buddy
import com.debtflow.app.ui.components.Button
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.FilledTonalButton
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.MoneyField
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.Segmented
import com.debtflow.app.ui.components.TextButton
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.looksFor
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Soft
import com.debtflow.app.ui.theme.SunInk
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.BillCharge
import com.debtflow.core.domain.model.BillItem
import com.debtflow.core.domain.model.MoneyVnd
import java.util.UUID

/** Photo of a bill in, list of dishes out; then dishes are given to whoever is picked at the bottom. */
@Composable
fun BillTab(vm: DebtFlowViewModel) {
    val state by vm.bill.collectAsStateWithLifecycle()
    val reading by vm.billReading.collectAsStateWithLifecycle()
    val error by vm.billError.collectAsStateWithLifecycle()
    val brush by vm.billBrush.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::readBill) }
    var shot by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) shot?.let(vm::readBill) }
    val choose = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val photograph = { vm.newShot().let { shot = it; try { camera.launch(it) } catch (_: android.content.ActivityNotFoundException) { vm.notify("Máy này không có ứng dụng chụp ảnh") } } }
    var editing by remember { mutableStateOf<BillItem?>(null) }
    var charging by remember { mutableStateOf<BillCharge?>(null) }

    error?.let { Callout(Tone.Pending, it, icon = Icons.Outlined.WarningAmber) }
    if (reading) Column(Modifier.fillMaxWidth().padding(vertical = 40.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CircularProgressIndicator()
        MutedText("Đang đọc hóa đơn…")
    }
    val s = state
    if (s == null) {
        if (!reading) AppCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp), verticalAlignment = Alignment.Bottom) { Buddy(2, 78.dp); Buddy(14, 98.dp); Buddy(0, 74.dp) }
                Text("Chụp hóa đơn là đủ", style = MaterialTheme.typography.titleLarge, color = Ink)
                Text("App đọc tên món và giá, bạn chỉ cần chạm xem ai ăn gì. Ảnh màn hình đơn GrabFood, ShopeeFood cũng đọc được. Đọc ngay trên máy, ảnh không được lưu.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
                Button(onClick = photograph, modifier = Modifier.cta()) { Text("Chụp hóa đơn") }
                FilledTonalButton(onClick = { choose() }, modifier = Modifier.cta()) { Text("Chọn ảnh có sẵn") }
            }
        }
        return
    }

    MutedText(if (brush == null) "Chọn một người ở dưới, rồi chạm các món người đó ăn." else "Chạm món ${when (brush) { DebtFlowViewModel.WRITER -> "bạn"; DebtFlowViewModel.EVERYBODY -> "cả nhóm"; else -> brush }} ăn. Món nào ăn chung thì chọn thêm người khác rồi chạm tiếp.", Modifier.padding(horizontal = 4.dp))
    val looks = s.eaters.zip(looksFor(s.eaters)).toMap()
    ListCard(s.bill.items, dividerInset = 4.dp) { item ->
        ItemRow(item, s.owners[item.id].orEmpty().mapNotNull { n -> looks[n]?.let { n to it } }, onEdit = { editing = item }) { vm.giveItem(item.id) }
    }
    AddButton("Thêm món") { editing = BillItem(UUID.randomUUID().toString(), "", 1, 0L) }

    SectionHeader("Phí và giảm giá") {
        if (s.bill.charges.any { it.amountVnd > 0 }) Segmented(listOf("Theo món", "Chia đều"), if (s.chargesEqually) 1 else 0) { i -> vm.updateBill { it.copy(chargesEqually = i == 1) } }
    }
    if (s.bill.charges.isEmpty()) MutedText("Không có phí hay giảm giá.", Modifier.padding(horizontal = 4.dp))
    else ListCard(s.bill.charges, dividerInset = 4.dp) { c ->
        Row(Modifier.fillMaxWidth().clip(FieldShape).clickable(onClickLabel = "Sửa") { charging = c }.heightIn(min = 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            LabeledAmount(c.label, c.amountVnd, color = if (c.amountVnd < 0) LeafInk else Ink, labelColor = Ink)
        }
    }
    AddButton("Thêm phí hoặc giảm giá") { charging = BillCharge(UUID.randomUUID().toString(), "", 0L) }

    val off = s.offBy
    when {
        off == null -> LabeledAmount("Cộng lại", s.total)
        off == 0L -> Callout(Tone.Positive, "Khớp tổng trên hóa đơn", icon = Icons.Outlined.CheckCircle, body = MoneyVnd.formatVnd(s.total))
        else -> Callout(Tone.Danger, "Lệch ${MoneyVnd.formatVnd(kotlin.math.abs(off))} so với hóa đơn", icon = Icons.Outlined.WarningAmber,
            body = "Các dòng cộng lại ${MoneyVnd.formatVnd(s.total)}, hóa đơn ghi ${MoneyVnd.formatVnd(s.bill.statedTotalVnd!!)}. " +
                if (off < 0) "Có thể thiếu món hoặc đọc sai giá." else "Có thể thừa món hoặc đọc sai giá.")
    }
    Row { TextButton(onClick = { choose() }) { Text("Đọc ảnh khác") }; TextButton(onClick = vm::clearBill) { Text("Bỏ hóa đơn này", color = ChiliInk) } }

    editing?.let { item ->
        LineDialog("Món", item.name, item.amountVnd, item.quantity.takeIf { it > 1 }?.let { "Giá của cả $it phần" }, canRemove = s.bill.items.any { it.id == item.id },
            extra = if (item.quantity > 1) ({ FilledTonalButton(onClick = { editing = null; vm.updateBill { it.apart(item) } }) { Text("Tách thành ${item.quantity} phần riêng") } }) else null,
            onRemove = { editing = null; vm.updateBill { it.remove(item.id) } }, onDismiss = { editing = null }) { name, amount ->
            editing = null; vm.updateBill { it.edit(item.copy(name = name, amountVnd = amount, reviewReason = null)) }
        }
    }
    charging?.let { c ->
        var off1 by remember(c.id) { mutableStateOf(c.amountVnd < 0) }
        LineDialog("Tên", c.label, kotlin.math.abs(c.amountVnd), null, canRemove = s.bill.charges.any { it.id == c.id },
            extra = { Segmented(listOf("Phí cộng thêm", "Giảm giá"), if (off1) 1 else 0) { off1 = it == 1 } },
            onRemove = { charging = null; vm.updateBill { it.remove(c.id) } }, onDismiss = { charging = null }) { name, amount ->
            charging = null; vm.updateBill { it.edit(c.copy(label = name, amountVnd = if (off1) -amount else amount)) }
        }
    }
}

@Composable
private fun ItemRow(item: BillItem, owners: List<Pair<String, Int>>, onEdit: () -> Unit, onGive: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(FieldShape).clickable(onClickLabel = "Tính cho người đang chọn", role = Role.Button, onClick = onGive)
            .semantics { stateDescription = if (owners.isEmpty()) "Chưa có ai" else owners.joinToString { it.first } }.heightIn(min = 64.dp).padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name.ifBlank { "Món chưa có tên" }, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.reviewReason != null) MutedText(item.reviewReason!!, color = SunInk)
            // As tall as a face, so the list stays still when one lands on it.
            Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (item.quantity > 1) MutedText("${item.quantity} phần")
                if (owners.isEmpty()) MutedText(if (item.quantity > 1) "· chưa ai nhận" else "Chưa ai nhận")
                // Six fit on the narrowest phone next to the price.
                owners.take(6).forEach { (_, look) -> Hop(look) }
                if (owners.size > 6) MutedText("+${owners.size - 6}")
            }
        }
        VndText(item.amountVnd)
        IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "Sửa ${item.name}", tint = Muted, modifier = Modifier.size(20.dp)) }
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

/** The people, in reach of the thumb. They get rounder with every dish; the one picked is who the next tap is for. */
@Composable
fun BillFooter(vm: DebtFlowViewModel) {
    val s = vm.bill.collectAsStateWithLifecycle().value ?: return
    val people by vm.people.collectAsStateWithLifecycle()
    val brush by vm.billBrush.collectAsStateWithLifecycle()
    val payer = vm.split.collectAsStateWithLifecycle().value.payerName.trim().ifEmpty { DebtFlowViewModel.WRITER }
    var adding by remember { mutableStateOf(false) }
    // A discount bigger than the bill has no shares; moving on says so.
    val shares = remember(s) { runCatching(s::lines).getOrDefault(emptyList()).groupBy { it.personId }.mapValues { (_, l) -> MoneyVnd.safeSumVnd(l.map { it.amountVnd }) } }
    val most = shares.values.maxOrNull() ?: 0L
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        looksFor(s.eaters).forEachIndexed { i, look ->
            val name = s.eaters[i]
            val share = shares[name] ?: 0L
            val on = brush == name
            val size by animateFloatAsState(if (most == 0L) 40f else 34f + 22f * (share.toFloat() / most), spring(0.5f, Spring.StiffnessLow), label = "fed")
            Eater(name, if (share > 0) MainUiFormatting.shortVnd(share) else " ", on, { vm.pickEater(name) }) { Buddy(look, size.dp) }
        }
        if (s.eaters.size > 1) Eater("Cả nhóm", " ", brush == DebtFlowViewModel.EVERYBODY, { vm.pickEater(DebtFlowViewModel.EVERYBODY) }) {
            Row(horizontalArrangement = Arrangement.spacedBy((-14).dp), verticalAlignment = Alignment.Bottom) { looksFor(s.eaters).take(3).forEach { Buddy(it, 30.dp) } }
        }
        AddButton("Thêm") { adding = true }
        // Saved people wait here; one tap and they are at the table, another takes them off again.
        val away = remember(people, s.eaters, payer) { (listOf(payer) + people.map { it.displayName }).distinct().filter { n -> s.eaters.none { it.equals(n, true) } }.take(12) }
        looksFor(away).forEachIndexed { i, look -> Eater(away[i], " ", false, { vm.pickEater(away[i]) }, Modifier.alpha(0.5f)) { Buddy(look, 40.dp) } }
    }
    val left = s.left.size
    Button(onClick = vm::transferBillToSplit, enabled = left == 0 && s.bill.items.isNotEmpty(), modifier = Modifier.cta()) {
        Text(if (left > 0) "Còn $left món chưa ai nhận" else "Đưa sang Chia tiền")
    }
    if (adding) PersonPickerDialog("Ai nữa?", null, people, null, onPick = { it?.let(vm::pickEater); adding = false }, onDismiss = { adding = false })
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
        title = { Text(if (canRemove) "Sửa dòng này" else "Thêm dòng") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                extra?.invoke()
                Field(typed, { typed = it }, label, Modifier.fillMaxWidth())
                MoneyField(amountText, "Số tiền") { amountText = it }
                note?.let { MutedText(it) }
                if (canRemove) TextButton(onClick = onRemove) { Text("Xóa dòng này", color = ChiliInk) }
            }
        },
        confirmButton = { Button(onClick = { amount?.let { onSave(typed.trim(), it) } }, enabled = amount != null && typed.isNotBlank()) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
