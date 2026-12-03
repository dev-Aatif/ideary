package com.ideary.app.core.data.repository

import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for managing user preferences and customization settings.
 */
interface PreferencesRepository {

    /**
     * Observes the current user preferences as a continuous reactive flow.
     */
    fun observePreferences(): Flow<UserPreferences>

    /**
     * Sets the active theme mode.
     */
    suspend fun setThemeMode(mode: ThemeMode)

    /**
     * Sets whether to display the character counter.
     */
    suspend fun setShowCharacterCount(show: Boolean)

    /**
     * Sets whether to use Material You dynamic colors extracted from wallpaper (Android 12+).
     */
    suspend fun setDynamicColor(enabled: Boolean)

    /**
     * Sets whether automatic launch update checks are enabled.
     */
    suspend fun setAutoCheckUpdates(enabled: Boolean) {}

    /**
     * Records the epoch millisecond timestamp of the last successful update check.
     */
    suspend fun setLastUpdateCheckMillis(timestampMillis: Long) {}
}
