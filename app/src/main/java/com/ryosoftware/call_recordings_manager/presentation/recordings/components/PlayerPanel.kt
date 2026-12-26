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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import com.ryosoftware.call_recordings_manager.presentation.common.DateTimeFormatting
import com.ryosoftware.call_recordings_manager.presentation.common.rememberTick
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.recordings.PlayerUiState
import com.ryosoftware.call_recordings_manager.presentation.recordings.seekStep
import java.time.Duration

/**
 * Player fixed at the bottom of the recordings list while a recording is loaded:
 *
 * ```
 * ⏸  ━━━━━━●──────────────────────  ✕
 *    0:01                     0:03
 * ```
 *
 * It only has the controls: the highlighted card of the list tells which recording it is.
 *
 * On a playback error, play/pause and the seek bar are replaced by the error message. When the file
 * cannot be read for lack of permission, a button leads to the app settings, where the folder can
 * be picked again.
 */
@Composable
fun PlayerPanel(
    state: PlayerUiState,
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
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
        ) {
            val error = state.error
            // Top aligned: the buttons line up with the seek bar, and the times stay below it.
            Row(verticalAlignment = Alignment.Top) {
                if (error != null) {
                    ErrorMessage(error, Modifier.weight(1f))
                } else {
                    PlayerControls(state, onPlayPause, onSeek)
                }
                IconButton(onClick = withHaptic(onClose)) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.player_close))
                }
            }
            if (error == PlaybackError.NO_PERMISSION) {
                // Outside the message so that it is not part of its live region.
                Box(modifier = Modifier.fillMaxWidth().padding(end = 12.dp), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = withHaptic(onOpenSettings)) { Text(stringResource(R.string.action_open_settings)) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.PlayerControls(state: PlayerUiState, onPlayPause: () -> Unit, onSeek: (Long) -> Unit) {
    val duration = state.durationMillis?.takeIf { it > 0 }
    // While the thumb is dragged it follows the finger; the player seeks when it is released.
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val position = dragPosition ?: state.positionMillis.toFloat()
    val positionDescription = stringResource(R.string.player_position)
    val positionText = formatMillis(position.toLong())
    val durationText = duration?.let(::formatMillis) ?: "…"
    val positionState = stringResource(R.string.player_position_state, positionText, durationText)

    IconButton(onClick = withHaptic(onPlayPause)) {
        Icon(
            painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
        )
    }
    Column(
        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        // The times are drawn over the empty lower part of the slider touch area, so that
        // its height does not separate them from the track.
        verticalArrangement = Arrangement.spacedBy(-SEEK_TIMES_OVERLAP),
    ) {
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
                .height(SEEK_BAR_HEIGHT)
                .semantics {
                    contentDescription = positionDescription
                    // Read as times instead of a percentage.
                    stateDescription = positionState
                },
        )
        // Already announced by the slider.
        Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            Text(
                text = positionText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = durationText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Small round thumb, slightly bigger while it is pressed or dragged. */
@Composable
private fun SeekThumb(interactionSource: MutableInteractionSource, enabled: Boolean) {
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val size by animateDpAsState(if (pressed || dragged) THUMB_SIZE_ACTIVE else THUMB_SIZE, label = "thumb")
    Box(
        modifier = Modifier
            .size(THUMB_SIZE_ACTIVE)
            .wrapContentSize()
            .size(size)
            .background(
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                shape = CircleShape,
            ),
    )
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
            .height(TRACK_HEIGHT),
    ) {
        val y = size.height / 2
        val stroke = size.height
        // Read while drawing, so the track moves in the same frame as the thumb.
        val fraction = state.coercedValueAsFraction
        drawLine(inactive, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        if (fraction > 0f) {
            drawLine(active, Offset(0f, y), Offset(size.width * fraction, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

private val TRACK_HEIGHT = 4.dp
private val THUMB_SIZE = 12.dp
private val THUMB_SIZE_ACTIVE = 18.dp
private val SEEK_BAR_HEIGHT = 48.dp // Minimum touch target.
private val SEEK_TIMES_OVERLAP = 12.dp
private const val NO_STEP = -1

@Composable
private fun ErrorMessage(error: PlaybackError, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            // As tall as the close button at least, so that a one-line message is level with it.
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
