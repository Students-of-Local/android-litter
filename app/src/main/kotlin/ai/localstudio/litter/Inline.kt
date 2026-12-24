package ai.localstudio.litter

import ai.localstudio.litter.ui.CodeTint
import ai.localstudio.litter.ui.LinkColor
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
private const val Marks = "\\`*_~[!<"

private class Span(val text: AnnotatedString, val end: Int)

fun inline(text: String): AnnotatedString = spans(text, 0, text.length)

private fun spans(text: String, from: Int, to: Int): AnnotatedString = buildAnnotatedString {
    generateSequence(span(text, from, to)) { span(text, it.end, to) }.forEach { append(it.text) }
}

private fun span(text: String, at: Int, to: Int): Span? = when {
    at >= to -> null
    else -> marked(text, at, to) ?: plain(text, at, to)
}

private fun marked(text: String, at: Int, to: Int): Span? = when (text[at]) {
    '\\' -> escape(text, at, to)
    '`' -> code(text, at, to)
    '*', '_' -> emphasis(text, at, to)
    '~' -> styled(text, at, to, "~~", Struck)
    '[' -> link(text, at, to)
    '!' -> if (text.startsWith("![", at)) link(text, at + 1, to) else null
    'h' -> address(text, at, to)
    '<' -> bracketed(text, at, to)
    else -> null
}

private fun plain(text: String, at: Int, to: Int): Span {
    val end = (at + 1..<to).firstOrNull { startsMark(text, it) } ?: to
    return Span(AnnotatedString(text.substring(at, end)), end)
}

private fun startsMark(text: String, at: Int): Boolean =
    if (text[at] == 'h') text.startsWith("http", at) else text[at] in Marks

private fun escape(text: String, at: Int, to: Int): Span? = text.getOrNull(at + 1)
    ?.takeIf { at + 1 < to && !it.isLetterOrDigit() && !it.isWhitespace() }
    ?.let { Span(AnnotatedString(it.toString()), at + 2) }

private fun code(text: String, at: Int, to: Int): Span? {
    val mark = text.substring(at, to).takeWhile { it == '`' }
    val open = at + mark.length
    val end = text.indexOf(mark, open).takeIf { it in 0..to - mark.length } ?: return null
    val body = text.substring(open, end)
    return Span(AnnotatedString(if (body.isBlank()) body else body.trim(), Mono), end + mark.length)
}

private fun emphasis(text: String, at: Int, to: Int): Span? {
    val mark = text[at]
    return when {
        mark == '_' && text.getOrNull(at - 1)?.isLetterOrDigit() == true -> null
        text.getOrNull(at + 1) == mark -> styled(text, at, to, "$mark$mark", Bold)
        else -> styled(text, at, to, "$mark", Italic)
    }
}

private fun styled(text: String, at: Int, to: Int, mark: String, style: SpanStyle): Span? {
    val open = at + mark.length
    if (!text.startsWith(mark, at) || open >= to || text[open].isWhitespace()) return null
    val end = generateSequence(text.indexOf(mark, open + 1)) { text.indexOf(mark, it + 1) }
        .takeWhile { it in 0..to - mark.length }
        .firstOrNull { closes(text, it, mark) }
        ?: return null
    return Span(buildAnnotatedString { withStyle(style) { append(spans(text, open, end)) } }, end + mark.length)
}

private fun closes(text: String, end: Int, mark: String): Boolean {
    val before = text[end - 1]
    val after = text.getOrNull(end + mark.length)
    val isWhole = mark.length > 1 || after != mark[0] && before != mark[0]
    return isWhole && !before.isWhitespace() && (mark[0] != '_' || after?.isLetterOrDigit() != true)
}

private fun link(text: String, at: Int, to: Int): Span? {
    val middle = text.indexOf("](", at).takeIf { it in 0..<to } ?: return null
    val end = text.indexOf(')', middle).takeIf { it in 0..<to } ?: return null
    if (text.indexOf('\n', at) in 0..end) return null
    val target = text.substring(middle + 2, end).substringBefore(' ')
    val opens = listOf("http://", "https://", "mailto:").any { target.startsWith(it) }
    val shown = if (opens) linked(target, inline(text.substring(at + 1, middle)).text) else spans(text, at + 1, middle)
    return Span(shown, end + 1)
}

private fun address(text: String, at: Int, to: Int): Span? {
    if (!text.startsWith("http", at) || text.getOrNull(at - 1)?.isLetterOrDigit() == true) return null
    val found = WebAddress.find(text.substring(at, to))?.value ?: return null
    val url = found.trimEnd('.', ',', ';', ':', '!', '?', '\'', '*', '_').let {
        if (it.endsWith(")") && '(' !in it) it.dropLast(1) else it
    }
    return Span(linked(url, url), at + url.length)
}

private fun bracketed(text: String, at: Int, to: Int): Span? {
    val end = text.indexOf('>', at).takeIf { it in 0..<to } ?: return null
    return address(text, at + 1, end)?.takeIf { it.end == end }?.let { Span(it.text, end + 1) }
}

private fun linked(url: String, shown: String): AnnotatedString =
    buildAnnotatedString { withLink(LinkAnnotation.Url(url, LinkLook)) { append(shown) } }
