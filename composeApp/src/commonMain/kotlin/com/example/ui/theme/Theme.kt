package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DarkColorScheme = darkColorScheme(
    primary = SafetyEmeraldDark,
    onPrimary = Color(0xFF091729),
    primaryContainer = SafetyEmeraldContainerDark,
    onPrimaryContainer = OnSafetyEmeraldContainerDark,
    secondary = IndustrialAmberDark,
    onSecondary = Color(0xFF2B1F06),
    secondaryContainer = IndustrialAmberContainerDark,
    onSecondaryContainer = OnIndustrialAmberContainerDark,
    tertiary = DeepSlateDark,
    onTertiary = Color(0xFF0B1C29),
    tertiaryContainer = SlateContainerDark,
    onTertiaryContainer = OnSlateContainerDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = SafetyEmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = SafetyEmeraldContainer,
    onPrimaryContainer = OnSafetyEmeraldContainer,
    secondary = IndustrialAmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = IndustrialAmberContainer,
    onSecondaryContainer = OnIndustrialAmberContainer,
    tertiary = DeepSlateTertiary,
    onTertiary = Color.White,
    tertiaryContainer = SlateContainer,
    onTertiaryContainer = OnSlateContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun IzinKerjaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val typography = rememberAppTypography()
    val monoFontFamily = rememberJetBrainsMonoFamily()
    val monoStyle = remember(monoFontFamily) {
        TextStyle(
            fontFamily = monoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }

    CompositionLocalProvider(LocalMonoTextStyle provides monoStyle) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AppShapes,
            content = content,
        )
    }
}
