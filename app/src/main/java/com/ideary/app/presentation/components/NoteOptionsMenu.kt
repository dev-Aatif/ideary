package com.ideary.app.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Quick action dropdown menu anchored to the 3-dot menu button on each note card.
 *
 * @param expanded Whether the dropdown menu is visible.
 * @param onDismissRequest Callback fired when menu is dismissed.
 * @param isPinned True if the parent note is currently pinned.
 * @param onTogglePin Callback to toggle pinned state.
 * @param onCopy Callback to copy note content to clipboard.
 * @param onDelete Callback to delete note.
 */
@Composable
fun NoteOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        DropdownMenuItem(
            text = { Text(if (isPinned) "Unpin idea" else "Pin idea") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.PushPin,
                    contentDescription = null
                )
            },
            onClick = onTogglePin
        )
        DropdownMenuItem(
            text = { Text("Copy text") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null
                )
            },
            onClick = onCopy
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            onClick = onDelete
        )
    }
}
