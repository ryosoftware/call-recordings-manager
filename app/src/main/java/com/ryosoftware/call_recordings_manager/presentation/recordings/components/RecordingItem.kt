package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.presentation.common.DateTimeFormatting
import com.ryosoftware.call_recordings_manager.presentation.common.durationInWords
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import kotlinx.coroutines.flow.first

/**
 * One recording of the list:
 *
 * ```
 * Name                      Photo
 * ↙ Number
 * Time
 * Duration
 *        ▶   Call   Share   Delete     <- action bar, only when [expanded]
 * ```
 *
 * - Without a known contact, the number takes the name's place and is not repeated.
 * - The photo is only shown when the contact has one (and contacts can be read); no placeholder.
 * - The call-type arrow (incoming / outgoing) is only shown when the recording has been reliably
 *   associated with a call of the call log. It goes before the number, wherever the
 *   number is shown (on the first line when there is no contact).
 * - Playback starts only from the play button of the bar; tapping the card shows or hides the bar.
 * - A long press selects the card. In multiple selection it shows a checkbox, a tap toggles the
 *   selection and there is no action bar.
 *
 * @param isPlaying this recording is playing: the play button becomes a pause button.
 * @param isLoaded loaded in the player, playing or paused: the card is highlighted.
 * @param onPlay null while playback is not available (button shown disabled).
 * @param onCall null when calls are not possible: no button.
 * @param onShare / onDelete actions of the bar (deletion is confirmed by the caller).
 * @param expanded the action bar is shown.
 * @param onToggleActions the card was tapped to show or hide the bar.
 * @param selecting multiple selection is on.
 * @param selected part of the multiple selection.
 * @param onToggleSelection the card was long-pressed, or tapped while selecting.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun RecordingItem(
    recording: Recording,
    durationsPending: Boolean,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    isLoaded: Boolean = false,
    onPlay: (() -> Unit)? = null,
    onCall: (() -> Unit)? = null,
    onShare: () -> Unit = {},
    onDelete: () -> Unit = {},
    expanded: Boolean = false,
    onToggleActions: () -> Unit = {},
    selecting: Boolean = false,
    selected: Boolean = false,
    onToggleSelection: () -> Unit = {},
) {
    val title = recording.contact?.displayName ?: recording.phoneNumber
    val showNumber = recording.contact != null
    val time = DateTimeFormatting.timeWithSeconds(recording.startDateTime.toLocalTime())
    val duration = recording.audioDuration?.let { durationInWords(it) }
    // "…" while the duration is being read, "—" if it could not be read.
    val durationText = duration ?: if (durationsPending) "…" else "—"
    val durationDescription = duration ?: stringResource(
        if (durationsPending) R.string.recording_duration_pending else R.string.recording_duration_unknown,
    )
    val toggleLabel = stringResource(
        if (expanded) R.string.recording_hide_actions else R.string.recording_show_actions,
    )
    // Said in words too, so that the highlight does not depend on colour alone.
    val loadedState = if (isLoaded) {
        stringResource(if (isPlaying) R.string.recording_state_playing else R.string.recording_state_loaded)
    } else {
        null
    }
    // The player's highlight prevails: the checkbox already tells the selection.
    val highlight = when {
        isLoaded -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
        selecting && selected -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
        else -> Modifier
    }
    val selectLabel = stringResource(R.string.recording_select)
    val callType = recording.callType
    val description = if (callType == null) {
        stringResource(R.string.recording_item_description, title, time, durationDescription)
    } else {
        val type = stringResource(callType.labelRes)
        stringResource(R.string.recording_item_description_with_type, title, time, durationDescription, type)
    }

    // On the whole card, below the clickable area, so that its ripple still shows.
    Column(modifier = modifier.fillMaxWidth().then(highlight)) {
        // Only this area toggles the actions, so a near miss on the bar does not close it.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClickLabel = toggleLabel.takeUnless { selecting },
                    role = Role.Checkbox.takeIf { selecting },
                    onLongClickLabel = selectLabel,
                    onLongClick = withHaptic(onToggleSelection),
                    // The built-in haptic would ignore the app's setting.
                    hapticFeedbackEnabled = false,
                    onClick = withHaptic(if (selecting) onToggleSelection else onToggleActions),
                )
                // Lets screen readers announce the selection, or whether the actions are shown.
                .semantics {
                    if (selecting) {
                        // A state description would be read instead of the checkbox state.
                        toggleableState = ToggleableState(selected)
                    } else {
                        val toggle = {
                            onToggleActions()
                            true
                        }
                        if (expanded) collapse(action = toggle) else expand(action = toggle)
                        if (loadedState != null) stateDescription = loadedState
                    }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                // The whole area toggles it.
                Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(end = 16.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                // Rows 1-2: name / number, photo on the right.
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clearAndSetSemantics { contentDescription = description },
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        WithCallType(if (showNumber) null else callType) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (showNumber) {
                            WithCallType(callType) {
                                Text(
                                    text = recording.phoneNumber,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    recording.contact?.photoUri?.let { ContactPhoto(it) }
                }

                // Rows 3-4: time, duration below. Already part of the item description read by screen readers.
                Column(modifier = Modifier.padding(top = 12.dp).clearAndSetSemantics { }) {
                    Text(
                        text = time,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = durationText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded && !selecting,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            val bringIntoView = remember { BringIntoViewRequester() }
            // A bar opened on the last visible card would stay below the edge of the list.
            LaunchedEffect(Unit) {
                // Already open when composed: the card has just been scrolled into view, and
                // moving the list then would fight the user's scroll.
                if (transition.currentState == EnterExitState.Visible) return@LaunchedEffect
                // Only once fully expanded does the bar have its final size.
                snapshotFlow { transition.currentState }.first { it == EnterExitState.Visible }
                bringIntoView.bringIntoView()
            }
            RecordingActions(
                title = title,
                isPlaying = isPlaying,
                onPlay = onPlay,
                onCall = onCall,
                onShare = onShare,
                onDelete = onDelete,
                modifier = Modifier.bringIntoViewRequester(bringIntoView),
            )
        }
    }
}

/** Action bar of a recording: play/pause, call, share and delete. */
@Composable
private fun RecordingActions(
    title: String,
    isPlaying: Boolean,
    onPlay: (() -> Unit)?,
    onCall: (() -> Unit)?,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        IconButton(onClick = withHaptic { onPlay?.invoke() }, enabled = onPlay != null) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(
                    if (isPlaying) R.string.recording_pause else R.string.recording_play,
                    title,
                ),
            )
        }
        if (onCall != null) {
            IconButton(onClick = withHaptic(onCall)) {
                Icon(
                    painter = painterResource(R.drawable.ic_phone),
                    contentDescription = stringResource(R.string.recording_call, title),
                )
            }
        }
        IconButton(onClick = withHaptic(onShare)) {
            Icon(
                painter = painterResource(R.drawable.ic_share),
                contentDescription = stringResource(R.string.recording_share, title),
            )
        }
        IconButton(onClick = withHaptic(onDelete)) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.recording_delete, title),
            )
        }
    }
}

/** [content] preceded by the call-type arrow, or just [content] when [callType] is null. */
@Composable
private fun WithCallType(callType: CallType?, content: @Composable () -> Unit) {
    if (callType == null) {
        content()
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(callType.iconRes),
            // Already part of the item description read by screen readers.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(CALL_TYPE_ICON_SIZE),
        )
        content()
    }
}

private val CALL_TYPE_ICON_SIZE = 18.dp

private val CallType.iconRes: Int
    get() = when (this) {
        CallType.INCOMING -> R.drawable.ic_call_received
        CallType.OUTGOING -> R.drawable.ic_call_made
    }

private val CallType.labelRes: Int
    get() = when (this) {
        CallType.INCOMING -> R.string.call_type_incoming
        CallType.OUTGOING -> R.string.call_type_outgoing
    }
