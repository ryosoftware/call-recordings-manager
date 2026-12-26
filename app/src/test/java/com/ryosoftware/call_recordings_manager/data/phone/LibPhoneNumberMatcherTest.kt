package com.ryosoftware.call_recordings_manager.data.phone

import com.ryosoftware.call_recordings_manager.domain.matching.CallRecordingMatcher
import com.ryosoftware.call_recordings_manager.domain.matching.MatchResult
import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class LibPhoneNumberMatcherTest {

    private val spain = LibPhoneNumberMatcher(defaultRegion = { "ES" })

    @Test
    fun `same number in national and international formats matches`() {
        assertTrue(spain.matches("684523524", "+34684523524"))
        assertTrue(spain.matches("684523524", "0034684523524"))
        assertTrue(spain.matches("+34 684 52 35 24", "684-523-524"))
        assertTrue(spain.matches("(684) 523 524", "684523524"))
    }

    @Test
    fun `different numbers do not match`() {
        assertFalse(spain.matches("684523524", "684523525"))
        assertFalse(spain.matches("+34684523524", "+33684523524"))
    }

    @Test
    fun `national number matches even when the default region is wrong`() {
        val france = LibPhoneNumberMatcher(defaultRegion = { "FR" })
        assertTrue(france.matches("684523524", "+34684523524"))
    }

    @Test
    fun `region is case insensitive`() {
        assertTrue(LibPhoneNumberMatcher(defaultRegion = { "es" }).matches("684523524", "+34684523524"))
    }

    @Test
    fun `a suffix of a number is not a reliable match`() {
        assertFalse(spain.matches("523524", "684523524"))
        assertFalse(spain.matches("523524", "+34684523524"))
    }

    @Test
    fun `blank or unknown numbers never match`() {
        assertFalse(spain.matches("", ""))
        assertFalse(spain.matches(" ", "684523524"))
        assertFalse(spain.matches("unknown", "unknown"))
        assertFalse(spain.matches("Privado", "684523524"))
    }

    @Test
    fun `unparseable numbers fall back to exact digits`() {
        val noRegion = LibPhoneNumberMatcher(defaultRegion = { "" })
        assertTrue(noRegion.matches("684523524", "684 523 524"))
        assertFalse(noRegion.matches("684523524", "684523525"))
    }

    @Test
    fun `association works with recording and call log numbers in different formats`() {
        val zone = ZoneId.of("Europe/Madrid")
        val matcher = CallRecordingMatcher(spain, zone)
        val start = LocalDateTime.of(2026, 12, 16, 18, 16, 0)
        val call = PhoneCall("+34 684 52 35 24", start.atZone(zone).toInstant(), Duration.ofSeconds(120), CallType.INCOMING)
        val recording = Recording(
            id = "1",
            uri = "content://test/1",
            fileName = "CallRecord_20261216-181630_684523524.m4a",
            mimeType = "audio/mp4",
            startDateTime = start.plusSeconds(30),
            phoneNumber = "684523524",
        )

        assertEquals(MatchResult.Matched(call), matcher.match(listOf(recording), listOf(call))["1"])
    }
}
