package com.debtflow.app.ui.create

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.ImageGeometry
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.PhotoState
import com.debtflow.app.ui.SplitRow
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.PersonPicker
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.computeSplit
import com.debtflow.app.ui.reconcile.FlowRow2
import com.debtflow.app.ui.theme.Amber
import com.debtflow.app.ui.theme.Emerald
import com.debtflow.app.ui.theme.HeroText
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Mint
import com.debtflow.app.ui.theme.Outline
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.FaceSuggestionStatus
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.ParsedDraftLine
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.SplitComputationResult
import com.debtflow.core.domain.model.SplitMode
import com.debtflow.core.domain.model.TextLineRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateSessionScreen(vm: DebtFlowViewModel, onSaved: () -> Unit) {
    val tab by vm.createTab.collectAsStateWithLifecycle()
    val labels = listOf("Chọn ảnh", "Dán chữ", "Chia tiền")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Tạo đơn", style = MaterialTheme.typography.headlineSmall, color = Ink)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = tab == i, onClick = { vm.setCreateTab(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                    colors = SegmentedButtonDefaults.colors(activeContainerColor = Mint, activeContentColor = Emerald),
                    label = { Text(label, maxLines = 1) }
                )
            }
        }
        when (tab) {
            0 -> PhotoTab(vm)
            1 -> TextTab(vm)
            else -> SplitTab(vm, onSaved)
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------------- Feature 01: photo ----------------

@Composable
private fun PhotoTab(vm: DebtFlowViewModel) {
    val photo by vm.photo.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::onPhotoPicked) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var addingExtra by remember { mutableStateOf(false) }

    MutedText("Chọn ảnh nhóm để gợi ý ai có mặt. Nhận diện chạy hoàn toàn trên máy, ảnh không được lưu.")
    Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.fillMaxWidth()) { Text(if (photo.image == null) "Chọn ảnh nhóm" else "Chọn ảnh khác") }
    if (photo.loading) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
    photo.error?.let { Callout(Tone.Pending, it, icon = Icons.Outlined.WarningAmber) }
    if (photo.image != null) {
        FaceOverlay(photo, onTap = { editing = it })
        MutedText("Khung xanh: đã chọn người. Khung vàng: cần bạn chọn. Chạm vào khung để đổi.")
    }
    SectionHeader("Người tham gia")
    if (photo.participants.isEmpty()) MutedText("Chưa có ai. Chạm vào khuôn mặt hoặc thêm người ngoài ảnh.")
    FlowRow2 {
        photo.participants.forEach { name ->
            InputChip(selected = true, onClick = { vm.removeParticipant(name) }, label = { Text(name) },
                trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Bỏ $name", Modifier.size(16.dp)) })
        }
    }
    FlowRow2 {
        OutlinedButton(onClick = { addingExtra = true }) { Text("+ Thêm người ngoài ảnh") }
        TextButton(onClick = vm::clearPhoto) { Text("Bỏ qua ảnh") }
    }
    Button(onClick = vm::transferPhotoToSplit, enabled = photo.participants.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Text("Sang Chia tiền")
    }

    editing?.let { index ->
        val suggestion = photo.suggestions.firstOrNull { it.faceIndex == index }
        PersonPickerDialog(
            title = "Khuôn mặt ${index + 1}",
            hint = suggestion?.reason,
            people = people,
            current = photo.assignments[index],
            onPick = { vm.assignFace(index, it); editing = null },
            onDismiss = { editing = null }
        )
    }
    if (addingExtra) PersonPickerDialog("Thêm người ngoài ảnh", null, people, null,
        onPick = { it?.let(vm::addExtraParticipant); addingExtra = false }, onDismiss = { addingExtra = false })
}

@Composable
private fun FaceOverlay(photo: PhotoState, onTap: (Int) -> Unit) {
    val image = photo.image ?: return
    var size by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    val frame = ImageGeometry.fit(size.width.toFloat(), size.height.toFloat(), image.width.toFloat(), image.height.toFloat())
    Box(
        Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(16.dp)).background(Ink)
            .onSizeChanged { size = it }
            .pointerInput(photo.suggestions, frame) {
                detectTapGestures { tap ->
                    photo.suggestions.firstOrNull { s ->
                        val r = ImageGeometry.map(s.box, frame)
                        tap.x in r.left..(r.left + r.width) && tap.y in r.top..(r.top + r.height)
                    }?.let { onTap(it.faceIndex) }
                }
            }
    ) {
        Image(image, contentDescription = "Ảnh nhóm", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            photo.suggestions.forEach { s ->
                val r = ImageGeometry.map(s.box, frame)
                val name = photo.assignments[s.faceIndex]
                val color = if (name != null) Emerald else Amber
                drawRect(color, Offset(r.left, r.top), Size(r.width, r.height), style = Stroke(width = 3.dp.toPx()))
                val label = name ?: when (s.status) {
                    FaceSuggestionStatus.AMBIGUOUS_DUPLICATE_IN_PHOTO -> "Trùng người"
                    FaceSuggestionStatus.AMBIGUOUS_CLOSE_SCORES -> "Chưa chắc"
                    FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY -> "Ảnh mờ"
                    else -> "Chọn người"
                }
                val text = measurer.measure(label, TextStyle(color = HeroText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
                val top = (r.top - text.size.height - 4.dp.toPx()).coerceAtLeast(0f)
                drawRect(color, Offset(r.left, top), Size(text.size.width + 8.dp.toPx(), text.size.height.toFloat()))
                drawText(text, topLeft = Offset(r.left + 4.dp.toPx(), top))
            }
        }
    }
}

@Composable
private fun PersonPickerDialog(
    title: String, hint: String?, people: List<Person>, current: String?,
    onPick: (String?) -> Unit, onDismiss: () -> Unit
) {
    var choice by remember { mutableStateOf(current) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                hint?.let { MutedText(it) }
                people.forEach { p ->
                    Row(Modifier.fillMaxWidth().selectable(choice == p.displayName, onClick = { choice = p.displayName; newName = "" }),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == p.displayName, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(p.displayName)
                    }
                }
                OutlinedTextField(newName, { newName = it; choice = null }, label = { Text("Hoặc nhập tên mới") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onPick(newName.trim().ifEmpty { choice }) }, enabled = newName.isNotBlank() || choice != null) { Text("Chọn") }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onPick(null) }) { Text("Bỏ chọn") }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        }
    )
}

// ---------------- Feature 02: paste text ----------------

private val Presets = listOf(
    "Phúc 215k" to "Minh cơm 45k, trà sữa 30k. Huy cơm 50k. Lan cơm 50k. Vy cơm 40k.",
    "Đã gửi + còn lại" to "Vy cơm 40k, đã gửi 30k, còn 20k.",
    "Huy giống Lan" to "Lan 50k, Huy giống Lan.",
    "2 ly 30k mờ" to "Minh 2 ly trà sữa 30k."
)

private fun roleBadge(role: TextLineRole): Pair<String, Tone> = when (role) {
    TextLineRole.OBLIGATION -> "Khoản nợ" to Tone.Positive
    TextLineRole.PAYMENT_CLAIM -> "Báo chuyển · chờ kiểm" to Tone.Pending
    TextLineRole.REMAINING_CHECK -> "Số đối chiếu" to Tone.Neutral
    TextLineRole.AMBIGUOUS_QUANTITY -> "Mơ hồ SL" to Tone.Pending
    TextLineRole.UNRESOLVED_RELATION -> "Chưa rõ quan hệ" to Tone.Pending
}

@Composable
private fun TextTab(vm: DebtFlowViewModel) {
    val text by vm.pasteText.collectAsStateWithLifecycle()
    val lines by vm.draftLines.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val aiBusy by vm.aiBusy.collectAsStateWithLifecycle()
    val llmEnabled by vm.llmEnabled.collectAsStateWithLifecycle()
    val llmUrl by vm.llmUrl.collectAsStateWithLifecycle()
    val redacted = remember(text, people) { if (text.isBlank()) null else vm.redactedPreview(text) }

    FlowRow2 { Presets.forEach { (label, value) -> AssistChip(onClick = { vm.setPasteText(value) }, label = { Text(label) }) } }
    OutlinedTextField(text, vm::setPasteText, label = { Text("Dán tin nhắn chia tiền") }, minLines = 4,
        modifier = Modifier.fillMaxWidth())

    if (text.isNotBlank()) {
        AppCard {
            Text("Bản ẩn danh", style = MaterialTheme.typography.titleSmall, color = Ink)
            Text(redacted?.sanitizedText ?: "Không ẩn danh an toàn được (có số điện thoại, OTP, số dư hoặc tên lạ). Chỉ xử lý trên máy.",
                style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers), color = Ink)
            if (lines.any { it.role == TextLineRole.UNRESOLVED_RELATION }) {
                OutlinedButton(onClick = vm::requestAiRelation, enabled = llmEnabled && llmUrl.isNotBlank() && redacted != null && !aiBusy,
                    modifier = Modifier.fillMaxWidth()) { Text(if (aiBusy) "Đang hỏi AI…" else "Nhờ AI gợi ý quan hệ") }
                if (!llmEnabled || llmUrl.isBlank()) MutedText("Bật trợ lý AI trong Cài đặt để dùng nút này.")
            }
        }
    }
    lines.filter { (it.discrepancyVnd ?: 0L) != 0L }.forEach {
        Callout(Tone.Danger, "Lệch ${MoneyVnd.formatVnd(it.discrepancyVnd ?: 0L)} so với số còn lại",
            body = "${it.personName ?: "Dòng"}: “${it.rawClause}”. Kiểm tra lại trước khi lưu.")
    }
    lines.forEach { line -> DraftLineCard(line, people) { edit -> vm.editLine(line.id, edit) } }
    if (lines.isNotEmpty()) {
        val ready = lines.filter(MainUiFormatting::isReady)
        LabeledAmount("Khoản nợ sẽ chuyển (${ready.size} dòng)", ready.sumOf { it.amountVnd ?: 0L })
        Button(onClick = vm::transferTextToSplit, enabled = ready.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Đưa sang Chia tiền") }
    }
}

@Composable
private fun DraftLineCard(line: ParsedDraftLine, people: List<Person>, onEdit: ((ParsedDraftLine) -> ParsedDraftLine) -> Unit) {
    val (badge, tone) = roleBadge(line.role)
    val name = line.matchedPersonId?.let { id -> people.firstOrNull { it.id == id }?.displayName } ?: line.personName
    var editing by remember(line.id) { mutableStateOf(false) }
    if (editing) LineDialog(line, people, onDismiss = { editing = false }) { person, typed, role ->
        editing = false
        onEdit { MainUiFormatting.editLine(it, person, typed, role) }
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name ?: "Chưa rõ người", style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
            StatusChip(badge, tone)
        }
        MutedText("“${line.rawClause}” · v${line.rowVersion}")
        line.reviewReason?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Amber) }
        val q = line.quantityAmbiguity
        if (line.role == TextLineRole.AMBIGUOUS_QUANTITY && q != null) {
            FlowRow2 {
                OutlinedButton(onClick = { onEdit { it.resolveQuantity(q.flatTotalVnd) } }) {
                    Text("${MoneyVnd.formatVnd(q.flatTotalVnd)} tổng", style = TabularNumbers)
                }
                OutlinedButton(onClick = { onEdit { it.resolveQuantity(q.unitTotalVnd) } }) {
                    Text("${MoneyVnd.formatVnd(q.unitTotalVnd)} (×${q.quantity})", style = TabularNumbers)
                }
            }
        } else if (line.role == TextLineRole.OBLIGATION || line.role == TextLineRole.UNRESOLVED_RELATION) {
            OutlinedTextField(
                value = line.amountVnd?.toString().orEmpty(),
                onValueChange = { v ->
                    val amount = MainUiFormatting.parseVndInput(v)
                    onEdit { it.copy(amountVnd = amount, role = TextLineRole.OBLIGATION, needsReview = amount == null,
                        reviewReason = if (amount == null) "Kiểm tra lại số tiền" else null) }
                },
                label = { Text(line.description) },
                singleLine = true,
                textStyle = TabularNumbers,
                supportingText = { line.amountVnd?.let { Text(MoneyVnd.formatVnd(it), style = TabularNumbers) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            if (line.ambiguousPersonIds.isNotEmpty()) FlowRow2 {
                people.filter { it.id in line.ambiguousPersonIds }.forEach { p ->
                    OutlinedButton(onClick = { onEdit { it.copy(matchedPersonId = p.id, ambiguousPersonIds = emptyList(),
                        needsReview = it.amountVnd == null, reviewReason = null) } }) {
                        Text((listOf(p.displayName) + p.aliases).joinToString(" · "))
                    }
                }
            } else if (line.role == TextLineRole.OBLIGATION && line.needsReview && line.personName != null && line.amountVnd != null) {
                OutlinedButton(onClick = { onEdit { it.copy(needsReview = false, reviewReason = null) } }) { Text("Đúng, dùng dòng này") }
            }
        } else line.amountVnd?.let { LabeledAmount(line.description, it) }
        TextButton(onClick = { editing = true }) { Text("Sửa người, loại dòng") }
    }
}

@Composable
private fun LineDialog(line: ParsedDraftLine, people: List<Person>, onDismiss: () -> Unit, onSave: (Person?, String, TextLineRole) -> Unit) {
    var person by remember { mutableStateOf(people.firstOrNull { it.id == line.matchedPersonId }) }
    var typed by remember { mutableStateOf(if (person == null && line.ambiguousPersonIds.isEmpty()) line.personName.orEmpty() else "") }
    var role by remember { mutableStateOf(line.role) }
    // Ambiguous and unresolved are parser states, not choices; keep them unless the user picks a real role.
    val roles = listOf(TextLineRole.OBLIGATION, TextLineRole.PAYMENT_CLAIM, TextLineRole.REMAINING_CHECK)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("“${line.rawClause}”") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Người", style = MaterialTheme.typography.titleSmall, color = Ink)
                PersonPicker(people, person, typed) { p, n -> person = p; typed = n }
                Text("Loại dòng", style = MaterialTheme.typography.titleSmall, color = Ink)
                FlowRow2 { roles.forEach { r -> FilterChip(selected = r == role, onClick = { role = r }, label = { Text(roleBadge(r).first) }) } }
            }
        },
        confirmButton = { Button(onClick = { onSave(person, typed, role) }, enabled = person != null || typed.isNotBlank()) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

private fun ParsedDraftLine.resolveQuantity(amount: Long) =
    copy(amountVnd = amount, role = TextLineRole.OBLIGATION, quantityAmbiguity = null, needsReview = false, reviewReason = null)

// ---------------- Feature 03: split ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitTab(vm: DebtFlowViewModel, onSaved: () -> Unit) {
    val draft by vm.split.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val result = remember(draft, people) { computeSplit(draft, people) }
    var newName by remember { mutableStateOf("") }

    OutlinedTextField(draft.title, { v -> vm.updateSplit { it.copy(title = v) } }, label = { Text("Tên đợt thu") }, singleLine = true,
        modifier = Modifier.fillMaxWidth())
    OutlinedTextField(draft.payerName, { v -> vm.updateSplit { it.copy(payerName = v) } }, label = { Text("Người ứng tiền") },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    val modes = listOf(SplitMode.CUSTOM_ITEMS to "Theo món", SplitMode.EQUAL to "Chia đều")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        modes.forEachIndexed { i, (mode, label) ->
            SegmentedButton(selected = draft.mode == mode, onClick = { vm.updateSplit { it.copy(mode = mode) } },
                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = Mint, activeContentColor = Emerald),
                label = { Text(label) })
        }
    }
    if (draft.mode == SplitMode.CUSTOM_ITEMS) {
        draft.rows.forEach { row -> SplitRowEditor(row, onChange = { updated ->
            vm.updateSplit { d -> d.copy(rows = d.rows.map { if (it.id == row.id) updated else it }) }
        }, onRemove = { vm.updateSplit { d -> d.copy(rows = d.rows.filterNot { it.id == row.id }) } }) }
        TextButton(onClick = { vm.updateSplit { it.copy(rows = it.rows + SplitRow()) } }) { Text("+ Thêm dòng") }
        MoneyField(draft.expectedTotalText, "Tổng cần thu (để đối chiếu)") { v -> vm.updateSplit { it.copy(expectedTotalText = v) } }
    } else {
        MoneyField(draft.equalTotalText, "Tổng hóa đơn") { v -> vm.updateSplit { it.copy(equalTotalText = v) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tính cả phần của ${draft.payerName.ifBlank { "người ứng" }}", style = MaterialTheme.typography.bodyMedium,
                color = Ink, modifier = Modifier.weight(1f))
            Switch(checked = draft.payerIncluded, onCheckedChange = { v -> vm.updateSplit { it.copy(payerIncluded = v) } })
        }
        FlowRow2 {
            draft.equalNames.forEach { name ->
                InputChip(selected = true, onClick = { vm.updateSplit { it.copy(equalNames = it.equalNames - name) } }, label = { Text(name) },
                    trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Bỏ $name", Modifier.size(16.dp)) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it }, label = { Text("Thêm người") }, singleLine = true, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                if (newName.isNotBlank()) vm.updateSplit { it.copy(equalNames = it.equalNames + newName.trim()) }
                newName = ""
            }) { Text("Thêm") }
        }
    }

    when (result) {
        is SplitComputationResult.Valid -> {
            Callout(Tone.Positive, "Đã khớp tổng", body = "Cần thu ${MoneyVnd.formatVnd(result.collectibleTotalVnd)} " +
                "trên tổng ${MoneyVnd.formatVnd(result.grandTotalVnd)}")
            AppCard {
                result.lines.forEach { l ->
                    LabeledAmount(l.displayName + if (l.isPayer) " (người ứng)" else " · ${l.description}", l.amountVnd)
                }
            }
        }
        is SplitComputationResult.ValidationError -> Callout(Tone.Danger,
            result.diffVnd?.let { "Lệch ${MoneyVnd.formatVnd(it)}" } ?: result.reason,
            body = if (result.diffVnd != null) result.reason else null, icon = Icons.Outlined.WarningAmber)
    }
    Button(onClick = { vm.saveSplit(onSaved) },
        enabled = !busy && result is SplitComputationResult.Valid && result.collectibleLines.isNotEmpty(),
        modifier = Modifier.fillMaxWidth()) { Text("Lưu vào sổ nợ") }
}

@Composable
private fun SplitRowEditor(row: SplitRow, onChange: (SplitRow) -> Unit, onRemove: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(row.personName, { onChange(row.copy(personName = it, personId = null)) }, label = { Text("Người") }, singleLine = true,
                modifier = Modifier.weight(1f))
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, contentDescription = "Xóa dòng", tint = Outline) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(row.description, { onChange(row.copy(description = it)) }, label = { Text("Món") }, singleLine = true,
                modifier = Modifier.weight(1f))
            OutlinedTextField(row.amountText, { onChange(row.copy(amountText = it.filter(Char::isDigit))) }, label = { Text("Số tiền") },
                singleLine = true, textStyle = TabularNumbers, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MoneyField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.filter(Char::isDigit)) }, label = { Text(label) }, singleLine = true, textStyle = TabularNumbers,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = { MainUiFormatting.parseVndInput(value)?.let { Text(MoneyVnd.formatVnd(it), style = TabularNumbers) } },
        modifier = Modifier.fillMaxWidth())
}
