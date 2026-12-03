package com.ideary.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.R
import com.ideary.app.core.model.Note
import com.ideary.app.presentation.theme.IdearyTheme
import com.ideary.app.presentation.util.formatRelativeTimestamp

/**
 * Minimalist card component displaying an idea with warm Material 3 tokens.
 * Supports tap and long-press gestures to open detailed action dialogs.
 *
 * @param note The domain note displayed.
 * @param onTogglePin Callback to toggle pinned status.
 * @param onCopy Callback to copy note content to clipboard.
 * @param onDelete Callback to delete note.
 * @param onLongClick Callback to open detail action popup on long-press or click.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCard(
    note: Note,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onShare: () -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val openDetailsLabel = stringResource(R.string.action_open_details)
    val pinActionLabel = stringResource(if (note.isPinned) R.string.action_unpin_idea else R.string.action_pin_idea)
    val copyActionLabel = stringResource(R.string.action_copy_text)
    val shareActionLabel = stringResource(R.string.action_share)
    val deleteActionLabel = stringResource(R.string.action_delete)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(pinActionLabel) { onTogglePin(); true },
                    CustomAccessibilityAction(copyActionLabel) { onCopy(); true },
                    CustomAccessibilityAction(shareActionLabel) { onShare(); true },
                    CustomAccessibilityAction(deleteActionLabel) { onDelete(); true }
                )
            }
            .combinedClickable(
                onClickLabel = openDetailsLabel,
                onClick = onLongClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (note.isPinned) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        ),
        border = if (note.isPinned) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, end = 4.dp, bottom = 4.dp)
        ) {
            // Note content
            Text(
                text = note.content,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Footer row: Pin indicator, timestamp, and 48dp 3-dot menu target
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (note.isPinned) {
                        Icon(
                            painter = painterResource(R.drawable.ic_push_pin_filled),
                            contentDescription = stringResource(R.string.cd_pinned_note),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Text(
                        text = formatRelativeTimestamp(note.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.cd_note_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    NoteOptionsMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        isPinned = note.isPinned,
                        onTogglePin = {
                            menuExpanded = false
                            onTogglePin()
                        },
                        onCopy = {
                            menuExpanded = false
                            onCopy()
                        },
                        onShare = {
                            menuExpanded = false
                            onShare()
                        },
                        onDelete = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Preview(name = "NoteCard - Unpinned (Light)", showBackground = true)
@Composable
private fun NoteCardUnpinnedLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        NoteCard(
            note = Note(
                id = 1L,
                content = "Friction-free idea capture under 300 characters with full offline persistence.",
                createdAt = System.currentTimeMillis() - 1000 * 60 * 15,
                isPinned = false
            ),
            onTogglePin = {},
            onCopy = {},
            onDelete = {},
            onLongClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(name = "NoteCard - Pinned (Light)", showBackground = true)
@Composable
private fun NoteCardPinnedLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        NoteCard(
            note = Note(
                id = 2L,
                content = "Important: Verify Google Play Console Target SDK 35 compliance before release.",
                createdAt = System.currentTimeMillis() - 1000 * 60 * 60,
                isPinned = true
            ),
            onTogglePin = {},
            onCopy = {},
            onDelete = {},
            onLongClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(name = "NoteCard - Dark Theme", showBackground = true)
@Composable
private fun NoteCardDarkPreview() {
    IdearyTheme(darkTheme = true, dynamicColor = false) {
        NoteCard(
            note = Note(
                id = 3L,
                content = "Deep charcoal dark theme rendering with warm amber accents.",
                createdAt = System.currentTimeMillis() - 1000 * 60 * 120,
                isPinned = true
            ),
            onTogglePin = {},
            onCopy = {},
            onDelete = {},
            onLongClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}
