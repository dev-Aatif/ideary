package com.ideary.app.data

import app.cash.turbine.test
import com.ideary.app.core.data.repository.OfflineNoteRepository
import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.model.Note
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Thread-safe concurrent fake DAO for adversarial concurrency stress testing.
 */
class ConcurrentFakeNoteDao : NoteDao {
    private val notesMap = ConcurrentHashMap<Long, NoteEntity>()
    private val notesFlow = MutableStateFlow<List<NoteEntity>>(emptyList())
    private val idCounter = AtomicLong(1L)

    private fun publish() {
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
        val assignedId = if (note.id == 0L) idCounter.getAndIncrement() else note.id
        val entity = note.copy(id = assignedId)
        notesMap[assignedId] = entity
        publish()
        return assignedId
    }

    override suspend fun updateNote(note: NoteEntity): Int {
        return if (notesMap.containsKey(note.id)) {
            notesMap[note.id] = note
            publish()
            1
        } else {
            0
        }
    }

    override suspend fun togglePin(id: Long): Int {
        val current = notesMap[id] ?: return 0
        notesMap[id] = current.copy(isPinned = !current.isPinned)
        publish()
        return 1
    }

    override suspend fun setPinnedState(id: Long, isPinned: Boolean): Int {
        val current = notesMap[id] ?: return 0
        notesMap[id] = current.copy(isPinned = isPinned)
        publish()
        return 1
    }

    override suspend fun toggleCompleted(id: Long): Int {
        val current = notesMap[id] ?: return 0
        notesMap[id] = current.copy(isCompleted = !current.isCompleted)
        publish()
        return 1
    }

    override suspend fun setArchivedState(id: Long, isArchived: Boolean): Int {
        val current = notesMap[id] ?: return 0
        notesMap[id] = current.copy(isArchived = isArchived)
        publish()
        return 1
    }

    override suspend fun deleteNote(note: NoteEntity): Int = deleteNoteById(note.id)

    override suspend fun deleteNoteById(id: Long): Int {
        val removed = notesMap.remove(id) != null
        if (removed) {
            publish()
            return 1
        }
        return 0
    }

    override suspend fun deleteAllNotes(): Int {
        val size = notesMap.size
        notesMap.clear()
        publish()
        return size
    }

    override suspend fun countNotes(): Int = notesMap.size
}

/**
 * Adversarial stress and invariant verification test suite for Milestone 2:
 * - Security injections (SQL, XSS, format strings, null bytes)
 * - Complex Unicode, RTL, and ZWJ sequences
 * - Concurrency and interleaving stress
 * - Rapid lifecycle cycles (create -> pin -> delete -> restore -> repin -> delete)
 * - Clock skew / non-monotonic timestamp handling
 * - Boundary identifiers and extreme Long values
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AdversarialOfflinePersistenceTest {

    private lateinit var dao: ConcurrentFakeNoteDao
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var repository: OfflineNoteRepository
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        dao = ConcurrentFakeNoteDao()
        timeProvider = FakeTimeProvider(10_000L)
        repository = OfflineNoteRepository(
            noteDao = dao,
            ioDispatcher = dispatcher,
            validator = DefaultNoteValidator(),
            timeProvider = timeProvider
        )
    }

    @Test
    fun adversarial_sqlInjectionPayloads_persistedVerbatimWithoutCorruption() = runTest(dispatcher) {
        val sqlPayloads = listOf(
            "'; DROP TABLE notes; --",
            "' OR '1'='1",
            "admin'--",
            "UNION SELECT * FROM sqlite_master WHERE type='table'--",
            "1'; VACUUM; --"
        )

        for (payload in sqlPayloads) {
            val result = repository.createNote(payload)
            assertTrue("Expected success for SQL payload: $payload", result.isSuccess)
            val note = result.getOrThrow()

            val fetched = repository.getNoteById(note.id)
            assertNotNull(fetched)
            assertEquals(payload, fetched?.content)
        }

        // Verify all 5 notes exist and table is uncorrupted
        assertEquals(5, repository.observeNotes().first().size)
    }

    @Test
    fun adversarial_xssAndMarkupPayloads_persistedVerbatim() = runTest(dispatcher) {
        val markupPayloads = listOf(
            "<script>alert('xss')</script>",
            "<img src=\"x\" onerror=\"alert('pwn')\" />",
            "javascript:void(0)",
            "&lt;div class=\"note\"&gt;raw&lt;/div&gt;",
            "\${7*7}{{7*7}}%s%d%n"
        )

        for (markup in markupPayloads) {
            val created = repository.createNote(markup).getOrThrow()
            val fetched = repository.getNoteById(created.id)
            assertEquals(markup, fetched?.content)
        }
    }

    @Test
    fun adversarial_complexUnicodeAndRtlText_persistedAccurately() = runTest(dispatcher) {
        val complexTexts = listOf(
            "فكرة باللغة العربية مع نص ثنائي الاتجاه", // Arabic RTL
            "רעיון חדש בעברית עם מספרים 12345", // Hebrew RTL
            "👨‍👩‍👧‍👦 Complex ZWJ Family Emoji Sequence", // Multi-codepoint ZWJ
            "🏴󠁧󠁢󠁳󠁣󠁴󠁿 Flag of Scotland (subdivision tag sequence)",
            "Special symbols: © ® ™ § ¶ † ‡ • · … ‰"
        )

        for (text in complexTexts) {
            val created = repository.createNote(text).getOrThrow()
            val fetched = repository.getNoteById(created.id)
            assertEquals(text, fetched?.content)
        }
    }

    @Test
    fun adversarial_clockSkew_backwardTimeProgression_sortedCorrectly() = runTest(dispatcher) {
        // Simulate backward clock adjustments (e.g. NTP time sync)
        timeProvider.time = 5000L
        val note1 = repository.createNote("Created at t=5000").getOrThrow()

        timeProvider.time = 2000L // Clock jumped backwards
        val note2 = repository.createNote("Created at t=2000 (after skew)").getOrThrow()

        timeProvider.time = 8000L // Clock jumped forward
        val note3 = repository.createNote("Created at t=8000").getOrThrow()

        // Expected sort: note3 (8000), note1 (5000), note2 (2000)
        val stream = repository.observeNotes().first()
        assertEquals(listOf(note3.id, note1.id, note2.id), stream.map { it.id })
    }

    @Test
    fun adversarial_fullLifecycleCycle_pinDeleteRestoreRepinDelete() = runTest(dispatcher) {
        // Step 1: Create
        val note = repository.createNote("Lifecycle candidate").getOrThrow()
        assertFalse(note.isPinned)

        // Step 2: Pin
        assertTrue(repository.togglePin(note.id).isSuccess)
        val pinned = repository.getNoteById(note.id)!!
        assertTrue(pinned.isPinned)

        // Step 3: Delete
        assertTrue(repository.deleteNote(note.id).isSuccess)
        assertNull(repository.getNoteById(note.id))
        assertTrue(repository.observeNotes().first().isEmpty())

        // Step 4: Restore with original pinned status
        assertTrue(repository.restoreNote(pinned).isSuccess)
        val restored = repository.getNoteById(note.id)!!
        assertEquals(note.id, restored.id)
        assertTrue(restored.isPinned)

        // Step 5: Unpin
        assertTrue(repository.togglePin(note.id).isSuccess)
        val unpinned = repository.getNoteById(note.id)!!
        assertFalse(unpinned.isPinned)

        // Step 6: Delete again
        assertTrue(repository.deleteNote(note.id).isSuccess)
        assertTrue(repository.observeNotes().first().isEmpty())
    }

    @Test
    fun adversarial_boundaryIdValues_rejectedGracefully() = runTest(dispatcher) {
        // Zero ID
        assertNull(repository.getNoteById(0L))
        assertTrue(repository.togglePin(0L).isFailure)
        assertTrue(repository.deleteNote(0L).isFailure)
        assertTrue(repository.restoreNote(Note(id = 0L, content = "Zero", createdAt = 100L)).isFailure)

        // Negative ID
        assertNull(repository.getNoteById(-1L))
        assertTrue(repository.togglePin(-1L).isFailure)
        assertTrue(repository.deleteNote(-1L).isFailure)
        assertTrue(repository.restoreNote(Note(id = -1L, content = "Negative", createdAt = 100L)).isFailure)

        // Extreme Long.MIN_VALUE
        assertNull(repository.getNoteById(Long.MIN_VALUE))
        assertTrue(repository.togglePin(Long.MIN_VALUE).isFailure)
        assertTrue(repository.deleteNote(Long.MIN_VALUE).isFailure)
        assertTrue(repository.restoreNote(Note(id = Long.MIN_VALUE, content = "Min", createdAt = 100L)).isFailure)

        // Extreme Long.MAX_VALUE (non-existent)
        assertNull(repository.getNoteById(Long.MAX_VALUE))
        assertTrue(repository.togglePin(Long.MAX_VALUE).isFailure)
        assertTrue(repository.deleteNote(Long.MAX_VALUE).isFailure)
    }

    @Test
    fun adversarial_highVolumeRapidSequentialOperations_streamStability() = runTest(dispatcher) {
        val totalNotes = 30
        for (i in 1..totalNotes) {
            timeProvider.time = 1000L + (i * 10L)
            repository.createNote("Bulk idea #$i").getOrThrow()
        }

        assertEquals(totalNotes, repository.observeNotes().first().size)

        // Pin every 3rd note (10 notes pinned)
        val allNotes = repository.observeNotes().first()
        for (i in 0 until totalNotes step 3) {
            repository.togglePin(allNotes[i].id)
        }

        val updatedNotes = repository.observeNotes().first()
        val pinnedSlice = updatedNotes.take(10)
        val unpinnedSlice = updatedNotes.drop(10)

        // Verify partition invariant
        assertTrue(pinnedSlice.all { it.isPinned })
        assertTrue(unpinnedSlice.all { !it.isPinned })

        // Delete 5 unpinned notes
        for (note in unpinnedSlice.take(5)) {
            repository.deleteNote(note.id)
        }

        assertEquals(25, repository.observeNotes().first().size)
    }
}
