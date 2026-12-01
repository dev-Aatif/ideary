package com.ideary.app.core.model

/**
 * Immutable domain representation of an idea/note.
 *
 * @property id Unique persistent identifier (0 represents unsaved / auto-generated).
 * @property content The text content of the note (max 300 characters, non-blank).
 * @property createdAt Epoch millisecond timestamp of creation.
 * @property isPinned Flag indicating whether the note is pinned to the top of the stream.
 */
data class Note(
    val id: Long = 0L,
    val content: String,
    val createdAt: Long,
    val isPinned: Boolean = false
) {
    companion object {
        const val MAX_CONTENT_LENGTH = 300
    }
}
