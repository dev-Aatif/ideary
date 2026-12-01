package com.ideary.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ideary.app.core.model.Note

/**
 * Room database entity mapping to the SQLite `notes` table.
 *
 * Includes a composite index on [is_pinned, created_at] to accelerate reactive stream sorting.
 */
@Entity(
    tableName = "notes",
    indices = [
        Index(
            name = "idx_notes_pinned_created",
            value = ["is_pinned", "created_at"]
        )
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean = false
) {
    /**
     * Converts this database entity to an immutable domain [Note].
     */
    fun toDomain(): Note = Note(
        id = id,
        content = content,
        createdAt = createdAt,
        isPinned = isPinned
    )

    companion object {
        /**
         * Creates a database [NoteEntity] from a domain [Note].
         */
        fun fromDomain(note: Note): NoteEntity = NoteEntity(
            id = note.id,
            content = note.content,
            createdAt = note.createdAt,
            isPinned = note.isPinned
        )
    }
}

/**
 * Extension mapper from [NoteEntity] to domain [Note].
 */
fun NoteEntity.asExternalModel(): Note = toDomain()

/**
 * Extension mapper from domain [Note] to database [NoteEntity].
 */
fun Note.asEntity(): NoteEntity = NoteEntity.fromDomain(this)
