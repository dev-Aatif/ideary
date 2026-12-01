package com.ideary.app.e2e

import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.presentation.state.MainUiIntent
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
 * Tier 3: Cross-Feature Combinations Test Suite (E2E Opaque-Box Interaction Testing)
 * =========================================================================================
 *
 * Verifies complex multi-feature interactions, state synchronization, and cascade effects:
 *  - Pin + Delete + Undo interaction cycles (preservation of pinned status & top ordering)
 *  - Synchronous input clearing while maintaining immutable stream integrity
 *  - Theme toggle combined with character counter toggle in settings
 *  - Detail dialog action dispatch (Pin, Copy, Delete from modal sheet)
 *  - Deletion while detail dialog is open (modal auto-dismissal)
 *  - Rapid submissions with concurrent state mutations
 */
class Tier3CrossFeatureTest {

    private lateinit var noteRepository: InMemoryNoteRepository
    private lateinit var preferencesRepository: InMemoryPreferencesRepository
    private lateinit var validator: ContractNoteValidator
    private lateinit var harness: E2EScenarioHarness

    @Before
    fun setUp() {
        noteRepository = InMemoryNoteRepository()
        preferencesRepository = InMemoryPreferencesRepository()
        validator = ContractNoteValidator()
        harness = E2EScenarioHarness(noteRepository, preferencesRepository, validator)
    }

    // =====================================================================================
    // CROSS-FEATURE 1: Pin + Delete + Undo Interaction Cycles
    // =====================================================================================

    @Test
    fun crossFeature_pinThenDeleteThenUndo_restoresPinnedStateAndTopPosition() = runTest {
        // 1. Seed with 3 notes with known timestamps
        val note1 = Note(id = 1, content = "Base thought 1", createdAt = 1000L, isPinned = false)
        val note2 = Note(id = 2, content = "Key pinned thought", createdAt = 2000L, isPinned = false)
        val note3 = Note(id = 3, content = "Base thought 3", createdAt = 3000L, isPinned = false)
        noteRepository = InMemoryNoteRepository(listOf(note1, note2, note3))
        harness = E2EScenarioHarness(noteRepository, preferencesRepository, validator)

        // Initial ordering: 3, 2, 1
        var notes = noteRepository.observeNotes().first()
        assertEquals(listOf(3L, 2L, 1L), notes.map { it.id })

        // 2. Pin Note 2 -> Note 2 must become top item
        harness.dispatch(MainUiIntent.TogglePin(2L))
        notes = noteRepository.observeNotes().first()
        assertEquals(listOf(2L, 3L, 1L), notes.map { it.id })
        assertTrue(notes[0].isPinned)

        // 3. Delete Note 2 -> Note 2 is removed, remaining are 3 and 1
        val pinnedNote2 = notes[0]
        harness.dispatch(MainUiIntent.DeleteNote(pinnedNote2))
        notes = noteRepository.observeNotes().first()
        assertEquals(listOf(3L, 1L), notes.map { it.id })
        assertEquals("Idea deleted", harness.uiState.value.userMessage)

        // 4. Undo delete of Note 2 -> Note 2 must return WITH pinned state = true at top!
        harness.dispatch(MainUiIntent.UndoDelete(pinnedNote2))
        notes = noteRepository.observeNotes().first()
        assertEquals(listOf(2L, 3L, 1L), notes.map { it.id })
        assertTrue("Restored note must remain pinned", notes[0].isPinned)
        assertEquals("Key pinned thought", notes[0].content)
        assertEquals("Idea restored", harness.uiState.value.userMessage)
    }

    @Test
    fun crossFeature_pinMultipleNotes_deleteTopPinned_secondPinnedBecomesTop_undoRestoresOrder() = runTest {
        val noteA = Note(id = 10, content = "Idea A", createdAt = 100L, isPinned = true)
        val noteB = Note(id = 20, content = "Idea B", createdAt = 300L, isPinned = true)
        val noteC = Note(id = 30, content = "Idea C", createdAt = 500L, isPinned = false)
        noteRepository = InMemoryNoteRepository(listOf(noteA, noteB, noteC))
        harness = E2EScenarioHarness(noteRepository, preferencesRepository, validator)

        // Ordering: 20 (pinned, t=300), 10 (pinned, t=100), 30 (unpinned, t=500)
        var notes = noteRepository.observeNotes().first()
        assertEquals(listOf(20L, 10L, 30L), notes.map { it.id })

        // Delete top pinned (20)
        harness.dispatch(MainUiIntent.DeleteNote(notes[0]))
        notes = noteRepository.observeNotes().first()
        assertEquals(listOf(10L, 30L), notes.map { it.id })
        assertEquals("Idea A", notes[0].content)
        assertTrue(notes[0].isPinned)

        // Undo delete of 20 -> 20 resumes index 0 because t=300 > t=100
        harness.dispatch(MainUiIntent.UndoDelete(noteB))
        notes = noteRepository.observeNotes().first()
        assertEquals(listOf(20L, 10L, 30L), notes.map { it.id })
    }

    // =====================================================================================
    // CROSS-FEATURE 2: Input Clearing While Preserving Reactive Stream Integrity
    // =====================================================================================

    @Test
    fun crossFeature_inputClearing_whilePreservingStreamAndFilters() = runTest {
        // Pre-populate with existing note
        noteRepository.createNote("Prior thought preserved")

        // User enters a valid note
        val enteredText = "Fleeting spark of genius"
        harness.dispatch(MainUiIntent.UpdateInput(enteredText))

        val stateBefore = harness.uiState.value
        assertEquals(enteredText, stateBefore.inputText)
        assertEquals(enteredText.length, stateBefore.characterCount)
        assertTrue(stateBefore.isInputValid)
        assertEquals(1, stateBefore.notes.size)

        // Dispatch submission
        harness.dispatch(MainUiIntent.SubmitNote)

        val stateAfter = harness.uiState.value
        // Input controls are synchronously reset
        assertEquals("", stateAfter.inputText)
        assertEquals(0, stateAfter.characterCount)
        assertFalse(stateAfter.isInputValid)

        // Note stream gained the new note while preserving prior
        assertEquals(2, stateAfter.notes.size)
        assertEquals(enteredText, stateAfter.notes[0].content)
        assertEquals("Prior thought preserved", stateAfter.notes[1].content)
    }

    // =====================================================================================
    // CROSS-FEATURE 3: Theme Toggle with Counter Toggle (Settings State)
    // =====================================================================================

    @Test
    fun crossFeature_themeToggleWithCounterToggle_atomicSettingsState() = runTest {
        // Seed note
        noteRepository.createNote("Theme isolation note")

        // 1. Switch theme to DARK
        harness.dispatch(MainUiIntent.ChangeTheme(ThemeMode.DARK))
        var state = harness.uiState.value
        assertEquals(ThemeMode.DARK, state.preferences.themeMode)
        assertTrue(state.preferences.showCharacterCount)

        // 2. Hide counter
        harness.dispatch(MainUiIntent.ToggleCounter(false))
        state = harness.uiState.value
        assertEquals(ThemeMode.DARK, state.preferences.themeMode)
        assertFalse(state.preferences.showCharacterCount)

        // 3. Switch theme to LIGHT
        harness.dispatch(MainUiIntent.ChangeTheme(ThemeMode.LIGHT))
        state = harness.uiState.value
        assertEquals(ThemeMode.LIGHT, state.preferences.themeMode)
        assertFalse(state.preferences.showCharacterCount)

        // Notes and input state remain entirely untouched
        assertEquals(1, state.notes.size)
        assertEquals("", state.inputText)
    }

    // =====================================================================================
    // CROSS-FEATURE 4: Detail Dialog Interactions & Dismissal Invariants
    // =====================================================================================

    @Test
    fun crossFeature_detailDialogInteraction_pinFromDetail_reflectsInStream() = runTest {
        val note = noteRepository.createNote("Note for modal").getOrThrow()
        harness.dispatch(MainUiIntent.OpenNoteDetail(note))

        var state = harness.uiState.value
        assertNotNull(state.activeDetailNote)
        assertEquals(note.id, state.activeDetailNote?.id)

        // Toggle pin on the active detail note
        harness.dispatch(MainUiIntent.TogglePin(note.id))
        harness.dispatch(MainUiIntent.CloseNoteDetail)

        state = harness.uiState.value
        assertNull(state.activeDetailNote)
        assertTrue(state.notes.first { it.id == note.id }.isPinned)
    }

    @Test
    fun crossFeature_deleteNoteWhileInDetailDialog_closesDialogAndRemovesFromStream() = runTest {
        val note = noteRepository.createNote("Delete from modal").getOrThrow()
        harness.dispatch(MainUiIntent.OpenNoteDetail(note))

        assertEquals(note.id, harness.uiState.value.activeDetailNote?.id)

        // Delete active note
        harness.dispatch(MainUiIntent.DeleteNote(note))

        val state = harness.uiState.value
        // Dialog must be automatically cleared
        assertNull(state.activeDetailNote)
        assertTrue(state.notes.isEmpty())
        assertEquals("Idea deleted", state.userMessage)
    }

    @Test
    fun crossFeature_copyNoteWhileInDetailDialog_copiesTextAndKeepsDialog() = runTest {
        val note = noteRepository.createNote("Copy from modal").getOrThrow()
        harness.dispatch(MainUiIntent.OpenNoteDetail(note))

        // Copy note
        harness.dispatch(MainUiIntent.CopyNote(note))

        val state = harness.uiState.value
        // Clipboard captured, dialog stays open
        assertEquals("Copy from modal", harness.lastCopiedText)
        assertEquals("Idea copied to clipboard", state.userMessage)
        assertNotNull(state.activeDetailNote)
    }

    // =====================================================================================
    // CROSS-FEATURE 5: Concurrent Settings and Submissions
    // =====================================================================================

    @Test
    fun crossFeature_submittingWhileSettingsOpen_preservesSettingsState() = runTest {
        harness.dispatch(MainUiIntent.OpenSettings(true))
        assertTrue(harness.uiState.value.isSettingsOpen)

        harness.dispatch(MainUiIntent.UpdateInput("Created while settings sheet open"))
        harness.dispatch(MainUiIntent.SubmitNote)

        val state = harness.uiState.value
        assertTrue("Settings sheet must remain open", state.isSettingsOpen)
        assertEquals(1, state.notes.size)
        assertEquals("Created while settings sheet open", state.notes[0].content)
        assertEquals("", state.inputText)
    }

    @Test
    fun crossFeature_undoDeleteFollowedByPinToggle_maintainsStateChain() = runTest {
        val note = noteRepository.createNote("Chain action").getOrThrow()
        harness.dispatch(MainUiIntent.DeleteNote(note))
        assertTrue(noteRepository.observeNotes().first().isEmpty())

        harness.dispatch(MainUiIntent.UndoDelete(note))
        assertEquals(1, noteRepository.observeNotes().first().size)
        assertFalse(noteRepository.observeNotes().first()[0].isPinned)

        harness.dispatch(MainUiIntent.TogglePin(note.id))
        assertTrue(noteRepository.observeNotes().first()[0].isPinned)
    }
}
