package com.ryosoftware.call_recordings_manager.presentation.common

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Formats dates, times and durations for display, following the user's locale. */
object DateTimeFormatting {

    /**
     * The date as shown everywhere in the app: the locale's MEDIUM date, without the year when it
     * is that of [today]. [patternWithoutYear] is the locale's own day-and-month pattern (see
     * `getBestDateTimePattern`): removing the year from a MEDIUM pattern by hand is not reliable.
     */
    fun shortDate(date: LocalDate, today: LocalDate, patternWithoutYear: String, locale: Locale): String {
        val formatter = if (date.year == today.year) {
            DateTimeFormatter.ofPattern(patternWithoutYear, locale)
        } else {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        }
        return formatter.format(date)
    }

    /** Whether [date] is named relative to [today]; null for any other day, future ones included. */
    fun relativeDay(date: LocalDate, today: LocalDate): RelativeDay? = when (date) {
        today -> RelativeDay.TODAY
        today.minusDays(1) -> RelativeDay.YESTERDAY
        else -> null
    }

    /**
     * Time left until the date changes in the zone of [now], which is not always 24 hours after the
     * previous midnight (DST). Never below a second, so that a caller looping on it cannot spin.
     */
    fun millisUntilNextDay(now: ZonedDateTime): Long {
        val nextDay = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        return Duration.between(now, nextDay).toMillis().coerceAtLeast(1_000)
    }

    /** Time with seconds: recordings of the same call can start seconds apart. */
    fun timeWithSeconds(time: LocalTime, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM).withLocale(locale).format(time)

    /**
     * Hours, minutes and seconds of [duration], for writing it with its units. Sub-second precision is
     * dropped and negative durations count as zero.
     */
    fun durationParts(duration: Duration): DurationParts {
        val totalSeconds = duration.seconds.coerceAtLeast(0)
        return DurationParts(
            hours = totalSeconds / 3600,
            minutes = (totalSeconds % 3600) / 60,
            seconds = totalSeconds % 60,
        )
    }

    /** `m:ss` below one hour, `h:mm:ss` from one hour on. Negative durations are shown as zero. */
    fun duration(duration: Duration): String {
        val totalSeconds = duration.seconds.coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }
}

/** A day with its own name; see [DateTimeFormatting.relativeDay]. */
enum class RelativeDay { TODAY, YESTERDAY }

/** A duration split into hours, minutes and seconds; see [DateTimeFormatting.durationParts]. */
data class DurationParts(val hours: Long, val minutes: Long, val seconds: Long)
