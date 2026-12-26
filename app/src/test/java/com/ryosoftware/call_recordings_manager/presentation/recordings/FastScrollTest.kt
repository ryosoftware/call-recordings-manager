package com.ryosoftware.call_recordings_manager.presentation.recordings

import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FastScrollTest {

    private val newer = LocalDate.of(2026, 12, 25)
    private val older = LocalDate.of(2026, 12, 20)

    // Without notices: header 0, recordings 1..2, header 3, recordings 4..6.
    private val groups = listOf(group(newer, 2), group(older, 3))

    @Test
    fun datesWithoutLeadingItems() {
        val dates = ScrollDates(0, groups)
        assertEquals(newer, dates.dateAt(0))
        assertEquals(newer, dates.dateAt(2))
        assertEquals(older, dates.dateAt(3))
        assertEquals(older, dates.dateAt(4))
        assertEquals(older, dates.dateAt(6))
        assertEquals(older, dates.dateAt(100))
    }

    @Test
    fun leadingItemsShiftTheGroups() {
        val dates = ScrollDates(2, groups)
        assertEquals(newer, dates.dateAt(0))
        assertEquals(newer, dates.dateAt(1))
        assertEquals(newer, dates.dateAt(2))
        assertEquals(newer, dates.dateAt(4))
        assertEquals(older, dates.dateAt(5))
    }

    @Test
    fun noGroupsNoDate() {
        assertNull(ScrollDates(0, emptyList()).dateAt(0))
        assertNull(ScrollDates(2, emptyList()).dateAt(1))
    }

    @Test
    fun fraction() {
        assertEquals(0f, scrollFraction(first = 0f, visible = 10f, total = 110), DELTA)
        assertEquals(0.5f, scrollFraction(first = 50f, visible = 10f, total = 110), DELTA)
        assertEquals(1f, scrollFraction(first = 100f, visible = 10f, total = 110), DELTA)
    }

    @Test
    fun fractionIsClampedAndZeroWithNothingToScroll() {
        assertEquals(1f, scrollFraction(first = 105f, visible = 10f, total = 110), DELTA)
        assertEquals(0f, scrollFraction(first = -1f, visible = 10f, total = 110), DELTA)
        assertEquals(0f, scrollFraction(first = 0f, visible = 5f, total = 5), DELTA)
        assertEquals(0f, scrollFraction(first = 0f, visible = 0f, total = 0), DELTA)
    }

    @Test
    fun targetIsTheInverseOfFraction() {
        listOf(0f, 0.25f, 0.7f, 1f).forEach { fraction ->
            val target = scrollTarget(fraction, visible = 7.5f, total = 90)
            assertEquals(fraction, scrollFraction(target, visible = 7.5f, total = 90), DELTA)
        }
        assertEquals(0f, scrollTarget(1f, visible = 10f, total = 5), DELTA)
    }

    @Test
    fun onlyListsOverThreeScreensAreWorthIt() {
        assertFalse(isWorthFastScrolling(visible = 10f, total = 30))
        assertTrue(isWorthFastScrolling(visible = 10f, total = 31))
        assertFalse(isWorthFastScrolling(visible = 0f, total = 31))
    }

    private fun group(date: LocalDate, count: Int) = RecordingDayGroup(
        date = date,
        recordings = List(count) { index ->
            Recording(
                id = "$date-$index",
                uri = "content://recordings/$date-$index",
                fileName = "$date-$index.m4a",
                mimeType = "audio/mp4",
                startDateTime = date.atTime(12, index),
                phoneNumber = "600000000",
            )
        },
    )

    private companion object {
        const val DELTA = 0.001f
    }
}
