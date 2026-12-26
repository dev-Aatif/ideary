package com.ideary.app.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ideary.app.R
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.StreamFilter
import com.ideary.app.presentation.theme.IdearyTheme

/**
 * Responsive stream of idea notes displaying pinned notes first, then chronological descending.
 * Displays a warm minimalist empty state when no ideas have been captured yet.
 *
 * @param notes The list of notes to display.
 * @param onTogglePin Callback invoked when toggling the pinned state of a note.
 * @param onCopy Callback invoked when copying a note's text to the clipboard.
 * @param onDelete Callback invoked when deleting a note.
 * @param onOpenDetail Callback invoked when opening the detailed note modal dialog.
 * @param modifier Optional modifier for the container layout.
 * @param contentPadding Padding applied around the scrollable content to prevent clipping by system bars.
 */
@Composable
fun NoteStream(
    notes: List<Note>,
    onTogglePin: (Long) -> Unit,
    onCopy: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onOpenDetail: (Note) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    listState: LazyListState = rememberLazyListState(),
    isFilteredEmpty: Boolean = false,
    onShare: (Note) -> Unit = {},
    onToggleCompleted: (Long) -> Unit = {},
    onToggleArchive: (Note) -> Unit = {},
    isArchiveView: Boolean = false,
    selectedFilter: StreamFilter = StreamFilter.ALL
) {
    if (notes.isEmpty()) {
        val (titleRes, subtitleRes) = when {
            isFilteredEmpty -> R.string.empty_search_title to R.string.empty_search_subtitle
            isArchiveView -> R.string.empty_archive_title to R.string.empty_archive_subtitle
            selectedFilter == StreamFilter.TASKS -> R.string.empty_tasks_title to R.string.empty_tasks_subtitle
            selectedFilter == StreamFilter.NOTES -> R.string.empty_notes_title to R.string.empty_notes_subtitle
            else -> R.string.empty_stream_title to R.string.empty_stream_subtitle
        }

        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    isArchiveView -> Icon(
                        painter = painterResource(R.drawable.ic_archive_outlined),
                        contentDescription = null,
                        modifier = Modifier.size(52.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                    selectedFilter == StreamFilter.TASKS && !isFilteredEmpty -> Icon(
                        painter = painterResource(R.drawable.ic_task_list_outlined),
                        contentDescription = null,
                        modifier = Modifier.size(52.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                    else -> Image(
                        painter = painterResource(R.drawable.ic_ideary_logo),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp)
                    )
                }
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }
        }
    } else if (isArchiveView) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = notes,
                key = { it.id }
            ) { note ->
                NoteCard(
                    note = note,
                    onTogglePin = { onTogglePin(note.id) },
                    onCopy = { onCopy(note) },
                    onShare = { onShare(note) },
                    onDelete = { onDelete(note) },
                    onLongClick = { onOpenDetail(note) },
                    onToggleCompleted = { onToggleCompleted(note.id) },
                    onToggleArchive = { onToggleArchive(note) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    } else {
        val (pinnedNotes, unpinnedNotes) = remember(notes) {
            notes.partition { it.isPinned }
        }
        val showSectionHeaders = pinnedNotes.isNotEmpty()

        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showSectionHeaders) {
                item(key = "header_pinned") {
                    Text(
                        text = stringResource(R.string.section_pinned),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .semantics { heading() }
                    )
                }
            }

            items(
                items = pinnedNotes,
                key = { it.id }
            ) { note ->
                NoteCard(
                    note = note,
                    onTogglePin = { onTogglePin(note.id) },
                    onCopy = { onCopy(note) },
                    onShare = { onShare(note) },
                    onDelete = { onDelete(note) },
                    onLongClick = { onOpenDetail(note) },
                    onToggleCompleted = { onToggleCompleted(note.id) },
                    onToggleArchive = { onToggleArchive(note) },
                    modifier = Modifier.animateItem()
                )
            }

            if (showSectionHeaders && unpinnedNotes.isNotEmpty()) {
                item(key = "header_recent") {
                    Text(
                        text = stringResource(R.string.section_recent),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp)
                            .semantics { heading() }
                    )
                }
            }

            items(
                items = unpinnedNotes,
                key = { it.id }
            ) { note ->
                NoteCard(
                    note = note,
                    onTogglePin = { onTogglePin(note.id) },
                    onCopy = { onCopy(note) },
                    onShare = { onShare(note) },
                    onDelete = { onDelete(note) },
                    onLongClick = { onOpenDetail(note) },
                    onToggleCompleted = { onToggleCompleted(note.id) },
                    onToggleArchive = { onToggleArchive(note) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Preview(name = "NoteStream - Empty (Light)", showBackground = true)
@Composable
private fun NoteStreamEmptyLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        NoteStream(
            notes = emptyList(),
            onTogglePin = {},
            onCopy = {},
            onDelete = {},
            onOpenDetail = {}
        )
    }
}

@Preview(name = "NoteStream - Populated (Light)", showBackground = true)
@Composable
private fun NoteStreamPopulatedLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        NoteStream(
            notes = listOf(
                Note(
                    id = 1L,
                    content = "Pinned idea: Build a minimalist diary app for micro-thoughts.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 5,
                    isPinned = true
                ),
                Note(
                    id = 2L,
                    content = "Remember to verify targetSdk 35 compliance before Google Play submission.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 30,
                    isPinned = false
                ),
                Note(
                    id = 3L,
                    content = "Complete offline privacy: zero network permission requirements.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 180,
                    isPinned = false
                )
            ),
            onTogglePin = {},
            onCopy = {},
            onDelete = {},
            onOpenDetail = {},
            contentPadding = PaddingValues(16.dp)
        )
    }
}

@Preview(name = "NoteStream - Dark Theme", showBackground = true)
@Composable
private fun NoteStreamDarkPreview() {
    IdearyTheme(darkTheme = true, dynamicColor = false) {
        NoteStream(
            notes = listOf(
                Note(
                    id = 1L,
                    content = "Dark theme review of note stream layout with pinned indicator.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 10,
                    isPinned = true
                ),
                Note(
                    id = 2L,
                    content = "Second unpinned note in dark charcoal surface.",
                    createdAt = System.currentTimeMillis() - 1000 * 60 * 45,
                    isPinned = false
                )
            ),
            onTogglePin = {},
            onCopy = {},
            onDelete = {},
            onOpenDetail = {},
            contentPadding = PaddingValues(16.dp)
        )
    }
}
