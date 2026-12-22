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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.ImageGeometry
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.PhotoState
import com.debtflow.app.ui.SplitRow
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.ChoiceChip
import com.debtflow.app.ui.components.Dishes
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.LazySusan
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.MoneyField
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.PersonBowl
import com.debtflow.app.ui.components.PersonPicker
import com.debtflow.app.ui.components.RemovableChip
import com.debtflow.app.ui.components.RollingMoney
import com.debtflow.app.ui.components.Seat
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.Segmented
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TableArt
import com.debtflow.app.ui.components.TableTitle
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.memberDish
import com.debtflow.app.ui.computeSplit
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.CardShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Leaf
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.app.ui.theme.Sun
import com.debtflow.app.ui.theme.SunInk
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
fun CreateSessionScreen(vm: DebtFlowViewModel, nav: AppNavigator, onSaved: () -> Unit) {
    val tab by vm.createTab.collectAsStateWithLifecycle()
    val labels = listOf("Chọn ảnh", "Dán chữ", "Chia tiền")
    SheetScreen(header = {
        TableTitle("Tạo đơn", Modifier.padding(bottom = 14.dp), subtitle = "Ai ăn gì, ai ứng tiền?", art = TableArt.Chopsticks)
        Segmented(labels, tab, track = Porcelain.copy(alpha = 0.82f), onSelect = vm::setCreateTab)
    }) {
        item(key = tab) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    0 -> PhotoTab(vm, nav)
                    1 -> TextTab(vm)
                    else -> SplitTab(vm, onSaved)
                }
            }
        }
    }
}

// ---------------- Feature 01: photo ----------------

@Composable
private fun PhotoTab(vm: DebtFlowViewModel, nav: AppNavigator) {
    val photo by vm.photo.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::onPhotoPicked) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val data by vm.currentData.collectAsStateWithLifecycle()
    var addingExtra by remember { mutableStateOf(false) }

    MutedText("Chọn ảnh nhóm để gợi ý ai có mặt. Nhận diện chạy hoàn toàn trên máy, ảnh không được lưu.", Modifier.padding(horizontal = 4.dp))
    Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.cta()) { Text(if (photo.image == null) "Chọn ảnh nhóm" else "Chọn ảnh khác") }
    if (photo.loading) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
    photo.error?.let { Callout(Tone.Pending, it, icon = Icons.Outlined.WarningAmber) }
    if (photo.image != null) {
        FaceOverlay(photo, onTap = { editing = it })
        MutedText("Khung xanh: đã chọn người. Khung vàng: cần bạn chọn. Chạm vào khung để đổi hoặc xem khoản nợ.", Modifier.padding(horizontal = 4.dp))
        // The same faces as buttons: small faces are hard to hit, and a screen reader cannot see the boxes.
        Wrap {
            photo.suggestions.forEach { s ->
                val name = photo.assignments[s.faceIndex]
                ChoiceChip("Mặt ${s.faceIndex + 1}: ${name ?: "chọn người"}", selected = name != null) { editing = s.faceIndex }
            }
        }
    }
    SectionHeader("Người tham gia")
    if (photo.participants.isEmpty()) MutedText("Chưa có ai. Chạm vào khuôn mặt hoặc thêm người ngoài ảnh.", Modifier.padding(horizontal = 4.dp))
    if (photo.participants.isNotEmpty()) LazySusan(
        photo.participants.mapIndexed { i, name -> Seat(name, name, memberDish(null, name) ?: ((people.size + i) % Dishes.size), 1f, name) },
        Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
    ) { Text("${photo.participants.size} người", style = MaterialTheme.typography.headlineSmall, color = Porcelain) }
    Wrap {
        photo.participants.forEach { name ->
            RemovableChip(name) { vm.removeParticipant(name) }
        }
    }
    Wrap {
        FilledTonalButton(onClick = { addingExtra = true }) { Text("+ Thêm người ngoài ảnh") }
        TextButton(onClick = vm::clearPhoto) { Text("Bỏ qua ảnh") }
    }
    Button(onClick = vm::transferPhotoToSplit, enabled = photo.participants.isNotEmpty(), modifier = Modifier.cta()) {
        Text("Sang Chia tiền")
    }

    editing?.let { index ->
        val suggestion = photo.suggestions.firstOrNull { it.faceIndex == index }
        PersonPickerDialog(
            title = "Khuôn mặt ${index + 1}",
            hint = suggestion?.reason,
            people = people,
            current = photo.assignments[index],
            debt = data?.let { d ->
                d.summary.personSummaries.firstOrNull { MainUiFormatting.nameMatches(it.person, photo.assignments[index]) }?.let { ps ->
                    {
                        Callout(MainUiFormatting.personStatus(ps).tone, MainUiFormatting.personStatus(ps).text, body = "Trong “${d.summary.session.title}”") {
                            FilledTonalButton(onClick = { editing = null; nav.person(d.summary.session.id, ps.person.id) }) { Text("Xem khoản nợ") }
                        }
                    }
                }
            },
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
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = Ink)
    val frame = ImageGeometry.fit(size.width.toFloat(), size.height.toFloat(), image.width.toFloat(), image.height.toFloat())
    Box(
        Modifier.fillMaxWidth().height(340.dp).clip(CardShape).background(Ink)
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
                val color = if (name != null) Leaf else Sun
                drawRect(color, Offset(r.left, r.top), Size(r.width, r.height), style = Stroke(width = 3.dp.toPx()))
                val label = name ?: when (s.status) {
                    FaceSuggestionStatus.AMBIGUOUS_DUPLICATE_IN_PHOTO -> "Trùng người"
                    FaceSuggestionStatus.AMBIGUOUS_CLOSE_SCORES -> "Chưa chắc"
                    FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY -> "Ảnh mờ"
                    else -> "Chọn người"
                }
                val text = measurer.measure(label, labelStyle)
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
    debt: (@Composable () -> Unit)? = null, onPick: (String?) -> Unit, onDismiss: () -> Unit
) {
    var choice by remember { mutableStateOf(current) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                hint?.let { MutedText(it) }
                debt?.invoke()
                people.forEach { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(choice == p.displayName, role = Role.RadioButton, onClick = { choice = p.displayName; newName = "" }),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PersonBowl(p.displayName, p.id, size = 36.dp)
                        Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
                        RadioButton(selected = choice == p.displayName, onClick = null)
                    }
                }
                Field(newName, { newName = it; choice = null }, "Hoặc nhập tên mới", Modifier.fillMaxWidth())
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
    "Nhiều món" to "Minh cơm 45k, trà sữa 30k. Huy cơm 50k. Lan cơm 50k. Vy cơm 40k.",
    "Đã gửi + còn lại" to "Vy cơm 40k, đã gửi 30k, còn 20k.",
    "Huy giống Lan" to "Lan 50k, Huy giống Lan.",
    "2 ly 30k" to "Minh 2 ly trà sữa 30k."
)

private fun roleBadge(role: TextLineRole): Pair<String, Tone> = when (role) {
    TextLineRole.OBLIGATION -> "Khoản nợ" to Tone.Positive
    TextLineRole.PAYMENT_CLAIM -> "Báo chuyển · chờ kiểm" to Tone.Pending
    TextLineRole.REMAINING_CHECK -> "Số đối chiếu" to Tone.Neutral
    TextLineRole.AMBIGUOUS_QUANTITY -> "Chưa rõ số lượng" to Tone.Pending
    TextLineRole.UNRESOLVED_RELATION -> "Chưa rõ quan hệ" to Tone.Pending
}

@Composable
private fun TextTab(vm: DebtFlowViewModel) {
    val text by vm.pasteText.collectAsStateWithLifecycle()
    val lines by vm.draftLines.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()

    Field(text, vm::setPasteText, "Dán tin nhắn chia tiền", Modifier.fillMaxWidth(), singleLine = false, minLines = 4)

    if (text.isBlank()) {
        MutedText("Chưa có tin nhắn? Thử một ví dụ:", Modifier.padding(horizontal = 4.dp))
        Wrap { Presets.forEach { (label, value) -> ChoiceChip(label, selected = false) { vm.setPasteText(value) } } }
    }
    lines.filter { (it.discrepancyVnd ?: 0L) != 0L }.forEach {
        Callout(Tone.Danger, "Lệch ${MoneyVnd.formatVnd(it.discrepancyVnd ?: 0L)} so với số còn lại",
            body = "${it.personName ?: "Dòng"}: “${it.rawClause}”. Kiểm tra lại trước khi lưu.")
    }
    lines.forEach { line -> DraftLineCard(line, people) { edit -> vm.editLine(line.id, edit) } }
    if (lines.isNotEmpty()) {
        val ready = lines.filter(MainUiFormatting::isReady)
        LabeledAmount("Khoản nợ sẽ chuyển (${ready.size} dòng)", ready.sumOf { it.amountVnd ?: 0L })
        Button(onClick = vm::transferTextToSplit, enabled = ready.isNotEmpty(), modifier = Modifier.cta()) { Text("Đưa sang Chia tiền") }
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
            PersonBowl(name, line.matchedPersonId, size = 36.dp)
            Text(name ?: "Chưa rõ người", style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
            StatusChip(badge, tone)
        }
        MutedText("“${line.rawClause}” ")
        line.reviewReason?.let { MutedText(it, color = SunInk) }
        val q = line.quantityAmbiguity
        if (line.role == TextLineRole.AMBIGUOUS_QUANTITY && q != null) {
            Wrap {
                FilledTonalButton(onClick = { onEdit { it.resolveQuantity(q.flatTotalVnd) } }) {
                    Text("${MoneyVnd.formatVnd(q.flatTotalVnd)} tổng", style = TabularNumbers)
                }
                FilledTonalButton(onClick = { onEdit { it.resolveQuantity(q.unitTotalVnd) } }) {
                    Text("${MoneyVnd.formatVnd(q.unitTotalVnd)} (×${q.quantity})", style = TabularNumbers)
                }
            }
        } else if (line.role == TextLineRole.OBLIGATION || line.role == TextLineRole.UNRESOLVED_RELATION) {
            MoneyField(line.amountVnd?.toString().orEmpty(), line.description) { v ->
                val amount = MainUiFormatting.parseVndInput(v)
                onEdit { it.copy(amountVnd = amount, role = TextLineRole.OBLIGATION, needsReview = amount == null,
                    reviewReason = if (amount == null) "Kiểm tra lại số tiền" else null) }
            }
            if (line.ambiguousPersonIds.isNotEmpty()) Wrap {
                people.filter { it.id in line.ambiguousPersonIds }.forEach { p ->
                    FilledTonalButton(onClick = { onEdit { it.copy(matchedPersonId = p.id, ambiguousPersonIds = emptyList(),
                        needsReview = it.amountVnd == null, reviewReason = null) } }) {
                        Text((listOf(p.displayName) + p.aliases).joinToString(" · "))
                    }
                }
            } else if (line.role == TextLineRole.OBLIGATION && line.needsReview && line.personName != null && line.amountVnd != null) {
                FilledTonalButton(onClick = { onEdit { it.copy(needsReview = false, reviewReason = null) } }) { Text("Đúng, dùng dòng này") }
            }
        } else line.amountVnd?.let { LabeledAmount(line.description, it) }
        TextButton(onClick = { editing = true }, contentPadding = PaddingValues(0.dp)) {
            Text("Sửa người, loại dòng", style = MaterialTheme.typography.titleSmall)
        }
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
                Wrap { roles.forEach { r -> ChoiceChip(roleBadge(r).first, selected = r == role) { role = r } } }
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(draft.title, { v -> vm.updateSplit { it.copy(title = v) } }, "Tên đợt thu, ví dụ: Cơm trưa", Modifier.fillMaxWidth())
        Field(draft.payerName, { v -> vm.updateSplit { it.copy(payerName = v) } }, "Người ứng tiền (tên bạn)", Modifier.fillMaxWidth())
    }
    val modes = listOf(SplitMode.CUSTOM_ITEMS to "Theo món", SplitMode.EQUAL to "Chia đều")
    Segmented(modes.map { it.second }, modes.indexOfFirst { it.first == draft.mode }) { i -> vm.updateSplit { it.copy(mode = modes[i].first) } }
    if (draft.mode == SplitMode.CUSTOM_ITEMS) {
        if (draft.rows.isNotEmpty()) ListCard(draft.rows, dividerInset = 0.dp) { row ->
            SplitRowEditor(row, onChange = { updated ->
                vm.updateSplit { d -> d.copy(rows = d.rows.map { if (it.id == row.id) updated else it }) }
            }, onRemove = { vm.updateSplit { d -> d.copy(rows = d.rows.filterNot { it.id == row.id }) } })
        }
        FilledTonalButton(onClick = { vm.updateSplit { it.copy(rows = it.rows + SplitRow()) } }) { Text("+ Thêm dòng") }
        MoneyField(draft.expectedTotalText, "Tổng cần thu (để đối chiếu)") { v -> vm.updateSplit { it.copy(expectedTotalText = v) } }
    } else {
        AppCard {
            MoneyField(draft.equalTotalText, "Tổng hóa đơn") { v -> vm.updateSplit { it.copy(equalTotalText = v) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tính cả phần của ${draft.payerName.ifBlank { "người ứng" }}", style = MaterialTheme.typography.bodyMedium,
                    color = Ink, modifier = Modifier.weight(1f))
                Switch(checked = draft.payerIncluded, onCheckedChange = { v -> vm.updateSplit { it.copy(payerIncluded = v) } })
            }
            Wrap {
                draft.equalNames.forEach { name ->
                    RemovableChip(name) { vm.updateSplit { it.copy(equalNames = it.equalNames - name) } }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(newName, { newName = it }, "Thêm người", Modifier.weight(1f))
                TextButton(onClick = {
                    if (newName.isNotBlank()) vm.updateSplit { it.copy(equalNames = it.equalNames + newName.trim()) }
                    newName = ""
                }) { Text("Thêm") }
            }
        }
    }

    when (result) {
        is SplitComputationResult.Valid -> {
            Callout(Tone.Positive, "Đã khớp tổng", icon = Icons.Outlined.CheckCircle, body = "Cần thu ${MoneyVnd.formatVnd(result.collectibleTotalVnd)} " +
                "trên tổng ${MoneyVnd.formatVnd(result.grandTotalVnd)}")
            // The tray being laid: one bowl per person, already empty for the person who paid the bill.
            val seats = result.lines.groupBy { it.displayName.lowercase() }.values.mapIndexed { i, own ->
                val name = own.first().displayName
                Seat("line-$i", name, memberDish(null, name) ?: ((people.size + i) % Dishes.size), if (own.first().isPayer) 0f else 1f, name)
            }
            LazySusan(seats, Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) { width ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Cần thu", color = Porcelain, style = MaterialTheme.typography.labelSmall)
                    RollingMoney(result.collectibleTotalVnd, MaterialTheme.typography.displaySmall, Porcelain, width)
                }
            }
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
        modifier = Modifier.cta()) { Text("Lưu vào sổ nợ") }
}

@Composable
private fun SplitRowEditor(row: SplitRow, onChange: (SplitRow) -> Unit, onRemove: () -> Unit) {
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field(row.personName, { onChange(row.copy(personName = it, personId = null)) }, "Người", Modifier.weight(1f))
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, contentDescription = "Xóa dòng", tint = Muted) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(row.description, { onChange(row.copy(description = it)) }, "Món", Modifier.weight(1f))
            MoneyField(row.amountText, "Số tiền", Modifier.weight(1f)) { onChange(row.copy(amountText = it)) }
        }
    }
}
