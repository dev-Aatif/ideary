package com.ideary.app.presentation.state

import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ThemeMode

/**
 * Sealed hierarchy of all user actions and intents emitted from the presentation layer.
 */
sealed interface MainUiIntent {
    /** Emitted continuously as user types in the bottom input bar. */
    data class UpdateInput(val text: String) : MainUiIntent

    /** Emitted when the user taps the send button or submits the current draft. */
    data object SubmitNote : MainUiIntent

    /** Emitted when user toggles the pinned status of a note by ID. */
    data class TogglePin(val noteId: Long) : MainUiIntent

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
}
