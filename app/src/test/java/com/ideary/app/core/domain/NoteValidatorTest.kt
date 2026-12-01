package com.ideary.app.core.domain

import com.ideary.app.core.model.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [NoteValidator] and [DefaultNoteValidator].
 * Verifies domain validation invariants:
 * - Rejection of empty, whitespace-only, and blank strings.
 * - Acceptance of valid idea text within 1..300 characters.
 * - Rejection of idea text exceeding 300 characters with exact counts.
 * - Unicode surrogate pair and emoji handling.
 */
class NoteValidatorTest {

    private lateinit var validator: NoteValidator

    @Before
    fun setUp() {
        validator = DefaultNoteValidator()
    }

    @Test
    fun validate_emptyString_returnsBlankContent() {
        val result = validator.validate("")
        assertEquals(ValidationResult.BlankContent, result)
        assertFalse(validator.isValid(""))
    }

    @Test
    fun validate_spacesOnly_returnsBlankContent() {
        val result = validator.validate("     ")
        assertEquals(ValidationResult.BlankContent, result)
        assertFalse(validator.isValid("     "))
    }

    @Test
    fun validate_tabsAndNewlinesOnly_returnsBlankContent() {
        val result = validator.validate(" \t \n \r\n \t ")
        assertEquals(ValidationResult.BlankContent, result)
        assertFalse(validator.isValid(" \t \n \r\n \t "))
    }

    @Test
    fun validate_carriageReturnsAndMixedWhitespace_returnsBlankContent() {
        val whitespaceVariations = listOf(
            "\t\t\t",
            "\n\n\n\n",
            "\r\n\r\n",
            "   \t\n   "
        )
        for (ws in whitespaceVariations) {
            val result = validator.validate(ws)
            assertEquals("Expected BlankContent for: '$ws'", ValidationResult.BlankContent, result)
            assertFalse("Expected isValid to be false for: '$ws'", validator.isValid(ws))
        }
    }

    @Test
    fun validate_singleCharacter_returnsValid() {
        val result = validator.validate("A")
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid("A"))
    }

    @Test
    fun validate_typicalShortIdea_returnsValid() {
        val idea = "Capture fleeting thoughts with zero friction"
        val result = validator.validate(idea)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(idea))
    }

    @Test
    fun validate_validWithLeadingAndTrailingWhitespace_returnsValid() {
        val ideaWithSpaces = "   Pristine idea surrounded by spaces   "
        val result = validator.validate(ideaWithSpaces)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(ideaWithSpaces))
    }

    @Test
    fun validate_exact299Characters_returnsValid() {
        val text299 = "x".repeat(299)
        val result = validator.validate(text299)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(text299))
    }

    @Test
    fun validate_exact300Characters_returnsValid() {
        val text300 = "z".repeat(300)
        val result = validator.validate(text300)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(text300))
    }

    @Test
    fun validate_301Characters_returnsExceedsLengthWithExactCounts() {
        val text301 = "q".repeat(301)
        val result = validator.validate(text301)
        assertTrue(result is ValidationResult.ExceedsLength)
        val exceeds = result as ValidationResult.ExceedsLength
        assertEquals(301, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)
        assertFalse(validator.isValid(text301))
    }

    @Test
    fun validate_extreme1000Characters_returnsExceedsLengthWithExactCounts() {
        val text1000 = "M".repeat(1000)
        val result = validator.validate(text1000)
        assertTrue(result is ValidationResult.ExceedsLength)
        val exceeds = result as ValidationResult.ExceedsLength
        assertEquals(1000, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)
        assertFalse(validator.isValid(text1000))
    }

    @Test
    fun validate_surrogatePairEmoji_singleEmoji_returnsValid() {
        val emojiLightbulb = "💡" // U+1F4A1 (surrogate pair: 2 code units)
        assertEquals(2, emojiLightbulb.length)
        val result = validator.validate(emojiLightbulb)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(emojiLightbulb))
    }

    @Test
    fun validate_surrogatePairEmoji_298CharsPlusSurrogateEmoji_returnsValid300Chars() {
        // 298 single-byte chars + 1 surrogate pair (length 2) = exact length 300
        val text300WithEmoji = "A".repeat(298) + "🚀"
        assertEquals(300, text300WithEmoji.length)
        val result = validator.validate(text300WithEmoji)
        assertEquals(ValidationResult.Valid, result)
        assertTrue(validator.isValid(text300WithEmoji))
    }

    @Test
    fun validate_surrogatePairEmoji_299CharsPlusSurrogateEmoji_returnsExceedsLength301Chars() {
        // 299 single-byte chars + 1 surrogate pair (length 2) = length 301 (exceeds)
        val text301WithEmoji = "B".repeat(299) + "🚀"
        assertEquals(301, text301WithEmoji.length)
        val result = validator.validate(text301WithEmoji)
        assertTrue(result is ValidationResult.ExceedsLength)
        val exceeds = result as ValidationResult.ExceedsLength
        assertEquals(301, exceeds.currentLength)
        assertEquals(300, exceeds.maxLength)
        assertFalse(validator.isValid(text301WithEmoji))
    }

    @Test
    fun customMaxLengthValidator_respectsConfiguredLimit() {
        val customValidator = DefaultNoteValidator(maxLength = 50)
        val text50 = "C".repeat(50)
        val text51 = "C".repeat(51)

        assertEquals(ValidationResult.Valid, customValidator.validate(text50))
        assertTrue(customValidator.isValid(text50))

        val result51 = customValidator.validate(text51)
        assertTrue(result51 is ValidationResult.ExceedsLength)
        val exceeds = result51 as ValidationResult.ExceedsLength
        assertEquals(51, exceeds.currentLength)
        assertEquals(50, exceeds.maxLength)
        assertFalse(customValidator.isValid(text51))
    }
}
