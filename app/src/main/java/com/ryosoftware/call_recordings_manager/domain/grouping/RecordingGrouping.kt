package com.ryosoftware.call_recordings_manager.domain.grouping

import com.ryosoftware.call_recordings_manager.domain.model.Recording
import java.time.LocalDate

/** Recordings that started on the same day, in display order. */
data class RecordingDayGroup(
    val date: LocalDate,
    val recordings: List<Recording>,
) {
    val count: Int get() = recordings.size
}

/**
 * Sorts recordings from newest to oldest by *recording* start (never by call start) and groups
 * them by the day of that start. Groups come newest first. Equal start times are ordered by file
 * name so the result is deterministic.
 */
fun groupRecordingsByDay(recordings: List<Recording>): List<RecordingDayGroup> =
    recordings
        .sortedWith(compareByDescending<Recording> { it.startDateTime }.thenBy { it.fileName })
        .groupBy { it.startDateTime.toLocalDate() }
        .map { (date, dayRecordings) -> RecordingDayGroup(date, dayRecordings) }
