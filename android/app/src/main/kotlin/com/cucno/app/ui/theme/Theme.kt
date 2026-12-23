package com.cucno.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cucno.app.R

// Tokens from android/DESIGN.md. Screens never declare their own colors.

/** Follows the choice in Settings, or the phone. Snapshot state, so everything that reads a token, drawing included, updates when it flips. */
var Night by mutableStateOf(false)
    private set

private fun pick(day: Long, night: Long) = if (Night) Color(night) else Color(day)

/** The floor everybody stands on fades from [Table] to [TableLow]; white sheets with soft cards lie over it. */
val Table get() = pick(0xFFF6F9FD, 0xFF12182B)
val TableLow get() = pick(0xFFDCE7F5, 0xFF19213A)
val Card get() = pick(0xFFFFFFFF, 0xFF232C4B)
val Mist get() = pick(0xFFEEF3FA, 0xFF303B60)
val Hairline get() = pick(0xFFE2E9F3, 0xFF38446D)
val Outline get() = pick(0xFFB3C1D6, 0xFF5F6D96)
val Ink get() = pick(0xFF16233F, 0xFFEEF2FF)
val Muted get() = pick(0xFF4A5D80, 0xFFAAB6D6)

/** The one thing to do next, in ink. Quieter actions are blue text or sit on [Soft]. */
val Action get() = pick(0xFF16233F, 0xFFEEF2FF)
val OnAction get() = pick(0xFFFFFFFF, 0xFF141B33)
val Link get() = pick(0xFF2A56A8, 0xFFA9C4FF)
val Soft get() = pick(0xFFDFE9F8, 0xFF3E4B78)

// Ink = readable text; Wash = tinted background.
val LeafInk get() = pick(0xFF2F6B3A, 0xFFA5D9A0)
val LeafWash get() = pick(0xFFE1F2DF, 0xFF20402F)
/** Behind the pale sprout of a ticked box, day and night. */
val LeafSolid = Color(0xFF2F6B3A)
val ChiliInk get() = pick(0xFFA8352A, 0xFFFFA796)
val ChiliWash get() = pick(0xFFFCE6E1, 0xFF4A2730)
val SunInk get() = pick(0xFF6B4A06, 0xFFF5CF7C)
val SunWash get() = pick(0xFFFFF0CC, 0xFF433719)
val ChiliSolid get() = pick(0xFFB23A2E, 0xFFC2503F)

/** Faces are drawn on pastel bodies, which do not change at night. */
val FaceInk = Color(0xFF1C2438)

/** Switches, beans and boxes that are off: three to one against the sheet, so they can still be found. */
val Asleep get() = pick(0xFF8595B3, 0xFF7C8AB4)
/** A switch that is on: the pan under the egg. */
val Pan get() = pick(0xFF33405F, 0xFF0F1528)
/** Messages from the app are a loaf of bread, day and night. */
val Bread = Color(0xFFEBAF63)
val BreadCut = Color(0xFFFBDDA6)
val Crust = Color(0xFF2B1A05)
/** The seesaw that says whose turn it is, and the paper that lands on them. */
val Plank = Color(0xFFC58A55)
val PlankLeg = Color(0xFF9C6638)
val Paper = Color(0xFFFFFFFF)
val PaperLine = Color(0xFFB3C1D6)

/** Frames over a photo, whatever is in it. */
val FrameKnown = Color(0xFF9ED38A)
val FrameAsk = Color(0xFFF2BE4E)

// The monthly picture leaves the phone: the same by day and by night.
val PosterTop = Color(0xFFCFE2FA)
val PosterLow = Color(0xFF9EC4F3)
val PosterInk = Color(0xFF16233F)
val PosterQuiet = Color(0xFF34466B)

private fun colors() = lightColorScheme(
    primary = Action,
    onPrimary = OnAction,
    primaryContainer = Soft,
    onPrimaryContainer = Ink,
    secondary = Link,
    onSecondary = Card,
    secondaryContainer = Soft,
    onSecondaryContainer = Ink,
    tertiary = LeafInk,
    background = Table,
    onBackground = Ink,
    surface = Card,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Card,
    surfaceContainerLow = Card,
    surfaceContainer = Card,
    surfaceContainerHigh = Card,
    surfaceContainerHighest = Mist,
    inverseSurface = Action,
    inverseOnSurface = OnAction,
    outline = Muted,
    outlineVariant = Hairline,
    error = ChiliInk,
    onError = Card,
    errorContainer = ChiliWash,
    onErrorContainer = ChiliInk
)

/** Shaped by hand: no two corners are quite the same. */
val CardShape = RoundedCornerShape(26.dp, 21.dp, 27.dp, 20.dp)
val FieldShape = RoundedCornerShape(18.dp)
val ButtonShape = RoundedCornerShape(28.dp, 25.dp, 28.dp, 24.dp)
val ChipShape = RoundedCornerShape(12.dp)

private val AppShapes = Shapes(extraLarge = RoundedCornerShape(28.dp), large = CardShape, small = ChipShape, extraSmall = FieldShape)

@OptIn(ExperimentalTextApi::class)
private fun cut(weight: Int, stands: FontWeight, size: Float) = Font(R.font.bricolage, stands,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", size)))

/** One typeface with two cuts: [Big] is drawn for large sizes, [Plain] for reading. */
val Big = FontFamily(cut(740, FontWeight.Bold, 40f))
val Plain = FontFamily(cut(480, FontWeight.Normal, 15f), cut(640, FontWeight.SemiBold, 15f), cut(740, FontWeight.Bold, 15f))

private fun big(size: Int, line: Int, tight: Float) = TextStyle(fontFamily = Big, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight.Bold, letterSpacing = tight.em, lineBreak = LineBreak.Heading)

private fun plain(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Plain, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val AppTypography = Typography(
    displayLarge = big(46, 52, -0.035f),
    displayMedium = big(40, 46, -0.03f),
    displaySmall = big(28, 34, -0.025f),
    headlineLarge = big(26, 32, -0.02f),
    headlineMedium = big(28, 34, -0.02f),
    headlineSmall = big(23, 29, -0.018f),
    titleLarge = plain(19, 26, FontWeight.Bold),
    titleMedium = plain(17, 24, FontWeight.SemiBold),
    titleSmall = plain(15, 21, FontWeight.SemiBold),
    bodyLarge = plain(16, 24),
    bodyMedium = plain(15, 22),
    bodySmall = plain(14, 20),
    labelLarge = plain(16, 22, FontWeight.Bold),
    labelMedium = plain(14, 19, FontWeight.SemiBold),
    labelSmall = plain(13, 17, FontWeight.SemiBold)
)

/** Tabular figures so VND columns line up. Use on every money amount. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun CucNoTheme(night: Boolean, content: @Composable () -> Unit) {
    val scheme = remember(night) { Night = night; colors() }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
}
