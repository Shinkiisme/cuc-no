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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Link
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Soft
import com.debtflow.app.ui.theme.Table
import com.debtflow.app.ui.theme.TableLow
import com.debtflow.core.domain.model.MoneyVnd
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Plays once after money is allocated: a coin drops on the head of whoever paid and stays there when nothing is left. Nobody is impressed. */
@Composable
fun PaidMomentOverlay(moment: PaidMoment, onDone: () -> Unit) {
    val high = Table; val low = TableLow
    val haptics = LocalHapticFeedback.current
    val open = remember(moment) { Animatable(0f) }
    val coin = remember(moment) { Animatable(0f) }
    val squash = remember(moment) { Animatable(0f) }
    val leaves = remember(moment) { Animatable(0f) }
    val cleared = moment.shares.any { it.remainingVnd <= 0 }
    BackHandler(onBack = onDone)
    LaunchedEffect(moment) {
        coroutineScope {
            launch { open.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            delay(260)
            coin.animateTo(1f, tween(430, easing = { it * it }))
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            launch { leaves.animateTo(1f, tween(500)) }
            squash.animateTo(0f, spring(0.22f, 170f), initialVelocity = 5f)
        }
        delay(if (cleared) 1100 else 700)
        open.animateTo(0f, tween(260))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().clickable(onClickLabel = "Đóng", onClick = onDone).drawWithContent {
            val reach = hypot(size.width, size.height) / 2 * open.value
            clipPath(Path().apply { addOval(Rect(center, reach)) }) {
                drawRect(Brush.verticalGradient(listOf(high, low)))
                this@drawWithContent.drawContent()
            }
        },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(28.dp)) {
            val size = when (moment.shares.size) { 1 -> 230.dp; 2 -> 148.dp; else -> 100.dp }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                moment.shares.take(3).forEach { b ->
                    val look = lookOf(b.person.id, b.person.displayName) ?: return@forEach
                    val pose = remember(look) { Pose() }
                    Box(Modifier.size(size).drawBehind {
                        val form = formOf(look)
                        val side = this.size.minDimension / density
                        val unit = min(side / form.wide, side * 0.84f / form.tall).let { min(it, side * 0.95f) }
                        val w = unit * form.wide; val h = unit * form.tall
                        pose.oy = squash.value * h
                        pose.lookY = if (coin.value < 1f) -1.6f else -1.6f * (1f - leaves.value)
                        val landed = coin.value >= 1f
                        scale(density, density, Offset.Zero) {
                            drawGround(side / 2, side, w * 0.56f, w * 0.06f)
                            drawBuddy(look, pose, side / 2, side, w, h, paid = landed && b.remainingVnd <= 0)
                            // Part of a debt: the coin goes in and is gone.
                            val r = w * 0.15f * if (landed) 1f - leaves.value else 1f
                            if (!landed || b.remainingVnd > 0) if (r > 0f) drawCoin(side / 2, side - h - w * 0.08f - (1f - coin.value) * 620f, r)
                        }
                    })
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                val first = moment.shares.first()
                Text(when {
                    moment.allClear -> "Không ai còn nợ ai"
                    moment.shares.size > 1 -> "Đã trừ nợ ${moment.shares.size} người"
                    cleared -> "${first.person.displayName} đã trả đủ"
                    else -> "${first.person.displayName} còn ${MoneyVnd.formatVnd(first.remainingVnd)}"
                }, style = MaterialTheme.typography.headlineMedium, color = Ink, textAlign = TextAlign.Center)
                Text("Vừa ghi nhận ${MoneyVnd.formatVnd(moment.amountVnd)}. ${if (moment.shares.size > 1) "Không ai" else first.person.displayName + " không"} nói gì.",
                    style = MaterialTheme.typography.bodyLarge, color = Muted, textAlign = TextAlign.Center)
            }
        }
    }
}
