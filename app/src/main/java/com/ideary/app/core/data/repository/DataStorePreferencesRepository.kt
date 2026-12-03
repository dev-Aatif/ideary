package com.ideary.app.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UserPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.idearyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ideary_user_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * Implementation of [PreferencesRepository] backed by AndroidX DataStore Preferences.
 */
class DataStorePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PreferencesRepository {

    object PreferencesKeys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHOW_CHARACTER_COUNT = booleanPreferencesKey("show_character_count")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK_MILLIS = longPreferencesKey("last_update_check_millis")
    }

    override fun observePreferences(): Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            val themeModeString = preferences[PreferencesKeys.THEME_MODE] ?: ThemeMode.SYSTEM.name
            val themeMode = try {
                ThemeMode.valueOf(themeModeString)
            } catch (e: IllegalArgumentException) {
                ThemeMode.SYSTEM
            }
            val showCount = preferences[PreferencesKeys.SHOW_CHARACTER_COUNT] ?: true
            val dynamicColor = preferences[PreferencesKeys.DYNAMIC_COLOR] ?: true
            val autoCheckUpdates = preferences[PreferencesKeys.AUTO_CHECK_UPDATES] ?: true
            val lastUpdateCheckMillis = preferences[PreferencesKeys.LAST_UPDATE_CHECK_MILLIS] ?: 0L

            UserPreferences(
                themeMode = themeMode,
                showCharacterCount = showCount,
                dynamicColor = dynamicColor,
                autoCheckUpdates = autoCheckUpdates,
                lastUpdateCheckMillis = lastUpdateCheckMillis
            )
        }
        .flowOn(ioDispatcher)

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = mode.name
        }
    }

    override suspend fun setShowCharacterCount(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_CHARACTER_COUNT] = show
        }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DYNAMIC_COLOR] = enabled
        }
    }

    override suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    override suspend fun setLastUpdateCheckMillis(timestampMillis: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_UPDATE_CHECK_MILLIS] = timestampMillis
        }
    }
}
