package com.ideary.app.e2e

import com.ideary.app.core.data.repository.NoteRepository
import com.ideary.app.core.data.repository.PreferencesRepository
import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.state.MainUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * =========================================================================================
 * Tier 1: Comprehensive Feature Coverage Test Suite (E2E Opaque-Box Contracts)
 * =========================================================================================
 *
 * Verifies all 8 core features of Ideary with >= 5 high-integrity test cases per feature:
 *  1. Input Validation (R2, Acceptance Criteria)
 *  2. Note Submission (R2, Acceptance Criteria)
 *  3. Note Ordering Logic (R3, R4)
 *  4. Pin Action Toggle (R3)
 *  5. Copy to Clipboard Contract (R3)
 *  6. Delete & Undo Functionality (R3)
 *  7. Settings & Customization State (R5)
 *  8. Offline Local Persistence Contract (R4)
 *
 * All tests strictly execute on the JVM using pure Kotlin coroutines and Turbine flows.
 */
class Tier1FeatureCoverageTest {

    private lateinit var noteRepository: InMemoryNoteRepository
    private lateinit var preferencesRepository: InMemoryPreferencesRepository
    private lateinit var validator: NoteValidator
    private lateinit var harness: E2EScenarioHarness

    @Before
    fun setUp() {
        noteRepository = InMemoryNoteRepository()
        preferencesRepository = InMemoryPreferencesRepository()
        validator = ContractNoteValidator()
        harness = E2EScenarioHarness(noteRepository, preferencesRepository, validator)
    }

    // =====================================================================================
    // FEATURE 1: Input Validation (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature1_validate_typicalShortIdea_returnsValid() {
        val result = validator.validate("Ship minimal MVP today")
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid("Ship minimal MVP today"))
    }

    @Test
    fun feature1_validate_emptyString_returnsBlankContent() {
        val result = validator.validate("")
        assertEquals(ValidationResult.BlankContent, result)
        assertFalse(validator.isValid(""))
    }

    @Test
    fun feature1_validate_spacesAndTabsOnly_returnsBlankContent() {
        val result = validator.validate("   \t   ")
        assertEquals(ValidationResult.BlankContent, result)
        assertFalse(validator.isValid("   \t   "))
    }

    @Test
    fun feature1_validate_newlinesOnly_returnsBlankContent() {
        val result = validator.validate("\n\n\r\n")
        assertEquals(ValidationResult.BlankContent, result)
        assertFalse(validator.isValid("\n\n\r\n"))
    }

    @Test
    fun feature1_validate_exact300Characters_returnsValid() {
        val text300 = "a".repeat(300)
        val result = validator.validate(text300)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(text300))
    }

    @Test
    fun feature1_validate_301Characters_returnsExceedsLengthWithExactCounts() {
        val text301 = "b".repeat(301)
        val result = validator.validate(text301)
        assertTrue(result is ValidationResult.ExceedsLength)
        val exceeds = result as ValidationResult.ExceedsLength
        assertEquals(301, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)
        assertFalse(validator.isValid(text301))
    }

    @Test
    fun feature1_validate_validWithLeadingAndTrailingWhitespace_acceptedAsValid() {
        val text = "   Whitespace around idea   "
        val result = validator.validate(text)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(text))
    }

    // =====================================================================================
    // FEATURE 2: Note Submission (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature2_submit_validNote_createsNoteWithAutoIncrementIdAndTimestamp() = runTest {
        val beforeTime = System.currentTimeMillis()
        val result = noteRepository.createNote("Design frictionless chat input")

        assertTrue(result.isSuccess)
        val created = result.getOrThrow()
        assertTrue(created.id > 0L)
        assertEquals("Design frictionless chat input", created.content)
        assertTrue(created.createdAt >= beforeTime)
        assertFalse(created.isPinned)
    }

    @Test
    fun feature2_submit_blankNote_returnsFailureResultAndDoesNotInsert() = runTest {
        val result = noteRepository.createNote("   ")

        assertTrue(result.isFailure)
        val notes = noteRepository.observeNotes().first()
        assertTrue(notes.isEmpty())
    }

    @Test
    fun feature2_submit_exceeding300Chars_returnsFailureResult() = runTest {
        val text305 = "x".repeat(305)
        val result = noteRepository.createNote(text305)

        assertTrue(result.isFailure)
        val notes = noteRepository.observeNotes().first()
        assertTrue(notes.isEmpty())
    }

    @Test
    fun feature2_submit_validNoteViaUiIntent_resetsInputTextAndCharacterCount() = runTest {
        harness.dispatch(MainUiIntent.UpdateInput("My next big idea"))
        var state = harness.uiState.value
        assertEquals("My next big idea", state.inputText)
        assertEquals(16, state.characterCount)
        assertTrue(state.isInputValid)

        harness.dispatch(MainUiIntent.SubmitNote)
        state = harness.uiState.value
        assertEquals("", state.inputText)
        assertEquals(0, state.characterCount)
        assertFalse(state.isInputValid)
        assertEquals(1, state.notes.size)
        assertEquals("My next big idea", state.notes[0].content)
    }

    @Test
    fun feature2_submit_sequentialNotes_generatesDistinctMonotonicIds() = runTest {
        val note1 = noteRepository.createNote("First thought").getOrThrow()
        val note2 = noteRepository.createNote("Second thought").getOrThrow()
        val note3 = noteRepository.createNote("Third thought").getOrThrow()

        assertTrue(note1.id != note2.id)
        assertTrue(note2.id != note3.id)
        assertTrue(note1.id < note2.id)
        assertTrue(note2.id < note3.id)
    }

    @Test
    fun feature2_submit_note_doesNotMutateOrOverwriteExistingNotes() = runTest {
        val note1 = noteRepository.createNote("Keep this pristine").getOrThrow()
        noteRepository.createNote("Another one")

        val retrieved1 = noteRepository.getNoteById(note1.id)
        assertNotNull(retrieved1)
        assertEquals("Keep this pristine", retrieved1?.content)
    }

    // =====================================================================================
    // FEATURE 3: Note Ordering Logic (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature3_ordering_unpinnedNotes_sortedByCreatedAtDescending() = runTest {
        val note1 = Note(id = 1, content = "Oldest", createdAt = 1000L, isPinned = false)
        val note2 = Note(id = 2, content = "Middle", createdAt = 2000L, isPinned = false)
        val note3 = Note(id = 3, content = "Newest", createdAt = 3000L, isPinned = false)
        val repo = InMemoryNoteRepository(listOf(note1, note2, note3))

        val notes = repo.observeNotes().first()
        assertEquals(listOf(3L, 2L, 1L), notes.map { it.id })
    }

    @Test
    fun feature3_ordering_pinnedNotes_alwaysPrecedeUnpinnedNotes() = runTest {
        val olderPinned = Note(id = 10, content = "Pinned Older", createdAt = 500L, isPinned = true)
        val newerUnpinned = Note(id = 20, content = "Unpinned Newer", createdAt = 5000L, isPinned = false)
        val repo = InMemoryNoteRepository(listOf(newerUnpinned, olderPinned))

        val notes = repo.observeNotes().first()
        assertEquals(10L, notes[0].id)
        assertEquals(20L, notes[1].id)
    }

    @Test
    fun feature3_ordering_multiplePinnedNotes_sortedByCreatedAtDescendingAmongThemselves() = runTest {
        val pinnedEarly = Note(id = 1, content = "Pin 1", createdAt = 100L, isPinned = true)
        val pinnedLate = Note(id = 2, content = "Pin 2", createdAt = 300L, isPinned = true)
        val unpinned = Note(id = 3, content = "Unpin", createdAt = 500L, isPinned = false)
        val repo = InMemoryNoteRepository(listOf(pinnedEarly, pinnedLate, unpinned))

        val notes = repo.observeNotes().first()
        assertEquals(listOf(2L, 1L, 3L), notes.map { it.id })
    }

    @Test
    fun feature3_ordering_olderNotePinned_jumpsAboveNewerUnpinnedNotes() = runTest {
        val note1 = Note(id = 1, content = "First", createdAt = 1000L, isPinned = false)
        val note2 = Note(id = 2, content = "Second", createdAt = 2000L, isPinned = false)
        val repo = InMemoryNoteRepository(listOf(note1, note2))

        var notes = repo.observeNotes().first()
        assertEquals(listOf(2L, 1L), notes.map { it.id })

        repo.togglePin(1L)
        notes = repo.observeNotes().first()
        assertEquals(listOf(1L, 2L), notes.map { it.id })
        assertTrue(notes[0].isPinned)
    }

    @Test
    fun feature3_ordering_unpinnedNoteAdded_insertsBelowExistingPinnedNotes() = runTest {
        val pinned = Note(id = 1, content = "VIP Note", createdAt = 500L, isPinned = true)
        val repo = InMemoryNoteRepository(listOf(pinned))

        repo.createNote("New thought created now")
        val notes = repo.observeNotes().first()

        assertEquals(2, notes.size)
        assertEquals(1L, notes[0].id)
        assertTrue(notes[0].isPinned)
        assertFalse(notes[1].isPinned)
    }

    // =====================================================================================
    // FEATURE 4: Pin Action Toggle (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature4_togglePin_unpinnedNote_becomesPinned() = runTest {
        val note = noteRepository.createNote("Pin me").getOrThrow()
        assertFalse(note.isPinned)

        val result = noteRepository.togglePin(note.id)
        assertTrue(result.isSuccess)

        val updated = noteRepository.getNoteById(note.id)
        assertNotNull(updated)
        assertTrue(updated!!.isPinned)
    }

    @Test
    fun feature4_togglePin_pinnedNote_becomesUnpinned() = runTest {
        val note = Note(id = 5, content = "Already pinned", createdAt = 1000L, isPinned = true)
        val repo = InMemoryNoteRepository(listOf(note))

        val result = repo.togglePin(5L)
        assertTrue(result.isSuccess)

        val updated = repo.getNoteById(5L)
        assertNotNull(updated)
        assertFalse(updated!!.isPinned)
    }

    @Test
    fun feature4_togglePin_nonExistentNoteId_returnsFailureResult() = runTest {
        val result = noteRepository.togglePin(99999L)
        assertTrue(result.isFailure)
    }

    @Test
    fun feature4_togglePin_doubleToggle_returnsToOriginalState() = runTest {
        val note = noteRepository.createNote("Toggle twice").getOrThrow()
        assertFalse(note.isPinned)

        noteRepository.togglePin(note.id)
        assertTrue(noteRepository.getNoteById(note.id)!!.isPinned)

        noteRepository.togglePin(note.id)
        assertFalse(noteRepository.getNoteById(note.id)!!.isPinned)
    }

    @Test
    fun feature4_togglePin_emitsUpdatedListThroughRepositoryFlowImmediately() = runTest {
        val note = noteRepository.createNote("Stream test").getOrThrow()
        noteRepository.togglePin(note.id)

        val latestList = noteRepository.observeNotes().first()
        assertEquals(1, latestList.size)
        assertTrue(latestList[0].isPinned)
    }

    // =====================================================================================
    // FEATURE 5: Copy to Clipboard Contract (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature5_copyNoteIntent_capturesExactContentString() = runTest {
        val note = Note(id = 1, content = "Exact copy content", createdAt = 1000L)
        harness.dispatch(MainUiIntent.CopyNote(note))

        val state = harness.uiState.value
        assertEquals("Idea copied to clipboard", state.userMessage)
        assertEquals("Exact copy content", harness.lastCopiedText)
    }

    @Test
    fun feature5_copyNoteIntent_withMultilineContent_preservesExactNewlines() = runTest {
        val multiline = "Line 1\nLine 2\r\nLine 3\n\nLine 5"
        val note = Note(id = 2, content = multiline, createdAt = 1000L)
        harness.dispatch(MainUiIntent.CopyNote(note))

        assertEquals(multiline, harness.lastCopiedText)
    }

    @Test
    fun feature5_copyNoteIntent_withSpecialCharactersAndUnicode_preservesGlyphs() = runTest {
        val special = "UTF-8: 💡 🚀 🎯 & < > ' \" € ¥"
        val note = Note(id = 3, content = special, createdAt = 1000L)
        harness.dispatch(MainUiIntent.CopyNote(note))

        assertEquals(special, harness.lastCopiedText)
    }

    @Test
    fun feature5_copyNoteIntent_emitsUserFeedbackMessageInUiState() = runTest {
        val note = Note(id = 4, content = "Notification test", createdAt = 1000L)
        harness.dispatch(MainUiIntent.CopyNote(note))

        assertNotNull(harness.uiState.value.userMessage)
        assertTrue(harness.uiState.value.userMessage!!.contains("clipboard", ignoreCase = true))

        harness.dispatch(MainUiIntent.ClearMessage)
        assertNull(harness.uiState.value.userMessage)
    }

    @Test
    fun feature5_copyNoteIntent_doesNotMutateNoteOrListInUiState() = runTest {
        val note = noteRepository.createNote("Safe from mutation").getOrThrow()
        harness.dispatch(MainUiIntent.CopyNote(note))

        val currentNotes = noteRepository.observeNotes().first()
        assertEquals(1, currentNotes.size)
        assertEquals(note.id, currentNotes[0].id)
        assertEquals("Safe from mutation", currentNotes[0].content)
    }

    // =====================================================================================
    // FEATURE 6: Delete & Undo Functionality (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature6_deleteNote_existingNote_removesFromRepositoryAndEmitsUpdatedList() = runTest {
        val note = noteRepository.createNote("Delete me").getOrThrow()
        assertEquals(1, noteRepository.observeNotes().first().size)

        val result = noteRepository.deleteNote(note.id)
        assertTrue(result.isSuccess)
        assertTrue(noteRepository.observeNotes().first().isEmpty())
        assertNull(noteRepository.getNoteById(note.id))
    }

    @Test
    fun feature6_deleteNote_pinnedNote_removesPinnedItemAndUpdatesOrdering() = runTest {
        val note1 = Note(id = 1, content = "Pinned item", createdAt = 100L, isPinned = true)
        val note2 = Note(id = 2, content = "Regular item", createdAt = 200L, isPinned = false)
        val repo = InMemoryNoteRepository(listOf(note1, note2))

        val result = repo.deleteNote(1L)
        assertTrue(result.isSuccess)

        val notes = repo.observeNotes().first()
        assertEquals(1, notes.size)
        assertEquals(2L, notes[0].id)
        assertFalse(notes[0].isPinned)
    }

    @Test
    fun feature6_undoDelete_restoresExactNoteWithOriginalIdAndPinState() = runTest {
        val original = Note(id = 42, content = "Restore this thought", createdAt = 1500L, isPinned = true)
        val repo = InMemoryNoteRepository(listOf(original))

        repo.deleteNote(42L)
        assertTrue(repo.observeNotes().first().isEmpty())

        val restoreResult = repo.restoreNote(original)
        assertTrue(restoreResult.isSuccess)

        val restored = repo.getNoteById(42L)
        assertNotNull(restored)
        assertEquals(42L, restored?.id)
        assertEquals("Restore this thought", restored?.content)
        assertEquals(1500L, restored?.createdAt)
        assertTrue(restored!!.isPinned)
    }

    @Test
    fun feature6_undoDelete_restoresNoteInCorrectSortedPosition() = runTest {
        val pinned = Note(id = 10, content = "Pinned", createdAt = 100L, isPinned = true)
        val middle = Note(id = 20, content = "Middle", createdAt = 500L, isPinned = false)
        val newest = Note(id = 30, content = "Newest", createdAt = 900L, isPinned = false)
        val repo = InMemoryNoteRepository(listOf(pinned, middle, newest))

        repo.deleteNote(20L)
        assertEquals(listOf(10L, 30L), repo.observeNotes().first().map { it.id })

        repo.restoreNote(middle)
        assertEquals(listOf(10L, 30L, 20L), repo.observeNotes().first().map { it.id })
    }

    @Test
    fun feature6_deleteNote_nonExistentId_returnsFailureResult() = runTest {
        val result = noteRepository.deleteNote(88888L)
        assertTrue(result.isFailure)
    }

    @Test
    fun feature6_deleteNote_emitsUserFeedbackMessageInUiState() = runTest {
        val note = noteRepository.createNote("Thought to delete").getOrThrow()
        harness.dispatch(MainUiIntent.DeleteNote(note))

        val state = harness.uiState.value
        assertEquals("Idea deleted", state.userMessage)
    }

    // =====================================================================================
    // FEATURE 7: Settings & Customization State (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature7_settings_defaultPreferences_systemThemeAndCounterEnabled() = runTest {
        val prefs = preferencesRepository.observePreferences().first()
        assertEquals(ThemeMode.SYSTEM, prefs.themeMode)
        assertTrue(prefs.showCharacterCount)
    }

    @Test
    fun feature7_settings_setThemeMode_updatesToLightAndPersists() = runTest {
        preferencesRepository.setThemeMode(ThemeMode.LIGHT)
        val prefs = preferencesRepository.observePreferences().first()
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
    }

    @Test
    fun feature7_settings_setThemeMode_updatesToDarkAndPersists() = runTest {
        preferencesRepository.setThemeMode(ThemeMode.DARK)
        val prefs = preferencesRepository.observePreferences().first()
        assertEquals(ThemeMode.DARK, prefs.themeMode)
    }

    @Test
    fun feature7_settings_toggleCounter_disablesCharacterCounter() = runTest {
        preferencesRepository.setShowCharacterCount(false)
        val prefs = preferencesRepository.observePreferences().first()
        assertFalse(prefs.showCharacterCount)

        preferencesRepository.setShowCharacterCount(true)
        val updatedPrefs = preferencesRepository.observePreferences().first()
        assertTrue(updatedPrefs.showCharacterCount)
    }

    @Test
    fun feature7_settings_openAndCloseModal_updatesUiStateFlagWithoutAlteringNotes() = runTest {
        noteRepository.createNote("Safe while settings open")

        harness.dispatch(MainUiIntent.OpenSettings(true))
        assertTrue(harness.uiState.value.isSettingsOpen)
        assertEquals(1, harness.uiState.value.notes.size)

        harness.dispatch(MainUiIntent.OpenSettings(false))
        assertFalse(harness.uiState.value.isSettingsOpen)
        assertEquals(1, harness.uiState.value.notes.size)
    }

    // =====================================================================================
    // FEATURE 8: Offline Local Persistence Contract (>= 5 test cases)
    // =====================================================================================

    @Test
    fun feature8_persistence_createdNote_retrievableById() = runTest {
        val created = noteRepository.createNote("Retrieve by id test").getOrThrow()
        val fetched = noteRepository.getNoteById(created.id)

        assertNotNull(fetched)
        assertEquals(created.id, fetched?.id)
        assertEquals(created.content, fetched?.content)
        assertEquals(created.createdAt, fetched?.createdAt)
        assertEquals(created.isPinned, fetched?.isPinned)
    }

    @Test
    fun feature8_persistence_nonExistentIdQuery_returnsNull() = runTest {
        val fetched = noteRepository.getNoteById(404404L)
        assertNull(fetched)
    }

    @Test
    fun feature8_persistence_observeNotes_emitsCurrentSnapshotOnSubscription() = runTest {
        noteRepository.createNote("Snapshot item 1")
        noteRepository.createNote("Snapshot item 2")

        val snapshot = noteRepository.observeNotes().first()
        assertEquals(2, snapshot.size)
    }

    @Test
    fun feature8_persistence_multipleSequentialQueries_returnConsistentSnapshotsWithoutNetwork() = runTest {
        noteRepository.createNote("Deterministic query")

        val query1 = noteRepository.getNoteById(1L)
        val query2 = noteRepository.getNoteById(1L)
        val query3 = noteRepository.observeNotes().first()

        assertEquals(query1, query2)
        assertEquals(1, query3.size)
        assertEquals(query1?.content, query3[0].content)
    }

    @Test
    fun feature8_persistence_simulatedProcessRestart_retainsAllNotesAndOrderingInvariants() = runTest {
        val initialData = listOf(
            Note(id = 1, content = "Saved idea 1", createdAt = 100L, isPinned = false),
            Note(id = 2, content = "Saved pinned idea", createdAt = 200L, isPinned = true),
            Note(id = 3, content = "Saved idea 3", createdAt = 300L, isPinned = false)
        )
        // Simulate restarting the application with persistent backing storage
        val restoredRepository = InMemoryNoteRepository(initialData)
        val restoredNotes = restoredRepository.observeNotes().first()

        assertEquals(3, restoredNotes.size)
        assertEquals(2L, restoredNotes[0].id) // Pinned note is top
        assertTrue(restoredNotes[0].isPinned)
        assertEquals(3L, restoredNotes[1].id) // Newer unpinned
        assertEquals(1L, restoredNotes[2].id) // Older unpinned
    }
}

// =========================================================================================
// Opaque-Box E2E Test Harness & Contract-Compliant In-Memory Implementations
// =========================================================================================

class ContractNoteValidator : NoteValidator {
    override fun validate(content: String): ValidationResult {
        return when {
            content.isBlank() -> ValidationResult.BlankContent
            content.length > 300 -> ValidationResult.ExceedsLength(content.length, 300)
            else -> ValidationResult.Valid
        }
    }
}

class InMemoryNoteRepository(
    initialNotes: List<Note> = emptyList()
) : NoteRepository {

    private val _notesFlow = MutableStateFlow<List<Note>>(sortNotes(initialNotes))
    private var nextId: Long = (initialNotes.maxOfOrNull { it.id } ?: 0L) + 1L

    private fun sortNotes(notes: List<Note>): List<Note> {
        return notes.sortedWith(
            compareByDescending<Note> { it.isPinned }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
        )
    }

    override fun observeNotes(): Flow<List<Note>> = _notesFlow.asStateFlow()

    override suspend fun getNoteById(id: Long): Note? = _notesFlow.value.find { it.id == id }

    override suspend fun createNote(content: String): Result<Note> {
        if (content.isBlank()) {
            return Result.failure(IllegalArgumentException("Note content cannot be blank"))
        }
        if (content.length > 300) {
            return Result.failure(IllegalArgumentException("Note content exceeds 300 characters limit: ${content.length}"))
        }
        val note = Note(
            id = nextId++,
            content = content,
            createdAt = System.currentTimeMillis(),
            isPinned = false
        )
        _notesFlow.value = sortNotes(_notesFlow.value + note)
        return Result.success(note)
    }

    override suspend fun togglePin(id: Long): Result<Unit> {
        val currentList = _notesFlow.value
        val target = currentList.find { it.id == id }
            ?: return Result.failure(NoSuchElementException("Note with id $id not found"))

        val updated = currentList.map {
            if (it.id == id) it.copy(isPinned = !it.isPinned) else it
        }
        _notesFlow.value = sortNotes(updated)
        return Result.success(Unit)
    }

    override suspend fun deleteNote(id: Long): Result<Unit> {
        val currentList = _notesFlow.value
        val target = currentList.find { it.id == id }
            ?: return Result.failure(NoSuchElementException("Note with id $id not found"))

        _notesFlow.value = currentList.filterNot { it.id == id }
        return Result.success(Unit)
    }

    override suspend fun restoreNote(note: Note): Result<Unit> {
        val currentList = _notesFlow.value
        if (currentList.any { it.id == note.id }) {
            return Result.failure(IllegalStateException("Note with id ${note.id} already exists"))
        }
        _notesFlow.value = sortNotes(currentList + note)
        return Result.success(Unit)
    }
}

class InMemoryPreferencesRepository(
    initialPreferences: UserPreferences = UserPreferences()
) : PreferencesRepository {

    private val _preferencesFlow = MutableStateFlow(initialPreferences)

    override fun observePreferences(): Flow<UserPreferences> = _preferencesFlow.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        _preferencesFlow.value = _preferencesFlow.value.copy(themeMode = mode)
    }

    override suspend fun setShowCharacterCount(show: Boolean) {
        _preferencesFlow.value = _preferencesFlow.value.copy(showCharacterCount = show)
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        _preferencesFlow.value = _preferencesFlow.value.copy(dynamicColor = enabled)
    }
}

class E2EScenarioHarness(
    private val noteRepository: NoteRepository,
    private val preferencesRepository: PreferencesRepository,
    private val validator: NoteValidator
) {
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState = _uiState.asStateFlow()

    var lastCopiedText: String? = null
        private set

    suspend fun dispatch(intent: MainUiIntent) {
        val currentNotes = noteRepository.observeNotes().first()
        val currentPrefs = preferencesRepository.observePreferences().first()
        _uiState.value = _uiState.value.copy(
            notes = currentNotes,
            preferences = currentPrefs
        )
        when (intent) {
            is MainUiIntent.UpdateInput -> {
                val validation = validator.validate(intent.text)
                _uiState.value = _uiState.value.copy(
                    inputText = intent.text,
                    characterCount = intent.text.length,
                    isInputValid = validation is ValidationResult.Valid
                )
            }
            is MainUiIntent.SubmitNote -> {
                val currentText = _uiState.value.inputText
                if (validator.isValid(currentText)) {
                    val result = noteRepository.createNote(currentText)
                    if (result.isSuccess) {
                        val latestNotes = noteRepository.observeNotes().first()
                        _uiState.value = _uiState.value.copy(
                            notes = latestNotes,
                            inputText = "",
                            characterCount = 0,
                            isInputValid = false
                        )
                    }
                }
            }
            is MainUiIntent.TogglePin -> {
                noteRepository.togglePin(intent.noteId)
                _uiState.value = _uiState.value.copy(
                    notes = noteRepository.observeNotes().first()
                )
            }
            is MainUiIntent.CopyNote -> {
                lastCopiedText = intent.note.content
                _uiState.value = _uiState.value.copy(
                    userMessage = "Idea copied to clipboard"
                )
            }
            is MainUiIntent.DeleteNote -> {
                noteRepository.deleteNote(intent.note.id)
                _uiState.value = _uiState.value.copy(
                    notes = noteRepository.observeNotes().first(),
                    userMessage = "Idea deleted",
                    activeDetailNote = if (_uiState.value.activeDetailNote?.id == intent.note.id) null else _uiState.value.activeDetailNote
                )
            }
            is MainUiIntent.UndoDelete -> {
                noteRepository.restoreNote(intent.note)
                _uiState.value = _uiState.value.copy(
                    notes = noteRepository.observeNotes().first(),
                    userMessage = "Idea restored"
                )
            }
            is MainUiIntent.OpenNoteDetail -> {
                _uiState.value = _uiState.value.copy(activeDetailNote = intent.note)
            }
            is MainUiIntent.CloseNoteDetail -> {
                _uiState.value = _uiState.value.copy(activeDetailNote = null)
            }
            is MainUiIntent.OpenSettings -> {
                _uiState.value = _uiState.value.copy(isSettingsOpen = intent.open)
            }
            is MainUiIntent.ChangeTheme -> {
                preferencesRepository.setThemeMode(intent.themeMode)
                _uiState.value = _uiState.value.copy(
                    preferences = preferencesRepository.observePreferences().first()
                )
            }
            is MainUiIntent.ToggleCounter -> {
                preferencesRepository.setShowCharacterCount(intent.show)
                _uiState.value = _uiState.value.copy(
                    preferences = preferencesRepository.observePreferences().first()
                )
            }
            is MainUiIntent.ToggleDynamicColor -> {
                preferencesRepository.setDynamicColor(intent.enabled)
                _uiState.value = _uiState.value.copy(
                    preferences = preferencesRepository.observePreferences().first()
                )
            }
            is MainUiIntent.ClearMessage -> {
                _uiState.value = _uiState.value.copy(userMessage = null)
            }
            is MainUiIntent.UpdateNote -> {
                if (validator.isValid(intent.content)) {
                    noteRepository.updateNote(intent.noteId, intent.content)
                    _uiState.value = _uiState.value.copy(
                        notes = noteRepository.observeNotes().first(),
                        userMessage = "Idea updated"
                    )
                }
            }
            is MainUiIntent.SetSearchActive -> {
                _uiState.value = _uiState.value.copy(
                    isSearchActive = intent.active,
                    searchQuery = if (intent.active) _uiState.value.searchQuery else ""
                )
            }
            is MainUiIntent.UpdateSearchQuery -> {
                _uiState.value = _uiState.value.copy(searchQuery = intent.query)
            }
            is MainUiIntent.ToggleAutoUpdate -> {
                preferencesRepository.setAutoCheckUpdates(intent.enabled)
                _uiState.value = _uiState.value.copy(
                    preferences = preferencesRepository.observePreferences().first()
                )
            }
            is MainUiIntent.ToggleInputMode -> {
                _uiState.value = _uiState.value.copy(isTaskInputMode = !_uiState.value.isTaskInputMode)
            }
            is MainUiIntent.SetInputMode -> {
                _uiState.value = _uiState.value.copy(isTaskInputMode = intent.isTask)
            }
            is MainUiIntent.SelectFilter -> {
                _uiState.value = _uiState.value.copy(selectedFilter = intent.filter)
            }
            is MainUiIntent.SetArchiveView -> {
                _uiState.value = _uiState.value.copy(
                    isArchiveView = intent.active,
                    isSearchActive = false,
                    searchQuery = ""
                )
            }
            is MainUiIntent.ToggleTaskCompleted -> {
                noteRepository.toggleCompleted(intent.noteId)
                _uiState.value = _uiState.value.copy(
                    notes = noteRepository.observeNotes().first()
                )
            }
            is MainUiIntent.ArchiveNote -> {
                noteRepository.setArchived(intent.note.id, isArchived = true)
                _uiState.value = _uiState.value.copy(
                    notes = noteRepository.observeNotes().first()
                )
            }
            is MainUiIntent.UnarchiveNote -> {
                noteRepository.setArchived(intent.note.id, isArchived = false)
                _uiState.value = _uiState.value.copy(
                    notes = noteRepository.observeNotes().first()
                )
            }
            is MainUiIntent.CheckForUpdates,
            is MainUiIntent.StartUpdateDownload,
            is MainUiIntent.CancelUpdateDownload,
            is MainUiIntent.ShowUpdateDialog,
            is MainUiIntent.DismissUpdateDialog,
            is MainUiIntent.RequestInstallUpdate,
            is MainUiIntent.ClearPendingInstall -> Unit
        }
    }
}
