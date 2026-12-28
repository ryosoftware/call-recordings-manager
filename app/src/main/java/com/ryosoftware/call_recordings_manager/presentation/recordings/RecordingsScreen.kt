package com.ryosoftware.call_recordings_manager.presentation.recordings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.model.isNewSince
import com.ryosoftware.call_recordings_manager.presentation.common.DateTimeFormatting
import com.ryosoftware.call_recordings_manager.presentation.common.ForgetOutdatedDenial
import com.ryosoftware.call_recordings_manager.presentation.common.noticeRes
import com.ryosoftware.call_recordings_manager.presentation.common.recordingDate
import com.ryosoftware.call_recordings_manager.presentation.common.rememberPermissionRequest
import com.ryosoftware.call_recordings_manager.presentation.common.rememberPhoneCaller
import com.ryosoftware.call_recordings_manager.presentation.common.rememberToday
import com.ryosoftware.call_recordings_manager.presentation.common.shareRecording
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.CallerItem
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.CommentDialog
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.DayHeader
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.FastScroller
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.PermissionBanner
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.PlayerPanel
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.RecordingItem
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.SearchField
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.StatusMessage
import com.ryosoftware.call_recordings_manager.presentation.recordings.components.title
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

@Composable
fun RecordingsScreen(
    onOpenSettings: () -> Unit,
    viewModel: RecordingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today = rememberToday()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val shareUnavailableText = stringResource(R.string.share_unavailable)
    val callUnavailableText = stringResource(R.string.call_unavailable)
    val callNumber = rememberPhoneCaller(
        onUnavailable = { scope.launch { snackbarHostState.showSnackbar(callUnavailableText) } },
    )

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }
    // Tied to the lifecycle rather than to the state being collected, which outlives it: the
    // directory is only observed while this screen is visible. Changes made meanwhile are picked
    // up by the reload on resume.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.reloadOnDirectoryChanges() }
    }
    // Playback is foreground-only: pause when the screen stops being visible. A configuration
    // change (e.g. rotation) also stops the activity, but the ViewModel and its player survive it,
    // so playback goes on.
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.onStop()
    }

    RecordingsContent(
        state = state,
        today = today,
        searchQuery = viewModel.searchQuery,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        expandedRecordingId = viewModel.expandedRecordingId,
        onToggleActions = viewModel::onToggleActions,
        onToggleSelection = viewModel::onToggleSelection,
        onClearSelection = viewModel::onClearSelection,
        onSwitchView = viewModel::onSwitchView,
        onToggleFavorite = viewModel::onToggleFavorite,
        onToggleFavoritesOnly = viewModel::onToggleFavoritesOnly,
        onEditComment = viewModel::onEditComment,
        onOpenCaller = viewModel::onOpenCaller,
        onOpenCallerOf = viewModel::onOpenCallerOf,
        onCloseCaller = viewModel::onCloseCaller,
        onDeleteSelected = viewModel::onRequestDeleteSelected,
        onRefresh = viewModel::refresh,
        onOpenSettings = onOpenSettings,
        onHidePermissionNotice = viewModel::hidePermissionNotice,
        onPermissionDenialChange = viewModel::onPermissionDenialChange,
        onPlayRecording = viewModel::onPlayRecording,
        onPlayPause = viewModel::onPlayPause,
        onSeek = viewModel::onSeek,
        onClosePlayer = viewModel::onClosePlayer,
        onCall = callNumber,
        onShare = { recording ->
            if (!context.shareRecording(recording)) {
                scope.launch { snackbarHostState.showSnackbar(shareUnavailableText) }
            }
        },
        onRequestDelete = viewModel::onRequestDelete,
        snackbarHostState = snackbarHostState,
    )

    val expandedRecordingId = viewModel.expandedRecordingId
    // Remembered: the player ticks while the list may hold thousands of recordings.
    val backAction = remember(state.content, state.selectedIds, state.player != null, expandedRecordingId) {
        state.backAction(expandedRecordingId)
    }
    BackHandler(enabled = backAction != null) {
        when (backAction) {
            BackAction.CLEAR_SELECTION -> viewModel.onClearSelection()
            BackAction.CLOSE_PLAYER -> viewModel.onClosePlayer()
            BackAction.HIDE_ACTIONS -> viewModel.onHideActions()
            BackAction.CLOSE_CALLER -> viewModel.onCloseCaller()
            null -> Unit
        }
    }

    // Also here, not only in the notices: a granted permission has no notice left to clear it.
    state.permanentlyDeniedPermissions.forEach { permission ->
        ForgetOutdatedDenial(permission, denied = true) { viewModel.onPermissionDenialChange(permission, false) }
    }

    if (state.pendingDeletion.isNotEmpty()) {
        DeleteConfirmationDialog(
            recordings = state.pendingDeletion,
            today = today,
            onConfirm = viewModel::onConfirmDelete,
            onDismiss = viewModel::onCancelDelete,
        )
    }

    state.editingComment?.let { recording ->
        CommentDialog(
            comment = state.comments[recording.fileName],
            onSave = viewModel::onSaveComment,
            onDelete = viewModel::onDeleteComment,
            onCancel = viewModel::onCancelComment,
        )
    }

    state.message?.let { message ->
        val text = message.text()
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(text)
            viewModel.onMessageShown()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordingsContent(
    state: RecordingsScreenState,
    today: LocalDate,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    expandedRecordingId: String?,
    onToggleActions: (Recording) -> Unit,
    onToggleSelection: (Recording) -> Unit,
    onClearSelection: () -> Unit,
    onSwitchView: () -> Unit,
    onToggleFavorite: (Recording) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onEditComment: (Recording) -> Unit,
    onOpenCaller: (CallerGroup) -> Unit,
    onOpenCallerOf: (Recording) -> Unit,
    onCloseCaller: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onHidePermissionNotice: (AppPermission) -> Unit,
    onPermissionDenialChange: (AppPermission, Boolean) -> Unit,
    onPlayRecording: (Recording) -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onClosePlayer: () -> Unit,
    onCall: ((String) -> Unit)?,
    onShare: (Recording) -> Unit,
    onRequestDelete: (Recording) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    // One position per list, so that going back finds each one where it was.
    val allListState = rememberLazyListState()
    val callersListState = rememberLazyListState()
    val callerListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // A list that starts or stops showing only favorites is read from the top. Done once the new
    // list is shown: before, the lazy list would stay anchored to the item it was at. Saved, so
    // that rotating or coming back from another screen does not scroll.
    var scrolledFilter by rememberSaveable { mutableStateOf(false) }
    val shownFilter = when (val content = state.content) {
        is RecordingsUiState.Content -> content.favoritesOnly
        is RecordingsUiState.Callers -> content.favoritesOnly
        else -> null
    }
    LaunchedEffect(shownFilter) {
        if (shownFilter == null || shownFilter == scrolledFilter) return@LaunchedEffect
        scrolledFilter = shownFilter
        val shownList = when {
            state.content is RecordingsUiState.Callers -> callersListState
            state.content.openCaller != null -> callerListState
            else -> allListState
        }
        shownList.scrollToItem(0)
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            state.player?.let { PlayerPanel(it, today, onPlayPause, onSeek, onClosePlayer, onOpenSettings) }
        },
        topBar = {
            if (state.isSelecting) {
                SelectionTopBar(state.selectedIds.size, onClearSelection, onDeleteSelected)
            } else {
                ListTopBar(
                    content = state.content,
                    favoritesOnly = state.favoritesOnly,
                    onToggleFavoritesOnly = onToggleFavoritesOnly,
                    onSwitchView = onSwitchView,
                    onCloseCaller = onCloseCaller,
                    onRefresh = onRefresh,
                    onOpenSettings = onOpenSettings,
                )
            }
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (val content = state.content) {
                RecordingsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is RecordingsUiState.Content -> Column(Modifier.fillMaxSize()) {
                    // The search finds callers, not recordings within one.
                    if (content.caller == null) {
                        SearchField(
                            query = searchQuery,
                            onQueryChange = { query ->
                                onSearchQueryChange(query)
                                // New results start from the top.
                                scope.launch { allListState.scrollToItem(0) }
                            },
                            // A new search could hide selected recordings, then deleted unseen.
                            enabled = !state.isSelecting,
                        )
                    }
                    if (content.groups.isEmpty()) {
                        // Within a caller there is no search: only the filter can empty it.
                        if (content.favoritesOnly && (content.caller != null || searchQuery.isBlank())) {
                            NoFavorites()
                        } else {
                            NoResults(searchQuery)
                        }
                    } else {
                        RecordingsList(
                            content = content,
                            today = today,
                            listState = if (content.caller == null) allListState else callerListState,
                            player = state.player,
                            expandedRecordingId = expandedRecordingId,
                            onToggleActions = onToggleActions,
                            selectedIds = state.selectedIds,
                            onToggleSelection = onToggleSelection,
                            favorites = state.favorites,
                            onToggleFavorite = onToggleFavorite,
                            comments = state.comments,
                            onEditComment = onEditComment,
                            newSince = state.newSince,
                            onRefresh = onRefresh,
                            onHidePermissionNotice = onHidePermissionNotice,
                            permanentlyDeniedPermissions = state.permanentlyDeniedPermissions,
                            onPermissionDenialChange = onPermissionDenialChange,
                            onPlayRecording = onPlayRecording,
                            onCall = onCall,
                            onShowCaller = { recording ->
                                // Each caller opened starts at the top.
                                callerListState.requestScrollToItem(0)
                                onOpenCallerOf(recording)
                            },
                            onShare = onShare,
                            onRequestDelete = onRequestDelete,
                        )
                    }
                }
                is RecordingsUiState.Callers -> Column(Modifier.fillMaxSize()) {
                    SearchField(
                        query = searchQuery,
                        onQueryChange = { query ->
                            onSearchQueryChange(query)
                            scope.launch { callersListState.scrollToItem(0) }
                        },
                        enabled = true,
                    )
                    if (content.callers.isEmpty()) {
                        if (content.favoritesOnly && searchQuery.isBlank()) NoFavorites() else NoResults(searchQuery)
                    } else {
                        CallersList(
                            content = content,
                            today = today,
                            listState = callersListState,
                            player = state.player,
                            newSince = state.newSince,
                            onOpenCaller = { caller ->
                                // Each caller opened starts at the top.
                                callerListState.requestScrollToItem(0)
                                onOpenCaller(caller)
                            },
                            onRefresh = onRefresh,
                            onHidePermissionNotice = onHidePermissionNotice,
                            permanentlyDeniedPermissions = state.permanentlyDeniedPermissions,
                            onPermissionDenialChange = onPermissionDenialChange,
                        )
                    }
                }
                else -> ScrollableStatus { StatusFor(content, onRefresh, onOpenSettings) }
            }
        }
    }
}

/** The caller whose recordings are shown, if that is what is shown. */
private val RecordingsUiState.openCaller: CallerGroup?
    get() = (this as? RecordingsUiState.Content)?.caller

/** Top bar of the lists; which one is shown comes from [content], so that both change together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListTopBar(
    content: RecordingsUiState,
    favoritesOnly: Boolean,
    onToggleFavoritesOnly: () -> Unit,
    onSwitchView: () -> Unit,
    onCloseCaller: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val caller = content.openCaller
    TopAppBar(
        navigationIcon = {
            if (caller != null) {
                IconButton(onClick = withHaptic(onCloseCaller)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            }
        },
        title = {
            val title = when {
                caller != null -> caller.title(stringResource(R.string.caller_unknown_number))
                content is RecordingsUiState.Callers -> stringResource(R.string.callers_title)
                else -> stringResource(R.string.recordings_title)
            }
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        actions = {
            if (content is RecordingsUiState.Content || content is RecordingsUiState.Callers) {
                val toggle = withHaptic(onToggleFavoritesOnly)
                IconToggleButton(
                    checked = favoritesOnly,
                    onCheckedChange = { toggle() },
                    colors = IconButtonDefaults.iconToggleButtonColors(
                        checkedContentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        painter = painterResource(
                            if (favoritesOnly) R.drawable.ic_star else R.drawable.ic_star_outline,
                        ),
                        contentDescription = stringResource(R.string.favorites_only),
                    )
                }
            }
            // Only between lists: there is nothing to switch while loading or on an error.
            if (caller == null && content is RecordingsUiState.Content) {
                IconButton(onClick = withHaptic(onSwitchView)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_person),
                        contentDescription = stringResource(R.string.view_by_caller),
                    )
                }
            } else if (content is RecordingsUiState.Callers) {
                IconButton(onClick = withHaptic(onSwitchView)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_list),
                        contentDescription = stringResource(R.string.view_all),
                    )
                }
            }
            // Visible alternative to pull-to-refresh, which is not discoverable or accessible.
            IconButton(onClick = withHaptic(onRefresh)) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.action_refresh),
                )
            }
            IconButton(onClick = withHaptic(onOpenSettings)) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.action_settings),
                )
            }
        },
    )
}

/** Top bar of multiple selection: its actions replace those of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(count: Int, onCancel: () -> Unit, onDelete: () -> Unit) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = withHaptic(onCancel)) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.selection_cancel),
                )
            }
        },
        title = { Text(pluralStringResource(R.plurals.selection_count, count, count)) },
        actions = {
            IconButton(onClick = withHaptic(onDelete)) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.selection_delete),
                )
            }
        },
    )
}

@Composable
private fun RecordingsList(
    content: RecordingsUiState.Content,
    today: LocalDate,
    listState: LazyListState,
    player: PlayerUiState?,
    expandedRecordingId: String?,
    onToggleActions: (Recording) -> Unit,
    selectedIds: Set<String>,
    onToggleSelection: (Recording) -> Unit,
    favorites: Set<String>,
    onToggleFavorite: (Recording) -> Unit,
    comments: Map<String, String>,
    onEditComment: (Recording) -> Unit,
    newSince: Instant?,
    onRefresh: () -> Unit,
    onHidePermissionNotice: (AppPermission) -> Unit,
    permanentlyDeniedPermissions: Set<AppPermission>,
    onPermissionDenialChange: (AppPermission, Boolean) -> Unit,
    onPlayRecording: (Recording) -> Unit,
    onCall: ((String) -> Unit)?,
    onShowCaller: (Recording) -> Unit,
    onShare: (Recording) -> Unit,
    onRequestDelete: (Recording) -> Unit,
) {
    // Fixed order, whatever the order of the set.
    val notices = AppPermission.entries.filter { it in content.permissionNotices }
    val dates = remember(notices, content.groups) { ScrollDates(notices.size, content.groups) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            permissionNotices(
                notices,
                permanentlyDeniedPermissions,
                onPermissionDenialChange,
                onRefresh,
                onHidePermissionNotice,
            )
            content.groups.forEach { group ->
                stickyHeader(key = "day-${group.date}", contentType = "header") {
                    DayHeader(date = group.date, today = today, count = group.count)
                }
                items(
                    items = group.recordings,
                    key = { it.id },
                    contentType = { "recording" },
                ) { recording ->
                    RecordingItem(
                        recording = recording,
                        durationsPending = content.durationsPending,
                        // 8 dp between cards, and also from the next day's header.
                        modifier = Modifier.padding(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = if (recording.id == group.recordings.last().id) 8.dp else 0.dp,
                        ),
                        isPlaying = player?.recording?.id == recording.id && player.isPlaying,
                        isLoaded = player?.recording?.id == recording.id,
                        expanded = expandedRecordingId == recording.id,
                        onToggleActions = { onToggleActions(recording) },
                        selecting = selectedIds.isNotEmpty(),
                        selected = recording.id in selectedIds,
                        onToggleSelection = { onToggleSelection(recording) },
                        isFavorite = recording.fileName in favorites,
                        onToggleFavorite = { onToggleFavorite(recording) },
                        comment = comments[recording.fileName],
                        onEditComment = { onEditComment(recording) },
                        isNew = newSince != null && recording.isNewSince(newSince),
                        onPlay = { onPlayRecording(recording) },
                        // A number without digits gives nothing to dial.
                        onCall = onCall
                            ?.takeIf { recording.phoneNumber.any(Char::isDigit) }
                            ?.let { call -> { call(recording.phoneNumber) } },
                        // Within a caller, its recordings are already what is listed.
                        onShowCaller = if (content.caller == null) {
                            { onShowCaller(recording) }
                        } else {
                            null
                        },
                        onShare = { onShare(recording) },
                        onDelete = { onRequestDelete(recording) },
                    )
                }
            }
        }
        FastScroller(listState, Modifier.align(Alignment.CenterEnd)) { index ->
            dates.dateAt(index)?.let { date -> recordingDate(date, today) }
        }
    }
}

@Composable
private fun CallersList(
    content: RecordingsUiState.Callers,
    today: LocalDate,
    listState: LazyListState,
    player: PlayerUiState?,
    newSince: Instant?,
    onOpenCaller: (CallerGroup) -> Unit,
    onRefresh: () -> Unit,
    onHidePermissionNotice: (AppPermission) -> Unit,
    permanentlyDeniedPermissions: Set<AppPermission>,
    onPermissionDenialChange: (AppPermission, Boolean) -> Unit,
) {
    // Fixed order, whatever the order of the set.
    val notices = AppPermission.entries.filter { it in content.permissionNotices }
    val loadedId = player?.recording?.id

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            permissionNotices(
                notices,
                permanentlyDeniedPermissions,
                onPermissionDenialChange,
                onRefresh,
                onHidePermissionNotice,
            )
            itemsIndexed(
                items = content.callers,
                // A recording belongs to one caller only.
                key = { _, caller -> "caller-${caller.latest.id}" },
                contentType = { _, _ -> "caller" },
            ) { index, caller ->
                // Remembered: the player ticks while a caller may hold thousands of recordings.
                val isLoaded = remember(caller, loadedId) { caller.recordings.any { it.id == loadedId } }
                val newCount = remember(caller, newSince) {
                    if (newSince == null) 0 else caller.recordings.count { it.isNewSince(newSince) }
                }
                CallerItem(
                    caller = caller,
                    today = today,
                    onClick = { onOpenCaller(caller) },
                    // 8 dp between cards, and also after the last one.
                    modifier = Modifier.padding(
                        start = 16.dp,
                        top = 8.dp,
                        end = 16.dp,
                        bottom = if (index == content.callers.lastIndex) 8.dp else 0.dp,
                    ),
                    isPlaying = isLoaded && player?.isPlaying == true,
                    isLoaded = isLoaded,
                    newCount = newCount,
                )
            }
        }
        FastScroller(listState, Modifier.align(Alignment.CenterEnd)) { index ->
            // The notices belong to the first caller.
            content.callers.getOrNull((index - notices.size).coerceAtLeast(0))
                ?.let { recordingDate(it.latest.startDateTime.toLocalDate(), today) }
        }
    }
}

/** The notices of missing permissions, first in either list. */
private fun LazyListScope.permissionNotices(
    notices: List<AppPermission>,
    permanentlyDeniedPermissions: Set<AppPermission>,
    onPermissionDenialChange: (AppPermission, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onHidePermissionNotice: (AppPermission) -> Unit,
) {
    notices.forEach { permission ->
        item(key = "permission-$permission", contentType = "banner") {
            PermissionNotice(
                permission = permission,
                rememberedDenial = permission in permanentlyDeniedPermissions,
                onDenialChange = { onPermissionDenialChange(permission, it) },
                onResult = onRefresh,
                onHide = { onHidePermissionNotice(permission) },
            )
        }
    }
}

@Composable
private fun NoResults(searchQuery: String) {
    ScrollableStatus {
        StatusMessage(
            icon = R.drawable.ic_search,
            title = stringResource(R.string.search_no_results_title),
            message = stringResource(R.string.search_no_results_message, searchQuery.trim()),
        )
    }
}

@Composable
private fun NoFavorites() {
    ScrollableStatus {
        StatusMessage(
            icon = R.drawable.ic_star_outline,
            title = stringResource(R.string.favorites_empty_title),
            message = stringResource(R.string.favorites_empty_message),
        )
    }
}

@Composable
private fun PermissionNotice(
    permission: AppPermission,
    rememberedDenial: Boolean,
    onDenialChange: (Boolean) -> Unit,
    onResult: () -> Unit,
    onHide: () -> Unit,
) {
    val request = rememberPermissionRequest(permission, rememberedDenial, onDenialChange, onResult)
    PermissionBanner(
        message = stringResource(permission.noticeRes),
        actionLabel = stringResource(
            if (request.permanentlyDenied) R.string.permission_open_app_settings else R.string.permission_grant,
        ),
        onAction = request::request,
        onHide = onHide,
    )
}

/** Status messages are placed in a scrollable container so pull-to-refresh also works on them. */
@Composable
private fun ScrollableStatus(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun StatusFor(state: RecordingsUiState, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    val openSettings = stringResource(R.string.action_open_settings)
    when (state) {
        RecordingsUiState.NoDirectory -> StatusMessage(
            icon = R.drawable.ic_folder,
            title = stringResource(R.string.recordings_no_directory_title),
            message = stringResource(R.string.recordings_no_directory_message),
            actionLabel = openSettings,
            onAction = onOpenSettings,
        )
        is RecordingsUiState.DirectoryUnavailable -> {
            val noPermission = state.status == DirectoryStatus.NO_PERMISSION
            StatusMessage(
                icon = R.drawable.ic_warning,
                iconTint = MaterialTheme.colorScheme.error,
                title = stringResource(
                    if (noPermission) R.string.recordings_no_permission_title else R.string.recordings_not_found_title,
                ),
                message = stringResource(
                    if (noPermission) R.string.recordings_no_permission_message else R.string.recordings_not_found_message,
                ),
                actionLabel = openSettings,
                onAction = onOpenSettings,
            )
        }
        RecordingsUiState.ReadError -> StatusMessage(
            icon = R.drawable.ic_warning,
            iconTint = MaterialTheme.colorScheme.error,
            title = stringResource(R.string.recordings_read_error_title),
            message = stringResource(R.string.recordings_read_error_message),
            actionLabel = stringResource(R.string.action_retry),
            onAction = onRetry,
        )
        is RecordingsUiState.InvalidPattern -> StatusMessage(
            icon = R.drawable.ic_warning,
            iconTint = MaterialTheme.colorScheme.error,
            title = stringResource(R.string.recordings_invalid_pattern_title),
            message = stringResource(R.string.recordings_invalid_pattern_message),
            actionLabel = openSettings,
            onAction = onOpenSettings,
        )
        RecordingsUiState.Empty -> StatusMessage(
            icon = R.drawable.ic_folder,
            title = stringResource(R.string.recordings_empty_title),
            message = stringResource(R.string.recordings_empty_message),
            actionLabel = openSettings,
            onAction = onOpenSettings,
        )
        RecordingsUiState.Loading, is RecordingsUiState.Content, is RecordingsUiState.Callers -> Unit
    }
}

/** A single recording is described in detail; several are only counted. */
@Composable
private fun DeleteConfirmationDialog(
    recordings: List<Recording>,
    today: LocalDate,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val single = recordings.singleOrNull()
    val title: String
    val text: String
    if (single != null) {
        val name = single.contact?.displayName ?: single.phoneNumber
        val date = recordingDate(single.startDateTime.toLocalDate(), today)
        val time = DateTimeFormatting.timeWithSeconds(single.startDateTime.toLocalTime())
        title = stringResource(R.string.delete_title)
        text = stringResource(R.string.delete_message, name, date, time, single.fileName)
    } else {
        val count = recordings.size
        title = pluralStringResource(R.plurals.delete_many_title, count, count)
        text = pluralStringResource(R.plurals.delete_many_message, count, count)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = withHaptic(onConfirm)) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = withHaptic(onDismiss)) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun RecordingsMessage.text(): String = when (this) {
    DeletionMessage.DELETED -> stringResource(R.string.message_deleted)
    DeletionMessage.DELETE_NOT_FOUND -> stringResource(R.string.message_delete_not_found)
    DeletionMessage.DELETE_NO_PERMISSION -> stringResource(R.string.message_delete_no_permission)
    DeletionMessage.DELETE_FAILED -> stringResource(R.string.message_delete_failed)
    is BatchDeletion -> if (failed == 0) {
        pluralStringResource(R.plurals.message_deleted_many, deleted, deleted)
    } else {
        stringResource(R.string.message_deleted_partially, deleted, failed)
    }
    is AutoDeletion -> pluralStringResource(R.plurals.message_auto_deleted, count, count)
}
