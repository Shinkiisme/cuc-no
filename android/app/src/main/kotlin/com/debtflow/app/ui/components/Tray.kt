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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.debtflow.app.ui.theme.Cobalt
import com.debtflow.app.ui.theme.CobaltDeep
import com.debtflow.app.ui.theme.CobaltLight
import com.debtflow.app.ui.theme.Porcelain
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

/** One place at the tray. [level] is the share of the bill this person still owes. */
data class Seat(val id: String, val name: String, val dish: Int?, val level: Float, val description: String)

/**
 * The group's tray: a lazy Susan that turns under the finger and stops with one person in front.
 * shortcut: 18 bowls at most, the smallest that can still be tapped; bigger groups are complete in the list below it.
 */
@Composable
fun LazySusan(
    seats: List<Seat>, modifier: Modifier = Modifier, onFront: (Int) -> Unit = {}, onOpen: ((Seat) -> Unit)? = null,
    bowlModifier: @Composable (Seat) -> Modifier = { Modifier }, center: @Composable (Dp) -> Unit
) {
    val shown = seats.take(18)
    val n = shown.size
    val step = if (n == 0) 360f else 360f / n
    val turn = remember(n) { Animatable(0f) }
    var laid by rememberSaveable { mutableStateOf(false) }
    val lay = remember { Animatable(if (laid) 1f else 0f) }
    LaunchedEffect(Unit) { laid = true; lay.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 90f)) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val front by remember(n) { derivedStateOf { if (n == 0) 0 else Math.floorMod((-turn.value / step).roundToInt(), n) } }
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(front, n) {
        onFront(front)
        if (touched) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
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
        val orbit = 0.715f
        val bowl = full / 2 * (if (n < 2) 0.3f else min(0.27f, orbit * sin(PI / n).toFloat() * 0.92f)) * 2
        Box(
            Modifier.fillMaxSize().graphicsLayer { val s = 0.86f + 0.14f * lay.value; scaleX = s; scaleY = s }
        ) {
            Box(Modifier.fillMaxSize().trayBase())
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn.value + (lay.value - 1f) * 70f; compositingStrategy = CompositingStrategy.Offscreen }.trayPattern())
        }
        Box(Modifier.size(full * orbit - bowl), contentAlignment = Alignment.Center) { center(full * orbit - bowl - 14.dp) }
        shown.forEachIndexed { i, seat ->
            Box(
                Modifier.zIndex(if (i == front) 1f else 0f).graphicsLayer {
                    val a = (90f + i * step + turn.value + (lay.value - 1f) * 70f) * PI.toFloat() / 180f
                    val near = ((sin(a) - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    translationX = cos(a) * radius * orbit * lay.value
                    translationY = sin(a) * radius * orbit * lay.value
                    val s = (1f + 0.13f * near) * lay.value.coerceIn(0f, 1.2f)
                    scaleX = s; scaleY = s
                }
            ) {
                Box(bowlModifier(seat)) {
                    Bowl(seat.name, seat.dish, bowl,
                        if (onOpen == null) Modifier else Modifier.semantics { contentDescription = seat.description; role = Role.Button }
                            .clickable(remember { MutableInteractionSource() }, indication = null) { onOpen(seat) },
                        level = rememberLevel(seat.level))
                }
            }
        }
    }
}

/** Food settles to its new level instead of jumping. */
@Composable
fun rememberLevel(level: Float): () -> Float {
    val shown = remember { Animatable(level) }
    LaunchedEffect(level) { shown.animateTo(level, spring(0.9f, Spring.StiffnessVeryLow)) }
    return { shown.value }
}

private fun Modifier.trayBase() = drawWithCache {
    val r = size.width / 2
    val fall = Offset(r, r * 1.07f)
    val shadow = Brush.radialGradient(0.84f to Color(0x59060A32), 1f to Color(0x00060A32), center = fall, radius = r * 1.06f)
    val enamel = Brush.radialGradient(0f to CobaltLight, 0.55f to Cobalt, 1f to CobaltDeep, center = Offset(r * 0.65f, r * 0.5f), radius = r * 1.5f)
    onDrawBehind {
        drawCircle(shadow, r * 1.06f, fall)
        drawCircle(enamel, r)
        drawCircle(Porcelain.copy(alpha = 0.9f), r * 0.965f, style = Stroke(r * 0.013f))
        drawCircle(Porcelain.copy(alpha = 0.35f), r * 0.935f, style = Stroke(r * 0.006f))
    }
}

private fun Modifier.trayPattern() = drawWithCache {
    val r = size.width / 2
    onDrawBehind {
        drawLotus(this.center, r * 0.48f, r * 0.91f, 16, Porcelain.copy(alpha = 0.26f), r * 0.007f, Porcelain.copy(alpha = 0.06f))
        drawCircle(CobaltDeep.copy(alpha = 0.55f), r * 0.44f)
        drawCircle(Porcelain.copy(alpha = 0.5f), r * 0.44f, style = Stroke(r * 0.008f))
    }
}

/** A money figure whose digits roll when it changes. It shrinks to [maxWidth] instead of clipping. */
@Composable
fun RollingMoney(amountVnd: Long, style: TextStyle, color: Color, maxWidth: Dp, modifier: Modifier = Modifier, prefix: String = "") {
    val text = prefix + MoneyVnd.formatVnd(amountVnd)
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { maxWidth.toPx() }
    val fitted = remember(text, style, room) {
        // Characters are laid out one by one, so their widths are summed the same way.
        val width = text.sumOf { measurer.measure(it.toString(), style).size.width }
        val k = min(1f, room / width)
        style.copy(fontSize = style.fontSize * k, lineHeight = style.lineHeight * k)
    }
    Row(modifier.clearAndSetSemantics { contentDescription = text }, horizontalArrangement = Arrangement.Center) {
        text.forEachIndexed { i, ch ->
            AnimatedContent(ch, transitionSpec = {
                (slideInVertically(spring(0.8f, Spring.StiffnessLow)) { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            }, label = "digit", contentKey = { it }) { c -> Text(c.toString(), style = fitted, color = if (i == text.lastIndex) color.copy(alpha = 0.72f) else color, maxLines = 1) }
        }
    }
}
