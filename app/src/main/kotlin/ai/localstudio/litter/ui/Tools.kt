package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.Clip
import ai.localstudio.kit.ImageSource
import ai.localstudio.kit.ItemKind
import ai.localstudio.kit.Query
import ai.localstudio.kit.ToolKind
import ai.localstudio.kit.ToolState
import ai.localstudio.litter.Cell
import ai.localstudio.litter.Entry
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import ai.localstudio.litter.counted
import ai.localstudio.litter.duration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val ToolKind.symbol: Int
    get() = when (this) {
        ToolKind.READ -> R.drawable.ic_description
        ToolKind.EDIT -> R.drawable.ic_edit_document
        ToolKind.COMMAND -> R.drawable.ic_terminal
        ToolKind.SEARCH -> R.drawable.ic_search
        ToolKind.WEB -> R.drawable.ic_language
        ToolKind.AGENT -> R.drawable.ic_smart_toy
        ToolKind.COMPUTER -> R.drawable.ic_desktop_windows
        ToolKind.OTHER -> R.drawable.ic_build
    }

private val ToolState.running get() = this == ToolState.PENDING || this == ToolState.RUNNING

private fun phrase(kind: ToolKind, count: Int): String = when (kind) {
    ToolKind.READ -> "read ${counted(count, "file")}"
    ToolKind.EDIT -> "edited ${counted(count, "file")}"
    ToolKind.COMMAND -> "ran ${counted(count, "command")}"
    ToolKind.SEARCH -> if (count == 1) "searched once" else "searched $count times"
    ToolKind.WEB -> "opened ${counted(count, "page")}"
    ToolKind.AGENT -> "started ${counted(count, "agent")}"
    ToolKind.COMPUTER -> "used the computer ${counted(count, "time")}"
    ToolKind.OTHER -> "used ${counted(count, "tool")}"
}

private fun describe(tools: List<ItemKind.Tool>): String =
    tools.groupBy(ItemKind.Tool::kind).entries
        .joinToString(", ") { (kind, calls) ->
            val edited = calls.mapNotNull { it.file?.path }.distinct().size
            phrase(kind, if (kind == ToolKind.EDIT && edited > 0) edited else calls.size)
        }
        .replaceFirstChar(Char::uppercase)

@Composable
fun ToolGroup(entry: Entry, onOpen: (Opened) -> Unit) {
    val tools = entry.cells.mapNotNull { it.item.kind as? ItemKind.Tool }
    val running = tools.lastOrNull { it.state.running }
    val failed = tools.count { it.state == ToolState.FAILED }
    val title = running?.let { it.summary.ifBlank { it.name } }
        ?: (describe(tools) + if (failed > 0) ", $failed failed" else "")
    Fold(title, (running ?: tools.first()).kind.symbol) {
        entry.cells.forEach { cell -> ToolRow(cell, onOpen) }
    }
    entry.cells.forEach { cell -> ToolThumbnails(cell, onOpen) }
}

@Composable
private fun ToolThumbnails(cell: Cell, onOpen: (Opened) -> Unit) {
    val tool = cell.item.kind as? ItemKind.Tool ?: return
    if (tool.images == 0u) return
    Thumbnails(tool.thumbnails, tool.images) { onOpen(Opened.Image(ImageSource.Tool(tool.call, it.toUInt()))) }
}

@Composable
private fun ToolRow(cell: Cell, onOpen: (Opened) -> Unit) {
    val tool = cell.item.kind as? ItemKind.Tool ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(Opened.Tool(cell)) }
            .heightIn(min = Size.touch),
        Arrangement.spacedBy(Space.s),
        Alignment.CenterVertically,
    ) {
        Symbol(tool.kind.symbol, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = Size.mark)
        Text(
            tool.summary.ifBlank { tool.name },
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        tool.file?.let { DiffStat(it.additions, it.deletions) }
        ToolStateMark(tool.state)
    }
}

@Composable
private fun ToolStateMark(state: ToolState) = when (state) {
    ToolState.PENDING -> Symbol(R.drawable.ic_schedule, label = "Waiting", tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
    ToolState.RUNNING -> Symbol(R.drawable.ic_radio_button_checked, label = "Running", tint = MaterialTheme.colorScheme.primary, size = 16.dp)
    ToolState.SUCCEEDED -> Symbol(R.drawable.ic_check, label = "Succeeded", tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
    ToolState.FAILED -> Symbol(R.drawable.ic_error, label = "Failed", tint = tones.danger, size = 16.dp)
    ToolState.ABORTED -> Symbol(R.drawable.ic_block, label = "Stopped", tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
}

@Composable
fun ToolSheet(store: Store, host: String, thread: String, cell: Cell, onOpen: (Opened) -> Unit, onDismiss: () -> Unit) {
    val tool = cell.item.kind as? ItemKind.Tool ?: return
    val clipped = remember(tool) { tool.arguments.isCut || tool.output.isCut }
    var whole by remember { mutableStateOf<Answer.Item?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tool.arguments.size, tool.output.size, tool.state) {
        if (!clipped && tool.file == null) return@LaunchedEffect
        store.ask(host, Query.Item(thread, cell.index.toULong()))
            .onSuccess {
                whole = it as? Answer.Item
                problem = null
            }
            .onFailure { problem = it.message }
    }
    val started = tool.startedAt
    val ended = tool.endedAt
    val arguments = whole?.arguments ?: tool.arguments.text
    val output = whole?.output ?: tool.output.text
    val lines = remember(output) { output.lines() }
    val diff = remember(whole) { whole?.diff?.lines().orEmpty() }
    Sheet(onDismiss, tool.summary.ifBlank { tool.name }, tall = true) {
        LazyColumn(Modifier.fillMaxWidth()) {
            item {
                Row(Modifier.padding(horizontal = Space.l), Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
                    ToolStateMark(tool.state)
                    Quiet(tool.name)
                    if (started != null && ended != null) Quiet(duration(ended - started))
                    if (started != null && ended == null && tool.state.running) Elapsed(started)
                    if (clipped && whole == null && problem == null && store.isOnline(host)) {
                        CircularProgressIndicator(Modifier.size(Size.mark), strokeWidth = 2.dp)
                    }
                }
            }
            if (clipped && whole == null && !store.isOnline(host)) {
                item { Quiet("The full text loads once connected.", Modifier.padding(horizontal = Space.l)) }
            }
            problem?.let { item { Problem("The full text did not load. $it", Modifier.padding(Space.l)) } }
            item { ToolThumbnails(cell, onOpen) }
            if (diff.isNotEmpty()) {
                item { TextHeader("Diff", whole?.diff.orEmpty()) }
                item { PatchText(diff) }
            }
            if (output.isNotBlank()) {
                item { TextHeader("Output", output) }
                monoLines(lines)
            }
            if (arguments.isNotBlank()) {
                item { TextHeader("Arguments", arguments) }
                item { MonoBlock(arguments) }
            }
            item { Column(Modifier.padding(bottom = Space.xl)) {} }
        }
    }
}

private val Clip.isCut: Boolean get() = size > text.encodeToByteArray().size.toULong()

@Composable
fun FilesSheet(store: Store, host: String, thread: String, cell: Cell, onDismiss: () -> Unit) {
    var diff by remember { mutableStateOf<List<String>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cell) {
        store.ask(host, Query.Item(thread, cell.index.toULong()))
            .onSuccess { diff = (it as? Answer.Item)?.diff?.lines().orEmpty() }
            .onFailure { problem = it.message }
    }
    Sheet(onDismiss, "Changed files", tall = true) {
        LazyColumn(Modifier.fillMaxWidth()) {
            val lines = diff
            when {
                problem != null -> item { Problem(problem.orEmpty(), Modifier.padding(Space.l)) }
                lines == null && !store.isOnline(host) ->
                    item { Quiet("The changes load once connected.", Modifier.padding(Space.l)) }
                lines == null -> item { CircularProgressIndicator(Modifier.padding(Space.l)) }
                lines.isEmpty() -> item { Quiet("The diff is not available any more.", Modifier.padding(Space.l)) }
                else -> item { PatchText(lines) }
            }
        }
    }
}

@Composable
private fun TextHeader(title: String, copied: String) = Row(
    Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Quiet(title, style = MaterialTheme.typography.titleSmall)
    CopyButton(copied)
}

private fun LazyListScope.monoLines(lines: List<String>) =
    items(lines.chunked(LINES_PER_ROW)) { chunk -> MonoBlock(chunk.joinToString("\n")) }

private const val LINES_PER_ROW = 40

@Composable
private fun MonoBlock(text: String) =
    Text(text, Modifier.fillMaxWidth().padding(horizontal = Space.l), style = Mono)

@Composable
private fun PatchText(lines: List<String>) =
    Column(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.l)) {
        lines.forEach { line ->
            val header = line.startsWith("+++") || line.startsWith("---")
            val color = when {
                header || line.startsWith("@@") -> MaterialTheme.colorScheme.onSurfaceVariant
                line.startsWith("+") -> tones.added
                line.startsWith("-") -> tones.removed
                else -> Color.Unspecified
            }
            Text(line, color = color, style = Mono, softWrap = false)
        }
    }
