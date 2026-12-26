package com.ideary.app.presentation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ideary.app.core.data.repository.DataStorePreferencesRepository
import com.ideary.app.core.data.repository.NoteRepository
import com.ideary.app.core.data.repository.OfflineNoteRepository
import com.ideary.app.core.data.repository.PreferencesRepository
import com.ideary.app.core.data.repository.idearyDataStore
import com.ideary.app.core.database.IdearyDatabase
import com.ideary.app.core.domain.DefaultNoteValidator
import com.ideary.app.core.domain.DefaultTimeProvider
import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.TimeProvider
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.core.model.DownloadProgress
import com.ideary.app.core.model.Note
import com.ideary.app.core.model.ReleaseInfo
import com.ideary.app.core.model.StreamFilter
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.core.model.UpdateState
import com.ideary.app.core.model.UserPreferences
import com.ideary.app.core.update.AppUpdateEngine
import com.ideary.app.core.update.GitHubUpdateEngine
import com.ideary.app.presentation.clipboard.ClipboardManagerFacade
import com.ideary.app.presentation.clipboard.DefaultClipboardManagerFacade
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.state.MainUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * MainViewModel is the central state holder and business logic coordinator for Ideary.
 * Follows Unidirectional Data Flow (UDF) & MVI architecture, transforming [MainUiIntent]
 * actions into an immutable, reactive [StateFlow] of [MainUiState].
 *
 * @param noteRepository Repository managing offline notes persistence.
 * @param preferencesRepository Repository managing user preferences (theme mode, counter visibility).
 * @param validator Validator enforcing character bounds (<= 300) and non-blank content rules.
 * @param clipboardFacade Abstraction for copying text to the Android clipboard or JVM test fixture.
 * @param ioDispatcher Coroutine dispatcher for background IO operations.
 * @param coroutineScope Optional scope override for deterministic coroutine test execution.
 */
class MainViewModel(
    private val noteRepository: NoteRepository,
    private val preferencesRepository: PreferencesRepository,
    private val validator: NoteValidator = DefaultNoteValidator.INSTANCE,
    private val clipboardFacade: ClipboardManagerFacade? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    coroutineScope: CoroutineScope? = null,
    private val updateEngine: AppUpdateEngine? = null,
    private val timeProvider: TimeProvider = DefaultTimeProvider(),
    private val currentVersionName: String = "1.0.0",
    private val canInstallPackages: () -> Boolean = { true },
    private val fileExists: (String) -> Boolean = { File(it).exists() }
) : ViewModel() {

    private val scope = coroutineScope ?: viewModelScope
    private val ioMutex = Mutex()
    private var updateJob: Job? = null
    private var latestDiscoveredRelease: ReleaseInfo? = null
    private var hasEvaluatedAutoUpdate = false

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /**
     * Scoped stream of user preferences so root theme containers do not recompose on keystrokes.
     */
    val preferencesState: StateFlow<UserPreferences> = uiState
        .map { it.preferences }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserPreferences()
        )

    /**
     * Last text captured via [MainUiIntent.CopyNote], accessible for inspection and testing.
     */
    var lastCopiedText: String? = null
        private set

    init {
        if (updateEngine != null) {
            scope.launch(ioDispatcher) {
                runCatching { updateEngine.cleanupOldUpdates() }
            }
        }

        // Observe continuous reactive note stream
        scope.launch {
            noteRepository.observeNotes().collect { notes ->
                _uiState.update { current ->
                    val updatedDetail = current.activeDetailNote?.let { detail ->
                        notes.find { it.id == detail.id }
                    }
                    current.copy(
                        notes = notes,
                        activeDetailNote = updatedDetail
                    )
                }
            }
        }

        // Observe continuous user preferences stream and trigger cooldown-gated auto update check
        scope.launch {
            preferencesRepository.observePreferences().collect { prefs ->
                _uiState.update { current ->
                    current.copy(preferences = prefs)
                }
                if (!hasEvaluatedAutoUpdate) {
                    hasEvaluatedAutoUpdate = true
                    if (updateEngine != null && prefs.autoCheckUpdates) {
                        val elapsed = timeProvider.currentTimeMillis() - prefs.lastUpdateCheckMillis
                        if (prefs.lastUpdateCheckMillis == 0L || elapsed >= UPDATE_CHECK_COOLDOWN_MS) {
                            launchUpdateCheck(isManual = false)
                        }
                    }
                }
            }
        }
    }

    /**
     * Non-suspending entry point for UI events emitted from Jetpack Compose components.
     * Pure UI state transitions run synchronously to preserve keystroke ordering;
     * persistence operations are serialized on [ioDispatcher] via [ioMutex].
     */
    fun onIntent(intent: MainUiIntent) {
        if (handleImmediateIntent(intent)) return

        if (intent is MainUiIntent.SubmitNote) {
            val (draft, isTask) = claimValidDraft() ?: return
            scope.launch(ioDispatcher) {
                ioMutex.withLock {
                    persistSubmittedNote(draft, isTask)
                }
            }
            return
        }

        scope.launch(ioDispatcher) {
            ioMutex.withLock {
                handleSuspendedIntent(intent)
            }
        }
    }

    /**
     * Suspending dispatch entry point allowing sequential, deterministic execution in tests.
     */
    suspend fun dispatch(intent: MainUiIntent) {
        if (handleImmediateIntent(intent)) return

        if (intent is MainUiIntent.SubmitNote) {
            val (draft, isTask) = claimValidDraft() ?: return
            ioMutex.withLock {
                persistSubmittedNote(draft, isTask)
            }
            return
        }

        ioMutex.withLock {
            handleSuspendedIntent(intent)
        }
    }

    /**
     * Handles pure synchronous UI intents without coroutine dispatch overhead or reordering.
     * Returns true if the intent was fully handled synchronously.
     */
    private fun handleImmediateIntent(intent: MainUiIntent): Boolean {
        when (intent) {
            is MainUiIntent.UpdateInput -> {
                val validation = validator.validate(intent.text)
                _uiState.update { current ->
                    current.copy(
                        inputText = intent.text,
                        characterCount = intent.text.length,
                        isInputValid = validation is ValidationResult.Valid
                    )
                }
                return true
            }

            is MainUiIntent.ToggleInputMode -> {
                _uiState.update { current ->
                    current.copy(isTaskInputMode = !current.isTaskInputMode)
                }
                return true
            }

            is MainUiIntent.SetInputMode -> {
                _uiState.update { current ->
                    current.copy(isTaskInputMode = intent.isTask)
                }
                return true
            }

            is MainUiIntent.SelectFilter -> {
                _uiState.update { current ->
                    val nextTaskMode = when (intent.filter) {
                        StreamFilter.TASKS -> true
                        StreamFilter.NOTES -> false
                        StreamFilter.ALL -> current.isTaskInputMode
                    }
                    current.copy(
                        selectedFilter = intent.filter,
                        isTaskInputMode = nextTaskMode
                    )
                }
                return true
            }

            is MainUiIntent.SetArchiveView -> {
                _uiState.update { current ->
                    current.copy(
                        isArchiveView = intent.active,
                        isSearchActive = false,
                        searchQuery = ""
                    )
                }
                return true
            }

            is MainUiIntent.CopyNote -> {
                lastCopiedText = intent.note.content
                clipboardFacade?.copyText(intent.note.content)
                _uiState.update { current ->
                    current.withMessage(
                        if (intent.note.isTask) "Task copied to clipboard" else "Idea copied to clipboard"
                    )
                }
                return true
            }

            is MainUiIntent.OpenNoteDetail -> {
                _uiState.update { current ->
                    current.copy(activeDetailNote = intent.note)
                }
                return true
            }

            is MainUiIntent.CloseNoteDetail -> {
                _uiState.update { current ->
                    current.copy(activeDetailNote = null)
                }
                return true
            }

            is MainUiIntent.OpenSettings -> {
                _uiState.update { current ->
                    current.copy(isSettingsOpen = intent.open)
                }
                return true
            }

            is MainUiIntent.ClearMessage -> {
                _uiState.update { current ->
                    current.copy(
                        userMessage = null,
                        undoableNote = null,
                        undoableArchiveNote = null
                    )
                }
                return true
            }

            is MainUiIntent.SetSearchActive -> {
                _uiState.update { current ->
                    current.copy(
                        isSearchActive = intent.active,
                        searchQuery = if (intent.active) current.searchQuery else ""
                    )
                }
                return true
            }

            is MainUiIntent.UpdateSearchQuery -> {
                _uiState.update { current ->
                    current.copy(searchQuery = intent.query)
                }
                return true
            }

            is MainUiIntent.ShowUpdateDialog -> {
                _uiState.update { current ->
                    current.copy(isUpdateDialogVisible = true)
                }
                return true
            }

            is MainUiIntent.DismissUpdateDialog -> {
                _uiState.update { current ->
                    current.copy(isUpdateDialogVisible = false)
                }
                return true
            }

            is MainUiIntent.ClearPendingInstall -> {
                _uiState.update { current ->
                    current.copy(pendingInstallApkPath = null)
                }
                return true
            }

            is MainUiIntent.RequestInstallUpdate -> {
                handleInstallRequest()
                return true
            }

            is MainUiIntent.CancelUpdateDownload -> {
                cancelActiveUpdateDownload()
                return true
            }

            is MainUiIntent.CheckForUpdates -> {
                launchUpdateCheck(isManual = true)
                return true
            }

            is MainUiIntent.StartUpdateDownload -> {
                launchUpdateDownload()
                return true
            }

            else -> return false
        }
    }

    /**
     * Atomically validates and claims the current input draft and mode so rapid double-taps
     * cannot submit duplicate notes before persistence completes.
     */
    private fun claimValidDraft(): Pair<String, Boolean>? {
        val previous = _uiState.getAndUpdate { current ->
            if (validator.isValid(current.inputText)) {
                current.copy(
                    inputText = "",
                    characterCount = 0,
                    isInputValid = false
                )
            } else {
                current
            }
        }
        return if (validator.isValid(previous.inputText)) {
            previous.inputText to previous.isTaskInputMode
        } else {
            null
        }
    }

    private suspend fun persistSubmittedNote(draft: String, isTask: Boolean) {
        val result = noteRepository.createNote(draft, isTask = isTask)
        result.onSuccess { createdNote ->
            _uiState.update { current ->
                val nextNotes = if (current.notes.any { it.id == createdNote.id }) {
                    current.notes
                } else {
                    (current.notes + createdNote).sortedWith(NOTE_COMPARATOR)
                }
                current.copy(
                    notes = nextNotes,
                    scrollToTopEvent = current.scrollToTopEvent + 1L
                )
            }
        }.onFailure {
            _uiState.update { current ->
                if (current.inputText.isEmpty()) {
                    current.copy(
                        inputText = draft,
                        characterCount = draft.length,
                        isInputValid = validator.isValid(draft)
                    ).withMessage(if (isTask) "Failed to save task" else "Failed to save idea")
                } else {
                    current.withMessage(if (isTask) "Failed to save task" else "Failed to save idea")
                }
            }
        }
    }

    private suspend fun handleSuspendedIntent(intent: MainUiIntent) {
        when (intent) {
            is MainUiIntent.UpdateNote -> {
                if (!validator.isValid(intent.content)) {
                    _uiState.update { current ->
                        current.withMessage("Note must be 1–${Note.MAX_CONTENT_LENGTH} characters")
                    }
                    return
                }
                noteRepository.updateNote(intent.noteId, intent.content)
                    .onSuccess { updatedNote ->
                        _uiState.update { current ->
                            val updatedNotes = current.notes.map { note ->
                                if (note.id == updatedNote.id) updatedNote else note
                            }.sortedWith(NOTE_COMPARATOR)
                            val updatedDetail = if (current.activeDetailNote?.id == updatedNote.id) {
                                updatedNote
                            } else {
                                current.activeDetailNote
                            }
                            current.copy(
                                notes = updatedNotes,
                                activeDetailNote = updatedDetail
                            ).withMessage("Idea updated")
                        }
                    }
                    .onFailure {
                        _uiState.update { current ->
                            current.withMessage("Failed to update idea")
                        }
                    }
            }

            is MainUiIntent.TogglePin -> {
                noteRepository.togglePin(intent.noteId)
                    .onSuccess {
                        val updated = noteRepository.getNoteById(intent.noteId)
                        if (updated != null) {
                            _uiState.update { current ->
                                val updatedNotes = current.notes.map { note ->
                                    if (note.id == updated.id) updated else note
                                }.sortedWith(NOTE_COMPARATOR)
                                val updatedDetail = if (current.activeDetailNote?.id == updated.id) {
                                    updated
                                } else {
                                    current.activeDetailNote
                                }
                                current.copy(
                                    notes = updatedNotes,
                                    activeDetailNote = updatedDetail
                                )
                            }
                        }
                    }
                    .onFailure { error ->
                        if (error !is NoSuchElementException) {
                            _uiState.update { current ->
                                current.withMessage("Failed to update pin")
                            }
                        }
                    }
            }

            is MainUiIntent.ToggleTaskCompleted -> {
                noteRepository.toggleCompleted(intent.noteId)
                    .onSuccess {
                        val updated = noteRepository.getNoteById(intent.noteId)
                        if (updated != null) {
                            _uiState.update { current ->
                                val updatedNotes = current.notes.map { note ->
                                    if (note.id == updated.id) updated else note
                                }.sortedWith(NOTE_COMPARATOR)
                                val updatedDetail = if (current.activeDetailNote?.id == updated.id) {
                                    updated
                                } else {
                                    current.activeDetailNote
                                }
                                current.copy(
                                    notes = updatedNotes,
                                    activeDetailNote = updatedDetail
                                )
                            }
                        }
                    }
                    .onFailure { error ->
                        if (error !is NoSuchElementException) {
                            _uiState.update { current ->
                                current.withMessage("Failed to update task status")
                            }
                        }
                    }
            }

            is MainUiIntent.ArchiveNote -> {
                noteRepository.setArchived(intent.note.id, isArchived = true)
                    .onSuccess {
                        _uiState.update { current ->
                            val updatedNotes = current.notes.map { note ->
                                if (note.id == intent.note.id) note.copy(isArchived = true) else note
                            }.sortedWith(NOTE_COMPARATOR)
                            current.copy(
                                notes = updatedNotes,
                                activeDetailNote = if (current.activeDetailNote?.id == intent.note.id) null else current.activeDetailNote
                            ).withMessage(
                                message = if (intent.note.isTask) "Task archived" else "Idea archived",
                                undoArchiveNote = intent.note
                            )
                        }
                    }
                    .onFailure {
                        _uiState.update { current ->
                            current.withMessage("Failed to archive")
                        }
                    }
            }

            is MainUiIntent.UnarchiveNote -> {
                noteRepository.setArchived(intent.note.id, isArchived = false)
                    .onSuccess {
                        _uiState.update { current ->
                            val updatedNotes = current.notes.map { note ->
                                if (note.id == intent.note.id) note.copy(isArchived = false) else note
                            }.sortedWith(NOTE_COMPARATOR)
                            current.copy(
                                notes = updatedNotes,
                                activeDetailNote = if (current.activeDetailNote?.id == intent.note.id) null else current.activeDetailNote
                            ).withMessage("Restored from archive")
                        }
                    }
                    .onFailure {
                        _uiState.update { current ->
                            current.withMessage("Failed to restore from archive")
                        }
                    }
            }

            is MainUiIntent.DeleteNote -> {
                noteRepository.deleteNote(intent.note.id)
                    .onSuccess {
                        _uiState.update { current ->
                            current.copy(
                                notes = current.notes.filterNot { it.id == intent.note.id },
                                activeDetailNote = if (current.activeDetailNote?.id == intent.note.id) null else current.activeDetailNote
                            ).withMessage("Idea deleted", undoNote = intent.note)
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { current ->
                            if (error is NoSuchElementException) {
                                current.copy(
                                    notes = current.notes.filterNot { it.id == intent.note.id },
                                    activeDetailNote = if (current.activeDetailNote?.id == intent.note.id) null else current.activeDetailNote
                                ).withMessage("Idea deleted", undoNote = intent.note)
                            } else {
                                current.withMessage("Failed to delete idea")
                            }
                        }
                    }
            }

            is MainUiIntent.UndoDelete -> {
                noteRepository.restoreNote(intent.note)
                    .onSuccess {
                        _uiState.update { current ->
                            val nextNotes = if (current.notes.any { it.id == intent.note.id }) {
                                current.notes
                            } else {
                                (current.notes + intent.note).sortedWith(NOTE_COMPARATOR)
                            }
                            current.copy(notes = nextNotes).withMessage("Idea restored")
                        }
                    }
                    .onFailure {
                        _uiState.update { current ->
                            current.withMessage("Failed to restore idea")
                        }
                    }
            }

            is MainUiIntent.ChangeTheme -> {
                updatePreferencesSafely(
                    errorMessage = "Failed to update theme",
                    persist = { preferencesRepository.setThemeMode(intent.themeMode) },
                    transform = { it.copy(themeMode = intent.themeMode) }
                )
            }

            is MainUiIntent.ToggleCounter -> {
                updatePreferencesSafely(
                    errorMessage = "Failed to update counter setting",
                    persist = { preferencesRepository.setShowCharacterCount(intent.show) },
                    transform = { it.copy(showCharacterCount = intent.show) }
                )
            }

            is MainUiIntent.ToggleDynamicColor -> {
                updatePreferencesSafely(
                    errorMessage = "Failed to update color setting",
                    persist = { preferencesRepository.setDynamicColor(intent.enabled) },
                    transform = { it.copy(dynamicColor = intent.enabled) }
                )
            }

            is MainUiIntent.ToggleAutoUpdate -> {
                updatePreferencesSafely(
                    errorMessage = "Failed to update auto-check setting",
                    persist = { preferencesRepository.setAutoCheckUpdates(intent.enabled) },
                    transform = { it.copy(autoCheckUpdates = intent.enabled) }
                )
            }

            else -> Unit
        }
    }

    private suspend inline fun updatePreferencesSafely(
        errorMessage: String,
        persist: () -> Unit,
        crossinline transform: (UserPreferences) -> UserPreferences
    ) {
        try {
            persist()
            _uiState.update { current ->
                current.copy(preferences = transform(current.preferences))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            _uiState.update { current ->
                current.withMessage(errorMessage)
            }
        }
    }

    private fun MainUiState.withMessage(
        message: String,
        undoNote: Note? = null,
        undoArchiveNote: Note? = null
    ): MainUiState = copy(
        userMessage = message,
        messageId = messageId + 1L,
        undoableNote = undoNote,
        undoableArchiveNote = undoArchiveNote
    )

    private fun launchUpdateCheck(isManual: Boolean) {
        val currentUpdateState = _uiState.value.updateState
        if (currentUpdateState is UpdateState.Checking || currentUpdateState is UpdateState.Downloading) {
            return
        }
        val engine = updateEngine
        if (engine == null) {
            if (isManual) {
                _uiState.update { current ->
                    current.copy(
                        updateState = UpdateState.UpToDate(currentVersionName),
                        isUpdateDialogVisible = false
                    ).withMessage("You're on the latest version (v$currentVersionName)")
                }
            }
            return
        }

        updateJob?.cancel()
        updateJob = scope.launch(ioDispatcher) {
            if (isManual) {
                _uiState.update { it.copy(updateState = UpdateState.Checking) }
            }
            val result = engine.checkForUpdate(currentVersionName)
            result.onSuccess { release ->
                runCatching {
                    preferencesRepository.setLastUpdateCheckMillis(timeProvider.currentTimeMillis())
                }
                if (release != null) {
                    latestDiscoveredRelease = release
                    _uiState.update { current ->
                        current.copy(
                            updateState = UpdateState.Available(release),
                            isUpdateDialogVisible = true
                        )
                    }
                } else {
                    latestDiscoveredRelease = null
                    _uiState.update { current ->
                        val next = current.copy(
                            updateState = UpdateState.UpToDate(currentVersionName),
                            isUpdateDialogVisible = false
                        )
                        if (isManual) next.withMessage("You're on the latest version (v$currentVersionName)") else next
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (isManual) {
                    _uiState.update { current ->
                        current.copy(
                            updateState = UpdateState.Error(
                                message = error.message ?: "Unable to check for updates",
                                isBackground = false
                            ),
                            isUpdateDialogVisible = true
                        )
                    }
                } else {
                    _uiState.update { current ->
                        current.copy(
                            updateState = UpdateState.Error(
                                message = error.message ?: "Unable to check for updates",
                                isBackground = true
                            )
                        )
                    }
                }
            }
        }
    }

    private fun launchUpdateDownload() {
        val engine = updateEngine ?: return
        val release = when (val state = _uiState.value.updateState) {
            is UpdateState.Available -> state.release
            is UpdateState.Error -> latestDiscoveredRelease
            else -> latestDiscoveredRelease
        }
        if (release == null) {
            launchUpdateCheck(isManual = true)
            return
        }

        updateJob?.cancel()
        updateJob = scope.launch(ioDispatcher) {
            _uiState.update { current ->
                current.copy(
                    updateState = UpdateState.Downloading(release, progressPercent = null),
                    isUpdateDialogVisible = true
                )
            }
            try {
                engine.downloadAndVerifyApk(release).collect { event ->
                    when (event) {
                        is DownloadProgress.Progress -> {
                            _uiState.update { current ->
                                current.copy(
                                    updateState = UpdateState.Downloading(
                                        release = release,
                                        progressPercent = event.percent
                                    )
                                )
                            }
                        }
                        is DownloadProgress.Verified -> {
                            if (canInstallPackages()) {
                                _uiState.update { current ->
                                    current.copy(
                                        updateState = UpdateState.ReadyToInstall(release, event.apkFilePath),
                                        isUpdateDialogVisible = true,
                                        pendingInstallApkPath = event.apkFilePath
                                    )
                                }
                            } else {
                                _uiState.update { current ->
                                    current.copy(
                                        updateState = UpdateState.PermissionRequired(release, event.apkFilePath),
                                        isUpdateDialogVisible = true
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { current ->
                    current.copy(
                        updateState = UpdateState.Error(
                            message = t.message ?: "Failed to download or verify update",
                            isBackground = false
                        ),
                        isUpdateDialogVisible = true
                    )
                }
            }
        }
    }

    private fun cancelActiveUpdateDownload() {
        val jobToCancel = updateJob
        updateJob = null
        val release = latestDiscoveredRelease
        _uiState.update { current ->
            current.copy(
                updateState = if (release != null) UpdateState.Available(release) else UpdateState.Idle,
                isUpdateDialogVisible = false
            )
        }
        scope.launch(ioDispatcher) {
            jobToCancel?.cancelAndJoin()
            runCatching { updateEngine?.cleanupOldUpdates() }
        }
    }

    private fun handleInstallRequest() {
        val (release, apkPath) = when (val state = _uiState.value.updateState) {
            is UpdateState.ReadyToInstall -> state.release to state.apkFilePath
            is UpdateState.PermissionRequired -> state.release to state.apkFilePath
            else -> return
        }
        if (!fileExists(apkPath)) {
            latestDiscoveredRelease = release
            _uiState.update { current ->
                current.copy(
                    updateState = UpdateState.Available(release),
                    isUpdateDialogVisible = true,
                    pendingInstallApkPath = null
                ).withMessage("Downloaded update was cleared from cache. Please download again.")
            }
            return
        }
        if (canInstallPackages()) {
            _uiState.update { current ->
                current.copy(
                    updateState = UpdateState.ReadyToInstall(release, apkPath),
                    pendingInstallApkPath = apkPath
                )
            }
        } else {
            _uiState.update { current ->
                current.copy(
                    updateState = UpdateState.PermissionRequired(release, apkPath),
                    isUpdateDialogVisible = true
                )
            }
        }
    }

    companion object {
        const val UPDATE_CHECK_COOLDOWN_MS = 24L * 60L * 60L * 1000L

        private val NOTE_COMPARATOR = compareByDescending<Note> { it.isPinned }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.id }

        /**
         * Factory provider for instantiating [MainViewModel] with production dependencies.
         */
        fun provideFactory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = context.applicationContext
                val database = IdearyDatabase.getInstance(appContext)
                val noteRepo = OfflineNoteRepository(database.noteDao())
                val prefsRepo = DataStorePreferencesRepository(appContext.idearyDataStore)
                val clipboardFacade = DefaultClipboardManagerFacade(appContext)
                val versionName = runCatching {
                    appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
                }.getOrNull() ?: "1.0.0"
                return MainViewModel(
                    noteRepository = noteRepo,
                    preferencesRepository = prefsRepo,
                    validator = DefaultNoteValidator.INSTANCE,
                    clipboardFacade = clipboardFacade,
                    updateEngine = GitHubUpdateEngine(appContext),
                    timeProvider = DefaultTimeProvider(),
                    currentVersionName = versionName,
                    canInstallPackages = { appContext.packageManager.canRequestPackageInstalls() }
                ) as T
            }
        }
    }
}
