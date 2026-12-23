package ai.localstudio.litter

import ai.localstudio.kit.Block
import ai.localstudio.kit.Change
import ai.localstudio.kit.Item
import ai.localstudio.kit.ItemKind
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class Cell(item: Item) {
    val id = item.id.toLong()
    var item by mutableStateOf(item)
    var index by mutableLongStateOf(0)
    var formatted by mutableStateOf<List<Markdown>>(emptyList())
    var formatting = false

    val texts: List<String>
        get() = (item.kind as? ItemKind.Assistant)?.blocks.orEmpty().map { block ->
            when (block) {
                is Block.Text -> block.text
                is Block.Thinking -> block.text
            }
        }
    val type: EntryType
        get() = when (item.kind) {
            is ItemKind.User -> EntryType.User
            is ItemKind.Assistant -> EntryType.Assistant
            is ItemKind.Tool -> EntryType.Tools
            is ItemKind.Turn -> EntryType.Turn
            is ItemKind.Notice -> EntryType.Notice
            is ItemKind.Compaction -> EntryType.Compaction
            is ItemKind.Report -> EntryType.Report
        }
    val isEmpty: Boolean
        get() = (item.kind as? ItemKind.Assistant)?.let { kind ->
            kind.error == null && kind.files.isEmpty() && texts.all(String::isBlank)
        } == true
}

enum class EntryType { User, Assistant, Tools, Turn, Notice, Compaction, Report }

@Immutable
data class Entry(val key: Long, val type: EntryType, val cells: List<Cell>)

@Stable
class Transcript(private val scope: CoroutineScope) {
    private val formatter = Dispatchers.Default.limitedParallelism(2)
    private val cells = ArrayList<Cell>()
    private var host = ""
    private var thread = ""

    val entries = mutableStateListOf<Entry>()
    var goal by mutableStateOf<Long?>(null)
        private set
    var first by mutableLongStateOf(0)
        private set

    fun show(host: String, thread: String) {
        if (this.host == host && this.thread == thread) return
        this.host = host
        this.thread = thread
        first = 0
        goal = null
        cells.clear()
        entries.clear()
    }

    fun reach(change: Change.Place) {
        if (change.host != host || change.thread != thread) return
        goal = cells.getOrNull((change.index.toLong() - first).toInt())?.id
    }

    fun reached() {
        goal = null
    }

    fun replace(change: Change.Items) {
        if (change.host != host || change.thread != thread) return
        val known = cells.associateBy(Cell::id)
        val next = change.items.map { item ->
            known[item.id.toLong()]?.also { if (it.item != item) it.item = item } ?: Cell(item)
        }
        cells.clear()
        cells.addAll(next)
        first = change.first.toLong()
        regroup()
        cells.asReversed().forEach(::format)
    }

    fun insert(change: Change.Insert) {
        if (change.host != host || change.thread != thread) return
        val at = (change.index.toLong() - first).toInt()
        if (at !in 0..cells.size) return
        val cell = Cell(change.item)
        cells.add(at, cell)
        regroup()
        format(cell)
    }

    fun put(change: Change.Put) {
        if (change.host != host || change.thread != thread) return
        val at = (change.index.toLong() - first).toInt()
        val cell = cells.getOrNull(at) ?: return
        if (cell.id != change.item.id.toLong()) {
            cells[at] = Cell(change.item)
            regroup()
            format(cells[at])
            return
        }
        val before = cell.type to cell.isEmpty
        cell.item = change.item
        if (before != cell.type to cell.isEmpty) regroup()
        format(cell)
    }

    private fun regroup() {
        val next = ArrayList<Entry>(cells.size)
        var tools = ArrayList<Cell>()
        fun flush() {
            if (tools.isEmpty()) return
            next.add(Entry(tools.first().id, EntryType.Tools, tools))
            tools = ArrayList()
        }
        cells.forEachIndexed { at, cell ->
            cell.index = first + at
            when {
                cell.type == EntryType.Tools -> tools.add(cell)
                cell.isEmpty -> Unit
                else -> {
                    flush()
                    next.add(Entry(cell.id, cell.type, listOf(cell)))
                }
            }
        }
        flush()
        val limit = minOf(entries.size, next.size)
        val head = (0 until limit).firstOrNull { entries[it] != next[it] } ?: limit
        val tail = (0 until limit - head).firstOrNull {
            entries[entries.lastIndex - it] != next[next.lastIndex - it]
        } ?: (limit - head)
        entries.removeRange(head, entries.size - tail)
        entries.addAll(head, next.subList(head, next.size - tail))
    }

    private fun format(cell: Cell) {
        val texts = cell.texts
        if (texts.isEmpty() || cell.formatting || cell.formatted.map(Markdown::source) == texts) return
        val cached = texts.mapNotNull(Markdown.Cache::get)
        if (cached.size == texts.size) {
            cell.formatted = cached
            return
        }
        cell.formatting = true
        scope.launch {
            var done = cell.formatted
            do {
                val wanted = cell.texts
                val before = done
                done = withContext(formatter) {
                    wanted.mapIndexed { at, text -> Markdown.of(text, before.getOrNull(at)) }
                }
                cell.formatted = done
            } while (cell.texts != wanted)
            cell.formatting = false
            if ((cell.item.kind as? ItemKind.Assistant)?.streaming == false) done.forEach(Markdown.Cache::keep)
        }
    }
}
