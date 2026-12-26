# Ideary

A minimalist, offline-first Android application for friction-free idea capture under 300 characters, built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore.

## Features

- **Instant Idea Capture:** Launches directly into the note stream with a chat-like bottom input bar and synchronized IME insets.
- **300-Character Limit:** Real-time character counter (`count/300`) with strict validation and blank/whitespace-only rejection.
- **Offline Local Persistence:** All notes and preferences are stored 100% offline in Room (`IdearyDatabase`) and Jetpack DataStore with zero cloud sync or telemetry.
- **Optional GitHub Releases Updates:** `INTERNET` and `REQUEST_INSTALL_PACKAGES` are used solely for optional in-app update checks against GitHub Releases and verified APK installs (SHA-256 + signing certificate checks).
- **Pinned-First Ordering:** Pinned notes remain at the top of the stream, ordered by creation timestamp descending (`is_pinned DESC, created_at DESC`).
- **Quick Note Actions:** Three-dot options menu and long-press detail modal supporting **Pin**, **Copy**, and **Delete** (with **Undo**).
- **Customization:** Settings sheet with `ThemeMode` (`SYSTEM`, `LIGHT`, `DARK`) and character counter visibility toggle persisted via Jetpack DataStore.

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin 2.0.21 (JVM 21) |
| Build | Gradle 8.10.2, AGP 8.7.3, KSP 2.0.21-1.0.28 |
| UI | Jetpack Compose (BOM 2024.10.01), Material 3 |
| Persistence | Room 2.6.1, Jetpack DataStore Preferences 1.1.1 |
| Async | Kotlin Coroutines 1.9.0, `StateFlow` |
| Testing | JUnit 4, MockK, Turbine, `kotlinx-coroutines-test` |

- **SDK Targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`

## Architecture

Ideary follows Clean Architecture with Unidirectional Data Flow (UDF / MVI):

- `com.ideary.app.core.model` — Immutable domain models (`Note`, `UserPreferences`, `ThemeMode`)
- `com.ideary.app.core.domain` — Validation rules (`NoteValidator`) and time abstraction (`TimeProvider`)
- `com.ideary.app.core.database` — Room database (`IdearyDatabase`), entity (`NoteEntity`), and DAO (`NoteDao`), with exported schemas in `app/schemas/`
- `com.ideary.app.core.data` — Repository interfaces and implementations (`OfflineNoteRepository`, `DataStorePreferencesRepository`)
- `com.ideary.app.presentation` — `MainViewModel`, `MainUiState`, `MainUiIntent`, `MainScreen`, Compose UI components, and Material 3 theme

For full interface contracts and milestone history, see [PROJECT.md](PROJECT.md).

## Getting Started

### Prerequisites

- Android Studio (Ladybug or newer) or Android SDK with API 35
- JDK 21

### Build & Test

```bash
# Build debug APK
./gradlew assembleDebug

# Run all JVM unit tests
./gradlew testDebugUnitTest

# Run only the E2E test suite
./gradlew testDebugUnitTest --tests "com.ideary.app.e2e.*"
```

For test methodology and suite details, see [TEST_INFRA.md](TEST_INFRA.md) and [TEST_READY.md](TEST_READY.md).
