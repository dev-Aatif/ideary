package com.ideary.app.presentation.state

import com.ideary.app.core.model.Note
import com.ideary.app.core.model.StreamFilter
import com.ideary.app.core.model.UpdateState
import com.ideary.app.core.model.UserPreferences

/**
 * Immutable UI state model for Ideary main screen.
 *
 * @property notes Current list of all notes/tasks (active and archived), ordered with pinned items first, then descending by createdAt.
 * @property inputText Current draft text in the chat-style input element (max 300 characters).
 * @property isInputValid True if [inputText] is non-blank and length <= [maxCharacters].
 * @property characterCount Current length of [inputText] in UTF-16 code units.
 * @property maxCharacters Hard upper limit of characters allowed for an idea (default: 300).
 * @property isTaskInputMode True when the bottom input bar is creating a to-do task rather than a standard note.
 * @property selectedFilter Active stream category filter ([StreamFilter.ALL], [StreamFilter.NOTES], or [StreamFilter.TASKS]).
 * @property isArchiveView True when the user is viewing archived notes and tasks.
 * @property preferences User customization settings (theme mode, character counter visibility).
 * @property isSettingsOpen Whether the settings bottom sheet/modal is currently displayed.
 * @property activeDetailNote The note currently opened in the long-press detail dialog/sheet, or null if closed.
 * @property userMessage Transient user feedback string (e.g. "Idea copied to clipboard", "Idea deleted", "Idea restored").
 * @property messageId Monotonic identifier ensuring repeated identical [userMessage] values re-trigger snackbars.
 * @property undoableNote Note eligible for Undo restoration after deletion, surviving configuration changes.
 * @property undoableArchiveNote Note eligible for Undo restoration after archiving, surviving configuration changes.
 * @property isSearchActive Whether the top bar local search field is currently expanded.
 * @property searchQuery Active case-insensitive filter query applied to displayed notes.
 * @property scrollToTopEvent Monotonic counter incremented when a new note is submitted to scroll the stream.
 * @property updateState Current state of the GitHub Releases update checker/downloader.
 * @property isUpdateDialogVisible Whether the in-app update dialog is currently displayed.
 * @property pendingInstallApkPath Verified APK file path awaiting Android package installer launch.
 */
data class MainUiState(
    val notes: List<Note> = emptyList(),
    val inputText: String = "",
    val isInputValid: Boolean = false,
    val characterCount: Int = 0,
    val maxCharacters: Int = Note.MAX_CONTENT_LENGTH,
    val isTaskInputMode: Boolean = false,
    val selectedFilter: StreamFilter = StreamFilter.ALL,
    val isArchiveView: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val isSettingsOpen: Boolean = false,
    val activeDetailNote: Note? = null,
    val userMessage: String? = null,
    val messageId: Long = 0L,
    val undoableNote: Note? = null,
    val undoableArchiveNote: Note? = null,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val scrollToTopEvent: Long = 0L,
    val updateState: UpdateState = UpdateState.Idle,
    val isUpdateDialogVisible: Boolean = false,
    val pendingInstallApkPath: String? = null
)
