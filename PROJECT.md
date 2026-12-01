# Project: Ideary

## Architecture
Ideary is a minimalist, friction-free Android application built with Kotlin, Jetpack Compose, and Material 3 for idea capture under 300 characters with full offline persistence.

### Architectural Principles
- **Unidirectional Data Flow (UDF) & MVI**: UI emits user intents (`MainUiIntent`) to `MainViewModel`, which updates and exposes immutable `StateFlow<MainUiState>`.
- **Clean Architecture Separation**:
  - `core.model` / `core.domain`: Pure Kotlin immutable entities (`Note`, `UserPreferences`), business rules, and `NoteValidator`.
  - `core.data` / `core.database`: Room SQLite database (`IdearyDatabase`, `NoteEntity`, `NoteDao`), `NoteRepository` implementation, and DataStore Preferences.
  - `presentation`: Jetpack Compose UI components (`MainScreen`, `BottomInputBar`, `NoteStream`, `NoteCard`, `SettingsBottomSheet`), `IdearyTheme`, and `MainViewModel`.
- **Zero-Execution Compliance**: Pure JVM unit testing using MockK, Turbine, and kotlinx-coroutines-test allowing static verification and deterministic test runs via `./gradlew testDebugUnitTest`.

---

## Code Layout
```
ideary/
├── gradle/
│   ├── wrapper/
│   │   ├── gradle-wrapper.jar
│   │   └── gradle-wrapper.properties
│   └── libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   ├── schemas/
│   │   └── com.ideary.app.core.database.IdearyDatabase/
│   │       └── 1.json
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/ideary/app/
│       │   │   ├── IdearyApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── core/
│       │   │   │   ├── model/
│       │   │   │   │   ├── Note.kt
│       │   │   │   │   └── UserPreferences.kt
│       │   │   │   ├── domain/
│       │   │   │   │   ├── NoteValidator.kt
│       │   │   │   │   └── TimeProvider.kt
│       │   │   │   ├── database/
│       │   │   │   │   ├── entity/NoteEntity.kt
│       │   │   │   │   ├── dao/NoteDao.kt
│       │   │   │   │   └── IdearyDatabase.kt
│       │   │   │   └── data/
│       │   │   │       ├── repository/NoteRepository.kt
│       │   │   │       ├── repository/OfflineNoteRepository.kt
│       │   │   │       ├── repository/PreferencesRepository.kt
│       │   │   │       └── repository/DataStorePreferencesRepository.kt
│       │   │   └── presentation/
│       │   │       ├── clipboard/
│       │   │       │   └── ClipboardManagerFacade.kt
│       │   │       ├── theme/
│       │   │       │   ├── Color.kt
│       │   │       │   ├── Theme.kt
│       │   │       │   └── Type.kt
│       │   │       ├── state/
│       │   │       │   ├── MainUiState.kt
│       │   │       │   └── MainUiIntent.kt
│       │   │       ├── components/
│       │   │       │   ├── BottomInputBar.kt
│       │   │       │   ├── NoteCard.kt
│       │   │       │   ├── NoteStream.kt
│       │   │       │   ├── NoteOptionsMenu.kt
│       │   │       │   ├── NoteDetailDialog.kt
│       │   │       │   └── SettingsBottomSheet.kt
│       │   │       ├── util/
│       │   │       │   └── DateTimeFormatterUtil.kt
│       │   │       ├── MainScreen.kt
│       │   │       └── MainViewModel.kt
│       │   └── res/
│       │       ├── drawable/
│       │       ├── mipmap-anydpi-v26/
│       │       └── values/
│       │           ├── colors.xml
│       │           ├── strings.xml
│       │           └── themes.xml
│       └── test/
│           └── java/com/ideary/app/
│               ├── core/
│               │   ├── domain/NoteValidatorTest.kt
│               │   └── domain/NoteSortingTest.kt
│               ├── data/
│               │   ├── AdversarialOfflinePersistenceTest.kt
│               │   └── OfflineNoteRepositoryTest.kt
│               ├── presentation/
│               │   ├── ComposePreviewSanityTest.kt
│               │   ├── MainViewModelTest.kt
│               │   └── theme/ThemeTest.kt
│               └── e2e/
│                   ├── Tier1FeatureCoverageTest.kt
│                   ├── Tier2BoundaryTest.kt
│                   ├── Tier3CrossFeatureTest.kt
│                   ├── Tier4RealWorldWorkloadTest.kt
│                   └── Tier5AdversarialHardeningTest.kt
```

---

## Feature Inventory
| # | Feature | Description | Milestone | Source |
|---|---------|-------------|-----------|--------|
| F1 | Project Skeleton & Build Setup | Gradle Kotlin DSL, libs.versions.toml, AGP 8.7.3, Kotlin 2.0.21, Jetpack Compose BOM, dependencies | M1 | ORIGINAL_REQUEST §R1 |
| F2 | Instant Launch & Minimalist UI | Direct startup to main stream without onboarding or setup hurdles, Material 3 warm minimalist theme | M1 | ORIGINAL_REQUEST §R1 |
| F3 | Chat-like Bottom Input Bar | Bottom-anchored input bar with IME padding, synchronized insets, send button | M3 | ORIGINAL_REQUEST §R2 |
| F4 | Real-time Character Limit (< 300) | Live character counter (${count}/300) with color feedback, strictly enforcing limit <= 300 | M3 | ORIGINAL_REQUEST §R2 |
| F5 | Blank/Empty Input Rejection | Send button disabled for empty or whitespace-only inputs; validation error on invalid dispatch | M2, M3 | ORIGINAL_REQUEST §R2 |
| F6 | Synchronous Input Reset | Submitting a note immediately dispatches insert and clears input text | M3 | ORIGINAL_REQUEST §R2 |
| F7 | Offline Local Persistence | Room database (SQLite) storing notes with survival across process death and reboots | M2 | ORIGINAL_REQUEST §R4 |
| F8 | Note Ordering Logic | Pinned notes at top, secondary order newest first (`is_pinned DESC, created_at DESC`) | M2 | ORIGINAL_REQUEST §R3, R4 |
| F9 | Three-Dot Options Menu | DropdownMenu per note with Pin, Copy, Delete options | M3 | ORIGINAL_REQUEST §R3 |
| F10 | Long-Press Detail Action Popup | Long-press gesture displaying detailed modal sheet with Pin, Copy, Delete | M3 | ORIGINAL_REQUEST §R3 |
| F11 | Pin Action Toggle | Tapping pin toggles pinned state and instantly updates ordering | M2, M3 | ORIGINAL_REQUEST §R3 |
| F12 | Copy Action to Clipboard | Places note text onto Android system clipboard with confirmation feedback | M3 | ORIGINAL_REQUEST §R3 |
| F13 | Delete Action & Local Removal | Removes note from display and persistent database (with undo support) | M2, M3 | ORIGINAL_REQUEST §R3 |
| F14 | Settings & Customization View | Accessible settings sheet with ThemeMode (System, Light, Dark) & counter toggle | M2, M3 | ORIGINAL_REQUEST §R5 |
| F15 | Zero Network Dependencies | Complete offline functionality without any network calls or external sync | M2 | ORIGINAL_REQUEST §R4 |

---

## Milestones
| # | Name | Scope | Dependencies | Status |
|---|------|-------|-------------|--------|
| M1 | Project Setup & Build Infrastructure | Gradle Kotlin DSL, Version Catalog, Manifest, Application, IdearyTheme tokens | None | DONE |
| M2 | Domain Logic & Offline Persistence | Domain models, NoteValidator, Room DB, DAO, NoteRepository, DataStore Preferences, Unit Tests | M1 | DONE |
| M3 | Compose UI, Chat Bar & Note Actions | MainViewModel, BottomInputBar (<300 char), NoteStream, 3-dot menu, long-press popup, clipboard, settings sheet, ViewModel tests | M2 | DONE |
| M4 | Full E2E Verification & Hardening | 128 JVM unit tests (Tiers 1-5), adversarial fault injection, invariant verification | M3, E2E-Track | DONE |
| M5 | Google Play Store Readiness & Previews | 15 Compose @Preview functions, R8/ProGuard release rules, signing hygiene, Google Play publication audit | M4 | DONE |

---

## Interface Contracts

### 1. Domain Model (`com.ideary.app.core.model.Note`)
```kotlin
data class Note(
    val id: Long = 0,
    val content: String,
    val createdAt: Long,
    val isPinned: Boolean = false
)
```

### 2. Note Validator (`com.ideary.app.core.domain.NoteValidator`)
```kotlin
sealed interface ValidationResult {
    data object Valid : ValidationResult
    data object BlankContent : ValidationResult
    data class ExceedsLength(val currentLength: Int, val maxLength: Int = 300) : ValidationResult
}

interface NoteValidator {
    fun validate(content: String): ValidationResult
    fun isValid(content: String): Boolean = validate(content) is ValidationResult.Valid
}
```

### 3. Note Repository (`com.ideary.app.core.data.repository.NoteRepository`)
```kotlin
interface NoteRepository {
    fun observeNotes(): Flow<List<Note>>
    suspend fun getNoteById(id: Long): Note?
    suspend fun createNote(content: String): Result<Note>
    suspend fun togglePin(id: Long): Result<Unit>
    suspend fun deleteNote(id: Long): Result<Unit>
    suspend fun restoreNote(note: Note): Result<Unit>
}
```

### 4. User Preferences (`com.ideary.app.core.model.UserPreferences`)
```kotlin
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showCharacterCount: Boolean = true
)

interface PreferencesRepository {
    fun observePreferences(): Flow<UserPreferences>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setShowCharacterCount(show: Boolean)
}
```

### 5. UI State & Intent (`com.ideary.app.presentation.state`)
```kotlin
data class MainUiState(
    val notes: List<Note> = emptyList(),
    val inputText: String = "",
    val isInputValid: Boolean = false,
    val characterCount: Int = 0,
    val maxCharacters: Int = 300,
    val preferences: UserPreferences = UserPreferences(),
    val isSettingsOpen: Boolean = false,
    val activeDetailNote: Note? = null,
    val userMessage: String? = null
)

sealed interface MainUiIntent {
    data class UpdateInput(val text: String) : MainUiIntent
    data object SubmitNote : MainUiIntent
    data class TogglePin(val noteId: Long) : MainUiIntent
    data class CopyNote(val note: Note) : MainUiIntent
    data class DeleteNote(val note: Note) : MainUiIntent
    data class UndoDelete(val note: Note) : MainUiIntent
    data class OpenNoteDetail(val note: Note) : MainUiIntent
    data object CloseNoteDetail : MainUiIntent
    data class OpenSettings(val open: Boolean) : MainUiIntent
    data class ChangeTheme(val themeMode: ThemeMode) : MainUiIntent
    data class ToggleCounter(val show: Boolean) : MainUiIntent
    data object ClearMessage : MainUiIntent
}
```
