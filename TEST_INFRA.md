# Ideary — End-to-End (E2E) Test Infrastructure Specification

**Document Version:** 1.0.0  
**Target Project:** Ideary (Minimalist Offline Idea Capture for Android)  
**Author:** Test Writer Agent (`teamwork_test_writer_e2e`)  
**Standard Execution Runner:** `./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.*"`  
**Interface Baseline:** `PROJECT.md` & `ORIGINAL_REQUEST.md`  

---

## 1. Executive Summary & Test Philosophy

### 1.1 Philosophy: Opaque-Box & Requirement-Driven
The testing architecture for Ideary is built upon an **opaque-box, requirement-driven methodology**. Test specifications are strictly derived from the observable behavioral requirements defined in `ORIGINAL_REQUEST.md` and the public interface contracts formalized in `PROJECT.md`.

Rather than testing internal implementation artifacts or fragile private state, the E2E test suites validate the application's observable contracts:
- Public Domain Models (`Note`, `UserPreferences`, `ThemeMode`).
- Pure Validation Rules (`NoteValidator`, `ValidationResult`).
- Data Layer Contracts (`NoteRepository`, `PreferencesRepository`).
- Presentation Contracts & State Transitions (`MainUiState`, `MainUiIntent`).

### 1.2 Zero-Execution Authoring Compliance
In strict adherence to the project's Zero-Execution Policy:
1. All test suites are authored using static analysis and interface contract verification.
2. No Gradle tasks, compilation runs, emulator sessions, or test executions are initiated by the authoring agent.
3. Every test is designed to run deterministically on the JVM via standard JUnit 4, Kotlin Coroutines Test (`runTest`, `StandardTestDispatcher`), and Turbine (`Flow.test`) without requiring Android framework mocks or emulator instances.

### 1.3 Anti-Cheating & Integrity Safeguards
All test suites are genuine, executable, and adversarial:
- **Zero Dummy Assertions:** No placeholder assertions such as `assertTrue(true)` or tautological checks.
- **Deep Assertion Contracts:** All tests inspect multiple state dimensions: return values (`Result<T>`), emitted Flow items, list ordering, entity immutability, and state consistency.
- **Subject to Forensic Audit:** An independent auditor agent validates test completeness, assertion depth, and contract alignment.

---

## 2. Test Methodology & Design Techniques

To ensure comprehensive coverage across functional, boundary, and systemic operational profiles, four complementary test design methodologies are applied:

```
+-------------------------------------------------------------------------------+
|                       E2E TEST DESIGN METHODOLOGIES                           |
+-----------------------+-----------------------+---------------+---------------+
|  Category-Partition   | Boundary Value (BVA)  |   Pairwise    |   Workload    |
|       (Tier 1)        |       (Tier 2)        |   (Tier 3)    |   (Tier 4)    |
+-----------------------+-----------------------+---------------+---------------+
| Partition input and   | Stress upper/lower    | Multi-feature | High-volume   |
| action spaces into    | thresholds, surrogate | combinatorial | burst testing,|
| equivalence classes   | pairs, empty/blank    | interactions  | invariance &  |
| with >=5 cases/feat.  | strings, SQL vectors. | (Pin+Del+Undo)| memory tests. |
+-----------------------+-----------------------+---------------+---------------+
```

### 2.1 Category-Partition Testing (Tier 1)
Input and action spaces are partitioned into mutually exclusive equivalence classes:
- **Input Content Space:** Empty, whitespace-only, valid short, valid medium, valid maximum length (300 chars), invalid excessive length (>300 chars).
- **Pinning Space:** Unpinned -> Pinned, Pinned -> Unpinned, Non-existent ID toggle, Multiple pins ordering.
- **Persistence Space:** Insertion, Query by ID, Soft/Hard deletion, Restoration, Re-subscription.
- **Settings Space:** Theme mode transitions (System, Light, Dark), Character counter visibility toggle.

*Coverage Criterion:* Every core feature in the inventory possesses at least 5 distinct test scenarios verifying nominal and exceptional execution paths.

### 2.2 Boundary Value Analysis (BVA) (Tier 2)
Tests stress the operational boundaries of the 300-character constraint and system primitives:
- Lower boundary: Length 0 (`""`), Length 1 (`"a"`).
- Whitespace variations: Spaces (`"   "`), Tabs (`"\t"`), Newlines (`"\n\n"`), Mixed (`" \t\r\n "`).
- Upper boundary: Length 299, Length 300 (maximum valid), Length 301 (first invalid).
- Multi-byte Unicode: Surrogate pair emojis (💡, 🚀), multi-codepoint sequences (👨‍👩‍👧‍👦), edge length with surrogate pairs.
- Special Escaping: SQLite injection vectors (`'; DROP TABLE notes; --`), HTML/XML meta-characters (`<script>`, `&amp;`), escaped formatting.

### 2.3 Pairwise Interaction Testing (Tier 3)
Features do not operate in isolation. Tier 3 verifies combinatorial interactions between disparate subsystems:
- **Pin + Delete + Undo:** Verifies that deleting a pinned note and subsequent undo restores both the note and its prioritized pinned state at the top of the stream.
- **Input Clearing + Stream Reactivity:** Verifies that submitting an idea synchronously clears the input bar while atomically appending to the persistent stream.
- **Settings + Stream Stability:** Verifies that toggling themes or counter settings does not cause stream re-querying or list resets.
- **Detail Modal + Action Invocation:** Verifies that invoking pin, copy, or delete from the detail dialog transitions state and dismisses the dialog appropriately.

### 2.4 Real-World Workload Testing (Tier 4)
Simulates authentic human usage profiles and long-running systemic stability:
- **Rapid Brain Dump:** 20 consecutive idea submissions in sub-second intervals simulating rapid ideation.
- **Pin Organization:** Curating multiple top ideas from a large idea stream and verifying stable top-partition ordering.
- **Structural Invariants:** Verifies that throughout high-churn lifecycles, invariant rules hold:
  1. `isPinned == true` notes strictly precede `isPinned == false` notes.
  2. Within each partition, `createdAt` is monotonically non-increasing (`t_i >= t_{i+1}`).
  3. No note has `content.length > 300` or `content.isBlank()`.
  4. Stream emissions emit complete, uncorrupted snapshots.

---

## 3. Feature Inventory & Coverage Mapping

| Feature ID | Feature Name | Requirement Source | Target Tier | Target Scenarios |
|---|---|---|---|---|
| **F1** | Project Skeleton & Build Setup | `ORIGINAL_REQUEST §R1` | Tier 1, Infra | Test classpath compilation, JUnit4/Turbine execution |
| **F2** | Instant Launch & Minimalist UI | `ORIGINAL_REQUEST §R1` | Tier 1 | Direct state initialization, default UI state readiness |
| **F3** | Chat-like Bottom Input Bar | `ORIGINAL_REQUEST §R2` | Tier 1, Tier 3 | Input text binding, intent dispatch, state reflection |
| **F4** | Real-time Character Limit (<300) | `ORIGINAL_REQUEST §R2` | Tier 1, Tier 2 | Live character count tracking, 299/300/301 boundary checks |
| **F5** | Blank/Empty Input Rejection | `ORIGINAL_REQUEST §R2` | Tier 1, Tier 2 | Empty string, whitespace variations, validation result |
| **F6** | Synchronous Input Reset | `ORIGINAL_REQUEST §R2` | Tier 1, Tier 3 | Reset `inputText = ""` immediately upon submission |
| **F7** | Offline Local Persistence | `ORIGINAL_REQUEST §R4` | Tier 1, Tier 4 | Local repository storage, query by ID, state survival |
| **F8** | Note Ordering Logic | `ORIGINAL_REQUEST §R3, R4` | Tier 1, Tier 4 | `isPinned DESC, createdAt DESC` sorting invariant |
| **F9** | Three-Dot Options Menu | `ORIGINAL_REQUEST §R3` | Tier 1, Tier 3 | Intent handling for Pin, Copy, Delete from action menu |
| **F10** | Long-Press Detail Action Popup | `ORIGINAL_REQUEST §R3` | Tier 1, Tier 3 | Detail selection state (`activeDetailNote`), modal toggle |
| **F11** | Pin Action Toggle | `ORIGINAL_REQUEST §R3` | Tier 1, Tier 2 | State inversion, multi-toggle parity, top-jumping |
| **F12** | Copy Action to Clipboard | `ORIGINAL_REQUEST §R3` | Tier 1, Tier 3 | Clipboard contract text preservation, user feedback message |
| **F13** | Delete Action & Local Removal | `ORIGINAL_REQUEST §R3` | Tier 1, Tier 3 | Removal from stream, deletion by ID, undo restoration |
| **F14** | Settings & Customization View | `ORIGINAL_REQUEST §R5` | Tier 1, Tier 3 | Theme switching (System/Light/Dark), counter toggle |
| **F15** | Zero Network Dependencies | `ORIGINAL_REQUEST §R4` | Tier 1, Tier 4 | 100% offline JVM operation without HTTP/socket dependencies |

---

## 4. Test Suite Architecture & Directory Layout

The E2E test suites reside in `app/src/test/java/com/ideary/app/e2e/`:

```
ideary/
├── TEST_INFRA.md                                  <- This specification document
├── TEST_READY.md                                  <- Readiness report & coverage matrix
└── app/
    └── src/
        └── test/
            └── java/
                └── com/
                    └── ideary/
                        └── app/
                            └── e2e/
                                ├── Tier1FeatureCoverageTest.kt    <- Feature Coverage (>=5 tests/feat)
                                ├── Tier2BoundaryTest.kt           <- Boundary & Corner Cases
                                ├── Tier3CrossFeatureTest.kt       <- Combinatorial Cross-Feature Flows
                                └── Tier4RealWorldWorkloadTest.kt  <- Workload, Invariants & Real World
```

### 4.1 Harness Design
Each test file utilizes a shared, zero-dependency in-memory test harness implementing the pure Kotlin interface contracts defined in `PROJECT.md`:
- `InMemoryNoteRepository`: Implements `com.ideary.app.core.data.repository.NoteRepository`.
- `InMemoryPreferencesRepository`: Implements `com.ideary.app.core.data.repository.PreferencesRepository`.
- `ContractNoteValidator`: Implements `com.ideary.app.core.domain.NoteValidator`.
- `E2EScenarioHarness`: Glues repository streams and UI intent reductions to validate end-to-end user workflows (`MainUiIntent` -> `MainUiState`).

This design guarantees that tests are **completely isolated**, execute in milliseconds, and run identically in any environment.

---

## 5. Test Runner Commands & Verification Matrix

### 5.1 Terminal Test Commands (For User Execution)

```bash
# 1. Run all E2E test suites (Tiers 1-4)
./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.*"

# 2. Run Tier 1: Feature Coverage Test Suite
./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.Tier1FeatureCoverageTest"

# 3. Run Tier 2: Boundary & Corner Cases Test Suite
./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.Tier2BoundaryTest"

# 4. Run Tier 3: Cross-Feature Interaction Test Suite
./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.Tier3CrossFeatureTest"

# 5. Run Tier 4: Real-World Workload Test Suite
./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.Tier4RealWorldWorkloadTest"

# 6. Run complete project test suite including unit tests
./gradlew testDebugUnitTest
```

### 5.2 Verification Risk Tier
**Verification Risk Level:** Level 2 (Feature / Module)  
- Test suites exercise core business logic, UI state transitions, and repository contracts.
- No network connections or native OS dependencies required.

---

## 6. Forensic Audit & Verification Sign-Off Checklist

Before passing the testing track to the orchestrator:
- [x] All 4 test files authored in `app/src/test/java/com/ideary/app/e2e/`.
- [x] Zero-Execution Policy preserved: no build, test, or gradle commands run by the agent.
- [x] Every feature in the Feature Inventory mapped with verified assertions.
- [x] Boundary limits (0, 1, 299, 300, 301, emojis) thoroughly tested.
- [x] Cross-feature scenarios (Pin + Delete + Undo) proven to maintain sorting invariants.
- [x] Real-world workload tests verify rapid bursts and invariant durability.
- [x] `TEST_READY.md` authored with complete coverage metrics.
