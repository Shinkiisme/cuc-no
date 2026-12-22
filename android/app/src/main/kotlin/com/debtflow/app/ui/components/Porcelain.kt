package com.debtflow.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.debtflow.app.R
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.theme.Night
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The pictures come from android/art/draw.py. They are turned into bitmaps once and shared by every bowl on screen.

/** Lets a screen hand a bowl over to the next screen; outside navigation it does nothing. */
val LocalBowlMotion = compositionLocalOf<@Composable (String) -> Modifier> { { Modifier } }

/** Everyone keeps one dish on every screen, in the order they were added. */
val Dishes = listOf(R.drawable.dish_curry, R.drawable.dish_sour, R.drawable.dish_greens, R.drawable.dish_braise, R.drawable.dish_noodles, R.drawable.dish_beans)

/** Pixels, not entries: about one screen of large pictures plus every small bowl. */
private val pictures = object : LruCache<Pair<Int, Int>, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: Pair<Int, Int>, value: ImageBitmap) = value.width * value.height * 4
}

private fun picture(context: Context, @DrawableRes id: Int, px: Int): ImageBitmap = pictures.get(id to px) ?: run {
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    checkNotNull(context.getDrawable(id)).apply { setBounds(0, 0, px, px) }.draw(Canvas(bitmap))
    bitmap.asImageBitmap().also { pictures.put(id to px, it) }
}

@Composable
fun rememberPicture(@DrawableRes id: Int, size: Dp): ImageBitmap {
    val context = LocalContext.current
    // A few fixed sizes, so bowls that differ by some pixels share one picture.
    val step = when { size <= 60.dp -> 60.dp; size <= 100.dp -> 100.dp; size <= 200.dp -> 200.dp; else -> size }
    val px = with(LocalDensity.current) { step.roundToPx() }.coerceAtLeast(1)
    return remember(id, px) { picture(context, id, px) }
}

/** White porcelain under a night lamp is a little dimmer. */
private val lamp = ColorFilter.tint(Color(0xFFD5DCE6), BlendMode.Modulate)

fun DrawScope.drawPicture(image: ImageBitmap, center: Offset, side: Float) {
    val s = side.roundToInt()
    if (s > 0) drawImage(image, dstOffset = IntOffset((center.x - side / 2).roundToInt(), (center.y - side / 2).roundToInt()), dstSize = IntSize(s, s),
        colorFilter = if (Night) lamp else null, filterQuality = FilterQuality.Low)
}

/** A picture on its own. Decoration: the text next to it says what it is. */
@Composable
fun Picture(@DrawableRes id: Int, size: Dp, modifier: Modifier = Modifier) {
    val image = rememberPicture(id, size)
    Box(modifier.size(size).clearAndSetSemantics {}.drawBehind { drawPicture(image, center, this.size.minDimension) })
}

/** The person's own dish; null when the name belongs to nobody we know. */
@Composable
fun memberDish(id: String?, name: String?): Int? {
    val people = LocalPeople.current
    val index = people.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: people.indexOfFirst { MainUiFormatting.nameMatches(it, name) }
    return if (index < 0) null else index % Dishes.size
}

fun Modifier.dropShadow(reach: Float, fall: Float, strength: Float) = drawWithCache {
    val r = size.minDimension / 2 * reach
    val at = Offset(size.width / 2, size.height / 2 + r * fall)
    val dark = if (Night) Color(0xFF000000) else Color(0xFF1B2A4A)
    val shade = Brush.radialGradient(0.72f to dark.copy(alpha = strength), 0.86f to dark.copy(alpha = strength * 0.42f), 0.97f to Color.Transparent, center = at, radius = r * 1.13f)
    // A square: the shade has faded out before its corners, and a circle would leave a hair of an edge.
    onDrawBehind { drawRect(shade, at - Offset(r * 1.13f, r * 1.13f), Size(r * 2.26f, r * 2.26f)) }
}

/** A bowl from above. [level] is the share still owed: the food shrinks as it is paid and an empty bowl shows its painted lotus. */
@Composable
fun Bowl(dish: Int?, size: Dp, modifier: Modifier = Modifier, level: () -> Float = { 1f }) {
    val bowl = rememberPicture(R.drawable.bowl, size)
    val food = dish?.let { rememberPicture(Dishes[it], size * 0.76f) }
    Box(modifier.size(size).clearAndSetSemantics {}.dropShadow(0.94f, 0.11f, 0.34f).drawBehind {
        drawPicture(bowl, center, this.size.minDimension)
        val left = level().coerceIn(0f, 1f)
        // Down to a small serving, never a dot: the last few đồng must still be seen.
        if (food != null && left > 0.001f) drawPicture(food, center, this.size.minDimension * 0.765f * (0.42f + 0.58f * sqrt(left)))
    })
}

@Composable
fun PersonBowl(name: String?, id: String? = null, size: Dp = 48.dp, modifier: Modifier = Modifier, level: () -> Float = { 1f }) {
    Bowl(memberDish(id, name), size, modifier, level)
}

/** Whoever sent the money: their bowl when we know them, a saucer of coins when we do not. */
@Composable
fun SenderPicture(name: String?, size: Dp = 48.dp) {
    val dish = memberDish(null, name)
    if (dish != null) Bowl(dish, size) else Picture(R.drawable.money, size, Modifier.dropShadow(0.94f, 0.11f, 0.34f))
}

/** Food settles to its new level instead of jumping. */
@Composable
fun rememberLevel(level: Float): () -> Float {
    val shown = remember { Animatable(level) }
    LaunchedEffect(level) { shown.animateTo(level, spring(0.9f, Spring.StiffnessVeryLow)) }
    return { shown.value }
}
