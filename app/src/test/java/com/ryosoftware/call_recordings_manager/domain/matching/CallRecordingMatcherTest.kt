package com.ryosoftware.call_recordings_manager.domain.matching

import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class CallRecordingMatcherTest {

    private val madrid: ZoneId = ZoneId.of("Europe/Madrid")

    /** Digits-only equality: these tests are about the time logic; number formats are tested separately. */
    private val sameDigits = PhoneNumberMatcher { a, b -> a.filter(Char::isDigit) == b.filter(Char::isDigit) }

    private val matcher = CallRecordingMatcher(sameDigits, madrid)

    private val number = "684523524"

    private fun at(h: Int, m: Int, s: Int, day: Int = 16, month: Int = 12): LocalDateTime =
        LocalDateTime.of(2026, month, day, h, m, s)

    private fun call(
        start: LocalDateTime,
        seconds: Long,
        type: CallType = CallType.OUTGOING,
        phone: String = number,
        extraMillis: Long = 0,
    ) = PhoneCall(
        phoneNumber = phone,
        startTime = start.atZone(madrid).toInstant().plusMillis(extraMillis),
        duration = Duration.ofSeconds(seconds),
        type = type,
    )

    private var nextId = 0

    private fun recording(start: LocalDateTime, phone: String = number) = Recording(
        id = "rec${nextId++}",
        uri = "content://test/${nextId}",
        fileName = "CallRecord_$nextId",
        mimeType = "audio/mp4",
        startDateTime = start,
        phoneNumber = phone,
    )

    private fun matchedCall(result: MatchResult?): PhoneCall? = (result as? MatchResult.Matched)?.call

    // --- Example from the specification (section 6.2) ---------------------------------------

    @Test
    fun `all recordings inside the call interval are associated`() {
        val call = call(at(18, 16, 0), seconds = 120)
        val recordings = listOf(at(18, 16, 5), at(18, 16, 45), at(18, 17, 30), at(18, 18, 0)).map { recording(it) }

        val results = matcher.match(recordings, listOf(call))

        recordings.forEach { assertEquals(call, matchedCall(results[it.id])) }
        recordings.forEach { assertEquals(CallType.OUTGOING, matchedCall(results[it.id])?.type) }
    }

    @Test
    fun `recording after the end is associated within the tolerance when there is no next call`() {
        // The spec example had 18:18:10 as "not associated"; the approved end tolerance (60 s,
        // bounded by the next call) now includes it.
        val call = call(at(18, 16, 0), seconds = 120)
        val within = recording(at(18, 18, 10))
        val lastSecond = recording(at(18, 19, 0))
        val beyond = recording(at(18, 19, 1))

        val results = matcher.match(listOf(within, lastSecond, beyond), listOf(call))

        assertEquals(call, matchedCall(results[within.id]))
        assertEquals(call, matchedCall(results[lastSecond.id]))
        assertEquals(MatchResult.NotMatched, results[beyond.id])
    }

    @Test
    fun `recording before the call start is not associated`() {
        val call = call(at(18, 16, 0), seconds = 120)
        val before = recording(at(18, 15, 59))

        assertEquals(MatchResult.NotMatched, matcher.match(listOf(before), listOf(call))[before.id])
    }

    // --- Tolerance bounded by the next call -------------------------------------------------

    @Test
    fun `tolerance stops at the start of the next call of any number`() {
        val call = call(at(18, 16, 0), seconds = 120) // nominal end 18:18:00
        val nextCall = call(at(18, 18, 20), seconds = 30, phone = "600000000")
        val beforeNext = recording(at(18, 18, 19))
        val atNext = recording(at(18, 18, 20))

        val results = matcher.match(listOf(beforeNext, atNext), listOf(call, nextCall))

        assertEquals(call, matchedCall(results[beforeNext.id]))
        assertEquals(MatchResult.NotMatched, results[atNext.id])
    }

    @Test
    fun `next call does not cut the nominal interval of an overlapping call`() {
        val call = call(at(18, 16, 0), seconds = 120)
        val waitingCall = call(at(18, 17, 0), seconds = 30, phone = "600000000") // call waiting
        val insideNominal = recording(at(18, 17, 45))
        val afterNominal = recording(at(18, 18, 5))

        val results = matcher.match(listOf(insideNominal, afterNominal), listOf(call, waitingCall))

        assertEquals(call, matchedCall(results[insideNominal.id]))
        assertEquals(MatchResult.NotMatched, results[afterNominal.id])
    }

    @Test
    fun `recording in the tolerance of one call and the interval of the next goes to the next`() {
        val first = call(at(18, 16, 0), seconds = 60)
        val second = call(at(18, 17, 30), seconds = 60, type = CallType.INCOMING)
        val rec = recording(at(18, 17, 40))

        val results = matcher.match(listOf(rec), listOf(first, second))

        assertEquals(second, matchedCall(results[rec.id]))
        assertEquals(CallType.INCOMING, matchedCall(results[rec.id])?.type)
    }

    // --- Zero-duration calls ----------------------------------------------------------------

    @Test
    fun `zero-duration call never gets recordings`() {
        val missed = call(at(18, 16, 0), seconds = 0, type = CallType.INCOMING)
        val rec = recording(at(18, 16, 0))

        assertEquals(MatchResult.NotMatched, matcher.match(listOf(rec), listOf(missed))[rec.id])
    }

    @Test
    fun `zero-duration call still bounds the tolerance of the previous call`() {
        val call = call(at(18, 16, 0), seconds = 60) // nominal end 18:17:00
        val unanswered = call(at(18, 17, 10), seconds = 0, phone = "600000000")
        val rec = recording(at(18, 17, 20))

        assertEquals(MatchResult.NotMatched, matcher.match(listOf(rec), listOf(call, unanswered))[rec.id])
    }

    // --- Several recordings / numbers -------------------------------------------------------

    @Test
    fun `several recordings of the same call are all associated, not only the first`() {
        val call = call(at(10, 0, 0), seconds = 600, type = CallType.INCOMING)
        val recordings = (0 until 10).map { recording(at(10, it, 30)) }

        val results = matcher.match(recordings, listOf(call))

        assertTrue(recordings.all { matchedCall(results[it.id]) == call })
    }

    @Test
    fun `different number is not associated even inside the interval`() {
        val call = call(at(18, 16, 0), seconds = 120)
        val rec = recording(at(18, 16, 30), phone = "699999999")

        assertEquals(MatchResult.NotMatched, matcher.match(listOf(rec), listOf(call))[rec.id])
    }

    @Test
    fun `recordings far from any call are not associated`() {
        val call = call(at(18, 16, 0), seconds = 120)
        val otherDay = recording(at(18, 16, 30, day = 17))

        assertEquals(MatchResult.NotMatched, matcher.match(listOf(otherDay), listOf(call))[otherDay.id])
    }

    // --- Ambiguity ----------------------------------------------------------------------------

    @Test
    fun `overlapping calls of the same number make the recording ambiguous`() {
        val first = call(at(18, 16, 0), seconds = 300)
        val second = call(at(18, 17, 0), seconds = 300, type = CallType.INCOMING)
        val rec = recording(at(18, 18, 0))

        val result = matcher.match(listOf(rec), listOf(first, second))[rec.id]

        assertTrue(result is MatchResult.Ambiguous)
        assertEquals(setOf(first, second), (result as MatchResult.Ambiguous).candidates.toSet())
    }

    @Test
    fun `duplicated call-log entries are treated as a single call`() {
        val call = call(at(18, 16, 0), seconds = 120)
        val rec = recording(at(18, 16, 30))

        assertEquals(call, matchedCall(matcher.match(listOf(rec), listOf(call, call.copy()))[rec.id]))
    }

    // --- Precision and time zone -------------------------------------------------------------

    @Test
    fun `call start is compared at second precision`() {
        val call = call(at(18, 16, 0), seconds = 120, extraMillis = 400)
        val rec = recording(at(18, 16, 0))

        assertEquals(call, matchedCall(matcher.match(listOf(rec), listOf(call))[rec.id]))
    }

    @Test
    fun `recording in the repeated DST hour matches through either offset`() {
        // 25 Oct 2026, 03:00 CEST -> 02:00 CET: 02:30 local exists twice in Madrid.
        val repeated = LocalDateTime.of(2026, 10, 25, 2, 30, 0)
        val firstOccurrence = repeated.atZone(madrid).withEarlierOffsetAtOverlap().toInstant()
        val secondOccurrence = repeated.atZone(madrid).withLaterOffsetAtOverlap().toInstant()
        val callA = PhoneCall(number, firstOccurrence.minusSeconds(10), Duration.ofSeconds(60), CallType.INCOMING)
        val callB = PhoneCall(number, secondOccurrence.minusSeconds(10), Duration.ofSeconds(60), CallType.OUTGOING)
        val rec = recording(repeated)

        assertEquals(callA, matchedCall(matcher.match(listOf(rec), listOf(callA))[rec.id]))
        assertEquals(callB, matchedCall(matcher.match(listOf(rec), listOf(callB))[rec.id]))
        assertTrue(matcher.match(listOf(rec), listOf(callA, callB))[rec.id] is MatchResult.Ambiguous)
    }

    @Test
    fun `recording in the skipped DST hour is shifted forward`() {
        // 29 Mar 2026, 02:00 CET -> 03:00 CEST: 02:30 local does not exist; it is read as 03:30.
        val skipped = LocalDateTime.of(2026, 3, 29, 2, 30, 0)
        val call = call(LocalDateTime.of(2026, 3, 29, 3, 29, 0), seconds = 120)
        val rec = recording(skipped)

        assertEquals(call, matchedCall(matcher.match(listOf(rec), listOf(call))[rec.id]))
    }

    // --- No call log available ---------------------------------------------------------------

    @Test
    fun `without calls every recording is returned as not matched`() {
        val recordings = listOf(recording(at(1, 0, 0)), recording(at(2, 0, 0)))

        val results = matcher.match(recordings, emptyList())

        assertEquals(recordings.map { it.id }.toSet(), results.keys)
        assertTrue(results.values.all { it == MatchResult.NotMatched })
    }
}
