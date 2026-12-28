package com.ryosoftware.call_recordings_manager.domain.model

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Ages, in days, that the automatic deletion can be set to. */
val AUTO_DELETE_DAYS_RANGE = 1..9999

/** Age proposed when the automatic deletion is turned on. */
const val DEFAULT_AUTO_DELETE_DAYS = 90

/**
 * Moment the age of a recording is counted from: the later of the start written in its name, read
 * as local time of [zone], and the modification time of its file. The later one, so that any doubt
 * about the age keeps the recording: a deletion cannot be undone.
 */
fun Recording.ageReference(zone: ZoneId): Instant {
    // At the end of daylight saving time the later of the two instants, for the same reason.
    val started = startDateTime.atZone(zone).withLaterOffsetAtOverlap().toInstant()
    val modified = lastModifiedMillis?.let(Instant::ofEpochMilli) ?: return started
    return maxOf(started, modified)
}

/** Whether [reference] is strictly more than [days] periods of 24 hours before [now]. */
fun isOlderThan(reference: Instant, days: Int, now: Instant): Boolean =
    reference.isBefore(now.minus(Duration.ofDays(days.toLong())))
