package com.ideary.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.R
import com.ideary.app.core.model.Note
import com.ideary.app.presentation.theme.IdearyTheme
import com.ideary.app.presentation.theme.WarningAmberDark
import com.ideary.app.presentation.theme.WarningAmberLight
import com.ideary.app.presentation.util.formatFullTimestamp

/**
 * Detailed modal bottom sheet displaying full note information and deep action triggers.
 * Triggered upon long-press or tap on a note card in the idea stream.
 *
 * @param note The domain note displayed.
 * @param onDismissRequest Callback fired when dismissing the sheet.
 * @param onTogglePin Callback to toggle pinned status.
 * @param onCopy Callback to copy note content to clipboard.
 * @param onDelete Callback to delete the note.
 * @param modifier Optional modifier for the bottom sheet container.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailDialog(
    note: Note,
    onDismissRequest: () -> Unit,
    onTogglePin: (Long) -> Unit,
    onCopy: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    modifier: Modifier = Modifier,
    onSaveEdit: (Long, String) -> Unit = { _, _ -> },
    onShare: (Note) -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        NoteDetailContent(
            note = note,
            onTogglePin = onTogglePin,
            onCopy = onCopy,
            onDelete = onDelete,
            onSaveEdit = onSaveEdit,
            onShare = onShare
        )
    }
}

/**
 * Inner content layout for the note detail view, usable inside bottom sheets or previews.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDetailContent(
    note: Note,
    onTogglePin: (Long) -> Unit,
    onCopy: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    modifier: Modifier = Modifier,
    onSaveEdit: (Long, String) -> Unit = { _, _ -> },
    onShare: (Note) -> Unit = {}
) {
    var isEditing by remember(note.id) { mutableStateOf(false) }
    var draftContent by remember(note.id, note.content) { mutableStateOf(note.content) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header / Metadata
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.detail_title),
                style = MaterialTheme.typography.titleLarge
            )
            if (note.isPinned) {
                AssistChip(
                    onClick = { onTogglePin(note.id) },
                    label = { Text(stringResource(R.string.detail_pinned_chip), color = MaterialTheme.colorScheme.tertiary) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_push_pin_outlined),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        if (isEditing) {
            OutlinedTextField(
                value = draftContent,
                onValueChange = { draftContent = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge
            )

            val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
            val counterColor = when {
                draftContent.length > Note.MAX_CONTENT_LENGTH -> MaterialTheme.colorScheme.error
                draftContent.length >= Note.MAX_CONTENT_LENGTH - 20 ->
                    if (isLightSurface) WarningAmberLight else WarningAmberDark
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = stringResource(R.string.char_counter_format, draftContent.length, Note.MAX_CONTENT_LENGTH),
                    style = MaterialTheme.typography.labelSmall,
                    color = counterColor
                )
            }

            val canSave = draftContent.isNotBlank() &&
                draftContent.length <= Note.MAX_CONTENT_LENGTH &&
                draftContent != note.content

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draftContent = note.content
                        isEditing = false
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.detail_action_cancel))
                }
                Button(
                    onClick = {
                        onSaveEdit(note.id, draftContent)
                        isEditing = false
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.detail_action_save))
                }
            }
        } else {
            // Note Content
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
            }

            // Timestamp and character stats (wraps gracefully at large font scales)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.detail_created_format, formatFullTimestamp(note.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp)
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.detail_chars_format,
                        note.content.length,
                        note.content.length,
                        Note.MAX_CONTENT_LENGTH
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Action Buttons: Pin / Unpin & Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onTogglePin(note.id) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_push_pin_outlined),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(if (note.isPinned) R.string.detail_action_unpin else R.string.detail_action_pin))
                }

                OutlinedButton(
                    onClick = {
                        draftContent = note.content
                        isEditing = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_action_edit))
                }
            }

            // Action Buttons: Copy & Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onCopy(note) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_content_copy_outlined),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_action_copy))
                }

                OutlinedButton(
                    onClick = { onShare(note) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share))
                }
            }

            // Delete Action Button
            OutlinedButton(
                onClick = { onDelete(note) },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.detail_action_delete))
            }
        }
    }
}

@Preview(name = "NoteDetail - Light", showBackground = true)
@Composable
private fun NoteDetailLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            NoteDetailContent(
                note = Note(
                    id = 1L,
                    content = "Detailed note preview showcasing full metadata, character counters, and action triggers.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 45,
                    isPinned = true
                ),
                onTogglePin = {},
                onCopy = {},
                onDelete = {}
            )
        }
    }
}

@Preview(name = "NoteDetail - Dark", showBackground = true)
@Composable
private fun NoteDetailDarkPreview() {
    IdearyTheme(darkTheme = true, dynamicColor = false) {
        Surface {
            NoteDetailContent(
                note = Note(
                    id = 2L,
                    content = "Dark theme presentation of idea details dialog.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 15,
                    isPinned = false
                ),
                onTogglePin = {},
                onCopy = {},
                onDelete = {}
            )
        }
    }
}
