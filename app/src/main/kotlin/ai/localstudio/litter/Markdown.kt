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

        fun read(source: String): Markdown = get(source) ?: of(source, null).also(::keep)

        fun keep(markdown: Markdown) {
            kept.put(markdown.source, markdown)
        }
    }

    companion object {
        fun plain(source: String) = Markdown(source, listOf(Prose(0, AnnotatedString(source))))

        fun of(source: String, before: Markdown?): Markdown {
            val last = before?.pieces?.lastOrNull()
            return when {
                before?.source == source -> before
                before == null || last == null || !source.startsWith(before.source) -> Markdown(source, pieces(source, 0))
                else -> Markdown(source, before.pieces.dropLast(1) + pieces(source, last.start))
            }
        }
    }
}

private class Line(val start: Int, val text: String) {
    val body = text.trim()
}

private class Block(val piece: Piece?, val next: Int)

private const val TAB = 4
private val Fence = Regex("^(```+|~~~+)")
private val Heading = Regex("^#{1,6}\\s")
private val Ruler = Regex("^(\\*\\s*){3,}$|^(-\\s*){3,}$|^(_\\s*){3,}$")
private val Delimiter = Regex("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?$")
private val ListItem = Regex("^([-*+]|\\d{1,9}[.)])\\s+")
private val Task = Regex("^\\[([ xX])]\\s")
private val Bar = Regex("(?<!\\\\)\\|")

private fun pieces(text: String, from: Int): List<Piece> {
    val lines = lines(text, from)
    return generateSequence(block(lines, 0)) { block(lines, it.next) }.mapNotNull(Block::piece).toList()
}

private fun lines(text: String, from: Int): List<Line> =
    generateSequence(from) { start -> text.indexOf('\n', start).takeIf { it >= 0 }?.plus(1) }
        .takeWhile { it < text.length }
        .map { start -> Line(start, text.substring(start, text.indexOf('\n', start).takeIf { it >= 0 } ?: text.length).removeSuffix("\r")) }
        .toList()

private fun List<Line>.after(at: Int): List<Line> = subList(at + 1, size)

private fun block(lines: List<Line>, at: Int): Block? {
    val line = lines.getOrNull(at) ?: return null
    return when {
        line.body.isEmpty() -> Block(null, at + 1)
        Fence.containsMatchIn(line.body) -> code(lines, at)
        Heading.containsMatchIn(line.body) -> Block(heading(line), at + 1)
        Ruler.matches(line.body) -> Block(Rule(line.start), at + 1)
        isTable(line, lines.getOrNull(at + 1)) -> table(lines, at)
        line.body.startsWith(">") -> quote(lines, at)
        else -> prose(lines, at)
    }
}

private fun code(lines: List<Line>, at: Int): Block {
    val opening = lines[at]
    val fence = opening.body.takeWhile { it == opening.body.first() }
    val indent = indent(opening)
    val inside = lines.after(at).takeWhile { line -> !line.body.startsWith(fence) || line.body.any { it != fence.first() } }
    val text = inside.joinToString("\n") { it.text.drop(minOf(indent, it.text.length - it.text.trimStart().length)) }
    val language = opening.body.drop(fence.length).trim().substringBefore(' ')
    return Block(Code(opening.start, language, text), at + inside.size + 2)
}

private fun heading(line: Line): Piece {
    val level = line.body.takeWhile { it == '#' }.length
    return Prose(line.start, inline(line.body.drop(level).trim().trimEnd('#').trimEnd()), heading = level)
}

private fun isTable(header: Line, under: Line?): Boolean =
    under != null && '|' in header.body && '|' in under.body && Delimiter.matches(under.body)

private fun table(lines: List<Line>, at: Int): Block {
    val under = lines.after(at + 1).takeWhile { '|' in it.text }
    val rows = (listOf(lines[at]) + under).map(::cells)
    val filled = rows.map { row -> List(rows.first().size) { inline(row.getOrElse(it) { "" }) } }
    return Block(Table(lines[at].start, filled), at + under.size + 2)
}

private fun cells(line: Line): List<String> =
    line.body.removePrefix("|").removeSuffix("|").split(Bar).map { it.trim().replace("\\|", "|") }

private fun quote(lines: List<Line>, at: Int): Block {
    val quoted = listOf(lines[at]) + lines.after(at).takeWhile { it.body.startsWith(">") }
    val text = quoted.joinToString("\n") { it.body.removePrefix(">").trim() }
    return Block(Prose(lines[at].start, inline(text), quote = true), at + quoted.size)
}

private fun prose(lines: List<Line>, at: Int): Block {
    val first = lines[at]
    val item = ListItem.find(first.body)
    val more = lines.after(at).takeWhile { !startsBlock(it.body) }
    val text = joined(listOf(first.body.substring(item?.value.orEmpty().length)) + more.map { it.text.trimStart() })
    val task = if (item == null) null else Task.find(text)
    val marker = when {
        item == null -> null
        task != null -> if (task.groupValues[1] == " ") "☐" else "☑"
        item.value.first().isDigit() -> item.groupValues[1]
        else -> "•"
    }
    val shown = inline(text.substring(task?.value.orEmpty().length))
    return Block(Prose(first.start, shown, indent = indent(first) / 2, marker = marker), at + more.size + 1)
}

private fun joined(lines: List<String>): String =
    lines.dropLast(1).joinToString("") { unbroken(it) + if (it.endsWith("  ") || it.endsWith("\\")) '\n' else ' ' } +
        unbroken(lines.last())

private fun unbroken(line: String) = line.trimEnd().removeSuffix("\\")

private fun startsBlock(body: String) = body.isEmpty() || body.startsWith(">") ||
    listOf(Fence, Heading, ListItem).any { it.containsMatchIn(body) } || Ruler.matches(body)

private fun indent(line: Line): Int = line.text.takeWhile(Char::isWhitespace).sumOf { char: Char -> if (char == '\t') TAB else 1 }
