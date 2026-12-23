package ai.localstudio.litter.ui

import ai.localstudio.kit.Block
import ai.localstudio.kit.ImageSource
import ai.localstudio.kit.ItemKind
import ai.localstudio.kit.Level
import ai.localstudio.kit.Outbound
import ai.localstudio.litter.Cell
import ai.localstudio.litter.Entry
import ai.localstudio.litter.EntryType
import ai.localstudio.litter.Markdown
import ai.localstudio.litter.R
import ai.localstudio.litter.counted
import ai.localstudio.litter.duration
import ai.localstudio.litter.tokens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

sealed interface Opened {
    data class Tool(val cell: Cell) : Opened
    data class Files(val cell: Cell) : Opened
    data class Image(val source: ImageSource) : Opened
    data object Changes : Opened
}

@Composable
fun EntryRow(entry: Entry, onOpen: (Opened) -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    if (entry.type == EntryType.Tools) {
        ToolGroup(entry, onOpen)
        return@Column
    }
    val cell = entry.cells.first()
    when (val kind = cell.item.kind) {
        is ItemKind.User -> UserRow(kind, onOpen)
        is ItemKind.Assistant -> AssistantRow(cell, kind, onOpen)
        is ItemKind.Turn -> TurnRow(kind, onOpen)
        is ItemKind.Notice -> NoticeRow(kind)
        is ItemKind.Compaction -> Fold("Context compacted from ${tokens(kind.tokensBefore.toLong())} tokens", R.drawable.ic_compress) {
            MarkdownText(kind.summary)
        }
        is ItemKind.Report -> ReportRow(kind)
        is ItemKind.Tool -> Unit
    }
}

@Composable
private fun Bubble(content: @Composable () -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .padding(start = 48.dp),
    horizontalAlignment = Alignment.End,
) {
    Column(
        Modifier
            .widthIn(max = 560.dp)
            .clip(RoundedCornerShape(Size.radius))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = Space.m, vertical = Space.s),
    ) { content() }
}

@Composable
private fun UserRow(user: ItemKind.User, onOpen: (Opened) -> Unit) =
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        val entry = user.entry
        Thumbnails(user.thumbnails, user.images) { index ->
            if (entry != null) onOpen(Opened.Image(ImageSource.Message(entry, index.toUInt())))
        }
        if (user.text.isNotBlank()) {
            Bubble { SelectionContainer { Text(user.text, style = MaterialTheme.typography.bodyLarge) } }
        }
    }

@Composable
fun OutboundRow(message: Outbound, onRetry: () -> Unit, onDiscard: () -> Unit) =
    Column(horizontalAlignment = Alignment.End) {
        Bubble {
            if (message.text.isNotBlank()) Text(message.text, style = MaterialTheme.typography.bodyLarge)
            if (message.images > 0u) Quiet(counted(message.images.toInt(), "photo"))
        }
        val error = message.error
        if (error == null) {
            Row(
                Modifier.padding(top = Space.xs),
                Arrangement.spacedBy(Space.xs),
                Alignment.CenterVertically,
            ) {
                Symbol(R.drawable.ic_schedule, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 14.dp)
                Quiet("Sending…")
            }
        } else {
            Problem(error, Modifier.padding(top = Space.s))
            Row {
                TextButton(onDiscard) { Text("Discard") }
                TextButton(onRetry) { Text("Retry") }
            }
        }
    }

@Composable
private fun AssistantRow(cell: Cell, kind: ItemKind.Assistant, onOpen: (Opened) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        val formatted = cell.formatted
        kind.blocks.forEachIndexed { index, block ->
            val last = index == kind.blocks.lastIndex
            when (block) {
                is Block.Text -> if (block.text.isNotBlank()) {
                    SelectionContainer { MarkdownView(formatted.getOrNull(index) ?: Markdown.plain(block.text)) }
                }
                is Block.Thinking -> if (block.text.isNotBlank()) {
                    Fold(if (kind.streaming && last) "Thinking" else "Thought", R.drawable.ic_psychology) {
                        SelectionContainer {
                            MarkdownView(
                                formatted.getOrNull(index) ?: Markdown.plain(block.text),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
        kind.error?.let { Problem(it) }
        if (kind.files.isNotEmpty()) {
            Fold(counted(kind.files.size, "changed file"), R.drawable.ic_difference) {
                kind.files.forEach { file ->
                    Line(file.path.substringAfterLast('/'), { onOpen(Opened.Files(cell)) }, detail = file.path) {
                        DiffStat(file.additions, file.deletions)
                    }
                }
            }
        }
    }

@Composable
private fun TurnRow(turn: ItemKind.Turn, onOpen: (Opened) -> Unit) = Row(
    Modifier.fillMaxWidth(),
    Arrangement.spacedBy(Space.s),
    Alignment.CenterVertically,
) {
    val tools = if (turn.tools > 0u) " · ${counted(turn.tools.toInt(), "tool call")}" else ""
    Quiet("Worked for ${duration(turn.durationMs.toLong())}$tools")
    HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    if (turn.newest) TextButton({ onOpen(Opened.Changes) }) { Text("Changes") }
}

@Composable
private fun NoticeRow(notice: ItemKind.Notice) = Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
    when (notice.level) {
        Level.INFO -> Symbol(R.drawable.ic_info, label = "Note", tint = MaterialTheme.colorScheme.onSurfaceVariant, size = Size.mark)
        Level.WARNING -> Symbol(R.drawable.ic_warning, label = "Warning", tint = tones.warning, size = Size.mark)
        Level.ERROR -> Symbol(R.drawable.ic_error, label = "Error", tint = tones.danger, size = Size.mark)
    }
    SelectionContainer { Quiet(notice.text) }
}

@Composable
private fun ReportRow(report: ItemKind.Report) = Fold("Run report", R.drawable.ic_description) {
    MarkdownText(report.text)
    ReportLines("Ran", report.ran)
    ReportLines("Unknown", report.unknown)
}

@Composable
private fun ReportLines(title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    Quiet(title, Modifier.padding(top = Space.s), MaterialTheme.typography.titleSmall)
    lines.forEach { Quiet(it) }
}

@Composable
fun Fold(title: String, icon: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val reading = LocalReading.current
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Space.s))
                .clickable(role = Role.Button) {
                    reading?.toggle()
                    expanded = !expanded
                }
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .heightIn(min = Size.touch),
            Arrangement.spacedBy(Space.s),
            Alignment.CenterVertically,
        ) {
            Symbol(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = Size.mark)
            Quiet(title, Modifier.weight(1f, fill = false))
            Symbol(
                if (expanded) R.drawable.ic_expand_more else R.drawable.ic_chevron_right,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = Size.mark,
            )
        }
        if (expanded) Column(Modifier.padding(start = 26.dp, bottom = Space.s)) { content() }
    }
}

@Composable
fun FlowOfImages(content: @Composable () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Space.s),
    verticalArrangement = Arrangement.spacedBy(Space.s),
) { content() }
