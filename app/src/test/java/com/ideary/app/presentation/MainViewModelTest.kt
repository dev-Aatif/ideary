package com.ideary.app.presentation

import app.cash.turbine.test
import com.ideary.app.core.data.repository.NoteRepository
import com.ideary.app.core.data.repository.PreferencesRepository
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.StreamFilter
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.presentation.clipboard.TestClipboardManagerFacade
import com.ideary.app.presentation.state.MainUiIntent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM Unit test suite for [MainViewModel] covering state reductions, intent dispatching,
 * input validation, note operations, clipboard capture, auto-dismissal invariants, and preferences.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private fun createViewModel(
        noteRepo: NoteRepository = TestNoteRepository(),
        prefsRepo: PreferencesRepository = TestPreferencesRepository(),
        clipboardFacade: TestClipboardManagerFacade = TestClipboardManagerFacade(),
        testScope: kotlinx.coroutines.CoroutineScope,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher
    ): MainViewModel {
        return MainViewModel(
            noteRepository = noteRepo,
            preferencesRepository = prefsRepo,
            validator = DefaultNoteValidator.INSTANCE,
            clipboardFacade = clipboardFacade,
            ioDispatcher = dispatcher,
            coroutineScope = testScope
        )
    }

    @Test
    fun initialState_hasExpectedDefaults() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.notes.isEmpty())
            assertEquals("", state.inputText)
            assertEquals(0, state.characterCount)
            assertFalse(state.isInputValid)
            assertEquals(300, state.maxCharacters)
            assertFalse(state.isSettingsOpen)
            assertNull(state.activeDetailNote)
            assertNull(state.userMessage)
            assertEquals(ThemeMode.SYSTEM, state.preferences.themeMode)
            assertTrue(state.preferences.showCharacterCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun updateInput_validText_updatesTextCountAndSetsValid() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.uiState.test {
            awaitItem() // initial
            viewModel.dispatch(MainUiIntent.UpdateInput("Minimalist thought"))
            val updated = awaitItem()
            assertEquals("Minimalist thought", updated.inputText)
            assertEquals(18, updated.characterCount)
            assertTrue(updated.isInputValid)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun updateInput_blankText_setsInvalid() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("   \t   "))
        val state = viewModel.uiState.value
        assertEquals("   \t   ", state.inputText)
        assertEquals(7, state.characterCount)
        assertFalse(state.isInputValid)
    }

    @Test
    fun updateInput_exact300Chars_isValid() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        val exact300 = "a".repeat(300)
        viewModel.dispatch(MainUiIntent.UpdateInput(exact300))
        val state = viewModel.uiState.value
        assertEquals(300, state.characterCount)
        assertTrue(state.isInputValid)
    }

    @Test
    fun updateInput_301Chars_isInvalid() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        val exceeds300 = "b".repeat(301)
        viewModel.dispatch(MainUiIntent.UpdateInput(exceeds300))
        val state = viewModel.uiState.value
        assertEquals(301, state.characterCount)
        assertFalse(state.isInputValid)
    }

    @Test
    fun updateInput_surrogateEmoji_calculatesTwoCodeUnits() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        // "Idea 💡" = 5 chars + 2 UTF-16 code units = 7 code units
        viewModel.dispatch(MainUiIntent.UpdateInput("Idea 💡"))
        val state = viewModel.uiState.value
        assertEquals(7, state.characterCount)
        assertTrue(state.isInputValid)
    }

    @Test
    fun submitNote_validText_createsNoteAndResetsInput() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Valid Note"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val state = viewModel.uiState.value
        assertEquals("", state.inputText)
        assertEquals(0, state.characterCount)
        assertFalse(state.isInputValid)
        assertEquals(1, state.notes.size)
        assertEquals("Valid Note", state.notes[0].content)
    }

    @Test
    fun submitNote_blankText_doesNotCreateNoteOrReset() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("     "))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val state = viewModel.uiState.value
        assertEquals("     ", state.inputText)
        assertEquals(5, state.characterCount)
        assertFalse(state.isInputValid)
        assertTrue(state.notes.isEmpty())
    }

    @Test
    fun submitNote_exceeding300Chars_doesNotCreateNote() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        val invalidText = "x".repeat(301)
        viewModel.dispatch(MainUiIntent.UpdateInput(invalidText))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val state = viewModel.uiState.value
        assertEquals(invalidText, state.inputText)
        assertTrue(state.notes.isEmpty())
    }

    @Test
    fun submitNote_rapidSubmissions_createsAllWithMonotonicIds() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        for (i in 1..5) {
            viewModel.dispatch(MainUiIntent.UpdateInput("Idea number $i"))
            viewModel.dispatch(MainUiIntent.SubmitNote)
        }

        val state = viewModel.uiState.value
        assertEquals(5, state.notes.size)
        val ids = state.notes.map { it.id }
        assertEquals(5, ids.distinct().size)
    }

    @Test
    fun togglePin_unpinnedNote_becomesPinnedAtTop() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Idea 1"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        viewModel.dispatch(MainUiIntent.UpdateInput("Idea 2"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val idea1Id = viewModel.uiState.value.notes.first { it.content == "Idea 1" }.id
        viewModel.dispatch(MainUiIntent.TogglePin(idea1Id))

        val state = viewModel.uiState.value
        val topNote = state.notes.first()
        assertEquals(idea1Id, topNote.id)
        assertTrue(topNote.isPinned)
    }

    @Test
    fun togglePin_pinnedNote_becomesUnpinned() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Idea 1"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val noteId = viewModel.uiState.value.notes.first().id
        viewModel.dispatch(MainUiIntent.TogglePin(noteId))
        assertTrue(viewModel.uiState.value.notes.first().isPinned)

        viewModel.dispatch(MainUiIntent.TogglePin(noteId))
        assertFalse(viewModel.uiState.value.notes.first().isPinned)
    }

    @Test
    fun copyNote_copiesTextAndSetsUserMessage() = runTest {
        val noteRepo = TestNoteRepository()
        val clipboardFacade = TestClipboardManagerFacade()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            clipboardFacade = clipboardFacade,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Copyable thought"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.CopyNote(note))

        val state = viewModel.uiState.value
        assertEquals("Idea copied to clipboard", state.userMessage)
        assertEquals("Copyable thought", viewModel.lastCopiedText)
        assertEquals("Copyable thought", clipboardFacade.getText())
    }

    @Test
    fun copyNote_multilineAndUnicode_exactPreservation() = runTest {
        val noteRepo = TestNoteRepository()
        val clipboardFacade = TestClipboardManagerFacade()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            clipboardFacade = clipboardFacade,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        val complexText = "Line 1\nLine 2 🚀\nLine 3 ✨"
        viewModel.dispatch(MainUiIntent.UpdateInput(complexText))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.CopyNote(note))

        assertEquals(complexText, viewModel.lastCopiedText)
        assertEquals(complexText, clipboardFacade.getText())
    }

    @Test
    fun deleteNote_removesFromStreamAndSetsUserMessage() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("To be deleted"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.DeleteNote(note))

        val state = viewModel.uiState.value
        assertTrue(state.notes.isEmpty())
        assertEquals("Idea deleted", state.userMessage)
    }

    @Test
    fun deleteNote_whileInDetailDialog_dismissesDialog() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Active in modal"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.OpenNoteDetail(note))
        assertEquals(note.id, viewModel.uiState.value.activeDetailNote?.id)

        viewModel.dispatch(MainUiIntent.DeleteNote(note))

        val state = viewModel.uiState.value
        assertNull(state.activeDetailNote)
        assertTrue(state.notes.isEmpty())
        assertEquals("Idea deleted", state.userMessage)
    }

    @Test
    fun deleteNote_differentNoteThanDetail_preservesDetailDialog() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Note A"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        viewModel.dispatch(MainUiIntent.UpdateInput("Note B"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val noteA = viewModel.uiState.value.notes.first { it.content == "Note A" }
        val noteB = viewModel.uiState.value.notes.first { it.content == "Note B" }

        viewModel.dispatch(MainUiIntent.OpenNoteDetail(noteA))
        viewModel.dispatch(MainUiIntent.DeleteNote(noteB))

        val state = viewModel.uiState.value
        assertNotNull(state.activeDetailNote)
        assertEquals(noteA.id, state.activeDetailNote?.id)
        assertEquals(1, state.notes.size)
    }

    @Test
    fun undoDelete_restoresNoteWithPinnedStateAndOrdering() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Pinned for deletion"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.TogglePin(note.id))

        val pinnedNote = viewModel.uiState.value.notes.first()
        assertTrue(pinnedNote.isPinned)

        viewModel.dispatch(MainUiIntent.DeleteNote(pinnedNote))
        assertTrue(viewModel.uiState.value.notes.isEmpty())

        viewModel.dispatch(MainUiIntent.UndoDelete(pinnedNote))

        val state = viewModel.uiState.value
        assertEquals("Idea restored", state.userMessage)
        assertEquals(1, state.notes.size)
        assertTrue(state.notes.first().isPinned)
        assertEquals(pinnedNote.id, state.notes.first().id)
    }

    @Test
    fun openNoteDetail_andCloseNoteDetail_managesActiveNote() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Detail target"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.OpenNoteDetail(note))
        assertEquals(note.id, viewModel.uiState.value.activeDetailNote?.id)

        viewModel.dispatch(MainUiIntent.CloseNoteDetail)
        assertNull(viewModel.uiState.value.activeDetailNote)
    }

    @Test
    fun openSettings_togglesModalFlagWithoutMutatingNotes() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Note before settings"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        viewModel.dispatch(MainUiIntent.OpenSettings(true))
        assertTrue(viewModel.uiState.value.isSettingsOpen)
        assertEquals(1, viewModel.uiState.value.notes.size)

        viewModel.dispatch(MainUiIntent.OpenSettings(false))
        assertFalse(viewModel.uiState.value.isSettingsOpen)
        assertEquals(1, viewModel.uiState.value.notes.size)
    }

    @Test
    fun changeTheme_updatesThemeMode() = runTest {
        val prefsRepo = TestPreferencesRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            prefsRepo = prefsRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.ChangeTheme(ThemeMode.DARK))
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.preferences.themeMode)

        viewModel.dispatch(MainUiIntent.ChangeTheme(ThemeMode.LIGHT))
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.preferences.themeMode)

        viewModel.dispatch(MainUiIntent.ChangeTheme(ThemeMode.SYSTEM))
        assertEquals(ThemeMode.SYSTEM, viewModel.uiState.value.preferences.themeMode)
    }

    @Test
    fun toggleCounter_updatesShowCounterFlag() = runTest {
        val prefsRepo = TestPreferencesRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            prefsRepo = prefsRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        assertTrue(viewModel.uiState.value.preferences.showCharacterCount)

        viewModel.dispatch(MainUiIntent.ToggleCounter(false))
        assertFalse(viewModel.uiState.value.preferences.showCharacterCount)

        viewModel.dispatch(MainUiIntent.ToggleCounter(true))
        assertTrue(viewModel.uiState.value.preferences.showCharacterCount)
    }

    @Test
    fun toggleDynamicColor_updatesUserPreferencesFlag() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        assertTrue(viewModel.uiState.value.preferences.dynamicColor)

        viewModel.dispatch(MainUiIntent.ToggleDynamicColor(false))
        assertFalse(viewModel.uiState.value.preferences.dynamicColor)

        viewModel.dispatch(MainUiIntent.ToggleDynamicColor(true))
        assertTrue(viewModel.uiState.value.preferences.dynamicColor)
    }

    @Test
    fun clearMessage_resetsUserMessageToNull() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Note for clear"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val note = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.CopyNote(note))
        assertEquals("Idea copied to clipboard", viewModel.uiState.value.userMessage)

        viewModel.dispatch(MainUiIntent.ClearMessage)
        assertNull(viewModel.uiState.value.userMessage)
    }

    @Test
    fun onIntent_asyncExecution_updatesStateCorrectly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.onIntent(MainUiIntent.UpdateInput("Asynchronous test"))
        testScheduler.runCurrent()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Asynchronous test", state.inputText)
        assertEquals(17, state.characterCount)
        assertTrue(state.isInputValid)
    }

    @Test
    fun onIntent_updateInput_appliesSynchronouslyInOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.onIntent(MainUiIntent.UpdateInput("a"))
        viewModel.onIntent(MainUiIntent.UpdateInput("ab"))
        viewModel.onIntent(MainUiIntent.UpdateInput("abc"))

        // Even before advancing the IO dispatcher, synchronous input state reflects latest keystroke.
        val state = viewModel.uiState.value
        assertEquals("abc", state.inputText)
        assertEquals(3, state.characterCount)
        assertTrue(state.isInputValid)
    }

    @Test
    fun onIntent_rapidDoubleSubmit_createsOnlySingleNote() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.onIntent(MainUiIntent.UpdateInput("Unique thought"))
        viewModel.onIntent(MainUiIntent.SubmitNote)
        viewModel.onIntent(MainUiIntent.SubmitNote)
        testScheduler.runCurrent()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.notes.size)
        assertEquals("Unique thought", state.notes.first().content)
        assertEquals("", state.inputText)
    }

    @Test
    fun submitNote_repositoryFailure_restoresDraftAndShowsError() = runTest {
        val noteRepo = TestNoteRepository(failCreate = true)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.dispatch(MainUiIntent.UpdateInput("Keep me safe"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val state = viewModel.uiState.value
        assertTrue(state.notes.isEmpty())
        assertEquals("Keep me safe", state.inputText)
        assertTrue(state.isInputValid)
        assertEquals("Failed to save idea", state.userMessage)
    }

    @Test
    fun deleteAndTogglePin_repositoryFailure_surfacesErrorMessage() = runTest {
        val noteRepo = TestNoteRepository(
            initialNotes = listOf(Note(id = 1L, content = "Existing", createdAt = 1000L)),
            failToggle = true,
            failDelete = true
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )
        testScheduler.runCurrent()
        advanceUntilIdle()

        val existing = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.TogglePin(existing.id))
        assertEquals("Failed to update pin", viewModel.uiState.value.userMessage)
        assertFalse(viewModel.uiState.value.notes.first().isPinned)

        viewModel.dispatch(MainUiIntent.DeleteNote(existing))
        assertEquals("Failed to delete idea", viewModel.uiState.value.userMessage)
        assertEquals(1, viewModel.uiState.value.notes.size)
    }

    @Test
    fun repeatedMessages_incrementMessageIdAndTrackUndoableNote() = runTest {
        val note1 = Note(id = 1L, content = "First", createdAt = 1000L)
        val note2 = Note(id = 2L, content = "Second", createdAt = 2000L)
        val noteRepo = TestNoteRepository(initialNotes = listOf(note1, note2))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )
        testScheduler.runCurrent()
        advanceUntilIdle()

        viewModel.dispatch(MainUiIntent.CopyNote(note1))
        val firstCopyId = viewModel.uiState.value.messageId
        assertNull(viewModel.uiState.value.undoableNote)

        viewModel.dispatch(MainUiIntent.CopyNote(note2))
        val secondCopyId = viewModel.uiState.value.messageId
        assertTrue("Repeated identical copy must increment messageId", secondCopyId > firstCopyId)

        viewModel.dispatch(MainUiIntent.DeleteNote(note1))
        val firstDeleteId = viewModel.uiState.value.messageId
        assertTrue(firstDeleteId > secondCopyId)
        assertEquals(note1, viewModel.uiState.value.undoableNote)

        viewModel.dispatch(MainUiIntent.DeleteNote(note2))
        val secondDeleteId = viewModel.uiState.value.messageId
        assertTrue("Repeated delete must increment messageId", secondDeleteId > firstDeleteId)
        assertEquals(note2, viewModel.uiState.value.undoableNote)

        viewModel.dispatch(MainUiIntent.ClearMessage)
        assertNull(viewModel.uiState.value.userMessage)
        assertNull(viewModel.uiState.value.undoableNote)
    }

    @Test
    fun updateNote_validEdit_updatesStreamAndDetailNote() = runTest {
        val noteRepo = TestNoteRepository(
            initialNotes = listOf(Note(id = 1L, content = "Old text", createdAt = 1000L, isPinned = true))
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )
        testScheduler.runCurrent()
        advanceUntilIdle()

        val original = viewModel.uiState.value.notes.first()
        viewModel.dispatch(MainUiIntent.OpenNoteDetail(original))
        viewModel.dispatch(MainUiIntent.UpdateNote(original.id, "Updated text"))

        val state = viewModel.uiState.value
        assertEquals("Updated text", state.notes.first().content)
        assertEquals("Updated text", state.activeDetailNote?.content)
        assertEquals("Idea updated", state.userMessage)
    }

    @Test
    fun searchAndScrollToTop_updatesStateDeterministically() = runTest {
        val noteRepo = TestNoteRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            noteRepo = noteRepo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        val initialScrollCount = viewModel.uiState.value.scrollToTopEvent
        viewModel.dispatch(MainUiIntent.UpdateInput("New idea"))
        viewModel.dispatch(MainUiIntent.SubmitNote)
        assertTrue(viewModel.uiState.value.scrollToTopEvent > initialScrollCount)

        viewModel.onIntent(MainUiIntent.SetSearchActive(true))
        viewModel.onIntent(MainUiIntent.UpdateSearchQuery("New"))
        assertTrue(viewModel.uiState.value.isSearchActive)
        assertEquals("New", viewModel.uiState.value.searchQuery)

        viewModel.onIntent(MainUiIntent.SetSearchActive(false))
        assertFalse(viewModel.uiState.value.isSearchActive)
        assertEquals("", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun todoMode_submitTask_and_toggleCompleted_updatesStateAndDetail() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = TestNoteRepository()
        val viewModel = createViewModel(
            noteRepo = repo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        assertFalse(viewModel.uiState.value.isTaskInputMode)
        viewModel.onIntent(MainUiIntent.ToggleInputMode)
        assertTrue(viewModel.uiState.value.isTaskInputMode)

        viewModel.dispatch(MainUiIntent.UpdateInput("Buy warm bone notebook"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val created = viewModel.uiState.value.notes.single()
        assertTrue(created.isTask)
        assertFalse(created.isCompleted)
        assertFalse(created.isArchived)

        viewModel.onIntent(MainUiIntent.OpenNoteDetail(created))
        viewModel.dispatch(MainUiIntent.ToggleTaskCompleted(created.id))

        val completed = viewModel.uiState.value.notes.single()
        assertTrue(completed.isCompleted)
        assertTrue(viewModel.uiState.value.activeDetailNote!!.isCompleted)

        viewModel.onIntent(MainUiIntent.SetInputMode(false))
        assertFalse(viewModel.uiState.value.isTaskInputMode)
    }

    @Test
    fun archiveAndUnarchive_updatesNoteStateAndExposesUndo() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val existing = Note(id = 10L, content = "Review UX audit", createdAt = 1000L, isTask = true)
        val repo = TestNoteRepository(initialNotes = listOf(existing))
        val viewModel = createViewModel(
            noteRepo = repo,
            testScope = backgroundScope,
            dispatcher = dispatcher
        )
        testScheduler.runCurrent()
        advanceUntilIdle()

        viewModel.onIntent(MainUiIntent.OpenNoteDetail(existing))
        viewModel.dispatch(MainUiIntent.ArchiveNote(existing))

        val afterArchive = viewModel.uiState.value
        assertTrue(afterArchive.notes.single().isArchived)
        assertNull(afterArchive.activeDetailNote)
        assertEquals(existing, afterArchive.undoableArchiveNote)
        assertEquals("Task archived", afterArchive.userMessage)

        viewModel.dispatch(MainUiIntent.UnarchiveNote(existing))
        val afterUnarchive = viewModel.uiState.value
        assertFalse(afterUnarchive.notes.single().isArchived)
        assertEquals("Restored from archive", afterUnarchive.userMessage)
    }

    @Test
    fun selectFilter_and_setArchiveView_updatesStateAndClearsSearch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        viewModel.onIntent(MainUiIntent.SelectFilter(StreamFilter.TASKS))
        assertEquals(StreamFilter.TASKS, viewModel.uiState.value.selectedFilter)
        assertTrue(viewModel.uiState.value.isTaskInputMode)

        viewModel.onIntent(MainUiIntent.SetSearchActive(true))
        viewModel.onIntent(MainUiIntent.UpdateSearchQuery("milk"))
        viewModel.onIntent(MainUiIntent.SetArchiveView(true))

        val archiveState = viewModel.uiState.value
        assertTrue(archiveState.isArchiveView)
        assertFalse(archiveState.isSearchActive)
        assertEquals("", archiveState.searchQuery)
    }

    @Test
    fun selectFilter_syncsTaskInputModeForTasksAndNotes_preservesForAll() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = createViewModel(
            testScope = backgroundScope,
            dispatcher = dispatcher
        )

        assertFalse(viewModel.uiState.value.isTaskInputMode)

        viewModel.onIntent(MainUiIntent.SelectFilter(StreamFilter.TASKS))
        assertEquals(StreamFilter.TASKS, viewModel.uiState.value.selectedFilter)
        assertTrue(viewModel.uiState.value.isTaskInputMode)

        viewModel.onIntent(MainUiIntent.SelectFilter(StreamFilter.ALL))
        assertEquals(StreamFilter.ALL, viewModel.uiState.value.selectedFilter)
        assertTrue(viewModel.uiState.value.isTaskInputMode)

        viewModel.onIntent(MainUiIntent.SelectFilter(StreamFilter.NOTES))
        assertEquals(StreamFilter.NOTES, viewModel.uiState.value.selectedFilter)
        assertFalse(viewModel.uiState.value.isTaskInputMode)

        viewModel.onIntent(MainUiIntent.SelectFilter(StreamFilter.ALL))
        assertEquals(StreamFilter.ALL, viewModel.uiState.value.selectedFilter)
        assertFalse(viewModel.uiState.value.isTaskInputMode)
    }

    @Test
    fun togglePinAndTaskCompleted_withEagerReactiveEmissions_doNotDoubleFlip() = runTest(UnconfinedTestDispatcher()) {
        val eagerDispatcher = UnconfinedTestDispatcher(testScheduler)
        val repo = TestNoteRepository()
        val viewModel = createViewModel(
            noteRepo = repo,
            testScope = backgroundScope,
            dispatcher = eagerDispatcher
        )

        viewModel.dispatch(MainUiIntent.SetInputMode(true))
        viewModel.dispatch(MainUiIntent.UpdateInput("Eager Room task"))
        viewModel.dispatch(MainUiIntent.SubmitNote)

        val task = viewModel.uiState.value.notes.single()
        viewModel.dispatch(MainUiIntent.OpenNoteDetail(task))

        viewModel.dispatch(MainUiIntent.TogglePin(task.id))
        assertTrue(viewModel.uiState.value.notes.single().isPinned)
        assertTrue(viewModel.uiState.value.activeDetailNote!!.isPinned)

        viewModel.dispatch(MainUiIntent.ToggleTaskCompleted(task.id))
        assertTrue(viewModel.uiState.value.notes.single().isCompleted)
        assertTrue(viewModel.uiState.value.activeDetailNote!!.isCompleted)

        viewModel.dispatch(MainUiIntent.TogglePin(task.id))
        assertFalse(viewModel.uiState.value.notes.single().isPinned)
        assertFalse(viewModel.uiState.value.activeDetailNote!!.isPinned)

        viewModel.dispatch(MainUiIntent.ToggleTaskCompleted(task.id))
        assertFalse(viewModel.uiState.value.notes.single().isCompleted)
        assertFalse(viewModel.uiState.value.activeDetailNote!!.isCompleted)
    }
}

// =========================================================================================
// Test Fixtures & Fakes
// =========================================================================================

private class TestNoteRepository(
    initialNotes: List<Note> = emptyList(),
    private val failCreate: Boolean = false,
    private val failToggle: Boolean = false,
    private val failDelete: Boolean = false
) : NoteRepository {

    private val _notesFlow = MutableStateFlow(sortNotes(initialNotes))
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

    override suspend fun createNote(content: String): Result<Note> =
        createNote(content, isTask = false)

    override suspend fun createNote(content: String, isTask: Boolean): Result<Note> {
        if (failCreate) {
            return Result.failure(IllegalStateException("Simulated insert failure"))
        }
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
            isPinned = false,
            isTask = isTask,
            isCompleted = false,
            isArchived = false
        )
        _notesFlow.value = sortNotes(_notesFlow.value + note)
        return Result.success(note)
    }

    override suspend fun updateNote(id: Long, content: String): Result<Note> {
        if (content.isBlank() || content.length > 300) {
            return Result.failure(IllegalArgumentException("Invalid updated content"))
        }
        val currentList = _notesFlow.value
        val existing = currentList.find { it.id == id }
            ?: return Result.failure(NoSuchElementException("Note with id $id not found"))
        val updated = existing.copy(content = content)
        _notesFlow.value = sortNotes(currentList.map { if (it.id == id) updated else it })
        return Result.success(updated)
    }

    override suspend fun togglePin(id: Long): Result<Unit> {
        if (failToggle) {
            return Result.failure(IllegalStateException("Simulated toggle failure"))
        }
        val currentList = _notesFlow.value
        val target = currentList.find { it.id == id }
            ?: return Result.failure(NoSuchElementException("Note with id $id not found"))

        val updated = currentList.map {
            if (it.id == id) it.copy(isPinned = !it.isPinned) else it
        }
        _notesFlow.value = sortNotes(updated)
        return Result.success(Unit)
    }

    override suspend fun toggleCompleted(id: Long): Result<Unit> {
        val currentList = _notesFlow.value
        currentList.find { it.id == id }
            ?: return Result.failure(NoSuchElementException("Note with id $id not found"))
        val updated = currentList.map {
            if (it.id == id) it.copy(isCompleted = !it.isCompleted) else it
        }
        _notesFlow.value = sortNotes(updated)
        return Result.success(Unit)
    }

    override suspend fun setArchived(id: Long, isArchived: Boolean): Result<Unit> {
        val currentList = _notesFlow.value
        currentList.find { it.id == id }
            ?: return Result.failure(NoSuchElementException("Note with id $id not found"))
        val updated = currentList.map {
            if (it.id == id) it.copy(isArchived = isArchived) else it
        }
        _notesFlow.value = sortNotes(updated)
        return Result.success(Unit)
    }

    override suspend fun deleteNote(id: Long): Result<Unit> {
        if (failDelete) {
            return Result.failure(IllegalStateException("Simulated delete failure"))
        }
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

private class TestPreferencesRepository(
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
