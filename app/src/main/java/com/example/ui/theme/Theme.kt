package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestInk,
    onPrimary = Color.White,
    primaryContainer = SageTint,
    onPrimaryContainer = ForestInkDeep,
    secondary = SageLeaf,
    onSecondary = Color.White,
    secondaryContainer = SandContainer,
    onSecondaryContainer = ForestInk,
    tertiary = TerracottaAccent,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaSoft,
    onTertiaryContainer = Color(0xFF4A2513),
    background = AlabasterBg,
    onBackground = CharcoalText,
    surface = AlabasterBg,
    onSurface = CharcoalText,
    surfaceVariant = SandContainer,
    onSurfaceVariant = StoneMuted,
    surfaceContainerLowest = PaperCard,
    surfaceContainerLow = Color(0xFFFBF9F5),
    surfaceContainer = Color(0xFFF3EFE8),
    surfaceContainerHigh = SandContainer,
    surfaceContainerHighest = Color(0xFFE7E0D5),
    outline = SandBorder,
    outlineVariant = Color(0xFFE8E2D8),
    error = CalmErrorLight,
    onError = Color.White,
    errorContainer = Color(0xFFFBEAE9),
    onErrorContainer = Color(0xFF6B1D19)
)

private val DarkColorScheme = darkColorScheme(
    primary = LuminousSage,
    onPrimary = ForestInkDeep,
    primaryContainer = SageSoftDark,
    onPrimaryContainer = Color(0xFFD5EBE0),
    secondary = Color(0xFFA0C2B0),
    onSecondary = Color(0xFF13261E),
    secondaryContainer = MossElevated,
    onSecondaryContainer = LinenText,
    tertiary = WarmAmberClay,
    onTertiary = Color(0xFF3E1F10),
    tertiaryContainer = TerracottaDarkSoft,
    onTertiaryContainer = Color(0xFFF5D8C7),
    background = PineObsidianBg,
    onBackground = LinenText,
    surface = PineObsidianBg,
    onSurface = LinenText,
    surfaceVariant = MossElevated,
    onSurfaceVariant = PebbleMuted,
    surfaceContainerLowest = Color(0xFF0D1310),
    surfaceContainerLow = MossSurface,
    surfaceContainer = Color(0xFF1C2722),
    surfaceContainerHigh = MossElevated,
    surfaceContainerHighest = Color(0xFF28362F),
    outline = MossBorder,
    outlineVariant = Color(0xFF24322B),
    error = CalmErrorDark,
    onError = Color(0xFF470E0B),
    errorContainer = Color(0xFF5C1E1B),
    onErrorContainer = Color(0xFFFFDAD7)
)

val ZenovaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZenovaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = ZenovaShapes,
        content = content
    )
}
