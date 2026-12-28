package com.ryosoftware.call_recordings_manager.domain.search

import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RecordingSearchTest {

    private fun recording(number: String, name: String? = null) = Recording(
        id = number,
        uri = "content://tree/document/$number",
        fileName = "CallRecord_20261216-181652_$number.m4a",
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 18, 16, 52),
        phoneNumber = number,
        contact = name?.let { ContactInfo(it, photoUri = null) },
    )

    private val marta = recording("699888777", "Marta Soler Rovira")
    private val josep = recording("+34600111222", "Josép Ñúñez")
    private val unknown = recording("684523524")

    private fun matches(query: String, recording: Recording, comment: String? = null) =
        RecordingSearch(query).matches(recording, comment)

    @Test
    fun `a blank query matches everything and is not active`() {
        assertFalse(RecordingSearch("  ").isActive)
        assertTrue(matches("", unknown))
        assertTrue(matches("   ", marta))
    }

    @Test
    fun `names match anywhere, ignoring case, accents and repeated spaces`() {
        assertTrue(matches("marta", marta))
        assertTrue(matches("SOLER", marta))
        assertTrue(matches("  marta   soler ", marta))
        assertTrue(matches("ler rov", marta))
        assertTrue(matches("josep nunez", josep))
        assertTrue(matches("ÑÚÑ", josep))
        assertFalse(matches("anna", marta))
        assertFalse(matches("marta", unknown))
    }

    @Test
    fun `numbers match by digits anywhere, ignoring separators`() {
        assertTrue(matches("684", unknown))
        assertTrue(matches("4523", unknown))
        assertTrue(matches("684 52 35", unknown))
        assertTrue(matches("684-523.524", unknown))
        assertTrue(matches("(684) 523/524", unknown))
        assertTrue(matches("600 111", josep))
        assertTrue(matches("+34 600", josep))
        assertFalse(matches("685", unknown))
    }

    @Test
    fun `the country prefix is not treated specially`() {
        assertFalse(matches("+34 684", unknown))
        assertTrue(matches("600111222", josep))
    }

    @Test
    fun `queries with letters do not match numbers`() {
        assertFalse(matches("684a", unknown))
        assertFalse(matches("marta 699", marta))
    }

    @Test
    fun `comments match anywhere, ignoring case, accents, repeated spaces and line breaks`() {
        val comment = "Llamar el  miércoles\nsobre la FACTURA"
        assertTrue(matches("llamar", unknown, comment))
        assertTrue(matches("factura", unknown, comment))
        assertTrue(matches("MIERCOLES", unknown, comment))
        assertTrue(matches("el miércoles sobre", unknown, comment))
        assertTrue(matches("  coles   sob ", unknown, comment))
    }

    @Test
    fun `a query of only digits also looks in comments`() {
        assertTrue(matches("2045", unknown, "Invoice 2045"))
    }

    @Test
    fun `a missing or different comment does not match`() {
        assertFalse(matches("invoice", unknown))
        assertFalse(matches("invoice", unknown, "Call back"))
    }

    @Test
    fun `names and numbers still match when the comment does not`() {
        assertTrue(matches("marta", marta, "Call back"))
        assertTrue(matches("684", unknown, "Call back"))
    }
}
