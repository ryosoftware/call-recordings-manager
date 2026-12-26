package com.ryosoftware.call_recordings_manager.presentation.recordings

import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import java.time.LocalDate

/*
 * Calculations of the list's fast scroller. Positions are measured in items, not pixels, because
 * the height of the items that are off screen is unknown.
 */

/**
 * The day at each position of the recordings list, which holds [leadingItems] permission notices
 * followed, for each group, by a header and its recordings.
 */
internal class ScrollDates(leadingItems: Int, groups: List<RecordingDayGroup>) {
    private val dates = groups.map { it.date }

    // Precomputed: the date is looked up continuously while scrolling.
    private val headerIndices = IntArray(groups.size).also { indices ->
        var next = leadingItems
        groups.forEachIndexed { position, group ->
            indices[position] = next
            next += 1 + group.count
        }
    }

    /** The notices belong to the first day, and positions past the end to the last one. */
    fun dateAt(index: Int): LocalDate? {
        val found = headerIndices.binarySearch(index)
        // A negative result encodes where the index would go: the group is the one before.
        val group = if (found >= 0) found else -found - 2
        return dates.getOrNull(group.coerceAtLeast(0))
    }
}

/** Position of the list, from 0 at the start to 1 at the end; 0 if there is nothing to scroll. */
internal fun scrollFraction(first: Float, visible: Float, total: Int): Float {
    val scrollable = total - visible
    return if (scrollable > 0f) (first / scrollable).coerceIn(0f, 1f) else 0f
}

/** Inverse of [scrollFraction]: the fractional item position for a thumb position. */
internal fun scrollTarget(fraction: Float, visible: Float, total: Int): Float =
    fraction.coerceIn(0f, 1f) * (total - visible).coerceAtLeast(0f)

/** Short lists are quicker to swipe through than to aim at with a thumb. */
internal fun isWorthFastScrolling(visible: Float, total: Int): Boolean =
    visible > 0f && total > MIN_SCREENS * visible

private const val MIN_SCREENS = 3
