package com.debtflow.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.debtflow.app.R
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.LocalTray
import com.debtflow.app.ui.theme.Night
import com.debtflow.app.ui.theme.PaintBlue
import com.debtflow.app.ui.theme.PaintBrick
import com.debtflow.app.ui.theme.PaintInk
import com.debtflow.app.ui.theme.PaintLeaf
import com.debtflow.app.ui.theme.PaintMuted
import com.debtflow.app.ui.theme.Plain
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.MoneyVnd
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** Each order has its own painted border, so two trays are told apart at a glance. */
val Trays = listOf(R.drawable.tray_1, R.drawable.tray_2, R.drawable.tray_3, R.drawable.tray_4)

/** One place at the tray. [level] is the share of the bill this person still owes, [remainingVnd] the amount; [note] replaces the amount when nothing is owed. */
data class Seat(val id: String, val name: String, val dish: Int?, val level: Float, val remainingVnd: Long = 0, val note: String = "", val description: String = name)

private const val WithAmounts = 4
private const val WithNames = 9

/**
 * The group's tray: a lazy Susan that turns under the finger and stops with one person in front.
 * Up to four people have their amount under the bowl; more people have only a name there and the front one's amount in the middle.
 * shortcut: 18 bowls at most, the smallest that can still be tapped; bigger groups are complete in the list below it.
 */
@Composable
fun LazySusan(seats: List<Seat>, modifier: Modifier = Modifier, onOpen: ((Seat) -> Unit)? = null, bowlModifier: @Composable (Seat) -> Modifier = { Modifier }) {
    val shown = seats.take(18)
    val names = remember(shown) { MainUiFormatting.trayNames(shown.map { it.name }) }
    val n = shown.size
    val step = if (n == 0) 360f else 360f / n
    val turn = remember(n) { Animatable(0f) }
    var laid by rememberSaveable { mutableStateOf(false) }
    val lay = remember { Animatable(if (laid) 1f else 0f) }
    LaunchedEffect(Unit) { laid = true; lay.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 90f)) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val front by remember(n) { derivedStateOf { if (n == 0) 0 else Math.floorMod((-turn.value / step).roundToInt(), n) } }
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(front, n) { if (touched) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    var side by remember { mutableFloatStateOf(1f) }
    var radius by remember { mutableFloatStateOf(1f) }
    fun degrees(px: Float) = side * px / radius * (180f / PI.toFloat())
    BoxWithConstraints(
        // On the whole tray, bowls included: a swipe that starts on a bowl turns the tray, a tap opens it.
        modifier.fillMaxWidth().aspectRatio(1f).onSizeChanged { radius = it.width / 2f }
            .draggable(
                rememberDraggableState { dx -> scope.launch(start = CoroutineStart.UNDISPATCHED) { turn.snapTo(turn.value + degrees(dx)) } },
                Orientation.Horizontal, enabled = n > 1,
                // Below the middle a tray turns the other way under the same swipe.
                onDragStarted = { start -> touched = true; side = if (start.y > radius) -1f else 1f },
                onDragStopped = { velocity ->
                    val goal = turn.value + degrees(velocity) * 0.22f
                    val near = (goal / step).roundToInt()
                    val here = turn.value / step
                    // A flick always reaches the next person, however short it was.
                    val stop = when { degrees(velocity) > 45f -> max(near, floor(here).toInt() + 1); degrees(velocity) < -45f -> min(near, ceil(here).toInt() - 1); else -> near }
                    turn.animateTo(stop * step, spring(0.72f, Spring.StiffnessVeryLow), initialVelocity = degrees(velocity))
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val full = maxWidth
        // The tray is a picture of fixed size, so its names stop growing before they touch; the list below follows the phone's text size.
        val phone = LocalDensity.current
        val density = Density(phone.density, min(phone.fontScale, (full / 350.dp).coerceIn(0.9f, 1.15f)))
        CompositionLocalProvider(LocalDensity provides density) {
        val r = full / 2
        val plate = rememberPicture(R.drawable.plate, full)
        val border = rememberPicture(Trays[LocalTray.current % Trays.size], full)
        val nobody = shown.all { it.name.isEmpty() }
        // Smaller between people, whose names reach further in; one person sits right on it.
        val flower = if (nobody) 0.32f else 0.215f
        val spray = rememberPicture(R.drawable.tray_lotus, full * flower)
        val turned = { turn.value + (lay.value - 1f) * 60f }
        Box(Modifier.fillMaxSize().graphicsLayer { val s = 0.9f + 0.1f * lay.value; scaleX = s; scaleY = s }) {
            Box(Modifier.fillMaxSize().dropShadow(0.97f, 0.075f, 0.26f).drawBehind { drawPicture(plate, center, size.width) })
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turned() }.drawBehind {
                drawPicture(border, center, size.width)
                if (nobody || n in 2..WithAmounts) drawPicture(spray, center, size.width * flower)
            })
        }
        val amounts = n in 1..WithAmounts && shown.any { it.remainingVnd > 0 || it.note.isNotEmpty() }
        val label = if (n > WithNames) 0.dp else with(density) { (if (amounts) 37.sp else 19.sp).toDp() }
        // The ring is a little flat, which leaves the names room above and below.
        val across = r * if (n <= WithAmounts) 0.57f else 0.56f
        val down = r * if (n <= WithAmounts) 0.465f else 0.55f
        val bowl = when {
            n <= 1 -> r * 0.56f
            n <= WithAmounts -> r * 0.4f
            n <= WithNames -> min(r.value * 0.35f, down.value * sin(2 * PI / n).toFloat() - label.value - 3f).coerceAtLeast(34f).dp
            else -> r * (down / r * sin(PI / n).toFloat() * 1.84f)
        }
        val lift = label / 2
        if (n > WithAmounts && !nobody) shown.getOrNull(front)?.let { seat ->
            AnimatedContent(seat, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { it.id }, label = "front",
                modifier = Modifier.graphicsLayer { translationY = r.toPx() * 0.07f - lift.toPx(); alpha = lay.value.coerceIn(0f, 1f) }) { s ->
                Column(
                    Modifier.width((across - bowl / 2) * 2 - 20.dp).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(names[shown.indexOfFirst { it.id == s.id }.coerceAtLeast(0)] + if (s.remainingVnd > 0) " còn" else "", style = MaterialTheme.typography.bodyMedium, color = PaintMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.remainingVnd > 0) RollingMoney(s.remainingVnd, MaterialTheme.typography.displaySmall, PaintBrick, (across - bowl / 2) * 2 - 20.dp)
                    else Text(s.note, style = MaterialTheme.typography.titleMedium, color = PaintLeaf, textAlign = TextAlign.Center)
                }
            }
        }
        shown.forEachIndexed { i, seat ->
            Box(
                Modifier.zIndex(if (i == front) 1f else 0f).graphicsLayer {
                    val a = (90f + i * step + turned()) * PI.toFloat() / 180f
                    val near = ((sin(a) - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    if (n > 1) { translationX = cos(a) * across.toPx() * lay.value; translationY = sin(a) * down.toPx() * lay.value - lift.toPx() } else translationY = -lift.toPx()
                    val s = (1f + 0.07f * near) * lay.value.coerceIn(0f, 1.2f)
                    scaleX = s; scaleY = s
                }
            ) {
                Labeled(
                    label = if (n > WithNames) null else ({
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics {}) {
                            Text(names[i], style = MaterialTheme.typography.titleSmall.copy(lineHeight = MaterialTheme.typography.titleSmall.fontSize * 1.25f), color = PaintInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (amounts) Text(if (seat.remainingVnd > 0) MoneyVnd.formatVnd(seat.remainingVnd) else seat.note,
                                style = MaterialTheme.typography.labelMedium.merge(TabularNumbers), color = if (seat.remainingVnd > 0) PaintBrick else PaintLeaf, maxLines = 1)
                        }
                    }),
                    labelWidth = if (n <= WithAmounts) bowl + 26.dp else bowl + 16.dp
                ) {
                    Box(bowlModifier(seat)) {
                        Bowl(seat.dish, bowl,
                            if (onOpen == null) Modifier else Modifier.semantics { contentDescription = seat.description; role = Role.Button }
                                .clickable(remember { MutableInteractionSource() }, indication = null) { onOpen(seat) },
                            level = rememberLevel(seat.level))
                    }
                }
            }
        }
        }
    }
}

/** A bowl with its name below. The same room is kept above it, so the bowl stays in the middle and on its ring; a shortened text outside its layer would not be drawn. */
@Composable
private fun Labeled(label: (@Composable () -> Unit)?, labelWidth: Dp, bowl: @Composable () -> Unit) {
    Layout(content = { bowl(); label?.invoke() }) { parts, constraints ->
        val b = parts[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val l = parts.getOrNull(1)?.measure(Constraints(maxWidth = labelWidth.roundToPx()))
        val room = if (l == null) 0 else l.height + 1.dp.roundToPx()
        val w = max(b.width, l?.width ?: 0)
        layout(w, b.height + room * 2) { b.place((w - b.width) / 2, room); l?.place((w - l.width) / 2, room * 2 + b.height - l.height) }
    }
}

/** A long serving tray for people who are still being added. It scrolls sideways when it is full. */
@Composable
fun ServingTray(seats: List<Seat>, modifier: Modifier = Modifier, addLabel: String = "Thêm", onAdd: (() -> Unit)?) {
    val scroll = rememberScrollState()
    LaunchedEffect(seats.size) { scroll.animateScrollTo(scroll.maxValue) }
    Row(
        modifier.fillMaxWidth().servingTray().padding(horizontal = 14.dp).clip(CircleShape).horizontalScroll(scroll).padding(horizontal = 14.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val names = remember(seats) { MainUiFormatting.trayNames(seats.map { it.name }) }
        seats.forEachIndexed { i, seat -> Place(names[i], PaintInk, Modifier.semantics { contentDescription = seat.description }) { Bowl(seat.dish, 54.dp, level = rememberLevel(seat.level)) } }
        if (onAdd != null) Place(addLabel, PaintBlue, Modifier.clip(FieldShape).clickable(role = Role.Button, onClick = onAdd)) {
            Box(Modifier.size(54.dp).drawBehind {
                val dash = 4.dp.toPx()
                drawCircle(PaintBlue, 24.dp.toPx(), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
                val a = 8.dp.toPx(); val w = 2.dp.toPx()
                drawLine(PaintBlue, center - Offset(a, 0f), center + Offset(a, 0f), w); drawLine(PaintBlue, center - Offset(0f, a), center + Offset(0f, a), w)
            })
        }
    }
}

@Composable
private fun Place(name: String, color: Color, modifier: Modifier, picture: @Composable () -> Unit) {
    Column(modifier.widthIn(min = 60.dp, max = 78.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        picture()
        Text(name, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun Modifier.servingTray() = drawWithCache {
    val white = if (Night) Color(0xFFD5DCE6) else Color.White
    val low = if (Night) Color(0xFFBDC7D4) else Color(0xFFE6ECEF)
    val glaze = Brush.linearGradient(0f to white, 0.65f to white, 1f to low, start = Offset.Zero, end = Offset(size.width, size.height * 2))
    val dark = if (Night) Color.Black else Color(0xFF1B2A4A)
    onDrawBehind {
        // Four soft steps read as one blurred shadow and cost nothing.
        for (i in 1..4) { val g = i * 2.5.dp.toPx(); drawRoundRect(dark.copy(alpha = 0.045f), Offset(g / 2, g), Size(size.width - g, size.height + g * 0.4f), CornerRadius(size.height / 2)) }
        drawRoundRect(glaze, cornerRadius = CornerRadius(size.height / 2))
        for ((inset, color, w) in listOf(Triple(0.8.dp, PaintBlue, 1.6.dp), Triple(4.6.dp, PaintBrick, 1.dp), Triple(8.4.dp, PaintBlue.copy(alpha = 0.7f), 1.dp))) {
            val i = inset.toPx()
            drawRoundRect(color, Offset(i, i), Size(size.width - i * 2, size.height - i * 2), CornerRadius(size.height / 2 - i), style = Stroke(w.toPx()))
        }
    }
}

/** A money figure whose digits roll when it changes. It shrinks to [maxWidth] instead of clipping. */
@Composable
fun RollingMoney(amountVnd: Long, style: TextStyle, color: Color, maxWidth: Dp, modifier: Modifier = Modifier) {
    val text = MoneyVnd.formatVnd(amountVnd)
    val digits = text.removeSuffix("đ")
    val unit = style.copy(fontFamily = Plain, fontWeight = FontWeight.SemiBold, fontSize = style.fontSize * 0.5f)
    val measurer = rememberTextMeasurer()
    val gap = with(LocalDensity.current) { 3.dp.toPx() }
    val room = with(LocalDensity.current) { maxWidth.toPx() }
    val k = remember(text, style, room) {
        // Characters are laid out one by one, so their widths are summed the same way.
        min(1f, (room - gap) / (digits.sumOf { measurer.measure(it.toString(), style).size.width } + measurer.measure("đ", unit).size.width + 1))
    }
    fun fit(s: TextStyle) = s.copy(fontSize = s.fontSize * k, lineHeight = style.lineHeight * k)
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        digits.forEach { ch ->
            AnimatedContent(ch, transitionSpec = {
                (slideInVertically(spring(0.8f, Spring.StiffnessLow)) { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            }, label = "digit", modifier = Modifier.alignByBaseline()) { c -> Text(c.toString(), style = fit(style), color = color, maxLines = 1) }
        }
        Text("đ", style = fit(unit), color = color, maxLines = 1, modifier = Modifier.alignByBaseline().padding(start = 3.dp))
    }
}
