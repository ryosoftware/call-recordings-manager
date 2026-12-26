package com.ryosoftware.call_recordings_manager.domain.grouping

import com.ryosoftware.call_recordings_manager.data.phone.LibPhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.domain.matching.PhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CallerGroupingTest {

    /** Treats numbers as equivalent when their digits, without the Spanish prefix, are the same. */
    private val matcher = PhoneNumberMatcher { first, second -> first.national() == second.national() }

    private val anna = ContactInfo("Anna", photoUri = null, lookupKey = "anna")

    private fun String.national() = filter { it.isDigit() }.removePrefix("34")

    /** [minute] orders the recordings: the higher, the newer. */
    private fun recording(minute: Int, number: String, contact: ContactInfo? = null) = Recording(
        id = "$minute-$number",
        uri = "content://test/$minute",
        fileName = "$minute-$number.m4a",
        mimeType = null,
        startDateTime = LocalDateTime.of(2026, 12, 16, 10, 0).plusMinutes(minute.toLong()),
        phoneNumber = number,
        contact = contact,
    )

    @Test
    fun `empty list gives no groups`() {
        assertTrue(groupRecordingsByCaller(emptyList(), matcher).isEmpty())
    }

    @Test
    fun `groups, recordings and numbers are ordered from the most recent`() {
        val first = recording(1, "600000001")
        val second = recording(2, "600000002")
        val third = recording(3, "+34600000001")
        val fourth = recording(4, "600000003")
        val fifth = recording(5, "600000001")

        val groups = groupRecordingsByCaller(listOf(second, fifth, first, fourth, third), matcher)

        assertEquals(listOf("600000001", "600000003", "600000002"), groups.map { it.number })
        assertEquals(listOf(fifth, third, first), groups[0].recordings)
        assertEquals(listOf("600000001", "+34600000001"), groups[0].numbers)
        assertEquals(fifth, groups[0].latest)
        assertEquals(3, groups[0].count)
    }

    @Test
    fun `a contact with two numbers forms one group`() {
        val mobile = recording(1, "600000001", anna)
        val landline = recording(2, "930000002", anna)

        val group = groupRecordingsByCaller(listOf(mobile, landline), matcher).single()

        assertEquals(anna, group.contact)
        assertEquals(listOf("930000002", "600000001"), group.numbers)
        assertEquals(listOf(landline, mobile), group.recordings)
    }

    @Test
    fun `contacts with the same name but different lookup keys stay apart`() {
        val other = anna.copy(lookupKey = "another anna")

        val groups = groupRecordingsByCaller(
            listOf(recording(1, "600000001", anna), recording(2, "600000002", other)),
            matcher,
        )

        assertEquals(listOf(other, anna), groups.map { it.contact })
    }

    @Test
    fun `equivalent numbers without contact form one group`() {
        val national = recording(1, "600000001")
        val international = recording(2, "+34 600 000 001")

        val group = groupRecordingsByCaller(listOf(national, international), matcher).single()

        assertNull(group.contact)
        assertEquals(listOf(international, national), group.recordings)
    }

    @Test
    fun `a number without contact joins the contact of an equivalent number`() {
        val known = recording(1, "600000001", anna)
        val unknown = recording(2, "+34600000001")

        for (input in listOf(listOf(known, unknown), listOf(unknown, known))) {
            val group = groupRecordingsByCaller(input, matcher).single()

            assertEquals(anna, group.contact)
            assertEquals(listOf(unknown, known), group.recordings)
        }
    }

    @Test
    fun `numbers without digits are grouped by identical text`() {
        val groups = groupRecordingsByCaller(
            listOf(
                recording(1, "Private"),
                recording(2, ""),
                recording(3, " Private "),
                recording(4, "  "),
                recording(5, "Unknown"),
            ),
            { _, _ -> error("Numbers without digits must not reach the matcher") },
        )

        assertEquals(listOf(listOf(5), listOf(4, 2), listOf(3, 1)), groups.map { group -> group.recordings.map { it.id.substringBefore('-').toInt() } })
    }

    @Test
    fun `without any contact, grouping relies on the numbers only`() {
        val groups = groupRecordingsByCaller(
            listOf(recording(1, "600000001"), recording(2, "600000002"), recording(3, "34600000001")),
            matcher,
        )

        assertEquals(listOf(2, 1), groups.map { it.count })
        assertEquals(listOf(null, null), groups.map { it.contact })
    }

    @Test
    fun `numbers to show leave out other formats of the same number`() {
        val group = groupRecordingsByCaller(
            listOf(
                recording(1, "600000001", anna),
                recording(2, "930000002", anna),
                recording(3, "+34 600 000 001", anna),
            ),
            matcher,
        ).single()

        assertEquals(listOf("+34 600 000 001", "930000002"), group.displayNumbers)
        assertEquals(3, group.numbers.size)
    }

    @Test
    fun `the matcher only compares distinct numbers that end alike`() {
        var calls = 0
        val counting = PhoneNumberMatcher { first, second ->
            calls++
            matcher.matches(first, second)
        }

        val differentEndings = (0 until 100).map { recording(it, if (it % 2 == 0) "600000001" else "600000002") }
        groupRecordingsByCaller(differentEndings, counting)
        assertEquals(0, calls)

        val sameLine = (0 until 100).map { recording(it, if (it % 2 == 0) "600000001" else "+34600000001") }
        groupRecordingsByCaller(sameLine, counting)
        assertEquals(1, calls)
    }

    @Test
    fun `real matcher groups the usual formats of a Spanish number`() {
        val groups = groupRecordingsByCaller(
            listOf(recording(1, "684523524"), recording(2, "+34684523524"), recording(3, "684 523 524")),
            LibPhoneNumberMatcher(defaultRegion = { "ES" }),
        )

        assertEquals(listOf("684 523 524", "+34684523524", "684523524"), groups.single().numbers)
    }
}
