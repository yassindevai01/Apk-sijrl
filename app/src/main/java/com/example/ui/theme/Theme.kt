package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = NavyBlue,
    onPrimary = PureWhite,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = NavyBlue,
    secondary = DeepBlue,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFD8F3F7),
    onSecondaryContainer = DeepBlue,
    tertiary = TealAccent,
    onTertiary = PureWhite,
    tertiaryContainer = Color(0xFFD5FAFD),
    onTertiaryContainer = Color(0xFF004F52),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = AbsentRed,
    onError = PureWhite,
    errorContainer = AbsentRedContainerLight,
    onErrorContainer = AbsentRed
)

private val DarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = Color(0xFF061A3D),
    primaryContainer = Color(0xFF1A3882),
    onPrimaryContainer = Color(0xFFE0ECFF),
    secondary = TealAccent,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFF0D456E),
    onSecondaryContainer = Color(0xFFD0F4F8),
    tertiary = Color(0xFF4BE2EF),
    onTertiary = Color(0xFF00363A),
    tertiaryContainer = Color(0xFF065A5C),
    onTertiaryContainer = Color(0xFFD5FAFD),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF450909),
    errorContainer = AbsentRedContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

val BrandHeaderGradient = Brush.linearGradient(
    colors = listOf(NavyBlue, DeepBlue, TealAccent)
)

val BrandButtonGradient = Brush.horizontalGradient(
    colors = listOf(NavyBlue, DeepBlue)
)

val BrandCyanTealGradient = Brush.horizontalGradient(
    colors = listOf(DeepBlue, TealAccent)
)

@Composable
fun AttendanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isRtl: Boolean = true,
    textScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val baseDensity = LocalDensity.current
    val clampedScale = textScale.coerceIn(0.85f, 1.45f)
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * clampedScale).coerceIn(0.75f, 1.85f)
    )

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalDensity provides scaledDensity,
        LocalIsDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
