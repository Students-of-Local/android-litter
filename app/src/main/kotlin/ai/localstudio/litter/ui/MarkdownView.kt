package ai.localstudio.litter.ui

import ai.localstudio.litter.Code
import ai.localstudio.litter.Markdown
import ai.localstudio.litter.Piece
import ai.localstudio.litter.Prose
import ai.localstudio.litter.R
import ai.localstudio.litter.Rule
import ai.localstudio.litter.Table
import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as Area
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MarkdownText(source: String, style: TextStyle = MaterialTheme.typography.bodyMedium, streaming: Boolean = false) {
    val latest by rememberUpdatedState(source to streaming)
    val markdown by produceState(Markdown.Cache.get(source) ?: Markdown.plain(source)) {
        snapshotFlow { latest }
            .runningFold(Markdown.Cache.get(source)) { before, (text, grows) ->
                withContext(Dispatchers.Default) { if (grows) Markdown.of(text, before) else Markdown.Cache.read(text) }
            }
            .filterNotNull()
            .collect { value = it }
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
        markdown.pieces.forEach { piece -> key(piece.start) { PieceView(piece, style) } }
    }
}

@Composable
private fun PieceView(piece: Piece, style: TextStyle) {
    when (piece) {
        is Prose -> ProseView(piece, style)
        is Code -> CodeView(piece)
        is Table -> TableView(piece)
        is Rule -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ProseView(prose: Prose, style: TextStyle) {
    val type = MaterialTheme.typography
    val bar = MaterialTheme.colorScheme.outline
    when {
        prose.heading > 0 -> {
            val size = when (prose.heading) {
                1 -> type.titleLarge
                2 -> type.titleLarge.copy(fontSize = style.fontSize * 1.12f)
                else -> style.copy(fontWeight = FontWeight.SemiBold)
            }
            Text(prose.text, Modifier.padding(top = Space.xs).semantics { heading() }, style = size)
        }
        prose.quote -> Text(
            prose.text,
            Modifier
                .drawBehind { drawRect(bar, Offset.Zero, Area(2.dp.toPx(), size.height)) }
                .padding(start = Space.m),
            MaterialTheme.colorScheme.onSurfaceVariant,
            style = style,
        )
        prose.marker != null -> Row(
            Modifier.padding(start = Space.m * minOf(prose.indent, 6)),
            Arrangement.spacedBy(Space.s),
        ) {
            Text(prose.marker, Modifier.widthIn(min = Space.l), LocalContentColor.current, style = style)
            Text(prose.text, style = style)
        }
        else -> Text(prose.text, style = style)
    }
}

@Composable
private fun CodeView(code: Code) {
    val shape = RoundedCornerShape(Space.s)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)) {
        DisableSelection {
            Row(Modifier.fillMaxWidth().padding(start = Space.m), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Quiet(code.language.ifEmpty { "code" })
                CopyButton(code.text)
            }
        }
        Text(
            code.text,
            Modifier.horizontalScroll(rememberScrollState()).padding(start = Space.m, end = Space.m, bottom = Space.m),
            style = Mono,
            softWrap = false,
        )
    }
}

@Composable
fun CopyButton(text: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    SymbolButton(R.drawable.ic_content_copy, "Copy", {
        scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Litter", text))) }
    })
}

@Composable
private fun TableView(table: Table) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val columns = table.rows.first().size
    Layout(
        content = {
            table.rows.forEachIndexed { row, cells ->
                cells.forEach { cell ->
                    Text(
                        cell,
                        Modifier.padding(horizontal = Space.m, vertical = Space.s),
                        fontWeight = if (row == 0) FontWeight.SemiBold else null,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .border(1.dp, line, RoundedCornerShape(Space.s)),
    ) { cells, _ ->
        val placed = cells.map { it.measure(Constraints(maxWidth = 280.dp.roundToPx())) }
        val widths = List(columns) { column -> placed.filterIndexed { at, _ -> at % columns == column }.maxOf { it.width } }
        val heights = placed.chunked(columns).map { row -> row.maxOf { it.height } }
        layout(widths.sum(), heights.sum()) {
            var y = 0
            placed.chunked(columns).forEachIndexed { row, cellsInRow ->
                var x = 0
                cellsInRow.forEachIndexed { column, cell ->
                    cell.placeRelative(x, y)
                    x += widths[column]
                }
                y += heights[row]
            }
        }
    }
}
