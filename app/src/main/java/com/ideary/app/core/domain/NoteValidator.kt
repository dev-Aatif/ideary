package com.ideary.app.core.domain

import com.ideary.app.core.model.Note

/**
 * Validation outcome for note content.
 */
sealed interface ValidationResult {
    data object Valid : ValidationResult
    data object BlankContent : ValidationResult
    data class ExceedsLength(val currentLength: Int, val maxLength: Int = Note.MAX_CONTENT_LENGTH) : ValidationResult
}

/**
 * Contract for validating note content before submission or persistence.
 */
interface NoteValidator {
    fun validate(content: String): ValidationResult
    fun isValid(content: String): Boolean = validate(content) is ValidationResult.Valid
}

/**
 * Default implementation of [NoteValidator] enforcing:
 * 1. Non-blank content (empty or whitespace-only is rejected with [ValidationResult.BlankContent]).
 * 2. Character limit <= [maxLength] (default 300; exceeds returns [ValidationResult.ExceedsLength]).
 */
class DefaultNoteValidator(
    private val maxLength: Int = Note.MAX_CONTENT_LENGTH
) : NoteValidator {

    override fun validate(content: String): ValidationResult {
        return when {
            content.isBlank() -> ValidationResult.BlankContent
            content.length > maxLength -> ValidationResult.ExceedsLength(content.length, maxLength)
            else -> ValidationResult.Valid
        }
    }

    companion object {
        val INSTANCE = DefaultNoteValidator()
    }
}
