package com.ryosoftware.call_recordings_manager.domain.parser

import java.time.LocalDateTime

/** Data extracted from a file name. Only produced when every required value could be read. */
data class ParsedFileName(
    val startDateTime: LocalDateTime,
    val phoneNumber: String,
)

sealed interface ParseResult {
    data class Success(val value: ParsedFileName) : ParseResult
    data class Failure(val reason: ParseFailure) : ParseResult
}

enum class ParseFailure {
    /** The name does not match the configured regular expression. */
    NO_MATCH,
    MISSING_DATE,
    MISSING_TIME,
    MISSING_PHONE,
    /** The date text does not form a valid date with the configured format. */
    INVALID_DATE,
    /** The time text does not form a valid time with the configured format. */
    INVALID_TIME,
}
