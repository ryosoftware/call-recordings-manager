package com.ryosoftware.call_recordings_manager.presentation.settings

import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingDirectory
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeletionPreview

data class SettingsUiState(
    val directory: DirectoryUiState = DirectoryUiState.Loading,
    /** Null until the stored pattern has been loaded into the editor. */
    val pattern: PatternUiState? = null,
    /** Where the directory picker opens: the current directory, or the default location. */
    val pickerInitialUri: String? = null,
    /** Optional permissions and whether each is granted, in a fixed order. */
    val permissions: List<PermissionUiState> = emptyList(),
    /** Null until loaded, so that the switch is not first shown with a value it may not have. */
    val hapticFeedback: Boolean? = null,
    /** View shown when the app opens; null until loaded, as [hapticFeedback]. */
    val initialView: RecordingsView? = null,
    /** Null until loaded, as [hapticFeedback]. */
    val autoDelete: AutoDeleteUiState? = null,
    /** Set while the dialog of the automatic deletion is open. */
    val autoDeleteDialog: AutoDeleteDialogState? = null,
    val message: SettingsMessage? = null,
)

/** Age after which recordings are deleted automatically; null days while that is off. */
data class AutoDeleteUiState(val days: Int?)

data class AutoDeleteDialogState(
    /** The age in use when it was opened, or null if it was off. */
    val currentDays: Int?,
    val preview: AutoDeletionPreviewState = AutoDeletionPreviewState.Loading,
)

/** What would be deleted now, which has to be read from the folder. */
sealed interface AutoDeletionPreviewState {
    data object Loading : AutoDeletionPreviewState
    data object Unreadable : AutoDeletionPreviewState
    data class Loaded(val preview: AutoDeletionPreview) : AutoDeletionPreviewState
}

data class PermissionUiState(
    val permission: AppPermission,
    val granted: Boolean,
    /** Remembered as permanently denied (see AppSettings). */
    val permanentlyDenied: Boolean = false,
)

sealed interface DirectoryUiState {
    data object Loading : DirectoryUiState
    data object NotSelected : DirectoryUiState
    data class Selected(val directory: RecordingDirectory) : DirectoryUiState
}

/** Editor state of the file-name format: the draft being edited and its live validation. */
data class PatternUiState(
    val draft: FileNamePatternConfig,
    /** Why the drafted expression or formats cannot be used; null if they are valid. */
    val validationError: PatternError? = null,
    val hasUnsavedChanges: Boolean,
    /** A file name, with extension, that the draft accepts; null if invalid or none could be built. */
    val exampleFileName: String? = null,
    /** The draft is already the initial format. */
    val isDefault: Boolean = false,
) {
    val canSave: Boolean get() = hasUnsavedChanges && validationError == null
}

enum class SettingsMessage { PATTERN_SAVED, DIRECTORY_SAVED, DIRECTORY_ACCESS_FAILED }
