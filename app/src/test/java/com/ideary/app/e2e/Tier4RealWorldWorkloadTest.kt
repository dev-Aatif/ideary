package com.ideary.app.e2e

import com.ideary.app.core.model.Note
import com.ideary.app.presentation.state.MainUiIntent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * =========================================================================================
 * Tier 4: Real-World Workload Test Suite (E2E Opaque-Box Stress & Invariant Verification)
 * =========================================================================================
 *
 * Verifies real-world ideation workloads, high-volume churn, mental models, and persistence
 * invariants:
 *  1. Rapid idea brain dump: 20 sequential idea submissions in rapid burst
 *  2. Pin organization workflow: Curating and reorganizing thoughts in a populated stream
 *  3. Search and filtering mental model: In-memory query simulation over the repository stream
 *  4. Systemic persistence invariants across simulated process death & re-subscription
 *  5. High-volume mixed workload stress (creates, pin toggles, deletions, restorations)
 *  6. Flow emission stability under continuous observation
 */
class Tier4RealWorldWorkloadTest {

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
    // WORKLOAD 1: Rapid Idea Brain Dump (20 sequential submissions)
    // =====================================================================================

    @Test
    fun workload_rapidIdeaBrainDump_20NotesInSubSecondIntervals() = runTest {
        val dumpedIdeas = (1..20).map { index ->
            "Brain dump thought #$index: Exploring reactive state in Kotlin"
        }

        // Simulate rapid sequential submissions
        var simulatedTimestamp = 1000L
        for (idea in dumpedIdeas) {
            harness.dispatch(MainUiIntent.UpdateInput(idea))
            harness.dispatch(MainUiIntent.SubmitNote)
            simulatedTimestamp += 50L
        }

        val state = harness.uiState.value
        assertEquals("All 20 ideas must be captured in UI state", 20, state.notes.size)
        assertEquals("", state.inputText)
        assertEquals(0, state.characterCount)
        assertFalse(state.isInputValid)

        // Verify repository contents
        val persistedNotes = noteRepository.observeNotes().first()
        assertEquals(20, persistedNotes.size)

        // Verify distinct monotonic IDs
        val ids = persistedNotes.map { it.id }
        assertEquals("All IDs must be distinct", 20, ids.toSet().size)

        // Verify all 20 ideas are preserved without loss
        for (idea in dumpedIdeas) {
            assertTrue("Idea '$idea' must be present in repository", persistedNotes.any { it.content == idea })
        }
    }

    // =====================================================================================
    // WORKLOAD 2: Pin Organization Workflow (Curating and reorganizing thoughts)
    // =====================================================================================

    @Test
    fun workload_pinOrganizationWorkflow_curatingTopIdeas() = runTest {
        // 1. Populate with 20 thoughts
        for (i in 1..20) {
            noteRepository.createNote("Idea $i - timestamped thought")
        }

        var notes = noteRepository.observeNotes().first()
        assertEquals(20, notes.size)

        // 2. Select 4 essential ideas to pin: notes at indices 2, 5, 11, 17
        val targetPinIds = listOf(notes[2].id, notes[5].id, notes[11].id, notes[17].id)
        for (id in targetPinIds) {
            val result = noteRepository.togglePin(id)
            assertTrue(result.isSuccess)
        }

        notes = noteRepository.observeNotes().first()

        // Invariant: The first 4 items MUST be pinned
        val pinnedSlice = notes.subList(0, 4)
        val unpinnedSlice = notes.subList(4, 20)

        assertTrue("First 4 items must be pinned", pinnedSlice.all { it.isPinned })
        assertTrue("Remaining 16 items must be unpinned", unpinnedSlice.none { it.isPinned })

        // Pinned items must have IDs matching our targets
        assertEquals(targetPinIds.toSet(), pinnedSlice.map { it.id }.toSet())

        // 3. Unpin one idea (e.g. the first pinned item)
        val unpinnedId = pinnedSlice[0].id
        noteRepository.togglePin(unpinnedId)

        notes = noteRepository.observeNotes().first()
        assertEquals("Remaining pinned items must be 3", 3, notes.count { it.isPinned })
        assertTrue("First 3 items must be pinned", notes.subList(0, 3).all { it.isPinned })
        assertFalse("Unpinned item must move to unpinned section", notes.first { it.id == unpinnedId }.isPinned)
    }

    // =====================================================================================
    // WORKLOAD 3: Search and Filtering Mental Model Simulation
    // =====================================================================================

    @Test
    fun workload_searchAndFilteringMentalModel_inMemoryQuerySimulation() = runTest {
        // Populate varied topics
        noteRepository.createNote("Architecture: Implement Unidirectional Data Flow")
        noteRepository.createNote("UI: Design Material 3 bone-white theme")
        noteRepository.createNote("Architecture: Clean repository abstraction")
        noteRepository.createNote("Database: Room SQLite indexing strategy")
        noteRepository.createNote("Testing: Opaque-box E2E test verification")

        val allNotes = noteRepository.observeNotes().first()
        assertEquals(5, allNotes.size)

        // Pin one Architecture note
        val archNote = allNotes.first { it.content.contains("Clean repository") }
        noteRepository.togglePin(archNote.id)

        val updatedNotes = noteRepository.observeNotes().first()

        // Mental model function: filter stream by query preserving pinned priority
        fun filterStream(query: String, source: List<Note>): List<Note> {
            if (query.isBlank()) return source
            return source.filter { it.content.contains(query, ignoreCase = true) }
        }

        // Test search "architecture" (case-insensitive)
        val searchResults = filterStream("architecture", updatedNotes)
        assertEquals(2, searchResults.size)
        // Pinned architecture note must appear first
        assertTrue(searchResults[0].isPinned)
        assertEquals(archNote.id, searchResults[0].id)
        assertFalse(searchResults[1].isPinned)

        // Test search "database"
        val dbResults = filterStream("database", updatedNotes)
        assertEquals(1, dbResults.size)
        assertEquals("Database: Room SQLite indexing strategy", dbResults[0].content)

        // Test non-matching query
        val emptyResults = filterStream("NonExistentKeywordXYZ", updatedNotes)
        assertTrue(emptyResults.isEmpty())

        // Test empty query returns all
        val allResults = filterStream("", updatedNotes)
        assertEquals(5, allResults.size)
    }

    // =====================================================================================
    // WORKLOAD 4: Systemic Persistence Invariants (Death & Resubscription)
    // =====================================================================================

    @Test
    fun workload_persistenceInvariants_processDeathAndResubscription() = runTest {
        // Seed 30 notes with synthetic timestamps
        val seedNotes = (1..30).map { i ->
            Note(
                id = i.toLong(),
                content = "Persistent Thought #$i",
                createdAt = 1000L + (i * 100L),
                isPinned = (i % 5 == 0) // IDs 5, 10, 15, 20, 25, 30 are pinned (6 pinned)
            )
        }

        // Initialize repository with seed
        val backingStorage = InMemoryNoteRepository(seedNotes)

        // Delete 4 notes (IDs 2, 7, 15 (pinned), 22)
        backingStorage.deleteNote(2L)
        backingStorage.deleteNote(7L)
        backingStorage.deleteNote(15L) // deleted pinned note
        backingStorage.deleteNote(22L)

        // Simulate application restart: instantiate a fresh observer over the data
        val activeNotes = backingStorage.observeNotes().first()

        // --- INVARIANT 1: Total count ---
        assertEquals("Total count must equal 30 - 4 = 26", 26, activeNotes.size)

        // --- INVARIANT 2: No deleted notes appear ---
        val deletedIds = setOf(2L, 7L, 15L, 22L)
        for (note in activeNotes) {
            assertFalse("Deleted note ${note.id} must not exist in stream", deletedIds.contains(note.id))
        }

        // --- INVARIANT 3: Partitioning by isPinned ---
        val pinnedCount = activeNotes.count { it.isPinned }
        assertEquals("5 pinned notes must remain active (6 - 1 deleted)", 5, pinnedCount)

        val firstUnpinnedIndex = activeNotes.indexOfFirst { !it.isPinned }
        assertEquals("Pinned partition must occupy indices 0 until 5", 5, firstUnpinnedIndex)

        for (i in 0 until pinnedCount) {
            assertTrue("Item at index $i must be pinned", activeNotes[i].isPinned)
        }
        for (i in pinnedCount until activeNotes.size) {
            assertFalse("Item at index $i must be unpinned", activeNotes[i].isPinned)
        }

        // --- INVARIANT 4: Monotonic timestamp descent within each partition ---
        val pinnedList = activeNotes.filter { it.isPinned }
        for (i in 0 until pinnedList.size - 1) {
            assertTrue(
                "Pinned timestamps must descend: ${pinnedList[i].createdAt} >= ${pinnedList[i + 1].createdAt}",
                pinnedList[i].createdAt >= pinnedList[i + 1].createdAt
            )
        }

        val unpinnedList = activeNotes.filterNot { it.isPinned }
        for (i in 0 until unpinnedList.size - 1) {
            assertTrue(
                "Unpinned timestamps must descend: ${unpinnedList[i].createdAt} >= ${unpinnedList[i + 1].createdAt}",
                unpinnedList[i].createdAt >= unpinnedList[i + 1].createdAt
            )
        }

        // --- INVARIANT 5: Content length and non-blank compliance ---
        for (note in activeNotes) {
            assertTrue(note.content.isNotBlank())
            assertTrue(note.content.length in 1..300)
        }
    }

    // =====================================================================================
    // WORKLOAD 5: High-Volume Mixed Workload Stress
    // =====================================================================================

    @Test
    fun workload_highVolumeMixedOperations_stressTest() = runTest {
        // 50 operations: creates, pin toggles, deletes, restores
        val createdNotes = mutableListOf<Note>()

        // 1. Create 30 notes
        for (i in 1..30) {
            val note = noteRepository.createNote("Stress note #$i").getOrThrow()
            createdNotes.add(note)
        }
        assertEquals(30, noteRepository.observeNotes().first().size)

        // 2. Toggle pins on 10 even notes
        for (i in 0 until 10) {
            val target = createdNotes[i * 2]
            noteRepository.togglePin(target.id)
        }

        // 3. Delete 8 notes
        val deletedNotes = mutableListOf<Note>()
        for (i in 0 until 8) {
            val toDelete = createdNotes[i * 3]
            noteRepository.deleteNote(toDelete.id)
            deletedNotes.add(toDelete)
        }
        assertEquals(22, noteRepository.observeNotes().first().size)

        // 4. Restore 3 deleted notes
        for (i in 0 until 3) {
            val toRestore = deletedNotes[i]
            val restoreResult = noteRepository.restoreNote(toRestore)
            assertTrue("Restore must succeed", restoreResult.isSuccess)
        }
        assertEquals(25, noteRepository.observeNotes().first().size)

        // Verify structural invariants
        val finalNotes = noteRepository.observeNotes().first()
        val pinned = finalNotes.filter { it.isPinned }
        val unpinned = finalNotes.filterNot { it.isPinned }

        assertEquals(finalNotes.size, pinned.size + unpinned.size)
        // Pinned section precedes unpinned
        if (pinned.isNotEmpty() && unpinned.isNotEmpty()) {
            val lastPinnedIndex = finalNotes.indexOfLast { it.isPinned }
            val firstUnpinnedIndex = finalNotes.indexOfFirst { !it.isPinned }
            assertTrue(lastPinnedIndex < firstUnpinnedIndex)
        }
    }

    // =====================================================================================
    // WORKLOAD 6: Stream Emission Stability Under Continuous Observation
    // =====================================================================================

    @Test
    fun workload_reactiveStreamStability_preservesEmissionSequence() = runTest {
        val observedSnapshots = mutableListOf<List<Note>>()

        // Record initial
        observedSnapshots.add(noteRepository.observeNotes().first())

        // Perform 5 successive mutations
        val n1 = noteRepository.createNote("Mutation 1").getOrThrow()
        observedSnapshots.add(noteRepository.observeNotes().first())

        val n2 = noteRepository.createNote("Mutation 2").getOrThrow()
        observedSnapshots.add(noteRepository.observeNotes().first())

        noteRepository.togglePin(n1.id)
        observedSnapshots.add(noteRepository.observeNotes().first())

        noteRepository.deleteNote(n2.id)
        observedSnapshots.add(noteRepository.observeNotes().first())

        noteRepository.restoreNote(n2)
        observedSnapshots.add(noteRepository.observeNotes().first())

        // Verify step-by-step sizes: 0 -> 1 -> 2 -> 2 (pinned) -> 1 -> 2 (restored)
        assertEquals(listOf(0, 1, 2, 2, 1, 2), observedSnapshots.map { it.size })
        // Check snapshot 3 has n1 pinned
        assertTrue(observedSnapshots[3].first { it.id == n1.id }.isPinned)
    }
}
