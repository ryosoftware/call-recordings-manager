package com.ryosoftware.call_recordings_manager.presentation.recordings

import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import java.time.Instant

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
    /** File names of the favorite recordings. */
    val favorites: Set<String> = emptySet(),
    /** Only the favorites are asked for; never persisted. */
    val favoritesOnly: Boolean = false,
    /** Comments of the recordings, by file name. */
    val comments: Map<String, String> = emptyMap(),
    /** Recording whose comment dialog is open. */
    val editingComment: Recording? = null,
    /** Recordings written after this moment are marked as new; null while unknown. */
    val newSince: Instant? = null,
) {
    val isSelecting: Boolean get() = selectedIds.isNotEmpty()
}

/** What system back undoes on the recordings screen. */
enum class BackAction { CLEAR_SELECTION, CLOSE_PLAYER, HIDE_ACTIONS, CLOSE_CALLER }

/**
 * What the next press of back undoes, one thing at a time, or null if there is nothing to undo and
 * the system handles it. Playback goes before the action bar because stopping what is sounding is
 * what back is expected to do first. An action bar only counts while its card is listed: hiding one
 * that the search left out, or that is gone, would make back seem to do nothing.
 */
fun RecordingsScreenState.backAction(expandedRecordingId: String?): BackAction? {
    val listed = content as? RecordingsUiState.Content
    return when {
        isSelecting -> BackAction.CLEAR_SELECTION
        player != null -> BackAction.CLOSE_PLAYER
        expandedRecordingId != null && listed != null &&
            listed.groups.any { group -> group.recordings.any { it.id == expandedRecordingId } } ->
            BackAction.HIDE_ACTIONS
        listed?.caller != null -> BackAction.CLOSE_CALLER
        else -> null
    }
}

sealed interface RecordingsMessage

/** Outcome of deleting a single recording. */
enum class DeletionMessage : RecordingsMessage { DELETED, DELETE_NOT_FOUND, DELETE_NO_PERMISSION, DELETE_FAILED }

/** Outcome of deleting several; those that no longer existed count as [deleted]. */
data class BatchDeletion(val deleted: Int, val failed: Int) : RecordingsMessage

/** Recordings deleted automatically since the user was last told. */
data class AutoDeletion(val count: Int) : RecordingsMessage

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
        /**
         * [groups] only holds favorites. Part of the content, not only of the screen state, so that
         * the screen knows when the list it shows has changed with the filter.
         */
        val favoritesOnly: Boolean = false,
    ) : RecordingsUiState

    /** The view by caller. [callers] only holds those matching the search, if any. */
    data class Callers(
        val callers: List<CallerGroup>,
        val permissionNotices: Set<AppPermission> = emptySet(),
        /** [callers] only holds favorites, see [Content.favoritesOnly]. */
        val favoritesOnly: Boolean = false,
    ) : RecordingsUiState
}
