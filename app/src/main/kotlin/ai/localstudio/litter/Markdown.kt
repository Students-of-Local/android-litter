package ai.localstudio.litter

import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString

@Immutable
sealed interface Piece {
    val start: Int
}

data class Prose(
    override val start: Int,
    val text: AnnotatedString,
    val heading: Int = 0,
    val indent: Int = 0,
    val marker: String? = null,
    val quote: Boolean = false,
) : Piece

data class Code(override val start: Int, val language: String, val text: String) : Piece

data class Table(override val start: Int, val rows: List<List<AnnotatedString>>) : Piece

data class Rule(override val start: Int) : Piece

@Immutable
class Markdown(val source: String, val pieces: List<Piece>) {
    object Cache {
        private val kept = object : LruCache<String, Markdown>(2_000_000) {
            override fun sizeOf(key: String, value: Markdown) = key.length + 1
        }

        fun get(source: String): Markdown? = kept.get(source)

        fun keep(markdown: Markdown) {
            kept.put(markdown.source, markdown)
        }
    }

    companion object {
        fun plain(source: String) = Markdown(source, listOf(Prose(0, AnnotatedString(source))))

        fun of(source: String, before: Markdown?): Markdown {
            if (before?.source == source) return before
            val last = before?.pieces?.lastOrNull()
            if (before == null || last == null || !source.startsWith(before.source)) {
                return Markdown(source, MarkdownReader(source, 0).read())
            }
            return Markdown(source, before.pieces.dropLast(1) + MarkdownReader(source, last.start).read())
        }
    }
}

private class MarkdownReader(private val text: String, private var at: Int) {
    private val pieces = ArrayList<Piece>()

    fun read(): List<Piece> {
        while (at < text.length) {
            val start = at
            val line = next()
            val body = line.trim()
            val indent = line.takeWhile(Char::isWhitespace).sumOf { char: Char -> if (char == '\t') TAB else 1 }
            when {
                body.isEmpty() -> Unit
                FENCE.containsMatchIn(body) -> code(start, body, indent)
                HEADING.containsMatchIn(body) -> heading(start, body)
                RULE.matches(body) -> pieces.add(Rule(start))
                isTable(body) -> table(start, body)
                body.startsWith(">") -> quote(start, body)
                else -> prose(start, body, indent)
            }
        }
        return pieces
    }

    private fun peek(): String? {
        if (at >= text.length) return null
        val end = text.indexOf('\n', at)
        return text.substring(at, if (end < 0) text.length else end)
    }

    private fun next(): String {
        val line = peek().orEmpty()
        at = minOf(at + line.length + 1, text.length)
        return line.removeSuffix("\r")
    }

    private fun code(start: Int, opening: String, indent: Int) {
        val fence = opening.takeWhile { it == opening.first() }
        val lines = ArrayList<String>()
        while (at < text.length) {
            val line = next()
            val body = line.trim()
            if (body.startsWith(fence) && body.all { it == fence.first() }) break
            lines.add(line.drop(minOf(indent, line.length - line.trimStart().length)))
        }
        pieces.add(Code(start, opening.drop(fence.length).trim().substringBefore(' '), lines.joinToString("\n")))
    }

    private fun heading(start: Int, body: String) {
        val level = body.takeWhile { it == '#' }.length
        pieces.add(Prose(start, inline(body.drop(level).trim().trimEnd('#').trimEnd()), heading = level))
    }

    private fun isTable(body: String): Boolean {
        val under = peek()?.trim() ?: return false
        return '|' in body && '|' in under && DELIMITER.matches(under)
    }

    private fun table(start: Int, header: String) {
        next()
        val rows = arrayListOf(cells(header))
        while (peek()?.contains('|') == true) rows.add(cells(next().trim()))
        val width = rows.first().size
        pieces.add(Table(start, rows.map { row -> List(width) { inline(row.getOrElse(it) { "" }) } }))
    }

    private fun cells(line: String): List<String> =
        line.removePrefix("|").removeSuffix("|").split(BAR).map { it.trim().replace("\\|", "|") }

    private fun quote(start: Int, first: String) {
        val lines = arrayListOf(first)
        while (peek()?.trimStart()?.startsWith(">") == true) lines.add(next().trim())
        val body = lines.joinToString("\n") { it.removePrefix(">").trim() }
        pieces.add(Prose(start, inline(body), quote = true))
    }

    private fun prose(start: Int, first: String, indent: Int) {
        val item = ITEM.find(first)
        val lines = arrayListOf(if (item == null) first else first.substring(item.range.last + 1))
        while (true) {
            val line = peek() ?: break
            if (startsBlock(line.trim())) break
            lines.add(next().trimStart())
        }
        var body = StringBuilder()
        lines.forEachIndexed { index, line ->
            if (index > 0) body.append(if (lines[index - 1].endsWith("  ") || lines[index - 1].endsWith("\\")) '\n' else ' ')
            body.append(line.trimEnd().removeSuffix("\\"))
        }
        var marker = item?.groupValues?.get(1)?.let { if (it.first().isDigit()) it else "•" }
        TASK.find(body)?.takeIf { item != null }?.let { task ->
            marker = if (task.groupValues[1] == " ") "☐" else "☑"
            body = StringBuilder(body.substring(task.range.last + 1))
        }
        pieces.add(Prose(start, inline(body.toString()), indent = indent / 2, marker = marker))
    }

    private fun startsBlock(body: String) = body.isEmpty() || body.startsWith(">") || FENCE.containsMatchIn(body) ||
        HEADING.containsMatchIn(body) || ITEM.containsMatchIn(body) || RULE.matches(body)

    private companion object {
        const val TAB = 4
        val FENCE = Regex("^(```+|~~~+)")
        val HEADING = Regex("^#{1,6}\\s")
        val RULE = Regex("^(\\*\\s*){3,}$|^(-\\s*){3,}$|^(_\\s*){3,}$")
        val DELIMITER = Regex("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?$")
        val ITEM = Regex("^([-*+]|\\d{1,9}[.)])\\s+")
        val TASK = Regex("^\\[([ xX])]\\s")
        val BAR = Regex("(?<!\\\\)\\|")
    }
}
