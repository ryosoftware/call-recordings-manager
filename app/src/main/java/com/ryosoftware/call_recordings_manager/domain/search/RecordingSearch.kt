package com.ryosoftware.call_recordings_manager.domain.search

import com.ryosoftware.call_recordings_manager.domain.model.Recording
import java.text.Normalizer
import java.util.Locale

/**
 * Search of recordings by contact name, phone number or comment. Pure JVM.
 *
 * - A blank query matches every recording.
 * - Name: the query is looked for anywhere in the contact name, ignoring case, accents and
 *   repeated spaces ("marta sol" finds "Marta Soler Rovira").
 * - Number: when the query has only digits and separators (spaces, `+`, `-`, `.`, `/`,
 *   parentheses), its digits are looked for anywhere in the digits of the number: "684 52" finds
 *   684523524. The country prefix gets no special treatment: "+34 684" finds +34684523524 but not
 *   684523524.
 * - Comment: like the name, the query is looked for anywhere in it, ignoring case, accents and
 *   repeated spaces or line breaks. A query of only digits is looked for as text too.
 */
class RecordingSearch(query: String) {

    private val text = normalize(query)

    private val digits: String? = query.filter(Char::isDigit)
        .takeIf { it.isNotEmpty() && query.all { c -> c.isDigit() || c.isWhitespace() || c in NUMBER_SEPARATORS } }

    /** False for a blank query, which shows everything. */
    val isActive: Boolean get() = text.isNotEmpty()

    fun matches(recording: Recording, comment: String? = null): Boolean {
        if (!isActive) return true
        val name = recording.contact?.displayName
        if (name != null && normalize(name).contains(text)) return true
        if (comment != null && normalize(comment).contains(text)) return true
        return digits != null && recording.phoneNumber.filter(Char::isDigit).contains(digits)
    }

    private companion object {
        const val NUMBER_SEPARATORS = "+-./()"
        val MARKS = Regex("\\p{M}+")
        val SPACES = Regex("\\s+")

        fun normalize(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFD)
                .replace(MARKS, "")
                .lowercase(Locale.ROOT)
                .trim()
                .replace(SPACES, " ")
    }
}
