package com.debtflow.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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

/** The white sheet laid over the table, and every surface on it. */
val Porcelain = Color(0xFFFFFFFF)
val Mist = Color(0xFFF0F3FF)
val Hairline = Color(0xFFDFE5F8)
val Outline = Color(0xFFB9C3E6)
val Ink = Color(0xFF141B45)
val Muted = Color(0xFF596088)

/** Porcelain blue: the tray, the painted rims and every action. */
val Cobalt = Color(0xFF2438C9)
val CobaltLight = Color(0xFF3D53EA)
val CobaltDeep = Color(0xFF1A29A0)
val CobaltInk = Color(0xFF2030B4)
val CobaltWash = Color(0xFFE2E8FF)

// Solid = shapes; Ink = readable text; Wash = tinted background.
val Leaf = Color(0xFF7ED957)
val LeafInk = Color(0xFF1B6A2B)
val LeafWash = Color(0xFFDDF4D6)
val ChiliInk = Color(0xFFB4241A)
val ChiliWash = Color(0xFFFFE2DC)
val Sun = Color(0xFFFFC42E)
val SunInk = Color(0xFF754800)
val SunWash = Color(0xFFFFF0C4)

/** Each order gets its own table. Ink text reaches 7:1 or more on all of them. */
private val Tables = listOf(
    Color(0xFFFFA9C4), Color(0xFF9ADFC4), Color(0xFFFFB780), Color(0xFF9FCEFF), Color(0xFFCFC0FF), Color(0xFFFFDF7A)
)

/** By age, so two orders in a row never share a table. */
fun tableColor(age: Int): Color = Tables[age.coerceAtLeast(0) % Tables.size]

/** Table color of the order on screen. */
val LocalTable = compositionLocalOf { Tables[0] }

private val Colors = lightColorScheme(
    primary = Cobalt,
    onPrimary = Porcelain,
    primaryContainer = CobaltWash,
    onPrimaryContainer = CobaltInk,
    secondary = Ink,
    onSecondary = Porcelain,
    secondaryContainer = CobaltWash,
    onSecondaryContainer = CobaltInk,
    tertiary = Leaf,
    background = Porcelain,
    onBackground = Ink,
    surface = Porcelain,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Porcelain,
    surfaceContainerLow = Porcelain,
    surfaceContainer = Porcelain,
    surfaceContainerHigh = Porcelain,
    surfaceContainerHighest = Mist,
    inverseSurface = Ink,
    inverseOnSurface = Porcelain,
    outline = Muted,
    outlineVariant = Hairline,
    error = ChiliInk,
    errorContainer = ChiliWash,
    onErrorContainer = ChiliInk
)

val SheetRadius = 36.dp
val CardShape = RoundedCornerShape(26.dp)
val FieldShape = RoundedCornerShape(16.dp)

private val AppShapes = Shapes(extraLarge = RoundedCornerShape(32.dp), large = RoundedCornerShape(22.dp), small = RoundedCornerShape(50))

/** Phudu, drawn after Vietnamese shop signs. It only has capitals: titles, names of places and money, never sentences. */
@OptIn(ExperimentalTextApi::class)
val Signboard = FontFamily(Font(R.font.phudu, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))))

private val Plain = FontFamily(
    Font(R.font.bevietnampro_regular, FontWeight.Normal), Font(R.font.bevietnampro_semibold, FontWeight.SemiBold),
    Font(R.font.bevietnampro_bold, FontWeight.Bold)
)

private fun sign(size: Int, line: Int) =
    TextStyle(fontFamily = Signboard, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight.ExtraBold, lineBreak = LineBreak.Heading)

private fun plain(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Plain, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val AppTypography = Typography(
    displayLarge = sign(64, 70),
    displayMedium = sign(48, 56),
    displaySmall = sign(40, 48),
    headlineMedium = sign(38, 44),
    headlineSmall = sign(26, 32),
    titleLarge = sign(23, 29),
    titleMedium = plain(17, 24, FontWeight.Bold),
    titleSmall = plain(15, 21, FontWeight.Bold),
    bodyLarge = plain(16, 24),
    bodyMedium = plain(15, 22),
    bodySmall = plain(13, 19),
    labelLarge = plain(16, 22, FontWeight.Bold),
    labelMedium = plain(14, 19, FontWeight.SemiBold),
    labelSmall = plain(12, 16, FontWeight.SemiBold)
)

/** Tabular figures so VND columns line up. Use on every money amount. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun DebtFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, shapes = AppShapes, content = content)
}
