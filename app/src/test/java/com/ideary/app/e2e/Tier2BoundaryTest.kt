package com.ideary.app.e2e

import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.Note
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
 * Tier 2: Boundary & Corner Cases Test Suite (E2E Opaque-Box Stress Verification)
 * =========================================================================================
 *
 * Stresses critical boundary points, extreme ranges, Unicode encodings, SQL safety,
 * and rapid state flips:
 *  - Empty & complex whitespace variations (R2)
 *  - Exact character count thresholds: 0, 1, 299, 300, 301, and extreme 1000 chars (R2)
 *  - Multi-byte UTF-16 surrogate pair emojis & zero-width joiners (ZWJ)
 *  - Escaping integrity (SQL injection patterns, script tags, format strings)
 *  - High-frequency pin toggling parity
 *  - Rapid sequential deletions
 *  - Invalid identifier bounds (zero, negative, overflow IDs)
 */
class Tier2BoundaryTest {

    private lateinit var noteRepository: InMemoryNoteRepository
    private lateinit var validator: NoteValidator

    @Before
    fun setUp() {
        noteRepository = InMemoryNoteRepository()
        validator = ContractNoteValidator()
    }

    // =====================================================================================
    // BOUNDARY: Empty & Whitespace Permutations
    // =====================================================================================

    @Test
    fun boundary_emptyString_strictlyRejectedInValidatorAndRepo() = runTest {
        val validation = validator.validate("")
        assertEquals(ValidationResult.BlankContent, validation)
        assertFalse(validator.isValid(""))

        val repoResult = noteRepository.createNote("")
        assertTrue(repoResult.isFailure)
        assertTrue(noteRepository.observeNotes().first().isEmpty())
    }

    @Test
    fun boundary_whitespaceOnly_spaces_strictlyRejected() = runTest {
        val spaces = "     "
        val validation = validator.validate(spaces)
        assertEquals(ValidationResult.BlankContent, validation)
        assertFalse(validator.isValid(spaces))

        val repoResult = noteRepository.createNote(spaces)
        assertTrue(repoResult.isFailure)
    }

    @Test
    fun boundary_whitespaceOnly_tabs_newlines_carriageReturns_strictlyRejected() = runTest {
        val whitespaceCombinations = listOf(
            "\t\t\t",
            "\n\n\n\n",
            "\r\n\r\n",
            " \t \n \r \t "
        )

        for (ws in whitespaceCombinations) {
            val validation = validator.validate(ws)
            assertEquals("Failed to reject whitespace: '$ws'", ValidationResult.BlankContent, validation)
            assertFalse(validator.isValid(ws))

            val repoResult = noteRepository.createNote(ws)
            assertTrue(repoResult.isFailure)
        }
    }

    @Test
    fun boundary_singleCharacter_acceptedAsMinimumNonEmptyIdea() = runTest {
        val singleChar = "!"
        val validation = validator.validate(singleChar)
        assertEquals(ValidationResult.Valid, validation)
        assertTrue(validator.isValid(singleChar))

        val repoResult = noteRepository.createNote(singleChar)
        assertTrue(repoResult.isSuccess)
        assertEquals("!", repoResult.getOrThrow().content)
    }

    // =====================================================================================
    // BOUNDARY: Exact 299, 300, 301, and 1000 Character Thresholds
    // =====================================================================================

    @Test
    fun boundary_characterCount_299Chars_acceptedAsValid() = runTest {
        val text299 = "x".repeat(299)
        assertEquals(299, text299.length)

        val validation = validator.validate(text299)
        assertEquals(ValidationResult.Valid, validation)
        assertTrue(validator.isValid(text299))

        val repoResult = noteRepository.createNote(text299)
        assertTrue(repoResult.isSuccess)
        assertEquals(299, repoResult.getOrThrow().content.length)
    }

    @Test
    fun boundary_characterCount_300Chars_acceptedAsExactUpperThreshold() = runTest {
        val text300 = "z".repeat(300)
        assertEquals(300, text300.length)

        val validation = validator.validate(text300)
        assertEquals(ValidationResult.Valid, validation)
        assertTrue(validator.isValid(text300))

        val repoResult = noteRepository.createNote(text300)
        assertTrue(repoResult.isSuccess)
        val created = repoResult.getOrThrow()
        assertEquals(300, created.content.length)
        assertEquals(text300, created.content)
    }

    @Test
    fun boundary_characterCount_301Chars_rejectedAsFirstForbiddenLength() = runTest {
        val text301 = "q".repeat(301)
        assertEquals(301, text301.length)

        val validation = validator.validate(text301)
        assertTrue(validation is ValidationResult.ExceedsLength)
        val exceeds = validation as ValidationResult.ExceedsLength
        assertEquals(301, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)
        assertFalse(validator.isValid(text301))

        val repoResult = noteRepository.createNote(text301)
        assertTrue(repoResult.isFailure)
        assertTrue(noteRepository.observeNotes().first().isEmpty())
    }

    @Test
    fun boundary_characterCount_extremeLength1000Chars_rejectedWithExactLengthReported() = runTest {
        val text1000 = "M".repeat(1000)
        assertEquals(1000, text1000.length)

        val validation = validator.validate(text1000)
        assertTrue(validation is ValidationResult.ExceedsLength)
        val exceeds = validation as ValidationResult.ExceedsLength
        assertEquals(1000, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)

        val repoResult = noteRepository.createNote(text1000)
        assertTrue(repoResult.isFailure)
    }

    // =====================================================================================
    // BOUNDARY: Unicode, Surrogate Pairs, and Emojis
    // =====================================================================================

    @Test
    fun boundary_surrogatePairEmoji_singleEmoji_acceptedAndCalculatedAsTwoCodeUnits() = runTest {
        val emojiLightbulb = "💡" // U+1F4A1 (surrogate pair: 2 UTF-16 chars)
        assertEquals(2, emojiLightbulb.length)

        val validation = validator.validate(emojiLightbulb)
        assertEquals(ValidationResult.Valid, validation)

        val created = noteRepository.createNote(emojiLightbulb).getOrThrow()
        assertEquals("💡", created.content)
        assertEquals(2, created.content.length)
    }

    @Test
    fun boundary_surrogatePairEmoji_atUpperBoundary_298CharsPlusSurrogateEmoji_valid300Chars() = runTest {
        // 298 single-byte chars + 1 surrogate pair (length 2) = exact length 300
        val text300WithEmoji = "A".repeat(298) + "🚀"
        assertEquals(300, text300WithEmoji.length)

        val validation = validator.validate(text300WithEmoji)
        assertEquals(ValidationResult.Valid, validation)
        assertTrue(validator.isValid(text300WithEmoji))

        val created = noteRepository.createNote(text300WithEmoji).getOrThrow()
        assertEquals(300, created.content.length)
        assertTrue(created.content.endsWith("🚀"))
    }

    @Test
    fun boundary_surrogatePairEmoji_atUpperBoundary_299CharsPlusSurrogateEmoji_rejectedAs301Chars() = runTest {
        // 299 single-byte chars + 1 surrogate pair (length 2) = length 301 (exceeds)
        val text301WithEmoji = "B".repeat(299) + "🚀"
        assertEquals(301, text301WithEmoji.length)

        val validation = validator.validate(text301WithEmoji)
        assertTrue(validation is ValidationResult.ExceedsLength)
        val exceeds = validation as ValidationResult.ExceedsLength
        assertEquals(301, exceeds.currentLength)

        val result = noteRepository.createNote(text301WithEmoji)
        assertTrue(result.isFailure)
    }

    @Test
    fun boundary_complexUnicode_zwjAndCombiningSequences_preservedIntact() = runTest {
        val complexSequence = "👨‍👩‍👧‍👦 Multiverse Idea 🇩🇪 🎯"
        val validation = validator.validate(complexSequence)
        assertEquals(ValidationResult.Valid, validation)

        val created = noteRepository.createNote(complexSequence).getOrThrow()
        val fetched = noteRepository.getNoteById(created.id)
        assertNotNull(fetched)
        assertEquals(complexSequence, fetched?.content)
    }

    // =====================================================================================
    // BOUNDARY: Special Characters, Escaping Integrity, and Injection Vectors
    // =====================================================================================

    @Test
    fun boundary_specialCharacters_sqlInjectionStrings_persistedSafelyWithoutInterpretation() = runTest {
        val injectionVectors = listOf(
            "'; DROP TABLE notes; --",
            "' OR '1'='1' /*",
            "\" UNION SELECT id, content, createdAt, isPinned FROM notes --",
            "admin'--",
            "'''); EXEC xp_cmdshell('dir');--"
        )

        for (vector in injectionVectors) {
            val created = noteRepository.createNote(vector).getOrThrow()
            val fetched = noteRepository.getNoteById(created.id)
            assertNotNull("Failed to retrieve injection vector", fetched)
            assertEquals("Content corrupted for SQL vector", vector, fetched?.content)
        }
    }

    @Test
    fun boundary_specialCharacters_htmlXmlAndFormatStrings_preservedVerbatim() = runTest {
        val rawContent = "<script>alert('xss');</script>&nbsp;%s%d%n\\n\\t\u0000"
        val created = noteRepository.createNote(rawContent).getOrThrow()

        val fetched = noteRepository.getNoteById(created.id)
        assertNotNull(fetched)
        assertEquals(rawContent, fetched?.content)
    }

    // =====================================================================================
    // BOUNDARY: High-Frequency Pin Toggles & Parity
    // =====================================================================================

    @Test
    fun boundary_multiplePinToggles_rapidAlternationParity() = runTest {
        val note = noteRepository.createNote("Rapid Pin Note").getOrThrow()
        assertFalse(note.isPinned)

        // Toggle 10 times -> Even count restores to original (false)
        repeat(10) { iteration ->
            val result = noteRepository.togglePin(note.id)
            assertTrue(result.isSuccess)
            val isExpectedPinned = (iteration % 2 == 0) // iteration 0 -> true, iteration 1 -> false
            assertEquals(isExpectedPinned, noteRepository.getNoteById(note.id)?.isPinned)
        }

        // Final state after 10 toggles must be unpinned
        val finalNote = noteRepository.getNoteById(note.id)
        assertNotNull(finalNote)
        assertFalse(finalNote!!.isPinned)

        // 11th toggle -> must become pinned
        noteRepository.togglePin(note.id)
        assertTrue(noteRepository.getNoteById(note.id)!!.isPinned)
    }

    // =====================================================================================
    // BOUNDARY: Rapid Deletions & Emptying Stream
    // =====================================================================================

    @Test
    fun boundary_rapidDeletions_consecutiveBatchRemovalDrainsCleanly() = runTest {
        val createdIds = mutableListOf<Long>()
        repeat(15) { index ->
            val note = noteRepository.createNote("Batch item $index").getOrThrow()
            createdIds.add(note.id)
        }

        assertEquals(15, noteRepository.observeNotes().first().size)

        // Delete all sequentially
        for (id in createdIds) {
            val result = noteRepository.deleteNote(id)
            assertTrue(result.isSuccess)
        }

        val remainingNotes = noteRepository.observeNotes().first()
        assertTrue(remainingNotes.isEmpty())

        // Deleting already deleted ID returns failure
        val duplicateDelete = noteRepository.deleteNote(createdIds.first())
        assertTrue(duplicateDelete.isFailure)
    }

    // =====================================================================================
    // BOUNDARY: Identifier Boundaries (Zero, Negative, Duplicate Restores)
    // =====================================================================================

    @Test
    fun boundary_invalidQueries_zeroAndNegativeIds_returnNullOrFailureGracefully() = runTest {
        assertNull(noteRepository.getNoteById(0L))
        assertNull(noteRepository.getNoteById(-1L))
        assertNull(noteRepository.getNoteById(Long.MIN_VALUE))

        assertTrue(noteRepository.togglePin(0L).isFailure)
        assertTrue(noteRepository.togglePin(-100L).isFailure)

        assertTrue(noteRepository.deleteNote(0L).isFailure)
        assertTrue(noteRepository.deleteNote(-50L).isFailure)
    }

    @Test
    fun boundary_duplicateRestore_rejectedWhenAlreadyActive() = runTest {
        val note = noteRepository.createNote("Single thought").getOrThrow()

        // Restoring a note that currently exists in the repository must fail
        val duplicateRestoreResult = noteRepository.restoreNote(note)
        assertTrue(duplicateRestoreResult.isFailure)
    }
}
