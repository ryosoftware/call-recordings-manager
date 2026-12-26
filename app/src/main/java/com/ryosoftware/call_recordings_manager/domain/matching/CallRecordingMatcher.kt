package com.ryosoftware.call_recordings_manager.domain.matching

import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Associates recordings with call-log entries.
 *
 * A recording belongs to a call when the phone numbers match ([PhoneNumberMatcher]) and the
 * recording start lies inside the call's window:
 *
 * - The window starts at the call start and is inclusive.
 * - It always includes the nominal end `callStart + callDuration` (inclusive).
 * - Beyond the nominal end it is extended by up to [END_TOLERANCE], but only up to the start of
 *   the next call in the log, of any number, which is excluded. (The call log's duration only
 *   counts talk time, so the nominal end falls short of the real end by the ringing time.)
 * - Calls with zero duration never get recordings.
 * - Everything is compared at second precision: file names carry seconds, the call log carries
 *   milliseconds, so call timestamps are truncated to seconds.
 * - The audio duration of the recording is never used.
 *
 * File-name times are local wall-clock times without zone; they are converted with [zone].
 * In a DST overlap the local time maps to two instants and both are tried.
 *
 * A recording with exactly one candidate call is [MatchResult.Matched]; with several it is
 * [MatchResult.Ambiguous] and is never assigned arbitrarily.
 */
class CallRecordingMatcher(
    private val numberMatcher: PhoneNumberMatcher,
    private val zone: ZoneId,
) {

    /** Returns the result for every recording, keyed by [Recording.id]. */
    fun match(recordings: List<Recording>, calls: List<PhoneCall>): Map<String, MatchResult> {
        val windows = buildWindows(calls)
        if (windows.isEmpty()) return recordings.associate { it.id to MatchResult.NotMatched }

        val maxSpan = windows.maxOf { Duration.between(it.start, it.latestEnd) }
        return recordings.associate { recording ->
            recording.id to matchOne(recording, windows, maxSpan)
        }
    }

    private fun matchOne(
        recording: Recording,
        windows: List<CallWindow>,
        maxSpan: Duration,
    ): MatchResult {
        val candidates = candidateInstants(recording.startDateTime)
            .flatMap { instant -> windowsContaining(instant, windows, maxSpan) }
            .map { it.call }
            .distinct()
            .filter { numberMatcher.matches(recording.phoneNumber, it.phoneNumber) }

        return when (candidates.size) {
            0 -> MatchResult.NotMatched
            1 -> MatchResult.Matched(candidates.single())
            else -> MatchResult.Ambiguous(candidates)
        }
    }

    /** [windows] is sorted by start; only windows starting in `[instant - maxSpan, instant]` can contain it. */
    private fun windowsContaining(
        instant: Instant,
        windows: List<CallWindow>,
        maxSpan: Duration,
    ): List<CallWindow> {
        val earliestStart = instant - maxSpan
        val result = mutableListOf<CallWindow>()
        var i = lastIndexStartingAtOrBefore(instant, windows)
        while (i >= 0 && windows[i].start >= earliestStart) {
            if (windows[i].contains(instant)) result += windows[i]
            i--
        }
        return result
    }

    private fun lastIndexStartingAtOrBefore(instant: Instant, windows: List<CallWindow>): Int {
        var low = 0
        var high = windows.size - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (windows[mid].start <= instant) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    private fun candidateInstants(localStart: LocalDateTime): List<Instant> {
        val offsets = zone.rules.getValidOffsets(localStart)
        return if (offsets.isEmpty()) {
            // DST gap: the local time does not exist; java.time shifts it forward by the gap.
            listOf(ZonedDateTime.of(localStart, zone).toInstant())
        } else {
            offsets.map { localStart.toInstant(it) }
        }
    }

    private fun buildWindows(calls: List<PhoneCall>): List<CallWindow> {
        val sorted = calls.sortedBy { it.startTime }
        return sorted.mapIndexedNotNull { index, call ->
            if (call.duration <= Duration.ZERO) return@mapIndexedNotNull null
            val start = call.startTime.truncatedTo(ChronoUnit.SECONDS)
            CallWindow(
                call = call,
                start = start,
                // Duration.truncatedTo is not available on API 26; the call log uses whole seconds anyway.
                nominalEnd = start + Duration.ofSeconds(call.duration.seconds),
                nextCallStart = nextCallStart(sorted, index)?.truncatedTo(ChronoUnit.SECONDS),
            )
        }
    }

    /** Start of the first call (any number) that starts strictly after `sorted[index]`. */
    private fun nextCallStart(sorted: List<PhoneCall>, index: Int): Instant? {
        val start = sorted[index].startTime
        for (j in index + 1 until sorted.size) {
            if (sorted[j].startTime > start) return sorted[j].startTime
        }
        return null
    }

    private class CallWindow(
        val call: PhoneCall,
        val start: Instant,
        val nominalEnd: Instant,
        val nextCallStart: Instant?,
    ) {
        val latestEnd: Instant = nominalEnd + END_TOLERANCE

        fun contains(instant: Instant): Boolean {
            if (instant < start) return false
            if (instant <= nominalEnd) return true
            return instant <= latestEnd && (nextCallStart == null || instant < nextCallStart)
        }
    }

    companion object {
        /** Maximum extension after the nominal end of a call. Fixed by requirement. */
        val END_TOLERANCE: Duration = Duration.ofSeconds(60)
    }
}
