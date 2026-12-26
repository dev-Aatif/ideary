package com.ideary.app.core.data.repository

import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.DefaultTimeProvider
import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.Note
import kotlinx.coroutines.CancellationException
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

    override suspend fun createNote(content: String): Result<Note> =
        createNote(content, isTask = false)

    override suspend fun createNote(content: String, isTask: Boolean): Result<Note> = withContext(ioDispatcher) {
        runSuspendCatching {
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
                        isPinned = false,
                        isTask = isTask,
                        isCompleted = false,
                        isArchived = false
                    )
                    val generatedId = noteDao.insertNote(entity)
                    Note(
                        id = generatedId,
                        content = content,
                        createdAt = createdAt,
                        isPinned = false,
                        isTask = isTask,
                        isCompleted = false,
                        isArchived = false
                    )
                }
            }
        }
    }

    override suspend fun updateNote(id: Long, content: String): Result<Note> = withContext(ioDispatcher) {
        runSuspendCatching {
            if (id <= 0L) {
                throw NoSuchElementException("Invalid note id: $id")
            }
            when (val validation = validator.validate(content)) {
                is ValidationResult.BlankContent -> {
                    throw IllegalArgumentException("Note content cannot be blank")
                }
                is ValidationResult.ExceedsLength -> {
                    throw IllegalArgumentException("Note content exceeds ${validation.maxLength} characters limit: ${validation.currentLength}")
                }
                is ValidationResult.Valid -> {
                    val existing = noteDao.getNoteById(id)
                        ?: throw NoSuchElementException("Note with id $id not found")
                    val updated = existing.copy(content = content)
                    val rowsUpdated = noteDao.updateNote(updated)
                    if (rowsUpdated == 0) {
                        throw NoSuchElementException("Note with id $id not found")
                    }
                    updated.toDomain()
                }
            }
        }
    }

    override suspend fun togglePin(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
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

    override suspend fun toggleCompleted(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            if (id <= 0L) {
                throw NoSuchElementException("Invalid note id: $id")
            }
            val rowsUpdated = noteDao.toggleCompleted(id)
            if (rowsUpdated == 0) {
                throw NoSuchElementException("Note with id $id not found")
            }
            Unit
        }
    }

    override suspend fun setArchived(id: Long, isArchived: Boolean): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            if (id <= 0L) {
                throw NoSuchElementException("Invalid note id: $id")
            }
            val rowsUpdated = noteDao.setArchivedState(id, isArchived)
            if (rowsUpdated == 0) {
                throw NoSuchElementException("Note with id $id not found")
            }
            Unit
        }
    }

    override suspend fun deleteNote(id: Long): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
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
        runSuspendCatching {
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
        runSuspendCatching {
            noteDao.deleteAllNotes()
            Unit
        }
    }

    /**
     * Executes [block] returning a [Result], rethrowing [CancellationException] so
     * structured coroutine cancellation is never swallowed as a domain failure.
     */
    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
