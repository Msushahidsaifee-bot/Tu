package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.DarkThemeMode

private val WebForgeDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = TextPrimaryDark,
    secondary = CyanSecondary,
    onSecondary = CyanOnSecondary,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = AmberTertiary,
    onTertiary = AmberOnTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = TextPrimaryDark,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = SlateSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateContainer,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = SlateElevated,
    outline = OutlineDark,
    error = CoralError,
    errorContainer = CoralErrorContainer,
    onErrorContainer = TextPrimaryDark
)

private val WebForgeLightColorScheme = lightColorScheme(
    primary = EmeraldLightPrimary,
    onPrimary = EmeraldLightOnPrimary,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = TextPrimaryLight,
    secondary = CyanLightSecondary,
    onSecondary = CyanLightOnSecondary,
    secondaryContainer = CyanLightContainer,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = AmberLightTertiary,
    onTertiary = AmberLightOnTertiary,
    tertiaryContainer = AmberLightContainer,
    onTertiaryContainer = TextPrimaryLight,
    background = IvoryBg,
    onBackground = TextPrimaryLight,
    surface = WhiteSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = MistContainer,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerHigh = MistElevated,
    outline = OutlineLight,
    error = CoralLightError,
    errorContainer = CoralLightErrorContainer,
    onErrorContainer = TextPrimaryLight
)

val LocalIsDarkTheme = staticCompositionLocalOf { true }

@Composable
fun WebForgeTheme(
    darkThemeMode: DarkThemeMode = DarkThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (darkThemeMode) {
        DarkThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        DarkThemeMode.DARK -> true
        DarkThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) WebForgeDarkColorScheme else WebForgeLightColorScheme

    CompositionLocalProvider(LocalIsDarkTheme provides isDark) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
