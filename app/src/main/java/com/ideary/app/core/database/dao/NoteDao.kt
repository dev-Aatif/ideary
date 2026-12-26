package com.ideary.app.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ideary.app.core.database.entity.NoteEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room Data Access Object (DAO) for the `notes` table.
 */
@Dao
interface NoteDao {

    /**
     * Observes all notes ordered with pinned notes first, then newest first, with ID tie-breaking.
     * Room automatically triggers a new emission whenever the `notes` table changes.
     */
    @Query("SELECT * FROM notes ORDER BY is_pinned DESC, created_at DESC, id DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    /**
     * Retrieves a single note by its primary key ID.
     */
    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Long): NoteEntity?

    /**
     * Inserts a note into the database. Returns the generated row ID.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    /**
     * Updates an existing note. Returns number of updated rows.
     */
    @Update
    suspend fun updateNote(note: NoteEntity): Int

    /**
     * Atomically toggles the pinned status directly in SQLite.
     * Returns the number of affected rows (1 if found, 0 if not found).
     */
    @Query("UPDATE notes SET is_pinned = CASE WHEN is_pinned = 1 THEN 0 ELSE 1 END WHERE id = :id")
    suspend fun togglePin(id: Long): Int

    /**
     * Explicitly sets the pinned state for a specific note.
     */
    @Query("UPDATE notes SET is_pinned = :isPinned WHERE id = :id")
    suspend fun setPinnedState(id: Long, isPinned: Boolean): Int

    /**
     * Atomically toggles the completed status of a task directly in SQLite.
     */
    @Query("UPDATE notes SET is_completed = CASE WHEN is_completed = 1 THEN 0 ELSE 1 END WHERE id = :id")
    suspend fun toggleCompleted(id: Long): Int

    /**
     * Explicitly sets the archived state for a specific note or task.
     */
    @Query("UPDATE notes SET is_archived = :isArchived WHERE id = :id")
    suspend fun setArchivedState(id: Long, isArchived: Boolean): Int

    /**
     * Deletes a note entity. Returns number of deleted rows.
     */
    @Delete
    suspend fun deleteNote(note: NoteEntity): Int

    /**
     * Deletes a note by its primary key ID.
     */
    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long): Int

    /**
     * Deletes all notes from the table.
     */
    @Query("DELETE FROM notes")
    suspend fun deleteAllNotes(): Int

    /**
     * Counts the total number of notes currently persisted.
     */
    @Query("SELECT COUNT(*) FROM notes")
    suspend fun countNotes(): Int
}
