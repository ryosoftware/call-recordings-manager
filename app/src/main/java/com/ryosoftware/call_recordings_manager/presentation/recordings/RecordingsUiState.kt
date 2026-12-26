package com.ryosoftware.call_recordings_manager.presentation.recordings

import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.player.PlaybackError

data class RecordingsScreenState(
    val content: RecordingsUiState = RecordingsUiState.Loading,
    /** A manual refresh is in progress (pull-to-refresh indicator). */
    val isRefreshing: Boolean = false,
    /** Recording loaded in the player panel, or null when the panel is closed. */
    val player: PlayerUiState? = null,
    /** Recordings waiting for the user to confirm their deletion, in list order. */
    val pendingDeletion: List<Recording> = emptyList(),
    /** One-off message to show (snackbar). */
    val message: RecordingsMessage? = null,
    /** Permissions remembered as permanently denied (see AppSettings). */
    val permanentlyDeniedPermissions: Set<AppPermission> = emptySet(),
    /** Recordings of [content] in the multiple selection. */
    val selectedIds: Set<String> = emptySet(),
) {
    val isSelecting: Boolean get() = selectedIds.isNotEmpty()
}

sealed interface RecordingsMessage

/** Outcome of deleting a single recording. */
enum class DeletionMessage : RecordingsMessage { DELETED, DELETE_NOT_FOUND, DELETE_NO_PERMISSION, DELETE_FAILED }

/** Outcome of deleting several; those that no longer existed count as [deleted]. */
data class BatchDeletion(val deleted: Int, val failed: Int) : RecordingsMessage

data class PlayerUiState(
    val recording: Recording,
    val isPlaying: Boolean,
    val positionMillis: Long,
    /** Total duration; falls back to the duration read for the list until the player knows it. */
    val durationMillis: Long?,
    val error: PlaybackError?,
)

sealed interface RecordingsUiState {
    data object Loading : RecordingsUiState
    data object NoDirectory : RecordingsUiState
    data class DirectoryUnavailable(val status: DirectoryStatus) : RecordingsUiState
    data object ReadError : RecordingsUiState
    data class InvalidPattern(val error: PatternError) : RecordingsUiState

    /** The directory is readable but holds no recordings matching the pattern. */
    data object Empty : RecordingsUiState

    /**
     * Recordings to show. [groups] only holds those matching the search, if any: it is empty when
     * nothing matches.
     */
    data class Content(
        val groups: List<RecordingDayGroup>,
        /** Some durations are still being read; a missing one is then "pending", not "unknown". */
        val durationsPending: Boolean,
        /** Optional permissions not granted whose notice has not been hidden: a banner offers them. */
        val permissionNotices: Set<AppPermission> = emptySet(),
        /** Set when [groups] holds all the recordings of this caller, and only those. */
        val caller: CallerGroup? = null,
    ) : RecordingsUiState

    /** The view by caller. [callers] only holds those matching the search, if any. */
    data class Callers(
        val callers: List<CallerGroup>,
        val permissionNotices: Set<AppPermission> = emptySet(),
    ) : RecordingsUiState
}
