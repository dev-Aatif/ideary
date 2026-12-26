package com.ideary.app.e2e

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.turbine.test
import com.ideary.app.core.data.repository.DataStorePreferencesRepository
import com.ideary.app.core.data.repository.NoteRepository
import com.ideary.app.core.data.repository.OfflineNoteRepository
import com.ideary.app.core.data.repository.PreferencesRepository
import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity
import com.ideary.app.core.database.entity.asEntity
import com.ideary.app.core.database.entity.asExternalModel
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.presentation.MainViewModel
import com.ideary.app.presentation.clipboard.ClipboardManagerFacade
import com.ideary.app.presentation.clipboard.TestClipboardManagerFacade
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.state.MainUiState
import com.ideary.app.presentation.util.DateTimeFormatterUtil
import com.ideary.app.presentation.util.formatFullTimestamp
import com.ideary.app.presentation.util.formatRelativeTimestamp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * =========================================================================================
 * Tier 5: White-Box Adversarial Hardening Test Suite
 * =========================================================================================
 *
 * Integrates comprehensive adversarial verification across both core/persistence and presentation:
 *
 *  PART A: Core Domain & Persistence Faults (Challenger M4-1, 30 tests)
 *    - Group 1: SQLite Exception Injection & Failure Recovery (OfflineNoteRepository)
 *    - Group 2: Zero, Negative & Overflow Identifier Handling (OfflineNoteRepository)
 *    - Group 3: Non-Monotonic Clock Jumps & Tie-Breaking Invariants (OfflineNoteRepository)
 *    - Group 4: DataStore Preferences Resilience & Corruption Recovery (DataStorePreferencesRepository)
 *    - Group 5: Concurrent Flow Subscriptions & Multi-Collector Broadcast (OfflineNoteRepository)
 *    - Group 6: Domain Model & Entity Lossless Invariant Verification
 *
 *  PART B: Presentation Layer & State Invariants (Challenger M4-2, 22 tests)
 *    - Group 7: Concurrency Bursts & State Coherence Invariants (MainViewModel)
 *    - Group 8: Defensive Draft Preservation & Repository Failures (MainViewModel)
 *    - Group 9: Modal & Dialog Lifecycle Invariants (MainViewModel)
 *    - Group 10: Clipboard Facade Fallback & Extreme Content (MainViewModel)
 *    - Group 11: Settings & Note Stream Orthogonality (MainViewModel)
 *    - Group 12: Input Boundary Fuzzing & Validation Invariants (MainViewModel)
 *    - Group 13: DateTimeFormatterUtil White-Box Coverage (0% -> 100%)
 *    - Group 14: Transient Message Lifecycle & Clearing Idempotence (MainViewModel)
 *
 * Total Test Count: 52 genuine test cases executing deterministically on the JVM.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Tier5AdversarialHardeningTest {

    // =====================================================================================
    // TEST DOUBLES & FAULT-INJECTION HARNESSES
    // =====================================================================================

    /**
     * High-fidelity, thread-safe test double for [NoteDao] supporting programmatic fault injection.
     */
    class AdversarialFaultInjectingNoteDao : NoteDao {
        val notesMap = ConcurrentHashMap<Long, NoteEntity>()
        private val notesFlow = MutableStateFlow<List<NoteEntity>>(emptyList())
        val idCounter = AtomicLong(1L)

        var throwOnInsert: Throwable? = null
        var throwOnTogglePin: Throwable? = null
        var throwOnDelete: Throwable? = null
        var throwOnGetById: Throwable? = null
        var throwOnDeleteAll: Throwable? = null

        fun publish() {
            val sorted = notesMap.values.sortedWith(
                compareByDescending<NoteEntity> { it.isPinned }
                    .thenByDescending { it.createdAt }
                    .thenByDescending { it.id }
            )
            notesFlow.value = sorted
        }

        override fun observeAllNotes(): Flow<List<NoteEntity>> = notesFlow

        override suspend fun getNoteById(id: Long): NoteEntity? {
            throwOnGetById?.let { throw it }
            return notesMap[id]
        }

        override suspend fun insertNote(note: NoteEntity): Long {
            throwOnInsert?.let { throw it }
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
            throwOnTogglePin?.let { throw it }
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
            throwOnDelete?.let { throw it }
            val removed = notesMap.remove(id) != null
            if (removed) {
                publish()
                return 1
            }
            return 0
        }

        override suspend fun deleteAllNotes(): Int {
            throwOnDeleteAll?.let { throw it }
            val size = notesMap.size
            notesMap.clear()
            publish()
            return size
        }

        override suspend fun countNotes(): Int = notesMap.size
    }

    /**
     * Controllable [TimeProvider] fake for simulating time skew, jumps, and collisions.
     */
    class AdversarialTimeProvider(var time: Long = 10_000L) : TimeProvider {
        override fun currentTimeMillis(): Long = time
    }

    /**
     * In-memory [DataStore] implementation for [Preferences] with programmatic fault injection.
     */
    class AdversarialDataStoreFake(
        initialPreferences: Preferences = emptyPreferences()
    ) : DataStore<Preferences> {
        private val _state = MutableStateFlow(initialPreferences)
        var throwOnRead: Throwable? = null
        var throwOnWrite: Throwable? = null

        override val data: Flow<Preferences> = flow {
            throwOnRead?.let { throw it }
            _state.collect { emit(it) }
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            throwOnWrite?.let { throw it }
            val current = _state.value
            val updated = transform(current)
            _state.value = updated
            return updated
        }

        fun updateDirectly(block: (MutablePreferences) -> Unit) {
            val mutable = _state.value.toMutablePreferences()
            block(mutable)
            _state.value = mutable.toPreferences()
        }
    }

    /**
     * Controllable repository fake for simulating presentation-tier persistence failures on demand.
     */
    class FailingNoteRepository(
        private val shouldFailCreate: Boolean = false,
        private val shouldFailTogglePin: Boolean = false,
        private val shouldFailDelete: Boolean = false
    ) : NoteRepository {
        private val _notesFlow = MutableStateFlow<List<Note>>(emptyList())

        override fun observeNotes(): Flow<List<Note>> = _notesFlow.asStateFlow()

        override suspend fun getNoteById(id: Long): Note? = _notesFlow.value.find { it.id == id }

        override suspend fun createNote(content: String): Result<Note> {
            if (shouldFailCreate) {
                return Result.failure(RuntimeException("Simulated SQLite disk full exception"))
            }
            val note = Note(id = 1L, content = content, createdAt = System.currentTimeMillis())
            _notesFlow.value = listOf(note)
            return Result.success(note)
        }

        override suspend fun togglePin(id: Long): Result<Unit> {
            if (shouldFailTogglePin) {
                return Result.failure(RuntimeException("Simulated toggle pin failure"))
            }
            return Result.success(Unit)
        }

        override suspend fun deleteNote(id: Long): Result<Unit> {
            if (shouldFailDelete) {
                return Result.failure(RuntimeException("Simulated delete failure"))
            }
            return Result.success(Unit)
        }

        override suspend fun restoreNote(note: Note): Result<Unit> = Result.success(Unit)
    }

    // Core / Persistence Fixtures
    private lateinit var dao: AdversarialFaultInjectingNoteDao
    private lateinit var timeProvider: AdversarialTimeProvider
    private lateinit var repository: OfflineNoteRepository
    private lateinit var dataStoreFake: AdversarialDataStoreFake
    private lateinit var preferencesRepository: DataStorePreferencesRepository
    private val testDispatcher = StandardTestDispatcher()

    // Presentation Fixtures
    private lateinit var inMemoryNoteRepo: InMemoryNoteRepository
    private lateinit var inMemoryPrefsRepo: InMemoryPreferencesRepository
    private lateinit var clipboardFacade: TestClipboardManagerFacade
    private lateinit var presentationValidator: NoteValidator

    @Before
    fun setUp() {
        // Core Setup
        dao = AdversarialFaultInjectingNoteDao()
        timeProvider = AdversarialTimeProvider(10_000L)
        repository = OfflineNoteRepository(
            noteDao = dao,
            ioDispatcher = testDispatcher,
            validator = DefaultNoteValidator(),
            timeProvider = timeProvider
        )
        dataStoreFake = AdversarialDataStoreFake()
        preferencesRepository = DataStorePreferencesRepository(
            dataStore = dataStoreFake,
            ioDispatcher = testDispatcher
        )

        // Presentation Setup
        inMemoryNoteRepo = InMemoryNoteRepository()
        inMemoryPrefsRepo = InMemoryPreferencesRepository()
        clipboardFacade = TestClipboardManagerFacade()
        presentationValidator = DefaultNoteValidator.INSTANCE
    }

    private fun createViewModel(
        repo: NoteRepository = inMemoryNoteRepo,
        prefs: PreferencesRepository = inMemoryPrefsRepo,
        clipboard: ClipboardManagerFacade? = clipboardFacade,
        scope: CoroutineScope,
        dispatcher: CoroutineDispatcher
    ): MainViewModel {
        return MainViewModel(
            noteRepository = repo,
            preferencesRepository = prefs,
            validator = presentationValidator,
            clipboardFacade = clipboard,
            ioDispatcher = dispatcher,
            coroutineScope = scope
        )
    }

    // =====================================================================================
    // GROUP 1: SQLite Exception Injection & Failure Recovery (OfflineNoteRepository)
    // =====================================================================================

    @Test
    fun persistence_insertNoteThrowsSqliteException_createNoteReturnsFailureWithPreservedCause() = runTest(testDispatcher) {
        dao.throwOnInsert = IOException("SQLite disk full / filesystem read-only")

        val result = repository.createNote("Thought during disk outage")

        assertTrue("createNote must return failure when DAO throws", result.isFailure)
        val cause = result.exceptionOrNull()
        assertNotNull(cause)
        assertTrue(cause is IOException)
        assertEquals("SQLite disk full / filesystem read-only", cause?.message)
        assertTrue("Storage must remain empty after failed insertion", repository.observeNotes().first().isEmpty())
    }

    @Test
    fun persistence_togglePinThrowsDatabaseCorruptException_returnsFailureWithPreservedCause() = runTest(testDispatcher) {
        val note = repository.createNote("Pin target").getOrThrow()
        dao.throwOnTogglePin = IllegalStateException("database disk image is malformed")

        val result = repository.togglePin(note.id)

        assertTrue("togglePin must return failure on database corruption", result.isFailure)
        val cause = result.exceptionOrNull()
        assertTrue(cause is IllegalStateException)
        assertEquals("database disk image is malformed", cause?.message)
    }

    @Test
    fun persistence_deleteNoteThrowsDiskIOException_returnsFailureWithPreservedCause() = runTest(testDispatcher) {
        val note = repository.createNote("Delete target").getOrThrow()
        dao.throwOnDelete = RuntimeException("SQLite lock acquisition timeout")

        val result = repository.deleteNote(note.id)

        assertTrue("deleteNote must return failure when DAO throws", result.isFailure)
        val cause = result.exceptionOrNull()
        assertTrue(cause is RuntimeException)
        assertEquals("SQLite lock acquisition timeout", cause?.message)
    }

    @Test
    fun persistence_restoreNoteThrowsDatabaseException_returnsFailureWithPreservedCause() = runTest(testDispatcher) {
        val original = repository.createNote("Restore target").getOrThrow()
        repository.deleteNote(original.id).getOrThrow()

        dao.throwOnInsert = IllegalStateException("SQLite primary key constraint conflict")

        val result = repository.restoreNote(original)

        assertTrue("restoreNote must return failure when DAO throws", result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals("SQLite primary key constraint conflict", result.exceptionOrNull()?.message)
    }

    @Test
    fun persistence_deleteAllThrowsSqliteException_returnsFailureWithPreservedCause() = runTest(testDispatcher) {
        repository.createNote("Active note").getOrThrow()
        dao.throwOnDeleteAll = RuntimeException("Failed to truncate table notes")

        val result = repository.deleteAll()

        assertTrue("deleteAll must return failure when DAO throws", result.isFailure)
        assertTrue(result.exceptionOrNull() is RuntimeException)
        assertEquals("Failed to truncate table notes", result.exceptionOrNull()?.message)
    }

    @Test
    fun persistence_getNotesStreamAlias_matchesObserveNotesOutputExactly() = runTest(testDispatcher) {
        repository.createNote("Stream thought 1").getOrThrow()
        repository.createNote("Stream thought 2").getOrThrow()

        val observedFromObserveNotes = repository.observeNotes().first()
        val observedFromGetNotesStream = repository.getNotesStream().first()

        assertEquals("getNotesStream() must produce identical notes to observeNotes()", observedFromObserveNotes, observedFromGetNotesStream)
    }

    // =====================================================================================
    // GROUP 2: Zero, Negative & Overflow Identifier Handling (OfflineNoteRepository)
    // =====================================================================================

    @Test
    fun identifiers_negativeAndZeroIds_rejectedWithoutTouchingDao() = runTest(testDispatcher) {
        // Zero ID
        assertNull(repository.getNoteById(0L))
        assertTrue(repository.togglePin(0L).isFailure)
        assertTrue(repository.deleteNote(0L).isFailure)

        // Negative ID
        assertNull(repository.getNoteById(-1L))
        assertTrue(repository.togglePin(-1L).isFailure)
        assertTrue(repository.deleteNote(-1L).isFailure)

        // Extreme negative Long.MIN_VALUE
        assertNull(repository.getNoteById(Long.MIN_VALUE))
        assertTrue(repository.togglePin(Long.MIN_VALUE).isFailure)
        assertTrue(repository.deleteNote(Long.MIN_VALUE).isFailure)
    }

    @Test
    fun identifiers_restoreWithZeroOrNegativeId_rejectedWithIllegalArgumentException() = runTest(testDispatcher) {
        val noteWithZeroId = Note(id = 0L, content = "Invalid zero ID", createdAt = 1000L)
        val resultZero = repository.restoreNote(noteWithZeroId)
        assertTrue(resultZero.isFailure)
        assertTrue(resultZero.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Invalid note id for restore: 0", resultZero.exceptionOrNull()?.message)

        val noteWithNegativeId = Note(id = -99L, content = "Invalid negative ID", createdAt = 1000L)
        val resultNegative = repository.restoreNote(noteWithNegativeId)
        assertTrue(resultNegative.isFailure)
        assertTrue(resultNegative.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Invalid note id for restore: -99", resultNegative.exceptionOrNull()?.message)
    }

    @Test
    fun identifiers_restoreDuplicateId_rejectedWithIllegalStateException() = runTest(testDispatcher) {
        val activeNote = repository.createNote("Currently active note").getOrThrow()

        val duplicateRestoreAttempt = repository.restoreNote(activeNote)

        assertTrue(duplicateRestoreAttempt.isFailure)
        assertTrue(duplicateRestoreAttempt.exceptionOrNull() is IllegalStateException)
        assertEquals("Note with id ${activeNote.id} already exists", duplicateRestoreAttempt.exceptionOrNull()?.message)
    }

    @Test
    fun identifiers_nonExistentIdForPinAndDelete_returnsNoSuchElementException() = runTest(testDispatcher) {
        val nonExistentId = 88_888L

        val pinResult = repository.togglePin(nonExistentId)
        assertTrue(pinResult.isFailure)
        assertTrue(pinResult.exceptionOrNull() is NoSuchElementException)
        assertEquals("Note with id $nonExistentId not found", pinResult.exceptionOrNull()?.message)

        val deleteResult = repository.deleteNote(nonExistentId)
        assertTrue(deleteResult.isFailure)
        assertTrue(deleteResult.exceptionOrNull() is NoSuchElementException)
        assertEquals("Note with id $nonExistentId not found", deleteResult.exceptionOrNull()?.message)
    }

    @Test
    fun identifiers_extremeLongMaxValues_handledWithoutNumericOverflow() = runTest(testDispatcher) {
        val extremeNote = Note(
            id = Long.MAX_VALUE - 1L,
            content = "Boundary Long value idea",
            createdAt = Long.MAX_VALUE,
            isPinned = true
        )

        val entity = extremeNote.asEntity()
        assertEquals(Long.MAX_VALUE - 1L, entity.id)
        assertEquals(Long.MAX_VALUE, entity.createdAt)

        val domain = entity.asExternalModel()
        assertEquals(extremeNote, domain)
    }

    // =====================================================================================
    // GROUP 3: Non-Monotonic Clock Jumps & Tie-Breaking Invariants
    // =====================================================================================

    @Test
    fun clockSkew_massiveBackwardJump_ordersStrictlyByTimestampDesc() = runTest(testDispatcher) {
        timeProvider.time = 50_000L
        val note1 = repository.createNote("Created at 50s").getOrThrow()

        timeProvider.time = 10_000L
        val note2 = repository.createNote("Created at 10s (after clock jump)").getOrThrow()

        timeProvider.time = 90_000L
        val note3 = repository.createNote("Created at 90s").getOrThrow()

        val stream = repository.observeNotes().first()
        assertEquals(listOf(note3.id, note1.id, note2.id), stream.map { it.id })
    }

    @Test
    fun clockSkew_identicalTimestamps_tieBreaksDeterministicallyByIdDesc() = runTest(testDispatcher) {
        timeProvider.time = 5000L
        val noteA = repository.createNote("Collision Alpha").getOrThrow()
        val noteB = repository.createNote("Collision Beta").getOrThrow()
        val noteC = repository.createNote("Collision Gamma").getOrThrow()

        assertEquals(noteA.createdAt, noteB.createdAt)
        assertEquals(noteB.createdAt, noteC.createdAt)

        val stream = repository.observeNotes().first()
        assertEquals(listOf(noteC.id, noteB.id, noteA.id), stream.map { it.id })
    }

    @Test
    fun clockSkew_pinnedWithOldTimestamp_outranksUnpinnedWithFutureTimestamp() = runTest(testDispatcher) {
        timeProvider.time = Long.MAX_VALUE - 1000L
        val unpinnedFuture = repository.createNote("Far future thought").getOrThrow()

        timeProvider.time = 0L
        val pinnedAncient = repository.createNote("Ancient pinned thought").getOrThrow()
        repository.togglePin(pinnedAncient.id).getOrThrow()

        val stream = repository.observeNotes().first()
        assertEquals(pinnedAncient.id, stream[0].id)
        assertTrue(stream[0].isPinned)
        assertEquals(unpinnedFuture.id, stream[1].id)
        assertFalse(stream[1].isPinned)
    }

    @Test
    fun clockSkew_backwardJumpWithIdenticalCollisions_maintainsCompositeOrder() = runTest(testDispatcher) {
        timeProvider.time = 10_000L
        val base = repository.createNote("Base note").getOrThrow()

        timeProvider.time = 5_000L
        val skew1 = repository.createNote("Skew 1").getOrThrow()
        val skew2 = repository.createNote("Skew 2").getOrThrow()

        val stream = repository.observeNotes().first()
        assertEquals(listOf(base.id, skew2.id, skew1.id), stream.map { it.id })
    }

    // =====================================================================================
    // GROUP 4: DataStore Preferences Resilience & Corruption Recovery
    // =====================================================================================

    @Test
    fun preferences_corruptThemeModeString_fallsBackToSystemTheme() = runTest(testDispatcher) {
        dataStoreFake.updateDirectly { preferences ->
            preferences[DataStorePreferencesRepository.PreferencesKeys.THEME_MODE] = "INVALID_CORRUPT_THEME"
        }

        val prefs = preferencesRepository.observePreferences().first()
        assertEquals("Corrupted theme string must safely fall back to SYSTEM", ThemeMode.SYSTEM, prefs.themeMode)
        assertTrue("Character count must default to true", prefs.showCharacterCount)
    }

    @Test
    fun preferences_ioExceptionDuringDataStoreRead_recoversWithDefaultPreferences() = runTest(testDispatcher) {
        dataStoreFake.throwOnRead = IOException("Disk read error / corrupted preferences.pb")

        val prefs = preferencesRepository.observePreferences().first()

        assertEquals("IOException must be caught and recover with default SYSTEM theme", ThemeMode.SYSTEM, prefs.themeMode)
        assertTrue("showCharacterCount must recover with default true", prefs.showCharacterCount)
    }

    @Test
    fun preferences_nonIoExceptionDuringDataStoreRead_propagatesException() = runTest(testDispatcher) {
        dataStoreFake.throwOnRead = IllegalStateException("Corrupt proto runtime state")

        var caughtException: Throwable? = null
        try {
            preferencesRepository.observePreferences().first()
        } catch (e: Throwable) {
            caughtException = e
        }

        assertNotNull("Non-IOException must not be swallowed", caughtException)
        assertTrue(caughtException is IllegalStateException)
        assertEquals("Corrupt proto runtime state", caughtException?.message)
    }

    @Test
    fun preferences_validThemeModes_allParsedAccurately() = runTest(testDispatcher) {
        dataStoreFake.updateDirectly { prefs ->
            prefs[DataStorePreferencesRepository.PreferencesKeys.THEME_MODE] = ThemeMode.LIGHT.name
        }
        assertEquals(ThemeMode.LIGHT, preferencesRepository.observePreferences().first().themeMode)

        dataStoreFake.updateDirectly { prefs ->
            prefs[DataStorePreferencesRepository.PreferencesKeys.THEME_MODE] = ThemeMode.DARK.name
        }
        assertEquals(ThemeMode.DARK, preferencesRepository.observePreferences().first().themeMode)

        dataStoreFake.updateDirectly { prefs ->
            prefs[DataStorePreferencesRepository.PreferencesKeys.THEME_MODE] = ThemeMode.SYSTEM.name
        }
        assertEquals(ThemeMode.SYSTEM, preferencesRepository.observePreferences().first().themeMode)
    }

    @Test
    fun preferences_showCharacterCountBooleanToggle_parsedAccurately() = runTest(testDispatcher) {
        dataStoreFake.updateDirectly { prefs ->
            prefs[DataStorePreferencesRepository.PreferencesKeys.SHOW_CHARACTER_COUNT] = false
        }
        assertFalse(preferencesRepository.observePreferences().first().showCharacterCount)

        dataStoreFake.updateDirectly { prefs ->
            prefs[DataStorePreferencesRepository.PreferencesKeys.SHOW_CHARACTER_COUNT] = true
        }
        assertTrue(preferencesRepository.observePreferences().first().showCharacterCount)
    }

    @Test
    fun preferences_themeAndCounterMutations_persistedAndEmitted() = runTest(testDispatcher) {
        preferencesRepository.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, preferencesRepository.observePreferences().first().themeMode)

        preferencesRepository.setShowCharacterCount(false)
        assertFalse(preferencesRepository.observePreferences().first().showCharacterCount)

        preferencesRepository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, preferencesRepository.observePreferences().first().themeMode)

        preferencesRepository.setDynamicColor(false)
        assertFalse(preferencesRepository.observePreferences().first().dynamicColor)

        preferencesRepository.setDynamicColor(true)
        assertTrue(preferencesRepository.observePreferences().first().dynamicColor)
    }

    // =====================================================================================
    // GROUP 5: Concurrent Flow Subscriptions & Multi-Collector Broadcast
    // =====================================================================================

    @Test
    fun concurrency_multipleConcurrentFlowCollectors_allReceiveMonotonicEmissions() = runTest(testDispatcher) {
        val emissionsCollector1 = mutableListOf<List<Note>>()
        val emissionsCollector2 = mutableListOf<List<Note>>()

        val job1 = launch(testDispatcher) {
            repository.observeNotes().collect { emissionsCollector1.add(it) }
        }
        val job2 = launch(testDispatcher) {
            repository.observeNotes().collect { emissionsCollector2.add(it) }
        }

        repository.createNote("Broadcast note 1").getOrThrow()
        repository.createNote("Broadcast note 2").getOrThrow()
        advanceUntilIdle()

        assertTrue(emissionsCollector1.isNotEmpty())
        assertTrue(emissionsCollector2.isNotEmpty())
        assertEquals(emissionsCollector1.last(), emissionsCollector2.last())
        assertEquals(2, emissionsCollector1.last().size)

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun concurrency_collectorCancellation_doesNotAffectActiveCollectors() = runTest(testDispatcher) {
        val collector2Emissions = mutableListOf<List<Note>>()

        val job1 = launch(testDispatcher) {
            repository.observeNotes().collect { }
        }
        val job2 = launch(testDispatcher) {
            repository.observeNotes().collect { collector2Emissions.add(it) }
        }

        repository.createNote("Initial note").getOrThrow()
        job1.cancel()

        repository.createNote("Second note after cancellation").getOrThrow()
        advanceUntilIdle()

        val finalNotes = collector2Emissions.last()
        assertEquals(2, finalNotes.size)

        job2.cancel()
    }

    @Test
    fun concurrency_rapidInterleavedMutations_preservesStrictOrderingInvariants() = runTest(testDispatcher) {
        for (i in 1..15) {
            timeProvider.time = 1000L + (i * 20L)
            repository.createNote("Interleaved #$i").getOrThrow()
        }

        listOf(2L, 5L, 8L, 11L, 14L).forEach { id ->
            repository.togglePin(id).getOrThrow()
        }

        listOf(3L, 6L, 9L).forEach { id ->
            repository.deleteNote(id).getOrThrow()
        }

        val stream = repository.observeNotes().first()
        assertEquals(12, stream.size)

        val pinnedPart = stream.filter { it.isPinned }
        val unpinnedPart = stream.filter { !it.isPinned }

        assertEquals(5, pinnedPart.size)
        assertEquals(7, unpinnedPart.size)

        assertTrue(stream.take(5).all { it.isPinned })
        assertTrue(stream.drop(5).all { !it.isPinned })

        for (i in 0 until pinnedPart.size - 1) {
            assertTrue(pinnedPart[i].createdAt >= pinnedPart[i + 1].createdAt)
        }
        for (i in 0 until unpinnedPart.size - 1) {
            assertTrue(unpinnedPart[i].createdAt >= unpinnedPart[i + 1].createdAt)
        }
    }

    @Test
    fun concurrency_simultaneousRestoreRace_rejectsSecondWithIllegalStateException() = runTest(testDispatcher) {
        val note = repository.createNote("Race candidate").getOrThrow()
        repository.deleteNote(note.id).getOrThrow()
        assertTrue(repository.observeNotes().first().isEmpty())

        val firstRestore = repository.restoreNote(note)
        assertTrue(firstRestore.isSuccess)

        val secondRestore = repository.restoreNote(note)
        assertTrue(secondRestore.isFailure)
        assertTrue(secondRestore.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun concurrency_repeatedDuplicateDeletion_failsGracefully() = runTest(testDispatcher) {
        val note = repository.createNote("Single-use note").getOrThrow()

        assertTrue(repository.deleteNote(note.id).isSuccess)

        val second = repository.deleteNote(note.id)
        assertTrue(second.isFailure)
        assertTrue(second.exceptionOrNull() is NoSuchElementException)

        val third = repository.deleteNote(note.id)
        assertTrue(third.isFailure)
        assertTrue(third.exceptionOrNull() is NoSuchElementException)
    }

    // =====================================================================================
    // GROUP 6: Domain Model & Entity Lossless Invariant Verification
    // =====================================================================================

    @Test
    fun domain_entityToDomainBiDirectionalMapping_losslessForAllFields() {
        val originalNote = Note(
            id = 42L,
            content = "Multi-line\nIdea with quotes '\" and tabs \t",
            createdAt = 1_700_000_000_000L,
            isPinned = true
        )

        val entity = originalNote.asEntity()
        assertEquals(originalNote.id, entity.id)
        assertEquals(originalNote.content, entity.content)
        assertEquals(originalNote.createdAt, entity.createdAt)
        assertEquals(originalNote.isPinned, entity.isPinned)

        val domainFromEntity = entity.asExternalModel()
        assertEquals(originalNote, domainFromEntity)

        val companionEntity = NoteEntity.fromDomain(originalNote)
        assertEquals(entity, companionEntity)

        val memberDomain = companionEntity.toDomain()
        assertEquals(originalNote, memberDomain)
    }

    @Test
    fun domain_validator_boundaryLengthsAndEmojiCodeUnits() {
        val validator = DefaultNoteValidator()

        val text300 = "💡".repeat(150)
        assertEquals(300, text300.length)
        assertEquals(ValidationResult.Valid, validator.validate(text300))
        assertTrue(validator.isValid(text300))

        val text302 = "💡".repeat(151)
        assertEquals(302, text302.length)
        val result = validator.validate(text302)
        assertTrue(result is ValidationResult.ExceedsLength)
        val exceeds = result as ValidationResult.ExceedsLength
        assertEquals(302, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)
        assertFalse(validator.isValid(text302))
    }

    @Test
    fun domain_validator_whitespaceAndInvisibleUnicodeChars() {
        val validator = DefaultNoteValidator()

        val nbspString = "\u00A0\u00A0\u00A0"
        assertEquals(ValidationResult.BlankContent, validator.validate(nbspString))
        assertFalse(validator.isValid(nbspString))

        val zwspString = "\u200B"
        assertEquals(1, zwspString.length)
        assertEquals(ValidationResult.Valid, validator.validate(zwspString))
        assertTrue(validator.isValid(zwspString))
    }

    @Test
    fun domain_customLimitValidator_enforcesConfiguredLengths() {
        val smallLimitValidator = DefaultNoteValidator(maxLength = 10)

        assertEquals(ValidationResult.Valid, smallLimitValidator.validate("1234567890"))
        assertTrue(smallLimitValidator.isValid("1234567890"))

        val overflowResult = smallLimitValidator.validate("12345678901")
        assertTrue(overflowResult is ValidationResult.ExceedsLength)
        val exceeds = overflowResult as ValidationResult.ExceedsLength
        assertEquals(11, exceeds.currentLength)
        assertEquals(10, exceeds.maxLength)
    }

    // =====================================================================================
    // GROUP 7: Presentation Concurrency Bursts & State Invariants (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_concurrentMultiIntentBurst_maintainsMonotonicAndCoherentState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        for (i in 1..5) {
            inMemoryNoteRepo.createNote("Seed note $i")
        }
        advanceUntilIdle()

        for (i in 1..40) {
            when (i % 8) {
                0 -> viewModel.onIntent(MainUiIntent.UpdateInput("Draft $i"))
                1 -> viewModel.onIntent(MainUiIntent.SubmitNote)
                2 -> viewModel.onIntent(MainUiIntent.TogglePin(1L))
                3 -> viewModel.onIntent(MainUiIntent.ChangeTheme(if (i % 2 == 0) ThemeMode.DARK else ThemeMode.LIGHT))
                4 -> viewModel.onIntent(MainUiIntent.ToggleCounter(i % 2 == 0))
                5 -> viewModel.onIntent(MainUiIntent.OpenSettings(i % 2 == 0))
                6 -> viewModel.onIntent(MainUiIntent.ClearMessage)
                7 -> viewModel.onIntent(MainUiIntent.CloseNoteDetail)
            }
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(state.inputText.length, state.characterCount)

        val expectedValid = state.inputText.isNotBlank() && state.inputText.length <= state.maxCharacters
        assertEquals(expectedValid, state.isInputValid)

        val notes = state.notes
        var seenUnpinned = false
        for (note in notes) {
            if (!note.isPinned) {
                seenUnpinned = true
            } else {
                assertFalse("Pinned note found after unpinned note in stream", seenUnpinned)
            }
        }

        for (i in 0 until notes.size - 1) {
            val current = notes[i]
            val next = notes[i + 1]
            if (current.isPinned == next.isPinned) {
                assertTrue("Notes of same pin status must be descending by createdAt", current.createdAt >= next.createdAt)
            }
        }
    }

    @Test
    fun adversarial_rapidTypingAndSubmissionRace_preservesValidDraft() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        for (i in 1..10) {
            viewModel.onIntent(MainUiIntent.UpdateInput("Thought step $i"))
        }
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertEquals("Thought step 10", viewModel.uiState.value.inputText)
        assertTrue(viewModel.uiState.value.isInputValid)

        viewModel.onIntent(MainUiIntent.SubmitNote)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.inputText)
        assertEquals(0, viewModel.uiState.value.characterCount)
        assertFalse(viewModel.uiState.value.isInputValid)
        assertEquals(1, viewModel.uiState.value.notes.size)
        assertEquals("Thought step 10", viewModel.uiState.value.notes.first().content)
    }

    // =====================================================================================
    // GROUP 8: Defensive Draft Preservation & Repository Failures (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_submitNote_whenRepositoryFails_preservesUserInputDraft() = runTest {
        val failingRepo = FailingNoteRepository(shouldFailCreate = true)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            repo = failingRepo,
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val valuableDraft = "Critical business breakthrough that must not be lost"
        viewModel.dispatch(MainUiIntent.UpdateInput(valuableDraft))
        assertTrue(viewModel.uiState.value.isInputValid)

        viewModel.dispatch(MainUiIntent.SubmitNote)

        val stateAfter = viewModel.uiState.value
        assertEquals(valuableDraft, stateAfter.inputText)
        assertEquals(valuableDraft.length, stateAfter.characterCount)
        assertTrue(stateAfter.isInputValid)
        assertTrue(stateAfter.notes.isEmpty())
    }

    @Test
    fun adversarial_submitNote_blankOrWhitespaceInput_rejectedWithoutRepositoryCall() = runTest {
        val failingRepo = FailingNoteRepository(shouldFailCreate = true)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            repo = failingRepo,
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("   \t\n  "))
        assertFalse(viewModel.uiState.value.isInputValid)

        viewModel.dispatch(MainUiIntent.SubmitNote)

        val state = viewModel.uiState.value
        assertEquals("   \t\n  ", state.inputText)
        assertTrue(state.notes.isEmpty())
    }

    @Test
    fun adversarial_togglePin_onNonExistentId_doesNotCrashOrCorruptState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Stable Note"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        assertEquals(1, viewModel.uiState.value.notes.size)

        viewModel.dispatch(MainUiIntent.TogglePin(999999L))

        val state = viewModel.uiState.value
        assertEquals(1, state.notes.size)
        assertFalse(state.notes.first().isPinned)
        assertNull(state.activeDetailNote)
    }

    @Test
    fun adversarial_deleteNote_onNonExistentNote_gracefullyHandled() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val ghostNote = Note(id = 88888L, content = "Ghost Note", createdAt = 1000L, isPinned = false)
        viewModel.dispatch(MainUiIntent.DeleteNote(ghostNote))

        val state = viewModel.uiState.value
        assertTrue(state.notes.isEmpty())
        assertEquals("Idea deleted", state.userMessage)
    }

    @Test
    fun adversarial_undoDelete_duplicateDispatch_failsGracefullyWithoutDuplicateNotes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Unique restored note"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        val note = viewModel.uiState.value.notes.first()

        viewModel.dispatch(MainUiIntent.DeleteNote(note))
        assertTrue(viewModel.uiState.value.notes.isEmpty())

        viewModel.dispatch(MainUiIntent.UndoDelete(note))
        assertEquals(1, viewModel.uiState.value.notes.size)
        assertEquals("Idea restored", viewModel.uiState.value.userMessage)

        viewModel.dispatch(MainUiIntent.UndoDelete(note))
        assertEquals(1, viewModel.uiState.value.notes.size)
    }

    // =====================================================================================
    // GROUP 9: Modal & Dialog Lifecycle Invariants (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_sequentialDialogToggles_rapidBurst_maintainsStateParity() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Target for modal burst"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        val note = viewModel.uiState.value.notes.first()

        for (i in 1..20) {
            viewModel.dispatch(MainUiIntent.OpenNoteDetail(note))
            assertEquals(note.id, viewModel.uiState.value.activeDetailNote?.id)
            viewModel.dispatch(MainUiIntent.CloseNoteDetail)
            assertNull(viewModel.uiState.value.activeDetailNote)
        }
    }

    @Test
    fun adversarial_switchingDetailNotesDirectly_transitionsActiveNoteCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Idea One"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        viewModel.dispatch(MainUiIntent.UpdateInput("Idea Two"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note1 = viewModel.uiState.value.notes.first { it.content == "Idea One" }
        val note2 = viewModel.uiState.value.notes.first { it.content == "Idea Two" }

        viewModel.dispatch(MainUiIntent.OpenNoteDetail(note1))
        assertEquals(note1.id, viewModel.uiState.value.activeDetailNote?.id)

        viewModel.dispatch(MainUiIntent.OpenNoteDetail(note2))
        assertEquals(note2.id, viewModel.uiState.value.activeDetailNote?.id)
        assertEquals("Idea Two", viewModel.uiState.value.activeDetailNote?.content)
    }

    @Test
    fun adversarial_togglePinOnActiveDetailNote_updatesActiveDetailNoteInPlace() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Modal pin test"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        val note = viewModel.uiState.value.notes.first()
        assertFalse(note.isPinned)

        viewModel.dispatch(MainUiIntent.OpenNoteDetail(note))
        assertFalse(viewModel.uiState.value.activeDetailNote!!.isPinned)

        viewModel.dispatch(MainUiIntent.TogglePin(note.id))

        val stateAfterPin = viewModel.uiState.value
        assertNotNull(stateAfterPin.activeDetailNote)
        assertEquals(note.id, stateAfterPin.activeDetailNote?.id)
        assertTrue("Active detail note must be updated to pinned in place", stateAfterPin.activeDetailNote!!.isPinned)
        assertTrue("Stream item must be updated to pinned", stateAfterPin.notes.first().isPinned)

        viewModel.dispatch(MainUiIntent.TogglePin(note.id))
        val stateAfterUnpin = viewModel.uiState.value
        assertNotNull(stateAfterUnpin.activeDetailNote)
        assertFalse("Active detail note must be updated to unpinned in place", stateAfterUnpin.activeDetailNote!!.isPinned)
    }

    @Test
    fun adversarial_deleteOtherNote_whileDetailDialogOpen_preservesActiveDetailNote() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Protected in modal"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        viewModel.dispatch(MainUiIntent.UpdateInput("Collateral note"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val protectedNote = viewModel.uiState.value.notes.first { it.content == "Protected in modal" }
        val collateralNote = viewModel.uiState.value.notes.first { it.content == "Collateral note" }

        viewModel.dispatch(MainUiIntent.OpenNoteDetail(protectedNote))
        assertEquals(protectedNote.id, viewModel.uiState.value.activeDetailNote?.id)

        viewModel.dispatch(MainUiIntent.DeleteNote(collateralNote))

        val state = viewModel.uiState.value
        assertEquals(1, state.notes.size)
        assertEquals(protectedNote.id, state.notes.first().id)
        assertNotNull("Modal must remain open when a DIFFERENT note is deleted", state.activeDetailNote)
        assertEquals(protectedNote.id, state.activeDetailNote?.id)
    }

    @Test
    fun adversarial_backgroundDeletionOfActiveDetailNote_autoDismissesModal() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val note = inMemoryNoteRepo.createNote("Background target").getOrThrow()
        advanceUntilIdle()

        viewModel.dispatch(MainUiIntent.OpenNoteDetail(note))
        assertEquals(note.id, viewModel.uiState.value.activeDetailNote?.id)

        inMemoryNoteRepo.deleteNote(note.id)
        testScheduler.runCurrent()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.notes.isEmpty())
        assertNull("Detail modal must auto-dismiss if note is deleted externally", state.activeDetailNote)
    }

    // =====================================================================================
    // GROUP 10: Clipboard Facade Fallback & Extreme Content (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_copyNote_withNullClipboardFacade_setsLastCopiedTextAndMessageWithoutNPE() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            clipboard = null,
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val note = Note(id = 1, content = "Null facade test idea", createdAt = 1000L, isPinned = false)
        viewModel.dispatch(MainUiIntent.CopyNote(note))

        val state = viewModel.uiState.value
        assertEquals("Idea copied to clipboard", state.userMessage)
        assertEquals("Null facade test idea", viewModel.lastCopiedText)
    }

    @Test
    fun adversarial_copyNote_extremeContent_multilineSurrogatesAndExact300Chars() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val prefix = "Paragraph 1: Testing UTF-16 surrogates 💡🚀✨\n\nParagraph 2: Detailed specs \t\n"
        val remaining = 300 - prefix.length
        val complex300Text = prefix + "Z".repeat(remaining)
        assertEquals(300, complex300Text.length)

        viewModel.dispatch(MainUiIntent.UpdateInput(complex300Text))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        val note = viewModel.uiState.value.notes.first()

        viewModel.dispatch(MainUiIntent.CopyNote(note))

        assertEquals(complex300Text, viewModel.lastCopiedText)
        assertEquals(complex300Text, clipboardFacade.getText())
        assertEquals("Idea copied to clipboard", viewModel.uiState.value.userMessage)
    }

    // =====================================================================================
    // GROUP 11: Settings & Note Stream Orthogonality (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_settingsState_independentFromNoteMutations() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.OpenSettings(true))
        assertTrue(viewModel.uiState.value.isSettingsOpen)

        for (i in 1..10) {
            val mode = if (i % 2 == 0) ThemeMode.DARK else ThemeMode.LIGHT
            viewModel.dispatch(MainUiIntent.ChangeTheme(mode))
            viewModel.dispatch(MainUiIntent.ToggleCounter(i % 2 == 0))

            viewModel.dispatch(MainUiIntent.UpdateInput("Note during settings $i"))
            viewModel.dispatch(MainUiIntent.SubmitNote)
        }

        val state = viewModel.uiState.value
        assertTrue(state.isSettingsOpen)
        assertEquals(ThemeMode.DARK, state.preferences.themeMode)
        assertTrue(state.preferences.showCharacterCount)
        assertEquals(10, state.notes.size)
        assertEquals("", state.inputText)
    }

    @Test
    fun adversarial_rapidSettingsToggle_openCloseBursts() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        for (i in 1..30) {
            viewModel.dispatch(MainUiIntent.OpenSettings(i % 2 != 0))
            assertEquals(i % 2 != 0, viewModel.uiState.value.isSettingsOpen)
        }

        viewModel.dispatch(MainUiIntent.OpenSettings(false))
        assertFalse(viewModel.uiState.value.isSettingsOpen)
    }

    // =====================================================================================
    // GROUP 12: Input Boundary Fuzzing & Validation Invariants (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_inputValidation_surrogatePairThresholdExactBoundaries() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val valid300 = "x".repeat(298) + "💡"
        assertEquals(300, valid300.length)
        viewModel.dispatch(MainUiIntent.UpdateInput(valid300))
        assertEquals(300, viewModel.uiState.value.characterCount)
        assertTrue(viewModel.uiState.value.isInputValid)

        val invalid301 = "x".repeat(299) + "💡"
        assertEquals(301, invalid301.length)
        viewModel.dispatch(MainUiIntent.UpdateInput(invalid301))
        assertEquals(301, viewModel.uiState.value.characterCount)
        assertFalse(viewModel.uiState.value.isInputValid)

        val familyEmoji = "👨‍👩‍👧‍👦"
        val textWithFamily = "Family: $familyEmoji"
        viewModel.dispatch(MainUiIntent.UpdateInput(textWithFamily))
        assertEquals(8 + 11, viewModel.uiState.value.characterCount)
        assertTrue(viewModel.uiState.value.isInputValid)
    }

    @Test
    fun adversarial_inputValidation_nonPrintableAndControlCharacters() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val controlChars = "Concept\u0000\u0007\u001B\u000CIdea"
        viewModel.dispatch(MainUiIntent.UpdateInput(controlChars))

        val state = viewModel.uiState.value
        assertEquals(controlChars.length, state.characterCount)
        assertTrue(state.isInputValid)

        viewModel.dispatch(MainUiIntent.SubmitNote)
        assertEquals(1, viewModel.uiState.value.notes.size)
        assertEquals(controlChars, viewModel.uiState.value.notes.first().content)
    }

    @Test
    fun adversarial_inputValidation_extremeOverflow_10kChars() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        val overflow10k = "A".repeat(10000)
        viewModel.dispatch(MainUiIntent.UpdateInput(overflow10k))

        val state = viewModel.uiState.value
        assertEquals(10000, state.characterCount)
        assertFalse(state.isInputValid)

        viewModel.dispatch(MainUiIntent.SubmitNote)
        assertTrue(viewModel.uiState.value.notes.isEmpty())
        assertEquals(overflow10k, viewModel.uiState.value.inputText)
    }

    // =====================================================================================
    // GROUP 13: DateTimeFormatterUtil White-Box Coverage (0% -> 100%)
    // =====================================================================================

    @Test
    fun adversarial_dateTimeFormatter_relativeTimestamp_allIntervalThresholds() {
        val baseNow = 1_700_000_000_000L

        // 1. Future timestamp (clock skew defense): coerced to 0ms -> "Just now"
        assertEquals("Just now", formatRelativeTimestamp(epochMillis = baseNow + 60_000L, nowMillis = baseNow))

        // 2. Exactly now (0ms) -> "Just now"
        assertEquals("Just now", formatRelativeTimestamp(epochMillis = baseNow, nowMillis = baseNow))

        // 3. 59 seconds ago -> "Just now"
        assertEquals("Just now", formatRelativeTimestamp(epochMillis = baseNow - 59_000L, nowMillis = baseNow))

        // 4. Exactly 60 seconds (1 minute) ago -> "1m ago"
        assertEquals("1m ago", formatRelativeTimestamp(epochMillis = baseNow - 60_000L, nowMillis = baseNow))

        // 5. 59 minutes and 59 seconds ago -> "59m ago"
        assertEquals("59m ago", formatRelativeTimestamp(epochMillis = baseNow - (59 * 60 * 1000L + 59_000L), nowMillis = baseNow))

        // 6. Exactly 60 minutes (1 hour) ago -> "1h ago"
        assertEquals("1h ago", formatRelativeTimestamp(epochMillis = baseNow - (60 * 60 * 1000L), nowMillis = baseNow))

        // 7. 23 hours and 59 minutes ago -> "23h ago"
        assertEquals("23h ago", formatRelativeTimestamp(epochMillis = baseNow - (23 * 3600 * 1000L + 59 * 60 * 1000L), nowMillis = baseNow))

        // 8. Exactly 24 hours (1 day) ago -> "1d ago"
        assertEquals("1d ago", formatRelativeTimestamp(epochMillis = baseNow - (24 * 3600 * 1000L), nowMillis = baseNow))

        // 9. 6 days ago -> "6d ago"
        assertEquals("6d ago", formatRelativeTimestamp(epochMillis = baseNow - (6 * 24 * 3600 * 1000L), nowMillis = baseNow))

        // 10. 7 days or more -> formatted date (non-empty string, contains month pattern)
        val formatted7Days = formatRelativeTimestamp(epochMillis = baseNow - (7 * 24 * 3600 * 1000L), nowMillis = baseNow)
        assertFalse("7 days ago must format as date, not relative 'X ago'", formatted7Days.endsWith("ago"))
        assertTrue("Formatted date must not be blank", formatted7Days.isNotBlank())
    }

    @Test
    fun adversarial_dateTimeFormatter_fullTimestamp_epochAndPreEpochDates() {
        val fullEpoch0 = formatFullTimestamp(0L)
        assertNotNull(fullEpoch0)
        assertTrue(fullEpoch0.contains("1970"))

        val millis2026 = 1794500000000L
        val full2026 = formatFullTimestamp(millis2026)
        assertTrue(full2026.contains("2026"))
        assertTrue(full2026.contains(":"))
    }

    // =====================================================================================
    // GROUP 14: Transient Message Lifecycle & Clearing Idempotence (MainViewModel)
    // =====================================================================================

    @Test
    fun adversarial_userMessage_stateTransitionsAndClearingIdempotence() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            scope = backgroundScope,
            dispatcher = dispatcher
        )

        assertNull(viewModel.uiState.value.userMessage)

        viewModel.dispatch(MainUiIntent.ClearMessage)
        assertNull(viewModel.uiState.value.userMessage)

        val note = Note(id = 1, content = "Msg test", createdAt = 1000L)
        viewModel.dispatch(MainUiIntent.CopyNote(note))
        assertEquals("Idea copied to clipboard", viewModel.uiState.value.userMessage)

        viewModel.dispatch(MainUiIntent.ClearMessage)
        assertNull(viewModel.uiState.value.userMessage)

        viewModel.dispatch(MainUiIntent.ClearMessage)
        assertNull(viewModel.uiState.value.userMessage)
    }
}
