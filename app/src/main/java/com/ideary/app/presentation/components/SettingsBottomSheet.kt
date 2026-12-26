package com.ideary.app.presentation.components

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.R
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UpdateState
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.presentation.theme.IdearyTheme

/**
 * Modal bottom sheet allowing users to customize display theme, dynamic colors, and counter settings.
 *
 * @param preferences Current user customization settings.
 * @param onThemeChange Callback when user selects a new [ThemeMode].
 * @param onToggleCounter Callback when user toggles the character counter visibility switch.
 * @param onToggleDynamicColor Callback when user toggles the Material You dynamic wallpaper colors.
 * @param onDismissRequest Callback fired when the bottom sheet is dismissed.
 * @param modifier Optional modifier for the modal sheet container.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    preferences: UserPreferences,
    onThemeChange: (ThemeMode) -> Unit,
    onToggleCounter: (Boolean) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleDynamicColor: (Boolean) -> Unit = {},
    updateState: UpdateState = UpdateState.Idle,
    onToggleAutoUpdate: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        SettingsContent(
            preferences = preferences,
            onThemeChange = onThemeChange,
            onToggleCounter = onToggleCounter,
            onToggleDynamicColor = onToggleDynamicColor,
            updateState = updateState,
            onToggleAutoUpdate = onToggleAutoUpdate,
            onCheckForUpdates = onCheckForUpdates,
            onOpenUpdateDialog = onOpenUpdateDialog
        )
    }
}

/**
 * Inner layout of settings, usable in bottom sheets and Compose previews.
 */
@Composable
fun SettingsContent(
    preferences: UserPreferences,
    onThemeChange: (ThemeMode) -> Unit,
    onToggleCounter: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onToggleDynamicColor: (Boolean) -> Unit = {},
    updateState: UpdateState = UpdateState.Idle,
    onToggleAutoUpdate: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge
        )

        // Theme selection section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.settings_display_theme),
                style = MaterialTheme.typography.titleMedium
            )

            Column(modifier = Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = (mode == preferences.themeMode),
                                onClick = { onThemeChange(mode) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (mode == preferences.themeMode),
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                }
                            ),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Character counter toggle switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = preferences.showCharacterCount,
                    onValueChange = onToggleCounter,
                    role = Role.Switch
                )
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_show_counter_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_show_counter_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = preferences.showCharacterCount,
                onCheckedChange = null
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Material You Dynamic Colors toggle (Android 12+ / SDK 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = preferences.dynamicColor,
                        onValueChange = onToggleDynamicColor,
                        role = Role.Switch
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_dynamic_color_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_dynamic_color_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = preferences.dynamicColor,
                    onCheckedChange = null
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        // App Updates section (GitHub Releases)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.settings_updates_section),
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = preferences.autoCheckUpdates,
                        onValueChange = onToggleAutoUpdate,
                        role = Role.Switch
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_auto_update_title),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = stringResource(R.string.settings_auto_update_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = preferences.autoCheckUpdates,
                    onCheckedChange = null
                )
            }

            val isActiveActionable = updateState is UpdateState.Available ||
                updateState is UpdateState.Downloading ||
                updateState is UpdateState.ReadyToInstall ||
                updateState is UpdateState.PermissionRequired

            val statusSubtitle = when (updateState) {
                UpdateState.Checking -> stringResource(R.string.settings_check_updates_checking)
                is UpdateState.UpToDate -> stringResource(R.string.settings_check_updates_up_to_date, updateState.currentVersion)
                is UpdateState.Available -> stringResource(R.string.settings_check_updates_available, updateState.release.tagName)
                is UpdateState.Downloading -> stringResource(R.string.update_downloading_title, updateState.release.tagName)
                is UpdateState.ReadyToInstall -> stringResource(R.string.settings_check_updates_ready, updateState.release.tagName)
                is UpdateState.PermissionRequired -> stringResource(R.string.update_permission_title)
                is UpdateState.Error,
                UpdateState.Idle -> stringResource(R.string.settings_check_updates_tap)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = updateState !is UpdateState.Checking) {
                        if (isActiveActionable) onOpenUpdateDialog() else onCheckForUpdates()
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_check_updates_title),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isActiveActionable) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                if (updateState is UpdateState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Minimalist application info
        val context = LocalContext.current
        val versionName = remember(context) {
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull() ?: "1.0.0"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_ideary_logo),
                contentDescription = null,
                modifier = Modifier.size(36.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.app_version_format, stringResource(R.string.app_name), versionName),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.app_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Preview(name = "Settings - Light", showBackground = true)
@Composable
private fun SettingsLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        androidx.compose.material3.Surface {
            SettingsContent(
                preferences = UserPreferences(
                    themeMode = ThemeMode.SYSTEM,
                    showCharacterCount = true,
                    dynamicColor = true
                ),
                onThemeChange = {},
                onToggleCounter = {},
                onToggleDynamicColor = {}
            )
        }
    }
}

@Preview(name = "Settings - Dark", showBackground = true)
@Composable
private fun SettingsDarkPreview() {
    IdearyTheme(darkTheme = true, dynamicColor = false) {
        androidx.compose.material3.Surface {
            SettingsContent(
                preferences = UserPreferences(
                    themeMode = ThemeMode.DARK,
                    showCharacterCount = false,
                    dynamicColor = false
                ),
                onThemeChange = {},
                onToggleCounter = {},
                onToggleDynamicColor = {}
            )
        }
    }
}
