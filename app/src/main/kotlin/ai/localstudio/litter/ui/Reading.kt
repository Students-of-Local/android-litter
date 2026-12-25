package ai.localstudio.litter.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf

private const val NEAR_END = 48

@Immutable
data class Measured(val height: Int, val turns: Int)

@Immutable
data class Reading(val index: Int = 0, val offset: Int = 0) {
    val atEnd: Boolean get() = index == 0 && offset <= NEAR_END

    fun afterRow(before: Measured, now: Measured, isFirst: Boolean): Reading =
        if (now.turns != before.turns || isFirst && !atEnd) {
            copy(offset = maxOf(offset + now.height - before.height, 0))
        } else {
            this
        }
}

val LazyListState.reading: Reading get() = Reading(firstVisibleItemIndex, firstVisibleItemScrollOffset)

fun LazyListState.show(reading: Reading) {
    if (!isScrollInProgress) requestScrollToItem(reading.index, reading.offset)
}

@Stable
class RowPlace(private val list: LazyListState, private val key: Long) {
    private var turns = 0
    private var measured: Measured? = null

    fun turn() {
        turns += 1
    }

    fun take(height: Int) {
        val now = Measured(height, turns)
        val before = measured
        measured = now
        if (before == null) return
        Snapshot.withoutReadObservation {
            val isFirst = list.layoutInfo.visibleItemsInfo.firstOrNull()?.key == key
            val next = list.reading.afterRow(before, now, isFirst)
            if (next != list.reading) list.show(next)
        }
    }
}

val LocalRowPlace = staticCompositionLocalOf<RowPlace?> { null }
