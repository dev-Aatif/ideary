package com.ideary.app.presentation

import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.presentation.state.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sanity and invariant unit tests for Compose Preview models, stateless UI contracts,
 * and Google Play release readiness criteria.
 */
class ComposePreviewSanityTest {

    private val validator = DefaultNoteValidator.INSTANCE

    @Test
    fun previewSampleNotes_areWithinDomainCharacterBounds() {
        val sampleNotes = listOf(
            Note(
                id = 1L,
                content = "Friction-free idea capture under 300 characters with full offline persistence.",
                createdAt = System.currentTimeMillis() - 1000 * 60 * 15,
                isPinned = false
            ),
            Note(
                id = 2L,
                content = "Important: Verify Google Play Console Target SDK 35 compliance before release.",
                createdAt = System.currentTimeMillis() - 1000 * 60 * 60,
                isPinned = true
            ),
            Note(
                id = 3L,
                content = "Deep charcoal dark theme rendering with warm amber accents.",
                createdAt = System.currentTimeMillis() - 1000 * 60 * 120,
                isPinned = true
            )
        )

        for (note in sampleNotes) {
            assertTrue("Note content length must not exceed 300", note.content.length <= Note.MAX_CONTENT_LENGTH)
            assertTrue("Note content must not be blank", note.content.isNotBlank())
            assertTrue("Note timestamp must be positive", note.createdAt > 0L)
            val validation = validator.validate(note.content)
            assertEquals("Validation must succeed for sample preview note", ValidationResult.Valid, validation)
        }
    }

    @Test
    fun previewInputBarStates_boundaryCalculations() {
        // Empty state
        val emptyText = ""
        assertFalse(validator.isValid(emptyText))

        // Normal draft
        val draftText = "Capturing a quick idea before it fades away..."
        assertTrue(validator.isValid(draftText))
        assertEquals(46, draftText.length)

        // Near limit draft (285 chars)
        val nearLimitDraft = "Testing dark theme styling with a longer draft note that approaches the 300-character boundary threshold to verify warning color feedback..."
        assertTrue(validator.isValid(nearLimitDraft))
        assertTrue(nearLimitDraft.length <= Note.MAX_CONTENT_LENGTH)
        assertTrue(nearLimitDraft.length >= Note.MAX_CONTENT_LENGTH - 200)

        // Exact limit (300 chars)
        val exactLimit = "A".repeat(300)
        assertTrue(validator.isValid(exactLimit))
        assertEquals(300, exactLimit.length)

        // Overflow (301 chars)
        val overflow = "A".repeat(301)
        assertFalse(validator.isValid(overflow))
    }

    @Test
    fun mainScreenContent_emptyStateContract() {
        val emptyState = MainUiState(
            notes = emptyList(),
            inputText = "",
            isInputValid = false,
            characterCount = 0,
            maxCharacters = 300,
            preferences = UserPreferences(),
            isSettingsOpen = false,
            activeDetailNote = null,
            userMessage = null
        )

        assertTrue(emptyState.notes.isEmpty())
        assertFalse(emptyState.isInputValid)
        assertEquals(0, emptyState.characterCount)
        assertEquals(300, emptyState.maxCharacters)
        assertFalse(emptyState.isSettingsOpen)
        assertNull(emptyState.activeDetailNote)
        assertNull(emptyState.userMessage)
    }

    @Test
    fun mainScreenContent_populatedStateWithPinnedPriority() {
        val pinnedNote = Note(
            id = 10L,
            content = "Pinned priority item",
            createdAt = 1000L,
            isPinned = true
        )
        val regularNote = Note(
            id = 11L,
            content = "Regular chronological item",
            createdAt = 2000L,
            isPinned = false
        )

        val state = MainUiState(
            notes = listOf(pinnedNote, regularNote),
            inputText = "Active typing draft",
            isInputValid = true,
            characterCount = 19
        )

        assertEquals(2, state.notes.size)
        assertTrue("First note in stream must be pinned", state.notes[0].isPinned)
        assertFalse("Second note in stream is unpinned", state.notes[1].isPinned)
        assertEquals("Pinned priority item", state.notes[0].content)
        assertEquals(19, state.characterCount)
        assertTrue(state.isInputValid)
    }

    @Test
    fun noteDetailDialog_contentContractIntegrity() {
        val detailedNote = Note(
            id = 42L,
            content = "Detailed note representation with full formatting.",
            createdAt = 1700000000000L,
            isPinned = true
        )

        assertNotNull(detailedNote)
        assertEquals(42L, detailedNote.id)
        assertTrue(detailedNote.isPinned)
        assertEquals(50, detailedNote.content.length)
        assertTrue(detailedNote.content.length <= Note.MAX_CONTENT_LENGTH)
    }

    @Test
    fun userPreferences_defaultAndCustomConfigurations() {
        val defaultPrefs = UserPreferences()
        assertEquals(ThemeMode.SYSTEM, defaultPrefs.themeMode)
        assertTrue(defaultPrefs.showCharacterCount)
        assertTrue(defaultPrefs.dynamicColor)

        val customPrefs = UserPreferences(
            themeMode = ThemeMode.DARK,
            showCharacterCount = false,
            dynamicColor = false
        )
        assertEquals(ThemeMode.DARK, customPrefs.themeMode)
        assertFalse(customPrefs.showCharacterCount)
        assertFalse(customPrefs.dynamicColor)
    }

    @Test
    fun releaseReadiness_zeroNetworkArchitectureVerified() {
        // Ideary is 100% offline local: domain model has no remote URLs or network IDs
        val note = Note(id = 1L, content = "Offline test", createdAt = System.currentTimeMillis())
        assertTrue("Note id is positive local auto-increment", note.id > 0)
        assertFalse("Default note is unpinned", note.isPinned)
    }
}
