package ai.localstudio.litter

import ai.localstudio.kit.Block
import ai.localstudio.kit.Change
import ai.localstudio.kit.Item
import ai.localstudio.kit.ItemKind
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.reflect.KClass

@Stable
class Cell(item: Item) {
    val id = item.id.toLong()
    var item by mutableStateOf(item)
}

@Immutable
data class Entry(val key: Long, val type: KClass<out ItemKind>, val cells: List<Cell>)

@Immutable
data class Page(
    val key: ThreadKey? = null,
    val first: Long = 0,
    val cells: List<Cell> = emptyList(),
    val goal: Long? = null,
) {
    fun index(cell: Cell): Long? = cells.indexOf(cell).takeIf { it >= 0 }?.let { first + it }

    fun reach(change: Change.Place): Page = copy(goal = cells.getOrNull(place(change.index))?.id)

    fun replace(change: Change.Items): Page {
        val known = cells.associateBy(Cell::id)
        val next = change.items.map { item -> known[item.id.toLong()]?.also { it.item = item } ?: Cell(item) }
        return copy(first = change.first.toLong(), cells = next)
    }

    fun insert(change: Change.Insert): Page {
        val at = place(change.index)
        return if (at in 0..cells.size) copy(cells = cells.take(at) + Cell(change.item) + cells.drop(at)) else this
    }

    fun put(change: Change.Put): Page {
        val old = cells.getOrNull(place(change.index)) ?: return this
        if (old.id != change.item.id.toLong()) return copy(cells = cells.map { if (it === old) Cell(change.item) else it })
        old.item = change.item
        return this
    }

    private fun place(index: ULong) = (index.toLong() - first).toInt()
}

fun grouped(cells: List<Cell>): List<Entry> {
    val shown = cells.filterNot { it.item.isEmpty }
    val starts = shown.indices.filter { it == 0 || !shown[it].item.isTool || !shown[it - 1].item.isTool }
    return (starts + shown.size).zipWithNext { from, to ->
        Entry(shown[from].id, shown[from].item.kind::class, shown.subList(from, to))
    }
}

fun Item.finishedTexts(): List<String> =
    (kind as? ItemKind.Assistant)?.takeUnless { it.streaming }?.blocks.orEmpty().map(Block::words)

private val Item.isTool: Boolean get() = kind is ItemKind.Tool

private val Item.isEmpty: Boolean
    get() = (kind as? ItemKind.Assistant)?.let { kind ->
        kind.error == null && kind.files.isEmpty() && kind.blocks.all { it.words.isBlank() }
    } == true

private val Block.words: String
    get() = when (this) {
        is Block.Text -> text
        is Block.Thinking -> text
    }
