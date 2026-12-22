package com.debtflow.app.ui.create

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.ImageGeometry
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.PhotoState
import com.debtflow.app.ui.SplitRow
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.components.AddButton
import com.debtflow.app.ui.components.AlertDialog
import com.debtflow.app.ui.components.AppCard
import com.debtflow.app.ui.components.Buddy
import com.debtflow.app.ui.components.Button
import com.debtflow.app.ui.components.Callout
import com.debtflow.app.ui.components.ChoiceChip
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.FilledTonalButton
import com.debtflow.app.ui.components.LabeledAmount
import com.debtflow.app.ui.components.Lineup
import com.debtflow.app.ui.components.ListCard
import com.debtflow.app.ui.components.MoneyField
import com.debtflow.app.ui.components.MutedText
import com.debtflow.app.ui.components.PersonBuddy
import com.debtflow.app.ui.components.PersonPicker
import com.debtflow.app.ui.components.Pose
import com.debtflow.app.ui.components.RemovableChip
import com.debtflow.app.ui.components.RollingMoney
import com.debtflow.app.ui.components.SectionHeader
import com.debtflow.app.ui.components.Segmented
import com.debtflow.app.ui.components.SheetScreen
import com.debtflow.app.ui.components.StatusChip
import com.debtflow.app.ui.components.TableTitle
import com.debtflow.app.ui.components.Tabs
import com.debtflow.app.ui.components.TextButton
import com.debtflow.app.ui.components.VndText
import com.debtflow.app.ui.components.Wrap
import com.debtflow.app.ui.components.cta
import com.debtflow.app.ui.components.drawBuddy
import com.debtflow.app.ui.computeSplit
import com.debtflow.app.ui.navigation.AppNavigator
import com.debtflow.app.ui.theme.CardShape
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.FaceInk
import com.debtflow.app.ui.theme.FrameAsk
import com.debtflow.app.ui.theme.FrameKnown
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.SunInk
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.FaceSuggestionStatus
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.ParsedDraftLine
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.SplitComputationResult
import com.debtflow.core.domain.model.SplitMode
import com.debtflow.core.domain.model.TextLineRole

@Composable
fun CreateSessionScreen(vm: DebtFlowViewModel, nav: AppNavigator, onSaved: () -> Unit) {
    val tab by vm.createTab.collectAsStateWithLifecycle()
    val bill by vm.bill.collectAsStateWithLifecycle()
    val reading by vm.billReading.collectAsStateWithLifecycle()
    val labels = listOf("Ảnh nhóm", "Hóa đơn", "Tin nhắn", "Chia tiền")
    SheetScreen(header = {
        TableTitle("Tạo đơn", subtitle = "Ai ăn gì, ai ứng tiền?")
        Tabs(labels, tab, Modifier.padding(top = 8.dp), onSelect = vm::setCreateTab)
    }, footer = when {
        tab == DebtFlowViewModel.TAB_SPLIT -> ({ SplitFooter(vm, onSaved) })
        tab == DebtFlowViewModel.TAB_BILL && bill != null -> ({ BillFooter(vm) })
        else -> null
    }, top = "$tab $reading") {
        item(key = tab) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    DebtFlowViewModel.TAB_PHOTO -> PhotoTab(vm, nav)
                    DebtFlowViewModel.TAB_BILL -> BillTab(vm)
                    DebtFlowViewModel.TAB_TEXT -> TextTab(vm)
                    else -> SplitTab(vm)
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

    val choose = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    if (photo.image == null) AppCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp), verticalAlignment = Alignment.Bottom) { Buddy(12, 72.dp); Buddy(9, 104.dp); Buddy(1, 84.dp) }
            Text("Có ảnh cả nhóm?", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("App gợi ý ai có mặt để bạn khỏi gõ tên. Nhận diện chạy trên máy, ảnh không được lưu.",
                style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
            Button(onClick = choose, modifier = Modifier.cta()) { Text("Chọn ảnh nhóm") }
        }
    }
    if (photo.loading) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
    photo.error?.let { Callout(Tone.Pending, it, icon = Icons.Outlined.WarningAmber) }
    if (photo.image != null) {
        FaceOverlay(photo, onTap = { editing = it })
        FilledTonalButton(onClick = choose) { Text("Chọn ảnh khác") }
        MutedText("Khung xanh: đã chọn người. Khung vàng: cần bạn chọn. Chạm vào khung để đổi hoặc xem khoản nợ.", Modifier.padding(horizontal = 4.dp))
        // The same faces as buttons: small faces are hard to hit, and a screen reader cannot see the boxes.
        Wrap {
            photo.suggestions.forEach { s ->
                val name = photo.assignments[s.faceIndex]
                ChoiceChip("Mặt ${s.faceIndex + 1}: ${name ?: "chọn người"}", selected = name != null) { editing = s.faceIndex }
            }
        }
    }
    val fresh = vm.newFaces(photo).values
    if (fresh.isNotEmpty()) AppCard {
        Row(Modifier.fillMaxWidth().toggleable(photo.remember, role = Role.Switch, onValueChange = vm::rememberFaces).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Nhớ mặt ${fresh.joinToString(", ")}", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Lần sau app tự gợi ý tên. Hãy hỏi ý kiến họ trước. Chỉ lưu đặc trưng đã mã hóa trên máy, sau khi bạn lưu đơn này.")
            }
            Switch(checked = photo.remember, onCheckedChange = null)
        }
    }
    SectionHeader("Người tham gia")
    Lineup(photo.participants) { addingExtra = true }
    if (photo.participants.isEmpty()) MutedText("Chưa có ai. Chọn ảnh, hoặc bấm “Thêm” để tự chọn tên.", Modifier.padding(horizontal = 4.dp))
    else Wrap { photo.participants.forEach { name -> RemovableChip(name) { vm.removeParticipant(name) } } }
    Button(onClick = vm::transferPhotoToSplit, enabled = photo.participants.isNotEmpty(), modifier = Modifier.cta()) {
        Text("Sang Chia tiền")
    }
    if (photo.participants.isNotEmpty()) FilledTonalButton(onClick = { vm.setCreateTab(DebtFlowViewModel.TAB_BILL) }, modifier = Modifier.cta()) { Text("Quét hóa đơn cho nhóm này") }
    if (photo.image != null || photo.participants.isNotEmpty()) TextButton(onClick = vm::clearPhoto, modifier = Modifier.cta()) { Text("Bỏ ảnh và danh sách này") }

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
    if (addingExtra) PersonPickerDialog("Thêm người", null, people, null,
        onPick = { it?.let(vm::addExtraParticipant); addingExtra = false }, onDismiss = { addingExtra = false })
}

@Composable
private fun FaceOverlay(photo: PhotoState, onTap: (Int) -> Unit) {
    val image = photo.image ?: return
    var size by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = FaceInk)
    val frame = ImageGeometry.fit(size.width.toFloat(), size.height.toFloat(), image.width.toFloat(), image.height.toFloat())
    Box(
        Modifier.fillMaxWidth().height(340.dp).clip(CardShape).background(FaceInk)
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
                val color = if (name != null) FrameKnown else FrameAsk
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
internal fun PersonPickerDialog(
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
                // Above the saved people, so it is in sight however many there are.
                Field(newName, { newName = it; choice = null }, "Nhập tên mới", Modifier.fillMaxWidth())
                people.forEach { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(choice == p.displayName, role = Role.RadioButton, onClick = { choice = p.displayName; newName = "" }).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PersonBuddy(p.displayName, p.id, size = 36.dp)
                        Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
                        RadioButton(selected = choice == p.displayName, onClick = null)
                    }
                }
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
    "Chia đều" to "Phúc trả 240k tiền lẩu, chia đều Minh, Huy, Lan.",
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
    TextLineRole.BILL_TOTAL -> "Tổng hóa đơn" to Tone.Neutral
}

@Composable
private fun TextTab(vm: DebtFlowViewModel) {
    val text by vm.pasteText.collectAsStateWithLifecycle()
    val lines by vm.draftLines.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()

    Speak(vm)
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

/** A button that turns into somebody listening. */
@Composable
private fun Speak(vm: DebtFlowViewModel) {
    val heard by vm.heard.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) vm.listen() else vm.notify("Chưa được dùng micro. Có thể bật lại trong Thông tin ứng dụng, mục Quyền.")
    }
    DisposableEffect(Unit) { onDispose(vm::stopListening) }
    val h = heard
    if (h == null) FilledTonalButton(onClick = { ask.launch(android.Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.cta()) {
        Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(22.dp))
        Text("Nói thay vì gõ", Modifier.padding(start = 8.dp))
    } else AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Listener(h.level)
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (h.finishing) "Đang chép lại…" else "Đang nghe", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText(h.text.ifBlank { "Nói tên rồi số tiền, ví dụ: Minh bốn lăm nghìn, Huy năm chục." })
            }
        }
        Button(onClick = vm::stopListening, enabled = !h.finishing, modifier = Modifier.cta()) { Text("Nói xong") }
        MutedText("Nghe và chép ngay trên máy, không lưu tiếng.")
    }
}

/** Bounces with the voice. The face does not care. */
@Composable
private fun Listener(level: Float) {
    val up by animateFloatAsState(level, spring(0.35f, Spring.StiffnessMedium), label = "voice")
    val pose = remember { Pose() }
    Box(Modifier.size(84.dp, 92.dp).clearAndSetSemantics {}.drawBehind {
        pose.oy = 6f - up * 26f
        scale(density, density, Offset.Zero) { drawBuddy(9, pose, 42f, 88f, 62f, 58f) }
    })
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
        if (line.role == TextLineRole.BILL_TOTAL) LabeledAmount(badge, line.amountVnd ?: 0L, labelColor = Ink)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            PersonBuddy(name, line.matchedPersonId, size = 36.dp)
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
        } else if (line.role != TextLineRole.BILL_TOTAL) line.amountVnd?.let { LabeledAmount(line.description, it) }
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

@Composable
private fun SplitTab(vm: DebtFlowViewModel) {
    val draft by vm.split.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    // The one item being edited; the others stay folded into a line.
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val items = draft.mode == SplitMode.CUSTOM_ITEMS

    val names = if (items) draft.rows.map { it.personName.trim() }.filter(String::isNotEmpty).distinctBy(String::lowercase) else draft.equalNames
    Lineup(names) { adding = true }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(draft.title, { v -> vm.updateSplit { it.copy(title = v) } }, "Tên đợt thu", Modifier.weight(1.6f))
        Field(draft.payerName, { v -> vm.updateSplit { it.copy(payerName = v) } }, "Người ứng", Modifier.weight(1f))
    }
    val modes = listOf(SplitMode.CUSTOM_ITEMS to "Theo món", SplitMode.EQUAL to "Chia đều")
    SectionHeader("Khoản cần thu") {
        Segmented(modes.map { it.second }, modes.indexOfFirst { it.first == draft.mode }) { i -> vm.updateSplit { it.copy(mode = modes[i].first) } }
    }
    if (items) {
        if (draft.rows.isNotEmpty()) ListCard(draft.rows, dividerInset = 4.dp) { row ->
            val done = row.personName.isNotBlank() && MainUiFormatting.parseVndInput(row.amountText) != null
            if (row.id == open || !done) SplitRowEditor(row, done, onChange = { updated ->
                open = row.id
                vm.updateSplit { d -> d.copy(rows = d.rows.map { if (it.id == row.id) updated else it }) }
            }, onDone = { open = null }, onRemove = { vm.removeRow(row.id) })
            else SplitRowLine(row, onOpen = { open = row.id }, onRemove = { vm.removeRow(row.id) })
        }
        AddButton("Thêm dòng") { SplitRow().let { added -> open = added.id; vm.updateSplit { it.copy(rows = it.rows + added) } } }
        MoneyField(draft.expectedTotalText, "Tổng cần thu (để đối chiếu)") { v -> vm.updateSplit { it.copy(expectedTotalText = v) } }
    } else {
        AppCard {
            MoneyField(draft.equalTotalText, "Tổng hóa đơn") { v -> vm.updateSplit { it.copy(equalTotalText = v) } }
            Row(Modifier.fillMaxWidth().toggleable(draft.payerIncluded, role = Role.Switch) { v -> vm.updateSplit { it.copy(payerIncluded = v) } }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Tính cả phần của ${draft.payerName.ifBlank { "người ứng" }}", style = MaterialTheme.typography.bodyMedium,
                    color = Ink, modifier = Modifier.weight(1f))
                Switch(checked = draft.payerIncluded, onCheckedChange = null)
            }
            if (draft.equalNames.isEmpty()) MutedText("Bấm “Thêm” ở hàng trên để thêm người cùng chia.")
            else Wrap { draft.equalNames.forEach { name -> RemovableChip(name) { vm.updateSplit { it.copy(equalNames = it.equalNames - name) } } } }
        }
        val result = remember(draft, people) { computeSplit(draft, people) }
        if (result is SplitComputationResult.Valid) AppCard {
            result.lines.forEach { l -> LabeledAmount(l.displayName + if (l.isPayer) " (người ứng)" else "", l.amountVnd) }
        }
    }

    if (adding) PersonPickerDialog("Thêm người", null, people, null, onDismiss = { adding = false }, onPick = { name ->
        adding = false
        if (name != null && names.none { it.equals(name, true) }) vm.updateSplit { d ->
            if (!items) d.copy(equalNames = d.equalNames + name)
            else {
                // A blank first line is a form waiting to be filled, so it is used before a new one is added.
                val blank = d.rows.firstOrNull { it.personName.isBlank() }
                if (blank != null) d.copy(rows = d.rows.map { if (it.id == blank.id) it.copy(personName = name) else it }) else d.copy(rows = d.rows + SplitRow(personName = name))
            }
        }
    })
}

/** The total and the save button, always in reach. */
@Composable
private fun SplitFooter(vm: DebtFlowViewModel, onSaved: () -> Unit) {
    val draft by vm.split.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val result = remember(draft, people) { computeSplit(draft, people) }
    val ready = result is SplitComputationResult.Valid && result.collectibleLines.isNotEmpty()
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 38.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (result) {
            is SplitComputationResult.Valid -> {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = LeafInk, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text("Đã khớp tổng", style = MaterialTheme.typography.titleSmall, color = LeafInk)
                    if (result.grandTotalVnd != result.collectibleTotalVnd) MutedText("Hóa đơn ${MoneyVnd.formatVnd(result.grandTotalVnd)}")
                }
                BoxWithConstraints(Modifier.weight(1.2f), contentAlignment = Alignment.CenterEnd) { RollingMoney(result.collectibleTotalVnd, MaterialTheme.typography.displaySmall, Ink, maxWidth) }
            }
            is SplitComputationResult.ValidationError -> {
                // Only a real mismatch is a problem; the rest is simply not filled in yet.
                val off = result.diffVnd
                Text(if (off != null) "Lệch ${MoneyVnd.formatVnd(off)}. ${result.reason}" else result.reason, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), color = if (off != null) ChiliInk else Muted)
            }
        }
    }
    Button(onClick = { vm.saveSplit(onSaved) }, enabled = !busy && ready, modifier = Modifier.cta()) { Text("Lưu vào sổ nợ") }
}

@Composable
private fun SplitRowLine(row: SplitRow, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Sửa", onClick = onOpen).heightIn(min = 56.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(row.personName, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(row.description.ifBlank { "Khoản" }, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        VndText(MainUiFormatting.parseVndInput(row.amountText) ?: 0L)
        IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, contentDescription = "Xóa dòng của ${row.personName}", tint = Muted, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun SplitRowEditor(row: SplitRow, done: Boolean, onChange: (SplitRow) -> Unit, onDone: () -> Unit, onRemove: () -> Unit) {
    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(row.personName, { onChange(row.copy(personName = it, personId = null)) }, "Người", Modifier.weight(1f))
            Field(row.description, { onChange(row.copy(description = it)) }, "Món", Modifier.weight(1f))
        }
        MoneyField(row.amountText, "Số tiền") { onChange(row.copy(amountText = it)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onRemove) { Text("Xóa dòng", color = ChiliInk) }
            TextButton(onClick = onDone, enabled = done) { Text("Xong") }
        }
    }
}
