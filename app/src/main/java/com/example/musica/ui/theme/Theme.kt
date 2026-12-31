package com.example.musica.ui.theme

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC6F24E),
    onPrimary = Color(0xFF101114),
    primaryContainer = Color(0xFF384A0B),
    onPrimaryContainer = Color(0xFFE2FF9A),
    secondary = Color(0xFFC3CBAE),
    onSecondary = Color(0xFF2C3320),
    secondaryContainer = Color(0xFF3A4427),
    onSecondaryContainer = Color(0xFFE0E8C9),
    background = Color(0xFF101114),
    onBackground = Color(0xFFF4F4F6),
    surface = Color(0xFF101114),
    onSurface = Color(0xFFF4F4F6),
    surfaceVariant = Color(0xFF2A2D34),
    onSurfaceVariant = Color(0xFFB4B6BD),
    surfaceContainerLowest = Color(0xFF0B0C0E),
    surfaceContainerLow = Color(0xFF17181C),
    surfaceContainer = Color(0xFF1B1D22),
    surfaceContainerHigh = Color(0xFF24262C),
    surfaceContainerHighest = Color(0xFF2E3037),
    outline = Color(0xFF8B8E97),
    outlineVariant = Color(0xFF3A3D45)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4A6400),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5F57A),
    onPrimaryContainer = Color(0xFF141F00),
    secondary = Color(0xFF586244),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE8C0),
    onSecondaryContainer = Color(0xFF161E07),
    background = Color(0xFFFAFAF5),
    onBackground = Color(0xFF1A1C16),
    surface = Color(0xFFFAFAF5),
    onSurface = Color(0xFF1A1C16),
    surfaceVariant = Color(0xFFE4E6D9),
    onSurfaceVariant = Color(0xFF45483C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F5EC),
    surfaceContainer = Color(0xFFEEF0E6),
    surfaceContainerHigh = Color(0xFFE9EBE0),
    surfaceContainerHighest = Color(0xFFE3E5DA),
    outline = Color(0xFF76796B),
    outlineVariant = Color(0xFFC6C8B8)
)

@Composable
fun FlypiTheme(dark: Boolean, content: @Composable () -> Unit) {
    val base = Typography()
    val typography = base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp)
    )
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = typography,
        shapes = shapes,
        content = content
    )
}
