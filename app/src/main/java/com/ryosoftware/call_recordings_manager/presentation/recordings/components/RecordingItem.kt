package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import android.text.format.Formatter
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.presentation.common.DateTimeFormatting
import com.ryosoftware.call_recordings_manager.presentation.common.durationInSymbols
import com.ryosoftware.call_recordings_manager.presentation.common.durationInWords
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import kotlinx.coroutines.flow.first

/**
 * One recording of the list:
 *
 * ```
 * Name                      Photo
 * ↙ Number
 * Comment                           <- only with a [comment]
 * Time · Duration         (New) ★   <- label only when [isNew], star only when [isFavorite]
 * File type · Size                  <- only when [expanded]
 * ─────────────────────────────     <- divider and action bar, only when [expanded]
 *   ▶   Call   Caller   Favorite   Comment   Share   Delete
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
 * - The file line leaves out what is unknown, and is not shown if nothing is known.
 *
 * @param isPlaying this recording is playing: the play button becomes a pause button.
 * @param isLoaded loaded in the player, playing or paused: the card is highlighted.
 * @param onPlay null while playback is not available (button shown disabled).
 * @param onCall null when calls are not possible: no button.
 * @param onShowCaller shows all the recordings of this contact or number; null when they are
 *   already what is listed: no button.
 * @param isFavorite state of the star of the bar; also shows the star of the time line.
 * @param onToggleFavorite either star was tapped (the one of the time line is not a button while
 *   selecting).
 * @param onShare / onDelete actions of the bar (deletion is confirmed by the caller).
 * @param expanded the action bar is shown.
 * @param onToggleActions the card was tapped to show or hide the bar.
 * @param selecting multiple selection is on.
 * @param selected part of the multiple selection.
 * @param onToggleSelection the card was long-pressed, or tapped while selecting.
 * @param comment what the user wrote about the recording, or null: cut to a few lines while the
 *   card is folded.
 * @param onEditComment the comment button of the bar was tapped.
 * @param isNew added since the app was last accessed: marked with a label on the time line.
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
    onShowCaller: (() -> Unit)? = null,
    onShare: () -> Unit = {},
    onDelete: () -> Unit = {},
    expanded: Boolean = false,
    onToggleActions: () -> Unit = {},
    selecting: Boolean = false,
    selected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    comment: String? = null,
    onEditComment: () -> Unit = {},
    isNew: Boolean = false,
) {
    val title = recording.contact?.displayName ?: recording.phoneNumber
    val showNumber = recording.contact != null
    val time = DateTimeFormatting.timeWithSeconds(recording.startDateTime.toLocalTime())
    // "…" while the duration is being read, "—" if it could not be read.
    val durationText = recording.audioDuration?.let { durationInSymbols(it) }
        ?: if (durationsPending) "…" else "—"
    // Screen readers get the full words.
    val durationDescription = recording.audioDuration?.let { durationInWords(it) } ?: stringResource(
        if (durationsPending) R.string.recording_duration_pending else R.string.recording_duration_unknown,
    )
    // What is unknown is left out; empty when nothing is known.
    val context = LocalContext.current
    val fileInfo = listOfNotNull(
        recording.fileType,
        recording.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
    ).joinToString(" · ")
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
    val containerColor = when {
        isLoaded -> MaterialTheme.colorScheme.secondaryContainer
        selecting && selected -> MaterialTheme.colorScheme.surfaceContainerHighest
        // The card's default.
        else -> Color.Unspecified
    }
    val selectLabel = stringResource(R.string.recording_select)
    val callType = recording.callType
    val description = if (callType == null) {
        stringResource(R.string.recording_item_description, title, time, durationDescription)
    } else {
        val type = stringResource(callType.labelRes)
        stringResource(R.string.recording_item_description_with_type, title, time, durationDescription, type)
    }

    // Not clickable itself: the action bar must stay outside the clickable area.
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = containerColor,
            // The same text colour on every container; only the loaded title stands out.
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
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
                                fontWeight = FontWeight.Bold,
                                // The accent points out whose recording is in the player.
                                color = if (isLoaded) MaterialTheme.colorScheme.primary else Color.Unspecified,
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

                if (comment != null) {
                    val commentDescription = stringResource(R.string.comment_description, comment)
                    IconLine(
                        icon = R.drawable.ic_comment,
                        text = comment,
                        maxLines = if (expanded && !selecting) Int.MAX_VALUE else FOLDED_COMMENT_LINES,
                        // Merged into the card's announcement, whole even if cut on screen.
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .clearAndSetSemantics { contentDescription = commentDescription },
                    )
                }

                // Row 3: time and duration. Already part of the item description read by screen readers.
                Row(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimeLine(
                        text = "$time · $durationText",
                        modifier = Modifier.weight(1f).clearAndSetSemantics { },
                    )
                    if (isNew) NewLabel(Modifier.padding(start = 8.dp, end = if (isFavorite) 8.dp else 0.dp))
                    // Stays while the card is open, so that nothing moves.
                    if (isFavorite) FavoriteMark(selecting, onToggleFavorite)
                }

                // Row 4: file type and size, only while the card is open.
                AnimatedVisibility(
                    visible = expanded && !selecting && fileInfo.isNotEmpty(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    IconLine(
                        icon = R.drawable.ic_file,
                        text = fileInfo,
                        // Merged into the card's announcement, without the icon's node.
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clearAndSetSemantics { contentDescription = fileInfo },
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
            Column(modifier = Modifier.bringIntoViewRequester(bringIntoView)) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                RecordingActions(
                    title = title,
                    isPlaying = isPlaying,
                    onPlay = onPlay,
                    onCall = onCall,
                    onShowCaller = onShowCaller,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    hasComment = comment != null,
                    onEditComment = onEditComment,
                    onShare = onShare,
                    onDelete = onDelete,
                )
            }
        }
    }
}

/**
 * Pill of a recording added since the last access. No taller than the time line, so that the card
 * does not grow with it.
 */
@Composable
private fun NewLabel(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.recording_new)
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
        maxLines = 1,
        modifier = modifier
            // Merged into the card's announcement.
            .clearAndSetSemantics { contentDescription = label }
            .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** Star at the end of the time line of a favorite; tapping it removes the favorite. */
@Composable
private fun FavoriteMark(selecting: Boolean, onRemove: () -> Unit) {
    val icon: @Composable (description: Int) -> Unit = { description ->
        Icon(
            painter = painterResource(R.drawable.ic_star),
            contentDescription = stringResource(description),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(CALL_TYPE_ICON_SIZE),
        )
    }
    if (selecting) {
        // Not a button: a tap here selects the card.
        icon(R.string.recording_favorite)
        return
    }
    // Takes only the icon's size, so that marking a recording does not make its card grow. The
    // button overflows it, centred, to keep its touch target: nothing in between clips, and the
    // overflow stays within the card's padding (16 dp at the side). The card itself clips to its
    // shape, which below only trims the very edge of the target, not the 40 dp ripple.
    Box(modifier = Modifier.size(CALL_TYPE_ICON_SIZE), contentAlignment = Alignment.Center) {
        IconButton(onClick = withHaptic(onRemove), modifier = Modifier.requiredSize(48.dp)) {
            icon(R.string.recording_unfavorite)
        }
    }
}

/**
 * Action bar of a recording: play/pause, call, the caller's recordings, favorite, comment, share
 * and delete.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordingActions(
    title: String,
    isPlaying: Boolean,
    onPlay: (() -> Unit)?,
    onCall: (() -> Unit)?,
    onShowCaller: (() -> Unit)?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    hasComment: Boolean,
    onEditComment: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Wraps: seven buttons do not fit a narrow screen or a large display size, and a plain row would
    // squeeze the last one.
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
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
        if (onShowCaller != null) {
            IconButton(onClick = withHaptic(onShowCaller)) {
                Icon(
                    painter = painterResource(R.drawable.ic_person),
                    contentDescription = stringResource(R.string.recording_show_caller, title),
                )
            }
        }
        val toggleFavorite = withHaptic(onToggleFavorite)
        IconToggleButton(
            checked = isFavorite,
            onCheckedChange = { toggleFavorite() },
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContentColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(
                painter = painterResource(if (isFavorite) R.drawable.ic_star else R.drawable.ic_star_outline),
                // The toggle announces whether it is on.
                contentDescription = stringResource(R.string.recording_favorite),
            )
        }
        IconButton(onClick = withHaptic(onEditComment)) {
            Icon(
                painter = painterResource(R.drawable.ic_comment),
                contentDescription = stringResource(
                    if (hasComment) R.string.recording_edit_comment else R.string.recording_add_comment,
                ),
            )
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

internal val CALL_TYPE_ICON_SIZE = 18.dp

/** Lines of a comment shown while its card is folded, so that a long one does not fill the list. */
private const val FOLDED_COMMENT_LINES = 3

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
