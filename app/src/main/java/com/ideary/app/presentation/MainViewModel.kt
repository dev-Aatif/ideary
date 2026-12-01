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
import com.ideary.app.core.domain.NoteValidator
import com.ideary.app.core.domain.ValidationResult
import com.ideary.app.presentation.clipboard.ClipboardManagerFacade
import com.ideary.app.presentation.clipboard.DefaultClipboardManagerFacade
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.state.MainUiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    coroutineScope: CoroutineScope? = null
) : ViewModel() {

    private val scope = coroutineScope ?: viewModelScope

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /**
     * Last text captured via [MainUiIntent.CopyNote], accessible for inspection and testing.
     */
    var lastCopiedText: String? = null
        private set

    init {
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

        // Observe continuous user preferences stream
        scope.launch {
            preferencesRepository.observePreferences().collect { prefs ->
                _uiState.update { current ->
                    current.copy(preferences = prefs)
                }
            }
        }
    }

    /**
     * Non-suspending entry point for UI events emitted from Jetpack Compose components.
     */
    fun onIntent(intent: MainUiIntent) {
        scope.launch(ioDispatcher) {
            handleIntent(intent)
        }
    }

    /**
     * Suspending dispatch entry point allowing sequential, deterministic execution in tests.
     */
    suspend fun dispatch(intent: MainUiIntent) {
        handleIntent(intent)
    }

    private suspend fun handleIntent(intent: MainUiIntent) {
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
            }

            is MainUiIntent.SubmitNote -> {
                val currentText = _uiState.value.inputText
                if (validator.isValid(currentText)) {
                    val result = noteRepository.createNote(currentText)
                    if (result.isSuccess) {
                        val latestNotes = noteRepository.observeNotes().first()
                        _uiState.update { current ->
                            current.copy(
                                notes = latestNotes,
                                inputText = "",
                                characterCount = 0,
                                isInputValid = false
                            )
                        }
                    }
                }
            }

            is MainUiIntent.TogglePin -> {
                noteRepository.togglePin(intent.noteId)
                val latestNotes = noteRepository.observeNotes().first()
                _uiState.update { current ->
                    val updatedDetail = current.activeDetailNote?.let { detail ->
                        latestNotes.find { it.id == detail.id }
                    }
                    current.copy(
                        notes = latestNotes,
                        activeDetailNote = updatedDetail
                    )
                }
            }

            is MainUiIntent.CopyNote -> {
                lastCopiedText = intent.note.content
                clipboardFacade?.copyText(intent.note.content)
                _uiState.update { current ->
                    current.copy(userMessage = "Idea copied to clipboard")
                }
            }

            is MainUiIntent.DeleteNote -> {
                noteRepository.deleteNote(intent.note.id)
                val latestNotes = noteRepository.observeNotes().first()
                _uiState.update { current ->
                    current.copy(
                        notes = latestNotes,
                        userMessage = "Idea deleted",
                        activeDetailNote = if (current.activeDetailNote?.id == intent.note.id) null else current.activeDetailNote
                    )
                }
            }

            is MainUiIntent.UndoDelete -> {
                noteRepository.restoreNote(intent.note)
                val latestNotes = noteRepository.observeNotes().first()
                _uiState.update { current ->
                    current.copy(
                        notes = latestNotes,
                        userMessage = "Idea restored"
                    )
                }
            }

            is MainUiIntent.OpenNoteDetail -> {
                _uiState.update { current ->
                    current.copy(activeDetailNote = intent.note)
                }
            }

            is MainUiIntent.CloseNoteDetail -> {
                _uiState.update { current ->
                    current.copy(activeDetailNote = null)
                }
            }

            is MainUiIntent.OpenSettings -> {
                _uiState.update { current ->
                    current.copy(isSettingsOpen = intent.open)
                }
            }

            is MainUiIntent.ChangeTheme -> {
                preferencesRepository.setThemeMode(intent.themeMode)
                val latestPrefs = preferencesRepository.observePreferences().first()
                _uiState.update { current ->
                    current.copy(preferences = latestPrefs)
                }
            }

            is MainUiIntent.ToggleCounter -> {
                preferencesRepository.setShowCharacterCount(intent.show)
                val latestPrefs = preferencesRepository.observePreferences().first()
                _uiState.update { current ->
                    current.copy(preferences = latestPrefs)
                }
            }

            is MainUiIntent.ToggleDynamicColor -> {
                preferencesRepository.setDynamicColor(intent.enabled)
                val latestPrefs = preferencesRepository.observePreferences().first()
                _uiState.update { current ->
                    current.copy(preferences = latestPrefs)
                }
            }

            is MainUiIntent.ClearMessage -> {
                _uiState.update { current ->
                    current.copy(userMessage = null)
                }
            }
        }
    }

    companion object {
        /**
         * Factory provider for instantiating [MainViewModel] with production dependencies.
         */
        fun provideFactory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val database = IdearyDatabase.getInstance(context)
                val noteRepo = OfflineNoteRepository(database.noteDao())
                val prefsRepo = DataStorePreferencesRepository(context.idearyDataStore)
                val clipboardFacade = DefaultClipboardManagerFacade(context)
                return MainViewModel(
                    noteRepository = noteRepo,
                    preferencesRepository = prefsRepo,
                    validator = DefaultNoteValidator.INSTANCE,
                    clipboardFacade = clipboardFacade
                ) as T
            }
        }
    }
}
