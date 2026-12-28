package com.ryosoftware.call_recordings_manager.presentation.recordings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.ryosoftware.call_recordings_manager.di.DefaultDispatcher
import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import com.ryosoftware.call_recordings_manager.domain.grouping.groupRecordingsByCaller
import com.ryosoftware.call_recordings_manager.domain.grouping.groupRecordingsByDay
import com.ryosoftware.call_recordings_manager.domain.matching.PhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionRepository
import com.ryosoftware.call_recordings_manager.domain.repository.CommentsRepository
import com.ryosoftware.call_recordings_manager.domain.repository.FavoritesRepository
import com.ryosoftware.call_recordings_manager.domain.repository.LastAccessRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import com.ryosoftware.call_recordings_manager.domain.search.RecordingSearch
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeleteRecordingsUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.DeleteRecordingUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.ObserveDirectoryChangesUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.ObserveRecordingsUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.RecordingsInUse
import com.ryosoftware.call_recordings_manager.domain.usecase.RecordingsState
import com.ryosoftware.call_recordings_manager.player.AudioPlayer
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class RecordingsViewModel @Inject constructor(
    observeRecordings: ObserveRecordingsUseCase,
    private val settingsRepository: SettingsRepository,
    private val player: AudioPlayer,
    private val deleteRecording: DeleteRecordingUseCase,
    private val observeDirectoryChanges: ObserveDirectoryChangesUseCase,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val numberMatcher: PhoneNumberMatcher,
    private val favoritesRepository: FavoritesRepository,
    private val commentsRepository: CommentsRepository,
    private val lastAccessRepository: LastAccessRepository,
    private val autoDeleteRecordings: AutoDeleteRecordingsUseCase,
    private val autoDeletionRepository: AutoDeletionRepository,
    private val recordingsInUse: RecordingsInUse,
) : ViewModel() {

    private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val isRefreshing = MutableStateFlow(false)
    private var hasResumed = false

    /** The automatic deletion in progress, if any. */
    private var autoDeletion: Job? = null

    /** Ids of recordings whose comment is being written to storage, still to be seen as protected. */
    private val savingComments = mutableListOf<String>()

    /** Recording loaded in the player panel. */
    private val loaded = MutableStateFlow<Recording?>(null)
    private val pendingDeletion = MutableStateFlow<List<Recording>>(emptyList())
    private val message = MutableStateFlow<RecordingsMessage?>(null)

    /** Recording whose comment is being edited; kept here so the dialog survives rotation. */
    private val editingComment = MutableStateFlow<Recording?>(null)

    /** Ids of the recordings selected to act on them together; empty outside multiple selection. */
    private val selection = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Text of the search field. Kept as Compose state, updated synchronously, so the field never
     * loses keystrokes; [searches] carries it to the filtering.
     */
    var searchQuery by mutableStateOf("")
        private set
    private val searches = MutableStateFlow(RecordingSearch(""))

    /** Id of the recording whose action bar is shown, at most one; kept here so it survives rotation. */
    var expandedRecordingId by mutableStateOf<String?>(null)
        private set

    /** View being browsed; null until the initial one has been read from the settings. */
    private val view = MutableStateFlow<RecordingsView?>(null)

    /**
     * Numbers the open caller had when it was opened, or null if none is open. Numbers rather than
     * the group, which changes as contacts arrive (groups may merge) and recordings are deleted.
     */
    private val openCaller = MutableStateFlow<Set<String>?>(null)

    /** Only the favorites are listed. Not persisted: the app always opens showing everything. */
    private val favoritesOnly = MutableStateFlow(false)

    /**
     * File names the list is restricted to, or null if it is not. Distinct, so that marking a
     * favorite while everything is listed does not regroup the list.
     */
    private val favoritesFilter: Flow<Set<String>?> =
        combine(favoritesOnly, favoritesRepository.favorites) { only, favorites -> favorites.takeIf { only } }
            .distinctUntilChanged()

    /**
     * The search and the comments it looks into, none while it is not active, so that editing a
     * comment without a search does not regroup the list.
     */
    private val commentedSearch: Flow<Pair<RecordingSearch, Map<String, String>>> =
        combine(searches, commentsRepository.comments) { search, comments ->
            search to if (search.isActive) comments else emptyMap()
        }.distinctUntilChanged()

    /** Index of the last load delivered, to tell loads apart from search and view changes. */
    private var lastLoad = -1

    private val content = combine(
        // Conflated before the mapping: while a large list is being grouped, the partial updates
        // that pile up are superseded by the latest one and need not be grouped at all.
        observeRecordings(refreshes)
            .conflate()
            .onEach(::updateLoadedDetails)
            .map { it.toLoad() }
            .withIndex(),
        commentedSearch,
        view,
        openCaller,
        favoritesFilter,
    ) { load, (search, comments), view, open, only ->
        IndexedValue(load.index, load.value.show(search, comments, view, open, only))
    }
        // Grouping and filtering thousands of recordings must not run on the main thread.
        .flowOn(defaultDispatcher)
        // Load indices restart from zero each time the flow is collected again: a remembered index
        // could then match the first load and leave the refresh indicator on.
        .onStart { lastLoad = -1 }
        .transform { (load, content) ->
            emit(content)
            // A manual refresh ends once its result is shown (not when the search or view change).
            if (load != lastLoad && content != RecordingsUiState.Loading) {
                lastLoad = load
                isRefreshing.value = false
            }
        }

    /**
     * The content along with the selected recordings it shows. Combined here, once, because
     * [content] is cold, and so that the playback ticks do not redo it.
     */
    private val selectableContent = combine(content, selection) { content, selected ->
        if (selected.isEmpty()) return@combine content to selected
        val shown = content.idsAmong(selected)
        // Forgotten, so that a recording that comes back is not selected again.
        if (shown.size < selected.size && content != RecordingsUiState.Loading) {
            selection.compareAndSet(selected, shown)
        }
        content to shown
    }

    /**
     * Hidden notices and remembered denials. They only change what is shown: they do not reload the
     * recordings.
     */
    private val noticeSettings = settingsRepository.settings
        .map { it.hiddenPermissionNotices to it.permanentlyDeniedPermissions }
        .distinctUntilChanged()

    private val playerState: Flow<PlayerUiState?> = combine(loaded, player.state) { recording, playback ->
        if (recording == null) return@combine null
        val current = playback.id == recording.id
        PlayerUiState(
            recording = recording,
            isPlaying = current && playback.isPlaying,
            positionMillis = if (current) playback.positionMillis else 0,
            durationMillis = playback.durationMillis.takeIf { current } ?: recording.audioDuration?.toMillis(),
            error = playback.error.takeIf { current },
        )
    }

    val uiState: StateFlow<RecordingsScreenState> =
        combine(
            selectableContent,
            noticeSettings,
            isRefreshing,
            playerState,
            // Comments join here for display, past the grouping; only an active search filters by them.
            // So does the reference for the new marks, which must not regroup the list.
            combine(
                combine(pendingDeletion, message, ::Pair),
                combine(favoritesRepository.favorites, favoritesOnly, ::Pair),
                combine(commentsRepository.comments, editingComment, lastAccessRepository.newSince, ::Triple),
                ::Triple,
            ),
        ) { (content, selected), (hidden, denied), refreshing, player, (deletionAndMessage, favoritesState, commentsState) ->
            val visible = when (content) {
                is RecordingsUiState.Content -> content.copy(permissionNotices = content.permissionNotices - hidden)
                is RecordingsUiState.Callers -> content.copy(permissionNotices = content.permissionNotices - hidden)
                else -> content
            }
            val (deletion, message) = deletionAndMessage
            val (favorites, only) = favoritesState
            val (comments, editing, newSince) = commentsState
            RecordingsScreenState(
                visible, refreshing, player, deletion, message, denied, selected, favorites, only, comments, editing,
                newSince,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordingsScreenState())

    init {
        // Read once: changing the setting must not move the user out of what they are looking at.
        viewModelScope.launch {
            val initial = settingsRepository.settings.first().initialView
            view.compareAndSet(null, initial)
        }
        // A file deleted by another app: reload the list so it disappears from it too.
        player.state
            .map { it.error }
            .distinctUntilChanged()
            .filter { it == PlaybackError.FILE_NOT_FOUND }
            .onEach { refreshes.tryEmit(Unit) }
            .launchIn(viewModelScope)
        autoDelete()
    }

    /**
     * Deletes what is due on entering the app, without holding up the list, and tells what has been
     * deleted automatically since the last time, the background runs included.
     */
    private fun autoDelete() {
        if (autoDeletion?.isActive == true) return
        autoDeletion = viewModelScope.launch {
            val deleted = withContext(defaultDispatcher) { autoDeleteRecordings() }
            if (deleted > 0) refreshes.tryEmit(Unit)
            val count = autoDeletionRepository.deletedCount()
            // Another message is not replaced: the count stays stored for the next time.
            if (count > 0) message.compareAndSet(null, AutoDeletion(count))
        }
    }

    /** Tells the automatic deletion what it must leave alone. Called wherever that changes. */
    private fun updateInUse() {
        recordingsInUse.hold(this, (listOfNotNull(loaded.value?.id, editingComment.value?.id) + savingComments).toSet())
    }

    /** Tap on a card: shows its action bar, hiding any other, or hides it if it was shown. */
    fun onToggleActions(recording: Recording) {
        expandedRecordingId = recording.id.takeIf { it != expandedRecordingId }
    }

    fun onHideActions() {
        expandedRecordingId = null
    }

    /**
     * Switches between the list of all recordings and that of callers. The choice is also stored
     * as the initial view, so the app opens in the last one chosen.
     */
    fun onSwitchView() {
        leaveList()
        openCaller.value = null
        val shown = view.updateAndGet {
            if (it == RecordingsView.BY_CALLER) RecordingsView.ALL else RecordingsView.BY_CALLER
        }!!
        viewModelScope.launch { settingsRepository.setInitialView(shown) }
    }

    /** Tap on a caller: shows all its recordings. */
    fun onOpenCaller(caller: CallerGroup) {
        leaveList()
        openCaller.value = caller.numbers.toSet()
    }

    /**
     * Shows all the recordings of the caller of [recording], from a card of the current view, which
     * stays as it is: closing the caller returns to it.
     */
    fun onOpenCallerOf(recording: Recording) {
        leaveList()
        openCaller.value = setOf(recording.phoneNumber)
    }

    /** Back from the recordings of a caller to the list it was opened from. */
    fun onCloseCaller() {
        leaveList()
        openCaller.value = null
    }

    /** Selection and open action bar belong to the list being left. */
    private fun leaveList() {
        onClearSelection()
        expandedRecordingId = null
    }

    /** Text typed in the search field: the list shows only the recordings that match it. */
    fun onSearchQueryChange(query: String) {
        searchQuery = query
        searches.value = RecordingSearch(query)
    }

    /** Star of a card: marks the recording as favorite, or unmarks it. */
    fun onToggleFavorite(recording: Recording) {
        viewModelScope.launch {
            val favorite = recording.fileName in favoritesRepository.favorites.first()
            favoritesRepository.setFavorite(recording.fileName, !favorite)
        }
    }

    /** Shows only the favorites, or everything again, leaving the rest of the screen as it is. */
    fun onToggleFavoritesOnly() {
        favoritesOnly.update { !it }
    }

    /** Comment button of a card: opens the dialog to write, change or delete its comment. */
    fun onEditComment(recording: Recording) {
        editingComment.value = recording
        updateInUse()
    }

    fun onCancelComment() {
        editingComment.value = null
        updateInUse()
    }

    /** A blank [text] removes the comment. */
    fun onSaveComment(text: String) {
        val recording = editingComment.value ?: return
        // In use until stored: until then nothing else protects it.
        savingComments += recording.id
        editingComment.value = null
        updateInUse()
        viewModelScope.launch {
            try {
                commentsRepository.setComment(recording.fileName, text)
            } finally {
                savingComments -= recording.id
                updateInUse()
            }
        }
    }

    fun onDeleteComment() {
        val recording = editingComment.value ?: return
        editingComment.value = null
        updateInUse()
        viewModelScope.launch { commentsRepository.remove(listOf(recording.fileName)) }
    }

    /** Manual refresh (pull-to-refresh or refresh action). */
    fun refresh() {
        isRefreshing.value = true
        refreshes.tryEmit(Unit)
    }

    /**
     * Called each time the screen is resumed: files may have been added or removed by other apps,
     * or permissions changed, while away. The first resume is skipped because the initial load is
     * already running.
     */
    fun onResume() {
        if (hasResumed) {
            refreshes.tryEmit(Unit)
            autoDelete()
        } else {
            hasResumed = true
        }
    }

    /**
     * Reloads the list, without the refresh indicator, whenever the recordings directory changes.
     * Does not return: the screen cancels it when it stops being visible.
     */
    suspend fun reloadOnDirectoryChanges() {
        observeDirectoryChanges().collect { refreshes.tryEmit(Unit) }
    }

    /** The screen is no longer visible (app in background or another screen): playback is foreground-only. */
    fun onStop() = player.pause()

    /** Hides the notice of [permission] for good; it can still be granted from the settings. */
    fun hidePermissionNotice(permission: AppPermission) {
        viewModelScope.launch { settingsRepository.hidePermissionNotice(permission) }
    }

    fun onPermissionDenialChange(permission: AppPermission, permanentlyDenied: Boolean) {
        viewModelScope.launch { settingsRepository.setPermissionPermanentlyDenied(permission, permanentlyDenied) }
    }

    /** PLAY button of an item: plays it, or pauses / resumes it if it is the one loaded. */
    fun onPlayRecording(recording: Recording) {
        val playback = player.state.value
        if (loaded.value?.id == recording.id && playback.id == recording.id && playback.error == null) {
            onPlayPause()
        } else {
            player.play(recording.id, recording.uri)
            loaded.value = recording
            updateInUse()
        }
    }

    /** Play/pause button of the panel. */
    fun onPlayPause() {
        if (player.state.value.isPlaying) player.pause() else player.resume()
    }

    fun onSeek(positionMillis: Long) = player.seekTo(positionMillis)

    fun onClosePlayer() {
        player.stop()
        loaded.value = null
        updateInUse()
    }

    /**
     * Long press on a card, or tap while selecting: selects the recording or unselects it. The
     * first one enters multiple selection and unselecting the last one leaves it.
     */
    fun onToggleSelection(recording: Recording) {
        expandedRecordingId = null
        selection.update { if (recording.id in it) it - recording.id else it + recording.id }
    }

    fun onClearSelection() {
        selection.value = emptySet()
    }

    /** First step of the delete action: asks for confirmation. */
    fun onRequestDelete(recording: Recording) {
        pendingDeletion.value = listOf(recording)
    }

    /** Same, for all the selected recordings, in the order of the list. */
    fun onRequestDeleteSelected() {
        val content = uiState.value.content as? RecordingsUiState.Content ?: return
        val selected = selection.value
        pendingDeletion.value = content.groups.flatMap { it.recordings }.filter { it.id in selected }
    }

    /** The selection, if any, is kept. */
    fun onCancelDelete() {
        pendingDeletion.value = emptyList()
    }

    fun onConfirmDelete() {
        val recordings = pendingDeletion.value
        if (recordings.isEmpty()) return
        pendingDeletion.value = emptyList()
        onClearSelection()
        // Release the file before deleting it.
        if (recordings.any { it.id == loaded.value?.id }) onClosePlayer()
        viewModelScope.launch {
            // One after another: the storage provider gains nothing from concurrent deletions.
            val results = recordings.map { deleteRecording(it) }
            val gone = results.count { it.isGone }
            message.value = results.singleOrNull()?.toMessage() ?: BatchDeletion(gone, results.size - gone)
            if (gone > 0) {
                // Only here: a file missing from a listing may just be temporarily unavailable.
                val goneNames = recordings.filterIndexed { index, _ -> results[index].isGone }.map { it.fileName }
                favoritesRepository.remove(goneNames)
                commentsRepository.remove(goneNames)
                refreshes.tryEmit(Unit)
            }
        }
    }

    fun onMessageShown() {
        val shown = message.value
        if (shown !is AutoDeletion) {
            message.value = null
            return
        }
        viewModelScope.launch {
            // Discounted before clearing, so that a check in between does not report it again.
            autoDeletionRepository.discountDeleted(shown.count)
            message.compareAndSet(shown, null)
        }
    }

    override fun onCleared() {
        player.release()
        recordingsInUse.hold(this, emptySet())
    }

    /**
     * A delivered load: the state of the list of all recordings, and the callers, grouped only if
     * a view needs them and then once per load.
     */
    private class Load(val state: RecordingsUiState, val callers: Lazy<List<CallerGroup>>)

    /** What [view] shows of this load; only the recordings named in [favorites], unless null. */
    private fun Load.show(
        search: RecordingSearch,
        comments: Map<String, String>,
        view: RecordingsView?,
        open: Set<String>?,
        favorites: Set<String>?,
    ): RecordingsUiState {
        val isListed = { recording: Recording -> favorites == null || recording.fileName in favorites }
        val isFound = { recording: Recording -> search.matches(recording, comments[recording.fileName]) }
        if (view == null) return RecordingsUiState.Loading
        if (state !is RecordingsUiState.Content) {
            // With no recordings left there is no caller to go back to.
            if (state == RecordingsUiState.Empty) openCaller.compareAndSet(open, null)
            return state
        }
        // Before the view: a caller can be opened from either.
        if (open != null) {
            val caller = callers.value.firstOrNull { group -> group.numbers.any { it in open } }
            if (caller != null) {
                // The search is for finding the caller: all its recordings are shown. With no
                // favorite among them it stays open, showing none.
                return state.copy(
                    groups = groupRecordingsByDay(caller.recordings.filter(isListed)),
                    permissionNotices = emptySet(),
                    caller = caller,
                    favoritesOnly = favorites != null,
                )
            }
            openCaller.compareAndSet(open, null)
        }
        if (view == RecordingsView.ALL) {
            val listed = if (favorites == null) state else state.keeping(isListed).copy(favoritesOnly = true)
            return if (search.isActive) listed.keeping(isFound) else listed
        }
        val listed = if (favorites == null) callers.value else callers.value.keeping(isListed)
        val matching = if (search.isActive) {
            listed.filter { it.recordings.any(isFound) }
        } else {
            listed
        }
        return RecordingsUiState.Callers(matching, state.permissionNotices, favoritesOnly = favorites != null)
    }

    /**
     * Only the recordings that satisfy [predicate], grouped by day as before; days without any are
     * left out, and each header counts only those kept.
     */
    private fun RecordingsUiState.Content.keeping(predicate: (Recording) -> Boolean): RecordingsUiState.Content {
        val groups = groups.mapNotNull { group ->
            group.recordings.filter(predicate).takeIf { it.isNotEmpty() }?.let { RecordingDayGroup(group.date, it) }
        }
        return copy(groups = groups)
    }

    /**
     * The callers with only their recordings that satisfy [predicate], leaving out those without
     * any. Ordered again, as their latest recording may have changed.
     */
    private fun List<CallerGroup>.keeping(predicate: (Recording) -> Boolean): List<CallerGroup> =
        mapNotNull { caller ->
            caller.recordings.filter(predicate).takeIf { it.isNotEmpty() }?.let { caller.copy(recordings = it) }
        }.sortedByDescending { it.latest.startDateTime }

    /** Those of [ids] that belong to a recording of this content. */
    private fun RecordingsUiState.idsAmong(ids: Set<String>): Set<String> {
        if (this !is RecordingsUiState.Content) return emptySet()
        return groups.asSequence()
            .flatMap { it.recordings }
            .map { it.id }
            .filter { it in ids }
            .toSet()
    }

    /** The file is no longer there, whether it was deleted now or before. */
    private val DeleteResult.isGone: Boolean
        get() = this == DeleteResult.DELETED || this == DeleteResult.NOT_FOUND

    private fun DeleteResult.toMessage(): DeletionMessage = when (this) {
        DeleteResult.DELETED -> DeletionMessage.DELETED
        DeleteResult.NOT_FOUND -> DeletionMessage.DELETE_NOT_FOUND
        DeleteResult.NO_PERMISSION -> DeletionMessage.DELETE_NO_PERMISSION
        DeleteResult.NOT_ALLOWED, DeleteResult.FAILED -> DeletionMessage.DELETE_FAILED
    }

    /**
     * Contacts and durations arrive after the list, maybe once its recording is already in the
     * player. Looked up in the whole load, as the search or the view may not show it.
     */
    private fun updateLoadedDetails(state: RecordingsState) {
        val recordings = (state as? RecordingsState.Loaded)?.recordings ?: return
        // Atomic: this runs off the main thread, which may be changing what is loaded.
        loaded.update { current ->
            val fresh = current?.let { recordings.find { recording -> recording.id == current.id } }
                ?: return@update current
            // A reload starts without contacts: what is already known is kept, so the name does not flicker.
            current.copy(
                contact = fresh.contact ?: current.contact,
                audioDuration = fresh.audioDuration ?: current.audioDuration,
            )
        }
    }

    private fun RecordingsState.toLoad(): Load {
        val recordings = (this as? RecordingsState.Loaded)?.recordings.orEmpty()
        return Load(toUiState(), lazy { groupRecordingsByCaller(recordings, numberMatcher) })
    }

    private fun RecordingsState.toUiState(): RecordingsUiState = when (this) {
        RecordingsState.Loading -> RecordingsUiState.Loading
        RecordingsState.NoDirectory -> RecordingsUiState.NoDirectory
        is RecordingsState.DirectoryUnavailable -> RecordingsUiState.DirectoryUnavailable(status)
        RecordingsState.ReadError -> RecordingsUiState.ReadError
        is RecordingsState.InvalidPattern -> RecordingsUiState.InvalidPattern(error)
        is RecordingsState.Loaded ->
            if (recordings.isEmpty()) {
                RecordingsUiState.Empty
            } else {
                RecordingsUiState.Content(groupRecordingsByDay(recordings), durationsPending, missingPermissions)
            }
    }
}
