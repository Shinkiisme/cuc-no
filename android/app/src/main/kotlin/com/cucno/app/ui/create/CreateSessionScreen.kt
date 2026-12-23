package com.cucno.app.ui.create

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
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.ImageGeometry
import com.cucno.app.ui.LastOrder
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.PersonResolver
import com.cucno.app.ui.PhotoState
import com.cucno.app.ui.SplitRow
import com.cucno.app.ui.Tone
import com.cucno.app.ui.canRepeat
import com.cucno.app.ui.components.AddButton
import com.cucno.app.ui.components.AlertDialog
import com.cucno.app.ui.components.AppCard
import com.cucno.app.ui.components.Bean
import com.cucno.app.ui.components.Buddy
import com.cucno.app.ui.components.Button
import com.cucno.app.ui.components.Callout
import com.cucno.app.ui.components.ChoiceChip
import com.cucno.app.ui.components.Cluster
import com.cucno.app.ui.components.EggSwitch
import com.cucno.app.ui.components.Field
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.LabeledAmount
import com.cucno.app.ui.components.Lineup
import com.cucno.app.ui.components.ListCard
import com.cucno.app.ui.components.ListRow
import com.cucno.app.ui.components.Loading
import com.cucno.app.ui.components.Lumps
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MoneyField
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.PersonBuddy
import com.cucno.app.ui.components.PersonPicker
import com.cucno.app.ui.components.Pose
import com.cucno.app.ui.components.RemovableChip
import com.cucno.app.ui.components.RollingMoney
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.Segmented
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.StatusChip
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.TableTitle
import com.cucno.app.ui.components.Tabs
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.VndText
import com.cucno.app.ui.components.Wrap
import com.cucno.app.ui.components.cta
import com.cucno.app.ui.components.drawBuddy
import com.cucno.app.ui.components.looksFor
import com.cucno.app.ui.computeSplit
import com.cucno.app.ui.heardAs
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.person.PaidDialog
import com.cucno.app.ui.theme.CardShape
import com.cucno.app.ui.theme.ChiliInk
import com.cucno.app.ui.theme.FaceInk
import com.cucno.app.ui.theme.FrameAsk
import com.cucno.app.ui.theme.FrameKnown
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.LeafInk
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.Soft
import com.cucno.app.ui.theme.SunInk
import com.cucno.app.ui.theme.TabularNumbers
import com.cucno.core.domain.model.FaceSuggestionStatus
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.ParsedDraftLine
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.SplitComputationResult
import com.cucno.core.domain.model.SplitMode
import com.cucno.core.domain.model.TextLineRole

@Composable
fun CreateSessionScreen(vm: CucNoViewModel, nav: AppNavigator, onSaved: () -> Unit) {
    val tab by vm.createTab.collectAsStateWithLifecycle()
    val bill by vm.bill.collectAsStateWithLifecycle()
    val reading by vm.billReading.collectAsStateWithLifecycle()
    val again by vm.again.collectAsStateWithLifecycle()
    val labels = listOf("Ảnh nhóm", "Hóa đơn", "Tin nhắn", "Chia tiền")
    SheetScreen(header = {
        TableTitle("Tạo đơn")
        Tabs(labels, tab, Modifier.padding(top = 8.dp), onSelect = vm::setCreateTab)
    }, footer = when {
        tab == CucNoViewModel.TAB_SPLIT -> ({ SplitFooter(vm, onSaved) })
        tab == CucNoViewModel.TAB_BILL && bill != null -> ({ BillFooter(vm) })
        else -> null
    }, top = "$tab $reading") {
        item(key = tab) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                again?.let { AgainCard(it) { vm.repeatOrder(it.session.id) } }
                when (tab) {
                    CucNoViewModel.TAB_PHOTO -> PhotoTab(vm, nav)
                    CucNoViewModel.TAB_BILL -> BillTab(vm)
                    CucNoViewModel.TAB_TEXT -> TextTab(vm)
                    else -> SplitTab(vm)
                }
            }
        }
    }
}

/** The newest order once more, offered while nothing has been entered. */
@Composable
private fun AgainCard(last: LastOrder, onCopy: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CardShape).background(Soft).padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Cluster(last.people.map { it.displayName }, 26.dp)
        Column(Modifier.weight(1f)) {
            Text(last.heading, style = MaterialTheme.typography.titleSmall, color = Ink)
            MutedText(last.session.title)
        }
        Button(onClick = onCopy, modifier = Modifier.heightIn(min = 48.dp)) { Text("Chép") }
    }
}

// ---------------- Feature 01: photo ----------------

@Composable
private fun PhotoTab(vm: CucNoViewModel, nav: AppNavigator) {
    val photo by vm.photo.collectAsStateWithLifecycle()
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::onPhotoPicked) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val data by vm.currentData.collectAsStateWithLifecycle()
    var addingExtra by remember { mutableStateOf(false) }

    val choose = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    if (photo.image == null) AppCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp), verticalAlignment = Alignment.Bottom) { Buddy(12, 72.dp); Buddy(9, 104.dp); Buddy(1, 84.dp) }
            Text("Có ảnh cả nhóm?", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("App đoán ai có mặt, khỏi gõ tên.\nẢnh không lưu lại.",
                style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 8.dp))
            MainButton(onClick = choose) { Text("Chọn ảnh") }
        }
    }
    if (photo.loading) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Loading() }
    photo.error?.let { Callout(Tone.Pending, it) }
    if (photo.image != null) {
        FaceOverlay(photo, onTap = { editing = it })
        FilledTonalButton(onClick = choose) { Text("Chọn ảnh khác") }
        MutedText("Khung vàng là chưa biết ai. Chạm để chọn.", Modifier.padding(horizontal = 4.dp))
        // The same faces as buttons: small faces are hard to hit, and a screen reader cannot see the boxes.
        Wrap {
            photo.suggestions.forEach { s ->
                val name = photo.assignments[s.faceIndex]
                ChoiceChip("Mặt ${s.faceIndex + 1}: ${name ?: "ai đây?"}", selected = name != null) { editing = s.faceIndex }
            }
        }
    }
    val fresh = vm.newFaces(photo).values
    if (fresh.isNotEmpty()) AppCard {
        Row(Modifier.fillMaxWidth().toggleable(photo.remember, role = Role.Switch, onValueChange = vm::rememberFaces).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Nhớ mặt ${fresh.joinToString(", ")}", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText("Để lần sau app tự đoán. Hỏi họ trước đã. Chỉ lưu trên máy này.")
            }
            EggSwitch(photo.remember)
        }
    }
    SectionHeader("Ai tham gia")
    Lineup(photo.participants) { addingExtra = true }
    if (photo.participants.isNotEmpty()) Wrap { photo.participants.forEach { name -> RemovableChip(name) { vm.removeParticipant(name) } } }
    MainButton(onClick = vm::transferPhotoToSplit, enabled = photo.participants.isNotEmpty()) {
        Text("Sang Chia tiền")
    }
    if (photo.participants.isNotEmpty()) FilledTonalButton(onClick = { vm.setCreateTab(CucNoViewModel.TAB_BILL) }, modifier = Modifier.cta()) { Text("Quét hóa đơn") }
    if (photo.image != null || photo.participants.isNotEmpty()) TextButton(onClick = vm::clearPhoto, modifier = Modifier.cta()) { Text("Bỏ hết") }

    editing?.let { index ->
        val suggestion = photo.suggestions.firstOrNull { it.faceIndex == index }
        PersonPickerDialog(
            title = "Ai đây?",
            hint = suggestion?.reason,
            people = everyone,
            current = photo.assignments[index],
            debt = data?.let { d ->
                d.summary.personSummaries.firstOrNull { MainUiFormatting.nameMatches(it.person, photo.assignments[index]) }?.let { ps ->
                    {
                        Callout(MainUiFormatting.personStatus(ps).tone, MainUiFormatting.personStatus(ps).text, body = "Trong “${d.summary.session.title}”") {
                            FilledTonalButton(onClick = { editing = null; nav.person(d.summary.session.id, ps.person.id) }) { Text("Xem nợ") }
                        }
                    }
                }
            },
            onPick = { vm.assignFace(index, it); editing = null },
            onDismiss = { editing = null }
        )
    }
    if (addingExtra) PersonPickerDialog("Thêm người", null, everyone, null,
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
                    else -> "Ai đây?"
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
                Field(newName, { newName = it; choice = null }, "Tên mới", Modifier.fillMaxWidth())
                people.forEach { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(choice == p.displayName, role = Role.RadioButton, onClick = { choice = p.displayName; newName = "" }).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PersonBuddy(p.displayName, p.id, size = 36.dp)
                        Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
                        Bean(choice == p.displayName)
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
    TextLineRole.OBLIGATION -> "Nợ" to Tone.Positive
    TextLineRole.PAYMENT_CLAIM -> "Báo đã trả" to Tone.Pending
    TextLineRole.REMAINING_CHECK -> "Số còn lại" to Tone.Neutral
    TextLineRole.AMBIGUOUS_QUANTITY -> "Chưa rõ giá" to Tone.Pending
    TextLineRole.UNRESOLVED_RELATION -> "Chưa rõ" to Tone.Pending
    TextLineRole.BILL_TOTAL -> "Tổng" to Tone.Neutral
}

@Composable
private fun TextTab(vm: CucNoViewModel) {
    val text by vm.pasteText.collectAsStateWithLifecycle()
    val lines by vm.draftLines.collectAsStateWithLifecycle()
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val asked by vm.askWho.collectAsStateWithLifecycle()
    val current by vm.currentData.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    Speak(vm)
    Field(text, vm::setPasteText, "Dán tin nhắn vào đây", Modifier.fillMaxWidth(), singleLine = false, minLines = 4)

    if (text.isBlank()) {
        MutedText("Hoặc thử:", Modifier.padding(horizontal = 4.dp))
        Wrap { Presets.forEach { (label, value) -> ChoiceChip(label, selected = false) { vm.setPasteText(value) } } }
    }
    asked?.let { name -> AskWho(name, lines, everyone) { vm.answerWho(name, it) } }
    lines.filter { (it.discrepancyVnd ?: 0L) != 0L }.forEach {
        Callout(Tone.Danger, "Lệch ${MoneyVnd.formatVnd(it.discrepancyVnd ?: 0L)}", body = "“${it.rawClause}”")
    }
    val (ready, unsure) = lines.partition(MainUiFormatting::isReady)
    // Lines with a question come first and get a card; the others fold into a list.
    unsure.forEach { line ->
        // "Vy đã ck 30k": can only be about the open order when the message is not about a new debt of theirs.
        val owing = current?.summary?.personSummaries?.firstOrNull { it.person.id == line.matchedPersonId && it.remainingVnd > 0 }
            ?.takeIf { line.role == TextLineRole.PAYMENT_CLAIM && lines.none { l -> l.role == TextLineRole.OBLIGATION && l.matchedPersonId == line.matchedPersonId } }
        var paying by remember(line.id) { mutableStateOf(false) }
        if (paying && owing != null) PaidDialog(owing.person.displayName, line.amountVnd ?: owing.remainingVnd, { paying = false }) { amount ->
            current?.let { vm.markPaid(it, owing, amount) { vm.dropLine(line.id) } }
        }
        DraftLineCard(line, everyone, onCorrect = { person, typed, role, amount -> vm.correctLine(line, person, typed, role, amount) }, paid = owing?.let { { FilledTonalButton(onClick = { paying = true }, enabled = !busy) { Text("Trừ vào “${current?.summary?.session?.title}”") } } }) { edit -> vm.editLine(line.id, edit) }
    }
    var editing by remember { mutableStateOf<ParsedDraftLine?>(null) }
    editing?.let { line -> LineDialog(line, everyone, onDismiss = { editing = null }) { person, typed, role, amount ->
        editing = null
        vm.correctLine(line, person, typed, role, amount)
    } }
    if (ready.isNotEmpty()) ListCard(ready) { line ->
        val person = everyone.firstOrNull { it.id == line.matchedPersonId }
        val name = person?.displayName ?: line.personName
        val meta = listOfNotNull(line.description.takeIf { it != "Khoản nợ" }, person?.let { heardAs(line, it) }?.let { "trong tin là “$it”" }).joinToString(", ")
        ListRow(name.orEmpty(), meta = meta, onClick = { editing = line },
            leading = { PersonBuddy(name, line.matchedPersonId) }, titleEnd = { VndText(line.amountVnd ?: 0L) })
    }
    if (lines.isNotEmpty()) {
        LabeledAmount("Dùng được ${ready.size} dòng", ready.sumOf { it.amountVnd ?: 0L })
        MainButton(onClick = vm::transferTextToSplit, enabled = ready.isNotEmpty() && asked == null) {
            Text(asked?.let { "Chọn $it là ai đã" } ?: "Sang Chia tiền")
        }
    }
}

/** "“Béo” là ai?": anybody the message has not already named, me included, or somebody new. */
@Composable
private fun AskWho(name: String, lines: List<ParsedDraftLine>, everyone: List<Person>, onPick: (Person?) -> Unit) {
    val named = lines.mapNotNull { it.matchedPersonId }.toSet()
    val free = everyone.filterNot { it.id in named }
    // Aliases tell namesakes apart, as in PersonPicker.
    val choices = free.associateBy { p -> if (free.count { it.displayName.equals(p.displayName, true) } > 1) (listOf(p.displayName) + p.aliases).joinToString(" · ") else p.displayName }
    AppCard {
        Text("“$name” là ai?", style = MaterialTheme.typography.titleSmall, color = Ink)
        Lumps(choices.keys.toList(), { false }) { onPick(choices[it]) }
        AddButton("Người mới") { onPick(null) }
    }
}

/** A button that turns into somebody listening. */
@Composable
private fun Speak(vm: CucNoViewModel) {
    val heard by vm.heard.collectAsStateWithLifecycle()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) vm.listen() else vm.notify("Chưa được dùng micro. Bật lại trong phần quyền của app.")
    }
    DisposableEffect(Unit) { onDispose(vm::stopListening) }
    val h = heard
    if (h == null) FilledTonalButton(onClick = { ask.launch(android.Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.cta()) {
        SymbolIcon(Symbols.Mic, 40.dp)
        Text("Nói thay vì gõ", Modifier.padding(start = 8.dp))
    } else AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Listener(h.level)
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (h.finishing) "Đang chép lại…" else "Đang nghe", style = MaterialTheme.typography.titleSmall, color = Ink)
                MutedText(h.text.ifBlank { "Ví dụ: Minh bốn lăm nghìn, Huy năm chục" })
            }
        }
        MainButton(onClick = vm::stopListening, enabled = !h.finishing) { Text("Nói xong") }
        MutedText("Nghe xong quên luôn, không lưu tiếng.")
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
private fun DraftLineCard(
    line: ParsedDraftLine, people: List<Person>, onCorrect: (Person?, String, TextLineRole, Long?) -> Unit,
    paid: (@Composable () -> Unit)? = null, onEdit: ((ParsedDraftLine) -> ParsedDraftLine) -> Unit) {
    val (badge, tone) = roleBadge(line.role)
    val name = line.matchedPersonId?.let { id -> people.firstOrNull { it.id == id }?.displayName } ?: line.personName
    var editing by remember(line.id) { mutableStateOf(false) }
    if (editing) LineDialog(line, people, onDismiss = { editing = false }) { person, typed, role, amount ->
        editing = false
        onCorrect(person, typed, role, amount)
    }
    AppCard {
        if (line.role == TextLineRole.BILL_TOTAL) LabeledAmount(badge, line.amountVnd ?: 0L, labelColor = Ink)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            PersonBuddy(name, line.matchedPersonId, size = 36.dp)
            Text(name ?: "Chưa rõ ai", style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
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
                    reviewReason = if (amount == null) "Xem lại số tiền" else null) }
            }
            if (line.ambiguousPersonIds.isNotEmpty()) Wrap {
                people.filter { it.id in line.ambiguousPersonIds }.forEach { p ->
                    FilledTonalButton(onClick = { onEdit { it.copy(matchedPersonId = p.id, ambiguousPersonIds = emptyList(),
                        needsReview = it.amountVnd == null, reviewReason = null) } }) {
                        Text((listOf(p.displayName) + p.aliases).joinToString(" · "))
                    }
                }
            } else if (line.role == TextLineRole.OBLIGATION && line.needsReview && line.personName != null && line.amountVnd != null) {
                FilledTonalButton(onClick = { onEdit { it.copy(needsReview = false, reviewReason = null) } }) { Text("Đúng rồi") }
            }
        } else if (line.role != TextLineRole.BILL_TOTAL) line.amountVnd?.let { LabeledAmount(line.description, it) }
        paid?.invoke()
        TextButton(onClick = { editing = true }, contentPadding = PaddingValues(0.dp)) {
            Text("Sửa", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun LineDialog(line: ParsedDraftLine, people: List<Person>, onDismiss: () -> Unit, onSave: (Person?, String, TextLineRole, Long?) -> Unit) {
    var person by remember { mutableStateOf(people.firstOrNull { it.id == line.matchedPersonId }) }
    var typed by remember { mutableStateOf(if (person == null && line.ambiguousPersonIds.isEmpty()) line.personName.orEmpty() else "") }
    var role by remember { mutableStateOf(line.role) }
    var amount by remember { mutableStateOf(line.amountVnd?.toString().orEmpty()) }
    // Ambiguous and unresolved are parser states, not choices; keep them unless the user picks a real role.
    val roles = listOf(TextLineRole.OBLIGATION, TextLineRole.PAYMENT_CLAIM, TextLineRole.REMAINING_CHECK)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("“${line.rawClause}”") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Người", style = MaterialTheme.typography.titleSmall, color = Ink)
                PersonPicker(people, person, typed) { p, n -> person = p; typed = n }
                MoneyField(amount, "Số tiền") { amount = it }
                Text("Đây là", style = MaterialTheme.typography.titleSmall, color = Ink)
                Wrap { roles.forEach { r -> ChoiceChip(roleBadge(r).first, selected = r == role) { role = r } } }
            }
        },
        confirmButton = { Button(onClick = { onSave(person, typed, role, MainUiFormatting.parseVndInput(amount)) }, enabled = person != null || typed.isNotBlank()) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

private fun ParsedDraftLine.resolveQuantity(amount: Long) =
    copy(amountVnd = amount, role = TextLineRole.OBLIGATION, quantityAmbiguity = null, needsReview = false, reviewReason = null)

// ---------------- Feature 03: split ----------------

@Composable
private fun SplitTab(vm: CucNoViewModel) {
    val draft by vm.split.collectAsStateWithLifecycle()
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var addingPayer by remember { mutableStateOf(false) }
    // The one item being edited; the others stay folded into a line.
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Somebody new who is tapped off stays in the row, to be tapped back.
    var dropped by rememberSaveable { mutableStateOf(listOf<String>()) }
    val items = draft.mode == SplitMode.CUSTOM_ITEMS
    val payer = draft.payerName.trim()
    val last = orders.firstOrNull { it.canRepeat() }?.let { o -> o.group?.people ?: o.personSummaries.map { it.person } }.orEmpty()
    val around = (listOf(ME_NAME) + draft.names + last.map { it.displayName } + payer + dropped).filter(String::isNotEmpty).distinctBy(String::lowercase)
    // One set of looks for the whole tab, so a new name has the same face in the row of people and on its line.
    val looks = around.map(String::lowercase).zip(looksFor(around)).toMap()

    Field(draft.title, { v -> vm.updateSplit { it.copy(title = v) } }, "Tên đơn", Modifier.fillMaxWidth())
    SectionHeader("Ai ứng?")
    Lumps(around, { it.equals(payer, true) }, onAdd = { addingPayer = true }) { name ->
        dropped = dropped + payer
        vm.updateSplit { it.copy(payerName = name) }
    }
    val modes = listOf(SplitMode.CUSTOM_ITEMS to "Theo món", SplitMode.EQUAL to "Chia đều")
    SectionHeader("Ai ăn gì") {
        Segmented(modes.map { it.second }, modes.indexOfFirst { it.first == draft.mode }) { i -> vm.setSplitMode(modes[i].first) }
    }
    if (items) {
        if (draft.rows.isNotEmpty()) ListCard(draft.rows, dividerInset = 4.dp) { row ->
            val done = row.personName.isNotBlank() && MainUiFormatting.parseVndInput(row.amountText) != null
            if (row.id == open || !done) SplitRowEditor(row, done, onChange = { updated ->
                open = row.id
                vm.updateSplit { d -> d.copy(rows = d.rows.map { if (it.id == row.id) updated else it }) }
            }, onDone = { open = null }, onRemove = { vm.removeRow(row.id) })
            else SplitRowLine(row, looks[row.personName.trim().lowercase()], onOpen = { open = row.id }, onRemove = { vm.removeRow(row.id) })
        }
        Wrap {
            AddButton("Thêm dòng") { SplitRow().let { added -> open = added.id; vm.updateSplit { it.copy(rows = it.rows + added) } } }
            AddButton("Thêm người") { adding = true }
        }
        MoneyField(draft.expectedTotalText, "Tổng hóa đơn (nếu có)") { v -> vm.updateSplit { it.copy(expectedTotalText = v) } }
    } else {
        AppCard {
            MoneyField(draft.equalTotalText, "Tổng hóa đơn") { v -> vm.updateSplit { it.copy(equalTotalText = v) } }
            Lumps(around, { name -> draft.equalNames.any { it.equals(name, true) } }, many = true, onAdd = { adding = true }) { name ->
                dropped = dropped + name
                vm.updateSplit { d ->
                    val without = d.equalNames.filterNot { it.equals(name, true) }
                    d.copy(equalNames = if (without.size < d.equalNames.size) without else d.equalNames + name)
                }
            }
        }
        val result = remember(draft, everyone) { computeSplit(draft, everyone) }
        if (result is SplitComputationResult.Valid) AppCard {
            result.lines.forEach { l -> LabeledAmount(l.displayName + if (l.isPayer) " (người ứng)" else "", l.amountVnd) }
        }
    }

    if (addingPayer) PersonPickerDialog("Ai ứng?", null, everyone, null, onDismiss = { addingPayer = false }, onPick = { name ->
        addingPayer = false
        if (name != null) {
            dropped = dropped + payer
            vm.updateSplit { it.copy(payerName = name) }
        }
    })
    if (adding) PersonPickerDialog("Thêm người", null, everyone, null, onDismiss = { adding = false }, onPick = { name ->
        adding = false
        if (name != null && draft.names.none { it.equals(name, true) }) vm.updateSplit { d ->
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
private fun SplitFooter(vm: CucNoViewModel, onSaved: () -> Unit) {
    val draft by vm.split.collectAsStateWithLifecycle()
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val result = remember(draft, everyone) { computeSplit(draft, everyone) }
    val ready = result is SplitComputationResult.Valid && result.collectibleLines.isNotEmpty()
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 38.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (result) {
            is SplitComputationResult.Valid -> {
                // Nothing was compared when no total was given.
                val compared = draft.mode != SplitMode.CUSTOM_ITEMS || draft.expectedTotalText.isNotBlank()
                val payer = draft.payerName.trim()
                val paidByMe = PersonResolver(everyone).id(payer) == ME
                val mine = result.collectibleLines.filter { it.personId == ME }.sumOf { it.amountVnd }
                val (label, amount) = when {
                    paidByMe -> "Cần thu" to result.collectibleTotalVnd
                    mine > 0 -> "Tôi nợ $payer" to mine
                    else -> "$payer cần thu" to result.collectibleTotalVnd
                }
                if (compared) SymbolIcon(Symbols.Check, 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (compared) Text("Khớp rồi", style = MaterialTheme.typography.bodySmall, color = LeafInk)
                }
                BoxWithConstraints(Modifier.weight(1.2f), contentAlignment = Alignment.CenterEnd) { RollingMoney(amount, MaterialTheme.typography.displaySmall, Ink, maxWidth) }
            }
            is SplitComputationResult.ValidationError -> {
                // Only a real mismatch is a problem; the rest is simply not filled in yet.
                val off = result.diffVnd
                Text(if (off != null) "${MainUiFormatting.offBy(off)} so với tổng" else result.reason, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), color = if (off != null) ChiliInk else Muted)
            }
        }
    }
    MainButton(onClick = { vm.saveSplit(onSaved) }, enabled = !busy && ready) { Text("Lưu đơn") }
}

@Composable
private fun SplitRowLine(row: SplitRow, look: Int?, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Sửa", onClick = onOpen).heightIn(min = 62.dp).padding(start = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (look != null) Buddy(look, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(row.personName, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            MutedText(row.description.ifBlank { "Khoản" })
        }
        VndText(MainUiFormatting.parseVndInput(row.amountText) ?: 0L)
        IconButton(onClick = onRemove) { SymbolIcon(Symbols.Close, 32.dp, description = "Xóa dòng của ${row.personName}") }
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
            TextButton(onClick = onRemove) { Text("Xóa", color = ChiliInk) }
            TextButton(onClick = onDone, enabled = done) { Text("Xong") }
        }
    }
}
