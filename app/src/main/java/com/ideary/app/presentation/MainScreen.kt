package com.ideary.app.presentation

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ideary.app.R
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.StreamFilter
import com.ideary.app.core.model.UpdateState
import com.ideary.app.presentation.components.BottomInputBar
import com.ideary.app.presentation.components.NoteDetailDialog
import com.ideary.app.presentation.components.NoteStream
import com.ideary.app.presentation.components.SettingsBottomSheet
import com.ideary.app.presentation.components.UpdateDialog
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.state.MainUiState
import com.ideary.app.presentation.theme.IdearyTheme
import com.ideary.app.presentation.update.ApkInstaller

/**
 * MainScreen is the stateful coordinator for Ideary.
 * Binds [MainViewModel] to the stateless [MainScreenContent].
 *
 * @param viewModel The state holder managing UI intent dispatch and reactive state.
 * @param modifier Optional modifier for the scaffold container.
 */
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    MainScreenContent(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        modifier = modifier
    )
}

/**
 * Stateless content presentation for the main screen.
 * Embeds top app bar, note stream, bottom chat bar, transient snackbars, and modal sheets.
 * Usable across runtime and Compose previews.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenContent(
    uiState: MainUiState,
    onIntent: (MainUiIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val undoActionLabel = stringResource(R.string.action_undo)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)

    val trimmedQuery = uiState.searchQuery.trim()
    val displayedNotes = remember(
        uiState.notes,
        uiState.isArchiveView,
        uiState.selectedFilter,
        uiState.isSearchActive,
        trimmedQuery
    ) {
        val archiveScoped = uiState.notes.filter { it.isArchived == uiState.isArchiveView }
        val categoryScoped = if (uiState.isArchiveView) {
            archiveScoped
        } else {
            when (uiState.selectedFilter) {
                StreamFilter.ALL -> archiveScoped
                StreamFilter.NOTES -> archiveScoped.filter { !it.isTask }
                StreamFilter.TASKS -> archiveScoped.filter { it.isTask }
            }
        }
        if (uiState.isSearchActive && trimmedQuery.isNotEmpty()) {
            categoryScoped.filter { it.content.contains(trimmedQuery, ignoreCase = true) }
        } else {
            categoryScoped
        }
    }

    val shareNote: (Note) -> Unit = { note ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, note.content)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, shareChooserTitle))
        }
    }

    LaunchedEffect(uiState.isSearchActive) {
        if (uiState.isSearchActive) {
            searchFocusRequester.requestFocus()
        }
    }

    // React to transient feedback messages; keyed on messageId so repeated messages still re-fire.
    LaunchedEffect(uiState.messageId, uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        val noteToRestore = uiState.undoableNote
        val noteToUnarchive = uiState.undoableArchiveNote
        if (noteToRestore != null || noteToUnarchive != null) {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoActionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                when {
                    noteToRestore != null -> onIntent(MainUiIntent.UndoDelete(noteToRestore))
                    noteToUnarchive != null -> onIntent(MainUiIntent.UnarchiveNote(noteToUnarchive))
                }
            } else {
                onIntent(MainUiIntent.ClearMessage)
            }
        } else {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
            onIntent(MainUiIntent.ClearMessage)
        }
    }

    // Smoothly scroll to the newly submitted idea (or Recent header when pinned ideas exist).
    LaunchedEffect(uiState.scrollToTopEvent) {
        if (uiState.scrollToTopEvent > 0L && displayedNotes.isNotEmpty() && !uiState.isArchiveView) {
            val pinnedCount = displayedNotes.count { it.isPinned }
            val hasBothSections = pinnedCount > 0 && pinnedCount < displayedNotes.size
            val headerCount = when {
                pinnedCount == 0 -> 0
                hasBothSections -> 2
                else -> 1
            }
            val maxIndex = (displayedNotes.size + headerCount - 1).coerceAtLeast(0)
            val targetIndex = if (hasBothSections) pinnedCount + 1 else 0
            listState.animateScrollToItem(targetIndex.coerceIn(0, maxIndex))
        }
    }

    // Launch Android package installer once a verified update APK is ready.
    LaunchedEffect(uiState.pendingInstallApkPath) {
        val apkPath = uiState.pendingInstallApkPath ?: return@LaunchedEffect
        try {
            if (!ApkInstaller.launchInstallIntent(context, apkPath)) {
                snackbarHostState.showSnackbar(
                    message = context.getString(R.string.update_install_launch_failed),
                    duration = SnackbarDuration.Short
                )
            }
        } finally {
            onIntent(MainUiIntent.ClearPendingInstall)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (uiState.isArchiveView && !uiState.isSearchActive) {
                        IconButton(onClick = { onIntent(MainUiIntent.SetArchiveView(false)) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_navigate_back)
                            )
                        }
                    }
                },
                title = {
                    if (uiState.isSearchActive) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = uiState.searchQuery,
                                onValueChange = { onIntent(MainUiIntent.UpdateSearchQuery(it)) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onBackground
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (uiState.searchQuery.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.search_placeholder),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                            )
                        }
                    } else if (uiState.isArchiveView) {
                        Text(
                            text = stringResource(R.string.archive_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.ic_ideary_logo),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.isSearchActive) {
                        IconButton(onClick = { onIntent(MainUiIntent.SetSearchActive(false)) }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_close_search)
                            )
                        }
                    } else {
                        IconButton(onClick = { onIntent(MainUiIntent.SetSearchActive(true)) }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.cd_search)
                            )
                        }
                        if (!uiState.isArchiveView) {
                            IconButton(onClick = { onIntent(MainUiIntent.SetArchiveView(true)) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_archive_outlined),
                                    contentDescription = stringResource(R.string.cd_open_archive)
                                )
                            }
                            IconButton(onClick = { onIntent(MainUiIntent.OpenSettings(true)) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.cd_settings)
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (!uiState.isArchiveView) {
                BottomInputBar(
                    inputText = uiState.inputText,
                    onInputChange = { onIntent(MainUiIntent.UpdateInput(it)) },
                    onSendClick = { onIntent(MainUiIntent.SubmitNote) },
                    isInputValid = uiState.isInputValid,
                    showCharacterCount = uiState.preferences.showCharacterCount,
                    characterCount = uiState.characterCount,
                    maxCharacters = uiState.maxCharacters,
                    isTaskMode = uiState.isTaskInputMode,
                    onToggleMode = { onIntent(MainUiIntent.ToggleInputMode) }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val hasActiveItems = remember(uiState.notes) { uiState.notes.any { !it.isArchived } }
        val showFilterBar = !uiState.isArchiveView &&
            (hasActiveItems || uiState.selectedFilter != StreamFilter.ALL)

        Column(modifier = Modifier.fillMaxSize()) {
            if (showFilterBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(
                            top = innerPadding.calculateTopPadding() + 4.dp,
                            start = 16.dp,
                            end = 16.dp,
                            bottom = 4.dp
                        ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamFilter.entries.forEach { filter ->
                        val labelRes = when (filter) {
                            StreamFilter.ALL -> R.string.filter_all
                            StreamFilter.NOTES -> R.string.filter_notes
                            StreamFilter.TASKS -> R.string.filter_tasks
                        }
                        FilterChip(
                            selected = uiState.selectedFilter == filter,
                            onClick = { onIntent(MainUiIntent.SelectFilter(filter)) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            }

            NoteStream(
                notes = displayedNotes,
                onTogglePin = { onIntent(MainUiIntent.TogglePin(it)) },
                onCopy = { note -> onIntent(MainUiIntent.CopyNote(note)) },
                onShare = shareNote,
                onDelete = { note -> onIntent(MainUiIntent.DeleteNote(note)) },
                onOpenDetail = { onIntent(MainUiIntent.OpenNoteDetail(it)) },
                onToggleCompleted = { onIntent(MainUiIntent.ToggleTaskCompleted(it)) },
                onToggleArchive = { note ->
                    if (note.isArchived) {
                        onIntent(MainUiIntent.UnarchiveNote(note))
                    } else {
                        onIntent(MainUiIntent.ArchiveNote(note))
                    }
                },
                listState = listState,
                isFilteredEmpty = uiState.isSearchActive && trimmedQuery.isNotEmpty(),
                isArchiveView = uiState.isArchiveView,
                selectedFilter = uiState.selectedFilter,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    top = if (showFilterBar) 4.dp else innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 8.dp,
                    start = 16.dp,
                    end = 16.dp
                )
            )
        }

        // Detail dialog popup on long-press or tap
        uiState.activeDetailNote?.let { detailNote ->
            NoteDetailDialog(
                note = detailNote,
                onDismissRequest = { onIntent(MainUiIntent.CloseNoteDetail) },
                onTogglePin = { onIntent(MainUiIntent.TogglePin(it)) },
                onCopy = { note -> onIntent(MainUiIntent.CopyNote(note)) },
                onShare = shareNote,
                onSaveEdit = { noteId, content -> onIntent(MainUiIntent.UpdateNote(noteId, content)) },
                onDelete = { note -> onIntent(MainUiIntent.DeleteNote(note)) },
                onToggleCompleted = { onIntent(MainUiIntent.ToggleTaskCompleted(it)) },
                onToggleArchive = { note ->
                    if (note.isArchived) {
                        onIntent(MainUiIntent.UnarchiveNote(note))
                    } else {
                        onIntent(MainUiIntent.ArchiveNote(note))
                    }
                }
            )
        }

        // Settings modal bottom sheet
        if (uiState.isSettingsOpen) {
            SettingsBottomSheet(
                preferences = uiState.preferences,
                onThemeChange = { onIntent(MainUiIntent.ChangeTheme(it)) },
                onToggleCounter = { onIntent(MainUiIntent.ToggleCounter(it)) },
                onToggleDynamicColor = { onIntent(MainUiIntent.ToggleDynamicColor(it)) },
                updateState = uiState.updateState,
                onToggleAutoUpdate = { onIntent(MainUiIntent.ToggleAutoUpdate(it)) },
                onCheckForUpdates = { onIntent(MainUiIntent.CheckForUpdates) },
                onOpenUpdateDialog = {
                    onIntent(MainUiIntent.OpenSettings(false))
                    onIntent(MainUiIntent.ShowUpdateDialog)
                },
                onDismissRequest = { onIntent(MainUiIntent.OpenSettings(false)) }
            )
        }

        // In-app GitHub Releases update dialog
        if (uiState.isUpdateDialogVisible && uiState.updateState !is UpdateState.Idle) {
            UpdateDialog(
                updateState = uiState.updateState,
                onStartDownload = { onIntent(MainUiIntent.StartUpdateDownload) },
                onCancelDownload = { onIntent(MainUiIntent.CancelUpdateDownload) },
                onInstallClick = { onIntent(MainUiIntent.RequestInstallUpdate) },
                onOpenInstallSettings = { ApkInstaller.openUnknownAppSourcesSettings(context) },
                onRetry = { onIntent(MainUiIntent.StartUpdateDownload) },
                onDismiss = { onIntent(MainUiIntent.DismissUpdateDialog) }
            )
        }
    }
}

@Preview(name = "MainScreen - Light", showBackground = true)
@Composable
private fun MainScreenLightPreview() {
    IdearyTheme(darkTheme = false, dynamicColor = false) {
        MainScreenContent(
            uiState = MainUiState(
                notes = listOf(
                    Note(
                        id = 1L,
                        content = "Pinned idea: Build an offline diary app with under 300 character constraint.",
                        createdAt = System.currentTimeMillis() - 1000 * 60 * 5,
                        isPinned = true
                    ),
                    Note(
                        id = 2L,
                        content = "Ensure Target SDK 35 compliance before Google Play publishing.",
                        createdAt = System.currentTimeMillis() - 1000 * 60 * 30,
                        isPinned = false
                    )
                ),
                inputText = "",
                isInputValid = false,
                characterCount = 0
            ),
            onIntent = {}
        )
    }
}

@Preview(name = "MainScreen - Dark", showBackground = true)
@Composable
private fun MainScreenDarkPreview() {
    IdearyTheme(darkTheme = true, dynamicColor = false) {
        MainScreenContent(
            uiState = MainUiState(
                notes = listOf(
                    Note(
                        id = 1L,
                        content = "Dark theme idea in deep charcoal palette.",
                        createdAt = System.currentTimeMillis() - 1000 * 60 * 20,
                        isPinned = true
                    )
                ),
                inputText = "Drafting another quick thought...",
                isInputValid = true,
                characterCount = 33
            ),
            onIntent = {}
        )
    }
}
