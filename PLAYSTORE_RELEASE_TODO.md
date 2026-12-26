# Ideary — Play Store Release, Polish & Performance Tracker

**Created:** 2026-12-21  
**Source Audit:** [`.audit/AUDIT_REPORT.md`](.audit/AUDIT_REPORT.md)  
**Baseline Snapshot:** `248/248` JVM unit tests passing, `0` Android Lint errors (`59` warnings: `1` `OldTargetApi`, `4` `UnusedResources`, `3` `AndroidGradlePluginVersion`, `51` `GradleDependency`).  
**Open Audit Findings:** `1 Critical` | `2 High` | `10 Medium` | `8 Low`

---

## Progress Tracker

| Category | Total | Fixed | Remaining |
| :--- | :---: | :---: | :---: |
| **P0 — Play Store Release Blockers** | 3 | 0 | 3 |
| **P1 — High-ROI Polish, Reliability & Security** | 8 | 0 | 8 |
| **P2 — Test Coverage, CI & Hardening** | 11 | 0 | 11 |
| **Performance & Reliability Optimizations (Top 5 ROI)** | 5 | 0 | 5 |

---

## Next Up (Recommended Immediate Order)

1. **P0 Blockers (`SEC-01` → `BUILD-01` → `REL-01`):** Split `play` vs. `github` product flavors to strip self-updater/permissions from Play builds, target API 36, and eliminate the Room-vs-ViewModel toggle race.
2. **P1 Polish, Reliability & Security (`SEC-05`, `REL-02`, `REL-03`, `SEC-03`, `REL-05`, `UI-01`, `UI-02`, `UI-04`):** Harden cloud backup & update lifecycle, preserve dialog edit drafts across config changes, and fix narrow-viewport/font-scale/TalkBack polish issues.
3. **P2 Hardening, Tests & CI (`BUILD-02`, `BUILD-03`, `REL-04/06/07/08`, `NET-02`, `SEC-04/06`, `UI-03`, `UnusedResources`) + Remaining Perf Items:** Add instrumented Room/Compose tests, GitHub Actions CI, localized strings/timestamps, SQLite archive indexing, and download progress throttling.

---

## Remaining Items

### P0 — Play Store Release Blockers

- [ ] **`SEC-01` (Critical)** — Unconditional `REQUEST_INSTALL_PACKAGES` & GitHub APK Self-Updater in Release Builds  
  - **Location:** `app/src/main/AndroidManifest.xml:5-6,30-38`, `app/build.gradle.kts:58-75`, `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:819`, `app/src/main/java/com/ideary/app/presentation/components/SettingsBottomSheet.kt:227-314`  
  - **Issue:** Single release build unconditionally includes `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `FileProvider`, `GitHubUpdateEngine`, and updater UI, violating Google Play Device & Network Abuse and restricted permission policies.  
  - **Fix Direction:** Add `play` and `github` `productFlavors` in `app/build.gradle.kts`; move `REQUEST_INSTALL_PACKAGES`, `INTERNET`, and `FileProvider` to `app/src/github/AndroidManifest.xml`; inject `updateEngine = null` in `play`; hide App Updates UI in `SettingsBottomSheet.kt` when updates are disabled.

- [ ] **`BUILD-01` (High)** — `compileSdk` / `targetSdk` Pinned to 35 (`OldTargetApi`) & Outdated AGP/Dependencies  
  - **Location:** `app/build.gradle.kts:19,24`, `gradle/libs.versions.toml:3-19`  
  - **Issue:** `targetSdk = 35` triggers `OldTargetApi` in `lintDebug` (alongside 3 `AndroidGradlePluginVersion` and 51 `GradleDependency` warnings) and blocks Play Console submission once API 36 targeting is enforced.  
  - **Fix Direction:** Bump `compileSdk` and `targetSdk` to `36` in `app/build.gradle.kts`, verify edge-to-edge and predictive-back behavior on Android 16, and update AGP/AndroidX/Compose/Room versions in `gradle/libs.versions.toml`.

- [ ] **`REL-01` (High)** — Race Between Room `observeNotes()` Flow and Manual Boolean Negation in Pin/Task Toggles  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:419-467`  
  - **Issue:** `TogglePin` / `ToggleTaskCompleted` `.onSuccess` manually negates `!note.isPinned` / `!note.isCompleted` after Room's `observeNotes()` Flow has already emitted the flipped state, inverting UI state relative to SQLite.  
  - **Fix Direction:** Remove manual boolean negation in `.onSuccess` and rely on Room's `observeNotes()` Flow as the single source of truth (or return the persisted value from the repository and assign it idempotently).

---

### P1 — High-ROI Polish, Reliability & Security

- [ ] **`SEC-05` (Medium)** — Unencrypted Cloud Backup of `ideary.db` & Opt-Out-Less First-Launch Network Request  
  - **Location:** `app/src/main/AndroidManifest.xml:10-12`, `app/src/main/res/xml/data_extraction_rules.xml:3-6`, `app/src/main/res/xml/backup_rules.xml:2-5`, `app/src/main/java/com/ideary/app/core/data/repository/DataStorePreferencesRepository.kt:61`, `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:122-130`  
  - **Issue:** `allowBackup="true"` allows unencrypted cloud backup / `adb backup` extraction of `ideary.db`, and `autoCheckUpdates` defaults to `true`, contacting `api.github.com` on first launch without opt-in.  
  - **Fix Direction:** Add `disableIfNoEncryptionCapabilities="true"` in `data_extraction_rules.xml` and `requireFlags="clientSideEncryption"` in `backup_rules.xml` (or exclude `domain="database"` from `<cloud-backup>`), and default `autoCheckUpdates` to `false` (or remove auto-update in `play`).

- [ ] **`REL-02` (Medium)** — Update Download Cancellation Race, Uninterruptible Socket Read & Main-Thread Cache Cleanup  
  - **Location:** `app/src/main/java/com/ideary/app/core/update/GitHubUpdateEngine.kt:102,170,222-283`, `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:140-141,315-318,688-701,757-768`  
  - **Issue:** Restarting or double-tapping downloads while a prior socket read blocks for up to 30s shares deterministic file paths (`ideary-update-${release.version}.apk[.tmp]`), allowing the cancelled `finally` block to delete active files; `CancelUpdateDownload` also runs `cleanupOldUpdates()` synchronously on the Main thread.  
  - **Fix Direction:** Guard `launchUpdateDownload()` against re-entry while `Downloading`, call `connection.disconnect()` on cancellation, isolate per-attempt temp files or use a `Mutex`, and run `cleanupOldUpdates()` on `ioDispatcher` after joining the cancelled job.

- [ ] **`REL-03` (Medium)** — Uncaught `ActivityNotFoundException` / `SecurityException` in `ApkInstaller` & Stuck `ReadyToInstall` on Cache Eviction  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/update/ApkInstaller.kt:18-42`, `app/src/main/java/com/ideary/app/presentation/MainScreen.kt:193-194,415`, `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:770-791`  
  - **Issue:** Uncaught `startActivity(intent)` crashes on restricted/MDM/work-profile devices, and cache eviction of `cacheDir/updates` causes `launchInstallIntent` to return silently while `MainScreen` clears `pendingInstallApkPath`, leaving `UpdateDialog` stuck.  
  - **Fix Direction:** Wrap `startActivity` in `ApkInstaller` with `runCatching` returning a `Result`/`Boolean` to emit `UpdateState.Error`, and check `File(apkPath).exists()` in `handleInstallRequest()` (falling back to `UpdateState.Available(release)` if evicted).

- [ ] **`SEC-03` (Medium)** — Permissive APK Signer Verification (`signingCertificateHistory` + `any`) & Missing `versionCode` Downgrade Check  
  - **Location:** `app/src/main/java/com/ideary/app/core/update/ApkSignatureVerifier.kt:26-39,63-74`  
  - **Issue:** Reading `signingCertificateHistory` and matching with `any` accepts rotated/historical or co-signed untrusted signers, and missing `archiveVersionCode > installedVersionCode` lets older signed APKs reach `ReadyToInstall`.  
  - **Fix Direction:** Compare `signingInfo.apkContentsSigners` on API 28+ using exact set equality (`archiveCerts == installedCerts`) on all API levels, and enforce `PackageInfoCompat.getLongVersionCode(archiveInfo) > PackageInfoCompat.getLongVersionCode(installedInfo)`.

- [ ] **`REL-05` (Medium)** — Unsaved Note Edits Silently Discarded on Configuration Change in `NoteDetailDialog`  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/components/NoteDetailDialog.kt:111-112`  
  - **Issue:** `isEditing` and `draftContent` use `remember` instead of `rememberSaveable`, discarding unsaved edits on rotation, dark-mode toggle, or font-scale change.  
  - **Fix Direction:** Use `rememberSaveable(note.id)` for `isEditing` and `rememberSaveable(note.id, note.content)` for `draftContent` (or hoist edit draft state into `MainUiState`).

- [ ] **`UI-01` (Medium)** — TopAppBar Search `TextField` Vertically Clips Text at `fontScale >= 1.5x`  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainScreen.kt:202,214-235`  
  - **Issue:** Material 3 `TextField` (32dp default vertical contentPadding) inside a fixed 64dp `TopAppBar` title slot clips search text and placeholder at `fontScale >= 1.5x`.  
  - **Fix Direction:** Replace `TextField` with a vertically centered `BasicTextField` inside `Box(contentAlignment = Alignment.CenterStart)` without 32dp vertical padding, or adopt Material 3 `SearchBar`.

- [ ] **`UI-02` (Medium)** — Filter Chips, Detail `AssistChip` Row & Paired Action Buttons Clip/Truncate on Narrow Viewports  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainScreen.kt:314-337`, `app/src/main/java/com/ideary/app/presentation/components/NoteDetailDialog.kt:123-197,334-461`  
  - **Issue:** Non-scrolling `FilterChip` `Row` clips `Tasks` on 320dp screens; inner `Row` in `NoteDetailDialog` blocks `AssistChip` wrapping inside `FlowRow`; paired `weight(1f)` buttons truncate `Unarchive`/`Archive`/`Delete` labels on narrow viewports.  
  - **Fix Direction:** Add `horizontalScroll(rememberScrollState())` (or `FlowRow`) to filter chips, place `AssistChip`s directly in `FlowRow`, and reduce button horizontal `contentPadding` or stack buttons vertically at large font scales.

- [ ] **`UI-04` (Medium)** — Character-Limit Overflow in `BottomInputBar` Lacks Error & Live-Region Accessibility Semantics  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/components/BottomInputBar.kt:142-172,205-229`  
  - **Issue:** `OutlinedTextField` omits `isError` and `semantics { error(...) }`, and the counter `Text` lacks `liveRegion = LiveRegionMode.Polite`, leaving TalkBack users without overflow error announcements.  
  - **Fix Direction:** Pass `isError = characterCount > maxCharacters`, attach `semantics { if (characterCount > maxCharacters) error(...) }`, and add `liveRegion = LiveRegionMode.Polite` to the counter announcement.

---

### P2 — Test Coverage, CI & Hardening

- [ ] **`BUILD-02` (Medium)** — Zero Instrumented Tests (`androidTest`) for Room `MIGRATION_1_2`, SQLite DAO Queries & Compose UI  
  - **Location:** `app/build.gradle.kts:127-137`, `app/src/main/java/com/ideary/app/core/database/IdearyDatabase.kt:30-36`  
  - **Issue:** `app/src/androidTest/` does not exist; Room v1 → v2 migration, real SQLite queries, and Compose UI/a11y flows are untested on Android runtime.  
  - **Fix Direction:** Add `app/src/androidTest/` tests using `MigrationTestHelper` (v1 → v2), real `NoteDao` SQLite queries, and `createComposeRule` UI/a11y checks (`androidx.compose.ui:ui-test-junit4`).

- [ ] **`BUILD-03` (Medium)** — Missing CI Pipeline & Silent Unsigned Release Build Fallback  
  - **Location:** `app/build.gradle.kts:62-65`  
  - **Issue:** No `.github/workflows/` CI checks exist, and `release` silently omits `signingConfig` when `releaseSigning.storeFile?.exists() != true`.  
  - **Fix Direction:** Add GitHub Actions CI running `testDebugUnitTest`, `lintDebug`, and an R8 release check on PRs, and fail Gradle configuration when CI release packaging lacks signing credentials.

- [ ] **`REL-04` (Low)** — Backward Wall-Clock Jump Suppresses Automatic Update Checks Indefinitely  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:124-129`  
  - **Issue:** Negative `elapsed = currentTimeMillis - prefs.lastUpdateCheckMillis` evaluates cooldown check as `false`.  
  - **Fix Direction:** Treat negative `elapsed` as expired (`elapsed < 0L`).

- [ ] **`REL-06` (Low)** — Non-`@Volatile` `latestDiscoveredRelease` & `runCatching` Swallowing `CancellationException`  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:76,644-656`  
  - **Issue:** `latestDiscoveredRelease` is written on IO and read on Main without synchronization; `runCatching` swallows `CancellationException`.  
  - **Fix Direction:** Annotate `latestDiscoveredRelease` with `@Volatile` (or store in `_uiState`) and replace `runCatching` with `try/catch` that rethrows `CancellationException`.

- [ ] **`REL-07` (Low)** — `openValidatedConnection` Rejects Legitimate `api.github.com` 3xx Redirects on `hop >= 1`  
  - **Location:** `app/src/main/java/com/ideary/app/core/update/GitHubUpdateEngine.kt:127-135`  
  - **Issue:** `if (isApiRequest && hop == 0)` falls through to `isAllowedDownloadUrl` on redirects, throwing `SecurityException` on API redirects.  
  - **Fix Direction:** Validate all API redirect hops with `if (isApiRequest)`.

- [ ] **`REL-08` (Low)** — Unconsumed `scrollToTopEvent` Resets `LazyColumn` Scroll Position on Configuration Changes  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainScreen.kt:175-188`  
  - **Issue:** `scrollToTopEvent >= 1L` is never reset, re-triggering `animateScrollToItem` after Activity recreation.  
  - **Fix Direction:** Track last handled `scrollToTopEvent` in `rememberSaveable` or dispatch an intent to consume/reset it.

- [ ] **`NET-02` (Low)** — Unchecked Generic Cast in `GitHubReleaseParser` Throws `ClassCastException`/`NPE` on Malformed `assets`  
  - **Location:** `app/src/main/java/com/ideary/app/core/update/GitHubReleaseParser.kt:29-39`  
  - **Issue:** `root["assets"] as? List<Map<String, Any?>>` succeeds under type erasure and crashes if array elements are primitives or `null`.  
  - **Fix Direction:** Use `(root["assets"] as? List<*>)?.filterIsInstance<Map<*, *>>()` with safe string-key lookups.

- [ ] **`SEC-04` (Low)** — Missing `android:usesCleartextTraffic="false"` Guardrail for API 26–27  
  - **Location:** `app/src/main/AndroidManifest.xml:8-17`, `app/build.gradle.kts:23`  
  - **Issue:** `minSdk = 26` allows cleartext HTTP by default on Android 8.0/8.1 without an explicit manifest or network security config flag.  
  - **Fix Direction:** Add `android:usesCleartextTraffic="false"` on `<application>` (or configure `network_security_config.xml`).

- [ ] **`SEC-06` (Low)** — `UpdateUrlValidator` Allows `userInfo`/Non-443 Ports/Arbitrary GitHub Paths & Forwards Headers Across Redirects  
  - **Location:** `app/src/main/java/com/ideary/app/core/update/UpdateUrlValidator.kt:13-29`, `app/src/main/java/com/ideary/app/core/update/GitHubUpdateEngine.kt:127-144`  
  - **Issue:** Allows `uri.userInfo`, non-443 ports, and arbitrary `github.com` paths, and attaches custom headers on redirect hops (`hop >= 1`).  
  - **Fix Direction:** Reject `uri.userInfo != null`, require port `-1` or `443`, pin `github.com` download path to `/dev-Aatif/ideary/releases/download/`, and attach custom headers only on `hop == 0`.

- [ ] **`UI-03` (Low)** — Hardcoded English Snackbar/Error Strings & Non-Localized Relative Timestamps  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:234-747`, `app/src/main/java/com/ideary/app/presentation/util/DateTimeFormatterUtil.kt:35-44`  
  - **Issue:** >20 Snackbar/error messages and `<7`-day relative timestamps (`"Just now"`, `"${diffMinutes}m ago"`, etc.) are hardcoded in English, ignoring `locale` and hurting RTL/localization.  
  - **Fix Direction:** Replace hardcoded strings in `MainViewModel` with typed `@StringRes` descriptors resolved in Compose, and localize `<7`-day relative timestamps using string/plural resources or `DateUtils.getRelativeTimeSpanString`.

- [ ] **`LINT-01` (Lint Cleanup)** — Remove 4 `UnusedResources` Warnings Flagged by `lintDebug`  
  - **Location:** `app/src/main/res/drawable/ic_lightbulb_outlined.xml:2`, `app/src/main/res/values/strings.xml:40,41,80` (`mode_note`, `mode_task`, `detail_action_delete`)  
  - **Issue:** Four unused resources remain in `res/` after recent UI updates.  
  - **Fix Direction:** Remove the unused drawable and 3 unused string entries so `lintDebug` reports 0 `UnusedResources` warnings.

---

### Performance & Reliability Optimizations (Top 5 ROI)

- [ ] **OPT-01** — Eliminate Redundant Client-Side Sorting & Double-Negation in `MainViewModel` Mutations *(overlaps with `REL-01`)*  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:364,400,425,450,475,498,543`  
  - **Fix Direction:** Rely on Room's indexed `observeAllNotes()` Flow (`ORDER BY is_pinned DESC, created_at DESC, id DESC`) as the single source of truth instead of copying/re-sorting `current.notes` on every write.

- [ ] **OPT-02** — Throttle APK Download Progress Emissions *(github flavor)*  
  - **Location:** `app/src/main/java/com/ideary/app/core/update/GitHubUpdateEngine.kt:99-111`  
  - **Fix Direction:** Emit `DownloadProgress.Progress` only when integer percentage changes or `>= 100ms` has elapsed, avoiding ~600–3,200 redundant `StateFlow` updates and `UpdateDialog` recompositions per download.

- [ ] **OPT-03** — Move Update Cache Cleanup Off Main Thread & Disconnect Socket on Cancellation *(overlaps with `REL-02`)*  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/MainViewModel.kt:757-768`, `app/src/main/java/com/ideary/app/core/update/GitHubUpdateEngine.kt:102,264-283`  
  - **Fix Direction:** Disconnect `HttpURLConnection` on cancellation and run `cleanupOldUpdates()` on `ioDispatcher` after joining `updateJob`.

- [ ] **OPT-04** — Push Archive Filtering into SQLite with an `is_archived` Composite Index  
  - **Location:** `app/src/main/java/com/ideary/app/core/database/dao/NoteDao.kt:22-23`, `app/src/main/java/com/ideary/app/presentation/MainScreen.kt:108-130`  
  - **Fix Direction:** Add a composite index on `(is_archived, is_pinned, created_at)` (requires Room DB migration) and observe active vs. archived queries separately instead of loading/filtering all archived notes in memory.

- [ ] **OPT-05** — Memoize `CustomAccessibilityAction` Lists & Cache `DateTimeFormatter` Instances  
  - **Location:** `app/src/main/java/com/ideary/app/presentation/components/NoteCard.kt:78-89`, `app/src/main/java/com/ideary/app/presentation/util/DateTimeFormatterUtil.kt:42`  
  - **Fix Direction:** Wrap `a11yActions` in `remember(note.id, note.isTask, note.isCompleted, note.isPinned, note.isArchived, ...)` and cache `DateTimeFormatter` objects keyed by `(locale, zoneId)`.

---

## Completed / Fixed Log

| Date | ID | Summary | Verification |
| :--- | :--- | :--- | :--- |
| — | — | *No items completed yet. Move checked items here with date, fix summary, and test/lint verification.* | — |

---

## Verification Commands

```bash
# 1. Secret & signing hygiene check
git ls-files | grep -E 'keystore|jks|local\.properties|\.env|google-services\.json|signing\.properties' || true

# 2. JVM unit tests & Android Lint (target: 0 errors, 0 OldTargetApi / UnusedResources warnings)
./gradlew testDebugUnitTest lintDebug --no-daemon

# 3. Release R8 verification (after adding play/github flavors and verifying signing config)
./gradlew assemblePlayRelease bundlePlayRelease --no-daemon

# 4. Instrumented Room migration & Compose UI tests (once app/src/androidTest/ is added)
./gradlew connectedDebugAndroidTest --no-daemon
```
