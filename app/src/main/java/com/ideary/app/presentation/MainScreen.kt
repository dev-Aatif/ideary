package com.ideary.app.presentation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ideary.app.core.model.Note
import com.ideary.app.presentation.components.BottomInputBar
import com.ideary.app.presentation.components.NoteDetailDialog
import com.ideary.app.presentation.components.NoteStream
import com.ideary.app.presentation.components.SettingsBottomSheet
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.state.MainUiState
import com.ideary.app.presentation.theme.IdearyTheme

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
    val clipboardManager = LocalClipboardManager.current

    MainScreenContent(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        modifier = modifier,
        onCopyNoteToClipboard = { text ->
            clipboardManager.setText(AnnotatedString(text))
        }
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
    modifier: Modifier = Modifier,
    onCopyNoteToClipboard: (String) -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var lastDeletedNote by remember { mutableStateOf<Note?>(null) }

    // React to transient feedback messages (e.g. copied, deleted with Undo, restored)
    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        if (message == "Idea deleted" && lastDeletedNote != null) {
            val noteToRestore = lastDeletedNote!!
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "Undo",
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ideary",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    IconButton(onClick = { onIntent(MainUiIntent.OpenSettings(true)) }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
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
            notes = uiState.notes,
            onTogglePin = { onIntent(MainUiIntent.TogglePin(it)) },
            onCopy = { note ->
                onCopyNoteToClipboard(note.content)
                onIntent(MainUiIntent.CopyNote(note))
            },
            onDelete = { note ->
                lastDeletedNote = note
                onIntent(MainUiIntent.DeleteNote(note))
            },
            onOpenDetail = { onIntent(MainUiIntent.OpenNoteDetail(it)) },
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
                onCopy = { note ->
                    onCopyNoteToClipboard(note.content)
                    onIntent(MainUiIntent.CopyNote(note))
                },
                onDelete = { note ->
                    lastDeletedNote = note
                    onIntent(MainUiIntent.DeleteNote(note))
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
                onDismissRequest = { onIntent(MainUiIntent.OpenSettings(false)) }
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
