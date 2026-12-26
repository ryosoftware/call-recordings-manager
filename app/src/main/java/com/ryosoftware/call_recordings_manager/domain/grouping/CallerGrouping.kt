package com.ryosoftware.call_recordings_manager.domain.grouping

import com.ryosoftware.call_recordings_manager.domain.matching.PhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.Recording

/**
 * Recordings of one caller: a contact, or a line that belongs to no contact.
 *
 * @property contact the caller's contact, or null if the number belongs to none (or contacts
 *   cannot be read).
 * @property numbers distinct numbers as written in the file names, most recently used first.
 * @property recordings newest first; never empty.
 */
data class CallerGroup(
    val contact: ContactInfo?,
    val numbers: List<String>,
    val recordings: List<Recording>,
) {
    val count: Int get() = recordings.size
    val number: String get() = numbers.first()
    val latest: Recording get() = recordings.first()

    /** [numbers] to be shown: the ways of writing one same number are listed only once. */
    val displayNumbers: List<String> get() = numbers.distinctBy(::comparisonBucket)
}

// The id only settles files that tie on everything else, so the input order never shows.
private val newestFirst: Comparator<Recording> =
    compareByDescending<Recording> { it.startDateTime }.thenBy { it.fileName }.thenBy { it.id }

/**
 * Groups recordings by who was on the other end. Recordings of the same contact go together,
 * whatever the number. A number without contact joins the contact owning an equivalent number
 * (a lookup may miss a format, or still be loading); otherwise it is grouped with its equivalent
 * numbers. Numbers without digits are grouped by identical text. Groups come ordered by their
 * latest recording, newest first.
 */
fun groupRecordingsByCaller(recordings: List<Recording>, matcher: PhoneNumberMatcher): List<CallerGroup> {
    val sorted = recordings.sortedWith(newestFirst)
    val keyByNumber = resolveCallers(sorted, matcher)
    return sorted
        .groupBy { recording -> recording.contact?.callerKey() ?: keyByNumber.getValue(recording.phoneNumber) }
        .values
        // Grouping a sorted list keeps both the groups and their contents in order.
        .map { callerRecordings ->
            CallerGroup(
                contact = callerRecordings.firstNotNullOfOrNull { it.contact },
                numbers = callerRecordings.map { it.phoneNumber }.distinct(),
                recordings = callerRecordings,
            )
        }
}

private sealed interface CallerKey

private data class LookupKey(val value: String) : CallerKey

private data class NameKey(val value: String) : CallerKey

private data class LineKey(val number: String) : CallerKey

private fun ContactInfo.callerKey(): CallerKey = lookupKey?.let(::LookupKey) ?: NameKey(displayName)

/**
 * Caller of each distinct number, for the recordings that carry no contact of their own.
 *
 * Works on distinct numbers and only compares those ending alike, because this runs on every
 * update of lists of thousands of recordings and the matcher is slow.
 */
private fun resolveCallers(sorted: List<Recording>, matcher: PhoneNumberMatcher): Map<String, CallerKey> {
    val contacts = mutableMapOf<String, CallerKey>()
    for (recording in sorted) {
        val contact = recording.contact ?: continue
        contacts.getOrPut(recording.phoneNumber) { contact.callerKey() }
    }

    val callers = mutableMapOf<String, CallerKey>()
    sorted.map { it.phoneNumber }
        .distinct()
        .sorted()
        .groupBy(::comparisonBucket)
        .values
        .forEach { bucket ->
            val (known, unknown) = bucket.partition { it in contacts }
            known.forEach { callers[it] = contacts.getValue(it) }
            for (line in clusterEquivalent(unknown, matcher)) {
                val contact = line.firstNotNullOfOrNull { number ->
                    known.firstOrNull { sameLine(number, it, matcher) }?.let(contacts::getValue)
                }
                val key = contact ?: LineKey(line.first())
                line.forEach { callers[it] = key }
            }
        }
    return callers
}

/**
 * Equivalent numbers always end alike, whatever prefix or separators they are written with, so
 * numbers with different last digits need no comparison. Text without digits only equals itself.
 */
private fun comparisonBucket(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.isEmpty()) "text:${number.trim()}" else digits.takeLast(COMPARED_DIGITS)
}

/** Only for numbers of the same bucket. */
private fun sameLine(first: String, second: String, matcher: PhoneNumberMatcher): Boolean =
    first.trim() == second.trim() ||
        // Text without digits shares a bucket only when identical, so it never gets this far.
        matcher.matches(first, second)

private fun clusterEquivalent(numbers: List<String>, matcher: PhoneNumberMatcher): List<List<String>> {
    val clusters = mutableListOf<MutableList<String>>()
    for (number in numbers) {
        val matching = clusters.filter { cluster -> cluster.any { sameLine(it, number, matcher) } }
        if (matching.isEmpty()) {
            clusters += mutableListOf(number)
        } else {
            // A number may link two clusters that did not match each other directly.
            val target = matching.first()
            matching.drop(1).forEach {
                target += it
                clusters.remove(it)
            }
            target += number
        }
    }
    return clusters
}

private const val COMPARED_DIGITS = 7
