package com.ideary.app.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ideary.app.R

/**
 * Quick action dropdown menu anchored to the 3-dot menu button on each note card.
 *
 * @param expanded Whether the dropdown menu is visible.
 * @param onDismissRequest Callback fired when menu is dismissed.
 * @param isPinned True if the parent note is currently pinned.
 * @param onTogglePin Callback to toggle pinned state.
 * @param onCopy Callback to copy note content to clipboard.
 * @param onShare Callback to share note content via Android share sheet.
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
    modifier: Modifier = Modifier,
    onShare: () -> Unit = {}
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (isPinned) R.string.action_unpin_idea else R.string.action_pin_idea
                    )
                )
            },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_push_pin_outlined),
                    contentDescription = null
                )
            },
            onClick = onTogglePin
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_copy_text)) },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_content_copy_outlined),
                    contentDescription = null
                )
            },
            onClick = onCopy
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_share)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null
                )
            },
            onClick = onShare
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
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
