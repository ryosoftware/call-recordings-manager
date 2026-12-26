package com.ryosoftware.call_recordings_manager.domain.grouping

import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class RecordingGroupingTest {

    private fun recording(name: String, start: LocalDateTime, call: PhoneCall? = null) = Recording(
        id = name,
        uri = "content://test/$name",
        fileName = name,
        mimeType = null,
        startDateTime = start,
        phoneNumber = "600000000",
        call = call,
    )

    @Test
    fun `empty list gives no groups`() {
        assertTrue(groupRecordingsByDay(emptyList()).isEmpty())
    }

    @Test
    fun `recordings are sorted newest first and grouped by day with counts`() {
        val a = recording("a", LocalDateTime.of(2026, 12, 15, 9, 0))
        val b = recording("b", LocalDateTime.of(2026, 12, 16, 8, 0))
        val c = recording("c", LocalDateTime.of(2026, 12, 16, 20, 30))
        val d = recording("d", LocalDateTime.of(2026, 12, 15, 23, 59, 59))

        val groups = groupRecordingsByDay(listOf(a, b, c, d))

        assertEquals(listOf(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 15)), groups.map { it.date })
        assertEquals(listOf(c, b), groups[0].recordings)
        assertEquals(listOf(d, a), groups[1].recordings)
        assertEquals(listOf(2, 2), groups.map { it.count })
    }

    @Test
    fun `ordering and grouping use the recording start, not the call start`() {
        // The call started the previous day, before midnight; its recording started after midnight.
        val call = PhoneCall(
            phoneNumber = "600000000",
            startTime = Instant.parse("2026-12-15T22:59:00Z"),
            duration = Duration.ofMinutes(5),
            type = CallType.INCOMING,
        )
        val afterMidnight = recording("x", LocalDateTime.of(2026, 12, 16, 0, 1), call)
        val earlierDay = recording("y", LocalDateTime.of(2026, 12, 15, 23, 50))

        val groups = groupRecordingsByDay(listOf(earlierDay, afterMidnight))

        assertEquals(LocalDate.of(2026, 12, 16), groups[0].date)
        assertEquals(listOf(afterMidnight), groups[0].recordings)
    }

    @Test
    fun `recordings with the same start are ordered by file name`() {
        val time = LocalDateTime.of(2026, 12, 16, 10, 0)
        val b = recording("b", time)
        val a = recording("a", time)

        assertEquals(listOf(a, b), groupRecordingsByDay(listOf(b, a)).single().recordings)
    }
}
