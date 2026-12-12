package com.myworld.planet.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MyWorldColors = lightColorScheme(
    primary = PlanetBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEFE3),
    onPrimaryContainer = Color(0xFF0E4A35),
    secondary = NebulaPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E2FA),
    onSecondaryContainer = Color(0xFF3F2F86),
    tertiary = AuroraTeal,
    onTertiary = Color.White,
    background = SpaceBackground,
    onBackground = TextPrimary,
    surface = SpaceSurface,
    onSurface = TextPrimary,
    surfaceVariant = SpaceSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Color(0xFFF8F3E8),
    surfaceContainerHigh = SpaceSurfaceHigh,
    surfaceContainerHighest = Color(0xFFEBE3D3),
    outline = SpaceBorder,
    outlineVariant = Color(0xFFE6DECE),
    error = DangerRed,
    onError = Color.White,
)

private val MyWorldShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MyWorldTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MyWorldColors,
        typography = MyWorldTypography,
        shapes = MyWorldShapes,
        content = content,
    )
}
