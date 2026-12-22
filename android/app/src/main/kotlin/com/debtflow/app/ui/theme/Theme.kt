package com.debtflow.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.unit.sp
import com.debtflow.app.R

// Tokens from android/DESIGN.md. Screens never declare their own colors.

/** Follows the phone. Snapshot state, so everything that reads a token, drawing included, updates when it flips. */
var Night by mutableStateOf(false)
    private set

private fun pick(day: Long, night: Long) = if (Night) Color(night) else Color(day)

/** The table everything stands on, and the white surfaces laid on it. */
val Table get() = pick(0xFFF1F4F3, 0xFF10151F)
val Card get() = pick(0xFFFFFFFF, 0xFF1A2130)
val Mist get() = pick(0xFFE5EAEC, 0xFF273042)
val Hairline get() = pick(0xFFDFE5E8, 0xFF2B3548)
val Outline get() = pick(0xFFB9C3CC, 0xFF56637A)
val Ink get() = pick(0xFF1B2438, 0xFFE9EEF5)
val Muted get() = pick(0xFF586174, 0xFFA4AFC1)

/** The blue painted under the glaze: actions and the main amount. */
val Glaze get() = pick(0xFF21418F, 0xFF4468C2)
val GlazeInk get() = pick(0xFF21418F, 0xFFADC2F5)
val GlazeWash get() = pick(0xFFE2E9F5, 0xFF202D4B)
val OnGlaze = Color.White

// Ink = readable text; Wash = tinted background.
val LeafInk get() = pick(0xFF39652F, 0xFFA5CF92)
val LeafWash get() = pick(0xFFE3EEDC, 0xFF1F3324)
val ChiliInk get() = pick(0xFFA13823, 0xFFF3A18B)
val ChiliWash get() = pick(0xFFF9E5DE, 0xFF43241D)
val SunInk get() = pick(0xFF6E4A0C, 0xFFEDC67B)
val SunWash get() = pick(0xFFF8EDD4, 0xFF3A2E17)
val ChiliSolid get() = pick(0xFFA13823, 0xFFB64A33)

/** Porcelain stays white at night, so what is written on it never changes. */
val PaintInk = Color(0xFF1B2438)
val PaintMuted = Color(0xFF586174)
val PaintBrick = Color(0xFFA13823)
val PaintLeaf = Color(0xFF39652F)
val PaintBlue = Color(0xFF21418F)

/** Frames over a photo, whatever is in it. */
val FrameKnown = Color(0xFF9ED38A)
val FrameAsk = Color(0xFFF2BE4E)

/** Which painted tray the order on screen has. */
val LocalTray = compositionLocalOf { 0 }

private fun colors() = lightColorScheme(
    primary = Glaze,
    onPrimary = OnGlaze,
    primaryContainer = GlazeWash,
    onPrimaryContainer = GlazeInk,
    secondary = GlazeInk,
    onSecondary = Card,
    secondaryContainer = GlazeWash,
    onSecondaryContainer = GlazeInk,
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
    inverseSurface = if (Night) Color(0xFFE9EEF5) else PaintInk,
    inverseOnSurface = if (Night) PaintInk else Color.White,
    outline = Muted,
    outlineVariant = Hairline,
    error = ChiliInk,
    onError = Card,
    errorContainer = ChiliWash,
    onErrorContainer = ChiliInk
)

val CardShape = RoundedCornerShape(22.dp)
val FieldShape = RoundedCornerShape(14.dp)
val ButtonShape = RoundedCornerShape(15.dp)
val ChipShape = RoundedCornerShape(10.dp)

private val AppShapes = Shapes(extraLarge = RoundedCornerShape(28.dp), large = CardShape, small = ChipShape, extraSmall = FieldShape)

/** Phudu, drawn after Vietnamese shop signs. It only has capitals: an order's name and money, nothing else. */
@OptIn(ExperimentalTextApi::class)
val Signboard = FontFamily(Font(R.font.phudu, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(660))))

val Plain = FontFamily(
    Font(R.font.bevietnampro_regular, FontWeight.Normal), Font(R.font.bevietnampro_semibold, FontWeight.SemiBold),
    Font(R.font.bevietnampro_bold, FontWeight.Bold)
)

private fun sign(size: Int, line: Int) =
    TextStyle(fontFamily = Signboard, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight.Bold, lineBreak = LineBreak.Heading)

private fun plain(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Plain, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val AppTypography = Typography(
    // Signboard: money and order names.
    displayLarge = sign(54, 60),
    displayMedium = sign(48, 54),
    displaySmall = sign(32, 38),
    headlineLarge = sign(26, 32),
    // Plain: everything that is read.
    headlineMedium = plain(27, 34, FontWeight.Bold),
    headlineSmall = plain(21, 28, FontWeight.Bold),
    titleLarge = plain(18, 25, FontWeight.Bold),
    titleMedium = plain(17, 24, FontWeight.SemiBold),
    titleSmall = plain(15, 21, FontWeight.SemiBold),
    bodyLarge = plain(16, 24),
    bodyMedium = plain(15, 22),
    bodySmall = plain(13, 19),
    labelLarge = plain(15, 21, FontWeight.SemiBold),
    labelMedium = plain(13, 18, FontWeight.SemiBold),
    labelSmall = plain(12, 16, FontWeight.SemiBold)
)

/** Tabular figures so VND columns line up. Use on every money amount. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun DebtFlowTheme(content: @Composable () -> Unit) {
    val night = isSystemInDarkTheme()
    val scheme = remember(night) { Night = night; colors() }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
}
