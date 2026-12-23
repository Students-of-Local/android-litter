package ai.localstudio.litter.ui

import ai.localstudio.kit.DiffFile
import ai.localstudio.kit.DiffKind
import ai.localstudio.kit.DiffLine
import ai.localstudio.litter.R
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow

private const val TAB = "    "
private const val WIDE_FROM = 0x1100

@Stable
class FileDiff(val file: DiffFile) {
    val scroll = ScrollState(0)
    val rows: List<Any> = file.hunks.flatMap { hunk -> listOf(hunk.header) + hunk.lines }
    private val lines = file.hunks.flatMap { it.lines }
    val digits = lines.maxOfOrNull { maxOf(it.old ?: 0u, it.new ?: 0u) }.toString().length
    val letters = maxOf(
        lines.maxOfOrNull { line -> line.text.sumOf(::letters) } ?: 0,
        file.hunks.maxOfOrNull { it.header.length } ?: 0,
    ) + 2

    private fun letters(char: Char): Int = when {
        char == '\t' -> TAB.length
        char.code >= WIDE_FROM -> 2
        else -> 1
    }
}

fun LazyListScope.diffFile(diff: FileDiff, expanded: Boolean, letter: Int, onToggle: () -> Unit) {
    val file = diff.file
    item(file.path, "file") { FileTitle(file, expanded, onToggle) }
    if (!expanded) return
    if (file.binary || file.hunks.isEmpty()) {
        item { Quiet(if (file.binary) "Binary file" else "No text changes", Modifier.padding(horizontal = Space.l, vertical = Space.s)) }
        return
    }
    items(diff.rows.size, { "${file.path}#$it" }, { "line" }) { at ->
        when (val row = diff.rows[at]) {
            is DiffLine -> DiffRow(row, diff, letter)
            else -> Text(
                row.toString(),
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = Space.s),
                MaterialTheme.colorScheme.onSurfaceVariant,
                style = Mono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FileTitle(file: DiffFile, expanded: Boolean, onToggle: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onToggle)
        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
        .heightIn(min = Size.touch)
        .padding(horizontal = Space.l, vertical = Space.s),
    Arrangement.spacedBy(Space.s),
    Alignment.CenterVertically,
) {
    Symbol(
        if (expanded) R.drawable.ic_expand_more else R.drawable.ic_chevron_right,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        size = Size.mark,
    )
    Column(Modifier.weight(1f)) {
        Text(file.path.substringAfterLast('/'), style = MaterialTheme.typography.bodyMedium)
        val old = file.oldPath?.takeIf { it != file.path }
        Quiet(if (old == null) file.path else "$old → ${file.path}", maxLines = 2)
    }
    DiffStat(file.additions, file.deletions)
}

@Composable
private fun DiffRow(line: DiffLine, diff: FileDiff, letter: Int) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val (sign, color, surface) = when (line.kind) {
        DiffKind.CONTEXT -> Triple(" ", MaterialTheme.colorScheme.onSurface, Color.Transparent)
        DiffKind.ADDED -> Triple("+", tones.added, tones.addedSurface)
        DiffKind.REMOVED -> Triple("−", tones.removed, tones.removedSurface)
    }
    val spoken = when (line.kind) {
        DiffKind.CONTEXT -> "Unchanged"
        DiffKind.ADDED -> "Added"
        DiffKind.REMOVED -> "Removed"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(surface)
            .semantics(mergeDescendants = true) { contentDescription = "$spoken: ${line.text}" },
    ) {
        val number = (line.new ?: line.old)?.toString().orEmpty().padStart(diff.digits)
        Text(number, Modifier.padding(horizontal = Space.s), quiet, style = Mono, maxLines = 1)
        val width = with(LocalDensity.current) { (letter * diff.letters).toDp() }
        Text(
            "$sign ${line.text.replace("\t", TAB)}",
            Modifier.horizontalScroll(diff.scroll).width(width),
            color,
            style = Mono,
            softWrap = false,
            maxLines = 1,
        )
    }
}
