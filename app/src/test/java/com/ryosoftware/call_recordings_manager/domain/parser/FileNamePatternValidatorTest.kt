package com.ryosoftware.call_recordings_manager.domain.parser

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamePatternValidatorTest {

    private val default = FileNamePatternConfig.DEFAULT

    private fun errorOf(config: FileNamePatternConfig): PatternError {
        val result = FileNamePatternValidator.validate(config)
        assertTrue("Expected invalid but was $result", result is PatternValidationResult.Invalid)
        return (result as PatternValidationResult.Invalid).error
    }

    @Test
    fun `default configuration is valid`() {
        assertTrue(FileNamePatternValidator.validate(default) is PatternValidationResult.Valid)
    }

    @Test
    fun `blank regex is rejected`() {
        assertEquals(PatternError.EmptyRegex, errorOf(default.copy(regex = "  ")))
    }

    @Test
    fun `regex that does not compile is rejected`() {
        assertTrue(errorOf(default.copy(regex = "^CallRecord_(?<date>\\d{8}")) is PatternError.InvalidRegex)
    }

    @Test
    fun `missing groups are reported`() {
        val error = errorOf(default.copy(regex = """^CallRecord_(?<date>\d{8})-(\d{6})_(.+)$"""))
        assertEquals(PatternError.MissingGroups(setOf("time", "phone")), error)
    }

    @Test
    fun `escaped parenthesis is not taken as a named group`() {
        // "\(?<time>" is an optional literal "(" followed by the text "<time>", not a group.
        val error = errorOf(default.copy(regex = """^(?<date>\d{8})\(?<time>x_(?<phone>.+)$"""))
        assertEquals(PatternError.MissingGroups(setOf("time")), error)
    }

    @Test
    fun `lookbehind is not taken as a named group`() {
        val regex = """^(?<date>\d{8})(?<=\d)-(?<time>\d{6})_(?<phone>.+)$"""
        assertTrue(FileNamePatternValidator.validate(default.copy(regex = regex)) is PatternValidationResult.Valid)
    }

    @Test
    fun `date format with invalid syntax is rejected`() {
        assertTrue(errorOf(default.copy(dateFormat = "yyyyMMdd'")) is PatternError.InvalidDateFormat)
    }

    @Test
    fun `date format without year is incomplete`() {
        assertEquals(PatternError.IncompleteDateFormat, errorOf(default.copy(dateFormat = "MMdd")))
    }

    @Test
    fun `time fields used as date format are rejected`() {
        assertEquals(PatternError.IncompleteDateFormat, errorOf(default.copy(dateFormat = "HHmmss")))
    }

    @Test
    fun `time format with invalid syntax is rejected`() {
        assertTrue(errorOf(default.copy(timeFormat = "HHmmssb")) is PatternError.InvalidTimeFormat)
    }

    @Test
    fun `time format without hour is incomplete`() {
        assertEquals(PatternError.IncompleteTimeFormat, errorOf(default.copy(timeFormat = "mmss")))
    }

    @Test
    fun `twelve-hour time format without am-pm marker is incomplete`() {
        assertEquals(PatternError.IncompleteTimeFormat, errorOf(default.copy(timeFormat = "hhmmss")))
    }

    @Test
    fun `alternative date and time formats are accepted`() {
        val config = FileNamePatternConfig(
            regex = """^(?<phone>\+?\d+)_(?<date>\d{4}-\d{2}-\d{2})_(?<time>\d{2}\.\d{2})$""",
            dateFormat = "uuuu-MM-dd",
            timeFormat = "HH.mm",
        )
        assertTrue(FileNamePatternValidator.validate(config) is PatternValidationResult.Valid)
    }
}
