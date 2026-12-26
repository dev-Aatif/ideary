package com.ideary.app.presentation.state

import com.ideary.app.core.model.Note
import com.ideary.app.core.model.StreamFilter
import com.ideary.app.core.model.ThemeMode

/**
 * Sealed hierarchy of all user actions and intents emitted from the presentation layer.
 */
sealed interface MainUiIntent {
    /** Emitted continuously as user types in the bottom input bar. */
    data class UpdateInput(val text: String) : MainUiIntent

    /** Emitted when the user toggles the bottom input bar between Note and To-Do mode. */
    data object ToggleInputMode : MainUiIntent

    /** Emitted to explicitly set the bottom input bar mode. */
    data class SetInputMode(val isTask: Boolean) : MainUiIntent

    /** Emitted when the user switches stream filter (All / Notes / Tasks). */
    data class SelectFilter(val filter: StreamFilter) : MainUiIntent

    /** Emitted when the user enters or exits the Archive view. */
    data class SetArchiveView(val active: Boolean) : MainUiIntent

    /** Emitted when the user taps the send button or submits the current draft. */
    data object SubmitNote : MainUiIntent

    /** Emitted when the user saves edited text for an existing note. */
    data class UpdateNote(val noteId: Long, val content: String) : MainUiIntent

    /** Emitted when user toggles the pinned status of a note by ID. */
    data class TogglePin(val noteId: Long) : MainUiIntent

    /** Emitted when user toggles the completed status of a task by ID. */
    data class ToggleTaskCompleted(val noteId: Long) : MainUiIntent

    /** Emitted when user archives a note or task. */
    data class ArchiveNote(val note: Note) : MainUiIntent

    /** Emitted when user restores a note or task from the archive. */
    data class UnarchiveNote(val note: Note) : MainUiIntent

    /** Emitted when user copies a note's text to the system clipboard. */
    data class CopyNote(val note: Note) : MainUiIntent

    /** Emitted when user requests deletion of a note. */
    data class DeleteNote(val note: Note) : MainUiIntent

    /** Emitted when user taps "Undo" after note deletion to restore the note. */
    data class UndoDelete(val note: Note) : MainUiIntent

    /** Emitted on note long-press or tap to open the detailed action dialog. */
    data class OpenNoteDetail(val note: Note) : MainUiIntent

    /** Emitted to dismiss the note detail dialog. */
    data object CloseNoteDetail : MainUiIntent

    /** Emitted to toggle the settings bottom sheet modal. */
    data class OpenSettings(val open: Boolean) : MainUiIntent

    /** Emitted from the settings sheet to change the active display theme. */
    data class ChangeTheme(val themeMode: ThemeMode) : MainUiIntent

    /** Emitted from the settings sheet to toggle live character counter visibility. */
    data class ToggleCounter(val show: Boolean) : MainUiIntent

    /** Emitted from the settings sheet to toggle Material You dynamic wallpaper colors. */
    data class ToggleDynamicColor(val enabled: Boolean) : MainUiIntent

    /** Emitted when a transient user feedback snackbar is dismissed. */
    data object ClearMessage : MainUiIntent

    /** Emitted to expand or collapse the local search bar (collapsing clears [searchQuery]). */
    data class SetSearchActive(val active: Boolean) : MainUiIntent

    /** Emitted as the user types in the local search bar. */
    data class UpdateSearchQuery(val query: String) : MainUiIntent

    /** Emitted from Settings to toggle automatic launch update checks. */
    data class ToggleAutoUpdate(val enabled: Boolean) : MainUiIntent

    /** Emitted when the user manually checks GitHub Releases for updates. */
    data object CheckForUpdates : MainUiIntent

    /** Emitted when the user chooses to download and install an available update. */
    data object StartUpdateDownload : MainUiIntent

    /** Emitted when the user cancels an in-progress update download. */
    data object CancelUpdateDownload : MainUiIntent

    /** Emitted to show the in-app update dialog from Settings. */
    data object ShowUpdateDialog : MainUiIntent

    /** Emitted to dismiss the in-app update dialog without discarding discovered release status. */
    data object DismissUpdateDialog : MainUiIntent

    /** Emitted when the user taps Install (or retries after granting unknown-sources permission). */
    data object RequestInstallUpdate : MainUiIntent

    /** Emitted once the Android package installer intent has been launched. */
    data object ClearPendingInstall : MainUiIntent
}
