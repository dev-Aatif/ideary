package com.ideary.app.data

import app.cash.turbine.test
import com.ideary.app.core.data.repository.OfflineNoteRepository
import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.model.Note
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * In-memory test fake for [NoteDao] simulating SQLite behavior and reactive Flow emissions.
 */
class FakeNoteDao : NoteDao {
    private val notesMap = mutableMapOf<Long, NoteEntity>()
    private val notesFlow = MutableStateFlow<List<NoteEntity>>(emptyList())
    private var nextId = 1L

    private fun updateStream() {
        val sorted = notesMap.values.sortedWith(
            compareByDescending<NoteEntity> { it.isPinned }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
        )
        notesFlow.value = sorted
    }

    override fun observeAllNotes(): Flow<List<NoteEntity>> = notesFlow

    override suspend fun getNoteById(id: Long): NoteEntity? = notesMap[id]

    override suspend fun insertNote(note: NoteEntity): Long {
        val id = if (note.id == 0L) nextId++ else note.id
        val entity = note.copy(id = id)
        notesMap[id] = entity
        updateStream()
        return id
    }

    override suspend fun updateNote(note: NoteEntity): Int {
        return if (notesMap.containsKey(note.id)) {
            notesMap[note.id] = note
            updateStream()
            1
        } else {
            0
        }
    }

    override suspend fun togglePin(id: Long): Int {
        val existing = notesMap[id] ?: return 0
        notesMap[id] = existing.copy(isPinned = !existing.isPinned)
        updateStream()
        return 1
    }

    override suspend fun setPinnedState(id: Long, isPinned: Boolean): Int {
        val existing = notesMap[id] ?: return 0
        notesMap[id] = existing.copy(isPinned = isPinned)
        updateStream()
        return 1
    }

    override suspend fun toggleCompleted(id: Long): Int {
        val existing = notesMap[id] ?: return 0
        notesMap[id] = existing.copy(isCompleted = !existing.isCompleted)
        updateStream()
        return 1
    }

    override suspend fun setArchivedState(id: Long, isArchived: Boolean): Int {
        val existing = notesMap[id] ?: return 0
        notesMap[id] = existing.copy(isArchived = isArchived)
        updateStream()
        return 1
    }

    override suspend fun deleteNote(note: NoteEntity): Int = deleteNoteById(note.id)

    override suspend fun deleteNoteById(id: Long): Int {
        val removed = notesMap.remove(id) != null
        if (removed) {
            updateStream()
            return 1
        }
        return 0
    }

    override suspend fun deleteAllNotes(): Int {
        val count = notesMap.size
        notesMap.clear()
        updateStream()
        return count
    }

    override suspend fun countNotes(): Int = notesMap.size
}

/**
 * Deterministic [TimeProvider] fake for controlling creation timestamps in tests.
 */
class FakeTimeProvider(var time: Long = 1000L) : TimeProvider {
    override fun currentTimeMillis(): Long = time
}

/**
 * Pure JVM automated unit tests for [OfflineNoteRepository].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OfflineNoteRepositoryTest {

    private lateinit var fakeDao: FakeNoteDao
    private lateinit var fakeTimeProvider: FakeTimeProvider
    private lateinit var repository: OfflineNoteRepository
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        fakeDao = FakeNoteDao()
        fakeTimeProvider = FakeTimeProvider(1000L)
        repository = OfflineNoteRepository(
            noteDao = fakeDao,
            ioDispatcher = testDispatcher,
            validator = DefaultNoteValidator(),
            timeProvider = fakeTimeProvider
        )
    }

    @Test
    fun createNote_validContent_insertsAndEmitsToObserveNotes() = runTest(testDispatcher) {
        val result = repository.createNote("Valid idea content")

        assertTrue(result.isSuccess)
        val created = result.getOrNull()
        assertNotNull(created)
        assertEquals(1L, created?.id)
        assertEquals("Valid idea content", created?.content)
        assertEquals(1000L, created?.createdAt)
        assertFalse(created?.isPinned ?: true)

        val stream = repository.observeNotes().first()
        assertEquals(1, stream.size)
        assertEquals(created, stream[0])
    }

    @Test
    fun createNote_blankContent_returnsFailureAndDoesNotInsert() = runTest(testDispatcher) {
        val result = repository.createNote("   \t   ")

        assertTrue(result.isFailure)
        val stream = repository.observeNotes().first()
        assertTrue(stream.isEmpty())
    }

    @Test
    fun createNote_exceedsLength_returnsFailureAndDoesNotInsert() = runTest(testDispatcher) {
        val text301 = "a".repeat(301)
        val result = repository.createNote(text301)

        assertTrue(result.isFailure)
        val stream = repository.observeNotes().first()
        assertTrue(stream.isEmpty())
    }

    @Test
    fun createNote_sequentialSubmissions_generatesMonotonicIdsAndAscendingTimestamps() = runTest(testDispatcher) {
        fakeTimeProvider.time = 1000L
        val note1 = repository.createNote("First thought").getOrThrow()

        fakeTimeProvider.time = 2000L
        val note2 = repository.createNote("Second thought").getOrThrow()

        fakeTimeProvider.time = 3000L
        val note3 = repository.createNote("Third thought").getOrThrow()

        assertTrue(note1.id < note2.id)
        assertTrue(note2.id < note3.id)
        assertTrue(note1.createdAt < note2.createdAt)
        assertTrue(note2.createdAt < note3.createdAt)

        // Stream order is newest first: note3, note2, note1
        val stream = repository.observeNotes().first()
        assertEquals(listOf(note3.id, note2.id, note1.id), stream.map { it.id })
    }

    @Test
    fun createNote_unicodeAndEmojis_persistsContentVerbatim() = runTest(testDispatcher) {
        val unicodeText = "💡 Idea with multi-byte chars & emojis: 🚀 🎯 € ¥"
        val created = repository.createNote(unicodeText).getOrThrow()

        val fetched = repository.getNoteById(created.id)
        assertNotNull(fetched)
        assertEquals(unicodeText, fetched?.content)
    }

    @Test
    fun getNoteById_existingNote_returnsDomainNote() = runTest(testDispatcher) {
        val created = repository.createNote("Target note").getOrThrow()
        val fetched = repository.getNoteById(created.id)

        assertNotNull(fetched)
        assertEquals(created.id, fetched?.id)
        assertEquals(created.content, fetched?.content)
        assertEquals(created.createdAt, fetched?.createdAt)
        assertEquals(created.isPinned, fetched?.isPinned)
    }

    @Test
    fun getNoteById_nonExistentId_returnsNull() = runTest(testDispatcher) {
        val fetched = repository.getNoteById(99999L)
        assertNull(fetched)
    }

    @Test
    fun getNoteById_zeroOrNegativeId_returnsNull() = runTest(testDispatcher) {
        assertNull(repository.getNoteById(0L))
        assertNull(repository.getNoteById(-1L))
        assertNull(repository.getNoteById(Long.MIN_VALUE))
    }

    @Test
    fun togglePin_unpinnedNote_becomesPinnedAndMovesToTop() = runTest(testDispatcher) {
        fakeTimeProvider.time = 1000L
        val note1 = repository.createNote("Note 1").getOrThrow()

        fakeTimeProvider.time = 2000L
        val note2 = repository.createNote("Note 2").getOrThrow()

        // Initially Note 2 is at top because newer
        var stream = repository.observeNotes().first()
        assertEquals(listOf(note2.id, note1.id), stream.map { it.id })

        // Pin Note 1 -> Note 1 becomes pinned and moves to top
        val pinResult = repository.togglePin(note1.id)
        assertTrue(pinResult.isSuccess)

        stream = repository.observeNotes().first()
        assertEquals(listOf(note1.id, note2.id), stream.map { it.id })
        assertTrue(stream[0].isPinned)
        assertFalse(stream[1].isPinned)
    }

    @Test
    fun togglePin_pinnedNote_becomesUnpinnedAndDrops() = runTest(testDispatcher) {
        fakeTimeProvider.time = 1000L
        val note1 = repository.createNote("Older note").getOrThrow()

        fakeTimeProvider.time = 2000L
        val note2 = repository.createNote("Newer note").getOrThrow()

        repository.togglePin(note1.id)
        var stream = repository.observeNotes().first()
        assertEquals(listOf(note1.id, note2.id), stream.map { it.id })

        // Unpin note 1 -> Note 2 returns to top
        val unpinResult = repository.togglePin(note1.id)
        assertTrue(unpinResult.isSuccess)

        stream = repository.observeNotes().first()
        assertEquals(listOf(note2.id, note1.id), stream.map { it.id })
        assertFalse(stream[0].isPinned)
        assertFalse(stream[1].isPinned)
    }

    @Test
    fun togglePin_nonExistentId_returnsFailure() = runTest(testDispatcher) {
        val result = repository.togglePin(99999L)
        assertTrue(result.isFailure)
    }

    @Test
    fun togglePin_zeroOrNegativeId_returnsFailure() = runTest(testDispatcher) {
        assertTrue(repository.togglePin(0L).isFailure)
        assertTrue(repository.togglePin(-1L).isFailure)
    }

    @Test
    fun togglePin_rapidAlternationParity_evenTogglesRestoresOriginalState() = runTest(testDispatcher) {
        val note = repository.createNote("Parity test note").getOrThrow()
        assertFalse(note.isPinned)

        // 10 toggles (even) -> should return to original false
        repeat(10) { iteration ->
            val result = repository.togglePin(note.id)
            assertTrue(result.isSuccess)
            val expectedPinned = (iteration % 2 == 0)
            assertEquals(expectedPinned, repository.getNoteById(note.id)?.isPinned)
        }

        assertFalse(repository.getNoteById(note.id)!!.isPinned)

        // 11th toggle -> pinned
        repository.togglePin(note.id)
        assertTrue(repository.getNoteById(note.id)!!.isPinned)
    }

    @Test
    fun deleteNote_existingNote_removesFromStorageAndEmitsEmpty() = runTest(testDispatcher) {
        val note = repository.createNote("Delete candidate").getOrThrow()
        assertEquals(1, repository.observeNotes().first().size)

        val deleteResult = repository.deleteNote(note.id)
        assertTrue(deleteResult.isSuccess)

        val stream = repository.observeNotes().first()
        assertTrue(stream.isEmpty())
        assertNull(repository.getNoteById(note.id))
    }

    @Test
    fun deleteNote_nonExistentId_returnsFailure() = runTest(testDispatcher) {
        val result = repository.deleteNote(88888L)
        assertTrue(result.isFailure)
    }

    @Test
    fun deleteNote_zeroOrNegativeId_returnsFailure() = runTest(testDispatcher) {
        assertTrue(repository.deleteNote(0L).isFailure)
        assertTrue(repository.deleteNote(-50L).isFailure)
    }

    @Test
    fun deleteNote_duplicateDelete_returnsFailure() = runTest(testDispatcher) {
        val note = repository.createNote("Delete twice").getOrThrow()
        assertTrue(repository.deleteNote(note.id).isSuccess)
        assertTrue(repository.deleteNote(note.id).isFailure)
    }

    @Test
    fun restoreNote_deletedNote_restoresExactNoteWithOriginalIdAndPinState() = runTest(testDispatcher) {
        val original = repository.createNote("Restore me").getOrThrow()
        repository.togglePin(original.id)
        val pinnedOriginal = repository.getNoteById(original.id)!!
        assertTrue(pinnedOriginal.isPinned)

        repository.deleteNote(original.id)
        assertTrue(repository.observeNotes().first().isEmpty())

        val restoreResult = repository.restoreNote(pinnedOriginal)
        assertTrue(restoreResult.isSuccess)

        val restored = repository.getNoteById(original.id)
        assertNotNull(restored)
        assertEquals(original.id, restored?.id)
        assertEquals("Restore me", restored?.content)
        assertEquals(original.createdAt, restored?.createdAt)
        assertTrue(restored!!.isPinned)
    }

    @Test
    fun restoreNote_alreadyExistingNote_returnsFailure() = runTest(testDispatcher) {
        val note = repository.createNote("Active note").getOrThrow()
        val result = repository.restoreNote(note)
        assertTrue(result.isFailure)
    }

    @Test
    fun restoreNote_invalidId_returnsFailure() = runTest(testDispatcher) {
        val invalidNote = Note(id = 0L, content = "Invalid", createdAt = 1000L)
        val result = repository.restoreNote(invalidNote)
        assertTrue(result.isFailure)
    }

    @Test
    fun observeNotes_emitsUpdatesReactivelyOnEveryMutation() = runTest(testDispatcher) {
        repository.observeNotes().test {
            // Initial empty emission
            assertEquals(emptyList<Note>(), awaitItem())

            // Create note
            val note1 = repository.createNote("Thought 1").getOrThrow()
            val emission1 = awaitItem()
            assertEquals(1, emission1.size)
            assertEquals(note1.id, emission1[0].id)

            // Create second note
            val note2 = repository.createNote("Thought 2").getOrThrow()
            val emission2 = awaitItem()
            assertEquals(2, emission2.size)
            assertEquals(listOf(note2.id, note1.id), emission2.map { it.id })

            // Pin first note
            repository.togglePin(note1.id)
            val emission3 = awaitItem()
            assertEquals(listOf(note1.id, note2.id), emission3.map { it.id })
            assertTrue(emission3[0].isPinned)

            // Delete note 2
            repository.deleteNote(note2.id)
            val emission4 = awaitItem()
            assertEquals(listOf(note1.id), emission4.map { it.id })

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun deleteAll_clearsAllNotesFromStorage() = runTest(testDispatcher) {
        repository.createNote("Thought 1")
        repository.createNote("Thought 2")
        repository.createNote("Thought 3")
        assertEquals(3, repository.observeNotes().first().size)

        val result = repository.deleteAll()
        assertTrue(result.isSuccess)
        assertTrue(repository.observeNotes().first().isEmpty())
    }

    @Test(expected = CancellationException::class)
    fun createNote_cancellationException_isRethrownAndNotSwallowed() = runTest(testDispatcher) {
        val cancellingDao = object : NoteDao by fakeDao {
            override suspend fun insertNote(note: NoteEntity): Long {
                throw CancellationException("Coroutine cancelled")
            }
        }
        val repoWithCancellingDao = OfflineNoteRepository(
            noteDao = cancellingDao,
            ioDispatcher = testDispatcher,
            validator = DefaultNoteValidator(),
            timeProvider = fakeTimeProvider
        )

        repoWithCancellingDao.createNote("Should rethrow cancellation")
    }

    @Test
    fun updateNote_validContent_updatesContentAndPreservesTimestampAndPin() = runTest(testDispatcher) {
        fakeTimeProvider.time = 5000L
        val created = repository.createNote("Initial typo").getOrThrow()
        repository.togglePin(created.id).getOrThrow()

        val updateResult = repository.updateNote(created.id, "Corrected idea")
        assertTrue(updateResult.isSuccess)
        val updated = updateResult.getOrThrow()
        assertEquals(created.id, updated.id)
        assertEquals("Corrected idea", updated.content)
        assertEquals(5000L, updated.createdAt)
        assertTrue(updated.isPinned)

        val fetched = repository.getNoteById(created.id)
        assertEquals("Corrected idea", fetched?.content)
        assertTrue(fetched!!.isPinned)
    }

    @Test
    fun updateNote_blankOverflowOrMissing_returnsFailure() = runTest(testDispatcher) {
        val created = repository.createNote("Valid").getOrThrow()

        assertTrue(repository.updateNote(created.id, "   ").isFailure)
        assertTrue(repository.updateNote(created.id, "x".repeat(301)).isFailure)
        assertTrue(repository.updateNote(99999L, "Updated").isFailure)
        assertEquals("Valid", repository.getNoteById(created.id)?.content)
    }

    @Test
    fun createTask_setsIsTaskTrueAndDefaultIncompleteUnarchived() = runTest(testDispatcher) {
        val task = repository.createNote("Ship v2", isTask = true).getOrThrow()

        assertTrue(task.isTask)
        assertFalse(task.isCompleted)
        assertFalse(task.isArchived)
        val fetched = repository.getNoteById(task.id)
        assertNotNull(fetched)
        assertTrue(fetched!!.isTask)
    }

    @Test
    fun toggleCompleted_and_setArchived_persistAndHandleMissingIds() = runTest(testDispatcher) {
        val task = repository.createNote("Verify migration", isTask = true).getOrThrow()

        assertTrue(repository.toggleCompleted(task.id).isSuccess)
        assertTrue(repository.getNoteById(task.id)!!.isCompleted)

        assertTrue(repository.toggleCompleted(task.id).isSuccess)
        assertFalse(repository.getNoteById(task.id)!!.isCompleted)

        assertTrue(repository.setArchived(task.id, isArchived = true).isSuccess)
        assertTrue(repository.getNoteById(task.id)!!.isArchived)

        assertTrue(repository.setArchived(task.id, isArchived = false).isSuccess)
        assertFalse(repository.getNoteById(task.id)!!.isArchived)

        assertTrue(repository.toggleCompleted(99999L).isFailure)
        assertTrue(repository.setArchived(99999L, isArchived = true).isFailure)
    }
}
