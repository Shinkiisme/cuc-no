package com.debtflow.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.theme.Asleep
import com.debtflow.app.ui.theme.Bread
import com.debtflow.app.ui.theme.BreadCut
import com.debtflow.app.ui.theme.Card
import com.debtflow.app.ui.theme.Crust
import com.debtflow.app.ui.theme.FaceInk
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.LeafSolid
import com.debtflow.app.ui.theme.Night
import com.debtflow.app.ui.theme.Pan
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Two eyes and maybe a mouth at ([x], [y]), eyes [gap] to each side and [eye] wide. */
class Face(val x: Float, val y: Float, val gap: Float, val eye: Float, val mouth: Mouth? = null, val ink: Long = 0xFF1C2438)

/**
 * What stands where an icon would: food or an animal whose outline still says what the button does.
 * Drawn in the same box as a [Form], 100 x 100 with the feet at y = 0, never stretched.
 */
class Symbol(
    val color: Long, val body: String, val behind: List<Part> = emptyList(), val front: List<Part> = emptyList(), val faces: List<Face> = emptyList(),
    val turn: Float = 0f, /** The details on top end at the body. */ val cut: Boolean = false
) {
    internal class Piece(part: Part) {
        val path = parse(part.path); val color = Color(part.color)
        val style = if (part.line == 0f) Fill else Stroke(part.line, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    internal val back by lazy { behind.map(::Piece) }
    internal val shape by lazy { Piece(Part(color, body)) }
    internal val top by lazy { front.map(::Piece) }
}

/** Named for what they do. Eyes open means on, eyes closed means off, everywhere. */
object Symbols {
    /** A slice of bread, ruled like a page. */
    val Ledger = Symbol(0xFFE2A25B, "M-40 -58C-58 -66 -54 -100 -28 -100H28C54 -100 58 -66 40 -58V-12Q40 0 28 0H-28Q-40 0 -40 -12Z",
        front = listOf(Part(0xFFFFEFCB, "M-31 -56C-46 -66 -43 -91 -26 -91H26C43 -91 46 -66 31 -56V-14Q31 -9 26 -9H-26Q-31 -9 -31 -14Z"), Part(0xFFE0B984, "M-20 -31H20M-20 -19H6", 5f)),
        faces = listOf(Face(0f, -65f, 15f, 5.4f, Mouth.Flat)))
    /** A piggy bank. */
    val Incoming = Symbol(0xFFF9B3C2, "M-48 -36C-48 -64 -26 -78 0 -78C26 -78 48 -64 48 -36C48 -23 42 -14 34 -10V-5Q34 0 29 0H20Q15 0 15 -5V-7H-15V-5Q-15 0 -20 0H-29Q-34 0 -34 -5V-10C-42 -14 -48 -23 -48 -36Z",
        behind = listOf(Part(0xFFE9A51B, "M-15 -84a15 15 0 1 0 30 0a15 15 0 1 0 -30 0Z"), Part(0xFFFFCB45, "M-15 -86a15 15 0 1 0 30 0a15 15 0 1 0 -30 0Z"), Part(0xFFEE8FA5, "M-42 -58L-44 -84Q-26 -84 -18 -70ZM42 -58L44 -84Q26 -84 18 -70Z")),
        front = listOf(Part(0xFFEE8FA5, "M-16 -34a16 11 0 1 0 32 0a16 11 0 1 0 -32 0Z"), Part(0xFF1C2438, "M-8.500 -34a3 4 0 1 0 6 0a3 4 0 1 0 -6 0ZM2.500 -34a3 4 0 1 0 6 0a3 4 0 1 0 -6 0Z")),
        faces = listOf(Face(0f, -52f, 24f, 5.4f)))
    /** A snail: "ốc" is also a nut. */
    val Settings = Symbol(0xFFF0C68E, "M-52 -44C-52 -64 -14 -64 -14 -44V-26C-14 -20 -8 -18 4 -18H36C46 -18 52 -8 52 -5Q52 0 46 0H-36C-48 0 -52 -8 -52 -18Z",
        behind = listOf(Part(0xFFF0C68E, "M-43 -56L-48 -74M-24 -56L-20 -74", 5f), Part(0xFF8FA3C6, "M-10 -45L4 -72Q7 -78 14 -78H34Q41 -78 44 -72L56 -48Q58 -44 56 -40L46 -20H2L-10 -40Z")),
        front = listOf(Part(0xFF5F7299, "M10 -48a14 14 0 1 0 28 0a14 14 0 1 0 -28 0Z"), Part(0xFFDCE5F4, "M15 -48a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z")),
        faces = listOf(Face(-33f, -42f, 8.5f, 4.8f, Mouth.Flat)))
    private val blackPearl = Symbol(0xFF2A2233, "M-50 -50a50 50 0 1 0 100 0a50 50 0 1 0 -100 0Z",
        front = listOf(Part(0xFFFFFFFF, "M0 -46V-22M-12 -34H12", 7f), Part(0xFF5A4D68, "M-34 -68Q-26 -84 -10 -88", 5f)),
        faces = listOf(Face(0f, -58f, 15f, 5.4f, null, ink = 0xFFFFFFFF)))
    private val milkPearl = Symbol(0xFFEEF2FF, "M-50 -50a50 50 0 1 0 100 0a50 50 0 1 0 -100 0Z",
        front = listOf(Part(0xFF1C2438, "M0 -46V-22M-12 -34H12", 7f), Part(0xFFFFFFFF, "M-34 -68Q-26 -84 -10 -88", 5f)),
        faces = listOf(Face(0f, -58f, 15f, 5.4f)))
    /** A fish, swimming back. */
    val Back = Symbol(0xFF86B6F0, "M-52 -48C-38 -78 -4 -84 16 -66C22 -61 26 -57 30 -54L42 -72Q52 -78 52 -66V-32Q52 -20 42 -26L30 -44C26 -41 22 -37 16 -32C-4 -14 -38 -20 -52 -48Z",
        front = listOf(Part(0xFF5E93D6, "M10 -58Q20 -49 10 -40", 5f)),
        faces = listOf(Face(-22f, -54f, 10f, 5.4f, Mouth.Dot)))
    /** A squid: the ink and the nib. */
    val Edit = Symbol(0xFFF6B9A8, "M-5 -1C-14 -16 -24 -34 -24 -54C-24 -70 -14 -76 0 -76C14 -76 24 -70 24 -54C24 -34 14 -16 5 -1Q0 4 -5 -1Z",
        behind = listOf(Part(0xFFEE9C88, "M-15 -70V-90M-5 -72V-98M5 -72V-98M15 -70V-90", 7.5f)),
        front = listOf(Part(0xFF1C2438, "M-5 -1C-9 -8 -12 -13 -14 -18H14C12 -13 9 -8 5 -1Q0 4 -5 -1Z")),
        faces = listOf(Face(0f, -54f, 10f, 5.6f, Mouth.Flat)),
        turn = 42f)
    /** Two fried dough sticks, crossed. */
    val Close = Symbol(0xFFEDB15C, "M-44 -80Q-46 -94 -32 -92Q-26 -92 -22 -86L42 -24Q48 -8 34 -6Q26 -6 22 -12L-40 -74Z",
        behind = listOf(Part(0xFFD9933C, "M44 -80Q46 -94 32 -92Q26 -92 22 -86L-42 -24Q-48 -8 -34 -6Q-26 -6 -22 -12L40 -74Z")),
        faces = listOf(Face(0f, -52f, 9f, 5.6f, Mouth.Flat)))
    /** A bean sprout. */
    val Check = Symbol(0xFFFFD257, "M12 -86C12 -100 28 -104 38 -98C52 -92 54 -76 44 -68C34 -60 12 -66 12 -86Z",
        behind = listOf(Part(0xFFA9D98B, "M28 -78C18 -44 2 -26 -10 -14C-18 -24 -28 -34 -42 -40", 13f)),
        faces = listOf(Face(32f, -84f, 7.5f, 4.6f, Mouth.Flat)))
    /** A pyramid rice cake. */
    val Warning = Symbol(0xFFFFCF55, "M-9 -95Q0 -108 9 -95L48 -16Q54 0 38 0H-38Q-54 0 -48 -16Z",
        front = listOf(Part(0xFF7FBF6B, "M-51 -8Q-50 0 -38 0H38Q50 0 51 -8L45 -21Q0 -30 -45 -21Z"), Part(0xFF1C2438, "M0 -72V-54", 7f)),
        faces = listOf(Face(0f, -48f, 15f, 5.2f, Mouth.Round)))
    /** A blueberry with one eye. */
    val Info = Symbol(0xFF93A9EC, "M-48 -46a48 46 0 1 0 96 0a48 46 0 1 0 -96 0Z",
        front = listOf(Part(0xFF6F87D2, "M-20 -90L-10 -78L0 -90L10 -78L20 -90L16 -72H-16Z"), Part(0xFF1C2438, "M0 -44V-24", 8f), Part(0xFF1C2438, "M-6.500 -58a6.500 7 0 1 0 13 0a6.500 7 0 1 0 -13 0Z")))
    /** An ice cream. */
    val Mic = Symbol(0xFFF7A9C4, "M-31 -70C-31 -90 -16 -102 0 -102C16 -102 31 -90 31 -70C35 -66 33 -54 26 -54C20 -54 19 -49 12 -49C6 -49 5 -53 0 -53C-6 -53 -7 -48 -13 -48C-19 -48 -20 -54 -26 -54C-33 -54 -35 -66 -31 -70Z",
        behind = listOf(Part(0xFFEBB66B, "M-25 -58H25L5 -3Q0 4 -5 -3Z"), Part(0xFFCF9345, "M-15 -52L8 -22M15 -52L-8 -22M-4 -52L12 -32M4 -52L-12 -32", 3f)),
        faces = listOf(Face(0f, -76f, 11f, 5.2f, Mouth.Round)))
    /** Three fish balls on a stick. */
    val More = Symbol(0xFFF1C37A, "M-16 -84a16 15 0 1 0 32 0a16 15 0 1 0 -32 0ZM-16 -52a16 15 0 1 0 32 0a16 15 0 1 0 -32 0ZM-16 -20a16 15 0 1 0 32 0a16 15 0 1 0 -32 0Z",
        behind = listOf(Part(0xFFB98A52, "M0 -106V4", 5f)),
        faces = listOf(Face(0f, -85f, 6f, 4f), Face(0f, -53f, 6f, 4f), Face(0f, -21f, 6f, 4f)))
    /** A gecko. */
    val Shuffle = Symbol(0xFF8CCB7C, "M-52 -36C-52 -62 -34 -72 -14 -70C16 -68 32 -46 32 -22Q32 -12 22 -12H-24C-42 -12 -52 -22 -52 -36Z",
        behind = listOf(Part(0xFF6DB35C, "M-26 -14V-2M12 -14V-2", 10f), Part(0xFF8CCB7C, "M24 -24C48 -20 58 -42 44 -52C32 -58 26 -44 36 -40", 9f)),
        front = listOf(Part(0xFFFFB65A, "M-6 -70C10 -68 26 -54 30 -36L4 -12H-12Z"), Part(0xFFF7A9C4, "M14 -57C24 -48 32 -36 32 -22Q32 -12 22 -12H10Z")),
        faces = listOf(Face(-30f, -46f, 9.5f, 5.4f, Mouth.Flat)),
        cut = true)
    /** A duck's beak, open. */
    val Down = Symbol(0xFFFFA343, "M-42 -68Q0 -56 42 -68Q50 -66 42 -52Q18 -22 0 -22Q-18 -22 -42 -52Q-50 -66 -42 -68Z",
        front = listOf(Part(0xFFD9771E, "M-32 -56Q0 -40 32 -56", 5f)))
    /** A raw egg. */
    val Off = Symbol(0xFFF3D2A8, "M-38 -40C-38 -70 -20 -100 0 -100C20 -100 38 -70 38 -40C38 -14 22 0 0 0C-22 0 -38 -14 -38 -40Z",
        faces = listOf(Face(0f, -44f, 12f, 5.6f, Mouth.Flat)))
    /** The same egg, fried. */
    val On = Symbol(0xFFFFFFFF, "M-52 -44C-56 -66 -40 -72 -32 -84C-22 -98 -4 -90 8 -96C26 -102 40 -90 42 -74C46 -62 56 -56 52 -40C50 -24 38 -22 30 -12C20 2 4 -4 -8 -2C-24 2 -36 -4 -40 -18C-44 -28 -50 -32 -52 -44Z",
        front = listOf(Part(0xFFFFC23C, "M-28 -49a28 27 0 1 0 56 0a28 27 0 1 0 -56 0Z")),
        faces = listOf(Face(0f, -51f, 11f, 5.4f, Mouth.Flat)))
    /** A bean. */
    val Pick = Symbol(0xFF8CCB7C, "M-46 -58C-48 -86 -20 -96 0 -84C10 -78 18 -80 28 -78C52 -72 54 -40 40 -20C24 2 -14 2 -32 -18C-42 -30 -45 -44 -46 -58Z",
        faces = listOf(Face(2f, -50f, 16f, 6.6f, Mouth.Flat)))

    /** A tapioca pearl with a plus: black by day, milk white at night. */
    val Add get() = if (Night) milkPearl else blackPearl
}

fun symbolOf(tone: Tone): Symbol = when (tone) {
    Tone.Positive -> Symbols.Check
    Tone.Pending, Tone.Danger -> Symbols.Warning
    Tone.Neutral -> Symbols.Info
}

// ---------------- Eyes ----------------

/** The last place touched, on the screen. Eyes turn to it; nothing else on a face moves. */
object Glance {
    internal var at by mutableStateOf(Offset.Unspecified)

    /** Which way to look from [center], each way -1..1. */
    internal fun from(center: Offset): Offset {
        if (at == Offset.Unspecified) return Offset.Zero
        val dx = at.x - center.x; val dy = at.y - center.y
        val far = max(hypot(dx, dy), 120f)
        return Offset(dx / far, dy / far)
    }
}

/** Lets everything inside look at the finger. Belongs on something that fills the screen. */
@Composable
fun Modifier.watched(): Modifier {
    val calm = isCalm()
    LaunchedEffect(calm) { if (calm) Glance.at = Offset.Unspecified }
    return if (calm) this else pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { Glance.at = it.position } }
    }
}

/** Where a face is on the screen. Not state: a move redraws the place anyway. */
private class Spot { var center = Offset.Zero }
private fun Modifier.track(spot: Spot) = onGloballyPositioned { spot.center = it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f) }

private fun DrawScope.eyes(x: Float, y: Float, gap: Float, e: Float, mouth: Mouth?, ink: Color, awake: Boolean, look: Offset) {
    fun line(from: Float, to: Float, at: Float, pen: Float) = drawLine(ink, Offset(from, at), Offset(to, at), pen, StrokeCap.Round)
    for (side in -1..1 step 2) {
        val at = x + side * gap
        if (awake) drawOval(ink, Offset(at - e + look.x * e * 0.45f, y - e * 1.12f + look.y * e * 0.36f), Size(e * 2, e * 2.24f))
        else line(at - e * 1.35f, at + e * 1.35f, y, e * 0.95f)
    }
    val my = y + e * 2.5f
    when (mouth) {
        Mouth.Flat -> line(x - e * 1.15f, x + e * 1.15f, my, e * 0.85f)
        Mouth.Round -> drawOval(ink, Offset(x - e * 0.9f, my - e * 0.45f), Size(e * 1.8f, e * 2.1f))
        Mouth.Dot -> drawCircle(ink, e * 0.6f, Offset(x, my))
        else -> Unit
    }
}

private fun DrawScope.drawSymbol(s: Symbol, awake: Boolean, look: Offset, tint: Color?) {
    val k = size.minDimension / 120f
    withTransform({
        translate(size.width / 2, size.height * 110f / 120f)
        scale(k, k, Offset.Zero)
        if (s.turn != 0f) rotate(s.turn, Offset(0f, -50f))
    }) {
        s.back.forEach { drawPath(it.path, it.color, style = it.style) }
        drawPath(s.shape.path, tint ?: s.shape.color)
        if (s.cut) clipPath(s.shape.path) { s.top.forEach { drawPath(it.path, it.color, style = it.style) } }
        else s.top.forEach { drawPath(it.path, it.color, style = it.style) }
        s.faces.forEach { eyes(it.x, it.y, it.gap, it.eye, it.mouth, Color(it.ink), awake, look) }
    }
}

/** Decoration unless it has a [description]: the word next to it says the same. */
@Composable
fun SymbolIcon(symbol: Symbol, size: Dp, modifier: Modifier = Modifier, description: String? = null, awake: Boolean = true, tint: Color? = null) {
    val spot = remember { Spot() }
    Box(modifier.size(size).then(if (description == null) Modifier.clearAndSetSemantics {} else Modifier.semantics { contentDescription = description })
        .track(spot)
        // Only who can look is drawn again when the finger moves.
        .drawBehind { drawSymbol(symbol, awake, if (awake && symbol.faces.isNotEmpty()) Glance.from(spot.center) else Offset.Zero, tint) })
}

// ---------------- Controls that are somebody ----------------

/** Squashes under the finger, and springs up when it wakes. Only drawn that way: what can be touched stays where it is. */
@Composable
internal fun Modifier.squash(interaction: InteractionSource, awake: Boolean = true): Modifier {
    if (isCalm()) return this
    val pressed by interaction.collectIsPressedAsState()
    val down = animateFloatAsState(if (pressed) 1f else 0f, if (pressed) spring(0.8f, 2600f) else spring(0.32f, 620f), label = "squash")
    val wake = remember { Animatable(0f) }
    var was by remember { mutableStateOf(awake) }
    LaunchedEffect(awake) { if (awake && !was) { was = true; wake.snapTo(1f); wake.animateTo(0f, spring(0.3f, 420f)) } else { was = awake; wake.snapTo(0f) } }
    return drawWithContent {
        val s = down.value + wake.value
        scale(1f + s * 0.03f, 1f - s * 0.14f, Offset(size.width / 2, size.height)) { this@drawWithContent.drawContent() }
    }
}

/** The face at the end of a main button. */
@Composable
internal fun Modifier.buttonFace(ink: Color, awake: Boolean): Modifier {
    val spot = remember { Spot() }
    return track(spot).drawWithContent {
        drawContent()
        val center = Offset(size.width - 38.dp.toPx(), size.height / 2)
        val look = Glance.from(spot.center + Offset(size.width / 2 - 38.dp.toPx(), 0f))
        eyes(center.x, center.y - 2.dp.toPx(), 8.5f.dp.toPx(), 2.9f.dp.toPx(), Mouth.Flat, ink, awake, look)
    }
}

/** Off: a raw egg, asleep. On: fried, in a dark pan. The row around it is what is tapped. */
@Composable
fun EggSwitch(on: Boolean) {
    val at = animateFloatAsState(if (on) 1f else 0f, spring(0.62f, 620f), label = "egg")
    Box(Modifier.size(62.dp, 36.dp).clearAndSetSemantics {}.drawBehind {
        val p = at.value.coerceIn(0f, 1f); val line = 2.dp.toPx()
        drawRoundRect(lerp(Card, Pan, p), cornerRadius = CornerRadius(size.height / 2))
        drawRoundRect(Asleep, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(size.height / 2), Stroke(line), alpha = 1f - p)
    }) {
        val slide = 26.dp
        SymbolIcon(Symbols.Off, 30.dp, Modifier.align(Alignment.CenterStart).padding(start = 3.dp).graphicsLayer { translationX = at.value * slide.toPx(); alpha = (1f - at.value * 1.6f).coerceIn(0f, 1f) }, awake = false)
        SymbolIcon(Symbols.On, 38.dp, Modifier.align(Alignment.CenterEnd).graphicsLayer { translationX = (at.value - 1f) * slide.toPx(); alpha = (at.value * 1.6f - 0.6f).coerceIn(0f, 1f) })
    }
}

/** One of several: the chosen bean is green and awake. */
@Composable
fun Bean(chosen: Boolean) = SymbolIcon(Symbols.Pick, 32.dp, awake = chosen, tint = if (chosen) null else Asleep)

/** Any of several: a box with a sprout in it. */
@Composable
fun Tick(on: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(28.dp).drawBehind {
        val line = 2.dp.toPx()
        if (on) drawRoundRect(LeafSolid, cornerRadius = CornerRadius(8.dp.toPx()))
        drawRoundRect(if (on) LeafInk else Asleep, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(8.dp.toPx()), Stroke(line))
    }, contentAlignment = Alignment.Center) { if (on) SymbolIcon(Symbols.Check, 28.dp) }
}

/** "Vịt quay": a duck goes round while the app is busy. */
@Composable
fun Loading(modifier: Modifier = Modifier) {
    if (isCalm()) return CircularProgressIndicator(modifier)
    val turn = rememberInfiniteTransition(label = "duck").animateFloat(0f, 360f, infiniteRepeatable(tween(1150, easing = LinearEasing)), label = "duck")
    Box(modifier.semantics(mergeDescendants = true) { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) { Buddy(Duck, 72.dp, Modifier.graphicsLayer { rotationZ = turn.value }) }
}

/** Its place in [Forms]. */
internal const val Duck = 10

/** What the app has to say comes up like toast. */
@Composable
fun Toast(text: String) {
    val spot = remember { Spot() }
    Row(
        Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp, 30.dp, 22.dp, 22.dp)).track(spot).drawBehind {
            drawRect(Bread)
            repeat(3) { i -> val x = size.width - (24 + 16 * i).dp.toPx(); drawLine(BreadCut, Offset(x - 7.dp.toPx(), 23.dp.toPx()), Offset(x, 10.dp.toPx()), 6.dp.toPx(), StrokeCap.Round) }
            eyes(36.dp.toPx(), size.height / 2 - 2.dp.toPx(), 8.dp.toPx(), 2.9f.dp.toPx(), Mouth.Flat, Crust, awake = true, Glance.from(spot.center - Offset(size.width / 2 - 36.dp.toPx(), 0f)))
        }.heightIn(min = 56.dp).padding(start = 62.dp, end = 76.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start
    ) { Text(text, style = MaterialTheme.typography.titleSmall, color = Crust) }
}

// ---------------- The worm under the tabs ----------------

/** The two ends of the worm and how far its back is up, 0..1. */
internal class Crawl(val left: Float, val right: Float, val hunch: Float)

/** [t] of the way from one tab to another: first the tail comes up to the head, then the head goes and the tail follows. */
internal fun crawl(from: Crawl, to: Crawl, t: Float): Crawl {
    if (t >= 1f) return Crawl(to.left, to.right, 0f)
    fun ease(x: Float) = x.coerceIn(0f, 1f).let { if (it < 0.5f) 2 * it * it else 1 - 2 * (1 - it) * (1 - it) }
    fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p.coerceIn(0f, 1f)
    val up = ease(t / 0.38f); val go = ease((t - 0.38f) / 0.62f)
    val short = (from.right - from.left) * 0.62f * up
    val rightward = to.left > from.left
    val head = min(1f, go * 1.4f); val tail = max(0f, go * 1.5f - 0.5f)
    val left = if (rightward) mix(from.left + short, to.left, tail) else mix(from.left, to.left, head)
    val right = if (rightward) mix(from.right, to.right, head) else mix(from.right - short, to.right, tail)
    return Crawl(left, right, up * (1f - min(1f, go * 1.6f)))
}

private val WormGreen = Color(0xFF8CCB7C)
private val WormRing = Color(0xFF6DB35C)

/** Lies along the bottom edge. [path] is only reused. */
internal fun DrawScope.drawWorm(at: Crawl, headRight: Boolean, path: Path) {
    val pen = 8.dp.toPx(); val inset = 8.dp.toPx()
    val x0 = at.left + inset; val x1 = max(at.right - inset, x0); val y = size.height - pen / 2; val up = at.hunch * 17.dp.toPx(); val bend = (x1 - x0) * 0.22f
    path.rewind(); path.moveTo(x0, y); path.cubicTo(x0 + bend, y - up, x1 - bend, y - up, x1, y)
    drawPath(path, WormGreen, style = Stroke(pen, cap = StrokeCap.Round))
    drawPath(path, WormRing, style = Stroke(pen, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 8.dp.toPx()), 1.dp.toPx())))
    val head = Offset(if (headRight) x1 else x0, y - 3.dp.toPx())
    drawCircle(WormGreen, 7.5f.dp.toPx(), head)
    eyes(head.x, head.y - 1.5f.dp.toPx(), 2.7f.dp.toPx(), 1.3f.dp.toPx(), Mouth.Flat, FaceInk, awake = true, Offset.Zero)
}
