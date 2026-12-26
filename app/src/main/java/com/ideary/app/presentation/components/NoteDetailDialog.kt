package com.ideary.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
    onShare: (Note) -> Unit = {},
    onToggleCompleted: (Long) -> Unit = {},
    onToggleArchive: (Note) -> Unit = {}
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
            onShare = onShare,
            onToggleCompleted = onToggleCompleted,
            onToggleArchive = onToggleArchive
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
    onShare: (Note) -> Unit = {},
    onToggleCompleted: (Long) -> Unit = {},
    onToggleArchive: (Note) -> Unit = {}
) {
    var isEditing by rememberSaveable(note.id) { mutableStateOf(false) }
    var draftContent by rememberSaveable(note.id, note.content) { mutableStateOf(note.content) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header / Read-only status badges (placed directly in FlowRow for narrow-screen wrapping)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(if (note.isTask) R.string.detail_title_task else R.string.detail_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 4.dp)
            )
            if (note.isTask) {
                DetailStatusBadge(
                    label = stringResource(if (note.isCompleted) R.string.detail_done_chip else R.string.detail_task_chip),
                    highlighted = note.isCompleted,
                    iconRes = if (note.isCompleted) R.drawable.ic_check_circle_filled else R.drawable.ic_radio_button_unchecked
                )
            }
            if (note.isArchived) {
                DetailStatusBadge(
                    label = stringResource(R.string.detail_archived_chip),
                    highlighted = false,
                    iconRes = R.drawable.ic_archive_outlined
                )
            } else if (note.isPinned) {
                DetailStatusBadge(
                    label = stringResource(R.string.detail_pinned_chip),
                    highlighted = true,
                    iconRes = R.drawable.ic_push_pin_outlined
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
                    Text(
                        text = stringResource(R.string.detail_action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = {
                        onSaveEdit(note.id, draftContent)
                        isEditing = false
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.detail_action_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (note.isTask && note.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (note.isTask && note.isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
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

            val compactPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

            // Tier 1: Primary action
            if (note.isTask) {
                Button(
                    onClick = { onToggleCompleted(note.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(
                            if (note.isCompleted) R.drawable.ic_radio_button_unchecked else R.drawable.ic_check_circle_filled
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (note.isCompleted) R.string.action_mark_undone else R.string.action_mark_done
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Button(
                    onClick = { onCopy(note) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_content_copy_outlined),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.detail_action_copy),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Tier 2: Compact secondary actions (Row 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draftContent = note.content
                        isEditing = true
                    },
                    contentPadding = compactPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.detail_action_edit),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    !note.isArchived -> OutlinedButton(
                        onClick = { onTogglePin(note.id) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_push_pin_outlined),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (note.isPinned) R.string.detail_action_unpin else R.string.detail_action_pin),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    note.isTask -> OutlinedButton(
                        onClick = { onCopy(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_content_copy_outlined),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.detail_action_copy),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> OutlinedButton(
                        onClick = { onShare(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Tier 2: Compact secondary actions (Row 2)
            when {
                note.isTask && !note.isArchived -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopy(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_content_copy_outlined),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.detail_action_copy),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onShare(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                !note.isTask && !note.isArchived -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onShare(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleArchive(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_archive_outlined),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_archive),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                note.isTask && note.isArchived -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onShare(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleArchive(note) },
                        contentPadding = compactPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_unarchive_outlined),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_unarchive),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Tier 3: Quiet footer actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (
                    (note.isTask && !note.isArchived) || (!note.isTask && note.isArchived)
                ) {
                    Arrangement.SpaceBetween
                } else {
                    Arrangement.Center
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if ((note.isTask && !note.isArchived) || (!note.isTask && note.isArchived)) {
                    TextButton(
                        onClick = { onToggleArchive(note) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            painter = painterResource(
                                if (note.isArchived) R.drawable.ic_unarchive_outlined else R.drawable.ic_archive_outlined
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (note.isArchived) R.string.action_unarchive else R.string.action_archive),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = { onDelete(note) },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_delete),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailStatusBadge(
    label: String,
    highlighted: Boolean,
    iconRes: Int,
    modifier: Modifier = Modifier
) {
    val contentColor = if (highlighted) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
