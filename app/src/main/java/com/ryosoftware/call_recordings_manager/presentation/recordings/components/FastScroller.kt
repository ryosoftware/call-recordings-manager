package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.presentation.common.rememberTick
import com.ryosoftware.call_recordings_manager.presentation.recordings.isWorthFastScrolling
import com.ryosoftware.call_recordings_manager.presentation.recordings.scrollFraction
import com.ryosoftware.call_recordings_manager.presentation.recordings.scrollTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.roundToInt

/**
 * Draggable thumb over the end edge of a list, to be given that alignment by the caller. It shows
 * up while the list scrolls; while it is dragged, a bubble tells where the list is at with the
 * [label] of its first visible item, with a haptic tick each time that label changes.
 */
@Composable
internal fun FastScroller(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    label: @Composable (firstVisibleItem: Int) -> String?,
) {
    val metrics = remember(listState) { derivedStateOf { listState.metrics() } }
    // Derived so that scrolling only recomposes when the answer changes.
    val worthIt by remember(listState) {
        derivedStateOf { isWorthFastScrolling(metrics.value.visible, metrics.value.total) }
    }
    val firstItem by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex } }
    // Where the finger has taken the thumb; null when it is not being dragged.
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val dragging by remember { derivedStateOf { dragFraction != null } }
    var trackHeight by remember { mutableIntStateOf(0) }
    val thumbHeight = with(LocalDensity.current) { THUMB_HEIGHT.toPx() }

    var recentlyActive by remember { mutableStateOf(false) }
    val active = listState.isScrollInProgress || dragging
    LaunchedEffect(active) {
        if (!active) delay(HIDE_DELAY_MILLIS)
        recentlyActive = active
    }

    LaunchedEffect(listState) {
        // Only the latest position matters: older ones are dropped while the list catches up.
        snapshotFlow { dragFraction }.filterNotNull().collectLatest { listState.scrollToFraction(it, metrics.value) }
    }

    val draggableState = rememberDraggableState { delta ->
        val range = trackHeight - thumbHeight
        if (range > 0f) dragFraction = dragFraction?.let { (it + delta / range).coerceIn(0f, 1f) }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .onSizeChanged { trackHeight = it.height },
        contentAlignment = Alignment.TopEnd,
    ) {
        // Not composed while hidden, so it cannot take touches meant for the list.
        AnimatedVisibility(
            visible = (active || recentlyActive) && (worthIt || dragging),
            enter = fadeIn(),
            exit = fadeOut(),
            // Placed here, not on the content, which the fade could otherwise clip. Read while
            // placing, so that scrolling does not recompose.
            modifier = Modifier.offset {
                val fraction = dragFraction
                    ?: metrics.value.let { scrollFraction(it.first, it.visible, it.total) }
                IntOffset(0, (fraction * (trackHeight - thumbHeight).coerceAtLeast(0f)).roundToInt())
            },
        ) {
            // A drag cut short by the thumb going away must not leave it stuck.
            DisposableEffect(Unit) { onDispose { dragFraction = null } }
            Row(
                modifier = Modifier
                    .height(THUMB_HEIGHT)
                    // Screen readers already have their own way through the list.
                    .clearAndSetSemantics { testTag = "fast_scroller" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (dragging) {
                    val text = label(firstItem)
                    TickOnChange(text)
                    text?.let { Bubble(it) }
                }
                Box(
                    modifier = Modifier
                        .size(THUMB_TOUCH_WIDTH, THUMB_HEIGHT)
                        // Otherwise the back gesture of the screen edge takes the drag.
                        .systemGestureExclusion()
                        .draggable(
                            state = draggableState,
                            orientation = Orientation.Vertical,
                            startDragImmediately = true,
                            onDragStarted = {
                                dragFraction = metrics.value.let { scrollFraction(it.first, it.visible, it.total) }
                            },
                            onDragStopped = { dragFraction = null },
                        ),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(end = 2.dp)
                            .width(THUMB_BAR_WIDTH)
                            .height(THUMB_HEIGHT)
                            .background(
                                color = if (dragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                shape = RoundedCornerShape(THUMB_BAR_WIDTH / 2),
                            ),
                    )
                }
            }
        }
    }
}

/**
 * Ticks each time [text] changes while this stays composed, not for its first value: starting a
 * drag does not move the list. Nothing to announce for a null text.
 */
@Composable
private fun TickOnChange(text: String?) {
    val tick = rememberTick()
    // Not state: it must not cause recompositions.
    val started = remember { booleanArrayOf(false) }
    LaunchedEffect(text) {
        if (started[0] && text != null) tick()
        started[0] = true
    }
}

/** Inverse colors, so that it stands out over any card, highlighted ones included. */
@Composable
private fun Bubble(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(8.dp),
        // May be taller than the thumb with a large font scale.
        modifier = Modifier.wrapContentHeight(unbounded = true),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/** What is on screen, in items: fractions count the partially visible ones. */
private data class ListMetrics(val first: Float, val visible: Float, val total: Int, val averageSize: Float)

private fun LazyListState.metrics(): ListMetrics {
    val info = layoutInfo
    val items = info.visibleItemsInfo
    // Looked up by index: the first entry may be the pinned header, which lies further back.
    val firstSize = items.firstOrNull { it.index == firstVisibleItemIndex }?.size ?: 0
    val first = firstVisibleItemIndex +
        if (firstSize > 0) firstVisibleItemScrollOffset.toFloat() / firstSize else 0f
    val lastItem = items.maxByOrNull { it.index }
    val last = if (lastItem != null && lastItem.size > 0) {
        lastItem.index + ((info.viewportEndOffset - lastItem.offset).toFloat() / lastItem.size).coerceIn(0f, 1f)
    } else {
        first
    }
    return ListMetrics(
        first = first,
        visible = (last - first).coerceAtLeast(0f),
        total = info.totalItemsCount,
        averageSize = if (items.isEmpty()) 0f else items.sumOf { it.size }.toFloat() / items.size,
    )
}

private suspend fun LazyListState.scrollToFraction(fraction: Float, metrics: ListMetrics) {
    val lastIndex = metrics.total - 1
    if (lastIndex < 0) return
    if (fraction >= 1f) {
        // The list stops at its end; estimated offsets could fall short of it.
        scrollToItem(lastIndex)
        return
    }
    val target = scrollTarget(fraction, metrics.visible, metrics.total)
    val index = target.toInt().coerceIn(0, lastIndex)
    scrollToItem(index, ((target - index) * metrics.averageSize).roundToInt())
}

private const val HIDE_DELAY_MILLIS = 1_500L
private val THUMB_HEIGHT = 48.dp // Minimum touch target.
private val THUMB_TOUCH_WIDTH = 24.dp
private val THUMB_BAR_WIDTH = 6.dp
