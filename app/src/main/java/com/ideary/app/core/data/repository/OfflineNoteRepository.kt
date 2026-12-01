package com.ideary.app.core.data.repository

import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.DefaultTimeProvider
import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.Note
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Offline-first implementation of [NoteRepository] backed by Room SQLite database.
 * Guarantees main-thread safety by executing database operations on [ioDispatcher].
 */
class OfflineNoteRepository(
    private val noteDao: NoteDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val validator: NoteValidator = DefaultNoteValidator(),
    private val timeProvider: TimeProvider = DefaultTimeProvider()
) : NoteRepository {

    override fun observeNotes(): Flow<List<Note>> {
        return noteDao.observeAllNotes()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)
    }

    override suspend fun getNoteById(id: Long): Note? = withContext(ioDispatcher) {
        if (id <= 0L) return@withContext null
        noteDao.getNoteById(id)?.toDomain()
    }

    override suspend fun createNote(content: String): Result<Note> = withContext(ioDispatcher) {
        runCatching {
            when (val validation = validator.validate(content)) {
                is ValidationResult.BlankContent -> {
                    throw IllegalArgumentException("Note content cannot be blank")
                }
                is ValidationResult.ExceedsLength -> {
                    throw IllegalArgumentException("Note content exceeds ${validation.maxLength} characters limit: ${validation.currentLength}")
                }
                is ValidationResult.Valid -> {
                    val createdAt = timeProvider.currentTimeMillis()
                    val entity = NoteEntity(
                        id = 0L,
                        content = content,
                        createdAt = createdAt,
                        isPinned = false
                    )
                    val generatedId = noteDao.insertNote(entity)
                    Note(
                        id = generatedId,
                        content = content,
                        createdAt = createdAt,
                        isPinned = false
                    )
                }
            }
        }
    }

    override suspend fun togglePin(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            if (id <= 0L) {
                throw NoSuchElementException("Invalid note id: $id")
            }
            val rowsUpdated = noteDao.togglePin(id)
            if (rowsUpdated == 0) {
                throw NoSuchElementException("Note with id $id not found")
            }
            Unit
        }
    }

    override suspend fun deleteNote(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            if (id <= 0L) {
                throw NoSuchElementException("Invalid note id: $id")
            }
            val rowsDeleted = noteDao.deleteNoteById(id)
            if (rowsDeleted == 0) {
                throw NoSuchElementException("Note with id $id not found")
            }
            Unit
        }
    }

    override suspend fun restoreNote(note: Note): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            if (note.id <= 0L) {
                throw IllegalArgumentException("Invalid note id for restore: ${note.id}")
            }
            if (noteDao.getNoteById(note.id) != null) {
                throw IllegalStateException("Note with id ${note.id} already exists")
            }
            val entity = NoteEntity.fromDomain(note)
            noteDao.insertNote(entity)
            Unit
        }
    }

    override suspend fun deleteAll(): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            noteDao.deleteAllNotes()
            Unit
        }
    }
}
