package com.debtflow.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val DeepTeal = Color(0xFF0F3036)
val HeroText = Color(0xFFF5FAF6)
val HeroSecondary = Color(0xFFDEFAF0)
val Emerald = Color(0xFF006954)
val Mint = Color(0xFFDBF1E8)
val Canvas = Color(0xFFF5FAF6)
val CardSurface = Color(0xFFFFFFFF)
val Outline = Color(0xFFCBD7D5)
val Ink = Color(0xFF112D34)
val Muted = Color(0xFF435C5D)
val Amber = Color(0xFF885311)
val AmberContainer = Color(0xFFFFF2D7)
val Terracotta = Color(0xFFB42318)
val TerracottaContainer = Color(0xFFFEE4E2)

private val Colors = lightColorScheme(
    primary = Emerald,
    onPrimary = HeroText,
    primaryContainer = Mint,
    onPrimaryContainer = Ink,
    secondary = Amber,
    onSecondary = CardSurface,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = Amber,
    tertiary = DeepTeal,
    background = Canvas,
    onBackground = Ink,
    surface = CardSurface,
    onSurface = Ink,
    surfaceVariant = Canvas,
    onSurfaceVariant = Muted,
    surfaceContainer = CardSurface,
    surfaceContainerLow = Canvas,
    surfaceContainerHigh = Canvas,
    outline = Outline,
    outlineVariant = Outline,
    error = Terracotta,
    errorContainer = TerracottaContainer,
    onErrorContainer = Terracotta
)

private val Base = Typography()

private val AppTypography = Base.copy(
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold)
)

/** Tabular figures so VND columns line up. Use on every money amount. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

val MoneyLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp)

@Composable
fun DebtFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, content = content)
}
