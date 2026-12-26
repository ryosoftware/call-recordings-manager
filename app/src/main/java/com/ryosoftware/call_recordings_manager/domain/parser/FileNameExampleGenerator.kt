package com.ryosoftware.call_recordings_manager.domain.parser

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig.Companion.GROUP_DATE
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig.Companion.GROUP_PHONE
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig.Companion.GROUP_TIME
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Builds a file name that a [FileNamePatternConfig] accepts, to show the user what the pattern
 * means.
 *
 * Only a practical subset of the regular-expression syntax is understood. Whatever is generated is
 * checked with the real parser, so an example is never wrong: at worst there is none.
 */
object FileNameExampleGenerator {

    private const val EXTENSION = ".m4a"
    private const val EXAMPLE_PHONE = "684523524"
    private val EXAMPLE_DATE: LocalDate = LocalDate.of(2026, 12, 16)
    private val EXAMPLE_TIME: LocalTime = LocalTime.of(18, 16, 52)

    // Limits that keep hostile or absurd expressions from hanging or exhausting memory.
    private const val MAX_REGEX_LENGTH = 1_000
    private const val MAX_NAME_LENGTH = 200
    private const val MAX_DEPTH = 20
    private const val MAX_STEPS = 5_000
    private const val MAX_ATTEMPTS = 32

    /** Returns null if the configuration is invalid or no example could be built for it. */
    fun generate(config: FileNamePatternConfig): String? {
        val parser = (FileNamePatternValidator.validate(config) as? PatternValidationResult.Valid)?.parser
            ?: return null
        if (config.regex.length > MAX_REGEX_LENGTH) return null
        val root = RegexReader(config.regex).read() ?: return null

        val date: String
        val time: String
        val timeFormatter: DateTimeFormatter
        try {
            date = DateTimeFormatter.ofPattern(config.dateFormat, Locale.ROOT).format(EXAMPLE_DATE)
            timeFormatter = DateTimeFormatter.ofPattern(config.timeFormat, Locale.ROOT)
            time = timeFormatter.format(EXAMPLE_TIME)
        } catch (_: DateTimeException) {
            return null
        }

        fun accepted(name: String): Boolean {
            val parsed = (parser.parse(name) as? ParseResult.Success)?.value ?: return false
            // The time is compared as written, so that a format without seconds is accepted.
            return parsed.startDateTime.toLocalDate() == EXAMPLE_DATE &&
                timeFormatter.format(parsed.startDateTime.toLocalTime()) == time
        }

        // First with a natural phone number; if the pattern rejects it, with one built from the
        // phone group's own expression.
        for (phone in listOf(EXAMPLE_PHONE, null)) {
            val groups = buildMap {
                put(GROUP_DATE, date)
                put(GROUP_TIME, time)
                if (phone != null) put(GROUP_PHONE, phone)
            }
            // Each attempt takes a different combination of alternatives, the first ones first.
            var choices: List<Int>? = emptyList()
            var attempts = 0
            while (choices != null && attempts++ < MAX_ATTEMPTS) {
                val writer = Writer(groups, choices)
                val name = writer.write(root)?.plus(EXTENSION)
                if (name != null && name.length <= MAX_NAME_LENGTH && accepted(name)) return name
                choices = writer.nextChoices()
            }
        }
        return null
    }

    private sealed interface Node {
        /** A literal character or one of a set; [candidates] are tried in order. */
        data class Character(val candidates: (position: Int) -> Sequence<Char>, val matches: (Char) -> Boolean) : Node
        data class Concatenation(val nodes: List<Node>) : Node
        data class Alternation(val options: List<Node>) : Node
        data class Group(val name: String?, val body: Node) : Node
        data class Repeat(val node: Node, val min: Int, val max: Int?) : Node
        data object Anchor : Node
    }

    /** Recursive-descent reader; [read] returns null for anything outside the supported subset. */
    private class RegexReader(private val regex: String) {
        private var index = 0
        private var depth = 0

        private class Unsupported : Exception()

        fun read(): Node? = try {
            alternation().also { if (index < regex.length) throw Unsupported() }
        } catch (_: Unsupported) {
            null
        }

        private fun peek(): Char? = regex.getOrNull(index)

        private fun next(): Char = regex.getOrNull(index++) ?: throw Unsupported()

        private fun eat(char: Char): Boolean = (peek() == char).also { if (it) index++ }

        private fun alternation(): Node {
            val options = mutableListOf(sequence())
            while (eat('|')) options += sequence()
            return options.singleOrNull() ?: Node.Alternation(options)
        }

        private fun sequence(): Node {
            val nodes = mutableListOf<Node>()
            while (peek() != null && peek() != '|' && peek() != ')') nodes += quantified(atom())
            return Node.Concatenation(nodes)
        }

        private fun atom(): Node = when (val char = next()) {
            '(' -> group()
            '[' -> characterClass()
            '\\' -> escape()
            '.' -> set(LETTERS) { it != '\n' }
            '^', '$' -> Node.Anchor
            '?', '*', '+', '{' -> throw Unsupported()
            else -> literal(char)
        }

        private fun group(): Node {
            if (++depth > MAX_DEPTH) throw Unsupported()
            var name: String? = null
            if (eat('?')) {
                if (!eat(':')) {
                    // Only named groups; lookarounds ("(?<=", "(?<!") and flags are not.
                    if (!eat('<') || peek()?.isLetter() != true) throw Unsupported()
                    val end = regex.indexOf('>', index)
                    if (end < 0) throw Unsupported()
                    name = regex.substring(index, end)
                    index = end + 1
                }
            }
            val body = alternation()
            if (!eat(')')) throw Unsupported()
            depth--
            return Node.Group(name, body)
        }

        private fun escape(): Node {
            val char = next()
            return when {
                char == 'd' -> set(DIGITS, ::isDigit)
                char == 'D' -> set(LETTERS) { !isDigit(it) }
                char == 'w' -> set(LETTERS, ::isWord)
                char == 'W' -> set(SYMBOLS) { !isWord(it) }
                char == 's' -> set(SPACE, ::isSpace)
                char == 'S' -> set(LETTERS) { !isSpace(it) }
                char == 'b' -> Node.Anchor
                char.isLetterOrDigit() -> throw Unsupported()
                else -> literal(char)
            }
        }

        private fun characterClass(): Node {
            val negated = eat('^')
            val parts = mutableListOf<(Char) -> Boolean>()
            val explicit = StringBuilder()
            var first = true
            while (first || peek() != ']') {
                first = false
                val char = next()
                // Nested classes, intersections and a leading "]" are not supported.
                if (char == '[' || char == ']' || (char == '&' && peek() == '&')) throw Unsupported()
                val start = if (char == '\\') {
                    val escaped = next()
                    val predicate: ((Char) -> Boolean)? = when (escaped) {
                        'd' -> ::isDigit
                        'D' -> { c -> !isDigit(c) }
                        'w' -> ::isWord
                        'W' -> { c -> !isWord(c) }
                        's' -> ::isSpace
                        'S' -> { c -> !isSpace(c) }
                        else -> null
                    }
                    if (predicate != null) {
                        parts += predicate
                        continue
                    }
                    if (escaped.isLetterOrDigit()) throw Unsupported()
                    escaped
                } else {
                    char
                }
                if (peek() == '-' && regex.getOrNull(index + 1).let { it != null && it != ']' }) {
                    index++
                    val end = next()
                    if (end == '\\' || end == '[' || end < start) throw Unsupported()
                    parts += { it in start..end }
                    explicit.append(start)
                } else {
                    parts += { it == start }
                    explicit.append(start)
                }
            }
            index++ // "]"
            val own = explicit.toString()
            return Node.Character(
                candidates = { position ->
                    DIGITS(position) + LETTERS(position) + "_- ".asSequence() + own.asSequence() + PRINTABLE
                },
                matches = { c -> parts.any { it(c) } != negated },
            )
        }

        private fun literal(char: Char) = Node.Character({ sequenceOf(char) }) { true }

        private fun set(candidates: (Int) -> Sequence<Char>, matches: (Char) -> Boolean) =
            Node.Character(candidates, matches)

        private fun quantified(node: Node): Node {
            val bounds: Pair<Int, Int?> = when {
                eat('?') -> 0 to 1
                eat('*') -> 0 to null
                eat('+') -> 1 to null
                eat('{') -> braces()
                else -> return node
            }
            // Lazy and possessive suffixes do not change what the shortest match looks like.
            if (!eat('?')) eat('+')
            return Node.Repeat(node, bounds.first, bounds.second)
        }

        private fun braces(): Pair<Int, Int?> {
            val min = number() ?: throw Unsupported()
            val max = if (eat(',')) number() else min
            if (!eat('}')) throw Unsupported()
            return min to max
        }

        private fun number(): Int? {
            val start = index
            while (peek()?.let(::isDigit) == true) index++
            if (index == start) return null
            return regex.substring(start, index).toIntOrNull() ?: throw Unsupported()
        }
    }

    /** One attempt at writing a name, taking the alternatives given by [choices]. */
    private class Writer(private val groups: Map<String, String>, private val choices: List<Int>) {
        private val output = StringBuilder()
        private val taken = mutableListOf<Int>()
        private val optionCounts = mutableListOf<Int>()
        private var steps = 0

        fun write(root: Node): String? = if (append(root, 0)) output.toString() else null

        /** The combination of alternatives that follows the one used, or null if it was the last. */
        fun nextChoices(): List<Int>? {
            val last = taken.indices.lastOrNull { taken[it] + 1 < optionCounts[it] } ?: return null
            return taken.subList(0, last) + (taken[last] + 1)
        }

        /** [position] is the repetition number, so that "\d{4}" does not write the same digit. */
        private fun append(node: Node, position: Int): Boolean {
            if (++steps > MAX_STEPS || output.length > MAX_NAME_LENGTH) return false
            return when (node) {
                is Node.Character -> {
                    val char = node.candidates(position).firstOrNull(node.matches)
                    if (char != null) output.append(char)
                    char != null
                }
                is Node.Concatenation -> node.nodes.all { append(it, position) }
                is Node.Alternation -> {
                    val choice = choices.getOrElse(taken.size) { 0 }
                    taken += choice
                    optionCounts += node.options.size
                    append(node.options[choice], position)
                }
                is Node.Group -> {
                    val value = node.name?.let(groups::get)
                    if (value != null) {
                        output.append(value)
                        true
                    } else {
                        append(node.body, position)
                    }
                }
                is Node.Repeat -> {
                    // Optional parts are left out, unless a required group is inside.
                    val wanted = if (node.max != 0 && containsNamedGroup(node.node)) 1 else 0
                    val count = maxOf(node.min, wanted)
                    count <= MAX_NAME_LENGTH && (0 until count).all { append(node.node, position + it) }
                }
                Node.Anchor -> true
            }
        }

        // The depth of the tree is bounded by the reader.
        private fun containsNamedGroup(node: Node): Boolean = when (node) {
            is Node.Group -> node.name != null || containsNamedGroup(node.body)
            is Node.Concatenation -> node.nodes.any(::containsNamedGroup)
            is Node.Alternation -> node.options.any(::containsNamedGroup)
            is Node.Repeat -> containsNamedGroup(node.node)
            is Node.Character, Node.Anchor -> false
        }
    }

    private const val DIGIT_CYCLE = EXAMPLE_PHONE
    private const val LETTER_CYCLE = "abcdefgh"

    private val DIGITS: (Int) -> Sequence<Char> = { sequenceOf(DIGIT_CYCLE[it % DIGIT_CYCLE.length]) }
    private val LETTERS: (Int) -> Sequence<Char> = { sequenceOf(LETTER_CYCLE[it % LETTER_CYCLE.length]) }
    private val SPACE: (Int) -> Sequence<Char> = { sequenceOf(' ') }
    private val SYMBOLS: (Int) -> Sequence<Char> = { sequenceOf('-') }

    /** Last resort for classes; characters that file names cannot hold are left out. */
    private val PRINTABLE = (' '..'~').asSequence().filterNot { it in """/\:*?"<>|""" }

    // ASCII only, as java.util.regex understands \d, \w and \s by default.
    private fun isDigit(char: Char) = char in '0'..'9'
    private fun isWord(char: Char) = char in 'a'..'z' || char in 'A'..'Z' || isDigit(char) || char == '_'
    private fun isSpace(char: Char) = char in " \t\n\u000B\u000C\r"
}
