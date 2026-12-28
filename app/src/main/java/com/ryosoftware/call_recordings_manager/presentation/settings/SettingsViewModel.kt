package com.ryosoftware.call_recordings_manager.presentation.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.ryosoftware.call_recordings_manager.di.DefaultDispatcher
import com.ryosoftware.call_recordings_manager.domain.model.AUTO_DELETE_DAYS_RANGE
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.parser.FileNameExampleGenerator
import com.ryosoftware.call_recordings_manager.domain.parser.FileNamePatternValidator
import com.ryosoftware.call_recordings_manager.domain.parser.PatternValidationResult
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.PermissionRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeleteRecordingsUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.ChangeRecordingDirectoryUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.SaveFileNamePatternUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.SavePatternResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val fileRepository: RecordingFileRepository,
    private val permissionRepository: PermissionRepository,
    private val changeRecordingDirectory: ChangeRecordingDirectoryUseCase,
    private val saveFileNamePattern: SaveFileNamePatternUseCase,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val autoDeleteRecordings: AutoDeleteRecordingsUseCase,
) : ViewModel() {

    private val settings = settingsRepository.settings

    /**
     * Text shown in the pattern fields; null until the stored pattern is loaded.
     *
     * Text-field contents are Compose state updated synchronously on every keystroke, as
     * recommended for TextField: feeding them back through the asynchronous [uiState] pipeline
     * loses characters when typing fast. [draft] mirrors them for validation.
     */
    var patternInput by mutableStateOf<FileNamePatternConfig?>(null)
        private set

    /** Format being edited. Not saved until [onSavePattern]. */
    private val draft = MutableStateFlow<FileNamePatternConfig?>(null)
    private val message = MutableStateFlow<SettingsMessage?>(null)
    private val directoryRefresh = MutableStateFlow(0)
    private val permissionRefresh = MutableStateFlow(0)
    private val autoDeleteDialog = MutableStateFlow<AutoDeleteDialogState?>(null)

    /** Loads the preview of the open dialog; cancelled with it, so that a late one is ignored. */
    private var previewJob: Job? = null

    init {
        viewModelScope.launch { setDraft(settings.first().fileNamePattern) }
    }

    private fun setDraft(pattern: FileNamePatternConfig) {
        patternInput = pattern
        draft.value = pattern
    }

    private val directoryUri: Flow<String?> = settings.map { it.directoryUri }.distinctUntilChanged()

    private val directoryState: Flow<DirectoryUiState> =
        combine(directoryUri, directoryRefresh) { uri, _ -> uri }
            .mapLatest { uri ->
                if (uri == null) {
                    DirectoryUiState.NotSelected
                } else {
                    DirectoryUiState.Selected(fileRepository.inspectDirectory(uri))
                }
            }
            .onStart { emit(DirectoryUiState.Loading) }

    private val savedPattern = settings.map { it.fileNamePattern }.distinctUntilChanged()

    private val patternState: Flow<PatternUiState?> =
        combine(draft, savedPattern) { draft, saved -> draft to saved }.mapLatest { (draft, saved) ->
            if (draft == null) return@mapLatest null
            // User-supplied regexes can be slow; keep them off the main thread.
            val (error, example) = withContext(defaultDispatcher) {
                val validation = FileNamePatternValidator.validate(draft)
                val error = (validation as? PatternValidationResult.Invalid)?.error
                error to if (error == null) FileNameExampleGenerator.generate(draft) else null
            }
            PatternUiState(
                draft = draft,
                validationError = error,
                exampleFileName = example,
                hasUnsavedChanges = draft != saved,
                isDefault = draft == FileNamePatternConfig.DEFAULT,
            )
        }.onStart { emit(null) }

    private val permanentlyDenied = settings.map { it.permanentlyDeniedPermissions }.distinctUntilChanged()

    private val permissionsState: Flow<List<PermissionUiState>> =
        combine(permissionRefresh, permanentlyDenied) { _, denied ->
            AppPermission.entries.map { PermissionUiState(it, permissionRepository.isGranted(it), it in denied) }
        }

    private val hapticFeedback = settings.map { it.hapticFeedback }.distinctUntilChanged()

    private val initialView = settings.map { it.initialView }.distinctUntilChanged()

    private val autoDelete = settings.map { AutoDeleteUiState(it.autoDeleteDays) }.distinctUntilChanged()

    val uiState: StateFlow<SettingsUiState> =
        combine(
            directoryState,
            patternState,
            directoryUri,
            message,
            // combine takes at most five flows.
            combine(
                combine(permissionsState, hapticFeedback, initialView, ::Triple),
                combine(autoDelete, autoDeleteDialog, ::Pair),
                ::Pair,
            ),
        ) { directory, pattern, uri, message, (preferences, automaticDeletion) ->
            val (permissions, haptics, view) = preferences
            val (autoDeletion, dialog) = automaticDeletion
            SettingsUiState(
                directory = directory,
                pattern = pattern,
                pickerInitialUri = uri ?: fileRepository.defaultDirectoryUri,
                message = message,
                permissions = permissions,
                hapticFeedback = haptics,
                initialView = view,
                autoDelete = autoDeletion,
                autoDeleteDialog = dialog,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onRegexChange(value: String) = editDraft { it.copy(regex = value) }

    fun onDateFormatChange(value: String) = editDraft { it.copy(dateFormat = value) }

    fun onTimeFormatChange(value: String) = editDraft { it.copy(timeFormat = value) }

    private inline fun editDraft(change: (FileNamePatternConfig) -> FileNamePatternConfig) {
        setDraft(change(patternInput ?: return))
    }

    /** Sets the draft to the initial format. Not saved until [onSavePattern]. */
    fun onRestoreDefaultFormat() {
        if (draft.value == null) return
        setDraft(FileNamePatternConfig.DEFAULT)
    }

    fun onSavePattern() {
        val pattern = draft.value ?: return
        viewModelScope.launch {
            if (saveFileNamePattern(pattern) == SavePatternResult.Saved) {
                message.value = SettingsMessage.PATTERN_SAVED
            }
            // Rejected cannot normally happen (saving is disabled while invalid); the error is
            // already shown next to the fields and the stored pattern is left untouched.
        }
    }

    /** Called with the tree URI returned by the directory picker. */
    fun onDirectorySelected(uri: String) {
        viewModelScope.launch {
            val adopted = changeRecordingDirectory(uri)
            message.value = if (adopted) SettingsMessage.DIRECTORY_SAVED else SettingsMessage.DIRECTORY_ACCESS_FAILED
            directoryRefresh.update { it + 1 }
        }
    }

    /** Re-checks the directory status, e.g. when the screen is resumed. */
    fun refreshDirectory() = directoryRefresh.update { it + 1 }

    /** Re-checks which permissions are granted, e.g. when the screen is resumed or after a request. */
    fun refreshPermissions() = permissionRefresh.update { it + 1 }

    fun onPermissionDenialChange(permission: AppPermission, permanentlyDenied: Boolean) {
        viewModelScope.launch { settingsRepository.setPermissionPermanentlyDenied(permission, permanentlyDenied) }
    }

    fun onHapticFeedbackChange(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHapticFeedback(enabled) }
    }

    fun onInitialViewChange(view: RecordingsView) {
        viewModelScope.launch { settingsRepository.setInitialView(view) }
    }

    fun onMessageShown() {
        message.value = null
    }

    /** Opens the dialog that turns the automatic deletion on, or changes its age. */
    fun onSetUpAutoDelete() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val dialog = AutoDeleteDialogState(settings.first().autoDeleteDays)
            autoDeleteDialog.value = dialog
            val preview = withContext(defaultDispatcher) { autoDeleteRecordings.preview() }
            autoDeleteDialog.value = dialog.copy(
                preview = preview?.let(AutoDeletionPreviewState::Loaded) ?: AutoDeletionPreviewState.Unreadable,
            )
        }
    }

    fun onCancelAutoDelete() {
        previewJob?.cancel()
        autoDeleteDialog.value = null
    }

    /**
     * Stores the age and deletes what is due. Only after the preview has been shown. If the screen
     * is left before the deletion ends, the check of the recordings screen completes it.
     */
    fun onConfirmAutoDelete(days: Int) {
        if (days !in AUTO_DELETE_DAYS_RANGE) return
        if (autoDeleteDialog.value?.preview !is AutoDeletionPreviewState.Loaded) return
        onCancelAutoDelete()
        viewModelScope.launch {
            settingsRepository.setAutoDeleteDays(days)
            withContext(defaultDispatcher) { autoDeleteRecordings() }
        }
    }

    fun onDisableAutoDelete() {
        viewModelScope.launch { settingsRepository.setAutoDeleteDays(null) }
    }
}
