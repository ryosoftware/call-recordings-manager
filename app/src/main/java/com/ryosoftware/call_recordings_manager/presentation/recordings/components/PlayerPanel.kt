package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import com.ryosoftware.call_recordings_manager.presentation.common.DateTimeFormatting
import com.ryosoftware.call_recordings_manager.presentation.common.durationInSymbols
import com.ryosoftware.call_recordings_manager.presentation.common.durationInWords
import com.ryosoftware.call_recordings_manager.presentation.common.recordingDate
import com.ryosoftware.call_recordings_manager.presentation.common.rememberTick
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.recordings.PlayerUiState
import com.ryosoftware.call_recordings_manager.presentation.recordings.seekStep
import java.time.Duration
import java.time.LocalDate

/**
 * Player fixed at the bottom of the recordings list while a recording is loaded:
 *
 * ```
 * Photo  Name (or number)              ⏸  ✕
 *        Number (only with a contact name)
 *        Date · duration
 * ━━━━━━●─────────────────────────────────
 * ```
 *
 * It says which recording it is, since its card may be out of sight: scrolled away, filtered out by
 * the search or in another view. The photo is only shown when the contact has one.
 *
 * On a playback error, play/pause is hidden and the error message replaces the seek bar. When the
 * file cannot be read for lack of permission, a button leads to the app settings, where the folder
 * can be picked again.
 */
@Composable
fun PlayerPanel(
    state: PlayerUiState,
    today: LocalDate,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                // Only the error message and its button keep a bottom margin.
                .padding(bottom = if (state.error != null) 8.dp else 0.dp),
        ) {
            val error = state.error
            // The buttons keep a smaller margin than the text: their touch area already pads their icon.
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp),
            ) {
                state.recording.contact?.photoUri?.let {
                    ContactPhoto(it, Modifier.padding(top = INFO_TOP_PADDING, end = 16.dp))
                }
                RecordingInfo(state, today, Modifier.weight(1f).padding(top = INFO_TOP_PADDING))
                if (error == null) {
                    IconButton(onClick = withHaptic(onPlayPause)) {
                        Icon(
                            painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                            contentDescription = stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                        )
                    }
                }
                IconButton(onClick = withHaptic(onClose)) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.player_close))
                }
            }
            if (error != null) {
                ErrorMessage(error, Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            } else {
                // Alone at the bottom, drawn against the edge of the panel.
                SeekBar(state, onSeek)
            }
            if (error == PlaybackError.NO_PERMISSION) {
                // Outside the message so that it is not part of its live region.
                Box(modifier = Modifier.fillMaxWidth().padding(end = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = withHaptic(onOpenSettings)) { Text(stringResource(R.string.action_open_settings)) }
                }
            }
        }
    }
}

/** Who the recording is with, when it was made and how long it lasts. */
@Composable
private fun RecordingInfo(state: PlayerUiState, today: LocalDate, modifier: Modifier = Modifier) {
    val recording = state.recording
    val contact = recording.contact
    // The same source as the list, so both read alike; the player's only while that one is unknown.
    val duration = recording.audioDuration
        ?: state.durationMillis?.takeIf { it > 0 }?.let(Duration::ofMillis)
    val date = recordingDate(recording.startDateTime.toLocalDate(), today)
    val details = listOfNotNull(date, duration?.let { durationInSymbols(it) }).joinToString(" · ")
    val detailsDescription = listOfNotNull(date, duration?.let { durationInWords(it) }).joinToString(" · ")
    Column(
        // Read by screen readers as one item.
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = contact?.displayName ?: recording.phoneNumber,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (contact != null) {
            Text(
                text = recording.phoneNumber,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TimeLine(
            text = details,
            // Screen readers get the full words, instead of the symbols and not besides them.
            modifier = Modifier.clearAndSetSemantics { contentDescription = detailsDescription },
        )
    }
}

@Composable
private fun SeekBar(state: PlayerUiState, onSeek: (Long) -> Unit) {
    val duration = state.durationMillis?.takeIf { it > 0 }
    // While the thumb is dragged it follows the finger; the player seeks when it is released.
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val position = dragPosition ?: state.positionMillis.toFloat()
    val positionDescription = stringResource(R.string.player_position)
    val positionText = formatMillis(position.toLong())
    val durationText = duration?.let(::formatMillis) ?: "…"
    val positionState = stringResource(R.string.player_position_state, positionText, durationText)

    val interactionSource = remember { MutableInteractionSource() }
    val range = 0f..(duration ?: 1L).toFloat()
    val sliderState = remember(range) { SliderState(0f, 0, range) }
    // The slider shows the playback position, or the finger while dragging.
    SideEffect { sliderState.value = if (duration != null) position.coerceIn(range) else 0f }
    val tick = rememberTick()
    // Step of the last tick of the gesture in course. Not state: it must not cause recompositions.
    val tickedStep = remember { intArrayOf(NO_STEP) }
    Slider(
        state = sliderState,
        // Only called for changes made by the user, not as playback advances.
        onValueChange = {
            dragPosition = it
            val step = seekStep(it.toLong(), duration ?: 0L)
            if (step != tickedStep[0]) {
                tickedStep[0] = step
                tick()
            }
        },
        onValueChangeFinished = {
            dragPosition?.let { onSeek(it.toLong()) }
            dragPosition = null
            tickedStep[0] = NO_STEP
        },
        enabled = duration != null,
        interactionSource = interactionSource,
        thumb = { SeekThumb(interactionSource, enabled = duration != null) },
        track = { sliderState -> SeekTrack(sliderState, enabled = duration != null) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(SEEK_BAR_HEIGHT)
            .semantics {
                contentDescription = positionDescription
                // Read as times instead of a percentage.
                stateDescription = positionState
            },
    )
}

/** Small round thumb, slightly bigger while it is pressed or dragged. */
@Composable
private fun SeekThumb(interactionSource: MutableInteractionSource, enabled: Boolean) {
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val size by animateDpAsState(if (pressed || dragged) THUMB_SIZE_ACTIVE else THUMB_SIZE, label = "thumb")
    // The slider centres its slots, so thumb and track are as tall as it and draw at their bottom:
    // that way the bar sits on the edge of the panel and the touch area extends upwards from it.
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier.size(width = THUMB_SIZE_ACTIVE, height = SEEK_BAR_HEIGHT),
    ) {
        // The circle grows around the same centre.
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(THUMB_SIZE_ACTIVE)) {
            Box(
                modifier = Modifier
                    .size(size)
                    .background(
                        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        shape = CircleShape,
                    ),
            )
        }
    }
}

/**
 * Thin rounded track: played part in the primary color, the rest in the outline color, which keeps
 * at least 3:1 contrast against the panel.
 */
@Composable
private fun SeekTrack(state: SliderState, enabled: Boolean) {
    val active = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val inactive = MaterialTheme.colorScheme.outline
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(SEEK_BAR_HEIGHT),
    ) {
        // Level with the centre of the thumb, at the bottom (see SeekThumb).
        val y = size.height - THUMB_SIZE_ACTIVE.toPx() / 2
        val stroke = TRACK_HEIGHT.toPx()
        // Read while drawing, so the track moves in the same frame as the thumb.
        val fraction = state.coercedValueAsFraction
        drawLine(inactive, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        if (fraction > 0f) {
            drawLine(active, Offset(0f, y), Offset(size.width * fraction, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

/** Added to the 4 dp above the close button, so photo and text start 12 dp below the panel's edge. */
private val INFO_TOP_PADDING = 8.dp
private val TRACK_HEIGHT = 4.dp
private val THUMB_SIZE = 12.dp
private val THUMB_SIZE_ACTIVE = 18.dp
private val SEEK_BAR_HEIGHT = 48.dp // Minimum touch target.
private const val NO_STEP = -1

@Composable
private fun ErrorMessage(error: PlaybackError, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            // As tall as the seek bar it replaces at least, so a one-line message does not shrink the panel.
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
        )
        Text(
            text = stringResource(
                when (error) {
                    PlaybackError.FILE_NOT_FOUND -> R.string.player_error_file_not_found
                    PlaybackError.NO_PERMISSION -> R.string.player_error_no_permission
                    PlaybackError.UNSUPPORTED_FORMAT -> R.string.player_error_unsupported
                    PlaybackError.OTHER -> R.string.player_error_other
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun formatMillis(millis: Long): String = DateTimeFormatting.duration(Duration.ofMillis(millis))
