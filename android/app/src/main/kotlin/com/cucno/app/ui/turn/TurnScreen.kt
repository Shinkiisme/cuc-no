package com.cucno.app.ui.turn

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.balances
import com.cucno.app.ui.components.BackTitle
import com.cucno.app.ui.components.ListRow
import com.cucno.app.ui.components.Lumps
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MoneyField
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.Offer
import com.cucno.app.ui.components.PersonBuddy
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.drawBuddy
import com.cucno.app.ui.components.drawGround
import com.cucno.app.ui.components.heightOf
import com.cucno.app.ui.components.isCalm
import com.cucno.app.ui.components.looksFor
import com.cucno.app.ui.components.toEdges
import com.cucno.app.ui.create.PersonPickerDialog
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.owesMe
import com.cucno.app.ui.restWords
import com.cucno.app.ui.theme.FaceInk
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.Paper
import com.cucno.app.ui.theme.PaperLine
import com.cucno.app.ui.theme.Plank
import com.cucno.app.ui.theme.PlankLeg
import com.cucno.app.ui.usualCrowd
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import kotlin.math.min
import kotlinx.coroutines.delay

/** Whose turn it is to pay: who owes most is heaviest and slides down to the end, where the bill lands on them. */
@Composable
fun TurnScreen(vm: CucNoViewModel, nav: AppNavigator) {
    val orders by vm.orders.collectAsStateWithLifecycle()
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var added by rememberSaveable { mutableStateOf(listOf<String>()) }
    var out by rememberSaveable { mutableStateOf(listOf<String>()) }
    var drawn by rememberSaveable { mutableStateOf<String?>(null) }
    var amountText by rememberSaveable { mutableStateOf("") }
    /** Who has just paid; from then on the page only says how things stand. */
    var paid by rememberSaveable { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }

    // Everybody at the table keeps their place while the orders change underneath.
    val usual = rememberSaveable(orders.isEmpty()) { usualCrowd(orders).map { it.displayName } }
    val names = (listOf(ME_NAME) + usual + added).distinctBy(String::lowercase)
    val here = names.filterNot { it in out }
    fun idOf(name: String) = everyone.firstOrNull { MainUiFormatting.nameMatches(it, name) }?.id
    val owes = remember(orders, everyone, names) { val all = balances(orders); names.associateWith { maxOf(0L, -(all[idOf(it)] ?: 0L)) } }
    val behind = here.filter { owes.getValue(it) > 0 }.maxByOrNull { owes.getValue(it) }
    val pays = if (paid != null) null else behind ?: drawn?.takeIf { it in here }
    val amount = MainUiFormatting.parseVndInput(amountText)

    val saw = remember { Seesaw() }
    var told by remember { mutableStateOf(false) }
    var pushed by remember { mutableStateOf(false) }
    val looks = looksFor(here)
    val riders = here.mapIndexed { i, name -> Triple(name, looks[i], owes.getValue(name)) }
    remember(saw, riders, pays) { if (riders.isNotEmpty()) { saw.show(riders, pays); told = saw.landed; pushed = false }; Any() }

    SheetScreen(header = {
        BackTitle("Ai trả?") { nav.back() }
        Text(when {
            paid != null -> "${paid} trả rồi"
            here.size < 2 -> "Có mỗi mình"
            pays == null -> "Huề"
            told -> "$pays trả"
            else -> "Đang cân…"
        }, style = MaterialTheme.typography.displayMedium, color = Ink, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite })
        val payer = paid
        Text(when {
            payer != null -> idOf(payer).let { id -> if (id == null || id == ME || ME_NAME !in here) "Xong bữa này" else restWords(payer, owesMe(orders, id)) }
            here.size < 2 -> "Thêm người đi"
            pays == null -> "Không ai đang nợ"
            !told -> ""
            pushed -> "Nghiêng sao thì cũng $pays"
            pays == behind -> "Đang nợ ${MoneyVnd.formatVnd(owes.getValue(pays))}"
            else -> "Số nó vậy"
        }, style = MaterialTheme.typography.bodyLarge, color = Muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        SeesawView(saw, amount, onLand = { told = true }, onPush = { pushed = true }, Modifier.height(240.dp).toEdges())
    }, footerWhileTyping = true, footer = {
        when {
            paid != null -> MainButton(onClick = { nav.back() }) { Text("Xong") }
            pays == null -> MainButton(onClick = { drawn = here.random() }, enabled = here.size > 1) { Text("Bốc đại") }
            else -> {
                // Down here it stays in reach, and the bill on that head can be seen filling in while typing.
                MoneyField(amountText, "Bữa này bao nhiêu?") { amountText = it }
                if (amount != null && here.size > 1) {
                    // Odd amounts are rounded by the split itself; this only says how it ends.
                    val each = amount / here.size
                    val rest = idOf(pays)?.takeIf { it != ME && ME_NAME in here }?.let { restWords(pays, owesMe(orders, it) - each) }
                    MutedText(listOfNotNull("Mỗi người ${MoneyVnd.formatVnd(each)}", rest).joinToString(". "), Modifier.padding(start = 4.dp))
                }
                MainButton(onClick = { amount?.let { vm.payTurn(pays, it, here) { paid = pays } } }, enabled = !busy && amount != null && here.size > 1) { Text("$pays trả rồi") }
            }
        }
    }) {
        if (paid != null) {
            if (behind != null) {
                item { SectionHeader("Bữa sau") }
                item { ListRow("$behind trả", meta = "Đang nợ ${MoneyVnd.formatVnd(owes.getValue(behind))}", leading = { PersonBuddy(behind) }) }
            }
            return@SheetScreen
        }
        item { SectionHeader("Ai đang ngồi đây?") }
        item { Lumps(names, { it !in out }, many = true, onAdd = { asking = true }) { drawn = null; out = if (it in out) out - it else out + it } }
    }

    if (asking) PersonPickerDialog("Thêm người", null, everyone.filterNot { p -> names.any { it.equals(p.displayName, true) } }, null, onDismiss = { asking = false }, onPick = { name ->
        asking = false
        if (name != null) names.firstOrNull { it.equals(name, true) }?.let { out = out - it } ?: run { added = added + name }
    })
}

/** Says who should pay next, so that nobody has to be asked for money. */
@Composable
fun TurnOffer(personId: String, vm: CucNoViewModel, nav: AppNavigator) {
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val name = if (personId == ME) ME_NAME else everyone.firstOrNull { it.id == personId }?.displayName ?: return
    Offer(if (personId == ME) "Bữa sau tôi trả" else "Bữa sau để $name trả", if (personId == ME) "Đỡ mang nợ" else "Khỏi phải nhắc", "Cân thử", { nav.turn() }) { PersonBuddy(name, personId, 50.dp) }
}

/** The plank can be pushed down on either side by dragging across it, and everybody on it can be poked. */
@Composable
private fun SeesawView(saw: Seesaw, amountVnd: Long?, onLand: () -> Unit, onPush: () -> Unit, modifier: Modifier) {
    val calm = isCalm()
    val haptics = LocalHapticFeedback.current
    var frame by remember { mutableIntStateOf(0) }
    SideEffect { saw.onLand = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLand() } }
    LaunchedEffect(saw, calm) {
        var last = 0L
        while (true) {
            val resting = saw.still
            if (resting) delay(50)
            withFrameNanos { now ->
                if (!saw.still) {
                    if (calm) { val told = saw.landed; saw.finish(); if (saw.landed && !told) onLand() }
                    else {
                        // Two half steps keep the springs steady on slow phones.
                        val dt = ((now - last) / 1e9f).coerceIn(0f, 1 / 30f)
                        repeat(2) { saw.tick(dt / 2) }
                    }
                    frame++
                }
                last = now
            }
        }
    }
    val measurer = rememberTextMeasurer()
    val ink = Ink
    val label = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    val figure = MaterialTheme.typography.labelMedium.copy(color = FaceInk, fontWeight = FontWeight.Bold)
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        remember(saw, maxWidth) { saw.resize(min(maxWidth.value / 2 - 26f, 200f)); Any() }
        val touch = if (calm) Modifier else Modifier.pointerInput(saw) {
            detectHorizontalDragGestures(onDragEnd = { saw.held = null }, onDragCancel = { saw.held = null }) { change, _ ->
                change.consume()
                val side = ((change.position.x - size.width / 2f) / density / saw.half).coerceIn(-1f, 1f)
                if (saw.held == null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                saw.held = side
                if (saw.landed && side < -0.5f) onPush()
            }
        }.pointerInput(saw) {
            detectTapGestures { at -> saw.riderAt((at.x - size.width / 2f) / density)?.let { saw.poke(it); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) } }
        }
        val print = amountVnd?.let(MainUiFormatting::shortVnd)
        Spacer(Modifier.fillMaxSize().then(touch).drawBehind {
            frame // drawn again whenever it changes
            // Text is measured in dp, because the whole drawing is scaled up from dp.
            val dp = Density(1f, min(fontScale, 1.2f))
            scale(density, density, Offset.Zero) {
                drawSeesaw(saw, size.width / density / 2, size.height / density - 14f, ink, print?.let { measurer.measure(it, figure, maxLines = 1, softWrap = false, density = dp) }) {
                    measurer.measure(it, label, maxLines = 1, softWrap = false, density = dp)
                }
            }
        })
    }
}

private const val Leg = 58f
private const val Thick = 12f
private val wood = Path()

/** Everything in dp: the pivot stands at [cx] on [ground]. */
private fun DrawScope.drawSeesaw(saw: Seesaw, cx: Float, ground: Float, ink: Color, amount: TextLayoutResult?, label: (String) -> TextLayoutResult) {
    drawGround(cx, ground, 62f, 8f)
    val top = ground - Leg
    // The one holding it all up has a face too, and looks at whoever is heavy.
    wood.rewind(); wood.moveTo(cx - 7f, top + 4f); wood.lineTo(cx + 7f, top + 4f); wood.lineTo(cx + 32f, ground - 4f); wood.lineTo(cx - 32f, ground - 4f); wood.close()
    drawPath(wood, PlankLeg)
    drawPath(wood, PlankLeg, style = Stroke(10f, join = StrokeJoin.Round))
    val eye = (saw.angle / Seesaw.Lean).coerceIn(-1f, 1f) * 4f
    for (side in -1..1 step 2) drawCircle(FaceInk, 2.3f, Offset(cx + side * 8f + eye, ground - 25f))
    drawLine(FaceInk, Offset(cx - 3f + eye, ground - 15f), Offset(cx + 3f + eye, ground - 15f), 2f, StrokeCap.Round)
    withTransform({ translate(cx, top); rotate(Math.toDegrees(saw.angle.toDouble()).toFloat(), Offset.Zero) }) {
        drawRoundRect(Plank, Offset(-saw.half - 6f, -Thick / 2), Size(saw.half * 2 + 12f, Thick), CornerRadius(Thick / 2))
        saw.riders.forEach { drawBuddy(it.look, it, it.x, -Thick / 2 - it.up, it.w, it.h) }
        val names = saw.riders.map { it to label(it.name) }
        // Names only when none of them would run into the next one, which is when they have all slid together.
        if (saw.riders.zipWithNext().all { (a, b) -> a.x < b.x } && names.zipWithNext().all { (a, b) -> (a.second.size.width + b.second.size.width) / 2f + 6f < b.first.x - a.first.x })
            names.forEach { (r, text) -> if (r !== saw.payer || saw.bill > 60f) drawText(text, color = ink, topLeft = Offset(r.x - text.size.width / 2f, -Thick / 2 - r.up - r.heightOf(r.h) - text.size.height - 10f)) }
    }
    val p = saw.payer ?: return
    if (saw.bill >= Seesaw.Away) return
    // The bill hangs straight above the head, however the plank leans.
    val (dx, dy) = saw.point(p.x, Thick / 2 + p.up + p.heightOf(p.h) * 0.96f)
    withTransform({ translate(cx + dx + saw.sway * 20f, top + dy - saw.bill); rotate(saw.sway * 16f - 5f, Offset.Zero) }) { drawBill(amount) }
}

/** A receipt standing on (0, 0), torn at both ends. */
private fun DrawScope.drawBill(amount: TextLayoutResult?) {
    val w = 25f; val h = 58f
    wood.rewind(); wood.moveTo(-w, 0f)
    for (i in 1..5) wood.lineTo(-w + i * w * 2 / 5, if (i % 2 == 1) -5f else 0f)
    for (i in 0..5) wood.lineTo(w - i * w * 2 / 5, if (i % 2 == 1) -h + 5f else -h)
    wood.close()
    drawPath(wood, Paper)
    drawPath(wood, PaperLine, style = Stroke(1.5f, join = StrokeJoin.Round))
    for (i in 0..1) drawLine(PaperLine, Offset(-w + 10f, -h + 15f + i * 8f), Offset(if (i == 0) w - 10f else 4f, -h + 15f + i * 8f), 3f, StrokeCap.Round)
    if (amount == null) return drawLine(FaceInk, Offset(-6f, -18f), Offset(6f, -18f), 3f, StrokeCap.Round)
    val k = min(1f, (w * 2 - 8f) / amount.size.width)
    scale(k, k, Offset(0f, -18f)) { drawText(amount, topLeft = Offset(-amount.size.width / 2f, -18f - amount.size.height / 2f)) }
}
