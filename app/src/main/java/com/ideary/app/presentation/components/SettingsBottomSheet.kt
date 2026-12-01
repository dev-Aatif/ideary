package com.ideary.app.presentation.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.core.model.ThemeMode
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
    onToggleDynamicColor: (Boolean) -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        SettingsContent(
            preferences = preferences,
            onThemeChange = onThemeChange,
            onToggleCounter = onToggleCounter,
            onToggleDynamicColor = onToggleDynamicColor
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
    onToggleDynamicColor: (Boolean) -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge
        )

        // Theme selection section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Display Theme",
                style = MaterialTheme.typography.titleMedium
            )

            Column(modifier = Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .selectable(
                                selected = (mode == preferences.themeMode),
                                onClick = { onThemeChange(mode) },
                                role = Role.RadioButton
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (mode == preferences.themeMode),
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (mode) {
                                ThemeMode.SYSTEM -> "System Default"
                                ThemeMode.LIGHT -> "Warm Bone Light"
                                ThemeMode.DARK -> "Deep Charcoal Dark"
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Character counter toggle switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Show Character Counter",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Displays live character counter in the input bar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = preferences.showCharacterCount,
                onCheckedChange = onToggleCounter
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Material You Dynamic Colors toggle (Android 12+ / SDK 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Material You Dynamic Colors",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Adapt UI to your device wallpaper & accent colors",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = preferences.dynamicColor,
                    onCheckedChange = onToggleDynamicColor
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        // Minimalist application info
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Ideary v1.0.0",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Minimal, friction-free idea capture with 100% offline local storage.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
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
