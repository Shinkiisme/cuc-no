package com.debtflow.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.theme.Cobalt
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.app.ui.theme.Signboard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Lets a screen hand a bowl over to the next screen; outside navigation it does nothing. */
val LocalBowlMotion = compositionLocalOf<@Composable (String) -> Modifier> { { Modifier } }

/** What is in a person's bowl. Everyone keeps one dish on every screen, in the order they were added. */
class Dish(val color: Color, val onColor: Color, val garnish: DrawScope.(center: Offset, r: Float) -> Unit)

private inline fun ring(center: Offset, r: Float, n: Int, step: Float = 360f / n, start: Float = 20f, at: (i: Int, p: Offset, angle: Float) -> Unit) {
    for (i in 0 until n) {
        val a = (start + i * step) * PI.toFloat() / 180f
        at(i, Offset(center.x + cos(a) * r, center.y + sin(a) * r), start + i * step)
    }
}

private fun leafPath(p: Offset, length: Float) = Path().apply {
    moveTo(p.x - length, p.y)
    quadraticTo(p.x, p.y - length * 0.85f, p.x + length, p.y)
    quadraticTo(p.x, p.y + length * 0.85f, p.x - length, p.y)
}

val Dishes = listOf(
    Dish(Color(0xFFFFC42E), Ink) { c, r -> // fried eggs
        ring(c, r * 0.72f, 3, start = 28f) { _, p, _ ->
            drawCircle(Color(0xFFFFFAEB), r * 0.25f, p); drawCircle(Color(0xFFFF9D1E), r * 0.13f, p)
            drawCircle(Porcelain, r * 0.035f, p - Offset(r * 0.04f, r * 0.04f))
        }
        ring(c, r * 0.76f, 3, start = 88f) { _, p, a ->
            rotate(a, p) { drawRoundRect(Color(0xFF5DA130), p - Offset(r * 0.1f, r * 0.03f), Size(r * 0.2f, r * 0.06f), CornerRadius(r * 0.03f)) }
        }
    },
    Dish(Color(0xFFF1452F), Porcelain) { c, r -> // chilli rings and scallion
        ring(c, r * 0.74f, 8) { i, p, _ ->
            if (i % 2 == 0) { drawCircle(Color(0xFFA81B0B), r * 0.1f, p, style = Stroke(r * 0.055f)); drawCircle(Color(0xFFFFE08A), r * 0.03f, p) }
            else drawCircle(Color(0xFFBFE86A), r * 0.08f, p, style = Stroke(r * 0.05f))
        }
    },
    Dish(Color(0xFF8CCB3F), Ink) { c, r -> // greens
        ring(c, r * 0.7f, 6) { i, p, a -> rotate(a + 50f + i * 20f, p) { drawPath(leafPath(p, r * 0.21f), if (i % 2 == 0) Color(0xFFCDF08C) else Color(0xFF4E9A22)) } }
    },
    Dish(Color(0xFFDDA36B), Ink) { c, r -> // milk tea with pearls
        ring(c, 1f, 9) { i, p, _ ->
            val q = c + (p - c) * (r * (0.66f + (i % 3) * 0.09f))
            drawCircle(Color(0xFF3A1F14), r * 0.1f, q); drawCircle(Porcelain.copy(alpha = 0.7f), r * 0.025f, q - Offset(r * 0.03f, r * 0.03f))
        }
    },
    Dish(Color(0xFFE5408A), Porcelain) { c, r -> // dragon fruit
        ring(c, 1f, 26, step = 137.5f) { i, p, _ ->
            drawCircle(Color(0xFF4A0A2A), r * 0.027f, c + (p - c) * (r * (0.5f + 0.42f * ((i * 7) % 10) / 10f)))
        }
    },
    Dish(Color(0xFF7363EE), Porcelain) { c, r -> // taro and pumpkin sweet soup
        ring(c, r * 0.72f, 7) { i, p, a ->
            rotate(a * 1.7f, p) { drawRoundRect(if (i % 2 == 0) Color(0xFFFFE9A8) else Color(0xFFCFC8FF), p - Offset(r * 0.09f, r * 0.09f), Size(r * 0.18f, r * 0.18f), CornerRadius(r * 0.04f)) }
        }
    },
    Dish(Color(0xFFFF9440), Ink) { c, r -> // carrot flowers
        ring(c, r * 0.73f, 6) { _, p, _ ->
            ring(p, r * 0.07f, 5) { _, q, _ -> drawCircle(Color(0xFFFFD89B), r * 0.07f, q) }
            drawCircle(Color(0xFFE8641A), r * 0.04f, p)
        }
    }
)

/** The person's own dish; null when the name belongs to nobody we know. */
@Composable
fun memberDish(id: String?, name: String?): Int? {
    val people = LocalPeople.current
    val index = people.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: people.indexOfFirst { MainUiFormatting.nameMatches(it, name) }
    return if (index < 0) null else index % Dishes.size
}

private fun petalPath(c: Offset, inner: Float, outer: Float, halfWidth: Float) = Path().apply {
    val h = outer - inner
    moveTo(c.x, c.y - inner)
    cubicTo(c.x + halfWidth, c.y - inner - h * 0.35f, c.x + halfWidth * 0.7f, c.y - inner - h * 0.85f, c.x, c.y - outer)
    cubicTo(c.x - halfWidth * 0.7f, c.y - inner - h * 0.85f, c.x - halfWidth, c.y - inner - h * 0.35f, c.x, c.y - inner)
}

fun DrawScope.drawLotus(center: Offset, inner: Float, outer: Float, petals: Int, line: Color, width: Float, fill: Color) {
    val petal = petalPath(center, inner, outer, (PI / petals * outer * 0.92).toFloat())
    repeat(petals) { i -> rotate(i * 360f / petals, center) { drawPath(petal, fill); drawPath(petal, line, style = Stroke(width)) } }
}

private fun Modifier.bowlShadow() = drawWithCache {
    val r = size.minDimension / 2 * 0.94f
    val fall = Offset(size.width / 2 + r * 0.04f, size.height / 2 + r * 0.2f)
    val shadow = Brush.radialGradient(0.6f to Color(0x80060A32), 1f to Color(0x00060A32), center = fall, radius = r * 1.16f)
    onDrawBehind { drawCircle(shadow, r * 1.16f, fall) }
}

/**
 * A porcelain bowl from above. [level] is the share still owed: the food shrinks as it is paid
 * and an empty bowl shows the lotus painted on its bottom.
 */
private fun Modifier.bowl(dish: Int?, level: () -> Float): Modifier = drawWithCache {
    val r = size.minDimension / 2 * 0.94f
    val c = Offset(size.width / 2, size.height / 2)
    val glaze = Brush.radialGradient(0f to Porcelain, 0.75f to Color(0xFFF3F6FF), 1f to Color(0xFFC6D1F1), center = c - Offset(r * 0.25f, r * 0.35f), radius = r * 1.45f)
    val well = r * 0.82f
    val inside = Brush.radialGradient(0f to Porcelain, 0.7f to Color(0xFFEBF0FF), 1f to Color(0xFFB2BFE8), center = c + Offset(well * 0.18f, well * 0.25f), radius = well * 1.2f)
    val line = r * 0.024f
    val chevron = Path().apply { moveTo(-r * 0.045f, r * 0.035f); lineTo(0f, -r * 0.035f); lineTo(r * 0.045f, r * 0.035f) }
    onDrawBehind {
        drawCircle(glaze, r, c)
        drawCircle(Cobalt, r * 0.975f, c, style = Stroke(r * 0.03f))
        // Each dish also has its own painted rim, so people differ by more than color.
        when ((dish ?: 0) % 4) {
            0 -> ring(c, r * 0.895f, 24) { _, p, _ -> drawCircle(Cobalt, r * 0.027f, p) }
            1 -> ring(c, r * 0.895f, 18) { _, p, a -> rotate(a + 90f, p) { drawOval(Cobalt, p - Offset(r * 0.085f, r * 0.028f), Size(r * 0.17f, r * 0.056f)) } }
            2 -> ring(c, r * 0.895f, 32) { _, p, a ->
                withTransform({ translate(p.x, p.y); rotate(a + 90f, Offset.Zero) }) { drawPath(chevron, Cobalt, style = Stroke(line)) }
            }
            else -> ring(c, r * 0.895f, 16) { i, p, _ ->
                if (i % 2 == 0) drawCircle(Cobalt, r * 0.042f, p, style = Stroke(line)) else drawCircle(Cobalt, r * 0.022f, p)
            }
        }
        drawCircle(inside, well, c)
        val left = if (dish == null) 0f else level().coerceIn(0f, 1f)
        if (left < 1f) {
            drawCircle(Cobalt, well * 0.82f, c, style = Stroke(line * 0.8f))
            drawLotus(c, well * 0.4f, well * 0.76f, 10, Cobalt, line * 0.8f, Cobalt.copy(alpha = 0.14f))
        }
        if (left > 0f && dish != null) {
            val d = Dishes[dish]
            val f = well * (0.42f + 0.54f * sqrt(left))
            drawCircle(Ink.copy(alpha = 0.16f), f * 1.03f, c + Offset(0f, r * 0.02f))
            drawCircle(Brush.radialGradient(0f to lerp(d.color, Porcelain, 0.3f), 0.55f to d.color, 1f to lerp(d.color, Ink, 0.12f),
                center = c - Offset(f * 0.3f, f * 0.4f), radius = f * 1.5f), f, c)
            d.garnish(this, c, f)
            drawCircle(Porcelain.copy(alpha = 0.4f), f * 0.96f, c, style = Stroke(r * 0.02f))
        }
        val shine = Stroke(r * 0.06f, cap = StrokeCap.Round)
        val box = Offset(c.x - r * 0.9f, c.y - r * 0.9f)
        drawArc(Porcelain, 202f, 42f, false, box, Size(r * 1.8f, r * 1.8f), style = shine)
        drawArc(Porcelain, 254f, 5f, false, box, Size(r * 1.8f, r * 1.8f), style = shine)
    }
}

/** A person's bowl with the initial of the given name, which comes last in Vietnamese. Decorative: the name is always next to it. */
@Composable
fun PersonBowl(name: String?, id: String? = null, size: Dp = 48.dp, modifier: Modifier = Modifier, level: () -> Float = { 1f }) {
    Bowl(name, memberDish(id, name), size, modifier, level)
}

@Composable
fun Bowl(name: String?, dish: Int?, size: Dp, modifier: Modifier = Modifier, level: () -> Float = { 1f }) {
    // Blank is a bowl nobody has taken yet; a missing name is somebody we do not know.
    val initial = if (name == null) "?" else name.trim().substringAfterLast(' ').take(1).uppercase()
    val measurer = rememberTextMeasurer()
    val letter = remember(initial) { measurer.measure(initial, TextStyle(fontFamily = Signboard, fontSize = 48.sp)) }
    val em = with(LocalDensity.current) { 48.sp.toPx() }
    Box(modifier.size(size).bowlShadow().clearAndSetSemantics {}) {
        // Kept as one texture, so turning the tray moves pictures instead of repainting every bowl.
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.bowl(dish, level).drawBehind {
            val full = dish != null && level() > 0.001f
            // Scaled with the bowl, which changes size while it flies to another screen.
            scale(this.size.minDimension * (if (full) 0.36f else 0.25f) / em) {
                drawText(letter, if (full) Dishes[dish!!].onColor else Cobalt, center - Offset(letter.size.width / 2f, letter.size.height / 2f))
            }
        })
    }
}
