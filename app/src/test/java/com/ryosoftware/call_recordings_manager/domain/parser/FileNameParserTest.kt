package com.ryosoftware.call_recordings_manager.domain.parser

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class FileNameParserTest {

    private fun parserFor(config: FileNamePatternConfig = FileNamePatternConfig.DEFAULT): FileNameParser =
        (FileNamePatternValidator.validate(config) as PatternValidationResult.Valid).parser

    private val parser = parserFor()

    private fun success(date: LocalDateTime, phone: String) =
        ParseResult.Success(ParsedFileName(date, phone))

    private fun failure(reason: ParseFailure) = ParseResult.Failure(reason)

    @Test
    fun `parses the current recorder format`() {
        assertEquals(
            success(LocalDateTime.of(2026, 12, 16, 18, 16, 52), "684523524"),
            parser.parse("CallRecord_20261216-181652_684523524"),
        )
    }

    @Test
    fun `extension is ignored`() {
        assertEquals(
            success(LocalDateTime.of(2026, 12, 16, 18, 16, 52), "684523524"),
            parser.parse("CallRecord_20261216-181652_684523524.m4a"),
        )
    }

    @Test
    fun `phone number is extracted as written, including international prefix`() {
        val result = parser.parse("CallRecord_20261216-181652_+34684523524.amr")
        assertEquals("+34684523524", (result as ParseResult.Success).value.phoneNumber)
    }

    @Test
    fun `name that does not match is a failure`() {
        assertEquals(failure(ParseFailure.NO_MATCH), parser.parse("voice_note_001.m4a"))
        assertEquals(failure(ParseFailure.NO_MATCH), parser.parse("CallRecord_2026121-181652_684523524"))
        assertEquals(failure(ParseFailure.NO_MATCH), parser.parse(""))
    }

    @Test
    fun `group accepted by the validator but absent from the pattern is a missing value`() {
        // "(?<date>" inside a character class is literal text, not a group.
        val config = FileNamePatternConfig.DEFAULT.copy(regex = """^(?<time>\d{6})_(?<phone>\d+)[(?<date>]*$""")

        assertEquals(failure(ParseFailure.MISSING_DATE), parserFor(config).parse("181652_684523524.m4a"))
    }

    @Test
    fun `impossible date is not adjusted but rejected`() {
        assertEquals(failure(ParseFailure.INVALID_DATE), parser.parse("CallRecord_20261332-181652_684523524"))
        assertEquals(failure(ParseFailure.INVALID_DATE), parser.parse("CallRecord_20260230-181652_684523524"))
    }

    @Test
    fun `leap day is accepted only in leap years`() {
        assertEquals(
            success(LocalDateTime.of(2028, 2, 29, 10, 0, 0), "1"),
            parser.parse("CallRecord_20280229-100000_1"),
        )
        assertEquals(failure(ParseFailure.INVALID_DATE), parser.parse("CallRecord_20270229-100000_1"))
    }

    @Test
    fun `impossible time is rejected`() {
        assertEquals(failure(ParseFailure.INVALID_TIME), parser.parse("CallRecord_20261216-246000_684523524"))
    }

    @Test
    fun `missing optional group value is reported, not invented`() {
        val parser = parserFor(
            FileNamePatternConfig.DEFAULT.copy(
                regex = """^CallRecord_(?<date>\d{8})-(?<time>\d{6})(?:_(?<phone>.+))?$""",
            ),
        )
        assertEquals(failure(ParseFailure.MISSING_PHONE), parser.parse("CallRecord_20261216-181652"))
    }

    @Test
    fun `blank phone is reported as missing`() {
        val parser = parserFor(
            FileNamePatternConfig.DEFAULT.copy(regex = """^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.*)$"""),
        )
        assertEquals(failure(ParseFailure.MISSING_PHONE), parser.parse("CallRecord_20261216-181652_"))
    }

    @Test
    fun `custom pattern with different order and formats`() {
        val parser = parserFor(
            FileNamePatternConfig(
                regex = """^(?<phone>\+?\d+)_(?<date>\d{2}-\d{2}-\d{4})_(?<time>\d{2}\.\d{2})$""",
                dateFormat = "dd-MM-yyyy",
                timeFormat = "HH.mm",
            ),
        )
        assertEquals(
            success(LocalDateTime.of(2026, 12, 16, 9, 5, 0), "+34684523524"),
            parser.parse("+34684523524_16-12-2026_09.05.mp3"),
        )
    }

    @Test
    fun `regex without anchors matches part of the name`() {
        val parser = parserFor(
            FileNamePatternConfig.DEFAULT.copy(regex = """(?<date>\d{8})-(?<time>\d{6})_(?<phone>\d+)"""),
        )
        assertEquals(
            success(LocalDateTime.of(2026, 12, 16, 18, 16, 52), "684523524"),
            parser.parse("rec-20261216-181652_684523524-final"),
        )
    }

    @Test
    fun `extension removal keeps names without extension and dot files`() {
        assertEquals("CallRecord_1", "CallRecord_1".withoutExtension())
        assertEquals("CallRecord_1", "CallRecord_1.m4a".withoutExtension())
        assertEquals("a.b", "a.b.ogg".withoutExtension())
        assertEquals(".hidden", ".hidden".withoutExtension())
        assertEquals("name.", "name.".withoutExtension())
    }
}
