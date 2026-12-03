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
import androidx.compose.ui.res.stringResource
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
 * Floats as an elevated translucent glass capsule with raised height for comfortable typing.
 *
 * @param inputText Current text draft in the input field.
 * @param onInputChange Callback fired as user types.
 * @param onSendClick Callback fired when user submits the note.
 * @param isInputValid True when [inputText] is non-blank and within [maxCharacters].
 * @param showCharacterCount Whether to display the live character counter.
 * @param characterCount Length of current input text.
 * @param maxCharacters Hard limit of characters (default 300).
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
    maxCharacters: Int = 300
) {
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
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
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
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.input_placeholder),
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
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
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
                            contentDescription = stringResource(R.string.cd_send_idea),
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
                        color = counterColor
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
