package com.debtflow.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.debtflow.app.R
import com.debtflow.app.ui.PaidMoment
import com.debtflow.app.ui.theme.GlazeInk
import com.debtflow.app.ui.theme.GlazeWash
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Table
import com.debtflow.core.domain.model.MoneyVnd
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Plays once after money is allocated: a coin drops in, the bowl empties, and a cleared bowl throws lotus petals. */
@Composable
fun PaidMomentOverlay(moment: PaidMoment, onDone: () -> Unit) {
    val table = Table
    val money = rememberPicture(R.drawable.coin, 100.dp)
    val haptics = LocalHapticFeedback.current
    val open = remember(moment) { Animatable(0f) }
    val coin = remember(moment) { Animatable(0f) }
    val drain = remember(moment) { Animatable(0f) }
    val petals = remember(moment) { Animatable(0f) }
    val cleared = moment.bowls.any { it.remainingVnd <= 0 }
    BackHandler(onBack = onDone)
    LaunchedEffect(moment) {
        coroutineScope {
            launch { open.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            delay(260)
            coin.animateTo(1f, tween(430, easing = { it * it }))
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            if (cleared) launch { delay(500); petals.animateTo(1f, tween(1700, easing = LinearEasing)) }
            drain.animateTo(1f, spring(0.85f, 60f))
        }
        delay(if (cleared) 500 else 700)
        open.animateTo(0f, tween(260))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().clickable(onClickLabel = "Đóng", onClick = onDone).drawWithContent {
            val reach = hypot(size.width, size.height) / 2 * open.value
            clipPath(Path().apply { addOval(Rect(center, reach)) }) {
                drawRect(table)
                this@drawWithContent.drawContent()
            }
        }.drawBehind { if (petals.value > 0f) fallingPetals(petals.value, GlazeWash, GlazeInk) },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(28.dp)) {
            val size = when (moment.bowls.size) { 1 -> 250.dp; 2 -> 156.dp; else -> 104.dp }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                moment.bowls.take(3).forEach { b ->
                    Box(contentAlignment = Alignment.Center) {
                        PersonBowl(b.person.displayName, b.person.id, size, Modifier.graphicsLayer {
                            val hit = sin(drain.value.coerceIn(0f, 1f) * Math.PI).toFloat() * 0.05f
                            scaleX = 1f + hit; scaleY = 1f - hit
                        }, level = { b.before + (b.after - b.before) * drain.value })
                        if (coin.value > 0f && coin.value < 1f) Box(Modifier.graphicsLayer {
                            translationY = -(1f - coin.value) * 620.dp.toPx()
                            rotationX = coin.value * 720f
                            val s = 1.25f - 0.45f * coin.value
                            scaleX = s; scaleY = s
                        }.drawBehind { drawPicture(money, center, size.toPx() * 0.4f) })
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                val first = moment.bowls.first()
                Text(when {
                    moment.allClear -> "Cả mâm đã trả đủ"
                    moment.bowls.size > 1 -> "Đã trừ nợ ${moment.bowls.size} người"
                    cleared -> "${first.person.displayName} đã trả đủ"
                    else -> "${first.person.displayName} còn ${MoneyVnd.formatVnd(first.remainingVnd)}"
                }, style = MaterialTheme.typography.headlineMedium, color = Ink, textAlign = TextAlign.Center)
                Text("Vừa ghi nhận ${MoneyVnd.formatVnd(moment.amountVnd)}", style = MaterialTheme.typography.bodyLarge, color = Muted)
            }
        }
    }
}

/** Painted petals: a pale wash with a blue edge. */
private fun DrawScope.fallingPetals(t: Float, wash: Color, line: Color) {
    val length = 13.dp.toPx()
    val edge = Stroke(1.dp.toPx())
    repeat(26) { i ->
        // Fixed pseudo-random spread: the same burst every time, no state to keep.
        val lane = ((i * 73) % 100) / 100f
        val late = ((i * 37) % 40) / 100f
        val p = ((t - late) / (1f - late)).coerceIn(0f, 1f)
        if (p <= 0f || p >= 1f) return@repeat
        val at = Offset(size.width * lane + sin(p * 6f + i) * 26.dp.toPx(), -length + (size.height + length * 2) * p)
        rotate(i * 47f + p * 260f, at) {
            val petal = Path().apply {
                moveTo(at.x - length, at.y)
                quadraticTo(at.x, at.y - length * 0.85f, at.x + length, at.y)
                quadraticTo(at.x, at.y + length * 0.85f, at.x - length, at.y)
            }
            drawPath(petal, wash); drawPath(petal, line.copy(alpha = 0.55f), style = edge)
        }
    }
}
