package com.ideary.app.core.model

/**
 * Filter categories for the main Ideary stream.
 */
enum class StreamFilter {
    ALL,
    NOTES,
    TASKS
}

/**
 * Immutable domain representation of an idea/note or task.
 *
 * @property id Unique persistent identifier (0 represents unsaved / auto-generated).
 * @property content The text content of the note (max 300 characters, non-blank).
 * @property createdAt Epoch millisecond timestamp of creation.
 * @property isPinned Flag indicating whether the note is pinned to the top of the stream.
 * @property isTask Flag indicating whether this entry is an actionable to-do item.
 * @property isCompleted Flag indicating whether a task has been marked done.
 * @property isArchived Flag indicating whether the entry has been moved to the archive.
 */
data class Note(
    val id: Long = 0L,
    val content: String,
    val createdAt: Long,
    val isPinned: Boolean = false,
    val isTask: Boolean = false,
    val isCompleted: Boolean = false,
    val isArchived: Boolean = false
) {
    companion object {
        const val MAX_CONTENT_LENGTH = 300
    }
}
