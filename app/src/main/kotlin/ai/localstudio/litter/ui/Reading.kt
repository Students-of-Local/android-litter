package ai.localstudio.litter.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged

private const val NEAR_END = 48

@Stable
class Reading(val list: LazyListState) {
    private val heights = HashMap<Long, Int>()
    private var toggled = false

    val atEnd by derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset <= NEAR_END }

    fun toggle() {
        toggled = true
    }

    fun follow() = Snapshot.withoutReadObservation {
        if (atEnd && !toggled && !list.isScrollInProgress) list.requestScrollToItem(0)
    }

    fun Modifier.track(key: Long): Modifier = onSizeChanged { size ->
        val before = heights.put(key, size.height) ?: return@onSizeChanged
        Snapshot.withoutReadObservation {
            val anchor = list.layoutInfo.visibleItemsInfo.firstOrNull()?.key == key
            val hold = toggled || anchor && !atEnd
            toggled = false
            if (hold && !list.isScrollInProgress) {
                val offset = list.firstVisibleItemScrollOffset + size.height - before
                list.requestScrollToItem(list.firstVisibleItemIndex, maxOf(offset, 0))
            }
        }
    }
}

val LocalReading = staticCompositionLocalOf<Reading?> { null }
