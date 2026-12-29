package com.cucno.app.ui.scan

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.canAskPermission
import com.cucno.app.markPermissionAsked
import com.cucno.app.openAppSettings
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.Tone
import com.cucno.app.ui.components.Callout
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.Wrap
import com.cucno.app.ui.components.cta
import com.cucno.app.ui.create.BillState
import com.cucno.app.ui.create.Eaters
import com.cucno.app.ui.create.Leftovers
import com.cucno.app.ui.create.RememberFaces
import com.cucno.app.ui.theme.Action
import com.cucno.app.ui.theme.ButtonShape
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.Mist
import com.cucno.app.ui.theme.OnAction
import com.cucno.app.ui.theme.Soft
import com.cucno.app.ui.theme.SunInk
import com.cucno.app.ui.theme.SunWash
import com.cucno.core.domain.model.ME_NAME
import com.cucno.feature.face.LiveFaces
import kotlinx.coroutines.delay

/** Under the picture while a bill is being shared out: who it is for follows the phone, what they had is said or tapped. */
@Composable
fun ColumnScope.DishSheet(vm: CucNoViewModel, model: ScanModel, s: BillState, onWho: (LiveFaces.Seen) -> Unit, onDone: () -> Unit) {
    val brush by vm.billBrush.collectAsStateWithLifecycle()
    val heard by vm.heard.collectAsStateWithLifecycle()
    val doubt by vm.doubt.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose(vm::cancelListening) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.cancelListening() }
    // Everybody in sight sits at the table, for what the whole table had.
    LaunchedEffect(model.table) { vm.updateBill { model.table.fold(it, BillState::withEater) } }

    val aimed = model.aimed
    val listening = heard?.finishing == false
    // Turns with the phone, but not under somebody's finger or in the middle of a sentence.
    LaunchedEffect(aimed?.id, aimed?.name, aimed?.state, listening) {
        // By number too: one stranger after another is somebody else.
        val to: Any = aimed?.name ?: aimed?.let { it.id to it.state } ?: return@LaunchedEffect
        if (listening || to == model.turnedTo) return@LaunchedEffect
        while (true) { val wait = model.touched + HANDS_OFF_MS - SystemClock.elapsedRealtime(); if (wait > 0) delay(wait) else break }
        model.turnedTo = to
        vm.aimAt(aimed?.name)
    }
    // Time to lower the phone and tap the answer.
    LaunchedEffect(doubt) { if (doubt != null) model.touch() }
    val stranger = aimed?.takeIf { brush == null && it.state == LiveFaces.State.STRANGER }
    val done = s.left.isEmpty() && s.bill.items.isNotEmpty()

    // These stay put while a long bill scrolls: whose turn it is, and what is being asked.
    Text(when {
        !heard?.text.isNullOrBlank() -> heard?.text.orEmpty()
        heard == null && doubt != null -> doubt?.takeIf { it.dishes.isNotEmpty() }?.let { "${called(it.who)}: món nào?" } ?: "Chưa nghe ra. Chạm giúp."
        stranger != null -> "Ai đây?"
        done -> "Đủ món rồi"
        brush != null -> "${called(brush)} ăn gì?"
        aimed != null -> "Đang nhìn…"
        else -> "Chĩa vào ai đó"
    }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    doubt?.dishes?.takeIf { it.isNotEmpty() && heard == null }?.let { dishes ->
        Wrap(6.dp) { dishes.forEach { d -> Dish(d, "", on = false, faded = false, asking = true, onTap = { model.touch(); vm.settleDoubt(d) }) } }
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eaters(vm, s) { name ->
            model.touch(); vm.pickEater(name)
            // Asked who this is, the row answers too. Not for me: I hold the phone, so it is my dishes that are meant.
            if (stranger != null && name != ME_NAME && name != CucNoViewModel.EVERYBODY) { model.faces.name(stranger, name); model.refresh() }
            // Sent away by hand: the camera must not bring them back.
            if (vm.bill.value?.eaters?.contains(name) == false) { model.faces.remove(name); model.refresh() }
        }
        Box(Modifier.fillMaxWidth()) { Wrap(6.dp) {
            s.bill.items.forEach { item ->
                val who = brush
                val mine = when (who) { null -> 0; CucNoViewModel.EVERYBODY -> if (item.id in s.shared) 1 else 0; else -> s.had(item.id, who) }
                val free = s.free(item)
                Dish(item.name.ifBlank { "Chưa có tên" }, listOfNotNull("×$mine".takeIf { mine > 1 }, "còn $free".takeIf { item.quantity > 1 && free > 0 }).joinToString(" · "),
                    on = mine > 0, faded = mine == 0 && free == 0, onMore = { model.touch(); vm.giveMore(item.id) }.takeIf { who != CucNoViewModel.EVERYBODY && mine > 0 && free > 0 }) { model.touch(); vm.giveItem(item.id) }
            }
        } }
        // Asked at the end: in between it would be in the way.
        val fresh = model.faces.learnable.filterKeys { it in model.table }
        if (done && fresh.isNotEmpty()) RememberFaces(fresh.keys, model.remember) { model.remember = it }
        Leftovers(s) { model.touch(); vm.updateBill(BillState::shareRest) }
    }
    if (stranger != null && heard == null) MainButton(onClick = { onWho(stranger) }) { Text("Chọn tên") }
    else HoldToTalk(vm, brush, quiet = done)
    // A bill that does not add up is put right on the next page.
    if (done && heard == null) MainButton(onClick = onDone, enabled = !busy) { Text(if ((s.offBy ?: 0L) == 0L) "Chia luôn" else "Sang Chia tiền") }
}

private fun called(who: String?) = if (who == ME_NAME) "Bạn" else who.orEmpty()

@Composable
private fun Dish(name: String, note: String, on: Boolean, faded: Boolean, asking: Boolean = false, onMore: (() -> Unit)? = null, onTap: () -> Unit) {
    val ink = if (on) OnAction else Ink
    Row(Modifier.alpha(if (faded) 0.55f else 1f).clip(FieldShape).background(if (on) Action else if (asking) SunWash else Mist), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clickable(role = Role.Button, onClick = onTap).semantics { selected = on }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name, Modifier.widthIn(max = 200.dp), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.labelMedium, color = if (on) ink else SunInk)
        }
        if (onMore != null) Box(Modifier.clickable(role = Role.Button, onClick = onMore).semantics { contentDescription = "Thêm một phần $name" }.size(52.dp, 48.dp), contentAlignment = Alignment.Center) {
            Text("+1", style = MaterialTheme.typography.labelLarge, color = ink)
        }
    }
}

/** Listens for as long as it is held; a short tap leaves it on until the next one. [quiet] when something else is the thing to press. */
@Composable
private fun HoldToTalk(vm: CucNoViewModel, who: String?, quiet: Boolean) {
    val context = LocalContext.current
    val heard by vm.heard.collectAsStateWithLifecycle()
    val hasMic = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) }
    var micGranted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var micAskable by remember { mutableStateOf(canAskPermission(context, Manifest.permission.RECORD_AUDIO)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micGranted = granted
        micAskable = canAskPermission(context, Manifest.permission.RECORD_AUDIO)
        if (granted) micDenied = false
    }
    val on = heard?.finishing == false
    val ready = hasMic && (on || heard == null && who != null)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        markPermissionAsked(context, Manifest.permission.RECORD_AUDIO)
        micGranted = ok
        micDenied = !ok
        micAskable = canAskPermission(context, Manifest.permission.RECORD_AUDIO)
        if (ok) vm.hearDishes()
    }
    fun start(): Boolean {
        if (!hasMic) { vm.notify("Máy này không có micro"); return false }
        return if (micGranted) { vm.hearDishes(); false }
        else if (micAskable) { ask.launch(Manifest.permission.RECORD_AUDIO); true }
        else { micDenied = true; false }
    }
    if (micDenied && !micGranted && hasMic) {
        Callout(Tone.Pending, "Chưa có quyền micro", body = "Bật quyền micro để đọc món.") {
            if (micAskable) FilledTonalButton(onClick = { ask.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Cho phép") }
            else FilledTonalButton(onClick = { if (!openAppSettings(context)) vm.notify("Không mở được cài đặt quyền micro") }) { Text("Mở cài đặt") }
        }
    }
    val now by rememberUpdatedState(ready to on)
    val loud by animateFloatAsState(heard?.level ?: 0f, spring(0.35f, Spring.StiffnessMedium), label = "voice")
    Row(
        Modifier.cta().alpha(if (ready) 1f else 0.5f).clip(ButtonShape).background(if (quiet) Soft else Action)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val (may, already) = now
                    if (!may) return@awaitEachGesture
                    val from = SystemClock.uptimeMillis()
                    val askedNow = if (already) { vm.stopListening(); false } else start()
                    // Also when the finger slides off the button: nobody looks at it while pointing.
                    do { val event = awaitPointerEvent() } while (event.changes.any { it.pressed })
                    if (!already && !askedNow && SystemClock.uptimeMillis() - from > TAP_MS) vm.stopListening()
                }
            }
            .semantics(mergeDescendants = true) { role = Role.Button; onClick { val (may, already) = now; if (already) vm.stopListening() else if (may) start(); may } },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        SymbolIcon(Symbols.Mic, 40.dp, Modifier.graphicsLayer { scaleX = 1f + loud * 0.35f; scaleY = scaleX }, awake = on)
        Text(when { on -> "Đang nghe"; heard != null -> "Đợi xíu…"; else -> "Giữ rồi nói" }, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = if (quiet) Ink else OnAction)
    }
}

private const val HANDS_OFF_MS = 3_000L
private const val TAP_MS = 350L
