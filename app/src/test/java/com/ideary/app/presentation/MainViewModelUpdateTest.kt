package com.ideary.app.presentation

import com.ideary.app.core.data.repository.NoteRepository
import com.ideary.app.core.data.repository.PreferencesRepository
import com.ideary.app.core.domain.SemVer
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.model.DownloadProgress
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ReleaseInfo
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UpdateState
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.core.update.AppUpdateEngine
import com.ideary.app.presentation.state.MainUiIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelUpdateTest {

    private val sampleRelease = ReleaseInfo(
        tagName = "v1.1.0",
        version = SemVer(1, 1, 0),
        title = "Ideary v1.1.0",
        releaseNotes = "Update engine",
        apkName = "ideary-v1.1.0.apk",
        apkDownloadUrl = "https://github.com/dev-Aatif/ideary/releases/download/v1.1.0/ideary-v1.1.0.apk",
        apkSizeBytes = 1024L,
        expectedSha256 = "a".repeat(64),
        sha256AssetUrl = null,
        htmlUrl = "https://github.com/dev-Aatif/ideary/releases/tag/v1.1.0"
    )

    @Test
    fun autoUpdateCheck_respectsCooldownAndAutoCheckPreference() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val engine = FakeUpdateEngine(Result.success(sampleRelease))
        val now = 100_000_000L

        // Within 24h cooldown -> skipped
        val recentPrefs = FakePrefsRepo(
            UserPreferences(autoCheckUpdates = true, lastUpdateCheckMillis = now - 1_000L)
        )
        val vmCooldown = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = recentPrefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(now),
            currentVersionName = "1.0.0"
        )
        testScheduler.runCurrent()
        advanceUntilIdle()
        assertEquals(0, engine.checkCalls)
        assertFalse(vmCooldown.uiState.value.isUpdateDialogVisible)

        // Cooldown elapsed -> checks automatically and shows dialog
        val stalePrefs = FakePrefsRepo(
            UserPreferences(autoCheckUpdates = true, lastUpdateCheckMillis = now - MainViewModel.UPDATE_CHECK_COOLDOWN_MS - 1L)
        )
        val vmDue = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = stalePrefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(now),
            currentVersionName = "1.0.0"
        )
        testScheduler.runCurrent()
        advanceUntilIdle()
        assertEquals(1, engine.checkCalls)
        assertTrue(vmDue.uiState.value.isUpdateDialogVisible)
        assertTrue(vmDue.uiState.value.updateState is UpdateState.Available)
        assertEquals(now, stalePrefs.current().lastUpdateCheckMillis)
    }

    @Test
    fun backgroundCheckFailure_remainsSilentWhileManualCheckShowsError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val engine = FakeUpdateEngine(Result.failure(RuntimeException("Offline")))
        val prefs = FakePrefsRepo(UserPreferences(autoCheckUpdates = true, lastUpdateCheckMillis = 0L))

        val vm = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = prefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(50_000L),
            currentVersionName = "1.0.0"
        )
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isUpdateDialogVisible)
        assertTrue(vm.uiState.value.updateState is UpdateState.Error)
        assertTrue((vm.uiState.value.updateState as UpdateState.Error).isBackground)

        vm.onIntent(MainUiIntent.CheckForUpdates)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isUpdateDialogVisible)
        assertFalse((vm.uiState.value.updateState as UpdateState.Error).isBackground)
    }

    @Test
    fun downloadAndInstall_handlesPermissionGateCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var installGranted = false
        val engine = FakeUpdateEngine(
            checkResult = Result.success(sampleRelease),
            verifiedPath = "/tmp/cache/updates/ideary-update-1.1.0.apk"
        )
        val prefs = FakePrefsRepo(UserPreferences(autoCheckUpdates = false))

        val vm = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = prefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(50_000L),
            currentVersionName = "1.0.0",
            canInstallPackages = { installGranted },
            fileExists = { true }
        )

        vm.onIntent(MainUiIntent.CheckForUpdates)
        testScheduler.runCurrent()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.updateState is UpdateState.Available)

        vm.onIntent(MainUiIntent.StartUpdateDownload)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.updateState is UpdateState.PermissionRequired)
        assertNull(vm.uiState.value.pendingInstallApkPath)

        installGranted = true
        vm.onIntent(MainUiIntent.RequestInstallUpdate)
        assertTrue(vm.uiState.value.updateState is UpdateState.ReadyToInstall)
        assertEquals("/tmp/cache/updates/ideary-update-1.1.0.apk", vm.uiState.value.pendingInstallApkPath)

        vm.onIntent(MainUiIntent.ClearPendingInstall)
        assertNull(vm.uiState.value.pendingInstallApkPath)
    }

    @Test
    fun init_cleansUpOldUpdatesAsynchronously() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val engine = FakeUpdateEngine(Result.success(null))
        val prefs = FakePrefsRepo(UserPreferences(autoCheckUpdates = false))

        MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = prefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(50_000L),
            currentVersionName = "1.0.0"
        )

        assertEquals(0, engine.cleanupCalls)
        testScheduler.runCurrent()
        advanceUntilIdle()
        assertEquals(1, engine.cleanupCalls)
    }

    @Test
    fun cancelUpdateDownload_cancelsJobAndCleansUpAfterCancellation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val events = mutableListOf<String>()
        val engine = FakeUpdateEngine(
            checkResult = Result.success(sampleRelease),
            downloadFlowFactory = {
                flow {
                    emit(DownloadProgress.Progress(256L, 1024L))
                    try {
                        awaitCancellation()
                    } catch (e: CancellationException) {
                        events.add("cancelled")
                        throw e
                    }
                }
            },
            onCleanup = { events.add("cleanup") }
        )
        val prefs = FakePrefsRepo(UserPreferences(autoCheckUpdates = false))

        val vm = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = prefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(50_000L),
            currentVersionName = "1.0.0"
        )
        testScheduler.runCurrent()
        advanceUntilIdle()
        events.clear()

        vm.onIntent(MainUiIntent.CheckForUpdates)
        testScheduler.runCurrent()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.updateState is UpdateState.Available)

        vm.onIntent(MainUiIntent.StartUpdateDownload)
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.updateState is UpdateState.Downloading)

        vm.onIntent(MainUiIntent.CancelUpdateDownload)
        assertTrue(vm.uiState.value.updateState is UpdateState.Available)
        assertFalse(vm.uiState.value.isUpdateDialogVisible)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertEquals(listOf("cancelled", "cleanup"), events)
    }

    @Test
    fun downloadErrorAndRetry_andUpToDateResetsDialogVisibility() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var shouldFailDownload = true
        val engine = FakeUpdateEngine(
            checkResult = Result.success(sampleRelease),
            downloadFlowFactory = {
                flow {
                    if (shouldFailDownload) {
                        throw RuntimeException("Network dropped")
                    }
                    emit(DownloadProgress.Verified("/tmp/cache/updates/ideary-update-1.1.0.apk"))
                }
            }
        )
        val prefs = FakePrefsRepo(UserPreferences(autoCheckUpdates = false))

        val vm = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = prefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(50_000L),
            currentVersionName = "1.0.0",
            fileExists = { true }
        )

        vm.onIntent(MainUiIntent.CheckForUpdates)
        testScheduler.runCurrent()
        advanceUntilIdle()
        vm.onIntent(MainUiIntent.StartUpdateDownload)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.updateState is UpdateState.Error)
        assertTrue(vm.uiState.value.isUpdateDialogVisible)

        shouldFailDownload = false
        vm.onIntent(MainUiIntent.StartUpdateDownload)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.updateState is UpdateState.ReadyToInstall)
        assertEquals("/tmp/cache/updates/ideary-update-1.1.0.apk", vm.uiState.value.pendingInstallApkPath)

        // When a subsequent manual check resolves to UpToDate, dialog visibility is reset to false
        engine.checkResult = Result.success(null)
        vm.onIntent(MainUiIntent.CheckForUpdates)
        testScheduler.runCurrent()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.updateState is UpdateState.UpToDate)
        assertFalse(vm.uiState.value.isUpdateDialogVisible)
    }

    @Test
    fun requestInstallUpdate_evictedApk_revertsToAvailableWithMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var apkExistsOnDisk = true
        val engine = FakeUpdateEngine(
            checkResult = Result.success(sampleRelease),
            verifiedPath = "/tmp/cache/updates/ideary-update-1.1.0.apk"
        )
        val prefs = FakePrefsRepo(UserPreferences(autoCheckUpdates = false))

        val vm = MainViewModel(
            noteRepository = EmptyNoteRepo(),
            preferencesRepository = prefs,
            ioDispatcher = dispatcher,
            coroutineScope = backgroundScope,
            updateEngine = engine,
            timeProvider = FixedTimeProvider(50_000L),
            currentVersionName = "1.0.0",
            canInstallPackages = { false },
            fileExists = { apkExistsOnDisk }
        )

        vm.onIntent(MainUiIntent.CheckForUpdates)
        testScheduler.runCurrent()
        advanceUntilIdle()
        vm.onIntent(MainUiIntent.StartUpdateDownload)
        testScheduler.runCurrent()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.updateState is UpdateState.PermissionRequired)

        apkExistsOnDisk = false
        vm.onIntent(MainUiIntent.RequestInstallUpdate)

        val state = vm.uiState.value
        assertEquals(UpdateState.Available(sampleRelease), state.updateState)
        assertTrue(state.isUpdateDialogVisible)
        assertNull(state.pendingInstallApkPath)
        assertNotNull(state.userMessage)
    }

    private class FixedTimeProvider(private val now: Long) : TimeProvider {
        override fun currentTimeMillis(): Long = now
    }

    private class FakeUpdateEngine(
        var checkResult: Result<ReleaseInfo?>,
        private val verifiedPath: String = "/tmp/ideary.apk",
        private val downloadFlowFactory: ((ReleaseInfo) -> Flow<DownloadProgress>)? = null,
        private val onCleanup: (() -> Unit)? = null
    ) : AppUpdateEngine {
        var checkCalls = 0
        var cleanupCalls = 0

        override suspend fun checkForUpdate(currentVersion: String): Result<ReleaseInfo?> {
            checkCalls++
            return checkResult
        }

        override fun downloadAndVerifyApk(release: ReleaseInfo): Flow<DownloadProgress> =
            downloadFlowFactory?.invoke(release) ?: flow {
                emit(DownloadProgress.Progress(512L, 1024L))
                emit(DownloadProgress.Verified(verifiedPath))
            }

        override fun cleanupOldUpdates() {
            cleanupCalls++
            onCleanup?.invoke()
        }
    }

    private class EmptyNoteRepo : NoteRepository {
        private val flow = MutableStateFlow<List<Note>>(emptyList())
        override fun observeNotes(): Flow<List<Note>> = flow.asStateFlow()
        override suspend fun getNoteById(id: Long): Note? = null
        override suspend fun createNote(content: String): Result<Note> = Result.failure(UnsupportedOperationException())
        override suspend fun togglePin(id: Long): Result<Unit> = Result.success(Unit)
        override suspend fun deleteNote(id: Long): Result<Unit> = Result.success(Unit)
        override suspend fun restoreNote(note: Note): Result<Unit> = Result.success(Unit)
    }

    private class FakePrefsRepo(initial: UserPreferences) : PreferencesRepository {
        private val state = MutableStateFlow(initial)
        fun current(): UserPreferences = state.value
        override fun observePreferences(): Flow<UserPreferences> = state.asStateFlow()
        override suspend fun setThemeMode(mode: ThemeMode) {
            state.value = state.value.copy(themeMode = mode)
        }
        override suspend fun setShowCharacterCount(show: Boolean) {
            state.value = state.value.copy(showCharacterCount = show)
        }
        override suspend fun setDynamicColor(enabled: Boolean) {
            state.value = state.value.copy(dynamicColor = enabled)
        }
        override suspend fun setAutoCheckUpdates(enabled: Boolean) {
            state.value = state.value.copy(autoCheckUpdates = enabled)
        }
        override suspend fun setLastUpdateCheckMillis(timestampMillis: Long) {
            state.value = state.value.copy(lastUpdateCheckMillis = timestampMillis)
        }
    }
}
