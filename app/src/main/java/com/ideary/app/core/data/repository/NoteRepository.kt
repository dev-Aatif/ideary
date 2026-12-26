package com.ideary.app.core.data.repository

import com.ideary.app.core.model.Note
import kotlinx.coroutines.flow.Flow

/**
 * Central repository interface for managing [Note] domain entities.
 */
interface NoteRepository {

    /**
     * Observes the continuous reactive stream of all notes,
     * ordered with pinned notes first, then sorted by newest first.
     */
    fun observeNotes(): Flow<List<Note>>

    /**
     * Alias for [observeNotes] matching stream terminology.
     */
    fun getNotesStream(): Flow<List<Note>> = observeNotes()

    /**
     * Fetches a note by its unique identifier, or null if not found.
     */
    suspend fun getNoteById(id: Long): Note?

    /**
     * Validates and creates a new note.
     *
     * @param content Raw text input.
     * @return [Result.success] with the created [Note], or [Result.failure] if invalid or persistence error.
     */
    suspend fun createNote(content: String): Result<Note>

    /**
     * Validates and creates a new note or task.
     *
     * @param content Raw text input.
     * @param isTask True to create an actionable task, false for a standard idea note.
     */
    suspend fun createNote(content: String, isTask: Boolean): Result<Note> = createNote(content)

    /**
     * Validates and updates the text content of an existing note while preserving its timestamp and pin state.
     *
     * @param id Note identifier.
     * @param content Updated raw text input.
     * @return [Result.success] with the updated [Note], or [Result.failure] if invalid or not found.
     */
    suspend fun updateNote(id: Long, content: String): Result<Note> =
        Result.failure(UnsupportedOperationException("updateNote not implemented"))

    /**
     * Toggles the pinned state of a note.
     *
     * @param id Note identifier.
     * @return [Result.success] if toggled, or [Result.failure] if note does not exist.
     */
    suspend fun togglePin(id: Long): Result<Unit>

    /**
     * Toggles the completed state of a task.
     *
     * @param id Note/task identifier.
     * @return [Result.success] if toggled, or [Result.failure] if note does not exist.
     */
    suspend fun toggleCompleted(id: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException("toggleCompleted not implemented"))

    /**
     * Updates the archived state of a note or task.
     *
     * @param id Note/task identifier.
     * @param isArchived True to move to archive, false to restore.
     */
    suspend fun setArchived(id: Long, isArchived: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("setArchived not implemented"))

    /**
     * Deletes a note by its identifier.
     *
     * @param id Note identifier.
     * @return [Result.success] if deleted, or [Result.failure] if note does not exist.
     */
    suspend fun deleteNote(id: Long): Result<Unit>

    /**
     * Restores a previously deleted note (e.g. for undo delete action).
     *
     * @param note The domain note to restore.
     * @return [Result.success] if restored, or [Result.failure] if note with same id already exists.
     */
    suspend fun restoreNote(note: Note): Result<Unit>

    /**
     * Deletes all notes from local storage.
     */
    suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
}
