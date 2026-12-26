package com.ryosoftware.call_recordings_manager.domain.parser

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

sealed interface PatternValidationResult {
    data class Valid(val parser: FileNameParser) : PatternValidationResult
    data class Invalid(val error: PatternError) : PatternValidationResult
}

sealed interface PatternError {
    data object EmptyRegex : PatternError
    data class InvalidRegex(val detail: String) : PatternError
    data class MissingGroups(val groups: Set<String>) : PatternError
    data class InvalidDateFormat(val detail: String) : PatternError
    /** The date format is valid syntax but does not describe a complete date (day, month, year). */
    data object IncompleteDateFormat : PatternError
    data class InvalidTimeFormat(val detail: String) : PatternError
    /** The time format is valid syntax but does not describe a time of day (e.g. no hour). */
    data object IncompleteTimeFormat : PatternError
}

/**
 * Validates a [FileNamePatternConfig] and, when valid, builds the [FileNameParser] for it.
 * This is the only way to obtain a parser, so an invalid configuration can never be applied.
 */
object FileNamePatternValidator {

    // Day > 12 and hour > 12 so that formats missing or confusing fields fail the round trip.
    private val REFERENCE_DATE: LocalDate = LocalDate.of(2026, 12, 16)
    private val REFERENCE_TIME: LocalTime = LocalTime.of(13, 45, 0)

    /** `(?<name>` not preceded by an escaping backslash. Lookbehinds `(?<=`/`(?<!` don't match. */
    private val NAMED_GROUP = Regex("""(?<!\\)(?:\\\\)*\(\?<([a-zA-Z][a-zA-Z0-9]*)>""")

    fun validate(config: FileNamePatternConfig): PatternValidationResult {
        if (config.regex.isBlank()) return invalid(PatternError.EmptyRegex)

        val pattern = try {
            Pattern.compile(config.regex)
        } catch (e: PatternSyntaxException) {
            return invalid(PatternError.InvalidRegex(e.description ?: e.message.orEmpty()))
        }

        val missing = FileNamePatternConfig.REQUIRED_GROUPS - namedGroups(config.regex)
        if (missing.isNotEmpty()) return invalid(PatternError.MissingGroups(missing))

        val dateFormatter = when (val r = buildDateFormatter(config.dateFormat)) {
            is FormatterResult.Ok -> r.formatter
            is FormatterResult.Error -> return invalid(r.error)
        }
        val timeFormatter = when (val r = buildTimeFormatter(config.timeFormat)) {
            is FormatterResult.Ok -> r.formatter
            is FormatterResult.Error -> return invalid(r.error)
        }

        return PatternValidationResult.Valid(FileNameParser(pattern, dateFormatter, timeFormatter))
    }

    private fun namedGroups(regex: String): Set<String> =
        NAMED_GROUP.findAll(regex).map { it.groupValues[1] }.toSet()

    private fun buildDateFormatter(pattern: String): FormatterResult {
        val formatter = try {
            // STRICT rejects impossible dates (e.g. 30 Feb) instead of adjusting them. Defaulting
            // the era lets the common "yyyy" (year-of-era) work under STRICT resolution.
            DateTimeFormatterBuilder()
                .appendPattern(pattern)
                .parseDefaulting(ChronoField.ERA, 1)
                .toFormatter(Locale.ROOT)
                .withResolverStyle(ResolverStyle.STRICT)
        } catch (e: IllegalArgumentException) {
            return FormatterResult.Error(PatternError.InvalidDateFormat(e.message.orEmpty()))
        }
        val roundTrips = runCatchingDateTime {
            LocalDate.parse(formatter.format(REFERENCE_DATE), formatter) == REFERENCE_DATE
        }
        return if (roundTrips) {
            FormatterResult.Ok(formatter)
        } else {
            FormatterResult.Error(PatternError.IncompleteDateFormat)
        }
    }

    private fun buildTimeFormatter(pattern: String): FormatterResult {
        val formatter = try {
            DateTimeFormatter.ofPattern(pattern, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
        } catch (e: IllegalArgumentException) {
            return FormatterResult.Error(PatternError.InvalidTimeFormat(e.message.orEmpty()))
        }
        val roundTrips = runCatchingDateTime {
            LocalTime.parse(formatter.format(REFERENCE_TIME), formatter) == REFERENCE_TIME
        }
        return if (roundTrips) {
            FormatterResult.Ok(formatter)
        } else {
            FormatterResult.Error(PatternError.IncompleteTimeFormat)
        }
    }

    private inline fun runCatchingDateTime(block: () -> Boolean): Boolean =
        try {
            block()
        } catch (_: DateTimeException) {
            false
        }

    private fun invalid(error: PatternError) = PatternValidationResult.Invalid(error)

    private sealed interface FormatterResult {
        data class Ok(val formatter: DateTimeFormatter) : FormatterResult
        data class Error(val error: PatternError) : FormatterResult
    }
}
