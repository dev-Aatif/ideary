package com.ideary.app.presentation.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

val LightColorScheme: ColorScheme = lightColorScheme(
    primary = BoneLightPrimary,
    onPrimary = BoneLightOnPrimary,
    primaryContainer = BoneLightSurfaceVariant,
    onPrimaryContainer = BoneLightPrimary,
    secondary = BoneLightSecondary,
    onSecondary = BoneLightOnSecondary,
    secondaryContainer = BoneLightSurface,
    onSecondaryContainer = BoneLightPrimary,
    tertiary = BoneLightTertiary,
    onTertiary = BoneLightOnTertiary,
    tertiaryContainer = BoneLightSurfaceVariant,
    onTertiaryContainer = BoneLightTertiary,
    background = BoneLightBackground,
    onBackground = BoneLightOnBackground,
    surface = BoneLightSurface,
    onSurface = BoneLightOnSurface,
    surfaceVariant = BoneLightSurfaceVariant,
    onSurfaceVariant = BoneLightOnSurfaceVariant,
    outline = BoneLightOutline,
    outlineVariant = BoneLightOutlineVariant
)

val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = CharcoalDarkPrimary,
    onPrimary = CharcoalDarkOnPrimary,
    primaryContainer = CharcoalDarkSurfaceVariant,
    onPrimaryContainer = CharcoalDarkPrimary,
    secondary = CharcoalDarkSecondary,
    onSecondary = CharcoalDarkOnSecondary,
    secondaryContainer = CharcoalDarkSurface,
    onSecondaryContainer = CharcoalDarkPrimary,
    tertiary = CharcoalDarkTertiary,
    onTertiary = CharcoalDarkOnTertiary,
    tertiaryContainer = CharcoalDarkSurfaceVariant,
    onTertiaryContainer = CharcoalDarkTertiary,
    background = CharcoalDarkBackground,
    onBackground = CharcoalDarkOnBackground,
    surface = CharcoalDarkSurface,
    onSurface = CharcoalDarkOnSurface,
    surfaceVariant = CharcoalDarkSurfaceVariant,
    onSurfaceVariant = CharcoalDarkOnSurfaceVariant,
    outline = CharcoalDarkOutline,
    outlineVariant = CharcoalDarkOutlineVariant
)

/**
 * IdearyTheme provides Material 3 theming with Material You dynamic wallpaper/accent color support.
 *
 * @param darkTheme Whether to render in dark mode. Defaults to system setting.
 * @param dynamicColor Whether to use dynamic Material You color on Android 12+ (SDK 31+).
 *                     Defaults to true to extract user wallpaper/mobile accent palette.
 * @param content The composable content tree to be styled.
 */
@Composable
fun IdearyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = remember(darkTheme, dynamicColor, context) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
