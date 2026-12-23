package ai.localstudio.litter

import ai.localstudio.litter.ui.LinkColor
import ai.localstudio.litter.ui.CodeTint
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

private val Bold = SpanStyle(fontWeight = FontWeight.SemiBold)
private val Italic = SpanStyle(fontStyle = FontStyle.Italic)
private val Struck = SpanStyle(textDecoration = TextDecoration.LineThrough)
private val Mono = SpanStyle(fontFamily = FontFamily.Monospace, background = CodeTint)
private val LinkLook = TextLinkStyles(SpanStyle(color = LinkColor, textDecoration = TextDecoration.Underline))
private val WebAddress = Regex("^https?://[^\\s<>\"`]+")

fun inline(text: String): AnnotatedString = buildAnnotatedString { Inline(text, this).read(0, text.length) }

private class Inline(private val text: String, private val out: AnnotatedString.Builder) {
    fun read(from: Int, to: Int) {
        var at = from
        while (at < to) {
            val after = when (text[at]) {
                '\\' -> escape(at, to)
                '`' -> code(at, to)
                '*' -> emphasis(at, to, '*')
                '_' -> emphasis(at, to, '_')
                '~' -> styled(at, to, "~~", Struck)
                '[' -> link(at, to)
                '!' -> if (text.startsWith("![", at)) link(at + 1, to) else null
                'h' -> address(at, to)
                '<' -> bracketed(at, to)
                else -> null
            }
            if (after == null) out.append(text[at])
            at = after ?: (at + 1)
        }
    }

    private fun escape(at: Int, to: Int): Int? {
        val next = text.getOrNull(at + 1)?.takeIf { at + 1 < to && !it.isLetterOrDigit() && !it.isWhitespace() }
        next?.let(out::append)
        return next?.let { at + 2 }
    }

    private fun code(at: Int, to: Int): Int? {
        var ticks = 0
        while (at + ticks < to && text[at + ticks] == '`') ticks++
        val mark = "`".repeat(ticks)
        val end = text.indexOf(mark, at + ticks).takeIf { it in 0..to - ticks } ?: return null
        val body = text.substring(at + ticks, end)
        out.withStyle(Mono) { append(if (body.isBlank()) body else body.trim()) }
        return end + ticks
    }

    private fun emphasis(at: Int, to: Int, mark: Char): Int? {
        if (mark == '_' && text.getOrNull(at - 1)?.isLetterOrDigit() == true) return null
        return if (text.getOrNull(at + 1) == mark) styled(at, to, "$mark$mark", Bold) else styled(at, to, "$mark", Italic)
    }

    private fun styled(at: Int, to: Int, mark: String, style: SpanStyle): Int? {
        val open = at + mark.length
        if (!text.startsWith(mark, at) || open >= to || text[open].isWhitespace()) return null
        var end = text.indexOf(mark, open + 1)
        while (end in 0..to - mark.length) {
            val after = text.getOrNull(end + mark.length)
            val single = mark.length > 1 || after != mark[0] && text[end - 1] != mark[0]
            val closes = !text[end - 1].isWhitespace() && (mark[0] != '_' || after?.isLetterOrDigit() != true)
            if (single && closes) {
                out.withStyle(style) { read(open, end) }
                return end + mark.length
            }
            end = text.indexOf(mark, end + 1)
        }
        return null
    }

    private fun link(at: Int, to: Int): Int? {
        val middle = text.indexOf("](", at).takeIf { it in 0..<to } ?: return null
        val end = text.indexOf(')', middle).takeIf { it in 0..<to } ?: return null
        if (text.indexOf('\n', at).let { it in 0..end }) return null
        val target = text.substring(middle + 2, end).substringBefore(' ')
        if (target.startsWith("http://") || target.startsWith("https://") || target.startsWith("mailto:")) {
            out.withLink(LinkAnnotation.Url(target, LinkLook)) { append(inline(text.substring(at + 1, middle)).text) }
        } else {
            read(at + 1, middle)
        }
        return end + 1
    }

    private fun address(at: Int, to: Int): Int? {
        if (!text.startsWith("http", at) || text.getOrNull(at - 1)?.isLetterOrDigit() == true) return null
        val found = WebAddress.find(text.substring(at, to))?.value ?: return null
        val url = found.trimEnd('.', ',', ';', ':', '!', '?', '\'', '*', '_').let {
            if (it.endsWith(")") && '(' !in it) it.dropLast(1) else it
        }
        out.withLink(LinkAnnotation.Url(url, LinkLook)) { append(url) }
        return at + url.length
    }

    private fun bracketed(at: Int, to: Int): Int? {
        val end = text.indexOf('>', at).takeIf { it in 0..<to } ?: return null
        return if (address(at + 1, end) == end) end + 1 else null
    }
}
