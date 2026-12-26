package com.ryosoftware.call_recordings_manager.domain.parser

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameExampleGeneratorTest {

    private val default = FileNamePatternConfig.DEFAULT
    private val groups = """(?<date>\d{8})_(?<time>\d{6})_(?<phone>\d+)"""

    /** The example for [regex], checked against the real parser when there is one. */
    private fun example(
        regex: String,
        dateFormat: String = "yyyyMMdd",
        timeFormat: String = "HHmmss",
    ): String? {
        val config = FileNamePatternConfig(regex, dateFormat, timeFormat)
        val name = FileNameExampleGenerator.generate(config) ?: return null
        val validation = FileNamePatternValidator.validate(config) as PatternValidationResult.Valid
        assertTrue(validation.parser.parse(name) is ParseResult.Success)
        return name
    }

    @Test
    fun `default pattern`() {
        assertEquals("CallRecord_20261216-181652_684523524.m4a", FileNameExampleGenerator.generate(default))
    }

    @Test
    fun `hand-written patterns of the README`() {
        assertEquals(
            "684523524_16-12-2026_18.16.52.m4a",
            example(
                """^(?<phone>[+\d]+)_(?<date>\d{2}-\d{2}-\d{4})_(?<time>\d{2}\.\d{2}\.\d{2})$""",
                "dd-MM-yyyy",
                "HH.mm.ss",
            ),
        )
        assertEquals(
            "REC 20261216181652 from 684523524.m4a",
            example("""REC (?<date>\d{8})(?<time>\d{6}) from (?<phone>\d+)"""),
        )
        assertEquals(
            "20261216181652 from 684523524.m4a",
            example("""(?<date>\d{8})(?<time>\d{6}) from (?<phone>\d+)"""),
        )
    }

    @Test
    fun `common formats with the expression that matches them`() {
        assertEquals(
            "2026-12-16_18-16_684523524.m4a",
            example("""(?<date>\d{4}-\d{2}-\d{2})_(?<time>\d{2}-\d{2})_(?<phone>\d+)""", "yyyy-MM-dd", "HH-mm"),
        )
    }

    @Test
    fun `escaped symbols and optional parts`() {
        assertEquals("[x].(20261216_181652_684523524).m4a", example("""^\[x\]\.\($groups\)$"""))
        assertEquals("20261216_181652_684523524.m4a", example("""^(?:call-)?x*$groups(?:\.bak)??$"""))
    }

    @Test
    fun `alternation takes the first alternative that works`() {
        assertEquals("in_20261216_181652_684523524.m4a", example("""^(?:in|out)_$groups$"""))
        assertEquals("b_20261216_181652_684523524.m4a", example("""^(?:a{1000}|b)_$groups$"""))
        assertEquals("20261216_181652_684523524.m4a", example("""(?:$|^)$groups"""))
    }

    @Test
    fun `classes, predefined sets and quantifiers`() {
        assertEquals(
            "6845_a_20261216_181652_684523524.m4a",
            example("""^\d{4,6}\s?[_]\w+?_$groups$"""),
        )
        assertNotNull(example("""^[A-C]{2}[^a-z0-9]\D\W\S.{2,}?\b $groups$"""))
    }

    @Test
    fun `phone with its own expression`() {
        assertEquals(
            "20261216_181652_+34684523524.m4a",
            example("""^(?<date>\d{8})_(?<time>\d{6})_(?<phone>\+34\d{9})$"""),
        )
    }

    @Test
    fun `unanchored pattern`() {
        assertEquals("20261216_181652_684523524.m4a", example(groups))
    }

    @Test
    fun `digits that do not fit the format give no example`() {
        assertNull(example(default.regex, dateFormat = "yyyy-MM-dd"))
        assertNull(example("""^(?<date>\d{6})_(?<time>\d{6})_(?<phone>.+)$"""))
        assertNull(FileNameExampleGenerator.generate(default.copy(regex = "(")))
    }

    @Test
    fun `unsupported constructs give no example`() {
        listOf(
            """(?=x)$groups""",
            """(?<=x)$groups""",
            """(?i)$groups""",
            """(x)\1$groups""",
            """\p{L}$groups""",
            """[a-z&&[^b]]$groups""",
            """\Qx\E$groups""",
        ).forEach { assertNull(it, example(it)) }
    }

    @Test
    fun `huge repetitions and deep nesting give no example`() {
        assertNull(example("""x{1000000}$groups"""))
        assertNull(example("""(?:(?:(?:(?:){1000}){1000}){1000}){1000}$groups"""))
        assertNull(example("(?:".repeat(100) + ")".repeat(100) + groups))
        assertNull(example("x".repeat(250) + groups))
    }
}
