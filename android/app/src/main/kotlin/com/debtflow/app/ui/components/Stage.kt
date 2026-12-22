package com.debtflow.app.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.theme.Action
import com.debtflow.app.ui.theme.FaceInk
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Night
import com.debtflow.app.ui.theme.OnAction
import com.debtflow.core.domain.model.MoneyVnd
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** The "Bớt vô tri" switch: everybody stands still and only opens when tapped. */
val LocalCalm = staticCompositionLocalOf { false }

/** Also calm when the phone itself has animations turned off. */
@Composable
internal fun isCalm(): Boolean {
    val context = LocalContext.current
    val off = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    return LocalCalm.current || off
}

@Composable
fun rememberCrowd(key: Any?): Crowd = remember(key) { Crowd() }

/**
 * The group, standing on the floor of its own screen. A tap opens a person or the waiting coin; everything else is only for fun.
 * Dragging a person never scrolls the page and a sideways swipe over the floor knocks people over; an upward swipe over the floor scrolls as usual.
 * shortcut: the [MaxOnStage] people who owe most; bigger groups are complete in the list below.
 */
@Composable
fun Stage(crowd: Crowd, seats: List<Seat>, modifier: Modifier = Modifier, money: LooseMoney? = null, onMoney: () -> Unit = {}, onOpen: (Seat) -> Unit) {
    val names = remember(seats) { MainUiFormatting.trayNames(seats.map { it.name }) }
    val shown = remember(seats, names) { seats.mapIndexed { i, s -> s.copy(name = names[i]) } }
    var entered by rememberSaveable { mutableStateOf(false) }
    val phone = LocalDensity.current
    val crowded = (rowsFor(min(shown.size, MaxOnStage)).maxOrNull() ?: 1) > 3
    // Names on the floor stop growing before they touch each other; the list below follows the phone's text size.
    val density = Density(phone.density, min(phone.fontScale, if (crowded) 1f else 1.2f))
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    val ink = Ink; val muted = Muted
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val across = maxWidth
        val cell = with(density) { (across * when (rowsFor(min(shown.size, MaxOnStage)).maxOrNull() ?: 1) { 1 -> 0.9f; 2 -> 0.42f; 3 -> 0.31f; else -> 0.235f }).roundToPx() }
        // One line when everybody's fits, otherwise the amount goes below the name for all of them.
        val labels = remember(shown, cell, density, style, ink) {
            val bold = SpanStyle(ink, fontWeight = FontWeight.Bold); val plain = SpanStyle(muted)
            fun write(vararg parts: Pair<String, SpanStyle>, limit: Int = Constraints.Infinity) = measurer.measure(
                buildAnnotatedString { parts.forEach { (text, span) -> withStyle(span) { append(text) } } }, style, TextOverflow.Ellipsis,
                maxLines = 1, softWrap = false, density = density, constraints = Constraints(maxWidth = limit))
            val few = shown.take(MaxOnStage)
            val single = few.associate { it.id to listOf(write(it.name + " " to bold, it.amount to plain)) }
            if (single.values.all { it[0].size.width <= cell }) single
            else few.associate { it.id to listOf(write(it.name to bold, limit = cell), write(it.amount to plain, limit = cell)) }
        }
        val room = with(density) { ((labels.values.maxOfOrNull { l -> l.sumOf { it.size.height } } ?: 0).toDp() + 8.dp).value }
        val seen = remember(crowd, shown, money) { crowd.show(shown, money); Any() }
        val high = maxHeight
        remember(crowd, across, high, room, seen) { crowd.resize(across.value, high.value, room); if (!entered) { entered = true; if (!crowd.calm) crowd.enter() }; Any() }
        Floor(crowd, Modifier.fillMaxSize(), onTap = { if (it is Seat) onOpen(it) else onMoney() }, below = { m ->
            var y = m.homeY * this.density + 7.dp.toPx()
            labels[m.seat.id]?.forEach { l -> drawText(l, topLeft = Offset(m.homeX * this.density - l.size.width / 2f, y)); y += l.size.height }
        }) {
            // The drawing means nothing to a screen reader, so every place is also a button with the exact amount.
            crowd.mates.forEach { m ->
                key(m.seat.id) {
                    Box(Modifier.offset((m.homeX - m.homeW / 2).dp, (m.homeY - m.homeH).dp).size(m.homeW.dp, (m.homeH + room).dp)
                        .semantics { contentDescription = m.seat.description; role = Role.Button; onClick { onOpen(m.seat); true } })
                }
            }
            if (money != null) Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(48.dp)
                .semantics { contentDescription = "${money.amount} chờ gán"; role = Role.Button; onClick { onMoney(); true } })
        }
    }
}

/** One person from close by: they can be poked, pulled and pressed, and melt a little when nothing happens. */
@Composable
fun CloseUp(crowd: Crowd, seat: Seat, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        remember(crowd, seat) { crowd.show(listOf(seat), null); Any() }
        val across = maxWidth; val high = maxHeight
        remember(crowd, across, high) { crowd.resize(across.value, high.value, 8f); Any() }
        Floor(crowd, Modifier.fillMaxSize().clearAndSetSemantics {}, onTap = {})
    }
}

/** Draws the crowd, keeps its time, and gives it the finger and the phone's movements. */
@Composable
private fun Floor(
    crowd: Crowd, modifier: Modifier, onTap: (Any) -> Unit,
    below: DrawScope.(Mate) -> Unit = {}, content: @Composable BoxScope.() -> Unit = {}
) {
    val calm = isCalm()
    val haptics = LocalHapticFeedback.current
    SideEffect {
        crowd.calm = calm
        crowd.onBump = { haptics.performHapticFeedback(if (it == Bump.Firm) HapticFeedbackType.LongPress else HapticFeedbackType.SegmentTick) }
    }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(crowd, calm) {
        var last = 0L
        while (true) {
            // Between two blinks there is nothing to draw, so the phone rests.
            val resting = crowd.still
            if (resting) delay(50)
            withFrameNanos { now ->
                val changed = crowd.tick(((now - last) / 1e9f).coerceIn(0f, if (resting) 0.1f else 1 / 30f))
                last = now
                if (changed) frame++
            }
        }
    }
    if (!calm) PhoneMoves(crowd)
    val tap by rememberUpdatedState(onTap)
    val measurer = rememberTextMeasurer()
    val coinStyle = MaterialTheme.typography.labelSmall.copy(color = CoinInk, fontWeight = FontWeight.Bold)
    val hairline = if (Night) Color(0xFFAAB6D6) else FaceInk
    val curl = remember { Path() }
    Box(modifier.graphicsLayer().pointerInput(crowd) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val held = crowd.press(down.position.x / density, down.position.y / density)
            var sweeping = false
            var last = down.position
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.changedToUpIgnoreConsumed()) { if (held) { change.consume(); crowd.release()?.let { tap(it) } }; break }
                    if (!held && !sweeping) {
                        if (change.isConsumed) break
                        val way = change.position - down.position
                        if (abs(way.x) > slop && abs(way.x) > abs(way.y) * 1.4f) sweeping = true else if (abs(way.y) > slop) break
                    }
                    if (held) crowd.move(change.position.x / density, change.position.y / density)
                    else if (sweeping) crowd.sweep(last.x / density, change.position.x / density, change.position.y / density)
                    if (held || sweeping) change.consume()
                    last = change.position
                }
            } finally {
                crowd.cancel()
            }
        }
    }.drawBehind {
        frame // drawn again whenever it changes
        for (m in crowd.mates) below(m)
        scale(density, density, Offset.Zero) {
            for (m in crowd.mates.sortedWith(compareBy<Mate> { if (it.state != 0) 20 else it.level * 2 }.thenBy { it.y })) {
                if (m.state == 0 && m.on == null) drawGround(m.x, m.y, m.w * 0.56f, m.w * 0.07f)
                if (m.split > 0.02f) for (i in -1..1 step 2) {
                    val k = 1f - 0.34f * m.split
                    drawBuddy(m.seat.look, m, m.x + i * m.w * 0.29f * m.split, m.y, m.w * k, m.h * k, m.paid, k)
                } else drawBuddy(m.seat.look, m, m.x, m.y, m.w, m.h, m.paid)
            }
            for (s in crowd.strands) withTransform({ translate(s.x, s.y); rotate(Math.toDegrees(s.angle.toDouble()).toFloat(), Offset.Zero) }) {
                curl.rewind(); curl.moveTo(-7f, 0f); curl.quadraticTo(0f, -5f, 8f, 0f)
                drawPath(curl, hairline, alpha = s.life.coerceIn(0f, 1f), style = Stroke(2f, cap = StrokeCap.Round))
            }
            crowd.coin?.let { drawCoin(it.x, it.y, it.r) }
        }
        crowd.coin?.let { c ->
            val l = measurer.measure(c.money.amount, coinStyle, maxLines = 1, softWrap = false, density = Density(density))
            val k = min(1f, c.r * 1.7f * density / l.size.width)
            scale(k, k, Offset(c.x * density, c.y * density)) { drawText(l, topLeft = Offset(c.x * density - l.size.width / 2f, c.y * density - l.size.height / 2f)) }
        }
    }, content = content)
}

private val CoinInk = Color(0xFF4D3000)

/**
 * A quick tilt slides everybody to one side and a shake throws them up. The way the phone is being held is taken as level within a few seconds,
 * so reading in bed does not leave them in a pile. Needs no permission.
 */
@Composable
private fun PhoneMoves(crowd: Crowd) {
    val context = LocalContext.current
    LifecycleResumeEffect(crowd) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val listener = object : SensorEventListener {
            var level = Float.NaN
            var jolts = 0
            var joltAt = 0L
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y, z) = e.values
                // Leaning left or right makes little sense for a phone lying flat, which is what the second term sees to.
                val roll = Math.toDegrees(atan2(-x, sqrt(y * y + z * z)).toDouble()).toFloat()
                if (level.isNaN()) level = roll
                level += (roll - level) * 0.008f
                val lean = roll - level
                crowd.tiltTo = if (abs(lean) < 12f) 0f else (lean - 12f * if (lean > 0) 1 else -1).coerceIn(-34f, 34f)
                if (abs(hypot(hypot(x, y), z) - SensorManager.GRAVITY_EARTH) > 13f) {
                    val now = e.timestamp / 1_000_000
                    if (now - joltAt > 600) jolts = 0
                    if (now - joltAt > 60) { jolts++; joltAt = now }
                    if (jolts >= 3) { jolts = 0; joltAt = now + 900; crowd.shake() }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onPauseOrDispose { manager.unregisterListener(listener); crowd.tiltTo = 0f }
    }
}

/** People who are still being added, side by side. It scrolls sideways when there is no more room. */
@Composable
fun Lineup(names: List<String>, modifier: Modifier = Modifier, onAdd: () -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(names.size) { scroll.animateScrollTo(scroll.maxValue) }
    val short = remember(names) { MainUiFormatting.trayNames(names) }
    val looks = looksFor(names)
    Row(modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        names.forEachIndexed { i, name -> Place(short[i], Ink, Modifier.semantics { contentDescription = name }) { Buddy(looks[i], 58.dp) } }
        Place("Thêm", Ink, Modifier.clip(FieldShape).clickable(role = Role.Button, onClick = onAdd)) {
            Box(Modifier.size(58.dp).drawBehind {
                drawCircle(Action, 22.dp.toPx())
                val a = 8.dp.toPx(); val w = 2.dp.toPx()
                drawLine(OnAction, center - Offset(a, 0f), center + Offset(a, 0f), w, StrokeCap.Round); drawLine(OnAction, center - Offset(0f, a), center + Offset(0f, a), w, StrokeCap.Round)
            })
        }
    }
}

@Composable
private fun Place(name: String, color: Color, modifier: Modifier, picture: @Composable () -> Unit) {
    Column(modifier.widthIn(min = 64.dp, max = 82.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        picture()
        Text(name, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A money figure whose digits roll when it changes. It shrinks to [maxWidth] instead of clipping. With [onTopple] a tap makes the digits lie down for a while. */
@Composable
fun RollingMoney(amountVnd: Long, style: TextStyle, color: Color, maxWidth: Dp, modifier: Modifier = Modifier, prefix: String = "", onTopple: (() -> Unit)? = null) {
    val text = prefix + MoneyVnd.formatVnd(amountVnd)
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { maxWidth.toPx() }
    // Characters are laid out one by one, so their widths are summed the same way.
    val k = remember(text, style, room) { min(1f, (room - 1f) / text.sumOf { measurer.measure(it.toString(), style).size.width }) }
    val fitted = style.copy(fontSize = style.fontSize * k, lineHeight = style.lineHeight * k)
    var down by remember { mutableStateOf(false) }
    LaunchedEffect(down) { if (down) { delay(2300); down = false } }
    val topple by rememberUpdatedState(onTopple)
    Row(modifier.clearAndSetSemantics { contentDescription = text }.then(if (onTopple == null) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { down = true; topple?.invoke() } })) {
        text.forEachIndexed { i, ch ->
            val lean by animateFloatAsState(if (down) 88f else 0f, tween(550, delayMillis = i * 55, easing = FastOutLinearInEasing), label = "topple")
            AnimatedContent(ch, transitionSpec = {
                (slideInVertically(spring(0.8f, Spring.StiffnessLow)) { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            }, label = "digit", modifier = Modifier.graphicsLayer { rotationZ = lean; transformOrigin = TransformOrigin(0.85f, 0.82f) }) { c -> Text(c.toString(), style = fitted, color = color, maxLines = 1) }
        }
    }
}
