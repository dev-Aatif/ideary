package com.ideary.app.presentation

import android.content.Intent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ideary.app.R
import com.ideary.app.core.model.Note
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
    val context = LocalContext.current
    val undoActionLabel = stringResource(R.string.action_undo)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)

    val trimmedQuery = uiState.searchQuery.trim()
    val displayedNotes = remember(uiState.notes, uiState.isSearchActive, trimmedQuery) {
        if (uiState.isSearchActive && trimmedQuery.isNotEmpty()) {
            uiState.notes.filter { it.content.contains(trimmedQuery, ignoreCase = true) }
        } else {
            uiState.notes
        }
    }

    val shareNote: (Note) -> Unit = { note ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, note.content)
        }
        context.startActivity(Intent.createChooser(sendIntent, shareChooserTitle))
    }

    // React to transient feedback messages; keyed on messageId so repeated messages still re-fire.
    LaunchedEffect(uiState.messageId, uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        val noteToRestore = uiState.undoableNote
        if (noteToRestore != null) {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoActionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onIntent(MainUiIntent.UndoDelete(noteToRestore))
            }
        } else {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
        onIntent(MainUiIntent.ClearMessage)
    }

    // Smoothly scroll to the newly submitted idea (or Recent header when pinned ideas exist).
    LaunchedEffect(uiState.scrollToTopEvent) {
        if (uiState.scrollToTopEvent > 0L && displayedNotes.isNotEmpty()) {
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
        ApkInstaller.launchInstallIntent(context, apkPath)
        onIntent(MainUiIntent.ClearPendingInstall)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    if (uiState.isSearchActive) {
                        TextField(
                            value = uiState.searchQuery,
                            onValueChange = { onIntent(MainUiIntent.UpdateSearchQuery(it)) },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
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
                        IconButton(onClick = { onIntent(MainUiIntent.OpenSettings(true)) }) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.cd_settings)
                            )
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
            BottomInputBar(
                inputText = uiState.inputText,
                onInputChange = { onIntent(MainUiIntent.UpdateInput(it)) },
                onSendClick = { onIntent(MainUiIntent.SubmitNote) },
                isInputValid = uiState.isInputValid,
                showCharacterCount = uiState.preferences.showCharacterCount,
                characterCount = uiState.characterCount,
                maxCharacters = uiState.maxCharacters
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        NoteStream(
            notes = displayedNotes,
            onTogglePin = { onIntent(MainUiIntent.TogglePin(it)) },
            onCopy = { note -> onIntent(MainUiIntent.CopyNote(note)) },
            onShare = shareNote,
            onDelete = { note -> onIntent(MainUiIntent.DeleteNote(note)) },
            onOpenDetail = { onIntent(MainUiIntent.OpenNoteDetail(it)) },
            listState = listState,
            isFilteredEmpty = uiState.isSearchActive && trimmedQuery.isNotEmpty(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 8.dp,
                start = 16.dp,
                end = 16.dp
            )
        )

        // Detail dialog popup on long-press or tap
        uiState.activeDetailNote?.let { detailNote ->
            NoteDetailDialog(
                note = detailNote,
                onDismissRequest = { onIntent(MainUiIntent.CloseNoteDetail) },
                onTogglePin = { onIntent(MainUiIntent.TogglePin(it)) },
                onCopy = { note -> onIntent(MainUiIntent.CopyNote(note)) },
                onShare = shareNote,
                onSaveEdit = { noteId, content -> onIntent(MainUiIntent.UpdateNote(noteId, content)) },
                onDelete = { note -> onIntent(MainUiIntent.DeleteNote(note)) }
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
