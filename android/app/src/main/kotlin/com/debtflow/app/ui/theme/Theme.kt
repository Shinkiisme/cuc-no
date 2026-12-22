package com.debtflow.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.debtflow.app.R

// Tokens from android/DESIGN.md. Screens never declare their own colors.

val Canvas = Color(0xFFF5F3EE)
val CardSurface = Color(0xFFFFFFFF)
val Well = Color(0xFFECE9E1)
val Hairline = Color(0xFFE4E0D6)
val Ink = Color(0xFF17152B)
val Muted = Color(0xFF625F70)

/** Actions only, never data. */
val Iris = Color(0xFF5B4BFF)
val IrisInk = Color(0xFF4A3AE8)
val IrisWash = Color(0xFFECEAFF)

// Solid = bars and shapes; Ink = readable text; Wash = tinted background.
val Mint = Color(0xFF0FA968)
val MintInk = Color(0xFF0A6E45)
val MintWash = Color(0xFFDDF5EA)
val CoralInk = Color(0xFFB3301F)
val CoralWash = Color(0xFFFDE6E1)
val Sun = Color(0xFFFFBE2E)
val SunInk = Color(0xFF7A4F00)
val SunWash = Color(0xFFFFF0CC)

// On the ink hero card only.
val HeroText = Color(0xFFFFFFFF)
val HeroSecondary = Color(0xFFB9B6CC)
val MintGlow = Color(0xFF4BE3A4)
val CoralGlow = Color(0xFFFF8B7A)

/** One flat hue per person, in the order they were added. */
val MemberHues = listOf(
    Sun, Color(0xFF36B5F2), Color(0xFFFF86B3), Color(0xFFB5DD3C), Color(0xFFFF9B6A), Color(0xFF5FD3BC), Color(0xFFC3A6FF)
)

private val Colors = lightColorScheme(
    primary = Iris,
    onPrimary = CardSurface,
    primaryContainer = IrisWash,
    onPrimaryContainer = IrisInk,
    secondary = Ink,
    onSecondary = CardSurface,
    secondaryContainer = IrisWash,
    onSecondaryContainer = IrisInk,
    tertiary = Mint,
    background = Canvas,
    onBackground = Ink,
    surface = CardSurface,
    onSurface = Ink,
    surfaceVariant = Well,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = CardSurface,
    surfaceContainerLow = Canvas,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = CardSurface,
    surfaceContainerHighest = Well,
    inverseSurface = Ink,
    inverseOnSurface = CardSurface,
    outline = Muted,
    outlineVariant = Hairline,
    error = CoralInk,
    errorContainer = CoralWash,
    onErrorContainer = CoralInk
)

val HeroShape = RoundedCornerShape(34.dp)
val CardShape = RoundedCornerShape(28.dp)
val FieldShape = RoundedCornerShape(16.dp)

private val AppShapes = Shapes(extraLarge = CardShape, large = RoundedCornerShape(24.dp), small = RoundedCornerShape(50))

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: FontWeight) =
    Font(R.font.nunito, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Numbers, headings and buttons. Descriptive text stays in the system font. */
val Rounded = FontFamily(nunito(FontWeight.SemiBold), nunito(FontWeight.Bold), nunito(FontWeight.ExtraBold))

private fun rounded(size: Int, line: Int, weight: FontWeight = FontWeight.ExtraBold, tracking: Double = 0.0) =
    TextStyle(fontFamily = Rounded, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.em)

private fun plain(size: Int, line: Int) = TextStyle(fontFamily = FontFamily.Default, fontSize = size.sp, lineHeight = line.sp)

private val AppTypography = Typography(
    displayMedium = rounded(48, 54, tracking = -0.02),
    displaySmall = rounded(40, 46, tracking = -0.02),
    headlineMedium = rounded(32, 38, tracking = -0.015),
    headlineSmall = rounded(24, 30, tracking = -0.01),
    titleLarge = rounded(20, 26),
    titleMedium = rounded(17, 23, FontWeight.Bold),
    titleSmall = rounded(16, 22, FontWeight.Bold),
    bodyLarge = plain(16, 23),
    bodyMedium = plain(15, 21),
    bodySmall = plain(14, 19),
    labelLarge = rounded(17, 22, FontWeight.Bold),
    labelMedium = rounded(14, 18, FontWeight.Bold),
    labelSmall = rounded(12, 16, FontWeight.Bold)
)

/** Tabular figures so VND columns line up. Use on every money amount. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun DebtFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, shapes = AppShapes, content = content)
}
