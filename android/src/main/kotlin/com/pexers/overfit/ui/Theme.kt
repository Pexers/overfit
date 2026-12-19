package com.pexers.overfit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalOverfitDarkTheme = staticCompositionLocalOf { false }

/**
 * PostHog-inspired warm beige editorial palette paired with Deep Forest Pine, Warm Gold, and Slate Blue.
 * Zero orange — cleanly distinct visual identity matching web/styles.css token for token.
 */
val OverfitGoldLight = Color(0xFFB97A00)
val OverfitGoldSoftLight = Color(0xFFFAF0D4)
val OverfitGoldDark = Color(0xFFEBB338)
val OverfitGoldSoftDark = Color(0xFF332912)

val OverfitTodayBgLight = Color(0xFFECE9DA)
val OverfitTodayBorderLight = Color(0xFFC7BE99)
val OverfitTodayBgDark = Color(0xFF262A22)
val OverfitTodayBorderDark = Color(0xFF5A5336)

val OverfitArtBg = Color(0xFF151817)

val LightColors = lightColorScheme(
    primary = Color(0xFF1F5E48),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2F0EA),
    onPrimaryContainer = Color(0xFF123B2C),
    secondary = Color(0xFF2E5B88),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6EFF7),
    onSecondaryContainer = Color(0xFF1B3A59),
    background = Color(0xFFEFEFE8),
    onBackground = Color(0xFF181B18),
    surface = Color(0xFFEFEFE8),
    onSurface = Color(0xFF181B18),
    surfaceVariant = Color(0xFFE5E6DD),
    onSurfaceVariant = Color(0xFF565C55),
    surfaceContainer = Color(0xFFFAF9F4),
    surfaceContainerHigh = Color(0xFFF3F3EC),
    surfaceContainerHighest = Color(0xFFE5E6DD),
    outline = Color(0xFFB6B9AE),
    outlineVariant = Color(0xFFD2D3CA),
    error = Color(0xFFB8322E),
    errorContainer = Color(0xFFFCE9E8),
    onErrorContainer = Color(0xFF7A1D1B),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF4EB38B),
    onPrimary = Color(0xFF0A2118),
    primaryContainer = Color(0xFF163327),
    onPrimaryContainer = Color(0xFFC8EFE0),
    secondary = Color(0xFF6CA4DB),
    onSecondary = Color(0xFF0C1E30),
    secondaryContainer = Color(0xFF1A293A),
    onSecondaryContainer = Color(0xFFD2E6FA),
    background = Color(0xFF141614),
    onBackground = Color(0xFFEDEDEA),
    surface = Color(0xFF141614),
    onSurface = Color(0xFFEDEDEA),
    surfaceVariant = Color(0xFF252925),
    onSurfaceVariant = Color(0xFF9EA49D),
    surfaceContainer = Color(0xFF1C1F1C),
    surfaceContainerHigh = Color(0xFF242824),
    surfaceContainerHighest = Color(0xFF2A2F2A),
    outline = Color(0xFF494F49),
    outlineVariant = Color(0xFF333834),
    error = Color(0xFFF07B76),
    errorContainer = Color(0xFF3A1D1C),
    onErrorContainer = Color(0xFFFFD6D4),
)

fun parseHexColor(hex: String): Color {
    val clean = hex.removePrefix("#")
    val rgb = clean.toLongOrNull(16) ?: 0x7D837BL
    return Color((0xFF000000L or rgb).toInt())
}

private val Base = Typography()
private val OverfitTypography = Base.copy(
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
)

@Composable
fun OverfitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalOverfitDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = OverfitTypography,
            content = content,
        )
    }
}
