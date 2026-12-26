package com.ryosoftware.call_recordings_manager.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class DateTimeFormattingTest {

    @Test
    fun `durations below one hour use minutes and seconds`() {
        assertEquals("0:00", DateTimeFormatting.duration(Duration.ZERO))
        assertEquals("0:07", DateTimeFormatting.duration(Duration.ofSeconds(7)))
        assertEquals("2:05", DateTimeFormatting.duration(Duration.ofSeconds(125)))
        assertEquals("59:59", DateTimeFormatting.duration(Duration.ofSeconds(3599)))
    }

    @Test
    fun `durations from one hour on include hours`() {
        assertEquals("1:00:00", DateTimeFormatting.duration(Duration.ofHours(1)))
        assertEquals("2:03:04", DateTimeFormatting.duration(Duration.ofSeconds(2 * 3600 + 3 * 60 + 4L)))
    }

    @Test
    fun `fractions of a second are truncated and negatives shown as zero`() {
        assertEquals("0:01", DateTimeFormatting.duration(Duration.ofMillis(1_999)))
        assertEquals("0:00", DateTimeFormatting.duration(Duration.ofSeconds(-5)))
    }

    private val spanish = Locale.forLanguageTag("es-ES")
    private val english = Locale.US
    private val today = LocalDate.of(2026, 12, 26)
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun `dates of the current year leave it out`() {
        val date = LocalDate.of(2026, 12, 16)
        assertEquals("16 dic", DateTimeFormatting.shortDate(date, today, "d MMM", spanish))
        assertEquals("Dec 16", DateTimeFormatting.shortDate(date, today, "MMM d", english))
    }

    @Test
    fun `dates of another year use the medium format`() {
        val date = LocalDate.of(2025, 12, 16)
        assertEquals("16 dic 2025", DateTimeFormatting.shortDate(date, today, "d MMM", spanish))
        assertEquals("Dec 16, 2025", DateTimeFormatting.shortDate(date, today, "MMM d", english))
    }

    @Test
    fun `yesterday of the previous year shows its year`() {
        val newYear = LocalDate.of(2027, 1, 1)
        val newYearsEve = LocalDate.of(2026, 12, 31)
        assertEquals(RelativeDay.YESTERDAY, DateTimeFormatting.relativeDay(newYearsEve, newYear))
        assertEquals("31 dic 2026", DateTimeFormatting.shortDate(newYearsEve, newYear, "d MMM", spanish))
        assertEquals("Dec 31, 2026", DateTimeFormatting.shortDate(newYearsEve, newYear, "MMM d", english))
        assertEquals("Jan 1", DateTimeFormatting.shortDate(newYear, newYear, "MMM d", english))
    }

    @Test
    fun `only today and yesterday are named`() {
        assertEquals(RelativeDay.TODAY, DateTimeFormatting.relativeDay(today, today))
        assertEquals(RelativeDay.YESTERDAY, DateTimeFormatting.relativeDay(today.minusDays(1), today))
        assertNull(DateTimeFormatting.relativeDay(today.minusDays(2), today))
        assertNull(DateTimeFormatting.relativeDay(today.plusDays(1), today))
        assertNull(DateTimeFormatting.relativeDay(today.minusYears(1), today))
    }

    @Test
    fun `the next day starts at local midnight`() {
        val now = ZonedDateTime.of(2026, 12, 26, 23, 59, 30, 0, madrid)
        assertEquals(30_000, DateTimeFormatting.millisUntilNextDay(now))
    }

    @Test
    fun `days with a clock change are not 24 hours long`() {
        val springForward = LocalDate.of(2026, 3, 29).atStartOfDay(madrid)
        val fallBack = LocalDate.of(2026, 10, 25).atStartOfDay(madrid)
        assertEquals(Duration.ofHours(23).toMillis(), DateTimeFormatting.millisUntilNextDay(springForward))
        assertEquals(Duration.ofHours(25).toMillis(), DateTimeFormatting.millisUntilNextDay(fallBack))
    }

    @Test
    fun `the wait for the next day is never shorter than a second`() {
        val now = ZonedDateTime.of(2026, 12, 26, 23, 59, 59, 999_000_000, madrid)
        assertEquals(1_000, DateTimeFormatting.millisUntilNextDay(now))
    }

    @Test
    fun `duration parts split hours minutes and seconds`() {
        assertEquals(DurationParts(0, 0, 3), DateTimeFormatting.durationParts(Duration.ofSeconds(3)))
        assertEquals(DurationParts(0, 4, 3), DateTimeFormatting.durationParts(Duration.ofSeconds(243)))
        assertEquals(DurationParts(2, 0, 3), DateTimeFormatting.durationParts(Duration.ofSeconds(7203)))
        assertEquals(DurationParts(26, 1, 0), DateTimeFormatting.durationParts(Duration.ofSeconds(26 * 3600 + 60L)))
    }

    @Test
    fun `duration parts drop fractions and negative values`() {
        assertEquals(DurationParts(0, 0, 1), DateTimeFormatting.durationParts(Duration.ofMillis(1_999)))
        assertEquals(DurationParts(0, 0, 0), DateTimeFormatting.durationParts(Duration.ofSeconds(-5)))
    }
}
