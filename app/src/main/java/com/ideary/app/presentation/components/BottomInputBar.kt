package com.ideary.app.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.R
import com.ideary.app.presentation.theme.IdearyTheme
import com.ideary.app.presentation.theme.WarningAmberDark
import com.ideary.app.presentation.theme.WarningAmberLight

/**
 * Chat-style bottom-anchored input bar with glassmorphic styling and transparent screen backdrop.
 * Floats as an elevated translucent glass capsule with raised height for comfortable typing
 * and a 1-tap toggle between Note and To-Do mode.
 *
 * @param inputText Current text draft in the input field.
 * @param onInputChange Callback fired as user types.
 * @param onSendClick Callback fired when user submits the note.
 * @param isInputValid True when [inputText] is non-blank and within [maxCharacters].
 * @param showCharacterCount Whether to display the live character counter.
 * @param characterCount Length of current input text.
 * @param maxCharacters Hard limit of characters (default 300).
 * @param isTaskMode True when creating a to-do task rather than a standard idea note.
 * @param onToggleMode Callback fired to switch between Note and To-Do mode.
 */
@Composable
fun BottomInputBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    isInputValid: Boolean,
    showCharacterCount: Boolean,
    characterCount: Int,
    modifier: Modifier = Modifier,
    maxCharacters: Int = 300,
    isTaskMode: Boolean = false,
    onToggleMode: () -> Unit = {}
) {
    val isOverLimit = characterCount > maxCharacters
    val overLimitError = stringResource(R.string.error_char_limit_exceeded, maxCharacters)
    val modeStateLabel = stringResource(if (isTaskMode) R.string.mode_task else R.string.mode_note)

    // Outer container has transparent background matching the screen
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Floating Input Capsule (Solid elevated surface prevents scrolled note text bleed-through)
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        isOverLimit -> MaterialTheme.colorScheme.error
                        isTaskMode -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    }
                ),
                shadowElevation = 6.dp,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 1-tap Note / To-Do Mode Toggle
                    IconButton(
                        onClick = onToggleMode,
                        modifier = Modifier
                            .size(48.dp)
                            .semantics {
                                stateDescription = modeStateLabel
                                role = Role.Switch
                            }
                            .background(
                                color = if (isTaskMode) {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                } else {
                                    Color.Transparent
                                },
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isTaskMode) R.drawable.ic_task_list_outlined else R.drawable.ic_note_outlined
                            ),
                            contentDescription = stringResource(
                                if (isTaskMode) R.string.cd_toggle_note_mode else R.string.cd_toggle_task_mode
                            ),
                            tint = if (isTaskMode) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        isError = isOverLimit,
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                if (isOverLimit) {
                                    error(overLimitError)
                                }
                            },
                        placeholder = {
                            Text(
                                text = stringResource(
                                    if (isTaskMode) R.string.input_placeholder_task else R.string.input_placeholder
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            )
                        },
                        maxLines = 4,
                        minLines = 1,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            errorContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            errorBorderColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default
                        )
                    )

                    // Nested Action Island (Send Button)
                    IconButton(
                        onClick = onSendClick,
                        enabled = isInputValid,
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                color = if (isInputValid) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                },
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(
                                if (isTaskMode) R.string.cd_send_task else R.string.cd_send_idea
                            ),
                            tint = if (isInputValid) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            }
                        )
                    }
                }
            }

            // Live Character Counter Badge
            AnimatedVisibility(
                visible = showCharacterCount,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
                val counterColor = when {
                    characterCount > maxCharacters -> MaterialTheme.colorScheme.error
                    characterCount >= maxCharacters - 20 -> if (isLightSurface) WarningAmberLight else WarningAmberDark
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, end = 20.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = stringResource(R.string.char_counter_format, characterCount, maxCharacters),
                        style = MaterialTheme.typography.labelSmall,
                        color = counterColor,
                        modifier = Modifier.semantics {
                            if (characterCount >= maxCharacters - 20) {
                                liveRegion = LiveRegionMode.Polite
                            }
                        }
                    )
                }
            }
        }
    }
}

@Preview(name = "BottomInputBar - Empty (Light)", showBackground = true)
@Composable
private fun BottomInputBarEmptyLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        BottomInputBar(
            inputText = "",
            onInputChange = {},
            onSendClick = {},
            isInputValid = false,
            showCharacterCount = true,
            characterCount = 0,
            maxCharacters = 300
        )
    }
}

@Preview(name = "BottomInputBar - Filled (Light)", showBackground = true)
@Composable
private fun BottomInputBarFilledLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        BottomInputBar(
            inputText = "Capturing a quick idea before it fades away...",
            onInputChange = {},
            onSendClick = {},
            isInputValid = true,
            showCharacterCount = true,
            characterCount = 47,
            maxCharacters = 300
        )
    }
}

@Preview(name = "BottomInputBar - Near Limit (Dark)", showBackground = true)
@Composable
private fun BottomInputBarNearLimitDarkPreview() {
    IdearyTheme(darkTheme = true, dynamicColor = false) {
        BottomInputBar(
            inputText = "Testing dark theme styling with a longer draft note that approaches the 300-character boundary threshold to verify warning color feedback...",
            onInputChange = {},
            onSendClick = {},
            isInputValid = true,
            showCharacterCount = true,
            characterCount = 285,
            maxCharacters = 300
        )
    }
}
