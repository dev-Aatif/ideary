package com.ideary.app.core.model

/**
 * Supported display themes for Ideary.
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * Immutable domain representation of user preferences.
 *
 * @property themeMode The active theme mode (SYSTEM, LIGHT, or DARK).
 * @property showCharacterCount Whether to display the live character counter in the input bar.
 * @property dynamicColor Whether to use Material You dynamic colors extracted from user wallpaper (Android 12+).
 * @property autoCheckUpdates Whether to automatically check GitHub Releases on launch (max once per 24h).
 * @property lastUpdateCheckMillis Epoch millis of the last successful update check.
 */
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showCharacterCount: Boolean = true,
    val dynamicColor: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMillis: Long = 0L
)
