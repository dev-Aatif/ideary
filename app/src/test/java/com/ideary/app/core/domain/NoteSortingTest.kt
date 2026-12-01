package com.ideary.app.core.domain

import com.ideary.app.core.model.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying the deterministic sorting logic for notes:
 * 1. Primary Sort Key: `isPinned DESC` (Pinned notes appear before unpinned notes).
 * 2. Secondary Sort Key: `createdAt DESC` (Within each group, newer notes appear before older notes).
 * 3. Tie-Breaker: `id DESC` (Guarantees deterministic ordering if timestamps collide).
 */
class NoteSortingTest {

    private val noteComparator = compareByDescending<Note> { it.isPinned }
        .thenByDescending { it.createdAt }
        .thenByDescending { it.id }

    @Test
    fun sorting_pinnedNotesSortBeforeUnpinnedNotesRegardlessOfTimestamp() {
        val olderPinned = Note(id = 1L, content = "Older Pinned", createdAt = 1000L, isPinned = true)
        val newerUnpinned = Note(id = 2L, content = "Newer Unpinned", createdAt = 5000L, isPinned = false)

        val sorted = listOf(newerUnpinned, olderPinned).sortedWith(noteComparator)

        assertEquals(listOf(olderPinned, newerUnpinned), sorted)
        assertEquals(1L, sorted[0].id)
        assertEquals(2L, sorted[1].id)
    }

    @Test
    fun sorting_unpinnedNotesSortByCreatedAtDescending() {
        val note1 = Note(id = 1L, content = "First", createdAt = 1000L, isPinned = false)
        val note2 = Note(id = 2L, content = "Second", createdAt = 3000L, isPinned = false)
        val note3 = Note(id = 3L, content = "Third", createdAt = 2000L, isPinned = false)

        val sorted = listOf(note1, note2, note3).sortedWith(noteComparator)

        assertEquals(listOf(note2, note3, note1), sorted)
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun sorting_pinnedNotesSortAmongThemselvesByCreatedAtDescending() {
        val pinnedOld = Note(id = 1L, content = "Pinned Old", createdAt = 1000L, isPinned = true)
        val pinnedNew = Note(id = 2L, content = "Pinned New", createdAt = 4000L, isPinned = true)
        val unpinned = Note(id = 3L, content = "Unpinned", createdAt = 5000L, isPinned = false)

        val sorted = listOf(pinnedOld, unpinned, pinnedNew).sortedWith(noteComparator)

        assertEquals(listOf(pinnedNew, pinnedOld, unpinned), sorted)
        assertEquals(listOf(2L, 1L, 3L), sorted.map { it.id })
    }

    @Test
    fun sorting_identicalTimestamps_tieBreakByIdDescending() {
        val noteA = Note(id = 10L, content = "Note A", createdAt = 2000L, isPinned = false)
        val noteB = Note(id = 20L, content = "Note B", createdAt = 2000L, isPinned = false)
        val noteC = Note(id = 30L, content = "Note C", createdAt = 2000L, isPinned = false)

        val sorted = listOf(noteA, noteC, noteB).sortedWith(noteComparator)

        assertEquals(listOf(30L, 20L, 10L), sorted.map { it.id })
    }

    @Test
    fun sorting_togglingPinStateMovesNoteFromBottomToTop() {
        val note1 = Note(id = 1L, content = "Old idea", createdAt = 100L, isPinned = false)
        val note2 = Note(id = 2L, content = "Recent idea", createdAt = 500L, isPinned = false)

        // Initially: note 2, note 1
        var list = listOf(note1, note2).sortedWith(noteComparator)
        assertEquals(listOf(2L, 1L), list.map { it.id })

        // Pin note 1 -> note 1 must jump to top
        val pinnedNote1 = note1.copy(isPinned = true)
        list = listOf(pinnedNote1, note2).sortedWith(noteComparator)
        assertEquals(listOf(1L, 2L), list.map { it.id })
        assertTrue(list[0].isPinned)
        assertFalse(list[1].isPinned)

        // Unpin note 1 -> reverts back to 2, 1
        val unpinnedNote1 = pinnedNote1.copy(isPinned = false)
        list = listOf(unpinnedNote1, note2).sortedWith(noteComparator)
        assertEquals(listOf(2L, 1L), list.map { it.id })
    }

    @Test
    fun sorting_emptyListSortsCleanly() {
        val empty = emptyList<Note>().sortedWith(noteComparator)
        assertTrue(empty.isEmpty())
    }

    @Test
    fun sorting_singleItemPreserved() {
        val single = Note(id = 42L, content = "Solo", createdAt = 1000L, isPinned = false)
        val sorted = listOf(single).sortedWith(noteComparator)
        assertEquals(1, sorted.size)
        assertEquals(42L, sorted[0].id)
    }

    @Test
    fun sorting_mixedListPartitionInvariant_allPinnedPrecedeAllUnpinned() {
        val notes = (1..20).map { i ->
            Note(
                id = i.toLong(),
                content = "Note #$i",
                createdAt = 1000L + (i * 100L),
                isPinned = (i % 3 == 0) // IDs 3, 6, 9, 12, 15, 18 pinned
            )
        }.shuffled()

        val sorted = notes.sortedWith(noteComparator)
        val pinnedCount = sorted.count { it.isPinned }
        val unpinnedCount = sorted.count { !it.isPinned }

        assertEquals(20, sorted.size)
        assertEquals(6, pinnedCount)
        assertEquals(14, unpinnedCount)

        // First 6 items must be pinned
        for (i in 0 until pinnedCount) {
            assertTrue("Item at index $i must be pinned", sorted[i].isPinned)
        }
        // Remaining 14 items must be unpinned
        for (i in pinnedCount until sorted.size) {
            assertFalse("Item at index $i must be unpinned", sorted[i].isPinned)
        }
    }

    @Test
    fun sorting_restoredNotePlacedInCorrectSortedOrder() {
        val pinned = Note(id = 10L, content = "Pinned", createdAt = 100L, isPinned = true)
        val middle = Note(id = 20L, content = "Middle", createdAt = 500L, isPinned = false)
        val newest = Note(id = 30L, content = "Newest", createdAt = 900L, isPinned = false)

        // Middle deleted: list is [pinned, newest]
        val active = listOf(pinned, newest).sortedWith(noteComparator)
        assertEquals(listOf(10L, 30L), active.map { it.id })

        // Restore middle -> list must become [pinned, newest, middle]
        val restored = (active + middle).sortedWith(noteComparator)
        assertEquals(listOf(10L, 30L, 20L), restored.map { it.id })
    }
}
