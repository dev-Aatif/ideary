package com.ideary.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.core.model.Note
import com.ideary.app.presentation.theme.IdearyTheme
import com.ideary.app.presentation.theme.WarningAmber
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
    modifier: Modifier = Modifier
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        NoteDetailContent(
            note = note,
            onTogglePin = onTogglePin,
            onCopy = onCopy,
            onDelete = onDelete
        )
    }
}

/**
 * Inner content layout for the note detail view, usable inside bottom sheets or previews.
 */
@Composable
fun NoteDetailContent(
    note: Note,
    onTogglePin: (Long) -> Unit,
    onCopy: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    modifier: Modifier = Modifier
) {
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
                text = "Idea Details",
                style = MaterialTheme.typography.titleLarge
            )
            if (note.isPinned) {
                AssistChip(
                    onClick = { onTogglePin(note.id) },
                    label = { Text("Pinned", color = WarningAmber) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.PushPin,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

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

        // Timestamp and character stats
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Created: ${formatFullTimestamp(note.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${note.content.length}/${Note.MAX_CONTENT_LENGTH} chars",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Action Buttons: Pin / Unpin & Copy
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onTogglePin(note.id) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PushPin,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (note.isPinned) "Unpin" else "Pin")
            }

            Button(
                onClick = { onCopy(note) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy")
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
            Text("Delete Idea")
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
