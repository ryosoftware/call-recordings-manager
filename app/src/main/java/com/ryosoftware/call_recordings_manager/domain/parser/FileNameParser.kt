package com.ryosoftware.call_recordings_manager.domain.parser

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig.Companion.GROUP_DATE
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig.Companion.GROUP_PHONE
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig.Companion.GROUP_TIME
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Interprets file names with an already validated pattern.
 *
 * Instances are only created by [FileNamePatternValidator], so the regex is known to compile and
 * to contain the required groups, and the formatters are known to describe a full date / time.
 *
 * Never throws and never invents data: any missing or invalid value yields [ParseResult.Failure].
 */
class FileNameParser internal constructor(
    private val pattern: Pattern,
    private val dateFormatter: DateTimeFormatter,
    private val timeFormatter: DateTimeFormatter,
) {

    /**
     * Parses [fileName]. The extension (text after the last dot) is removed before matching.
     * The regex is applied with `find`, so anchors (`^`, `$`) are honoured as written by the user.
     */
    fun parse(fileName: String): ParseResult {
        // java.util.regex is used directly: Matcher.group(String) is available from API 26, while
        // Kotlin's named-group accessor depends on platform-specific implementations.
        val match = pattern.matcher(fileName.withoutExtension())
        if (!match.find()) return ParseResult.Failure(ParseFailure.NO_MATCH)

        val dateText = match.groupValue(GROUP_DATE)
            ?: return ParseResult.Failure(ParseFailure.MISSING_DATE)
        val timeText = match.groupValue(GROUP_TIME)
            ?: return ParseResult.Failure(ParseFailure.MISSING_TIME)
        val phone = match.groupValue(GROUP_PHONE)
            ?: return ParseResult.Failure(ParseFailure.MISSING_PHONE)

        val date = parseOrNull { LocalDate.parse(dateText, dateFormatter) }
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val time = parseOrNull { LocalTime.parse(timeText, timeFormatter) }
            ?: return ParseResult.Failure(ParseFailure.INVALID_TIME)

        return ParseResult.Success(ParsedFileName(LocalDateTime.of(date, time), phone))
    }

    private fun Matcher.groupValue(name: String): String? {
        // The validator looks for group names textually, so one written e.g. inside a character
        // class is accepted although the compiled pattern has no such group.
        val value = try {
            group(name)
        } catch (_: IllegalArgumentException) {
            null
        }
        return value?.trim()?.takeIf { it.isNotEmpty() }
    }

    private inline fun <T> parseOrNull(block: () -> T): T? =
        try {
            block()
        } catch (_: DateTimeException) {
            null
        }
}

/** Removes the extension (".m4a", ".amr"...), if any. Hidden-file style names (".foo") are kept. */
internal fun String.withoutExtension(): String {
    val dot = lastIndexOf('.')
    return if (dot > 0 && dot < length - 1) substring(0, dot) else this
}
